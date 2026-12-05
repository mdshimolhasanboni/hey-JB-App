package com.heyjb.assistant.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.SpeechRecognizer
import com.heyjb.assistant.ai.AiProviderManager
import com.heyjb.assistant.ai.AiRequest
import com.heyjb.assistant.ai.AiResult
import com.heyjb.assistant.contacts.ContactsManager
import com.heyjb.assistant.control.ControlOutcome
import com.heyjb.assistant.control.DeviceControlManager
import com.heyjb.assistant.data.repository.SettingsRepository
import com.heyjb.assistant.data.repository.WakePhraseRepository
import com.heyjb.assistant.database.entity.MessageEntity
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
    data class OpenPermissionIntent(val intent: Intent, val message: String) : AssistantUiEvent()
    data class ShowSnackbar(val message: String) : AssistantUiEvent()
}

data class AssistantRuntimeState(
    val operatingMode: AssistantOperatingMode = AssistantOperatingMode.INACTIVE,
    val visualState: AssistantVisualState = AssistantVisualState.INACTIVE,
    val statusMessage: String = "Inactive — Say a wake phrase or tap Activate",
    val lastHeardText: String = "",
    val lastReplyText: String = "",
    val lastReplyProvider: String? = null,
    val lastReplyIsError: Boolean = false,
    val isContinuousVoiceSession: Boolean = false,
    val isServiceRunning: Boolean = false,
    val isOnline: Boolean = true,
    val wakeStatusNote: String = "Wake standby off",
    val lastError: String? = null
)

