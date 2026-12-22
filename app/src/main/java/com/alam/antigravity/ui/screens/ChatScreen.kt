package com.alam.antigravity.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.antigravity.data.prefs.SettingsSnapshot
import com.alam.antigravity.llm.MessageRecord
import com.alam.antigravity.ui.MainUiState
import com.alam.antigravity.ui.components.AntigravityLogo
import com.alam.antigravity.ui.components.ComposerBar
import com.alam.antigravity.ui.components.DiffSummaryCard
import com.alam.antigravity.ui.components.IconKind
import com.alam.antigravity.ui.components.LiveVoiceFloatingCard
import com.alam.antigravity.ui.components.MarkdownView
import com.alam.antigravity.ui.components.ToolTraceStrip
import com.alam.antigravity.ui.components.VectorIcon
import com.alam.antigravity.ui.components.VoiceTranscriptRecord
import com.alam.antigravity.ui.components.VoiceTranscriptSummaryCard
import com.alam.antigravity.ui.theme.GlassCard
import com.alam.antigravity.ui.theme.GlassPill
import com.alam.antigravity.ui.theme.LocalGlassPalette
import com.alam.antigravity.voice.VoiceState

@Composable
fun ChatScreen(
    ui: MainUiState,
    settings: SettingsSnapshot,
    voice: VoiceState,
    hasFastStt: Boolean,
    activeModelLabel: String,
    onBack: () -> Unit,
    onNewChat: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenSidePanel: () -> Unit,
    onOpenDiffReview: () -> Unit,
    onOpenTranscript: (VoiceTranscriptRecord) -> Unit,
    onDeleteCurrentChat: () -> Unit,
    onComposerChange: (String) -> Unit,
    onSend: (String?) -> Unit,
    onStop: () -> Unit,
    onRetryLast: () -> Unit,
    onBranchFrom: (String) -> Unit,
    onRateMessage: (String, Int) -> Unit,
    onSpeakMessage: (String) -> Unit,
    onOpenModelPicker: () -> Unit,
    onCyclePermission: () -> Unit,
    onAttachFile: () -> Unit,
    onDictateClick: () -> Unit,
    onLiveVoiceClick: () -> Unit,
    onToggleMicMute: () -> Unit,
    onToggleSpeakerMute: () -> Unit,
    onCycleVoiceRate: () -> Unit,
    onToggleVoiceCollapse: () -> Unit,
    onEndLiveVoice: () -> Unit,
    onSlashAction: (String) -> Unit
) {
    val p = LocalGlassPalette.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()
    var menuOpen by remember { mutableStateOf(false) }

    val convTranscripts = remember(ui.voiceTranscripts, ui.activeConversation?.id) {
        val id = ui.activeConversation?.id
        if (id == null) emptyList() else ui.voiceTranscripts.filter { it.conversationId == id }
    }

    val totalItems = ui.messages.size + convTranscripts.size +
        (if (ui.fileChanges.isNotEmpty()) 1 else 0) +
        (if (ui.isStreaming || ui.toolTraces.isNotEmpty()) 1 else 0)

    LaunchedEffect(totalItems, ui.streamingText.length, ui.toolTraces.size) {
        if (totalItems > 0) {
            listState.animateScrollToItem((totalItems - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Exact Antigravity Active Chat Top Bar: ← | Title | ⋮ | Transcript | Side-Panel
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                TopCircleBtn(IconKind.BACK, onBack)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ui.activeConversation?.title ?: "Antigravity",
                        color = p.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (settings.showContextIndicator) {
                        Text(
                            text = if (ui.isStreaming && ui.streamingTargetLabel.isNotBlank()) {
                                "Streaming · ${ui.streamingTargetLabel}"
                            } else {
                                "${settings.agentMode} · $activeModelLabel"
                            },
                            color = if (ui.isStreaming) p.accent else p.textSecondary,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (convTranscripts.isNotEmpty()) {
                    TopCircleBtn(IconKind.DOC) { onOpenTranscript(convTranscripts.first()) }
                }
                TopCircleBtn(IconKind.SIDE_PANEL, onOpenSidePanel)
                Box {
                    TopCircleBtn(IconKind.MORE) { menuOpen = true }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = p.surface) {
                        DropdownMenuItem(text = { Text("New chat", color = p.textPrimary) }, onClick = { menuOpen = false; onNewChat() })
                        DropdownMenuItem(text = { Text("Models & Usage", color = p.textPrimary) }, onClick = { menuOpen = false; onOpenModels() })
                        DropdownMenuItem(text = { Text("Terminal Console", color = p.textPrimary) }, onClick = { menuOpen = false; onOpenTerminal() })
                        DropdownMenuItem(text = { Text("Workspace Files & Artifacts", color = p.textPrimary) }, onClick = { menuOpen = false; onOpenSidePanel() })
                        if (ui.fileChanges.isNotEmpty()) {
                            DropdownMenuItem(text = { Text("Review Diffs", color = p.accent) }, onClick = { menuOpen = false; onOpenDiffReview() })
                        }
                        DropdownMenuItem(
                            text = { Text("Copy conversation", color = p.textPrimary) },
                            onClick = {
                                menuOpen = false
                                clipboard.setText(AnnotatedString(ui.messages.joinToString("\n\n") { "${it.role.uppercase()}: ${it.content}" }))
                            }
                        )
                        DropdownMenuItem(text = { Text("Delete chat", color = p.danger) }, onClick = { menuOpen = false; onDeleteCurrentChat() })
                    }
                }
            }
        }

        // Exact Diff Summary Bar when files changed
        if (ui.fileChanges.isNotEmpty()) {
            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                DiffSummaryCard(changes = ui.fileChanges, onReview = onOpenDiffReview)
            }
        }

        // Messages Area
        if (ui.messages.isEmpty() && !ui.isStreaming && convTranscripts.isEmpty()) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AntigravityLogo(size = 46.dp, primaryColor = p.textPrimary, accentColor = p.accent)
                Spacer(Modifier.height(14.dp))
                Text("What are we building?", color = p.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text("Agent tools, live diff review, web search & Live Voice Chat.", color = p.textSecondary, fontSize = 12.5.sp)
                Spacer(Modifier.height(18.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "Create a starter index.html + styles.css in workspace",
                        "Search latest Android Compose 2026 best practices",
                        "/plan Design a clean Kotlin Multiplatform app"
                    ).forEach { prompt ->
                        GlassPill(onClick = { onSend(prompt) }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)) {
                            Text(prompt, color = p.textPrimary, fontSize = 12.sp)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(convTranscripts, key = { "tr_${it.id}" }) { rec ->
                    VoiceTranscriptSummaryCard(record = rec, onOpen = { onOpenTranscript(rec) })
                }

                items(ui.messages, key = { it.id }) { msg ->
                    if (msg.role == "user") {
                        UserBubble(msg.content, settings.fontSizeSp)
                    } else {
                        AssistantBlock(
                            msg = msg,
                            rating = ui.messageRatings[msg.id] ?: 0,
                            fontSizeSp = settings.fontSizeSp,
                            showStats = settings.verboseSteps || settings.showContextIndicator,
                            onCopy = { clipboard.setText(AnnotatedString(msg.content)) },
                            onListen = { onSpeakMessage(msg.content) },
                            onBranch = { onBranchFrom(msg.id) },
                            onRate = { r -> onRateMessage(msg.id, r) },
                            onRetry = if (msg.id == ui.messages.lastOrNull()?.id && !ui.isStreaming) onRetryLast else null
                        )
                    }
                }

                if (ui.toolTraces.isNotEmpty() || ui.isStreaming) {
                    item(key = "streaming_live") {
                        GlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp), highlighted = true) {
                            if (ui.toolTraces.isNotEmpty()) {
                                ToolTraceStrip(ui.toolTraces)
                                Spacer(Modifier.height(8.dp))
                            }
                            if (ui.isStreaming) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AntigravityLogo(size = 16.dp, primaryColor = p.textPrimary, accentColor = p.accent)
                                    Text(ui.streamingTargetLabel.ifBlank { "Thinking…" }, color = p.accent, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                }
                                if (settings.verboseSteps && ui.streamingReasoning.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(ui.streamingReasoning.takeLast(500), color = p.textSecondary, fontSize = 11.sp, lineHeight = 15.sp)
                                }
                                Spacer(Modifier.height(6.dp))
                                if (ui.streamingText.isEmpty()) {
                                    Text("Working…", color = p.textSecondary, fontSize = settings.fontSizeSp.sp)
                                } else {
                                    MarkdownView(ui.streamingText, fontSizeSp = settings.fontSizeSp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Exact Live Voice Chat Floating Card docked right above Composer!
        if (voice.liveActive) {
            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                LiveVoiceFloatingCard(
                    voice = voice,
                    hasFastStt = hasFastStt,
                    onToggleMicMute = onToggleMicMute,
                    onToggleSpeakerMute = onToggleSpeakerMute,
                    onCycleRate = onCycleVoiceRate,
                    onToggleCollapse = onToggleVoiceCollapse,
                    onEndSession = onEndLiveVoice
                )
            }
        }

        // Pinned Glowing Floating Composer Bar
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            ComposerBar(
                text = ui.composerText,
                onTextChange = onComposerChange,
                activeModelLabel = activeModelLabel,
                permissionPreset = settings.permissionPreset,
                agentMode = settings.agentMode,
                hidePermissionsSelector = settings.hidePermissionsSelector,
                hideVoiceButton = settings.hideVoiceButton,
                isStreaming = ui.isStreaming,
                isDictating = voice.dictating,
                isLiveVoiceActive = voice.liveActive,
                workspaceFiles = ui.workspaceFiles,
                onSend = { onSend(null) },
                onStop = onStop,
                onOpenModelPicker = onOpenModelPicker,
                onCyclePermission = onCyclePermission,
                onAttachFile = onAttachFile,
                onDictateClick = onDictateClick,
                onLiveVoiceClick = onLiveVoiceClick,
                onSlashAction = onSlashAction
            )
        }
    }
}

@Composable
private fun TopCircleBtn(icon: IconKind, onClick: () -> Unit) {
    val p = LocalGlassPalette.current
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(p.glassTop)
            .border(1.dp, p.glassBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { VectorIcon(icon, p.textPrimary, size = 16.dp) }
}

@Composable
private fun UserBubble(text: String, fontSizeSp: Float) {
    val p = LocalGlassPalette.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        SelectionContainer {
            Box(
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                    .background(p.accent)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(text, color = Color.White, fontSize = fontSizeSp.sp, lineHeight = (fontSizeSp + 6f).sp)
            }
        }
    }
}

@Composable
private fun AssistantBlock(
    msg: MessageRecord,
    rating: Int,
    fontSizeSp: Float,
    showStats: Boolean,
    onCopy: () -> Unit,
    onListen: () -> Unit,
    onBranch: () -> Unit,
    onRate: (Int) -> Unit,
    onRetry: (() -> Unit)?
) {
    val p = LocalGlassPalette.current
    var copied by remember { mutableStateOf(false) }

    GlassCard(
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(14.dp),
        modifier = if (msg.isError) Modifier.border(1.dp, p.danger.copy(0.65f), RoundedCornerShape(18.dp)) else Modifier
    ) {
        if (msg.isError) {
            Text("Error", color = p.danger, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            SelectionContainer {
                Text(msg.content, color = p.textPrimary, fontSize = (fontSizeSp - 0.5f).sp, lineHeight = (fontSizeSp + 5f).sp)
            }
        } else {
            MarkdownView(msg.content, fontSizeSp = fontSizeSp)
        }

        Spacer(Modifier.height(10.dp))
        // Exact Message Action Row: Copy, Retry, Branch, Listen, Thumbs up/down, timestamp
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VectorIcon(
                    if (copied) IconKind.CHECK else IconKind.COPY,
                    if (copied) p.success else p.textSecondary,
                    14.dp,
                    Modifier.clickable { onCopy(); copied = true }
                )
                if (!msg.isError) {
                    VectorIcon(IconKind.SPEAKER, p.textSecondary, 14.dp, Modifier.clickable(onClick = onListen))
                }
                if (onRetry != null) {
                    VectorIcon(IconKind.RETRY, p.textSecondary, 14.dp, Modifier.clickable(onClick = onRetry))
                }
                VectorIcon(IconKind.BRANCH, p.textSecondary, 14.dp, Modifier.clickable(onClick = onBranch))
                VectorIcon(IconKind.THUMB_UP, if (rating == 1) p.success else p.textSecondary, 13.dp, Modifier.clickable { onRate(1) })
                VectorIcon(IconKind.THUMB_DOWN, if (rating == -1) p.danger else p.textSecondary, 13.dp, Modifier.clickable { onRate(-1) })
            }

            val meta = if (showStats && !msg.isError && (msg.modelId.isNotBlank() || msg.latencyMs > 0L)) {
                "${msg.modelId.substringAfterLast('/')} · ${formatRelativeAge(msg.createdAt)}"
            } else {
                formatRelativeAge(msg.createdAt)
            }
            Text(meta, color = p.textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
