package com.alam.antigravity.llm

import com.alam.antigravity.data.db.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * ModelDiscovery - Fetches and caches models from all providers
 * Auto-detects vision/tools capabilities from /models response
 */
class ModelDiscovery(
    private val db: AppDatabase,
    private val adapters: Map<String, LlmAdapter>
) {

    private val _modelsCache = MutableStateFlow<Map<String, List<ModelInfo>>>(emptyMap())
    val modelsCache: kotlinx.coroutines.flow.StateFlow<Map<String, List<ModelInfo>>> = _modelsCache

    private val fetchJobs = ConcurrentHashMap<String, kotlinx.coroutines.Job>()

    /** Fetch models for a specific provider */
    suspend fun fetchProviderModels(providerId: String): Result<List<ModelInfo>> {
        val adapter = adapters[providerId] ?: return Result.Failure(IllegalArgumentException("Unknown provider: $providerId"))
        
        // Cancel any existing fetch for this provider
        fetchJobs[providerId]?.cancel()
        
        return withContext(Dispatchers.IO) {
            val result = adapter.fetchModels()
            result.onSuccess { models ->
                updateCache(providerId, models)
                // Persist to DB
                persistProviderModels(providerId, models)
            }
            result
        }
    }

    /** Fetch models for all enabled providers */
    suspend fun fetchAllModels(): Map<String, Result<List<ModelInfo>>> {
        val results = mutableMapOf<String, Result<List<ModelInfo>>>()
        adapters.filter { it.value.isConfigured() }.forEach { (providerId, _) ->
            results[providerId] = fetchProviderModels(providerId)
        }
        return results
    }

    /** Get cached models for a provider */
    fun getCachedModels(providerId: String): List<ModelInfo> {
        return _modelsCache.value[providerId] ?: adapters[providerId]?.getCachedModels() ?: emptyList()
    }

    /** Get all cached models across providers */
    fun getAllCachedModels(): Map<String, List<ModelInfo>> = _modelsCache.value

    /** Check if a model supports vision */
    fun supportsVision(providerId: String, modelId: String): Boolean {
        return getCachedModels(providerId).firstOrNull { it.id == modelId }?.supportsVision == true
    }

    /** Check if a model supports tools */
    fun supportsTools(providerId: String, modelId: String): Boolean {
        return getCachedModels(providerId).firstOrNull { it.id == modelId }?.supportsTools == true
    }

    /** Get max context for a model */
    fun getMaxContext(providerId: String, modelId: String): Int {
        return getCachedModels(providerId).firstOrNull { it.id == modelId }?.contextLength ?: 4096
    }

    private fun updateCache(providerId: String, models: List<ModelInfo>) {
        _modelsCache.value = _modelsCache.value + (providerId to models)
    }

    private suspend fun persistProviderModels(providerId: String, models: List<ModelInfo>) {
        withContext(Dispatchers.IO) {
            val configDao = db.providerConfigDao()
            val existing = configDao.getById(providerId)
            val modelsJson = LlmJson.default.encodeToString(ModelsResponse(models.map { m ->
                OpenRouterModel(
                    id = m.id,
                    name = m.name,
                    description = m.description,
                    contextLength = m.contextLength,
                    architecture = ModelArchitecture(
                        inputModalities = m.inputModalities,
                        outputModalities = m.outputModalities
                    ),
                    pricing = m.pricing,
                    topProvider = TopProvider(
                        isFree = m.isFree,
                        maxCompletionTokens = m.contextLength,
                        contextLength = m.contextLength
                    )
                )
            }))
            
            val updated = existing?.copy(
                modelsJson = modelsJson,
                lastModelsFetch = System.currentTimeMillis(),
                supportsVision = models.any { it.supportsVision },
                supportsTools = models.any { it.supportsTools },
                maxContextTokens = models.maxOfOrNull { it.contextLength } ?: 0
            ) ?: ProviderConfigEntity(
                providerId = providerId,
                displayName = providerId,
                baseUrl = "",
                wireProtocol = "OPENAI_COMPATIBLE",
                authHeaderName = "Authorization",
                modelsJson = modelsJson,
                lastModelsFetch = System.currentTimeMillis(),
                supportsVision = models.any { it.supportsVision },
                supportsTools = models.any { it.supportsTools },
                maxContextTokens = models.maxOfOrNull { it.contextLength } ?: 0
            )
            configDao.insert(updated)
        }
    }

    /** Load cached models from DB on startup */
    suspend fun loadFromDatabase() {
        withContext(Dispatchers.IO) {
            val configs = db.providerConfigDao.getAll()
            val cache = mutableMapOf<String, List<ModelInfo>>()
            configs.forEach { config ->
                if (config.modelsJson.isNotBlank() && config.modelsJson != "{}") {
                    try {
                        val response = LlmJson.default.decodeFromString<ModelsResponse>(config.modelsJson)
                        val models = response.data.map { m ->
                            ModelInfo(
                                id = m.id,
                                name = m.name,
                                providerId = config.providerId,
                                contextLength = m.contextLength,
                                supportsVision = m.architecture?.inputModalities?.contains("image") == true,
                                supportsTools = true,
                                pricing = m.pricing,
                                isFree = m.topProvider?.isFree == true,
                                description = m.description
                            )
                        }
                        cache[config.providerId] = models
                    } catch (e: Exception) {
                        // Ignore parse errors
                    }
                }
            }
            _modelsCache.value = cache
        }
    }
}