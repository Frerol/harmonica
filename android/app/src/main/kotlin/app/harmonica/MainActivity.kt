package app.harmonica

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.DrawableRes
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri

class MainActivity : ComponentActivity() {
    private val navigator by viewModels<Navigator>()
    private val core get() = (application as HarmonicaApp).core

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
        setContent {
            Theme {
                Home(
                    core,
                    navigator,
                    signInToSpotify = { core.signInToSpotify(::openPage, ::comeBack) },
                    signInToSubsonic = { server, username, password ->
                        withLocalNetwork { core.signInToSubsonic(server, username, password) }
                    },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        core.wake()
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
private fun Theme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colors, content = content)
}

private val Tab.label
    get() = when (this) {
        Tab.LIBRARY -> "Biblioteca"
        Tab.SEARCH -> "Busca"
        Tab.SETTINGS -> "Ajustes"
    }

private val Tab.icon
    @DrawableRes get() = when (this) {
        Tab.LIBRARY -> R.drawable.ic_library
        Tab.SEARCH -> R.drawable.ic_search
        Tab.SETTINGS -> R.drawable.ic_settings
    }

@Composable
private fun Home(
    core: Core,
    navigator: Navigator,
    signInToSpotify: () -> Unit,
    signInToSubsonic: (String, String, String) -> Unit,
) {
    val playback by core.playback.collectAsState()
    val account by core.account.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val pages = rememberSaveableStateHolder()
    LaunchedEffect(core) { core.messages.collect { snackbar.showSnackbar(it) } }
    val open = { page: Page -> navigator.open(core, page) }
    val playing = playback?.track?.id
    val shown = playback?.takeIf { it.track != null }

    BackHandler(navigator.tab != Tab.LIBRARY) { navigator.go(Tab.LIBRARY) }
    BackHandler(navigator.stack.isNotEmpty()) { navigator.back() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                Column(if (wide) Modifier.navigationBarsPadding() else Modifier) {
                    shown?.let { MiniPlayer(core, it) { navigator.playerOpen = true } }
                    if (!wide) {
                        NavigationBar {
                            for (tab in Tab.entries) {
                                NavigationBarItem(
                                    selected = navigator.tab == tab,
                                    onClick = { navigator.go(tab) },
                                    icon = { Glyph(tab.icon, null) },
                                    label = { Text(tab.label) },
                                )
                            }
                        }
                    }
                }
            },
        ) { inner ->
            Row(Modifier.padding(inner).consumeWindowInsets(inner)) {
                if (wide) {
                    NavigationRail(windowInsets = WindowInsets(0)) {
                        for (tab in Tab.entries) {
                            NavigationRailItem(
                                selected = navigator.tab == tab,
                                onClick = { navigator.go(tab) },
                                icon = { Glyph(tab.icon, null) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
                Box(Modifier.weight(1f)) {
                    val entry = navigator.stack.lastOrNull()
                    val chosen = account
                    pages.SaveableStateProvider(entry?.key ?: "${navigator.tab} ${chosen?.slug}") {
                        when {
                            entry?.page?.kind == PageKind.EQUALIZER ->
                                EqualizerScreen(core, back = navigator::back)
                            entry != null -> PageScreen(
                                core, entry, playing, open,
                                retry = { navigator.load(core, entry) },
                                back = navigator::back,
                            )
                            navigator.tab == Tab.SETTINGS ->
                                SettingsScreen(core, open, signInToSpotify, signInToSubsonic)
                            chosen == null -> Hint("Entre em uma conta para começar.", "Ajustes") {
                                navigator.go(Tab.SETTINGS)
                            }
                            navigator.tab == Tab.SEARCH -> SearchScreen(core, chosen, playing, open)
                            else -> LibraryScreen(core, chosen, playing, open)
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            navigator.playerOpen && shown != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            BackHandler { navigator.playerOpen = false }
            shown?.let { PlayerScreen(core, it, open) { navigator.playerOpen = false } }
        }
    }
}
