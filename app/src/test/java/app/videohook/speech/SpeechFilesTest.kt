package app.videohook.speech

import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** All that happens around the model that writes speech down. */
class SpeechFilesTest {
    @get:Rule
    val folder = TemporaryFolder()

    // Pieces

    private fun tone(count: Int, rate: Int, hertz: Double, loud: Float = 0.5f) = FloatArray(count) { (sin(2 * PI * hertz * it / rate) * loud).toFloat() }

    @Test
    fun `long sound is cut where nobody speaks, and nothing of it is lost`() {
        val sound = tone(60 * Ear.RATE, Ear.RATE, 200.0)
        // Two pauses of 0.4 seconds.
        for (at in listOf(18.0, 40.0)) sound.fill(0f, (at * Ear.RATE).toInt(), ((at + 0.4) * Ear.RATE).toInt())
        val made = mutableListOf<Pair<Long, FloatArray>>()
        val pieces = Pieces { all, count, atMs -> made += atMs to all.copyOf(count) }
        var at = 0
        while (at < sound.size) {
            val size = minOf(7_001, sound.size - at)
            pieces.add(sound.copyOfRange(at, at + size), size)
            at += size
        }
        pieces.end()
        assertEquals(3, made.size)
        assertEquals(18_200.0, made[1].first.toDouble(), 160.0)
        assertEquals(40_200.0, made[2].first.toDouble(), 160.0)
        assertArrayEquals(sound, made.map { it.second }.reduce(FloatArray::plus), 0f)
        assertTrue(made.all { it.second.size <= Pieces.LONGEST })
    }

    @Test
    fun `nobody listens to silence`() {
        assertTrue(Pieces.isSilent(FloatArray(Ear.RATE), Ear.RATE))
        assertTrue(Pieces.isSilent(tone(Ear.RATE, Ear.RATE, 200.0, loud = 0.003f), Ear.RATE))
        assertFalse(Pieces.isSilent(FloatArray(Ear.RATE) + tone(Ear.RATE / 5, Ear.RATE, 200.0, loud = 0.05f), Ear.RATE * 6 / 5))
    }

    @Test
    fun `sound of any rate becomes what the model wants`() {
        fun loudness(sound: FloatArray) = sqrt(sound.map { it * it }.average())
        for (rate in listOf(8_000, 16_000, 22_050, 44_100, 48_000)) {
            val sound = tone(rate * 2, rate, 440.0)
            val thinner = Thinner(rate)
            // Pieces of all sizes give the same as one large one.
            val random = Random(1)
            var made = FloatArray(0)
            var at = 0
            while (at < sound.size) {
                val size = minOf(random.nextInt(1, 3_000), sound.size - at)
                made += thinner.thin(sound.copyOfRange(at, at + size))
                at += size
            }
            assertEquals("$rate", 2.0 * Ear.RATE, made.size.toDouble(), 20.0)
            val whole = Thinner(rate).thin(sound)
            assertArrayEquals("$rate", whole.copyOf(minOf(whole.size, made.size)), made.copyOf(minOf(whole.size, made.size)), 1e-5f)
            val wanted = tone(made.size, Ear.RATE, 440.0)
            assertTrue("$rate", (200 until made.size - 200).all { abs(made[it] - wanted[it]) < 0.01f })
        }
        // What is too high to be kept is gone, and does not come back as another tone.
        assertTrue(loudness(Thinner(48_000).thin(tone(48_000, 48_000, 12_000.0))) < 0.01)
    }

    @Test
    fun `what is missing in a file is counted too, so that words keep their time`() {
        fun Places.given(vararg parts: Pair<Int, Long>) = parts.map { (count, atMs) -> place(count, atMs * 1000).let { if (it.isEmpty()) Triple(missing.toInt(), 0, 0) else Triple(missing.toInt(), it.first, it.last + 1) } }
        // The sound begins half a second after the picture, and has a hole of 200 ms. A few milliseconds don't matter.
        assertEquals(
            listOf(Triple(500, 0, 100), Triple(0, 0, 100), Triple(200, 0, 100), Triple(0, 0, 100)),
            Places(0, Long.MAX_VALUE / 2, 1_000).given(100 to 500L, 100 to 610L, 100 to 900L, 100 to 1_000L),
        )
        // Only a part of the file is wanted. What comes before it is not missing, but a hole at its beginning is.
        assertEquals(listOf(Triple(0, 0, 0), Triple(0, 50, 100), Triple(0, 0, 100), Triple(0, 0, 30)), Places(150_000, 330_000, 1_000).given(100 to 0L, 100 to 100L, 100 to 200L, 100 to 300L))
        assertEquals(listOf(Triple(0, 0, 0), Triple(100, 0, 100)), Places(150_000, 900_000, 1_000).given(100 to 0L, 100 to 250L))
        assertEquals(listOf(Triple(0, 0, 100), Triple(0, 0, 0)), Places(0, 100_000, 1_000).given(100 to 0L, 100 to 100L))
    }

