package com.example.ruralroute.app.sync

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class GithubTokenStore(context: Context) {
    companion object {
        private const val PREFS = "github_secure_tokens"
        private const val TOKEN_KEY = "encrypted_token_bundle"
        private const val KEY_ALIAS = "ruralroute_github_oauth_key"
        private const val ANDROID_KEY_STORE = "AndroidKeyStore"
    }

    private val preferences = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun save(tokens: GithubTokens) {
        val json = JSONObject().apply {
            put("access_token", tokens.accessToken)
            put("refresh_token", tokens.refreshToken ?: JSONObject.NULL)
            put("access_expires_at", tokens.accessTokenExpiresAt ?: JSONObject.NULL)
            put("refresh_expires_at", tokens.refreshTokenExpiresAt ?: JSONObject.NULL)
        }.toString()

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(json.toByteArray(Charsets.UTF_8))
        val combined = cipher.iv + encrypted
        preferences.edit()
            .putString(TOKEN_KEY, Base64.encodeToString(combined, Base64.NO_WRAP))
            .apply()
    }

    @Synchronized
    fun load(): GithubTokens? {
        val encoded = preferences.getString(TOKEN_KEY, null) ?: return null
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= 12) return null
            val iv = combined.copyOfRange(0, 12)
            val encrypted = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateKey(),
                GCMParameterSpec(128, iv)
            )
            val json = JSONObject(
                cipher.doFinal(encrypted).toString(Charsets.UTF_8)
            )
            GithubTokens(
                accessToken = json.getString("access_token"),
                refreshToken = json.optString("refresh_token")
                    .takeIf { it.isNotBlank() && it != "null" },
                accessTokenExpiresAt = json.optLong("access_expires_at")
                    .takeIf { it > 0L },
                refreshTokenExpiresAt = json.optLong("refresh_expires_at")
                    .takeIf { it > 0L }
            )
        } catch (_: Exception) {
            clear()
            null
        }
    }

    @Synchronized
    fun clear() {
        preferences.edit().remove(TOKEN_KEY).apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEY_STORE
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
