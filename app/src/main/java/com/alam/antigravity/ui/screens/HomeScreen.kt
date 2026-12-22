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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.antigravity.data.prefs.SettingsSnapshot
import com.alam.antigravity.llm.ConversationRecord
import com.alam.antigravity.llm.ProjectRecord
import com.alam.antigravity.ui.MainUiState
import com.alam.antigravity.ui.components.AntigravityLogo
import com.alam.antigravity.ui.components.ComposerBar
import com.alam.antigravity.ui.components.IconKind
import com.alam.antigravity.ui.components.VectorIcon
import com.alam.antigravity.ui.theme.GlassCard
import com.alam.antigravity.ui.theme.LocalGlassPalette
import com.alam.antigravity.voice.VoiceState

@Composable
fun HomeScreen(
    ui: MainUiState,
    settings: SettingsSnapshot,
    voice: VoiceState,
    activeModelLabel: String,
    onOpenSettings: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenAutomations: () -> Unit,
    onOpenPlugins: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenConversation: (ConversationRecord) -> Unit,
    onNewConversation: (projectId: String?) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onTogglePin: (ConversationRecord) -> Unit,
    onCreateProject: (name: String, desc: String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onComposerChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onCyclePermission: () -> Unit,
    onAttachFile: () -> Unit,
    onDictateClick: () -> Unit,
    onLiveVoiceClick: () -> Unit,
    onSlashAction: (String) -> Unit
) {
    val p = LocalGlassPalette.current
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var projectsExpanded by remember { mutableStateOf(true) }
    var convsExpanded by remember { mutableStateOf(true) }
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var newProjectName by remember { mutableStateOf("") }
    var newProjectDesc by remember { mutableStateOf("") }

    val filteredConversations = remember(ui.conversations, searchQuery) {
        if (searchQuery.isBlank()) ui.conversations
        else ui.conversations.filter { it.title.contains(searchQuery.trim(), ignoreCase = true) }
    }
    val readyCount = ui.providers.count { it.enabled && it.selectedModel.isNotBlank() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Exact Antigravity Slim Top Bar: "A" logo + Search + Settings
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AntigravityLogo(size = 26.dp, primaryColor = p.textPrimary, accentColor = p.accent)
                Column {
                    Text("Antigravity", color = p.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = if (readyCount > 0) "${settings.agentMode} · $readyCount provider${if (readyCount > 1) "s" else ""}" else "Add BYOK key to start",
                        color = if (readyCount > 0) p.textSecondary else p.warning,
                        fontSize = 11.sp
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (showSearch) p.accentSoft else p.glassTop)
                        .border(1.dp, if (showSearch) p.accent else p.glassBorder, CircleShape)
                        .clickable {
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        },
                    contentAlignment = Alignment.Center
                ) { VectorIcon(IconKind.SEARCH, p.textPrimary, size = 17.dp) }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(p.glassTop)
                        .border(1.dp, p.glassBorder, CircleShape)
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center
                ) { VectorIcon(IconKind.SETTINGS, p.textPrimary, size = 17.dp) }
            }
        }

        if (showSearch) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.surface)
                    .border(1.dp, p.glassBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VectorIcon(IconKind.SEARCH, p.textSecondary, size = 15.dp)
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) Text("Search conversations…", color = p.textSecondary, fontSize = 13.5.sp)
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = p.textPrimary, fontSize = 13.5.sp),
                        cursorBrush = SolidColor(p.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    VectorIcon(IconKind.CLOSE, p.textSecondary, 15.dp, Modifier.clickable { searchQuery = "" })
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Exact Quick Links: Automations + Plugins (from screenshot!)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    QuickNavRow(IconKind.CLOCK, "Automations", "${settings.automations.size} saved", onOpenAutomations)
                    val mcpActive = ui.mcpServers.count { it.enabled }
                    QuickNavRow(IconKind.GRID, "Plugins & MCP", "${settings.installedPlugins.size} tools · $mcpActive MCP", onOpenPlugins)
                    QuickNavRow(IconKind.TERMINAL, "Terminal", if (settings.shellEnabled) settings.shellBackend.replace("_", " ") else "Sandbox sh", onOpenTerminal)
                    QuickNavRow(IconKind.KEY, "Models & Usage", if (readyCount == 0) "Setup BYOK" else "$readyCount ready", onOpenModels, highlight = readyCount == 0)
                }
            }

            // Projects Section
            item {
                Spacer(Modifier.height(4.dp))
                SectionHeader("Projects", ui.projects.size, projectsExpanded, { projectsExpanded = !projectsExpanded }, { showNewProjectDialog = true })
            }
            if (projectsExpanded) {
                if (ui.projects.isEmpty()) {
                    item {
                        GlassCard(cornerRadius = 14.dp, contentPadding = PaddingValues(12.dp), onClick = { showNewProjectDialog = true }) {
                            Text("Create a project folder for isolated workspace files & chats.", color = p.textSecondary, fontSize = 12.sp)
                        }
                    }
                } else {
                    items(ui.projects, key = { "proj_${it.id}" }) { project ->
                        ProjectRow(
                            project = project,
                            chatCount = ui.conversations.count { it.projectId == project.id },
                            onNewChatInProject = { onNewConversation(project.id) },
                            onDelete = { onDeleteProject(project.id) }
                        )
                    }
                }
            }

            // Conversations Section
            item {
                Spacer(Modifier.height(4.dp))
                SectionHeader("Conversations", filteredConversations.size, convsExpanded, { convsExpanded = !convsExpanded }, { onNewConversation(null) })
            }
            if (convsExpanded) {
                if (filteredConversations.isEmpty()) {
                    item {
                        GlassCard(cornerRadius = 14.dp, contentPadding = PaddingValues(14.dp)) {
                            Text("No conversations yet. Type below, use / for actions, or tap the white waveform icon for Live Voice Chat.", color = p.textSecondary, fontSize = 12.5.sp, lineHeight = 18.sp)
                        }
                    }
                } else {
                    items(filteredConversations, key = { "conv_${it.id}" }) { conv ->
                        ConversationRow(
                            conv = conv,
                            onOpen = { onOpenConversation(conv) },
                            onTogglePin = { onTogglePin(conv) },
                            onDelete = { onDeleteConversation(conv.id) }
                        )
                    }
                }
            }
        }

        // Exact Pinned Floating Composer Bar
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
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
                onSend = onSend,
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

    if (showNewProjectDialog) {
        AlertDialog(
            onDismissRequest = { showNewProjectDialog = false },
            containerColor = p.surface,
            title = { Text("New Project", color = p.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newProjectName, onValueChange = { newProjectName = it }, label = { Text("Project name") }, singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.glassBorderStrong, focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary, cursorColor = p.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newProjectDesc, onValueChange = { newProjectDesc = it }, label = { Text("Description (optional)") }, singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.glassBorderStrong, focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary, cursorColor = p.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newProjectName.isNotBlank()) {
                            onCreateProject(newProjectName, newProjectDesc)
                            newProjectName = ""; newProjectDesc = ""; showNewProjectDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.accent)
                ) { Text("Create", color = Color.White) }
            },
            dismissButton = { TextButton(onClick = { showNewProjectDialog = false }) { Text("Cancel", color = p.textSecondary) } }
        )
    }
}

