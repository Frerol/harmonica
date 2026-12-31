package app.harmonica

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.service.media.MediaBrowserService
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.sonorahq.sonora.core.Playback
import org.sonorahq.sonora.core.Status
import org.sonorahq.sonora.core.Track
import kotlin.math.abs

private const val CHANNEL = "playback"
private const val NOTIFICATION = 1
private const val PREVIOUS = "app.harmonica.PREVIOUS"
private const val TOGGLE = "app.harmonica.TOGGLE"
private const val NEXT = "app.harmonica.NEXT"
/** The root of apps that may only control the player. There is nothing in it. */
private const val EMPTY = "empty"
/** The apps that may read the names of the playlists. Android checks that a name is the caller's own. */
private val browsers = setOf("com.waze")

private const val ACTIONS = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
    PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or
    PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
    PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_PLAY_FROM_MEDIA_ID

/** How long a paused player keeps its notification and the process alive. */
private const val PATIENCE_MS = 10 * 60_000L
/** How far the position may be from where the system thinks it is before it is told again. */
private const val DRIFT_MS = 1_500L

/** Whether the listener wants sound, though it may still be loading. */
val Playback.active: Boolean
    get() = status == Status.PLAYING || status == Status.LOADING

/**
 * Keeps the music going while the app is out of sight. It shows the core's player to the system as
 * a media session, which carries the notification, the lock screen and the buttons of headphones.
 * The core plays the sound itself, so audio focus and staying awake are looked after here too.
 *
 * Other apps connect to it as a media browser and get the session to control. It may therefore exist
 * without being started, and outlive [rest] for as long as one of them stays connected.
 */
