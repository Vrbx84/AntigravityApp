package com.alam.antigravity.llm

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class ModelDiscovery(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    fun fetchModels(provider: ProviderConfig, apiKey: String?): ModelsFetchResult {
        val base = provider.normalizedBaseUrl()
        if (base.isBlank() || base == "https://") {
            return ModelsFetchResult(false, message = "Enter a valid Base URL first.")
        }
        return when (provider.protocol) {
            WireProtocol.GEMINI_NATIVE -> fetchGeminiModels(provider, base, apiKey)
            WireProtocol.ANTHROPIC_NATIVE -> fetchAnthropicModels(provider, base, apiKey)
            WireProtocol.OPENAI_COMPATIBLE -> fetchOpenAiModels(provider, base, apiKey)
        }
    }

    private fun fetchOpenAiModels(
        provider: ProviderConfig,
        base: String,
        apiKey: String?
    ): ModelsFetchResult {
        val url = when {
            base.endsWith("/models") -> base
            base.endsWith("/chat/completions") -> base.removeSuffix("/chat/completions") + "/models"
            else -> "$base/models"
        }
        val reqBuilder = Request.Builder().url(url).get().header("Accept", "application/json")
        if (!apiKey.isNullOrBlank()) {
            reqBuilder.header(
                provider.authHeaderName.ifBlank { "Authorization" },
                "${provider.authPrefix}$apiKey"
            )
        }
        provider.extraHeadersMap().forEach { (k, v) -> reqBuilder.header(k, v) }

        return try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return ModelsFetchResult(false, message = "HTTP ${resp.code}: ${raw.ifBlank { "Could not list models" }}")
                }
                val obj = JSONObject(raw)
                val isOpenRouter = base.contains("openrouter.ai", ignoreCase = true)
                val dataArr = obj.optJSONArray("data")
                val ollamaArr = obj.optJSONArray("models")
                val list = buildList {
                    if (dataArr != null) {
                        for (i in 0 until dataArr.length()) {
                            val m = dataArr.optJSONObject(i) ?: continue
                            val id = m.optString("id").trim()
                            if (id.isBlank()) continue
                            val name = m.optString("name", id).ifBlank { id }
                            val contextLength = m.optInt("context_length", 0)
                            val arch = m.optJSONObject("architecture")
                            val inputMods = arch?.optJSONArray("input_modalities")
                            val hasImageMod = if (inputMods != null) {
                                (0 until inputMods.length()).any {
                                    inputMods.optString(it).equals("image", ignoreCase = true)
                                }
                            } else {
                                guessVision(id)
                            }
                            val supportedParams = m.optJSONArray("supported_parameters")
                            val hasTools = if (supportedParams != null) {
                                (0 until supportedParams.length()).any {
                                    supportedParams.optString(it).equals("tools", ignoreCase = true)
                                }
                            } else {
                                guessTools(id)
                            }
                            val pricing = m.optJSONObject("pricing")
                            val isFree = id.endsWith(":free") ||
                                (isOpenRouter && pricing != null &&
                                    pricing.optString("prompt").toDoubleOrNull() == 0.0 &&
                                    pricing.optString("completion").toDoubleOrNull() == 0.0)
                            add(
                                ModelInfo(
                                    id = id,
                                    name = name,
                                    contextLength = contextLength,
                                    supportsVision = hasImageMod,
                                    supportsTools = hasTools,
                                    isFree = isFree
                                )
                            )
                        }
                    } else if (ollamaArr != null) {
                        for (i in 0 until ollamaArr.length()) {
                            val m = ollamaArr.optJSONObject(i) ?: continue
                            val id = m.optString("name").ifBlank { m.optString("model") }.trim()
                            if (id.isBlank()) continue
                            add(
                                ModelInfo(
                                    id = id,
                                    name = id,
                                    supportsVision = guessVision(id),
                                    supportsTools = guessTools(id),
                                    isFree = true
                                )
                            )
                        }
                    }
                }.sortedWith(compareByDescending<ModelInfo> { it.isFree }.thenBy { it.id.lowercase() })

                if (list.isEmpty()) {
                    ModelsFetchResult(false, message = "Endpoint returned 0 models.")
                } else {
                    ModelsFetchResult(true, models = list, message = "Loaded ${list.size} models.")
                }
            }
        } catch (e: IOException) {
            ModelsFetchResult(false, message = "Network error: ${e.message ?: "connection failed"}")
        } catch (e: Exception) {
            ModelsFetchResult(false, message = "Parse error: ${e.message ?: e::class.java.simpleName}")
        }
    }

    private fun fetchGeminiModels(
        provider: ProviderConfig,
        base: String,
        apiKey: String?
    ): ModelsFetchResult {
        if (apiKey.isNullOrBlank()) {
            return ModelsFetchResult(false, message = "Add your Gemini API key first.")
        }
        val url = "$base/models?pageSize=100"
        val reqBuilder = Request.Builder()
            .url(url)
            .get()
            .header(provider.authHeaderName.ifBlank { "x-goog-api-key" }, "${provider.authPrefix}$apiKey")
        provider.extraHeadersMap().forEach { (k, v) -> reqBuilder.header(k, v) }

        return try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return ModelsFetchResult(false, message = "HTTP ${resp.code}: ${raw.ifBlank { "Could not list Gemini models" }}")
                }
                val arr = JSONObject(raw).optJSONArray("models")
                val list = buildList {
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val m = arr.optJSONObject(i) ?: continue
                            val methods = m.optJSONArray("supportedGenerationMethods")
                            val canGenerate = methods == null || (0 until methods.length()).any {
                                methods.optString(it) == "generateContent"
                            }
                            if (!canGenerate) continue
                            val id = m.optString("name").removePrefix("models/").trim()
                            if (id.isBlank()) continue
                            add(
                                ModelInfo(
                                    id = id,
                                    name = m.optString("displayName", id).ifBlank { id },
                                    contextLength = m.optInt("inputTokenLimit", 0),
                                    supportsVision = !id.contains("embedding", ignoreCase = true) && !id.contains("aqa", ignoreCase = true),
                                    supportsTools = true
                                )
                            )
                        }
                    }
                }.sortedBy { it.id.lowercase() }

                if (list.isEmpty()) {
                    ModelsFetchResult(false, message = "No generateContent models found.")
                } else {
                    ModelsFetchResult(true, models = list, message = "Loaded ${list.size} Gemini models.")
                }
            }
        } catch (e: IOException) {
            ModelsFetchResult(false, message = "Network error: ${e.message ?: "connection failed"}")
        } catch (e: Exception) {
            ModelsFetchResult(false, message = "Parse error: ${e.message ?: e::class.java.simpleName}")
        }
    }

    private fun fetchAnthropicModels(
        provider: ProviderConfig,
        base: String,
        apiKey: String?
    ): ModelsFetchResult {
        val fallback = listOf(
            ModelInfo("claude-sonnet-4-20250514", "Claude Sonnet 4", 200000, supportsVision = true, supportsTools = true),
            ModelInfo("claude-opus-4-20250514", "Claude Opus 4", 200000, supportsVision = true, supportsTools = true),
            ModelInfo("claude-3-7-sonnet-latest", "Claude 3.7 Sonnet", 200000, supportsVision = true, supportsTools = true),
            ModelInfo("claude-3-5-haiku-latest", "Claude 3.5 Haiku", 200000, supportsVision = true, supportsTools = true)
        )
        if (apiKey.isNullOrBlank()) {
            return ModelsFetchResult(false, message = "Add your Anthropic API key first.")
        }
        val url = "$base/models"
        val reqBuilder = Request.Builder()
            .url(url)
            .get()
            .header(provider.authHeaderName.ifBlank { "x-api-key" }, "${provider.authPrefix}$apiKey")
            .header("anthropic-version", "2023-06-01")
        provider.extraHeadersMap().forEach { (k, v) -> reqBuilder.header(k, v) }

        return try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return ModelsFetchResult(
                        true,
                        models = fallback,
                        message = "Loaded default Claude models (HTTP ${resp.code} on live list)."
                    )
                }
                val arr = JSONObject(raw).optJSONArray("data")
                val list = buildList {
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val m = arr.optJSONObject(i) ?: continue
                            val id = m.optString("id").trim()
                            if (id.isBlank()) continue
                            add(
                                ModelInfo(
                                    id = id,
                                    name = m.optString("display_name", id).ifBlank { id },
                                    contextLength = 200000,
                                    supportsVision = true,
                                    supportsTools = true
                                )
                            )
                        }
                    }
                }
                val finalList = list.ifEmpty { fallback }
                ModelsFetchResult(true, models = finalList, message = "Loaded ${finalList.size} Claude models.")
            }
        } catch (_: Exception) {
            ModelsFetchResult(true, models = fallback, message = "Loaded default Claude models.")
        }
    }

    private fun guessVision(id: String): Boolean {
        val lower = id.lowercase()
        return lower.contains("vision") ||
            lower.contains("vl") ||
            lower.contains("gpt-4o") ||
            lower.contains("gpt-4.1") ||
            lower.contains("gemini") ||
            lower.contains("claude-3") ||
            lower.contains("claude-4") ||
            lower.contains("pixtral") ||
            lower.contains("llava")
    }

    private fun guessTools(id: String): Boolean {
        val lower = id.lowercase()
        return !lower.contains("embed") && !lower.contains("whisper") && !lower.contains("tts")
    }
}
