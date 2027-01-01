package com.example.ruralroute.app.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.location.Location
import android.location.Geocoder
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.ruralroute.app.data.DeliveryRouteEntity
import com.example.ruralroute.app.data.PriorityCircleEntity
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import com.example.ruralroute.app.AddressViewModel
import com.example.ruralroute.app.RouteViewModel
import com.example.ruralroute.app.data.AddressEntity
import com.example.ruralroute.app.data.RouteStopEntity
import com.example.ruralroute.app.data.OsrmClient
import com.google.android.libraries.places.api.model.AutocompletePrediction
import com.google.android.libraries.places.api.model.AutocompleteSessionToken
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.FindAutocompletePredictionsRequest
import com.google.android.libraries.places.api.net.PlacesClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.util.Locale

private val DarkRouteMapStyle = MapStyleOptions(
    """[
      {"elementType":"geometry","stylers":[{"color":"#20252b"}]},
      {"elementType":"labels.text.fill","stylers":[{"color":"#aeb8c4"}]},
      {"elementType":"labels.text.stroke","stylers":[{"color":"#20252b"}]},
      {"featureType":"administrative","elementType":"geometry.stroke","stylers":[{"color":"#3b434c"}]},
      {"featureType":"landscape","elementType":"geometry","stylers":[{"color":"#252b32"}]},
      {"featureType":"poi","elementType":"geometry","stylers":[{"color":"#2b323a"}]},
      {"featureType":"poi","elementType":"labels.text.fill","stylers":[{"color":"#9aa7b5"}]},
      {"featureType":"road","elementType":"geometry","stylers":[{"color":"#38414b"}]},
      {"featureType":"road","elementType":"geometry.stroke","stylers":[{"color":"#1c2228"}]},
      {"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#465361"}]},
      {"featureType":"transit","elementType":"geometry","stylers":[{"color":"#303841"}]},
      {"featureType":"water","elementType":"geometry","stylers":[{"color":"#111a24"}]}
    ]"""
)

private fun numberedStopMarkerIcon(number: Int, delivered: Boolean): BitmapDescriptor {
    val size = 96
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (delivered) android.graphics.Color.DKGRAY else android.graphics.Color.rgb(21, 101, 192)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(size / 2f, size / 2f, 42f, paint)
    paint.color = android.graphics.Color.WHITE
    paint.textSize = if (number >= 100) 28f else 36f
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textAlign = Paint.Align.CENTER
    val baseline = size / 2f - (paint.ascent() + paint.descent()) / 2f
    canvas.drawText(number.toString(), size / 2f, baseline, paint)
    return BitmapDescriptorFactory.fromBitmap(bitmap)
}

private fun normalizeAddressPart(value: String): String {
    val normalized = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
    return normalized.replace(
        Regex("^(via|viale|piazza|piazzale|corso|vico|strada|contrada|localita)\\s+"),
        ""
    ).trim()
}

private fun sameStreet(first: String, second: String): Boolean {
    val a = normalizeAddressPart(first)
    val b = normalizeAddressPart(second)
    return a.isNotBlank() && b.isNotBlank() &&
        (a == b || a.startsWith("$b ") || b.startsWith("$a "))
}

private data class ParsedAddress(
    val street: String,
    val houseNumber: String,
    val municipality: String
)

private fun parseAddress(raw: String): ParsedAddress {
    val parts = raw.split(',').map { it.trim() }.filter { it.isNotBlank() }
    var first = parts.firstOrNull().orEmpty()
    var municipality = parts.getOrNull(1).orEmpty()

    // Supporta anche la dettatura "Via Roma, 12, Alife".
    if (parts.size >= 3 && parts[1].matches(Regex("\\d+[a-zA-Z]?(?:/\\w+)?"))) {
        first = "$first ${parts[1]}"
        municipality = parts[2]
    }

    // Supporta la dettatura senza virgole: "Via Chianca 5 Teverola".
    if (municipality.isBlank()) {
        val freeForm = Regex("^(.*?\\s+\\d+[a-zA-Z]?(?:/\\w+)?)\\s+(.+)$").find(first)
        if (freeForm != null) {
            first = freeForm.groupValues[1].trim()
            municipality = freeForm.groupValues[2].trim()
        }
    }

    val numberMatch = Regex("\\s+(\\d+[a-zA-Z]?(?:/\\w+)?)$").find(first)
    val number = numberMatch?.groupValues?.get(1).orEmpty()
    val street = if (numberMatch != null) {
        first.substring(0, numberMatch.range.first).trim()
    } else {
        first.trim()
    }

    return ParsedAddress(street, number, municipality)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteScreen(
    addressViewModel: AddressViewModel,
    routeViewModel: RouteViewModel,
    placesClient: PlacesClient?,
    avoidTollsSetting: Boolean,
    onBack: () -> Unit
) {
    val routes by routeViewModel.routes.collectAsState()
    val addresses by addressViewModel.addresses.collectAsState()
    val activeRouteId = routeViewModel.activeRouteId
    var routeName by remember { mutableStateOf("") }
    var isPriorityEditorOpen by remember { mutableStateOf(false) }
    var isNavigationActive by remember { mutableStateOf(false) }
    var routePendingDeletion by remember { mutableStateOf<DeliveryRouteEntity?>(null) }
    var returnToStopsAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    Scaffold(
        topBar = {
            if (!isNavigationActive) TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.primary
                ),
                title = {
                    Text(
                        when {
                            activeRouteId == null -> "I miei giri"
                            isPriorityEditorOpen -> "Cerchi di priorità"
                            else -> "Inserimento fermate"
                        }
                    )
                },
                navigationIcon = {
                    TextButton(onClick = {
                        if (isPriorityEditorOpen) {
                            isPriorityEditorOpen = false
                        } else if (activeRouteId != null) {
                            returnToStopsAction?.invoke() ?: routeViewModel.closeRoute()
                        } else {
                            onBack()
                        }
                    }) { Text("Indietro") }
                }
            )
        }
    ) { padding ->
        if (activeRouteId == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)
            ) {
                OutlinedTextField(
                    value = routeName,
                    onValueChange = { routeName = it },
                    label = { Text("Nome del giro") },
                    placeholder = { Text("Es. Giro 6 dicembre") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { routeViewModel.createRoute(routeName, avoidTollsSetting); routeName = "" },
                    enabled = routeName.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Crea nuovo giro") }
                Spacer(Modifier.height(20.dp))
                Text("Giri salvati", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                if (routes.isEmpty()) {
                    Text("Non hai ancora creato nessun giro.")
                } else {
                    LazyColumn {
                        items(routes, key = { it.id }) { route ->
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f).clickable { routeViewModel.openRoute(route.id) }
                                            .padding(vertical = 4.dp)
                                    ) {
                                        Text(route.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            if (route.isConfirmed) "Percorso confermato"
                                            else if (route.isOptimized) "Percorso ottimizzato"
                                            else "Da completare"
                                        )
                                    }
                                    TextButton(onClick = { routePendingDeletion = route }) {
                                        Text("Elimina", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
                routePendingDeletion?.let { routeToDelete ->
                    AlertDialog(
                        onDismissRequest = { routePendingDeletion = null },
                        title = { Text("Eliminare il giro?") },
                        text = { Text("Il giro «${routeToDelete.name}» e tutte le sue fermate e i cerchi di priorità verranno eliminati. L'archivio permanente non verrà modificato.") },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    routeViewModel.deleteRoute(routeToDelete)
                                    routePendingDeletion = null
                                }
                            ) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
                        },
                        dismissButton = {
                            TextButton(onClick = { routePendingDeletion = null }) { Text("Annulla") }
                        }
                    )
                }
            }
        } else {
            RouteStopsContent(
                routeId = activeRouteId,
                addressViewModel = addressViewModel,
                routeViewModel = routeViewModel,
                addresses = addresses,
                placesClient = placesClient,
                avoidTollsSetting = avoidTollsSetting,
                showPriorityEditor = isPriorityEditorOpen,
                onPriorityEditorChange = { isPriorityEditorOpen = it },
                onNavigationVisibilityChanged = { isNavigationActive = it },
                onRegisterReturnToStops = { action -> returnToStopsAction = action },
                modifier = Modifier.fillMaxSize().then(
                    if (isNavigationActive) Modifier else Modifier.padding(padding)
                )
            )
        }
    }
}

