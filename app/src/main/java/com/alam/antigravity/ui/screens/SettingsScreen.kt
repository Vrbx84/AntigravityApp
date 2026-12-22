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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.antigravity.BuildConfig
import com.alam.antigravity.data.prefs.AppSettings
import com.alam.antigravity.data.prefs.SettingsSnapshot
import com.alam.antigravity.ui.MainUiState
import com.alam.antigravity.ui.components.IconKind
import com.alam.antigravity.ui.components.VectorIcon
import com.alam.antigravity.ui.theme.GlassCard
import com.alam.antigravity.ui.theme.GlassPill
import com.alam.antigravity.ui.theme.GlassThemes
import com.alam.antigravity.ui.theme.LocalGlassPalette

@Composable
fun SettingsScreen(
    ui: MainUiState,
    settingsSnapshot: SettingsSnapshot,
    settings: AppSettings,
    onBack: () -> Unit,
    onOpenModels: () -> Unit,
    onShowBanner: (String) -> Unit
) {
    val p = LocalGlassPalette.current
    val clipboard = LocalClipboardManager.current
    var showBackupDialog by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var showPromptDialog by remember { mutableStateOf(false) }
    var promptDraft by remember { mutableStateOf(settingsSnapshot.systemPrompt) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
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
            Text("Settings", color = p.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // AGENT
            item { GroupLabel("Agent") }
            item {
                GlassCard(cornerRadius = 16.dp, onClick = onOpenModels) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Models & Usage (BYOK Hub)", color = p.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            Text("${ui.providers.size} providers · ${ui.storedKeyCount} encrypted keys", color = p.textSecondary, fontSize = 11.5.sp)
                        }
                        VectorIcon(IconKind.CHEVRON_RIGHT, p.textSecondary, size = 16.dp)
                    }
                }
            }
            item {
                GlassCard(cornerRadius = 16.dp) {
                    Text("Permissions Preset", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("Applies to tool actions in Phase 2 (file edits, shell, MCP).", color = p.textSecondary, fontSize = 11.5.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("REVIEW", "AUTO", "TURBO").forEach { preset ->
                            GlassPill(
                                selected = settingsSnapshot.permissionPreset == preset,
                                onClick = { settings.updatePermissionPreset(preset) }
                            ) {
                                Text(preset.lowercase().replaceFirstChar { it.uppercase() }, color = p.textPrimary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            item {
                GlassCard(cornerRadius = 16.dp, onClick = {
                    promptDraft = settingsSnapshot.systemPrompt
                    showPromptDialog = true
                }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("System Prompt", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text(settingsSnapshot.systemPrompt.take(72) + if (settingsSnapshot.systemPrompt.length > 72) "…" else "", color = p.textSecondary, fontSize = 11.5.sp)
                        }
                        VectorIcon(IconKind.CHEVRON_RIGHT, p.textSecondary, size = 16.dp)
                    }
                }
            }

            // APPEARANCE
            item { GroupLabel("Appearance") }
            item {
                GlassCard(cornerRadius = 16.dp) {
                    Text("Liquid Glass Theme", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassThemes.all.forEach { t ->
                            GlassPill(
                                selected = settingsSnapshot.themeId == t.id,
                                onClick = { settings.updateTheme(t.id) }
                            ) {
                                Text(t.label, color = p.textPrimary, fontSize = 11.5.sp)
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Strong Border Contrast", color = p.textPrimary, fontSize = 13.5.sp)
                        Switch(
                            checked = settingsSnapshot.contrast == "STRONG",
                            onCheckedChange = { settings.updateContrast(if (it) "STRONG" else "DEFAULT") },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = p.accent)
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    Text("Font Size · ${settingsSnapshot.fontSizeSp.toInt()}sp", color = p.textPrimary, fontSize = 13.sp)
                    Slider(
                        value = settingsSnapshot.fontSizeSp,
                        onValueChange = { settings.updateFontSize(it) },
                        valueRange = 12f..18f,
                        colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent)
                    )
                }
            }

            // GENERAL
            item { GroupLabel("Preferences") }
            item {
                GlassCard(cornerRadius = 16.dp) {
                    ToggleRow("Verbose Reasoning & Stats", settingsSnapshot.verboseSteps) {
                        settings.updateVerboseSteps(it)
                    }
                    ToggleRow("Show Context & Model Indicator", settingsSnapshot.showContextIndicator) {
                        settings.updateShowContextIndicator(it)
                    }
                    ToggleRow("Hide Permissions Pill in Composer", settingsSnapshot.hidePermissionsSelector) {
                        settings.updateHidePermissionsSelector(it)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Language", color = p.textPrimary, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("AUTO", "EN", "HI", "HINGLISH").forEach { lang ->
                            GlassPill(
                                selected = settingsSnapshot.language == lang,
                                onClick = { settings.updateLanguage(lang) }
                            ) {
                                Text(lang, color = p.textPrimary, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // SYSTEM & SECURITY
            item { GroupLabel("Security & System") }
            item {
                GlassCard(cornerRadius = 16.dp) {
                    Text("Security Vault", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "• Cipher: AES-256-GCM (Android Keystore)\n" +
                            "• Hardware-backed: ${if (ui.hardwareBackedKeystore) "Yes" else "Software fallback"}\n" +
                            "• allowBackup: false (excluded from cloud backups)\n" +
                            "• HTTPS enforced globally (loopback allowed for Ollama)\n" +
                            "• Zero raw key logging",
                        color = p.textSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    GlassPill(
                        onClick = { showBackupDialog = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text("Export / Import Preferences JSON (No Keys)", color = p.textPrimary, fontSize = 11.5.sp)
                    }
                }
            }
            item {
                GlassCard(cornerRadius = 16.dp) {
                    Text("About Antigravity (BYOK)", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Package: ${BuildConfig.APPLICATION_ID}\n" +
                            "Version: ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})\n" +
                            "Separate from com.agy — runs safely side-by-side.",
                        color = p.textSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }
    }

    if (showPromptDialog) {
        AlertDialog(
            onDismissRequest = { showPromptDialog = false },
            containerColor = p.surface,
            title = { Text("System Prompt", color = p.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = promptDraft,
                    onValueChange = { promptDraft = it },
                    minLines = 4,
                    maxLines = 8,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.accent,
                        unfocusedBorderColor = p.glassBorderStrong,
                        focusedTextColor = p.textPrimary,
                        unfocusedTextColor = p.textPrimary,
                        cursorColor = p.accent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        settings.updateSystemPrompt(promptDraft)
                        showPromptDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.accent)
                ) { Text("Save", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showPromptDialog = false }) { Text("Cancel", color = p.textSecondary) }
            }
        )
    }

    if (showBackupDialog) {
        AlertDialog(
            onDismissRequest = { showBackupDialog = false },
            containerColor = p.surface,
            title = { Text("Preferences Backup (No Keys)", color = p.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassPill(
                        onClick = {
                            clipboard.setText(AnnotatedString(settings.exportSafeJson()))
                            onShowBanner("Preferences JSON copied (API keys excluded).")
                        }
                    ) {
                        Text("Copy Export JSON", color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    OutlinedTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        label = { Text("Paste JSON to restore") },
                        minLines = 4,
                        maxLines = 6,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = p.accent,
                            unfocusedBorderColor = p.glassBorderStrong,
                            focusedTextColor = p.textPrimary,
                            unfocusedTextColor = p.textPrimary,
                            cursorColor = p.accent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ok = settings.importSafeJson(importText)
                        onShowBanner(if (ok) "Preferences restored." else "Invalid JSON format.")
                        if (ok) {
                            importText = ""
                            showBackupDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.accent)
                ) { Text("Restore", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showBackupDialog = false }) { Text("Close", color = p.textSecondary) }
            }
        )
    }
}

@Composable
private fun GroupLabel(title: String) {
    val p = LocalGlassPalette.current
    Text(
        text = title.uppercase(),
        color = p.textSecondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 6.dp, start = 4.dp)
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalGlassPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = p.textPrimary, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = p.accent)
        )
    }
}
