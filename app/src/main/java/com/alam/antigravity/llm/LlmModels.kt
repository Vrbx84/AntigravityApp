package com.alam.antigravity.llm

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class WireProtocol(val label: String) {
    OPENAI_COMPATIBLE("OpenAI Compatible"),
    GEMINI_NATIVE("Gemini Native"),
    ANTHROPIC_NATIVE("Anthropic Native");

    companion object {
        fun fromName(name: String?): WireProtocol {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: OPENAI_COMPATIBLE
        }
    }
}

enum class ModelSlot(val title: String, val subtitle: String) {
    MAIN("Main / Chat", "Default conversation model"),
    CODER("Coder / Tools", "Code editing & tool-calling tasks"),
    FAST("Fast / Router", "Quick summaries & low-latency steps"),
    VISION("Vision", "Image-capable models only");

    companion object {
        fun fromName(name: String?): ModelSlot {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: MAIN
        }
    }
}

data class ModelInfo(
    val id: String,
    val name: String = id,
    val contextLength: Int = 0,
    val supportsVision: Boolean = false,
    val supportsTools: Boolean = false,
    val isFree: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("contextLength", contextLength)
        put("supportsVision", supportsVision)
        put("supportsTools", supportsTools)
        put("isFree", isFree)
    }

    companion object {
        fun fromJson(obj: JSONObject): ModelInfo = ModelInfo(
            id = obj.optString("id"),
            name = obj.optString("name", obj.optString("id")),
            contextLength = obj.optInt("contextLength", 0),
            supportsVision = obj.optBoolean("supportsVision", false),
            supportsTools = obj.optBoolean("supportsTools", false),
            isFree = obj.optBoolean("isFree", false)
        )

        fun listToJson(models: List<ModelInfo>): String {
            val arr = JSONArray()
            models.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        fun listFromJson(raw: String?): List<ModelInfo> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id")
                        if (id.isNotBlank()) add(fromJson(obj))
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

data class ProviderConfig(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val protocol: WireProtocol = WireProtocol.OPENAI_COMPATIBLE,
    val baseUrl: String,
    val selectedModel: String = "",
    val authHeaderName: String = "Authorization",
    val authPrefix: String = "Bearer ",
    val extraHeadersJson: String = "{}",
    val requiresKey: Boolean = true,
    val enabled: Boolean = true,
    val priority: Int = 100,
    val avgLatencyMs: Long = 0L,
    val totalCalls: Long = 0L,
    val totalPromptTokens: Long = 0L,
    val totalCompletionTokens: Long = 0L,
    val lastError: String = "",
    val cachedModels: List<ModelInfo> = emptyList(),
    val lastModelsFetch: Long = 0L
) {
    fun extraHeadersMap(): Map<String, String> {
        if (extraHeadersJson.isBlank()) return emptyMap()
        return try {
            val obj = JSONObject(extraHeadersJson)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optString(k)
                    if (k.isNotBlank() && v.isNotBlank()) put(k, v)
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun selectedModelInfo(): ModelInfo? = cachedModels.firstOrNull { it.id == selectedModel }

    fun normalizedBaseUrl(): String = baseUrl.trim().trimEnd('/')
}

data class ProviderPreset(
    val key: String,
    val displayName: String,
    val badge: String,
    val protocol: WireProtocol,
    val baseUrl: String,
    val defaultModel: String,
    val authHeaderName: String,
    val authPrefix: String,
    val requiresKey: Boolean,
    val extraHeadersJson: String = "{}",
    val hint: String
)

object ProviderPresets {
    val all: List<ProviderPreset> = listOf(
        ProviderPreset(
            key = "openrouter",
            displayName = "OpenRouter",
            badge = "OR",
            protocol = WireProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://openrouter.ai/api/v1",
            defaultModel = "openrouter/free",
            authHeaderName = "Authorization",
            authPrefix = "Bearer ",
            requiresKey = true,
            extraHeadersJson = """{"X-Title":"Antigravity Android"}""",
            hint = "480+ models, :free tier, auto vision detection"
        ),
        ProviderPreset(
            key = "nvidia",
            displayName = "NVIDIA NIM",
            badge = "NV",
            protocol = WireProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://integrate.api.nvidia.com/v1",
            defaultModel = "nvidia/llama-3.3-nemotron-super-49b-v1",
            authHeaderName = "Authorization",
            authPrefix = "Bearer ",
            requiresKey = true,
            hint = "Fast open-weight models (nvapi-...)"
        ),
        ProviderPreset(
            key = "gemini",
            displayName = "Google Gemini",
            badge = "GM",
            protocol = WireProtocol.GEMINI_NATIVE,
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            defaultModel = "gemini-2.5-flash",
            authHeaderName = "x-goog-api-key",
            authPrefix = "",
            requiresKey = true,
            hint = "Low-latency native SSE + thinking controls"
        ),
        ProviderPreset(
            key = "anthropic",
            displayName = "Anthropic Claude",
            badge = "CL",
            protocol = WireProtocol.ANTHROPIC_NATIVE,
            baseUrl = "https://api.anthropic.com/v1",
            defaultModel = "claude-sonnet-4-20250514",
            authHeaderName = "x-api-key",
            authPrefix = "",
            requiresKey = true,
            hint = "Native Messages API SSE"
        ),
        ProviderPreset(
            key = "openai",
            displayName = "OpenAI",
            badge = "OA",
            protocol = WireProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://api.openai.com/v1",
            defaultModel = "gpt-4o-mini",
            authHeaderName = "Authorization",
            authPrefix = "Bearer ",
            requiresKey = true,
            hint = "Reference /chat/completions streaming"
        ),
        ProviderPreset(
            key = "groq",
            displayName = "Groq",
            badge = "GQ",
            protocol = WireProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://api.groq.com/openai/v1",
            defaultModel = "llama-3.3-70b-versatile",
            authHeaderName = "Authorization",
            authPrefix = "Bearer ",
            requiresKey = true,
            hint = "Ultra-fast LPU inference"
        ),
        ProviderPreset(
            key = "deepseek",
            displayName = "DeepSeek",
            badge = "DS",
            protocol = WireProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://api.deepseek.com/v1",
            defaultModel = "deepseek-chat",
            authHeaderName = "Authorization",
            authPrefix = "Bearer ",
            requiresKey = true,
            hint = "Strong coding & reasoning"
        ),
        ProviderPreset(
            key = "ollama",
            displayName = "Ollama (Local)",
            badge = "OL",
            protocol = WireProtocol.OPENAI_COMPATIBLE,
            baseUrl = "http://127.0.0.1:11434/v1",
            defaultModel = "llama3.2",
            authHeaderName = "Authorization",
            authPrefix = "Bearer ",
            requiresKey = false,
            hint = "Localhost loopback (no key required)"
        ),
        ProviderPreset(
            key = "custom",
            displayName = "Custom Endpoint",
            badge = "CS",
            protocol = WireProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://",
            defaultModel = "",
            authHeaderName = "Authorization",
            authPrefix = "Bearer ",
            requiresKey = true,
            hint = "Any OpenAI / Gemini / Anthropic proxy"
        )
    )
}

data class ProjectRecord(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class ConversationRecord(
    val id: String = UUID.randomUUID().toString(),
    val projectId: String? = null,
    val title: String,
    val providerId: String? = null,
    val modelId: String? = null,
    val pinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class MessageRecord(
    val id: String = UUID.randomUUID().toString(),
    val conversationId: String,
    val role: String, // "user", "assistant", "system"
    val content: String,
    val providerName: String = "",
    val modelId: String = "",
    val tokensIn: Int = 0,
    val tokensOut: Int = 0,
    val latencyMs: Long = 0L,
    val isError: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class UsageLogRecord(
    val id: String = UUID.randomUUID().toString(),
    val providerId: String,
    val providerName: String,
    val modelId: String,
    val promptTokens: Int,
    val completionTokens: Int,
    val latencyMs: Long,
    val success: Boolean,
    val errorSummary: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

sealed interface StreamUpdate {
    data class Delta(val text: String) : StreamUpdate
    data class Reasoning(val text: String) : StreamUpdate
    data class Completed(
        val fullText: String,
        val promptTokens: Int,
        val completionTokens: Int,
        val latencyMs: Long,
        val providerId: String,
        val providerName: String,
        val modelId: String
    ) : StreamUpdate
    data class Failed(
        val message: String,
        val statusCode: Int = 0,
        val retryable: Boolean = false
    ) : StreamUpdate
}

data class PingResult(
    val success: Boolean,
    val latencyMs: Long,
    val message: String,
    val statusCode: Int = 0
)

data class ModelsFetchResult(
    val success: Boolean,
    val models: List<ModelInfo> = emptyList(),
    val message: String = ""
)
