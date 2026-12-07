package com.example.ruralroute.app.sync

import android.util.Base64
import com.example.ruralroute.app.data.AddressEntity
import com.example.ruralroute.app.data.AddressRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ArchiveSyncResult(
    val uploaded: Int,
    val downloaded: Int,
    val message: String
)

class GithubArchiveSyncClient(
    private val addressRepository: AddressRepository,
    private val tokenStore: GithubTokenStore,
    private val oauthClient: GithubOAuthClient
) {
    companion object {
        private const val CONTENTS_URL =
            "https://api.github.com/repos/Hika03/RuralRoute/contents/data/address-archive.json"
        private const val API_VERSION = "2022-11-28"
    }

    private val syncMutex = Mutex()

    suspend fun sync(): ArchiveSyncResult = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            var tokens = tokenStore.load()
                ?: throw GithubOAuthException("Collega prima il tuo account GitHub da Impostazioni.")

            if (tokens.refreshToken != null &&
                tokens.accessTokenExpiresAt != null &&
                tokens.accessTokenExpiresAt <= System.currentTimeMillis() + 5 * 60 * 1000L
            ) {
                tokens = oauthClient.refresh(tokens)
                tokenStore.save(tokens)
            }

            var attempt = 0
            while (attempt < 3) {
                attempt += 1
                val remoteFile = request(CONTENTS_URL, "GET", tokens)
                if (remoteFile.status == 401 && tokens.refreshToken != null) {
                    tokens = oauthClient.refresh(tokens)
                    tokenStore.save(tokens)
                    continue
                }

                val remoteSnapshot = when (remoteFile.status) {
                    200 -> {
                        val encoded = remoteFile.json?.optString("content").orEmpty()
                            .replace("\n", "")
                        if (encoded.isBlank()) emptyList()
                        else parseAddresses(
                            String(Base64.decode(encoded, Base64.DEFAULT), Charsets.UTF_8)
                        )
                    }
                    404 -> emptyList()
                    else -> throw GithubOAuthException(
                        "Lettura archivio GitHub non riuscita (HTTP ${remoteFile.status})."
                    )
                }

                val localBefore = addressRepository.allForSync()
                val localById = localBefore.associateBy { it.syncId }
                var downloaded = 0

                remoteSnapshot.forEach { remote ->
                    val local = localById[remote.syncId]
                    if (local == null || remote.updatedAt > local.updatedAt) {
                        addressRepository.mergeRemote(remote)
                        downloaded += 1
                    }
                }

                val merged = addressRepository.allForSync()
                val uploaded = merged.count { local ->
                    val remote = remoteSnapshot.firstOrNull { it.syncId == local.syncId }
                    remote == null || local.updatedAt > remote.updatedAt
                }

                val payload = JSONObject().apply {
                    put("schemaVersion", 1)
                    put("updatedAt", System.currentTimeMillis())
                    put("addresses", toJsonArray(merged))
                }.toString()

                val putBody = JSONObject().apply {
                    put("message", "Sync archivio RuralRoute")
                    put("content", Base64.encodeToString(
                        payload.toByteArray(Charsets.UTF_8),
                        Base64.NO_WRAP
                    ))
                    remoteFile.json?.optString("sha")?.takeIf { it.isNotBlank() }?.let {
                        put("sha", it)
                    }
                }

                val putResult = request(
                    CONTENTS_URL,
                    "PUT",
                    tokens,
                    putBody.toString()
                )

                when {
                    putResult.status in 200..201 -> {
                        return@withContext ArchiveSyncResult(
                            uploaded = uploaded,
                            downloaded = downloaded,
                            message = "Archivio sincronizzato."
                        )
                    }
                    putResult.status == 401 && tokens.refreshToken != null -> {
                        tokens = oauthClient.refresh(tokens)
                        tokenStore.save(tokens)
                    }
                    putResult.status == 409 || putResult.status == 422 -> {
                        // Il file è cambiato sull'altro telefono: rileggiamo e rifacciamo il merge.
                        continue
                    }
                    else -> throw GithubOAuthException(
                        "Scrittura archivio GitHub non riuscita (HTTP ${putResult.status})."
                    )
                }
            }

            throw GithubOAuthException(
                "L'archivio è stato modificato contemporaneamente. Riprova tra qualche secondo."
            )
        }
    }

    private data class HttpResult(
        val status: Int,
        val json: JSONObject?
    )

    private fun request(
        endpoint: String,
        method: String,
        tokens: GithubTokens,
        body: String? = null
    ): HttpResult {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20000
            readTimeout = 30000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("Authorization", "Bearer ${tokens.accessToken}")
            setRequestProperty("X-GitHub-Api-Version", API_VERSION)
            setRequestProperty("User-Agent", "RuralRoute-Android")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }

        try {
            if (body != null) {
                connection.outputStream.use {
                    it.write(body.toByteArray(Charsets.UTF_8))
                }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream
            else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = text.takeIf { it.isNotBlank() }?.let { JSONObject(it) }
            return HttpResult(status, json)
        } finally {
            connection.disconnect()
        }
    }

    private fun toJsonArray(addresses: List<AddressEntity>): JSONArray =
        JSONArray().apply {
            addresses.sortedBy { it.syncId }.forEach { address ->
                put(JSONObject().apply {
                    put("syncId", address.syncId)
                    put("street", address.street)
                    put("houseNumber", address.houseNumber ?: JSONObject.NULL)
                    put("municipality", address.municipality)
                    put("latitude", address.latitude ?: JSONObject.NULL)
                    put("longitude", address.longitude ?: JSONObject.NULL)
                    put("notes", address.notes)
                    put("photoPaths", address.photoPaths)
                    put("isGpsVerified", address.isGpsVerified)
                    put("lastVisit", address.lastVisit ?: JSONObject.NULL)
                    put("gpsAccuracyMeters", address.gpsAccuracyMeters ?: JSONObject.NULL)
                    put("updatedAt", address.updatedAt)
                    put("deletedAt", address.deletedAt ?: JSONObject.NULL)
                })
            }
        }

    private fun parseAddresses(jsonText: String): List<AddressEntity> {
        val root = JSONObject(jsonText)
        val array = root.optJSONArray("addresses") ?: JSONArray()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val syncId = item.optString("syncId")
                if (syncId.isBlank()) continue
                add(
                    AddressEntity(
                        id = 0,
                        recipientName = "",
                        street = item.optString("street"),
                        houseNumber = item.optString("houseNumber")
                            .takeIf { it.isNotBlank() && it != "null" },
                        municipality = item.optString("municipality"),
                        latitude = item.optNullableDouble("latitude"),
                        longitude = item.optNullableDouble("longitude"),
                        notes = item.optString("notes"),
                        photoPaths = item.optString("photoPaths"),
                        isGpsVerified = item.optBoolean("isGpsVerified"),
                        lastVisit = item.optNullableLong("lastVisit"),
                        gpsAccuracyMeters = item.optNullableDouble("gpsAccuracyMeters"),
                        syncId = syncId,
                        updatedAt = item.optLong("updatedAt"),
                        deletedAt = item.optNullableLong("deletedAt")
                    )
                )
            }
        }
    }

    private fun JSONObject.optNullableDouble(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        return optDouble(key).takeIf { it.isFinite() }
    }

    private fun JSONObject.optNullableLong(key: String): Long? {
        if (!has(key) || isNull(key)) return null
        return optLong(key)
    }
}
