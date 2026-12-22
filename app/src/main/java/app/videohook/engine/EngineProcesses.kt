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

    /** The Python run whose command line has [mark] in it, and everything it started. */
    fun startedFor(mark: String): List<Int> {
        val all = running()
        val family = all.filter { mark in read("/proc/$it/cmdline") }.toMutableSet()
        do {
            val children = all.filter { it !in family && parent(read("/proc/$it/stat")) in family }
        } while (family.addAll(children))
        return family.toList()
    }

    /** The name in brackets can hold spaces and brackets itself, so the numbers count from its end. */
    fun parent(stat: String): Int? = stat.substringAfterLast(')').trim().split(' ').getOrNull(1)?.toIntOrNull()

    /** Android only shows an app its own processes, so these always belong to this app. */
    fun running(): List<Int> = File("/proc").list().orEmpty()
        .mapNotNull { it.toIntOrNull() }
        .filter { isEngine(read("/proc/$it/cmdline")) }

    private fun read(path: String): String = try {
        File(path).readText()
    } catch (_: IOException) {
        "" // It ended in the meantime.
    }

    fun stop(pids: List<Int>) = pids.forEach(Process::killProcess)
}
