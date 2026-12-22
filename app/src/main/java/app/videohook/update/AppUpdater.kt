package app.videohook.update

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.edit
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
    val hasToken: Boolean = false,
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
    enum class Problem { TOKEN, NETWORK, NO_FILE, DAMAGED }
}

/**
 * Finds and downloads new versions of this app from its GitHub releases. The repository is private,
 * so the person gives the app a token that can only read it. The token never leaves the phone
 * except to [api] itself.
 *
 * Android does the installing, and it refuses a file that isn't signed with this app's own key.
 */
class AppUpdater(
    context: Context,
    private val api: String = "https://api.github.com/repos/$REPOSITORY",
    private val installed: String = BuildConfig.VERSION_NAME,
    private val abis: List<String> = Build.SUPPORTED_ABIS.toList(),
) {
    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val folder = File(context.cacheDir, FOLDER)
    private val lock = Mutex()
    private var lastCheck: Long? = null

    private val token: String? get() = prefs.getString(TOKEN, null)

    private val _state = MutableStateFlow(UpdateState(hasToken = token != null))
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    fun setToken(value: String) {
        prefs.edit { putString(TOKEN, value.trim()) }
        _state.update { UpdateState(hasToken = true) }
    }

    fun setPrompt(shown: Boolean) = _state.update { it.copy(prompt = shown) }

    fun installShown() = _state.update { it.copy(installNow = false) }

    /** For when the app comes to the front. Going back and forth between apps doesn't check every time. */
    suspend fun checkOnOpen() {
        val last = lastCheck
        if (last == null || SystemClock.elapsedRealtime() - last > CHECK_AGAIN_MS) check()
    }

    suspend fun check() = lock.withLock {
        val token = token ?: return@withLock
        if (_state.value.step == UpdateState.Step.READY) return@withLock setPrompt(true)
        _state.update { it.copy(step = UpdateState.Step.CHECKING, problem = null) }
        attempt(UpdateState.Step.IDLE) {
            val release = withContext(Dispatchers.IO) {
                val answer = open("$api/releases/latest", "application/vnd.github+json", token)
                Release.parse(answer.inputStream.use { it.reader().readText() }, abis)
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
        val token = token ?: return@withLock
        val file = _state.value.release?.file
            ?: return@withLock _state.update { it.copy(problem = UpdateState.Problem.NO_FILE) }
        _state.update { it.copy(step = UpdateState.Step.DOWNLOADING, progress = 0f, problem = null) }
        attempt(UpdateState.Step.AVAILABLE) {
            val saved = withContext(Dispatchers.IO) { fetch(file, token) }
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
            // GitHub answers 404 when a token isn't allowed to see a private repository.
            failed(if (e.code in setOf(401, 403, 404)) UpdateState.Problem.TOKEN else UpdateState.Problem.NETWORK)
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

    private suspend fun fetch(file: ReleaseFile, token: String): File = withContext(Dispatchers.IO) {
        val target = File(folder, file.name)
        if (target.exists() && matches(target, file)) return@withContext target
        folder.deleteRecursively()
        folder.mkdirs()
        val part = File(folder, "${file.name}.part")
        try {
            open(file.url, "application/octet-stream", token).inputStream.use { input ->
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

    /** Follows redirects by hand: files sit on another server, which must not get the token. */
    private fun open(address: String, accept: String, token: String): HttpURLConnection {
        var url = URL(address)
        repeat(MAX_REDIRECTS) {
            val connection = url.openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("Accept", accept)
            connection.setRequestProperty("User-Agent", "video-hook")
            if (url.authority == URL(api).authority && url.protocol == URL(api).protocol) {
                connection.setRequestProperty("Authorization", "Bearer $token")
            }
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_OK) return connection
            val next = connection.getHeaderField("Location")
            connection.disconnect()
            if (code !in 300..399 || next == null) throw HttpException(code)
            url = URL(url, next)
        }
        throw IOException("Too many redirects")
    }

    private class HttpException(val code: Int) : IOException("HTTP $code")
    private class DamagedException(name: String) : IOException("$name does not match its published size or checksum")

    companion object {
        const val REPOSITORY = "karezma11/Video-Doenload"

        /** Inside the cache folder. The file provider shares it with Android's installer. */
        const val FOLDER = "updates"

        /** GitHub's page for a new token, filled in except for the choice of repository. */
        val TOKEN_PAGE = "https://github.com/settings/personal-access-tokens/new?name=video-hook-updates" +
            "&target_name=${REPOSITORY.substringBefore('/')}&expires_in=366&contents=read"

        private const val TAG = "AppUpdater"
        private const val TOKEN = "token"
        private const val MAX_REDIRECTS = 5
        private val CHECK_AGAIN_MS = TimeUnit.MINUTES.toMillis(15)
    }
}
