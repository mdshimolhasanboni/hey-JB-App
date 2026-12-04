package com.heyjb.assistant.ai

import com.heyjb.assistant.database.entity.MessageEntity
import com.heyjb.assistant.database.entity.MessageSender
import com.heyjb.assistant.domain.model.AiProviderType
import com.heyjb.assistant.domain.model.AppLanguage
import com.heyjb.assistant.domain.model.AssistantConfigSnapshot
import com.heyjb.assistant.domain.model.PersonalityPreset

data class AiRequest(
    val userPrompt: String,
    val conversationHistory: List<MessageEntity>,
    val config: AssistantConfigSnapshot,
    val imageBase64: String? = null,
    val imageMimeType: String? = null
)

sealed class AiResult {
    data class Success(
        val text: String,
        val provider: AiProviderType,
        val model: String
    ) : AiResult()

    data class Error(
        val message: String,
        val isAuthError: Boolean = false,
        val isRateLimit: Boolean = false,
        val isTimeout: Boolean = false,
        val isOffline: Boolean = false
    ) : AiResult()
}

interface AiService {
    suspend fun generateReply(
        request: AiRequest,
        apiKey: String,
        model: String,
        baseUrl: String
    ): AiResult

    suspend fun testConnection(
        apiKey: String,
        model: String,
        baseUrl: String
    ): AiResult
}

object SystemPromptBuilder {
    fun build(config: AssistantConfigSnapshot): String {
        val personalityText = when (config.personalityPreset) {
            PersonalityPreset.CUSTOM -> config.customPersonalityInstruction.ifBlank {
                PersonalityPreset.FRIENDLY.systemPrompt
            }
            else -> {
                val extra = config.customPersonalityInstruction.trim()
                if (extra.isNotEmpty()) "${config.personalityPreset.systemPrompt}\nAdditional user instruction: $extra"
                else config.personalityPreset.systemPrompt
            }
        }

        val languageInstruction = when (config.language) {
            AppLanguage.BENGALI -> "Respond primarily in natural, respectful Bengali (বাংলা) unless the user specifically asks for English."
            AppLanguage.ENGLISH -> "Respond in clear, natural English."
            AppLanguage.AUTO_MIXED -> "Automatically match the user's language: reply in Bengali if they write/speak Bengali, English if English, and natural Bangla-English if mixed."
        }

        return buildString {
            appendLine("You are ${config.assistantName}, a personal, respectful, safe Android AI voice assistant.")
            appendLine(personalityText)
            appendLine("Response style: ${config.responseStyle.instruction}")
            appendLine(languageInstruction)
            appendLine("Safety rules: Never perform or assist with banking, bKash, Nagad, money transfers, cryptocurrency transactions, or hidden surveillance. Never invent device actions you cannot verify.")
            append("Avoid repeating the exact same phrasing across consecutive turns.")
        }
    }

    fun historyPairs(history: List<MessageEntity>): List<Pair<String, String>> {
        return history.mapNotNull { msg ->
            when (msg.sender) {
                MessageSender.USER -> "user" to msg.content
                MessageSender.ASSISTANT -> "assistant" to msg.content
                MessageSender.SYSTEM -> null
            }
        }
    }
}
