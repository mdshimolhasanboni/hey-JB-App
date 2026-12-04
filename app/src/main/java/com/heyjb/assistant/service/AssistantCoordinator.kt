package com.heyjb.assistant.service

import android.content.Context
import android.net.Uri
import com.heyjb.assistant.ai.AiProviderManager
import com.heyjb.assistant.ai.AiRequest
import com.heyjb.assistant.ai.AiResult
import com.heyjb.assistant.contacts.ContactsManager
import com.heyjb.assistant.data.repository.ChatRepository
import com.heyjb.assistant.data.repository.SettingsRepository
import com.heyjb.assistant.data.repository.WakePhraseRepository
import com.heyjb.assistant.database.entity.MessageSender
import com.heyjb.assistant.database.entity.WakePhraseEntity
import com.heyjb.assistant.domain.model.AssistantConfigSnapshot
import com.heyjb.assistant.domain.model.AssistantOperatingMode
import com.heyjb.assistant.domain.model.AssistantVisualState
import com.heyjb.assistant.domain.model.ContactSearchResult
import com.heyjb.assistant.domain.model.MessagingPlatform
import com.heyjb.assistant.domain.model.PendingMessageDraft
import com.heyjb.assistant.domain.model.WakeEngineMode
import com.heyjb.assistant.gallery.GalleryImageHelper
import com.heyjb.assistant.overlay.FloatingBubbleManager
import com.heyjb.assistant.phone.AppLauncher
import com.heyjb.assistant.phone.DeviceSettingsHelper
import com.heyjb.assistant.phone.MessagingHelper
import com.heyjb.assistant.phone.ParsedDeviceCommand
import com.heyjb.assistant.phone.PhoneCommandParser
import com.heyjb.assistant.speech.SpeechRecognizerManager
import com.heyjb.assistant.speech.TtsManager
import com.heyjb.assistant.utils.LanguageUtils
import com.heyjb.assistant.utils.NetworkMonitor
import com.heyjb.assistant.utils.PermissionUtils
import com.heyjb.assistant.wakeword.DeactivationCommandMatcher
import com.heyjb.assistant.wakeword.WakeWordEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed class AssistantUiEvent {
    data class OpenCamera(val startFront: Boolean, val videoMode: Boolean) : AssistantUiEvent()
    data object OpenGalleryPicker : AssistantUiEvent()
    data object RequestContactsPermission : AssistantUiEvent()
    data class ShowContactPicker(
        val contacts: List<ContactSearchResult>,
        val targetPlatform: MessagingPlatform? = null,
        val prefilledMessage: String = ""
    ) : AssistantUiEvent()
    data class ShowMessageConfirmation(val draft: PendingMessageDraft) : AssistantUiEvent()
    data class ShowSnackbar(val message: String) : AssistantUiEvent()
}

data class AssistantRuntimeState(
    val operatingMode: AssistantOperatingMode = AssistantOperatingMode.INACTIVE,
    val visualState: AssistantVisualState = AssistantVisualState.INACTIVE,
    val statusMessage: String = "Inactive — Say a wake phrase or tap Activate",
    val activeConversationId: Long = 0L,
    val isServiceRunning: Boolean = false,
    val isOnline: Boolean = true,
    val wakeStatusNote: String = "Wake standby off",
    val lastError: String? = null
)

