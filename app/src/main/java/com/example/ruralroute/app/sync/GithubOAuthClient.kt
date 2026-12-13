package com.example.ruralroute.app.sync

import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class GithubDeviceCode(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val expiresInSeconds: Long,
    val intervalSeconds: Long
)

data class GithubTokens(
    val accessToken: String,
    val refreshToken: String?,
    val accessTokenExpiresAt: Long?,
    val refreshTokenExpiresAt: Long?
)

class GithubOAuthException(message: String) : Exception(message)

class GithubOAuthClient(
    private val clientId: String
) {
    companion object {
        const val VERIFICATION_URL = "https://github.com/login/device"
        private const val DEVICE_CODE_URL = "https://github.com/login/device/code"
        private const val ACCESS_TOKEN_URL = "https://github.com/login/oauth/access_token"
        private const val DEVICE_GRANT =
            "urn:ietf:params:oauth:grant-type:device_code"
    }

    suspend fun requestDeviceCode(): GithubDeviceCode = withContext(Dispatchers.IO) {
        val response = postForm(
            DEVICE_CODE_URL,
            mapOf(
                "client_id" to clientId,
                "scope" to "repo"
            )
        )
        GithubDeviceCode(
            deviceCode = response.getString("device_code"),
            userCode = response.getString("user_code"),
            verificationUri = response.optString("verification_uri", VERIFICATION_URL),
            expiresInSeconds = response.optLong("expires_in", 900L),
            intervalSeconds = response.optLong("interval", 5L)
        )
    }

    suspend fun awaitAuthorization(
        deviceCode: GithubDeviceCode,
        onWaiting: (Long) -> Unit = {}
    ): GithubTokens = withContext(Dispatchers.IO) {
        val expiresAt = System.currentTimeMillis() + deviceCode.expiresInSeconds * 1000L
        var interval = deviceCode.intervalSeconds.coerceAtLeast(5L)

        while (System.currentTimeMillis() < expiresAt) {
            delay(interval * 1000L)
            withContext(Dispatchers.Main) { onWaiting(interval) }

            val response = postForm(
                ACCESS_TOKEN_URL,
                mapOf(
                    "client_id" to clientId,
                    "device_code" to deviceCode.deviceCode,
                    "grant_type" to DEVICE_GRANT
                )
            )

            val error = response.optString("error")
            when (error) {
                "authorization_pending" -> continue
                "slow_down" -> {
                    interval += 5L
                    continue
                }
                "access_denied" -> throw GithubOAuthException(
                    "Autorizzazione annullata su GitHub."
                )
                "expired_token", "token_expired" -> throw GithubOAuthException(
                    "Il codice è scaduto. Avvia nuovamente il collegamento."
                )
                "" -> {
                    val accessToken = response.optString("access_token")
                    if (accessToken.isBlank()) {
                        throw GithubOAuthException("GitHub non ha restituito un token valido.")
                    }
                    val now = System.currentTimeMillis()
                    val accessExpiry = response.optLong("expires_in", 0L)
                        .takeIf { it > 0L }?.let { now + it * 1000L }
                    val refreshExpiry = response.optLong("refresh_token_expires_in", 0L)
                        .takeIf { it > 0L }?.let { now + it * 1000L }
                    return@withContext GithubTokens(
                        accessToken = accessToken,
                        refreshToken = response.optString("refresh_token")
                            .takeIf { it.isNotBlank() },
                        accessTokenExpiresAt = accessExpiry,
                        refreshTokenExpiresAt = refreshExpiry
                    )
                }
                else -> throw GithubOAuthException(
                    "Errore GitHub durante l'autorizzazione: $error"
                )
            }
        }
        throw GithubOAuthException("Il codice di autorizzazione è scaduto.")
    }

    suspend fun refresh(tokens: GithubTokens): GithubTokens = withContext(Dispatchers.IO) {
        val refreshToken = tokens.refreshToken
            ?: throw GithubOAuthException("È necessario collegare nuovamente GitHub.")
        if (tokens.refreshTokenExpiresAt != null &&
            tokens.refreshTokenExpiresAt <= System.currentTimeMillis()
        ) {
            throw GithubOAuthException("La sessione GitHub è scaduta. Collega nuovamente l'account.")
        }
        val response = postForm(
            ACCESS_TOKEN_URL,
            mapOf(
                "client_id" to clientId,
                "grant_type" to "refresh_token",
                "refresh_token" to refreshToken
            )
        )
        val error = response.optString("error")
        if (error.isNotBlank()) {
            throw GithubOAuthException("Rinnovo GitHub non riuscito: $error")
        }
        val accessToken = response.optString("access_token")
        val newRefreshToken = response.optString("refresh_token")
        if (accessToken.isBlank() || newRefreshToken.isBlank()) {
            throw GithubOAuthException("GitHub non ha restituito i nuovi token.")
        }
        val now = System.currentTimeMillis()
        GithubTokens(
            accessToken = accessToken,
            refreshToken = newRefreshToken,
            accessTokenExpiresAt = response.optLong("expires_in", 0L)
                .takeIf { it > 0L }?.let { now + it * 1000L },
            refreshTokenExpiresAt = response.optLong("refresh_token_expires_in", 0L)
                .takeIf { it > 0L }?.let { now + it * 1000L }
        )
    }

    private fun postForm(
        endpoint: String,
        parameters: Map<String, String>
    ): JSONObject {
        val body = parameters.entries.joinToString("&") { (key, value) ->
            "${encode(key)}=${encode(value)}"
        }
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }

        try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val stream = if (connection.responseCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = JSONObject(responseText)
            if (connection.responseCode !in 200..299 && !json.has("error")) {
                throw GithubOAuthException("Risposta HTTP GitHub: ${connection.responseCode}")
            }
            return json
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8")
}