class PlaybackService : MediaBrowserService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app by lazy { application as HarmonicaApp }
    private val core by lazy { app.core }
    private val shelves by lazy { Shelves(this, core) }
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private lateinit var session: MediaSession
    private lateinit var wake: PowerManager.WakeLock
    private lateinit var wifi: WifiManager.WifiLock

    /** The last start, or null while other apps being connected is all that keeps the service. */
    private var start: Int? = null

    private var shown: Track? = null
    private var art: Bitmap? = null
    private var artLoading: Job? = null
    private var leaving: Job? = null
    private var wasActive = false
    private var hasFocus = false
    /** Whether the music comes back by itself once whatever interrupted it is over. */
    private var resumesOnFocus = false

    private var toldStatus: Status? = null
    private var toldPosition = 0L
    private var toldAt = 0L

    private val focus by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setOnAudioFocusChangeListener(::onFocus, Handler(Looper.getMainLooper()))
            .build()
    }

    /** Headphones were pulled out, and the speaker should not take over. */
    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            resumesOnFocus = false
            core.pause()
        }
    }

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                getString(R.string.playback_channel),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        session = MediaSession(this, "Harmonica").apply {
            setCallback(Buttons(), Handler(Looper.getMainLooper()))
            setSessionActivity(openApp())
            isActive = true
        }
        sessionToken = session.sessionToken
        tellNothing()
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "harmonica:playback")
            .apply { setReferenceCounted(false) }
        @Suppress("DEPRECATION")
        wifi = applicationContext.getSystemService(WifiManager::class.java)
            .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "harmonica:playback")
            .apply { setReferenceCounted(false) }
        val noisy = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(unplugged, noisy, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(unplugged, noisy)
        }
        scope.launch { core.playback.collect { it?.let(::show) } }
        watchShelves()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        start = startId
        val playback = core.playback.value
        // The system expects this soon after every start, whatever the start was for.
        notify(playback)
        when {
            playback?.track == null -> rest()
            // Android 15 and later grant the focus out of sight only to a foreground service.
            playback.active && !hasFocus -> takeFocus()
        }
        when (intent?.action) {
            PREVIOUS -> core.previous()
            TOGGLE -> toggle()
            NEXT -> core.next()
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (core.playback.value?.active != true) rest()
    }

    /**
     * Lets every app in to control the player, and only some to browse. The signature is no help: a
     * patched Waze has another one than the official.
     */
    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?) =
        BrowserRoot(if (clientPackageName in browsers) Place.Root.text else EMPTY, null)

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaBrowser.MediaItem>>) {
        // An app can ask for any place, whatever root it was given. Before Android 9 nobody tells which.
        val allowed = Build.VERSION.SDK_INT >= 28 && currentBrowserInfo.packageName in browsers
        val place = Place.of(parentId)
        if (!allowed || place == null) return result.sendResult(mutableListOf())
        result.detach()
        scope.launch {
            val items = try {
                shelves.at(place)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("Harmonica", "a list for another app did not load: ${error.javaClass.simpleName}")
                emptyList()
            }
            result.sendResult(items.toMutableList())
        }
    }

    /** Has connected apps read again what changes in the accounts and their playlists. */
    private fun watchShelves() {
        scope.launch {
            core.accounts.map { accounts -> accounts.map { it.slug } }.distinctUntilChanged().drop(1)
                .collect { notifyChildrenChanged(Place.Root.text) }
        }
        scope.launch {
            var told = core.libraries.value.mapValues { it.value.playlists }
            core.libraries.collect { libraries ->
                val now = libraries.mapValues { it.value.playlists }
                val changed = now.filter { (slug, rows) -> rows != told[slug].orEmpty() }.keys
                told = now
                changed.forEach { notifyChildrenChanged(Place.Service(it).text) }
            }
        }
    }

    override fun onDestroy() {
        // Refused a start of its own, it ends with the last connection. Nothing would control the music.
        if (core.playback.value?.active == true) core.pause()
        rest()
        scope.cancel()
        unregisterReceiver(unplugged)
        session.release()
        super.onDestroy()
    }

    /**
     * Gives back all that playing took. The service ends with it unless another app is connected, and
     * then plays again from here.
     */
    private fun rest() {
        leaving?.cancel()
        leaving = null
        wasActive = false
        resumesOnFocus = false
        hasFocus = false
        audio.abandonAudioFocusRequest(focus)
        wake.release()
        wifi.release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        // A start still on its way goes on to its own `onStartCommand`.
        start?.let(::stopSelf)
        start = null
    }

    private fun show(playback: Playback) {
        val track = playback.track
        if (track == null) {
            artLoading?.cancel()
            shown = null
            art = null
            tellNothing()
            rest()
            return
        }
        val active = playback.active
        val began = active && !wasActive
        val changed = track != shown || active != wasActive
        wasActive = active

        if (track != shown) describe(track, playback)
        tellPosition(playback, force = changed)
        if (changed && start != null) notify(playback)

        if (active) {
            leaving?.cancel()
            leaving = null
            wake.acquire()
            wifi.acquire()
            // Without a start yet, it is asked for here, and again with every change if refused. The
            // focus then waits for `onStartCommand`.
            val starting = start == null && changed && app.startPlayback()
            if (began && !hasFocus && !starting) takeFocus()
        } else {
            wake.release()
            wifi.release()
            if (leaving == null && (start != null || hasFocus)) {
                leaving = scope.launch {
                    delay(PATIENCE_MS)
                    rest()
                }
            }
        }
    }

    private fun takeFocus() {
        hasFocus = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        // Something like a call holds on to the sound.
        if (!hasFocus) core.pause()
    }

    private fun onFocus(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasFocus = true
                if (resumesOnFocus) core.resume()
                resumesOnFocus = false
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasFocus = false
                resumesOnFocus = false
                core.pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                // The request stands, and the system says when the focus is back.
                resumesOnFocus = core.playback.value?.active == true
                core.pause()
            }
            // The system turns the volume down by itself for a sound that may duck it.
        }
    }

    private fun toggle() {
        resumesOnFocus = false
        core.toggle()
    }

    private fun describe(track: Track, playback: Playback) {
        val sameCover = track.cover != null && track.cover == shown?.cover
        shown = track
        if (!sameCover) art = null
        tellTrack(track, playback)
        if (sameCover) return
        artLoading?.cancel()
        val address = track.cover ?: return
        artLoading = scope.launch {
            art = core.covers.load(address, 512) ?: return@launch
            core.playback.value?.let {
                tellTrack(track, it)
                if (start != null) notify(it)
            }
        }
    }

    private fun tellTrack(track: Track, playback: Playback) {
        val duration = playback.durationMs.takeIf { it > 0u } ?: track.durationMs
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, track.name)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artists)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, track.album)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, duration.toLong())
                .apply { art?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) } }
                .build(),
        )
    }

    /** What a session says while there is no song: that it can be told to play. */
    private fun tellNothing() {
        toldStatus = null
        session.setMetadata(null)
        session.setPlaybackState(
            PlaybackState.Builder()
                .setState(PlaybackState.STATE_NONE, 0, 0f)
                .setActions(ACTIONS)
                .build(),
        )
    }

    /** The system counts the seconds itself, so it only hears of what it could not work out. */
    private fun tellPosition(playback: Playback, force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        val position = playback.positionMs.toLong()
        val expected = toldPosition + if (toldStatus == Status.PLAYING) now - toldAt else 0
        if (!force && playback.status == toldStatus && abs(position - expected) < DRIFT_MS) return
        toldStatus = playback.status
        toldPosition = position
        toldAt = now
        val state = when (playback.status) {
            Status.PLAYING -> PlaybackState.STATE_PLAYING
            Status.LOADING -> PlaybackState.STATE_BUFFERING
            Status.PAUSED -> PlaybackState.STATE_PAUSED
            Status.IDLE -> PlaybackState.STATE_STOPPED
        }
        session.setPlaybackState(
            PlaybackState.Builder()
                .setState(state, position, if (playback.status == Status.PLAYING) 1f else 0f, now)
                .setActions(ACTIONS)
                .build(),
        )
    }

    private fun notify(playback: Playback?) {
        val track = playback?.track
        val active = playback?.active == true
        val middle = when (active) {
            true -> action(R.drawable.ic_pause, R.string.pause, TOGGLE)
            false -> action(R.drawable.ic_play, R.string.play, TOGGLE)
        }
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(getColor(R.color.ic_launcher_background))
            .setContentTitle(track?.name ?: getString(R.string.app_name))
            .setContentText(track?.artists)
            .setLargeIcon(art)
            .setContentIntent(openApp())
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setOngoing(active)
            .addAction(action(R.drawable.ic_previous, R.string.previous, PREVIOUS))
            .addAction(middle)
            .addAction(action(R.drawable.ic_next, R.string.next, NEXT))
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2),
            )
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIFICATION,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NOTIFICATION, notification)
        }
    }

    private fun action(icon: Int, title: Int, name: String): Notification.Action {
        val intent = Intent(this, PlaybackService::class.java).setAction(name)
        val pending = PendingIntent.getForegroundService(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(
            Icon.createWithResource(this, icon),
            getString(title),
            pending,
        ).build()
    }

    private fun openApp(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    private inner class Buttons : MediaSession.Callback() {
        override fun onPlay() {
            resumesOnFocus = false
            core.resume()
        }

        override fun onPause() {
            resumesOnFocus = false
            core.pause()
        }

        override fun onStop() = onPause()
        override fun onSkipToNext() = core.next()
        override fun onSkipToPrevious() = core.previous()
        override fun onSeekTo(pos: Long) = core.seek(pos)

        override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
            val place = Place.of(mediaId) ?: return
            resumesOnFocus = false
            scope.launch { shelves.play(place) }
        }
    }
}