class AssistantCoordinator(
    private val context: Context,
    private val chatRepository: ChatRepository,
    private val wakePhraseRepository: WakePhraseRepository,
    val settingsRepository: SettingsRepository,
    val aiProviderManager: AiProviderManager,
    val speechRecognizerManager: SpeechRecognizerManager,
    val ttsManager: TtsManager,
    val wakeWordEngine: WakeWordEngine,
    val floatingBubbleManager: FloatingBubbleManager,
    private val appLauncher: AppLauncher,
    private val contactsManager: ContactsManager,
    private val messagingHelper: MessagingHelper,
    private val deviceSettingsHelper: DeviceSettingsHelper,
    val networkMonitor: NetworkMonitor
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _runtimeState = MutableStateFlow(AssistantRuntimeState())
    val runtimeState: StateFlow<AssistantRuntimeState> = _runtimeState.asStateFlow()

    private val _uiEvents = MutableSharedFlow<AssistantUiEvent>(extraBufferCapacity = 8)
    val uiEvents: SharedFlow<AssistantUiEvent> = _uiEvents.asSharedFlow()

    private var currentConfig: AssistantConfigSnapshot = AssistantConfigSnapshot()
    private var generationJob: Job? = null

    init {
        scope.launch {
            wakePhraseRepository.ensureSeeded()
            val convId = chatRepository.ensureActiveConversation()
            _runtimeState.value = _runtimeState.value.copy(activeConversationId = convId)

            val initialConfig = settingsRepository.configFlow.first()
            currentConfig = initialConfig
            if (initialConfig.startActiveOnLaunch) {
                activateAssistant(customReply = null, startVoiceImmediately = false)
            }
        }

        scope.launch {
            settingsRepository.configFlow.collectLatest { cfg ->
                currentConfig = cfg
                floatingBubbleManager.syncState(
                    mode = _runtimeState.value.operatingMode,
                    visualState = _runtimeState.value.visualState,
                    settings = cfg.bubbleSettings
                )
            }
        }

        scope.launch {
            networkMonitor.isOnlineFlow.collectLatest { online ->
                _runtimeState.value = _runtimeState.value.copy(isOnline = online)
            }
        }

        scope.launch {
            wakeWordEngine.status.collectLatest { wakeStatus ->
                _runtimeState.value = _runtimeState.value.copy(wakeStatusNote = wakeStatus.statusNote)
            }
        }
    }

    fun selectOrCreateConversation(id: Long?) {
        scope.launch {
            val targetId = if (id == null) {
                chatRepository.createNewConversation("New Chat")
            } else {
                chatRepository.selectConversation(id)
                id
            }
            _runtimeState.value = _runtimeState.value.copy(activeConversationId = targetId)
        }
    }

    fun setServiceRunning(running: Boolean) {
        _runtimeState.value = _runtimeState.value.copy(isServiceRunning = running)
        if (running &&
            _runtimeState.value.operatingMode == AssistantOperatingMode.INACTIVE &&
            currentConfig.wakeEngineMode == WakeEngineMode.VAD_FOREGROUND
        ) {
            startWakeStandbyIfAllowed()
        } else if (!running) {
            wakeWordEngine.stopStandby()
        }
    }

    fun startWakeStandbyIfAllowed() {
        if (_runtimeState.value.operatingMode != AssistantOperatingMode.INACTIVE) return
        if (currentConfig.wakeEngineMode != WakeEngineMode.VAD_FOREGROUND) {
            _runtimeState.value = _runtimeState.value.copy(
                wakeStatusNote = "Manual activation mode selected"
            )
            return
        }
        wakeWordEngine.startStandby(currentConfig.language) { matchedPhrase ->
            scope.launch {
                activateFromWakePhrase(matchedPhrase)
            }
        }
    }

    fun activateFromWakePhrase(phrase: WakePhraseEntity) {
        activateAssistant(customReply = phrase.reply, startVoiceImmediately = true)
    }

    fun activateManually(startListeningNow: Boolean = false) {
        activateAssistant(
            customReply = if (startListeningNow) null else "Hey JB is active and ready.",
            startVoiceImmediately = startListeningNow
        )
    }

    private fun activateAssistant(customReply: String?, startVoiceImmediately: Boolean) {
        wakeWordEngine.stopStandby()
        val newState = _runtimeState.value.copy(
            operatingMode = AssistantOperatingMode.ACTIVE,
            visualState = AssistantVisualState.IDLE,
            statusMessage = "Active — Ready for your command",
            lastError = null
        )
        _runtimeState.value = newState
        floatingBubbleManager.syncState(
            AssistantOperatingMode.ACTIVE,
            AssistantVisualState.IDLE,
            currentConfig.bubbleSettings
        )

        if (!customReply.isNullOrBlank() && currentConfig.voiceSettings.spokenRepliesEnabled) {
            updateVisualState(AssistantVisualState.SPEAKING, customReply)
            ttsManager.speak(
                text = customReply,
                voiceSettings = currentConfig.voiceSettings,
                language = currentConfig.language
            ) {
                if (_runtimeState.value.operatingMode == AssistantOperatingMode.ACTIVE) {
                    if (startVoiceImmediately) {
                        startCommandListening()
                    } else {
                        updateVisualState(AssistantVisualState.IDLE, "Active — Ready")
                    }
                }
            }
        } else if (startVoiceImmediately) {
            startCommandListening()
        }
    }

    fun deactivateAssistant(speakConfirmation: Boolean = true) {
        generationJob?.cancel()
        generationJob = null
        speechRecognizerManager.cancel()
        ttsManager.stop()

        floatingBubbleManager.hide()

        _runtimeState.value = _runtimeState.value.copy(
            operatingMode = AssistantOperatingMode.INACTIVE,
            visualState = AssistantVisualState.INACTIVE,
            statusMessage = "Inactive — Say a wake phrase or tap Activate",
            lastError = null
        )

        if (speakConfirmation && currentConfig.voiceSettings.spokenRepliesEnabled) {
            ttsManager.speak(
                text = "ঠিক আছে, আমি এখন নিষ্ক্রিয় হচ্ছি।",
                voiceSettings = currentConfig.voiceSettings,
                language = currentConfig.language
            ) {
                if (_runtimeState.value.isServiceRunning &&
                    _runtimeState.value.operatingMode == AssistantOperatingMode.INACTIVE
                ) {
                    startWakeStandbyIfAllowed()
                }
            }
        } else if (_runtimeState.value.isServiceRunning) {
            startWakeStandbyIfAllowed()
        }
    }

    fun startCommandListening() {
        if (_runtimeState.value.operatingMode != AssistantOperatingMode.ACTIVE) {
            _uiEvents.tryEmit(
                AssistantUiEvent.ShowSnackbar("Hey JB is Inactive. Tap Activate or say a wake phrase first.")
            )
            return
        }
        if (!PermissionUtils.hasMicrophone(context)) {
            updateVisualState(AssistantVisualState.ERROR, "Microphone permission denied")
            _uiEvents.tryEmit(AssistantUiEvent.ShowSnackbar("Please grant Microphone permission for voice commands."))
            return
        }

        ttsManager.stop()
        updateVisualState(AssistantVisualState.LISTENING, "Listening...")
        speechRecognizerManager.startListening(
            language = currentConfig.language,
            preferShortCommand = false,
            onFinalResult = { recognized ->
                submitUserInput(text = recognized, attachedImageUri = null, isFromVoice = true)
            },
            onError = { err ->
                if (_runtimeState.value.operatingMode == AssistantOperatingMode.ACTIVE) {
                    updateVisualState(AssistantVisualState.ERROR, err, err)
                    scope.launch {
                        delay(2200)
                        if (_runtimeState.value.visualState == AssistantVisualState.ERROR) {
                            val fallback = if (_runtimeState.value.operatingMode == AssistantOperatingMode.ACTIVE) {
                                AssistantVisualState.IDLE to "Active — Tap mic or type"
                            } else {
                                AssistantVisualState.INACTIVE to "Inactive"
                            }
                            updateVisualState(fallback.first, fallback.second)
                        }
                    }
                }
            }
        )
    }

    fun stopListening() {
        speechRecognizerManager.stopListening()
        if (_runtimeState.value.operatingMode == AssistantOperatingMode.ACTIVE) {
            updateVisualState(AssistantVisualState.IDLE, "Active — Ready")
        }
    }

    fun cancelGeneration() {
        generationJob?.cancel()
        generationJob = null
        ttsManager.stop()
        if (_runtimeState.value.operatingMode == AssistantOperatingMode.ACTIVE) {
            updateVisualState(AssistantVisualState.IDLE, "Stopped")
        } else {
            updateVisualState(AssistantVisualState.INACTIVE, "Inactive")
        }
    }

    fun submitUserInput(
        text: String,
        attachedImageUri: Uri? = null,
        isFromVoice: Boolean = false
    ) {
        val cleanText = text.trim()
        if (cleanText.isEmpty() && attachedImageUri == null) return

        // Enforce strict Inactive rule for voice commands
        if (isFromVoice && _runtimeState.value.operatingMode == AssistantOperatingMode.INACTIVE) {
            return
        }

        // Check deactivation command first
        if (DeactivationCommandMatcher.isDeactivationCommand(cleanText)) {
            scope.launch {
                val convId = ensureConvId()
                chatRepository.addMessage(convId, MessageSender.USER, cleanText)
                chatRepository.addMessage(
                    convId,
                    MessageSender.ASSISTANT,
                    "ঠিক আছে, আমি এখন নিষ্ক্রিয় হচ্ছি। আবার দরকার হলে wake phrase বলুন।"
                )
                deactivateAssistant(speakConfirmation = true)
            }
            return
        }

        // If user typed while inactive, auto-activate for text interaction convenience
        if (!isFromVoice && _runtimeState.value.operatingMode == AssistantOperatingMode.INACTIVE) {
            activateAssistant(customReply = null, startVoiceImmediately = false)
        }

        generationJob?.cancel()
        generationJob = scope.launch {
            val convId = ensureConvId()
            val promptText = cleanText.ifBlank { "Please analyze this image and describe what you see." }
            chatRepository.addMessage(
                conversationId = convId,
                sender = MessageSender.USER,
                content = promptText,
                attachmentUri = attachedImageUri?.toString()
            )

            // 1. Check local device commands (Apps, Contacts, Messaging, Camera, Gallery, Settings)
            if (attachedImageUri == null) {
                val handledLocally = handleDeviceCommandIfApplicable(convId, promptText)
                if (handledLocally) return@launch
            }

            // 2. Call selected AI provider
            updateVisualState(
                AssistantVisualState.PROCESSING,
                "Thinking with ${currentConfig.activeProvider.displayName}..."
            )

            var encodedImageBase64: String? = null
            var encodedMime: String? = null
            if (attachedImageUri != null) {
                val encoded = GalleryImageHelper.encodeUriToBase64(context, attachedImageUri)
                encoded.onSuccess {
                    encodedImageBase64 = it.base64
                    encodedMime = it.mimeType
                }.onFailure { err ->
                    val errText = "Could not process attached image: ${err.localizedMessage}"
                    chatRepository.addMessage(convId, MessageSender.ASSISTANT, errText, isError = true)
                    updateVisualState(AssistantVisualState.ERROR, errText, errText)
                    return@launch
                }
            }

            val history = chatRepository.getRecentContext(convId, limit = 12)
            val result = aiProviderManager.generateReply(
                AiRequest(
                    userPrompt = promptText,
                    conversationHistory = history.dropLast(1), // avoid duplicating just-saved user prompt
                    config = currentConfig,
                    imageBase64 = encodedImageBase64,
                    imageMimeType = encodedMime
                )
            )

            when (result) {
                is AiResult.Success -> {
                    chatRepository.addMessage(
                        conversationId = convId,
                        sender = MessageSender.ASSISTANT,
                        content = result.text,
                        providerName = "${result.provider.displayName} • ${result.model}"
                    )
                    speakAssistantReply(result.text)
                }
                is AiResult.Error -> {
                    chatRepository.addMessage(
                        conversationId = convId,
                        sender = MessageSender.ASSISTANT,
                        content = result.message,
                        providerName = currentConfig.activeProvider.displayName,
                        isError = true
                    )
                    updateVisualState(AssistantVisualState.ERROR, result.message, result.message)
                }
            }
        }
    }

    private suspend fun handleDeviceCommandIfApplicable(convId: Long, text: String): Boolean {
        return when (val cmd = PhoneCommandParser.parse(text)) {
            is ParsedDeviceCommand.ProhibitedRequest -> {
                chatRepository.addMessage(convId, MessageSender.ASSISTANT, cmd.reason, providerName = "Safety Policy")
                speakAssistantReply(cmd.reason)
                true
            }
            is ParsedDeviceCommand.OpenApp -> {
                val outcome = appLauncher.launchAppByName(cmd.appName)
                chatRepository.addMessage(
                    convId,
                    MessageSender.ASSISTANT,
                    outcome.message,
                    providerName = "Device Control",
                    isError = !outcome.launched
                )
                speakAssistantReply(outcome.message)
                true
            }
            is ParsedDeviceCommand.OpenDeviceSettings -> {
                val (_, msg) = deviceSettingsHelper.openSetting(cmd.target)
                chatRepository.addMessage(convId, MessageSender.ASSISTANT, msg, providerName = "Device Settings")
                speakAssistantReply(msg)
                true
            }
            is ParsedDeviceCommand.OpenCamera -> {
                val msg = "Opening camera..."
                chatRepository.addMessage(convId, MessageSender.ASSISTANT, msg, providerName = "Camera")
                _uiEvents.emit(AssistantUiEvent.OpenCamera(cmd.startFront, cmd.videoMode))
                speakAssistantReply(msg)
                true
            }
            is ParsedDeviceCommand.OpenGallery -> {
                val msg = "Opening photo picker..."
                chatRepository.addMessage(convId, MessageSender.ASSISTANT, msg, providerName = "Gallery")
                _uiEvents.emit(AssistantUiEvent.OpenGalleryPicker)
                speakAssistantReply(msg)
                true
            }
            is ParsedDeviceCommand.SearchContacts -> {
                performContactSearch(convId, cmd.query, platform = null, prefill = "")
                true
            }
            is ParsedDeviceCommand.PrepareMessage -> {
                if (cmd.recipientQuery.isNotBlank() && PermissionUtils.hasContacts(context)) {
                    performContactSearch(convId, cmd.recipientQuery, cmd.platform, cmd.messageBody)
                } else {
                    val draft = PendingMessageDraft(
                        platform = cmd.platform,
                        recipientName = cmd.recipientQuery.ifBlank { "Selected Recipient" },
                        phoneNumber = null,
                        messageBody = cmd.messageBody
                    )
                    val msg = "Please confirm the recipient and message before opening ${cmd.platform.label}."
                    chatRepository.addMessage(convId, MessageSender.ASSISTANT, msg, providerName = cmd.platform.label)
                    _uiEvents.emit(AssistantUiEvent.ShowMessageConfirmation(draft))
                    speakAssistantReply(msg)
                }
                true
            }
            ParsedDeviceCommand.None -> false
        }
    }

    fun triggerContactSearchFromUi(query: String) {
        scope.launch {
            val convId = ensureConvId()
            performContactSearch(convId, query, null, "")
        }
    }

    private suspend fun performContactSearch(
        convId: Long,
        query: String,
        platform: MessagingPlatform?,
        prefill: String
    ) {
        if (!PermissionUtils.hasContacts(context)) {
            val msg = "Contacts permission is needed to search phone contacts."
            chatRepository.addMessage(convId, MessageSender.ASSISTANT, msg, providerName = "Contacts")
            _uiEvents.emit(AssistantUiEvent.RequestContactsPermission)
            return
        }

        val res = contactsManager.searchContacts(query)
        res.onSuccess { list ->
            if (list.isEmpty()) {
                val msg = "No contacts found matching \"$query\"."
                chatRepository.addMessage(convId, MessageSender.ASSISTANT, msg, providerName = "Contacts")
                speakAssistantReply(msg)
            } else {
                val msg = "Found ${list.size} matching contact(s). Please select one."
                chatRepository.addMessage(convId, MessageSender.ASSISTANT, msg, providerName = "Contacts")
                _uiEvents.emit(AssistantUiEvent.ShowContactPicker(list, platform, prefill))
                speakAssistantReply(msg)
            }
        }.onFailure { err ->
            val msg = err.localizedMessage ?: "Failed to read contacts."
            chatRepository.addMessage(convId, MessageSender.ASSISTANT, msg, providerName = "Contacts", isError = true)
            updateVisualState(AssistantVisualState.ERROR, msg, msg)
        }
    }

    fun confirmAndSendExternalMessage(draft: PendingMessageDraft) {
        scope.launch {
            val convId = ensureConvId()
            val (ok, info) = messagingHelper.launchPreparedMessage(draft)
            chatRepository.addMessage(
                convId,
                MessageSender.ASSISTANT,
                info,
                providerName = draft.platform.label,
                isError = !ok
            )
            _uiEvents.emit(AssistantUiEvent.ShowSnackbar(info))
        }
    }

    fun retryMessage(userPromptText: String) {
        submitUserInput(text = userPromptText, attachedImageUri = null, isFromVoice = false)
    }

    fun testWakeReply(replyText: String) {
        ttsManager.speak(
            text = replyText,
            voiceSettings = currentConfig.voiceSettings,
            language = currentConfig.language
        )
    }

    private fun speakAssistantReply(replyText: String) {
        if (!currentConfig.voiceSettings.spokenRepliesEnabled || !ttsManager.isAvailable.value) {
            if (_runtimeState.value.operatingMode == AssistantOperatingMode.ACTIVE) {
                updateVisualState(AssistantVisualState.IDLE, "Active — Ready")
            }
            return
        }

        updateVisualState(AssistantVisualState.SPEAKING, "Speaking...")
        ttsManager.speak(
            text = replyText,
            voiceSettings = currentConfig.voiceSettings,
            language = currentConfig.language
        ) {
            if (_runtimeState.value.operatingMode == AssistantOperatingMode.ACTIVE) {
                updateVisualState(AssistantVisualState.IDLE, "Active — Ready")
            } else {
                updateVisualState(AssistantVisualState.INACTIVE, "Inactive")
            }
        }
    }

    private fun updateVisualState(
        visualState: AssistantVisualState,
        statusMessage: String,
        error: String? = null
    ) {
        val currentMode = _runtimeState.value.operatingMode
        _runtimeState.value = _runtimeState.value.copy(
            visualState = visualState,
            statusMessage = statusMessage,
            lastError = error
        )
        floatingBubbleManager.syncState(
            mode = currentMode,
            visualState = visualState,
            settings = currentConfig.bubbleSettings
        )
    }

    private suspend fun ensureConvId(): Long {
        val existing = _runtimeState.value.activeConversationId
        if (existing > 0L) return existing
        val created = chatRepository.ensureActiveConversation()
        _runtimeState.value = _runtimeState.value.copy(activeConversationId = created)
        return created
    }
}
