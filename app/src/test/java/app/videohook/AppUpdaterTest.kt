package app.videohook

import androidx.test.core.app.ApplicationProvider
import app.videohook.engine.YtDlpUpdater
import app.videohook.update.AppUpdater
import app.videohook.update.Release
import app.videohook.update.UpdateState.Problem
import app.videohook.update.UpdateState.Step
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Collections
import kotlin.concurrent.thread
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
    private class Request(val path: String, val headers: Map<String, String>)

    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val requests = Collections.synchronizedList(mutableListOf<Request>())
    private val apk = ByteArray(200_000) { (it % 251).toByte() }
    private var latest = "v1.2.0"
    private var digest = YtDlpUpdater.sha256(apk.inputStream())
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()

    // The API is on 127.0.0.1 and the file on localhost, so they count as different servers.
    private val updater = AppUpdater(context, "http://127.0.0.1:${server.localPort}/repo", installed = "1.1.0", abis = listOf("arm64-v8a", "armeabi-v7a"))
    private val state get() = updater.state.value

    init {
        thread(isDaemon = true) {
            while (true) {
                val socket = try { server.accept() } catch (_: java.io.IOException) { break }
                socket.use {
                    val reader = it.getInputStream().bufferedReader()
                    val path = reader.readLine().split(' ')[1]
                    val headers = generateSequence { reader.readLine()?.takeIf(String::isNotEmpty) }
                        .associate { line -> line.substringBefore(':').lowercase() to line.substringAfter(':').trim() }
                    requests += Request(path, headers)
                    val allowed = headers["authorization"] == "Bearer good"
                    val (status, extra, body) = when {
                        path == "/repo/releases/latest" && allowed -> Triple("200 OK", "", release().toByteArray())
                        path == "/repo/assets/64" && allowed ->
                            Triple("302 Found", "Location: http://localhost:${server.localPort}/file?signature=1\r\n", ByteArray(0))
                        path == "/file?signature=1" -> Triple("200 OK", "", apk)
                        else -> Triple("404 Not Found", "", ByteArray(0))
                    }
                    it.getOutputStream().apply {
                        write("HTTP/1.1 $status\r\n${extra}Content-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(body)
                        flush()
                    }
                }
            }
        }
    }

    private fun release() = """{"tag_name":"$latest","body":"أول سطر\r\nتاني سطر","assets":[
        ${asset("x86_64", 1)}, ${asset("armeabi-v7a", 32)}, ${asset("arm64-v8a", 64)}]}"""

    private fun asset(abi: String, id: Int) = """{"name":"video-hook-1.2.0-$abi.apk","state":"uploaded","size":${apk.size},
        "digest":"sha256:$digest","url":"http://127.0.0.1:${server.localPort}/repo/assets/$id"}"""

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
        assertNull(Release.parse(release(), listOf("riscv64")).file)
    }

    @Test
    fun `without a token nothing is asked`() = runBlocking {
        updater.checkOnOpen()
        assertFalse(state.hasToken)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `finds, downloads and offers the new version, and keeps the token to the API`() = runBlocking {
        updater.setToken(" good\n")
        updater.checkOnOpen()
        assertEquals(Step.AVAILABLE, state.step)
        assertEquals("1.2.0", state.release?.version)
        assertEquals("أول سطر\nتاني سطر", state.release?.notes)
        assertTrue(state.prompt)

        updater.download()
        assertEquals(Step.READY, state.step)
        assertTrue(state.installNow)
        assertArrayEquals(apk, state.file!!.readBytes())
        val file = requests.single { it.path.startsWith("/file") }
        assertNull(file.headers["authorization"])

        // Android's installer can read it through the app's file provider paths.
        assertEquals(java.io.File(context.cacheDir, "updates"), state.file!!.parentFile)
    }

    @Test
    fun `the same version means up to date, and is not asked again right away`() = runBlocking {
        latest = "v1.1.0"
        updater.setToken("good")
        updater.checkOnOpen()
        updater.checkOnOpen()
        assertEquals(Step.CURRENT, state.step)
        assertFalse(state.prompt)
        assertEquals(1, requests.size)
        updater.check()
        assertEquals(2, requests.size)
    }

    @Test
    fun `a refused token is explained`() = runBlocking {
        updater.setToken("expired")
        updater.check()
        assertEquals(Problem.TOKEN, state.problem)
        assertEquals(Step.IDLE, state.step)
    }

    @Test
    fun `a damaged file is not offered`() = runBlocking {
        digest = "0".repeat(64)
        updater.setToken("good")
        updater.check()
        updater.download()
        assertEquals(Problem.DAMAGED, state.problem)
        assertEquals(Step.AVAILABLE, state.step)
        assertNull(state.file)
        assertTrue(java.io.File(context.cacheDir, "updates").list().orEmpty().isEmpty())
    }

    @Test
    fun `no connection is explained`() = runBlocking {
        server.close()
        updater.setToken("good")
        updater.check()
        assertEquals(Problem.NETWORK, state.problem)
    }
}
