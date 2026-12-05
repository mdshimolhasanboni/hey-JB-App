package com.heyjb.assistant.ui.dashboard

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.HeyJbApplication
import com.heyjb.assistant.domain.model.AiProviderType
import com.heyjb.assistant.domain.model.AssistantConfigSnapshot
import com.heyjb.assistant.domain.model.AssistantOperatingMode
import com.heyjb.assistant.domain.model.PendingMessageDraft
import com.heyjb.assistant.domain.model.ProviderCredentialStatus
import com.heyjb.assistant.service.AssistantRuntimeState
import com.heyjb.assistant.service.HeyJbForegroundService
import com.heyjb.assistant.speech.SpeechRecognitionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as HeyJbApplication).container
    private val coordinator = container.assistantCoordinator
    private val settingsRepository = container.settingsRepository

    val runtimeState: StateFlow<AssistantRuntimeState> = coordinator.runtimeState
    val speechState: StateFlow<SpeechRecognitionState> = container.speechRecognizerManager.state
    val uiEvents = coordinator.uiEvents

    val config: StateFlow<AssistantConfigSnapshot> = settingsRepository.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AssistantConfigSnapshot())

    val providerStatuses: StateFlow<List<ProviderCredentialStatus>> = settingsRepository.providerStatusesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedImageUri = MutableStateFlow<Uri?>(null)
    val selectedImageUri: StateFlow<Uri?> = _selectedImageUri.asStateFlow()

    fun attachImageForVoiceAnalysis(uri: Uri?) {
        _selectedImageUri.value = uri
    }

    fun analyzeSelectedImage() {
        val uri = _selectedImageUri.value ?: return
        _selectedImageUri.value = null
        coordinator.analyzeImageWithVoiceOrPrompt(uri)
    }

    fun onMicrophonePermissionGranted() {
        coordinator.onPermissionGrantedRefresh()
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

    fun confirmSendExternalMessage(draft: PendingMessageDraft) {
        coordinator.confirmAndSendExternalMessage(draft)
    }
}
