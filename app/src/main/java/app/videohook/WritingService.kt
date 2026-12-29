package app.videohook

import android.app.ActivityManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.videohook.data.Settings
import app.videohook.speech.Scribe
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Lets recordings be written down, and what is needed for that be downloaded, while the screen is off or another app is open. The work itself is done by [NoteWriter] and [Scribe]. */
class WritingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = application as HookApp
    private var watch: Job? = null

    /** The number of the last order to start. */
    private var latest = 0

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latest = startId
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            // ServiceCompat only knows the types up to Android 14 and would pass on none, which Android answers with a crash.
            startForeground(Notifications.WRITING_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
        } else {
            ServiceCompat.startForeground(this, Notifications.WRITING_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        }
        if (intent?.action == ACTION_STOP) stopAll()
        if (watch?.isActive != true) watch = scope.launch { watch() }
        return START_NOT_STICKY
    }

    private fun notification() = Notifications.writing(this, app.writer.state.value, app.scribe.model.value)

    private fun stopAll() {
        app.writer.stop()
        app.scribe.stopFetching()
    }

    private suspend fun watch() {
        val wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "videohook:writing").apply { setReferenceCounted(false) }
        var renewAt = 0L
        var wrote = false
        try {
            while (app.writer.state.value.active || app.scribe.model.value is Scribe.Model.Coming) {
                wrote = wrote || app.writer.state.value.active
                if (SystemClock.elapsedRealtime() >= renewAt) {
                    wakeLock.acquire(TimeUnit.MINUTES.toMillis(10))
                    renewAt = SystemClock.elapsedRealtime() + TimeUnit.MINUTES.toMillis(5)
                }
                Notifications.notify(this, Notifications.WRITING_ID, notification())
                // Android drops updates that come faster than a few in a second.
                delay(700)
            }
        } finally {
            wakeLock.release()
        }
        val written = app.writer.state.value.written
        if (wrote && written > 0 && !isOnScreen()) Notifications.showWritten(this, written)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        // Unless something new has been ordered by now.
        stopSelf(latest)
    }

    private fun isOnScreen() =
        ActivityManager.RunningAppProcessInfo().also(ActivityManager::getMyMemoryState).importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND

    /** Android allows this kind of service about six hours a day and calls this when they run out. Someone with years of recordings can go on the next day. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        val left = app.writer.state.value.left
        stopAll()
        if (left > 0) Notifications.showWritingPaused(this, left)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "app.videohook.STOP_WRITING"

        fun start(context: Context) = ContextCompat.startForegroundService(context, Intent(context, WritingService::class.java))
    }
}
