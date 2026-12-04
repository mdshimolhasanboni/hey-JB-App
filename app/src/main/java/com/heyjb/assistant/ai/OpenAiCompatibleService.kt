package com.heyjb.assistant.ai

import com.heyjb.assistant.domain.model.AiProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * Supports OpenAI ChatGPT, DeepSeek, and any OpenAI-compatible Chat Completions endpoint.
 */
class OpenAiCompatibleService(
    private val providerType: AiProviderType,
    private val client: OkHttpClient
) : AiService {

    override suspend fun generateReply(
        request: AiRequest,
        apiKey: String,
        model: String,
        baseUrl: String
    ): AiResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext AiResult.Error(
                message = "${providerType.displayName} API key is not configured. Add it in Settings → AI Provider.",
                isAuthError = true
            )
        }

        val cleanBase = baseUrl.ifBlank { providerType.defaultBaseUrl }.trimEnd('/')
        val url = "$cleanBase/chat/completions"

        val messages = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("role", "system")
                    put("content", SystemPromptBuilder.build(request.config))
                }
            )
            for ((role, text) in SystemPromptBuilder.historyPairs(request.conversationHistory)) {
                put(
                    JSONObject().apply {
                        put("role", role)
                        put("content", text)
                    }
                )
            }

            if (!request.imageBase64.isNullOrBlank() && providerType.supportsVision) {
                val mime = request.imageMimeType ?: "image/jpeg"
                val contentParts = JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("type", "text")
                            put("text", request.userPrompt)
                        }
                    )
                    put(
                        JSONObject().apply {
                            put("type", "image_url")
                            put(
                                "image_url",
                                JSONObject().put("url", "data:$mime;base64,${request.imageBase64}")
                            )
                        }
                    )
                }
                put(
                    JSONObject().apply {
                        put("role", "user")
                        put("content", contentParts)
                    }
                )
            } else {
                val promptWithNote = if (!request.imageBase64.isNullOrBlank() && !providerType.supportsVision) {
                    "${request.userPrompt}\n\n[Note: User attached an image, but ${providerType.displayName} does not support vision on this endpoint.]"
                } else {
                    request.userPrompt
                }
                put(
                    JSONObject().apply {
                        put("role", "user")
                        put("content", promptWithNote)
                    }
                )
            }
        }

        val payload = JSONObject().apply {
            put("model", model)
            put("messages", messages)
            put("temperature", 0.7)
        }

        executeRequest(url, apiKey, model, payload)
    }

    override suspend fun testConnection(
        apiKey: String,
        model: String,
        baseUrl: String
    ): AiResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext AiResult.Error(
                message = "Please enter a ${providerType.displayName} API key first.",
                isAuthError = true
            )
        }
        val cleanBase = baseUrl.ifBlank { providerType.defaultBaseUrl }.trimEnd('/')
        val url = "$cleanBase/chat/completions"

        val payload = JSONObject().apply {
            put("model", model)
            put(
                "messages",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("content", "Reply with OK.")
                    }
                )
            )
            put("max_tokens", 12)
        }

        executeRequest(url, apiKey, model, payload)
    }

    private fun executeRequest(
        url: String,
        apiKey: String,
        model: String,
        payload: JSONObject
    ): AiResult {
        val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val httpRequest = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json; charset=utf-8")
            .post(body)
            .build()

        return try {
            client.newCall(httpRequest).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val apiMsg = runCatching {
                        JSONObject(raw).optJSONObject("error")?.optString("message")
                    }.getOrNull().orEmpty()

                    return when (response.code) {
                        401, 403 -> AiResult.Error(
                            "Invalid ${providerType.displayName} API key. ${apiMsg}".trim(),
                            isAuthError = true
                        )
                        429 -> AiResult.Error(
                            "${providerType.displayName} rate limit or quota exceeded.",
                            isRateLimit = true
                        )
                        else -> AiResult.Error(
                            "${providerType.displayName} HTTP ${response.code}: ${apiMsg.ifBlank { response.message }}"
                        )
                    }
                }

                val json = JSONObject(raw)
                val text = json.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.trim()
                    .orEmpty()

                if (text.isBlank()) {
                    AiResult.Error("${providerType.displayName} returned an empty response.")
                } else {
                    AiResult.Success(text = text, provider = providerType, model = model)
                }
            }
        } catch (_: SocketTimeoutException) {
            AiResult.Error("${providerType.displayName} request timed out.", isTimeout = true)
        } catch (e: IOException) {
            AiResult.Error("Network error reaching ${providerType.displayName}: ${e.localizedMessage ?: "Failed"}")
        } catch (e: Exception) {
            AiResult.Error("Unexpected ${providerType.displayName} error: ${e.localizedMessage ?: "Unknown"}")
        }
    }
}
