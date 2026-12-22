package com.alam.antigravity.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore AES-256-GCM API key vault.
 * Stores ONLY Base64-encoded (iv:ciphertext) in private SharedPreferences.
 * Never logs raw keys, never exports keys in backups.
 */
class KeystoreVault(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun saveKey(providerId: String, rawKey: String): Boolean {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            deleteKey(providerId)
            return true
        }
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(trimmed.toByteArray(StandardCharsets.UTF_8))
            val payload = Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
            prefs.edit().putString(entryName(providerId), payload).apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getKey(providerId: String): String? {
        val payload = prefs.getString(entryName(providerId), null) ?: return null
        val parts = payload.split(":")
        if (parts.size != 2) return null
        return try {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun hasKey(providerId: String): Boolean {
        return !prefs.getString(entryName(providerId), null).isNullOrEmpty()
    }

    fun deleteKey(providerId: String) {
        prefs.edit().remove(entryName(providerId)).apply()
    }

    fun storedKeyCount(): Int {
        return prefs.all.keys.count { it.startsWith(PREFIX) }
    }

    fun maskedKey(providerId: String): String {
        val key = getKey(providerId) ?: return ""
        return maskRaw(key)
    }

    fun isHardwareBacked(): Boolean {
        return try {
            val key = getOrCreateKey()
            val factory = SecretKeyFactory.getInstance(key.algorithm, ANDROID_KEYSTORE)
            val info = factory.getKeySpec(key, KeyInfo::class.java) as KeyInfo
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                val level = info.securityLevel
                level == KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT ||
                    level == KeyProperties.SECURITY_LEVEL_STRONGBOX
            } else {
                @Suppress("DEPRECATION")
                info.isInsideSecureHardware
            }
        } catch (_: Exception) {
            false
        }
    }

    // --- Generic Encrypted Secrets (MCP tokens, Network Secrets) ---

    fun saveSecret(name: String, rawValue: String): Boolean {
        val trimmed = rawValue.trim()
        if (trimmed.isEmpty()) {
            deleteSecret(name)
            return true
        }
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(trimmed.toByteArray(StandardCharsets.UTF_8))
            val payload = Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
            prefs.edit().putString("$SECRET_PREFIX$name", payload).apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getSecret(name: String): String? {
        val payload = prefs.getString("$SECRET_PREFIX$name", null) ?: return null
        val parts = payload.split(":")
        if (parts.size != 2) return null
        return try {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun hasSecret(name: String): Boolean = !prefs.getString("$SECRET_PREFIX$name", null).isNullOrEmpty()

    fun deleteSecret(name: String) {
        prefs.edit().remove("$SECRET_PREFIX$name").apply()
    }

    fun maskedSecret(name: String): String {
        val value = getSecret(name) ?: return ""
        return maskRaw(value)
    }

    private fun entryName(providerId: String): String = "$PREFIX$providerId"

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "antigravity_byok_aes256_gcm"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_LENGTH_BITS = 128
        private const val PREFS_NAME = "antigravity_secure_vault"
        private const val PREFIX = "enc_key_"
        private const val SECRET_PREFIX = "enc_sec_"

        fun maskRaw(rawKey: String): String {
            val clean = rawKey.trim()
            if (clean.isEmpty()) return ""
            if (clean.length <= 8) return "••••••••"
            val head = if (clean.startsWith("sk-or-")) clean.take(6) else clean.take(4)
            return "$head••••${clean.takeLast(4)}"
        }
    }
}
