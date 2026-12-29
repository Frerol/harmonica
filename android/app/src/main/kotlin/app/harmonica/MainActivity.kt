package app.harmonica

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import org.sonorahq.sonora.core.Account
import org.sonorahq.sonora.core.Playback
import org.sonorahq.sonora.core.Status

class MainActivity : ComponentActivity() {
    /** What waits for the listener's answer about the local network. */
    private var afterAnswer: (() -> Unit)? = null
    private val askForLocalNetwork =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // A server on the internet needs no leave, so a refusal does not stop the sign-in.
            afterAnswer?.invoke()
            afterAnswer = null
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val core = (application as HarmonicaApp).core
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Home(
                    core,
                    signInToSpotify = { core.signInToSpotify(::openPage, ::comeBack) },
                    signInToSubsonic = { server, username, password ->
                        withLocalNetwork { core.signInToSubsonic(server, username, password) }
                    },
                )
            }
        }
    }

    /** Runs `work` once the listener was asked for the local network, which Android 17 guards. */
    private fun withLocalNetwork(work: () -> Unit) {
        val permission = Manifest.permission.ACCESS_LOCAL_NETWORK
        if (Build.VERSION.SDK_INT < 37 ||
            checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        ) {
            return work()
        }
        afterAnswer = work
        askForLocalNetwork.launch(permission)
    }

    private fun openPage(url: String) = runOnUiThread {
        CustomTabsIntent.Builder().build().launchUrl(this, url.toUri())
    }

    /** Closes the browser tab, which sits on top of this activity in its own task. */
    private fun comeBack() = runOnUiThread {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
    }
}

@Composable
private fun Home(
    core: Core,
    signInToSpotify: () -> Unit,
    signInToSubsonic: (String, String, String) -> Unit,
) {
    val accounts by core.accounts.collectAsState()
    val playback by core.playback.collectAsState()
    val signingIn by core.signingIn.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(core) { core.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { playback?.takeIf { it.track != null }?.let { PlayerBar(core, it) } },
    ) { inner ->
        Column(
            Modifier.padding(inner).fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Harmonica", style = MaterialTheme.typography.headlineMedium)
            if (signingIn != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Entrando…")
                    TextButton(onClick = core::cancelSignIn) { Text("Cancelar") }
                }
            }
            if (accounts.none { it.kind == SPOTIFY }) {
                Button(onClick = signInToSpotify, enabled = signingIn == null) {
                    Text("Entrar no Spotify")
                }
            }
            if (accounts.none { it.kind == SUBSONIC }) {
                SubsonicForm(enabled = signingIn == null, onSubmit = signInToSubsonic)
            }
            if (accounts.isNotEmpty()) Search(core, accounts)
        }
    }
}

@Composable
private fun SubsonicForm(enabled: Boolean, onSubmit: (String, String, String) -> Unit) {
    var server by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    // Not saveable, so the password never reaches the saved state of the activity.
    var password by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            server, { server = it },
            label = { Text("Servidor Subsonic (https://…)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            username, { username = it },
            label = { Text("Usuário") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            password, { password = it },
            label = { Text("Senha") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { onSubmit(server, username, password) },
            enabled = enabled && server.isNotBlank() && username.isNotBlank(),
        ) { Text("Entrar no Subsonic") }
    }
}

@Composable
private fun Search(core: Core, accounts: List<Account>) {
    val results by core.results.collectAsState()
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val account = accounts.firstOrNull { it.slug == chosen } ?: accounts.first()

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (each in accounts) {
            FilterChip(
                selected = each.slug == account.slug,
                onClick = {
                    chosen = each.slug
                    core.search(each.slug, query)
                },
                label = { Text(each.service) },
            )
        }
        TextButton(onClick = { core.signOut(account.slug) }) { Text("Sair") }
    }
    OutlinedTextField(
        query, { query = it },
        label = { Text("Buscar em ${account.service}") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { core.search(account.slug, query) }),
        modifier = Modifier.fillMaxWidth(),
    )
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(results) { index, track ->
            ListItem(
                headlineContent = { Text(track.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = {
                    Text(
                        "${track.artists} · ${track.album}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                trailingContent = { Text(clock(track.durationMs)) },
                modifier = Modifier.clickable(enabled = track.playable) { core.play(results, index) },
            )
        }
    }
}

@Composable
private fun PlayerBar(core: Core, playback: Playback) {
    val track = playback.track ?: return
    // Where the thumb is while it is dragged.
    var dragged by remember { mutableStateOf<Float?>(null) }
    val duration = playback.durationMs.toFloat().coerceAtLeast(1f)
    Surface(tonalElevation = 3.dp) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(track.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(track.artists, playback.quality).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Slider(
                value = (dragged ?: playback.positionMs.toFloat()).coerceIn(0f, duration),
                onValueChange = { dragged = it },
                onValueChangeFinished = {
                    dragged?.let { core.seek(it.toLong()) }
                    dragged = null
                },
                valueRange = 0f..duration,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${clock(playback.positionMs)} / ${clock(playback.durationMs)}")
                TextButton(onClick = core::previous) { Text("Anterior") }
                Button(onClick = core::toggle) {
                    Text(
                        when (playback.status) {
                            Status.PLAYING -> "Pausar"
                            Status.LOADING -> "Carregando…"
                            else -> "Tocar"
                        },
                    )
                }
                TextButton(onClick = core::next, enabled = playback.hasNext) { Text("Próxima") }
            }
        }
    }
}

private fun clock(ms: ULong): String {
    val seconds = ms.toLong() / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
