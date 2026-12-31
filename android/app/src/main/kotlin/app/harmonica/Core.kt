package app.harmonica

import android.content.Context
import android.os.Environment
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import org.sonorahq.sonora.core.Account
import org.sonorahq.sonora.core.AccountWatcher
import org.sonorahq.sonora.core.Album
import org.sonorahq.sonora.core.Arrangement
import org.sonorahq.sonora.core.ArtistCard
import org.sonorahq.sonora.core.CollectionKind
import org.sonorahq.sonora.core.CoreException
import org.sonorahq.sonora.core.DownloadList
import org.sonorahq.sonora.core.DownloadSettings
import org.sonorahq.sonora.core.DownloadUsage
import org.sonorahq.sonora.core.Downloaded
import org.sonorahq.sonora.core.DownloadsLeft
import org.sonorahq.sonora.core.DownloadsListener
import org.sonorahq.sonora.core.DownloadsUnderway
import org.sonorahq.sonora.core.EqualizerPreset
import org.sonorahq.sonora.core.EqualizerSound
import org.sonorahq.sonora.core.LibraryListener
import org.sonorahq.sonora.core.Listener
import org.sonorahq.sonora.core.Lyrics
import org.sonorahq.sonora.core.LyricsAnswer
import org.sonorahq.sonora.core.LyricsListener
import org.sonorahq.sonora.core.Origin
import org.sonorahq.sonora.core.OriginKind
import org.sonorahq.sonora.core.Playback
import org.sonorahq.sonora.core.PlayerNotice
import org.sonorahq.sonora.core.Playlist
import org.sonorahq.sonora.core.PlaylistRow
import org.sonorahq.sonora.core.Problem
import org.sonorahq.sonora.core.Queue
import org.sonorahq.sonora.core.QueuePlace
import org.sonorahq.sonora.core.Repeat
import org.sonorahq.sonora.core.SearchResults
import org.sonorahq.sonora.core.SearchSink
import org.sonorahq.sonora.core.ServerHeader
import org.sonorahq.sonora.core.SessionNotice
import org.sonorahq.sonora.core.Sieve
import org.sonorahq.sonora.core.SignInProblem
import org.sonorahq.sonora.core.SignInPrompt
import org.sonorahq.sonora.core.SignInPrompts
import org.sonorahq.sonora.core.SignInRequest
import org.sonorahq.sonora.core.SongKey
import org.sonorahq.sonora.core.Sonora
import org.sonorahq.sonora.core.StreamAsk
import org.sonorahq.sonora.core.StreamChoice
import org.sonorahq.sonora.core.StreamFormat
import org.sonorahq.sonora.core.StreamLevel
import org.sonorahq.sonora.core.StreamNetwork
import org.sonorahq.sonora.core.Together
import org.sonorahq.sonora.core.Track
import org.sonorahq.sonora.core.takesServerHeader
import org.sonorahq.sonora.model.NativeHost
import java.io.File
import java.util.concurrent.ConcurrentHashMap

const val SPOTIFY = "spotify"
const val SUBSONIC = "subsonic"
const val DEEZER = "deezer"
const val YOUTUBE = "youtube"

/** What the core says when a server with headers of its own redirects to another host. */
private const val LEFT_SERVER = "redirect leaves the server"
private const val TAG = "Harmonica"
private const val FILTER = "filter"
private const val SPARING = "sparing"

private const val CARD = "card"
private const val ON_CARD = "on_card"
private const val PINS = "pins "
private const val PLAYED = "played "

/** How many of the playlists last played are remembered for each account. */
private const val PLAYED_KEPT = 100

/** The highest bitrate a Subsonic server is asked for on a metered network, in kilobits a second. */
private const val SPARING_KBPS = 160u

/** The lists in the order the service keeps them, with nothing left out. */
private val plain = Arrangement(null, Sieve(null, null, null, false, false, false), 0uL)

/** What an account has saved. */
data class Library(
    val songs: List<Track> = emptyList(),
    val liked: Set<String> = emptySet(),
    val albums: List<Album> = emptyList(),
    val artists: List<ArtistCard> = emptyList(),
    /** The pinned ones first. */
    val playlists: List<PlaylistRow> = emptyList(),
    val pinned: Set<String> = emptySet(),
    val refreshing: Boolean = false,
)

/** How everything sounds, for every account. */
data class Sound(
    val normalisation: Boolean = false,
    val gapless: Boolean = true,
    val equalizer: EqualizerSound? = null,
    /** Whether lyrics are shown and looked up at all. */
    val lyrics: Boolean = true,
    /** How each account that is there streams. */
    val streams: List<StreamChoice> = emptyList(),
)

