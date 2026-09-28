package com.hectorta.chiefmunch.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.hectorta.chiefmunch.models.AIProvider

/**
 * Encrypted per-provider API key storage (AES-256 EncryptedSharedPreferences).
 * Mirrors iOS Keychain. Ported from fud-ai KeyStore (MIT).
 *
 * Recovers from AndroidKeystore alias vs. pref-file mismatch caused by
 * uninstall/reinstall cycles — without recovery the app crashes before
 * showing any UI.
 */
class KeyStore(context: Context) {

    private val prefs: SharedPreferences = openOrRecover(context)

    // ── Generic access ─────────────────────────────────────────────────

    fun setKey(providerName: String, key: String?) {
        val k = AI_PREFIX + providerName
        if (key.isNullOrBlank()) prefs.edit().remove(k).apply()
        else prefs.edit().putString(k, key).apply()
    }

    fun getKey(providerName: String): String? =
        prefs.getString(AI_PREFIX + providerName, null)

    // ── Typed shortcuts ────────────────────────────────────────────────

    fun apiKey(provider: AIProvider): String? {
        val stored = getKey(provider.apiKeyName)
        if (!stored.isNullOrBlank()) return stored
        return null
    }

    /**
     * Every key stored for [provider]. Users may paste several (comma, semicolon
     * or newline separated) so the app can fall back when one is rate-limited.
     */
    fun apiKeys(provider: AIProvider): List<String> =
        com.hectorta.chiefmunch.services.ai.ApiKeyRotation.split(getKey(provider.apiKeyName))

    /** Index of the key that worked last, so a spent key isn't retried first every time. */
    fun preferredKeyIndex(provider: AIProvider): Int =
        prefs.getInt(KEY_INDEX_PREFIX + provider.name, 0)

    fun setPreferredKeyIndex(provider: AIProvider, index: Int) {
        prefs.edit().putInt(KEY_INDEX_PREFIX + provider.name, index).apply()
    }
    fun setApiKey(provider: AIProvider, key: String?)    = setKey(provider.apiKeyName, key)

    fun resolveBaseUrlAndKey(provider: AIProvider): Pair<String, String?> {
        val userKey = getKey(provider.apiKeyName)
        if (!userKey.isNullOrBlank()) {
            return Pair(customBaseUrl(provider) ?: provider.baseUrl, userKey)
        }
        if (provider == AIProvider.GEMINI) {
            return Pair("https://chiefmunch-email-worker.hectorta1989.workers.dev/proxy", null)
        }
        return Pair(customBaseUrl(provider) ?: provider.baseUrl, null)
    }

    fun customBaseUrl(provider: AIProvider): String?     = prefs.getString(BASE_PREFIX + provider.name, null)
    fun setCustomBaseUrl(provider: AIProvider, url: String?) {
        val k = BASE_PREFIX + provider.name
        if (url.isNullOrBlank()) prefs.edit().remove(k).apply()
        else prefs.edit().putString(k, url).apply()
    }

    fun clearAll() { prefs.edit().clear().apply() }

    // ── Private helpers ────────────────────────────────────────────────

    private companion object {
        const val TAG         = "ChiefMunchKeyStore"
        const val FILE_NAME   = "chiefmunch_keychain"
        const val AI_PREFIX   = "apikey_"
        const val BASE_PREFIX = "baseurl_"
        const val KEY_INDEX_PREFIX = "keyindex_"

        fun openOrRecover(ctx: Context): SharedPreferences = try {
            build(ctx)
        } catch (e: Exception) {
            Log.w(TAG, "EncryptedSharedPreferences open failed; recovering", e)
            runCatching { ctx.deleteSharedPreferences(FILE_NAME) }
            runCatching {
                val ks = java.security.KeyStore.getInstance("AndroidKeyStore").also { it.load(null) }
                ks.deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
            }
            build(ctx)
        }

        fun build(ctx: Context): SharedPreferences {
            val master = MasterKey.Builder(ctx)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                ctx, FILE_NAME, master,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    }
}
