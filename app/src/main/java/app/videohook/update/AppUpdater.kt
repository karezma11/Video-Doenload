package app.videohook.update

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Log
import app.videohook.BuildConfig
import app.videohook.engine.YtDlpUpdater
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException

data class UpdateState(
    val step: Step = Step.IDLE,
    /** The newer version, once one is found. */
    val release: Release? = null,
    /** Bytes that arrived, of [total] that have to. That is less than the file when the installed app has parts of it. */
    val received: Long = 0,
    val total: Long = 0,
    val bytesPerSecond: Long = 0,
    /** The downloaded file, ready to install. */
    val file: File? = null,
    val problem: Problem? = null,
    /** True while the person should see the update window. */
    val prompt: Boolean = false,
    /** True once after a download, to open Android's installer without another tap. */
    val installNow: Boolean = false,
) {
    val progress: Float get() = if (total == 0L) 0f else (received.toFloat() / total).coerceIn(0f, 1f)

    enum class Step { IDLE, CHECKING, CURRENT, AVAILABLE, DOWNLOADING, READY }
    enum class Problem { NOT_PUBLISHED, NETWORK, NO_FILE, DAMAGED }
}

/**
 * Finds and downloads new versions of this app from its GitHub releases. Android does the
 * installing, and it refuses a file that isn't signed with this app's own key.
 */
class AppUpdater(
    context: Context,
    private val api: String = "https://api.github.com/repos/$REPOSITORY",
    private val installed: String = BuildConfig.VERSION_NAME,
    private val abis: List<String> = Build.SUPPORTED_ABIS.toList(),
    private val installedApk: File? = context.applicationInfo.sourceDir?.let(::File),
) {
    private val folder = File(context.cacheDir, FOLDER)
    private val lock = Mutex()
    private var lastCheck: Long? = null

    private val _state = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    fun setPrompt(shown: Boolean) = _state.update { it.copy(prompt = shown) }

    fun installShown() = _state.update { it.copy(installNow = false) }

    /** For when the app comes to the front. Going back and forth between apps doesn't check every time. */
    suspend fun checkOnOpen() {
        val last = lastCheck
        if (last == null || SystemClock.elapsedRealtime() - last > CHECK_AGAIN_MS) check()
    }

    suspend fun check() = lock.withLock {
        if (_state.value.step == UpdateState.Step.READY) return@withLock setPrompt(true)
        _state.update { it.copy(step = UpdateState.Step.CHECKING, problem = null) }
        attempt(UpdateState.Step.IDLE) {
            val release = withContext(Dispatchers.IO) {
                Release.parse(ApkDownload.open("$api/releases/latest").inputStream.use { it.reader().readText() }, abis)
            }
            lastCheck = SystemClock.elapsedRealtime()
            if (Release.isNewer(release.version, than = installed)) {
                _state.update { it.copy(step = UpdateState.Step.AVAILABLE, release = release, prompt = true) }
            } else {
                withContext(Dispatchers.IO) { folder.deleteRecursively() }
                _state.update { it.copy(step = UpdateState.Step.CURRENT, release = null, prompt = false) }
            }
        }
    }

    suspend fun download() = lock.withLock {
        val file = _state.value.release?.file
            ?: return@withLock _state.update { it.copy(problem = UpdateState.Problem.NO_FILE) }
        _state.update { it.copy(step = UpdateState.Step.DOWNLOADING, received = 0, total = 0, bytesPerSecond = 0, problem = null) }
        attempt(UpdateState.Step.AVAILABLE) {
            val saved = withContext(Dispatchers.IO) { fetch(file) }
            _state.update { it.copy(step = UpdateState.Step.READY, file = saved, installNow = true) }
        }
    }

    /** Runs [action] and turns a failure into something to show, going back to [before]. */
    private suspend fun attempt(before: UpdateState.Step, action: suspend () -> Unit) {
        fun failed(problem: UpdateState.Problem?) = _state.update { it.copy(step = before, problem = problem) }
        try {
            action()
        } catch (e: CancellationException) {
            failed(null)
            throw e
        } catch (e: HttpException) {
            Log.w(TAG, "Update failed", e)
            // GitHub also answers 404 for a repository that isn't public.
            val missing = e.code == HttpURLConnection.HTTP_NOT_FOUND
            failed(if (missing) UpdateState.Problem.NOT_PUBLISHED else UpdateState.Problem.NETWORK)
        } catch (e: DamagedException) {
            Log.w(TAG, "Update failed", e)
            failed(UpdateState.Problem.DAMAGED)
        } catch (e: IOException) {
            Log.w(TAG, "Update failed", e)
            failed(UpdateState.Problem.NETWORK)
        } catch (e: JSONException) {
            Log.w(TAG, "Update failed", e)
            failed(UpdateState.Problem.NETWORK)
        }
    }

    private suspend fun fetch(file: ReleaseFile): File = withContext(Dispatchers.IO) {
        val target = File(folder, file.name)
        if (target.exists() && matches(target, file)) return@withContext target
        folder.deleteRecursively()
        folder.mkdirs()
        val part = File(folder, "${file.name}.part")
        try {
            // Without a checksum, nothing would show that a file put together from two is right.
            val first = ApkDownload(file, part, installed = installedApk.takeIf { file.sha256 != null })
            showing(first) { first.run() }
            if (!matches(part, file)) {
                if (!first.reused) throw DamagedException(file.name)
                Log.w(TAG, "${file.name} doesn't match, downloading all of it")
                val whole = ApkDownload(file, part, installed = null)
                showing(whole) { whole.run() }
                if (!matches(part, file)) throw DamagedException(file.name)
            }
            if (!part.renameTo(target)) throw IOException("Could not keep ${file.name}")
        } finally {
            part.delete()
        }
        target
    }

    /** Keeps the state's amounts and speed current during [action]. */
    private suspend fun showing(download: ApkDownload, action: suspend () -> Unit) = coroutineScope {
        val watching = launch {
            val samples = ArrayDeque<Pair<Long, Long>>()
            while (true) {
                val now = System.nanoTime() to download.received
                samples.addLast(now)
                if (samples.size > SPEED_SAMPLES) samples.removeFirst()
                val (since, before) = samples.first()
                val speed = if (now.first > since) (now.second - before) * 1_000_000_000 / (now.first - since) else 0
                _state.update { it.copy(received = now.second, total = download.total, bytesPerSecond = speed) }
                delay(SHOW_EVERY_MS)
            }
        }
        try {
            action()
        } finally {
            watching.cancelAndJoin()
        }
        // A fast download can end before it was looked at even once.
        _state.update { it.copy(received = download.received, total = download.total) }
    }

    private fun matches(saved: File, file: ReleaseFile) = saved.length() == file.size &&
        (file.sha256 == null || saved.inputStream().use(YtDlpUpdater::sha256) == file.sha256)

    private class DamagedException(name: String) : IOException("$name does not match its published size or checksum")

    companion object {
        private const val REPOSITORY = "karezma11/Video-Doenload"

        /** Inside the cache folder. The file provider shares it with Android's installer. */
        private const val FOLDER = "updates"

        private const val TAG = "AppUpdater"
        private const val SHOW_EVERY_MS = 300L

        /** Enough for the last three seconds. */
        private const val SPEED_SAMPLES = 10

        private val CHECK_AGAIN_MS = TimeUnit.MINUTES.toMillis(15)
    }
}
