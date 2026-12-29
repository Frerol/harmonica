package app.harmonica

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.sonorahq.sonora.core.Lyrics
import org.sonorahq.sonora.core.LyricsLine
import org.sonorahq.sonora.core.LyricsWord
import org.sonorahq.sonora.core.Playback
import org.sonorahq.sonora.core.Status
import kotlin.math.abs

/** How long the sheet stays where a finger left it, in milliseconds. */
private const val LET_GO = 4_000L
/** How far the reckoned position may be off before a report from the player corrects it. */
private const val DRIFT = 150L
/** How far the position is reckoned past the last report, which come every half second. */
private const val AHEAD = 1_500L

/** The lyrics of the playing song, which follow it where they carry times. */
@Composable
fun LyricsView(core: Core, playback: Playback, modifier: Modifier) {
    val track = playback.track ?: return
    val sheet by produceState<Sheet>(Sheet.Searching, track.provider, track.id) {
        value = Sheet.Searching
        core.lyrics(track).collect { value = it }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        when (val now = sheet) {
            Sheet.Searching -> CircularProgressIndicator()
            Sheet.Instrumental -> Hint("Esta faixa é instrumental.")
            Sheet.Missing -> Hint("Nenhuma letra encontrada para esta faixa.")
            is Sheet.Failed -> Hint(now.why)
            is Sheet.Found -> Lines(now.lyrics, reckonedPosition(playback), core::seek)
        }
    }
}

/** The position between two reports of the player, close enough to follow single words. */
@Composable
private fun reckonedPosition(playback: Playback): LongState {
    val position = remember(playback.track?.id) { mutableLongStateOf(playback.positionMs.toLong()) }
    val current by rememberUpdatedState(playback)
    val playing = playback.status == Status.PLAYING
    LaunchedEffect(position, playing) {
        if (!playing) {
            snapshotFlow { current.positionMs.toLong() }.collect { position.longValue = it }
            return@LaunchedEffect
        }
        var told = current.positionMs.toLong()
        var base = told
        var since = SystemClock.elapsedRealtime()
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val report = current.positionMs.toLong()
            if (report != told) {
                told = report
                if (abs(base + now - since - report) > DRIFT) {
                    base = report
                    since = now
                }
            }
            position.longValue = (base + now - since).coerceAtMost(told + AHEAD)
            delay(50)
        }
    }
    return position
}

@Composable
private fun Lines(lyrics: Lyrics, position: LongState, seek: (Long) -> Unit) {
    val list = rememberLazyListState()
    val active by remember(lyrics, position) {
        derivedStateOf {
            if (!lyrics.synced) -1
            else lyrics.lines.indexOfLast { it.startMs.toLong() <= position.longValue }
        }
    }
    // A finger on the sheet keeps it from following the song for a while.
    val dragged by list.interactionSource.collectIsDraggedAsState()
    var held by remember(lyrics) { mutableStateOf(false) }
    LaunchedEffect(dragged) {
        if (dragged) held = true
        else if (held) {
            delay(LET_GO)
            held = false
        }
    }
    var placed by remember(lyrics) { mutableStateOf(false) }
    LaunchedEffect(lyrics, active, held) {
        if (!lyrics.synced || held) return@LaunchedEffect
        val line = active.coerceAtLeast(0)
        if (placed) list.animateScrollToItem(line) else list.scrollToItem(line)
        placed = true
    }
    BoxWithConstraints {
        // The list aligns a line with the end of its upper padding, so that is where it is sung.
        val padding = if (lyrics.synced) {
            PaddingValues(start = 24.dp, end = 24.dp, top = maxHeight * 0.35f, bottom = maxHeight * 0.6f)
        } else PaddingValues(24.dp)
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(if (lyrics.synced) 20.dp else 8.dp),
        ) {
            itemsIndexed(lyrics.lines) { index, line ->
                if (lyrics.synced) {
                    TimedLine(line, index == active, position) {
                        held = false
                        seek(line.startMs.toLong())
                    }
                } else Text(line.text, style = MaterialTheme.typography.titleMedium)
            }
            item { Credits(lyrics) }
        }
    }
}

@Composable
private fun TimedLine(line: LyricsLine, active: Boolean, position: LongState, play: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val quiet = colors.onSurface.copy(alpha = 0.45f)
    val color by animateColorAsState(if (active) colors.onSurface else quiet, label = "line")
    val align = if (line.counter) TextAlign.End else TextAlign.Start
    val small = MaterialTheme.typography.titleMedium
    Column(
        Modifier.fillMaxWidth()
            .clickable(onClickLabel = "Tocar daqui", onClick = play)
            .semantics { selected = active },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Sung(
            line.text.ifBlank { "♪" }, line.words, active, position, color, quiet, align,
            MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        )
        line.under?.let { Sung(it.text, it.words, active, position, color, quiet, align, small) }
        for (voice in line.backing) {
            Sung(voice.text, voice.words, active, position, color, quiet, align, small)
        }
    }
}

/** A text whose words light up one by one on the line that is sung, where they carry times. */
@Composable
private fun Sung(
    text: String,
    words: List<LyricsWord>,
    active: Boolean,
    position: LongState,
    color: Color,
    quiet: Color,
    align: TextAlign,
    style: TextStyle,
) {
    val modifier = Modifier.fillMaxWidth()
    if (!active || words.isEmpty()) {
        Text(text, modifier, color = color, textAlign = align, style = style)
        return
    }
    val ends = remember(text, words) { ends(text, words) }
    val done by remember(words, position) {
        derivedStateOf { words.count { it.startMs.toLong() <= position.longValue } }
    }
    val lit = if (done == 0) 0 else ends[done - 1]
    Text(
        buildAnnotatedString {
            append(text)
            addStyle(SpanStyle(color = color), 0, lit)
        },
        modifier,
        color = quiet,
        textAlign = align,
        style = style,
    )
}

/** Where each of `words` ends in `text`. One that is not in there ends where the last one did. */
private fun ends(text: String, words: List<LyricsWord>): List<Int> {
    var end = 0
    return words.map { word ->
        val bare = word.text.trim()
        val at = text.indexOf(bare, end)
        if (at >= 0) end = at + bare.length
        end
    }
}

/** Where the lyrics come from, as their sources ask for. */
@Composable
private fun Credits(lyrics: Lyrics) {
    val links = LocalUriHandler.current
    val link = lyrics.link?.takeIf { it.startsWith("https://") }
    val lines = listOfNotNull(
        "Letra: ${lyrics.source}",
        lyrics.submitter?.let { "Enviada por ${it.name}" },
        lyrics.writers.takeIf { it.isNotEmpty() }?.joinToString(prefix = "Composição: "),
    )
    Text(
        lines.joinToString("\n"),
        Modifier.padding(top = 24.dp).clickable(enabled = link != null, onClickLabel = "Abrir a fonte") {
            // A device without a browser has nothing to open it with.
            runCatching { links.openUri(link.orEmpty()) }
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
