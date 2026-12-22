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
import com.alam.antigravity.ui.components.IconKind
import com.alam.antigravity.ui.components.MarkdownView
import com.alam.antigravity.ui.components.VectorIcon
import com.alam.antigravity.ui.theme.GlassCard
import com.alam.antigravity.ui.theme.GlassPill
import com.alam.antigravity.ui.theme.LocalGlassPalette

@Composable
fun ChatScreen(
    ui: MainUiState,
    settings: SettingsSnapshot,
    activeModelLabel: String,
    onBack: () -> Unit,
    onNewChat: () -> Unit,
    onOpenModels: () -> Unit,
    onDeleteCurrentChat: () -> Unit,
    onComposerChange: (String) -> Unit,
    onSend: (String?) -> Unit,
    onStop: () -> Unit,
    onRetryLast: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onCyclePermission: () -> Unit
) {
    val p = LocalGlassPalette.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()
    var menuOpen by remember { mutableStateOf(false) }

    val totalItems = ui.messages.size + (if (ui.isStreaming) 1 else 0)
    LaunchedEffect(totalItems, ui.streamingText.length) {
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
        // Slim Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(p.glassTop)
                        .border(1.dp, p.glassBorder, CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    VectorIcon(IconKind.BACK, p.textPrimary, size = 18.dp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ui.activeConversation?.title ?: "Antigravity Chat",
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
                                "${ui.activeSlot.title} · $activeModelLabel"
                            },
                            color = if (ui.isStreaming) p.accent else p.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Box {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(p.glassTop)
                        .border(1.dp, p.glassBorder, CircleShape)
                        .clickable { menuOpen = true },
                    contentAlignment = Alignment.Center
                ) {
                    VectorIcon(IconKind.MORE, p.textPrimary, size = 18.dp)
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = p.surface
                ) {
                    DropdownMenuItem(
                        text = { Text("New chat", color = p.textPrimary) },
                        onClick = { menuOpen = false; onNewChat() }
                    )
                    DropdownMenuItem(
                        text = { Text("Models & Keys", color = p.textPrimary) },
                        onClick = { menuOpen = false; onOpenModels() }
                    )
                    DropdownMenuItem(
                        text = { Text("Copy conversation", color = p.textPrimary) },
                        onClick = {
                            menuOpen = false
                            val transcript = ui.messages.joinToString("\n\n") { "${it.role.uppercase()}: ${it.content}" }
                            clipboard.setText(AnnotatedString(transcript))
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete chat", color = p.danger) },
                        onClick = { menuOpen = false; onDeleteCurrentChat() }
                    )
                }
            }
        }

        // Messages Area
        if (ui.messages.isEmpty() && !ui.isStreaming) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AntigravityLogo(size = 46.dp, primaryColor = p.textPrimary, accentColor = p.accent)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "What are we building?",
                    color = p.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Multi-provider BYOK streaming chat with encrypted API keys.",
                    color = p.textSecondary,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(18.dp))

                val chips = listOf(
                    "Explain Kotlin coroutines vs threads with an example",
                    "Write a clean Python script to diff two JSON files",
                    "Help me plan an Android app architecture"
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    chips.forEach { prompt ->
                        GlassPill(
                            onClick = { onSend(prompt) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Text(prompt, color = p.textPrimary, fontSize = 12.5.sp)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(ui.messages, key = { it.id }) { msg ->
                    if (msg.role == "user") {
                        UserBubble(msg.content, settings.fontSizeSp)
                    } else {
                        AssistantBlock(
                            msg = msg,
                            fontSizeSp = settings.fontSizeSp,
                            showStats = settings.verboseSteps || settings.showContextIndicator,
                            onCopy = { clipboard.setText(AnnotatedString(msg.content)) },
                            onRetry = if (msg.id == ui.messages.lastOrNull()?.id && !ui.isStreaming) onRetryLast else null
                        )
                    }
                }

                if (ui.isStreaming) {
                    item(key = "streaming_live") {
                        GlassCard(
                            cornerRadius = 18.dp,
                            contentPadding = PaddingValues(14.dp),
                            highlighted = true
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AntigravityLogo(size = 16.dp, primaryColor = p.textPrimary, accentColor = p.accent)
                                Text(
                                    text = ui.streamingTargetLabel.ifBlank { "Connecting…" },
                                    color = p.accent,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (settings.verboseSteps && ui.streamingReasoning.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = ui.streamingReasoning.takeLast(500),
                                    color = p.textSecondary,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            if (ui.streamingText.isEmpty()) {
                                Text("Thinking…", color = p.textSecondary, fontSize = settings.fontSizeSp.sp)
                            } else {
                                MarkdownView(ui.streamingText, fontSizeSp = settings.fontSizeSp)
                            }
                        }
                    }
                }
            }
        }

        // Pinned Composer
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            ComposerBar(
                text = ui.composerText,
                onTextChange = onComposerChange,
                activeModelLabel = activeModelLabel,
                permissionPreset = settings.permissionPreset,
                hidePermissionsSelector = settings.hidePermissionsSelector,
                isStreaming = ui.isStreaming,
                onSend = { onSend(null) },
                onStop = onStop,
                onOpenModelPicker = onOpenModelPicker,
                onCyclePermission = onCyclePermission
            )
        }
    }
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
                Text(
                    text = text,
                    color = Color.White,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp + 6f).sp
                )
            }
        }
    }
}

@Composable
private fun AssistantBlock(
    msg: MessageRecord,
    fontSizeSp: Float,
    showStats: Boolean,
    onCopy: () -> Unit,
    onRetry: (() -> Unit)?
) {
    val p = LocalGlassPalette.current
    var copied by remember { mutableStateOf(false) }

    GlassCard(
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(14.dp),
        modifier = if (msg.isError) Modifier.border(1.dp, p.danger.copy(alpha = 0.65f), RoundedCornerShape(18.dp)) else Modifier
    ) {
        if (msg.isError) {
            Text(
                text = "Error",
                color = p.danger,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            SelectionContainer {
                Text(
                    text = msg.content,
                    color = p.textPrimary,
                    fontSize = (fontSizeSp - 0.5f).sp,
                    lineHeight = (fontSizeSp + 5f).sp
                )
            }
        } else {
            MarkdownView(msg.content, fontSizeSp = fontSizeSp)
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            onCopy()
                            copied = true
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    VectorIcon(if (copied) IconKind.CHECK else IconKind.COPY, if (copied) p.success else p.textSecondary, size = 13.dp)
                    Text(if (copied) "Copied" else "Copy", color = if (copied) p.success else p.textSecondary, fontSize = 11.sp)
                }

                if (onRetry != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onRetry)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        VectorIcon(IconKind.RETRY, p.textSecondary, size = 13.dp)
                        Text("Retry", color = p.textSecondary, fontSize = 11.sp)
                    }
                }
            }

            if (showStats && !msg.isError && (msg.modelId.isNotBlank() || msg.latencyMs > 0L)) {
                val meta = buildString {
                    if (msg.modelId.isNotBlank()) append(msg.modelId.substringAfterLast('/'))
                    if (msg.latencyMs > 0L) {
                        if (isNotEmpty()) append(" · ")
                        append("${msg.latencyMs}ms")
                    }
                    if (msg.tokensOut > 0) {
                        if (isNotEmpty()) append(" · ")
                        append("${msg.tokensIn + msg.tokensOut} tok")
                    }
                }
                Text(
                    text = meta,
                    color = p.textSecondary,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
