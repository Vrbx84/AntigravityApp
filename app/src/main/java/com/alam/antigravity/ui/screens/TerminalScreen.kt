package com.alam.antigravity.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.antigravity.agent.ShellBackend
import com.alam.antigravity.agent.ShellResult
import com.alam.antigravity.ui.components.IconKind
import com.alam.antigravity.ui.components.VectorIcon
import com.alam.antigravity.ui.theme.GlassCard
import com.alam.antigravity.ui.theme.GlassPill
import com.alam.antigravity.ui.theme.LocalGlassPalette

@Composable
fun TerminalScreen(
    workspaceId: String,
    workspacePath: String,
    activeBackend: ShellBackend,
    termuxInstalled: Boolean,
    rishAvailable: Boolean,
    history: List<ShellResult>,
    isRunning: Boolean,
    onSelectBackend: (ShellBackend) -> Unit,
    onRunCommand: (String) -> Unit,
    onClearHistory: () -> Unit,
    onBack: () -> Unit
) {
    val p = LocalGlassPalette.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()
    var cmdText by remember { mutableStateOf("") }

    LaunchedEffect(history.size) {
        if (history.isNotEmpty()) {
            listState.animateScrollToItem(history.lastIndex)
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
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(p.glassTop)
                        .border(1.dp, p.glassBorder, CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) { VectorIcon(IconKind.BACK, p.textPrimary, size = 18.dp) }
                Column {
                    Text("Terminal", color = p.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text("Workspace: $workspaceId", color = p.textSecondary, fontSize = 11.sp)
                }
            }
            if (history.isNotEmpty()) {
                GlassPill(onClick = onClearHistory, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)) {
                    Text("Clear", color = p.textSecondary, fontSize = 11.5.sp)
                }
            }
        }

        // Backend Picker Pills + Environment Status
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ShellBackend.entries.forEach { b ->
                    val statusDot = when (b) {
                        ShellBackend.SANDBOX_SH -> p.success
                        ShellBackend.TERMUX_INTENT -> if (termuxInstalled) p.success else p.warning
                        ShellBackend.SHIZUKU_RISH -> if (rishAvailable) p.success else p.warning
                    }
                    GlassPill(
                        selected = activeBackend == b,
                        onClick = { onSelectBackend(b) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(statusDot))
                            Text(b.label, color = p.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            Text(
                text = when (activeBackend) {
                    ShellBackend.SANDBOX_SH -> "cwd: $workspacePath  ·  Network Secrets isolated"
                    ShellBackend.TERMUX_INTENT -> if (termuxInstalled) "Termux detected · Requires allow-external-apps=true" else "Termux (com.termux) not installed"
                    ShellBackend.SHIZUKU_RISH -> if (rishAvailable) "rish binary ready · Elevated ADB shell" else "Export rish to app files/bin/rish or set custom path in Settings"
                },
                color = p.textSecondary,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace
            )

            // Quick commands
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("ls -la", "pwd", "find . -maxdepth 3", "date", "uname -a").forEach { quick ->
                    GlassPill(
                        onClick = { if (!isRunning) onRunCommand(quick) },
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(quick, color = p.accent, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Output Scrollback
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (history.isEmpty()) {
                item {
                    GlassCard(cornerRadius = 14.dp, contentPadding = PaddingValues(14.dp)) {
                        Text(
                            text = "Run commands inside the project sandbox, hand off to Termux, or invoke Shizuku rish.\nAPI keys & Network Secrets are never exposed to the shell environment.",
                            color = p.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            } else {
                items(history) { res ->
                    val statusColor = if (res.isOk) p.success else p.danger
                    GlassCard(cornerRadius = 14.dp, contentPadding = PaddingValues(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$ ${res.command}",
                                color = p.accent,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${res.backend.label} · exit ${res.exitCode} · ${res.durationMs}ms",
                                    color = statusColor,
                                    fontSize = 9.5.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                VectorIcon(
                                    IconKind.COPY,
                                    p.textSecondary,
                                    size = 13.dp,
                                    modifier = Modifier.clickable {
                                        clipboard.setText(AnnotatedString(res.formattedOutput()))
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        SelectionContainer {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(p.codeBg)
                                    .horizontalScroll(rememberScrollState())
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = res.formattedOutput(),
                                    color = p.textPrimary,
                                    fontSize = 11.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Command Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(p.surface)
                .border(1.dp, if (isRunning) p.accent else p.glassBorderStrong, RoundedCornerShape(22.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(">_", color = p.accent, fontSize = 13.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            Box(modifier = Modifier.weight(1f)) {
                if (cmdText.isEmpty()) {
                    Text(
                        text = if (isRunning) "Running command…" else "Enter shell command…",
                        color = p.textSecondary,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                BasicTextField(
                    value = cmdText,
                    onValueChange = { cmdText = it },
                    singleLine = true,
                    textStyle = TextStyle(color = p.textPrimary, fontSize = 13.sp, fontFamily = FontFamily.Monospace),
                    cursorBrush = SolidColor(p.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (cmdText.isNotBlank() && !isRunning) p.accent else p.glassTop)
                    .clickable(enabled = cmdText.isNotBlank() && !isRunning) {
                        val toRun = cmdText
                        cmdText = ""
                        onRunCommand(toRun)
                    },
                contentAlignment = Alignment.Center
            ) {
                VectorIcon(IconKind.SEND, if (cmdText.isNotBlank() && !isRunning) Color.White else p.textSecondary, size = 15.dp)
            }
        }
    }
}
