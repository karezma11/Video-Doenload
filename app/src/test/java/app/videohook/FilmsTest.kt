package app.videohook

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import app.videohook.data.PhoneVideo
import app.videohook.data.Vault
import app.videohook.data.VideoOrder
import app.videohook.data.folders
import app.videohook.data.matching
import app.videohook.data.ordered
import app.videohook.engine.Links
import app.videohook.lan.Computer
import app.videohook.lan.Computers
import app.videohook.lan.Lan
import app.videohook.lan.Login
import app.videohook.player.Track
import app.videohook.ui.Zoom
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowStatFs

/** Hands out files as Android's own list of videos does. */
class PretendVideos : ContentProvider() {
    override fun onCreate() = true
    private fun file(uri: Uri) = File(folder, uri.lastPathSegment!!)

    override fun query(uri: Uri, columns: Array<String>?, selection: String?, values: Array<String>?, order: String?): Cursor =
        MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)).apply { file(uri).takeIf { it.exists() }?.let { addRow(arrayOf(it.name, it.length() + lie)) } }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY)
    override fun getType(uri: Uri) = "video/mp4"
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, selection: String?, values: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0

    companion object {
        lateinit var folder: File

        /** How many bytes more it promises than there are. */
        var lie = 0L
    }
}

/** What came with 1.8.0 for videos: the page, the private folder, the zoom, links, and computers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FilmsTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private lateinit var outside: File
    private lateinit var inside: File

    @Before
    fun start() {
        outside = folder.newFolder("outside")
        inside = File(folder.root, "inside")
        PretendVideos.folder = outside
        PretendVideos.lie = 0
        // Nothing is free on the pretend phone until it is told so.
        ShadowStatFs.registerStats(inside, 1_000_000, 500_000, 500_000)
        Robolectric.buildContentProvider(PretendVideos::class.java).create("pretend")
    }

    /** Files are written a moment later, by another thread. */
    private fun written(file: File, words: String) {
        eventually(true) { file.exists() && words in file.readText() }
    }

    private fun <T> eventually(expected: T, actual: () -> T) {
        val end = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < end && actual() != expected) Thread.sleep(5)
        assertEquals(expected, actual())
    }

    private fun video(id: Long, name: String, folder: String, seconds: Int = 0, bytes: Long = 0) = PhoneVideo(id, name, "/storage/emulated/0/$folder", seconds, bytes)

    @Test
    fun `videos are put in order, searched and kept by folder`() {
        val all = listOf(video(3, "زفاف أحمد", "DCIM/Camera", 60, 10), video(2, "trip 10", "Movies", 5, 900), video(1, "Trip 2", "Movies", 300, 50))
        assertEquals(listOf(3L, 2L, 1L), all.ordered(VideoOrder.NEWEST).map { it.id })
        assertEquals(listOf(1L, 3L, 2L), all.ordered(VideoOrder.LONGEST).map { it.id })
        assertEquals(listOf(2L, 1L, 3L), all.ordered(VideoOrder.LARGEST).map { it.id })
        assertEquals(3, all.ordered(VideoOrder.NAME).size)
        assertEquals(listOf(3L), all.matching("احمد").map { it.id })
        assertEquals(listOf(2L, 1L), all.matching("TRIP movies").map { it.id })
        assertEquals(3, all.matching(" ").size)
        assertEquals(listOf("Camera" to 1, "Movies" to 2), all.folders().map { it.place.name to it.videos.size })
        assertEquals("content://media/external/video/media/3", all.first().track.address)
    }

    private fun lie(name: String, content: String): String = "content://pretend/$name".also { File(outside, name).writeText(content) }

    @Test
    fun `a private video lies in the app only, and is there again later`() {
        val address = lie("a film.mp4", "moving pictures")
        val vault = Vault(context, inside, scope)
        assertEquals(Vault.Result.MOVED, runBlocking { vault.add(address) { File(outside, "a film.mp4").delete() } })
        val kept = vault.videos.value.single()
        assertEquals("a film.mp4", kept.file)
        val track = vault.track(kept)
        assertTrue(track.isPrivate)
        assertEquals("a film", track.title)
        assertEquals("moving pictures", File(track.address.toUri().path!!).readText())
        assertNull(vault.moving.value)
        written(File(inside, "videos.json"), "a film.mp4")
        assertEquals(listOf(kept), Vault(context, inside, scope).videos.value)
        assertFalse(vault.open.value)
        runBlocking { vault.delete(kept.id) }
        assertEquals(emptyList<File>(), inside.listFiles()!!.filter { it.isDirectory })
    }

    @Test
    fun `nothing stays half in the private folder`() {
        val address = lie("b.mp4", "bbb")
        val vault = Vault(context, inside, scope)
        assertEquals(Vault.Result.FAILED, runBlocking { vault.add(address) { false } })
        PretendVideos.lie = 5
        assertEquals(Vault.Result.FAILED, runBlocking { vault.add(address) { throw AssertionError("Must not delete what wasn't copied whole") } })
        PretendVideos.lie = Long.MAX_VALUE / 4
        assertEquals(Vault.Result.NO_SPACE, runBlocking { vault.add(address) { throw AssertionError("Must not delete it") } })
        assertEquals(Vault.Result.FAILED, runBlocking { vault.add("content://pretend/nothing.mp4") { true } })
        assertTrue(vault.videos.value.isEmpty())
        assertEquals(emptyList<File>(), inside.listFiles()!!.filter { it.isDirectory })
        assertEquals("bbb", File(outside, "b.mp4").readText())
    }

    @Test
    fun `the only copy of a video is never thrown away`() {
        val address = lie("c.mp4", "ccc")
        val vault = Vault(context, inside, scope)
        val result = runBlocking {
            vault.add(address) {
                File(outside, "c.mp4").delete()
                throw IllegalStateException("After it was deleted")
            }
        }
        assertEquals(Vault.Result.MOVED, result)
        assertEquals("ccc", File(vault.track(vault.videos.value.single()).address.toUri().path!!).readText())

        written(File(inside, "videos.json"), "c.mp4")
        // The app was stopped right after a copy was whole, and in the middle of another.
        File(inside, "whole").mkdirs()
        File(inside, "whole/d.mp4").writeText("ddd")
        File(inside, "half").mkdirs()
        File(inside, "half/.part").writeText("e")
        val later = Vault(context, inside, scope)
        runBlocking { later.tidy() }
        assertEquals(listOf("d.mp4", "c.mp4"), later.videos.value.map { it.file })
        assertFalse(File(inside, "half").exists())
    }

    @Test
    fun `the zoom keeps the place between the fingers, and shows no more black than it must`() {
        val zoom = Zoom()
        zoom.fit(Size(1600f, 900f), Size(2000f, 900f))
        assertTrue(zoom.canFill)
        zoom.toggle()
        assertEquals(1.25f, zoom.scale, 0.001f)
        zoom.toggle()
        assertEquals(1f, zoom.scale, 0.001f)
        zoom.pinch(2f, Offset.Zero, Offset(1000f, 0f))
        assertEquals(2f, zoom.scale, 0.001f)
        // The upper edge was between the fingers and stays there.
        assertEquals(450f, zoom.shift.y, 0.5f)
        zoom.pinch(100f, Offset(1e6f, -1e6f), Offset(1000f, 450f))
        assertEquals(Zoom.MOST, zoom.scale, 0.001f)
        assertEquals(Offset((1600 * 4 - 2000) / 2f, -(900 * 4 - 900) / 2f), zoom.shift)
        zoom.pinch(0.01f, Offset.Zero, Offset.Zero)
        assertEquals(1f, zoom.scale, 0.001f)
        assertEquals(0f, zoom.shift.getDistance(), 0.001f)
        zoom.pinch(1.22f, Offset.Zero, Offset(1000f, 450f))
        zoom.settle()
        assertEquals(1.25f, zoom.scale, 0.001f)
    }

    @Test
    fun `a link to a file or a live stream is told from one to a page`() {
        listOf("https://a.b/c.mp4", "http://192.168.1.4:8080/live.m3u8?key=1", "rtsp://cam.local/1", "HTTPS://a.b/C.MPD#x").forEach { assertEquals(it, Links.media(" $it ")) }
        listOf("https://youtube.com/watch?v=x.mp4x", "https://a.b/c", "a.b/c.mp4", "ftp://a.b/c.mp4", "hello world.mp4", "").forEach { assertNull(it, Links.media(it)) }
        assertTrue(Links.isMedia("فيلم.MKV"))
        assertFalse(Links.isMedia("notes.txt"))
    }

    @Test
    fun `addresses in the network keep every sign of a name`() {
        val address = Lan.address("192.168.1.7", listOf("My Films", "100% ك?.#1", "a+b.mkv"))
        assertEquals(listOf("My Films", "100% ك?.#1", "a+b.mkv"), address.toString().toUri().pathSegments)
        assertEquals(Lan.address("192.168.1.7", listOf("My Films", "100% ك?.#1")), Lan.folderOf(address))
        assertEquals("a+b", Lan.track(address, "PC").title)
        assertTrue(Track.of(Lan.track(address, "PC").toPlayable())!!.address == address.toString())
        assertEquals(listOf("192.168.1.9", "my-pc", "nas.local"), listOf(" \\\\192.168.1.9\\films", "my-pc", "smb://nas.local/a").map(Lan::host))
        listOf("", "a b", "x@y", "//").forEach { assertNull(it, Lan.host(it)) }
        val own = InetAddress.getByName("10.0.2.15") as Inet4Address
        Lan.neighbours(own, 24).let {
            assertEquals(253, it.size)
            assertEquals("10.0.2.1", it.first())
            assertEquals("10.0.2.254", it.last())
            assertFalse("10.0.2.15" in it)
        }
        assertEquals(Lan.neighbours(own, 24), Lan.neighbours(own, 8))
        // Smaller networks count with their own size, and larger ones as if they had 254 addresses.
        assertEquals(listOf("192.168.1.2"), Lan.neighbours(InetAddress.getByName("192.168.1.1") as Inet4Address, 30))
    }

    @Test
    fun `passwords are never written down as they are`() {
        val file = File(folder.root, "computers.json")
        val safe = object : Computers.Safe {
            override fun close(text: String) = text.reversed()
            override fun open(text: String) = text.reversed()
        }
        val computers = Computers(file, scope, safe)
        computers.use("10.0.0.2", Login("me", "wrong"))
        assertFalse(file.exists())
        computers.keep(Computer("10.0.0.2", "PC"), Login("me", "open sesame"))
        computers.keep(Computer("10.0.0.3"), Login())
        written(file, "10.0.0.3")
        assertFalse("sesame" in file.readText())
        assertFalse("sesame" in Login("me", "open sesame").toString())
        Computers(file, scope, safe).let {
            assertEquals(listOf(Computer("10.0.0.3"), Computer("10.0.0.2", "PC")), it.known.value)
            assertEquals(Login("me", "open sesame"), it.login("10.0.0.2"))
            assertEquals(Login(), it.login("10.0.0.9"))
            it.forget("10.0.0.2")
        }
        eventually(false) { "10.0.0.2" in file.readText() }
        assertEquals(listOf(Computer("10.0.0.3")), Computers(file, scope, safe).known.value)

        // Without a place for keys the password isn't kept at all.
        val none = object : Computers.Safe {
            override fun close(text: String): String? = null
            override fun open(text: String): String? = null
        }
        Computers(file, scope, none).keep(Computer("10.0.0.4"), Login("me", "open sesame"))
        written(file, "10.0.0.4")
        assertEquals(Login("me"), Computers(file, scope, none).login("10.0.0.4"))
    }
}
