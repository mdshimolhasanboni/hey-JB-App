package com.heyjb.assistant.ai

import com.heyjb.assistant.data.repository.SettingsRepository
import com.heyjb.assistant.domain.model.AiProviderType
import com.heyjb.assistant.utils.NetworkMonitor
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AiProviderManager(
    private val settingsRepository: SettingsRepository,
    private val networkMonitor: NetworkMonitor
) {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val geminiService = GeminiAiService(httpClient)
    private val openAiService = OpenAiCompatibleService(AiProviderType.OPENAI, httpClient)
    private val deepSeekService = OpenAiCompatibleService(AiProviderType.DEEPSEEK, httpClient)
    private val customService = OpenAiCompatibleService(AiProviderType.CUSTOM_OPENAI, httpClient)

    private fun serviceFor(provider: AiProviderType): AiService = when (provider) {
        AiProviderType.GEMINI -> geminiService
        AiProviderType.OPENAI -> openAiService
        AiProviderType.DEEPSEEK -> deepSeekService
        AiProviderType.CUSTOM_OPENAI -> customService
    }

    suspend fun generateReply(request: AiRequest): AiResult {
        if (!networkMonitor.isCurrentlyOnline()) {
            return AiResult.Error(
                message = "No internet connection. Offline mode supports app launching, local settings, and saved chat history, while cloud AI providers require internet.",
                isOffline = true
            )
        }

        val provider = request.config.activeProvider
        val apiKey = settingsRepository.getDecryptedApiKey(provider)
        val model = settingsRepository.getModelFor(provider)
        val baseUrl = settingsRepository.getBaseUrlFor(provider)

        return serviceFor(provider).generateReply(
            request = request,
            apiKey = apiKey,
            model = model,
            baseUrl = baseUrl
        )
    }

    suspend fun testProviderConnection(
        provider: AiProviderType,
        overrideKey: String? = null,
        overrideModel: String? = null,
        overrideBaseUrl: String? = null
    ): AiResult {
        if (!networkMonitor.isCurrentlyOnline()) {
            return AiResult.Error(
                message = "Internet connection required to test ${provider.displayName}.",
                isOffline = true
            )
        }
        val apiKey = overrideKey?.takeIf { it.isNotBlank() } ?: settingsRepository.getDecryptedApiKey(provider)
        val model = overrideModel?.takeIf { it.isNotBlank() } ?: settingsRepository.getModelFor(provider)
        val baseUrl = overrideBaseUrl?.takeIf { it.isNotBlank() } ?: settingsRepository.getBaseUrlFor(provider)
        return serviceFor(provider).testConnection(apiKey, model, baseUrl)
    }
}
