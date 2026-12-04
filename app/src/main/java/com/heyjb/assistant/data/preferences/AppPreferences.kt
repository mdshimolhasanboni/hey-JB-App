package com.heyjb.assistant.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.heyjb.assistant.domain.model.AiProviderType
import com.heyjb.assistant.domain.model.AppLanguage
import com.heyjb.assistant.domain.model.AppThemeMode
import com.heyjb.assistant.domain.model.AssistantConfigSnapshot
import com.heyjb.assistant.domain.model.BubbleAppearance
import com.heyjb.assistant.domain.model.BubbleSettings
import com.heyjb.assistant.domain.model.PersonalityPreset
import com.heyjb.assistant.domain.model.ProviderCredentialStatus
import com.heyjb.assistant.domain.model.ResponseStyle
import com.heyjb.assistant.domain.model.VoiceSettings
import com.heyjb.assistant.domain.model.WakeEngineMode
import com.heyjb.assistant.security.CryptoManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.heyJbDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "hey_jb_preferences"
)

class AppPreferences(
    private val context: Context,
    private val cryptoManager: CryptoManager
) {
    private object Keys {
        val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val RESPONSE_STYLE = stringPreferencesKey("response_style")
        val PERSONALITY_PRESET = stringPreferencesKey("personality_preset")
        val CUSTOM_PERSONALITY = stringPreferencesKey("custom_personality")
        val ACTIVE_PROVIDER = stringPreferencesKey("active_provider")
        val START_ACTIVE_ON_LAUNCH = booleanPreferencesKey("start_active_on_launch")
        val WAKE_ENGINE_MODE = stringPreferencesKey("wake_engine_mode")

        val PREFER_FEMALE_VOICE = booleanPreferencesKey("prefer_female_voice")
        val SELECTED_VOICE_NAME = stringPreferencesKey("selected_voice_name")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val SPOKEN_REPLIES_ENABLED = booleanPreferencesKey("spoken_replies_enabled")

        val BUBBLE_ENABLED = booleanPreferencesKey("bubble_enabled")
        val BUBBLE_APPEARANCE = stringPreferencesKey("bubble_appearance")
        val LAST_CONVERSATION_ID = stringPreferencesKey("last_conversation_id")

        fun apiKeyFor(provider: AiProviderType) =
            stringPreferencesKey("enc_api_key_${provider.name}")

        fun modelFor(provider: AiProviderType) =
            stringPreferencesKey("model_${provider.name}")

        fun baseUrlFor(provider: AiProviderType) =
            stringPreferencesKey("base_url_${provider.name}")
    }

    val configFlow: Flow<AssistantConfigSnapshot> = context.heyJbDataStore.data.map { prefs ->
        AssistantConfigSnapshot(
            assistantName = prefs[Keys.ASSISTANT_NAME] ?: "Hey JB",
            themeMode = enumOrDefault(prefs[Keys.THEME_MODE], AppThemeMode.MIDNIGHT_NAVY),
            language = enumOrDefault(prefs[Keys.LANGUAGE], AppLanguage.AUTO_MIXED),
            responseStyle = enumOrDefault(prefs[Keys.RESPONSE_STYLE], ResponseStyle.BALANCED),
            personalityPreset = enumOrDefault(prefs[Keys.PERSONALITY_PRESET], PersonalityPreset.FRIENDLY),
            customPersonalityInstruction = prefs[Keys.CUSTOM_PERSONALITY] ?: "",
            activeProvider = enumOrDefault(prefs[Keys.ACTIVE_PROVIDER], AiProviderType.GEMINI),
            startActiveOnLaunch = prefs[Keys.START_ACTIVE_ON_LAUNCH] ?: false,
            wakeEngineMode = enumOrDefault(prefs[Keys.WAKE_ENGINE_MODE], WakeEngineMode.VAD_FOREGROUND),
            voiceSettings = VoiceSettings(
                preferFemaleVoice = prefs[Keys.PREFER_FEMALE_VOICE] ?: true,
                selectedVoiceName = prefs[Keys.SELECTED_VOICE_NAME] ?: "",
                speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
                speechPitch = prefs[Keys.SPEECH_PITCH] ?: 1.08f,
                spokenRepliesEnabled = prefs[Keys.SPOKEN_REPLIES_ENABLED] ?: true
            ),
            bubbleSettings = BubbleSettings(
                enabled = prefs[Keys.BUBBLE_ENABLED] ?: true,
                appearance = enumOrDefault(prefs[Keys.BUBBLE_APPEARANCE], BubbleAppearance.ORB_GLOW)
            )
        )
    }

    val providerStatusesFlow: Flow<List<ProviderCredentialStatus>> =
        context.heyJbDataStore.data.map { prefs ->
            AiProviderType.entries.map { provider ->
                val encrypted = prefs[Keys.apiKeyFor(provider)].orEmpty()
                val decrypted = cryptoManager.decrypt(encrypted)
                ProviderCredentialStatus(
                    provider = provider,
                    hasApiKey = decrypted.isNotBlank(),
                    maskedKey = cryptoManager.maskApiKey(decrypted),
                    selectedModel = resolveStoredModel(provider, prefs[Keys.modelFor(provider)]),
                    customBaseUrl = prefs[Keys.baseUrlFor(provider)] ?: provider.defaultBaseUrl
                )
            }
        }

    private fun resolveStoredModel(provider: AiProviderType, stored: String?): String {
        val raw = stored?.trim().orEmpty()
        if (raw.isBlank()) return provider.defaultModel
        if (provider == AiProviderType.GEMINI && raw in RETIRED_GEMINI_MODELS) {
            return provider.defaultModel
        }
        return raw
    }

    suspend fun getDecryptedApiKey(provider: AiProviderType): String {
        val prefs = context.heyJbDataStore.data.first()
        val encrypted = prefs[Keys.apiKeyFor(provider)].orEmpty()
        return cryptoManager.decrypt(encrypted)
    }

    suspend fun getModelFor(provider: AiProviderType): String {
        val prefs = context.heyJbDataStore.data.first()
        return resolveStoredModel(provider, prefs[Keys.modelFor(provider)])
    }

    suspend fun getBaseUrlFor(provider: AiProviderType): String {
        val prefs = context.heyJbDataStore.data.first()
        return prefs[Keys.baseUrlFor(provider)]?.takeIf { it.isNotBlank() } ?: provider.defaultBaseUrl
    }

    suspend fun saveApiKey(provider: AiProviderType, plainApiKey: String) {
        val trimmed = plainApiKey.trim()
        val encrypted = if (trimmed.isNotEmpty()) cryptoManager.encrypt(trimmed) else ""
        context.heyJbDataStore.edit { prefs ->
            prefs[Keys.apiKeyFor(provider)] = encrypted
        }
    }

    suspend fun deleteApiKey(provider: AiProviderType) {
        context.heyJbDataStore.edit { prefs ->
            prefs.remove(Keys.apiKeyFor(provider))
        }
    }

    suspend fun deleteAllApiKeys() {
        context.heyJbDataStore.edit { prefs ->
            AiProviderType.entries.forEach { provider ->
                prefs.remove(Keys.apiKeyFor(provider))
            }
        }
    }

    suspend fun setProviderModel(provider: AiProviderType, model: String) {
        context.heyJbDataStore.edit { prefs ->
            prefs[Keys.modelFor(provider)] = model.trim()
        }
    }

    suspend fun setProviderBaseUrl(provider: AiProviderType, baseUrl: String) {
        context.heyJbDataStore.edit { prefs ->
            prefs[Keys.baseUrlFor(provider)] = baseUrl.trim().trimEnd('/')
        }
    }

    suspend fun setActiveProvider(provider: AiProviderType) {
        context.heyJbDataStore.edit { it[Keys.ACTIVE_PROVIDER] = provider.name }
    }

    suspend fun setAssistantName(name: String) {
        val clean = name.trim().ifBlank { "Hey JB" }
        context.heyJbDataStore.edit { it[Keys.ASSISTANT_NAME] = clean }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.heyJbDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.heyJbDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setResponseStyle(style: ResponseStyle) {
        context.heyJbDataStore.edit { it[Keys.RESPONSE_STYLE] = style.name }
    }

    suspend fun setPersonality(preset: PersonalityPreset, customInstruction: String? = null) {
        context.heyJbDataStore.edit { prefs ->
            prefs[Keys.PERSONALITY_PRESET] = preset.name
            if (customInstruction != null) {
                prefs[Keys.CUSTOM_PERSONALITY] = customInstruction
            }
        }
    }

    suspend fun setWakeEngineMode(mode: WakeEngineMode) {
        context.heyJbDataStore.edit { it[Keys.WAKE_ENGINE_MODE] = mode.name }
    }

    suspend fun setStartActiveOnLaunch(enabled: Boolean) {
        context.heyJbDataStore.edit { it[Keys.START_ACTIVE_ON_LAUNCH] = enabled }
    }

    suspend fun updateVoiceSettings(update: VoiceSettings) {
        context.heyJbDataStore.edit { prefs ->
            prefs[Keys.PREFER_FEMALE_VOICE] = update.preferFemaleVoice
            prefs[Keys.SELECTED_VOICE_NAME] = update.selectedVoiceName
            prefs[Keys.SPEECH_RATE] = update.speechRate.coerceIn(0.5f, 2.0f)
            prefs[Keys.SPEECH_PITCH] = update.speechPitch.coerceIn(0.5f, 2.0f)
            prefs[Keys.SPOKEN_REPLIES_ENABLED] = update.spokenRepliesEnabled
        }
    }

    suspend fun updateBubbleSettings(update: BubbleSettings) {
        context.heyJbDataStore.edit { prefs ->
            prefs[Keys.BUBBLE_ENABLED] = update.enabled
            prefs[Keys.BUBBLE_APPEARANCE] = update.appearance.name
        }
    }

    suspend fun getLastConversationId(): Long? {
        val prefs = context.heyJbDataStore.data.first()
        return prefs[Keys.LAST_CONVERSATION_ID]?.toLongOrNull()
    }

    suspend fun setLastConversationId(id: Long?) {
        context.heyJbDataStore.edit { prefs ->
            if (id == null) prefs.remove(Keys.LAST_CONVERSATION_ID)
            else prefs[Keys.LAST_CONVERSATION_ID] = id.toString()
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw.isNullOrBlank()) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }

    companion object {
        private val RETIRED_GEMINI_MODELS = setOf(
            "gemini-2.5-flash",
            "gemini-2.5-pro",
            "gemini-2.0-flash",
            "models/gemini-2.5-flash",
            "models/gemini-2.5-pro",
            "models/gemini-2.0-flash"
        )
    }
}
