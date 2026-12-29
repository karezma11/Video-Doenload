package app.videohook.tv

import android.util.Log
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Hands the TV what it plays, since it can't open the files of the phone by itself. It only knows
 * what was given to it, under names that nobody can guess, and is gone when the TV is.
 */
class TvServer {
    /** Something that can be read from any place on. */
    interface Source {
        val type: String

        /** Null when it isn't known. */
        val length: Long?

        /** From [position] on, and no more than [length] bytes unless that is null. */
        @Throws(IOException::class)
        fun open(position: Long, length: Long?): InputStream
    }

    /** What is the same each time, such as subtitles. */
    class Text(override val type: String, text: String) : Source {
        private val bytes = text.toByteArray()
        override val length = bytes.size.toLong()
        override fun open(position: Long, length: Long?): InputStream = bytes.inputStream(position.toInt(), (length ?: (bytes.size - position)).toInt())
    }

    private val sources = ConcurrentHashMap<String, Source>()
    private val threads = Executors.newCachedThreadPool()
    private var socket: ServerSocket? = null
    private val random = SecureRandom()

    /** The port, once it listens. */
    @Throws(IOException::class)
    fun start(): Int = synchronized(this) {
        socket?.let { return it.localPort }
        val open = ServerSocket(0).also { socket = it }
        threads.execute {
            while (true) {
                val visitor = try {
                    open.accept()
                } catch (_: SocketException) {
                    break
                } catch (e: IOException) {
                    Log.w(TAG, "No visitor", e)
                    continue
                }
                threads.execute { answer(visitor) }
            }
        }
        open.localPort
    }

    fun stop() {
        synchronized(this) { socket?.close() }
        sources.clear()
        threads.shutdownNow()
    }

    /** The path under which [source] can be fetched from now on. The [ending] helps players that look at names. */
    fun offer(source: Source, ending: String): String {
        val name = ByteArray(16).also(random::nextBytes).joinToString("") { "%02x".format(it) } + "." + ending
        sources[name] = source
        return "/$name"
    }

    fun withdraw(paths: Collection<String>) = paths.forEach { sources.remove(it.removePrefix("/")) }

    private fun answer(visitor: Socket) = try {
        visitor.use {
            it.soTimeout = PATIENCE_MS
            val input = BufferedInputStream(it.inputStream)
            val output = it.outputStream
            // The same connection is used for several questions.
            while (answerOne(input, output)) Unit
        }
    } catch (e: IOException) {
        // The TV hangs up whenever it has enough, for example before it looks somewhere else in the file.
        Log.d(TAG, "Hung up: ${e.message}")
    }

    private fun answerOne(input: InputStream, output: OutputStream): Boolean {
        val question = line(input) ?: return false
        val headers = generateSequence { line(input)?.ifEmpty { null } }.take(MOST_LINES).associate { it.substringBefore(':').trim().lowercase() to it.substringAfter(':').trim() }
        val (method, path) = question.split(' ').takeIf { it.size == 3 } ?: return false
        if (method == "OPTIONS") {
            say(output, "204 No Content", "Access-Control-Allow-Methods: GET, HEAD, OPTIONS", "Content-Length: 0")
            return true
        }
        val source = sources[path.removePrefix("/").substringBefore('?')]
        if (source == null || method != "GET" && method != "HEAD") {
            say(output, "404 Not Found", "Content-Length: 0")
            return true
        }
        val length = source.length
        val range = headers["range"]?.let { range(it, length) }
        if (range != null && length != null && range.first >= length) {
            say(output, "416 Range Not Satisfiable", "Content-Range: bytes */$length", "Content-Length: 0")
            return true
        }
        val from = range?.first ?: 0
        val count = range?.last?.takeIf { it != Long.MAX_VALUE }?.let { it - from + 1 } ?: length?.minus(from)
        val body = if (method == "HEAD") null else source.open(from, count)
        body.use {
            val lines = mutableListOf("Content-Type: ${source.type}", "Accept-Ranges: bytes")
            if (count != null) lines += "Content-Length: $count" else lines += "Connection: close"
            if (range != null && count != null) lines += "Content-Range: bytes $from-${from + count - 1}/${length ?: "*"}"
            say(output, if (range != null && count != null) "206 Partial Content" else "200 OK", *lines.toTypedArray())
            if (body != null && count != null) {
                if (!copy(body, output, count)) throw IOException("The source ended too early")
            } else {
                body?.copyTo(output, PIECE)
            }
        }
        output.flush()
        return count != null
    }

    private fun copy(from: InputStream, to: OutputStream, count: Long): Boolean {
        val piece = ByteArray(PIECE)
        var left = count
        while (left > 0) {
            val read = from.read(piece, 0, minOf(left, PIECE.toLong()).toInt())
            if (read < 0) return false
            to.write(piece, 0, read)
            left -= read
        }
        return true
    }

    /** The player on the TV is a web page of somebody else, so it has to be told that it may look. */
    private fun say(output: OutputStream, status: String, vararg lines: String) = output.write(
        (listOf("HTTP/1.1 $status", "Access-Control-Allow-Origin: *", "Access-Control-Allow-Headers: Range, Content-Type, Accept-Encoding", "Access-Control-Expose-Headers: Content-Length, Content-Range") + lines)
            .joinToString("\r\n", postfix = "\r\n\r\n").toByteArray(),
    )

    private fun line(input: InputStream): String? {
        val text = StringBuilder()
        while (true) {
            val byte = input.read()
            if (byte < 0) return text.toString().ifEmpty { null }
            if (byte == '\n'.code) return text.toString().trimEnd('\r')
            if (text.length > MOST_SIGNS) throw IOException("Too long")
            text.append(byte.toChar())
        }
    }

    companion object {
        private const val TAG = "TvServer"
        private const val PIECE = 64 * 1024
        private const val MOST_LINES = 100
        private const val MOST_SIGNS = 8_000
        private const val PATIENCE_MS = 60_000

        /** The first and last byte that is asked for, or null for all of them. The last is [Long.MAX_VALUE] when only the length knows. */
        fun range(header: String, length: Long?): LongRange? {
            val text = header.removePrefix("bytes=").substringBefore(',').trim()
            val first = text.substringBefore('-').toLongOrNull()
            val last = text.substringAfter('-', "").toLongOrNull()
            val end = length?.minus(1) ?: Long.MAX_VALUE
            return when {
                first != null -> first..minOf(last ?: end, end).coerceAtLeast(first)
                // The last so many bytes.
                last != null && length != null -> (length - last).coerceAtLeast(0)..end
                else -> null
            }
        }

        /** The address of this phone in the network where [tv] is. */
        fun ownAddress(tv: String): String? = try {
            java.net.DatagramSocket().use { socket ->
                // Sends nothing. It only finds out which way it would go.
                socket.connect(InetAddress.getByName(tv), 9)
                socket.localAddress.hostAddress
            }
        } catch (_: IOException) {
            null
        }
    }
}
