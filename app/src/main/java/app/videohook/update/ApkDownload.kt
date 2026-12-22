package app.videohook.update

import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Downloads [file] into [target] over several connections, because GitHub can be slow on each one.
 * What the [installed] APK already has is copied from there. The caller has to check the result.
 */
class ApkDownload(private val file: ReleaseFile, private val target: File, private val installed: File?) {
    private val got = AtomicLong()
    val received: Long get() = got.get()

    /** How much there is to download, or 0 until that is known. */
    @Volatile
    var total = 0L
        private set

    /** True if some of the file came from the installed APK. */
    @Volatile
    var reused = false
        private set

    // GitHub sends every download on to an address that works for a while. Going there directly saves a step.
    @Volatile
    private var address = file.url

    suspend fun run() = withContext(Dispatchers.IO) {
        RandomAccessFile(target, "rw").use { output ->
            output.setLength(file.size)
            val channel = output.channel
            val tailStart = maxOf(0, file.size - TAIL)
            val connection = open(file.url, tailStart until file.size)
            if (connection.responseCode != HttpURLConnection.HTTP_PARTIAL) {
                total = file.size
                save(connection, channel, 0, file.size)
                return@use
            }
            address = connection.url.toString()
            total = file.size - tailStart
            if (save(connection, channel, tailStart, file.size) != file.size) throw IOException("${file.name} ended early")

            val tail = ByteArray((file.size - tailStart).toInt()).also { channel.readFully(ByteBuffer.wrap(it), tailStart) }
            val pieces = ApkParts.plan(ApkParts.entries(tail, file.size), installedEntries(), until = tailStart)
            val (missing, kept) = pieces.partition { it.from == null }
            total += missing.sumOf { it.end - it.start }
            reused = kept.isNotEmpty()

            coroutineScope {
                launch { copy(kept, channel) }
                val parts = ConcurrentLinkedQueue(missing.flatMap(::split))
                repeat(CONNECTIONS) {
                    launch { while (true) download(parts.poll() ?: break, channel) }
                }
            }
        }
    }

    private fun installedEntries(): List<ApkEntry> = try {
        installed?.let { apk ->
            FileInputStream(apk).channel.use { channel ->
                val size = channel.size()
                val tail = ByteArray(minOf(size, TAIL).toInt())
                channel.readFully(ByteBuffer.wrap(tail), size - tail.size)
                ApkParts.entries(tail, size)
            }
        }.orEmpty()
    } catch (_: IOException) {
        emptyList()
    }

    private suspend fun copy(pieces: List<Piece>, output: FileChannel) {
        if (pieces.isEmpty()) return
        FileInputStream(installed!!).channel.use { source ->
            for (piece in pieces) {
                var at = piece.start
                while (at < piece.end) {
                    currentCoroutineContext().ensureActive()
                    source.position(piece.from!! + at - piece.start)
                    val count = output.transferFrom(source, at, minOf(piece.end - at, PART))
                    if (count <= 0) throw IOException("The installed app ended early")
                    at += count
                }
            }
        }
    }

    /** Continues from where it stopped when the connection breaks, and gives up when nothing more arrives. */
    private suspend fun download(part: LongRange, output: FileChannel) {
        val end = part.last + 1
        var at = part.first
        var failures = 0
        while (at < end) {
            val before = at
            val problem = try {
                val connection = open(address, at until end)
                if (connection.responseCode != HttpURLConnection.HTTP_PARTIAL) {
                    connection.disconnect()
                    throw IOException("GitHub sent all of ${file.name} instead of a part")
                }
                address = connection.url.toString()
                save(connection, output, at, end) { at = it }
                null
            } catch (e: IOException) {
                e
            }
            if (at == end) break
            address = file.url
            failures = if (at > before) 0 else failures + 1
            if (failures == TRIES) throw problem ?: IOException("${file.name} ended early")
            delay(RETRY_AFTER_MS * (failures + 1))
        }
    }

    /** Writes what [connection] sends to [start] until [end], and returns how far it came. */
    private suspend fun save(
        connection: HttpURLConnection, output: FileChannel, start: Long, end: Long, onProgress: (Long) -> Unit = {},
    ): Long {
        var at = start
        connection.inputStream.use { input ->
            val buffer = ByteArray(64 * 1024)
            while (at < end) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer, 0, minOf(buffer.size.toLong(), end - at).toInt())
                if (count < 0) break
                val bytes = ByteBuffer.wrap(buffer, 0, count)
                while (bytes.hasRemaining()) at += output.write(bytes, at)
                got.addAndGet(count.toLong())
                onProgress(at)
            }
        }
        return at
    }

    private fun split(piece: Piece): List<LongRange> =
        (piece.start until piece.end step PART).map { it until minOf(it + PART, piece.end) }

    private fun FileChannel.readFully(into: ByteBuffer, from: Long) {
        var at = from
        while (into.hasRemaining()) {
            val count = read(into, at)
            if (count < 0) throw IOException("The file ended early")
            at += count
        }
    }

    companion object {
        /** Android keeps up to five idle connections to a server, so that each can fetch the next part too. */
        private const val CONNECTIONS = 5
        private const val PART = 1024L * 1024

        /** Holds the APK's list of files, which is about 40 kB. */
        private const val TAIL = 128L * 1024

        private const val TRIES = 5
        private const val RETRY_AFTER_MS = 500L

        /** Opens [address], or only the [bytes] of it. Answers other than a file throw an [HttpException]. */
        fun open(address: String, bytes: LongRange? = null): HttpURLConnection {
            val connection = URL(address).openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", "video-hook")
            if (bytes != null) {
                connection.setRequestProperty("Range", "bytes=${bytes.first}-${bytes.last}")
                connection.setRequestProperty("Accept-Encoding", "identity")
            }
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_OK || code == HttpURLConnection.HTTP_PARTIAL) return connection
            connection.disconnect()
            throw HttpException(code)
        }
    }
}

class HttpException(val code: Int) : IOException("HTTP $code")
