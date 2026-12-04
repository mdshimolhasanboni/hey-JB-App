package com.heyjb.assistant.data.repository

import com.heyjb.assistant.data.preferences.AppPreferences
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
import kotlinx.coroutines.flow.Flow

class SettingsRepository(private val preferences: AppPreferences) {
    val configFlow: Flow<AssistantConfigSnapshot> = preferences.configFlow
    val providerStatusesFlow: Flow<List<ProviderCredentialStatus>> = preferences.providerStatusesFlow

    suspend fun getDecryptedApiKey(provider: AiProviderType) = preferences.getDecryptedApiKey(provider)
    suspend fun getModelFor(provider: AiProviderType) = preferences.getModelFor(provider)
    suspend fun getBaseUrlFor(provider: AiProviderType) = preferences.getBaseUrlFor(provider)

    suspend fun saveApiKey(provider: AiProviderType, key: String) = preferences.saveApiKey(provider, key)
    suspend fun deleteApiKey(provider: AiProviderType) = preferences.deleteApiKey(provider)
    suspend fun deleteAllApiKeys() = preferences.deleteAllApiKeys()
    suspend fun setProviderModel(provider: AiProviderType, model: String) = preferences.setProviderModel(provider, model)
    suspend fun setProviderBaseUrl(provider: AiProviderType, url: String) = preferences.setProviderBaseUrl(provider, url)
    suspend fun setActiveProvider(provider: AiProviderType) = preferences.setActiveProvider(provider)
    suspend fun setAssistantName(name: String) = preferences.setAssistantName(name)
    suspend fun setThemeMode(mode: AppThemeMode) = preferences.setThemeMode(mode)
    suspend fun setLanguage(language: AppLanguage) = preferences.setLanguage(language)
    suspend fun setResponseStyle(style: ResponseStyle) = preferences.setResponseStyle(style)
    suspend fun setPersonality(preset: PersonalityPreset, custom: String? = null) = preferences.setPersonality(preset, custom)
    suspend fun setWakeEngineMode(mode: WakeEngineMode) = preferences.setWakeEngineMode(mode)
    suspend fun setStartActiveOnLaunch(enabled: Boolean) = preferences.setStartActiveOnLaunch(enabled)
    suspend fun updateVoiceSettings(voice: VoiceSettings) = preferences.updateVoiceSettings(voice)
    suspend fun updateBubbleSettings(bubble: BubbleSettings) = preferences.updateBubbleSettings(bubble)
}
