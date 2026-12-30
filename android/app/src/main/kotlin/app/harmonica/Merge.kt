package app.harmonica

import org.sonorahq.sonora.core.Account
import org.sonorahq.sonora.core.Album
import org.sonorahq.sonora.core.ArtistCard
import org.sonorahq.sonora.core.PlaylistRow
import org.sonorahq.sonora.core.SearchResults
import org.sonorahq.sonora.core.Track
import java.text.Collator

/** What the library and the search show. */
data class View(
    /** The slug of the one account on show, or null for all of them. */
    val filter: String? = null,
    val accounts: List<Account> = emptyList(),
    /** What those accounts have saved, as one. */
    val library: Library = Library(),
) {
    /** Whether things of more than one service stand side by side, so that each has to say whose it is. */
    val mixed get() = accounts.size > 1

    /** The service to name on something of `provider`, or null where only one is on show. */
    fun mark(provider: String) = provider.takeIf { mixed }
}

/** Every list as one, by name and in the way the device's language sorts. A single one stays as it is. */
fun <T> sorted(lists: List<List<T>>, name: (T) -> String): List<T> {
    lists.singleOrNull()?.let { return it }
    val collator = Collator.getInstance()
    return lists.flatten()
        .map { collator.getCollationKey(name(it).trim()) to it }
        .sortedBy { it.first }
        .map { it.second }
}

/** The lists as one that takes from each in turn, so that the best finds of all of them lead. */
fun <T> interleaved(lists: List<List<T>>): List<T> {
    lists.singleOrNull()?.let { return it }
    return (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { at -> lists.mapNotNull { it.getOrNull(at) } }
}

/** What several services found, each with its best first. */
fun interleave(found: List<SearchResults>): SearchResults? {
    if (found.size < 2) return found.firstOrNull()
    return SearchResults(
        best = found.firstNotNullOfOrNull { it.best },
        tracks = interleaved(found.map { it.tracks }),
        albums = interleaved(found.map { it.albums }),
        artists = interleaved(found.map { it.artists }),
        playlists = interleaved(found.map { it.playlists }),
    )
}

/**
 * Makes one library of several. It keeps the lists it sorted last and sorts one again only once an
 * account has a new one, since liking a song changes a library too. For use from one thread at a time.
 */
class Merger {
    private val songs = Shelf<Track> { lists -> sorted(lists) { it.name } }
    private val albums = Shelf<Album> { lists -> sorted(lists) { it.name } }
    private val artists = Shelf<ArtistCard> { lists -> sorted(lists) { it.name } }

    fun merge(libraries: List<Library>): Library {
        libraries.singleOrNull()?.let { return it }
        val pinned = libraries.flatMapTo(HashSet()) { it.pinned }
        return Library(
            songs = songs.of(libraries.map { it.songs }),
            liked = libraries.flatMapTo(HashSet()) { it.liked },
            albums = albums.of(libraries.map { it.albums }),
            artists = artists.of(libraries.map { it.artists }),
            playlists = playlists(libraries.map { it.playlists }, pinned),
            pinned = pinned,
            refreshing = libraries.any { it.refreshing },
        )
    }

    /** The pinned ones of every account lead, in the order each account has them. */
    private fun playlists(lists: List<List<PlaylistRow>>, pinned: Set<String>): List<PlaylistRow> {
        val (first, others) = lists
            .map { rows -> rows.partition { it is PlaylistRow.Playlist && it.playlist.id in pinned } }
            .unzip()
        return first.flatten() + sorted(others) {
            when (it) {
                is PlaylistRow.Folder -> it.folder.name
                is PlaylistRow.Playlist -> it.playlist.name
            }
        }
    }

    private class Shelf<T>(private val join: (List<List<T>>) -> List<T>) {
        private var parts = emptyList<List<T>>()
        private var joined = emptyList<T>()

        fun of(lists: List<List<T>>): List<T> {
            val same = lists.size == parts.size && lists.indices.all { lists[it] === parts[it] }
            if (!same) {
                joined = join(lists)
                parts = lists
            }
            return joined
        }
    }
}
