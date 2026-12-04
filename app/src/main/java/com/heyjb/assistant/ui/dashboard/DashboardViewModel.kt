package com.heyjb.assistant.ui.dashboard

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.HeyJbApplication
import com.heyjb.assistant.database.entity.ConversationEntity
import com.heyjb.assistant.database.entity.MessageEntity
import com.heyjb.assistant.domain.model.AiProviderType
import com.heyjb.assistant.domain.model.AssistantConfigSnapshot
import com.heyjb.assistant.domain.model.AssistantOperatingMode
import com.heyjb.assistant.domain.model.ProviderCredentialStatus
import com.heyjb.assistant.service.AssistantRuntimeState
import com.heyjb.assistant.service.AssistantUiEvent
import com.heyjb.assistant.service.HeyJbForegroundService
import com.heyjb.assistant.speech.SpeechRecognitionState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as HeyJbApplication).container
    private val coordinator = container.assistantCoordinator
    private val chatRepository = container.chatRepository
    private val settingsRepository = container.settingsRepository

    val runtimeState: StateFlow<AssistantRuntimeState> = coordinator.runtimeState
    val speechState: StateFlow<SpeechRecognitionState> = container.speechRecognizerManager.state
    val uiEvents = coordinator.uiEvents

    val config: StateFlow<AssistantConfigSnapshot> = settingsRepository.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AssistantConfigSnapshot())

    val providerStatuses: StateFlow<List<ProviderCredentialStatus>> = settingsRepository.providerStatusesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val conversations: StateFlow<List<ConversationEntity>> = chatRepository.observeConversations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val messages: StateFlow<List<MessageEntity>> = runtimeState
        .map { it.activeConversationId }
        .distinctUntilChanged()
        .flatMapLatest { convId ->
            if (convId > 0L) chatRepository.observeMessages(convId) else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _attachedImageUri = MutableStateFlow<Uri?>(null)
    val attachedImageUri: StateFlow<Uri?> = _attachedImageUri.asStateFlow()

    fun updateInputText(text: String) {
        _inputText.value = text
    }

    fun attachImage(uri: Uri?) {
        _attachedImageUri.value = uri
    }

    fun sendCurrentInput() {
        val text = _inputText.value
        val img = _attachedImageUri.value
        if (text.isBlank() && img == null) return
        _inputText.value = ""
        _attachedImageUri.value = null
        coordinator.submitUserInput(text = text, attachedImageUri = img, isFromVoice = false)
    }

    fun retryPrompt(promptText: String) {
        coordinator.retryMessage(promptText)
    }

    fun toggleAssistantMode() {
        if (runtimeState.value.operatingMode == AssistantOperatingMode.ACTIVE) {
            coordinator.deactivateAssistant(speakConfirmation = true)
        } else {
            coordinator.activateManually(startListeningNow = false)
        }
    }

    fun toggleMicrophone() {
        val state = runtimeState.value
        if (speechState.value.isListening) {
            coordinator.stopListening()
        } else if (state.operatingMode == AssistantOperatingMode.INACTIVE) {
            coordinator.activateManually(startListeningNow = true)
        } else {
            coordinator.startCommandListening()
        }
    }

    fun stopGenerationOrSpeech() {
        coordinator.cancelGeneration()
    }

    fun startNewConversation() {
        coordinator.selectOrCreateConversation(null)
    }

    fun selectConversation(id: Long) {
        coordinator.selectOrCreateConversation(id)
    }

    fun selectProvider(provider: AiProviderType) {
        viewModelScope.launch {
            settingsRepository.setActiveProvider(provider)
        }
    }

    fun toggleForegroundService() {
        val ctx = getApplication<Application>()
        if (runtimeState.value.isServiceRunning) {
            HeyJbForegroundService.stop(ctx)
        } else {
            HeyJbForegroundService.start(ctx)
        }
    }

    fun searchContacts(query: String) {
        coordinator.triggerContactSearchFromUi(query)
    }

    fun confirmSendExternalMessage(draft: com.heyjb.assistant.domain.model.PendingMessageDraft) {
        coordinator.confirmAndSendExternalMessage(draft)
    }
}
