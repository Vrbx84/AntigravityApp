package com.alam.antigravity.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.rx.preferenceDataStoreFactory
import io.reactivex.Flowable
import io.reactivex.Single
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * SettingsStore - App preferences via Jetpack DataStore (async, transactional)
 * Handles: theme, model slots, safety policies, language, etc.
 */
class SettingsStore(private val context: Context) {

    private val PREFS_NAME = "antigravity_settings"
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val ioScope = CoroutineScope(Dispatchers.IO)

    // Keys
    private val KEY_THEME = stringPreferencesKey("theme")
    private val KEY_ACTIVE_SLOTS = stringPreferencesKey("active_slots_json")
    private val KEY_SAFETY_POLICY = stringPreferencesKey("safety_policy")
    private val KEY_LANGUAGE = stringPreferencesKey("language")
    private val KEY_HIDE_PERMISSIONS_SELECTOR = booleanPreferencesKey("hide_permissions_selector")
    private val KEY_HIDE_VOICE_BUTTON = booleanPreferencesKey("hide_voice_button")
    private val KEY_AUTO_STOP_IDLE_MIN = intPreferencesKey("auto_stop_idle_min")
    private val KEY_HOLD_WAKE_LOCK = booleanPreferencesKey("hold_wake_lock")
    private val KEY_FONT_SIZE = floatPreferencesKey("font_size_sp")
    private val KEY_CONTRAST = stringPreferencesKey("contrast")
    private val KEY_CHAT_LAYOUT = stringPreferencesKey("chat_layout")

    private val dataStore = preferenceDataStoreFactory.create(
        context,
        PREFS_NAME,
        scope = ioScope.coroutineContext
    )

    // Theme
    val theme: Flowable<String> = dataStore.data
        .map { it[KEY_THEME] ?: "OBSIDIAN_DARK" }
        .toFlowable(ioExecutor)

    suspend fun setTheme(theme: String) {
        dataStore.updateDataAsync { it[KEY_THEME] = theme }.await()
    }

    // Active Model Slots (JSON)
    val activeSlotsJson: Flowable<String> = dataStore.data
        .map { it[KEY_ACTIVE_SLOTS] ?: "{}" }
        .toFlowable(ioExecutor)

    suspend fun setActiveSlotsJson(json: String) {
        dataStore.updateDataAsync { it[KEY_ACTIVE_SLOTS] = json }.await()
    }

    // Safety Policy
    val safetyPolicy: Flowable<String> = dataStore.data
        .map { it[KEY_SAFETY_POLICY] ?: "REVIEW" } // TURBO, REVIEW, AUTO
        .toFlowable(ioExecutor)

    suspend fun setSafetyPolicy(policy: String) {
        dataStore.updateDataAsync { it[KEY_SAFETY_POLICY] = policy }.await()
    }

    // Language
    val language: Flowable<String> = dataStore.data
        .map { it[KEY_LANGUAGE] ?: "AUTO" }
        .toFlowable(ioExecutor)

    suspend fun setLanguage(lang: String) {
        dataStore.updateDataAsync { it[KEY_LANGUAGE] = lang }.await()
    }

    // UI Toggles
    val hidePermissionsSelector: Flowable<Boolean> = dataStore.data
        .map { it[KEY_HIDE_PERMISSIONS_SELECTOR] ?: false }
        .toFlowable(ioExecutor)

    suspend fun setHidePermissionsSelector(hide: Boolean) {
        dataStore.updateDataAsync { it[KEY_HIDE_PERMISSIONS_SELECTOR] = hide }.await()
    }

    val hideVoiceButton: Flowable<Boolean> = dataStore.data
        .map { it[KEY_HIDE_VOICE_BUTTON] ?: false }
        .toFlowable(ioExecutor)

    suspend fun setHideVoiceButton(hide: Boolean) {
        dataStore.updateDataAsync { it[KEY_HIDE_VOICE_BUTTON] = hide }.await()
    }

    // Power & Background
    val autoStopIdleMin: Flowable<Int> = dataStore.data
        .map { it[KEY_AUTO_STOP_IDLE_MIN] ?: 15 }
        .toFlowable(ioExecutor)

    suspend fun setAutoStopIdleMin(min: Int) {
        dataStore.updateDataAsync { it[KEY_AUTO_STOP_IDLE_MIN] = min }.await()
    }

    val holdWakeLock: Flowable<Boolean> = dataStore.data
        .map { it[KEY_HOLD_WAKE_LOCK] ?: false }
        .toFlowable(ioExecutor)

    suspend fun setHoldWakeLock(hold: Boolean) {
        dataStore.updateDataAsync { it[KEY_HOLD_WAKE_LOCK] = hold }.await()
    }

    // Appearance
    val fontSizeSp: Flowable<Float> = dataStore.data
        .map { it[KEY_FONT_SIZE] ?: 14f }
        .toFlowable(ioExecutor)

    suspend fun setFontSizeSp(size: Float) {
        dataStore.updateDataAsync { it[KEY_FONT_SIZE] = size }.await()
    }

    val contrast: Flowable<String> = dataStore.data
        .map { it[KEY_CONTRAST] ?: "DEFAULT" } // DEFAULT, STRONG
        .toFlowable(ioExecutor)

    suspend fun setContrast(contrast: String) {
        dataStore.updateDataAsync { it[KEY_CONTRAST] = contrast }.await()
    }

    val chatLayout: Flowable<String> = dataStore.data
        .map { it[KEY_CHAT_LAYOUT] ?: "KNOWLEDGE_WORK" } // KNOWLEDGE_WORK, SOFTWARE_ENGINEERING
        .toFlowable(ioExecutor)

    suspend fun setChatLayout(layout: String) {
        dataStore.updateDataAsync { it[KEY_CHAT_LAYOUT] = layout }.await()
    }

    // Generic get/set for any key
    suspend fun getString(key: String, default: String = ""): String {
        return dataStore.data.firstOrNull()?.get(stringPreferencesKey(key)) ?: default
    }

    suspend fun setString(key: String, value: String) {
        dataStore.updateDataAsync { it[stringPreferencesKey(key)] = value }.await()
    }

    suspend fun getBoolean(key: String, default: Boolean = false): Boolean {
        return dataStore.data.firstOrNull()?.get(booleanPreferencesKey(key)) ?: default
    }

    suspend fun setBoolean(key: String, value: Boolean) {
        dataStore.updateDataAsync { it[booleanPreferencesKey(key)] = value }.await()
    }

    suspend fun getInt(key: String, default: Int = 0): Int {
        return dataStore.data.firstOrNull()?.get(intPreferencesKey(key)) ?: default
    }

    suspend fun setInt(key: String, value: Int) {
        dataStore.updateDataAsync { it[intPreferencesKey(key)] = value }.await()
    }

    suspend fun getFloat(key: String, default: Float = 0f): Float {
        return dataStore.data.firstOrNull()?.get(floatPreferencesKey(key)) ?: default
    }

    suspend fun setFloat(key: String, value: Float) {
        dataStore.updateDataAsync { it[floatPreferencesKey(key)] = value }.await()
    }
}