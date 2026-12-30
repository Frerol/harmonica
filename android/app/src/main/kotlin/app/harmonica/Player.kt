package app.harmonica

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.sonorahq.sonora.core.Playback
import org.sonorahq.sonora.core.QueuedAs
import org.sonorahq.sonora.core.Repeat
import org.sonorahq.sonora.core.Status

@Composable
private fun PlayButton(core: Core, playback: Playback, big: Boolean) =
    FilledIconButton(core::toggle, Modifier.size(if (big) 72.dp else 48.dp)) {
        when {
            playback.status == Status.LOADING -> CircularProgressIndicator(
                Modifier.size(24.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
            )
            playback.active -> Glyph(R.drawable.ic_pause, "Pausar")
            else -> Glyph(R.drawable.ic_play, "Tocar")
        }
    }

/** The small player under every page. A tap opens the large one. */
@Composable
fun MiniPlayer(core: Core, playback: Playback, open: () -> Unit) {
    val track = playback.track ?: return
    Surface(tonalElevation = 3.dp) {
        Column(Modifier.clickable(onClickLabel = "Abrir o player", onClick = open)) {
            val done = playback.positionMs.toFloat() / playback.durationMs.toFloat().coerceAtLeast(1f)
            LinearProgressIndicator({ done.coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Cover(core, track.cover, SMALL, Modifier.size(48.dp))
                Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    Text(track.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        track.artists,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                PlayButton(core, playback, big = false)
                GlyphButton(R.drawable.ic_next, "Próxima", enabled = playback.hasNext, onClick = core::next)
            }
        }
    }
}

/** What stands beside the playing song, or in its place on a narrow screen. */
private enum class Panel { NONE, QUEUE, LYRICS }

/** The large player. On a wide screen the queue or the lyrics stand beside it, and elsewhere in its place. */
@Composable
fun PlayerScreen(core: Core, playback: Playback, open: (Page) -> Unit, close: () -> Unit) {
    val sound by core.sound.collectAsState()
    var chosen by rememberSaveable { mutableStateOf(Panel.NONE) }
    Surface(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.safeDrawingPadding()) {
            val wide = maxWidth >= 720.dp
            val low = maxHeight < 440.dp
            val panel = when {
                chosen == Panel.LYRICS && sound.lyrics -> Panel.LYRICS
                wide || chosen == Panel.QUEUE -> Panel.QUEUE
                else -> Panel.NONE
            }
            fun choose(wanted: Panel) {
                chosen = if (panel == wanted) Panel.NONE else wanted
            }
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlyphButton(R.drawable.ic_chevron_down, "Fechar o player", onClick = close)
                    Text(
                        playback.origin?.name.orEmpty(),
                        Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (sound.lyrics) {
                        GlyphButton(R.drawable.ic_lyrics, "Letra", lit = panel == Panel.LYRICS) {
                            choose(Panel.LYRICS)
                        }
                    }
                    GlyphButton(R.drawable.ic_queue, "Fila", lit = panel == Panel.QUEUE) {
                        choose(Panel.QUEUE)
                    }
                }
                Row(Modifier.weight(1f)) {
                    val side = Modifier.weight(1f).fillMaxHeight()
                    if (wide || panel == Panel.NONE) NowPlaying(core, playback, !low, open, side)
                    when (panel) {
                        Panel.NONE -> Unit
                        Panel.QUEUE -> QueueList(core, side)
                        Panel.LYRICS -> LyricsView(
                            core, playback,
                            // Nobody touches the screen while reading along.
                            if (playback.active) side.keepScreenOn() else side,
                        )
                    }
                }
                if (panel == Panel.LYRICS && !wide && !low) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        SeekBar(core, playback)
                        Controls(core, playback)
                    }
                }
            }
        }
    }
}

