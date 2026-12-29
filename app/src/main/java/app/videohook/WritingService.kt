package app.videohook

import android.app.ActivityManager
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

/** Lets recordings be written down while the screen is off or another app is open. The work itself is done by [NoteWriter]. */
class WritingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = application as HookApp
    private var watch: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING else ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        ServiceCompat.startForeground(this, Notifications.WRITING_ID, Notifications.writing(this, app.writer.state.value), type)
        if (intent?.action == ACTION_STOP) app.writer.stop()
        if (watch?.isActive != true) watch = scope.launch { watch() }
        return START_NOT_STICKY
    }

    private suspend fun watch() {
        wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "videohook:writing").apply { acquire(TimeUnit.HOURS.toMillis(6)) }
        var last: Writing? = null
        while (app.writer.state.value.active) {
            val state = app.writer.state.value
            if (state != last) Notifications.notify(this, Notifications.WRITING_ID, Notifications.writing(this, state))
            last = state
            // Android drops updates that come faster than a few in a second.
            delay(700)
        }
        val written = app.writer.state.value.written
        if (written > 0 && !isOnScreen()) Notifications.showWritten(this, written)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun isOnScreen() =
        ActivityManager.RunningAppProcessInfo().also(ActivityManager::getMyMemoryState).importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND

    /** Android allows this kind of service about six hours a day and calls this when they run out. Someone with years of recordings can go on the next day. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        val left = app.writer.state.value.left
        app.writer.stop()
        if (left > 0) Notifications.showWritingPaused(this, left)
        stopSelf()
    }

    override fun onDestroy() {
        wakeLock?.takeIf { it.isHeld }?.release()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "app.videohook.STOP_WRITING"

        fun start(context: Context) = ContextCompat.startForegroundService(context, Intent(context, WritingService::class.java))
    }
}
