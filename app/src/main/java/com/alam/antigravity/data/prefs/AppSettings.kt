package com.alam.antigravity.data.prefs

import android.content.Context
import com.alam.antigravity.llm.ModelSlot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class AutomationItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val prompt: String,
    val scheduleLabel: String = "Manual",
    val intervalMinutes: Int = 0, // 0 = manual, >= 15 = JobScheduler periodic
    val enabled: Boolean = true,
    val lastRunMs: Long = 0L
)

data class EnvVarItem(
    val key: String,
    val value: String,
    val isNetworkSecret: Boolean = false
)

data class SettingsSnapshot(
    val themeId: String = "OBSIDIAN_DARK",
    val contrast: String = "DEFAULT", // DEFAULT | STRONG
    val fontSizeSp: Float = 14f,
    val verboseSteps: Boolean = false,
    val interfaceLayout: String = "SOFTWARE_ENGINEERING", // KNOWLEDGE_WORK | SOFTWARE_ENGINEERING
    val sendBehavior: String = "IMMEDIATE", // IMMEDIATE | QUEUE
    val language: String = "AUTO", // AUTO | EN | HI | HINGLISH
    val permissionPreset: String = "REVIEW", // REVIEW | AUTO | TURBO
    val agentMode: String = "AGENT", // AGENT | PLAN | CHAT
    val hidePermissionsSelector: Boolean = false,
    val hideVoiceButton: Boolean = false,
    val showContextIndicator: Boolean = true,
    val autoStopIdleMin: Int = 15,
    val holdWakeLock: Boolean = false,
    val notifyAgentDone: Boolean = true,
    val notifySounds: Boolean = false,
    val notifyVolume: Int = 80,
    val voiceLanguage: String = "en-IN",
    val speakReplies: Boolean = true,
    val voiceRate: Float = 1.05f,
    val jsPolicy: String = "REQUEST_REVIEW", // REQUEST_REVIEW | ALLOW | BLOCK
    val browserAllowlist: String = "",
    val browserDenylist: String = "",
    val installedPlugins: Set<String> = setOf("workspace_files", "web_search", "url_reader", "artifacts"),
    val shellEnabled: Boolean = false,
    val shellBackend: String = "SANDBOX_SH", // SANDBOX_SH | TERMUX_INTENT | SHIZUKU_RISH
    val customRishPath: String = "",
    val customSkillsMarkdown: String = "",
    val automations: List<AutomationItem> = defaultAutomations(),
    val envVars: List<EnvVarItem> = emptyList(),
    val displayName: String = "Workspace",
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    val slotBindings: Map<ModelSlot, String> = emptyMap()
) {
    companion object {
        const val DEFAULT_SYSTEM_PROMPT =
            "You are Antigravity, an autonomous BYOK coding & research agent. " +
                "Reply cleanly in the user's language (English, Hindi, or Hinglish), use crisp Markdown, " +
                "never fabricate facts or file contents, and use workspace tools when creating/editing files."

        fun defaultAutomations(): List<AutomationItem> = listOf(
            AutomationItem(
                id = "auto_daily_brief",
                title = "Daily Tech & Repo Brief",
                prompt = "Search the web for today's top Android & AI developer updates and summarize in 5 crisp bullets.",
                scheduleLabel = "Daily (24h)",
                intervalMinutes = 0
            ),
            AutomationItem(
                id = "auto_workspace_audit",
                title = "Workspace Audit",
                prompt = "List all files in the current workspace, inspect them, and give a concise quality & next-steps summary.",
                scheduleLabel = "Manual"
            )
        )
    }
}

