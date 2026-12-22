package com.alam.antigravity.llm

import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.Flow

/**
 * Unified LLM Adapter Interface
 * All providers implement this for streaming chat + tool calling
 */
interface LlmAdapter {

    /** Provider identifier */
    val providerId: String

    /** Wire protocol */
    val wireProtocol: WireProtocol

    /** Check if provider is configured and ready */
    fun isConfigured(): Boolean

    /** Get API key from vault (if needed) */
    suspend fun getApiKey(): String?

    /** Stream chat completion */
    fun streamChat(request: ChatCompletionRequest): ReceiveChannel<StreamEvent>

    /** Non-streaming chat completion (for testing/ping) */
    suspend fun chat(request: ChatCompletionRequest): ChatCompletionResponse

    /** Fetch and cache available models */
    suspend fun fetchModels(): Result<List<ModelInfo>>

    /** Get cached models */
    fun getCachedModels(): List<ModelInfo>

    /** Test connectivity with a simple ping */
    suspend fun ping(): Result<ProviderHealth>

    /** Estimate token count for a message list */
    suspend fun countTokens(messages: List<ChatMessage>, modelId: String): Int

    /** Validate model supports required features */
    fun supportsVision(modelId: String): Boolean

    fun supportsTools(modelId: String): Boolean

    fun getMaxContext(modelId: String): Int
}

/**
 * Result wrapper for operations that can fail
 */
sealed interface Result<out T> {
    data class Success<out T>(val value: T) : Result<T>
    data class Failure(val error: Throwable) : Result<Nothing>
}

extension <T> Result<T> {
    fun onSuccess(action: (T) -> Unit): Result<T> {
        if (this is Success) action(value)
        return this
    }
    fun onFailure(action: (Throwable) -> Unit): Result<T> {
        if (this is Failure) action(error)
        return this
    }
    fun getOrNull(): T? = if (this is Success) value else null
    fun getOrElse(default: T): T = if (this is Success) value else default
    fun getOrThrow(): T = if (this is Success) value else throw error
}