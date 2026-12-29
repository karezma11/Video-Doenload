package app.videohook.photo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.core.graphics.createBitmap
import app.videohook.edit.Crop
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShotsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context get() = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val photo by lazy {
        File(folder.root, "sea.png").also { file -> file.outputStream().use { createBitmap(300, 200).apply { eraseColor(Color.BLUE) }.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    private fun shots() = Shots(File(folder.root, "photos"), scope)

    private fun rest() = runBlocking { scope.coroutineContext.job.children.toList().forEach { it.join() } }

    @Test
    fun `an edit is still there the next time, and the photo is a copy`() = runBlocking<Unit> {
        val shots = shots()
        val shot = shots.begin(context, Uri.fromFile(photo))
        assertEquals(300 to 200, shot.width to shot.height)
        shots.save(shot.copy(worn = Worn(Filter.entries[2])), createBitmap(900, 600).apply { eraseColor(Color.RED) })
        rest()
        assertTrue(photo.delete())
        val again = shots()
        assertEquals(Filter.entries[2], again[shot.id]!!.worn.filter)
        assertEquals(300, again.base(shot).width)
        assertEquals(480, BitmapFactory.decodeFile(again.thumb(shot.id).path).width)
        again.remove(shot.id)
        rest()
        assertNull(shots()[shot.id])
        assertFalse(again.folderOf(shot.id).exists())
    }

    @Test
    fun `something that is no photo leaves nothing behind`() {
        val file = File(folder.root, "words.txt").apply { writeText("Hello") }
        assertThrows(IOException::class.java) { runBlocking { shots().begin(context, Uri.fromFile(file)) } }
        assertEquals(0, File(folder.root, "photos/shots").list().orEmpty().size)
    }

    @Test
    fun `files that nothing needs any longer are deleted`() = runBlocking<Unit> {
        val shots = shots()
        val shot = shots.begin(context, Uri.fromFile(photo))
        val used = Exporter.keep(createBitmap(10, 10), shots.folderOf(shot.id))
        val unused = Exporter.keep(createBitmap(10, 10), shots.folderOf(shot.id))
        shots.tidy(shot.copy(patches = listOf(Patch(used, 0f, 0f, 1f, 1f)))).join()
        assertEquals(setOf(Shots.ORIGINAL, used), shots.folderOf(shot.id).list()!!.toSet() - unused)
        assertFalse(File(shots.folderOf(shot.id), unused).exists())
    }

    @Test
    fun `apps that refuse their files don't stop this one`() {
        val address = Uri.parse("content://strict/1")
        shadowOf(context.contentResolver).registerInputStreamSupplier(address) { throw SecurityException("No") }
        val shots = shots()
        assertThrows(IOException::class.java) { runBlocking { shots.begin(context, address) } }
        assertThrows(IOException::class.java) { runBlocking { shots.bring(context, address, "No") } }
        assertThrows(IOException::class.java) { Exporter.bring(context, address, folder.root) }
        assertTrue(shots.tables.value.isEmpty())
    }

    @Test
    fun `own filters and tables stay`() = runBlocking<Unit> {
        val shots = shots()
        shots.keep("Beach", Shot("one", "photo", 1, 1, adjust = Adjust.PLAIN.with(Dial.WARMTH, 0.4f), worn = Worn(Filter.entries[5], strength = 0.7f)))
        val cube = File(folder.root, "teal.cube").apply { writeText("TITLE \"Teal\"\nLUT_3D_SIZE 2\n0 0 0\n1 0 0\n0 1 0\n1 1 0\n0 0 1\n1 0 1\n0 1 1\n1 1 1\n") }
        val table = shots.bring(context, Uri.fromFile(cube), "teal")
        rest()
        val again = shots()
        assertEquals("Beach", again.recipes.value.single().name)
        assertEquals(0.7f, again.recipes.value.single().worn.strength, 0.001f)
        assertEquals(listOf(table), again.tables.value)
        assertEquals(2, again.table(table.id)!!.size)
        again.forget(again.recipes.value.single())
        again.forget(table)
        rest()
        assertTrue(shots().run { recipes.value.isEmpty() && tables.value.isEmpty() })
    }

    @Test
    fun `a photo gets as large as someone wants, and no larger than the phone can`() {
        val shot = Shot("one", "photo", 4_000, 3_000)
        assertEquals(4_000 to 3_000, Exporter.size(shot, PhotoOutput()))
        assertEquals(1_080 to 810, Exporter.size(shot, PhotoOutput(longest = 1_080)))
        val (wide, high) = Exporter.size(shot, PhotoOutput(), most = 3_000_000f)
        assertTrue("$wide $high", wide * high in 2_950_000..3_050_000)
        assertEquals(2_000 to 3_000, Exporter.size(shot.copy(pose = Pose(crop = Crop(0.25f, 0f, 0.75f, 1f))), PhotoOutput()))
    }

    @Test
    fun `a photo that is clear stays so only where the file can be`() {
        val clear = createBitmap(20, 20)
        fun saved(format: PhotoFormat) = File(folder.root, "saved.${format.ending}").let {
            Exporter.write(clear, format, it)
            BitmapFactory.decodeFile(it.path)
        }
        assertEquals(0, Color.alpha(saved(PhotoFormat.PNG).getPixel(5, 5)))
        assertEquals(Color.WHITE, saved(PhotoFormat.JPG).getPixel(5, 5))
        assertNotNull(saved(PhotoFormat.WEBP))
    }
}
