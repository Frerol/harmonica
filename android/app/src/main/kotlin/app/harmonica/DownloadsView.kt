package app.harmonica

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.sonorahq.sonora.core.Account
import org.sonorahq.sonora.core.CollectionKind
import org.sonorahq.sonora.core.DownloadPause
import org.sonorahq.sonora.core.DownloadState
import org.sonorahq.sonora.core.Downloaded
import org.sonorahq.sonora.core.DownloadsLeft
import org.sonorahq.sonora.core.Item

private const val KEEP_GOING = "Continuar baixando"
/** The most gigabytes the core keeps of played songs. */
private const val CACHE_MOST = 64f
/** How often the space in use is measured, in milliseconds. */
private const val MEASURE = 2_000L

/** Asks before something downloaded goes. `keep` is the button that leaves it as it is. */
@Composable
fun ConfirmRemoval(
    text: String,
    close: () -> Unit,
    keep: String = "Cancelar",
    remove: () -> Unit,
) = AlertDialog(
    onDismissRequest = close,
    text = { Text(text) },
    confirmButton = { TextButton({ close(); remove() }) { Text("Remover") } },
    dismissButton = { TextButton(close) { Text(keep) } },
)

/**
 * Downloads a collection, and shows how far that is. A tap cancels or removes it later on, which it
 * asks about first once there are songs to lose.
 */
@Composable
fun DownloadButton(
    core: Core,
    provider: String,
    kind: CollectionKind,
    id: String,
    name: String,
    side: Dp = 24.dp,
) {
    val saved by core.saved.collectAsState()
    val underway by core.underway.collectAsState()
    val standing = remember(saved, underway, provider, kind, id) {
        core.collectionDownload(provider, kind, id)
    }
    // A list that changes puts another collection in this place, which an open question is not about.
    var asking by remember(provider, kind, id) { mutableStateOf(false) }
    if (standing == null && saved[provider]?.offered != true) return
    val remove = { core.removeCollection(provider, kind, id) }
    when (standing?.state) {
        null -> GlyphButton(R.drawable.ic_download, "Baixar $name", side = side) {
            core.downloadCollection(provider, kind, id)
        }
        DownloadState.WAITING, DownloadState.RUNNING -> IconButton(
            { if (standing.done > 0u) asking = true else remove() },
            Modifier.semantics { contentDescription = "Cancelar o download de $name" },
        ) {
            if (standing.share > 0f) CircularProgressIndicator({ standing.share }, Modifier.size(side))
            else CircularProgressIndicator(Modifier.size(side))
        }
        DownloadState.DONE -> GlyphButton(
            R.drawable.ic_downloaded, "Remover o download de $name", lit = true, side = side,
        ) { asking = true }
        DownloadState.FAILED -> TextButton({ core.retryDownloads(provider) }) {
            Text("Tentar baixar de novo")
        }
    }
    val done = standing?.state == DownloadState.DONE
    if (asking) ConfirmRemoval(
        if (done) "Remover o download de $name deste aparelho?"
        else "Parar o download de $name e remover o que já foi baixado?",
        { asking = false },
        keep = if (done) "Cancelar" else KEEP_GOING,
        remove = remove,
    )
}

