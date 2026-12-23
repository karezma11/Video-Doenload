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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Keeps what yt-dlp works out about YouTube's player script, which takes a phone many seconds. */
    private val cache = File(context.cacheDir, "yt-dlp").path

    private val loaded = LoadedYtDlp.of(context, updater.installed, listOf(YtDlpArgs.info(Effort.LEAST), YtDlpArgs.list()).map(::always))

    // An update replaces yt-dlp, so runs start under this lock and are counted.
    private val lock = Mutex()
    private val runs = AtomicInteger()
    private var prepared = false

    private val updating = Mutex()
    private val turns = Turns()

    private val _status = MutableStateFlow(EngineStatus())
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    /**
     * Unpacks what yt-dlp needs on first use, loads it for the first request, and looks for a newer
     * one once a day.
     */
    suspend fun prepare() {
        lock.withLock { prepareLocked() }
        if (!wasNeverChecked()) loaded.start()
        update(::isCheckDue)
        loaded.start()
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
            withEffort(url, Effort.LESS, isWanted, { emptyList() }, { outputDir.deleteRecursively() }) { effort ->
                run(id, url, YtDlpArgs.build(format, outputDir, effort), format, onEvent)
            }
        }
    }

    /** Finds out what is at [url]. Canceling the coroutine stops yt-dlp. */
    suspend fun look(url: String): MediaInfo = turns.urgently { lookNow(url) }

    private suspend fun lookNow(url: String): MediaInfo = running {
        val channel = if (Links.isYouTube(url)) scope.async { YouTubeChannel.of(url) } else null
        val output = withEffort(url, Effort.LEAST, { true }, { "" }) { effort -> read(url, YtDlpArgs.info(effort)) }
        val info = InfoParser.info(url, output) ?: throw YoutubeDLException("ERROR: No video formats found")
        // Asked at the same time, so it is nearly always here by now. The video matters more.
        if (info.author != null) info else info.copy(author = withTimeoutOrNull(CHANNEL_WAIT_MS) { channel?.await() })
    }

    /** Which subtitles there are for the video at [url]. The languages that matter most come first. */
    suspend fun captions(url: String, languages: List<String>): List<CaptionTrack> = turns.urgently {
        running {
            val output = withEffort(url, Effort.LEAST, { true }, { "" }) { effort -> read(url, YtDlpArgs.captions(languages, effort)) }
            Captions.tracks(output, languages)
        }
    }

    /** The videos of the playlist at [url]. */
    suspend fun playlist(url: String): Listing = turns.urgently {
        running { InfoParser.listing(read(url, YtDlpArgs.list(YtDlpArgs.MOST_LISTED))) ?: throw YoutubeDLException("ERROR: No video formats found") }
    }

    suspend fun search(words: String): List<MediaInfo> = turns.urgently { list(YtDlpArgs.searchAddress(words)) }

    /** Like [search], for when nobody is waiting: it gives way to [look] and [search], and starts over after them. */
    suspend fun searchQuietly(words: String): List<MediaInfo> = turns.quietly { list(YtDlpArgs.searchAddress(words)) }

    /** What YouTube would play after the video called [videoId]. Gives way like [searchQuietly]. */
    suspend fun relatedQuietly(videoId: String): List<MediaInfo> = turns.quietly { list(YtDlpArgs.relatedAddress(videoId)) }

    private suspend fun list(address: String): List<MediaInfo> = running { InfoParser.results(read(address, YtDlpArgs.list())) }

    /** The quick ways to ask YouTube nearly always work. When one doesn't, the next takes over. */
    private suspend fun <T> withEffort(
        url: String,
        first: Effort,
        isWanted: () -> Boolean,
        nothing: () -> T,
        beforeNext: () -> Unit = {},
        attempt: suspend (Effort) -> T,
    ): T {
        val quick = if (Links.isYouTube(url)) Effort.entries.filter { it >= first && it != Effort.FULL } else emptyList()
        for (effort in quick) {
            try {
                return attempt(effort)
            } catch (e: YoutubeDLException) {
                if (!isWanted()) return nothing()
                if (!Failure.isWorthMore(effort, e.message)) throw e
                Log.w(TAG, "$effort was not enough for $url", e)
                beforeNext()
            }
        }
        return attempt(Effort.FULL)
    }

    private fun request(address: String, args: List<String>) =
        YoutubeDLRequest(address).addOption("--cache-dir", cache).addCommands(args)

    /** The library adds the same to the runs it starts. */
    private fun always(args: List<String>): List<String> {
        val programs = context.applicationInfo.nativeLibraryDir
        return listOf("--cache-dir", cache, "--js-runtimes", "quickjs:$programs/libqjs.so", "--ffmpeg-location", "$programs/libffmpeg.so") + args
    }

    /** What yt-dlp prints for [args]. */
    private suspend fun read(address: String, args: List<String>): String =
        loaded.ask(address, always(args)) ?: readAlone(address, args)

    /** For when the loaded yt-dlp has something else to do. */
    private suspend fun readAlone(address: String, args: List<String>): String {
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
            if (runs.get() == 0 && updater.isWaiting()) {
                loaded.stop()
                updater.install()
                _status.update { it.copy(version = updater.version()) }
            }
        } catch (e: IOException) {
            Log.w(TAG, "The newer yt-dlp could not replace the old one", e)
        }
    }

    private fun wasNeverChecked() = prefs.getLong(LAST_CHECK, 0) == 0L

    private fun isCheckDue(): Boolean = System.currentTimeMillis() - prefs.getLong(LAST_CHECK, 0) !in 0..CHECK_EVERY_MS

    private companion object {
        const val TAG = "DownloadEngine"
        const val LAST_CHECK = "last_update_check"
        const val CHANNEL_WAIT_MS = 300L
        val CHECK_EVERY_MS = TimeUnit.DAYS.toMillis(1)
    }
}
