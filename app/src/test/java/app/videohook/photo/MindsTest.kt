package app.videohook.photo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What goes into the models and what is made of what they say. The models themselves only run on phones. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MindsTest {
    private fun picture(wide: Int, high: Int, color: Int, draw: Canvas.() -> Unit = {}) = createBitmap(wide, high).apply { eraseColor(color); Canvas(this).draw() }

    private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    @Test
    fun `a phone that can't run the models is told so`() {
        // The library is made for phones, so it can't be loaded here either.
        val context = RuntimeEnvironment.getApplication()
        val minds = Minds(context)
        repeat(2) { assertThrows(Minds.Lost::class.java) { runBlocking { minds.withPeople { it(FloatArray(1)) } } } }
        val pack = File.createTempFile("pack", ".zip")
        ZipOutputStream(pack.outputStream()).use { it.putNextEntry(ZipEntry("one")); it.write(ByteArray(8)); it.closeEntry() }
        for (part in listOf("one", "two")) assertThrows(IOException::class.java) { Model.partOf(pack, part, context.cacheDir) }
        assertEquals("nothing is left behind", emptyList<String>(), context.cacheDir.list().orEmpty().filter { it.startsWith("model") })
    }

    @Test
    fun `places that are far from each other are filled one by one`() = runBlocking {
        val photo = picture(1_200, 900, GREY) { drawRect(100f, 100f, 200f, 200f, paint(Color.RED)); drawRect(900f, 600f, 1_000f, 800f, paint(Color.RED)) }
        val hole = picture(1_200, 900, 0) { drawRect(95f, 95f, 205f, 205f, paint(Color.WHITE)); drawRect(895f, 595f, 1_005f, 805f, paint(Color.WHITE)) }
        val places = Eraser.places(hole)
        assertEquals(2, places.size)
        assertEquals(95f / 1_200, places[0].left, 0.01f)
        assertEquals(805f / 900, places[1].bottom, 0.01f)
        var calls = 0
        val fills = Eraser.erase(photo, hole, { input ->
            calls++
            val count = Eraser.SIDE * Eraser.SIDE
            assertEquals(4 * count, input.size)
            // Nothing of what goes away may be told.
            for (i in 0 until count) if (input[i] < 0) assertEquals(0f, input[count + i], 0f) else assertTrue("red is told at $i", input[count + i] < 0.4f)
            listOf(FloatArray(3 * count) { GREY_PART })
        })
        assertEquals(2, calls)
        val result = photo.copy(Bitmap.Config.ARGB_8888, true)
        fills.forEach { Canvas(result).drawBitmap(it.picture, null, RectF(it.left * 1_200, it.top * 900, it.right * 1_200, it.bottom * 900), Paint(Paint.FILTER_BITMAP_FLAG)) }
        for (x in 0 until 1_200 step 7) for (y in 0 until 900 step 7) assertTrue("$x $y ${Integer.toHexString(result.getPixel(x, y))}", abs(Color.red(result.getPixel(x, y)) - 128) < 4)
        // The rest of the photo is not covered.
        assertEquals(0, Color.alpha(fills[0].picture.getPixel(5, 5)))
        // At once it takes one look, and nothing is left out either.
        val all = Eraser.erase(photo, hole, { calls++; listOf(FloatArray(3 * Eraser.SIDE * Eraser.SIDE) { GREY_PART }) }, atOnce = true).single()
        assertEquals(3, calls)
        val once = photo.copy(Bitmap.Config.ARGB_8888, true)
        Canvas(once).drawBitmap(all.picture, null, RectF(all.left * 1_200, all.top * 900, all.right * 1_200, all.bottom * 900), Paint(Paint.FILTER_BITMAP_FLAG))
        for ((x, y) in listOf(150 to 150, 105 to 195, 950 to 700, 995 to 605)) assertTrue("$x $y", abs(Color.red(once.getPixel(x, y)) - 128) < 4)
    }

    @Test
    fun `everything of what was touched is found`() {
        val photo = picture(600, 400, GREY) { drawCircle(300f, 200f, 120f, paint(Color.YELLOW)) }
        var looks = 0
        val mind: Mind = { input ->
            looks++
            assertEquals(Picker.SIDE * Picker.SIDE * 4, input.size)
            // The finger is where it was.
            assertEquals(1f, input[(256 * Picker.SIDE + 256) * 4 + 3], 0f)
            assertEquals(0f, input[(100 * Picker.SIDE + 256) * 4 + 3], 0f)
            listOf(FloatArray(Picker.SIDE * Picker.SIDE) { if (input[it * 4 + 2] < 0.3f) 0.99f else 0.01f })
        }
        val mask = Picker.pick(photo, 0.5f, 0.5f, mind)
        assertEquals(600 to 400, mask.width to mask.height)
        assertEquals(1, looks)
        assertEquals(255, Color.alpha(mask.getPixel(300, 200)))
        assertEquals(255, Color.alpha(mask.getPixel(400, 200)), )
        assertEquals(0, Color.alpha(mask.getPixel(440, 200)))
    }

    @Test
    fun `small things are looked at from closer by`() {
        val photo = picture(1_200, 800, GREY) { drawCircle(900f, 200f, 30f, paint(Color.YELLOW)) }
        val widths = ArrayList<Int>()
        val mask = Picker.pick(photo, 0.75f, 0.25f) { input ->
            val row = (0 until Picker.SIDE).maxOf { y -> (0 until Picker.SIDE).count { input[(y * Picker.SIDE + it) * 4 + 2] < 0.3f } }
            widths += row
            listOf(FloatArray(Picker.SIDE * Picker.SIDE) { if (input[it * 4 + 2] < 0.3f) 0.99f else 0.01f })
        }
        assertEquals(2, widths.size)
        assertTrue("$widths", widths[1] > widths[0] * 3)
        assertEquals(255, Color.alpha(mask.getPixel(900, 200)))
        assertEquals(255, Color.alpha(mask.getPixel(920, 200)))
        assertEquals(0, Color.alpha(mask.getPixel(945, 200)))
    }

    @Test
    fun `letters get a box that leans as they do`() {
        val side = LetterFinder.SIDE
        // A line of text that goes down to the right, and a spot that is too small to mean anything.
        val sure = FloatArray(side * side) { at ->
            val (x, y) = at % side to at / side
            val along = (x - 200) * 0.94f + (y - 200) * 0.342f
            val beside = (y - 200) * 0.94f - (x - 200) * 0.342f
            if (along in 0f..200f && beside in 0f..20f) 0.9f else if (x in 500..502 && y in 500..502) 0.9f else 0f
        }
        val boxes = LetterFinder.outlines(sure, side, side)
        assertEquals(1, boxes.size)
        val (ax, ay, bx, by) = boxes[0]
        val (_, _, _, _, cx) = boxes[0]
        val cy = boxes[0][5]
        assertEquals(200f + 2 * 9f, hypot(bx - ax, by - ay), 12f)
        assertEquals(20f + 2 * 9f, hypot(cx - bx, cy - by), 12f)
        assertEquals(0.364f, (by - ay) / (bx - ax), 0.08f)
        val letters = Letters(boxes[0].map { it / side })
        assertTrue(letters.has(290f / side, 245f / side))
        assertFalse(letters.has(290f / side, 200f / side))
    }

    @Test
    fun `each writing is reported once, however often it is seen`() {
        val photo = picture(2_000, 1_000, Color.WHITE) { drawRect(900f, 450f, 1_100f, 500f, paint(Color.BLACK)); drawRect(100f, 100f, 130f, 110f, paint(Color.BLACK)) }
        val found = LetterFinder.find(photo) { input ->
            val dark = -0.485f / 0.229f + 0.3f
            listOf(FloatArray(LetterFinder.SIDE * LetterFinder.SIDE) { at -> if (input[at] < dark && input[at] != 0f) 0.95f else 0f })
        }
        // The small one can only be seen from closer by.
        assertEquals(2, found.size)
        assertTrue(found.any { it.has(0.5f, 0.475f) })
        assertTrue(found.any { it.has(0.0575f, 0.105f) })
    }

    @Test
    fun `faces are found where they are`() {
        val photo = picture(400, 400, GREY)
        val detector: Mind = { input ->
            assertEquals(128 * 128 * 3, input.size)
            // The place in the middle of the second list: 8 by 8, the 4th to the right and down.
            val at = 512 + (4 * 8 + 4) * 6
            val boxes = FloatArray(896 * 16)
            // The middle of the photo is half a square before that place.
            listOf(-8f, -8f, 32f, 32f, -16f, -8f, 0f, -8f).forEachIndexed { i, value -> boxes[at * 16 + i] = value }
            listOf(boxes, FloatArray(896) { if (it == at) 5f else -5f })
        }
        val faces = FaceFinder.find(photo, detector, { input ->
            assertEquals(256 * 256 * 3, input.size)
            listOf(FloatArray(478 * 3) { if (it % 3 == 2) 0f else if (it < 3) 128f else 0f }, floatArrayOf(20f), floatArrayOf(0f))
        })
        assertEquals(1, faces.size)
        // The middle of the picture that was cut out is the middle of the face, and its corner lies one and a half faces away.
        assertEquals(0.5f, faces[0][0].first, 0.01f)
        assertEquals(0.5f, faces[0][0].second, 0.01f)
        assertEquals(0.5f - 0.25f * 1.5f / 2, faces[0][1].first, 0.01f)
        assertTrue(FaceFinder.find(photo, detector, { listOf(FloatArray(478 * 3), floatArrayOf(-9f), floatArrayOf(0f)) }).isEmpty())
    }

    @Test
    fun `only teeth that are white and eyes that are red are cared for`() {
        val points = FloatArray(478 * 2)
        fun around(which: IntArray, x: Float, y: Float, wide: Float, high: Float) = which.forEachIndexed { at, point ->
            val turn = 2 * Math.PI * at / which.size
            points[point * 2] = x + wide * Math.cos(turn).toFloat()
            points[point * 2 + 1] = y + high * Math.sin(turn).toFloat()
        }
        around(intArrayOf(10, 338, 297, 332, 284, 251, 389, 356, 454, 323, 361, 288, 397, 365, 379, 378, 400, 377, 152, 148, 176, 149, 150, 136, 172, 58, 132, 93, 234, 127, 162, 21, 54, 103, 67, 109), 0.5f, 0.5f, 0.3f, 0.4f)
        around(intArrayOf(78, 95, 88, 178, 87, 14, 317, 402, 318, 324, 308, 415, 310, 311, 312, 13, 82, 81, 80, 191), 0.5f, 0.7f, 0.1f, 0.04f)
        listOf(468 to 0.4f, 473 to 0.6f).forEach { (point, x) ->
            points[point * 2] = x; points[point * 2 + 1] = 0.4f; points[point * 2 + 2] = x + 0.02f; points[point * 2 + 3] = 0.4f
        }
        val face = Features(points)
        val skin = 0xFFD8A888.toInt()
        val calm = FaceMaps.of(picture(400, 400, skin), listOf(face))
        assertNull(calm.teeth)
        assertNull(calm.eyes)
        assertEquals(255, Color.alpha(calm.skin.getPixel(200, 240)))
        assertEquals(0, Color.alpha(calm.skin.getPixel(20, 20)))
        val smiling = FaceMaps.of(picture(400, 400, skin) { drawRect(170f, 270f, 230f, 290f, paint(0xFFE8E0D0.toInt())); drawCircle(160f, 160f, 7f, paint(0xFFE02020.toInt())) }, listOf(face))
        assertNotNull(smiling.teeth)
        assertTrue(Color.alpha(smiling.teeth!!.getPixel(200, 280)) > 200)
        assertTrue(Color.alpha(smiling.eyes!!.getPixel(160, 160)) > 200)
        assertEquals(0, Color.alpha(smiling.eyes!!.getPixel(240, 160)))
    }

    @Test
    fun `parts of a large photo fit together again`() = runBlocking {
        val photo = picture(250, 130, GREY) { drawRect(100f, 40f, 180f, 90f, paint(Color.YELLOW)) }
        val large = Enlarger.enlarge(photo, { input ->
            val side = Enlarger.SIDE * Enlarger.TIMES
            listOf(FloatArray(3 * side * side) { at -> input[((at % (side * side)) / side / 4 * Enlarger.SIDE + at % side / 4) * 3 + at / (side * side)] })
        })
        assertEquals(1_000 to 520, large.width to large.height)
        for (x in 0 until 250) for (y in 0 until 130) assertEquals("$x $y", photo.getPixel(x, y), large.getPixel(x * 4 + 1, y * 4 + 2))
    }

    @Test
    fun `dark photos become lighter and faded ones get their colors back`() {
        val dark = picture(200, 200, 0xFF202020.toInt()) { drawRect(0f, 0f, 200f, 60f, paint(0xFF505058.toInt())); drawRect(0f, 60f, 60f, 200f, paint(0xFF301810.toInt())) }
        val better = Auto.improve(dark)
        assertTrue(better[Dial.EXPOSURE] > 0.05f)
        assertTrue(better[Dial.WHITES] > 0.3f)
        fun Bitmap.light() = (0 until 200 step 20).sumOf { x -> (0 until 200 step 20).sumOf { y -> Color.green(getPixel(x, y)) } }
        assertTrue(Darkroom.develop(dark, Bath(better)).light() > dark.light() * 1.2)
        // Old prints turn yellow and flat.
        val faded = picture(200, 200, 0xFFC8B490.toInt()) { drawRect(0f, 0f, 100f, 200f, paint(0xFF9C8460.toInt())); drawRect(0f, 0f, 200f, 50f, paint(0xFFDCCCA8.toInt())) }
        val revived = Darkroom.develop(faded, Bath(Auto.revive(faded)))
        val (before, after) = faded.getPixel(150, 150) to revived.getPixel(150, 150)
        assertTrue(Color.red(after) - Color.blue(after) < Color.red(before) - Color.blue(before))
        assertTrue(revived.light() != faded.light())
        assertTrue(Color.green(revived.getPixel(150, 20)) - Color.green(revived.getPixel(50, 150)) > Color.green(faded.getPixel(150, 20)) - Color.green(faded.getPixel(50, 150)) + 20)
    }

    private companion object {
        const val GREY = 0xFF808080.toInt()
        const val GREY_PART = 128 / 127.5f - 1
    }
}
