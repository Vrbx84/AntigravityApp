package com.alam.antigravity.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.antigravity.ui.theme.GlassPill
import com.alam.antigravity.ui.theme.LocalGlassPalette

data class SlashAction(val command: String, val label: String)

private val SLASH_ACTIONS = listOf(
    SlashAction("/agent", "Switch to Agent tool mode"),
    SlashAction("/plan", "Switch to Plan mode"),
    SlashAction("/chat", "Switch to direct Chat mode"),
    SlashAction("/files", "Open Workspace files"),
    SlashAction("/diff", "Review file changes"),
    SlashAction("/terminal", "Open Terminal Console"),
    SlashAction("/mcp", "Manage MCP Servers & Plugins"),
    SlashAction("/models", "Open Models & Usage"),
    SlashAction("/voice", "Start Live Voice Chat"),
    SlashAction("/new", "New conversation")
)

@Composable
fun ComposerBar(
    text: String,
    onTextChange: (String) -> Unit,
    activeModelLabel: String,
    permissionPreset: String,
    agentMode: String = "AGENT",
    hidePermissionsSelector: Boolean,
    hideVoiceButton: Boolean = false,
    isStreaming: Boolean,
    isDictating: Boolean = false,
    isLiveVoiceActive: Boolean = false,
    workspaceFiles: List<String> = emptyList(),
    onSend: () -> Unit,
    onStop: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onCyclePermission: () -> Unit,
    onAttachFile: (() -> Unit)? = null,
    onDictateClick: (() -> Unit)? = null,
    onLiveVoiceClick: (() -> Unit)? = null,
    onSlashAction: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val p = LocalGlassPalette.current
    val shape = RoundedCornerShape(24.dp)
    val glowActive = isStreaming || isLiveVoiceActive
    val borderColor = if (glowActive) p.accent.copy(alpha = 0.90f) else p.glassBorderStrong
    val showSlashMenu = text.startsWith("/") && !text.contains(" ") && onSlashAction != null
    val showMentionMenu = text.contains("@") && text.substringAfterLast("@").none { it == ' ' } && workspaceFiles.isNotEmpty()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (showSlashMenu) {
            val q = text.lowercase()
            val matches = SLASH_ACTIONS.filter { it.command.startsWith(q) || it.label.contains(q.removePrefix("/"), ignoreCase = true) }
            if (matches.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(p.surface)
                        .border(1.dp, p.glassBorderStrong, RoundedCornerShape(16.dp))
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    matches.take(6).forEach { act ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSlashAction?.invoke(act.command) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(act.command, color = p.accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(act.label, color = p.textSecondary, fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }

        if (showMentionMenu) {
            val q = text.substringAfterLast("@").lowercase()
            val matches = workspaceFiles.filter { it.lowercase().contains(q) }.take(6)
            if (matches.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    matches.forEach { rel ->
                        GlassPill(
                            onClick = {
                                val prefix = text.substringBeforeLast("@")
                                onTextChange("$prefix@$rel ")
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text("@$rel", color = p.accent, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Brush.verticalGradient(listOf(p.surface, p.canvas)), shape)
                .border(if (glowActive) 1.5.dp else 1.dp, borderColor, shape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                if (text.isEmpty()) {
                    Text(
                        text = "Ask anything, @ to mention, / for actions",
                        color = p.textSecondary,
                        fontSize = 14.sp
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = onTextChange,
                    textStyle = TextStyle(
                        color = p.textPrimary,
                        fontSize = 14.5.sp,
                        lineHeight = 20.sp
                    ),
                    cursorBrush = SolidColor(p.accent),
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState())
                ) {
                    if (onAttachFile != null) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(p.glassTop)
                                .border(1.dp, p.glassBorder, CircleShape)
                                .clickable(onClick = onAttachFile),
                            contentAlignment = Alignment.Center
                        ) {
                            VectorIcon(IconKind.PLUS, p.textPrimary, size = 15.dp)
                        }
                    }

                    GlassPill(
                        onClick = onOpenModelPicker,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            VectorIcon(IconKind.SPARK, p.accent, size = 12.dp)
                            Text(
                                text = activeModelLabel.ifBlank { "Add model" },
                                color = p.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (!hidePermissionsSelector) {
                        GlassPill(
                            onClick = onCyclePermission,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                VectorIcon(
                                    IconKind.SHIELD,
                                    tint = when (permissionPreset) {
                                        "TURBO" -> p.warning
                                        "AUTO" -> p.success
                                        else -> p.textSecondary
                                    },
                                    size = 11.dp
                                )
                                Text(
                                    text = "${agentMode.take(1)}${permissionPreset.lowercase().replaceFirstChar { it.uppercase() }.take(3)}",
                                    color = p.textSecondary,
                                    fontSize = 10.5.sp
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!hideVoiceButton && onDictateClick != null) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(if (isDictating) p.danger.copy(0.25f) else p.glassTop)
                                .border(1.dp, if (isDictating) p.danger else p.glassBorder, CircleShape)
                                .clickable(onClick = onDictateClick),
                            contentAlignment = Alignment.Center
                        ) {
                            VectorIcon(IconKind.MIC, if (isDictating) p.danger else p.textPrimary, size = 15.dp)
                        }
                    }

                    val canSend = text.isNotBlank()
                    when {
                        isStreaming -> {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(p.danger)
                                    .clickable(onClick = onStop),
                                contentAlignment = Alignment.Center
                            ) {
                                VectorIcon(IconKind.STOP, Color.White, size = 15.dp)
                            }
                        }
                        canSend -> {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(p.accent)
                                    .clickable(onClick = onSend),
                                contentAlignment = Alignment.Center
                            ) {
                                VectorIcon(IconKind.SEND, Color.White, size = 16.dp)
                            }
                        }
                        !hideVoiceButton && onLiveVoiceClick != null -> {
                            // Exact white circular Live Voice Chat button from Antigravity screenshots!
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (isLiveVoiceActive) p.accent else Color.White)
                                    .clickable(onClick = onLiveVoiceClick),
                                contentAlignment = Alignment.Center
                            ) {
                                VectorIcon(
                                    IconKind.WAVE,
                                    if (isLiveVoiceActive) Color.White else Color(0xFF070708),
                                    size = 17.dp
                                )
                            }
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(p.glassTop),
                                contentAlignment = Alignment.Center
                            ) {
                                VectorIcon(IconKind.SEND, p.textSecondary, size = 16.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}
