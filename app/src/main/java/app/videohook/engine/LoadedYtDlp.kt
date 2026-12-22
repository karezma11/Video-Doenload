package app.videohook.engine

import android.content.Context
import android.os.Process
import android.system.OsConstants
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDLException
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * A yt-dlp that stays loaded between requests, one at a time. Starting it takes a phone longer than
 * most requests do. The other side of this is loaded.py.
 */
class LoadedYtDlp(
    private val launch: () -> java.lang.Process,
    private val interrupt: (pid: Int) -> Unit = { Process.sendSignal(it, OsConstants.SIGINT) },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var running: Running? = null
    private var idle: Job? = null

    private inner class Running(val process: java.lang.Process) {
        private val answers: BufferedReader = process.inputStream.bufferedReader()

        /** Arrives when everything is loaded. */
        val pid: Deferred<Int> = scope.async { read().getInt("pid") }

        /** Android ends processes when it needs their memory. */
        fun hasEnded(): Boolean = try {
            process.exitValue()
            true
        } catch (_: IllegalThreadStateException) {
            false
        }

        fun ask(request: JSONObject): JSONObject {
            process.outputStream.write("$request\n".toByteArray())
            process.outputStream.flush()
            return read()
        }

        private fun read(): JSONObject {
            while (true) {
                val line = answers.readLine() ?: throw IOException("yt-dlp ended")
                try {
                    if (line.startsWith("{")) return JSONObject(line)
                } catch (_: JSONException) {
                }
                Log.w(TAG, line)
            }
        }
    }

    /** Loads it ahead of the first request. */
    suspend fun start() = lock.withLock {
        try {
            startLocked()
        } catch (e: IOException) {
            Log.w(TAG, "Could not start yt-dlp", e)
        }
        stopLater()
    }

    suspend fun stop() = lock.withLock { stopLocked() }

    /**
     * What yt-dlp prints for [args], or null if it is busy or broken. Its errors are thrown, as from
     * a run of its own. Canceling the coroutine stops the request.
     */
    suspend fun ask(url: String, args: List<String>): String? {
        if (!lockSoon()) return null
        try {
            val answer = try {
                ask(startLocked(), JSONObject().put("args", JSONArray(args)).put("url", url))
            } catch (e: IOException) {
                Log.w(TAG, "The loaded yt-dlp failed", e)
                stopLocked()
                return null
            }
            if (!answer.getBoolean("ok")) throw YoutubeDLException(answer.getString("err"))
            return answer.getString("out")
        } finally {
            stopLater()
            lock.unlock()
        }
    }

    private suspend fun ask(running: Running, request: JSONObject): JSONObject {
        val pid = running.pid.await()
        val answer = scope.async { running.ask(request) }
        try {
            return answer.await()
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                interrupt(pid)
                // Usually it is ready for the next request right away. If not, it hangs.
                withTimeoutOrNull(STOP_MS) { answer.join() } ?: stopLocked()
            }
            throw e
        }
    }

    /** The request before this one can take a moment to stop. */
    private suspend fun lockSoon(): Boolean {
        repeat(20) {
            if (lock.tryLock()) return true
            delay(50)
        }
        return false
    }

    private fun startLocked(): Running = running?.takeUnless { it.hasEnded() } ?: Running(launch()).also { running = it }

    private fun stopLocked() {
        val process = running?.process ?: return
        running = null
        val started = EngineProcesses.startedFor(MARK)
        process.destroy()
        EngineProcesses.stop(started)
    }

    /** It takes about 70 MB of memory, which nobody should miss for long. */
    private fun stopLater() {
        idle?.cancel()
        idle = scope.launch {
            delay(IDLE_MS)
            stop()
        }
    }

    companion object {
        private const val TAG = "LoadedYtDlp"
        private const val STOP_MS = 3_000L
        private const val IDLE_MS = 10 * 60_000L

        /** Part of the command line, to find what it started. */
        private const val MARK = "hook-loaded"

        /**
         * Runs the yt-dlp in [folder] with the Python that the library unpacked, set up like the library
         * does. It gets ready for requests with the [expected] arguments.
         */
        fun of(context: Context, folder: File, expected: List<List<String>>) = LoadedYtDlp(launch = {
            val programs = context.applicationInfo.nativeLibraryDir
            val packages = File(context.noBackupFilesDir, "youtubedl-android/packages")
            val python = File(packages, "python/usr").path
            val script = context.assets.open("loaded.py").use { it.reader().readText() }
            val requests = JSONArray(expected.map(::JSONArray)).toString()
            ProcessBuilder("$programs/libpython.so", "-c", script, folder.path, requests, MARK).redirectErrorStream(true).apply {
                environment() += mapOf(
                    "LD_LIBRARY_PATH" to "$python/lib:$packages/ffmpeg/usr/lib",
                    "SSL_CERT_FILE" to "$python/etc/tls/cert.pem",
                    "PATH" to "${System.getenv("PATH")}:$programs",
                    "PYTHONHOME" to python,
                    "HOME" to python,
                    "TMPDIR" to context.cacheDir.path,
                )
            }.start()
        })
    }
}
