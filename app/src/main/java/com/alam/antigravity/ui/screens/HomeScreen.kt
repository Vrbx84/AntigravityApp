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
import com.alam.antigravity.ui.theme.GlassPill
import com.alam.antigravity.ui.theme.LocalGlassPalette

@Composable
fun HomeScreen(
    ui: MainUiState,
    settings: SettingsSnapshot,
    activeModelLabel: String,
    onSearchAction: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenModels: () -> Unit,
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
    onCyclePermission: () -> Unit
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
        // Slim Top Bar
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
                    Text(
                        text = "Antigravity",
                        color = p.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (readyCount > 0) "$readyCount BYOK provider${if (readyCount > 1) "s" else ""} ready" else "BYOK setup needed",
                        color = if (readyCount > 0) p.success else p.textSecondary,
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
                            onSearchAction()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    VectorIcon(IconKind.SEARCH, p.textPrimary, size = 17.dp)
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(p.glassTop)
                        .border(1.dp, p.glassBorder, CircleShape)
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center
                ) {
                    VectorIcon(IconKind.SETTINGS, p.textPrimary, size = 17.dp)
                }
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
                    if (searchQuery.isEmpty()) {
                        Text("Search conversations…", color = p.textSecondary, fontSize = 13.5.sp)
                    }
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
                    VectorIcon(
                        IconKind.CLOSE,
                        p.textSecondary,
                        size = 15.dp,
                        modifier = Modifier.clickable { searchQuery = "" }
                    )
                }
            }
        }

        // Scrollable Body
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Quick Hub Shortcuts (aligned with blueprint §10)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassCard(
                        modifier = Modifier.weight(1f),
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(12.dp),
                        highlighted = readyCount == 0,
                        onClick = onOpenModels
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VectorIcon(IconKind.KEY, p.accent, size = 18.dp)
                            Column {
                                Text("Models & Keys", color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    text = if (readyCount == 0) "Tap to add BYOK" else "${ui.providers.size} configured",
                                    color = p.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                    GlassCard(
                        modifier = Modifier.weight(1f),
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(12.dp),
                        onClick = { onNewConversation(null) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VectorIcon(IconKind.PLUS, p.accent, size = 18.dp)
                            Column {
                                Text("New Chat", color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(ui.activeSlot.title, color = p.textSecondary, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Projects Section
            item {
                SectionHeader(
                    title = "Projects",
                    count = ui.projects.size,
                    expanded = projectsExpanded,
                    onToggle = { projectsExpanded = !projectsExpanded },
                    onAdd = { showNewProjectDialog = true }
                )
            }
            if (projectsExpanded) {
                if (ui.projects.isEmpty()) {
                    item {
                        GlassCard(
                            cornerRadius = 14.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            onClick = { showNewProjectDialog = true }
                        ) {
                            Text(
                                text = "Organize chats into project folders — tap + to create one.",
                                color = p.textSecondary,
                                fontSize = 12.5.sp
                            )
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
                Spacer(Modifier.height(2.dp))
                SectionHeader(
                    title = "Conversations",
                    count = filteredConversations.size,
                    expanded = convsExpanded,
                    onToggle = { convsExpanded = !convsExpanded },
                    onAdd = { onNewConversation(null) }
                )
            }
            if (convsExpanded) {
                if (filteredConversations.isEmpty()) {
                    item {
                        GlassCard(
                            cornerRadius = 14.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (searchQuery.isNotBlank()) "No matching conversations." else "Welcome to Antigravity (BYOK)",
                                    color = p.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = if (readyCount == 0) {
                                        "Step 1: Open Models & Keys and add OpenRouter, NVIDIA NIM, Gemini, Claude, Groq, DeepSeek, or Ollama.\nStep 2: Type any message below to start streaming."
                                    } else {
                                        "Ask anything in the floating composer below."
                                    },
                                    color = p.textSecondary,
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp
                                )
                            }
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

            // Phase Roadmap Mini Banner (compact & honest)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    GlassPill(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)) {
                        Text(
                            text = "Phase 1 · BYOK Chat & Vault · Next: Agent Tools & MCP",
                            color = p.textSecondary,
                            fontSize = 10.5.sp
                        )
                    }
                }
            }
        }

        // Pinned Floating Composer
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
                onSend = onSend,
                onStop = onStop,
                onOpenModelPicker = onOpenModelPicker,
                onCyclePermission = onCyclePermission,
                onNewChatClick = { onNewConversation(null) }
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
                        value = newProjectName,
                        onValueChange = { newProjectName = it },
                        label = { Text("Project name") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = p.accent,
                            unfocusedBorderColor = p.glassBorderStrong,
                            focusedTextColor = p.textPrimary,
                            unfocusedTextColor = p.textPrimary,
                            focusedLabelColor = p.accent,
                            unfocusedLabelColor = p.textSecondary,
                            cursorColor = p.accent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newProjectDesc,
                        onValueChange = { newProjectDesc = it },
                        label = { Text("Description (optional)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = p.accent,
                            unfocusedBorderColor = p.glassBorderStrong,
                            focusedTextColor = p.textPrimary,
                            unfocusedTextColor = p.textPrimary,
                            focusedLabelColor = p.accent,
                            unfocusedLabelColor = p.textSecondary,
                            cursorColor = p.accent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newProjectName.isNotBlank()) {
                            onCreateProject(newProjectName, newProjectDesc)
                            newProjectName = ""
                            newProjectDesc = ""
                            showNewProjectDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.accent)
                ) {
                    Text("Create", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewProjectDialog = false }) {
                    Text("Cancel", color = p.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    onAdd: () -> Unit
) {
    val p = LocalGlassPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onToggle)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, color = p.textSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            Text("$count", color = p.textSecondary.copy(alpha = 0.7f), fontSize = 11.5.sp)
            VectorIcon(
                if (expanded) IconKind.CHEVRON_DOWN else IconKind.CHEVRON_RIGHT,
                p.textSecondary,
                size = 14.dp
            )
        }
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(p.glassTop)
                .clickable(onClick = onAdd),
            contentAlignment = Alignment.Center
        ) {
            VectorIcon(IconKind.PLUS, p.textSecondary, size = 14.dp)
        }
    }
}

@Composable
private fun ProjectRow(
    project: ProjectRecord,
    chatCount: Int,
    onNewChatInProject: () -> Unit,
    onDelete: () -> Unit
) {
    val p = LocalGlassPalette.current
    GlassCard(
        cornerRadius = 14.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        onClick = onNewChatInProject
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                VectorIcon(IconKind.FOLDER, p.accent, size = 18.dp)
                Column {
                    Text(
                        text = project.name,
                        color = p.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (project.description.isNotBlank()) project.description else "$chatCount chat${if (chatCount == 1) "" else "s"}",
                        color = p.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onNewChatInProject),
                    contentAlignment = Alignment.Center
                ) {
                    VectorIcon(IconKind.PLUS, p.textSecondary, size = 14.dp)
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDelete),
                    contentAlignment = Alignment.Center
                ) {
                    VectorIcon(IconKind.TRASH, p.textSecondary.copy(alpha = 0.7f), size = 14.dp)
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(
    conv: ConversationRecord,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    val p = LocalGlassPalette.current
    GlassCard(
        cornerRadius = 14.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        highlighted = conv.pinned,
        onClick = onOpen
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                VectorIcon(IconKind.CHAT, if (conv.pinned) p.accent else p.textSecondary, size = 16.dp)
                Text(
                    text = conv.title,
                    color = p.textPrimary,
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = formatRelativeAge(conv.updatedAt),
                    color = p.textSecondary,
                    fontSize = 11.sp
                )
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDelete),
                    contentAlignment = Alignment.Center
                ) {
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
