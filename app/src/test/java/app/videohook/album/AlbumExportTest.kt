package app.videohook.album

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import app.videohook.edit.Cut
import app.videohook.edit.Fill
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AlbumExportTest {
    @get:Rule val folder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun album(): Album {
        val prints = List(3) { index ->
            val file = File(folder.root, "$index.jpg")
            Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888).run { eraseColor(Color.RED); file.outputStream().use { compress(Bitmap.CompressFormat.JPEG, 90, it) } }
            Print(file.name, 600, 400, takenAt = index * 60_000L)
        }
        return Album.made("a", AlbumKind.TRAVEL, Paper.A5, "رحلة الصيف", "", prints)
    }

    @Test
    fun `a file for printers has every page in the size of its paper`() = runBlocking {
        val album = album()
        val told = ArrayList<Int>()
        val file = ByteArrayOutputStream().also { AlbumExport(context, folder.root).pdf(album, it) { page -> told += page } }.toByteArray().toString(Charsets.ISO_8859_1)
        assertTrue(file.startsWith("%PDF-1.4") && file.trimEnd().endsWith("%%EOF"))
        assertEquals(album.pages.size, Regex("/Type /Page ").findAll(file).count())
        assertEquals(album.pages.indices.toList(), told)
        // 148 x 210 millimeters in points of 1/72 inch.
        assertTrue(Regex("""/MediaBox \[0 0 419\.5\d* 595\.2\d*]""").containsMatchIn(file))
    }

    @Test
    fun `nothing of a page is cut off in the video of an album`() = runBlocking {
        val album = album()
        val into = folder.newFolder()
        val project = AlbumExport(context, folder.root).video(album, "p", into)
        assertEquals("رحلة الصيف", project.name)
        assertEquals(album.pages.size, project.clips.size)
        assertEquals(listOf(Cut.NONE) + List(album.pages.size - 1) { Cut.PAGE }, project.clips.map { it.cut })
        assertTrue(project.clips.all { it.photo && it.fill == Fill.BLUR })
        for (clip in project.clips) {
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(clip.address.toUri().path, it) }
            assertEquals(album.paper.ratio, size.outWidth.toFloat() / size.outHeight, 0.01f)
        }
    }
}
