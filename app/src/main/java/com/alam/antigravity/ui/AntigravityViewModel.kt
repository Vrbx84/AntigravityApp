package com.alam.antigravity.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.alam.antigravity.AntigravityApplication
import com.alam.antigravity.agent.AgentCallbacks
import com.alam.antigravity.agent.ApprovalDecision
import com.alam.antigravity.agent.ArtifactRecord
import com.alam.antigravity.agent.FileChangeRecord
import com.alam.antigravity.agent.PendingApproval
import com.alam.antigravity.agent.ToolTrace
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
import com.alam.antigravity.ui.components.VoiceTranscriptRecord
import com.alam.antigravity.voice.AntigravityVoiceEngine
import com.alam.antigravity.voice.VoiceState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class AppScreen { HOME, CHAT, MODELS, SETTINGS, PLUGINS, AUTOMATIONS }

data class MainUiState(
    val screen: AppScreen = AppScreen.HOME,
    val previousScreen: AppScreen = AppScreen.HOME,
    val projects: List<ProjectRecord> = emptyList(),
    val conversations: List<ConversationRecord> = emptyList(),
    val activeConversation: ConversationRecord? = null,
    val messages: List<MessageRecord> = emptyList(),
    val providers: List<ProviderConfig> = emptyList(),
    val usageLogs: List<UsageLogRecord> = emptyList(),
    val workspaceFiles: List<String> = emptyList(),
    val fileChanges: List<FileChangeRecord> = emptyList(),
    val artifacts: List<ArtifactRecord> = emptyList(),
    val toolTraces: List<ToolTrace> = emptyList(),
    val pendingApproval: PendingApproval? = null,
    val voiceTranscripts: List<VoiceTranscriptRecord> = emptyList(),
    val messageRatings: Map<String, Int> = emptyMap(), // +1 / -1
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
    val workspace = app.workspace
    val agent = app.agent

    val settingsState: StateFlow<SettingsSnapshot> = settings.state

    val voiceEngine = AntigravityVoiceEngine(
        context = application,
        onDictationResult = { heard ->
            _ui.update {
                val merged = if (it.composerText.isBlank()) heard else "${it.composerText.trimEnd()} $heard"
                it.copy(composerText = merged)
            }
        },
        onLiveUtterance = { heard ->
            sendFromComposer(overridePrompt = heard, fromLiveVoice = true)
        }
    ).also { engine ->
        engine.hasFastAudioStt = { router.hasDirectAudioStt() }
        engine.fastAudioTranscribe = { wav, lang -> router.transcribeWav(wav, lang) }
        engine.setLanguage(settings.state.value.voiceLanguage)
        engine.setSpeechRate(settings.state.value.voiceRate)
    }

    val voiceState: StateFlow<VoiceState> = voiceEngine.state

    private val _ui = MutableStateFlow(MainUiState())
    val ui: StateFlow<MainUiState> = _ui.asStateFlow()

    private var streamJob: Job? = null
    private var approvalDeferred: CompletableDeferred<ApprovalDecision>? = null

    init {
        refreshAll()
    }

    override fun onCleared() {
        voiceEngine.release()
        super.onCleared()
    }

    fun currentWorkspaceId(): String =
        _ui.value.activeConversation?.projectId ?: "default"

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
            val wsId = refreshedConv?.projectId ?: "default"
            val wsFiles = workspace.listFiles(wsId)

            _ui.update {
                it.copy(
                    projects = projects,
                    conversations = conversations,
                    activeConversation = refreshedConv,
                    messages = msgs,
                    providers = providers,
                    usageLogs = logs,
                    workspaceFiles = wsFiles,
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
            AppScreen.MODELS, AppScreen.PLUGINS, AppScreen.AUTOMATIONS -> {
                val dest = when (_ui.value.previousScreen) {
                    AppScreen.SETTINGS -> AppScreen.SETTINGS
                    AppScreen.CHAT -> if (_ui.value.activeConversation != null) AppScreen.CHAT else AppScreen.HOME
                    else -> AppScreen.HOME
                }
                _ui.update { it.copy(screen = dest) }
                true
            }
            AppScreen.SETTINGS -> {
                val dest = if (_ui.value.previousScreen == AppScreen.CHAT && _ui.value.activeConversation != null) AppScreen.CHAT else AppScreen.HOME
                _ui.update { it.copy(screen = dest) }
                true
            }
        }
    }

    fun updateComposer(text: String) {
        _ui.update { it.copy(composerText = text) }
    }

    fun clearBanner() = _ui.update { it.copy(statusBanner = null) }
    fun showBanner(message: String) = _ui.update { it.copy(statusBanner = message) }

    fun cyclePermissionPreset() {
        val next = when (settings.state.value.permissionPreset) {
            "REVIEW" -> "AUTO"
            "AUTO" -> "TURBO"
            else -> "REVIEW"
        }
        settings.updatePermissionPreset(next)
        showBanner("Permissions: $next")
    }

    fun activeModelLabel(): String {
        val chain = router.resolveCandidateChain(_ui.value.activeSlot)
        val first = chain.firstOrNull() ?: return "Add model"
        val shortModel = first.second.substringAfterLast('/')
        return if (shortModel.length > 20) shortModel.take(19) + "…" else shortModel
    }

    fun hasFastStt(): Boolean = router.hasDirectAudioStt()
    fun maskedKey(providerId: String): String = vault.maskedKey(providerId)
    fun hasKey(providerId: String): Boolean = vault.hasKey(providerId)

    // --- Voice controls ---

    fun startVoiceDictation() {
        voiceEngine.setLanguage(settings.state.value.voiceLanguage)
        voiceEngine.startDictation()
    }

    fun startLiveVoiceChat() {
        voiceEngine.setLanguage(settings.state.value.voiceLanguage)
        voiceEngine.setSpeechRate(settings.state.value.voiceRate)
        if (_ui.value.activeConversation == null && _ui.value.screen == AppScreen.HOME) {
            startNewConversation(null)
        } else if (_ui.value.screen != AppScreen.CHAT) {
            navigate(AppScreen.CHAT)
        }
        voiceEngine.startLiveSession()
    }

    fun endLiveVoiceChat() {
        val (turns, durSec) = voiceEngine.stopLiveSession()
        if (turns.isNotEmpty()) {
            val convId = _ui.value.activeConversation?.id ?: "default"
            val bullets = turns.takeLast(4).map { t ->
                val who = if (t.speaker == "user") "You" else "Agent"
                "$who: ${t.text.take(90)}"
            }
            val rec = VoiceTranscriptRecord(
                id = UUID.randomUUID().toString(),
                conversationId = convId,
                durationSec = durSec,
                turns = turns,
                summaryBullets = bullets
            )
            _ui.update { it.copy(voiceTranscripts = listOf(rec) + it.voiceTranscripts) }
        }
    }

    fun speakMessage(text: String) {
        if (voiceEngine.state.value.isSpeaking) {
            voiceEngine.stopSpeaking()
        } else {
            voiceEngine.setLanguage(settings.state.value.voiceLanguage)
            voiceEngine.speak(text)
        }
    }

    // --- Approval & Workspace ---

    fun submitApprovalDecision(decision: ApprovalDecision) {
        approvalDeferred?.complete(decision)
        approvalDeferred = null
        _ui.update { it.copy(pendingApproval = null) }
    }

    fun attachFileToWorkspace(fileName: String, content: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val wsId = currentWorkspaceId()
            val change = workspace.importTextFile(wsId, fileName, content)
            val files = workspace.listFiles(wsId)
            _ui.update {
                it.copy(
                    workspaceFiles = files,
                    fileChanges = it.fileChanges + change,
                    composerText = if (it.composerText.isBlank()) "@${change.path} " else "${it.composerText.trimEnd()} @${change.path} "
                )
            }
            showBanner("Attached ${change.path} to workspace")
        }
    }

    fun readWorkspaceFile(relPath: String): String =
        runCatching { workspace.readFile(currentWorkspaceId(), relPath) }.getOrElse { "Read error: ${it.message}" }

    fun deleteWorkspaceFile(relPath: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val wsId = currentWorkspaceId()
            runCatching { workspace.deleteFile(wsId, relPath) }
                .onSuccess { change ->
                    _ui.update {
                        it.copy(
                            workspaceFiles = workspace.listFiles(wsId),
                            fileChanges = it.fileChanges + change
                        )
                    }
                }
        }
    }

    fun rateMessage(msgId: String, rating: Int) {
        _ui.update { st ->
            val current = st.messageRatings[msgId]
            val next = if (current == rating) st.messageRatings - msgId else st.messageRatings + (msgId to rating)
            st.copy(messageRatings = next)
        }
    }

    fun branchConversation(fromMessageId: String) {
        val conv = _ui.value.activeConversation ?: return
        val idx = _ui.value.messages.indexOfFirst { it.id == fromMessageId }
        if (idx < 0) return
        val slice = _ui.value.messages.take(idx + 1)
        viewModelScope.launch(Dispatchers.IO) {
            val branched = ConversationRecord(
                projectId = conv.projectId,
                title = "${conv.title.take(36)} (Branch)"
            )
            db.upsertConversation(branched)
            slice.forEach { m ->
                db.upsertMessage(m.copy(id = UUID.randomUUID().toString(), conversationId = branched.id))
            }
            val newMsgs = db.getMessages(branched.id)
            _ui.update {
                it.copy(
                    conversations = db.getConversations(),
                    activeConversation = branched,
                    messages = newMsgs,
                    screen = AppScreen.CHAT
                )
            }
            showBanner("Branched conversation from message")
        }
    }

    fun handleSlashCommand(cmd: String, onOpenPanel: () -> Unit, onOpenDiff: () -> Unit) {
        _ui.update { it.copy(composerText = "") }
        when (cmd) {
            "/agent" -> { settings.updateAgentMode("AGENT"); showBanner("Switched to AGENT mode (tools enabled)") }
            "/plan" -> { settings.updateAgentMode("PLAN"); showBanner("Switched to PLAN mode (read-only)") }
            "/chat" -> { settings.updateAgentMode("CHAT"); showBanner("Switched to CHAT mode") }
            "/files" -> onOpenPanel()
            "/diff" -> onOpenDiff()
            "/models" -> navigate(AppScreen.MODELS)
            "/voice" -> startLiveVoiceChat()
            "/new" -> startNewConversation(_ui.value.activeConversation?.projectId)
        }
    }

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
        agent.clearSessionApprovals()
        viewModelScope.launch(Dispatchers.IO) {
            val conv = ConversationRecord(projectId = projectId, title = "New conversation")
            db.upsertConversation(conv)
            val wsId = projectId ?: "default"
            _ui.update {
                it.copy(
                    conversations = db.getConversations(),
                    activeConversation = conv,
                    messages = emptyList(),
                    fileChanges = emptyList(),
                    artifacts = emptyList(),
                    toolTraces = emptyList(),
                    workspaceFiles = workspace.listFiles(wsId),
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
            val wsId = conv.projectId ?: "default"
            _ui.update {
                it.copy(
                    activeConversation = conv,
                    messages = msgs,
                    toolTraces = emptyList(),
                    workspaceFiles = workspace.listFiles(wsId),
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

    // --- Sending & Agent ReAct Streaming ---

    fun sendFromComposer(overridePrompt: String? = null, fromLiveVoice: Boolean = false) {
        if (_ui.value.isStreaming) return
        val prompt = (overridePrompt ?: _ui.value.composerText).trim()
        if (prompt.isEmpty()) return

        _ui.update { it.copy(composerText = "", statusBanner = null, toolTraces = emptyList()) }
        if (fromLiveVoice) voiceEngine.setThinking(true)

        streamJob = viewModelScope.launch {
            val conv = withContext(Dispatchers.IO) {
                _ui.value.activeConversation ?: ConversationRecord(
                    title = prompt.take(48).replace('\n', ' ').trim().ifBlank { "New conversation" }
                ).also { db.upsertConversation(it) }
            }
            val updatedTitle = if (conv.title == "New conversation") {
                prompt.take(48).replace('\n', ' ').trim().ifBlank { conv.title }
            } else null

            val userMsg = MessageRecord(conversationId = conv.id, role = "user", content = prompt)
            val history = withContext(Dispatchers.IO) {
                db.upsertMessage(userMsg)
                db.touchConversation(conv.id, title = updatedTitle)
                db.getMessages(conv.id)
            }
            val latestConv = if (updatedTitle != null) conv.copy(title = updatedTitle) else conv
            val wsId = latestConv.projectId ?: "default"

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

            val result = agent.run(
                slot = _ui.value.activeSlot,
                settings = settings.state.value,
                workspaceId = wsId,
                initialHistory = history,
                callbacks = AgentCallbacks(
                    onTargetSelected = { provider, modelId ->
                        _ui.update { it.copy(streamingTargetLabel = "${provider.displayName} · ${modelId.substringAfterLast('/')}") }
                    },
                    onStreamReset = {
                        partial.clear()
                        reasoningBuf.clear()
                        _ui.update { it.copy(streamingText = "", streamingReasoning = "") }
                    },
                    onStreamDelta = { chunk ->
                        partial.append(chunk)
                        _ui.update { it.copy(streamingText = partial.toString()) }
                    },
                    onStreamReasoning = { chunk ->
                        reasoningBuf.append(chunk)
                        _ui.update { it.copy(streamingReasoning = reasoningBuf.toString()) }
                    },
                    onToolTraceAdded = { trace ->
                        _ui.update { it.copy(toolTraces = it.toolTraces + trace) }
                    },
                    onToolTraceUpdated = { updated ->
                        _ui.update { st ->
                            st.copy(toolTraces = st.toolTraces.map { if (it.id == updated.id) updated else it })
                        }
                    },
                    onFileChanged = { change ->
                        _ui.update {
                            it.copy(
                                fileChanges = it.fileChanges + change,
                                workspaceFiles = workspace.listFiles(wsId)
                            )
                        }
                    },
                    onArtifactCreated = { art ->
                        _ui.update { it.copy(artifacts = listOf(art) + it.artifacts) }
                    },
                    requestApproval = { approval ->
                        val def = CompletableDeferred<ApprovalDecision>()
                        approvalDeferred = def
                        _ui.update { it.copy(pendingApproval = approval) }
                        def.await()
                    }
                )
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
                is StreamUpdate.Failed -> MessageRecord(
                    conversationId = conv.id,
                    role = "assistant",
                    content = if (partial.isNotEmpty() && result.message == "Stopped by user.") {
                        partial.toString() + "\n\n_(Stopped)_"
                    } else result.message,
                    isError = result.message != "Stopped by user." || partial.isEmpty()
                )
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
                    streamingTargetLabel = "",
                    pendingApproval = null
                )
            }
            if (fromLiveVoice) {
                voiceEngine.setThinking(false)
                if (!assistantMsg.isError) voiceEngine.recordAssistantTurn(assistantMsg.content)
            }
            refreshAll()
        }
    }

    fun stopStreaming() {
        approvalDeferred?.complete(ApprovalDecision.DENY)
        approvalDeferred = null
        router.cancelActive()
        voiceEngine.setThinking(false)
    }

    fun retryLastMessage() {
        if (_ui.value.isStreaming) return
        val msgs = _ui.value.messages
        val lastUser = msgs.lastOrNull { it.role == "user" } ?: return
        val convId = _ui.value.activeConversation?.id ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val last = msgs.lastOrNull()
            if (last != null && last.role == "assistant") db.deleteMessage(last.id)
            db.deleteMessage(lastUser.id)
            _ui.update { it.copy(messages = db.getMessages(convId)) }
            withContext(Dispatchers.Main) { sendFromComposer(lastUser.content) }
        }
    }

    fun runAutomation(id: String, prompt: String) {
        settings.markAutomationRun(id)
        startNewConversation(null)
        viewModelScope.launch {
            kotlinx.coroutines.delay(80L)
            sendFromComposer(prompt)
        }
    }

    fun setActiveSlot(slot: ModelSlot) = _ui.update { it.copy(activeSlot = slot) }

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
                    if (!vault.saveKey(finalConfig.id, rawApiKey)) showBanner("Keystore encryption failed.")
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
                if (settings.parseSlot(slot)?.first == providerId) settings.bindSlot(slot, "", "")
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
            sorted.forEachIndexed { i, p -> db.upsertProvider(p.copy(priority = (total - i) * 10)) }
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
        showBanner("${slot.title} → ${modelId.substringAfterLast('/').ifBlank { "Auto" }}")
    }
}
