package com.example.ruralroute.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.location.Location
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ruralroute.app.data.OsrmClient
import com.example.ruralroute.app.data.OsrmRoute
import com.example.ruralroute.app.data.RouteStopEntity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun IntegratedNavigationDialog(
    destinationAddress: String,
    destinationLatitude: Double?,
    destinationLongitude: Double?,
    avoidTolls: Boolean,
    isReturnToStart: Boolean = false,
    progressNumber: Int? = null,
    totalStops: Int = 0,
    nearbyStops: List<RouteStopEntity> = emptyList(),
    onNavigateToNearbyStop: (RouteStopEntity) -> Unit = {},
    onSaveCurrentLocation: (LatLng, String, String, String) -> Unit = { _, _, _, _ -> },
    onDelivered: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val fusedClient = remember { LocationServices.getFusedLocationProviderClient(context) }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    var currentLocation by remember { mutableStateOf<LatLng?>(null) }
    var destination by remember {
        mutableStateOf(
            if (destinationLatitude != null && destinationLongitude != null)
                LatLng(destinationLatitude, destinationLongitude) else null
        )
    }
    var route by remember { mutableStateOf<OsrmRoute?>(null) }
    var error by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var lastRouteRequest by remember { mutableLongStateOf(0L) }
    var recalcTrigger by remember { mutableIntStateOf(0) }
    val cameraState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(
            destination ?: LatLng(40.977, 14.230),
            14f
        )
    }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var dismissedNearbyStopId by remember { mutableStateOf<Long?>(null) }
    var showSaveLocationForm by remember { mutableStateOf(false) }
    var savedStreet by remember { mutableStateOf("") }
    var savedHouseNumber by remember { mutableStateOf("") }
    var savedMunicipality by remember { mutableStateOf("") }
    var saveLocationError by remember { mutableStateOf("") }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasLocationPermission =
            permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (!hasLocationPermission) error = "Per usare la navigazione integrata devi autorizzare la posizione."
    }

    LaunchedEffect(Unit) {
        if (!hasLocationPermission) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    DisposableEffect(hasLocationPermission) {
        if (!hasLocationPermission) return@DisposableEffect onDispose { }
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 4000L)
            .setMinUpdateIntervalMillis(2000L)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                currentLocation = LatLng(location.latitude, location.longitude)
            }
        }
        try {
            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (_: SecurityException) {
            error = "Permesso GPS non disponibile."
        }
        onDispose { fusedClient.removeLocationUpdates(callback) }
    }

    DisposableEffect(Unit) {
        val engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.setLanguage(Locale.ITALIAN)
            }
        }
        tts = engine
        onDispose {
            engine.stop()
            engine.shutdown()
            tts = null
        }
    }

    LaunchedEffect(destinationAddress, destinationLatitude, destinationLongitude) {
        if (destination == null) {
            isLoading = true
            error = "Individuazione delle coordinate della destinazione…"
            val found = OsrmClient.geocode(context, destinationAddress)
            if (found != null) {
                destination = found
                error = ""
            } else {
                error = "Non riesco a localizzare questo indirizzo. Apri la fermata e verifica via, civico e comune."
            }
            isLoading = false
        }
    }

    LaunchedEffect(currentLocation, destination, recalcTrigger) {
        val origin = currentLocation ?: return@LaunchedEffect
        val target = destination ?: return@LaunchedEffect
        val now = System.currentTimeMillis()
        if (now - lastRouteRequest < 20000L) return@LaunchedEffect
        lastRouteRequest = now
        isLoading = true
        try {
            route = OsrmClient.route(origin, target, avoidTolls)
            error = ""
        } catch (exception: Exception) {
            error = "Percorso OSRM non disponibile: ${exception.message ?: "errore di rete"}"
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(currentLocation) {
        val point = currentLocation ?: return@LaunchedEffect
        cameraState.animate(CameraUpdateFactory.newLatLngZoom(point, 16f))
    }

    val nextManeuver = remember(route, currentLocation) {
        val current = currentLocation
        route?.maneuvers?.firstOrNull { maneuver ->
            if (current == null) true else {
                val distance = FloatArray(1)
                Location.distanceBetween(
                    current.latitude, current.longitude,
                    maneuver.latitude, maneuver.longitude,
                    distance
                )
                distance[0] > 25f && maneuver.instruction != "Sei arrivato a destinazione"
            }
        } ?: route?.maneuvers?.lastOrNull()
    }

    val nearbyCandidate = remember(currentLocation, nearbyStops, dismissedNearbyStopId) {
        val current = currentLocation
        if (current == null) null else nearbyStops
            .asSequence()
            .filter { it.id != dismissedNearbyStopId && it.latitude != null && it.longitude != null }
            .map { stop ->
                val result = FloatArray(1)
                Location.distanceBetween(current.latitude, current.longitude, stop.latitude!!, stop.longitude!!, result)
                stop to result[0]
            }
            .filter { it.second in 1f..400f }
            .minByOrNull { it.second }
    }

    val distanceToManeuver = remember(nextManeuver, currentLocation) {
        val current = currentLocation
        if (current == null || nextManeuver == null) null else {
            val result = FloatArray(1)
            Location.distanceBetween(
                current.latitude, current.longitude,
                nextManeuver.latitude, nextManeuver.longitude,
                result
            )
            result[0].roundToInt()
        }
    }

    LaunchedEffect(nextManeuver?.instruction) {
        val instruction = nextManeuver?.instruction ?: return@LaunchedEffect
        tts?.speak(instruction, TextToSpeech.QUEUE_FLUSH, null, "ruralroute-turn")
    }

    LaunchedEffect(nearbyCandidate?.first?.id) {
        val stop = nearbyCandidate?.first ?: return@LaunchedEffect
        tts?.speak(
            "Hai una consegna nelle vicinanze: ${stop.street} ${stop.houseNumber}, ${stop.municipality}.",
            TextToSpeech.QUEUE_ADD,
            null,
            "ruralroute-nearby-${stop.id}"
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Navigazione integrata")
                if (!isReturnToStart && progressNumber != null && totalStops > 0) {
                    Text(
                        "$progressNumber/$totalStops",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        Text(
                            nextManeuver?.instruction ?: if (currentLocation == null) "Attendo il segnale GPS…" else "Calcolo il percorso…",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (nextManeuver != null) {
                            Text(
                                "Manovra tra ${distanceToManeuver ?: nextManeuver.distanceMeters.roundToInt()} m",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                nearbyCandidate?.let { (stop, distance) ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Consegna nelle vicinanze", style = MaterialTheme.typography.titleSmall)
                            Text("${stop.street} ${stop.houseNumber}, ${stop.municipality} · ${distance.roundToInt()} m in linea d'aria")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onNavigateToNearbyStop(stop) }) { Text("Vai a questa") }
                                OutlinedButton(onClick = { dismissedNearbyStopId = stop.id }) { Text("Ignora") }
                            }
                            Text("Distanza in linea d'aria: il percorso stradale viene verificato dopo la selezione. Il suggerimento non cambia l'ordine ufficiale.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                GoogleMap(
                    modifier = Modifier.fillMaxWidth().height(if (showSaveLocationForm) 190.dp else 300.dp),
                    cameraPositionState = cameraState
                ) {
                    currentLocation?.let {
                        Marker(state = rememberUpdatedMarkerState(it), title = "La tua posizione")
                    }
                    destination?.let {
                        Marker(state = rememberUpdatedMarkerState(it), title = "Destinazione")
                    }
                    route?.geometry?.takeIf { it.isNotEmpty() }?.let {
                        Polyline(points = it, width = 9f, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Destinazione: $destinationAddress", style = MaterialTheme.typography.bodySmall)
                    if (isLoading) CircularProgressIndicator()
                }
                route?.let {
                    Text(
                        "Distanza: ${(it.distanceMeters / 1000.0).let { km -> String.format(Locale.ITALY, "%.1f km", km) }} · " +
                            "Tempo stimato: ${(it.durationSeconds / 60.0).roundToInt()} min",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (error.isNotBlank()) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (destination != null) {
                    Button(
                        onClick = {
                            val query = "${destination!!.latitude},${destination!!.longitude}"
                            val avoid = if (avoidTolls) "&avoid=t" else ""
                            val navigationUri = Uri.parse("google.navigation:q=${Uri.encode(query)}$avoid")
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, navigationUri))
                            }.onFailure {
                                val fallbackUri = Uri.parse("geo:0,0?q=${Uri.encode(destinationAddress)}")
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, fallbackUri))
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Avvia con Google Maps") }
                }
                OutlinedButton(
                    onClick = { showSaveLocationForm = !showSaveLocationForm; saveLocationError = "" },
                    enabled = currentLocation != null,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Salva posizione GPS nell'archivio") }
                if (showSaveLocationForm) {
                    OutlinedTextField(
                        value = savedStreet,
                        onValueChange = { savedStreet = it },
                        label = { Text("Nome della strada") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = savedHouseNumber,
                        onValueChange = { savedHouseNumber = it },
                        label = { Text("Civico (facoltativo)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = savedMunicipality,
                        onValueChange = { savedMunicipality = it },
                        label = { Text("Comune") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (savedStreet.isBlank() || savedMunicipality.isBlank()) {
                                saveLocationError = "Inserisci almeno strada e comune."
                            } else {
                                currentLocation?.let { point ->
                                    onSaveCurrentLocation(point, savedStreet.trim(), savedHouseNumber.trim(), savedMunicipality.trim())
                                    showSaveLocationForm = false
                                    savedStreet = ""
                                    savedHouseNumber = ""
                                    savedMunicipality = ""
                                    saveLocationError = "Posizione salvata nell'archivio."
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Salva indirizzo e coordinate") }
                    if (saveLocationError.isNotBlank()) Text(saveLocationError, style = MaterialTheme.typography.bodySmall, color = if (saveLocationError.startsWith("Posizione")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                }
                Text(
                    "Quando Google non trova un indirizzo, RuralRoute prova anche OpenStreetMap/Nominatim. Dati cartografici © OpenStreetMap contributors.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Il percorso viene aggiornato periodicamente usando la posizione GPS. Tieni il telefono fissato in sicurezza e rispetta la segnaletica.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(onClick = onDelivered) { Text(if (isReturnToStart) "Fine navigazione" else "Segna come consegnato") }
        },
        dismissButton = {
            Row {
                OutlinedButton(onClick = {
                    lastRouteRequest = 0L
                    recalcTrigger += 1
                    route = null
                }) { Text("Ricalcola") }
                OutlinedButton(onClick = onDismiss) { Text("Chiudi") }
            }
        }
    )
}