class AssistantCoordinator(
    private val context: Context,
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
    private val deviceControlManager: DeviceControlManager,
    val networkMonitor: NetworkMonitor
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _runtimeState = MutableStateFlow(AssistantRuntimeState())
    val runtimeState: StateFlow<AssistantRuntimeState> = _runtimeState.asStateFlow()

    private val _uiEvents = MutableSharedFlow<AssistantUiEvent>(extraBufferCapacity = 8)
    val uiEvents: SharedFlow<AssistantUiEvent> = _uiEvents.asSharedFlow()

    private var currentConfig: AssistantConfigSnapshot = AssistantConfigSnapshot()
    private var generationJob: Job? = null
    private var pendingAutoListenJob: Job? = null

    // Ephemeral in-memory context for multi-turn voice continuity while ACTIVE (never stored as chat)
    private val sessionVoiceContext = mutableListOf<MessageEntity>()

    init {
        scope.launch {
            wakePhraseRepository.ensureSeeded()
            val initialConfig = settingsRepository.configFlow.first()
            currentConfig = initialConfig
            if (initialConfig.startActiveOnLaunch) {
                activateAssistant(customReply = null, startVoiceImmediately = false)
            } else {
                startWakeStandbyIfAllowed()
            }
        }

        scope.launch {
            settingsRepository.configFlow.collectLatest { cfg ->
                val prevMode = currentConfig.wakeEngineMode
                currentConfig = cfg
                floatingBubbleManager.syncState(
                    mode = _runtimeState.value.operatingMode,
                    visualState = _runtimeState.value.visualState,
                    settings = cfg.bubbleSettings
                )
                if (prevMode != cfg.wakeEngineMode &&
                    _runtimeState.value.operatingMode == AssistantOperatingMode.INACTIVE
                ) {
                    if (cfg.wakeEngineMode == WakeEngineMode.MANUAL_ONLY) {
                        wakeWordEngine.stopStandby()
                    } else {
                        startWakeStandbyIfAllowed()
                    }
                }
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

    fun onPermissionGrantedRefresh() {
        if (_runtimeState.value.operatingMode == AssistantOperatingMode.INACTIVE) {
            startWakeStandbyIfAllowed()
        }
    }

    fun setServiceRunning(running: Boolean) {
        _runtimeState.value = _runtimeState.value.copy(isServiceRunning = running)
        if (running &&
            _runtimeState.value.operatingMode == AssistantOperatingMode.INACTIVE &&
            currentConfig.wakeEngineMode != WakeEngineMode.MANUAL_ONLY
        ) {
            startWakeStandbyIfAllowed()
        } else if (!running && currentConfig.wakeEngineMode == WakeEngineMode.MANUAL_ONLY) {
            wakeWordEngine.stopStandby()
        }
    }

    fun startWakeStandbyIfAllowed() {
        if (_runtimeState.value.operatingMode != AssistantOperatingMode.INACTIVE) return
        if (currentConfig.wakeEngineMode == WakeEngineMode.MANUAL_ONLY) {
            wakeWordEngine.stopStandby()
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
        pendingAutoListenJob?.cancel()
        wakeWordEngine.stopStandby()
        _runtimeState.value = _runtimeState.value.copy(
            operatingMode = AssistantOperatingMode.ACTIVE,
            visualState = AssistantVisualState.IDLE,
            statusMessage = "Active — Ready for your voice command",
            isContinuousVoiceSession = startVoiceImmediately,
            lastReplyText = customReply ?: _runtimeState.value.lastReplyText,
            lastReplyProvider = if (!customReply.isNullOrBlank()) "Wake Response" else _runtimeState.value.lastReplyProvider,
            lastReplyIsError = false,
            lastError = null
        )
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
                        scheduleAutoListen(delayMs = 300L)
                    } else {
                        updateVisualState(AssistantVisualState.IDLE, "Active — Tap Mic to speak")
                    }
                }
            }
        } else if (startVoiceImmediately) {
            scheduleAutoListen(delayMs = 150L)
        }
    }

    fun deactivateAssistant(speakConfirmation: Boolean = true) {
        pendingAutoListenJob?.cancel()
        generationJob?.cancel()
        generationJob = null
        speechRecognizerManager.cancel()
        ttsManager.stop()
        sessionVoiceContext.clear()

        floatingBubbleManager.hide()

        val confirmMsg = "ঠিক আছে, আমি এখন নিষ্ক্রিয় হচ্ছি।"
        _runtimeState.value = _runtimeState.value.copy(
            operatingMode = AssistantOperatingMode.INACTIVE,
            visualState = AssistantVisualState.INACTIVE,
            statusMessage = "Inactive — Say a wake phrase or tap Activate",
            isContinuousVoiceSession = false,
            lastReplyText = if (speakConfirmation) confirmMsg else "",
            lastReplyProvider = if (speakConfirmation) "System" else null,
            lastReplyIsError = false,
            lastError = null
        )

        if (speakConfirmation && currentConfig.voiceSettings.spokenRepliesEnabled) {
            ttsManager.speak(
                text = confirmMsg,
                voiceSettings = currentConfig.voiceSettings,
                language = currentConfig.language
            ) {
                if (_runtimeState.value.operatingMode == AssistantOperatingMode.INACTIVE) {
                    startWakeStandbyIfAllowed()
                }
            }
        } else {
            startWakeStandbyIfAllowed()
        }
    }

    fun startCommandListening() {
        if (_runtimeState.value.operatingMode != AssistantOperatingMode.ACTIVE) {
            _uiEvents.tryEmit(
                AssistantUiEvent.ShowSnackbar("Hey JB is Inactive. Say a wake phrase or tap Activate first.")
            )
            return
        }
        if (!PermissionUtils.hasMicrophone(context)) {
            updateVisualState(AssistantVisualState.ERROR, "Microphone permission denied")
            _uiEvents.tryEmit(AssistantUiEvent.ShowSnackbar("Please grant Microphone permission for voice commands."))
            return
        }

        pendingAutoListenJob?.cancel()
        ttsManager.stop()
        _runtimeState.value = _runtimeState.value.copy(isContinuousVoiceSession = true)
        updateVisualState(AssistantVisualState.LISTENING, "Listening for your command...")

        speechRecognizerManager.startListening(
            language = currentConfig.language,
            preferShortCommand = false,
            onFinalHypotheses = { hypotheses ->
                handleVoiceHypotheses(hypotheses)
            },
            onError = { code, err ->
                if (_runtimeState.value.operatingMode != AssistantOperatingMode.ACTIVE) return@startListening

                if ((code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) &&
                    _runtimeState.value.isContinuousVoiceSession
                ) {
                    // Stay ready in Active mode without jarring red error loop
                    updateVisualState(AssistantVisualState.IDLE, "Active — Tap Mic to speak (or say \"ঘুমাও\")")
                } else {
                    updateVisualState(AssistantVisualState.ERROR, err, err)
                    scope.launch {
                        delay(2200)
                        if (_runtimeState.value.visualState == AssistantVisualState.ERROR) {
                            val next = if (_runtimeState.value.operatingMode == AssistantOperatingMode.ACTIVE) {
                                AssistantVisualState.IDLE to "Active — Tap Mic to speak"
                            } else {
                                AssistantVisualState.INACTIVE to "Inactive"
                            }
                            updateVisualState(next.first, next.second)
                        }
                    }
                }
            }
        )
    }

    fun stopListening() {
        pendingAutoListenJob?.cancel()
        speechRecognizerManager.stopListening()
        _runtimeState.value = _runtimeState.value.copy(isContinuousVoiceSession = false)
        if (_runtimeState.value.operatingMode == AssistantOperatingMode.ACTIVE) {
            updateVisualState(AssistantVisualState.IDLE, "Active — Ready")
        }
    }

    fun cancelGeneration() {
        pendingAutoListenJob?.cancel()
        generationJob?.cancel()
        generationJob = null
        ttsManager.stop()
        _runtimeState.value = _runtimeState.value.copy(isContinuousVoiceSession = false)
        if (_runtimeState.value.operatingMode == AssistantOperatingMode.ACTIVE) {
            updateVisualState(AssistantVisualState.IDLE, "Stopped")
        } else {
            updateVisualState(AssistantVisualState.INACTIVE, "Inactive")
        }
    }

    private fun handleVoiceHypotheses(hypotheses: List<String>) {
        if (_runtimeState.value.operatingMode == AssistantOperatingMode.INACTIVE) return
        val primary = hypotheses.firstOrNull().orEmpty()
        if (primary.isBlank()) return

        // 1. Check deactivation across all hypotheses
        if (hypotheses.any { DeactivationCommandMatcher.isDeactivationCommand(it) }) {
            _runtimeState.value = _runtimeState.value.copy(lastHeardText = primary)
            deactivateAssistant(speakConfirmation = true)
            return
        }

        // 2. Strip optional leading wake phrase & check local commands across all hypotheses
        scope.launch {
            val cleanedHypotheses = hypotheses.map { wakePhraseRepository.stripLeadingWakePhrase(it) }
            val bestDisplay = cleanedHypotheses.firstOrNull { it.isNotBlank() } ?: primary
            _runtimeState.value = _runtimeState.value.copy(lastHeardText = bestDisplay)

            for (candidate in cleanedHypotheses) {
                val cmd = PhoneCommandParser.parse(candidate)
                if (cmd !is ParsedDeviceCommand.None) {
                    executeParsedCommand(cmd)
                    return@launch
                }
            }

            // 3. Otherwise send to selected AI provider
            askAiProvider(promptText = bestDisplay, attachedImageUri = null)
        }
    }

    fun analyzeImageWithVoiceOrPrompt(imageUri: Uri, customQuestion: String? = null) {
        if (_runtimeState.value.operatingMode == AssistantOperatingMode.INACTIVE) {
            activateAssistant(customReply = null, startVoiceImmediately = false)
        }
        val prompt = customQuestion?.takeIf { it.isNotBlank() }
            ?: "Analyze this image clearly and describe what you see in the user's preferred language."
        _runtimeState.value = _runtimeState.value.copy(lastHeardText = prompt)
        askAiProvider(promptText = prompt, attachedImageUri = imageUri)
    }

    private fun askAiProvider(promptText: String, attachedImageUri: Uri?) {
        generationJob?.cancel()
        generationJob = scope.launch {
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
                    val errText = "Could not process selected image: ${err.localizedMessage}"
                    setReplyResult(errText, currentConfig.activeProvider.displayName, isError = true)
                    updateVisualState(AssistantVisualState.ERROR, errText, errText)
                    return@launch
                }
            }

            val result = aiProviderManager.generateReply(
                AiRequest(
                    userPrompt = promptText,
                    conversationHistory = sessionVoiceContext.takeLast(8),
                    config = currentConfig,
                    imageBase64 = encodedImageBase64,
                    imageMimeType = encodedMime
                )
            )

            when (result) {
                is AiResult.Success -> {
                    sessionVoiceContext.add(
                        MessageEntity(conversationId = 0L, sender = MessageSender.USER, content = promptText)
                    )
                    sessionVoiceContext.add(
                        MessageEntity(conversationId = 0L, sender = MessageSender.ASSISTANT, content = result.text)
                    )
                    setReplyResult(
                        text = result.text,
                        providerLabel = "${result.provider.displayName} • ${result.model}",
                        isError = false
                    )
                    speakAssistantReply(result.text, resumeListeningAfter = true)
                }
                is AiResult.Error -> {
                    setReplyResult(result.message, currentConfig.activeProvider.displayName, isError = true)
                    updateVisualState(AssistantVisualState.ERROR, result.message, result.message)
                }
            }
        }
    }

    private suspend fun executeParsedCommand(cmd: ParsedDeviceCommand) {
        when (cmd) {
            is ParsedDeviceCommand.ProhibitedRequest -> {
                setReplyResult(cmd.reason, "Safety Policy", isError = false)
                speakAssistantReply(cmd.reason, resumeListeningAfter = false)
            }
            is ParsedDeviceCommand.InstantLocalReply -> {
                setReplyResult(cmd.replyText, "On-Device", isError = false)
                speakAssistantReply(cmd.replyText, resumeListeningAfter = true)
            }
            is ParsedDeviceCommand.OpenApp -> {
                val outcome = appLauncher.launchAppByName(cmd.appName)
                setReplyResult(outcome.message, "App Control", isError = !outcome.launched)
                speakAssistantReply(outcome.message, resumeListeningAfter = false)
            }
            is ParsedDeviceCommand.OpenDeviceSettings -> {
                val (ok, msg) = deviceSettingsHelper.openSetting(cmd.target)
                setReplyResult(msg, "Device Settings", isError = !ok)
                speakAssistantReply(msg, resumeListeningAfter = false)
            }
            is ParsedDeviceCommand.OpenCamera -> {
                val msg = "Opening camera..."
                setReplyResult(msg, "Camera", isError = false)
                _uiEvents.emit(AssistantUiEvent.OpenCamera(cmd.startFront, cmd.videoMode))
                speakAssistantReply(msg, resumeListeningAfter = false)
            }
            is ParsedDeviceCommand.OpenGallery -> {
                val msg = "Opening photo picker..."
                setReplyResult(msg, "Gallery", isError = false)
                _uiEvents.emit(AssistantUiEvent.OpenGalleryPicker)
                speakAssistantReply(msg, resumeListeningAfter = false)
            }
            is ParsedDeviceCommand.SearchContacts -> {
                performContactSearch(cmd.query, platform = null, prefill = "")
            }
            is ParsedDeviceCommand.PrepareMessage -> {
                if (cmd.recipientQuery.isNotBlank() && PermissionUtils.hasContacts(context)) {
                    performContactSearch(cmd.recipientQuery, cmd.platform, cmd.messageBody)
                } else {
                    val draft = PendingMessageDraft(
                        platform = cmd.platform,
                        recipientName = cmd.recipientQuery.ifBlank { "Selected Recipient" },
                        phoneNumber = null,
                        messageBody = cmd.messageBody
                    )
                    val msg = "Please confirm the recipient and message before opening ${cmd.platform.label}."
                    setReplyResult(msg, cmd.platform.label, isError = false)
                    _uiEvents.emit(AssistantUiEvent.ShowMessageConfirmation(draft))
                    speakAssistantReply(msg, resumeListeningAfter = false)
                }
            }
            is ParsedDeviceCommand.SystemAction -> {
                handleControlOutcome("Device Control", deviceControlManager.executeSystemAction(cmd.action))
            }
            is ParsedDeviceCommand.SetAlarm -> {
                handleControlOutcome("Alarm", deviceControlManager.setAlarm(cmd.hour, cmd.minute, cmd.label))
            }
            is ParsedDeviceCommand.SetTimer -> {
                handleControlOutcome("Timer", deviceControlManager.setTimer(cmd.seconds, cmd.label))
            }
            is ParsedDeviceCommand.MakeCall -> {
                performVoiceCall(cmd.target)
            }
            ParsedDeviceCommand.None -> Unit
        }
    }

    private suspend fun handleControlOutcome(providerLabel: String, outcome: ControlOutcome) {
        when (outcome) {
            is ControlOutcome.Executed -> {
                setReplyResult(outcome.message, providerLabel, isError = false)
                speakAssistantReply(outcome.message, resumeListeningAfter = outcome.resumeListening)
            }
            is ControlOutcome.NeedsPermission -> {
                setReplyResult(outcome.message, "Permission Required", isError = false)
                _uiEvents.emit(AssistantUiEvent.OpenPermissionIntent(outcome.settingsIntent, outcome.message))
                speakAssistantReply(outcome.message, resumeListeningAfter = false)
            }
            is ControlOutcome.Failed -> {
                setReplyResult(outcome.message, providerLabel, isError = true)
                speakAssistantReply(outcome.message, resumeListeningAfter = false)
            }
        }
    }

    private suspend fun performVoiceCall(target: String) {
        val digitsOnly = target.filter { it.isDigit() || it == '+' }
        if (digitsOnly.length >= 3 && digitsOnly.count { it.isDigit() } >= 3 && target.none { it.isLetter() }) {
            handleControlOutcome("Phone Call", deviceControlManager.placeDirectCall(digitsOnly))
            return
        }
        if (!PermissionUtils.hasContacts(context)) {
            val msg = "Contacts permission is needed to find \"$target\" for calling."
            setReplyResult(msg, "Phone Call", isError = false)
            _uiEvents.emit(AssistantUiEvent.RequestContactsPermission)
            speakAssistantReply(msg, resumeListeningAfter = false)
            return
        }
        val res = contactsManager.searchContacts(target)
        res.onSuccess { list ->
            when {
                list.isEmpty() -> {
                    val msg = "No contact found matching \"$target\"."
                    setReplyResult(msg, "Phone Call", isError = false)
                    speakAssistantReply(msg, resumeListeningAfter = false)
                }
                list.size == 1 -> {
                    val c = list.first()
                    handleControlOutcome("Phone Call", deviceControlManager.placeDirectCall(c.phoneNumber, c.displayName))
                }
                else -> {
                    val exact = list.firstOrNull { it.displayName.equals(target, ignoreCase = true) }
                    if (exact != null) {
                        handleControlOutcome("Phone Call", deviceControlManager.placeDirectCall(exact.phoneNumber, exact.displayName))
                    } else {
                        val msg = "Found ${list.size} contacts matching \"$target\". Please choose one."
                        setReplyResult(msg, "Phone Call", isError = false)
                        _uiEvents.emit(AssistantUiEvent.ShowContactPicker(list, null, ""))
                        speakAssistantReply(msg, resumeListeningAfter = false)
                    }
                }
            }
        }.onFailure { err ->
            val msg = err.localizedMessage ?: "Failed to search contacts."
            setReplyResult(msg, "Phone Call", isError = true)
            speakAssistantReply(msg, resumeListeningAfter = false)
        }
    }

    fun triggerContactSearchFromUi(query: String) {
        scope.launch {
            performContactSearch(query, null, "")
        }
    }

    private suspend fun performContactSearch(
        query: String,
        platform: MessagingPlatform?,
        prefill: String
    ) {
        if (!PermissionUtils.hasContacts(context)) {
            val msg = "Contacts permission is needed to search phone contacts."
            setReplyResult(msg, "Contacts", isError = false)
            _uiEvents.emit(AssistantUiEvent.RequestContactsPermission)
            return
        }

        val res = contactsManager.searchContacts(query)
        res.onSuccess { list ->
            if (list.isEmpty()) {
                val msg = "No contacts found matching \"$query\"."
                setReplyResult(msg, "Contacts", isError = false)
                speakAssistantReply(msg, resumeListeningAfter = false)
            } else {
                val msg = "Found ${list.size} matching contact(s). Please select one."
                setReplyResult(msg, "Contacts", isError = false)
                _uiEvents.emit(AssistantUiEvent.ShowContactPicker(list, platform, prefill))
                speakAssistantReply(msg, resumeListeningAfter = false)
            }
        }.onFailure { err ->
            val msg = err.localizedMessage ?: "Failed to read contacts."
            setReplyResult(msg, "Contacts", isError = true)
            updateVisualState(AssistantVisualState.ERROR, msg, msg)
        }
    }

    fun confirmAndSendExternalMessage(draft: PendingMessageDraft) {
        scope.launch {
            val (ok, info) = messagingHelper.launchPreparedMessage(draft)
            setReplyResult(info, draft.platform.label, isError = !ok)
            _uiEvents.emit(AssistantUiEvent.ShowSnackbar(info))
        }
    }

    fun testWakeReply(replyText: String) {
        ttsManager.speak(
            text = replyText,
            voiceSettings = currentConfig.voiceSettings,
            language = currentConfig.language
        )
    }

    private fun speakAssistantReply(replyText: String, resumeListeningAfter: Boolean) {
        if (!currentConfig.voiceSettings.spokenRepliesEnabled || !ttsManager.isAvailable.value) {
            if (_runtimeState.value.operatingMode == AssistantOperatingMode.ACTIVE) {
                if (resumeListeningAfter && _runtimeState.value.isContinuousVoiceSession) {
                    scheduleAutoListen(delayMs = 400L)
                } else {
                    updateVisualState(AssistantVisualState.IDLE, "Active — Ready")
                }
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
                if (resumeListeningAfter && _runtimeState.value.isContinuousVoiceSession) {
                    scheduleAutoListen(delayMs = 450L)
                } else {
                    updateVisualState(AssistantVisualState.IDLE, "Active — Tap Mic to speak")
                }
            } else {
                updateVisualState(AssistantVisualState.INACTIVE, "Inactive")
            }
        }
    }

    private fun scheduleAutoListen(delayMs: Long) {
        pendingAutoListenJob?.cancel()
        pendingAutoListenJob = scope.launch {
            delay(delayMs)
            if (_runtimeState.value.operatingMode == AssistantOperatingMode.ACTIVE &&
                _runtimeState.value.isContinuousVoiceSession
            ) {
                startCommandListening()
            }
        }
    }

    private fun setReplyResult(text: String, providerLabel: String, isError: Boolean) {
        _runtimeState.value = _runtimeState.value.copy(
            lastReplyText = text,
            lastReplyProvider = providerLabel,
            lastReplyIsError = isError
        )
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
}
