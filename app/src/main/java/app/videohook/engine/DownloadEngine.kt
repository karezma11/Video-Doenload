package app.videohook.engine

import android.content.Context
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.io.IOException
import java.util.Collections
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class EngineStatus(
    val version: String? = null,
    val busy: Busy? = null,
    val updateFailed: Boolean = false,
) {
    enum class Busy { PREPARING, UPDATING }
}

/** Runs yt-dlp. Several runs can go on together, but an update waits until none does. */
class DownloadEngine(private val context: Context) {
    private val prefs = context.getSharedPreferences("engine", Context.MODE_PRIVATE)
    private val updater = YtDlpUpdater(context)

    // An update replaces yt-dlp, so runs start under this lock and are counted.
    private val lock = Mutex()
    private val runs = AtomicInteger()
    private var prepared = false

    private val updating = Mutex()

    private val _status = MutableStateFlow(EngineStatus())
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    /** Unpacks what yt-dlp needs on first use, and looks for a newer yt-dlp once a day. */
    suspend fun prepare() {
        lock.withLock { prepareLocked() }
        update(::isCheckDue)
        if (!updater.isCompiled()) running { compile() }
    }

    /**
     * Python compiles yt-dlp on its first run. Better now than when someone waits for a video. This
     * link is cut off, which yt-dlp only notices with its YouTube part loaded, but before connecting.
     */
    private suspend fun compile() {
        try {
            read("https://www.youtube.com/watch?v=short", emptyList())
        } catch (_: YoutubeDLException) {
        }
    }

    suspend fun updateNow() {
        lock.withLock { prepareLocked() }
        update { true }
    }

    private suspend fun <T> running(action: suspend () -> T): T {
        lock.withLock { prepareLocked() }
        // The yt-dlp that comes with the app can be too old for some sites. Later updates keep nobody waiting.
        if (wasNeverChecked()) update(::wasNeverChecked)
        lock.withLock {
            installLocked()
            runs.incrementAndGet()
        }
        return try {
            action()
        } finally {
            runs.decrementAndGet()
        }
    }

    /**
     * Downloads into [outputDir] and returns the finished files. Getting ready can take a while,
     * so [isWanted] is asked again just before starting, in case the download was canceled.
     */
    suspend fun download(
        id: String,
        url: String,
        format: Format,
        outputDir: File,
        isWanted: () -> Boolean,
        onEvent: (EngineEvent) -> Unit,
    ): List<File> = running {
        if (!isWanted()) return@running emptyList()
        withContext(Dispatchers.IO) {
            quickThenFull(url, isWanted, { emptyList() }, { outputDir.deleteRecursively() }) { quick ->
                run(id, url, YtDlpArgs.build(format, outputDir, quick), format, onEvent)
            }
        }
    }

    /** Finds out what is at [url]. Canceling the coroutine stops yt-dlp. */
    suspend fun look(url: String): MediaInfo = running {
        val output = quickThenFull(url, { true }, { "" }) { quick -> read(url, YtDlpArgs.info(quick)) }
        InfoParser.info(url, output) ?: throw YoutubeDLException("ERROR: No video formats found")
    }

    suspend fun search(words: String): List<MediaInfo> = running {
        InfoParser.results(read(YtDlpArgs.searchAddress(words), YtDlpArgs.search()))
    }

    /** YouTube has a quick way that nearly always works, and a slow one for when it doesn't. */
    private suspend fun <T> quickThenFull(
        url: String,
        isWanted: () -> Boolean,
        nothing: () -> T,
        beforeFull: () -> Unit = {},
        attempt: suspend (quick: Boolean) -> T,
    ): T {
        if (Links.isYouTube(url)) {
            try {
                return attempt(true)
            } catch (e: YoutubeDLException) {
                if (!isWanted()) return nothing()
                if (Failure.of(e.message) !in WORTH_FULL_ATTEMPT) throw e
                Log.w(TAG, "Quick attempt failed for $url", e)
                beforeFull()
            }
        }
        return attempt(false)
    }

    /** Keeps what yt-dlp works out about YouTube's player script, which takes a phone many seconds. */
    private fun request(address: String, args: List<String>) = YoutubeDLRequest(address)
        .addOption("--cache-dir", File(context.cacheDir, "yt-dlp").path)
        .addCommands(args)

