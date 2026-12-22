package com.alam.antigravity.mcp

import com.alam.antigravity.data.db.AppDatabase
import com.alam.antigravity.data.security.KeystoreVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class McpToolInfo(
    val name: String,
    val description: String = "",
    val inputSchemaJson: String = "{}"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("description", description)
        put("inputSchemaJson", inputSchemaJson)
    }

    companion object {
        fun fromJson(o: JSONObject): McpToolInfo = McpToolInfo(
            name = o.optString("name"),
            description = o.optString("description"),
            inputSchemaJson = o.optString("inputSchemaJson", "{}")
        )

        fun listToJson(list: List<McpToolInfo>): String = JSONArray().apply {
            list.forEach { put(it.toJson()) }
        }.toString()

        fun listFromJson(raw: String?): List<McpToolInfo> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val name = obj.optString("name")
                        if (name.isNotBlank()) add(fromJson(obj))
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}

data class McpServerConfig(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val endpointUrl: String,
    val authHeaderName: String = "Authorization",
    val authPrefix: String = "Bearer ",
    val requiresAuth: Boolean = false,
    val enabled: Boolean = true,
    val discoveredTools: List<McpToolInfo> = emptyList(),
    val lastSyncMs: Long = 0L,
    val lastError: String = ""
) {
    fun slug(): String = name.lowercase()
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
        .ifBlank { id.take(6) }
}

data class McpPreset(
    val key: String,
    val name: String,
    val endpointUrl: String,
    val requiresAuth: Boolean,
    val hint: String
)

object McpPresets {
    val all = listOf(
        McpPreset(
            key = "openrouter",
            name = "OpenRouter MCP",
            endpointUrl = "https://mcp.openrouter.ai/mcp",
            requiresAuth = true,
            hint = "Remote catalog, routing & model tools"
        ),
        McpPreset(
            key = "termux_local",
            name = "Localhost MCP",
            endpointUrl = "http://127.0.0.1:8787/mcp",
            requiresAuth = false,
            hint = "Loopback MCP server running in Termux"
        ),
        McpPreset(
            key = "custom",
            name = "Custom Streamable HTTP",
            endpointUrl = "https://",
            requiresAuth = true,
            hint = "Any MCP 2025 Streamable HTTP endpoint"
        )
    )
}

data class McpSyncResult(
    val success: Boolean,
    val tools: List<McpToolInfo> = emptyList(),
    val message: String = ""
)

/**
 * Zero-dependency MCP Streamable HTTP client (JSON-RPC 2.0 + SSE response parsing)
 * powered by OkHttp 4.12.0. Auth tokens stay strictly inside KeystoreVault (AES-256-GCM).
 */
