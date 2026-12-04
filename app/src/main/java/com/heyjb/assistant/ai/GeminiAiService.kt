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

class GeminiAiService(private val client: OkHttpClient) : AiService {

    override suspend fun generateReply(
        request: AiRequest,
        apiKey: String,
        model: String,
        baseUrl: String
    ): AiResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext AiResult.Error(
                message = "Google Gemini API key is not configured. Add it in Settings → AI Provider.",
                isAuthError = true
            )
        }

        val cleanBase = baseUrl.ifBlank { AiProviderType.GEMINI.defaultBaseUrl }.trimEnd('/')
        val cleanModel = normalizeModelId(model)
        val url = "$cleanBase/v1beta/models/$cleanModel:generateContent"

        val root = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", SystemPromptBuilder.build(request.config)))
                )
            )
            val contents = JSONArray()
            for ((role, text) in SystemPromptBuilder.historyPairs(request.conversationHistory)) {
                val geminiRole = if (role == "assistant") "model" else "user"
                contents.put(
                    JSONObject().apply {
                        put("role", geminiRole)
                        put("parts", JSONArray().put(JSONObject().put("text", text)))
                    }
                )
            }
            val currentParts = JSONArray()
            if (!request.imageBase64.isNullOrBlank()) {
                currentParts.put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject().apply {
                            put("mime_type", request.imageMimeType ?: "image/jpeg")
                            put("data", request.imageBase64)
                        }
                    )
                )
            }
            currentParts.put(JSONObject().put("text", request.userPrompt))
            contents.put(
                JSONObject().apply {
                    put("role", "user")
                    put("parts", currentParts)
                }
            )
            put("contents", contents)
        }

        val result = executeGeminiRequest(url, apiKey, cleanModel, root)
        return@withContext if (shouldRetryWithFallback(result, cleanModel)) {
            val fallbackModel = AiProviderType.GEMINI.defaultModel
            val fallbackUrl = "$cleanBase/v1beta/models/$fallbackModel:generateContent"
            executeGeminiRequest(fallbackUrl, apiKey, fallbackModel, root)
        } else {
            result
        }
    }

    override suspend fun testConnection(
        apiKey: String,
        model: String,
        baseUrl: String
    ): AiResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext AiResult.Error(
                message = "Please enter a Gemini API key first.",
                isAuthError = true
            )
        }
        val cleanBase = baseUrl.ifBlank { AiProviderType.GEMINI.defaultBaseUrl }.trimEnd('/')
        val cleanModel = normalizeModelId(model)
        val url = "$cleanBase/v1beta/models/$cleanModel:generateContent"
        val root = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", "Reply with OK.")))
                    }
                )
            )
        }
        val result = executeGeminiRequest(url, apiKey, cleanModel, root)
        return@withContext if (shouldRetryWithFallback(result, cleanModel)) {
            val fallbackModel = AiProviderType.GEMINI.defaultModel
            val fallbackUrl = "$cleanBase/v1beta/models/$fallbackModel:generateContent"
            executeGeminiRequest(fallbackUrl, apiKey, fallbackModel, root)
        } else {
            result
        }
    }

    private fun normalizeModelId(model: String): String {
        val cleaned = model.trim().removePrefix("models/")
        return cleaned.ifBlank { AiProviderType.GEMINI.defaultModel }
    }

    private fun shouldRetryWithFallback(result: AiResult, attemptedModel: String): Boolean {
        if (result !is AiResult.Error) return false
        val fallback = AiProviderType.GEMINI.defaultModel
        if (attemptedModel.equals(fallback, ignoreCase = true)) return false
        return result.message.contains("HTTP 404") ||
            result.message.contains("no longer available", ignoreCase = true)
    }

    private fun executeGeminiRequest(
        url: String,
        apiKey: String,
        model: String,
        payload: JSONObject
    ): AiResult {
        val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val httpRequest = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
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
                        400 -> AiResult.Error("Gemini request error: ${apiMsg.ifBlank { "Bad request" }}")
                        401, 403 -> AiResult.Error(
                            "Invalid or unauthorized Gemini API key. ${apiMsg}".trim(),
                            isAuthError = true
                        )
                        429 -> AiResult.Error(
                            "Gemini rate limit exceeded. Please wait a moment and retry.",
                            isRateLimit = true
                        )
                        else -> AiResult.Error("Gemini HTTP ${response.code}: ${apiMsg.ifBlank { response.message }}")
                    }
                }

                val json = JSONObject(raw)
                val candidates = json.optJSONArray("candidates")
                val parts = candidates?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                val text = buildString {
                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            append(parts.optJSONObject(i)?.optString("text").orEmpty())
                        }
                    }
                }.trim()

                if (text.isBlank()) {
                    AiResult.Error("Gemini returned an empty response.")
                } else {
                    AiResult.Success(text = text, provider = AiProviderType.GEMINI, model = model)
                }
            }
        } catch (_: SocketTimeoutException) {
            AiResult.Error("Gemini request timed out. Check your internet connection.", isTimeout = true)
        } catch (e: IOException) {
            AiResult.Error("Network error reaching Gemini: ${e.localizedMessage ?: "Connection failed"}")
        } catch (e: Exception) {
            AiResult.Error("Unexpected Gemini error: ${e.localizedMessage ?: "Unknown error"}")
        }
    }
}