/** Everything of the accounts on show that plays without a network, and what is still on its way. */
@Composable
fun DownloadsList(core: Core, view: View, playing: String?, open: (Page) -> Unit) {
    val underway by core.underway.collectAsState()
    val slugs = view.accounts.map { it.slug }
    // Another choice of accounts takes a moment to be sorted.
    val kept = core.kept.collectAsState().value?.takeIf { it.slugs == slugs }
    val songs = kept?.songs.orEmpty()
    val collections = kept?.collections.orEmpty()
    val active = slugs.flatMap { slug -> underway[slug]?.active.orEmpty().map { slug to it } }
    val left = view.accounts.mapNotNull { account -> underway[account.slug]?.left?.let { account to it } }
    var stopping by remember { mutableStateOf<Account?>(null) }
    LazyColumn(Modifier.fillMaxSize()) {
        items(view.accounts) { account ->
            val name = if (view.mixed) "Músicas curtidas do ${account.service}" else "Músicas curtidas"
            LineRow(
                name, "Baixa também as que você curtir depois",
                leading = { Glyph(R.drawable.ic_heart, null, Modifier.size(24.dp)) },
                trailing = {
                    DownloadButton(core, account.slug, CollectionKind.FAVORITES, "", name)
                },
            ) {}
        }
        items(left) { (account, left) ->
            Left(left, account.service.takeIf { view.mixed }) { stopping = account }
        }
        items(active) { (slug, it) -> DownloadRow(core, slug, it, view.mark(slug), open) }
        if (collections.isNotEmpty()) item { Heading("Álbuns e playlists") }
        items(collections) { (slug, it) -> DownloadRow(core, slug, it, view.mark(slug), open) }
        if (songs.isNotEmpty()) {
            item { Heading("Músicas") }
            item {
                PlayButtons(songs(songs.size)) { shuffled ->
                    core.play(if (shuffled) songs.shuffled() else songs, 0, null)
                }
            }
            items(songs.size) { index ->
                TrackRow(
                    core, songs, index, null, playing, view.library.liked, open, marked = view.mixed,
                )
            }
        } else if (kept != null && active.isEmpty() && left.isEmpty()) item {
            Text(
                "Nada baixado ainda. Use o botão de download em um álbum ou playlist, " +
                    "ou “Baixar” nas opções de uma música.",
                Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    stopping?.let { account ->
        val whose = if (view.mixed) " do ${account.service}" else ""
        ConfirmRemoval(
            "Parar os downloads em andamento$whose? O que já foi baixado dos álbuns e playlists " +
                "ainda incompletos também será removido.",
            { stopping = null },
            keep = KEEP_GOING,
        ) { core.cancelDownloads(account.slug) }
    }
}

/** The name of an album or a playlist, which are all a list of collections holds. */
val Item.name
    get() = when (this) {
        is Item.Album -> album.name
        is Item.Playlist -> playlist.name
        else -> ""
    }

/** What an account still fetches. `service` names it where there are several. */
@Composable
private fun Left(left: DownloadsLeft, service: String?, cancel: () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val state = when (val pause = left.pause) {
            null -> "Baixando"
            is DownloadPause.Offline -> "Esperando a conexão"
            is DownloadPause.Metered -> "Esperando o Wi-Fi"
            is DownloadPause.Resting -> "O serviço pediu uma pausa de ${pause.seconds} s"
        }
        val parts = listOfNotNull(service, state, songs(left.songs.toInt()))
        Text(parts.joinToString(" · "), Modifier.weight(1f))
        TextButton(cancel) { Text("Cancelar") }
    }
    LinearProgressIndicator({ left.share }, Modifier.fillMaxWidth())
}

@Composable
private fun DownloadRow(
    core: Core,
    slug: String,
    downloaded: Downloaded,
    mark: String?,
    open: (Page) -> Unit,
) {
    val count = if (downloaded.state == DownloadState.DONE) songs(downloaded.total.toInt())
    else "${downloaded.done} de ${downloaded.total}"
    @Composable
    fun collection(kind: CollectionKind, page: Page, cover: String?) = LineRow(
        page.name, count,
        mark = mark,
        leading = { Cover(core, cover, SMALL, Modifier.size(48.dp)) },
        trailing = { DownloadButton(core, slug, kind, page.id, page.name) },
    ) { open(page) }
    when (val item = downloaded.item) {
        is Item.Album -> collection(CollectionKind.ALBUM, item.album.page(), item.album.cover)
        is Item.Playlist -> collection(CollectionKind.PLAYLIST, item.playlist.page(), item.playlist.cover)
        is Item.Track -> {
            val track = item.track
            val failed = downloaded.state == DownloadState.FAILED
            LineRow(
                track.name, if (failed) "Não foi possível baixar" else track.artists,
                mark = mark,
                leading = { Cover(core, track.cover, SMALL, Modifier.size(48.dp)) },
                trailing = {
                    if (failed) TextButton({ core.retryDownloads(slug) }) { Text("Tentar de novo") }
                    GlyphButton(R.drawable.ic_close, "Cancelar o download de ${track.name}") {
                        core.removeTrack(track)
                    }
                },
            ) {}
        }
        else -> Unit
    }
}

/** What played songs and downloads may take and do take, measured again and again while it shows. */
@Composable
fun StorageSection(core: Core) {
    val storage by core.storage.collectAsState()
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                core.readStorage()
                delay(MEASURE)
            }
        }
    }
    var asking by remember { mutableStateOf(false) }
    val context = LocalContext.current
    fun size(bytes: ULong) = Formatter.formatShortFileSize(context, bytes.toLong())
    val now = storage ?: return
    val settings = now.settings
    Group("Faixas tocadas")
    SwitchRow(
        "Manter faixas tocadas", "Salva o que você toca, para que tocar de novo não baixe nada",
        settings.keepsPlayed, { core.setDownloadSettings(settings.copy(keepsPlayed = it)) },
    )
    if (settings.keepsPlayed) CacheSizeRow(settings.cacheGigabytes.toInt()) {
        core.setDownloadSettings(settings.copy(cacheGigabytes = it.toUInt()))
    }
    SettingRow("Espaço usado", size(now.usage.played)) {
        TextButton(core::clearPlayed, enabled = now.usage.played > 0u) { Text("Limpar") }
    }
    Group("Downloads")
    SwitchRow(
        "Baixar só no Wi-Fi", "Em dados móveis, os downloads esperam",
        settings.wifiOnly, { core.setDownloadSettings(settings.copy(wifiOnly = it)) },
    )
    PlaceRow(core, now.places, ::size)
    SettingRow("Espaço usado", size(now.usage.downloads)) {
        TextButton({ asking = true }, enabled = now.usage.downloads > 0u) { Text("Remover tudo") }
    }
    if (asking) ConfirmRemoval(
        "Remover todos os downloads, de todas as contas?", { asking = false },
        remove = core::removeAllDownloads,
    )
}

