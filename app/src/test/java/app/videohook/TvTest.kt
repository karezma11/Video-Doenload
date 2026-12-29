package app.videohook

import android.app.Application
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import app.videohook.engine.Cue
import app.videohook.engine.MediaInfo
import app.videohook.engine.Streams
import app.videohook.lan.Computers
import app.videohook.lan.Lan
import app.videohook.player.Track
import app.videohook.tv.CastMessage
import app.videohook.tv.CastState
import app.videohook.tv.CastWire
import app.videohook.tv.Dash
import app.videohook.tv.Television
import app.videohook.tv.Tv
import app.videohook.tv.TvFiles
import app.videohook.tv.TvPlayer
import app.videohook.tv.TvServer
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Behaves like a Chromecast, as far as this app can tell. */
private class PretendTv(folder: File) : AutoCloseable {
    val heard = CopyOnWriteArrayList<JSONObject>()
    private val server: SSLServerSocket
    private var visitor: SSLSocket? = null
    private var media: JSONObject? = null
    private var session = 0
    val port get() = server.localPort

    init {
        // Such a TV makes its own certificate too.
        val file = File(folder, "tv.p12")
        val made = ProcessBuilder(
            File(System.getProperty("java.home"), "bin/keytool").path, "-genkeypair", "-alias", "tv", "-keyalg", "RSA", "-storetype", "PKCS12", "-keystore", file.path,
            "-storepass", "pretend", "-dname", "CN=tv", "-validity", "2",
        ).redirectErrorStream(true).start()
        made.inputStream.readBytes()
        assertEquals(0, made.waitFor())
        val keys = KeyStore.getInstance("PKCS12").apply { file.inputStream().use { load(it, "pretend".toCharArray()) } }
        val managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(keys, "pretend".toCharArray()) }.keyManagers
        server = SSLContext.getInstance("TLS").apply { init(managers, null, null) }.serverSocketFactory.createServerSocket(0) as SSLServerSocket
        thread(isDaemon = true) {
            try {
                while (true) serve((server.accept() as SSLSocket).also { visitor = it })
            } catch (_: IOException) {
                // Closed at the end of the test.
            }
        }
    }

    private fun serve(socket: SSLSocket) = try {
        val input = socket.inputStream
        while (true) hear(CastWire.read(input))
    } catch (_: IOException) {
        // The app hung up.
    }

    private fun hear(message: CastMessage) {
        val json = JSONObject(message.text)
        heard += json
        when (json.getString("type")) {
            "PING" -> say("urn:x-cast:com.google.cast.tp.heartbeat", """{"type":"PONG"}""")
            "LAUNCH" -> say(
                "urn:x-cast:com.google.cast.receiver",
                """{"type":"RECEIVER_STATUS","requestId":${json.getInt("requestId")},"status":{"applications":[{"appId":"CC1AD845","sessionId":"s1","transportId":"web-1"}],"volume":{"level":0.5,"muted":false}}}""",
            )

            "LOAD" -> {
                media = json.getJSONObject("media")
                session++
                status("BUFFERING", json.getDouble("currentTime"))
                status(if (json.getBoolean("autoplay")) "PLAYING" else "PAUSED", json.getDouble("currentTime"), 60.0)
            }

            "PLAY" -> status("PLAYING", 7.0)
            "PAUSE" -> status("PAUSED", 8.0)
            "SEEK" -> status("PLAYING", json.getDouble("currentTime"))
        }
    }

    fun status(state: String, at: Double, seconds: Double? = null, reason: String? = null) = say(
        "urn:x-cast:com.google.cast.media",
        JSONObject().put("type", "MEDIA_STATUS").put("requestId", 0).put(
            "status",
            JSONArray().put(
                JSONObject().put("mediaSessionId", session).put("playerState", state).put("currentTime", at).putOpt("idleReason", reason)
                    .put("media", JSONObject(media.toString()).putOpt("duration", seconds)),
            ),
        ).toString(), from = "web-1",
    )

    @Synchronized
    fun say(about: String, text: String, from: String = "receiver-0") = CastWire.write(CastMessage(from, "sender-0", about, text), visitor!!.outputStream)

    fun hangUp() = visitor!!.close()
    fun loads() = heard.filter { it.getString("type") == "LOAD" }

    override fun close() {
        visitor?.close()
        server.close()
    }
}