@Composable
private fun QuickNavRow(
    icon: IconKind,
    title: String,
    badge: String,
    onClick: () -> Unit,
    highlight: Boolean = false
) {
    val p = LocalGlassPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlight) p.accentSoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            VectorIcon(icon, if (highlight) p.accent else p.textSecondary, size = 18.dp)
            Text(title, color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        Text(badge, color = if (highlight) p.accent else p.textSecondary, fontSize = 11.5.sp)
    }
}

@Composable
private fun SectionHeader(title: String, count: Int, expanded: Boolean, onToggle: () -> Unit, onAdd: () -> Unit) {
    val p = LocalGlassPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onToggle).padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, color = p.textSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            Text("$count", color = p.textSecondary.copy(alpha = 0.7f), fontSize = 11.5.sp)
            VectorIcon(if (expanded) IconKind.CHEVRON_DOWN else IconKind.CHEVRON_RIGHT, p.textSecondary, size = 14.dp)
        }
        Box(
            modifier = Modifier.size(28.dp).clip(CircleShape).background(p.glassTop).clickable(onClick = onAdd),
            contentAlignment = Alignment.Center
        ) { VectorIcon(IconKind.PLUS, p.textSecondary, size = 14.dp) }
    }
}

@Composable
private fun ProjectRow(project: ProjectRecord, chatCount: Int, onNewChatInProject: () -> Unit, onDelete: () -> Unit) {
    val p = LocalGlassPalette.current
    GlassCard(cornerRadius = 14.dp, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp), onClick = onNewChatInProject) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                VectorIcon(IconKind.FOLDER, p.accent, size = 18.dp)
                Column {
                    Text(project.name, color = p.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(project.description.ifBlank { "$chatCount chat${if (chatCount == 1) "" else "s"}" }, color = p.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.size(28.dp).clip(CircleShape).clickable(onClick = onNewChatInProject), contentAlignment = Alignment.Center) {
                    VectorIcon(IconKind.PLUS, p.textSecondary, size = 14.dp)
                }
                Box(modifier = Modifier.size(28.dp).clip(CircleShape).clickable(onClick = onDelete), contentAlignment = Alignment.Center) {
                    VectorIcon(IconKind.TRASH, p.textSecondary.copy(alpha = 0.7f), size = 14.dp)
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(conv: ConversationRecord, onOpen: () -> Unit, onTogglePin: () -> Unit, onDelete: () -> Unit) {
    val p = LocalGlassPalette.current
    GlassCard(cornerRadius = 14.dp, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp), highlighted = conv.pinned, onClick = onOpen) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                VectorIcon(IconKind.CHAT, if (conv.pinned) p.accent else p.textSecondary, size = 16.dp)
                Text(conv.title, color = p.textPrimary, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(formatRelativeAge(conv.updatedAt), color = p.textSecondary, fontSize = 11.sp)
                Box(modifier = Modifier.size(26.dp).clip(CircleShape).clickable(onClick = onDelete), contentAlignment = Alignment.Center) {
                    VectorIcon(IconKind.TRASH, p.textSecondary.copy(alpha = 0.65f), size = 13.dp)
                }
            }
        }
    }
}

fun formatRelativeAge(tsMs: Long): String {
    val diffSec = ((System.currentTimeMillis() - tsMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "now"
        diffSec < 3600L -> "${diffSec / 60L}m"
        diffSec < 86_400L -> "${diffSec / 3600L}h"
        else -> "${diffSec / 86_400L}d"
    }
}
