package app.harmonica

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.sonorahq.sonora.core.DownloadState
import org.sonorahq.sonora.core.Origin
import org.sonorahq.sonora.core.QueuePlace
import org.sonorahq.sonora.core.Track

/** The sides covers are decoded at, in pixels. */
const val SMALL = 160
const val MEDIUM = 420
const val LARGE = 1000

@Composable
fun Glyph(@DrawableRes icon: Int, label: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) =
    Icon(painterResource(icon), label, modifier.size(24.dp), tint)

@Composable
fun GlyphButton(
    @DrawableRes icon: Int,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    lit: Boolean = false,
    side: Dp = 24.dp,
    onClick: () -> Unit,
) = IconButton(onClick, modifier, enabled) {
    val tint = if (lit) MaterialTheme.colorScheme.primary else LocalContentColor.current
    Glyph(icon, label, Modifier.size(side), tint)
}

/** A cover, or a quiet stand-in while it loads and where there is none. */
@Composable
fun Cover(
    core: Core,
    address: String?,
    side: Int,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
    @DrawableRes standIn: Int = R.drawable.ic_harmonica,
) {
    val picture by produceState(address?.let { core.covers.ready(it, side) }, address, side) {
        value = address?.let { core.covers.load(it, side) }
    }
    Box(
        modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        val shown = picture
        if (shown != null) {
            val bitmap = remember(shown) { shown.asImageBitmap() }
            Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Glyph(standIn, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

val String.serviceIcon
    @DrawableRes get() = when (this) {
        SPOTIFY -> R.drawable.ic_spotify
        DEEZER -> R.drawable.ic_deezer
        YOUTUBE -> R.drawable.ic_youtube
        else -> R.drawable.ic_subsonic
    }

/** Says whose something is where things of several services stand side by side. */
@Composable
fun ServiceMark(slug: String, alpha: Float = 1f) = Glyph(
    slug.serviceIcon,
    when (slug) {
        SPOTIFY -> "Do Spotify"
        DEEZER -> "Do Deezer"
        YOUTUBE -> "Do YouTube Music"
        else -> "Do Subsonic"
    },
    // The submarine is wide and low, so it takes more room to look as large.
    Modifier.size(if (slug == SUBSONIC) 18.dp else 14.dp),
    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
)

/** One line of a list: a picture, a name and what goes under it. `mark` is the service to name there. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LineRow(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    lit: Boolean = false,
    mark: String? = null,
    leading: @Composable () -> Unit = {},
    trailing: @Composable () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val faint = if (enabled) 1f else 0.4f
    Row(
        modifier
            .fillMaxWidth()
            .combinedClickable(enabled = enabled, onLongClick = onLongClick, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading()
        Column(Modifier.weight(1f)) {
            Text(
                title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
                color = (if (lit) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    .copy(alpha = faint),
            )
            if (subtitle.isNotBlank() || mark != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (mark != null) ServiceMark(mark, faint)
                    Text(
                        subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = faint),
                    )
                }
            }
        }
        trailing()
    }
}

/** A song of `tracks`. A tap plays the list from there on. `marked` names its service. */
@Composable
fun TrackRow(
    core: Core,
    tracks: List<Track>,
    index: Int,
    origin: Origin?,
    playing: String?,
    liked: Set<String>,
    open: (Page) -> Unit,
    numbered: Boolean = false,
    marked: Boolean = false,
) {
    val track = tracks[index]
    // A list that changes puts another song in this place, which must not take over an open menu.
    var menu by remember(track.provider, track.id) { mutableStateOf(false) }
    LineRow(
        title = track.name,
        subtitle = if (numbered) track.artists else listOf(track.artists, track.album)
            .filter { it.isNotBlank() }.joinToString(" · "),
        enabled = track.playable,
        lit = playing == track.id,
        mark = track.provider.takeIf { marked },
        leading = {
            if (numbered) {
                Text(
                    "${track.trackNumber.takeIf { it > 0u } ?: (index + 1)}",
                    Modifier.size(width = 32.dp, height = 24.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Cover(core, track.cover, SMALL, Modifier.size(48.dp))
            }
        },
        trailing = {
            val saved by core.saved.collectAsState()
            if (track.id in saved[track.provider]?.songs.orEmpty()) {
                Glyph(
                    R.drawable.ic_downloaded, "Baixada",
                    Modifier.size(16.dp), MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                clock(track.durationMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box {
                GlyphButton(R.drawable.ic_more, "Opções de ${track.name}") { menu = true }
                TrackMenu(core, track, track.id in liked, menu, { menu = false }, open)
            }
        },
        onLongClick = { menu = true },
    ) { core.play(tracks, index, origin) }
}

@Composable
private fun TrackMenu(
    core: Core,
    track: Track,
    liked: Boolean,
    shown: Boolean,
    close: () -> Unit,
    open: (Page) -> Unit,
) {
    var asking by remember(track.provider, track.id) { mutableStateOf(false) }
    DropdownMenu(shown, close) {
        TrackMenuItems(core, track, liked, close, open) { asking = true }
    }
    if (asking) ConfirmRemoval("Remover o download de ${track.name} deste aparelho?", { asking = false }) {
        core.removeTrack(track)
    }
}

/** What can be done with a song. `askRemoval` asks before its download goes. */
@Composable
private fun TrackMenuItems(
    core: Core,
    track: Track,
    liked: Boolean,
    close: () -> Unit,
    open: (Page) -> Unit,
    askRemoval: () -> Unit,
) {
    @Composable
    fun item(label: String, act: () -> Unit) =
        DropdownMenuItem(text = { Text(label) }, onClick = { close(); act() })
    item("Tocar a seguir") { core.enqueue(track, QueuePlace.NEXT) }
    item("Adicionar à fila") { core.enqueue(track, QueuePlace.END) }
    item(if (liked) "Remover das curtidas" else "Curtir") { core.setLiked(track, !liked) }
    when (core.trackDownload(track)) {
        null -> if (core.saved.value[track.provider]?.offered == true) {
            item("Baixar") { core.downloadTrack(track) }
        }
        DownloadState.DONE -> item("Remover download", askRemoval)
        DownloadState.FAILED -> item("Tentar baixar de novo") { core.retryDownloads(track.provider) }
        else -> item("Cancelar download") { core.removeTrack(track) }
    }
    track.albumId?.let { id ->
        item("Ir para o álbum") { open(Page(PageKind.ALBUM, track.provider, id, track.album)) }
    }
    for (artist in track.artistRefs) {
        val id = artist.id ?: continue
        item("Ir para ${artist.name}") {
            open(Page(PageKind.ARTIST, track.provider, id, artist.name))
        }
    }
}

/** A card of a grid. `mark` is the service to name on it. */
@Composable
fun Card(
    core: Core,
    title: String,
    subtitle: String,
    cover: String?,
    modifier: Modifier = Modifier,
    round: Boolean = false,
    pinned: Boolean = false,
    mark: String? = null,
    @DrawableRes standIn: Int = if (round) R.drawable.ic_person else R.drawable.ic_harmonica,
    onClick: () -> Unit,
) = Column(
    modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(8.dp),
    horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start,
) {
    Cover(
        core, cover, MEDIUM,
        Modifier.fillMaxWidth().aspectRatio(1f),
        shape = if (round) CircleShape else RoundedCornerShape(12.dp),
        standIn = standIn,
    )
    Text(
        title,
        Modifier.padding(top = 8.dp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.titleSmall,
    )
    if (subtitle.isNotBlank() || pinned || mark != null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (pinned) {
                Glyph(R.drawable.ic_pin, "Fixada", Modifier.size(14.dp), MaterialTheme.colorScheme.primary)
            }
            if (mark != null) ServiceMark(mark)
            Text(
                subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The name of a tab with the mark of Harmonica, and what goes at the other end of the line. */
@Composable
fun TabTitle(name: String, end: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    Glyph(R.drawable.ic_harmonica, null, Modifier.size(28.dp), MaterialTheme.colorScheme.primary)
    Text(
        name,
        Modifier.weight(1f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.titleLarge,
    )
    end()
}

/** What stands in the middle of a page that has nothing to show. */
@Composable
fun Hint(text: String, action: String? = null, onAction: () -> Unit = {}) = Column(
    Modifier.fillMaxSize().padding(32.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (action != null) TextButton(onAction) { Text(action) }
}

fun clock(ms: ULong): String {
    val seconds = ms.toLong() / 1000
    val (hours, minutes) = seconds / 3600 to seconds / 60 % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds % 60)
    else "%d:%02d".format(minutes, seconds % 60)
}
