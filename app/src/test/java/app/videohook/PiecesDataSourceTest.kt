package app.videohook

import androidx.media3.common.C
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import app.videohook.player.PiecesDataSource
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PiecesDataSourceTest {
    private val content = ByteArray(2_500) { it.toByte() }
    private val asked = Collections.synchronizedList(mutableListOf<String?>())
    @Volatile private var ranges = true

    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val answering = thread {
        while (true) {
            val socket = try {
                server.accept()
            } catch (_: IOException) {
                return@thread
            }
            socket.use(::answer)
        }
    }

    private fun answer(socket: Socket) {
        val range = socket.getInputStream().bufferedReader().lineSequence().takeWhile { it.isNotEmpty() }
            .firstOrNull { it.startsWith("Range:", ignoreCase = true) }?.substringAfter(':')?.trim()
        asked += range
        val partial = range != null && ranges
        val from = if (partial) range!!.removePrefix("bytes=").substringBefore('-').toInt() else 0
        val to = if (partial) range!!.substringAfter('-').toIntOrNull()?.coerceAtMost(content.size - 1) ?: (content.size - 1) else content.size - 1
        val head = buildString {
            append(if (partial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
            if (partial) append("Content-Range: bytes $from-$to/${content.size}\r\n")
            append("Content-Length: ${to - from + 1}\r\nConnection: close\r\n\r\n")
        }
        try {
            socket.getOutputStream().run {
                write(head.toByteArray())
                write(content, from, to - from + 1)
                flush()
            }
        } catch (_: IOException) {
            // The reader had enough.
        }
    }

    @After
    fun stop() {
        server.close()
        answering.join()
    }

    private fun read(position: Long = 0, length: Long = C.LENGTH_UNSET.toLong()): Pair<Long, ByteArray> {
        val source = PiecesDataSource(DefaultHttpDataSource.Factory().createDataSource(), size = 1_000)
        val opened = source.open(DataSpec.Builder().setUri("http://127.0.0.1:${server.localPort}/v").setPosition(position).setLength(length).build())
        val buffer = ByteArray(300)
        val output = java.io.ByteArrayOutputStream()
        while (true) {
            val count = source.read(buffer, 0, buffer.size)
            if (count == C.RESULT_END_OF_INPUT) break
            output.write(buffer, 0, count)
        }
        source.close()
        return opened to output.toByteArray()
    }

    @Test
    fun `reads the whole file in pieces`() {
        val (length, bytes) = read()
        assertEquals(2_500, length)
        assertArrayEquals(content, bytes)
        assertEquals(listOf("bytes=0-999", "bytes=1000-1999", "bytes=2000-2499"), asked)
    }

    @Test
    fun `starts in the middle after a seek`() {
        val (length, bytes) = read(position = 1_700)
        assertEquals(800, length)
        assertArrayEquals(content.copyOfRange(1_700, 2_500), bytes)
    }

    @Test
    fun `reads no more than it was asked for`() {
        val (length, bytes) = read(position = 100, length = 1_200)
        assertEquals(1_200, length)
        assertArrayEquals(content.copyOfRange(100, 1_300), bytes)
    }

    @Test
    fun `works with a server that only gives whole files`() {
        ranges = false
        assertArrayEquals(content, read().second)
    }
}
