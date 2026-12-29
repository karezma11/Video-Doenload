package app.videohook

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.videohook.data.Settings
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Lets an edited video be written to its end while the screen is off or another app is open. The work itself is done by [MovieSaver]. */
class SavingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = application as HookApp
    private var watch: Job? = null
    private val wakeLock by lazy { getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "videohook:movie").apply { setReferenceCounted(false) } }

    /** The number of the last order to start. */
    private var latest = 0

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latest = startId
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            // ServiceCompat only knows the types up to Android 14 and would pass on none, which Android answers with a crash.
            startForeground(Notifications.MOVIE_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
        } else {
            ServiceCompat.startForeground(this, Notifications.MOVIE_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        }
        if (intent?.action == ACTION_STOP) app.movies.stop()
        if (watch?.isActive != true) watch = scope.launch { watch() }
        return START_NOT_STICKY
    }

    private fun notification() = app.movies.work.value.let { Notifications.movie(this, it?.name.orEmpty(), it?.done ?: 0f, it?.gif == true) }

    private suspend fun watch() {
        wakeLock.acquire(TimeUnit.HOURS.toMillis(3))
        while (true) {
            val work = app.movies.work.value
            if (work == null || work.isOver) {
                // Whoever has the editor open sees it there.
                if (work != null && EditorActivity.watched != work.project && Notifications.areAllowed(this)) {
                    Notifications.showMovie(this, work.name, work.saved != null, work.gif)
                    app.movies.seen()
                }
                break
            }
            Notifications.notify(this, Notifications.MOVIE_ID, notification())
            // Android drops updates that come faster than a few in a second.
            delay(700)
        }
        wakeLock.release()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        // Unless the next video has been ordered by now.
        stopSelf(latest)
    }

    /** Android allows this kind of service about six hours a day and calls this when they run out. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        app.movies.stop()
        stopSelf()
    }

    override fun onDestroy() {
        if (wakeLock.isHeld) wakeLock.release()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "app.videohook.STOP_SAVING"

        fun start(context: Context) = ContextCompat.startForegroundService(context, Intent(context, SavingService::class.java))
    }
}
