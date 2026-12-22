package app.videohook

import androidx.test.core.app.ApplicationProvider
import app.videohook.engine.YtDlpUpdater
import app.videohook.update.AppUpdater
import app.videohook.update.Release
import app.videohook.update.UpdateState.Problem
import app.videohook.update.UpdateState.Step
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the updater against a small local server that answers like GitHub. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AppUpdaterTest {
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val requests = Collections.synchronizedList(mutableListOf<String>())
    private val sent = AtomicLong()
    private var apk = ByteArray(200_000) { (it % 251).toByte() }
    private var servesParts = true

    /** How many of the next answers for a part stop halfway. */
    private val broken = AtomicInteger()
    private var latest = "v1.2.0"
    private var published = true
    private var digest = YtDlpUpdater.sha256(apk.inputStream())
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()

    private val installedApk = java.io.File(context.filesDir, "installed.apk")

    private val updater = AppUpdater(
        context, "http://127.0.0.1:${server.localPort}/repo", installed = "1.1.0",
        abis = listOf("arm64-v8a", "armeabi-v7a"), installedApk = installedApk,
    )
    private val state get() = updater.state.value

    private val serving = thread(isDaemon = true) {
        while (true) {
            val socket = try { server.accept() } catch (_: java.io.IOException) { break }
            thread(isDaemon = true) { socket.use(::answer) }
        }
    }

    private fun answer(socket: Socket) {
        val reader = socket.getInputStream().bufferedReader()
        val path = reader.readLine().split(' ')[1]
        val headers = generateSequence { reader.readLine()?.ifEmpty { null } }.toList()
        val range = headers.firstNotNullOfOrNull { Regex("Range: bytes=(\\d+)-(\\d+)").matchEntire(it) }
            ?.destructured?.let { (first, last) -> first.toInt()..last.toInt() }
        requests += path
        val (status, extra, body) = when {
            path == "/repo/releases/latest" && published -> Triple("200 OK", "", release().toByteArray())
            path == "/download/64" ->
                Triple("302 Found", "Location: http://localhost:${server.localPort}/file?signature=1\r\n", ByteArray(0))
            path == "/file?signature=1" && range != null && servesParts ->
                Triple("206 Partial Content", "Content-Range: bytes ${range.first}-${range.last}/${apk.size}\r\n", apk.sliceArray(range))
            path == "/file?signature=1" -> Triple("200 OK", "", apk)
            else -> Triple("404 Not Found", "", ByteArray(0))
        }
        val whole = !status.startsWith("206") || range!!.last == apk.lastIndex || broken.getAndDecrement() <= 0
        val length = if (whole) body.size else body.size / 2
        socket.getOutputStream().apply {
            write("HTTP/1.1 $status\r\n${extra}Content-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
            write(body, 0, length)
            flush()
        }
        if (path.startsWith("/file")) sent.addAndGet(length.toLong())
    }

    /** An APK in miniature: a large file, and the program itself. */
    private fun apk(library: ByteArray, program: ByteArray): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            for ((name, bytes) in listOf("start" to ByteArray(10), "classes.dex" to program, "lib/libffmpeg.so" to library, "end" to program)) {
                zip.putNextEntry(ZipEntry(name).apply {
                    method = ZipEntry.STORED
                    size = bytes.size.toLong()
                    crc = CRC32().apply { update(bytes) }.value
                })
                zip.write(bytes)
            }
        }
    }.toByteArray()

    private fun publish(bytes: ByteArray) {
        apk = bytes
        digest = YtDlpUpdater.sha256(bytes.inputStream())
    }

    private fun downloaded(): ByteArray = runBlocking {
        updater.check()
        updater.download()
        assertEquals(null, state.problem)
        state.file!!.readBytes()
    }

    private fun release() = """{"tag_name":"$latest","body":"أول سطر\r\nتاني سطر","assets":[
        ${asset("x86_64", 1)}, ${asset("armeabi-v7a", 32)}, ${asset("arm64-v8a", 64)}]}"""

    private fun asset(abi: String, id: Int) = """{"name":"video-hook-1.2.0-$abi.apk","state":"uploaded","size":${apk.size},
        "digest":"sha256:$digest","browser_download_url":"http://127.0.0.1:${server.localPort}/download/$id"}"""

    @After
    fun stop() = server.close()

    @Test
    fun `compares versions as numbers`() {
        assertTrue(Release.isNewer("1.10.0", than = "1.9.3"))
        assertTrue(Release.isNewer("2", than = "1.9"))
        assertFalse(Release.isNewer("1.1", than = "1.1.0"))
        assertFalse(Release.isNewer("1.0.9", than = "1.1.0"))
    }

    @Test
    fun `picks the best file for the processor, or none`() {
        assertEquals("video-hook-1.2.0-arm64-v8a.apk", Release.parse(release(), listOf("arm64-v8a", "armeabi-v7a")).file?.name)
        assertEquals("video-hook-1.2.0-armeabi-v7a.apk", Release.parse(release(), listOf("armeabi-v7a")).file?.name)
        assertNull(Release.parse(release(), listOf("x86")).file)
    }

    @Test
    fun `finds, downloads and offers the new version`() = runBlocking {
        updater.checkOnOpen()
        assertEquals(Step.AVAILABLE, state.step)
        assertEquals("1.2.0", state.release?.version)
        assertEquals("أول سطر\nتاني سطر", state.release?.notes)
        assertTrue(state.prompt)

        updater.download()
        assertEquals(Step.READY, state.step)
        assertTrue(state.installNow)
        assertArrayEquals(apk, state.file!!.readBytes())
        // The only folder that the file provider shares with Android's installer.
        assertEquals(java.io.File(context.cacheDir, "updates"), state.file!!.parentFile)
    }

    @Test
    fun `the same version means up to date, and is not asked again right away`() = runBlocking {
        latest = "v1.1.0"
        updater.checkOnOpen()
        updater.checkOnOpen()
        assertEquals(Step.CURRENT, state.step)
        assertFalse(state.prompt)
        assertEquals(1, requests.size)
        updater.check()
        assertEquals(2, requests.size)
    }

    @Test
    fun `nothing published yet is explained`() = runBlocking {
        published = false
        updater.check()
        assertEquals(Problem.NOT_PUBLISHED, state.problem)
        assertEquals(Step.IDLE, state.step)
    }

    @Test
    fun `a damaged file is not offered`() = runBlocking {
        digest = "0".repeat(64)
        updater.check()
        updater.download()
        assertEquals(Problem.DAMAGED, state.problem)
        assertEquals(Step.AVAILABLE, state.step)
        assertNull(state.file)
        assertTrue(java.io.File(context.cacheDir, "updates").list().orEmpty().isEmpty())
    }

    @Test
    fun `only downloads what the installed version doesn't have`() {
        val library = Random(1).nextBytes(3_000_000)
        installedApk.writeBytes(apk(library, Random(2).nextBytes(150_000)))
        publish(apk(library, Random(3).nextBytes(160_000)))
        assertArrayEquals(apk, downloaded())
        assertTrue("sent $sent", sent.get() < 400_000)
        assertEquals(sent.get(), state.total)
    }

    @Test
    fun `downloads all of it when the installed version turns out to differ`() {
        val library = Random(1).nextBytes(3_000_000)
        installedApk.writeBytes(apk(library, Random(2).nextBytes(150_000)).also { it[1_000_000]++ })
        publish(apk(library, Random(3).nextBytes(160_000)))
        assertArrayEquals(apk, downloaded())
        assertTrue("sent $sent", sent.get() > apk.size)
    }

    @Test
    fun `continues where a broken connection stopped`() {
        publish(apk(Random(1).nextBytes(3_000_000), Random(3).nextBytes(160_000)))
        broken.set(4)
        assertArrayEquals(apk, downloaded())
        assertEquals("nothing is sent twice", apk.size.toLong(), sent.get())
    }

    @Test
    fun `a server that only sends whole files still works`() {
        servesParts = false
        assertArrayEquals(apk, downloaded())
    }

    @Test
    fun `no connection is explained`() = runBlocking {
        server.close()
        // While it closes, the server can still answer one more request.
        serving.join()
        updater.check()
        assertEquals(Problem.NETWORK, state.problem)
    }
}
