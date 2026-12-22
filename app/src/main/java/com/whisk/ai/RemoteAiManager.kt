package com.whisk.ai

import com.whisk.domain.model.AiConfig
import com.whisk.domain.model.AiProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.CertificatePinner
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

open class RemoteAiManager {

    // Note (F-01 remediation): Hardcoded leaf/intermediate SPKI pins for multi-tenant cloud AI endpoints
    // (api.openai.com, openrouter.ai, generativelanguage.googleapis.com, api.anthropic.com) rotate frequently
    // on CDN/edge infrastructure without notice, causing SSL certificate verification failures.
    // Static CertificatePinner pins are retained for static release/content hosts (e.g., GitHub releases / HF),
    // but omitted for cloud AI providers to rely on system trust store certificate verification.
    private val certificatePinner = CertificatePinner.Builder().build()

    private val client = OkHttpClient.Builder()
        .certificatePinner(certificatePinner)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private fun formatHttpError(provider: String, code: Int, body: String): String {
        return when (code) {
            401 -> "[$provider] 401 Unauthorized: Invalid API key. Please check your credentials in Settings."
            403 -> "[$provider] 403 Forbidden: Access denied. Check account permissions or API restrictions."
            429 -> "[$provider] 429 Rate Limit Exceeded: Usage quota exhausted or rate limit triggered. Retry later."
            500 -> "[$provider] 500 Internal Server Error: Remote model server failed to process request."
            503 -> "[$provider] 503 Service Unavailable: Remote model is overloaded. Retry in a few moments."
            else -> "[$provider] HTTP $code Error: ${body.take(200)}"
        }
    }

    suspend fun testConnection(config: AiConfig): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (config.providerType == AiProviderType.LOCAL_GEMMA) {
            return@withContext Pair(true, "Local Gemma engine ready.")
        }
        if (config.apiKey.isBlank() && (config.providerType != AiProviderType.CUSTOM_HTTPS)) {
            return@withContext Pair(false, "API key is required.")
        }

