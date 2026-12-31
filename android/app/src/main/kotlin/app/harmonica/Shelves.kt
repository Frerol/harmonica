package app.harmonica

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaDescription
import android.media.browse.MediaBrowser.MediaItem
import android.net.Uri
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull
import org.sonorahq.sonora.core.Origin
import org.sonorahq.sonora.core.OriginKind
import org.sonorahq.sonora.core.PlaylistRow

/** How long a list waits for a library that is still on its way, as right after the app was started. */
private const val LIBRARY_MS = 8_000L
/** How long a list waits for its covers. Those that come later are there the next time. */
private const val COVERS_MS = 3_000L
/** How long the lists may take after a library says that it is done. */
private const val SETTLE_MS = 1_000L
/** How long a song waits for the name of its playlist. */
private const val NAME_MS = 2_000L
private const val COVER_SIDE = 128

/** A place in what other apps browse. Its text is the media id they hand back. */
sealed interface Place {
    data object Root : Place
    data class Service(val slug: String) : Place
    data class Folder(val slug: String, val id: String) : Place
    data class Playlist(val slug: String, val id: String) : Place
    data class Liked(val slug: String) : Place

    val text: String
        get() = when (this) {
            Root -> "root"
            is Service -> join("service", slug)
            is Folder -> join("folder", slug, id)
            is Playlist -> join("playlist", slug, id)
            is Liked -> join("liked", slug)
        }

    companion object {
        private fun join(vararg parts: String) = parts.joinToString("/", transform = Uri::encode)

        /** The place a text names, or null for one that did not come from here. */
        fun of(text: String?): Place? {
            val parts = text?.split('/')?.map(Uri::decode) ?: return null
            return when (parts.first() to parts.size) {
                "root" to 1 -> Root
                "service" to 2 -> Service(parts[1])
                "folder" to 3 -> Folder(parts[1], parts[2])
                "playlist" to 3 -> Playlist(parts[1], parts[2])
                "liked" to 2 -> Liked(parts[1])
                else -> null
            }
        }
    }
}

/**
 * The playlists as another app browses them: each account is a folder, with its liked songs and its
 * playlists to play whole. Covers go along as pictures, never as addresses, which may carry a sign-in.
 */
class Shelves(private val context: Context, private val core: Core) {
    /** The names of the playlists handed out, since those inside a folder are in no library. */
    private val names = HashMap<Place.Playlist, String>()

    /** What is at `place`. For the main thread. */
    suspend fun at(place: Place): List<MediaItem> = when (place) {
        Place.Root -> core.accounts.value.map { account ->
            item(Place.Service(account.slug), account.service, null, null, MediaItem.FLAG_BROWSABLE)
        }
        is Place.Service -> {
            val rows = rows(place.slug, LIBRARY_MS)
            val signedIn = core.accounts.value.any { it.slug == place.slug && it.authenticated }
            val liked = item(
                Place.Liked(place.slug), "Músicas curtidas", null, picture(R.drawable.ic_heart_filled),
                MediaItem.FLAG_PLAYABLE,
            )
            listOf(liked).filter { signedIn } + items(rows)
        }
        is Place.Folder -> items(core.folder(place.slug, place.id))
        is Place.Playlist, is Place.Liked -> emptyList()
    }

    /** Plays the whole of `place`. What is not there any more does nothing. For the main thread. */
    suspend fun play(place: Place) {
        when (place) {
            is Place.Playlist -> if (known(place.slug)) {
                val origin = Origin(OriginKind.PLAYLIST, place.id, name(place))
                core.playCollection(place.slug, origin, emptyList(), false)
            }
            is Place.Liked -> if (known(place.slug)) {
                val songs = core.libraries.value[place.slug]?.songs.orEmpty()
                core.playCollection(place.slug, Origin(OriginKind.LIBRARY, "", "Biblioteca"), songs, false)
            }
            Place.Root, is Place.Service, is Place.Folder -> Unit
        }
    }

    private fun known(slug: String) = core.accounts.value.any { it.slug == slug }

    private suspend fun name(place: Place.Playlist): String = names[place]
        ?: rows(place.slug, NAME_MS).firstNotNullOfOrNull { row ->
            (row as? PlaylistRow.Playlist)?.playlist?.takeIf { it.id == place.id }?.name
        }.orEmpty()

    /** The playlists of an account, once its library is in or `wait` is over. */
    private suspend fun rows(slug: String, wait: Long): List<PlaylistRow> {
        withTimeoutOrNull(wait) {
            val library = core.libraries.map { it[slug] }.filterNotNull()
                .first { it.playlists.isNotEmpty() || !it.refreshing }
            // The lists of a library come a moment after it says that it is done, if there are any.
            if (library.playlists.isEmpty()) withTimeoutOrNull(SETTLE_MS) {
                core.libraries.first { !it[slug]?.playlists.isNullOrEmpty() }
            }
        }
        return core.libraries.value[slug]?.playlists.orEmpty()
    }

    private suspend fun items(rows: List<PlaylistRow>): List<MediaItem> {
        val covers = covers(rows.mapNotNull { (it as? PlaylistRow.Playlist)?.playlist?.cover }.distinct())
        val folder = picture(R.drawable.ic_folder)
        val music = picture(R.drawable.ic_music)
        return rows.map { row ->
            when (row) {
                is PlaylistRow.Folder -> row.folder.let {
                    item(Place.Folder(it.provider, it.id), it.name, null, folder, MediaItem.FLAG_BROWSABLE)
                }
                is PlaylistRow.Playlist -> row.playlist.let {
                    val place = Place.Playlist(it.provider, it.id)
                    names[place] = it.name
                    item(place, it.name, it.owner, covers[it.cover] ?: music, MediaItem.FLAG_PLAYABLE)
                }
            }
        }
    }

    /** The covers that come in time, by their address. */
    private suspend fun covers(addresses: List<String>): Map<String, Bitmap> {
        val found = HashMap<String, Bitmap>()
        withTimeoutOrNull(COVERS_MS) {
            coroutineScope {
                addresses.map { address ->
                    async { core.covers.load(address, COVER_SIDE)?.let { found[address] = it } }
                }.awaitAll()
            }
        }
        return found
    }

    /** An icon as a picture. An app may show the one of another row where there is none. */
    private fun picture(icon: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(COVER_SIDE, COVER_SIDE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(context.getColor(R.color.ic_launcher_background))
        context.getDrawable(icon)?.apply {
            val edge = COVER_SIDE / 4
            setTint(context.getColor(android.R.color.white))
            setBounds(edge, edge, COVER_SIDE - edge, COVER_SIDE - edge)
            draw(canvas)
        }
        return bitmap
    }

    private fun item(place: Place, title: String, subtitle: String?, picture: Bitmap?, flag: Int) = MediaItem(
        MediaDescription.Builder()
            .setMediaId(place.text)
            .setTitle(title)
            .setSubtitle(subtitle)
            .setIconBitmap(picture)
            .build(),
        flag,
    )
}
