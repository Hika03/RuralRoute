package com.example.ruralroute.app

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import android.net.Uri
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.example.ruralroute.app.data.AddressEntity
import com.example.ruralroute.app.data.AddressRepository
import com.example.ruralroute.app.data.AppDatabase
import com.example.ruralroute.app.data.RouteRepository
import com.example.ruralroute.app.sync.GithubArchiveSyncClient
import com.example.ruralroute.app.sync.GithubOAuthClient
import com.example.ruralroute.app.sync.GithubTokenStore
import com.example.ruralroute.app.ui.AddressArchiveScreen
import com.example.ruralroute.app.ui.AddressDraft
import com.example.ruralroute.app.ui.MapTestScreen
import com.example.ruralroute.app.ui.GithubSyncSettingsScreen
import com.example.ruralroute.app.ui.RouteScreen
import com.example.ruralroute.app.ui.theme.RuralRouteTheme
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.net.PlacesClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var addressViewModel: AddressViewModel
    private lateinit var routeViewModel: RouteViewModel

    private var placesClient: PlacesClient? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Inizializza Google Places usando la stessa chiave
        // già configurata per Google Maps nel Manifest.
        val appInfo = packageManager.getApplicationInfo(
            packageName,
            PackageManager.GET_META_DATA
        )

        val apiKey = appInfo.metaData
            ?.getString("com.google.android.geo.API_KEY")
            .orEmpty()

        if (apiKey.isNotBlank()) {
            if (!Places.isInitialized()) {
                Places.initializeWithNewPlacesApiEnabled(
                    applicationContext,
                    apiKey
                )
            }

            placesClient = Places.createClient(applicationContext)
        }

        val database = AppDatabase.getDatabase(applicationContext)

        val addressRepository = AddressRepository(database.addressDao())
        val routeRepository = RouteRepository(database.routeDao())
        val githubTokenStore = GithubTokenStore(applicationContext)
        val githubOAuthClient = GithubOAuthClient("Ov23liCVv2WtWDFBKIkT")
        val archiveSyncClient = GithubArchiveSyncClient(addressRepository, githubTokenStore, githubOAuthClient)

        lifecycleScope.launch {
            addressRepository.allAddresses.debounce(1800).collect {
                if (githubTokenStore.load() != null) {
                    for (attempt in 0..2) {
                        val result = runCatching { archiveSyncClient.sync() }
                        if (result.isSuccess) break
                        if (attempt < 2) delay(4000L * (attempt + 1))
                    }
                }
            }
        }

        addressViewModel = ViewModelProvider(
            this,
            AddressViewModelFactory(addressRepository)
        )[AddressViewModel::class.java]

        routeViewModel = ViewModelProvider(
            this,
            RouteViewModelFactory(routeRepository)
        )[RouteViewModel::class.java]

        setContent {
            RuralRouteTheme {
                val settingsPreferences = remember {
                    getSharedPreferences("ruralroute_settings", MODE_PRIVATE)
                }
                var avoidTollsSetting by remember {
                    mutableStateOf(settingsPreferences.getBoolean("avoid_tolls", true))
                }
                var currentScreen by remember {
                    mutableStateOf("home")
                }

                var addressForMap by remember {
                    mutableStateOf<AddressEntity?>(null)
                }
                var pickingArchiveLocation by remember { mutableStateOf(false) }
                var pendingAddressDraft by remember { mutableStateOf<AddressDraft?>(null) }
                var pickedLatitude by remember { mutableStateOf<Double?>(null) }
                var pickedLongitude by remember { mutableStateOf<Double?>(null) }
                var pickedAccuracy by remember { mutableStateOf<Double?>(null) }

                BackHandler(enabled = currentScreen != "home") {
                    when (currentScreen) {
                        "map" -> {
                            if (addressForMap != null || pickingArchiveLocation) {
                                currentScreen = "archive"
                                addressForMap = null
                                pickingArchiveLocation = false
                            } else currentScreen = "home"
                        }
                        "archive", "settings" -> currentScreen = "home"
                        "routes" -> {
                            if (routeViewModel.activeRouteId != null) {
                                routeViewModel.closeRoute()
                            } else currentScreen = "home"
                        }
                        else -> currentScreen = "home"
                    }
                }

                when (currentScreen) {
                    "home" -> HomeScreen(
                        onNewRoute = {
                            routeViewModel.closeRoute()
                            currentScreen = "routes"
                        },
                        onArchive = {
                            currentScreen = "archive"
                        },
                        onSettings = {
                            currentScreen = "settings"
                        }
                    )

                    "settings" -> GithubSyncSettingsScreen(
                        avoidTolls = avoidTollsSetting,
                        onAvoidTollsChanged = { enabled ->
                            avoidTollsSetting = enabled
                            settingsPreferences.edit().putBoolean("avoid_tolls", enabled).apply()
                        },
                        onBack = { currentScreen = "home" },
                        onSyncRequested = {
                            lifecycleScope.launch {
                                val result = runCatching { archiveSyncClient.sync() }
                                val message = result.getOrNull()?.message
                                    ?: result.exceptionOrNull()?.message
                                    ?: "Sincronizzazione non riuscita."
                                Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
                            }
                        }
                    )

                    "routes" -> RouteScreen(
                        addressViewModel = addressViewModel,
                        routeViewModel = routeViewModel,
                        placesClient = placesClient,
                        avoidTollsSetting = avoidTollsSetting,
                        onBack = {
                            currentScreen = "home"
                        }
                    )

                    "archive" -> AddressArchiveScreen(
                        onNavigate = { address ->
                            val lat = address.latitude
                            val lng = address.longitude
                            if (lat != null && lng != null) {
                                val navigationIntent = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("google.navigation:q=$lat,$lng")
                                )
                                navigationIntent.setPackage("com.google.android.apps.maps")
                                runCatching { startActivity(navigationIntent) }
                                    .onFailure {
                                        Toast.makeText(
                                            applicationContext,
                                            "Google Maps non disponibile per la navigazione.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                            } else {
                                Toast.makeText(
                                    applicationContext,
                                    "Questo indirizzo non ha coordinate salvate.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        viewModel = addressViewModel,
                        onBack = {
                            currentScreen = "home"
                        },
                        onShowOnMap = { address ->
                            addressForMap = address
                            currentScreen = "map"
                        },
                        onChooseLocationOnMap = { draft ->
                            pendingAddressDraft = draft
                            pickingArchiveLocation = true
                            addressForMap = null
                            currentScreen = "map"
                        },
                        initialDraft = pendingAddressDraft,
                        initialLatitude = pickedLatitude,
                        initialLongitude = pickedLongitude,
                        initialAccuracy = pickedAccuracy,
                        openNewAddressDialog = pendingAddressDraft != null || (pickedLatitude != null && pickedLongitude != null),
                        onLocationSelectionConsumed = {
                            pickedLatitude = null
                            pickedLongitude = null
                            pickedAccuracy = null
                            pendingAddressDraft = null
                        }
                    )

                    "map" -> MapTestScreen(
                        onBack = {
                            if (addressForMap != null || pickingArchiveLocation) {
                                currentScreen = "archive"
                                addressForMap = null
                                pickingArchiveLocation = false
                            } else {
                                currentScreen = "home"
                            }
                        },
                        viewModel = addressViewModel,
                        addressToUpdate = addressForMap,
                        onAddressLocationUpdated = {
                            addressForMap = null
                            currentScreen = "archive"
                        },
                        onLocationPicked = if (pickingArchiveLocation) { lat, lng, accuracy ->
                            pickedLatitude = lat
                            pickedLongitude = lng
                            pickedAccuracy = accuracy?.toDouble()
                            pickingArchiveLocation = false
                            currentScreen = "archive"
                        } else null
                    )
                }
            }
        }
    }
}

@Composable
fun HomeScreen(
    onNewRoute: () -> Unit,
    onArchive: () -> Unit,
    onSettings: () -> Unit
) {
    Scaffold(
        modifier = Modifier.fillMaxSize()
    ) { padding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(45.dp))

            Text(
                text = "RuralRoute",
                fontSize = 32.sp,
                style = MaterialTheme.typography.headlineLarge
            )

            Text(
                text = "Il tuo assistente per le consegne",
                style = MaterialTheme.typography.bodyMedium
            )

            Spacer(modifier = Modifier.height(55.dp))

            HomeButton(
                title = "Nuovo giro",
                description = "Inizia un nuovo percorso",
                onClick = onNewRoute
            )

            Spacer(modifier = Modifier.height(16.dp))

            HomeButton(
                title = "Archivio indirizzi",
                description = "Consulta le posizioni salvate",
                onClick = onArchive
            )

            Spacer(modifier = Modifier.height(16.dp))

            HomeButton(
                title = "Impostazioni",
                description = "Configura l'applicazione",
                onClick = onSettings
            )
        }
    }
}

@Composable
fun HomeButton(
    title: String,
    description: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.padding(20.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}