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
import app.videohook.data.Settings
import app.videohook.data.SongCovers
import app.videohook.data.Status
import app.videohook.data.Web
import app.videohook.engine.EngineEvent
import app.videohook.engine.Failure
import app.videohook.engine.Format
import app.videohook.engine.Id3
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Works through the waiting downloads, a few at a time, and keeps going while the app is in the background. */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = application as HookApp
    private var worker: Job? = null
    private var lastStartId = 0
    private var wakeLock: PowerManager.WakeLock? = null

    /** The downloads that yt-dlp works on, by their ids. One that was just stopped stays here until it is gone. */
    private val running = MutableStateFlow(emptySet<String>())

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        ServiceCompat.startForeground(
            this, Notifications.PROGRESS_ID, Notifications.progress(this, current()),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        intent?.getStringExtra(EXTRA_ID)?.let { id ->
            when (intent.action) {
                ACTION_CANCEL -> app.cancel(id)
                ACTION_PAUSE -> app.pause(id)
            }
        }
        if (intent?.action == ACTION_PAUSE_ALL) app.store.items.value.filter { it.isActive }.forEach { app.pause(it.id) }
        if (worker?.isActive != true) worker = scope.launch { work() }
        return START_NOT_STICKY
    }

    /** Android allows this kind of service about six hours a day and calls this when they run out. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        app.store.items.value.filter { it.isActive }.forEach { item ->
            app.store.change(item.id) { it.copy(status = Status.PAUSED) }
            app.engine.cancel(item.id)
        }
        finish()
    }

    override fun onDestroy() {
        wakeLock?.takeIf { it.isHeld }?.release()
        scope.cancel()
        super.onDestroy()
    }

    private fun current() = app.store.items.value.filter { it.status == Status.RUNNING }

    private suspend fun work() {
        val useful = app.store.items.value.filter { it.keepsPart }.map { it.id }.toSet()
        withContext(Dispatchers.IO) { File(filesDir, "work").listFiles()?.filter { it.name !in useful }?.forEach(File::deleteRecursively) }
        val notifier = scope.launch { refreshNotification() }
        try {
            while (true) {
                if (app.mayDownload.value) {
                    while (running.value.size < app.settings.choices.value.atOnce) {
                        val item = app.store.nextQueued(except = running.value) ?: break
                        holdWakeLock()
                        running.update { it + item.id }
                        scope.launch {
                            try {
                                download(item)
                            } finally {
                                running.update { it - item.id }
                                if (running.value.isEmpty()) wakeLock?.takeIf { it.isHeld }?.release()
                            }
                        }
                    }
                }
                if (running.value.isEmpty() && app.store.nextQueued() == null) break
                // Until another one can start, or until nothing is left. Without Wi-Fi that can be long.
                combine(running, app.store.items, app.mayDownload, app.settings.choices) { running, _, may, choices ->
                    val next = app.store.nextQueued(except = running)
                    if (next == null) running.isEmpty() && app.store.nextQueued() == null else may && running.size < choices.atOnce
                }.first { it }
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
        val folder = app.workFolder(id)
        store.change(id) { it.copy(status = Status.RUNNING, failure = null, failureDetail = null) }
        val wifiGuard = scope.launch {
            app.mayDownload.first { !it }
            // Back to the queue. It continues from the same point once Wi-Fi returns.
            store.change(id) { if (it.status == Status.RUNNING) it.copy(status = Status.QUEUED) else it }
            withContext(Dispatchers.IO) { app.engine.cancel(id) }
        }
        var picture: String? = null
        try {
            val isRunning = { store[id]?.status == Status.RUNNING }
            val files = app.engine.download(id, item.url, item.format, folder, isWanted = isRunning) { event ->
                // Catches a cancel that came just as yt-dlp was starting.
                if (isRunning()) {
                    if (event is EngineEvent.Picture) {
                        picture = event.url
                        savePicture(id, event.url)
                    } else {
                        store.report(id) { it.with(event) }
                    }
                } else {
                    app.engine.cancel(id)
                }
            }
            if (isRunning()) {
                if (files.isEmpty()) {
                    fail(id, Failure.NO_VIDEO)
                } else {
                    store.report(id) { it.copy(processing = true) }
                    val saver = MediaSaver(this, app.settings.choices.value.place)
                    val saved = withContext(Dispatchers.IO) {
                        // The parts of a post have different pictures, and this is the first one's.
                        if (item.format == Format.AUDIO_MP3 && files.size == 1) picture?.let { addCover(files.single(), it) }
                        if (!app.thumbs.file(id).exists()) app.thumbs.saveFrom(files.first(), id)
                        files.map(saver::save)
                    }
                    store.change(id) { it.copy(status = Status.DONE, files = saved, progress = null, processing = false) }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Stopping yt-dlp also ends up here, but by then the item is no longer running.
            Log.w("DownloadService", "Download failed: ${item.url}", e)
            fail(id, reason(e), if (e is YoutubeDLException) Failure.detail(e.message) else e.message)
        } finally {
            wifiGuard.cancel()
            if (store[id]?.keepsPart != true) withContext(Dispatchers.IO) { folder.deleteRecursively() }
        }
        store[id]?.takeIf { it.status == Status.DONE || it.status == Status.FAILED }
            ?.let { Notifications.showResult(this, it) }
    }

    /** Other players and cars show it. The song is fine without. */
    private fun addCover(song: File, address: String) {
        try {
            SongCovers.square(Web.read(address))?.let { Id3.addCover(song, it) }
        } catch (e: Exception) {
            Log.w("DownloadService", "No cover for ${song.name}", e)
        }
    }

    private fun savePicture(id: String, address: String) {
        if (!app.thumbs.file(id).exists()) scope.launch(Dispatchers.IO) { app.thumbs.saveFrom(address, id) }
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
        event is EngineEvent.Length -> copy(seconds = event.seconds)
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
            val waiting = !app.mayDownload.value && current().isEmpty()
            Notifications.notify(this, Notifications.PROGRESS_ID, Notifications.progress(this, current(), waiting))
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
        const val ACTION_PAUSE = "app.videohook.PAUSE"
        const val ACTION_PAUSE_ALL = "app.videohook.PAUSE_ALL"
        const val EXTRA_ID = "id"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
        }
    }
}