    // Words

    @Test
    fun `words come with their time in the file`() {
        val said = "12\t55\t0.91\tصباح\n55\t130\t0.40\tالخير،\nnonsense\n130\t99999\t0.8\t you \n140\t150\t0.8\t \n"
        assertEquals(
            listOf(Heard("صباح", 10_120, 10_550, 0.91f), Heard("الخير،", 10_550, 11_300, 0.40f), Heard("you", 11_300, 15_000, 0.8f)),
            Scribe.words(said.toByteArray(), 10_000, 15_000),
        )
        // This is what the model writes when there is nothing but noise.
        assertTrue(Scribe.words((0 until 30).joinToString("") { "${it * 10}\t${it * 10 + 10}\t0.5\tشكرا\n" }.toByteArray(), 0, 9_000).isEmpty())
        assertEquals("صباح الخير\nازيك", listOf(Heard("صباح", 0, 400), Heard("الخير", 400, 900), Heard("ازيك", 2_000, 2_300)).asText())
        assertEquals("", emptyList<Heard>().asText())
    }

    // Download

    private val content = Random(7).nextBytes(9_500_000)
    private val sha256 = MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }
    private val asked = Collections.synchronizedList(mutableListOf<IntRange>())

    /** How many answers still come before the connection is lost for good, and how many of them break off. */
    private val answers = AtomicInteger(Int.MAX_VALUE)
    private val broken = AtomicInteger(0)
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val answering = thread {
        while (true) {
            val socket = try {
                server.accept()
            } catch (_: IOException) {
                return@thread
            }
            thread { socket.use(::answer) }
        }
    }

    private fun answer(socket: Socket) {
        val range = socket.getInputStream().bufferedReader().lineSequence().takeWhile { it.isNotEmpty() }.first { it.startsWith("Range:", ignoreCase = true) }.substringAfter("bytes=").trim()
        if (answers.getAndDecrement() <= 0) return
        val (from, to) = range.split('-').map(String::toInt)
        asked += from..to
        val end = if (broken.getAndDecrement() > 0) (from + to) / 2 else to + 1
        try {
            socket.getOutputStream().run {
                write("HTTP/1.1 206 Partial Content\r\nContent-Range: bytes $from-$to/${content.size}\r\nContent-Length: ${to - from + 1}\r\nConnection: close\r\n\r\n".toByteArray())
                write(content, from, end - from)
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

    private fun fetch(target: File, sum: String = sha256): List<Float> {
        val progress = Collections.synchronizedList(mutableListOf<Float>())
        runBlocking(Dispatchers.IO) { Fetcher("http://127.0.0.1:${server.localPort}/model", content.size.toLong(), sum, target).run(progress::add) }
        return progress
    }

    @Test
    fun `a large file arrives whole, also when connections break`() {
        broken.set(2)
        val target = File(folder.root, "whole.bin")
        val progress = fetch(target)
        assertArrayEquals(content, target.readBytes())
        assertEquals(0f, progress.first(), 0f)
        assertEquals(1f, progress.max(), 0f)
        assertFalse(File(target.path + ".parts").exists())
    }

    @Test
    fun `a download goes on where it stopped`() {
        val target = File(folder.root, "whole.bin")
        answers.set(1)
        assertThrows(IOException::class.java) { fetch(target) }
        val first = asked.single()
        assertEquals(first.last - first.first + 1L, Fetcher("", content.size.toLong(), sha256, target).arrived())
        asked.clear()
        answers.set(Int.MAX_VALUE)
        val progress = fetch(target)
        assertArrayEquals(content, target.readBytes())
        assertFalse("$first was asked for again", asked.any { it.first == first.first })
        assertTrue(progress.first() > 0)
    }

    @Test
    fun `a file that isn't the right one is not kept`() {
        val target = File(folder.root, "whole.bin")
        assertThrows(IOException::class.java) { fetch(target, "0".repeat(64)) }
        assertFalse(target.exists())
    }
}
