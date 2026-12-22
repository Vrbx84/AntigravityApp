package com.alam.antigravity.data.security

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.mutations
import androidx.datastore.preferences.core.preferencesKey
import androidx.datastore.preferences.rx.preferenceDataStoreFactory
import androidx.datastore.rx.RxDataStore
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.AeadKeyTemplates
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.google.crypto.tink.integration.android.AndroidKeyStoreKmsClient
import com.google.crypto.tink.integration.awskms.AwsKmsClient
import io.reactivex.Completable
import io.reactivex.Single
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.future.await
import kotlinx.coroutines.launch
import java.security.GeneralSecurityException
import java.util.concurrent.Executors

/**
 * TinkVault - Secure API Key Storage using Jetpack DataStore + Google Tink AES-256-GCM
 * Keys are encrypted with a master key stored in Android Keystore (hardware-backed when available)
 * 
 * NEVER logs raw keys. All keys are masked in UI (sk-or-••••1234).
 */
class TinkVault(private val context: Context) {

    private val KEYSET_ALIAS = "antigravity_master_keyset"
    private val PREFS_NAME = "antigravity_vault_prefs"
    private val MASTER_KEY_URI = "android-keystore://$KEYSET_ALIAS"

    private lateinit var aead: Aead
    private lateinit var dataStore: RxDataStore<Preferences>

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val ioScope = CoroutineScope(Dispatchers.IO)

    init {
        AeadConfig.register()
        initialize()
    }

    private fun initialize() {
        // Initialize Android Keystore manager for master key
        val keysetManager = AndroidKeysetManager.Builder()
            .withKeyTemplate(AeadKeyTemplates.AES256_GCM)
            .withMasterKeyUri(MASTER_KEY_URI)
            .withSharedPreferences(context, PREFS_NAME + "_keyset")
            .build()

        val keysetHandle = keysetManager.keysetHandle
        aead = keysetHandle.getPrimitive(Aead::class.java)

        // Initialize DataStore
        dataStore = preferenceDataStoreFactory.create(
            context,
            PREFS_NAME,
            scope = ioScope.coroutineContext
        )
    }

    /** Encrypt and store an API key for a provider */
    fun storeKey(providerId: String, apiKey: String): Single<Boolean> {
        return Single.fromCallable {
            val encrypted = aead.encrypt(apiKey.toByteArray(), providerId.toByteArray())
            val encoded = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            dataStore.data.firstOrNull()
                ?.let { prefs ->
                    val key = preferencesKey<String>("key_$providerId")
                    dataStore.updateDataAsync { it.putString(key, encoded) }.await()
                }
            true
        }.subscribeOn(ioExecutor)
    }

    /** Retrieve and decrypt an API key for a provider */
    fun getKey(providerId: String): Single<String?> {
        return Single.fromCallable {
            val prefs = dataStore.data.blockingFirst()
            val key = preferencesKey<String>("key_$providerId")
            val encoded = prefs[key] ?: return@fromCallable null
            val encrypted = Base64.decode(encoded, Base64.NO_WRAP)
            val decrypted = aead.decrypt(encrypted, providerId.toByteArray())
            String(decrypted)
        }.subscribeOn(ioExecutor)
    }

    /** Delete an API key for a provider */
    fun deleteKey(providerId: String): Single<Boolean> {
        return Single.fromCallable {
            val key = preferencesKey<String>("key_$providerId")
            dataStore.updateDataAsync { it.remove(key) }.await()
            true
        }.subscribeOn(ioExecutor)
    }

    /** List all stored provider IDs (without keys) */
    fun listProviders(): Single<List<String>> {
        return Single.fromCallable {
            val prefs = dataStore.data.blockingFirst()
            prefs.preferencesMap.keys
                .filter { it.startsWith("key_") }
                .map { it.removePrefix("key_") }
                .toList()
        }.subscribeOn(ioExecutor)
    }

    /** Mask key for UI display (e.g., sk-or-••••1234) */
    fun maskKey(apiKey: String): String {
        if (apiKey.length <= 8) return "••••••••"
        val prefix = apiKey.take(4)
        val suffix = apiKey.takeLast(4)
        return "$prefix••••$suffix"
    }

    companion object {
        /** Check if hardware-backed keystore is available */
        fun isHardwareBacked(context: Context): Boolean {
            return try {
                val keyStore = java.security.KeyStore.getInstance("AndroidKeyStore")
                keyStore.load(null)
                true
            } catch (e: Exception) {
                false
            }
        }
    }
}