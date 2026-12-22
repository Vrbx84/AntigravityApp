package com.alam.antigravity.data.db

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.alam.antigravity.agent.ArtifactRecord
import com.alam.antigravity.agent.FileChangeRecord
import com.alam.antigravity.agent.ToolTrace
import com.alam.antigravity.automation.AutomationRunRecord
import com.alam.antigravity.llm.ConversationRecord
import com.alam.antigravity.llm.MessageRecord
import com.alam.antigravity.llm.ModelInfo
import com.alam.antigravity.llm.ProjectRecord
import com.alam.antigravity.llm.ProviderConfig
import com.alam.antigravity.llm.UsageLogRecord
import com.alam.antigravity.llm.WireProtocol
import com.alam.antigravity.mcp.McpServerConfig
import com.alam.antigravity.mcp.McpToolInfo
import com.alam.antigravity.ui.components.VoiceTranscriptRecord
import com.alam.antigravity.voice.VoiceTurn
import org.json.JSONArray
import org.json.JSONObject

/**
 * Zero-KSP SQLite storage for Projects, Conversations, Messages, Provider configs, and Usage logs.
 * API keys are NEVER stored here — only inside KeystoreVault (AES-256-GCM).
 */
class AppDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE projects (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE conversations (
                id TEXT PRIMARY KEY,
                project_id TEXT,
                title TEXT NOT NULL,
                provider_id TEXT,
                model_id TEXT,
                pinned INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                FOREIGN KEY(project_id) REFERENCES projects(id) ON DELETE SET NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE messages (
                id TEXT PRIMARY KEY,
                conversation_id TEXT NOT NULL,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                provider_name TEXT NOT NULL DEFAULT '',
                model_id TEXT NOT NULL DEFAULT '',
                tokens_in INTEGER NOT NULL DEFAULT 0,
                tokens_out INTEGER NOT NULL DEFAULT 0,
                latency_ms INTEGER NOT NULL DEFAULT 0,
                is_error INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                FOREIGN KEY(conversation_id) REFERENCES conversations(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE providers (
                id TEXT PRIMARY KEY,
                display_name TEXT NOT NULL,
                protocol TEXT NOT NULL,
                base_url TEXT NOT NULL,
                selected_model TEXT NOT NULL DEFAULT '',
                auth_header_name TEXT NOT NULL DEFAULT 'Authorization',
                auth_prefix TEXT NOT NULL DEFAULT 'Bearer ',
                extra_headers_json TEXT NOT NULL DEFAULT '{}',
                requires_key INTEGER NOT NULL DEFAULT 1,
                enabled INTEGER NOT NULL DEFAULT 1,
                priority INTEGER NOT NULL DEFAULT 100,
                avg_latency_ms INTEGER NOT NULL DEFAULT 0,
                total_calls INTEGER NOT NULL DEFAULT 0,
                total_prompt_tokens INTEGER NOT NULL DEFAULT 0,
                total_completion_tokens INTEGER NOT NULL DEFAULT 0,
                last_error TEXT NOT NULL DEFAULT '',
                cached_models_json TEXT NOT NULL DEFAULT '[]',
                last_models_fetch INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE usage_logs (
                id TEXT PRIMARY KEY,
                provider_id TEXT NOT NULL,
                provider_name TEXT NOT NULL,
                model_id TEXT NOT NULL,
                prompt_tokens INTEGER NOT NULL,
                completion_tokens INTEGER NOT NULL,
                latency_ms INTEGER NOT NULL,
                success INTEGER NOT NULL,
                error_summary TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_messages_conv ON messages(conversation_id, created_at)")
        db.execSQL("CREATE INDEX idx_conversations_updated ON conversations(pinned DESC, updated_at DESC)")
        db.execSQL("CREATE INDEX idx_usage_created ON usage_logs(created_at DESC)")
        createV2Tables(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createV2Tables(db)
        }
    }

    private fun createV2Tables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS file_changes (
                id TEXT PRIMARY KEY,
                conversation_id TEXT NOT NULL,
                path TEXT NOT NULL,
                action TEXT NOT NULL,
                added_lines INTEGER NOT NULL DEFAULT 0,
                removed_lines INTEGER NOT NULL DEFAULT 0,
                diff_text TEXT NOT NULL,
                timestamp_ms INTEGER NOT NULL,
                FOREIGN KEY(conversation_id) REFERENCES conversations(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS artifacts (
                id TEXT PRIMARY KEY,
                conversation_id TEXT NOT NULL,
                title TEXT NOT NULL,
                kind TEXT NOT NULL,
                content TEXT NOT NULL,
                timestamp_ms INTEGER NOT NULL,
                FOREIGN KEY(conversation_id) REFERENCES conversations(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS tool_traces (
                id TEXT PRIMARY KEY,
                conversation_id TEXT NOT NULL,
                tool_name TEXT NOT NULL,
                summary TEXT NOT NULL,
                status TEXT NOT NULL,
                duration_ms INTEGER NOT NULL DEFAULT 0,
                preview TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL,
                FOREIGN KEY(conversation_id) REFERENCES conversations(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS voice_transcripts (
                id TEXT PRIMARY KEY,
                conversation_id TEXT NOT NULL,
                duration_sec INTEGER NOT NULL DEFAULT 0,
                turns_json TEXT NOT NULL,
                summary_json TEXT NOT NULL,
                timestamp_ms INTEGER NOT NULL,
                FOREIGN KEY(conversation_id) REFERENCES conversations(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS mcp_servers (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                endpoint_url TEXT NOT NULL,
                auth_header_name TEXT NOT NULL DEFAULT 'Authorization',
                auth_prefix TEXT NOT NULL DEFAULT 'Bearer ',
                requires_auth INTEGER NOT NULL DEFAULT 0,
                enabled INTEGER NOT NULL DEFAULT 1,
                discovered_tools_json TEXT NOT NULL DEFAULT '[]',
                last_sync_ms INTEGER NOT NULL DEFAULT 0,
                last_error TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS automation_runs (
                id TEXT PRIMARY KEY,
                automation_id TEXT NOT NULL,
                title TEXT NOT NULL,
                status TEXT NOT NULL,
                summary TEXT NOT NULL,
                conversation_id TEXT NOT NULL DEFAULT '',
                duration_ms INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_changes_conv ON file_changes(conversation_id, timestamp_ms)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_artifacts_conv ON artifacts(conversation_id, timestamp_ms DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_traces_conv ON tool_traces(conversation_id, created_at)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_transcripts_conv ON voice_transcripts(conversation_id, timestamp_ms DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_auto_runs_created ON automation_runs(created_at DESC)")
    }

    // --- Projects ---

    fun getProjects(): List<ProjectRecord> = readableDatabase.rawQuery(
        "SELECT id, name, description, created_at, updated_at FROM projects ORDER BY updated_at DESC",
        null
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    ProjectRecord(
                        id = c.getString(0),
                        name = c.getString(1),
                        description = c.getString(2),
                        createdAt = c.getLong(3),
                        updatedAt = c.getLong(4)
                    )
                )
            }
        }
    }

    fun upsertProject(project: ProjectRecord) {
        val cv = ContentValues().apply {
            put("id", project.id)
            put("name", project.name)
            put("description", project.description)
            put("created_at", project.createdAt)
            put("updated_at", project.updatedAt)
        }
        writableDatabase.insertWithOnConflict("projects", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteProject(projectId: String) {
        writableDatabase.delete("projects", "id = ?", arrayOf(projectId))
    }

    // --- Conversations ---

    fun getConversations(): List<ConversationRecord> = readableDatabase.rawQuery(
        """
        SELECT id, project_id, title, provider_id, model_id, pinned, created_at, updated_at
        FROM conversations
        ORDER BY pinned DESC, updated_at DESC
        """.trimIndent(),
        null
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(c.toConversation())
            }
        }
    }

    fun getConversation(id: String): ConversationRecord? = readableDatabase.rawQuery(
        """
        SELECT id, project_id, title, provider_id, model_id, pinned, created_at, updated_at
        FROM conversations WHERE id = ?
        """.trimIndent(),
        arrayOf(id)
    ).use { c ->
        if (c.moveToFirst()) c.toConversation() else null
    }

    fun upsertConversation(conv: ConversationRecord) {
        val cv = ContentValues().apply {
            put("id", conv.id)
            if (conv.projectId != null) put("project_id", conv.projectId) else putNull("project_id")
            put("title", conv.title)
            if (conv.providerId != null) put("provider_id", conv.providerId) else putNull("provider_id")
            if (conv.modelId != null) put("model_id", conv.modelId) else putNull("model_id")
            put("pinned", if (conv.pinned) 1 else 0)
            put("created_at", conv.createdAt)
            put("updated_at", conv.updatedAt)
        }
        writableDatabase.insertWithOnConflict("conversations", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun touchConversation(id: String, title: String? = null, now: Long = System.currentTimeMillis()) {
        val cv = ContentValues().apply {
            put("updated_at", now)
            if (!title.isNullOrBlank()) put("title", title)
        }
        writableDatabase.update("conversations", cv, "id = ?", arrayOf(id))
    }

    fun deleteConversation(id: String) {
        writableDatabase.delete("conversations", "id = ?", arrayOf(id))
    }

    // --- Messages ---

    fun getMessages(conversationId: String): List<MessageRecord> = readableDatabase.rawQuery(
        """
        SELECT id, conversation_id, role, content, provider_name, model_id,
               tokens_in, tokens_out, latency_ms, is_error, created_at
        FROM messages WHERE conversation_id = ?
        ORDER BY created_at ASC
        """.trimIndent(),
        arrayOf(conversationId)
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    MessageRecord(
                        id = c.getString(0),
                        conversationId = c.getString(1),
                        role = c.getString(2),
                        content = c.getString(3),
                        providerName = c.getString(4),
                        modelId = c.getString(5),
                        tokensIn = c.getInt(6),
                        tokensOut = c.getInt(7),
                        latencyMs = c.getLong(8),
                        isError = c.getInt(9) == 1,
                        createdAt = c.getLong(10)
                    )
                )
            }
        }
    }

    fun upsertMessage(msg: MessageRecord) {
        val cv = ContentValues().apply {
            put("id", msg.id)
            put("conversation_id", msg.conversationId)
            put("role", msg.role)
            put("content", msg.content)
            put("provider_name", msg.providerName)
            put("model_id", msg.modelId)
            put("tokens_in", msg.tokensIn)
            put("tokens_out", msg.tokensOut)
            put("latency_ms", msg.latencyMs)
            put("is_error", if (msg.isError) 1 else 0)
            put("created_at", msg.createdAt)
        }
        writableDatabase.insertWithOnConflict("messages", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteMessage(id: String) {
        writableDatabase.delete("messages", "id = ?", arrayOf(id))
    }

    // --- Providers ---

    fun getProviders(): List<ProviderConfig> = readableDatabase.rawQuery(
        """
        SELECT id, display_name, protocol, base_url, selected_model, auth_header_name, auth_prefix,
               extra_headers_json, requires_key, enabled, priority, avg_latency_ms, total_calls,
               total_prompt_tokens, total_completion_tokens, last_error, cached_models_json, last_models_fetch
        FROM providers ORDER BY priority DESC, display_name ASC
        """.trimIndent(),
        null
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(c.toProvider())
            }
        }
    }

    fun upsertProvider(provider: ProviderConfig) {
        val cv = ContentValues().apply {
            put("id", provider.id)
            put("display_name", provider.displayName)
            put("protocol", provider.protocol.name)
            put("base_url", provider.baseUrl)
            put("selected_model", provider.selectedModel)
            put("auth_header_name", provider.authHeaderName)
            put("auth_prefix", provider.authPrefix)
            put("extra_headers_json", provider.extraHeadersJson)
            put("requires_key", if (provider.requiresKey) 1 else 0)
            put("enabled", if (provider.enabled) 1 else 0)
            put("priority", provider.priority)
            put("avg_latency_ms", provider.avgLatencyMs)
            put("total_calls", provider.totalCalls)
            put("total_prompt_tokens", provider.totalPromptTokens)
            put("total_completion_tokens", provider.totalCompletionTokens)
            put("last_error", provider.lastError)
            put("cached_models_json", ModelInfo.listToJson(provider.cachedModels))
            put("last_models_fetch", provider.lastModelsFetch)
        }
        writableDatabase.insertWithOnConflict("providers", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteProvider(id: String) {
        writableDatabase.delete("providers", "id = ?", arrayOf(id))
    }

    fun recordProviderStats(
        providerId: String,
        latencyMs: Long,
        promptTokens: Int,
        completionTokens: Int,
        errorText: String
    ) {
        val current = getProviders().firstOrNull { it.id == providerId } ?: return
        val newCalls = current.totalCalls + 1
        val newAvg = if (current.totalCalls == 0L) latencyMs else {
            ((current.avgLatencyMs * current.totalCalls) + latencyMs) / newCalls
        }
        val cv = ContentValues().apply {
            put("total_calls", newCalls)
            put("avg_latency_ms", if (errorText.isEmpty()) newAvg else current.avgLatencyMs)
            put("total_prompt_tokens", current.totalPromptTokens + promptTokens.coerceAtLeast(0))
            put("total_completion_tokens", current.totalCompletionTokens + completionTokens.coerceAtLeast(0))
            put("last_error", errorText)
        }
        writableDatabase.update("providers", cv, "id = ?", arrayOf(providerId))
    }

    // --- Usage Logs ---

    fun insertUsageLog(log: UsageLogRecord) {
        val cv = ContentValues().apply {
            put("id", log.id)
            put("provider_id", log.providerId)
            put("provider_name", log.providerName)
            put("model_id", log.modelId)
            put("prompt_tokens", log.promptTokens)
            put("completion_tokens", log.completionTokens)
            put("latency_ms", log.latencyMs)
            put("success", if (log.success) 1 else 0)
            put("error_summary", log.errorSummary)
            put("created_at", log.createdAt)
        }
        writableDatabase.insertWithOnConflict("usage_logs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getRecentUsageLogs(limit: Int = 50): List<UsageLogRecord> = readableDatabase.rawQuery(
        """
        SELECT id, provider_id, provider_name, model_id, prompt_tokens, completion_tokens,
               latency_ms, success, error_summary, created_at
        FROM usage_logs ORDER BY created_at DESC LIMIT ?
        """.trimIndent(),
        arrayOf(limit.toString())
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    UsageLogRecord(
                        id = c.getString(0),
                        providerId = c.getString(1),
                        providerName = c.getString(2),
                        modelId = c.getString(3),
                        promptTokens = c.getInt(4),
                        completionTokens = c.getInt(5),
                        latencyMs = c.getLong(6),
                        success = c.getInt(7) == 1,
                        errorSummary = c.getString(8),
                        createdAt = c.getLong(9)
                    )
                )
            }
        }
    }

    // --- File Changes / Diffs (Phase 3 DB v2) ---

    fun upsertFileChange(conversationId: String, change: FileChangeRecord) {
        val cv = ContentValues().apply {
            put("id", change.id)
            put("conversation_id", conversationId)
            put("path", change.path)
            put("action", change.action)
            put("added_lines", change.addedLines)
            put("removed_lines", change.removedLines)
            put("diff_text", change.diffText.take(32_000))
            put("timestamp_ms", change.timestampMs)
        }
        writableDatabase.insertWithOnConflict("file_changes", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getFileChanges(conversationId: String): List<FileChangeRecord> = readableDatabase.rawQuery(
        """
        SELECT id, path, action, added_lines, removed_lines, diff_text, timestamp_ms
        FROM file_changes WHERE conversation_id = ? ORDER BY timestamp_ms ASC
        """.trimIndent(),
        arrayOf(conversationId)
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    FileChangeRecord(
                        id = c.getString(0),
                        path = c.getString(1),
                        action = c.getString(2),
                        addedLines = c.getInt(3),
                        removedLines = c.getInt(4),
                        diffText = c.getString(5),
                        timestampMs = c.getLong(6)
                    )
                )
            }
        }
    }

    // --- Artifacts (Phase 3 DB v2) ---

    fun upsertArtifact(conversationId: String, art: ArtifactRecord) {
        val cv = ContentValues().apply {
            put("id", art.id)
            put("conversation_id", conversationId)
            put("title", art.title)
            put("kind", art.kind)
            put("content", art.content.take(60_000))
            put("timestamp_ms", art.timestampMs)
        }
        writableDatabase.insertWithOnConflict("artifacts", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getArtifacts(conversationId: String): List<ArtifactRecord> = readableDatabase.rawQuery(
        """
        SELECT id, title, kind, content, timestamp_ms
        FROM artifacts WHERE conversation_id = ? ORDER BY timestamp_ms DESC
        """.trimIndent(),
        arrayOf(conversationId)
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    ArtifactRecord(
                        id = c.getString(0),
                        title = c.getString(1),
                        kind = c.getString(2),
                        content = c.getString(3),
                        timestampMs = c.getLong(4)
                    )
                )
            }
        }
    }

    // --- Tool Traces (Phase 3 DB v2) ---

    fun upsertToolTrace(conversationId: String, trace: ToolTrace) {
        val cv = ContentValues().apply {
            put("id", trace.id)
            put("conversation_id", conversationId)
            put("tool_name", trace.toolName)
            put("summary", trace.summary)
            put("status", trace.status)
            put("duration_ms", trace.durationMs)
            put("preview", trace.preview.take(400))
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("tool_traces", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getToolTraces(conversationId: String, limit: Int = 30): List<ToolTrace> = readableDatabase.rawQuery(
        """
        SELECT id, tool_name, summary, status, duration_ms, preview
        FROM tool_traces WHERE conversation_id = ? ORDER BY created_at DESC LIMIT ?
        """.trimIndent(),
        arrayOf(conversationId, limit.toString())
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    ToolTrace(
                        id = c.getString(0),
                        toolName = c.getString(1),
                        summary = c.getString(2),
                        status = c.getString(3),
                        durationMs = c.getLong(4),
                        preview = c.getString(5)
                    )
                )
            }
        }.reversed()
    }

    // --- Voice Transcripts (Phase 3 DB v2) ---

    fun upsertVoiceTranscript(record: VoiceTranscriptRecord) {
        val turnsJson = JSONArray().apply {
            record.turns.forEach { t ->
                put(JSONObject().put("speaker", t.speaker).put("text", t.text).put("timestampMs", t.timestampMs))
            }
        }.toString()
        val summaryJson = JSONArray().apply {
            record.summaryBullets.forEach { put(it) }
        }.toString()
        val cv = ContentValues().apply {
            put("id", record.id)
            put("conversation_id", record.conversationId)
            put("duration_sec", record.durationSec)
            put("turns_json", turnsJson)
            put("summary_json", summaryJson)
            put("timestamp_ms", record.timestampMs)
        }
        writableDatabase.insertWithOnConflict("voice_transcripts", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getVoiceTranscripts(conversationId: String): List<VoiceTranscriptRecord> = readableDatabase.rawQuery(
        """
        SELECT id, conversation_id, duration_sec, turns_json, summary_json, timestamp_ms
        FROM voice_transcripts WHERE conversation_id = ? ORDER BY timestamp_ms DESC
        """.trimIndent(),
        arrayOf(conversationId)
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                val turns = runCatching {
                    val arr = JSONArray(c.getString(3))
                    buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            add(
                                VoiceTurn(
                                    speaker = o.optString("speaker", "user"),
                                    text = o.optString("text"),
                                    timestampMs = o.optLong("timestampMs", 0L)
                                )
                            )
                        }
                    }
                }.getOrDefault(emptyList())
                val bullets = runCatching {
                    val arr = JSONArray(c.getString(4))
                    buildList {
                        for (i in 0 until arr.length()) {
                            val s = arr.optString(i)
                            if (s.isNotBlank()) add(s)
                        }
                    }
                }.getOrDefault(emptyList())
                add(
                    VoiceTranscriptRecord(
                        id = c.getString(0),
                        conversationId = c.getString(1),
                        durationSec = c.getInt(2),
                        turns = turns,
                        summaryBullets = bullets,
                        timestampMs = c.getLong(5)
                    )
                )
            }
        }
    }

    // --- MCP Servers (Phase 3 DB v2) ---

    fun getMcpServers(): List<McpServerConfig> = readableDatabase.rawQuery(
        """
        SELECT id, name, endpoint_url, auth_header_name, auth_prefix, requires_auth,
               enabled, discovered_tools_json, last_sync_ms, last_error
        FROM mcp_servers ORDER BY name ASC
        """.trimIndent(),
        null
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    McpServerConfig(
                        id = c.getString(0),
                        name = c.getString(1),
                        endpointUrl = c.getString(2),
                        authHeaderName = c.getString(3),
                        authPrefix = c.getString(4),
                        requiresAuth = c.getInt(5) == 1,
                        enabled = c.getInt(6) == 1,
                        discoveredTools = McpToolInfo.listFromJson(c.getString(7)),
                        lastSyncMs = c.getLong(8),
                        lastError = c.getString(9)
                    )
                )
            }
        }
    }

    fun upsertMcpServer(server: McpServerConfig) {
        val cv = ContentValues().apply {
            put("id", server.id)
            put("name", server.name)
            put("endpoint_url", server.endpointUrl)
            put("auth_header_name", server.authHeaderName)
            put("auth_prefix", server.authPrefix)
            put("requires_auth", if (server.requiresAuth) 1 else 0)
            put("enabled", if (server.enabled) 1 else 0)
            put("discovered_tools_json", McpToolInfo.listToJson(server.discoveredTools))
            put("last_sync_ms", server.lastSyncMs)
            put("last_error", server.lastError)
        }
        writableDatabase.insertWithOnConflict("mcp_servers", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteMcpServer(id: String) {
        writableDatabase.delete("mcp_servers", "id = ?", arrayOf(id))
    }

    // --- Automation Run History (Phase 3 DB v2) ---

    fun insertAutomationRun(run: AutomationRunRecord) {
        val cv = ContentValues().apply {
            put("id", run.id)
            put("automation_id", run.automationId)
            put("title", run.title)
            put("status", run.status)
            put("summary", run.summary.take(300))
            put("conversation_id", run.conversationId)
            put("duration_ms", run.durationMs)
            put("created_at", run.createdAt)
        }
        writableDatabase.insertWithOnConflict("automation_runs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getRecentAutomationRuns(limit: Int = 30): List<AutomationRunRecord> = readableDatabase.rawQuery(
        """
        SELECT id, automation_id, title, status, summary, conversation_id, duration_ms, created_at
        FROM automation_runs ORDER BY created_at DESC LIMIT ?
        """.trimIndent(),
        arrayOf(limit.toString())
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    AutomationRunRecord(
                        id = c.getString(0),
                        automationId = c.getString(1),
                        title = c.getString(2),
                        status = c.getString(3),
                        summary = c.getString(4),
                        conversationId = c.getString(5),
                        durationMs = c.getLong(6),
                        createdAt = c.getLong(7)
                    )
                )
            }
        }
    }

    private fun Cursor.toConversation(): ConversationRecord = ConversationRecord(
        id = getString(0),
        projectId = if (isNull(1)) null else getString(1),
        title = getString(2),
        providerId = if (isNull(3)) null else getString(3),
        modelId = if (isNull(4)) null else getString(4),
        pinned = getInt(5) == 1,
        createdAt = getLong(6),
        updatedAt = getLong(7)
    )

    private fun Cursor.toProvider(): ProviderConfig = ProviderConfig(
        id = getString(0),
        displayName = getString(1),
        protocol = WireProtocol.fromName(getString(2)),
        baseUrl = getString(3),
        selectedModel = getString(4),
        authHeaderName = getString(5),
        authPrefix = getString(6),
        extraHeadersJson = getString(7),
        requiresKey = getInt(8) == 1,
        enabled = getInt(9) == 1,
        priority = getInt(10),
        avgLatencyMs = getLong(11),
        totalCalls = getLong(12),
        totalPromptTokens = getLong(13),
        totalCompletionTokens = getLong(14),
        lastError = getString(15),
        cachedModels = ModelInfo.listFromJson(getString(16)),
        lastModelsFetch = getLong(17)
    )

    companion object {
        private const val DB_NAME = "antigravity.db"
        private const val DB_VERSION = 2
    }
}
