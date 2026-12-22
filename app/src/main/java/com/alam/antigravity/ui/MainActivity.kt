package com.alam.antigravity.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alam.antigravity.agent.ShellBackend
import com.alam.antigravity.automation.NotificationHelper
import com.alam.antigravity.llm.ModelSlot
import com.alam.antigravity.ui.components.ApprovalDiffDialog
import com.alam.antigravity.ui.components.DiffReviewDialog
import com.alam.antigravity.ui.components.VoiceTranscriptDialog
import com.alam.antigravity.ui.components.VoiceTranscriptRecord
import com.alam.antigravity.ui.components.WorkspaceSidePanelDialog
import com.alam.antigravity.ui.screens.AutomationsScreen
import com.alam.antigravity.ui.screens.ChatScreen
import com.alam.antigravity.ui.screens.HomeScreen
import com.alam.antigravity.ui.screens.ModelsUsageScreen
import com.alam.antigravity.ui.screens.PluginsScreen
import com.alam.antigravity.ui.screens.SettingsScreen
import com.alam.antigravity.ui.screens.TerminalScreen
import com.alam.antigravity.ui.theme.AntigravityTheme
import com.alam.antigravity.ui.theme.GlassCard
import com.alam.antigravity.ui.theme.GlassPill
import com.alam.antigravity.ui.theme.LocalGlassPalette

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AntigravityRoot(this)
        }
    }
}

