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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.antigravity.agent.ApprovalDecision
import com.alam.antigravity.agent.ArtifactRecord
import com.alam.antigravity.agent.FileChangeRecord
import com.alam.antigravity.agent.PendingApproval
import com.alam.antigravity.agent.ToolTrace
import com.alam.antigravity.ui.theme.GlassCard
import com.alam.antigravity.ui.theme.GlassPill
import com.alam.antigravity.ui.theme.LocalGlassPalette

/** Exact Antigravity Diff Summary Bar: "N files changed  +X  -Y  >  [Review]" */
@Composable
fun DiffSummaryCard(
    changes: List<FileChangeRecord>,
    onReview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalGlassPalette.current
    val uniqueFiles = changes.map { it.path }.distinct().size
    val totalAdded = changes.sumOf { it.addedLines }
    val totalRemoved = changes.sumOf { it.removedLines }

    GlassCard(
        modifier = modifier,
        cornerRadius = 14.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
        onClick = onReview
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VectorIcon(IconKind.FILE_DIFF, p.textSecondary, size = 15.dp)
                Text(
                    text = "$uniqueFiles file${if (uniqueFiles == 1) "" else "s"} changed",
                    color = p.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Text("+$totalAdded", color = p.success, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("-$totalRemoved", color = p.danger, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            GlassPill(onClick = onReview, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                Text("Review", color = p.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
fun ToolTraceStrip(traces: List<ToolTrace>) {
    val p = LocalGlassPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        traces.takeLast(6).forEach { t ->
            val dotColor = when (t.status) {
                "ok" -> p.success
                "denied" -> p.warning
                "error" -> p.danger
                else -> p.accent
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(p.glassBottom)
                    .border(1.dp, p.glassBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(modifier = Modifier.size(6.dp).clip(RoundedCornerShape(999.dp)).background(dotColor))
                    Text(t.toolName, color = p.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
                    if (t.summary.isNotBlank()) {
                        Text(t.summary, color = p.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Text(
                    text = if (t.status == "running") "…" else "${t.durationMs}ms",
                    color = dotColor,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
fun ApprovalDiffDialog(
    approval: PendingApproval,
    onDecision: (ApprovalDecision) -> Unit
) {
    val p = LocalGlassPalette.current
    AlertDialog(
        onDismissRequest = { onDecision(ApprovalDecision.DENY) },
        containerColor = p.surface,
        title = {
            Column {
                Text("Permission Required · ${approval.toolName}", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("${approval.targetPath} (+${approval.addedLines} -${approval.removedLines})", color = p.accent, fontSize = 11.5.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(approval.reason, color = p.textSecondary, fontSize = 12.sp)
                DiffCodeBlock(approval.diffPreview, modifier = Modifier.heightIn(max = 260.dp))
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { onDecision(ApprovalDecision.DENY) }) {
                    Text("Deny", color = p.danger)
                }
                TextButton(onClick = { onDecision(ApprovalDecision.ALWAYS) }) {
                    Text("Always", color = p.warning)
                }
                Button(
                    onClick = { onDecision(ApprovalDecision.ALLOW) },
                    colors = ButtonDefaults.buttonColors(containerColor = p.accent)
                ) {
                    Text("Allow", color = Color.White)
                }
            }
        }
    )
}

@Composable
fun DiffCodeBlock(diffText: String, modifier: Modifier = Modifier) {
    val p = LocalGlassPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(p.codeBg)
            .border(1.dp, p.glassBorder, RoundedCornerShape(10.dp))
            .verticalScroll(rememberScrollState())
            .horizontalScroll(rememberScrollState())
            .padding(10.dp)
    ) {
        diffText.lines().forEach { line ->
            val color = when {
                line.startsWith("+") && !line.startsWith("+++") -> p.success
                line.startsWith("-") && !line.startsWith("---") -> p.danger
                line.startsWith("@@") -> p.accent
                else -> p.textSecondary
            }
            Text(
                text = line.ifEmpty { " " },
                color = color,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
fun DiffReviewDialog(
    changes: List<FileChangeRecord>,
    onDismiss: () -> Unit
) {
    val p = LocalGlassPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = { Text("Changes Review (${changes.size})", color = p.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(changes, key = { it.id }) { c ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${c.action.uppercase()} · ${c.path}", color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text("+${c.addedLines} -${c.removedLines}", color = p.accent, fontSize = 11.sp)
                        }
                        DiffCodeBlock(c.diffText, modifier = Modifier.heightIn(max = 180.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = p.accent) }
        }
    )
}

@Composable
fun WorkspaceSidePanelDialog(
    files: List<String>,
    artifacts: List<ArtifactRecord>,
    changes: List<FileChangeRecord>,
    onReadFile: (String) -> String,
    onDeleteFile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalGlassPalette.current
    var tab by remember { mutableStateOf(0) } // 0=Files, 1=Artifacts, 2=Diffs
    var previewTitle by remember { mutableStateOf("") }
    var previewBody by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = { Text("Workspace Panel", color = p.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Files (${files.size})", "Artifacts (${artifacts.size})", "Diffs (${changes.size})").forEachIndexed { i, label ->
                        GlassPill(selected = tab == i, onClick = { tab = i; previewBody = "" }, contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp)) {
                            Text(label, color = p.textPrimary, fontSize = 10.5.sp)
                        }
                    }
                }
                if (previewBody.isNotBlank()) {
                    Text(previewTitle, color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Box(modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                        MarkdownView(previewBody, fontSizeSp = 12f)
                    }
                    TextButton(onClick = { previewBody = "" }) { Text("← Back to list", color = p.textSecondary) }
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        when (tab) {
                            0 -> {
                                if (files.isEmpty()) item { Text("Workspace is empty. Ask the agent to create a file or attach one with +.", color = p.textSecondary, fontSize = 12.sp) }
                                items(files) { rel ->
                                    GlassCard(
                                        cornerRadius = 10.dp,
                                        contentPadding = PaddingValues(10.dp),
                                        onClick = {
                                            previewTitle = rel
                                            previewBody = "```\n${onReadFile(rel).take(4000)}\n```"
                                        }
                                    ) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text(rel, color = p.textPrimary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                            VectorIcon(IconKind.TRASH, p.danger.copy(0.8f), 14.dp, Modifier.clickable { onDeleteFile(rel) })
                                        }
                                    }
                                }
                            }
                            1 -> {
                                if (artifacts.isEmpty()) item { Text("No artifacts yet.", color = p.textSecondary, fontSize = 12.sp) }
                                items(artifacts, key = { it.id }) { art ->
                                    GlassCard(
                                        cornerRadius = 10.dp,
                                        contentPadding = PaddingValues(10.dp),
                                        onClick = { previewTitle = art.title; previewBody = art.content }
                                    ) {
                                        Text(art.title, color = p.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                        Text(art.kind.uppercase(), color = p.accent, fontSize = 10.sp)
                                    }
                                }
                            }
                            else -> {
                                if (changes.isEmpty()) item { Text("No file edits recorded in this session.", color = p.textSecondary, fontSize = 12.sp) }
                                items(changes, key = { it.id }) { c ->
                                    GlassCard(
                                        cornerRadius = 10.dp,
                                        contentPadding = PaddingValues(10.dp),
                                        onClick = { previewTitle = c.path; previewBody = "```diff\n${c.diffText}\n```" }
                                    ) {
                                        Text("${c.action.uppercase()} · ${c.path}", color = p.textPrimary, fontSize = 12.sp)
                                        Text("+${c.addedLines} -${c.removedLines}", color = p.success, fontSize = 10.5.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = p.accent) }
        }
    )
}