class McpClientManager(
    private val db: AppDatabase,
    private val vault: KeystoreVault
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val rpcId = AtomicInteger(1)
    private val sessionIds = mutableMapOf<String, String>()

    fun secretKey(serverId: String): String = "mcp_$serverId"

    fun listServers(): List<McpServerConfig> = db.getMcpServers()

    fun saveServer(server: McpServerConfig, rawToken: String?) {
        db.upsertMcpServer(server)
        if (rawToken != null) {
            if (rawToken.isNotBlank()) vault.saveSecret(secretKey(server.id), rawToken)
            else if (!server.requiresAuth) vault.deleteSecret(secretKey(server.id))
        }
    }

    fun deleteServer(serverId: String) {
        sessionIds.remove(serverId)
        vault.deleteSecret(secretKey(serverId))
        db.deleteMcpServer(serverId)
    }

    fun maskedToken(serverId: String): String = vault.maskedSecret(secretKey(serverId))
    fun hasToken(serverId: String): Boolean = vault.hasSecret(secretKey(serverId))

    /** Discover all enabled tools across configured MCP servers. */
    fun enabledToolCatalog(): List<Pair<McpServerConfig, McpToolInfo>> =
        db.getMcpServers()
            .filter { it.enabled }
            .flatMap { server -> server.discoveredTools.map { server to it } }

    fun exposedToolName(server: McpServerConfig, tool: McpToolInfo): String =
        "mcp__${server.slug()}__${tool.name}"

    suspend fun discoverTools(server: McpServerConfig): McpSyncResult = withContext(Dispatchers.IO) {
        val urlCheck = validateEndpointUrl(server.endpointUrl)
        if (urlCheck != null) {
            db.upsertMcpServer(server.copy(lastError = urlCheck))
            return@withContext McpSyncResult(false, emptyList(), urlCheck)
        }

        val token = if (server.requiresAuth) vault.getSecret(secretKey(server.id)) else null
        if (server.requiresAuth && token.isNullOrBlank()) {
            val msg = "Missing auth token for ${server.name}."
            db.upsertMcpServer(server.copy(lastError = msg))
            return@withContext McpSyncResult(false, emptyList(), msg)
        }

        runCatching {
            // 1. Initialize handshake (captures Mcp-Session-Id if server uses sessions)
            val initParams = JSONObject()
                .put("protocolVersion", MCP_PROTOCOL_VERSION)
                .put("capabilities", JSONObject())
                .put(
                    "clientInfo",
                    JSONObject()
                        .put("name", "Antigravity Android")
                        .put("version", "1.0.3")
                )
            val initResp = postRpc(server, token, "initialize", initParams, expectResponse = true)
            if (initResp.has("error")) {
                val errMsg = extractRpcError(initResp)
                throw IllegalStateException(errMsg)
            }

            // 2. Best-effort notifications/initialized (some stateless servers return 202/204)
            runCatching {
                postRpc(server, token, "notifications/initialized", null, expectResponse = false)
            }

            // 3. List tools
            val listResp = postRpc(server, token, "tools/list", JSONObject(), expectResponse = true)
            if (listResp.has("error")) {
                throw IllegalStateException(extractRpcError(listResp))
            }
            val toolsArr = listResp.optJSONObject("result")?.optJSONArray("tools") ?: JSONArray()
            val tools = buildList {
                for (i in 0 until toolsArr.length()) {
                    val o = toolsArr.optJSONObject(i) ?: continue
                    val name = o.optString("name").trim()
                    if (name.isBlank()) continue
                    add(
                        McpToolInfo(
                            name = name,
                            description = o.optString("description").trim(),
                            inputSchemaJson = o.optJSONObject("inputSchema")?.toString() ?: "{}"
                        )
                    )
                }
            }
            val updated = server.copy(
                discoveredTools = tools,
                lastSyncMs = System.currentTimeMillis(),
                lastError = ""
            )
            db.upsertMcpServer(updated)
            McpSyncResult(
                success = true,
                tools = tools,
                message = "Connected! Discovered ${tools.size} tool${if (tools.size == 1) "" else "s"}."
            )
        }.getOrElse { err ->
            val msg = (err.message ?: err::class.java.simpleName).take(220)
            db.upsertMcpServer(server.copy(lastError = msg))
            McpSyncResult(false, emptyList(), msg)
        }
    }

    suspend fun callTool(
        server: McpServerConfig,
        toolName: String,
        arguments: JSONObject
    ): Result<String> = withContext(Dispatchers.IO) {
        val urlCheck = validateEndpointUrl(server.endpointUrl)
        if (urlCheck != null) return@withContext Result.failure(IllegalArgumentException(urlCheck))
        val token = if (server.requiresAuth) vault.getSecret(secretKey(server.id)) else null

        runCatching {
            val params = JSONObject()
                .put("name", toolName)
                .put("arguments", arguments)

            var resp = postRpc(server, token, "tools/call", params, expectResponse = true)
            // If session expired, re-initialize once automatically
            if (resp.optJSONObject("error")?.optString("message")?.contains("session", ignoreCase = true) == true) {
                sessionIds.remove(server.id)
                val initParams = JSONObject()
                    .put("protocolVersion", MCP_PROTOCOL_VERSION)
                    .put("capabilities", JSONObject())
                    .put("clientInfo", JSONObject().put("name", "Antigravity Android").put("version", "1.0.3"))
                postRpc(server, token, "initialize", initParams, expectResponse = true)
                runCatching { postRpc(server, token, "notifications/initialized", null, expectResponse = false) }
                resp = postRpc(server, token, "tools/call", params, expectResponse = true)
            }
            if (resp.has("error")) throw IllegalStateException(extractRpcError(resp))

            val resultObj = resp.optJSONObject("result") ?: JSONObject()
            val contentArr = resultObj.optJSONArray("content")
            val text = if (contentArr != null && contentArr.length() > 0) {
                buildString {
                    for (i in 0 until contentArr.length()) {
                        val item = contentArr.optJSONObject(i) ?: continue
                        when (item.optString("type")) {
                            "text" -> appendLine(item.optString("text"))
                            else -> appendLine(item.toString())
                        }
                    }
                }.trim()
            } else {
                resultObj.toString()
            }
            "<tool_data>\n${text.take(6000)}\n</tool_data>"
        }
    }

    private fun postRpc(
        server: McpServerConfig,
        token: String?,
        method: String,
        params: JSONObject?,
        expectResponse: Boolean
    ): JSONObject {
        val id = rpcId.getAndIncrement()
        val payload = JSONObject().apply {
            put("jsonrpc", "2.0")
            if (expectResponse) put("id", id)
            put("method", method)
            if (params != null) put("params", params)
        }
        val body = payload.toString().toRequestBody(JSON_MEDIA)
        val reqBuilder = Request.Builder()
            .url(server.endpointUrl.trim())
            .post(body)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
            .header("MCP-Protocol-Version", MCP_PROTOCOL_VERSION)

        sessionIds[server.id]?.let { sid ->
            reqBuilder.header("Mcp-Session-Id", sid)
        }
        if (!token.isNullOrBlank()) {
            val hName = server.authHeaderName.trim().ifBlank { "Authorization" }
            reqBuilder.header(hName, "${server.authPrefix}$token")
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            resp.header("Mcp-Session-Id")?.takeIf { it.isNotBlank() }?.let {
                sessionIds[server.id] = it
            }
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}: ${raw.take(180).ifBlank { resp.message }}")
            }
            if (!expectResponse || raw.isBlank()) return JSONObject()

            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            return if (contentType.contains("text/event-stream") || raw.trimStart().startsWith("event:") || raw.trimStart().startsWith("data:")) {
                parseSseJsonRpc(raw, id)
            } else {
                JSONObject(raw)
            }
        }
    }

    private fun parseSseJsonRpc(sseRaw: String, targetId: Int): JSONObject {
        var lastObj: JSONObject? = null
        val dataBuf = StringBuilder()

        fun flush() {
            val chunk = dataBuf.toString().trim()
            dataBuf.clear()
            if (chunk.isEmpty() || chunk == "[DONE]") return
            runCatching {
                val obj = JSONObject(chunk)
                if (obj.optInt("id", -1) == targetId) {
                    lastObj = obj
                } else if (lastObj == null) {
                    lastObj = obj
                }
            }
        }

        sseRaw.lines().forEach { line ->
            when {
                line.startsWith("data:") -> {
                    if (dataBuf.isNotEmpty()) dataBuf.append('\n')
                    dataBuf.append(line.removePrefix("data:").trimStart())
                }
                line.isBlank() -> flush()
            }
        }
        flush()
        return lastObj ?: throw IllegalStateException("No JSON-RPC payload in MCP SSE stream.")
    }

    private fun extractRpcError(obj: JSONObject): String {
        val err = obj.optJSONObject("error") ?: return "MCP RPC error"
        val code = err.optInt("code", 0)
        val msg = err.optString("message", "Unknown MCP error")
        return if (code != 0) "MCP $code: $msg" else msg
    }

    private fun validateEndpointUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return "Endpoint URL cannot be empty."
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return "Invalid URL format."
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank()) return "URL must include a hostname."
        val isLoopback = host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2"
        if (scheme == "http" && !isLoopback) {
            return "Use HTTPS for remote MCP servers (HTTP allowed only for localhost / 127.0.0.1)."
        }
        if (scheme != "https" && scheme != "http") {
            return "URL scheme must be https:// (or http://localhost)."
        }
        return null
    }

    companion object {
        private const val MCP_PROTOCOL_VERSION = "2025-03-26"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
