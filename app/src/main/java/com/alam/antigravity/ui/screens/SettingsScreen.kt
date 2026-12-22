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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.antigravity.BuildConfig
import com.alam.antigravity.agent.ShellBackend
import com.alam.antigravity.data.prefs.AppSettings
import com.alam.antigravity.data.prefs.SettingsSnapshot
import com.alam.antigravity.ui.MainUiState
import com.alam.antigravity.ui.components.IconKind
import com.alam.antigravity.ui.components.VectorIcon
import com.alam.antigravity.ui.theme.GlassCard
import com.alam.antigravity.ui.theme.GlassPill
import com.alam.antigravity.ui.theme.GlassThemes
import com.alam.antigravity.ui.theme.LocalGlassPalette

private enum class SettingsPage(val title: String) {
    ROOT("Settings"),
    GENERAL("General"),
    APPEARANCE("Appearance"),
    VOICE("Voice"),
    SHORTCUTS("Keyboard Shortcuts"),
    NOTIFICATIONS("Notifications"),
    PERMISSIONS("Permissions"),
    BROWSER("Browser"),
    ENVIRONMENTS("Environments"),
    FEEDBACK("Give Feedback")
}

@Composable
fun SettingsScreen(
    ui: MainUiState,
    settingsSnapshot: SettingsSnapshot,
    settings: AppSettings,
    hasFastStt: Boolean,
    hasNotifyPermission: Boolean,
    onBack: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenPlugins: () -> Unit,
    onOpenAutomations: () -> Unit,
    onOpenTerminal: () -> Unit,
    onRequestNotifyPermission: () -> Unit,
    onSaveEnvEntry: (key: String, value: String, isNetworkSecret: Boolean) -> Unit,
    onDeleteEnvEntry: (key: String, isNetworkSecret: Boolean) -> Unit,
    onShowBanner: (String) -> Unit
) {
    val p = LocalGlassPalette.current
    val clipboard = LocalClipboardManager.current
    var page by remember { mutableStateOf(SettingsPage.ROOT) }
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
                    .clickable { if (page == SettingsPage.ROOT) onBack() else page = SettingsPage.ROOT },
                contentAlignment = Alignment.Center
            ) { VectorIcon(IconKind.BACK, p.textPrimary, size = 18.dp) }
            Text(page.title, color = p.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (page) {
                SettingsPage.ROOT -> {
                    // Exact 3 Groups from Blueprint §10!
                    item { GroupLabel("Preferences") }
                    item { SettingsNavRow("General", "Layout, input, backup & power") { page = SettingsPage.GENERAL } }
                    item { SettingsNavRow("Appearance", "${GlassThemes.byId(settingsSnapshot.themeId).label} · ${settingsSnapshot.fontSizeSp.toInt()}sp") { page = SettingsPage.APPEARANCE } }
                    item { SettingsNavRow("Voice", "${settingsSnapshot.voiceLanguage} · ${if (hasFastStt) "Cloud STT ready" else "On-device STT"}") { page = SettingsPage.VOICE } }
                    item { SettingsNavRow("Keyboard Shortcuts", "Bluetooth & tablet keybindings") { page = SettingsPage.SHORTCUTS } }
                    item { SettingsNavRow("Notifications", if (settingsSnapshot.notifyAgentDone) "Enabled" else "Off") { page = SettingsPage.NOTIFICATIONS } }

                    item { GroupLabel("Agent") }
                    item { SettingsNavRow("Models & Usage", "${ui.providers.size} providers · ${ui.storedKeyCount} keys", highlight = true, onClick = onOpenModels) }
                    item { SettingsNavRow("Permissions", "${settingsSnapshot.agentMode} · ${settingsSnapshot.permissionPreset}") { page = SettingsPage.PERMISSIONS } }
                    item { SettingsNavRow("Browser", "JS: ${settingsSnapshot.jsPolicy}") { page = SettingsPage.BROWSER } }
                    item { SettingsNavRow("Plugins", "${settingsSnapshot.installedPlugins.size} tools · ${ui.mcpServers.count { it.enabled }} MCP", onClick = onOpenPlugins) }
                    item { SettingsNavRow("Automations", "${settingsSnapshot.automations.size} workflows · ${ui.automationRuns.size} runs", onClick = onOpenAutomations) }
                    item { SettingsNavRow("Terminal", if (settingsSnapshot.shellEnabled) "${settingsSnapshot.shellBackend} enabled" else "Sandbox sh (Agent tool OFF)", onClick = onOpenTerminal) }

                    item { GroupLabel("System") }
                    item { SettingsNavRow("Environments", "${settingsSnapshot.envVars.size} variables & network secrets") { page = SettingsPage.ENVIRONMENTS } }
                    item { SettingsNavRow("Give Feedback", "Bug report / feature draft") { page = SettingsPage.FEEDBACK } }

                    item {
                        Spacer(Modifier.height(4.dp))
                        GlassCard(cornerRadius = 16.dp, contentPadding = PaddingValues(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    modifier = Modifier.size(38.dp).clip(CircleShape).background(p.accent),
                                    contentAlignment = Alignment.Center
                                ) { Text("A", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                                Column {
                                    Text(settingsSnapshot.displayName, color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${BuildConfig.APPLICATION_ID} · v${BuildConfig.VERSION_NAME}", color = p.textSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                SettingsPage.GENERAL -> {
                    item {
                        GlassCard(cornerRadius = 16.dp) {
                            Text("Interface Layout", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("KNOWLEDGE_WORK" to "Knowledge Work", "SOFTWARE_ENGINEERING" to "Software Eng").forEach { (id, lbl) ->
                                    GlassPill(selected = settingsSnapshot.interfaceLayout == id, onClick = { settings.updateLayout(id) }) {
                                        Text(lbl, color = p.textPrimary, fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        GlassCard(cornerRadius = 16.dp) {
                            Text("Chat Input Bar", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(6.dp))
                            ToggleRow("Hide Permissions Selector", settingsSnapshot.hidePermissionsSelector) { settings.updateHidePermissionsSelector(it) }
                            ToggleRow("Hide Voice Mode Buttons", settingsSnapshot.hideVoiceButton) { settings.updateHideVoiceButton(it) }
                            ToggleRow("Show Context & Model Indicator", settingsSnapshot.showContextIndicator) { settings.updateShowContextIndicator(it) }
                            Spacer(Modifier.height(6.dp))
                            Text("App Language", color = p.textPrimary, fontSize = 13.sp)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("AUTO", "EN", "HI", "HINGLISH").forEach { l ->
                                    GlassPill(selected = settingsSnapshot.language == l, onClick = { settings.updateLanguage(l) }) {
                                        Text(l, color = p.textPrimary, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        GlassCard(cornerRadius = 16.dp, onClick = { promptDraft = settingsSnapshot.systemPrompt; showPromptDialog = true }) {
                            Text("System Prompt", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text(settingsSnapshot.systemPrompt.take(90) + "…", color = p.textSecondary, fontSize = 11.5.sp)
                        }
                    }
                    item {
                        GlassCard(cornerRadius = 16.dp) {
                            Text("Backup & Restore (No Secrets)", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("Always excludes API keys, keystores & network secrets.", color = p.textSecondary, fontSize = 11.5.sp)
                            Spacer(Modifier.height(8.dp))
                            GlassPill(onClick = { showBackupDialog = true }) {
                                Text("Export / Import JSON", color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    item {
                        GlassCard(cornerRadius = 16.dp) {
                            Text("Security Vault Status", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text(
                                "• Cipher: AES-256-GCM (Android Keystore)\n• Hardware-backed: ${if (ui.hardwareBackedKeystore) "Yes" else "Software fallback"}\n• allowBackup: false",
                                color = p.textSecondary, fontSize = 11.5.sp, lineHeight = 17.sp
                            )
                        }
                    }
                }

                SettingsPage.APPEARANCE -> {
                    item {
                        GlassCard(cornerRadius = 16.dp) {
                            Text("Liquid Glass Theme", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlassThemes.all.forEach { t ->
                                    GlassPill(selected = settingsSnapshot.themeId == t.id, onClick = { settings.updateTheme(t.id) }) {
                                        Text(t.label, color = p.textPrimary, fontSize = 11.5.sp)
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            ToggleRow("Verbose Reasoning & Stats", settingsSnapshot.verboseSteps) { settings.updateVerboseSteps(it) }
                            ToggleRow("Strong Border Contrast", settingsSnapshot.contrast == "STRONG") { settings.updateContrast(if (it) "STRONG" else "DEFAULT") }
                            Spacer(Modifier.height(8.dp))
                            Text("Font Size · ${settingsSnapshot.fontSizeSp.toInt()}sp", color = p.textPrimary, fontSize = 13.sp)
                            Slider(value = settingsSnapshot.fontSizeSp, onValueChange = { settings.updateFontSize(it) }, valueRange = 12f..18f, colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent))
                        }
                    }
                    item {
                        GlassCard(cornerRadius = 16.dp) {
                            Text("Active Design Tokens", color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(6.dp))
                            Text("Canvas: #070708  ·  Foreground: #FFFFFF  ·  Accent: #2F71E3", color = p.textSecondary, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }

                SettingsPage.VOICE -> {
                    item {
                        GlassCard(cornerRadius = 16.dp) {
                            Text("Voice Chat & Dictation", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (hasFastStt) "Fast Cloud STT Active (Groq / Gemini / OpenAI)" else "Using zero-key on-device SpeechRecognizer fallback",
                                color = if (hasFastStt) p.success else p.textSecondary,
                                fontSize = 11.5.sp
                            )
                            Spacer(Modifier.height(10.dp))
                            Text("Speech Language", color = p.textPrimary, fontSize = 13.sp)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("en-IN" to "Hinglish/EN-IN", "hi-IN" to "Hindi", "en-US" to "EN-US").forEach { (tag, lbl) ->
                                    GlassPill(selected = settingsSnapshot.voiceLanguage == tag, onClick = { settings.updateVoiceLanguage(tag) }) {
                                        Text(lbl, color = p.textPrimary, fontSize = 11.5.sp)
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            ToggleRow("Speak Replies in Live Voice", settingsSnapshot.speakReplies) { settings.updateSpeakReplies(it) }
                            Spacer(Modifier.height(8.dp))
                            Text("Speech Speed · ${String.format("%.2fx", settingsSnapshot.voiceRate)}", color = p.textPrimary, fontSize = 13.sp)
                            Slider(value = settingsSnapshot.voiceRate, onValueChange = { settings.updateVoiceRate(it) }, valueRange = 0.85f..1.5f, colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent))
                        }
                    }
                }

                SettingsPage.SHORTCUTS -> {
                    item {
                        GlassCard(cornerRadius = 16.dp) {
                            Text("Reference Keybindings (Bluetooth / Tablet)", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(8.dp))
                            listOf(
                                "Ctrl + K / P" to "Quick search conversations",
                                "Ctrl + D" to "Cancel / Stop generation",
                                "Ctrl + /" to "Switch model slot",
                                "Ctrl + M" to "Toggle Live Voice Chat",
                                "Alt + M" to "Mute microphone",
                                "Ctrl + B" to "Toggle Workspace panel"
                            ).forEach { (k, v) ->
                                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(v, color = p.textSecondary, fontSize = 12.sp)
                                    Text(k, color = p.accent, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }

                SettingsPage.NOTIFICATIONS -> {
                    item {
                        GlassCard(cornerRadius = 16.dp) {
                            ToggleRow("Enable Agent Notifications", settingsSnapshot.notifyAgentDone) { settings.updateNotifyAgentDone(it) }
                            ToggleRow("Enable Completion Sounds", settingsSnapshot.notifySounds) { settings.updateNotifySounds(it) }
                            Spacer(Modifier.height(8.dp))
                            Text("Sound Volume · ${settingsSnapshot.notifyVolume}%", color = p.textPrimary, fontSize = 13.sp)
                            Slider(value = settingsSnapshot.notifyVolume.toFloat(), onValueChange = { settings.updateNotifyVolume(it.toInt()) }, valueRange = 0f..100f, colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent))
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (hasNotifyPermission) "Android notification permission granted." else "Android 13+ notification permission needed for background automation alerts.",
                                color = if (hasNotifyPermission) p.success else p.warning,
                                fontSize = 11.5.sp
                            )
                            if (!hasNotifyPermission) {
                                Spacer(Modifier.height(6.dp))
                                GlassPill(selected = true, onClick = onRequestNotifyPermission) {
                                    Text("Grant Notification Permission", color = p.accent, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }

                SettingsPage.PERMISSIONS -> {
                    item {
                        GlassCard(cornerRadius = 16.dp) {
                            Text("Agent Mode", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("AGENT", "PLAN", "CHAT").forEach { m ->
                                    GlassPill(selected = settingsSnapshot.agentMode == m, onClick = { settings.updateAgentMode(m) }) {
                                        Text(m, color = p.textPrimary, fontSize = 11.5.sp)
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text("File Edit Approval Policy", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("REVIEW asks Deny / Always / Allow with a live diff preview before editing or deleting files.", color = p.textSecondary, fontSize = 11.5.sp)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("REVIEW", "AUTO", "TURBO").forEach { preset ->
                                    GlassPill(selected = settingsSnapshot.permissionPreset == preset, onClick = { settings.updatePermissionPreset(preset) }) {
                                        Text(preset, color = p.textPrimary, fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        ShellBridgeSettingsCard(ui, settingsSnapshot, settings, onShowBanner)
                    }
                }

                SettingsPage.BROWSER -> {
                    item {
                        BrowserPolicyCard(settingsSnapshot, settings)
                    }
                }

                SettingsPage.ENVIRONMENTS -> {
                    item {
                        EnvironmentsCard(settingsSnapshot, onSaveEnvEntry, onDeleteEnvEntry)
                    }
                }

                SettingsPage.FEEDBACK -> {
                    item {
                        FeedbackCard(onShowBanner)
                    }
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
                    value = promptDraft, onValueChange = { promptDraft = it }, minLines = 5, maxLines = 10,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.glassBorderStrong, focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = { settings.updateSystemPrompt(promptDraft); showPromptDialog = false }, colors = ButtonDefaults.buttonColors(containerColor = p.accent)) {
                    Text("Save", color = Color.White)
                }
            },
            dismissButton = { TextButton(onClick = { showPromptDialog = false }) { Text("Cancel", color = p.textSecondary) } }
        )
    }

    if (showBackupDialog) {
        AlertDialog(
            onDismissRequest = { showBackupDialog = false },
            containerColor = p.surface,
            title = { Text("Preferences Backup (No Keys)", color = p.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassPill(onClick = { clipboard.setText(AnnotatedString(settings.exportSafeJson())); onShowBanner("Export JSON copied (keys excluded).") }) {
                        Text("Copy Export JSON", color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    OutlinedTextField(
                        value = importText, onValueChange = { importText = it }, label = { Text("Paste JSON to restore") }, minLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.glassBorderStrong, focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val ok = settings.importSafeJson(importText)
                    onShowBanner(if (ok) "Preferences restored." else "Invalid JSON.")
                    if (ok) { importText = ""; showBackupDialog = false }
                }, colors = ButtonDefaults.buttonColors(containerColor = p.accent)) { Text("Restore", color = Color.White) }
            },
            dismissButton = { TextButton(onClick = { showBackupDialog = false }) { Text("Close", color = p.textSecondary) } }
        )
    }
}

@Composable
private fun BrowserPolicyCard(s: SettingsSnapshot, settings: AppSettings) {
    val p = LocalGlassPalette.current
    var allow by remember(s.browserAllowlist) { mutableStateOf(s.browserAllowlist) }
    var deny by remember(s.browserDenylist) { mutableStateOf(s.browserDenylist) }
    GlassCard(cornerRadius = 16.dp) {
        Text("JavaScript Execution Policy", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("REQUEST_REVIEW" to "Review", "ALLOW" to "Allow", "BLOCK" to "Block").forEach { (id, lbl) ->
                GlassPill(selected = s.jsPolicy == id, onClick = { settings.updateJsPolicy(id) }) {
                    Text(lbl, color = p.textPrimary, fontSize = 11.5.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = allow, onValueChange = { allow = it }, label = { Text("Allowed domains CSV (empty = all)") }, singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.glassBorderStrong, focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = deny, onValueChange = { deny = it }, label = { Text("Denied domains CSV") }, singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.glassBorderStrong, focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        GlassPill(selected = true, onClick = { settings.updateBrowserAllowlist(allow); settings.updateBrowserDenylist(deny) }) {
            Text("Save Domain Rules", color = p.accent, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun ShellBridgeSettingsCard(
    ui: MainUiState,
    s: SettingsSnapshot,
    settings: AppSettings,
    onShowBanner: (String) -> Unit
) {
    val p = LocalGlassPalette.current
    var rishDraft by remember(s.customRishPath) { mutableStateOf(s.customRishPath) }

    GlassCard(cornerRadius = 16.dp) {
        Text("Shell Execution Bridge (Zero-Root)", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text(
            "Lets the agent propose run_shell commands (requires Shell Bridge plugin ON; always prompts in REVIEW & AUTO modes).",
            color = p.textSecondary,
            fontSize = 11.5.sp
        )
        Spacer(Modifier.height(6.dp))
        ToggleRow("Allow Agent run_shell Tool", s.shellEnabled) { settings.updateShellEnabled(it) }
        Spacer(Modifier.height(8.dp))
        Text("Default Shell Backend", color = p.textPrimary, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ShellBackend.entries.forEach { b ->
                GlassPill(selected = s.shellBackend == b.name, onClick = { settings.updateShellBackend(b.name) }) {
                    Text(b.label, color = p.textPrimary, fontSize = 11.5.sp)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "• Termux installed: ${if (ui.termuxInstalled) "Yes" else "No"}\n• Shizuku rish binary: ${if (ui.rishAvailable) "Found" else "Not found"}",
            color = p.textSecondary,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = rishDraft,
            onValueChange = { rishDraft = it },
            label = { Text("Custom rish path (optional)") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.glassBorderStrong, focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        GlassPill(selected = true, onClick = {
            settings.updateCustomRishPath(rishDraft)
            onShowBanner("Shell Bridge settings saved.")
        }) {
            Text("Save rish Path", color = p.accent, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun EnvironmentsCard(
    s: SettingsSnapshot,
    onSaveEnvEntry: (key: String, value: String, isNetworkSecret: Boolean) -> Unit,
    onDeleteEnvEntry: (key: String, isNetworkSecret: Boolean) -> Unit
) {
    val p = LocalGlassPalette.current
    var key by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var isSecret by remember { mutableStateOf(true) }

    GlassCard(cornerRadius = 16.dp) {
        Text("Network Secrets & Env Vars", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text("Network Secrets are AES-256-GCM encrypted in Android Keystore and NEVER exposed to shell runs or JSON backups.", color = p.textSecondary, fontSize = 11.5.sp)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = key, onValueChange = { key = it }, label = { Text("Key (e.g., GITHUB_HOST)") }, singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.glassBorderStrong, focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = value, onValueChange = { value = it }, label = { Text("Value") }, singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.glassBorderStrong, focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        ToggleRow("Encrypt in Keystore (Network Secret)", isSecret) { isSecret = it }
        GlassPill(selected = true, onClick = {
            if (key.isNotBlank() && value.isNotBlank()) {
                onSaveEnvEntry(key.trim(), value.trim(), isSecret)
                key = ""; value = ""
            }
        }) { Text("+ Add Entry", color = p.accent, fontSize = 11.5.sp, fontWeight = FontWeight.Medium) }
        Spacer(Modifier.height(8.dp))
        s.envVars.forEach { ev ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${ev.key} (${if (ev.isNetworkSecret) "KEYSTORE SECRET" else "ENV"})", color = p.textPrimary, fontSize = 12.sp)
                    Text(if (ev.isNetworkSecret) "•••••••• (AES-256-GCM)" else ev.value, color = if (ev.isNetworkSecret) p.success else p.textSecondary, fontSize = 11.sp)
                }
                VectorIcon(IconKind.TRASH, p.danger.copy(0.8f), 14.dp, Modifier.clickable { onDeleteEnvEntry(ev.key, ev.isNetworkSecret) })
            }
        }
    }
}

@Composable
private fun FeedbackCard(onShowBanner: (String) -> Unit) {
    val p = LocalGlassPalette.current
    val clipboard = LocalClipboardManager.current
    var type by remember { mutableStateOf("Bug Report") }
    var text by remember { mutableStateOf("") }
    GlassCard(cornerRadius = 16.dp) {
        Text("Draft Feedback / Issue", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Bug Report", "Feature Request", "Voice", "BYOK").forEach { t ->
                GlassPill(selected = type == t, onClick = { type = t }) { Text(t, color = p.textPrimary, fontSize = 11.sp) }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = text, onValueChange = { text = it }, label = { Text("Describe the issue or feature…") }, minLines = 4,
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.glassBorderStrong, focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        GlassPill(selected = true, onClick = {
            val report = "[$type] Antigravity v${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})\n\n$text"
            clipboard.setText(AnnotatedString(report))
            onShowBanner("Feedback draft copied (zero keys included).")
        }) { Text("Copy Issue Report", color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium) }
    }
}

@Composable
private fun SettingsNavRow(title: String, subtitle: String, highlight: Boolean = false, onClick: () -> Unit) {
    val p = LocalGlassPalette.current
    GlassCard(cornerRadius = 14.dp, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), highlighted = highlight, onClick = onClick) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, color = p.textSecondary, fontSize = 11.5.sp)
            }
            VectorIcon(IconKind.CHEVRON_RIGHT, p.textSecondary, size = 15.dp)
        }
    }
}

@Composable
private fun GroupLabel(title: String) {
    val p = LocalGlassPalette.current
    Text(title.uppercase(), color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalGlassPalette.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = p.textPrimary, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = p.accent))
    }
}
