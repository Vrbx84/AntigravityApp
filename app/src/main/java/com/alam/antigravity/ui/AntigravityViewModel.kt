package com.alam.antigravity.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.alam.antigravity.AntigravityApplication
import com.alam.antigravity.data.prefs.SettingsSnapshot
import com.alam.antigravity.llm.ConversationRecord
import com.alam.antigravity.llm.MessageRecord
import com.alam.antigravity.llm.ModelSlot
import com.alam.antigravity.llm.ModelsFetchResult
import com.alam.antigravity.llm.PingResult
import com.alam.antigravity.llm.ProjectRecord
import com.alam.antigravity.llm.ProviderConfig
import com.alam.antigravity.llm.StreamUpdate
import com.alam.antigravity.llm.UsageLogRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppScreen { HOME, CHAT, MODELS, SETTINGS }

data class MainUiState(
    val screen: AppScreen = AppScreen.HOME,
    val previousScreen: AppScreen = AppScreen.HOME,
    val projects: List<ProjectRecord> = emptyList(),
    val conversations: List<ConversationRecord> = emptyList(),
    val activeConversation: ConversationRecord? = null,
    val messages: List<MessageRecord> = emptyList(),
    val providers: List<ProviderConfig> = emptyList(),
    val usageLogs: List<UsageLogRecord> = emptyList(),
    val activeSlot: ModelSlot = ModelSlot.MAIN,
    val composerText: String = "",
    val isStreaming: Boolean = false,
    val streamingText: String = "",
    val streamingReasoning: String = "",
    val streamingTargetLabel: String = "",
    val statusBanner: String? = null,
    val hardwareBackedKeystore: Boolean = false,
    val storedKeyCount: Int = 0
)

class AntigravityViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as AntigravityApplication
    val db = app.db
    val vault = app.vault
    val settings = app.settings
    val router = app.router

    val settingsState: StateFlow<SettingsSnapshot> = settings.state

    private val _ui = MutableStateFlow(MainUiState())
    val ui: StateFlow<MainUiState> = _ui.asStateFlow()

    private var streamJob: Job? = null

    init {
        refreshAll()
    }

    fun refreshAll() {
        viewModelScope.launch(Dispatchers.IO) {
            val projects = db.getProjects()
            val conversations = db.getConversations()
            val providers = db.getProviders()
            val logs = db.getRecentUsageLogs(40)
            val hw = vault.isHardwareBacked()
            val keyCount = vault.storedKeyCount()
            val activeConvId = _ui.value.activeConversation?.id
            val refreshedConv = activeConvId?.let { id -> conversations.firstOrNull { it.id == id } }
            val msgs = refreshedConv?.let { db.getMessages(it.id) } ?: emptyList()

            _ui.update {
                it.copy(
                    projects = projects,
                    conversations = conversations,
                    activeConversation = refreshedConv,
                    messages = msgs,
                    providers = providers,
                    usageLogs = logs,
                    hardwareBackedKeystore = hw,
                    storedKeyCount = keyCount
                )
            }
        }
    }

    fun navigate(target: AppScreen) {
        _ui.update {
            it.copy(
                previousScreen = if (it.screen != target) it.screen else it.previousScreen,
                screen = target
            )
        }
    }

    fun navigateBack(): Boolean {
        val current = _ui.value.screen
        return when (current) {
            AppScreen.HOME -> false
            AppScreen.CHAT -> {
                navigate(AppScreen.HOME)
                true
            }
            AppScreen.MODELS -> {
                val dest = if (_ui.value.previousScreen == AppScreen.SETTINGS) AppScreen.SETTINGS
                else if (_ui.value.previousScreen == AppScreen.CHAT && _ui.value.activeConversation != null) AppScreen.CHAT
                else AppScreen.HOME
                _ui.update { it.copy(screen = dest) }
                true
            }
            AppScreen.SETTINGS -> {
                val dest = if (_ui.value.previousScreen == AppScreen.CHAT && _ui.value.activeConversation != null) AppScreen.CHAT
                else AppScreen.HOME
                _ui.update { it.copy(screen = dest) }
                true
            }
        }
    }

    fun updateComposer(text: String) {
        _ui.update { it.copy(composerText = text) }
    }

    fun clearBanner() {
        _ui.update { it.copy(statusBanner = null) }
    }

    fun showBanner(message: String) {
        _ui.update { it.copy(statusBanner = message) }
    }

    fun cyclePermissionPreset() {
        val next = when (settings.state.value.permissionPreset) {
            "REVIEW" -> "AUTO"
            "AUTO" -> "TURBO"
            else -> "REVIEW"
        }
        settings.updatePermissionPreset(next)
    }

    fun activeModelLabel(): String {
        val chain = router.resolveCandidateChain(_ui.value.activeSlot)
        val first = chain.firstOrNull() ?: return "Add model"
        val shortModel = first.second.substringAfterLast('/')
        return if (shortModel.length > 22) shortModel.take(21) + "…" else shortModel
    }

    fun maskedKey(providerId: String): String = vault.maskedKey(providerId)

    fun hasKey(providerId: String): Boolean = vault.hasKey(providerId)

    // --- Projects & Conversations ---

    fun createProject(name: String, description: String = "") {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            db.upsertProject(ProjectRecord(name = clean, description = description.trim()))
            refreshAll()
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.deleteProject(projectId)
            refreshAll()
        }
    }

    fun startNewConversation(projectId: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val conv = ConversationRecord(
                projectId = projectId,
                title = "New conversation"
            )
            db.upsertConversation(conv)
            val convs = db.getConversations()
            _ui.update {
                it.copy(
                    conversations = convs,
                    activeConversation = conv,
                    messages = emptyList(),
                    screen = AppScreen.CHAT,
                    previousScreen = AppScreen.HOME,
                    composerText = ""
                )
            }
        }
    }

    fun openConversation(conv: ConversationRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            val msgs = db.getMessages(conv.id)
            _ui.update {
                it.copy(
                    activeConversation = conv,
                    messages = msgs,
                    screen = AppScreen.CHAT,
                    previousScreen = AppScreen.HOME
                )
            }
        }
    }

    fun togglePinConversation(conv: ConversationRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            db.upsertConversation(conv.copy(pinned = !conv.pinned))
            refreshAll()
        }
    }

    fun deleteConversation(convId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.deleteConversation(convId)
            if (_ui.value.activeConversation?.id == convId) {
                _ui.update { it.copy(activeConversation = null, messages = emptyList(), screen = AppScreen.HOME) }
            }
            refreshAll()
        }
    }

    // --- Sending & Streaming ---

    fun sendFromComposer(overridePrompt: String? = null) {
        if (_ui.value.isStreaming) return
        val prompt = (overridePrompt ?: _ui.value.composerText).trim()
        if (prompt.isEmpty()) return

        _ui.update { it.copy(composerText = "", statusBanner = null) }

        streamJob = viewModelScope.launch {
            val conv = withContext(Dispatchers.IO) {
                val existing = _ui.value.activeConversation
                if (existing != null) {
                    existing
                } else {
                    val created = ConversationRecord(
                        title = prompt.take(48).replace('\n', ' ').trim().ifBlank { "New conversation" }
                    )
                    db.upsertConversation(created)
                    created
                }
            }

            val updatedTitle = if (conv.title == "New conversation") {
                prompt.take(48).replace('\n', ' ').trim().ifBlank { conv.title }
            } else null

            val userMsg = MessageRecord(
                conversationId = conv.id,
                role = "user",
                content = prompt
            )

            val history = withContext(Dispatchers.IO) {
                db.upsertMessage(userMsg)
                db.touchConversation(conv.id, title = updatedTitle)
                db.getMessages(conv.id)
            }

            val latestConv = if (updatedTitle != null) conv.copy(title = updatedTitle) else conv
            _ui.update {
                it.copy(
                    activeConversation = latestConv,
                    messages = history,
                    screen = AppScreen.CHAT,
                    isStreaming = true,
                    streamingText = "",
                    streamingReasoning = "",
                    streamingTargetLabel = ""
                )
            }

            val partial = StringBuilder()
            val reasoningBuf = StringBuilder()

            val result = router.streamWithFailover(
                slot = _ui.value.activeSlot,
                messages = history,
                onTargetSelected = { provider, modelId ->
                    _ui.update {
                        it.copy(streamingTargetLabel = "${provider.displayName} · ${modelId.substringAfterLast('/')}")
                    }
                },
                onResetPartial = {
                    partial.clear()
                    reasoningBuf.clear()
                    _ui.update { it.copy(streamingText = "", streamingReasoning = "") }
                },
                onDelta = { chunk ->
                    partial.append(chunk)
                    _ui.update { it.copy(streamingText = partial.toString()) }
                },
                onReasoning = { chunk ->
                    reasoningBuf.append(chunk)
                    _ui.update { it.copy(streamingReasoning = reasoningBuf.toString()) }
                }
            )

            val assistantMsg = when (result) {
                is StreamUpdate.Completed -> MessageRecord(
                    conversationId = conv.id,
                    role = "assistant",
                    content = result.fullText.ifBlank { "(Empty response)" },
                    providerName = result.providerName,
                    modelId = result.modelId,
                    tokensIn = result.promptTokens,
                    tokensOut = result.completionTokens,
                    latencyMs = result.latencyMs,
                    isError = false
                )
                is StreamUpdate.Failed -> {
                    val content = if (partial.isNotEmpty() && result.message == "Stopped by user.") {
                        partial.toString() + "\n\n_(Stopped)_"
                    } else {
                        result.message
                    }
                    MessageRecord(
                        conversationId = conv.id,
                        role = "assistant",
                        content = content,
                        isError = result.message != "Stopped by user." || partial.isEmpty()
                    )
                }
                else -> MessageRecord(
                    conversationId = conv.id,
                    role = "assistant",
                    content = "Unexpected stream end.",
                    isError = true
                )
            }

            withContext(Dispatchers.IO) {
                db.upsertMessage(assistantMsg)
                db.touchConversation(conv.id)
            }

            _ui.update {
                it.copy(
                    isStreaming = false,
                    streamingText = "",
                    streamingReasoning = "",
                    streamingTargetLabel = ""
                )
            }
            refreshAll()
        }
    }

    fun stopStreaming() {
        router.cancelActive()
    }

    fun retryLastMessage() {
        if (_ui.value.isStreaming) return
        val msgs = _ui.value.messages
        val lastUser = msgs.lastOrNull { it.role == "user" } ?: return
        val convId = _ui.value.activeConversation?.id ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val last = msgs.lastOrNull()
            if (last != null && last.role == "assistant") {
                db.deleteMessage(last.id)
            }
            db.deleteMessage(lastUser.id)
            val trimmed = db.getMessages(convId)
            _ui.update { it.copy(messages = trimmed) }
            withContext(Dispatchers.Main) {
                sendFromComposer(lastUser.content)
            }
        }
    }

    fun setActiveSlot(slot: ModelSlot) {
        _ui.update { it.copy(activeSlot = slot) }
    }

    // --- Providers BYOK Management ---

    fun saveProvider(config: ProviderConfig, rawApiKey: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            val existingMax = db.getProviders().maxOfOrNull { it.priority } ?: 0
            val finalConfig = if (config.priority == 100 && db.getProviders().none { it.id == config.id }) {
                config.copy(priority = existingMax + 10)
            } else config
            db.upsertProvider(finalConfig)
            if (rawApiKey != null) {
                if (rawApiKey.isNotBlank()) {
                    val ok = vault.saveKey(finalConfig.id, rawApiKey)
                    if (!ok) showBanner("Warning: Keystore failed to encrypt API key.")
                } else if (!finalConfig.requiresKey) {
                    vault.deleteKey(finalConfig.id)
                }
            }
            refreshAll()
        }
    }

    fun deleteProvider(providerId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            vault.deleteKey(providerId)
            db.deleteProvider(providerId)
            ModelSlot.entries.forEach { slot ->
                val binding = settings.parseSlot(slot)
                if (binding?.first == providerId) settings.bindSlot(slot, "", "")
            }
            refreshAll()
        }
    }

    fun toggleProviderEnabled(provider: ProviderConfig) {
        viewModelScope.launch(Dispatchers.IO) {
            db.upsertProvider(provider.copy(enabled = !provider.enabled))
            refreshAll()
        }
    }

    fun moveProviderPriority(provider: ProviderConfig, moveUp: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val sorted = db.getProviders().sortedByDescending { it.priority }.toMutableList()
            val idx = sorted.indexOfFirst { it.id == provider.id }
            if (idx == -1) return@launch
            val swapIdx = if (moveUp) idx - 1 else idx + 1
            if (swapIdx !in sorted.indices) return@launch
            val item = sorted.removeAt(idx)
            sorted.add(swapIdx, item)
            val total = sorted.size
            sorted.forEachIndexed { i, p ->
                db.upsertProvider(p.copy(priority = (total - i) * 10))
            }
            refreshAll()
        }
    }

    fun selectProviderModel(provider: ProviderConfig, modelId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.upsertProvider(provider.copy(selectedModel = modelId))
            refreshAll()
        }
    }

    suspend fun testPing(provider: ProviderConfig): PingResult {
        val res = router.testPing(provider)
        refreshAll()
        return res
    }

    suspend fun loadModels(provider: ProviderConfig): ModelsFetchResult {
        val res = router.fetchAndCacheModels(provider)
        refreshAll()
        return res
    }

    fun bindSlot(slot: ModelSlot, providerId: String, modelId: String) {
        settings.bindSlot(slot, providerId, modelId)
        showBanner("${slot.title} bound to ${modelId.substringAfterLast('/').ifBlank { "Auto" }}")
    }
}
