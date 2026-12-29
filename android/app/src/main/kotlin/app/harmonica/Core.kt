package app.harmonica

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.sonorahq.sonora.core.Account
import org.sonorahq.sonora.core.CoreException
import org.sonorahq.sonora.core.Listener
import org.sonorahq.sonora.core.Playback
import org.sonorahq.sonora.core.PlayerNotice
import org.sonorahq.sonora.core.Problem
import org.sonorahq.sonora.core.Queue
import org.sonorahq.sonora.core.SearchResults
import org.sonorahq.sonora.core.SearchSink
import org.sonorahq.sonora.core.SessionNotice
import org.sonorahq.sonora.core.SignInPrompt
import org.sonorahq.sonora.core.SignInPrompts
import org.sonorahq.sonora.core.SignInRequest
import org.sonorahq.sonora.core.Sonora
import org.sonorahq.sonora.core.Together
import org.sonorahq.sonora.core.Track
import org.sonorahq.sonora.model.NativeHost

const val SPOTIFY = "spotify"
const val SUBSONIC = "subsonic"
private const val TAG = "Harmonica"

/** The Rust core and what the screens show of it. One lives as long as the process. */
class Core(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sonora: Sonora
    private var searching: Job? = null

    private val _accounts = MutableStateFlow<List<Account>>(emptyList())
    val accounts = _accounts.asStateFlow()

    private val _playback = MutableStateFlow<Playback?>(null)
    val playback = _playback.asStateFlow()

    private val _results = MutableStateFlow<List<Track>>(emptyList())
    val results = _results.asStateFlow()

    /** The service whose sign-in is under way. */
    private val _signingIn = MutableStateFlow<String?>(null)
    val signingIn = _signingIn.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    init {
        val files = context.filesDir.apply { mkdirs() }
        val caches = context.cacheDir.apply { mkdirs() }
        NativeHost.attach(context.applicationContext, files.path, caches.path)
        sonora = Sonora.start(caches.resolve("core.log").path, files.path, Ears())
        _accounts.value = sonora.accounts()
        for (account in _accounts.value) {
            scope.launch {
                attempt("restore ${account.slug}") { sonora.restore(account.slug) }
                refreshAccounts()
            }
        }
    }

    /** Signs in to Spotify. `open` shows the page it asks for and `done` runs when it is over. */
    fun signInToSpotify(open: (String) -> Unit, done: () -> Unit) =
        signIn(SPOTIFY, SignInRequest.Default, open, done)

    fun signInToSubsonic(server: String, username: String, password: String) =
        signIn(
            SUBSONIC,
            SignInRequest.Credentials(server.trim(), username.trim(), password, null),
            open = {},
            done = {},
        )

    fun cancelSignIn() {
        _signingIn.value?.let(sonora::cancelSignIn)
    }

    fun signOut(slug: String) {
        sonora.signOut(slug)
        _results.value = emptyList()
        refreshAccounts()
    }

    fun search(provider: String, query: String) {
        searching?.cancel()
        _results.value = emptyList()
        if (query.isBlank()) return
        searching = scope.launch {
            val job = coroutineContext[Job]
            val sink = object : SearchSink {
                override fun results(results: SearchResults) {
                    if (job?.isActive == true) _results.value = results.tracks
                }
            }
            attempt("search") { sonora.search(provider, query, sink) }
        }
    }

    fun play(tracks: List<Track>, index: Int) {
        val provider = tracks[index].provider
        _playback.value = sonora.play(provider, tracks.map { it.id }, index.toUInt(), null)
    }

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

    /** The picture at `address`, which the core reads since it may lie on a server at home. */
    suspend fun picture(address: String): Bitmap? = try {
        val bytes = sonora.picture(address)
        withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
    } catch (error: CoreException) {
        Log.w(TAG, "a cover did not load: ${error.javaClass.simpleName}")
        null
    }

    private fun signIn(
        kind: String,
        request: SignInRequest,
        open: (String) -> Unit,
        done: () -> Unit,
    ) {
        val slug = sonora.services().firstOrNull { it.kind == kind }?.slug
        if (slug == null || !_signingIn.compareAndSet(null, slug)) return
        val prompts = object : SignInPrompts {
            override fun prompt(prompt: SignInPrompt) {
                when (prompt) {
                    is SignInPrompt.Url -> open(prompt.url)
                    is SignInPrompt.Window -> open(prompt.url)
                    else -> Log.w(TAG, "unexpected sign-in prompt for $slug")
                }
            }
        }
        scope.launch {
            try {
                attempt("sign in to $slug") { sonora.signIn(slug, request, prompts) }
            } finally {
                _signingIn.value = null
                refreshAccounts()
                done()
            }
        }
    }

    private fun refreshAccounts() {
        _accounts.value = sonora.accounts()
    }

    private suspend fun attempt(what: String, work: suspend () -> Unit) {
        try {
            work()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "$what failed", error)
            _messages.tryEmit(if (error is CoreException.Offline) "Sem resposta do servidor. Confira o endereço, a porta e a rede." else "$what: ${error.message ?: error.javaClass.simpleName}")
        }
    }

    private inner class Ears : Listener {
        override fun playback(playback: Playback) {
            _playback.value = playback
        }

        override fun progress(positionMs: ULong, durationMs: ULong) {
            _playback.update { it?.copy(positionMs = positionMs, durationMs = durationMs) }
        }

        override fun problem(problem: Problem) {
            Log.w(TAG, "playback problem: $problem")
            _messages.tryEmit("Não tocou: $problem")
        }

        override fun queue(queue: Queue) = Unit
        override fun notice(notice: PlayerNotice) = Unit
        override fun session(together: Together) = Unit
        override fun sessionNotice(notice: SessionNotice) = Unit
        override fun sessionFollows(slug: String) = Unit
    }
}