/** The lyrics of a song, as far as their lookup is. */
sealed interface Sheet {
    data object Searching : Sheet
    data object Instrumental : Sheet
    data object Missing : Sheet
    data class Failed(val why: String) : Sheet
    data class Found(val lyrics: Lyrics) : Sheet
}

/** What of an account is on this device. */
data class Saved(
    /** Whether its songs can be downloaded, which nobody knows until it is signed in. */
    val offered: Boolean,
    val list: DownloadList,
    val songs: Set<String>,
)

data class Storage(val settings: DownloadSettings, val usage: DownloadUsage, val places: Places)

/** Where downloads can go, with the bytes free there. [card] is null while no SD card is in. */
data class Places(val onCard: Boolean, val internal: Long, val card: Long?)

data class Search(
    /** What all the services asked found so far. */
    val found: SearchResults? = null,
    val running: Boolean = false,
    /** What went wrong, for each service that did not answer. */
    val problems: List<String> = emptyList(),
    /** Grows whenever the results were dropped for something else than a new query. */
    val round: Int = 0,
)

/** The downloads of the accounts on show, by name. Each collection comes with its account's slug. */
data class Kept(val slugs: List<String>, val songs: List<Track>, val collections: List<Pair<String, Downloaded>>)

fun explain(error: Throwable): String = when (error) {
    is CoreException.Offline -> "Sem resposta do servidor. Confira o endereço e a rede."
    is CoreException.Busy -> "O serviço pediu para ir mais devagar. Tente de novo em instantes."
    is CoreException.Blocked -> "O serviço recusa esta rede."
    is CoreException.NotSignedIn -> "Esta conta não está conectada."
    is CoreException.SignIn -> when (error.problem) {
        SignInProblem.PASSWORD -> "Usuário ou senha incorretos."
        SignInProblem.PREMIUM -> "O Spotify só toca aqui com uma conta Premium."
        SignInProblem.NETWORK -> "Sem resposta do serviço durante o login."
        else -> "O login não deu certo (${error.problem.name.lowercase()})."
    }
    else -> when {
        LEFT_SERVER in error.message.orEmpty() ->
            "O servidor mandou o app para outro endereço, como a página de login do Cloudflare Access. " +
                "Confira os cabeçalhos e se a política aceita token de serviço (Service Auth)."
        else -> "Algo deu errado: ${error.message ?: error.javaClass.simpleName}"
    }
}

private fun explain(problem: Problem): String = when (problem) {
    is Problem.Unavailable -> "Esta faixa não está disponível."
    is Problem.TimedOut -> "A faixa demorou demais para carregar."
    is Problem.Offline -> "Sem conexão. A música volta quando a rede voltar."
    is Problem.Denied -> "O serviço não deixa esta conta tocar no Harmonica."
    is Problem.Stopped -> "Várias faixas seguidas falharam, então a reprodução parou."
    else -> "A faixa não tocou (${problem.javaClass.simpleName})."
}

