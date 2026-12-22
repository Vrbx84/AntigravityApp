package com.alam.antigravity.llm

import com.google.gson.Gson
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
import okio.ByteString
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * OpenAI-Compatible Adapter
 * Works with: OpenRouter, NVIDIA NIM, OpenAI, Groq, DeepSeek, Ollama, vLLM, Custom endpoints
 */
class OpenAiCompatAdapter(
    private val config: ProviderConfig,
    private val okHttpClient: OkHttpClient,
    private val apiKeyProvider: () -> String?,
    private val json: Json = LlmJson.default
) : LlmAdapter {

    override val providerId: String = config.providerId
    override val wireProtocol: WireProtocol = WireProtocol.OPENAI_COMPATIBLE

    private val gson = Gson()
    private val chatUrl = "${config.baseUrl}/chat/completions"
    private val modelsUrl = "${config.baseUrl}/models"
    private var cachedModels: List<ModelInfo> = emptyList()
    private var lastModelsFetch = 0L

    override fun isConfigured(): Boolean = apiKeyProvider()?.isNotBlank() == true

    override suspend fun getApiKey(): String? = apiKeyProvider()

    override fun streamChat(request: ChatCompletionRequest): ReceiveChannel<StreamEvent> {
        return Channel(Channel.UNLIMITED) { channel ->
            CoroutineScope(Dispatchers.IO).launch {
                val requestBody = buildRequestBody(request)
                val httpRequest = buildRequest(requestBody)

                val listener = object : EventSourceListener() {
                    override fun onOpen(eventSource: EventSource, response: Response) {
                        if (!response.isSuccessful) {
                            val errorBody = response.body?.string() ?: "HTTP ${response.code}"
                            channel.trySend(StreamEvent.Error(response.code, errorBody, "http_error"))
                            channel.close()
                        }
                    }

                    override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                        if (data == "[DONE]") {
                            channel.trySend(StreamEvent.Done)
                            channel.close()
                            return
                        }
                        parseSseData(data)?.let { event ->
                            channel.trySend(event)
                        }
                    }

                    override fun onClosed(eventSource: EventSource) {
                        if (!channel.isClosedForSend) {
                            channel.close()
                        }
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
            val requestBody = buildRequestBody(request.copy(stream = false))
            val httpRequest = buildRequest(requestBody)
            okHttpClient.newCall(httpRequest).execute().use { response ->
                val body = response.body?.string() ?: throw IOException("Empty response")
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}: $body")
                }
                json.decodeFromString<ChatCompletionResponse>(body)
            }
        }
    }

    override suspend fun fetchModels(): Result<List<ModelInfo>> {
        return withContext(Dispatchers.IO) {
            try {
                if (!isConfigured()) return@withContext Result.Failure(IllegalStateException("No API key"))
                val request = Request.Builder()
                    .url(modelsUrl)
                    .addHeader("Authorization", "${config.authPrefix}${apiKeyProvider()}")
                    .configAuthHeaders(config)
                    .get()
                    .build()
                okHttpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string() ?: throw IOException("Empty models response")
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code}: $body")
                    }
                    val modelsResponse = json.decodeFromString<ModelsResponse>(body)
                    val models = modelsResponse.data.map { openRouterModel ->
                        ModelInfo(
                            id = openRouterModel.id,
                            name = openRouterModel.name,
                            providerId = providerId,
                            contextLength = openRouterModel.contextLength,
                            supportsVision = openRouterModel.architecture?.inputModalities?.contains("image") == true,
                            supportsTools = openRouterModel.architecture?.outputModalities?.contains("tool") == true || true, // assume tools for OpenRouter
                            inputModalities = openRouterModel.architecture?.inputModalities ?: listOf("text"),
                            outputModalities = openRouterModel.architecture?.outputModalities ?: listOf("text"),
                            pricing = openRouterModel.pricing,
                            isFree = openRouterModel.topProvider?.isFree == true,
                            isExacto = openRouterModel.id.endsWith(":exacto"),
                            description = openRouterModel.description
                        )
                    }
                    cachedModels = models
                    lastModelsFetch = System.currentTimeMillis()
                    Result.Success(models)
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
                val testRequest = ChatCompletionRequest(
                    model = cachedModels.firstOrNull()?.id ?: "test",
                    messages = listOf(ChatMessage("user", "ping")),
                    maxTokens = 5,
                    stream = false
                )
                val requestBody = buildRequestBody(testRequest)
                val httpRequest = buildRequest(requestBody)
                okHttpClient.newCall(httpRequest).execute().use { response ->
                    val latency = System.currentTimeMillis() - start
                    if (response.isSuccessful) {
                        Result.Success(ProviderHealth(providerId, true, latency, start, null))
                    } else {
                        val body = response.body?.string() ?: "HTTP ${response.code}"
                        Result.Success(ProviderHealth(providerId, false, latency, start, body))
                    }
                }
            } catch (e: Exception) {
                Result.Success(ProviderHealth(providerId, false, System.currentTimeMillis() - start, start, e.message))
            }
        }
    }

    override suspend fun countTokens(messages: List<ChatMessage>, modelId: String): Int {
        // Rough estimation: ~4 chars per token for English, ~2 for code
        return messages.sumOf { it.content.length / 4 + 3 }
    }

    override fun supportsVision(modelId: String): Boolean {
        return cachedModels.firstOrNull { it.id == modelId }?.supportsVision == true
    }

    override fun supportsTools(modelId: String): Boolean {
        return cachedModels.firstOrNull { it.id == modelId }?.supportsTools == true
    }

    override fun getMaxContext(modelId: String): Int {
        return cachedModels.firstOrNull { it.id == modelId }?.contextLength ?: 4096
    }

    private fun buildRequestBody(request: ChatCompletionRequest): RequestBody {
        val jsonBody = json.encodeToString(request)
        return jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType())
    }

    private fun buildRequest(body: RequestBody): Request {
        val apiKey = apiKeyProvider() ?: throw IllegalStateException("API key not configured for $providerId")
        return Request.Builder()
            .url(chatUrl)
            .addHeader("Authorization", "${config.authPrefix}$apiKey")
            .configAuthHeaders(config)
            .post(body)
            .build()
    }

    private fun parseSseData(data: String): StreamEvent? {
        return try {
            val obj = JsonParser.parseString(data).asJsonObject
            val choices = obj.getAsJsonArray("choices")
            if (choices == null || choices.size == 0) return null
            val choice = choices[0].asJsonObject
            val finishReason = choice.get("finish_reason")?.asString
            val delta = choice.getAsJsonObject("delta")

            // Content delta
            val content = delta.get("content")?.asString
            if (content != null && content.isNotBlank()) {
                return StreamEvent.Content(content)
            }

            // Tool calls delta
            val toolCalls = delta.getAsJsonArray("tool_calls")
            if (toolCalls != null && toolCalls.size > 0) {
                val tc = toolCalls[0].asJsonObject
                val index = tc.get("index")?.asInt ?: 0
                val id = tc.get("id")?.asString
                val function = tc.getAsJsonObject("function")
                val name = function?.get("name")?.asString
                val arguments = function?.get("arguments")?.asString

                if (arguments != null && arguments.isNotBlank()) {
                    return StreamEvent.ToolCallChunk(index, arguments)
                }
                if (name != null && id != null) {
                    // New tool call starting
                    val toolCall = ToolCall(
                        id = id,
                        function = FunctionCall(name = name, arguments = arguments ?: "{}")
                    )
                    return StreamEvent.ToolCall(toolCall)
                }
            }

            // Finish
            if (finishReason != null) {
                val usage = obj.getAsJsonObject("usage")?.let { u ->
                    Usage(
                        promptTokens = u.get("prompt_tokens")?.asInt ?: 0,
                        completionTokens = u.get("completion_tokens")?.asInt ?: 0,
                        totalTokens = u.get("total_tokens")?.asInt ?: 0
                    )
                }
                return StreamEvent.Finish(finishReason, usage)
            }
            null
        } catch (e: Exception) {
            StreamEvent.Raw(data)
        }
    }

    private fun Request.Builder.configAuthHeaders(config: ProviderConfig): Request.Builder {
        config.extraHeaders.forEach { (key, value) ->
            addHeader(key, value)
        }
        return this
    }
}