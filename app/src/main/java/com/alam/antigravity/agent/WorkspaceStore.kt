package com.alam.antigravity.agent

import android.content.Context
import java.io.File
import java.util.UUID

data class FileChangeRecord(
    val id: String = UUID.randomUUID().toString(),
    val path: String,
    val action: String, // "create" | "edit" | "delete"
    val addedLines: Int,
    val removedLines: Int,
    val diffText: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ArtifactRecord(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val kind: String, // "markdown" | "code" | "plan"
    val content: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ToolTrace(
    val id: String = UUID.randomUUID().toString(),
    val toolName: String,
    val summary: String,
    val status: String, // "running" | "ok" | "denied" | "error"
    val durationMs: Long = 0L,
    val preview: String = ""
)

data class PendingApproval(
    val id: String = UUID.randomUUID().toString(),
    val toolName: String,
    val targetPath: String,
    val reason: String,
    val diffPreview: String,
    val addedLines: Int = 0,
    val removedLines: Int = 0
)

/**
 * Sandboxed per-project workspace file store inside app-private storage.
 * Prevents path traversal (`..`), produces clean unified-style diffs (+ / -),
 * and tracks file edits for the Antigravity "N files changed +X -Y > Review" card.
 */
class WorkspaceStore(context: Context) {

    private val rootDir = File(context.filesDir, "workspaces").apply { mkdirs() }

    private fun workspaceDir(workspaceId: String): File {
        val safeId = workspaceId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "default" }
        return File(rootDir, safeId).apply { mkdirs() }
    }

    fun getWorkspaceDir(workspaceId: String): File = workspaceDir(workspaceId)

    private fun resolveSafe(workspaceId: String, relativePath: String): File {
        val base = workspaceDir(workspaceId).canonicalFile
        val cleaned = relativePath.trim().trimStart('/').replace('\\', '/')
        require(cleaned.isNotBlank()) { "Path cannot be empty" }
        val target = File(base, cleaned).canonicalFile
        require(target.path == base.path || target.path.startsWith(base.path + File.separator)) {
            "Path escapes workspace sandbox"
        }
        return target
    }

    fun listFiles(workspaceId: String): List<String> {
        val base = workspaceDir(workspaceId).canonicalFile
        return base.walkTopDown()
            .filter { it.isFile }
            .map { it.relativeTo(base).path.replace('\\', '/') }
            .sorted()
            .toList()
    }

    fun readFile(workspaceId: String, relativePath: String): String {
        val f = resolveSafe(workspaceId, relativePath)
        require(f.exists() && f.isFile) { "File not found: $relativePath" }
        return f.readText(Charsets.UTF_8)
    }

    fun previewWriteDiff(workspaceId: String, relativePath: String, newContent: String): Triple<String, Int, Int> {
        val f = resolveSafe(workspaceId, relativePath)
        val oldContent = if (f.exists() && f.isFile) f.readText(Charsets.UTF_8) else ""
        return computeSimpleDiff(relativePath, oldContent, newContent)
    }

    fun writeFile(workspaceId: String, relativePath: String, content: String): FileChangeRecord {
        val f = resolveSafe(workspaceId, relativePath)
        val existed = f.exists() && f.isFile
        val oldContent = if (existed) f.readText(Charsets.UTF_8) else ""
        f.parentFile?.mkdirs()
        f.writeText(content, Charsets.UTF_8)
        val (diff, added, removed) = computeSimpleDiff(relativePath, oldContent, content)
        return FileChangeRecord(
            path = relativePath.trim().trimStart('/'),
            action = if (existed) "edit" else "create",
            addedLines = added,
            removedLines = removed,
            diffText = diff
        )
    }

    fun editFile(workspaceId: String, relativePath: String, target: String, replacement: String): FileChangeRecord {
        val current = readFile(workspaceId, relativePath)
        require(current.contains(target)) { "Target snippet not found in $relativePath" }
        val updated = current.replaceFirst(target, replacement)
        return writeFile(workspaceId, relativePath, updated)
    }

    fun deleteFile(workspaceId: String, relativePath: String): FileChangeRecord {
        val f = resolveSafe(workspaceId, relativePath)
        require(f.exists() && f.isFile) { "File not found: $relativePath" }
        val oldContent = f.readText(Charsets.UTF_8)
        val (diff, _, removed) = computeSimpleDiff(relativePath, oldContent, "")
        f.delete()
        return FileChangeRecord(
            path = relativePath.trim().trimStart('/'),
            action = "delete",
            addedLines = 0,
            removedLines = removed,
            diffText = diff
        )
    }

    fun searchText(workspaceId: String, query: String): String {
        if (query.isBlank()) return "Empty query."
        val matches = mutableListOf<String>()
        listFiles(workspaceId).forEach { rel ->
            val content = runCatching { readFile(workspaceId, rel) }.getOrNull() ?: return@forEach
            content.lines().forEachIndexed { idx, line ->
                if (line.contains(query, ignoreCase = true) && matches.size < 40) {
                    matches += "$rel:${idx + 1}: ${line.trim().take(120)}"
                }
            }
        }
        return if (matches.isEmpty()) "No matches for '$query'." else matches.joinToString("\n")
    }

    fun importTextFile(workspaceId: String, fileName: String, content: String): FileChangeRecord {
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "attached.txt" }
        return writeFile(workspaceId, safeName, content)
    }

    companion object {
        fun computeSimpleDiff(path: String, oldText: String, newText: String): Triple<String, Int, Int> {
            val oldLines = if (oldText.isEmpty()) emptyList() else oldText.lines()
            val newLines = if (newText.isEmpty()) emptyList() else newText.lines()
            var prefix = 0
            while (prefix < oldLines.size && prefix < newLines.size && oldLines[prefix] == newLines[prefix]) {
                prefix++
            }
            var oldSuffix = oldLines.size - 1
            var newSuffix = newLines.size - 1
            while (oldSuffix >= prefix && newSuffix >= prefix && oldLines[oldSuffix] == newLines[newSuffix]) {
                oldSuffix--
                newSuffix--
            }

            val removedSlice = if (oldSuffix >= prefix) oldLines.subList(prefix, oldSuffix + 1) else emptyList()
            val addedSlice = if (newSuffix >= prefix) newLines.subList(prefix, newSuffix + 1) else emptyList()
            val ctxBefore = if (prefix > 0) oldLines.subList((prefix - 2).coerceAtLeast(0), prefix) else emptyList()
            val ctxAfterStart = (oldSuffix + 1).coerceAtMost(oldLines.size)
            val ctxAfter = if (ctxAfterStart < oldLines.size) oldLines.subList(ctxAfterStart, (ctxAfterStart + 2).coerceAtMost(oldLines.size)) else emptyList()

            val sb = StringBuilder()
            sb.appendLine("--- a/$path")
            sb.appendLine("+++ b/$path")
            sb.appendLine("@@ -${prefix + 1},${removedSlice.size} +${prefix + 1},${addedSlice.size} @@")
            ctxBefore.forEach { sb.appendLine(" $it") }
            removedSlice.take(80).forEach { sb.appendLine("-$it") }
            addedSlice.take(80).forEach { sb.appendLine("+$it") }
            if (removedSlice.size > 80 || addedSlice.size > 80) sb.appendLine("... (diff truncated for preview)")
            ctxAfter.forEach { sb.appendLine(" $it") }
            return Triple(sb.toString().trimEnd(), addedSlice.size, removedSlice.size)
        }
    }
}
