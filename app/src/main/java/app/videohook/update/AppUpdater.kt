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
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException

data class UpdateState(
    val step: Step = Step.IDLE,
    /** The newer version, once one is found. */
    val release: Release? = null,
    val progress: Float = 0f,
    /** The downloaded file, ready to install. */
    val file: File? = null,
    val problem: Problem? = null,
    /** True while the person should see the update window. */
    val prompt: Boolean = false,
    /** True once after a download, to open Android's installer without another tap. */
    val installNow: Boolean = false,
) {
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
                Release.parse(open("$api/releases/latest").inputStream.use { it.reader().readText() }, abis)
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
        _state.update { it.copy(step = UpdateState.Step.DOWNLOADING, progress = 0f, problem = null) }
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
            open(file.url).inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        done += count
                        _state.update { it.copy(progress = (done.toFloat() / file.size).coerceIn(0f, 1f)) }
                    }
                }
            }
            if (!matches(part, file)) throw DamagedException(file.name)
            if (!part.renameTo(target)) throw IOException("Could not keep ${file.name}")
        } finally {
            part.delete()
        }
        target
    }

    private fun matches(saved: File, file: ReleaseFile) = saved.length() == file.size &&
        (file.sha256 == null || saved.inputStream().use(YtDlpUpdater::sha256) == file.sha256)

    private fun open(address: String): HttpURLConnection {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 20_000
        connection.setRequestProperty("User-Agent", "video-hook")
        val code = connection.responseCode
        if (code == HttpURLConnection.HTTP_OK) return connection
        connection.disconnect()
        throw HttpException(code)
    }

    private class HttpException(val code: Int) : IOException("HTTP $code")
    private class DamagedException(name: String) : IOException("$name does not match its published size or checksum")

    companion object {
        private const val REPOSITORY = "karezma11/Video-Doenload"

        /** Inside the cache folder. The file provider shares it with Android's installer. */
        private const val FOLDER = "updates"

        private const val TAG = "AppUpdater"
        private val CHECK_AGAIN_MS = TimeUnit.MINUTES.toMillis(15)
    }
}
