package app.harmonica

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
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
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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
 */
class PlaybackService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val core by lazy { (application as HarmonicaApp).core }
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private lateinit var session: MediaSession
    private lateinit var wake: PowerManager.WakeLock
    private lateinit var wifi: WifiManager.WifiLock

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

    override fun onBind(intent: Intent?): IBinder? = null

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
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // The system expects this soon after every start, whatever the start was for.
        core.playback.value?.let(::notify) ?: stopSelf()
        when (intent?.action) {
            PREVIOUS -> core.previous()
            TOGGLE -> toggle()
            NEXT -> core.next()
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (core.playback.value?.active != true) stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        unregisterReceiver(unplugged)
        audio.abandonAudioFocusRequest(focus)
        session.release()
        wake.release()
        wifi.release()
        super.onDestroy()
    }

    private fun show(playback: Playback) {
        val track = playback.track
        if (track == null) {
            stopSelf()
            return
        }
        val active = playback.active
        val started = active && !wasActive
        val changed = track != shown || active != wasActive
        wasActive = active

        if (track != shown) describe(track, playback)
        tellPosition(playback, force = changed)
        if (changed) notify(playback)

        if (active) {
            leaving?.cancel()
            leaving = null
            wake.acquire()
            wifi.acquire()
            if (started && !hasFocus) takeFocus()
        } else if (leaving == null) {
            wake.release()
            wifi.release()
            leaving = scope.launch {
                delay(PATIENCE_MS)
                stopSelf()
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
                notify(it)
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
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or
                        PlaybackState.ACTION_SKIP_TO_NEXT or
                        PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO,
                )
                .build(),
        )
    }

    private fun notify(playback: Playback) {
        val track = playback.track
        val middle = when (playback.active) {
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
            .setOngoing(playback.active)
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
    }
}