class AppSettings(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(loadSnapshot())
    val state: StateFlow<SettingsSnapshot> = _state.asStateFlow()

    private fun loadSnapshot(): SettingsSnapshot {
        val slots = buildMap {
            ModelSlot.entries.forEach { slot ->
                val value = prefs.getString("slot_${slot.name}", "") ?: ""
                if (value.isNotBlank()) put(slot, value)
            }
        }
        val pluginsRaw = prefs.getString("installed_plugins", "workspace_files,web_search,url_reader,artifacts").orEmpty()
        val plugins = pluginsRaw.split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet()

        return SettingsSnapshot(
            themeId = prefs.getString("theme_id", "OBSIDIAN_DARK") ?: "OBSIDIAN_DARK",
            contrast = prefs.getString("contrast", "DEFAULT") ?: "DEFAULT",
            fontSizeSp = prefs.getFloat("font_size_sp", 14f).coerceIn(12f, 20f),
            verboseSteps = prefs.getBoolean("verbose_steps", false),
            interfaceLayout = prefs.getString("interface_layout", "SOFTWARE_ENGINEERING") ?: "SOFTWARE_ENGINEERING",
            sendBehavior = prefs.getString("send_behavior", "IMMEDIATE") ?: "IMMEDIATE",
            language = prefs.getString("language", "AUTO") ?: "AUTO",
            permissionPreset = prefs.getString("permission_preset", "REVIEW") ?: "REVIEW",
            agentMode = prefs.getString("agent_mode", "AGENT") ?: "AGENT",
            hidePermissionsSelector = prefs.getBoolean("hide_permissions_selector", false),
            hideVoiceButton = prefs.getBoolean("hide_voice_button", false),
            showContextIndicator = prefs.getBoolean("show_context_indicator", true),
            autoStopIdleMin = prefs.getInt("auto_stop_idle_min", 15),
            holdWakeLock = prefs.getBoolean("hold_wake_lock", false),
            notifyAgentDone = prefs.getBoolean("notify_agent_done", true),
            notifySounds = prefs.getBoolean("notify_sounds", false),
            notifyVolume = prefs.getInt("notify_volume", 80).coerceIn(0, 100),
            voiceLanguage = prefs.getString("voice_language", "en-IN") ?: "en-IN",
            speakReplies = prefs.getBoolean("speak_replies", true),
            voiceRate = prefs.getFloat("voice_rate", 1.05f).coerceIn(0.8f, 1.6f),
            jsPolicy = prefs.getString("js_policy", "REQUEST_REVIEW") ?: "REQUEST_REVIEW",
            browserAllowlist = prefs.getString("browser_allowlist", "") ?: "",
            browserDenylist = prefs.getString("browser_denylist", "") ?: "",
            installedPlugins = plugins,
            shellEnabled = prefs.getBoolean("shell_enabled", false),
            shellBackend = prefs.getString("shell_backend", "SANDBOX_SH") ?: "SANDBOX_SH",
            customRishPath = prefs.getString("custom_rish_path", "") ?: "",
            customSkillsMarkdown = prefs.getString("custom_skills_md", "") ?: "",
            automations = parseAutomations(prefs.getString("automations_json", null)),
            envVars = parseEnvVars(prefs.getString("env_vars_json", null)),
            displayName = prefs.getString("display_name", "Workspace") ?: "Workspace",
            systemPrompt = prefs.getString("system_prompt", SettingsSnapshot.DEFAULT_SYSTEM_PROMPT)
                ?: SettingsSnapshot.DEFAULT_SYSTEM_PROMPT,
            slotBindings = slots
        )
    }

    fun updateTheme(themeId: String) = edit { putString("theme_id", themeId) }
    fun updateContrast(contrast: String) = edit { putString("contrast", contrast) }
    fun updateFontSize(sizeSp: Float) = edit { putFloat("font_size_sp", sizeSp.coerceIn(12f, 20f)) }
    fun updateVerboseSteps(enabled: Boolean) = edit { putBoolean("verbose_steps", enabled) }
    fun updateLayout(layout: String) = edit { putString("interface_layout", layout) }
    fun updateSendBehavior(behavior: String) = edit { putString("send_behavior", behavior) }
    fun updateLanguage(language: String) = edit { putString("language", language) }
    fun updatePermissionPreset(preset: String) = edit { putString("permission_preset", preset) }
    fun updateAgentMode(mode: String) = edit { putString("agent_mode", mode) }
    fun updateHidePermissionsSelector(hide: Boolean) = edit { putBoolean("hide_permissions_selector", hide) }
    fun updateHideVoiceButton(hide: Boolean) = edit { putBoolean("hide_voice_button", hide) }
    fun updateShowContextIndicator(show: Boolean) = edit { putBoolean("show_context_indicator", show) }
    fun updateAutoStopIdleMin(min: Int) = edit { putInt("auto_stop_idle_min", min.coerceIn(0, 120)) }
    fun updateHoldWakeLock(hold: Boolean) = edit { putBoolean("hold_wake_lock", hold) }
    fun updateNotifyAgentDone(enabled: Boolean) = edit { putBoolean("notify_agent_done", enabled) }
    fun updateNotifySounds(enabled: Boolean) = edit { putBoolean("notify_sounds", enabled) }
    fun updateNotifyVolume(volume: Int) = edit { putInt("notify_volume", volume.coerceIn(0, 100)) }
    fun updateVoiceLanguage(tag: String) = edit { putString("voice_language", tag) }
    fun updateSpeakReplies(enabled: Boolean) = edit { putBoolean("speak_replies", enabled) }
    fun updateVoiceRate(rate: Float) = edit { putFloat("voice_rate", rate.coerceIn(0.8f, 1.6f)) }
    fun updateJsPolicy(policy: String) = edit { putString("js_policy", policy) }
    fun updateBrowserAllowlist(csv: String) = edit { putString("browser_allowlist", csv.trim()) }
    fun updateBrowserDenylist(csv: String) = edit { putString("browser_denylist", csv.trim()) }
    fun updateShellEnabled(enabled: Boolean) = edit { putBoolean("shell_enabled", enabled) }
    fun updateShellBackend(backend: String) = edit { putString("shell_backend", backend) }
    fun updateCustomRishPath(path: String) = edit { putString("custom_rish_path", path.trim()) }
    fun updateCustomSkillsMarkdown(md: String) = edit { putString("custom_skills_md", md) }
    fun updateDisplayName(name: String) = edit { putString("display_name", name.trim().ifBlank { "Workspace" }) }
    fun updateSystemPrompt(prompt: String) = edit {
        putString("system_prompt", prompt.trim().ifBlank { SettingsSnapshot.DEFAULT_SYSTEM_PROMPT })
    }

    fun togglePlugin(pluginId: String) {
        val set = _state.value.installedPlugins.toMutableSet()
        if (!set.add(pluginId)) set.remove(pluginId)
        edit { putString("installed_plugins", set.joinToString(",")) }
    }

    fun saveAutomation(item: AutomationItem) {
        val list = _state.value.automations.toMutableList()
        val idx = list.indexOfFirst { it.id == item.id }
        if (idx >= 0) list[idx] = item else list.add(0, item)
        edit { putString("automations_json", encodeAutomations(list)) }
    }

    fun markAutomationRun(id: String) {
        val list = _state.value.automations.map {
            if (it.id == id) it.copy(lastRunMs = System.currentTimeMillis()) else it
        }
        edit { putString("automations_json", encodeAutomations(list)) }
    }

    fun deleteAutomation(id: String) {
        val list = _state.value.automations.filterNot { it.id == id }
        edit { putString("automations_json", encodeAutomations(list)) }
    }

    fun saveEnvVar(item: EnvVarItem) {
        val list = _state.value.envVars.filterNot { it.key == item.key && it.isNetworkSecret == item.isNetworkSecret } + item
        edit { putString("env_vars_json", encodeEnvVars(list)) }
    }

    /** Replaces plaintext value with __VAULT__ marker after moving a Network Secret into KeystoreVault. */
    fun markSecretVaulted(key: String) {
        val list = _state.value.envVars.map {
            if (it.key == key && it.isNetworkSecret) it.copy(value = VAULT_MARKER) else it
        }
        edit { putString("env_vars_json", encodeEnvVars(list)) }
    }

    fun deleteEnvVar(key: String, isNetworkSecret: Boolean) {
        val list = _state.value.envVars.filterNot { it.key == key && it.isNetworkSecret == isNetworkSecret }
        edit { putString("env_vars_json", encodeEnvVars(list)) }
    }

    fun bindSlot(slot: ModelSlot, providerId: String, modelId: String) = edit {
        if (providerId.isBlank() || modelId.isBlank()) {
            remove("slot_${slot.name}")
        } else {
            putString("slot_${slot.name}", "$providerId|$modelId")
        }
    }

    fun parseSlot(slot: ModelSlot): Pair<String, String>? {
        val raw = _state.value.slotBindings[slot] ?: return null
        val idx = raw.indexOf('|')
        if (idx <= 0 || idx >= raw.lastIndex) return null
        return raw.substring(0, idx) to raw.substring(idx + 1)
    }

    /** Safe JSON export of preferences ONLY — never contains API keys, tokens, or network secrets. */
    fun exportSafeJson(): String {
        val s = _state.value
        val slotsObj = JSONObject()
        s.slotBindings.forEach { (slot, value) -> slotsObj.put(slot.name, value) }
        return JSONObject().apply {
            put("app", "Antigravity")
            put("excludesSecrets", true)
            put("themeId", s.themeId)
            put("contrast", s.contrast)
            put("fontSizeSp", s.fontSizeSp.toDouble())
            put("verboseSteps", s.verboseSteps)
            put("interfaceLayout", s.interfaceLayout)
            put("sendBehavior", s.sendBehavior)
            put("language", s.language)
            put("permissionPreset", s.permissionPreset)
            put("agentMode", s.agentMode)
            put("hidePermissionsSelector", s.hidePermissionsSelector)
            put("hideVoiceButton", s.hideVoiceButton)
            put("showContextIndicator", s.showContextIndicator)
            put("voiceLanguage", s.voiceLanguage)
            put("speakReplies", s.speakReplies)
            put("voiceRate", s.voiceRate.toDouble())
            put("jsPolicy", s.jsPolicy)
            put("browserAllowlist", s.browserAllowlist)
            put("browserDenylist", s.browserDenylist)
            put("installedPlugins", s.installedPlugins.joinToString(","))
            put("shellEnabled", s.shellEnabled)
            put("shellBackend", s.shellBackend)
            put("customSkillsMarkdown", s.customSkillsMarkdown)
            put("displayName", s.displayName)
            put("systemPrompt", s.systemPrompt)
            put("slots", slotsObj)
        }.toString(2)
    }

    fun importSafeJson(rawJson: String): Boolean {
        return try {
            val obj = JSONObject(rawJson)
            prefs.edit().apply {
                if (obj.has("themeId")) putString("theme_id", obj.optString("themeId", "OBSIDIAN_DARK"))
                if (obj.has("contrast")) putString("contrast", obj.optString("contrast", "DEFAULT"))
                if (obj.has("fontSizeSp")) putFloat("font_size_sp", obj.optDouble("fontSizeSp", 14.0).toFloat())
                if (obj.has("verboseSteps")) putBoolean("verbose_steps", obj.optBoolean("verboseSteps", false))
                if (obj.has("interfaceLayout")) putString("interface_layout", obj.optString("interfaceLayout", "SOFTWARE_ENGINEERING"))
                if (obj.has("sendBehavior")) putString("send_behavior", obj.optString("sendBehavior", "IMMEDIATE"))
                if (obj.has("language")) putString("language", obj.optString("language", "AUTO"))
                if (obj.has("permissionPreset")) putString("permission_preset", obj.optString("permissionPreset", "REVIEW"))
                if (obj.has("agentMode")) putString("agent_mode", obj.optString("agentMode", "AGENT"))
                if (obj.has("hidePermissionsSelector")) putBoolean("hide_permissions_selector", obj.optBoolean("hidePermissionsSelector", false))
                if (obj.has("hideVoiceButton")) putBoolean("hide_voice_button", obj.optBoolean("hideVoiceButton", false))
                if (obj.has("showContextIndicator")) putBoolean("show_context_indicator", obj.optBoolean("showContextIndicator", true))
                if (obj.has("voiceLanguage")) putString("voice_language", obj.optString("voiceLanguage", "en-IN"))
                if (obj.has("speakReplies")) putBoolean("speak_replies", obj.optBoolean("speakReplies", true))
                if (obj.has("voiceRate")) putFloat("voice_rate", obj.optDouble("voiceRate", 1.05).toFloat())
                if (obj.has("jsPolicy")) putString("js_policy", obj.optString("jsPolicy", "REQUEST_REVIEW"))
                if (obj.has("browserAllowlist")) putString("browser_allowlist", obj.optString("browserAllowlist", ""))
                if (obj.has("browserDenylist")) putString("browser_denylist", obj.optString("browserDenylist", ""))
                if (obj.has("installedPlugins")) putString("installed_plugins", obj.optString("installedPlugins", ""))
                if (obj.has("shellEnabled")) putBoolean("shell_enabled", obj.optBoolean("shellEnabled", false))
                if (obj.has("shellBackend")) putString("shell_backend", obj.optString("shellBackend", "SANDBOX_SH"))
                if (obj.has("customSkillsMarkdown")) putString("custom_skills_md", obj.optString("customSkillsMarkdown", ""))
                if (obj.has("displayName")) putString("display_name", obj.optString("displayName", "Workspace"))
                if (obj.has("systemPrompt")) putString("system_prompt", obj.optString("systemPrompt", SettingsSnapshot.DEFAULT_SYSTEM_PROMPT))
                obj.optJSONObject("slots")?.let { slotsObj ->
                    ModelSlot.entries.forEach { slot ->
                        if (slotsObj.has(slot.name)) {
                            val v = slotsObj.optString(slot.name)
                            if (v.isNotBlank()) putString("slot_${slot.name}", v) else remove("slot_${slot.name}")
                        }
                    }
                }
            }.apply()
            _state.value = loadSnapshot()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun parseAutomations(raw: String?): List<AutomationItem> {
        if (raw.isNullOrBlank()) return SettingsSnapshot.defaultAutomations()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        AutomationItem(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            title = o.optString("title"),
                            prompt = o.optString("prompt"),
                            scheduleLabel = o.optString("scheduleLabel", "Manual"),
                            intervalMinutes = o.optInt("intervalMinutes", 0),
                            enabled = o.optBoolean("enabled", true),
                            lastRunMs = o.optLong("lastRunMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(SettingsSnapshot.defaultAutomations())
    }

    private fun encodeAutomations(list: List<AutomationItem>): String = JSONArray().apply {
        list.forEach {
            put(
                JSONObject()
                    .put("id", it.id)
                    .put("title", it.title)
                    .put("prompt", it.prompt)
                    .put("scheduleLabel", it.scheduleLabel)
                    .put("intervalMinutes", it.intervalMinutes)
                    .put("enabled", it.enabled)
                    .put("lastRunMs", it.lastRunMs)
            )
        }
    }.toString()

    private fun parseEnvVars(raw: String?): List<EnvVarItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val k = o.optString("key")
                    if (k.isNotBlank()) {
                        add(EnvVarItem(k, o.optString("value"), o.optBoolean("isNetworkSecret", false)))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeEnvVars(list: List<EnvVarItem>): String = JSONArray().apply {
        list.forEach {
            put(JSONObject().put("key", it.key).put("value", it.value).put("isNetworkSecret", it.isNetworkSecret))
        }
    }.toString()

    private fun edit(block: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _state.value = loadSnapshot()
    }

    companion object {
        private const val PREFS_NAME = "antigravity_settings"
        const val VAULT_MARKER = "__VAULT__"
    }
}