@Composable
private fun NowPlaying(
    core: Core,
    playback: Playback,
    covered: Boolean,
    open: (Page) -> Unit,
    modifier: Modifier,
) {
    val track = playback.track ?: return
    val libraries by core.libraries.collectAsState()
    val liked = track.id in libraries[track.provider]?.liked.orEmpty()
    Column(
        modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        // A phone on its side has room for the controls alone.
        if (covered) Cover(
            core,
            track.cover?.let { core.largeCover(track.provider, it) },
            LARGE,
            Modifier.weight(1f, fill = false).padding(horizontal = 24.dp).widthIn(max = 400.dp).aspectRatio(1f),
            shape = RoundedCornerShape(16.dp),
        )
        Row(Modifier.widthIn(max = 480.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    track.name,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleLarge,
                )
                val artist = track.artistRefs.firstOrNull { it.id != null }
                Text(
                    track.artists,
                    Modifier.clickable(enabled = artist != null) {
                        artist?.id?.let { open(Page(PageKind.ARTIST, track.provider, it, artist.name)) }
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            GlyphButton(
                if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                if (liked) "Remover das curtidas" else "Curtir",
                lit = liked,
            ) { core.setLiked(track, !liked) }
        }
        SeekBar(core, playback)
        Controls(core, playback)
    }
}

@Composable
private fun Controls(core: Core, playback: Playback) =
    Row(
        Modifier.widthIn(max = 480.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphButton(
            if (playback.smartShuffle) R.drawable.ic_shuffle_smart else R.drawable.ic_shuffle,
            when {
                playback.smartShuffle -> "Ordem aleatória inteligente"
                playback.shuffle -> "Ordem aleatória"
                else -> "Ordem aleatória desligada"
            },
            lit = playback.shuffle, onClick = core::turnShuffle,
        )
        GlyphButton(R.drawable.ic_previous, "Anterior", onClick = core::previous)
        PlayButton(core, playback, big = true)
        GlyphButton(R.drawable.ic_next, "Próxima", enabled = playback.hasNext, onClick = core::next)
        GlyphButton(
            if (playback.repeat == Repeat.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
            when (playback.repeat) {
                Repeat.OFF -> "Repetição desligada"
                Repeat.ALL -> "Repetindo tudo"
                Repeat.ONE -> "Repetindo esta faixa"
            },
            lit = playback.repeat != Repeat.OFF,
            onClick = core::turnRepeat,
        )
    }

@Composable
private fun SeekBar(core: Core, playback: Playback) = Column(Modifier.widthIn(max = 480.dp)) {
    // Where the thumb is while it is dragged.
    var dragged by remember { mutableStateOf<Float?>(null) }
    val duration = playback.durationMs.toFloat().coerceAtLeast(1f)
    val position = (dragged ?: playback.positionMs.toFloat()).coerceIn(0f, duration)
    Slider(
        value = position,
        onValueChange = { dragged = it },
        onValueChangeFinished = {
            dragged?.let { core.seek(it.toLong()) }
            dragged = null
        },
        valueRange = 0f..duration,
    )
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        val style = MaterialTheme.typography.bodySmall
        Text(clock(position.toLong().toULong()), style = style)
        Text(playback.quality.orEmpty(), style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(clock(playback.durationMs), style = style)
    }
}

@Composable
private fun QueueList(core: Core, modifier: Modifier) {
    val queue by core.queue.collectAsState()
    val upcoming = queue?.upcoming.orEmpty()
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("A seguir", style = MaterialTheme.typography.titleMedium)
            TextButton(core::clearUpcoming, enabled = upcoming.isNotEmpty()) { Text("Limpar") }
        }
        if (upcoming.isEmpty()) {
            Hint("Nada na fila.")
            return@Column
        }
        LazyColumn {
            items(upcoming, key = { it.uid }) { queued ->
                val track = queued.track
                LineRow(
                    track.name,
                    if (queued.reason == QueuedAs.RECOMMENDED) "Recomendada · ${track.artists}" else track.artists,
                    leading = { Cover(core, track.cover, SMALL, Modifier.size(40.dp)) },
                    trailing = {
                        GlyphButton(R.drawable.ic_close, "Tirar ${track.name} da fila") {
                            core.removeQueued(queued.uid)
                        }
                    },
                ) { core.jump(queued.uid) }
            }
        }
    }
}
