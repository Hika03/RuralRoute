package com.example.ruralroute.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.location.Location
import android.os.Looper
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ruralroute.app.data.OsrmClient
import com.example.ruralroute.app.data.RouteStopEntity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.navigation.AudioGuidanceSettings
import com.google.android.libraries.navigation.NavigationApi
import com.google.android.libraries.navigation.NavigationView
import com.google.android.libraries.navigation.Navigator
import com.google.android.libraries.navigation.RoutingOptions
import com.google.android.libraries.navigation.Waypoint
import java.util.Locale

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
    val activity = remember(context) { context.findActivity() }
    val fusedClient = remember { LocationServices.getFusedLocationProviderClient(context) }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    var currentLocation by remember { mutableStateOf<LatLng?>(null) }
    var destination by remember(destinationLatitude, destinationLongitude) {
        mutableStateOf(
            if (destinationLatitude != null && destinationLongitude != null)
                LatLng(destinationLatitude, destinationLongitude) else null
        )
    }
    var error by remember { mutableStateOf("") }
    var showSaveLocationForm by remember { mutableStateOf(false) }
    var savedStreet by remember { mutableStateOf("") }
    var savedHouseNumber by remember { mutableStateOf("") }
    var savedMunicipality by remember { mutableStateOf("") }
    var saveLocationError by remember { mutableStateOf("") }
    var nearbyAlertedId by remember { mutableStateOf<Long?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasLocationPermission = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (!hasLocationPermission) {
            error = "Per usare Google Navigation devi autorizzare la posizione."
        }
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

    LaunchedEffect(destinationAddress, destinationLatitude, destinationLongitude) {
        if (destination == null) {
            error = "Individuazione delle coordinate della destinazione…"
            val found = OsrmClient.geocode(context, destinationAddress)
            if (found != null) {
                destination = found
                error = ""
            } else {
                error = "Non riesco a localizzare questo indirizzo. Apri la fermata e verifica via, civico e comune."
            }
        }
    }

    val nearbyCandidate = remember(currentLocation, nearbyStops) {
        val current = currentLocation
        if (current == null) null else nearbyStops
            .asSequence()
            .filter { it.latitude != null && it.longitude != null }
            .map { stop ->
                val result = FloatArray(1)
                Location.distanceBetween(
                    current.latitude, current.longitude,
                    stop.latitude!!, stop.longitude!!, result
                )
                stop to result[0]
            }
            .filter { it.second in 1f..400f }
            .minByOrNull { it.second }
    }

    LaunchedEffect(nearbyCandidate?.first?.id) {
        val stop = nearbyCandidate?.first ?: return@LaunchedEffect
        if (nearbyAlertedId != stop.id) nearbyAlertedId = stop.id
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (isReturnToStart) "Rientro al punto di partenza" else "Google Navigation")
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
                modifier = Modifier.fillMaxWidth().heightIn(max = 680.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(destinationAddress, style = MaterialTheme.typography.titleSmall)
                if (activity == null) {
                    Text("Impossibile inizializzare Google Navigation: Activity non disponibile.", color = MaterialTheme.colorScheme.error)
                } else if (!hasLocationPermission) {
                    Text("Autorizza la posizione per avviare la navigazione.")
                } else if (destination == null) {
                    Text(error.ifBlank { "Attendo le coordinate della destinazione…" })
                } else {
                    NavigationSdkMap(
                        activity = activity,
                        destination = destination!!,
                        destinationTitle = destinationAddress,
                        avoidTolls = avoidTolls,
                        onError = { error = it },
                        onStarted = { error = "" }
                    )
                }

                if (error.isNotBlank()) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                nearbyCandidate?.let { (stop, distance) ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Consegna nelle vicinanze", style = MaterialTheme.typography.titleSmall)
                            Text("${stop.street} ${stop.houseNumber}, ${stop.municipality} · ${distance.toInt()} m in linea d'aria")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onNavigateToNearbyStop(stop) }) { Text("Vai a questa") }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        if (currentLocation == null) {
                            error = "Attendo ancora una posizione GPS valida."
                        } else {
                            showSaveLocationForm = true
                            saveLocationError = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = hasLocationPermission
                ) { Text("Salva posizione GPS attuale nell'archivio") }

                Button(onClick = onDelivered, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isReturnToStart) "Fine giro" else "Consegnato")
                }
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text("Chiudi navigazione")
                }
            }
        },
        confirmButton = {},
        dismissButton = {}
    )

    if (showSaveLocationForm && currentLocation != null) {
        AlertDialog(
            onDismissRequest = { showSaveLocationForm = false },
            title = { Text("Salva posizione nell'archivio") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = savedStreet,
                        onValueChange = { savedStreet = it },
                        label = { Text("Via / strada") },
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
                    if (saveLocationError.isNotBlank()) {
                        Text(saveLocationError, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (savedStreet.isBlank() || savedMunicipality.isBlank()) {
                        saveLocationError = "Inserisci almeno via e comune."
                    } else {
                        onSaveCurrentLocation(
                            currentLocation!!,
                            savedStreet.trim(),
                            savedHouseNumber.trim(),
                            savedMunicipality.trim()
                        )
                        savedStreet = ""
                        savedHouseNumber = ""
                        savedMunicipality = ""
                        showSaveLocationForm = false
                    }
                }) { Text("Salva") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showSaveLocationForm = false }) { Text("Annulla") }
            }
        )
    }
}