/** How many gigabytes the played songs may take. It changes once the slider is let go. */
@Composable
private fun CacheSizeRow(gigabytes: Int, change: (Int) -> Unit) {
    var drawn by remember(gigabytes) { mutableIntStateOf(gigabytes) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row {
            Text("Tamanho do cache", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text("$drawn GB", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            drawn.toFloat(), { drawn = it.roundToInt() },
            Modifier.semantics {
                contentDescription = "Tamanho do cache"
                stateDescription = "$drawn GB"
            },
            valueRange = 1f..CACHE_MOST,
            onValueChangeFinished = { change(drawn) },
        )
    }
}

/** Where new downloads go. It only shows on a device with an SD card, or while the chosen one is out. */
@Composable
private fun PlaceRow(core: Core, places: Places, size: (ULong) -> String) {
    if (places.card == null && !places.onCard) return
    var menu by remember { mutableStateOf(false) }
    val internal = "Armazenamento interno · ${size(places.internal.toULong())} livres"
    val card = places.card?.let { "Cartão SD · ${size(it.toULong())} livres" }
    Box {
        SettingRow(
            "Guardar novos downloads em",
            if (places.onCard) card ?: "Cartão SD ausente. Os downloads falham até ele voltar" else internal,
            Modifier.clickable { menu = true },
        ) { Glyph(R.drawable.ic_chevron_down, null) }
        DropdownMenu(menu, { menu = false }) {
            for ((onCard, name) in listOf(false to internal, true to card)) {
                if (name == null) continue
                DropdownMenuItem(
                    text = {
                        val color = if (onCard == places.onCard) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface
                        Text(name, color = color)
                    },
                    onClick = {
                        menu = false
                        if (onCard != places.onCard) core.setDownloadsOnCard(onCard)
                    },
                )
            }
        }
    }
}
