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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.antigravity.automation.AutomationRunRecord
import com.alam.antigravity.automation.AutomationScheduler
import com.alam.antigravity.data.prefs.AppSettings
import com.alam.antigravity.data.prefs.AutomationItem
import com.alam.antigravity.data.prefs.SettingsSnapshot
import com.alam.antigravity.mcp.McpPresets
import com.alam.antigravity.mcp.McpServerConfig
import com.alam.antigravity.mcp.McpSyncResult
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
    PluginCatalogItem("artifacts", "Artifacts & Plan Docs", "Dev Tools", "Lets the agent create structured Markdown plans, specs & code artifacts in the side panel."),
    PluginCatalogItem("shell_bridge", "Shell Bridge (Sandbox / Termux / rish)", "Built for Android", "Allows run_shell tool & Terminal access. Always asks confirmation in REVIEW & AUTO modes.")
)

@Composable
fun PluginsScreen(
    settingsSnapshot: SettingsSnapshot,
    settings: AppSettings,
    mcpServers: List<McpServerConfig>,
    hasMcpTokenFor: (String) -> Boolean,
    maskedMcpTokenFor: (String) -> String,
    onSaveMcpServer: (McpServerConfig, String?) -> Unit,
    onDeleteMcpServer: (String) -> Unit,
    onToggleMcpEnabled: (McpServerConfig) -> Unit,
    onSyncMcpServer: suspend (McpServerConfig) -> McpSyncResult,
    onBack: () -> Unit
) {
    val p = LocalGlassPalette.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) } // 0=Marketplace, 1=Installed, 2=MCP Servers
    var skillsDraft by remember { mutableStateOf(settingsSnapshot.customSkillsMarkdown) }
    var showSkillsDialog by remember { mutableStateOf(false) }
    var showAddMcpDialog by remember { mutableStateOf(false) }
    var syncStatusMap by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var syncingId by remember { mutableStateOf<String?>(null) }

    val list = if (tab == 0) BUILTIN_PLUGINS else BUILTIN_PLUGINS.filter { it.id in settingsSnapshot.installedPlugins }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        HubHeader("Plugins & MCP", "Tools, rules & Streamable HTTP MCP", onBack, trailing = {
            if (tab == 2) {
                GlassPill(selected = true, onClick = { showAddMcpDialog = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                    Text("+ Server", color = p.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                }
            }
        })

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
            listOf(
                "Market",
                "Active (${settingsSnapshot.installedPlugins.size})",
                "MCP (${mcpServers.size})"
            ).forEachIndexed { idx, label ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (tab == idx) p.accent else Color.Transparent)
                        .clickable { tab = idx }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (tab == idx) Color.White else p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (tab == 2) {
                item {
                    GlassCard(cornerRadius = 16.dp, highlighted = true, onClick = { showAddMcpDialog = true }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("MCP Streamable HTTP (LIVE)", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text("Connect remote HTTPS or localhost Termux MCP servers. Tokens stay encrypted in Android Keystore.", color = p.textSecondary, fontSize = 11.5.sp)
                            }
                            Text("+ Add", color = p.accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (mcpServers.isEmpty()) {
                    item {
                        GlassCard(cornerRadius = 14.dp) {
                            Text("No MCP servers added yet. Tap '+ Add' to connect OpenRouter MCP, localhost Termux MCP, or any custom endpoint.", color = p.textSecondary, fontSize = 12.sp)
                        }
                    }
                }
                items(mcpServers, key = { it.id }) { srv ->
                    val statusLine = syncStatusMap[srv.id] ?: srv.lastError
                    val isSyncing = syncingId == srv.id
                    GlassCard(cornerRadius = 16.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(srv.name, color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(srv.endpointUrl, color = p.accent, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                            }
                            Switch(
                                checked = srv.enabled,
                                onCheckedChange = { onToggleMcpEnabled(srv) },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = p.accent)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        val authInfo = if (!srv.requiresAuth) "No auth required" else if (hasMcpTokenFor(srv.id)) "Token: ${maskedMcpTokenFor(srv.id)}" else "Missing token"
                        Text("$authInfo · ${srv.discoveredTools.size} tools", color = p.textSecondary, fontSize = 11.sp)
                        if (statusLine.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(statusLine, color = if (statusLine.startsWith("Connected")) p.success else p.warning, fontSize = 11.sp)
                        }
                        if (srv.discoveredTools.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                srv.discoveredTools.take(8).forEach { t ->
                                    GlassPill(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp)) {
                                        Text(t.name, color = p.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            GlassPill(
                                selected = true,
                                onClick = {
                                    if (!isSyncing) {
                                        syncingId = srv.id
                                        scope.launch {
                                            val res = onSyncMcpServer(srv)
                                            syncStatusMap = syncStatusMap + (srv.id to res.message)
                                            syncingId = null
                                        }
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(if (isSyncing) "Syncing…" else "Test & Discover", color = p.accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                            VectorIcon(IconKind.TRASH, p.danger.copy(0.8f), 15.dp, Modifier.clickable { onDeleteMcpServer(srv.id) })
                        }
                    }
                }
            } else {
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
            }
        }
    }

    if (showAddMcpDialog) {
        AddMcpServerDialog(
            onDismiss = { showAddMcpDialog = false },
            onSave = { srv, token ->
                onSaveMcpServer(srv, token)
                showAddMcpDialog = false
                tab = 2
            }
        )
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
private fun AddMcpServerDialog(
    onDismiss: () -> Unit,
    onSave: (McpServerConfig, String?) -> Unit
) {
    val p = LocalGlassPalette.current
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://") }
    var requiresAuth by remember { mutableStateOf(true) }
    var token by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = { Text("Add MCP Server", color = p.textPrimary, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    McpPresets.all.forEach { preset ->
                        GlassPill(onClick = {
                            name = preset.name
                            url = preset.endpointUrl
                            requiresAuth = preset.requiresAuth
                        }, contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp)) {
                            Text(preset.name, color = p.accent, fontSize = 11.sp)
                        }
                    }
                }
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Server name") }, singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.glassBorderStrong, focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url, onValueChange = { url = it }, label = { Text("Streamable HTTP URL") }, singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.glassBorderStrong, focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Requires Bearer Token", color = p.textPrimary, fontSize = 12.5.sp)
                    Switch(checked = requiresAuth, onCheckedChange = { requiresAuth = it }, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = p.accent))
                }
                if (requiresAuth) {
                    OutlinedTextField(
                        value = token, onValueChange = { token = it }, label = { Text("Bearer token (encrypted in Keystore)") }, singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.glassBorderStrong, focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && url.isNotBlank()) {
                        onSave(
                            McpServerConfig(
                                name = name.trim(),
                                endpointUrl = url.trim(),
                                requiresAuth = requiresAuth
                            ),
                            if (requiresAuth) token else null
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = p.accent)
            ) { Text("Save", color = Color.White) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = p.textSecondary) } }
    )
}

@Composable
fun AutomationsScreen(
    settingsSnapshot: SettingsSnapshot,
    runHistory: List<AutomationRunRecord>,
    onBack: () -> Unit,
    onRunPrompt: (id: String, prompt: String) -> Unit,
    onSaveAutomation: (AutomationItem) -> Unit,
    onToggleAutomation: (AutomationItem) -> Unit,
    onDeleteAutomation: (String) -> Unit,
    onOpenConversation: (String) -> Unit
) {
    val p = LocalGlassPalette.current
    var showNew by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var intervalMin by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        HubHeader("Automations", "JobScheduler cron & run history", onBack, trailing = {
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
                    Text("Scheduled Background Workflows", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Powered by native Android JobScheduler (survives reboots). Background runs are read-only — mutating file, shell & MCP writes are auto-denied.",
                        color = p.textSecondary,
                        fontSize = 11.5.sp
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
                            val schedInfo = if (item.intervalMinutes >= 15 && item.enabled) "Active · ${item.scheduleLabel}" else item.scheduleLabel
                            Text(
                                text = schedInfo + if (item.lastRunMs > 0L) " · Ran ${formatRelativeAge(item.lastRunMs)}" else "",
                                color = if (item.intervalMinutes >= 15 && item.enabled) p.success else p.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Switch(
                            checked = item.enabled,
                            onCheckedChange = { onToggleAutomation(item) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = p.accent)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(item.prompt, color = p.textSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlassPill(
                            selected = true,
                            onClick = { onRunPrompt(item.id, item.prompt) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Run Now →", color = p.accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                        VectorIcon(IconKind.TRASH, p.danger.copy(0.8f), 15.dp, Modifier.clickable { onDeleteAutomation(item.id) })
                    }
                }
            }

            if (runHistory.isNotEmpty()) {
                item {
                    Text(
                        text = "RECENT RUN HISTORY",
                        color = p.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                    )
                }
                items(runHistory.take(15), key = { it.id }) { run ->
                    GlassCard(
                        cornerRadius = 14.dp,
                        contentPadding = PaddingValues(12.dp),
                        onClick = if (run.conversationId.isNotBlank()) ({ onOpenConversation(run.conversationId) }) else null
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(run.title, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Text(
                                text = "${run.status.uppercase()} · ${run.durationMs}ms · ${formatRelativeAge(run.createdAt)}",
                                color = if (run.status == "ok") p.success else p.danger,
                                fontSize = 10.sp
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(run.summary, color = p.textSecondary, fontSize = 11.5.sp, maxLines = 2)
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
                    Text("Schedule Interval", color = p.textSecondary, fontSize = 11.5.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AutomationScheduler.intervalOptions.forEach { (mins, lbl) ->
                            GlassPill(selected = intervalMin == mins, onClick = { intervalMin = mins }, contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp)) {
                                Text(lbl, color = p.textPrimary, fontSize = 11.sp)
                            }
                        }
                    }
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
                            val label = AutomationScheduler.intervalOptions.firstOrNull { it.first == intervalMin }?.second ?: "Manual"
                            onSaveAutomation(
                                AutomationItem(
                                    title = title.trim(),
                                    prompt = prompt.trim(),
                                    scheduleLabel = label,
                                    intervalMinutes = intervalMin,
                                    enabled = true
                                )
                            )
                            title = ""; prompt = ""; intervalMin = 0; showNew = false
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