/** The Rust core and what the screens show of it. One lives as long as the process. */
class Core(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val prefs = context.getSharedPreferences("harmonica", Context.MODE_PRIVATE)
    private val sonora: Sonora
    val covers: Covers

    /** The search under way. It and its results change together, under `searchLock`. */
    private var searching: Job? = null
    private val searchLock = Any()

    private val _accounts = MutableStateFlow<List<Account>>(emptyList())
    val accounts = _accounts.asStateFlow()

    /** The slug of the one account to show, or null for all of them. */
    private val _filter = MutableStateFlow(prefs.getString(FILTER, null))

    private val _playback = MutableStateFlow<Playback?>(null)
    val playback = _playback.asStateFlow()

    private val _queue = MutableStateFlow<Queue?>(null)
    val queue = _queue.asStateFlow()

    private val _results = MutableStateFlow(Search())
    val results = _results.asStateFlow()

    /** The library of every account by its slug, as far as it is in. */
    private val _libraries = MutableStateFlow<Map<String, Library>>(emptyMap())
    val libraries = _libraries.asStateFlow()
    private val libraryReads = ConcurrentHashMap<String, Job>()
    private val merger = Merger()

    /** What the library and the search show. */
    val view = combine(_accounts, _filter, _libraries) { accounts, filter, libraries ->
        val one = accounts.firstOrNull { it.slug == filter && accounts.size > 1 }
        val shown = if (one != null) listOf(one) else accounts
        val library = merger.merge(shown.map { libraries[it.slug] ?: Library(refreshing = true) })
        View(one?.slug, shown, library)
    }.stateIn(scope, SharingStarted.Eagerly, View())

    private val _sound = MutableStateFlow(Sound())
    val sound = _sound.asStateFlow()

    /** The downloads of every account by its slug. */
    private val _saved = MutableStateFlow<Map<String, Saved>>(emptyMap())
    val saved = _saved.asStateFlow()

    /** Those of the accounts on show as one, while a screen looks. Null until they are sorted. */
    val kept = combine(
        _saved, view.map { shown -> shown.accounts.map { it.slug } }.distinctUntilChanged(),
    ) { saved, slugs ->
        val lists = slugs.mapNotNull { saved[it]?.list }
        Kept(
            slugs,
            sorted(lists.map { it.songs }) { it.name },
            sorted(slugs.map { slug -> saved[slug]?.list?.collections.orEmpty().map { slug to it } }) {
                (_, downloaded) -> downloaded.item.name
            },
        )
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), null)

    /** What every account still fetches, by its slug. */
    private val _underway = MutableStateFlow<Map<String, DownloadsUnderway>>(emptyMap())
    val underway = _underway.asStateFlow()

    /** What is on its way over all accounts, or nothing when all is in. */
    private val _downloadsLeft = MutableStateFlow<DownloadsLeft?>(null)
    val downloadsLeft = _downloadsLeft.asStateFlow()

    private val _storage = MutableStateFlow<Storage?>(null)
    val storage = _storage.asStateFlow()

    /** Ask for a read of all downloads, or only of those underway. A burst ends in one read. */
    private val downloadReads = Channel<Unit>(Channel.CONFLATED)
    private val underwayReads = Channel<Unit>(Channel.CONFLATED)

    /** The service whose sign-in is under way. */
    private val _signingIn = MutableStateFlow<String?>(null)
    val signingIn = _signingIn.asStateFlow()

    /** What that sign-in waits for the listener to do. */
    private val _question = MutableStateFlow<Question?>(null)
    val question = _question.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    init {
        val files = context.filesDir.apply { mkdirs() }
        val caches = context.cacheDir.apply { mkdirs() }
        NativeHost.attach(context.applicationContext, files.path, caches.path)
        sonora = Sonora.start(caches.resolve("core.log").path, files.path, Ears())
        findCard()
        covers = Covers(caches.resolve("covers")) { address ->
            // The cover of a download came along with it, so it shows without a network.
            sonora.offlineCover(address)?.let { File(it).readBytes() } ?: sonora.picture(address)
        }
        spareData()
        _sound.value = Sound(lyrics = sonora.lyricsPreferences().on)
        Connection(context.applicationContext, sonora::setNetwork)
        watchDownloads()
        Minter(context.applicationContext, sonora).start(scope)
        refreshAccounts()
        sonora.watchLibrary(object : LibraryListener {
            override fun changed(provider: String) = readLibrary(provider)
        })
        for (account in _accounts.value) {
            scope.launch {
                attempt("restore ${account.slug}") { sonora.restore(account.slug) }
                refreshAccounts()
                openLibrary(account.slug)
            }
        }
        sonora.watchAccounts(object : AccountWatcher {
            override fun returned(slug: String) {
                refreshAccounts()
                openLibrary(slug)
            }

            override fun lapsed(slug: String, problem: SignInProblem) {
                refreshAccounts()
                _messages.tryEmit("A sessão de $slug expirou. Entre de novo em Configurações.")
            }
        })
    }

    /**
     * Asks for smaller streams on metered networks. The core's own choice there still sends a server's
     * files as they are, lossless ones included. It is made once, so that a later choice stands.
     */
    private fun spareData() {
        if (prefs.getBoolean(SPARING, false)) return
        sonora.setStream(SPOTIFY, StreamNetwork.MOBILE, StreamAsk(StreamLevel.NORMAL, null, null))
        sonora.setStream(
            SUBSONIC,
            StreamNetwork.MOBILE,
            StreamAsk(StreamLevel.HIGH, StreamFormat.OPUS, SPARING_KBPS),
        )
        prefs.edit().putBoolean(SPARING, true).apply()
    }

    // Settings

    /** The most decibels bass and treble go up or down. */
    val toneReach get() = sonora.toneReach().toFloat()

    /** Reads every setting again. */
    @Synchronized
    fun readSettings() {
        val streams = _accounts.value.mapNotNull { account ->
            // The core tells this of the account on show alone. Going from one account to another
            // stops the music, and going there from none does not.
            sonora.showAccount(null)
            sonora.showAccount(account.slug)
            sonora.preferences().stream
        }
        sonora.showAccount(null)
        val preferences = sonora.preferences()
        _sound.value = Sound(
            normalisation = preferences.normalisation == true,
            gapless = preferences.gapless == true,
            equalizer = preferences.equalizer,
            lyrics = preferences.lyrics.on,
            streams = streams,
        )
    }

    fun setNormalisation(on: Boolean) {
        sonora.setNormalisation(on)
        readSettings()
    }

    fun setGapless(on: Boolean) {
        sonora.setGapless(on)
        readSettings()
    }

    fun setLyrics(on: Boolean) {
        sonora.setLyrics(on)
        readSettings()
    }

    fun setStream(kind: String, network: StreamNetwork, ask: StreamAsk) {
        sonora.setStream(kind, network, ask)
        readSettings()
    }

    fun setEqualizer(on: Boolean) = equalize { sonora.setEqualizer(on) }

    fun setLimiter(on: Boolean) = equalize { sonora.setLimiter(on) }

    fun playPreset(preset: EqualizerPreset) = equalize { sonora.playPreset(preset) }

    fun playDrawnCurve() = equalize { sonora.playDrawnCurve() }

    /** Moves one band and turns the equalizer on. `settled` says that the finger let go of it. */
    fun drawBand(band: Int, gain: Double, settled: Boolean) = equalize {
        val equalizer = _sound.value.equalizer ?: return@equalize
        if (!equalizer.on) sonora.setEqualizer(true)
        val gains = equalizer.gains.mapIndexed { at, old -> if (at == band) gain else old }
        sonora.drawCurve(gains, settled)
    }

    fun setTone(bass: Double? = null, treble: Double? = null, settled: Boolean) = equalize {
        val equalizer = _sound.value.equalizer ?: return@equalize
        sonora.setTone(bass ?: equalizer.bass, treble ?: equalizer.treble, settled)
    }

    /** Takes every change of the curve and the tone back, and leaves the equalizer on or off. */
    fun flatten() = equalize {
        val on = _sound.value.equalizer?.on == true
        sonora.playPreset(EqualizerPreset.FLAT)
        sonora.setTone(0.0, 0.0, true)
        sonora.setEqualizer(on)
    }

    private inline fun equalize(change: () -> Unit) {
        change()
        val equalizer = sonora.preferences().equalizer
        _sound.update { it.copy(equalizer = equalizer) }
    }

    // Accounts

    /** Signs in to Spotify. `open` shows the page it asks for and `done` runs when it is over. */
    fun signInToSpotify(open: (String) -> Unit, done: () -> Unit) =
        signIn(SPOTIFY, SignInRequest.Default, open, done)

    /** Whether a server can be sent this header. */
    fun takesHeader(header: ServerHeader) = takesServerHeader(header)

    /** Signs in to a Subsonic server. `headers` go with every request to it. */
    fun signInToSubsonic(
        server: String,
        username: String,
        password: String,
        headers: List<ServerHeader>,
    ) =
        signIn(
            SUBSONIC,
            SignInRequest.Credentials(server.trim(), username.trim(), password, null, headers),
            open = {},
            done = {},
        )

    /** Signs in to Deezer on its own page, which [question] then holds. */
    fun signInToDeezer() = signIn(DEEZER, SignInRequest.Secret, open = {}, done = {})

    /** Signs in to YouTube Music on Google's page, or goes there without an account as a `guest`. */
    fun signInToYouTube(guest: Boolean) = signIn(
        YOUTUBE, if (guest) SignInRequest.Anonymous else SignInRequest.Secret, open = {}, done = {},
    )

    /** Answers the [question] of the sign-in under way. */
    fun answerSignIn(answer: String) {
        val slug = _signingIn.value ?: return
        _question.value = null
        sonora.answerSignIn(slug, answer)
    }

    fun cancelSignIn() {
        _question.value = null
        _signingIn.value?.let(sonora::cancelSignIn)
    }

    fun signOut(slug: String) {
        sonora.signOut(slug)
        libraryReads.remove(slug)?.cancel()
        _libraries.update { it - slug }
        prefs.edit().remove(PINS + slug).remove(PLAYED + slug).apply()
        stopSearch()
        refreshAccounts()
    }

    /** Shows the account of `slug` alone, or all of them for null. */
    fun choose(slug: String?) {
        if (slug == _filter.value) return
        prefs.edit().putString(FILTER, slug).apply()
        _filter.value = slug
        stopSearch()
    }

    /** Asks again for accounts that could not be reached, as when the app comes to the front. */
    fun wake() = sonora.checkAccounts()

    private fun signIn(
        kind: String,
        request: SignInRequest,
        open: (String) -> Unit,
        done: () -> Unit,
    ) {
        val service = sonora.services().firstOrNull { it.kind == kind } ?: return
        val slug = service.slug
        val page = service.web.takeIf { request == SignInRequest.Secret }
        if (page != null && !showsPages()) {
            _messages.tryEmit("O login precisa do WebView do Android, que falta neste aparelho.")
            return
        }
        if (!_signingIn.compareAndSet(null, slug)) return
        val prompts = object : SignInPrompts {
            override fun prompt(prompt: SignInPrompt) {
                when (prompt) {
                    is SignInPrompt.Url -> open(prompt.url)
                    is SignInPrompt.Window -> open(prompt.url)
                    is SignInPrompt.Secret -> _question.value = page?.let(Question::Web)
                    is SignInPrompt.Accounts -> _question.value = Question.Pick(prompt.kind, prompt.choices)
                    else -> Log.w(TAG, "unexpected sign-in prompt for $slug")
                }
            }
        }
        scope.launch {
            try {
                val through = attempt("sign in to $slug") {
                    if (page != null) forgetPages()
                    sonora.signIn(slug, request, prompts)
                }
                if (through) openLibrary(slug)
            } finally {
                _question.value = null
                if (page != null) forgetPages()
                _signingIn.value = null
                refreshAccounts()
                done()
            }
        }
    }

    private fun refreshAccounts() {
        _accounts.value = sonora.accounts()
        downloadReads.trySend(Unit)
    }

    // Library and pages

    fun openLibrary(slug: String, refresh: Boolean = false) {
        scope.launch {
            amend(slug) { it.copy(refreshing = true) }
            attempt("library of $slug") { sonora.openLibrary(slug, refresh) }
            amend(slug) { it.copy(refreshing = false) }
            readLibrary(slug)
            readPins(slug)
        }
    }

    /** Asks the service for its pins. They are kept, so that they lead without a network too. */
    private suspend fun readPins(slug: String) {
        val pins = quietly { sonora.pinnedPlaylists(slug) } ?: return
        if (pins == pins(slug) || _accounts.value.none { it.slug == slug }) return
        prefs.edit().putString(PINS + slug, pins.joinToString("\n")).apply()
        readLibrary(slug)
    }

    private fun ids(key: String) =
        prefs.getString(key, null)?.lines()?.filter { it.isNotEmpty() }.orEmpty()

    private fun pins(slug: String) = ids(PINS + slug)

    /** The pins in the order they were last played here, then the others as the service has them. */
    private fun pinsByPlay(slug: String): List<String> {
        val pins = pins(slug)
        val played = ids(PLAYED + slug).filter(pins.toSet()::contains)
        return played + (pins - played.toSet())
    }

    /** Remembers that a playlist was played, which moves it ahead of the other pinned ones. */
    private fun notePlay(slug: String, origin: Origin?) {
        if (origin?.kind != OriginKind.PLAYLIST) return
        val played = (listOf(origin.id) + (ids(PLAYED + slug) - origin.id)).take(PLAYED_KEPT)
        prefs.edit().putString(PLAYED + slug, played.joinToString("\n")).apply()
        val places = pinsByPlay(slug).withIndex().associate { (place, id) -> id to place }
        amend(slug) { library ->
            library.copy(playlists = library.playlists.sortedBy {
                (it as? PlaylistRow.Playlist)?.let { row -> places[row.playlist.id] } ?: places.size
            })
        }
    }

    /** Puts the pinned playlists ahead of `rows`, those inside a folder too. */
    private suspend fun pinnedFirst(slug: String, rows: List<PlaylistRow>): List<PlaylistRow> {
        val pins = pinsByPlay(slug)
        if (pins.isEmpty()) return rows
        val known = quietly { sonora.savedIds(slug, false).playlists }.orEmpty().associateBy { it.id }
        val first = pins.mapNotNull(known::get)
        val ids = first.mapTo(HashSet()) { it.id }
        return first.map { PlaylistRow.Playlist(it) } +
            rows.filterNot { it is PlaylistRow.Playlist && it.playlist.id in ids }
    }

    /** Copies the lists of a library over. A burst of changes ends in one read. */
    private fun readLibrary(slug: String) {
        libraryReads.compute(slug) { _, before ->
            before?.cancel()
            scope.launch {
                delay(150)
                val songs = quietly { sonora.librarySongs(slug, plain).rows }
                val liked = quietly { sonora.likedTracks(slug, false) }
                val albums = quietly { sonora.libraryAlbums(slug, plain).rows }
                val artists = quietly { sonora.libraryArtists(slug, plain).rows }
                val playlists = quietly { sonora.libraryPlaylists(slug, plain).rows }
                    ?.let { pinnedFirst(slug, it) }
                amend(slug) { old ->
                    old.copy(
                        songs = songs ?: old.songs,
                        liked = liked?.mapTo(HashSet()) { it.id } ?: old.liked,
                        albums = albums ?: old.albums,
                        artists = artists ?: old.artists,
                        playlists = playlists ?: old.playlists,
                        pinned = pins(slug).toSet(),
                    )
                }
            }
        }
    }

    private fun amend(slug: String, change: (Library) -> Library) =
        _libraries.update { it + (slug to change(it[slug] ?: Library())) }

    fun setLiked(track: Track, liked: Boolean) {
        if (_accounts.value.any { it.slug == track.provider && !it.authenticated }) {
            _messages.tryEmit("Para curtir, entre com uma conta.")
            return
        }
        fun mark(on: Boolean) = amend(track.provider) {
            it.copy(liked = if (on) it.liked + track.id else it.liked - track.id)
        }
        mark(liked)
        scope.launch {
            val done = attempt("like") { sonora.setTrackLiked(track.provider, track.id, liked) }
            if (!done) mark(!liked)
        }
    }

    suspend fun album(provider: String, id: String) = sonora.album(provider, id)

    suspend fun artist(provider: String, id: String) = sonora.artist(provider, id)

    suspend fun folder(provider: String, id: String) = sonora.folderPlaylists(provider, id).orEmpty()

    /** Reads a playlist and hands `show` its first songs, and all of them once they are in. */
    suspend fun playlist(
        provider: String,
        id: String,
        show: (Playlist, List<Track>, whole: Boolean) -> Unit,
    ) {
        val head = sonora.playlist(provider, id)
        show(head.playlist, head.tracks, false)
        sonora.finishPlaylist(provider, id)
        show(head.playlist, sonora.playlistRows(provider, id, plain).rows, true)
    }

    fun largeCover(provider: String, cover: String) = sonora.coverLarge(provider, cover)

    /** Searches every one of `accounts` at once. The results of each show as soon as they are in. */
    fun search(accounts: List<Account>, query: String): Unit = synchronized(searchLock) {
        searching?.cancel()
        if (query.isBlank()) {
            _results.update { Search(round = it.round) }
            return
        }
        _results.update { it.copy(running = true, problems = emptyList()) }
        searching = scope.launch {
            val job = coroutineContext.job
            val found = arrayOfNulls<SearchResults>(accounts.size)
            val problems = arrayOfNulls<String>(accounts.size)
            // The services answer on threads of their own, also after a newer search took over.
            fun tell(running: Boolean, change: () -> Unit = {}): Unit = synchronized(searchLock) {
                if (!job.isActive) return
                change()
                val all = interleave(found.filterNotNull())
                // The results of the search before stay until there are new ones.
                _results.update {
                    it.copy(
                        found = if (running) all ?: it.found else all,
                        running = running,
                        problems = problems.filterNotNull(),
                    )
                }
            }
            coroutineScope {
                accounts.forEachIndexed { at, account ->
                    launch {
                        val sink = object : SearchSink {
                            override fun results(results: SearchResults) = tell(true) { found[at] = results }
                        }
                        try {
                            sonora.search(account.slug, query, sink)
                        } catch (error: CoreException) {
                            Log.w(TAG, "search of ${account.slug} failed: ${error.javaClass.simpleName}")
                            tell(true) { problems[at] = "${account.service}: ${explain(error)}" }
                        }
                    }
                }
            }
            tell(false)
        }
    }

    /** Drops the search and its results. The screen asks again, even if the accounts end up the same. */
    private fun stopSearch() = synchronized(searchLock) {
        searching?.cancel()
        _results.update { Search(round = it.round + 1) }
    }

    /**
     * Looks up the lyrics of `track`. A first find comes early and may be replaced by a better one.
     * The next song's are looked up afterwards, so that they are there when it starts.
     */
    fun lyrics(track: Track): Flow<Sheet> = callbackFlow {
        fun tell(answer: LyricsAnswer) {
            trySend(
                when (answer) {
                    is LyricsAnswer.Found -> Sheet.Found(answer.lyrics)
                    LyricsAnswer.Instrumental -> Sheet.Instrumental
                    LyricsAnswer.Missing -> Sheet.Missing
                },
            )
        }
        val early = object : LyricsListener {
            override fun early(answer: LyricsAnswer) = tell(answer)
        }
        try {
            tell(sonora.lyrics(track.provider, track.id, early))
            sonora.lyricsAhead()
        } catch (error: CoreException) {
            Log.w(TAG, "lyrics failed: ${error.javaClass.simpleName}")
            trySend(Sheet.Failed("Não deu para buscar a letra. Confira a conexão."))
        }
        close()
        awaitClose()
    }.distinctUntilChanged()

    // Downloads

    private fun watchDownloads() {
        sonora.watchDownloads(object : DownloadsListener {
            override fun changed() {
                downloadReads.trySend(Unit)
            }

            override fun progressed() {
                underwayReads.trySend(Unit)
            }
        })
        scope.launch {
            for (ask in downloadReads) {
                _saved.value = _accounts.value.associate { account ->
                    val slug = account.slug
                    val list = sonora.downloads(slug)
                    slug to Saved(
                        sonora.offersDownloads(slug), list, list.songs.mapTo(HashSet()) { it.id },
                    )
                }
                readUnderway()
                delay(300)
            }
        }
        scope.launch {
            for (ask in underwayReads) {
                readUnderway()
                delay(500)
            }
        }
    }

    private fun readUnderway() {
        _underway.value = _accounts.value.associate { it.slug to sonora.downloadsUnderway(it.slug) }
        _downloadsLeft.value = sonora.downloadsLeft()
    }

    fun trackDownload(track: Track) = sonora.trackDownload(track.provider, track.id)

    fun downloadTrack(track: Track) {
        val taken = sonora.downloadTracks(track.provider, listOf(track.id))
        _messages.tryEmit(
            if (taken > 0u) "Baixando: ${track.name}" else "Esta faixa não pode ser baixada.",
        )
    }

    fun removeTrack(track: Track) = sonora.removeDownloadedTracks(track.provider, listOf(track.id))

    fun collectionDownload(provider: String, kind: CollectionKind, id: String) =
        sonora.collectionDownload(provider, kind, id)

    fun downloadCollection(provider: String, kind: CollectionKind, id: String) {
        scope.launch { attempt("download") { sonora.downloadCollection(provider, kind, id) } }
    }

    fun removeCollection(provider: String, kind: CollectionKind, id: String) =
        sonora.removeDownloadedCollection(provider, kind, id)

    fun cancelDownloads(provider: String) {
        sonora.cancelDownloads(provider)
    }

    fun retryDownloads(provider: String) = sonora.retryDownloads(provider)

    fun removeAllDownloads() {
        scope.launch {
            attempt("remove downloads") { sonora.removeAllDownloads() }
            readStorage()
        }
    }

    /** Removes the songs that were kept because they played. The downloads stay. */
    fun clearPlayed() {
        scope.launch {
            attempt("clear played songs") { sonora.clearPlayed() }
            readStorage()
        }
    }

    suspend fun readStorage() {
        val usage = quietly { sonora.downloadUsage() } ?: return
        val card = findCard()
        val places = Places(prefs.getBoolean(ON_CARD, false), context.filesDir.usableSpace, card?.usableSpace)
        _storage.value = Storage(sonora.downloadSettings(), usage, places)
    }

    /**
     * The app's folder on the SD card, or null while none is in. The core is told of the last one seen
     * even then, so that a download meant for the card fails rather than going elsewhere unnoticed.
     */
    private fun findCard(): File? {
        val card = context.getExternalFilesDirs(null).filterNotNull().firstOrNull {
            Environment.isExternalStorageRemovable(it) &&
                Environment.getExternalStorageState(it) == Environment.MEDIA_MOUNTED
        }
        if (card != null) prefs.edit().putString(CARD, card.path).apply()
        sonora.setDownloadCard(card?.path ?: prefs.getString(CARD, null), prefs.getBoolean(ON_CARD, false))
        return card
    }

    /** Sends new downloads to the SD card or to the internal storage. Those there are stay in place. */
    fun setDownloadsOnCard(on: Boolean) {
        prefs.edit().putBoolean(ON_CARD, on).apply()
        _storage.update { it?.copy(places = it.places.copy(onCard = on)) }
        scope.launch {
            findCard()
            readStorage()
        }
    }

    fun setDownloadSettings(settings: DownloadSettings) {
        sonora.setDownloadSettings(settings)
        _storage.update { it?.copy(settings = settings) }
    }

    // Player

    fun play(tracks: List<Track>, index: Int, origin: Origin?) {
        val provider = tracks[index].provider
        _playback.value = when {
            tracks.all { it.provider == provider } ->
                sonora.play(provider, tracks.map { it.id }, index.toUInt(), origin)
            else -> sonora.playMixed(tracks.map(::key), index.toUInt(), false, origin)
        }
        notePlay(provider, origin)
    }

    private fun key(track: Track) = SongKey(track.provider, track.id)

    /** Plays all the songs of a list, which may be of several services. */
    fun playAll(tracks: List<Track>, origin: Origin, shuffled: Boolean) {
        val provider = tracks.firstOrNull()?.provider ?: return
        if (tracks.all { it.provider == provider }) {
            return playCollection(provider, origin, tracks, shuffled)
        }
        if (shuffled) shufflePlainly()
        _playback.value = sonora.playMixed(tracks.map(::key), null, shuffled, origin)
    }

    /** Shuffle stays the way it was left otherwise, which is not what the plain button says. */
    private fun shufflePlainly() {
        if (_playback.value?.smartShuffle == true) sonora.setSmartShuffle(false)
    }

    /** Whether the service of `provider` has songs to mix into a playlist. */
    fun mixesPlaylists(provider: String) =
        _accounts.value.any { it.slug == provider && it.kind == SPOTIFY }

    /**
     * Plays a whole collection, of which `known` are the songs its page shows. `smart` shuffles it with
     * recommendations mixed in, and `shuffled` alone without them.
     */
    fun playCollection(
        provider: String,
        origin: Origin,
        known: List<Track>,
        shuffled: Boolean,
        smart: Boolean = false,
    ) {
        if (shuffled && !smart) shufflePlainly()
        val playback = sonora.playKnown(provider, origin, shuffled, known.map { it.id })
        if (playback != null) {
            _playback.value = if (smart) sonora.setSmartShuffle(true) else playback
            notePlay(provider, origin)
            return
        }
        scope.launch {
            val started = attempt("play") { sonora.playCollection(provider, origin, shuffled) }
            if (!started) return@launch
            if (smart) _playback.value = sonora.setSmartShuffle(true)
            notePlay(provider, origin)
        }
    }

    fun enqueue(track: Track, place: QueuePlace) {
        sonora.queueTracks(track.provider, listOf(track.id), place)
        _messages.tryEmit("Na fila: ${track.name}")
    }

    fun jump(uid: String) {
        _playback.value = sonora.jump(uid)
    }

    fun removeQueued(uid: String) = sonora.removeQueued(uid)

    fun clearUpcoming() = sonora.clearUpcoming()

    fun toggle() {
        _playback.value = sonora.togglePlay()
    }

    fun pause() {
        _playback.value = sonora.pause()
    }

    fun resume() {
        _playback.value = sonora.resume()
    }

    fun next() {
        _playback.value = sonora.next()
    }

    fun previous() {
        _playback.value = sonora.previous()
    }

    fun seek(positionMs: Long) = sonora.seek(positionMs.toULong())

    /** Turns to the next way to shuffle: none, plain and, where the service has it, smart. */
    fun turnShuffle() {
        val now = _playback.value
        _playback.value = when {
            now?.shuffle != true -> sonora.setShuffle(true)
            !now.smartShuffle && now.smartShuffleOffered -> sonora.setSmartShuffle(true)
            else -> sonora.setShuffle(false)
        }
    }

    fun turnRepeat() {
        val next = when (_playback.value?.repeat) {
            Repeat.OFF, null -> Repeat.ALL
            Repeat.ALL -> Repeat.ONE
            Repeat.ONE -> Repeat.OFF
        }
        _playback.value = sonora.setRepeat(next)
    }

    /** Runs `work` and tells the listener when it fails. Answers whether it went through. */
    private suspend fun attempt(what: String, work: suspend () -> Unit): Boolean = try {
        work()
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Log.w(TAG, "$what failed", error)
        val given = error is CoreException.SignIn && error.problem == SignInProblem.CANCELLED
        if (!given) _messages.tryEmit(explain(error))
        false
    }

    private suspend fun <T> quietly(read: suspend () -> T): T? = try {
        read()
    } catch (error: CoreException) {
        Log.w(TAG, "a list did not load: ${error.javaClass.simpleName}")
        null
    }

    private inner class Ears : Listener {
        override fun playback(playback: Playback) {
            _playback.value = playback
        }

        override fun progress(positionMs: ULong, durationMs: ULong) {
            _playback.update { it?.copy(positionMs = positionMs, durationMs = durationMs) }
        }

        override fun queue(queue: Queue) {
            _queue.value = queue
        }

        override fun problem(problem: Problem) {
            Log.w(TAG, "playback problem: $problem")
            _messages.tryEmit(explain(problem))
        }

        override fun notice(notice: PlayerNotice) = Unit
        override fun session(together: Together) = Unit
        override fun sessionNotice(notice: SessionNotice) = Unit
        override fun sessionFollows(slug: String) = Unit
    }
}
