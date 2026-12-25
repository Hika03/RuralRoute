package com.example.ruralroute.app.data

import android.content.Context
import android.location.Geocoder
import android.location.Location
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class OsrmManeuver(
    val instruction: String,
    val distanceMeters: Double,
    val latitude: Double,
    val longitude: Double
)

data class OsrmRoute(
    val geometry: List<LatLng>,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val maneuvers: List<OsrmManeuver>
)

object OsrmClient {
    private const val BASE_URL = "https://router.project-osrm.org"
    private const val FALLBACK_BASE_URL = "https://routing.openstreetmap.de/routed-car"
    private const val NOMINATIM_URL = "https://nominatim.openstreetmap.org/search"
    private val geocodeCache = mutableMapOf<String, LatLng?>()
    private val nominatimLock = Any()
    private var lastNominatimRequestAt = 0L

    suspend fun geocode(context: Context, address: String): LatLng? =
        withContext(Dispatchers.IO) {
            val query = address.trim()
            if (query.isBlank()) return@withContext null
            val key = query.lowercase(Locale.ROOT)
            synchronized(geocodeCache) {
                if (geocodeCache.containsKey(key)) return@withContext geocodeCache[key]
            }

            val googleResult = try {
                @Suppress("DEPRECATION")
                Geocoder(context, Locale.ITALY).getFromLocationName(query, 1)
                    ?.firstOrNull()?.let { LatLng(it.latitude, it.longitude) }
            } catch (_: Exception) {
                null
            }
            val result = googleResult ?: runCatching { geocodeWithNominatim(query) }.getOrNull()
            synchronized(geocodeCache) { geocodeCache[key] = result }
            result
        }

    suspend fun geocodeOpenStreetMap(address: String): LatLng? =
        withContext(Dispatchers.IO) {
            val query = address.trim()
            if (query.isBlank()) return@withContext null
            val key = "osm:" + query.lowercase(Locale.ROOT)
            synchronized(geocodeCache) {
                if (geocodeCache.containsKey(key)) return@withContext geocodeCache[key]
            }
            val result = runCatching { geocodeWithNominatim(query) }.getOrNull()
            synchronized(geocodeCache) { geocodeCache[key] = result }
            result
        }

