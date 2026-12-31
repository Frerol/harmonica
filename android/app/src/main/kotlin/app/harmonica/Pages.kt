package app.harmonica

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.sonorahq.sonora.core.Album
import org.sonorahq.sonora.core.Origin
import org.sonorahq.sonora.core.OriginKind
import org.sonorahq.sonora.core.PlaylistRow
import org.sonorahq.sonora.core.Track

enum class Tab { LIBRARY, SEARCH, SETTINGS }

enum class PageKind { ALBUM, PLAYLIST, ARTIST, FOLDER, EQUALIZER, SERVICES }

/** A page that opens on top of a tab. */
data class Page(val kind: PageKind, val provider: String, val id: String, val name: String)

/** What an open page shows. */
data class Detail(
    val title: String,
    val subtitle: String = "",
    val cover: String? = null,
    /** What the songs play as, or nothing for a page without songs. */
    val origin: Origin? = null,
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val rows: List<PlaylistRow> = emptyList(),
    /** Whether more songs are still on their way. */
    val growing: Boolean = false,
)

/** An open page. It holds what it loaded, so going back to it shows it at once. */
class Entry(val page: Page, val key: String) {
    var detail by mutableStateOf<Detail?>(null)
    var problem by mutableStateOf<String?>(null)
}

/** Where the listener is. It outlives a turn of the screen. */
class Navigator : ViewModel() {
    var tab by mutableStateOf(Tab.LIBRARY)
        private set
    var playerOpen by mutableStateOf(false)
    val stack = mutableStateListOf<Entry>()
    private var opened = 0

    fun go(to: Tab) {
        stack.clear()
        tab = to
    }

    fun back() {
        stack.removeLastOrNull()
    }

    fun open(core: Core, page: Page) {
        playerOpen = false
        if (stack.lastOrNull()?.page == page) return
        val entry = Entry(page, "page-${opened++}")
        stack.add(entry)
        load(core, entry)
    }

    fun load(core: Core, entry: Entry) {
        entry.problem = null
        viewModelScope.launch {
            try {
                read(core, entry)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                entry.detail = entry.detail?.copy(growing = false)
                entry.problem = explain(error)
            }
        }
    }

    private suspend fun read(core: Core, entry: Entry) {
        val page = entry.page
        when (page.kind) {
            PageKind.ALBUM -> {
                val (album, tracks) = core.album(page.provider, page.id)
                entry.detail = Detail(
                    title = album.name,
                    subtitle = listOfNotNull(
                        album.artists,
                        album.year.takeIf { it > 0 }?.toString(),
                        songs(tracks.size),
                    ).joinToString(" · "),
                    cover = album.cover,
                    origin = Origin(OriginKind.ALBUM, page.id, album.name),
                    tracks = tracks,
                )
            }
            PageKind.PLAYLIST -> core.playlist(page.provider, page.id) { playlist, tracks, whole ->
                val count = maxOf(playlist.trackCount.toInt(), tracks.size)
                entry.detail = Detail(
                    title = playlist.name,
                    subtitle = listOf(playlist.owner, songs(count))
                        .filter { it.isNotBlank() }.joinToString(" · "),
                    cover = playlist.cover,
                    origin = Origin(OriginKind.PLAYLIST, page.id, playlist.name),
                    tracks = tracks,
                    growing = !whole,
                )
            }
            PageKind.ARTIST -> {
                val artist = core.artist(page.provider, page.id)
                entry.detail = Detail(
                    title = artist.name,
                    subtitle = artist.monthlyListeners
                        ?.let { "%,d ouvintes mensais".format(it.toLong()) }.orEmpty(),
                    cover = artist.cover,
                    origin = Origin(OriginKind.ARTIST, page.id, artist.name),
                    tracks = artist.topTracks,
                    albums = artist.albums,
                )
            }
            PageKind.FOLDER -> entry.detail = Detail(
                title = page.name,
                rows = core.folder(page.provider, page.id),
            )
            // Its screen reads the settings itself.
            PageKind.EQUALIZER, PageKind.SERVICES -> Unit
        }
    }
}

fun songs(count: Int) = if (count == 1) "1 faixa" else "$count faixas"
