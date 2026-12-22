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
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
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

/** Runs yt-dlp. Only one download or update happens at a time. */
class DownloadEngine(private val context: Context) {
    private val prefs = context.getSharedPreferences("engine", Context.MODE_PRIVATE)
    private val updater = YtDlpUpdater(context)

    // An update replaces the yt-dlp file, so it must never overlap a running download.
    private val lock = Mutex()
    private var prepared = false

    private val _status = MutableStateFlow(EngineStatus())
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    /** Unpacks Python and FFmpeg on first use, then updates yt-dlp if the last check is a day old. */
    suspend fun prepare() = lock.withLock { prepareLocked() }

    suspend fun updateNow() = lock.withLock {
        prepareLocked(checkForUpdate = false)
        updateLocked()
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
    ): List<File> = lock.withLock {
        prepareLocked()
        if (!isWanted()) return@withLock emptyList()
        withContext(Dispatchers.IO) {
            if (Links.isYouTube(url)) {
                try {
                    return@withContext run(id, url, YtDlpArgs.build(format, outputDir, quickYouTube = true), format, onEvent)
                } catch (e: YoutubeDLException) {
                    if (!isWanted()) return@withContext emptyList()
                    if (Failure.of(e.message) !in WORTH_FULL_ATTEMPT) throw e
                    Log.w(TAG, "Quick attempt failed for $url", e)
                    outputDir.deleteRecursively()
                }
            }
            run(id, url, YtDlpArgs.build(format, outputDir), format, onEvent)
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
            YoutubeDL.getInstance().execute(YoutubeDLRequest(url).addCommands(args), id) { _, _, line ->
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

    /** Does nothing unless [id] is the download that is running. */
    fun cancel(id: String) {
        // Listed first, so that the next download's processes are never among them.
        val processes = EngineProcesses.running()
        if (YoutubeDL.getInstance().destroyProcessById(id)) EngineProcesses.stop(processes)
    }

    private suspend fun prepareLocked(checkForUpdate: Boolean = true) {
        if (!prepared) {
            _status.update { it.copy(busy = EngineStatus.Busy.PREPARING) }
            try {
                withContext(Dispatchers.IO) {
                    // Left over from a run that Android ended in the middle of a download.
                    EngineProcesses.stop(EngineProcesses.running())
                    YoutubeDL.getInstance().init(context)
                    FFmpeg.getInstance().init(context)
                    _status.update { it.copy(version = updater.version()) }
                }
                prepared = true
            } catch (e: YoutubeDLException) {
                _status.update { it.copy(updateFailed = true) }
                throw e
            } finally {
                _status.update { it.copy(busy = null) }
            }
        }
        val age = System.currentTimeMillis() - prefs.getLong(LAST_CHECK, 0)
        if (checkForUpdate && (age < 0 || age > CHECK_EVERY_MS)) updateLocked()
    }

    /** A failed update is not fatal: the installed yt-dlp may still work. */
    private suspend fun updateLocked() {
        _status.update { it.copy(busy = EngineStatus.Busy.UPDATING) }
        val failed = withContext(Dispatchers.IO) {
            try {
                updater.update()
                prefs.edit().putLong(LAST_CHECK, System.currentTimeMillis()).apply()
                false
            } catch (e: IOException) {
                Log.w(TAG, "yt-dlp update failed", e)
                true
            }
        }
        _status.update { EngineStatus(version = updater.version() ?: it.version, updateFailed = failed) }
    }

    private companion object {
        const val TAG = "DownloadEngine"
        const val LAST_CHECK = "last_update_check"
        val WORTH_FULL_ATTEMPT = setOf(Failure.BLOCKED, Failure.NO_VIDEO, Failure.UNAVAILABLE, Failure.UNKNOWN)
        val CHECK_EVERY_MS = TimeUnit.DAYS.toMillis(1)
    }
}
