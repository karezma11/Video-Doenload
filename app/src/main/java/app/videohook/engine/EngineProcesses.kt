package app.videohook.engine

import android.os.Process
import java.io.File
import java.io.IOException

/**
 * The programs yt-dlp runs as: Python, plus the QuickJS and FFmpeg it starts itself.
 * Stopping Python leaves the other two running, so they have to be stopped by hand.
 */
object EngineProcesses {
    private val programs = setOf("libpython.so", "libqjs.so", "libffmpeg.so", "libffprobe.so")

    fun isEngine(commandLine: String): Boolean = commandLine.substringBefore('\u0000').substringAfterLast('/') in programs

    /** Android only shows an app its own processes, so these always belong to this app. */
    fun running(): List<Int> = File("/proc").list().orEmpty()
        .mapNotNull { it.toIntOrNull() }
        .filter { pid ->
            try {
                isEngine(File("/proc/$pid/cmdline").readText())
            } catch (_: IOException) {
                false // It ended in the meantime.
            }
        }

    fun stop(pids: List<Int>) = pids.forEach(Process::killProcess)
}
