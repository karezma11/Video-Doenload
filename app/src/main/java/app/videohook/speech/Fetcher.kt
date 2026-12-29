package app.videohook.speech

import app.videohook.engine.YtDlpUpdater
import app.videohook.update.ApkDownload
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * Downloads a large file of a known [size] and [sha256] into [target], over a few connections. What has arrived is
 * noted down next to it, so that it goes on from there after it was stopped or the connection was lost.
 */
internal class Fetcher(private val address: String, private val size: Long, private val sha256: String, private val target: File) {
    private val notes = File(target.path + ".parts")
    private val parts = ((size + PART - 1) / PART).toInt()

    private fun here() = if (target.exists() && notes.length() == parts.toLong()) notes.readBytes() else ByteArray(parts)

    /** How much is there from last time. The file itself is as large as it will be from the beginning. */
    fun arrived(): Long = here().withIndex().sumOf { (part, there) -> if (there == HERE) lengthOf(part) else 0 }

    @Throws(IOException::class)
    suspend fun run(onProgress: (Float) -> Unit) {
        val here = here()
        notes.writeBytes(here)
        val got = AtomicLong(here.withIndex().sumOf { (part, there) -> if (there == HERE) lengthOf(part) else 0 })
        val left = ConcurrentLinkedQueue(here.indices.filter { here[it] != HERE })
        onProgress(got.get().toFloat() / size)
        RandomAccessFile(target, "rw").use { output ->
            output.setLength(size)
            RandomAccessFile(notes, "rw").use { noted ->
                coroutineScope {
                    repeat(CONNECTIONS) {
                        launch {
                            while (true) {
                                val part = left.poll() ?: break
                                fetch(part, output.channel) { onProgress(got.addAndGet(it).toFloat() / size) }
                                synchronized(noted) {
                                    noted.seek(part.toLong())
                                    noted.write(HERE.toInt())
                                }
                            }
                        }
                    }
                }
            }
        }
        if (target.inputStream().use(YtDlpUpdater::sha256) != sha256) {
            target.delete()
            notes.delete()
            throw IOException("${target.name} arrived damaged")
        }
        notes.delete()
    }

    private fun lengthOf(part: Int) = minOf(PART, size - part * PART)

    /** Goes on from where it stopped when the connection breaks, and gives up when nothing more arrives. */
    private suspend fun CoroutineScope.fetch(part: Int, output: FileChannel, onBytes: (Long) -> Unit) {
        val end = part * PART + lengthOf(part)
        var at = part * PART
        var failures = 0
        while (at < end) {
            val before = at
            try {
                val connection = ApkDownload.open(address, at until end)
                if (connection.responseCode != HttpURLConnection.HTTP_PARTIAL) {
                    connection.disconnect()
                    throw IOException("The server sends no parts")
                }
                connection.inputStream.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (at < end) {
                        ensureActive()
                        val count = input.read(buffer, 0, minOf(buffer.size.toLong(), end - at).toInt())
                        if (count < 0) break
                        val bytes = ByteBuffer.wrap(buffer, 0, count)
                        while (bytes.hasRemaining()) at += output.write(bytes, at)
                        onBytes(count.toLong())
                    }
                }
            } catch (e: IOException) {
                failures = if (at > before) 1 else failures + 1
                if (failures == TRIES) throw e
                delay(RETRY_AFTER_MS * failures)
            }
        }
    }

    private companion object {
        const val CONNECTIONS = 4
        const val PART = 4L * 1024 * 1024
        const val HERE: Byte = 1
        const val TRIES = 6
        const val RETRY_AFTER_MS = 1_000L
    }
}
