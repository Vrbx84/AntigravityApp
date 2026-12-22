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
 * Anthropic Claude Native Adapter
 * Uses Anthropic Messages API with native tool calling (SSE: content_block_delta, input_json_delta)
 * Phase 1: Stub with wire protocol ready
 */
class AnthropicNativeAdapter(
    private val config: ProviderConfig,
    private val okHttpClient: OkHttpClient,
    private val apiKeyProvider: () -> String?,
    private val json: Json = LlmJson.default
) : LlmAdapter {

    override val providerId: String = config.providerId
    override val wireProtocol: WireProtocol = WireProtocol.ANTHROPIC_NATIVE

    private val chatUrl = "${config.baseUrl}/messages"
    private val modelsUrl = "${config.baseUrl}/models"
    private var cachedModels: List<ModelInfo> = emptyList()

    override fun isConfigured(): Boolean = apiKeyProvider()?.isNotBlank() == true

    override suspend fun getApiKey(): String? = apiKeyProvider()

    override fun streamChat(request: ChatCompletionRequest): ReceiveChannel<StreamEvent> {
        return Channel(Channel.UNLIMITED) { channel ->
            CoroutineScope(Dispatchers.IO).launch {
                val requestBody = buildAnthropicRequestBody(request)
                val httpRequest = Request.Builder()
                    .url(chatUrl)
                    .addHeader("x-api-key", apiKeyProvider() ?: "")
                    .addHeader("anthropic-version", "2023-06-01")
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
                        parseAnthropicSseData(data)?.let { event ->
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
            val requestBody = buildAnthropicRequestBody(request.copy(stream = false))
            val httpRequest = Request.Builder()
                .url(chatUrl)
                .addHeader("x-api-key", apiKeyProvider() ?: "")
                .addHeader("anthropic-version", "2023-06-01")
                .addHeader("Content-Type", "application/json")
                .post(requestBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            okHttpClient.newCall(httpRequest).execute().use { response ->
                val body = response.body?.string() ?: throw IOException("Empty response")
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}: $body")
                }
                parseAnthropicResponse(body, request.model)
            }
        }
    }

    override suspend fun fetchModels(): Result<List<ModelInfo>> {
        return withContext(Dispatchers.IO) {
            try {
                val apiKey = apiKeyProvider() ?: return@withContext Result.Failure(IllegalStateException("No API key"))
                val request = Request.Builder()
                    .url(modelsUrl)
                    .addHeader("x-api-key", apiKey)
                    .addHeader("anthropic-version", "2023-06-01")
                    .get()
                    .build()
                okHttpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string() ?: throw IOException("Empty models response")
                    if (!response.isSuccessful) {
                        // Anthropic doesn't have public /models endpoint, use known models
                        cachedModels = listOf(
                            ModelInfo("claude-3-5-sonnet-20241022", "Claude 3.5 Sonnet", providerId, 200000, true, true, isFree = false),
                            ModelInfo("claude-3-5-haiku-20241022", "Claude 3.5 Haiku", providerId, 200000, true, true, isFree = false),
                            ModelInfo("claude-3-opus-20240229", "Claude 3 Opus", providerId, 200000, true, true, isFree = false)
                        )
                        return@use Result.Success(cachedModels)
                    }
                    val obj = JsonParser.parseString(body).asJsonObject
                    // Parse if available
                    Result.Success(cachedModels)
                }
            } catch (e: Exception) {
                // Fallback to known models
                cachedModels = listOf(
                    ModelInfo("claude-3-5-sonnet-20241022", "Claude 3.5 Sonnet", providerId, 200000, true, true, isFree = false),
                    ModelInfo("claude-3-5-haiku-20241022", "Claude 3.5 Haiku", providerId, 200000, true, true, isFree = false)
                )
                Result.Success(cachedModels)
            }
        }
    }

    override fun getCachedModels(): List<ModelInfo> = cachedModels

    override suspend fun ping(): Result<ProviderHealth> {
        return withContext(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            try {
                val testModel = cachedModels.firstOrNull()?.id ?: "claude-3-5-sonnet-20241022"
                val body = buildAnthropicRequestBody(ChatCompletionRequest(
                    model = testModel,
                    messages = listOf(ChatMessage("user", "ping")),
                    maxTokens = 5,
                    stream = false
                ))
                val httpRequest = Request.Builder()
                    .url(chatUrl)
                    .addHeader("x-api-key", apiKeyProvider() ?: "")
                    .addHeader("anthropic-version", "2023-06-01")
                    .addHeader("Content-Type", "application/json")
                    .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                okHttpClient.newCall(httpRequest).execute().use { response ->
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

    override fun supportsVision(modelId: String): Boolean = true
    override fun supportsTools(modelId: String): Boolean = true
    override fun getMaxContext(modelId: String): Int = 200000

    private fun buildAnthropicRequestBody(request: ChatCompletionRequest): JsonObject {
        val root = JsonObject()
        root.addProperty("model", request.model)
        root.addProperty("max_tokens", request.maxTokens ?: 4096)
        root.addProperty("temperature", request.temperature)
        root.addProperty("top_p", request.topP)
        root.addProperty("stream", request.stream)

        val systemPrompt = request.messages.find { it.role == "system" }?.content
        systemPrompt?.let { root.addProperty("system", it) }

        val messages = request.messages.filter { it.role != "system" }.map { msg ->
            val m = JsonObject()
            m.addProperty("role", if (msg.role == "assistant") "assistant" else "user")
            val content = JsonObject()
            content.addProperty("type", "text")
            content.addProperty("text", msg.content)
            val contentArray = JsonParser.parseString(json.encodeToString(listOf(content))).asJsonArray
            m.add("content", contentArray)
            m
        }
        root.add("messages", JsonParser.parseString(json.encodeToString(messages)).asJsonArray)

        // Tools
        request.tools?.let { tools ->
            val toolArray = tools.map { t ->
                val tool = JsonObject()
                tool.addProperty("name", t.function.name)
                tool.addProperty("description", t.function.description)
                tool.add("input_schema", JsonParser.parseString(json.encodeToString(t.function.parameters)).asJsonObject)
                tool
            }
            root.add("tools", JsonParser.parseString(json.encodeToString(toolArray)).asJsonArray)
        }

        return root
    }

    private fun parseAnthropicSseData(data: String): StreamEvent? {
        return try {
            val obj = JsonParser.parseString(data).asJsonObject
            val eventType = obj.get("type")?.asString ?: return null

            when (eventType) {
                "content_block_delta" -> {
                    val delta = obj.getAsJsonObject("delta")
                    val deltaType = delta.get("type")?.asString
                    when (deltaType) {
                        "text_delta" -> {
                            val text = delta.get("text")?.asString
                            if (text != null && text.isNotBlank()) return StreamEvent.Content(text)
                        }
                        "input_json_delta" -> {
                            val partialJson = delta.get("partial_json")?.asString
                            if (partialJson != null && partialJson.isNotBlank()) {
                                // Accumulate partial JSON for tool calls
                                // For now, emit as tool call chunk
                                return StreamEvent.ToolCallChunk(0, partialJson)
                            }
                        }
                    }
                }
                "content_block_start" -> {
                    val contentBlock = obj.getAsJsonObject("content_block")
                    val blockType = contentBlock.get("type")?.asString
                    if (blockType == "tool_use") {
                        val id = contentBlock.get("id")?.asString
                        val name = contentBlock.get("name")?.asString
                        val input = contentBlock.get("input")?.toString() ?: "{}"
                        if (id != null && name != null) {
                            return StreamEvent.ToolCall(ToolCall(id, FunctionCall(name, input)))
                        }
                    }
                }
                "message_delta" -> {
                    val delta = obj.getAsJsonObject("delta")
                    val stopReason = delta.get("stop_reason")?.asString
                    if (stopReason != null) {
                        val usage = obj.getAsJsonObject("usage")?.let { u ->
                            Usage(
                                promptTokens = u.get("input_tokens")?.asInt ?: 0,
                                completionTokens = u.get("output_tokens")?.asInt ?: 0,
                                totalTokens = (u.get("input_tokens")?.asInt ?: 0) + (u.get("output_tokens")?.asInt ?: 0)
                            )
                        }
                        return StreamEvent.Finish(stopReason, usage)
                    }
                }
                "message_stop" -> {
                    return StreamEvent.Finish("stop", null)
                }
                "error" -> {
                    val error = obj.getAsJsonObject("error")
                    val code = error.get("type")?.asString ?: "error"
                    val msg = error.get("message")?.asString ?: "Unknown error"
                    return StreamEvent.Error(500, msg, code)
                }
            }
            null
        } catch (e: Exception) {
            StreamEvent.Raw(data)
        }
    }

    private fun parseAnthropicResponse(body: String, modelId: String): ChatCompletionResponse {
        val obj = JsonParser.parseString(body).asJsonObject
        val content = obj.getAsJsonArray("content")
        var text = ""
        var toolCalls: List<ToolCall>? = null
        content?.forEach { block ->
            val b = block.asJsonObject
            val type = b.get("type")?.asString
            when (type) {
                "text" -> text += b.get("text")?.asString ?: ""
                "tool_use" -> {
                    toolCalls = toolCalls ?: mutableListOf()
                    toolCalls!!.add(ToolCall(
                        id = b.get("id")?.asString ?: "call_${System.currentTimeMillis()}",
                        function = FunctionCall(
                            name = b.get("name")?.asString ?: "",
                            arguments = b.get("input")?.toString() ?: "{}"
                        )
                    ))
                }
            }
        }
        val stopReason = obj.get("stop_reason")?.asString ?: "stop"
        val usage = obj.getAsJsonObject("usage")?.let { u ->
            Usage(
                promptTokens = u.get("input_tokens")?.asInt ?: 0,
                completionTokens = u.get("output_tokens")?.asInt ?: 0,
                totalTokens = (u.get("input_tokens")?.asInt ?: 0) + (u.get("output_tokens")?.asInt ?: 0)
            )
        }
        val choice = Choice(0, ChatMessage("assistant", text, toolCalls), null, stopReason)
        return ChatCompletionResponse(
            id = obj.get("id")?.asString ?: "anthropic-${System.currentTimeMillis()}",
            created = System.currentTimeMillis() / 1000,
            model = modelId,
            choices = listOf(choice),
            usage = usage
        )
    }
}