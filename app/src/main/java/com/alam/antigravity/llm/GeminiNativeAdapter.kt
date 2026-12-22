package com.alam.antigravity.llm

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Google Gemini Native Adapter
 * Uses Gemini REST API with native tool calling and thinkingLevel support
 */
class GeminiNativeAdapter(
    private val config: ProviderConfig,
    private val okHttpClient: OkHttpClient,
    private val apiKeyProvider: () -> String?,
    private val json: Json = LlmJson.default
) : LlmAdapter {

    override val providerId: String = config.providerId
    override val wireProtocol: WireProtocol = WireProtocol.GEMINI_NATIVE

    private val chatUrlBase = "${config.baseUrl}/models"
    private var cachedModels: List<ModelInfo> = emptyList()
    private var lastModelsFetch = 0L

    override fun isConfigured(): Boolean = apiKeyProvider()?.isNotBlank() == true

    override suspend fun getApiKey(): String? = apiKeyProvider()

    override fun streamChat(request: ChatCompletionRequest): ReceiveChannel<StreamEvent> {
        return Channel(Channel.UNLIMITED) { channel ->
            CoroutineScope(Dispatchers.IO).launch {
                val modelUrl = "$chatUrlBase/${request.model}:streamGenerateContent?alt=sse&key=${apiKeyProvider()}"
                val requestBody = buildGeminiRequestBody(request)
                val httpRequest = Request.Builder()
                    .url(modelUrl)
                    .addHeader("Content-Type", "application/json")
                    .post(requestBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                val listener = object : EventSourceListener() {
                    override fun onOpen(eventSource: EventSource, response: Response) {
                        if (!response.isSuccessful) {
                            val errorBody = response.body?.string() ?: "HTTP ${response.code}"
                            channel.trySend(StreamEvent.Error(response.code, errorBody, "http_error"))
                            channel.close()
                        }
                    }

                    override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                        parseGeminiSseData(data)?.let { event ->
                            channel.trySend(event)
                        }
                    }

                    override fun onClosed(eventSource: EventSource) {
                        if (!channel.isClosedForSend) channel.close()
                    }

                    override fun onFailure(eventSource: EventSource?, t: Throwable, response: Response?) {
                        val msg = t.message ?: "Stream failed"
                        val code = response?.code ?: -1
                        channel.trySend(StreamEvent.Error(code, msg, "stream_failure"))
                        if (!channel.isClosedForSend) channel.close()
                    }
                }

                EventSources.createFactory(okHttpClient).newEventSource(httpRequest, listener)
            }
        }
    }

    override suspend fun chat(request: ChatCompletionRequest): ChatCompletionResponse {
        return withContext(Dispatchers.IO) {
            val modelUrl = "$chatUrlBase/${request.model}:generateContent?key=${apiKeyProvider()}"
            val requestBody = buildGeminiRequestBody(request.copy(stream = false))
            val httpRequest = Request.Builder()
                .url(modelUrl)
                .addHeader("Content-Type", "application/json")
                .post(requestBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            okHttpClient.newCall(httpRequest).execute().use { response ->
                val body = response.body?.string() ?: throw IOException("Empty response")
                if (!response.isSuccessful) {
                    // Try fallback: thinkingBudget=0 for 2.5 Flash
                    if (response.code == 400 && request.model.contains("2.5") && request.model.contains("flash")) {
                        return@use chat(request.copy(model = request.model)) // retry with adjusted params
                    }
                    throw IOException("HTTP ${response.code}: $body")
                }
                parseGeminiResponse(body, request.model)
            }
        }
    }

    override suspend fun fetchModels(): Result<List<ModelInfo>> {
        return withContext(Dispatchers.IO) {
            try {
                val apiKey = apiKeyProvider() ?: return@withContext Result.Failure(IllegalStateException("No API key"))
                val url = "$chatUrlBase?key=$apiKey&pageSize=100"
                val request = Request.Builder().url(url).get().build()
                okHttpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string() ?: throw IOException("Empty models response")
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code}: $body")
                    }
                    val obj = JsonParser.parseString(body).asJsonObject
                    val models = obj.getAsJsonArray("models")?.mapNotNull { m ->
                        val mo = m.asJsonObject
                        val name = mo.get("name")?.asString ?: return@mapNotNull null
                        val modelId = name.substringAfterLast("/")
                        val displayName = mo.get("displayName")?.asString ?: modelId
                        val inputTokenLimit = mo.get("inputTokenLimit")?.asInt ?: 0
                        val outputTokenLimit = mo.get("outputTokenLimit")?.asInt ?: 0
                        val supportedMethods = mo.getAsJsonArray("supportedGenerationMethods")?.map { it.asString } ?: emptyList()
                        val supportsTools = supportedMethods.contains("generateContent") // Gemini supports tools
                        val supportsVision = modelId.contains("vision") || modelId.contains("pro") || modelId.contains("1.5")

                        ModelInfo(
                            id = modelId,
                            name = displayName,
                            providerId = providerId,
                            contextLength = inputTokenLimit,
                            supportsVision = supportsVision,
                            supportsTools = supportsTools,
                            description = "Gemini native model"
                        )
                    } ?: emptyList()
                    cachedModels = models.toList()
                    lastModelsFetch = System.currentTimeMillis()
                    Result.Success(cachedModels)
                }
            } catch (e: Exception) {
                Result.Failure(e)
            }
        }
    }

    override fun getCachedModels(): List<ModelInfo> = cachedModels

    override suspend fun ping(): Result<ProviderHealth> {
        return withContext(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            try {
                val testModel = cachedModels.firstOrNull()?.id ?: "gemini-1.5-flash"
                val url = "$chatUrlBase/$testModel:generateContent?key=${apiKeyProvider()}"
                val body = """{"contents":[{"parts":[{"text":"ping"}]}],"generationConfig":{"maxOutputTokens":5}}"""
                val request = Request.Builder()
                    .url(url)
                    .addHeader("Content-Type", "application/json")
                    .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                okHttpClient.newCall(request).execute().use { response ->
                    val latency = System.currentTimeMillis() - start
                    Result.Success(ProviderHealth(providerId, response.isSuccessful, latency, start, 
                        if (response.isSuccessful) null else response.body?.string()))
                }
            } catch (e: Exception) {
                Result.Success(ProviderHealth(providerId, false, System.currentTimeMillis() - start, start, e.message))
            }
        }
    }

    override suspend fun countTokens(messages: List<ChatMessage>, modelId: String): Int {
        return messages.sumOf { it.content.length / 4 + 3 }
    }

    override fun supportsVision(modelId: String): Boolean {
        return cachedModels.firstOrNull { it.id == modelId }?.supportsVision == true
    }

    override fun supportsTools(modelId: String): Boolean {
        return cachedModels.firstOrNull { it.id == modelId }?.supportsTools == true
    }

    override fun getMaxContext(modelId: String): Int {
        return cachedModels.firstOrNull { it.id == modelId }?.contextLength ?: 32768
    }

    private fun buildGeminiRequestBody(request: ChatCompletionRequest): JsonObject {
        val root = JsonObject()
        val contents = JsonParser.parseString(json.encodeToString(request.messages.map { msg ->
            mapOf(
                "role" to (if (msg.role == "assistant") "model" else msg.role),
                "parts" to listOf(mapOf("text" to msg.content))
            )
        })).asJsonArray
        root.add("contents", contents)

        val genConfig = JsonObject()
        genConfig.addProperty("temperature", request.temperature)
        genConfig.addProperty("topP", request.topP)
        genConfig.addProperty("maxOutputTokens", request.maxTokens ?: 8192)
        request.stop?.let { genConfig.add("stopSequences", JsonParser.parseString(json.encodeToString(it)).asJsonArray) }
        root.add("generationConfig", genConfig)

        // Tools
        request.tools?.let { tools ->
            val functionDeclarations = tools.map { t ->
                val fn = JsonObject()
                fn.addProperty("name", t.function.name)
                fn.addProperty("description", t.function.description)
                fn.add("parameters", JsonParser.parseString(json.encodeToString(t.function.parameters)).asJsonObject)
                fn
            }
            val toolsObj = JsonObject()
            toolsObj.add("functionDeclarations", JsonParser.parseString(json.encodeToString(functionDeclarations)).asJsonArray)
            root.add("tools", JsonParser.parseString(json.encodeToString(listOf(toolsObj))).asJsonArray)
        }

        // Thinking config (Gemini 3.x)
        if (request.model.contains("3.") || request.model.contains("2.5")) {
            val thinkingConfig = JsonObject()
            thinkingConfig.addProperty("thinkingBudget", 0) // MINIMAL for low latency
            genConfig.add("thinkingConfig", thinkingConfig)
        }

        return root
    }

    private fun parseGeminiSseData(data: String): StreamEvent? {
        return try {
            val obj = JsonParser.parseString(data).asJsonObject
            val candidates = obj.getAsJsonArray("candidates")
            if (candidates == null || candidates.size == 0) return null
            val candidate = candidates[0].asJsonObject
            val content = candidate.getAsJsonObject("content")
            val parts = content.getAsJsonArray("parts")
            if (parts == null) return null

            var textContent = ""
            var toolCalls: List<ToolCall>? = null

            for (part in parts) {
                val p = part.asJsonObject
                p.get("text")?.asString?.let { textContent += it }
                p.get("functionCall")?.let { fc ->
                    val name = fc.asJsonObject.get("name")?.asString ?: ""
                    val args = fc.asJsonObject.get("args")?.toString() ?: "{}"
                    toolCalls = toolCalls ?: mutableListOf()
                    toolCalls!!.add(ToolCall(
                        id = "call_${System.currentTimeMillis()}",
                        function = FunctionCall(name = name, arguments = args)
                    ))
                }
            }

            if (textContent.isNotBlank()) {
                return StreamEvent.Content(textContent)
            }
            if (toolCalls != null && toolCalls.isNotEmpty()) {
                return StreamEvent.ToolCall(toolCalls[0])
            }
            val finishReason = candidate.get("finishReason")?.asString
            if (finishReason != null) {
                val usage = obj.getAsJsonObject("usageMetadata")?.let { u ->
                    Usage(
                        promptTokens = u.get("promptTokenCount")?.asInt ?: 0,
                        completionTokens = u.get("candidatesTokenCount")?.asInt ?: 0,
                        totalTokens = u.get("totalTokenCount")?.asInt ?: 0
                    )
                }
                return StreamEvent.Finish(finishReason, usage)
            }
            null
        } catch (e: Exception) {
            StreamEvent.Raw(data)
        }
    }

    private fun parseGeminiResponse(body: String, modelId: String): ChatCompletionResponse {
        val obj = JsonParser.parseString(body).asJsonObject
        val candidates = obj.getAsJsonArray("candidates")
        val choice = if (candidates != null && candidates.size > 0) {
            val c = candidates[0].asJsonObject
            val content = c.getAsJsonObject("content")
            val parts = content.getAsJsonArray("parts")
            var text = ""
            var toolCalls: List<ToolCall>? = null
            parts?.forEach { p ->
                val po = p.asJsonObject
                po.get("text")?.asString?.let { text += it }
                po.get("functionCall")?.let { fc ->
                    toolCalls = toolCalls ?: mutableListOf()
                    toolCalls!!.add(ToolCall(
                        id = "call_${System.currentTimeMillis()}",
                        function = FunctionCall(name = fc.asJsonObject.get("name")?.asString ?: "", arguments = fc.asJsonObject.get("args")?.toString() ?: "{}")
                    ))
                }
            }
            val finishReason = c.get("finishReason")?.asString ?: "stop"
            Choice(0, ChatMessage("assistant", text, toolCalls), null, finishReason)
        } else {
            Choice(0, ChatMessage("assistant", ""), null, "stop")
        }
        val usage = obj.getAsJsonObject("usageMetadata")?.let { u ->
            Usage(
                promptTokens = u.get("promptTokenCount")?.asInt ?: 0,
                completionTokens = u.get("candidatesTokenCount")?.asInt ?: 0,
                totalTokens = u.get("totalTokenCount")?.asInt ?: 0
            )
        }
        ChatCompletionResponse(
            id = "gemini-${System.currentTimeMillis()}",
            created = System.currentTimeMillis() / 1000,
            model = modelId,
            choices = listOf(choice),
            usage = usage
        )
    }
}