    /** What yt-dlp prints for [args]. */
    private suspend fun read(address: String, args: List<String>): String {
        val id = "read-${UUID.randomUUID()}"
        // The name of the output is never used here. It marks the run for EngineProcesses.
        val request = request(address, args + listOf("-o", id))
        return coroutineScope {
            val output = async(Dispatchers.IO) {
                try {
                    YoutubeDL.getInstance().execute(request, id).out
                } catch (e: YoutubeDL.CanceledException) {
                    throw CancellationException("Stopped", e)
                }
            }
            try {
                output.await()
            } catch (e: CancellationException) {
                withContext(NonCancellable + Dispatchers.IO) { cancel(id) }
                throw e
            }
        }
    }

    private fun run(
        id: String,
        url: String,
        args: List<String>,
        format: Format,
        onEvent: (EngineEvent) -> Unit,
    ): List<File> {
        val finished = Collections.synchronizedSet(LinkedHashSet<File>())
        try {
            YoutubeDL.getInstance().execute(request(url, args), id) { _, _, line ->
                when (val event = OutputParser.parse(line, format.kind)) {
                    null -> Unit
                    is EngineEvent.Finished -> finished += File(event.path)
                    else -> onEvent(event)
                }
            }
        } catch (e: YoutubeDLException) {
            // A post can mix videos with pictures. yt-dlp reports the pictures as errors
            // but still finishes the videos, and those are worth keeping.
            if (finished.none { it.isFile }) throw e
            Log.w(TAG, "Some parts of $url failed", e)
        }
        return finished.filter { it.isFile }
    }

    /** Does nothing unless [id] is running. */
    fun cancel(id: String) {
        // Listed first, because what Python started no longer points to it once it is gone.
        val processes = EngineProcesses.startedFor(id)
        if (YoutubeDL.getInstance().destroyProcessById(id)) EngineProcesses.stop(processes)
    }

    private suspend fun prepareLocked() {
        if (!prepared) {
            _status.update { it.copy(busy = EngineStatus.Busy.PREPARING) }
            try {
                withContext(Dispatchers.IO) {
                    // Left over from a run that Android ended in the middle of a download.
                    EngineProcesses.stop(EngineProcesses.running())
                    YoutubeDL.getInstance().init(context)
                    updater.unpack()
                    FFmpeg.getInstance().init(context)
                    _status.update { it.copy(version = updater.version()) }
                }
                prepared = true
            } catch (e: YoutubeDLException) {
                _status.update { it.copy(updateFailed = true) }
                throw e
            } catch (e: IOException) {
                _status.update { it.copy(updateFailed = true) }
                throw YoutubeDLException("Could not unpack yt-dlp", e)
            } finally {
                _status.update { it.copy(busy = null) }
            }
        }
    }

    /** Runs can go on meanwhile. A failed update is not fatal: the installed yt-dlp may still work. */
    private suspend fun update(isNeeded: () -> Boolean) = updating.withLock {
        if (!isNeeded()) return@withLock
        _status.update { it.copy(busy = EngineStatus.Busy.UPDATING) }
        val failed = withContext(Dispatchers.IO) {
            try {
                updater.fetch()
                lock.withLock { installLocked() }
                prefs.edit().putLong(LAST_CHECK, System.currentTimeMillis()).apply()
                false
            } catch (e: IOException) {
                Log.w(TAG, "yt-dlp update failed", e)
                true
            }
        }
        _status.update { EngineStatus(version = updater.version() ?: it.version, updateFailed = failed) }
    }

    /** Replaces yt-dlp if a newer one is waiting. When something runs, that is left to the next run. */
    private suspend fun installLocked() = withContext(Dispatchers.IO) {
        try {
            if (runs.get() == 0 && updater.install()) _status.update { it.copy(version = updater.version()) }
        } catch (e: IOException) {
            Log.w(TAG, "The newer yt-dlp could not replace the old one", e)
        }
    }

    private fun wasNeverChecked() = prefs.getLong(LAST_CHECK, 0) == 0L

    private fun isCheckDue(): Boolean = System.currentTimeMillis() - prefs.getLong(LAST_CHECK, 0) !in 0..CHECK_EVERY_MS

    private companion object {
        const val TAG = "DownloadEngine"
        const val LAST_CHECK = "last_update_check"
        val WORTH_FULL_ATTEMPT = setOf(Failure.BLOCKED, Failure.NO_VIDEO, Failure.UNAVAILABLE, Failure.UNKNOWN)
        val CHECK_EVERY_MS = TimeUnit.DAYS.toMillis(1)
    }
}
