
package com.example.ruralroute.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ruralroute.app.AddressViewModel
import com.example.ruralroute.app.data.AddressEntity
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import kotlinx.coroutines.launch

@Composable
fun MapTestScreen(
    onBack: () -> Unit,
    viewModel: AddressViewModel,
    addressToUpdate: AddressEntity? = null,
    onAddressLocationUpdated: () -> Unit = {},
    onLocationPicked: ((Double, Double, Float?) -> Unit)? = null
) {
    val context = LocalContext.current

    BackHandler(onBack = onBack)

    val fusedLocationClient = remember {
        LocationServices.getFusedLocationProviderClient(context)
    }

    val scope = rememberCoroutineScope()

    var selectedLocation by remember(addressToUpdate?.id) {
        mutableStateOf(
            if (addressToUpdate?.latitude != null &&
                addressToUpdate.longitude != null
            ) {
                LatLng(
                    addressToUpdate.latitude,
                    addressToUpdate.longitude
                )
            } else {
                null
            }
        )
    }

    var accuracy by remember { mutableStateOf<Float?>(null) }
    var locationChanged by remember { mutableStateOf(false) }
    var confirmed by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var showAddressForm by remember { mutableStateOf(false) }

    var street by remember { mutableStateOf("") }
    var houseNumber by remember { mutableStateOf("") }
    var municipality by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf("") }

    val initialPosition = selectedLocation ?: LatLng(40.977, 14.230)

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(
            initialPosition,
            if (addressToUpdate != null) 18f else 13f
        )
    }

    fun getCurrentLocation() {
        try {
            fusedLocationClient.getCurrentLocation(
                Priority.PRIORITY_HIGH_ACCURACY,
                CancellationTokenSource().token
            ).addOnSuccessListener { location: Location? ->
                if (location != null) {
                    val point = LatLng(
                        location.latitude,
                        location.longitude
                    )

                    selectedLocation = point
                    accuracy = location.accuracy
                    locationChanged = true
                    confirmed = false
                    message = "Nuova posizione GPS rilevata"

                    scope.launch {
                        cameraPositionState.animate(
                            CameraUpdateFactory.newLatLngZoom(point, 18f)
                        )
                    }
                } else {
                    message = "Posizione non disponibile. Riprova tra qualche secondo."
                }
            }.addOnFailureListener {
                message = "Errore durante il rilevamento GPS."
            }
        } catch (e: SecurityException) {
            message = "Permesso di localizzazione non disponibile."
        }
    }

    val locationPermissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->
            val granted =
                permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                        permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

            if (granted) {
                getCurrentLocation()
            } else {
                message = "Devi autorizzare la localizzazione per usare il GPS."
            }
        }

    fun requestLocation() {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted || coarseGranted) {
            getCurrentLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(addressToUpdate?.id) {
        if (addressToUpdate == null) {
            val fineGranted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val coarseGranted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (fineGranted || coarseGranted) getCurrentLocation()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {

        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            onMapClick = { location ->
                selectedLocation = location
                accuracy = null
                locationChanged = true
                confirmed = false
                message = "Nuovo punto selezionato manualmente"
            }
        ) {
            selectedLocation?.let { location ->
                Marker(
                    state = rememberUpdatedMarkerState(position = location),
                    title = if (addressToUpdate != null)
                        addressToUpdate.recipientName
                    else
                        "Posizione selezionata"
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = onBack) {
                Text("Indietro")
            }

            Button(onClick = { requestLocation() }) {
                Text("La mia posizione")
            }
        }

        Card(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .heightIn(max = 330.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    if (addressToUpdate != null)
                        "Posizione dell'indirizzo"
                    else
                        "Posizione selezionata",
                    style = MaterialTheme.typography.titleMedium
                )

                if (addressToUpdate != null) {
                    Text(addressToUpdate.recipientName)
                    Text(
                        "${addressToUpdate.street}, " +
                                "${addressToUpdate.houseNumber ?: "Senza civico"}"
                    )
                    Text(addressToUpdate.municipality)
                }

                if (selectedLocation == null) {
                    Text("Tocca la mappa oppure usa il GPS")
                } else {
                    Text("Latitudine: ${selectedLocation!!.latitude}")
                    Text("Longitudine: ${selectedLocation!!.longitude}")

                    accuracy?.let {
                        Text("Precisione GPS: ${it.toInt()} metri")
                    }

                    if (addressToUpdate == null && onLocationPicked != null) {
                        Button(
                            onClick = {
                                onLocationPicked(
                                    selectedLocation!!.latitude,
                                    selectedLocation!!.longitude,
                                    accuracy
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Usa questa posizione")
                        }
                    } else if (addressToUpdate == null) {
                        Button(
                            onClick = {
                                showAddressForm = true
                                confirmed = false
                                formError = ""
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Conferma posizione")
                        }
                    } else if (locationChanged) {
                        Button(
                            onClick = {
                                val updatedAddress = addressToUpdate.copy(
                                    latitude = selectedLocation!!.latitude,
                                    longitude = selectedLocation!!.longitude,
                                    isGpsVerified = accuracy != null,
                                    gpsAccuracyMeters = accuracy?.toDouble(),
                                    lastVisit = System.currentTimeMillis()
                                )

                                viewModel.updateAddress(updatedAddress)
                                confirmed = true
                                message = "Posizione aggiornata nell'archivio."
                                onAddressLocationUpdated()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Salva nuova posizione")
                        }
                    } else {
                        Text("Posizione attualmente salvata")
                        Text(
                            "Seleziona un nuovo punto o usa il GPS per aggiornarla."
                        )
                    }
                }

                if (confirmed) {
                    Text(
                        "Operazione completata!",
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (message.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(message)
                }
            }
        }
    }

    if (showAddressForm && selectedLocation != null) {
        AlertDialog(
            onDismissRequest = {
                showAddressForm = false
            },
            title = {
                Text("Nuovo indirizzo")
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 450.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = street,
                            onValueChange = { street = it },
                            label = { Text("Via") },
                            singleLine = true,
                            modifier = Modifier.weight(0.68f)
                        )
                        OutlinedTextField(
                            value = houseNumber,
                            onValueChange = { houseNumber = it.filter { char -> char.isDigit() || char.isLetter() || char == '/' } },
                            label = { Text("Civico") },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                            ),
                            modifier = Modifier.weight(0.32f)
                        )
                    }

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
                        label = { Text("Note (facoltative)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )

                    if (formError.isNotBlank()) {
                        Text(
                            formError,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (
                            street.isBlank() ||
                            municipality.isBlank()
                        ) {
                            formError =
                                "Compila indirizzo e comune."
                        } else {
                            val address = AddressEntity(
                                recipientName = "",
                                street = street.trim(),
                                houseNumber = houseNumber.trim().ifBlank { null },
                                municipality = municipality.trim(),
                                latitude = selectedLocation!!.latitude,
                                longitude = selectedLocation!!.longitude,
                                notes = notes.trim(),
                                isGpsVerified = accuracy != null,
                                gpsAccuracyMeters = accuracy?.toDouble(),
                                lastVisit = System.currentTimeMillis()
                            )

                            viewModel.insertAddress(address)

                            showAddressForm = false
                            confirmed = true
                            message = "Indirizzo salvato nell'archivio."

                            street = ""
                            houseNumber = ""
                            municipality = ""
                            notes = ""
                        }
                    }
                ) {
                    Text("Salva indirizzo")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAddressForm = false
                    }
                ) {
                    Text("Annulla")
                }
            }
        )
    }
}
