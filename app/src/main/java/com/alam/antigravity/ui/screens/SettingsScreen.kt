package com.alam.antigravity.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.spacer
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.antigravity.R
import com.alam.antigravity.ui.theme.Glass
import com.alam.antigravity.ui.theme.GlassCard
import com.alam.antigravity.ui.theme.GlassPill
import com.alam.antigravity.ui.theme.AntigravityTheme
import kotlinx.coroutines.flow.collectAsStateWithLifecycle
import org.koin.androidx.compose.getViewModel

/**
 * SettingsScreen - Liquid Glass themes, safety toggles, export/import config
 */
@Composable
fun SettingsScreen(
    providerRouter: ProviderRouter = getViewModel(),
    modifier: Modifier = Modifier
) {
    val themeName by providerRouter.settingsStore?.theme?.collectAsStateWithLifecycle() ?: "OBSIDIAN_DARK"
    val safetyPolicy by providerRouter.settingsStore?.safetyPolicy?.collectAsStateWithLifecycle() ?: "REVIEW"
    val fontSize by providerRouter.settingsStore?.fontSizeSp?.collectAsStateWithLifecycle() ?: 14f
    val contrast by providerRouter.settingsStore?.contrast?.collectAsStateWithLifecycle() ?: "DEFAULT"
    val chatLayout by providerRouter.settingsStore?.chatLayout?.collectAsStateWithLifecycle() ?: "KNOWLEDGE_WORK"
    val hidePermissions by providerRouter.settingsStore?.hidePermissionsSelector?.collectAsStateWithLifecycle() ?: false
    val hideVoice by providerRouter.settingsStore?.hideVoiceButton?.collectAsStateWithLifecycle() ?: false
    val autoStopIdle by providerRouter.settingsStore?.autoStopIdleMin?.collectAsStateWithLifecycle() ?: 15
    val holdWakeLock by providerRouter.settingsStore?.holdWakeLock?.collectAsStateWithLifecycle() ?: false

    AntigravityTheme(themeName = themeName) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Preferences Section
            SettingsSection(title = "Preferences", themeName = themeName) {
                SettingsRow(
                    title = "Theme",
                    subtitle = "Visual appearance",
                    themeName = themeName
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("OBSIDIAN_DARK", "CRYSTAL_LIGHT", "FROST_DARK").forEach { t ->
                            GlassPill(
                                themeName = themeName,
                                selected = t == themeName,
                                onClick = { providerRouter.settingsStore?.setTheme(t) }
                            ) { Text(t.replace("_", " "), fontSize = 11.sp) }
                        }
                    }
                }
                
                SettingsRow(
                    title = "Contrast",
                    subtitle = "Text contrast level",
                    themeName = themeName
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("DEFAULT", "STRONG").forEach { c ->
                            GlassPill(
                                themeName = themeName,
                                selected = c == contrast,
                                onClick = { providerRouter.settingsStore?.setContrast(c) }
                            ) { Text(c, fontSize = 11.sp) }
                        }
                    }
                }
                
                SettingsRow(
                    title = "Font Size",
                    subtitle = "${fontSize.toInt()}sp",
                    themeName = themeName
                ) {
                    androidx.compose.material3.Slider(
                        value = fontSize,
                        onValueChange = { providerRouter.settingsStore?.setFontSizeSp(it) },
                        valueRange = 12f..20f,
                        steps = 8
                    )
                }
                
                SettingsRow(
                    title = "Chat Layout",
                    subtitle = "Interface density",
                    themeName = themeName
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("KNOWLEDGE_WORK", "SOFTWARE_ENGINEERING").forEach { l ->
                            GlassPill(
                                themeName = themeName,
                                selected = l == chatLayout,
                                onClick = { providerRouter.settingsStore?.setChatLayout(l) }
                            ) { Text(l.replace("_", " "), fontSize = 11.sp) }
                        }
                    }
                }
                
                SettingsToggle(
                    title = "Hide Permissions Selector",
                    subtitle = "Hide Turbo/Review/Auto pill in composer",
                    checked = hidePermissions,
                    onCheckedChange = { providerRouter.settingsStore?.setHidePermissionsSelector(it) },
                    themeName = themeName
                )
                
                SettingsToggle(
                    title = "Hide Voice Mode Button",
                    subtitle = "Hide live voice chat button",
                    checked = hideVoice,
                    onCheckedChange = { providerRouter.settingsStore?.setHideVoiceButton(it) },
                    themeName = themeName
                )
            }
            
            // Agent Section
            SettingsSection(title = "Agent", themeName = themeName) {
                SettingsRow(
                    title = "Safety Policy",
                    subtitle = "Default permission behavior",
                    themeName = themeName
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("TURBO", "REVIEW", "AUTO").forEach { p ->
                            GlassPill(
                                themeName = themeName,
                                selected = p == safetyPolicy,
                                onClick = { providerRouter.settingsStore?.setSafetyPolicy(p) }
                            ) { Text(p, fontSize = 11.sp) }
                        }
                    }
                }
            }
            
            // Power & Background Section
            SettingsSection(title = "Power & Background", themeName = themeName) {
                SettingsRow(
                    title = "Auto-Stop When Idle",
                    subtitle = "${autoStopIdle} minutes",
                    themeName = themeName
                ) {
                    androidx.compose.material3.Slider(
                        value = autoStopIdle.toFloat(),
                        onValueChange = { providerRouter.settingsStore?.setAutoStopIdleMin(it.toInt()) },
                        valueRange = 5f..60f,
                        steps = 11
                    )
                }
                
                SettingsToggle(
                    title = "Hold CPU Wake Lock 24/7",
                    subtitle = "Keep app alive in background",
                    checked = holdWakeLock,
                    onCheckedChange = { providerRouter.settingsStore?.setHoldWakeLock(it) },
                    themeName = themeName
                )
            }
            
            // Data Section
            SettingsSection(title = "Data & Backup", themeName = themeName) {
                SettingsRow(
                    title = "Export Config",
                    subtitle = "Export settings (no API keys)",
                    themeName = themeName,
                    action = {
                        Button(onClick = { /* TODO: Export */ }) {
                            Text("Export", fontSize = 12.sp)
                        }
                    }
                )
                
                SettingsRow(
                    title = "Import Config",
                    subtitle = "Import settings from file",
                    themeName = themeName,
                    action = {
                        Button(onClick = { /* TODO: Import */ }) {
                            Text("Import", fontSize = 12.sp)
                        }
                    }
                )
                
                SettingsRow(
                    title = "Backup & Restore",
                    subtitle = "Full backup (conversations, skills, settings - no keys)",
                    themeName = themeName,
                    action = {
                        Button(onClick = { /* TODO: Backup */ }) {
                            Text("Backup", fontSize = 12.sp)
                        }
                    }
                )
            }
            
            // About
            SettingsSection(title = "About", themeName = themeName) {
                SettingsRow(
                    title = "Version",
                    subtitle = "1.0.0 (build 1)",
                    themeName = themeName
                ) {}
                
                SettingsRow(
                    title = "Open Source",
                    subtitle = "MIT License · GitHub",
                    themeName = themeName,
                    action = {
                        Button(onClick = { /* TODO: Open GitHub */ }) {
                            Text("View", fontSize = 12.sp)
                        }
                    }
                )
                
                SettingsRow(
                    title = "Report Issue",
                    subtitle = "Bug report or feature request",
                    themeName = themeName,
                    action = {
                        Button(onClick = { /* TODO: Open issue */ }) {
                            Text("Report", fontSize = 12.sp)
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun SettingsSection(
    title: String,
    themeName: String,
    content: @Composable () -> Unit
) {
    GlassCard(themeName = themeName) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = AntigravityTheme.colorScheme.primary)
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
fun SettingsRow(
    title: String,
    subtitle: String,
    themeName: String,
    action: @Composable () -> Unit = {}
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(title, fontSize = 14.sp, color = AntigravityTheme.colorScheme.onSurface)
                Text(subtitle, fontSize = 12.sp, color = AntigravityTheme.colorScheme.onSurfaceVariant)
            }
            action()
        }
    }
}

@Composable
fun SettingsToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    themeName: String
) {
    SettingsRow(
        title = title,
        subtitle = subtitle,
        themeName = themeName
    ) {
        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF2F71E3),
                checkedTrackColor = Color(0xFF2F71E3).copy(alpha = 0.3f),
                uncheckedThumbColor = AntigravityTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = AntigravityTheme.colorScheme.outlineVariant
            )
        )
    }
}