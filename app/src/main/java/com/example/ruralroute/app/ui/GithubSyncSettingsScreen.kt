package com.example.ruralroute.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.ruralroute.app.sync.GithubOAuthClient
import com.example.ruralroute.app.sync.GithubOAuthException
import com.example.ruralroute.app.sync.GithubTokenStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val GITHUB_OAUTH_CLIENT_ID = "Ov23liCVv2WtWDFBKIkT"

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun GithubSyncSettingsScreen(
    avoidTolls: Boolean,
    onAvoidTollsChanged: (Boolean) -> Unit,
    onBack: () -> Unit,
    onSyncRequested: () -> Unit = {}
) {
    val context = LocalContext.current
    val tokenStore = remember { GithubTokenStore(context) }
    val oauthClient = remember { GithubOAuthClient(GITHUB_OAUTH_CLIENT_ID) }
    val scope = rememberCoroutineScope()

    var connected by remember { mutableStateOf(tokenStore.load() != null) }
    var isConnecting by remember { mutableStateOf(false) }
    var userCode by remember { mutableStateOf<String?>(null) }
    var verificationUri by remember { mutableStateOf(GithubOAuthClient.VERIFICATION_URL) }
    var status by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var showDisconnectDialog by remember { mutableStateOf(false) }
    var authorizationJob by remember { mutableStateOf<Job?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Impostazioni") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("Indietro") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Preferenze del percorso", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Evita strade a pedaggio", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Usa questa preferenza per l'ottimizzazione e la navigazione di tutti i giri.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(checked = avoidTolls, onCheckedChange = onAvoidTollsChanged)
            }

            Text(
                if (connected) "Account GitHub collegato su questo telefono."
                else "Collega GitHub per autorizzare la sincronizzazione dell'archivio.",
                style = MaterialTheme.typography.titleMedium
            )

            Text(
                "L'accesso richiesto è quello ai repository privati (scope repo), necessario per leggere e aggiornare il repository RuralRoute. Il token viene cifrato sul telefono con Android Keystore. Non viene salvato nel codice o nel repository.",
                style = MaterialTheme.typography.bodyMedium
            )

            if (isConnecting) {
                CircularProgressIndicator()
                Text(status.ifBlank { "In attesa dell'autorizzazione GitHub..." })
                userCode?.let { code ->
                    Text("Codice da inserire su GitHub:", style = MaterialTheme.typography.titleSmall)
                    Text(
                        code,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Button(
                        onClick = {
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(verificationUri))
                                )
                            } catch (_: Exception) {
                                error = "Impossibile aprire il browser. Visita https://github.com/login/device"
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Apri GitHub per autorizzare")
                    }
                }
                OutlinedButton(
                    onClick = {
                        authorizationJob?.cancel()
                        authorizationJob = null
                        isConnecting = false
                        userCode = null
                        status = "Autorizzazione interrotta."
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Annulla")
                }
            } else if (!connected) {
                Button(
                    onClick = {
                        isConnecting = true
                        status = "Richiedo un codice a GitHub..."
                        error = null
                        authorizationJob = scope.launch {
                            try {
                                val device = oauthClient.requestDeviceCode()
                                userCode = device.userCode
                                verificationUri = device.verificationUri
                                status = "Apri GitHub, inserisci il codice e conferma l'accesso."
                                val tokens = oauthClient.awaitAuthorization(device) {
                                    status = "In attesa della conferma su GitHub..."
                                }
                                tokenStore.save(tokens)
                                connected = true
                                isConnecting = false
                                userCode = null
                                status = "Account GitHub collegato correttamente."
                                onSyncRequested()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (exception: Exception) {
                                isConnecting = false
                                userCode = null
                                error = exception.message ?: "Errore durante il collegamento GitHub."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Collega account GitHub")
                }
            } else {
                Text(
                    "Per usare il secondo telefono, ripeti il collegamento anche lì con lo stesso account GitHub.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(
                    onClick = onSyncRequested,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Sincronizza archivio adesso")
                }
                OutlinedButton(
                    onClick = { showDisconnectDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Scollega questo telefono")
                }
            }

            if (status.isNotBlank() && !isConnecting) {
                Text(status, style = MaterialTheme.typography.bodySmall)
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }

            Spacer(Modifier.height(8.dp))
            Text(
                "La sincronizzazione parte automaticamente all'apertura dell'app e quando l'archivio cambia, se il telefono è online. Puoi anche avviarla manualmente da qui. Scollegare qui elimina i token da questo telefono; per revocare l'autorizzazione GitHub, usa anche le impostazioni delle applicazioni autorizzate nel tuo account GitHub.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }

    if (showDisconnectDialog) {
        AlertDialog(
            onDismissRequest = { showDisconnectDialog = false },
            title = { Text("Scollegare GitHub?") },
            text = { Text("Verranno eliminati da questo telefono i token salvati. L'autorizzazione dell'app nel tuo account GitHub resterà attiva finché non la revochi da GitHub.") },
            confirmButton = {
                TextButton(onClick = {
                    tokenStore.clear()
                    connected = false
                    showDisconnectDialog = false
                    status = "Account scollegato da questo telefono."
                }) { Text("Scollega") }
            },
            dismissButton = {
                TextButton(onClick = { showDisconnectDialog = false }) {
                    Text("Annulla")
                }
            }
        )
    }
}