@Composable
private fun NavigationSdkMap(
    activity: Activity,
    destination: LatLng,
    destinationTitle: String,
    avoidTolls: Boolean,
    onError: (String) -> Unit,
    onStarted: () -> Unit
) {
    var navigationView by remember { mutableStateOf<NavigationView?>(null) }

    // Le istanze rilasciate non devono mai ricevere nuovamente eventi del lifecycle.
    val destroyedViews = remember {
        java.util.Collections.newSetFromMap(
            java.util.IdentityHashMap<NavigationView, Boolean>()
        )
    }

    AndroidView(
        modifier = Modifier.fillMaxWidth().height(430.dp),
        factory = { viewContext ->
            NavigationView(viewContext).also { view ->
                view.onCreate(null)
                navigationView = view
            }
        },
        update = { },
        onRelease = { view ->
            if (destroyedViews.add(view)) {
                view.onDestroy()
            }
        }
    )

    DisposableEffect(activity, navigationView) {
        val lifecycleOwner = activity as? LifecycleOwner
        val view = navigationView
        if (view == null || destroyedViews.contains(view)) {
            onDispose { }
        } else {
            var started = false
            var resumed = false
            val observer = LifecycleEventObserver { _, event ->
                // Android può riprodurre gli eventi correnti quando si aggiunge
                // un observer: non inoltrarli mai a una NavigationView già rilasciata.
                if (destroyedViews.contains(view)) {
                    return@LifecycleEventObserver
                }
                when (event) {
                    Lifecycle.Event.ON_START -> {
                        if (!started) {
                            view.onStart()
                            started = true
                        }
                    }
                    Lifecycle.Event.ON_RESUME -> {
                        if (!started) {
                            view.onStart()
                            started = true
                        }
                        if (!resumed) {
                            view.onResume()
                            resumed = true
                        }
                    }
                    Lifecycle.Event.ON_PAUSE -> {
                        if (resumed) {
                            view.onPause()
                            resumed = false
                        }
                    }
                    Lifecycle.Event.ON_STOP -> {
                        if (resumed) {
                            view.onPause()
                            resumed = false
                        }
                        if (started) {
                            view.onStop()
                            started = false
                        }
                    }
                    Lifecycle.Event.ON_DESTROY -> {
                        if (resumed) {
                            view.onPause()
                            resumed = false
                        }
                        if (started) {
                            view.onStop()
                            started = false
                        }
                        if (destroyedViews.add(view)) {
                            view.onDestroy()
                        }
                    }
                    else -> Unit
                }
            }
            lifecycleOwner?.lifecycle?.addObserver(observer)
            onDispose {
                lifecycleOwner?.lifecycle?.removeObserver(observer)
                if (!destroyedViews.contains(view)) {
                    if (resumed) view.onPause()
                    if (started) view.onStop()
                }
                // onDestroy viene gestito da AndroidView.onRelease (oppure ON_DESTROY),
                // non qui: l'effetto può essere ricreato mentre la View è ancora in uso.
            }
        }
    }

    DisposableEffect(activity, navigationView, destination.latitude, destination.longitude, avoidTolls) {
        var disposed = false
        var activeNavigator: Navigator? = null
        if (navigationView == null) {
            // L'AndroidView sta completando la creazione del NavigationView.
        } else {
            NavigationApi.getNavigator(
                activity,
                object : NavigationApi.NavigatorListener {
                    override fun onNavigatorReady(navigator: Navigator) {
                        if (disposed) {
                            navigator.stopGuidance()
                            navigator.clearDestinations()
                            return
                        }
                        activeNavigator = navigator
                        val waypoint = Waypoint.builder()
                            .setLatLng(destination.latitude, destination.longitude)
                            .setTitle(destinationTitle)
                            .setVehicleStopover(true)
                            .build()
                        val routingOptions = RoutingOptions()
                            .travelMode(RoutingOptions.TravelMode.DRIVING)
                            .avoidTolls(avoidTolls)

                        navigator.setDestination(waypoint, routingOptions)
                            .setOnResultListener { status ->
                                if (disposed) return@setOnResultListener
                                if (status == Navigator.RouteStatus.OK) {
                                    val audioSettings = AudioGuidanceSettings.builder()
                                        .setGuidanceMode(AudioGuidanceSettings.GuidanceMode.VOICE_ALERTS_AND_GUIDANCE)
                                        .build()
                                    navigator.setAudioGuidanceSettings(audioSettings)
                                    navigationView?.getMapAsync { map ->
                                        map.followMyLocation(com.google.android.gms.maps.GoogleMap.CameraPerspective.TILTED)
                                    }
                                    navigator.startGuidance()
                                    onStarted()
                                } else {
                                    onError("Google Navigation non ha trovato il percorso: $status")
                                }
                            }
                    }

                    override fun onError(errorCode: Int) {
                        if (!disposed) {
                            onError(
                                when (errorCode) {
                                    NavigationApi.ErrorCode.NOT_AUTHORIZED ->
                                        "Chiave API non autorizzata per Google Navigation SDK. Controlla l'abilitazione del servizio nel progetto Google Cloud."
                                    NavigationApi.ErrorCode.TERMS_NOT_ACCEPTED ->
                                        "È necessario accettare le condizioni di Google Navigation."
                                    NavigationApi.ErrorCode.NETWORK_ERROR ->
                                        "Errore di rete durante l'inizializzazione di Google Navigation."
                                    NavigationApi.ErrorCode.LOCATION_PERMISSION_MISSING ->
                                        "Google Navigation non dispone del permesso di localizzazione."
                                    else -> "Errore Google Navigation SDK: $errorCode"
                                }
                            )
                        }
                    }
                }
            )
        }

        onDispose {
            disposed = true
            activeNavigator?.stopGuidance()
            activeNavigator?.clearDestinations()
            activeNavigator?.cleanup()
        }
    }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
