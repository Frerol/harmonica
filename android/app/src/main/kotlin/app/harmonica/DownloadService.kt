package app.harmonica

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.sonorahq.sonora.core.DownloadPause
import org.sonorahq.sonora.core.DownloadsLeft

private const val CHANNEL = "downloads"
private const val NOTIFICATION = 2

/** Whether something downloads now or will in a moment, rather than wait for a network. */
val DownloadsLeft?.moving: Boolean
    get() = this != null && pause !is DownloadPause.Offline && pause !is DownloadPause.Metered

/**
 * Keeps the process going while songs download out of sight. The core does the work, and goes on
 * where it stopped the next time the app runs, so this may end at any time.
 */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val core by lazy { (application as HarmonicaApp).core }
    private lateinit var wake: PowerManager.WakeLock
    private lateinit var wifi: WifiManager.WifiLock

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                getString(R.string.download_channel),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "harmonica:downloads")
            .apply { setReferenceCounted(false) }
        @Suppress("DEPRECATION")
        wifi = applicationContext.getSystemService(WifiManager::class.java)
            .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "harmonica:downloads")
            .apply { setReferenceCounted(false) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // The system expects this soon after every start, even when all is done by now.
        val notification = describe(core.downloadsLeft.value)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION, notification)
        }
        if (wake.isHeld) return START_NOT_STICKY
        wake.acquire()
        wifi.acquire()
        scope.launch {
            core.downloadsLeft.collect { left ->
                if (left.moving) {
                    getSystemService(NotificationManager::class.java).notify(NOTIFICATION, describe(left))
                } else stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    /** Android gives this kind of service some hours a day, and ends the app that goes on. */
    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun onDestroy() {
        scope.cancel()
        wake.release()
        wifi.release()
        super.onDestroy()
    }

    private fun describe(left: DownloadsLeft?): Notification {
        val open = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_download)
            .setColor(getColor(R.color.ic_launcher_background))
            .setContentTitle(getString(R.string.downloading))
            .setContentText(left?.let { songs(it.songs.toInt()) })
            .setProgress(100, ((left?.share ?: 0f) * 100).toInt(), left == null)
            .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE))
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }
}
