
package com.example.ruralroute.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ruralroute.app.AddressViewModel
import com.example.ruralroute.app.data.AddressEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddressArchiveScreen(
    viewModel: AddressViewModel,
    onBack: () -> Unit,
    onShowOnMap: (AddressEntity) -> Unit
) {
    val addresses by viewModel.addresses.collectAsState()

    var search by remember { mutableStateOf("") }
    var showDialog by remember { mutableStateOf(false) }
    var selectedAddress by remember { mutableStateOf<AddressEntity?>(null) }
    var addressToDelete by remember { mutableStateOf<AddressEntity?>(null) }

    val filteredAddresses = addresses.filter {
        it.recipientName.contains(search, ignoreCase = true) ||
                it.street.contains(search, ignoreCase = true) ||
                it.municipality.contains(search, ignoreCase = true)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Archivio indirizzi") },
                navigationIcon = {
                    TextButton(onClick = onBack) {
                        Text("Indietro")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showDialog = true }) {
                Text("+")
            }
        }
    ) { padding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Cerca destinatario, via o comune") },
                singleLine = true
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (filteredAddresses.isEmpty()) {
                Text(
                    if (search.isEmpty())
                        "Nessun indirizzo salvato."
                    else
                        "Nessun risultato trovato."
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredAddresses, key = { it.id }) { address ->
                        Card(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedAddress = address
                                    }
                                    .padding(16.dp)
                            ) {
                                Text(
                                    address.recipientName,
                                    style = MaterialTheme.typography.titleMedium
                                )

                                Text(
                                    "${address.street}, ${address.houseNumber ?: "Senza civico"}"
                                )

                                Text(
                                    address.municipality,
                                    style = MaterialTheme.typography.bodyMedium
                                )

                                if (address.notes.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text("Note: ${address.notes}")
                                }

                                Spacer(Modifier.height(6.dp))

                                Text(
                                    when {
                                        address.latitude == null ||
                                                address.longitude == null ->
                                            "Posizione GPS non disponibile"

                                        address.isGpsVerified ->
                                            "✓ Posizione GPS verificata"

                                        else ->
                                            "Posizione inserita manualmente"
                                    },
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelMedium
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = {
                                            onShowOnMap(address)
                                        },
                                        enabled = address.latitude != null &&
                                                address.longitude != null
                                    ) {
                                        Text("Mappa")
                                    }

                                    TextButton(
                                        onClick = {
                                            addressToDelete = address
                                        }
                                    ) {
                                        Text(
                                            "Elimina",
                                            color = MaterialTheme.colorScheme.error
                                        )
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
            onDismiss = { showDialog = false },
            onSave = {
                viewModel.insertAddress(it)
                showDialog = false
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
            text = {
                Text(
                    "Vuoi eliminare definitivamente l'indirizzo di ${address.recipientName}?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAddress(address)
                        addressToDelete = null
                    }
                ) {
                    Text(
                        "Elimina",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { addressToDelete = null }) {
                    Text("Annulla")
                }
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
    var recipient by remember(address.id) {
        mutableStateOf(address.recipientName)
    }
    var street by remember(address.id) {
        mutableStateOf(address.street)
    }
    var houseNumber by remember(address.id) {
        mutableStateOf(address.houseNumber ?: "")
    }
    var municipality by remember(address.id) {
        mutableStateOf(address.municipality)
    }
    var notes by remember(address.id) {
        mutableStateOf(address.notes)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Modifica indirizzo") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = recipient,
                    onValueChange = { recipient = it },
                    label = { Text("Destinatario") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = street,
                    onValueChange = { street = it },
                    label = { Text("Via") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = houseNumber,
                    onValueChange = { houseNumber = it },
                    label = { Text("Civico") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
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

                Text("Coordinate GPS")

                if (address.latitude != null && address.longitude != null) {
                    Text("Latitudine: ${address.latitude}")
                    Text("Longitudine: ${address.longitude}")
                    Text(
                        if (address.isGpsVerified)
                            "Posizione rilevata tramite GPS"
                        else
                            "Posizione selezionata manualmente"
                    )
                } else {
                    Text("Nessuna coordinata GPS salvata.")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (
                        recipient.isNotBlank() &&
                        street.isNotBlank() &&
                        municipality.isNotBlank()
                    ) {
                        onSave(
                            address.copy(
                                recipientName = recipient.trim(),
                                street = street.trim(),
                                houseNumber = houseNumber.trim().ifBlank { null },
                                municipality = municipality.trim(),
                                notes = notes.trim()
                            )
                        )
                    }
                },
                enabled = recipient.isNotBlank() &&
                        street.isNotBlank() &&
                        municipality.isNotBlank()
            ) {
                Text("Salva modifiche")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annulla")
            }
        }
    )
}

@Composable
private fun NewAddressDialog(
    onDismiss: () -> Unit,
    onSave: (AddressEntity) -> Unit
) {
    var recipient by remember { mutableStateOf("") }
    var street by remember { mutableStateOf("") }
    var houseNumber by remember { mutableStateOf("") }
    var municipality by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuovo indirizzo") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 450.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = recipient,
                    onValueChange = { recipient = it },
                    label = { Text("Destinatario") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = street,
                    onValueChange = { street = it },
                    label = { Text("Via") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = houseNumber,
                    onValueChange = { houseNumber = it },
                    label = { Text("Civico") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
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
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        AddressEntity(
                            recipientName = recipient.trim(),
                            street = street.trim(),
                            houseNumber = houseNumber.trim().ifBlank { null },
                            municipality = municipality.trim(),
                            latitude = null,
                            longitude = null,
                            notes = notes.trim()
                        )
                    )
                },
                enabled = recipient.isNotBlank() &&
                        street.isNotBlank() &&
                        municipality.isNotBlank()
            ) {
                Text("Salva")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annulla")
            }
        }
    )
}