    private fun geocodeWithNominatim(address: String): LatLng? = synchronized(nominatimLock) {
        // Nominatim pubblico richiede un uso leggero: massimo una richiesta al secondo.
        val waitMillis = 1100L - (System.currentTimeMillis() - lastNominatimRequestAt)
        if (waitMillis > 0) Thread.sleep(waitMillis)
        lastNominatimRequestAt = System.currentTimeMillis()

        val nominatimQuery = if (address.contains("Italia", ignoreCase = true)) address else "$address, Italia"
        val encoded = URLEncoder.encode(nominatimQuery, "UTF-8")
        val url = URL("$NOMINATIM_URL?q=$encoded&format=jsonv2&limit=1&addressdetails=0")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12000
            readTimeout = 15000
            setRequestProperty("User-Agent", "RuralRoute-Android/1.0 (personal address lookup)")
            setRequestProperty("Accept-Language", "it")
        }
        try {
            if (connection.responseCode !in 200..299) return@synchronized null
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val results = JSONArray(body)
            if (results.length() == 0) return@synchronized null
            val first = results.getJSONObject(0)
            val latitude = first.optString("lat").toDoubleOrNull() ?: return@synchronized null
            val longitude = first.optString("lon").toDoubleOrNull() ?: return@synchronized null
            LatLng(latitude, longitude)
        } finally {
            connection.disconnect()
        }
    }

    suspend fun route(
        origin: LatLng,
        destination: LatLng,
        avoidTolls: Boolean
    ): OsrmRoute = withContext(Dispatchers.IO) {
        val coordinates = "${origin.longitude},${origin.latitude};${destination.longitude},${destination.latitude}"
        val exclude = if (avoidTolls) "&exclude=toll" else ""
        val url = URL("$BASE_URL/route/v1/driving/$coordinates?overview=full&geometries=geojson&steps=true$exclude")
        val json = getJsonWithFallback(url)
        val route = json.getJSONArray("routes").getJSONObject(0)
        val rawCoordinates = route.getJSONObject("geometry").getJSONArray("coordinates")
        val geometry = buildList {
            for (i in 0 until rawCoordinates.length()) {
                val point = rawCoordinates.getJSONArray(i)
                add(LatLng(point.getDouble(1), point.getDouble(0)))
            }
        }
        val maneuvers = mutableListOf<OsrmManeuver>()
        val legs = route.getJSONArray("legs")
        for (legIndex in 0 until legs.length()) {
            val steps = legs.getJSONObject(legIndex).getJSONArray("steps")
            for (stepIndex in 0 until steps.length()) {
                val step = steps.getJSONObject(stepIndex)
                val maneuver = step.getJSONObject("maneuver")
                val type = maneuver.optString("type")
                val modifier = maneuver.optString("modifier")
                val road = step.optString("name")
                val instruction = buildInstruction(type, modifier, road)
                val point = maneuver.getJSONArray("location")
                maneuvers += OsrmManeuver(
                    instruction = instruction,
                    distanceMeters = step.optDouble("distance", 0.0),
                    latitude = point.getDouble(1),
                    longitude = point.getDouble(0)
                )
            }
        }
        OsrmRoute(
            geometry = geometry,
            distanceMeters = route.optDouble("distance", 0.0),
            durationSeconds = route.optDouble("duration", 0.0),
            maneuvers = maneuvers
        )
    }

    /**
     * Ottimizza il percorso usando i tempi stradali reali della Table API.
     * Parte dal punto corrente, costruisce un ordine greedy per durata e lo
     * migliora con 2-opt (percorso aperto, senza ritorno al deposito).
     * Per limiti dei servizi pubblici, processa gruppi fino a 75 fermate.
     */
    suspend fun optimizeByRoadMatrix(
        start: LatLng,
        stops: List<Pair<Long, LatLng>>,
        avoidTolls: Boolean
    ): List<Long> = withContext(Dispatchers.IO) {
        require(stops.isNotEmpty()) { "Non ci sono fermate da ottimizzare." }
        val ordered = mutableListOf<Long>()
        var cursor = start
        for (batch in stops.chunked(75)) {
            val batchOrder = try {
                optimizeBatchByRoadMatrix(cursor, batch, avoidTolls)
            } catch (matrixError: Exception) {
                // Il Trip service OSRM è il fallback stradale preferibile
                // rispetto alla distanza geografica in linea d'aria.
                optimize(cursor, batch, avoidTolls)
            }
            ordered += batchOrder
            val lastId = batchOrder.lastOrNull()
            if (lastId != null) cursor = batch.first { it.first == lastId }.second
        }
        ordered
    }

    private fun optimizeBatchByRoadMatrix(
        start: LatLng,
        stops: List<Pair<Long, LatLng>>,
        avoidTolls: Boolean
    ): List<Long> {
        if (stops.size <= 1) return stops.map { it.first }
        val points = listOf(start) + stops.map { it.second }
        val coordinates = points.joinToString(";") { "${it.longitude},${it.latitude}" }
        val exclude = if (avoidTolls) "&exclude=toll" else ""
        val url = URL(
            "$BASE_URL/table/v1/driving/$coordinates?annotations=duration,distance$exclude"
        )
        val json = getJsonWithFallback(url)
        val raw = json.getJSONArray("durations")
        val n = raw.length()
        if (n != points.size) throw IllegalStateException("Matrice stradale incompleta.")
        val costs = Array(n) { i ->
            val row = raw.getJSONArray(i)
            DoubleArray(n) { j ->
                if (row.isNull(j)) Double.POSITIVE_INFINITY else row.optDouble(j, Double.POSITIVE_INFINITY)
            }
        }

        // Il nodo 0 è la posizione di partenza; gli altri sono le fermate.
        val pending = (1 until n).toMutableSet()
        val path = mutableListOf<Int>()
        var current = 0
        while (pending.isNotEmpty()) {
            val next = pending.minByOrNull { costs[current][it] }
                ?: throw IllegalStateException("Impossibile scegliere la prossima fermata.")
            if (!costs[current][next].isFinite()) {
                throw IllegalStateException("Una o più fermate non sono raggiungibili su strada.")
            }
            path += next
            pending.remove(next)
            current = next
        }

        fun routeCost(candidate: List<Int>): Double {
            var total = 0.0
            var previous = 0
            for (node in candidate) {
                val leg = costs[previous][node]
                if (!leg.isFinite()) return Double.POSITIVE_INFINITY
                total += leg
                previous = node
            }
            return total
        }

        // 2-opt per percorso aperto: rimuove deviazioni incrociate e riduce
        // il tempo di percorrenza, tenendo conto anche dei sensi unici.
        var bestCost = routeCost(path)
        repeat(3) {
            var improved = false
            loop@ for (i in 0 until path.lastIndex) {
                for (k in i + 1 until path.size) {
                    val previous = if (i == 0) 0 else path[i - 1]
                    val first = path[i]
                    val last = path[k]
                    val next = if (k + 1 < path.size) path[k + 1] else -1

                    var delta = costs[previous][last] - costs[previous][first]
                    if (next != -1) delta += costs[first][next] - costs[last][next]
                    for (edge in i until k) {
                        delta += costs[path[edge + 1]][path[edge]] -
                            costs[path[edge]][path[edge + 1]]
                    }

                    if (delta < -0.5) {
                        val reversed = path.subList(i, k + 1).reversed()
                        for (offset in reversed.indices) path[i + offset] = reversed[offset]
                        bestCost += delta
                        improved = true
                    }
                }
            }
            if (!improved) return@repeat
        }
        return path.map { stops[it - 1].first }
    }

    suspend fun optimize(
        start: LatLng,
        stops: List<Pair<Long, LatLng>>,
        avoidTolls: Boolean
    ): List<Long> = withContext(Dispatchers.IO) {
        require(stops.isNotEmpty()) { "Non ci sono fermate da ottimizzare." }
        val allPoints = listOf(start) + stops.map { it.second }
        val coordinates = allPoints.joinToString(";") { "${it.longitude},${it.latitude}" }
        val exclude = if (avoidTolls) "&exclude=toll" else ""
        val url = URL(
            "$BASE_URL/trip/v1/driving/$coordinates?roundtrip=false&source=first&destination=last&overview=false&steps=false$exclude"
        )
        val json = getJsonWithFallback(url)
        val waypoints = json.getJSONArray("waypoints")
        val orderedIndexes = (1 until waypoints.length()).map { inputIndex ->
            val waypoint = waypoints.getJSONObject(inputIndex)
            inputIndex to waypoint.getInt("waypoint_index")
        }.sortedBy { it.second }
        orderedIndexes.map { (inputIndex, _) -> stops[inputIndex - 1].first }
    }

    private fun getJsonWithFallback(primaryUrl: URL): JSONObject {
        return try {
            getJson(primaryUrl)
        } catch (primaryError: Exception) {
            val fallbackUrl = URL(primaryUrl.toString().replace(BASE_URL, FALLBACK_BASE_URL))
            try {
                getJson(fallbackUrl)
            } catch (fallbackError: Exception) {
                fallbackError.addSuppressed(primaryError)
                throw IllegalStateException(
                    "Il servizio stradale principale e quello alternativo non sono disponibili.",
                    fallbackError
                )
            }
        }
    }

    private fun getJson(url: URL): JSONObject {
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("User-Agent", "RuralRoute-Android/1.0 (personal navigation)")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (code !in 200..299) {
                val message = runCatching { JSONObject(body).optString("message") }.getOrNull()
                throw IllegalStateException(message?.takeIf { it.isNotBlank() } ?: "Errore OSRM HTTP $code")
            }
            val json = JSONObject(body)
            if (json.optString("code") != "Ok") {
                throw IllegalStateException(json.optString("message").ifBlank { "OSRM non ha trovato un percorso." })
            }
            return json
        } finally {
            connection.disconnect()
        }
    }

    private fun buildInstruction(type: String, modifier: String, road: String): String {
        val direction = when (modifier) {
            "left", "sharp left", "slight left" -> "a sinistra"
            "right", "sharp right", "slight right" -> "a destra"
            "straight" -> "prosegui dritto"
            "uturn" -> "fai inversione"
            else -> ""
        }
        val action = when (type) {
            "depart" -> "Parti"
            "arrive" -> "Sei arrivato a destinazione"
            "turn" -> "Svolta $direction"
            "new name" -> "Continua"
            "continue" -> "Prosegui"
            "merge" -> "Immettiti $direction"
            "on ramp", "off ramp" -> "Prendi la rampa $direction"
            "fork" -> "Al bivio mantieni la direzione $direction"
            "roundabout", "rotary" -> "Alla rotonda prosegui"
            "end of road" -> "Alla fine della strada svolta $direction"
            else -> if (direction.isNotBlank()) "Prosegui $direction" else "Continua"
        }
        return if (road.isNotBlank() && type != "arrive") "$action su $road" else action
    }
}
