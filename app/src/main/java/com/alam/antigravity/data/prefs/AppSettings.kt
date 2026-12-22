package com.alam.antigravity.data.prefs

import android.content.Context
import com.alam.antigravity.llm.ModelSlot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class SettingsSnapshot(
    val themeId: String = "OBSIDIAN_DARK",
    val contrast: String = "DEFAULT", // DEFAULT | STRONG
    val fontSizeSp: Float = 14f,
    val verboseSteps: Boolean = false,
    val interfaceLayout: String = "SOFTWARE_ENGINEERING", // KNOWLEDGE_WORK | SOFTWARE_ENGINEERING
    val sendBehavior: String = "IMMEDIATE", // IMMEDIATE | QUEUE
    val language: String = "AUTO", // AUTO | EN | HI | HINGLISH
    val permissionPreset: String = "REVIEW", // REVIEW | AUTO | TURBO
    val hidePermissionsSelector: Boolean = false,
    val hideVoiceButton: Boolean = false,
    val showContextIndicator: Boolean = true,
    val displayName: String = "Workspace",
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    val slotBindings: Map<ModelSlot, String> = emptyMap() // "providerId|modelId"
) {
    companion object {
        const val DEFAULT_SYSTEM_PROMPT =
            "You are Antigravity, a precise, helpful AI coding and research assistant. " +
                "Reply clearly in the user's language (English, Hindi, or Hinglish), use clean Markdown " +
                "for code blocks and steps, and never fabricate facts or API results."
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
        return SettingsSnapshot(
            themeId = prefs.getString("theme_id", "OBSIDIAN_DARK") ?: "OBSIDIAN_DARK",
            contrast = prefs.getString("contrast", "DEFAULT") ?: "DEFAULT",
            fontSizeSp = prefs.getFloat("font_size_sp", 14f).coerceIn(12f, 20f),
            verboseSteps = prefs.getBoolean("verbose_steps", false),
            interfaceLayout = prefs.getString("interface_layout", "SOFTWARE_ENGINEERING") ?: "SOFTWARE_ENGINEERING",
            sendBehavior = prefs.getString("send_behavior", "IMMEDIATE") ?: "IMMEDIATE",
            language = prefs.getString("language", "AUTO") ?: "AUTO",
            permissionPreset = prefs.getString("permission_preset", "REVIEW") ?: "REVIEW",
            hidePermissionsSelector = prefs.getBoolean("hide_permissions_selector", false),
            hideVoiceButton = prefs.getBoolean("hide_voice_button", false),
            showContextIndicator = prefs.getBoolean("show_context_indicator", true),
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
    fun updateHidePermissionsSelector(hide: Boolean) = edit { putBoolean("hide_permissions_selector", hide) }
    fun updateHideVoiceButton(hide: Boolean) = edit { putBoolean("hide_voice_button", hide) }
    fun updateShowContextIndicator(show: Boolean) = edit { putBoolean("show_context_indicator", show) }
    fun updateDisplayName(name: String) = edit { putString("display_name", name.trim().ifBlank { "Workspace" }) }
    fun updateSystemPrompt(prompt: String) = edit {
        putString("system_prompt", prompt.trim().ifBlank { SettingsSnapshot.DEFAULT_SYSTEM_PROMPT })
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

    /** Safe JSON export of preferences ONLY — never contains API keys or tokens. */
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
            put("hidePermissionsSelector", s.hidePermissionsSelector)
            put("hideVoiceButton", s.hideVoiceButton)
            put("showContextIndicator", s.showContextIndicator)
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
                if (obj.has("hidePermissionsSelector")) putBoolean("hide_permissions_selector", obj.optBoolean("hidePermissionsSelector", false))
                if (obj.has("hideVoiceButton")) putBoolean("hide_voice_button", obj.optBoolean("hideVoiceButton", false))
                if (obj.has("showContextIndicator")) putBoolean("show_context_indicator", obj.optBoolean("showContextIndicator", true))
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

    private fun edit(block: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _state.value = loadSnapshot()
    }

    companion object {
        private const val PREFS_NAME = "antigravity_settings"
    }
}
