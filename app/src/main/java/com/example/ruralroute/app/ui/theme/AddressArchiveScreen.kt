package com.example.ruralroute.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ruralroute.app.AddressViewModel
import com.example.ruralroute.app.data.AddressEntity
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource

data class AddressDraft(
    val street: String = "",
    val houseNumber: String = "",
    val municipality: String = "",
    val notes: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddressArchiveScreen(
    viewModel: AddressViewModel,
    onBack: () -> Unit,
    onShowOnMap: (AddressEntity) -> Unit,
    onNavigate: (AddressEntity) -> Unit,
    onChooseLocationOnMap: (AddressDraft) -> Unit,
    initialDraft: AddressDraft? = null,
    initialLatitude: Double? = null,
    initialLongitude: Double? = null,
    initialAccuracy: Double? = null,
    openNewAddressDialog: Boolean = false,
    onLocationSelectionConsumed: () -> Unit = {}
) {
    val addresses by viewModel.addresses.collectAsState()

    var search by remember { mutableStateOf("") }
    var showDialog by remember { mutableStateOf(openNewAddressDialog) }
    var selectedAddress by remember { mutableStateOf<AddressEntity?>(null) }
    var addressToDelete by remember { mutableStateOf<AddressEntity?>(null) }

    val filteredAddresses = addresses.filter {
        it.street.contains(search, ignoreCase = true) ||
            it.houseNumber.orEmpty().contains(search, ignoreCase = true) ||
            it.municipality.contains(search, ignoreCase = true) ||
            it.notes.contains(search, ignoreCase = true)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Archivio indirizzi") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("Indietro") }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showDialog = true }) { Text("+") }
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Cerca via, civico, comune o note") },
                singleLine = true
            )

            Spacer(Modifier.height(16.dp))

            if (filteredAddresses.isEmpty()) {
                Text(if (search.isEmpty()) "Nessun indirizzo salvato." else "Nessun risultato trovato.")
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filteredAddresses, key = { it.id }) { address ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth()
                                    .clickable { selectedAddress = address }
                                    .padding(16.dp)
                            ) {
                                Text(
                                    "${address.street}, ${address.houseNumber ?: "Senza civico"}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(address.municipality, style = MaterialTheme.typography.bodyMedium)
                                if (address.notes.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text("Note: ${address.notes}")
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    when {
                                        address.latitude == null || address.longitude == null ->
                                            "Coordinate non disponibili"
                                        address.isGpsVerified ->
                                            "✓ GPS rilevato · precisione ${address.gpsAccuracyMeters?.let { "${it.toInt()} m" } ?: "non registrata"}"
                                        else -> "Coordinate inserite manualmente"
                                    },
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = { onShowOnMap(address) }) {
                                        Text("Mappa")
                                    }
                                    TextButton(onClick = { onNavigate(address) }) {
                                        Text("Naviga")
                                    }
                                    TextButton(onClick = { addressToDelete = address }) {
                                        Text("Elimina", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                                Text(
                                    "Tocca la scheda per modificare",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        NewAddressDialog(
            initialLatitude = initialLatitude,
            initialLongitude = initialLongitude,
            initialAccuracy = initialAccuracy,
            onDismiss = {
                showDialog = false
                onLocationSelectionConsumed()
            },
            onLocationSelectionConsumed = onLocationSelectionConsumed,
            onChooseLocationOnMap = { draft ->
                showDialog = false
                onChooseLocationOnMap(draft)
            },
            initialDraft = initialDraft,
            onSave = {
                viewModel.insertAddress(it)
                showDialog = false
                onLocationSelectionConsumed()
            }
        )
    }

    selectedAddress?.let { address ->
        EditAddressDialog(
            address = address,
            onDismiss = { selectedAddress = null },
            onSave = {
                viewModel.updateAddress(it)
                selectedAddress = null
            }
        )
    }

    addressToDelete?.let { address ->
        AlertDialog(
            onDismissRequest = { addressToDelete = null },
            title = { Text("Eliminare indirizzo?") },
            text = { Text("Vuoi rimuovere ${address.street} ${address.houseNumber.orEmpty()} dall'archivio? La rimozione verrà sincronizzata anche sull'altro telefono.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAddress(address)
                    addressToDelete = null
                }) {
                    Text("Elimina", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { addressToDelete = null }) { Text("Annulla") }
            }
        )
    }
}

@Composable
private fun EditAddressDialog(
    address: AddressEntity,
    onDismiss: () -> Unit,
    onSave: (AddressEntity) -> Unit
) {
    var street by remember(address.id) { mutableStateOf(address.street) }
    var houseNumber by remember(address.id) { mutableStateOf(address.houseNumber ?: "") }
    var municipality by remember(address.id) { mutableStateOf(address.municipality) }
    var notes by remember(address.id) { mutableStateOf(address.notes) }
    var latitude by remember(address.id) { mutableStateOf(address.latitude?.toString().orEmpty()) }
    var longitude by remember(address.id) { mutableStateOf(address.longitude?.toString().orEmpty()) }
    var gpsVerified by remember(address.id) { mutableStateOf(address.isGpsVerified) }
    var gpsAccuracy by remember(address.id) { mutableStateOf(address.gpsAccuracyMeters) }
    var validationError by remember(address.id) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Modifica indirizzo") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StreetAndNumberFields(
                    street = street,
                    onStreetChange = { street = it },
                    number = houseNumber,
                    onNumberChange = { houseNumber = it }
                )
                OutlinedTextField(
                    value = municipality,
                    onValueChange = { municipality = it },
                    label = { Text("Comune") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Note") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                HorizontalDivider()
                Text("Coordinate GPS", style = MaterialTheme.typography.titleSmall)
                GpsCoordinateEditor(
                    latitude = latitude,
                    longitude = longitude,
                    onLatitudeChange = {
                        latitude = it
                        gpsVerified = false
                        gpsAccuracy = null
                    },
                    onLongitudeChange = {
                        longitude = it
                        gpsVerified = false
                        gpsAccuracy = null
                    },
                    onGpsResult = { lat, lng, accuracy ->
                        latitude = lat.toString()
                        longitude = lng.toString()
                        gpsVerified = true
                        gpsAccuracy = accuracy.toDouble()
                    },
                    savedAccuracy = gpsAccuracy
                )
                if (validationError.isNotBlank()) {
                    Text(validationError, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val lat = latitude.toCoordinateOrNull()
                val lng = longitude.toCoordinateOrNull()
                when {
                    street.isBlank() || municipality.isBlank() ->
                        validationError = "Inserisci almeno via e comune."
                    (latitude.isNotBlank() && lat == null) ||
                        (longitude.isNotBlank() && lng == null) ->
                        validationError = "Le coordinate non sono valide."
                    (lat == null) != (lng == null) ->
                        validationError = "Inserisci entrambe le coordinate oppure lasciale vuote."
                    else -> onSave(address.copy(
                        street = street.trim(),
                        houseNumber = houseNumber.trim().ifBlank { null },
                        municipality = municipality.trim(),
                        notes = notes.trim(),
                        latitude = lat,
                        longitude = lng,
                        isGpsVerified = gpsVerified && lat != null && lng != null,
                        gpsAccuracyMeters = if (gpsVerified) gpsAccuracy else null
                    ))
                }
            }) { Text("Salva modifiche") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annulla") }
        }
    )
}

@Composable
private fun NewAddressDialog(
    initialLatitude: Double?,
    initialLongitude: Double?,
    initialAccuracy: Double?,
    onDismiss: () -> Unit,
    onLocationSelectionConsumed: () -> Unit,
    onChooseLocationOnMap: (AddressDraft) -> Unit,
    initialDraft: AddressDraft?,
    onSave: (AddressEntity) -> Unit
) {
    var street by remember(initialDraft) { mutableStateOf(initialDraft?.street.orEmpty()) }
    var houseNumber by remember(initialDraft) { mutableStateOf(initialDraft?.houseNumber.orEmpty()) }
    var municipality by remember(initialDraft) { mutableStateOf(initialDraft?.municipality.orEmpty()) }
    var notes by remember(initialDraft) { mutableStateOf(initialDraft?.notes.orEmpty()) }
    var latitude by remember { mutableStateOf(initialLatitude?.toString().orEmpty()) }
    var longitude by remember { mutableStateOf(initialLongitude?.toString().orEmpty()) }
    var gpsVerified by remember { mutableStateOf(false) }
    var gpsAccuracy by remember { mutableStateOf(initialAccuracy) }
    var validationError by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuovo indirizzo") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StreetAndNumberFields(
                    street = street,
                    onStreetChange = { street = it },
                    number = houseNumber,
                    onNumberChange = { houseNumber = it }
                )
                OutlinedTextField(
                    value = municipality,
                    onValueChange = { municipality = it },
                    label = { Text("Comune") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Note") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                HorizontalDivider()
                Text("Coordinate GPS", style = MaterialTheme.typography.titleSmall)
                OutlinedButton(
                    onClick = {
                        onChooseLocationOnMap(
                            AddressDraft(street, houseNumber, municipality, notes)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Scegli posizione sulla mappa")
                }
                GpsCoordinateEditor(
                    latitude = latitude,
                    longitude = longitude,
                    onLatitudeChange = {
                        latitude = it
                        gpsVerified = false
                        gpsAccuracy = null
                    },
                    onLongitudeChange = {
                        longitude = it
                        gpsVerified = false
                        gpsAccuracy = null
                    },
                    onGpsResult = { lat, lng, accuracy ->
                        latitude = lat.toString()
                        longitude = lng.toString()
                        gpsVerified = true
                        gpsAccuracy = accuracy.toDouble()
                    },
                    savedAccuracy = gpsAccuracy
                )
                Text(
                    "Puoi salvare l'indirizzo anche senza coordinate. In seguito potrai aggiungere la posizione dalla mappa.",
                    style = MaterialTheme.typography.bodySmall
                )
                if (validationError.isNotBlank()) {
                    Text(validationError, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val lat = latitude.toCoordinateOrNull()
                val lng = longitude.toCoordinateOrNull()
                when {
                    street.isBlank() || municipality.isBlank() ->
                        validationError = "Inserisci almeno via e comune."
                    (latitude.isNotBlank() && lat == null) ||
                        (longitude.isNotBlank() && lng == null) ->
                        validationError = "Le coordinate non sono valide."
                    (lat == null) != (lng == null) ->
                        validationError = "Inserisci entrambe le coordinate oppure lasciale vuote."
                    else -> onSave(AddressEntity(
                        recipientName = "",
                        street = street.trim(),
                        houseNumber = houseNumber.trim().ifBlank { null },
                        municipality = municipality.trim(),
                        latitude = lat,
                        longitude = lng,
                        notes = notes.trim(),
                        isGpsVerified = gpsVerified && lat != null && lng != null,
                        gpsAccuracyMeters = if (gpsVerified) gpsAccuracy else null
                    ))
                }
            }) { Text("Salva") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annulla") }
        }
    )
}

@Composable
private fun StreetAndNumberFields(
    street: String,
    onStreetChange: (String) -> Unit,
    number: String,
    onNumberChange: (String) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = street,
            onValueChange = onStreetChange,
            label = { Text("Via") },
            singleLine = true,
            modifier = Modifier.weight(0.68f)
        )
        OutlinedTextField(
            value = number,
            onValueChange = { onNumberChange(it.filter { char -> char.isDigit() || char.isLetter() || char == '/' }) },
            label = { Text("Civico") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(0.32f)
        )
    }
}

@Composable
private fun GpsCoordinateEditor(
    latitude: String,
    longitude: String,
    onLatitudeChange: (String) -> Unit,
    onLongitudeChange: (String) -> Unit,
    onGpsResult: (Double, Double, Float) -> Unit,
    savedAccuracy: Double?
) {
    val context = LocalContext.current
    val fusedLocationClient = remember {
        LocationServices.getFusedLocationProviderClient(context)
    }
    var isLoading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    var bestLocation by remember { mutableStateOf<Location?>(null) }

    fun acceptLocation(location: Location?) {
        if (location == null) {
            isLoading = false
            message = "GPS non disponibile. Puoi inserire le coordinate manualmente o salvare senza posizione."
            return
        }
        val ageMillis = (android.os.SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000
        if (ageMillis > 45_000L) {
            isLoading = false
            message = "La posizione disponibile è troppo vecchia (${ageMillis / 1000}s). Attendi un nuovo rilevamento GPS o scegli il punto sulla mappa."
            return
        }
        onGpsResult(location.latitude, location.longitude, location.accuracy)
        isLoading = false
        message = if (location.accuracy <= 20f) {
            "Posizione acquisita con precisione ${location.accuracy.toInt()} m."
        } else {
            "Posizione acquisita, ma precisione ${location.accuracy.toInt()} m: per un civico preciso, verifica il punto sulla mappa."
        }
    }

    fun readCurrentLocation(attempt: Int = 0) {
        if (attempt == 0) {
            isLoading = true
            bestLocation = null
            message = "Ricerca GPS ad alta precisione (più rilevamenti)..."
        }
        try {
            fusedLocationClient.getCurrentLocation(
                Priority.PRIORITY_HIGH_ACCURACY,
                CancellationTokenSource().token
            ).addOnSuccessListener { location ->
                val candidate = location
                if (candidate != null && (bestLocation == null || candidate.accuracy < bestLocation!!.accuracy)) {
                    bestLocation = candidate
                }
                val best = bestLocation
                if (best != null && best.accuracy <= 20f) {
                    acceptLocation(best)
                } else if (attempt < 2) {
                    readCurrentLocation(attempt + 1)
                } else if (best != null) {
                    acceptLocation(best)
                } else {
                    fusedLocationClient.lastLocation
                        .addOnSuccessListener { last -> acceptLocation(last) }
                        .addOnFailureListener {
                            isLoading = false
                            message = "Non riesco a recuperare la posizione. Inserisci le coordinate manualmente o scegli il punto sulla mappa."
                        }
                }
            }.addOnFailureListener {
                if (attempt < 2) {
                    readCurrentLocation(attempt + 1)
                } else {
                    val best = bestLocation
                    if (best != null) acceptLocation(best) else {
                        fusedLocationClient.lastLocation
                            .addOnSuccessListener { last -> acceptLocation(last) }
                            .addOnFailureListener {
                                isLoading = false
                                message = "GPS non disponibile. Inserisci le coordinate manualmente o scegli il punto sulla mappa."
                            }
                    }
                }
            }
        } catch (_: SecurityException) {
            isLoading = false
            message = "Permesso GPS non disponibile."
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
            isLoading = false
            message = "Autorizza la posizione oppure inserisci le coordinate manualmente."
        }
    }

    Button(
        onClick = {
            val fineGranted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val coarseGranted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

            if (fineGranted || coarseGranted) {
                readCurrentLocation()
            } else {
                isLoading = true
                permissionLauncher.launch(arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ))
            }
        },
        enabled = !isLoading,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp
            )
            Spacer(Modifier.width(8.dp))
            Text("Ricerca posizione...")
        } else {
            Text("Usa posizione attuale")
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = latitude,
            onValueChange = { onLatitudeChange(it.replace(',', '.').filter { c -> c.isDigit() || c == '-' || c == '.' }) },
            label = { Text("Latitudine") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = longitude,
            onValueChange = { onLongitudeChange(it.replace(',', '.').filter { c -> c.isDigit() || c == '-' || c == '.' }) },
            label = { Text("Longitudine") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f)
        )
    }

    if (savedAccuracy != null) {
        Text("Precisione GPS: ${savedAccuracy.toInt()} metri", style = MaterialTheme.typography.bodySmall)
    }
    if (message.isNotBlank()) {
        Text(message, style = MaterialTheme.typography.bodySmall)
    }
}

private fun String.toCoordinateOrNull(): Double? =
    trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

