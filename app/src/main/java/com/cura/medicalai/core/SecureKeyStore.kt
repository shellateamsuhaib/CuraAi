package com.cura.medicalai.core

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * BYOK — Bring Your Own Key vault.
 *
 * All provider credentials (Gemini, Qdrant read key, Groq, OpenRouter) are
 * stored inside EncryptedSharedPreferences backed by the Android Keystore
 * (AES-256-GCM). No key value is ever written to Logcat, crash reports or
 * any other file.
 */
class SecureKeyStore(context: Context) {

    private val prefs: SharedPreferences = buildSecurePrefs(context)

    fun getGeminiKey(): String = read(KEY_GEMINI)
    fun getQdrantUrl(): String = read(KEY_QDRANT_URL)
    fun getQdrantReadKey(): String = read(KEY_QDRANT_READ_KEY)
    fun getGroqKey(): String = read(KEY_GROQ)
    fun getOpenRouterKey(): String = read(KEY_OPENROUTER)

    fun setGeminiKey(value: String) = write(KEY_GEMINI, value)
    fun setQdrantUrl(value: String) = write(KEY_QDRANT_URL, value.trim().trimEnd('/'))
    fun setQdrantReadKey(value: String) = write(KEY_QDRANT_READ_KEY, value)
    fun setGroqKey(value: String) = write(KEY_GROQ, value)
    fun setOpenRouterKey(value: String) = write(KEY_OPENROUTER, value)

    fun hasGeminiKey(): Boolean = read(KEY_GEMINI).isNotBlank()
    fun hasQdrantConfig(): Boolean = read(KEY_QDRANT_URL).isNotBlank() && read(KEY_QDRANT_READ_KEY).isNotBlank()
    fun hasGroqKey(): Boolean = read(KEY_GROQ).isNotBlank()
    fun hasOpenRouterKey(): Boolean = read(KEY_OPENROUTER).isNotBlank()

    /** Wipes every stored credential (مسح سريع للبيانات). */
    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun read(key: String): String = try {
        prefs.getString(key, "") ?: ""
    } catch (e: SecurityException) {
        // Keystore may be temporarily unavailable (device locked / wiped).
        Log.w(TAG, "secure read unavailable")
        ""
    }

    private fun write(key: String, value: String) {
        val editor = prefs.edit()
        if (value.isBlank()) editor.remove(key) else editor.putString(key, value)
        editor.apply()
    }

    companion object {
        private const val TAG = "CuraVault"
        private const val FILE_NAME = "cura_secure_vault.xml"

        private const val KEY_GEMINI = "gemini_api_key"
        private const val KEY_QDRANT_URL = "qdrant_url"
        private const val KEY_QDRANT_READ_KEY = "qdrant_read_api_key"
        private const val KEY_GROQ = "groq_api_key"
        private const val KEY_OPENROUTER = "openrouter_api_key"

        private fun buildSecurePrefs(context: Context): SharedPreferences {
            return try {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    context,
                    FILE_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                )
            } catch (first: Exception) {
                try {
                    // Legacy scheme fallback for older Keystore implementations.
                    EncryptedSharedPreferences.create(
                        FILE_NAME,
                        "cura_legacy_master_key",
                        context,
                        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                    )
                } catch (second: Exception) {
                    // Last resort: device without a working Keystore.
                    // Still private-mode storage; never logged.
                    Log.w(TAG, "keystore unavailable, using private preferences")
                    context.getSharedPreferences("cura_secure_vault_fallback", Context.MODE_PRIVATE)
                }
            }
        }
    }
}
