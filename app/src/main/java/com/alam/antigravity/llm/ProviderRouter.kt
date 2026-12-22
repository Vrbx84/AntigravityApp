package com.alam.antigravity.llm

import com.alam.antigravity.data.db.AppDatabase
import com.alam.antigravity.data.prefs.AppSettings
import com.alam.antigravity.data.security.KeystoreVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Orchestrates multi-provider BYOK routing, Model Slot binding, auto-failover,
 * live /models discovery, ping checks, and SQLite usage/latency logging.
 */
class ProviderRouter(
    private val db: AppDatabase,
    private val vault: KeystoreVault,
    private val settings: AppSettings,
    private val engine: StreamEngine = StreamEngine(),
    private val discovery: ModelDiscovery = ModelDiscovery()
) {
    fun cancelActive() = engine.cancelActive()

    fun isProviderReady(provider: ProviderConfig): Boolean {
        if (!provider.enabled || provider.selectedModel.isBlank()) return false
        return !provider.requiresKey || vault.hasKey(provider.id)
    }

    fun resolveCandidateChain(
        slot: ModelSlot,
        explicitProviderId: String? = null,
        explicitModelId: String? = null
    ): List<Pair<ProviderConfig, String>> {
        val providers = db.getProviders().filter { it.enabled }
        val ready = providers.filter { !it.requiresKey || vault.hasKey(it.id) }
        val chain = LinkedHashMap<String, Pair<ProviderConfig, String>>()

        fun push(p: ProviderConfig?, m: String?) {
            if (p == null) return
            val model = m?.trim().orEmpty().ifBlank { p.selectedModel.trim() }
            if (model.isBlank()) return
            if (p.requiresKey && !vault.hasKey(p.id)) return
            chain.putIfAbsent(p.id, p to model)
        }

        if (!explicitProviderId.isNullOrBlank()) {
            push(ready.firstOrNull { it.id == explicitProviderId }, explicitModelId)
        }

        settings.parseSlot(slot)?.let { (slotProviderId, slotModelId) ->
            push(ready.firstOrNull { it.id == slotProviderId }, slotModelId)
        }

        // Priority-ordered failover chain across remaining configured providers
        ready.sortedByDescending { it.priority }.forEach { p ->
            if (slot == ModelSlot.VISION) {
                val visionModel = p.cachedModels.firstOrNull { it.supportsVision }?.id
                if (visionModel != null) push(p, visionModel)
            } else {
                push(p, p.selectedModel)
            }
        }

        return chain.values.toList()
    }

    suspend fun streamWithFailover(
        slot: ModelSlot,
        messages: List<MessageRecord>,
        explicitProviderId: String? = null,
        explicitModelId: String? = null,
        onTargetSelected: (ProviderConfig, String) -> Unit = { _, _ -> },
        onResetPartial: () -> Unit = {},
        onDelta: (String) -> Unit,
        onReasoning: (String) -> Unit = {}
    ): StreamUpdate = withContext(Dispatchers.IO) {
        val candidates = resolveCandidateChain(slot, explicitProviderId, explicitModelId)
        if (candidates.isEmpty()) {
            return@withContext StreamUpdate.Failed(
                "No ready provider configured. Open Settings → Models & Usage to add an API key and select a model."
            )
        }

        val sysPrompt = settings.state.value.systemPrompt
        var lastFailure: StreamUpdate.Failed? = null

        for ((index, target) in candidates.withIndex()) {
            val (provider, modelId) = target
            val apiKey = if (provider.requiresKey) vault.getKey(provider.id) else null
            if (index > 0) onResetPartial()
            onTargetSelected(provider, modelId)

            val result = engine.stream(
                provider = provider,
                modelId = modelId,
                apiKey = apiKey,
                systemPrompt = sysPrompt,
                messages = messages,
                onDelta = onDelta,
                onReasoning = onReasoning
            )

            when (result) {
                is StreamUpdate.Completed -> {
                    db.recordProviderStats(
                        providerId = provider.id,
                        latencyMs = result.latencyMs,
                        promptTokens = result.promptTokens,
                        completionTokens = result.completionTokens,
                        errorText = ""
                    )
                    db.insertUsageLog(
                        UsageLogRecord(
                            providerId = provider.id,
                            providerName = provider.displayName,
                            modelId = modelId,
                            promptTokens = result.promptTokens,
                            completionTokens = result.completionTokens,
                            latencyMs = result.latencyMs,
                            success = true
                        )
                    )
                    return@withContext result
                }
                is StreamUpdate.Failed -> {
                    db.recordProviderStats(
                        providerId = provider.id,
                        latencyMs = 0L,
                        promptTokens = 0,
                        completionTokens = 0,
                        errorText = result.message
                    )
                    db.insertUsageLog(
                        UsageLogRecord(
                            providerId = provider.id,
                            providerName = provider.displayName,
                            modelId = modelId,
                            promptTokens = 0,
                            completionTokens = 0,
                            latencyMs = 0L,
                            success = false,
                            errorSummary = result.message.take(240)
                        )
                    )
                    lastFailure = result
                    val hasNext = index < candidates.lastIndex
                    if (result.retryable && hasNext) {
                        continue
                    }
                    return@withContext result
                }
                else -> Unit
            }
        }

        lastFailure ?: StreamUpdate.Failed("All providers failed.")
    }

    suspend fun testPing(provider: ProviderConfig): PingResult = withContext(Dispatchers.IO) {
        val apiKey = if (provider.requiresKey) vault.getKey(provider.id) else null
        val res = engine.ping(provider, provider.selectedModel, apiKey)
        db.recordProviderStats(
            providerId = provider.id,
            latencyMs = if (res.success) res.latencyMs else 0L,
            promptTokens = 0,
            completionTokens = 0,
            errorText = if (res.success) "" else res.message
        )
        res
    }

    suspend fun fetchAndCacheModels(provider: ProviderConfig): ModelsFetchResult = withContext(Dispatchers.IO) {
        val apiKey = if (provider.requiresKey) vault.getKey(provider.id) else null
        val res = discovery.fetchModels(provider, apiKey)
        if (res.success) {
            val chosenModel = provider.selectedModel.ifBlank { res.models.firstOrNull()?.id.orEmpty() }
            val updated = provider.copy(
                cachedModels = res.models,
                selectedModel = chosenModel,
                lastModelsFetch = System.currentTimeMillis(),
                lastError = ""
            )
            db.upsertProvider(updated)
        } else {
            db.upsertProvider(provider.copy(lastError = res.message))
        }
        res
    }

    fun findDirectSttProvider(): ProviderConfig? {
        val ready = db.getProviders()
            .filter { it.enabled && it.requiresKey && vault.hasKey(it.id) && engine.supportsDirectAudioStt(it) }
        return ready.firstOrNull { it.baseUrl.contains("api.groq.com", ignoreCase = true) }
            ?: ready.firstOrNull { it.protocol == WireProtocol.GEMINI_NATIVE }
            ?: ready.firstOrNull { it.baseUrl.contains("api.openai.com", ignoreCase = true) }
            ?: ready.firstOrNull()
    }

    fun hasDirectAudioStt(): Boolean = findDirectSttProvider() != null

    suspend fun transcribeWav(wavBytes: ByteArray, languageTag: String): Result<String> =
        withContext(Dispatchers.IO) {
            val sttProvider = findDirectSttProvider()
                ?: return@withContext Result.failure(IllegalStateException("No audio-capable STT key configured"))
            val apiKey = vault.getKey(sttProvider.id)
                ?: return@withContext Result.failure(IllegalStateException("Missing API key"))
            engine.transcribeWav(sttProvider, apiKey, wavBytes, languageTag)
        }

    suspend fun streamWithCustomSystem(
        slot: ModelSlot,
        systemPrompt: String,
        messages: List<MessageRecord>,
        onTargetSelected: (ProviderConfig, String) -> Unit = { _, _ -> },
        onResetPartial: () -> Unit = {},
        onDelta: (String) -> Unit,
        onReasoning: (String) -> Unit = {}
    ): StreamUpdate = withContext(Dispatchers.IO) {
        val candidates = resolveCandidateChain(slot)
        if (candidates.isEmpty()) {
            return@withContext StreamUpdate.Failed(
                "No ready provider configured. Open Settings → Models & Usage to add an API key and select a model."
            )
        }
        var lastFailure: StreamUpdate.Failed? = null
        for ((index, target) in candidates.withIndex()) {
            val (provider, modelId) = target
            val apiKey = if (provider.requiresKey) vault.getKey(provider.id) else null
            if (index > 0) onResetPartial()
            onTargetSelected(provider, modelId)
            val result = engine.stream(
                provider = provider,
                modelId = modelId,
                apiKey = apiKey,
                systemPrompt = systemPrompt,
                messages = messages,
                onDelta = onDelta,
                onReasoning = onReasoning
            )
            when (result) {
                is StreamUpdate.Completed -> {
                    db.recordProviderStats(provider.id, result.latencyMs, result.promptTokens, result.completionTokens, "")
                    db.insertUsageLog(
                        UsageLogRecord(
                            providerId = provider.id,
                            providerName = provider.displayName,
                            modelId = modelId,
                            promptTokens = result.promptTokens,
                            completionTokens = result.completionTokens,
                            latencyMs = result.latencyMs,
                            success = true
                        )
                    )
                    return@withContext result
                }
                is StreamUpdate.Failed -> {
                    db.recordProviderStats(provider.id, 0L, 0, 0, result.message)
                    db.insertUsageLog(
                        UsageLogRecord(
                            providerId = provider.id,
                            providerName = provider.displayName,
                            modelId = modelId,
                            promptTokens = 0,
                            completionTokens = 0,
                            latencyMs = 0L,
                            success = false,
                            errorSummary = result.message.take(240)
                        )
                    )
                    lastFailure = result
                    if (result.retryable && index < candidates.lastIndex) continue
                    return@withContext result
                }
                else -> Unit
            }
        }
        lastFailure ?: StreamUpdate.Failed("All providers failed.")
    }
}
