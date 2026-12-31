package app.harmonica

import android.app.Application
import android.app.Service
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class HarmonicaApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    lateinit var core: Core
        private set

    override fun onCreate() {
        super.onCreate()
        core = Core(this)
        scope.launch(Dispatchers.IO) { core.covers.trim() }
        scope.launch {
            core.playback.map { it?.active == true }.distinctUntilChanged().collect { active ->
                if (active) startPlayback()
            }
        }
        scope.launch {
            core.downloadsLeft.map { it.moving }.distinctUntilChanged().collect { moving ->
                if (moving) startService(DownloadService::class.java)
            }
        }
    }

    /** Keeps the music going out of sight. Answers whether Android let the service start. */
    fun startPlayback() = startService(PlaybackService::class.java)

    private fun startService(kind: Class<out Service>): Boolean {
        return try {
            startForegroundService(Intent(this, kind))
            true
        } catch (error: IllegalStateException) {
            // Android refuses this to an app out of sight. A service that runs already is not hurt.
            Log.w("Harmonica", "${kind.simpleName} could not start: ${error.message}")
            false
        }
    }
}