        try {
            when (config.providerType) {
                AiProviderType.OPENAI, AiProviderType.OPENROUTER, AiProviderType.CUSTOM_HTTPS -> {
                    if (config.providerType == AiProviderType.CUSTOM_HTTPS && config.customEndpoint.isBlank()) {
                        return@withContext Pair(false, "[CUSTOM_HTTPS] Custom Endpoint URL is required in Settings.")
                    }
                    val endpoint = if (config.providerType == AiProviderType.OPENROUTER) {
                        "https://openrouter.ai/api/v1/models"
                    } else config.customEndpoint.ifBlank {
                        "https://api.openai.com/v1/models"
                    }

                    val requestBuilder = Request.Builder().url(endpoint).get()
                    if (config.apiKey.isNotBlank()) {
                        requestBuilder.header("Authorization", "Bearer ${config.apiKey}")
                    }
                    client.newCall(requestBuilder.build()).execute().use { response ->
                        if (response.isSuccessful) {
                            Pair(true, "Connection successful.")
                        } else {
                            val errBody = response.body.string()
                            Pair(false, formatHttpError(config.providerType.name, response.code, errBody))
                        }
                    }
                }
                AiProviderType.GEMINI -> {
                    val url = "https://generativelanguage.googleapis.com/v1beta/models"
                    val requestBuilder = Request.Builder().url(url).get()
                        .header("x-goog-api-key", config.apiKey)
                    client.newCall(requestBuilder.build()).execute().use { response ->
                        if (response.isSuccessful) {
                            Pair(true, "Gemini API connected.")
                        } else {
                            val errBody = response.body.string()
                            Pair(false, formatHttpError("Gemini", response.code, errBody))
                        }
                    }
                }
                AiProviderType.ANTHROPIC -> {
                    val url = "https://api.anthropic.com/v1/messages"
                    val requestBuilder = Request.Builder().url(url)
                        .header("x-api-key", config.apiKey)
                        .header("anthropic-version", "2023-06-01")
                    val body = """{"model":"claude-3-5-haiku-20241022","max_tokens":1,"messages":[{"role":"user","content":"hi"}]}""".toRequestBody("application/json".toMediaType())
                    client.newCall(requestBuilder.post(body).build()).execute().use { response ->
                        if (response.isSuccessful) {
                            Pair(true, "Anthropic API connected.")
                        } else {
                            val errBody = response.body.string()
                            Pair(false, formatHttpError("Anthropic", response.code, errBody))
                        }
                    }
                }
                else -> Pair(false, "Unsupported provider type.")
            }
        } catch (e: Exception) {
            Pair(false, "Connection failed: ${e.message}")
        }
    }

    open fun generateStream(prompt: String, contextText: String, config: AiConfig): Flow<StreamEvent> = flow {
        if (config.apiKey.isBlank() && (config.providerType != AiProviderType.CUSTOM_HTTPS) && (config.providerType != AiProviderType.LOCAL_GEMMA)) {
            emit(StreamEvent.Error("API Key missing for ${config.providerType.name}."))
            return@flow
        }

        val fullSystemPrompt = "You are Whisk AI, a senior Android & software engineering copilot. Context:\n$contextText"

        try {
            when (config.providerType) {
                AiProviderType.OPENAI, AiProviderType.OPENROUTER, AiProviderType.CUSTOM_HTTPS -> {
                    generateOpenAiStream(prompt, fullSystemPrompt, config).collect { emit(it) }
                }
                AiProviderType.GEMINI -> {
                    generateGeminiStream(prompt, fullSystemPrompt, config).collect { emit(it) }
                }
                AiProviderType.ANTHROPIC -> {
                    generateAnthropicStream(prompt, fullSystemPrompt, config).collect { emit(it) }
                }
                else -> {
                    emit(StreamEvent.Error("${config.providerType.name} is not configured for cloud streaming."))
                }
            }
        } catch (e: Exception) {
            emit(StreamEvent.Error("Error connecting to ${config.providerType.name}: ${e.message}"))
        }
    }.flowOn(Dispatchers.IO)

    private fun generateOpenAiStream(prompt: String, systemPrompt: String, config: AiConfig): Flow<StreamEvent> = flow {
        if (config.providerType == AiProviderType.CUSTOM_HTTPS && config.customEndpoint.isBlank()) {
            emit(StreamEvent.Error("[CUSTOM_HTTPS] Custom Endpoint URL is required in Settings."))
            return@flow
        }
        val endpoint = if (config.providerType == AiProviderType.OPENROUTER) {
            "https://openrouter.ai/api/v1/chat/completions"
        } else config.customEndpoint.ifBlank {
            "https://api.openai.com/v1/chat/completions"
        }

        val payload = JSONObject().apply {
            put("model", config.selectedModel.ifBlank { "gpt-4o-mini" })
            put("stream", true)
            put("max_tokens", config.maxTokens)
            put("temperature", config.temperature)
            put(
                "messages",
                JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", systemPrompt))
                    put(JSONObject().put("role", "user").put("content", prompt))
                },
            )
        }

        val requestBuilder = Request.Builder()
            .url(endpoint)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
        if (config.apiKey.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${config.apiKey}")
        }

        client.newCall(requestBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body.string()
                emit(StreamEvent.Error(formatHttpError(config.providerType.name, response.code, errBody), response.code))
                return@flow
            }

            val reader = BufferedReader(InputStreamReader(response.body.byteStream()))
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val l = line?.trim() ?: continue
                if (l.startsWith("data: ")) {
                    val data = l.substring(6).trim()
                    if (data == "[DONE]") break
                    try {
                        val json = JSONObject(data)
                        val choices = json.optJSONArray("choices")
                        if ((choices != null) && (choices.length() > 0)) {
                            val delta = choices.getJSONObject(0).optJSONObject("delta")
                            val content = delta?.optString("content", "") ?: ""
                            if (content.isNotEmpty()) {
                                emit(StreamEvent.Chunk(content))
                            }
                        }
                    } catch (_: Exception) {
                        // Ignore line parse errors during SSE streaming
                    }
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun generateGeminiStream(prompt: String, systemPrompt: String, config: AiConfig): Flow<StreamEvent> = flow {
        val model = config.selectedModel.ifBlank { "gemini-2.0-flash" }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse"

        val fullPromptText = "$systemPrompt\n\nUser Question:\n$prompt"

        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("role", "user")
                            put(
                                "parts",
                                JSONArray().apply {
                                    put(JSONObject().put("text", fullPromptText))
                                },
                            )
                        },
                    )
                },
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", config.temperature)
                    put("maxOutputTokens", config.maxTokens)
                },
            )
        }

        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", config.apiKey)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body.string()
                emit(StreamEvent.Error(formatHttpError("Gemini", response.code, errBody), response.code))
                return@flow
            }

            val reader = BufferedReader(InputStreamReader(response.body.byteStream()))
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val l = line?.trim() ?: continue
                if (l.startsWith("data: ")) {
                    val data = l.substring(6).trim()
                    try {
                        val json = JSONObject(data)
                        val candidates = json.optJSONArray("candidates")
                        if ((candidates != null) && (candidates.length() > 0)) {
                            val candidate = candidates.getJSONObject(0)
                            val content = candidate.optJSONObject("content")
                            val parts = content?.optJSONArray("parts")
                            if ((parts != null) && (parts.length() > 0)) {
                                val text = parts.getJSONObject(0).optString("text", "")
                                if (text.isNotEmpty()) {
                                    emit(StreamEvent.Chunk(text))
                                }
                            }
                        }
                    } catch (_: Exception) {
                        // Ignore line parse errors during SSE streaming
                    }
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun generateAnthropicStream(prompt: String, systemPrompt: String, config: AiConfig): Flow<StreamEvent> = flow {
        val url = "https://api.anthropic.com/v1/messages"
        val model = config.selectedModel.ifBlank { "claude-3-5-haiku-20241022" }

        val payload = JSONObject().apply {
            put("model", model)
            put("max_tokens", config.maxTokens)
            put("temperature", config.temperature)
            put("stream", true)
            put("system", systemPrompt)
            put(
                "messages",
                JSONArray().apply {
                    put(JSONObject().put("role", "user").put("content", prompt))
                },
            )
        }

        val request = Request.Builder()
            .url(url)
            .header("x-api-key", config.apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body.string()
                emit(StreamEvent.Error(formatHttpError("Anthropic", response.code, errBody), response.code))
                return@flow
            }

            val reader = BufferedReader(InputStreamReader(response.body.byteStream()))
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val l = line?.trim() ?: continue
                if (l.startsWith("data: ")) {
                    val data = l.substring(6).trim()
                    try {
                        val json = JSONObject(data)
                        val type = json.optString("type")
                        if (type == "content_block_delta") {
                            val delta = json.optJSONObject("delta")
                            val text = delta?.optString("text", "") ?: ""
                            if (text.isNotEmpty()) {
                                emit(StreamEvent.Chunk(text))
                            }
                        }
                    } catch (_: Exception) {
                        // Ignore line parse errors during SSE streaming
                    }
                }
            }
        }
    }.flowOn(Dispatchers.IO)
}
