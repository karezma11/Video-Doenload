package app.videohook

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.videohook.data.DownloadItem
import app.videohook.data.Status
import app.videohook.engine.EngineEvent
import app.videohook.engine.Failure
import app.videohook.engine.MediaSaver
import com.yausername.youtubedl_android.YoutubeDLException
import java.io.File
import java.io.IOException
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Works through the waiting downloads one by one, and keeps going while the app is in the background. */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = application as HookApp
    private val workRoot get() = File(filesDir, "work")
    private var worker: Job? = null
    private var lastStartId = 0
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        ServiceCompat.startForeground(
            this, Notifications.PROGRESS_ID, Notifications.progress(this, current()),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        if (intent?.action == ACTION_CANCEL) intent.getStringExtra(EXTRA_ID)?.let(app::cancel)
        if (worker?.isActive != true) worker = scope.launch { work() }
        return START_NOT_STICKY
    }

    /** Android allows this kind of service about six hours a day and calls this when they run out. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        app.store.items.value.filter { it.isActive }.forEach { item ->
            app.store.change(item.id) { it.copy(status = Status.FAILED, failure = Failure.INTERRUPTED) }
            app.engine.cancel(item.id)
        }
        finish()
    }

    override fun onDestroy() {
        wakeLock?.takeIf { it.isHeld }?.release()
        scope.cancel()
        super.onDestroy()
    }

    private fun current() = app.store.items.value.firstOrNull { it.status == Status.RUNNING }

    private suspend fun work() {
        withContext(Dispatchers.IO) { workRoot.deleteRecursively() }
        val notifier = scope.launch { refreshNotification() }
        try {
            while (true) {
                val item = app.store.nextQueued() ?: break
                holdWakeLock()
                download(item)
            }
        } finally {
            notifier.cancel()
        }
        finish()
    }

    private fun finish() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(lastStartId)
    }

    private suspend fun download(item: DownloadItem) {
        val store = app.store
        val id = item.id
        val folder = File(workRoot, id)
        store.change(id) { it.copy(status = Status.RUNNING) }
        try {
            val isRunning = { store[id]?.status == Status.RUNNING }
            val files = app.engine.download(id, item.url, item.format, folder, isWanted = isRunning) { event ->
                // Catches a cancel that came just as yt-dlp was starting.
                if (isRunning()) store.report(id) { it.with(event) } else app.engine.cancel(id)
            }
            if (isRunning()) {
                if (files.isEmpty()) {
                    fail(id, Failure.NO_VIDEO)
                } else {
                    store.report(id) { it.copy(processing = true) }
                    val saver = MediaSaver(this)
                    val saved = withContext(Dispatchers.IO) { files.map(saver::save) }
                    store.change(id) { it.copy(status = Status.DONE, files = saved, processing = false) }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Stopping yt-dlp also ends up here, but by then the item is no longer running.
            Log.w("DownloadService", "Download failed: ${item.url}", e)
            fail(id, reason(e), if (e is YoutubeDLException) Failure.detail(e.message) else e.message)
        } finally {
            withContext(Dispatchers.IO) { folder.deleteRecursively() }
        }
        store[id]?.takeIf { it.status == Status.DONE || it.status == Status.FAILED }
            ?.let { Notifications.showResult(this, it) }
    }

    private fun reason(e: Exception): Failure = when (e) {
        is SecurityException -> Failure.STORAGE_PERMISSION
        is IOException -> Failure.of(e.message)
        is YoutubeDLException -> Failure.of(e.message)
        else -> Failure.UNKNOWN
    }

    private fun fail(id: String, failure: Failure, detail: String? = null) {
        app.store.change(id) {
            if (it.status == Status.RUNNING) {
                it.copy(status = Status.FAILED, failure = failure, failureDetail = detail, processing = false)
            } else {
                it
            }
        }
    }

    private fun DownloadItem.with(event: EngineEvent): DownloadItem = when {
        status != Status.RUNNING -> this
        event is EngineEvent.Title -> if (title == null) copy(title = event.text) else this
        event is EngineEvent.Progress -> copy(
            progress = event.fraction, bytesPerSecond = event.bytesPerSecond,
            etaSeconds = event.etaSeconds, processing = false,
        )

        else -> copy(processing = true)
    }

    private suspend fun refreshNotification() {
        while (true) {
            // Android drops notification updates that come faster than a few per second.
            delay(1_000)
            current()?.let { Notifications.notify(this, Notifications.PROGRESS_ID, Notifications.progress(this, it)) }
        }
    }

    private fun holdWakeLock() {
        val lock = wakeLock ?: getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "videohook:download")
            .apply { setReferenceCounted(false) }
            .also { wakeLock = it }
        lock.acquire(TimeUnit.HOURS.toMillis(1))
    }

    companion object {
        const val ACTION_CANCEL = "app.videohook.CANCEL"
        const val EXTRA_ID = "id"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
        }
    }
}