/** What came with 1.8.0 for TVs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TvTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val closing = mutableListOf<AutoCloseable>()

    @After
    fun end() = closing.forEach { it.close() }

    private fun <T> eventually(expected: T, actual: () -> T) {
        val end = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < end) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            if (actual() == expected) return
            Thread.sleep(10)
        }
        assertEquals(expected, actual())
    }

    @Test
    fun `messages keep their form`() {
        val long = "ن".repeat(300)
        val message = CastMessage("sender-0", "receiver-0", "urn:x-cast:x", """{"type":"$long"}""")
        val bytes = ByteArrayOutputStream().also { CastWire.write(message, it) }.toByteArray()
        // The version, and the kind, which must be there although they are nothing.
        assertEquals(listOf<Byte>(8, 0, 0x12, 8), bytes.slice(4..7))
        assertEquals(message, CastWire.read(ByteArrayInputStream(bytes)))
        listOf(byteArrayOf(0x7F, 0, 0, 0), byteArrayOf(0, 0, 0, 2, 0x12, 100), byteArrayOf(0, 0, 0, 1, 0x12)).forEach { broken ->
            try {
                CastWire.read(ByteArrayInputStream(broken))
                throw AssertionError("Read something")
            } catch (_: IOException) {
                // As it should.
            }
        }
    }

    private fun fetch(address: String, range: String? = null, method: String = "GET") = (URL(address).openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection).run {
        requestMethod = method
        range?.let { setRequestProperty("Range", it) }
        Triple(responseCode, if (responseCode < 400) inputStream.readBytes().decodeToString() else "", this)
    }

    @Test
    fun `the TV gets any part of what it was offered, and nothing else`() {
        val server = TvServer().also { closing += AutoCloseable(it::stop) }
        val base = "http://127.0.0.1:${server.start()}"
        val path = server.offer(TvServer.Text("text/vtt", "0123456789"), "vtt")
        assertTrue(path, Regex("/[0-9a-f]{32}\\.vtt").matches(path))
        fetch(base + path).let { (code, text, answer) ->
            assertEquals(200 to "0123456789", code to text)
            assertEquals("text/vtt", answer.contentType)
            assertEquals("*", answer.getHeaderField("Access-Control-Allow-Origin"))
        }
        fetch(base + path, "bytes=3-5").let { (code, text, answer) ->
            assertEquals(206 to "345", code to text)
            assertEquals("bytes 3-5/10", answer.getHeaderField("Content-Range"))
        }
        assertEquals("789", fetch(base + path, "bytes=7-").second)
        assertEquals("89", fetch(base + path, "bytes=-2").second)
        assertEquals("89", fetch(base + path, "bytes=8-99").second)
        assertEquals(416, fetch(base + path, "bytes=10-").first)
        assertEquals("", fetch(base + path, method = "HEAD").second)
        assertEquals(204, fetch(base + path, method = "OPTIONS").first)
        assertEquals(404, fetch("$base/0.vtt").first)
        server.withdraw(listOf(path))
        assertEquals(404, fetch(base + path).first)
    }

    @Test
    fun `a file without a length is sent to its end`() {
        val server = TvServer().also { closing += AutoCloseable(it::stop) }
        val path = server.offer(object : TvServer.Source {
            override val type = "video/mp4"
            override val length: Long? = null
            override fun open(position: Long, length: Long?) = "abcdef".drop(position.toInt()).byteInputStream()
        }, "mp4")
        assertEquals("abcdef", fetch("http://127.0.0.1:${server.start()}$path").second)
    }

    private fun box(name: String, content: ByteArray = ByteArray(0)) = ByteArrayOutputStream().also { DataOutputStream(it).run { writeInt(content.size + 8); writeBytes(name); write(content) } }.toByteArray()

    @Test
    fun `finds the index of a file, and writes the list for the TV`() {
        val index = ByteArrayOutputStream().also {
            DataOutputStream(it).run {
                writeInt(0)
                writeInt(1)
                writeInt(1_000)
                writeInt(0)
                writeInt(0)
                writeShort(0)
                writeShort(2)
                listOf(5_000, 2_500).forEach { length ->
                    writeInt(4_000)
                    writeInt(length)
                    writeInt(0)
                }
            }
        }.toByteArray()
        val codecs = byteArrayOf(1, 0x64, 0, 0x28)
        val file = box("ftyp", ByteArray(16)) + box("moov", ByteArray(20) + box("avcC", codecs)) + box("sidx", index) + box("moof")
        val found = Dash.index(file)!!
        assertEquals(24 + 8 + 20 + 12 - 1L, found.start)
        assertEquals(found.start + 1, found.from)
        assertEquals(found.from + 8 + index.size - 1, found.to)
        assertEquals(7.5, found.seconds, 0.001)
        assertEquals("avc1.640028", Dash.videoCodecs(file))
        assertNull(Dash.videoCodecs(box("moov")))
        assertNull(Dash.index(box("moov") + box("moof")))
        assertNull(Dash.index(file.copyOf(70)))
        val list = Dash.list(listOf(Dash.Part("http://a/v.mp4", "video/mp4", "avc1.640028", found, 9)))
        javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(list.byteInputStream())
        assertTrue(list, """mediaPresentationDuration="PT7.500S"""" in list && """indexRange="${found.from}-${found.to}"""" in list && """range="0-${found.start}"""" in list)
    }

    @Test
    fun `subtitles get the form of the web`() =
        assertEquals("WEBVTT\n\n00:00:01.500 --> 01:02:03.004\nhi\n", TvFiles.vtt(listOf(Cue(1_500, 3_723_004, "hi"))))

    private fun television(words: List<Cue> = emptyList()): Television {
        val lan = Lan(Computers(File(folder.root, "computers.json"), scope))
        val streams = Streams(scope) { MediaInfo(it, "x") }
        return Television(context, scope, files = { TvFiles(context, streams, lan, it) }, words = { words })
    }

    @Test
    fun `the TV plays the queue, and the phone goes on where it was`() {
        val pretend = PretendTv(folder.root).also { closing += it }
        val one = File(folder.root, "one.mp4").apply { writeText("first film") }
        val two = File(folder.root, "two.mp4").apply { writeText("second") }
        val television = television(listOf(Cue(1_000, 2_000, "hello")))
        val player = ExoPlayer.Builder(context).build().also { closing += AutoCloseable(it::release) }
        val tracks = listOf(one, two).map { Track(it.name, "file://${it.path}", false, it.nameWithoutExtension, "me") }
        player.setMediaItems(tracks.map { it.toPlayable() }, 0, 5_000)
        player.playWhenReady = true
        var ended = 0
        television.choose(Tv("Living room", "127.0.0.1", pretend.port))
        val onTv = TvPlayer(player, television, scope) { ended++ }

        eventually(CastState.Playing.PLAYING) { television.state.value.state }
        assertFalse(player.playWhenReady)
        assertTrue(onTv.isPlaying)
        assertEquals(60_000L, onTv.duration)
        assertTrue(onTv.currentPosition in 5_000..9_000)
        assertEquals(10, onTv.deviceVolume)
        assertTrue(onTv.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))
        val first = pretend.loads().single()
        assertEquals(5.0, first.getDouble("currentTime"), 0.01)
        assertEquals("video/mp4", first.getJSONObject("media").getString("contentType"))
        assertEquals("first film", fetch(first.getJSONObject("media").getString("contentId")).second)
        assertTrue("hello" in fetch(first.getJSONObject("media").getJSONArray("tracks").getJSONObject(0).getString("trackContentId")).second)

        onTv.pause()
        eventually(CastState.Playing.PAUSED) { television.state.value.state }
        assertEquals(8_000L, onTv.currentPosition)
        assertFalse(onTv.playWhenReady)
        onTv.seekTo(30_000)
        eventually(30.0) { pretend.heard.lastOrNull { it.getString("type") == "SEEK" }?.getDouble("currentTime") }
        onTv.setDeviceVolume(4, 0)
        eventually(0.2) { pretend.heard.lastOrNull { it.getString("type") == "SET_VOLUME" }?.getJSONObject("volume")?.getDouble("level")?.let { Math.round(it * 100) / 100.0 } }

        // New subtitles come with the film anew, at the same place and still paused or not.
        onTv.again()
        eventually(2) { pretend.loads().size }
        assertEquals(30.0, pretend.loads()[1].getDouble("currentTime"), 3.0)

        // Somebody uses the remote control of the TV.
        pretend.status("PLAYING", 31.0)
        eventually(true) { onTv.playWhenReady }
        pretend.status("IDLE", 0.0, reason = "FINISHED")
        eventually(3) { pretend.loads().size }
        assertEquals(1, ended)
        assertEquals(1, onTv.currentMediaItemIndex)
        assertEquals("second", fetch(pretend.loads()[2].getJSONObject("media").getString("contentId")).second)
        eventually(true) { onTv.isPlaying }

        pretend.status("PAUSED", 42.0)
        eventually(42_000L) { onTv.currentPosition }
        television.leave()
        onTv.leave()
        assertEquals(1, player.currentMediaItemIndex)
        assertEquals(42_000L, player.currentPosition)
        assertFalse(player.playWhenReady)
        eventually(true) { pretend.heard.any { it.getString("type") == "STOP" } }
        assertNull(television.view.value.on)
    }

    @Test
    fun `what a TV can't play is said, and a TV that is gone is let go`() {
        val pretend = PretendTv(folder.root).also { closing += it }
        val film = File(folder.root, "film.mkv").apply { writeText("x") }
        val television = television()
        val player = ExoPlayer.Builder(context).build().also { closing += AutoCloseable(it::release) }
        player.setMediaItem(Track("f", "file://${film.path}", false, "f", "").toPlayable())
        player.playWhenReady = true
        television.choose(Tv("Kitchen", "127.0.0.1", pretend.port))
        val onTv = TvPlayer(player, television, scope) { }
        eventually(true) { onTv.isPlaying }
        assertEquals("video/x-matroska", pretend.loads().single().getJSONObject("media").getString("contentType"))
        pretend.status("IDLE", 0.0, reason = "ERROR")
        eventually(Player.STATE_IDLE) { onTv.playbackState }
        assertTrue(onTv.playerError != null)
        onTv.play()
        eventually(2) { pretend.loads().size }
        pretend.hangUp()
        eventually(null) { television.view.value.on }
        onTv.leave()
        assertEquals(0, player.currentMediaItemIndex)
    }
}
