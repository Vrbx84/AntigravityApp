package com.alam.antigravity.llm

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/**
 * Core data models for multi-provider LLM support
 */

@Serializable
data class ProviderConfig(
    val providerId: String,
    val displayName: String,
    val baseUrl: String,
    val wireProtocol: WireProtocol,
    val authHeaderName: String = "Authorization",
    val authPrefix: String = "Bearer ",
    val extraHeaders: Map<String, String> = emptyMap(),
    val isEnabled: Boolean = true,
    val priority: Int = 0,
    val supportsVision: Boolean = false,
    val supportsTools: Boolean = false,
    val maxContextTokens: Int = 0,
    val lastModelsFetch: Long = 0,
    val modelsJson: String = "{}"
)

enum class WireProtocol {
    OPENAI_COMPATIBLE,
    GEMINI_NATIVE,
    ANTHROPIC_NATIVE,
    LOCAL_LITERT
}

@Serializable
data class ModelInfo(
    val id: String,
    val name: String,
    val providerId: String,
    val contextLength: Int = 0,
    val supportsVision: Boolean = false,
    val supportsTools: Boolean = false,
    val supportsStreaming: Boolean = true,
    val inputModalities: List<String> = listOf("text"),
    val outputModalities: List<String> = listOf("text"),
    val pricing: ModelPricing? = null,
    val isFree: Boolean = false,
    val isExacto: Boolean = false, // OpenRouter exacto flag for reliable tool calling
    val description: String = ""
)

@Serializable
data class ModelPricing(
    val promptPer1MTokens: Double = 0.0,
    val completionPer1MTokens: Double = 0.0,
    val requestFee: Double = 0.0
)

@Serializable
data class SlotConfig(
    val slotName: SlotName,
    val providerId: String?,
    val modelId: String?,
    val isAuto: Boolean = true
)

enum class SlotName {
    MAIN,        // Main chat slot
    CODER,       // Coding / tool calling slot
    FAST,        // Fast / router slot
    VISION,      // Vision slot
    SUMMARIZER   // Summarization slot
}

@Serializable
data class ChatMessage(
    val role: String, // "user", "assistant", "system", "tool"
    val content: String,
    val toolCalls: List<ToolCall>? = null,
    val toolCallId: String? = null,
    val name: String? = null
)

@Serializable
data class ToolCall(
    val id: String,
    val type: String = "function",
    val function: FunctionCall
)

@Serializable
data class FunctionCall(
    val name: String,
    val arguments: String // JSON string
)

@Serializable
data class ToolResult(
    val toolCallId: String,
    val content: String,
    val isError: Boolean = false
)

@Serializable
data class ChatCompletionRequest(
    val model: String,
    val messages: List<ChatMessage>,
    val temperature: Float = 0.7f,
    val maxTokens: Int? = null,
    val topP: Float = 1.0f,
    val stream: Boolean = true,
    val tools: List<ToolDefinition>? = null,
    val toolChoice: Any? = null, // "auto", "none", or specific tool
    val stop: List<String>? = null,
    val presencePenalty: Float = 0.0f,
    val frequencyPenalty: Float = 0.0f,
    val responseFormat: Map<String, Any>? = null
)

@Serializable
data class ToolDefinition(
    val type: String = "function",
    val function: FunctionDefinition
)

@Serializable
data class FunctionDefinition(
    val name: String,
    val description: String,
    val parameters: Map<String, Any> // JSON Schema
)

@Serializable
data class ChatCompletionResponse(
    val id: String,
    val object: String = "chat.completion",
    val created: Long,
    val model: String,
    val choices: List<Choice>,
    val usage: Usage? = null,
    val systemFingerprint: String? = null
)

@Serializable
data class Choice(
    val index: Int,
    val message: ChatMessage?,
    val delta: Delta?,
    val finishReason: String?,
    val logprobs: Any? = null
)

@Serializable
data class Delta(
    val role: String? = null,
    val content: String? = null,
    val toolCalls: List<ToolCallDelta>? = null
)

@Serializable
data class ToolCallDelta(
    val index: Int,
    val id: String? = null,
    val type: String? = null,
    val function: FunctionCallDelta? = null
)

@Serializable
data class FunctionCallDelta(
    val name: String? = null,
    val arguments: String? = null
)

@Serializable
data class Usage(
    val promptTokens: Int,
    val completionTokens: Int,
    val totalTokens: Int,
    val promptTokensDetails: PromptTokensDetails? = null,
    val completionTokensDetails: CompletionTokensDetails? = null
)

@Serializable
data class PromptTokensDetails(
    val cachedTokens: Int = 0
)

@Serializable
data class CompletionTokensDetails(
    val reasoningTokens: Int = 0
)

// OpenRouter /models response
@Serializable
data class ModelsResponse(
    val data: List<OpenRouterModel>
)

@Serializable
data class OpenRouterModel(
    val id: String,
    val name: String,
    val description: String = "",
    val contextLength: Int = 0,
    val architecture: ModelArchitecture? = null,
    val pricing: ModelPricing? = null,
    val topProvider: TopProvider? = null,
    val perRequestLimits: PerRequestLimits? = null
)

@Serializable
data class ModelArchitecture(
    val inputModalities: List<String> = listOf("text"),
    val outputModalities: List<String> = listOf("text"),
    val tokenizer: String? = null,
    val instructType: String? = null
)

@Serializable
data class TopProvider(
    val isFree: Boolean = false,
    val maxCompletionTokens: Int = 0,
    val contextLength: Int = 0
)

@Serializable
data class PerRequestLimits(
    val promptTokens: Int = 0,
    val completionTokens: Int = 0
)

// Streaming event
sealed interface StreamEvent {
    data class Content(val text: String) : StreamEvent
    data class ToolCall(val toolCall: ToolCall) : StreamEvent
    data class ToolCallChunk(val index: Int, val argumentsChunk: String) : StreamEvent
    data class Finish(val finishReason: String, val usage: Usage?) : StreamEvent
    data class Error(val code: Int, val message: String, val type: String?) : StreamEvent
    data class Raw(val line: String) : StreamEvent
    object Done : StreamEvent
}

// Provider health
@Serializable
data class ProviderHealth(
    val providerId: String,
    val isHealthy: Boolean,
    val latencyMs: Long,
    val lastChecked: Long,
    val error: String?
)

// JSON helper
object LlmJson {
    val default = Json { ignoreUnknownKeys = true; allowSpecialFloatingPointValues = true }
    val strict = Json { ignoreUnknownKeys = false; allowSpecialFloatingPointValues = false }
}