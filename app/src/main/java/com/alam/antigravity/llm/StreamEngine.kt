package com.alam.antigravity.llm

import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import android.util.Base64
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

class StreamEngine(
    private val client: OkHttpClient = defaultClient()
) {
    @Volatile
    private var activeCall: Call? = null

    fun cancelActive() {
        try {
            activeCall?.cancel()
        } catch (_: Exception) {
        } finally {
            activeCall = null
        }
    }

    fun stream(
        provider: ProviderConfig,
        modelId: String,
        apiKey: String?,
        systemPrompt: String,
        messages: List<MessageRecord>,
        onDelta: (String) -> Unit,
        onReasoning: (String) -> Unit = {}
    ): StreamUpdate {
        val cleanModel = modelId.trim().ifBlank { provider.selectedModel.trim() }
        if (cleanModel.isBlank()) {
            return StreamUpdate.Failed("No model selected for ${provider.displayName}. Open Models & Usage to pick one.")
        }
        if (provider.requiresKey && apiKey.isNullOrBlank()) {
            return StreamUpdate.Failed("Missing API key for ${provider.displayName}. Add your key in Models & Usage.")
        }
        val startMs = System.currentTimeMillis()
        return when (provider.protocol) {
            WireProtocol.OPENAI_COMPATIBLE -> streamOpenAiCompat(
                provider, cleanModel, apiKey, systemPrompt, messages, startMs, onDelta, onReasoning, includeStreamOptions = true
            )
            WireProtocol.GEMINI_NATIVE -> streamGemini(
                provider, cleanModel, apiKey.orEmpty(), systemPrompt, messages, startMs, onDelta, includeThinkingConfig = true
            )
            WireProtocol.ANTHROPIC_NATIVE -> streamAnthropic(
                provider, cleanModel, apiKey.orEmpty(), systemPrompt, messages, startMs, onDelta
            )
        }
    }

    fun ping(provider: ProviderConfig, modelId: String, apiKey: String?): PingResult {
        val cleanModel = modelId.trim().ifBlank { provider.selectedModel.trim() }
        if (cleanModel.isBlank()) {
            return PingResult(false, 0L, "Select a model first.")
        }
        if (provider.requiresKey && apiKey.isNullOrBlank()) {
            return PingResult(false, 0L, "Missing API key for ${provider.displayName}.")
        }
        val start = System.currentTimeMillis()
        val testMessage = listOf(
            MessageRecord(
                conversationId = "ping",
                role = "user",
                content = "Reply with only: OK"
            )
        )
        return when (val res = stream(provider, cleanModel, apiKey, "Reply concisely.", testMessage, onDelta = {})) {
            is StreamUpdate.Completed -> PingResult(
                success = true,
                latencyMs = res.latencyMs.coerceAtLeast(System.currentTimeMillis() - start),
                message = "Connected (${res.fullText.trim().take(60).ifBlank { "OK" }})"
            )
            is StreamUpdate.Failed -> PingResult(
                success = false,
                latencyMs = System.currentTimeMillis() - start,
                message = res.message,
                statusCode = res.statusCode
            )
            else -> PingResult(false, System.currentTimeMillis() - start, "Unexpected response.")
        }
    }

    fun supportsDirectAudioStt(provider: ProviderConfig): Boolean {
        val base = provider.baseUrl.lowercase()
        val model = provider.selectedModel.lowercase()
        return provider.protocol == WireProtocol.GEMINI_NATIVE ||
            base.contains("api.groq.com") ||
            base.contains("api.openai.com") ||
            (base.contains("openrouter.ai") && model.contains("gemini"))
    }

    fun transcribeWav(
        provider: ProviderConfig,
        apiKey: String,
        wavBytes: ByteArray,
        languageTag: String
    ): Result<String> = runCatching {
        val base = provider.normalizedBaseUrl()
        if (provider.protocol == WireProtocol.GEMINI_NATIVE) {
            val cleanModel = provider.selectedModel.removePrefix("models/").ifBlank { "gemini-2.5-flash" }
            val url = "$base/models/$cleanModel:generateContent"
            val b64 = Base64.encodeToString(wavBytes, Base64.NO_WRAP)
            val genCfg = JSONObject()
                .put("temperature", 0.0)
                .put("maxOutputTokens", 120)
            when {
                cleanModel.contains("gemini-3", ignoreCase = true) ->
                    genCfg.put("thinkingConfig", JSONObject().put("thinkingLevel", "MINIMAL"))
                cleanModel.contains("2.5-flash", ignoreCase = true) ->
                    genCfg.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
            }
            val parts = JSONArray().apply {
                put(
                    JSONObject().put(
                        "text",
                        "Transcribe only the exact spoken words in English, Hindi, or Hinglish. " +
                            "Output ONLY the spoken transcript, no quotes or commentary. " +
                            "If only silence or noise, return an empty string."
                    )
                )
                put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject().put("mime_type", "audio/wav").put("data", b64)
                    )
                )
            }
            val body = JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
                .put("generationConfig", genCfg)

            fun runCall(): okhttp3.Response {
                val req = Request.Builder()
                    .url(url)
                    .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .header(provider.authHeaderName.ifBlank { "x-goog-api-key" }, "${provider.authPrefix}$apiKey")
                    .also { b -> provider.extraHeadersMap().forEach { (k, v) -> b.header(k, v) } }
                    .build()
                return client.newCall(req).execute()
            }

            runCall().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val textBody = if (resp.code == 400 && genCfg.has("thinkingConfig")) {
                    genCfg.remove("thinkingConfig")
                    runCall().use { retry ->
                        val rRaw = retry.body?.string().orEmpty()
                        if (!retry.isSuccessful) error("STT HTTP ${retry.code}: ${rRaw.take(160)}")
                        rRaw
                    }
                } else {
                    if (!resp.isSuccessful) error("STT HTTP ${resp.code}: ${raw.take(160)}")
                    raw
                }
                val partsOut = JSONObject(textBody)
                    .optJSONArray("candidates")?.optJSONObject(0)
                    ?.optJSONObject("content")?.optJSONArray("parts")
                val out = buildString {
                    if (partsOut != null) {
                        for (i in 0 until partsOut.length()) {
                            append(partsOut.optJSONObject(i)?.optString("text").orEmpty())
                        }
                    }
                }
                return@runCatching out.trim().trim('"', '\'').trim()
            }
        }

        val req = when {
            base.contains("api.groq.com") || base.contains("api.openai.com") -> {
                val model = if (base.contains("api.groq.com")) "whisper-large-v3-turbo" else "whisper-1"
                val mp = MultipartBody.Builder().setType(MultipartBody.FORM)
                    .addFormDataPart("file", "speech.wav", wavBytes.toRequestBody("audio/wav".toMediaType()))
                    .addFormDataPart("model", model)
                    .addFormDataPart("temperature", "0")
                    .apply { if (languageTag.startsWith("hi")) addFormDataPart("language", "hi") }
                    .build()
                Request.Builder()
                    .url("$base/audio/transcriptions")
                    .post(mp)
                    .also { applyAuthAndHeaders(it, provider, apiKey) }
                    .build()
            }
            base.contains("openrouter.ai") && provider.selectedModel.contains("gemini", ignoreCase = true) -> {
                val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
                val b64 = Base64.encodeToString(wavBytes, Base64.NO_WRAP)
                val contentArr = JSONArray().apply {
                    put(JSONObject().put("type", "text").put("text", "Transcribe only the exact spoken words. Empty if silence."))
                    put(JSONObject().put("type", "input_audio").put("input_audio", JSONObject().put("data", b64).put("format", "wav")))
                }
                val body = JSONObject()
                    .put("model", provider.selectedModel)
                    .put("temperature", 0.0)
                    .put("max_tokens", 120)
                    .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", contentArr)))
                Request.Builder()
                    .url(url)
                    .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .also { applyAuthAndHeaders(it, provider, apiKey) }
                    .build()
            }
            else -> error("No direct STT endpoint for ${provider.displayName}")
        }

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("STT HTTP ${resp.code}: ${raw.take(160)}")
            val obj = JSONObject(raw)
            val txt = if (base.contains("api.groq.com") || base.contains("api.openai.com")) {
                obj.optString("text", "")
            } else {
                obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty()
            }
            txt.trim().trim('"', '\'').trim()
        }
    }

    private fun streamOpenAiCompat(
        provider: ProviderConfig,
        modelId: String,
        apiKey: String?,
        systemPrompt: String,
        messages: List<MessageRecord>,
        startMs: Long,
        onDelta: (String) -> Unit,
        onReasoning: (String) -> Unit,
        includeStreamOptions: Boolean
    ): StreamUpdate {
        val base = provider.normalizedBaseUrl()
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

        val msgArray = JSONArray()
        if (systemPrompt.isNotBlank()) {
            msgArray.put(JSONObject().put("role", "system").put("content", systemPrompt))
        }
        messages.filter { !it.isError && it.content.isNotBlank() }.forEach { m ->
            val role = when (m.role) {
                "assistant", "system" -> m.role
                else -> "user"
            }
            msgArray.put(JSONObject().put("role", role).put("content", m.content))
        }

        val bodyJson = JSONObject().apply {
            put("model", modelId)
            put("messages", msgArray)
            put("stream", true)
            if (includeStreamOptions) {
                put("stream_options", JSONObject().put("include_usage", true))
            }
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "text/event-stream")
            .header("Content-Type", "application/json")
        applyAuthAndHeaders(reqBuilder, provider, apiKey)

        val call = client.newCall(reqBuilder.build())
        activeCall = call
        return try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty()
                    if (resp.code == 400 && includeStreamOptions && errBody.contains("stream_options", ignoreCase = true)) {
                        return streamOpenAiCompat(
                            provider, modelId, apiKey, systemPrompt, messages, startMs, onDelta, onReasoning, includeStreamOptions = false
                        )
                    }
                    return httpFailure(resp.code, errBody)
                }
                val body = resp.body ?: return StreamUpdate.Failed("Empty response body", resp.code)
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("application/json") && !contentType.contains("event-stream")) {
                    val raw = body.string()
                    val obj = JSONObject(raw)
                    obj.optJSONObject("error")?.let { err ->
                        return StreamUpdate.Failed(extractErrorMessage(err), resp.code)
                    }
                    val text = obj.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        .orEmpty()
                    val usage = obj.optJSONObject("usage")
                    if (text.isNotEmpty()) onDelta(text)
                    return StreamUpdate.Completed(
                        fullText = text,
                        promptTokens = usage?.optInt("prompt_tokens", 0) ?: 0,
                        completionTokens = usage?.optInt("completion_tokens", 0) ?: 0,
                        latencyMs = System.currentTimeMillis() - startMs,
                        providerId = provider.id,
                        providerName = provider.displayName,
                        modelId = modelId
                    )
                }

                val acc = StringBuilder()
                var promptTokens = 0
                var completionTokens = 0
                val source = body.source()
                while (!call.isCanceled()) {
                    val line = source.readUtf8Line() ?: break
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith(":")) continue
                    if (!trimmed.startsWith("data:")) continue
                    val data = trimmed.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    val obj = try {
                        JSONObject(data)
                    } catch (_: Exception) {
                        continue
                    }
                    obj.optJSONObject("error")?.let { err ->
                        val msg = extractErrorMessage(err)
                        val code = err.optInt("code", 0)
                        return StreamUpdate.Failed(msg, code, retryable = code == 429 || code >= 500)
                    }
                    obj.optJSONObject("usage")?.let { u ->
                        promptTokens = u.optInt("prompt_tokens", promptTokens)
                        completionTokens = u.optInt("completion_tokens", completionTokens)
                    }
                    val choice = obj.optJSONArray("choices")?.optJSONObject(0) ?: continue
                    val delta = choice.optJSONObject("delta") ?: continue
                    val reasoning = delta.optString("reasoning_content").ifEmpty { delta.optString("reasoning") }
                    if (reasoning.isNotEmpty()) onReasoning(reasoning)
                    val chunk = delta.optString("content")
                    if (chunk.isNotEmpty()) {
                        acc.append(chunk)
                        onDelta(chunk)
                    }
                }
                if (call.isCanceled()) {
                    return StreamUpdate.Failed("Stopped by user.", 0, retryable = false)
                }
                StreamUpdate.Completed(
                    fullText = acc.toString(),
                    promptTokens = promptTokens,
                    completionTokens = completionTokens,
                    latencyMs = System.currentTimeMillis() - startMs,
                    providerId = provider.id,
                    providerName = provider.displayName,
                    modelId = modelId
                )
            }
        } catch (e: SocketTimeoutException) {
            StreamUpdate.Failed("Request timed out: ${e.message ?: "no response"}", 408, retryable = true)
        } catch (e: IOException) {
            if (call.isCanceled()) {
                StreamUpdate.Failed("Stopped by user.", 0, retryable = false)
            } else {
                StreamUpdate.Failed("Network error: ${e.message ?: "connection failed"}", 0, retryable = true)
            }
        } catch (e: Exception) {
            StreamUpdate.Failed("Error: ${e.message ?: e::class.java.simpleName}")
        } finally {
            if (activeCall === call) activeCall = null
        }
    }

    private fun streamGemini(
        provider: ProviderConfig,
        modelId: String,
        apiKey: String,
        systemPrompt: String,
        messages: List<MessageRecord>,
        startMs: Long,
        onDelta: (String) -> Unit,
        includeThinkingConfig: Boolean
    ): StreamUpdate {
        val cleanModel = modelId.removePrefix("models/")
        val url = "${provider.normalizedBaseUrl()}/models/$cleanModel:streamGenerateContent?alt=sse"

        val contents = JSONArray()
        messages.filter { !it.isError && it.content.isNotBlank() && it.role != "system" }.forEach { m ->
            val role = if (m.role == "assistant") "model" else "user"
            contents.put(
                JSONObject()
                    .put("role", role)
                    .put("parts", JSONArray().put(JSONObject().put("text", m.content)))
            )
        }

        val bodyJson = JSONObject().apply {
            if (systemPrompt.isNotBlank()) {
                put(
                    "system_instruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                )
            }
            put("contents", contents)
            if (includeThinkingConfig) {
                val genCfg = JSONObject()
                when {
                    cleanModel.contains("gemini-3", ignoreCase = true) -> {
                        genCfg.put("thinkingConfig", JSONObject().put("thinkingLevel", "MINIMAL"))
                    }
                    cleanModel.contains("2.5-flash", ignoreCase = true) -> {
                        genCfg.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
                    }
                }
                if (genCfg.length() > 0) put("generationConfig", genCfg)
            }
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "text/event-stream")
            .header("Content-Type", "application/json")
            .header(provider.authHeaderName.ifBlank { "x-goog-api-key" }, "${provider.authPrefix}$apiKey")
        provider.extraHeadersMap().forEach { (k, v) -> reqBuilder.header(k, v) }

        val call = client.newCall(reqBuilder.build())
        activeCall = call
        return try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty()
                    if (resp.code == 400 && includeThinkingConfig &&
                        (errBody.contains("thinking", ignoreCase = true) || errBody.contains("generationConfig", ignoreCase = true))
                    ) {
                        return streamGemini(
                            provider, modelId, apiKey, systemPrompt, messages, startMs, onDelta, includeThinkingConfig = false
                        )
                    }
                    return httpFailure(resp.code, errBody)
                }
                val body = resp.body ?: return StreamUpdate.Failed("Empty response body", resp.code)
                val acc = StringBuilder()
                var promptTokens = 0
                var completionTokens = 0
                val source = body.source()
                while (!call.isCanceled()) {
                    val line = source.readUtf8Line() ?: break
                    val trimmed = line.trim()
                    if (!trimmed.startsWith("data:")) continue
                    val data = trimmed.removePrefix("data:").trim()
                    if (data.isEmpty() || data == "[DONE]") continue
                    val obj = try {
                        JSONObject(data)
                    } catch (_: Exception) {
                        continue
                    }
                    obj.optJSONObject("error")?.let { err ->
                        return StreamUpdate.Failed(extractErrorMessage(err), err.optInt("code", 0))
                    }
                    val parts = obj.optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            val t = parts.optJSONObject(i)?.optString("text").orEmpty()
                            if (t.isNotEmpty()) {
                                acc.append(t)
                                onDelta(t)
                            }
                        }
                    }
                    obj.optJSONObject("usageMetadata")?.let { u ->
                        promptTokens = u.optInt("promptTokenCount", promptTokens)
                        completionTokens = u.optInt("candidatesTokenCount", completionTokens)
                    }
                }
                if (call.isCanceled()) {
                    return StreamUpdate.Failed("Stopped by user.", 0, retryable = false)
                }
                StreamUpdate.Completed(
                    fullText = acc.toString(),
                    promptTokens = promptTokens,
                    completionTokens = completionTokens,
                    latencyMs = System.currentTimeMillis() - startMs,
                    providerId = provider.id,
                    providerName = provider.displayName,
                    modelId = modelId
                )
            }
        } catch (e: SocketTimeoutException) {
            StreamUpdate.Failed("Request timed out: ${e.message ?: "no response"}", 408, retryable = true)
        } catch (e: IOException) {
            if (call.isCanceled()) {
                StreamUpdate.Failed("Stopped by user.", 0, retryable = false)
            } else {
                StreamUpdate.Failed("Network error: ${e.message ?: "connection failed"}", 0, retryable = true)
            }
        } catch (e: Exception) {
            StreamUpdate.Failed("Error: ${e.message ?: e::class.java.simpleName}")
        } finally {
            if (activeCall === call) activeCall = null
        }
    }

    private fun streamAnthropic(
        provider: ProviderConfig,
        modelId: String,
        apiKey: String,
        systemPrompt: String,
        messages: List<MessageRecord>,
        startMs: Long,
        onDelta: (String) -> Unit
    ): StreamUpdate {
        val base = provider.normalizedBaseUrl()
        val url = if (base.endsWith("/messages")) base else "$base/messages"

        val msgArray = JSONArray()
        var lastRole = ""
        var lastText = StringBuilder()
        fun flush() {
            if (lastRole.isNotEmpty() && lastText.isNotEmpty()) {
                msgArray.put(JSONObject().put("role", lastRole).put("content", lastText.toString()))
                lastText = StringBuilder()
            }
        }
        messages.filter { !it.isError && it.content.isNotBlank() && it.role != "system" }.forEach { m ->
            val role = if (m.role == "assistant") "assistant" else "user"
            if (role == lastRole) {
                lastText.append("\n\n").append(m.content)
            } else {
                flush()
                lastRole = role
                lastText.append(m.content)
            }
        }
        flush()

        val bodyJson = JSONObject().apply {
            put("model", modelId)
            put("max_tokens", 4096)
            put("stream", true)
            if (systemPrompt.isNotBlank()) put("system", systemPrompt)
            put("messages", msgArray)
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "text/event-stream")
            .header("Content-Type", "application/json")
            .header(provider.authHeaderName.ifBlank { "x-api-key" }, "${provider.authPrefix}$apiKey")
            .header("anthropic-version", "2023-06-01")
        provider.extraHeadersMap().forEach { (k, v) -> reqBuilder.header(k, v) }

        val call = client.newCall(reqBuilder.build())
        activeCall = call
        return try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    return httpFailure(resp.code, resp.body?.string().orEmpty())
                }
                val body = resp.body ?: return StreamUpdate.Failed("Empty response body", resp.code)
                val acc = StringBuilder()
                var promptTokens = 0
                var completionTokens = 0
                val source = body.source()
                while (!call.isCanceled()) {
                    val line = source.readUtf8Line() ?: break
                    val trimmed = line.trim()
                    if (!trimmed.startsWith("data:")) continue
                    val data = trimmed.removePrefix("data:").trim()
                    if (data.isEmpty() || data == "[DONE]") continue
                    val obj = try {
                        JSONObject(data)
                    } catch (_: Exception) {
                        continue
                    }
                    when (obj.optString("type")) {
                        "message_start" -> {
                            obj.optJSONObject("message")?.optJSONObject("usage")?.let { u ->
                                promptTokens = u.optInt("input_tokens", promptTokens)
                            }
                        }
                        "content_block_delta" -> {
                            val delta = obj.optJSONObject("delta")
                            if (delta?.optString("type") == "text_delta") {
                                val t = delta.optString("text")
                                if (t.isNotEmpty()) {
                                    acc.append(t)
                                    onDelta(t)
                                }
                            }
                        }
                        "message_delta" -> {
                            obj.optJSONObject("usage")?.let { u ->
                                completionTokens = u.optInt("output_tokens", completionTokens)
                            }
                        }
                        "error" -> {
                            val err = obj.optJSONObject("error")
                            val msg = err?.optString("message").orEmpty().ifBlank { obj.toString() }
                            return StreamUpdate.Failed(msg, 0, retryable = msg.contains("overloaded", ignoreCase = true))
                        }
                        "message_stop" -> break
                    }
                }
                if (call.isCanceled()) {
                    return StreamUpdate.Failed("Stopped by user.", 0, retryable = false)
                }
                StreamUpdate.Completed(
                    fullText = acc.toString(),
                    promptTokens = promptTokens,
                    completionTokens = completionTokens,
                    latencyMs = System.currentTimeMillis() - startMs,
                    providerId = provider.id,
                    providerName = provider.displayName,
                    modelId = modelId
                )
            }
        } catch (e: SocketTimeoutException) {
            StreamUpdate.Failed("Request timed out: ${e.message ?: "no response"}", 408, retryable = true)
        } catch (e: IOException) {
            if (call.isCanceled()) {
                StreamUpdate.Failed("Stopped by user.", 0, retryable = false)
            } else {
                StreamUpdate.Failed("Network error: ${e.message ?: "connection failed"}", 0, retryable = true)
            }
        } catch (e: Exception) {
            StreamUpdate.Failed("Error: ${e.message ?: e::class.java.simpleName}")
        } finally {
            if (activeCall === call) activeCall = null
        }
    }

    private fun applyAuthAndHeaders(
        builder: Request.Builder,
        provider: ProviderConfig,
        apiKey: String?
    ) {
        if (!apiKey.isNullOrBlank()) {
            val headerName = provider.authHeaderName.trim().ifBlank { "Authorization" }
            builder.header(headerName, "${provider.authPrefix}$apiKey")
        }
        provider.extraHeadersMap().forEach { (k, v) -> builder.header(k, v) }
    }

    private fun httpFailure(code: Int, rawBody: String): StreamUpdate.Failed {
        val parsed = try {
            val obj = JSONObject(rawBody)
            when {
                obj.has("error") -> {
                    val err = obj.opt("error")
                    if (err is JSONObject) extractErrorMessage(err) else err?.toString().orEmpty()
                }
                obj.has("message") -> obj.optString("message")
                else -> rawBody
            }
        } catch (_: Exception) {
            rawBody
        }
        val clean = parsed.trim().ifBlank { "HTTP $code error" }
        val retryable = code == 429 || code == 408 || code >= 500
        return StreamUpdate.Failed("HTTP $code: $clean", statusCode = code, retryable = retryable)
    }

    private fun extractErrorMessage(err: JSONObject): String {
        val msg = err.optString("message")
        val metadataRaw = err.optJSONObject("metadata")?.optString("raw")
        return buildString {
            if (msg.isNotBlank()) append(msg)
            if (!metadataRaw.isNullOrBlank() && metadataRaw != msg) {
                if (isNotEmpty()) append(" — ")
                append(metadataRaw)
            }
            if (isEmpty()) append(err.toString())
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
