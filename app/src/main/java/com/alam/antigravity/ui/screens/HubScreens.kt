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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.antigravity.data.prefs.AppSettings
import com.alam.antigravity.data.prefs.AutomationItem
import com.alam.antigravity.data.prefs.SettingsSnapshot
import com.alam.antigravity.ui.components.IconKind
import com.alam.antigravity.ui.components.VectorIcon
import com.alam.antigravity.ui.theme.GlassCard
import com.alam.antigravity.ui.theme.GlassPill
import com.alam.antigravity.ui.theme.LocalGlassPalette

private data class PluginCatalogItem(
    val id: String,
    val title: String,
    val category: String,
    val description: String
)

private val BUILTIN_PLUGINS = listOf(
    PluginCatalogItem("workspace_files", "Workspace File Tools", "Built for Android", "Read, write, patch, search & delete files inside the sandboxed project workspace with live diff review."),
    PluginCatalogItem("web_search", "Web Search (DuckDuckGo Lite)", "Workspace", "Zero-key live internet search wrapped inside <tool_data> prompt-injection delimiters."),
    PluginCatalogItem("url_reader", "Clean URL Reader (Jina)", "Workspace", "Fetches clean Markdown from HTTPS URLs respecting Browser allow/deny domain rules."),
    PluginCatalogItem("artifacts", "Artifacts & Plan Docs", "Dev Tools", "Lets the agent create structured Markdown plans, specs & code artifacts in the side panel.")
)

@Composable
fun PluginsScreen(
    settingsSnapshot: SettingsSnapshot,
    settings: AppSettings,
    onBack: () -> Unit
) {
    val p = LocalGlassPalette.current
    var tab by remember { mutableStateOf(0) } // 0=Marketplace, 1=Installed
    var skillsDraft by remember { mutableStateOf(settingsSnapshot.customSkillsMarkdown) }
    var showSkillsDialog by remember { mutableStateOf(false) }

    val list = if (tab == 0) BUILTIN_PLUGINS else BUILTIN_PLUGINS.filter { it.id in settingsSnapshot.installedPlugins }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        HubHeader("Plugins & Skills", "Tools, rules & MCP roadmap", onBack)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(p.surface)
                .border(1.dp, p.glassBorder, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Marketplace", "Installed (${settingsSnapshot.installedPlugins.size})").forEachIndexed { idx, label ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (tab == idx) p.accent else Color.Transparent)
                        .clickable { tab = idx }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (tab == idx) Color.White else p.textSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassCard(cornerRadius = 16.dp, highlighted = true, onClick = {
                    skillsDraft = settingsSnapshot.customSkillsMarkdown
                    showSkillsDialog = true
                }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Custom Rules & Skills (.md)", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (settingsSnapshot.customSkillsMarkdown.isBlank()) "Tap to paste AGENTS.md / custom rules injected into every agent run." else "${settingsSnapshot.customSkillsMarkdown.lines().size} lines active",
                                color = p.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                        VectorIcon(IconKind.CHEVRON_RIGHT, p.textSecondary, 16.dp)
                    }
                }
            }

            items(list, key = { it.id }) { item ->
                val enabled = item.id in settingsSnapshot.installedPlugins
                GlassCard(cornerRadius = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(item.category, color = p.accent, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { settings.togglePlugin(item.id) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = p.accent)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(item.description, color = p.textSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                }
            }

            item {
                GlassCard(cornerRadius = 14.dp) {
                    Text("MCP Streamable HTTP (Phase 3)", color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text("Remote MCP servers & Shizuku/Termux shell bridge are slated for Phase 3.", color = p.textSecondary, fontSize = 11.5.sp)
                }
            }
        }
    }

    if (showSkillsDialog) {
        AlertDialog(
            onDismissRequest = { showSkillsDialog = false },
            containerColor = p.surface,
            title = { Text("Custom Rules / SKILL.md", color = p.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = skillsDraft,
                    onValueChange = { skillsDraft = it },
                    minLines = 6,
                    maxLines = 12,
                    placeholder = { Text("Paste Markdown rules, coding style, or domain context…") },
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
                    onClick = { settings.updateCustomSkillsMarkdown(skillsDraft); showSkillsDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = p.accent)
                ) { Text("Save", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showSkillsDialog = false }) { Text("Cancel", color = p.textSecondary) }
            }
        )
    }
}

@Composable
fun AutomationsScreen(
    settingsSnapshot: SettingsSnapshot,
    settings: AppSettings,
    onBack: () -> Unit,
    onRunPrompt: (id: String, prompt: String) -> Unit
) {
    val p = LocalGlassPalette.current
    var showNew by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var schedule by remember { mutableStateOf("Manual / On-demand") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        HubHeader("Automations", "Reusable prompts & run history", onBack, trailing = {
            GlassPill(selected = true, onClick = { showNew = true }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                Text("+ New", color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        })

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassCard(cornerRadius = 16.dp, highlighted = true) {
                    Text("Run Instant Agent Workflows", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Launch saved agent tasks in one tap. Background WorkManager cron triggers arrive in Phase 3.",
                        color = p.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            items(settingsSnapshot.automations, key = { it.id }) { item ->
                GlassCard(cornerRadius = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = item.scheduleLabel + if (item.lastRunMs > 0L) " · Ran ${formatRelativeAge(item.lastRunMs)}" else "",
                                color = p.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                        VectorIcon(IconKind.TRASH, p.danger.copy(0.8f), 15.dp, Modifier.clickable { settings.deleteAutomation(item.id) })
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(item.prompt, color = p.textSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                    Spacer(Modifier.height(8.dp))
                    GlassPill(
                        selected = true,
                        onClick = { onRunPrompt(item.id, item.prompt) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Run Now →", color = p.accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showNew) {
        AlertDialog(
            onDismissRequest = { showNew = false },
            containerColor = p.surface,
            title = { Text("New Automation", color = p.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.glassBorderStrong, focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = schedule, onValueChange = { schedule = it }, label = { Text("Label / Schedule") }, singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.glassBorderStrong, focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = prompt, onValueChange = { prompt = it }, label = { Text("Agent Prompt") }, minLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.glassBorderStrong, focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank() && prompt.isNotBlank()) {
                            settings.saveAutomation(AutomationItem(title = title.trim(), prompt = prompt.trim(), scheduleLabel = schedule.trim().ifBlank { "Manual" }))
                            title = ""; prompt = ""; showNew = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.accent)
                ) { Text("Save", color = Color.White) }
            },
            dismissButton = { TextButton(onClick = { showNew = false }) { Text("Cancel", color = p.textSecondary) } }
        )
    }
}

@Composable
private fun HubHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    val p = LocalGlassPalette.current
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
            ) {
                VectorIcon(IconKind.BACK, p.textPrimary, size = 18.dp)
            }
            Column {
                Text(title, color = p.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = p.textSecondary, fontSize = 11.sp)
            }
        }
        trailing?.invoke()
    }
}