@Composable
private fun AntigravityRoot(activity: ComponentActivity, vm: AntigravityViewModel = viewModel()) {
    val context = LocalContext.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    val voice by vm.voiceState.collectAsStateWithLifecycle()

    var showSlotPicker by remember { mutableStateOf(false) }
    var showSidePanel by remember { mutableStateOf(false) }
    var showDiffReview by remember { mutableStateOf(false) }
    var openTranscript by remember { mutableStateOf<VoiceTranscriptRecord?>(null) }
    var pendingVoiceAction by remember { mutableStateOf<String?>(null) } // "dictate" | "live"
    var notifyGranted by remember { mutableStateOf(NotificationHelper.hasPermission(context)) }

    val notifyPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifyGranted = granted
        vm.showBanner(if (granted) "Notifications enabled." else "Notifications permission denied.")
    }

    fun requestNotifyPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifyGranted) {
            notifyPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            when (pendingVoiceAction) {
                "dictate" -> vm.startVoiceDictation()
                "live" -> vm.startLiveVoiceChat()
            }
        } else {
            vm.showBanner("Microphone permission required for voice features.")
        }
        pendingVoiceAction = null
    }

    val fileAttachLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val name = context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (c.moveToFirst() && idx >= 0) c.getString(idx) else null
                } ?: "attached.txt"
                val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (content.isNotBlank()) {
                    vm.attachFileToWorkspace(name, content.take(100_000))
                } else {
                    vm.showBanner("Attached file was empty.")
                }
            }.onFailure {
                vm.showBanner("Could not read file: ${it.message}")
            }
        }
    }

    fun triggerDictation() {
        if (vm.voiceEngine.hasMicPermission()) vm.startVoiceDictation()
        else { pendingVoiceAction = "dictate"; micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) }
    }

    fun triggerLiveVoice() {
        if (vm.voiceEngine.hasMicPermission()) vm.startLiveVoiceChat()
        else { pendingVoiceAction = "live"; micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) }
    }

    // Keep screen gently awake while Live Voice Chat session is active
    DisposableEffect(voice.liveActive) {
        if (voice.liveActive) activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    AntigravityTheme(themeId = settings.themeId, strongContrast = settings.contrast == "STRONG") {
        val p = LocalGlassPalette.current
        val activeLabel = remember(ui.providers, ui.activeSlot, settings.slotBindings) { vm.activeModelLabel() }
        val hasFastStt = remember(ui.providers) { vm.hasFastStt() }

        BackHandler(enabled = ui.screen != AppScreen.HOME) { vm.navigateBack() }

        Box(modifier = Modifier.fillMaxSize()) {
            when (ui.screen) {
                AppScreen.HOME -> HomeScreen(
                    ui = ui,
                    settings = settings,
                    voice = voice,
                    activeModelLabel = activeLabel,
                    onOpenSettings = { vm.navigate(AppScreen.SETTINGS) },
                    onOpenModels = { vm.navigate(AppScreen.MODELS) },
                    onOpenAutomations = { vm.navigate(AppScreen.AUTOMATIONS) },
                    onOpenPlugins = { vm.navigate(AppScreen.PLUGINS) },
                    onOpenTerminal = { vm.navigate(AppScreen.TERMINAL) },
                    onOpenConversation = { vm.openConversation(it) },
                    onNewConversation = { vm.startNewConversation(it) },
                    onDeleteConversation = { vm.deleteConversation(it) },
                    onTogglePin = { vm.togglePinConversation(it) },
                    onCreateProject = { n, d -> vm.createProject(n, d) },
                    onDeleteProject = { vm.deleteProject(it) },
                    onComposerChange = { vm.updateComposer(it) },
                    onSend = { vm.sendFromComposer() },
                    onStop = { vm.stopStreaming() },
                    onOpenModelPicker = { showSlotPicker = true },
                    onCyclePermission = { vm.cyclePermissionPreset() },
                    onAttachFile = { fileAttachLauncher.launch(arrayOf("text/*", "application/json", "*/*")) },
                    onDictateClick = { triggerDictation() },
                    onLiveVoiceClick = { triggerLiveVoice() },
                    onSlashAction = { cmd -> vm.handleSlashCommand(cmd, { showSidePanel = true }, { showDiffReview = true }) }
                )

                AppScreen.CHAT -> ChatScreen(
                    ui = ui,
                    settings = settings,
                    voice = voice,
                    hasFastStt = hasFastStt,
                    activeModelLabel = activeLabel,
                    onBack = { vm.navigateBack() },
                    onNewChat = { vm.startNewConversation(ui.activeConversation?.projectId) },
                    onOpenModels = { vm.navigate(AppScreen.MODELS) },
                    onOpenTerminal = { vm.navigate(AppScreen.TERMINAL) },
                    onOpenSidePanel = { showSidePanel = true },
                    onOpenDiffReview = { showDiffReview = true },
                    onOpenTranscript = { openTranscript = it },
                    onDeleteCurrentChat = { ui.activeConversation?.id?.let { vm.deleteConversation(it) } },
                    onComposerChange = { vm.updateComposer(it) },
                    onSend = { overridePrompt -> vm.sendFromComposer(overridePrompt) },
                    onStop = { vm.stopStreaming() },
                    onRetryLast = { vm.retryLastMessage() },
                    onBranchFrom = { vm.branchConversation(it) },
                    onRateMessage = { id, r -> vm.rateMessage(id, r) },
                    onSpeakMessage = { vm.speakMessage(it) },
                    onOpenModelPicker = { showSlotPicker = true },
                    onCyclePermission = { vm.cyclePermissionPreset() },
                    onAttachFile = { fileAttachLauncher.launch(arrayOf("text/*", "application/json", "*/*")) },
                    onDictateClick = { triggerDictation() },
                    onLiveVoiceClick = { triggerLiveVoice() },
                    onToggleMicMute = { vm.voiceEngine.toggleMicMute() },
                    onToggleSpeakerMute = { vm.voiceEngine.toggleSpeakerMute() },
                    onCycleVoiceRate = { vm.voiceEngine.cycleSpeechRate() },
                    onToggleVoiceCollapse = { vm.voiceEngine.toggleCollapsed() },
                    onEndLiveVoice = { vm.endLiveVoiceChat() },
                    onSlashAction = { cmd -> vm.handleSlashCommand(cmd, { showSidePanel = true }, { showDiffReview = true }) }
                )

                AppScreen.MODELS -> ModelsUsageScreen(
                    ui = ui,
                    settings = settings,
                    maskedKeyFor = { vm.maskedKey(it) },
                    hasKeyFor = { vm.hasKey(it) },
                    onBack = { vm.navigateBack() },
                    onSaveProvider = { cfg, key -> vm.saveProvider(cfg, key) },
                    onDeleteProvider = { vm.deleteProvider(it) },
                    onToggleEnabled = { vm.toggleProviderEnabled(it) },
                    onMovePriority = { prov, up -> vm.moveProviderPriority(prov, up) },
                    onSelectModel = { prov, model -> vm.selectProviderModel(prov, model) },
                    onTestPing = { vm.testPing(it) },
                    onLoadModels = { vm.loadModels(it) },
                    onBindSlot = { slot, pid, mid -> vm.bindSlot(slot, pid, mid) }
                )

                AppScreen.PLUGINS -> PluginsScreen(
                    settingsSnapshot = settings,
                    settings = vm.settings,
                    mcpServers = ui.mcpServers,
                    hasMcpTokenFor = { vm.hasMcpToken(it) },
                    maskedMcpTokenFor = { vm.maskedMcpToken(it) },
                    onSaveMcpServer = { srv, tok -> vm.saveMcpServer(srv, tok) },
                    onDeleteMcpServer = { vm.deleteMcpServer(it) },
                    onToggleMcpEnabled = { vm.toggleMcpServerEnabled(it) },
                    onSyncMcpServer = { vm.syncMcpServer(it) },
                    onBack = { vm.navigateBack() }
                )

                AppScreen.AUTOMATIONS -> AutomationsScreen(
                    settingsSnapshot = settings,
                    runHistory = ui.automationRuns,
                    onBack = { vm.navigateBack() },
                    onRunPrompt = { id, prompt -> vm.runAutomation(id, prompt) },
                    onSaveAutomation = { item ->
                        if (item.intervalMinutes >= 15) requestNotifyPermission()
                        vm.saveAndScheduleAutomation(item)
                    },
                    onToggleAutomation = { item ->
                        if (!item.enabled && item.intervalMinutes >= 15) requestNotifyPermission()
                        vm.toggleAutomationEnabled(item)
                    },
                    onDeleteAutomation = { vm.deleteAndCancelAutomation(it) },
                    onOpenConversation = { convId -> vm.openConversationById(convId) }
                )

                AppScreen.TERMINAL -> TerminalScreen(
                    workspaceId = vm.currentWorkspaceId(),
                    workspacePath = vm.currentWorkspacePath(),
                    activeBackend = ShellBackend.fromName(settings.shellBackend),
                    termuxInstalled = ui.termuxInstalled,
                    rishAvailable = ui.rishAvailable,
                    history = ui.terminalHistory,
                    isRunning = ui.terminalRunning,
                    onSelectBackend = { vm.selectShellBackend(it) },
                    onRunCommand = { vm.runTerminalCommand(it) },
                    onClearHistory = { vm.clearTerminalHistory() },
                    onBack = { vm.navigateBack() }
                )

                AppScreen.SETTINGS -> SettingsScreen(
                    ui = ui,
                    settingsSnapshot = settings,
                    settings = vm.settings,
                    hasFastStt = hasFastStt,
                    hasNotifyPermission = notifyGranted,
                    onBack = { vm.navigateBack() },
                    onOpenModels = { vm.navigate(AppScreen.MODELS) },
                    onOpenPlugins = { vm.navigate(AppScreen.PLUGINS) },
                    onOpenAutomations = { vm.navigate(AppScreen.AUTOMATIONS) },
                    onOpenTerminal = { vm.navigate(AppScreen.TERMINAL) },
                    onRequestNotifyPermission = { requestNotifyPermission() },
                    onSaveEnvEntry = { k, v, isSec -> vm.saveEnvEntry(k, v, isSec) },
                    onDeleteEnvEntry = { k, isSec -> vm.deleteEnvEntry(k, isSec) },
                    onShowBanner = { vm.showBanner(it) }
                )
            }

            ui.statusBanner?.let { banner ->
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 56.dp, start = 20.dp, end = 20.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(p.surface)
                        .clickable { vm.clearBanner() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(banner, color = p.textPrimary, fontSize = 12.5.sp, modifier = Modifier.weight(1f, fill = false))
                    Text("OK", color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Real Approval Gate Dialog with Live Diff Preview
        ui.pendingApproval?.let { approval ->
            ApprovalDiffDialog(approval = approval, onDecision = { vm.submitApprovalDecision(it) })
        }

        if (showDiffReview) {
            DiffReviewDialog(changes = ui.fileChanges, onDismiss = { showDiffReview = false })
        }

        if (showSidePanel) {
            WorkspaceSidePanelDialog(
                files = ui.workspaceFiles,
                artifacts = ui.artifacts,
                changes = ui.fileChanges,
                onReadFile = { vm.readWorkspaceFile(it) },
                onDeleteFile = { vm.deleteWorkspaceFile(it) },
                onDismiss = { showSidePanel = false }
            )
        }

        openTranscript?.let { rec ->
            VoiceTranscriptDialog(record = rec, onDismiss = { openTranscript = null })
        }

        if (showSlotPicker) {
            AlertDialog(
                onDismissRequest = { showSlotPicker = false },
                containerColor = p.surface,
                title = { Text("Mode & Model Slot", color = p.textPrimary, fontWeight = FontWeight.SemiBold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("AGENT", "PLAN", "CHAT").forEach { mode ->
                                GlassPill(
                                    selected = settings.agentMode == mode,
                                    onClick = { vm.settings.updateAgentMode(mode) },
                                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
                                ) { Text(mode, color = p.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium) }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        ModelSlot.entries.forEach { slot ->
                            val selected = ui.activeSlot == slot
                            val chain = vm.router.resolveCandidateChain(slot)
                            val targetText = chain.firstOrNull()?.let { "${it.first.displayName} · ${it.second.substringAfterLast('/')}" }
                                ?: "Not configured"
                            GlassCard(
                                cornerRadius = 12.dp,
                                contentPadding = PaddingValues(12.dp),
                                highlighted = selected,
                                onClick = { vm.setActiveSlot(slot); showSlotPicker = false }
                            ) {
                                Text(slot.title, color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                Text(targetText, color = if (chain.isNotEmpty()) p.accent else p.textSecondary, fontSize = 11.5.sp)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSlotPicker = false; vm.navigate(AppScreen.MODELS) }) {
                        Text("Manage Providers", color = p.accent)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSlotPicker = false }) { Text("Close", color = p.textSecondary) }
                }
            )
        }
    }
}