@Composable
private fun RouteStopsContent(
    routeId: Long,
    addressViewModel: AddressViewModel,
    routeViewModel: RouteViewModel,
    addresses: List<AddressEntity>,
    placesClient: PlacesClient?,
    avoidTollsSetting: Boolean,
    showPriorityEditor: Boolean,
    onPriorityEditorChange: (Boolean) -> Unit,
    onNavigationVisibilityChanged: (Boolean) -> Unit,
    onRegisterReturnToStops: ((() -> Unit) -> Unit),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }
    val stops by routeViewModel.getStops(routeId).collectAsState(initial = emptyList())
    val priorityCircles by routeViewModel.getCircles(routeId).collectAsState(initial = emptyList())
    val route = routeViewModel.activeRoute
    var pdfExportMessage by remember { mutableStateOf("") }
    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                pdfExportMessage = "Calcolo distanza e durata stradale..."
                try {
                    val orderedStops = stops.sortedBy { it.navigationNumber ?: it.insertionNumber }
                    val startLat = route?.startLatitude
                    val startLon = route?.startLongitude
                    val allHaveCoordinates = startLat != null && startLon != null &&
                        orderedStops.all { it.latitude != null && it.longitude != null }
                    val routeStats = if (allHaveCoordinates && orderedStops.isNotEmpty()) {
                        val points = buildList {
                            add(LatLng(startLat!!, startLon!!))
                            orderedStops.forEach { add(LatLng(it.latitude!!, it.longitude!!)) }
                            add(LatLng(startLat, startLon))
                        }
                        runCatching { OsrmClient.routeSequence(points, route?.avoidTolls ?: avoidTollsSetting) }.getOrNull()
                    } else null
                    withContext(Dispatchers.IO) {
                        writeRoutePdf(
                            context = context,
                            uri = uri,
                            routeName = route?.name ?: "Giro",
                            stops = orderedStops,
                            startLatitude = startLat,
                            startLongitude = startLon,
                            routeDistanceMeters = routeStats?.first,
                            routeDurationSeconds = routeStats?.second
                        )
                    }
                    pdfExportMessage = if (routeStats != null) {
                        "PDF salvato con distanza e durata stradale."
                    } else {
                        "PDF salvato. Distanza e durata non calcolate: verifica le coordinate delle fermate."
                    }
                } catch (error: Exception) {
                    pdfExportMessage = "Impossibile salvare il PDF: ${error.localizedMessage ?: "errore"}"
                }
            }
        }
    }

    var addressInput by remember { mutableStateOf("") }
    var isFullScreenSearch by remember { mutableStateOf(false) }
    var isSheetExpanded by remember { mutableStateOf(false) }
    var mapPaneWeight by remember { mutableFloatStateOf(0.42f) }

    val returnToStops = {
        focusManager.clearFocus()
        isFullScreenSearch = false
        isSheetExpanded = true
    }
    SideEffect { onRegisterReturnToStops(returnToStops) }

    BackHandler {
        if (isFullScreenSearch) {
            returnToStops()
        } else if (showPriorityEditor) {
            onPriorityEditorChange(false)
        } else {
            routeViewModel.closeRoute()
        }
    }
    var isAddingPriorityCircle by remember { mutableStateOf(false) }
    var showPriorityMenu by remember { mutableStateOf(false) }
    var priorityCircleRadius by remember { mutableFloatStateOf(500f) }
    var notes by remember { mutableStateOf("") }
    var packageCount by remember { mutableStateOf("1") }
    var selectedAddressId by remember { mutableStateOf<Long?>(null) }
    var selectedStopId by remember { mutableStateOf<Long?>(null) }
    var message by remember { mutableStateOf("") }
    var googlePredictions by remember { mutableStateOf<List<AutocompletePrediction>>(emptyList()) }
    var isGoogleSearching by remember { mutableStateOf(false) }
    var requestSequence by remember { mutableIntStateOf(0) }
    var sessionToken by remember { mutableStateOf(AutocompleteSessionToken.newInstance()) }
    var stopInDetails by remember { mutableStateOf<RouteStopEntity?>(null) }
    var integratedNavigationStop by remember { mutableStateOf<RouteStopEntity?>(null) }
    var officialNavigationStop by remember { mutableStateOf<RouteStopEntity?>(null) }
    var temporaryReturnStop by remember { mutableStateOf<RouteStopEntity?>(null) }
    var locallyDeliveredStopIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var integratedNavigationToStart by remember { mutableStateOf(false) }
    var isOptimizingRoute by remember { mutableStateOf(false) }
    var optimizationMessage by remember { mutableStateOf("") }
    val fusedLocationClient = remember {
        LocationServices.getFusedLocationProviderClient(context)
    }
    var gpsMessage by remember { mutableStateOf("") }

    SideEffect {
        onNavigationVisibilityChanged(integratedNavigationStop != null || integratedNavigationToStart)
    }

    LaunchedEffect(isFullScreenSearch) {
        if (isFullScreenSearch) searchFocusRequester.requestFocus()
    }

    fun readCurrentLocation() {
        try {
            fusedLocationClient.getCurrentLocation(
                Priority.PRIORITY_HIGH_ACCURACY,
                CancellationTokenSource().token
            ).addOnSuccessListener { location: Location? ->
                if (location != null) {
                    routeViewModel.setStartLocation(location.latitude, location.longitude)
                    gpsMessage = "Partenza impostata automaticamente dalla posizione GPS."
                } else {
                    fusedLocationClient.lastLocation
                        .addOnSuccessListener { last ->
                            if (last != null) {
                                routeViewModel.setStartLocation(last.latitude, last.longitude)
                                gpsMessage = "Partenza impostata dall'ultima posizione GPS disponibile."
                            } else {
                                gpsMessage = "Posizione GPS non disponibile. Verifica che il GPS sia attivo."
                            }
                        }
                        .addOnFailureListener {
                            gpsMessage = "Impossibile leggere la posizione GPS."
                        }
                }
            }.addOnFailureListener {
                gpsMessage = "Errore durante la lettura della posizione GPS."
            }
        } catch (_: SecurityException) {
            gpsMessage = "Permesso GPS non disponibile."
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (
            permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            readCurrentLocation()
        } else {
            gpsMessage = "Per impostare automaticamente la partenza, autorizza la posizione."
        }
    }

    fun requestGps() {
        val fineGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted || coarseGranted) {
            readCurrentLocation()
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(routeId, route?.startLatitude, route?.startLongitude) {
        if (route?.startLatitude == null || route.startLongitude == null) {
            requestGps()
        }
    }

    val parsed = remember(addressInput) { parseAddress(addressInput) }

    fun clearFields() {
        addressInput = ""
        notes = ""
        packageCount = "1"
        selectedAddressId = null
        selectedStopId = null
        googlePredictions = emptyList()
    }

    fun selectStopForPackageUpdate(stop: RouteStopEntity) {
        focusManager.clearFocus()
        isFullScreenSearch = false
        isSheetExpanded = true
        stopInDetails = stop
        selectedStopId = null
        selectedAddressId = stop.addressId
        message = "Dettaglio della fermata ${stop.insertionNumber}: modifica note e pacchi da qui."
    }

    fun addResolvedAddress(
        street: String,
        number: String,
        municipality: String,
        latitude: Double?,
        longitude: Double?,
        source: String
    ) {
        if (street.isBlank() || municipality.isBlank()) {
            message = "Indirizzo incompleto: inserisci almeno strada e comune. Il civico può essere assente."
            return
        }

        routeViewModel.findStop(street, number, municipality) { existing ->
            if (existing != null) {
                val resolvedExisting = if (existing.latitude == null && latitude != null && longitude != null) {
                    existing.copy(latitude = latitude, longitude = longitude).also(routeViewModel::updateStop)
                } else existing
                selectStopForPackageUpdate(resolvedExisting)
                message = if (resolvedExisting.latitude != null && existing.latitude == null) {
                    "Coordinate ${source} salvate nella fermata ${existing.insertionNumber}."
                } else {
                    "Questo civico è già presente: fermata ${existing.insertionNumber}. Puoi aggiornare il totale dei pacchi."
                }
            } else {
                routeViewModel.addStop(
                    addressId = null,
                    recipientName = "",
                    street = street,
                    houseNumber = number,
                    municipality = municipality,
                    latitude = latitude,
                    longitude = longitude,
                    notes = notes,
                    packageCount = packageCount.toIntOrNull()?.coerceAtLeast(1) ?: 1
                )
                message = "$source aggiunto al giro ✓"
                clearFields()
            }
        }
    }

    // Ricerca automatica Google: attende che l'utente finisca di digitare.
    LaunchedEffect(addressInput, placesClient) {
        val query = addressInput.trim()
        requestSequence += 1
        val thisRequest = requestSequence
        googlePredictions = emptyList()
        if (query.length < 3 || placesClient == null || selectedStopId != null) {
            isGoogleSearching = false
            return@LaunchedEffect
        }

        delay(500)
        isGoogleSearching = true
        val request = FindAutocompletePredictionsRequest.builder()
            .setQuery(query)
            .setCountries(listOf("IT"))
            .setRegionCode("IT")
            .setSessionToken(sessionToken)
            .build()

        placesClient.findAutocompletePredictions(request)
            .addOnSuccessListener { response ->
                if (thisRequest == requestSequence && addressInput.trim() == query) {
                    googlePredictions = response.autocompletePredictions.take(6)
                    isGoogleSearching = false
                }
            }
            .addOnFailureListener { error ->
                if (thisRequest == requestSequence) {
                    googlePredictions = emptyList()
                    isGoogleSearching = false
                    message = "Ricerca Google non disponibile: ${error.localizedMessage ?: "errore"}"
                }
            }
    }

    fun selectGooglePrediction(prediction: AutocompletePrediction) {
        val client = placesClient ?: return
        val tokenForSelection = sessionToken
        googlePredictions = emptyList()
        message = "Recupero i dettagli dell'indirizzo Google..."
        val fields = listOf(
            Place.Field.FORMATTED_ADDRESS,
            Place.Field.ADDRESS_COMPONENTS,
            Place.Field.LOCATION
        )
        val request = FetchPlaceRequest.builder(prediction.placeId, fields)
            .setSessionToken(tokenForSelection)
            .build()

        client.fetchPlace(request)
            .addOnSuccessListener { response ->
                val components = response.place.addressComponents?.asList().orEmpty()
                fun component(type: String): String =
                    components.firstOrNull { type in it.types }?.name.orEmpty()

                val googleStreet = component("route")
                val googleNumber = component("street_number")
                val googleMunicipality = component("locality")
                    .ifBlank { component("postal_town") }
                    .ifBlank { component("administrative_area_level_3") }
                    .ifBlank { component("administrative_area_level_2") }

                val typedAddress = parseAddress(addressInput)
                val predictionAddress = parseAddress(prediction.getFullText(null).toString())

                val street = googleStreet
                    .ifBlank { typedAddress.street }
                    .ifBlank { predictionAddress.street }
                val number = googleNumber
                    .ifBlank { typedAddress.houseNumber }
                    .ifBlank { predictionAddress.houseNumber }
                val municipality = googleMunicipality
                    .ifBlank { typedAddress.municipality }
                    .ifBlank { predictionAddress.municipality }

                val location = response.place.location
                val googleAddressIsPrecise =
                    googleStreet.isNotBlank() &&
                    googleNumber.isNotBlank() &&
                    googleMunicipality.isNotBlank()

                sessionToken = AutocompleteSessionToken.newInstance()

                if (street.isBlank() || municipality.isBlank()) {
                    message = "Google non ha trovato un indirizzo preciso. Puoi comunque aggiungere la fermata manualmente: controlla strada e comune nel campo."
                } else {
                    addressInput = listOf(street, number, municipality)
                        .filter { it.isNotBlank() }
                        .joinToString(" ")

                    addResolvedAddress(
                        street,
                        number,
                        municipality,
                        if (googleAddressIsPrecise) location?.latitude else null,
                        if (googleAddressIsPrecise) location?.longitude else null,
                        if (googleAddressIsPrecise) "Indirizzo Google" else "Indirizzo aggiunto (coordinate da verificare)"
                    )
                }
            }
            .addOnFailureListener { error ->
                message = "Errore nel recupero dei dettagli Google: ${error.localizedMessage ?: "errore sconosciuto"}"
            }
    }

    val archiveSuggestions = remember(addresses, parsed, addressInput) {
        if (addressInput.trim().length < 3) emptyList() else {
            addresses.map { address ->
                val streetMatch = sameStreet(parsed.street, address.street)
                val numberMatch = parsed.houseNumber.isNotBlank() &&
                    normalizeAddressPart(address.houseNumber.orEmpty()) == normalizeAddressPart(parsed.houseNumber)
                val municipalityMatch = parsed.municipality.isNotBlank() &&
                    normalizeAddressPart(address.municipality) == normalizeAddressPart(parsed.municipality)
                val score = when {
                    streetMatch && municipalityMatch && numberMatch -> 120
                    streetMatch && municipalityMatch -> 100
                    streetMatch && parsed.municipality.isBlank() && numberMatch -> 80
                    streetMatch && parsed.municipality.isBlank() -> 70
                    streetMatch -> 60
                    else -> 0
                }
                address to score
            }.filter { it.second > 0 }
                .sortedByDescending { it.second }
                .take(7)
                .map { it.first }
        }
    }

    val stopSuggestions = remember(stops, parsed, addressInput) {
        if (addressInput.trim().length < 3) emptyList() else {
            stops.map { stop ->
                val streetMatch = parsed.street.isNotBlank() &&
                    (stop.street.contains(parsed.street, true) || parsed.street.contains(stop.street, true))
                val numberMatch = parsed.houseNumber.isNotBlank() && stop.houseNumber.equals(parsed.houseNumber, true)
                val municipalityMatch = parsed.municipality.isBlank() || stop.municipality.contains(parsed.municipality, true)
                val score = when {
                    streetMatch && numberMatch && municipalityMatch -> 100
                    streetMatch && municipalityMatch -> 80
                    streetMatch -> 50
                    else -> 0
                }
                stop to score
            }.filter { it.second > 0 }
                .sortedByDescending { it.second }
                .take(5)
                .map { it.first }
        }
    }

    fun selectArchiveAddress(address: AddressEntity) {
        val typedStreet = parsed.street.trim()
        val typedNumber = parsed.houseNumber.trim()
        val typedMunicipality = parsed.municipality.trim()
        val streetMatches = typedStreet.isNotBlank() && sameStreet(typedStreet, address.street)
        val exactStreet = typedStreet.isNotBlank() &&
            normalizeAddressPart(typedStreet) == normalizeAddressPart(address.street)
        val exactNumber = typedNumber.isNotBlank() &&
            normalizeAddressPart(typedNumber) == normalizeAddressPart(address.houseNumber.orEmpty())
        val exactMunicipality = typedMunicipality.isNotBlank() &&
            normalizeAddressPart(typedMunicipality) == normalizeAddressPart(address.municipality)
        val municipalityMatches = typedMunicipality.isBlank() || exactMunicipality

        if (!streetMatches || !municipalityMatches) {
            message = "Per selezionare un indirizzo dell'archivio, controlla la via e il comune mostrati nel suggerimento."
            return
        }

        // Le coordinate salvate vengono riutilizzate soltanto se via, civico e comune sono esatti.
        val useArchivedCoordinates = exactStreet && exactNumber && exactMunicipality
        val stopStreet = if (useArchivedCoordinates) address.street else typedStreet
        val stopNumber = if (useArchivedCoordinates) address.houseNumber.orEmpty() else typedNumber
        val stopMunicipality = if (typedMunicipality.isBlank()) address.municipality else typedMunicipality
        val latitude = if (useArchivedCoordinates) address.latitude else null
        val longitude = if (useArchivedCoordinates) address.longitude else null

        routeViewModel.findStop(stopStreet, stopNumber, stopMunicipality) { existing ->
            if (existing != null) {
                selectStopForPackageUpdate(existing)
                message = "Fermata ${existing.insertionNumber} già presente. Puoi aggiornare il totale dei pacchi."
            } else {
                routeViewModel.addStop(
                    addressId = if (useArchivedCoordinates) address.id else null,
                    recipientName = "",
                    street = stopStreet,
                    houseNumber = stopNumber,
                    municipality = stopMunicipality,
                    latitude = latitude,
                    longitude = longitude,
                    notes = if (useArchivedCoordinates) address.notes else "",
                    packageCount = 1
                )
                message = if (useArchivedCoordinates) {
                    "Indirizzo dell'archivio aggiunto con le coordinate salvate."
                } else {
                    "Stessa via e comune trovati nell'archivio, ma civico diverso: aggiunto il civico digitato senza riutilizzare le coordinate."
                }
                clearFields()
            }
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenText = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spokenText.isNullOrBlank()) {
                addressInput = spokenText.trim()
                isFullScreenSearch = true
                selectedAddressId = null
                selectedStopId = null
                packageCount = "1"
                message = "Indirizzo dettato. Ricerca automatica in corso: controlla i risultati."
            }
        }
    }

    if (showPriorityEditor) {
        PriorityCircleEditor(
            routeId = routeId,
            route = route,
            stops = stops,
            routeViewModel = routeViewModel,
            modifier = modifier
        )
    } else {
        BoxWithConstraints(modifier = modifier) {
            val mapStart = if (route?.startLatitude != null && route.startLongitude != null) {
                LatLng(route.startLatitude, route.startLongitude)
            } else {
                stops.firstOrNull { it.latitude != null && it.longitude != null }?.let {
                    LatLng(it.latitude!!, it.longitude!!)
                } ?: LatLng(40.977, 14.230)
            }
            val routeMapCameraState = rememberCameraPositionState {
                position = CameraPosition.fromLatLngZoom(mapStart, 13f)
            }
            LaunchedEffect(route?.startLatitude, route?.startLongitude) {
                if (route?.startLatitude != null && route.startLongitude != null) {
                    routeMapCameraState.position = CameraPosition.fromLatLngZoom(
                        LatLng(route.startLatitude, route.startLongitude), 13f
                    )
                }
            }

            if (isFullScreenSearch) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(onClick = { requestGps() }) { Text("Imposta partenza GPS") }
                        if (gpsMessage.isNotBlank()) {
                            Text(gpsMessage, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                        }
                    }
                    OutlinedTextField(
                        value = addressInput,
                        onValueChange = {
                            addressInput = it
                            selectedAddressId = null
                            selectedStopId = null
                            message = ""
                        },
                        label = { Text("Cerca e aggiungi indirizzo") },
                        placeholder = { Text("Via, civico e comune") },
                        trailingIcon = {
                            IconButton(onClick = {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.ITALIAN.toLanguageTag())
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Detta via, numero civico e comune")
                                }
                                speechLauncher.launch(intent)
                            }) { Text("🎙") }
                        },
                        modifier = Modifier.fillMaxWidth().focusRequester(searchFocusRequester),
                        shape = RoundedCornerShape(18.dp),
                        singleLine = true
                    )
                    TextButton(onClick = {
                        focusManager.clearFocus()
                        isFullScreenSearch = false
                    }) { Text("← Torna alla mappa") }

                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        if (isGoogleSearching) {
                            item { Text("Ricerca automatica su Google Places…", style = MaterialTheme.typography.bodySmall) }
                        }
                        if (archiveSuggestions.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(8.dp))
                                Text("ARCHIVIO LOCALE", style = MaterialTheme.typography.labelLarge)
                            }
                            items(archiveSuggestions, key = { "archive-${it.id}" }) { address ->
                                Card(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    onClick = { selectArchiveAddress(address) }
                                ) {
                                    Column(Modifier.padding(10.dp)) {
                                        Text("${address.street} ${address.houseNumber.orEmpty()}", style = MaterialTheme.typography.titleSmall)
                                        Text(address.municipality, style = MaterialTheme.typography.bodySmall)
                                        Text(
                                            if (address.isGpsVerified) "Archivio · GPS verificato" else "Archivio · GPS non verificato",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                        if (googlePredictions.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(8.dp))
                                Text("RISULTATI GOOGLE", style = MaterialTheme.typography.labelLarge)
                            }
                            items(googlePredictions, key = { "google-${it.placeId}" }) { prediction ->
                                Card(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    onClick = { selectGooglePrediction(prediction) }
                                ) {
                                    Column(Modifier.padding(10.dp)) {
                                        Text(prediction.getPrimaryText(null).toString(), style = MaterialTheme.typography.titleSmall)
                                        Text(prediction.getSecondaryText(null).toString(), style = MaterialTheme.typography.bodySmall)
                                        Text("Google Places", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                        if (stopSuggestions.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(8.dp))
                                Text("GIÀ PRESENTI IN QUESTO GIRO", style = MaterialTheme.typography.labelLarge)
                            }
                            items(stopSuggestions, key = { "stop-${it.id}" }) { stop ->
                                Card(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    onClick = { selectStopForPackageUpdate(stop) }
                                ) {
                                    Column(Modifier.padding(10.dp)) {
                                        Text("Fermata ${stop.insertionNumber} · ${stop.street} ${stop.houseNumber}", style = MaterialTheme.typography.titleSmall)
                                        Text(stop.municipality, style = MaterialTheme.typography.bodySmall)
                                        Text("Seleziona per aggiornare il totale", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                        if (message.isNotBlank()) {
                            item { Text(message, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 6.dp)) }
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    // La barra resta in alto e la mappa inizia subito sotto.
                    OutlinedTextField(
                        value = addressInput,
                        onValueChange = {
                            addressInput = it
                            selectedAddressId = null
                            selectedStopId = null
                            message = ""
                        },
                        label = { Text("Cerca e aggiungi indirizzo") },
                        placeholder = { Text("Via, civico e comune") },
                        trailingIcon = {
                            IconButton(onClick = {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.ITALIAN.toLanguageTag())
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Detta via, numero civico e comune")
                                }
                                speechLauncher.launch(intent)
                            }) { Text("🎙") }
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp)
                            .onFocusChanged { focus -> if (focus.isFocused) isFullScreenSearch = true },
                        shape = RoundedCornerShape(18.dp),
                        singleLine = true
                    )

                    Box(Modifier.fillMaxWidth().weight(mapPaneWeight)) {
                        GoogleMap(
                            modifier = Modifier.fillMaxSize(),
                            cameraPositionState = routeMapCameraState,
                            properties = MapProperties(mapStyleOptions = if (isSystemInDarkTheme()) DarkRouteMapStyle else null),
                            onMapClick = { point ->
                                if (isAddingPriorityCircle) {
                                    val nextPriority = (priorityCircles.maxOfOrNull { it.priority } ?: 0) + 1
                                    routeViewModel.addCircle(
                                        PriorityCircleEntity(
                                            routeId = routeId,
                                            priority = nextPriority,
                                            centerLatitude = point.latitude,
                                            centerLongitude = point.longitude,
                                            radiusMeters = priorityCircleRadius.toDouble()
                                        )
                                    )
                                    isAddingPriorityCircle = false
                                    showPriorityMenu = false
                                    optimizationMessage = "Cerchio di priorità $nextPriority aggiunto."
                                }
                            },
                            onMapLongClick = { point ->
                                if (!isAddingPriorityCircle) {
                                    message = "Individuo l'indirizzo del punto selezionato…"
                                    coroutineScope.launch {
                                        val reverseAddress = withContext(Dispatchers.IO) {
                                            try {
                                                @Suppress("DEPRECATION")
                                                Geocoder(context, Locale.ITALY)
                                                    .getFromLocation(point.latitude, point.longitude, 1)
                                                    ?.firstOrNull()
                                            } catch (_: Exception) {
                                                null
                                            }
                                        }
                                        val street = reverseAddress?.thoroughfare
                                            ?: reverseAddress?.featureName
                                            ?: "Punto sulla mappa"
                                        val number = reverseAddress?.subThoroughfare.orEmpty()
                                        val municipality = reverseAddress?.locality
                                            ?: reverseAddress?.subAdminArea
                                            ?: reverseAddress?.adminArea
                                            ?: "Da identificare"
                                        routeViewModel.addStop(
                                            addressId = null,
                                            recipientName = "",
                                            street = street,
                                            houseNumber = number,
                                            municipality = municipality,
                                            latitude = point.latitude,
                                            longitude = point.longitude,
                                            notes = "",
                                            packageCount = 1
                                        )
                                        message = "Punto aggiunto al giro. Completa o correggi l'indirizzo e inserisci le note."
                                    }
                                }
                            }
                        ) {
                            priorityCircles.forEach { circle ->
                                Circle(
                                    center = LatLng(circle.centerLatitude, circle.centerLongitude),
                                    radius = circle.radiusMeters,
                                    strokeColor = Color(0xFF1565C0),
                                    fillColor = Color(0x331565C0),
                                    strokeWidth = 3f
                                )
                            }
                            stops.forEach { stop ->
                                if (stop.latitude != null && stop.longitude != null) {
                                    val stopNumber = stop.navigationNumber ?: stop.insertionNumber
                                    val markerIcon = remember(stop.id, stopNumber, stop.isDelivered) {
                                        numberedStopMarkerIcon(stopNumber, stop.isDelivered)
                                    }
                                    Marker(
                                        state = rememberUpdatedMarkerState(LatLng(stop.latitude, stop.longitude)),
                                        icon = markerIcon,
                                        title = "$stopNumber. ${stop.street} ${stop.houseNumber}"
                                    )
                                }
                            }
                            if (route?.startLatitude != null && route.startLongitude != null) {
                                Marker(
                                    state = rememberUpdatedMarkerState(LatLng(route.startLatitude, route.startLongitude)),
                                    title = "Partenza GPS"
                                )
                            }
                        }

                        SmallFloatingActionButton(
                            onClick = { showPriorityMenu = !showPriorityMenu },
                            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text("✎", fontSize = 14.sp, lineHeight = 12.sp)
                                Text("◯", fontSize = 10.sp, lineHeight = 9.sp)
                            }
                        }

                        if (showPriorityMenu) {
                            Surface(
                                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 54.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                                shape = MaterialTheme.shapes.medium,
                                shadowElevation = 5.dp
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Cerchi di priorità", style = MaterialTheme.typography.titleSmall)
                                    Text("Raggio: ${priorityCircleRadius.toInt()} m", style = MaterialTheme.typography.bodySmall)
                                    Slider(
                                        value = priorityCircleRadius,
                                        onValueChange = { priorityCircleRadius = it },
                                        valueRange = 100f..2000f
                                    )
                                    Button(
                                        onClick = {
                                            isAddingPriorityCircle = true
                                            optimizationMessage = "Tocca la mappa per posizionare il cerchio."
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Aggiungi cerchio") }
                                    OutlinedButton(
                                        onClick = {
                                            val latest = priorityCircles.maxByOrNull { it.priority }
                                            if (latest != null) {
                                                routeViewModel.deleteCircle(latest)
                                                optimizationMessage = "Cerchio di priorità ${latest.priority} rimosso."
                                            } else {
                                                optimizationMessage = "Non ci sono cerchi da rimuovere."
                                            }
                                        },
                                        enabled = priorityCircles.isNotEmpty(),
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Rimuovi ultimo cerchio") }
                                    TextButton(
                                        onClick = {
                                            showPriorityMenu = false
                                            isAddingPriorityCircle = false
                                        },
                                        modifier = Modifier.align(Alignment.End)
                                    ) { Text("Chiudi") }
                                }
                            }
                        }
                        if (isAddingPriorityCircle) {
                            Surface(
                                modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Text(
                                    "Tocca la mappa per posizionare il cerchio",
                                    modifier = Modifier.padding(8.dp),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().height(18.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .pointerInput(mapPaneWeight) {
                                detectVerticalDragGestures { _, dragAmount ->
                                    mapPaneWeight = (mapPaneWeight + dragAmount / size.height.toFloat())
                                        .coerceIn(0.22f, 0.78f)
                                }
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.width(58.dp).height(5.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(50)
                        ) {}
                    }

                    val officialNumber = officialNavigationStop?.let { it.navigationNumber ?: it.insertionNumber }
                    val skippedStops = if (officialNumber != null && temporaryReturnStop == null) {
                        stops.filter { stop ->
                            (stop.navigationNumber ?: stop.insertionNumber) < officialNumber &&
                                !stop.isDelivered && stop.id !in locallyDeliveredStopIds
                        }
                    } else emptyList()

                    Column(
                        Modifier.weight(1f - mapPaneWeight).fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                            .padding(top = 6.dp)
                    ) {
                        if (skippedStops.isNotEmpty()) {
                            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp)) {
                                Text(
                                    "⚠ Attenzione: ${skippedStops.size} fermate precedenti non risultano consegnate. Sono evidenziate in giallo.",
                                    color = Color(0xFFD69E00),
                                    modifier = Modifier.padding(8.dp),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            items(stops, key = { it.id }) { stop ->
                                val stopNumber = stop.navigationNumber ?: stop.insertionNumber
                                val isSkippedWarning = officialNumber != null &&
                                    stopNumber < officialNumber && !stop.isDelivered &&
                                    stop.id !in locallyDeliveredStopIds && temporaryReturnStop == null
                                StopRow(
                                    stop = stop,
                                    isSkippedWarning = isSkippedWarning,
                                    onClick = { stopInDetails = stop },
                                    onMarkDelivered = {
                                        if (!stop.isDelivered) {
                                            routeViewModel.updateStop(
                                                stop.copy(isDelivered = true, deliveryOutcome = "Consegnato"),
                                                invalidateOptimization = false
                                            )
                                            locallyDeliveredStopIds = locallyDeliveredStopIds + stop.id
                                        }
                                    }
                                )
                            }
                            if (route?.startLatitude != null && route.startLongitude != null) {
                                item(key = "route-start-return") {
                                    Card(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                            .clickable { integratedNavigationToStart = true },
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                                    ) {
                                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text("↩", color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.titleLarge)
                                            Spacer(Modifier.width(12.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text("Partenza · Rientro", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                                Text("Punto di partenza GPS · Fermata finale", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                            }
                                            Text("Avvia", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                            }
                        }
                        val deliveredCount = stops.count { it.isDelivered }
                        val remainingCount = stops.size - deliveredCount
                        val deliveryProgress = if (stops.isEmpty()) 0f else deliveredCount.toFloat() / stops.size.toFloat()
                        Text(
                            "Fermate: ${stops.size} · Consegnate: $deliveredCount · Da consegnare: $remainingCount",
                            modifier = Modifier.padding(horizontal = 10.dp),
                            style = MaterialTheme.typography.bodySmall
                        )
                        LinearProgressIndicator(
                            progress = { deliveryProgress },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {

                    val startLat = route?.startLatitude
                    val startLon = route?.startLongitude
                    if (startLat == null || startLon == null) {
                        optimizationMessage = "Acquisisco ora la posizione GPS: attendi la conferma e premi di nuovo Ottimizza percorso."
                        requestGps()
                    } else {
                        routeViewModel.resetOptimizationStatus()
                        coroutineScope.launch {
                            isOptimizingRoute = true
                            optimizationMessage = "Preparo le coordinate delle fermate…"
                            try {
                                val points = mutableListOf<Pair<Long, LatLng>>()
                                val missing = mutableListOf<String>()
                                for (stop in stops) {
                                    val point = if (stop.latitude != null && stop.longitude != null) {
                                        LatLng(stop.latitude, stop.longitude)
                                    } else {
                                        OsrmClient.geocode(
                                            context,
                                            "${stop.street} ${stop.houseNumber}, ${stop.municipality}, Italia"
                                        )
                                    }
                                    if (point == null) {
                                        missing += "${stop.street} ${stop.houseNumber}"
                                    } else {
                                        points += stop.id to point
                                        if (stop.latitude == null || stop.longitude == null) {
                                            routeViewModel.updateStop(
                                                stop.copy(latitude = point.latitude, longitude = point.longitude)
                                            )
                                        }
                                    }
                                }
                                if (missing.isNotEmpty()) {
                                    optimizationMessage = "Coordinate non trovate per ${missing.size} fermate: ${missing.take(3).joinToString()}. Correggi gli indirizzi prima di ottimizzare."
                                } else {
                                    optimizationMessage = "Ottimizzazione stradale in corso…"
                                    val remaining = points.toMutableList()
                                    val groups = mutableListOf<List<Pair<Long, LatLng>>>()
                                    for (circle in priorityCircles.sortedBy { it.priority }) {
                                        val inside = remaining.filter { (_, point) ->
                                            val distance = FloatArray(1)
                                            Location.distanceBetween(
                                                point.latitude, point.longitude,
                                                circle.centerLatitude, circle.centerLongitude,
                                                distance
                                            )
                                            distance[0] <= circle.radiusMeters
                                        }
                                        if (inside.isNotEmpty()) {
                                            groups += inside
                                            remaining.removeAll(inside.toSet())
                                        }
                                    }
                                    if (remaining.isNotEmpty()) groups += remaining

                                    var currentPoint = LatLng(startLat, startLon)
                                    val orderedIds = mutableListOf<Long>()
                                    var usedFallbackOptimization = false
                                    for ((groupIndex, group) in groups.withIndex()) {
                                        // L'ultima area deve terminare al deposito; le aree
                                        // intermedie puntano verso il punto più vicino dell'area successiva.
                                        val optimizationEndPoint = if (groupIndex == groups.lastIndex) {
                                            LatLng(startLat, startLon)
                                        } else {
                                            val nextGroup = groups[groupIndex + 1]
                                            nextGroup.minByOrNull { (_, point) ->
                                                val distance = FloatArray(1)
                                                Location.distanceBetween(
                                                    currentPoint.latitude, currentPoint.longitude,
                                                    point.latitude, point.longitude,
                                                    distance
                                                )
                                                distance[0]
                                            }?.second ?: LatLng(startLat, startLon)
                                        }
                                        val groupOrder = if (group.size > 1) {
                                            try {
                                                OsrmClient.optimizeByRoadMatrix(
                                                    currentPoint,
                                                    group,
                                                    avoidTollsSetting,
                                                    optimizationEndPoint
                                                )
                                            } catch (_: Exception) {
                                                // Se il servizio OSRM Trip non risponde o non riesce
                                                // a collegare tutti i punti, usa il punto più vicino
                                                // come scelta successiva, così il giro resta avviabile.
                                                usedFallbackOptimization = true
                                                val pending = group.toMutableList()
                                                val fallbackOrder = mutableListOf<Long>()
                                                var cursor = currentPoint
                                                while (pending.isNotEmpty()) {
                                                    val nearest = pending.minByOrNull { (_, point) ->
                                                        val distance = FloatArray(1)
                                                        Location.distanceBetween(
                                                            cursor.latitude, cursor.longitude,
                                                            point.latitude, point.longitude,
                                                            distance
                                                        )
                                                        distance[0]
                                                    } ?: break
                                                    fallbackOrder += nearest.first
                                                    cursor = nearest.second
                                                    pending.remove(nearest)
                                                }
                                                fallbackOrder
                                            }
                                        } else {
                                            listOf(group.first().first)
                                        }
                                        orderedIds += groupOrder
                                        val lastId = groupOrder.last()
                                        currentPoint = group.first { it.first == lastId }.second
                                        if (groupIndex < groups.lastIndex) delay(1100L)
                                    }
                                    routeViewModel.saveNavigationOrder(orderedIds)
                                    optimizationMessage = when {
                                        usedFallbackOptimization ->
                                            "Ordine calcolato con metodo alternativo: OSRM non ha completato l'ottimizzazione stradale."
                                        priorityCircles.isNotEmpty() ->
                                            "Percorso ottimizzato rispettando le aree prioritarie."
                                        else -> "Ordine delle fermate ottimizzato."
                                    }
                                }
                            } catch (exception: Exception) {
                                val errorMessage = exception.message ?: "errore del servizio stradale"
                                optimizationMessage = "Ottimizzazione non riuscita: $errorMessage"
                            } finally {
                                isOptimizingRoute = false
                            }
                        }
                    }
                
                                },
                                enabled = !isOptimizingRoute && stops.isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (isOptimizingRoute) "Calcolo percorso…" else "Ottimizza percorso")
                            }
                            OutlinedButton(
                                onClick = {
                                    val safeName = (route?.name ?: "Giro")
                                        .replace(Regex("[^A-Za-z0-9._-]+"), "_")
                                        .trim('_')
                                        .ifBlank { "Giro" }
                                    pdfLauncher.launch("${safeName}.pdf")
                                },
                                enabled = stops.isNotEmpty(),
                                modifier = Modifier.weight(0.85f)
                            ) { Text("PDF") }
                            val nextStop = stops.firstOrNull { !it.isDelivered && it.id !in locallyDeliveredStopIds }
                            Button(
                                onClick = {
                                    if (nextStop != null) {
                                        officialNavigationStop = nextStop
                                        temporaryReturnStop = null
                                        integratedNavigationStop = nextStop
                                    } else if (route?.startLatitude != null && route.startLongitude != null) {
                                        integratedNavigationToStart = true
                                    }
                                },
                                enabled = route?.isOptimized == true &&
                                    (nextStop != null || (route.startLatitude != null && route.startLongitude != null)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (nextStop != null) "Avvia navigazione" else "Rientra al deposito")
                            }
                        }
                        if (pdfExportMessage.isNotBlank()) {
                            Text(
                                pdfExportMessage,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (optimizationMessage.isNotBlank()) {
                            Text(
                                optimizationMessage,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }


    stopInDetails?.let { stop ->
        StopDetailsDialog(
            stop = stop,
            avoidTolls = avoidTollsSetting,
            canNavigate = route?.isOptimized == true,
            onDismiss = { stopInDetails = null },
            onStartIntegratedNavigation = {
                officialNavigationStop = stop
                temporaryReturnStop = null
                integratedNavigationStop = stop
                stopInDetails = null
            },
            onAutosaveNotes = { updated ->
                routeViewModel.updateStop(updated, invalidateOptimization = false)
            },
            onSave = { updated ->
                val onlyDeliveryStateChanged =
                    updated.copy(
                        isDelivered = stop.isDelivered,
                        deliveryOutcome = stop.deliveryOutcome
                    ) == stop
                routeViewModel.updateStop(updated, invalidateOptimization = !onlyDeliveryStateChanged)
                stopInDetails = null
            },
            onDelete = {
                routeViewModel.deleteStop(stop)
                stopInDetails = null
            }
        )
    }

    integratedNavigationStop?.let { target ->
        IntegratedNavigationDialog(
            destinationAddress = "${target.street} ${target.houseNumber}, ${target.municipality}, Italia",
            destinationLatitude = target.latitude,
            destinationLongitude = target.longitude,
            avoidTolls = avoidTollsSetting,
            progressNumber = target.navigationNumber ?: target.insertionNumber,
            totalStops = stops.size,
            nearbyStops = if (temporaryReturnStop == null) stops.filter {
                !it.isDelivered && it.id != target.id && it.id !in locallyDeliveredStopIds &&
                    it.latitude != null && it.longitude != null
            } else emptyList(),
            stops = stops,
            onNavigateToNearbyStop = { nearby ->
                if (temporaryReturnStop == null) temporaryReturnStop = target
                integratedNavigationStop = nearby
            },
            onSelectStop = { selected ->
                if (temporaryReturnStop == null && selected.id != target.id) {
                    temporaryReturnStop = target
                }
                integratedNavigationStop = selected
            },
            onNotDelivered = {
            routeViewModel.updateStop(
                target.copy(isDelivered = false, deliveryOutcome = "Non consegnato"),
                invalidateOptimization = false
            )
            temporaryReturnStop = null
            integratedNavigationStop = null
            officialNavigationStop = null
        },
        onDelivered = {
            routeViewModel.updateStop(
                target.copy(isDelivered = true, deliveryOutcome = "Consegnato"),
                invalidateOptimization = false
            )
            locallyDeliveredStopIds = locallyDeliveredStopIds + target.id
            temporaryReturnStop = null
            integratedNavigationStop = null
            officialNavigationStop = null
        },
        onDismiss = { integratedNavigationStop = null }
        )
    }

    if (integratedNavigationToStart && route?.startLatitude != null && route.startLongitude != null) {
        androidx.compose.runtime.key("return-to-start") {
        IntegratedNavigationDialog(
            destinationAddress = "Punto di partenza del giro",
            destinationLatitude = route.startLatitude,
            destinationLongitude = route.startLongitude,
            avoidTolls = avoidTollsSetting,
            isReturnToStart = true,
            stops = stops,
            onSelectStop = { selected ->
                integratedNavigationToStart = false
                integratedNavigationStop = selected
            },
            onDelivered = { integratedNavigationToStart = false },
            onDismiss = { integratedNavigationToStart = false }
        )
        }
    }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PriorityCircleEditor(
    routeId: Long,
    route: DeliveryRouteEntity?,
    stops: List<RouteStopEntity>,
    routeViewModel: RouteViewModel,
    modifier: Modifier = Modifier
) {
    val circles by routeViewModel.getCircles(routeId).collectAsState(initial = emptyList())
    var addingCircle by remember { mutableStateOf(false) }
    var radius by remember { mutableFloatStateOf(500f) }
    var message by remember { mutableStateOf("") }

    val initialPoint = when {
        route?.startLatitude != null && route.startLongitude != null ->
            LatLng(route.startLatitude, route.startLongitude)
        else -> stops.firstOrNull { it.latitude != null && it.longitude != null }?.let {
            LatLng(it.latitude!!, it.longitude!!)
        } ?: LatLng(40.977, 14.230)
    }
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(initialPoint, 13f)
    }

    Box(modifier = modifier.fillMaxSize()) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                properties = MapProperties(mapStyleOptions = if (isSystemInDarkTheme()) DarkRouteMapStyle else null),
                onMapClick = { point ->
                    if (addingCircle) {
                        val nextPriority = (circles.maxOfOrNull { it.priority } ?: 0) + 1
                        routeViewModel.addCircle(
                            PriorityCircleEntity(
                                routeId = routeId,
                                priority = nextPriority,
                                centerLatitude = point.latitude,
                                centerLongitude = point.longitude,
                                radiusMeters = radius.toDouble()
                            )
                        )
                        addingCircle = false
                        message = "Cerchio di priorità $nextPriority aggiunto."
                    }
                }
            ) {
                circles.forEach { circle ->
                    Circle(
                        center = LatLng(circle.centerLatitude, circle.centerLongitude),
                        radius = circle.radiusMeters,
                        strokeColor = Color(0xFF1565C0),
                        fillColor = Color(0x331565C0),
                        strokeWidth = 3f
                    )
                    Marker(
                        state = rememberUpdatedMarkerState(
                            position = LatLng(circle.centerLatitude, circle.centerLongitude)
                        ),
                        title = "Priorità ${circle.priority} · ${circle.radiusMeters.toInt()} m"
                    )
                }
                stops.forEach { stop ->
                    if (stop.latitude != null && stop.longitude != null) {
                        val stopNumber = stop.navigationNumber ?: stop.insertionNumber
                        val markerIcon = remember(stop.id, stopNumber, stop.isDelivered) {
                            numberedStopMarkerIcon(stopNumber, stop.isDelivered)
                        }
                        Marker(
                            state = rememberUpdatedMarkerState(
                                position = LatLng(stop.latitude, stop.longitude)
                            ),
                            icon = markerIcon,
                            title = "$stopNumber. ${stop.street} ${stop.houseNumber}"
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (message.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text(message, modifier = Modifier.padding(10.dp))
                    }
                }
                if (addingCircle) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text("Tocca la mappa per posizionare il nuovo cerchio.")
                            Text("Raggio: ${radius.toInt()} m", style = MaterialTheme.typography.bodySmall)
                            Slider(
                                value = radius,
                                onValueChange = { radius = it },
                                valueRange = 100f..2000f
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            addingCircle = !addingCircle
                            message = if (addingCircle) "Tocca la mappa per posizionare il nuovo cerchio." else ""
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(if (addingCircle) "Annulla +" else "+ Aggiungi") }
                    OutlinedButton(
                        onClick = {
                            val latest = circles.maxByOrNull { it.priority }
                            if (latest != null) {
                                routeViewModel.deleteCircle(latest)
                                message = "Cerchio di priorità ${latest.priority} rimosso."
                            } else {
                                message = "Non ci sono cerchi da rimuovere."
                            }
                        },
                        enabled = circles.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) { Text("− Rimuovi") }
                }
            }
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StopDetailsDialog(
    stop: RouteStopEntity,
    avoidTolls: Boolean,
    canNavigate: Boolean,
    onDismiss: () -> Unit,
    onStartIntegratedNavigation: () -> Unit,
    onAutosaveNotes: (RouteStopEntity) -> Unit,
    onSave: (RouteStopEntity) -> Unit,
    onDelete: () -> Unit
) {
    var street by remember(stop.id) { mutableStateOf(stop.street) }
    var number by remember(stop.id) { mutableStateOf(stop.houseNumber) }
    var municipality by remember(stop.id) { mutableStateOf(stop.municipality) }
    var notes by remember(stop.id) { mutableStateOf(stop.notes) }
    var count by remember(stop.id) { mutableStateOf(stop.packageCount.toString()) }
    val scroll = rememberScrollState()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fermata ${stop.insertionNumber}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    "Numero inserimento: ${stop.insertionNumber}" +
                        (stop.navigationNumber?.let { " · Numero navigazione: $it" } ?: " · Non ancora assegnata alla navigazione"),
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(street, { street = it }, label = { Text("Via / strada") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(
                    number,
                    { number = it.filter { char -> char.isDigit() || char.isLetter() || char == '/' } },
                    label = { Text("Numero civico") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(municipality, { municipality = it }, label = { Text("Comune") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text("$count pacchi", style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            notes,
                            { newNotes ->
                                notes = newNotes
                                onAutosaveNotes(stop.copy(notes = newNotes))
                            },
                            label = { Text("Note della fermata") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            count,
                            { count = it.filter(Char::isDigit) },
                            label = { Text("Numero pacchi") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                }

                if (canNavigate) {
                    Button(
                        onClick = onStartIntegratedNavigation,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Avvia navigazione") }
                }
                if (stop.latitude != null && stop.longitude != null) {
                    Text("Coordinate: ${stop.latitude}, ${stop.longitude}", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text("Questa fermata non ha ancora coordinate salvate.", style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        onSave(stop.copy(
                            isDelivered = true,
                            deliveryOutcome = "Consegnato"
                        ))
                    },
                    enabled = !stop.isDelivered,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (stop.isDelivered) "Già consegnato" else "Segna come consegnato")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val addressChanged = street.trim() != stop.street.trim() ||
                    number.trim() != stop.houseNumber.trim() ||
                    municipality.trim() != stop.municipality.trim()
                onSave(stop.copy(
                    recipientName = "",
                    street = street.trim(),
                    houseNumber = number.trim(),
                    municipality = municipality.trim(),
                    notes = notes,
                    packageCount = count.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                    addressId = if (addressChanged) null else stop.addressId,
                    latitude = if (addressChanged) null else stop.latitude,
                    longitude = if (addressChanged) null else stop.longitude,
                    isDelivered = stop.isDelivered,
                    deliveryOutcome = if (stop.isDelivered) "Consegnato" else ""
                ))
            }) { Text("Salva modifiche") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Elimina") }
                TextButton(onClick = onDismiss) { Text("Chiudi") }
            }
        }
    )
}

@Composable
private fun StopRow(
    stop: RouteStopEntity,
    isSkippedWarning: Boolean = false,
    onClick: () -> Unit,
    onMarkDelivered: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                stop.isDelivered -> MaterialTheme.colorScheme.surfaceVariant
                isSkippedWarning -> MaterialTheme.colorScheme.secondaryContainer
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (stop.isDelivered) 0.dp else 2.dp),
        onClick = onClick
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = onMarkDelivered,
                    enabled = !stop.isDelivered,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Text("${stop.navigationNumber ?: stop.insertionNumber}", style = MaterialTheme.typography.titleSmall)
                }
                Text("${stop.street} ${stop.houseNumber}", style = MaterialTheme.typography.titleSmall)
                if (isSkippedWarning) Text("⚠", color = Color(0xFFD69E00), style = MaterialTheme.typography.titleMedium)
            }
            if (isSkippedWarning) {
                Text("Fermata superata: da recuperare", color = Color(0xFFD69E00), style = MaterialTheme.typography.labelSmall)
            }
            Text(stop.municipality)
            if (stop.notes.isNotBlank()) Text("Note: ${stop.notes}", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Caricamento ${stop.insertionNumber}", style = MaterialTheme.typography.bodySmall)
                Text(
                    "Navigazione ${stop.navigationNumber ?: stop.insertionNumber}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSkippedWarning) Color(0xFFD69E00) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (stop.isDelivered) {
                Text("✓ Consegnato", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}


private fun writeRoutePdf(
    context: android.content.Context,
    uri: android.net.Uri,
    routeName: String,
    stops: List<RouteStopEntity>,
    startLatitude: Double?,
    startLongitude: Double?,
    routeDistanceMeters: Double?,
    routeDurationSeconds: Double?
) {
    val document = PdfDocument()
    val pageWidth = 595
    val pageHeight = 842
    val margin = 40f
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 19f
    }
    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.5f }
    val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f }
    val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 11f
    }
    val date = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.ITALY)
        .format(java.util.Date())
    val durationText = routeDurationSeconds?.let { seconds ->
        val totalMinutes = (seconds / 60.0).toInt()
        "${totalMinutes / 60} h ${totalMinutes % 60} min"
    } ?: "non disponibile"
    val distanceText = routeDistanceMeters?.let { "%.1f km".format(java.util.Locale.ITALY, it / 1000.0) }
        ?: "non disponibile"

    var pageNumber = 0
    var page: PdfDocument.Page? = null
    var canvas: android.graphics.Canvas? = null
    var y = 0f

    fun startPage() {
        pageNumber++
        val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        page = document.startPage(info)
        canvas = page!!.canvas
        y = 42f
        canvas!!.drawText(routeName, margin, y, titlePaint)
        y += 20f
        canvas!!.drawText("Esportato il $date", margin, y, smallPaint)
        y += 16f
        val startText = if (startLatitude != null && startLongitude != null) {
            "Partenza/rientro GPS: %.6f, %.6f".format(java.util.Locale.US, startLatitude, startLongitude)
        } else "Partenza/rientro GPS: non registrato"
        canvas!!.drawText(startText, margin, y, smallPaint)
        y += 16f
        canvas!!.drawText("Distanza stradale stimata: $distanceText", margin, y, headingPaint)
        y += 15f
        canvas!!.drawText("Tempo di guida stimato: $durationText", margin, y, headingPaint)
        y += 15f
        val coordinateCount = stops.count { it.latitude != null && it.longitude != null }
        canvas!!.drawText("Fermate: ${stops.size} · Coordinate disponibili: $coordinateCount/${stops.size}", margin, y, smallPaint)
        y += 17f
        canvas!!.drawLine(margin, y, pageWidth - margin, y, bodyPaint)
        y += 18f
        canvas!!.drawText("FERMATE DEL GIRO", margin, y, headingPaint)
        y += 18f
    }

    fun finishPage() {
        page?.let { document.finishPage(it) }
        page = null
        canvas = null
    }

    try {
        startPage()
        stops.forEach { stop ->
            if (y > pageHeight - 92f) {
                finishPage()
                startPage()
            }
            val number = stop.navigationNumber ?: stop.insertionNumber
            val addressLine = "$number. ${stop.street} ${stop.houseNumber}".trim()
            canvas!!.drawText(addressLine.take(92), margin, y, headingPaint)
            y += 14f
            canvas!!.drawText(
                "${stop.municipality} · ${stop.packageCount} pacchi · " +
                    if (stop.isDelivered) "CONSEGNATO" else "DA CONSEGNARE",
                margin + 10f, y, bodyPaint
            )
            y += 13f
            val coordinates = if (stop.latitude != null && stop.longitude != null) {
                "GPS: %.6f, %.6f".format(java.util.Locale.US, stop.latitude, stop.longitude)
            } else "GPS: coordinate non disponibili"
            canvas!!.drawText(coordinates, margin + 10f, y, smallPaint)
            y += 12f
            if (stop.notes.isNotBlank()) {
                canvas!!.drawText("Note: ${stop.notes.replace(Regex("\\s+"), " ").take(105)}", margin + 10f, y, smallPaint)
                y += 13f
            }
            y += 5f
            canvas!!.drawLine(margin, y, pageWidth - margin, y, bodyPaint.apply { alpha = 70 })
            bodyPaint.alpha = 255
            y += 10f
        }
        finishPage()
        context.contentResolver.openOutputStream(uri)?.use { output ->
            document.writeTo(output)
        } ?: throw IllegalStateException("Impossibile aprire il file di destinazione.")
    } finally {
        document.close()
    }
}
