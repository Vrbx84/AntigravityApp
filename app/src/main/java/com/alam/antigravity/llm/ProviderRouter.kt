package com.alam.antigravity.llm

import com.alam.antigravity.data.db.AppDatabase
import com.alam.antigravity.data.prefs.SettingsStore
import com.alam.antigravity.data.security.TinkVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * ProviderRouter - Multi-provider routing with slot binding and auto-failover
 * Slots: MAIN, CODER, FAST, VISION, SUMMARIZER
 */
class ProviderRouter(
    private val db: AppDatabase,
    private val settingsStore: SettingsStore,
    private val tinkVault: TinkVault,
    private val adapters: Map<String, LlmAdapter>,
    private val modelDiscovery: ModelDiscovery
) {

    private val _slotConfigs = MutableStateFlow<Map<SlotName, SlotConfig>>(emptyMap())
    val slotConfigs = _slotConfigs.asStateFlow()

    private val _activeAdapter = MutableStateFlow<LlmAdapter?>(null)
    val activeAdapter = _activeAdapter.asStateFlow()

    private val _currentSlot = MutableStateFlow<SlotName>(SlotName.MAIN)
    val currentSlot = _currentSlot.asStateFlow()

    init {
        loadSlots()
        observeSettings()
    }

    /** Initialize slot configurations from settings */
    private fun loadSlots() {
        val slots = SlotName.values().associateWith { slot ->
            SlotConfig(slot, null, null, true)
        }
        _slotConfigs.value = slots
    }

    /** Observe settings for slot changes */
    private fun observeSettings() {
        // SettingsStore activeSlotsJson flow will update slots
    }

    /** Get adapter for current slot */
    fun getAdapterForSlot(slot: SlotName): LlmAdapter? {
        val config = _slotConfigs.value[slot]
        config?.let { slotConfig ->
            slotConfig.providerId?.let { providerId ->
                return adapters[providerId]
            }
        }
        // Fallback: first configured adapter
        return adapters.values.firstOrNull { it.isConfigured() }
    }

    /** Get adapter for specific provider/model */
    fun getAdapter(providerId: String, modelId: String): LlmAdapter? {
        return adapters[providerId]?.also { adapter ->
            if (adapter.isConfigured()) {
                _activeAdapter.value = adapter
            }
        }
    }

    /** Set active slot */
    fun setActiveSlot(slot: SlotName) {
        _currentSlot.value = slot
        val adapter = getAdapterForSlot(slot)
        _activeAdapter.value = adapter
    }

    /** Bind a provider/model to a slot */
    suspend fun bindSlot(slot: SlotName, providerId: String, modelId: String, isAuto: Boolean = true) {
        val config = SlotConfig(slot, providerId, modelId, isAuto)
        _slotConfigs.value = _slotConfigs.value + (slot to config)
        persistSlot(config)
        if (slot == _currentSlot.value) {
            _activeAdapter.value = adapters[providerId]
        }
    }

    /** Auto-failover chain for a slot */
    suspend fun getFailoverChain(slot: SlotName): List<LlmAdapter> {
        val config = _slotConfigs.value[slot]
        val primary = config?.providerId?.let { adapters[it] } ?: run {
            adapters.values.firstOrNull { it.isConfigured() }
        }
        val fallbacks = adapters.values
            .filter { it.isConfigured() && it != primary }
            .sortedByDescending { it.providerId } // Simple priority for now
        return (primary?.let { listOf(it) } ?: emptyList()) + fallbacks
    }

    /** Execute with auto-failover */
    suspend fun <T> executeWithFailover(slot: SlotName, block: (LlmAdapter) -> Result<T>): Result<T> {
        val chain = getFailoverChain(slot)
        var lastError: Throwable? = null
        
        for (adapter in chain) {
            val result = block(adapter)
            if (result is Result.Success) {
                return result
            } else {
                lastError = result.error
                // Check if error is retryable (429, 5xx, timeout)
                if (isRetryableError(result.error)) {
                    continue // Try next in chain
                } else {
                    return result // Non-retryable, return error
                }
            }
        }
        return Result.Failure(lastError ?: IllegalStateException("No available adapters"))
    }

    private fun isRetryableError(error: Throwable): Boolean {
        val msg = error.message?.lowercase() ?: ""
        return msg.contains("429") || msg.contains("rate limit") || 
               msg.contains("500") || msg.contains("502") || msg.contains("503") || msg.contains("504") ||
               msg.contains("timeout") || msg.contains("timed out")
    }

    private suspend fun persistSlot(config: SlotConfig) {
        withContext(Dispatchers.IO) {
            val json = Json.encodeToString(config)
            db.settingDao().insert(SettingEntity("slot_${config.slotName.name}", json))
        }
    }

    /** Get all available models for UI */
    fun getAllAvailableModels(): List<Pair<String, ModelInfo>> {
        return modelDiscovery.getAllCachedModels().flatMap { (providerId, models) ->
            models.map { model -> providerId to model }
        }
    }

    /** Get models filtered by capability */
    fun getModelsWithVision(): List<Pair<String, ModelInfo>> {
        return getAllAvailableModels().filter { (_, model) -> model.supportsVision }
    }

    fun getModelsWithTools(): List<Pair<String, ModelInfo>> {
        return getAllAvailableModels().filter { (_, model) -> model.supportsTools }
    }
}