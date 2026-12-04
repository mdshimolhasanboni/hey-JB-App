package com.heyjb.assistant.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.HeyJbApplication
import com.heyjb.assistant.ai.AiResult
import com.heyjb.assistant.database.entity.WakePhraseEntity
import com.heyjb.assistant.domain.model.AiProviderType
import com.heyjb.assistant.domain.model.AppLanguage
import com.heyjb.assistant.domain.model.AppThemeMode
import com.heyjb.assistant.domain.model.AssistantConfigSnapshot
import com.heyjb.assistant.domain.model.BubbleSettings
import com.heyjb.assistant.domain.model.PersonalityPreset
import com.heyjb.assistant.domain.model.ProviderCredentialStatus
import com.heyjb.assistant.domain.model.ResponseStyle
import com.heyjb.assistant.domain.model.VoiceSettings
import com.heyjb.assistant.domain.model.WakeEngineMode
import com.heyjb.assistant.service.AssistantRuntimeState
import com.heyjb.assistant.service.HeyJbForegroundService
import com.heyjb.assistant.speech.InstalledVoiceInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProviderTestState(
    val isTesting: Boolean = false,
    val statusMessage: String? = null,
    val isSuccess: Boolean = false
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as HeyJbApplication).container
    private val settingsRepo = container.settingsRepository
    private val wakeRepo = container.wakePhraseRepository
    private val chatRepo = container.chatRepository
    private val coordinator = container.assistantCoordinator
    private val aiManager = container.aiProviderManager
    private val ttsManager = container.ttsManager

    val config: StateFlow<AssistantConfigSnapshot> = settingsRepo.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AssistantConfigSnapshot())

    val providerStatuses: StateFlow<List<ProviderCredentialStatus>> = settingsRepo.providerStatusesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val wakePhrases: StateFlow<List<WakePhraseEntity>> = wakeRepo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val runtimeState: StateFlow<AssistantRuntimeState> = coordinator.runtimeState

    val availableVoices: StateFlow<List<InstalledVoiceInfo>> = ttsManager.availableVoices
    val isSpeaking: StateFlow<Boolean> = ttsManager.isSpeaking
    val isPaused: StateFlow<Boolean> = ttsManager.isPaused
    val bengaliFemaleAvailable: StateFlow<Boolean> = ttsManager.bengaliFemaleVoiceAvailable
    val bengaliAnyAvailable: StateFlow<Boolean> = ttsManager.bengaliAnyVoiceAvailable
    val ttsAvailable: StateFlow<Boolean> = ttsManager.isAvailable

    private val _providerTests = MutableStateFlow<Map<AiProviderType, ProviderTestState>>(emptyMap())
    val providerTests: StateFlow<Map<AiProviderType, ProviderTestState>> = _providerTests.asStateFlow()

    init {
        viewModelScope.launch {
            wakeRepo.ensureSeeded()
            ttsManager.refreshVoices()
        }
    }

    // General
    fun setAssistantName(name: String) = viewModelScope.launch { settingsRepo.setAssistantName(name) }
    fun setThemeMode(mode: AppThemeMode) = viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    fun setLanguage(lang: AppLanguage) = viewModelScope.launch { settingsRepo.setLanguage(lang) }
    fun setResponseStyle(style: ResponseStyle) = viewModelScope.launch { settingsRepo.setResponseStyle(style) }
    fun setStartActiveOnLaunch(enabled: Boolean) = viewModelScope.launch { settingsRepo.setStartActiveOnLaunch(enabled) }

    // Personality
    fun setPersonality(preset: PersonalityPreset, customInstruction: String? = null) =
        viewModelScope.launch { settingsRepo.setPersonality(preset, customInstruction) }

    // Wake Phrases
    fun setWakeEngineMode(mode: WakeEngineMode) = viewModelScope.launch { settingsRepo.setWakeEngineMode(mode) }
    fun addWakePhrase(phrase: String, reply: String) = viewModelScope.launch { wakeRepo.addPhrase(phrase, reply) }
    fun updateWakePhrase(entity: WakePhraseEntity) = viewModelScope.launch { wakeRepo.updatePhrase(entity) }
    fun toggleWakePhrase(entity: WakePhraseEntity, enabled: Boolean) = viewModelScope.launch { wakeRepo.setEnabled(entity, enabled) }
    fun deleteCustomWakePhrase(entity: WakePhraseEntity) = viewModelScope.launch { wakeRepo.deleteCustomPhrase(entity) }
    fun testWakePhraseReply(reply: String) = coordinator.testWakeReply(reply)

    // Voice / TTS
    fun updateVoiceSettings(voice: VoiceSettings) = viewModelScope.launch { settingsRepo.updateVoiceSettings(voice) }
    fun testTtsVoice(voiceSettings: VoiceSettings, language: AppLanguage) {
        val sample = when (language) {
            AppLanguage.ENGLISH -> "Hello boss, this is Hey JB testing my voice speed and pitch."
            else -> "হ্যালো বস, আমি Hey JB। আমার বাংলা ও ইংরেজি ভয়েস সেটিংস ঠিক আছে।"
        }
        ttsManager.speak(sample, voiceSettings.copy(spokenRepliesEnabled = true), language)
    }
    fun pauseTts() = ttsManager.pause()
    fun resumeTts() = ttsManager.resume()
    fun stopTts() = ttsManager.stop()
    fun refreshVoices() = ttsManager.refreshVoices()

    // AI Providers
    fun setActiveProvider(provider: AiProviderType) = viewModelScope.launch { settingsRepo.setActiveProvider(provider) }
    fun saveApiKey(provider: AiProviderType, key: String) = viewModelScope.launch { settingsRepo.saveApiKey(provider, key) }
    fun deleteApiKey(provider: AiProviderType) = viewModelScope.launch {
        settingsRepo.deleteApiKey(provider)
        _providerTests.value = _providerTests.value - provider
    }
    fun setProviderModel(provider: AiProviderType, model: String) = viewModelScope.launch { settingsRepo.setProviderModel(provider, model) }
    fun setProviderBaseUrl(provider: AiProviderType, baseUrl: String) = viewModelScope.launch { settingsRepo.setProviderBaseUrl(provider, baseUrl) }

    fun testProviderConnection(provider: AiProviderType) {
        viewModelScope.launch {
            _providerTests.value = _providerTests.value + (
                provider to ProviderTestState(isTesting = true, statusMessage = "Testing connection...")
            )
            val result = aiManager.testProviderConnection(provider)
            val updated = when (result) {
                is AiResult.Success -> {
                    if (result.model != settingsRepo.getModelFor(provider)) {
                        settingsRepo.setProviderModel(provider, result.model)
                    }
                    ProviderTestState(
                        isTesting = false,
                        statusMessage = "Connected (${result.model})",
                        isSuccess = true
                    )
                }
                is AiResult.Error -> ProviderTestState(
                    isTesting = false,
                    statusMessage = result.message,
                    isSuccess = false
                )
            }
            _providerTests.value = _providerTests.value + (provider to updated)
        }
    }

    // Bubble & Service
    fun updateBubbleSettings(bubble: BubbleSettings) = viewModelScope.launch { settingsRepo.updateBubbleSettings(bubble) }
    fun startForegroundService() = HeyJbForegroundService.start(getApplication())
    fun stopForegroundService() = HeyJbForegroundService.stop(getApplication())

    // Privacy
    fun clearAllHistory() = viewModelScope.launch { chatRepo.clearAllHistory() }
    fun deleteAllApiKeys() = viewModelScope.launch {
        settingsRepo.deleteAllApiKeys()
        _providerTests.value = emptyMap()
    }
}
