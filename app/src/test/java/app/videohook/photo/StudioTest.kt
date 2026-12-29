package app.videohook.photo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import app.videohook.edit.Crop
import app.videohook.edit.Face
import app.videohook.edit.Frame
import app.videohook.edit.Layer
import app.videohook.edit.Painter
import app.videohook.edit.Spot
import app.videohook.edit.Words
import java.io.File
import kotlin.math.abs
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val base = createBitmap(200, 100).apply {
        eraseColor(BLUE)
        Canvas(this).drawRect(80f, 20f, 120f, 80f, Paint().apply { color = RED })
    }
    private val plain = Shot("one", "photo", 200, 100)
    private lateinit var studio: Studio

    @Before
    fun open() {
        studio = Studio(folder.root, Painter(RuntimeEnvironment.getApplication())) { null }
    }

    private fun keep(name: String, picture: Bitmap) = File(folder.root, name).outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun near(wanted: Int, found: Int, by: Int = 6) =
        assertTrue("${Integer.toHexString(wanted)} and ${Integer.toHexString(found)}", listOf(24, 16, 8, 0).all { abs(((wanted ushr it) and 0xFF) - ((found ushr it) and 0xFF)) <= by })

    @Test
    fun `a photo nobody touched stays what it is`() {
        assertSame(base, studio.show(plain, base))
        assertSame(base, studio.finish(plain, base))
        assertTrue(plain.isPlain)
        assertFalse(plain.isClear)
    }

    @Test
    fun `what was erased is covered`() {
        keep("fill.png", createBitmap(40, 40).apply { eraseColor(BLUE) })
        val shot = plain.copy(patches = listOf(Patch("fill.png", 0.35f, 0.1f, 0.65f, 0.9f)))
        val clean = studio.show(shot, base)
        near(BLUE, clean.getPixel(100, 50))
        near(RED, base.getPixel(100, 50), 0)
        // The same place in a photo of twice the size.
        near(BLUE, Studio(folder.root, Painter(RuntimeEnvironment.getApplication())) { null }.finish(shot, Bitmap.createScaledBitmap(base, 400, 200, true)).getPixel(200, 100))
    }

    @Test
    fun `the background changes and the subject stays`() {
        keep("subject.png", createBitmap(200, 100).apply { Canvas(this).drawRect(80f, 20f, 120f, 80f, Paint().apply { color = Color.WHITE }) })
        keep("other.png", createBitmap(50, 50).apply { eraseColor(Color.YELLOW) })
        val subject = Area(Area.Kind.FOUND, file = "subject.png")
        fun on(backdrop: Backdrop) = studio.show(plain.copy(backdrop = backdrop), base).also { near(RED, it.getPixel(100, 50)) }.getPixel(20, 50)
        assertEquals(0, Color.alpha(on(Backdrop(subject))))
        near(Color.GREEN, on(Backdrop(subject, Backdrop.Kind.COLOR, Color.GREEN)))
        near(0xFF808080.toInt(), on(Backdrop(subject, Backdrop.Kind.GRADIENT, Color.BLACK, Color.WHITE)))
        near(Color.YELLOW, on(Backdrop(subject, Backdrop.Kind.PICTURE, file = "other.png")))
        // Nothing of the subject gets into the blur around it.
        val blurred = studio.show(plain.copy(backdrop = Backdrop(subject, Backdrop.Kind.BLUR, blur = 1f)), base)
        near(BLUE, blurred.getPixel(74, 50), 14)
        near(BLUE, on(Backdrop(subject, Backdrop.Kind.OWN)))
        assertTrue(plain.copy(backdrop = Backdrop(subject)).isClear)
        assertTrue(plain.copy(backdrop = Backdrop(subject, Backdrop.Kind.OWN)).isPlain)
    }

    @Test
    fun `a large subject before a bright background can be blurred behind`() {
        // Thousands of points that count almost nothing are beside others that are as bright as they can be.
        val chance = java.util.Random(4)
        val (wide, high) = 640 to 457
        val photo = createBitmap(wide, high).apply { setPixels(IntArray(wide * high) { if (chance.nextInt(3) == 0) Color.BLACK else Color.WHITE }, 0, wide, 0, 0, wide, high) }
        keep("large.png", createBitmap(wide, high).apply { Canvas(this).drawRect(150f, 10f, 500f, 457f, Paint().apply { color = Color.WHITE }) })
        val subject = Area(Area.Kind.FOUND, file = "large.png")
        for (blur in listOf(0f, 0.45f, 1f)) {
            val shown = studio.show(Shot("large", "large", wide, high, backdrop = Backdrop(subject, Backdrop.Kind.BLUR, blur = blur)), photo)
            // Two of three points are white, and light is added up and not its numbers.
            near(0xFFD0D0D0.toInt(), shown.getPixel(60, 200), if (blur == 0f) 60 else 24)
        }
    }

    @Test
    fun `parts that were chosen stay where they are when the photo is cropped`() {
        val left = Touch(Area(Area.Kind.CIRCLE, 0.1f, 0.5f, 0.2f, 0.2f, soft = 0f), Adjust.PLAIN.with(Dial.EXPOSURE, 1f))
        val shot = plain.copy(touches = listOf(left))
        val all = studio.show(shot, base)
        assertNotEquals(BLUE, all.getPixel(20, 50))
        near(BLUE, all.getPixel(60, 50))
        // The left half is all that is left, in a mirror.
        val half = studio.show(shot.copy(pose = Pose(mirrored = true, crop = Crop(0.5f, 0f, 1f, 1f))), base)
        assertEquals(100 to 100, half.width to half.height)
        near(all.getPixel(20, 50), half.getPixel(80, 50))
        near(BLUE, half.getPixel(40, 50))
    }

    @Test
    fun `borders, frames, stickers and words are put on top`() {
        val shot = plain.copy(rim = Rim(0.1f, Color.WHITE))
        val framed = studio.show(shot, base)
        assertEquals(220 to 120, framed.width to framed.height)
        assertEquals(220 to 120, shot.size)
        near(Color.WHITE, framed.getPixel(3, 60))
        near(BLUE, framed.getPixel(20, 60))
        val round = studio.show(plain.copy(rim = Rim(round = 0.3f)), base)
        assertEquals(0, Color.alpha(round.getPixel(0, 0)))
        near(BLUE, round.getPixel(100, 5))
        val dressed = plain.copy(
            frame = Frame.POLAROID, words = listOf(Words("مرحبًا", Face.READEX, size = 0.3f, x = 0.2f)),
            stickers = listOf(Layer("😀", Layer.Kind.STICKER, spot = Spot(0.8f, 0.5f, 0.2f))),
        )
        val shown = studio.show(dressed, base)
        assertFalse(shown.sameAs(base))
        assertSame(base, studio.show(dressed, base, dressed = false))
    }

    @Test
    fun `it comes back as it was kept`() {
        val shot = plain.copy(
            name = "رحلة", patches = listOf(Patch("a.png", 0f, 0.25f, 0.5f, 1f)), beauty = Beauty("skin.png", null, "eyes.png", 0.5f, 0.25f, 0f, 1f),
            backdrop = Backdrop(Area(Area.Kind.FOUND, file = "s.png", strokes = listOf(Stroke(listOf(0.25f, 0.5f, 0.75f, 0.5f), 0.25f, erase = true))), Backdrop.Kind.GRADIENT, RED, BLUE),
            pose = Pose(1, true, 4f, 0.5f, -0.25f, Crop(0.25f, 0f, 0.75f, 1f)), adjust = Adjust.PLAIN.with(Dial.EXPOSURE, 0.5f), touches = listOf(Touch(Area(Area.Kind.BAND, turn = 30f), Adjust.PLAIN.with(Dial.WARMTH, 0.5f))),
            worn = Worn(Filter.entries[5], strength = 0.5f), frame = Frame.GOLD, tint = RED, rim = Rim(0.125f, BLUE, 0.25f), words = listOf(Words("أهلًا")), stickers = listOf(Layer("😀", Layer.Kind.STICKER)), changedAt = 7,
        )
        assertEquals(shot, Shot.fromJson(JSONObject(shot.toJson().toString())))
        assertEquals(2, shot.beauty.touches().size)
        val recipe = Recipe("r", "دافئ", shot.adjust, shot.worn)
        assertEquals(recipe, Recipe.fromJson(JSONObject(recipe.toJson().toString())))
        val other = plain.like(shot)
        assertEquals(shot.worn, other.worn)
        assertEquals(Pose.PLAIN, other.pose)
        assertTrue(other.patches.isEmpty())
    }

    @Test
    fun `changes can be taken back and made again`() {
        val undo = Undo(0)
        assertFalse(undo.canUndo)
        assertFalse(undo.change { it })
        // Moving one slider is one change.
        (1..5).forEach { step -> undo.change("slider") { step } }
        undo.change("other") { it + 10 }
        assertEquals(15, undo.now)
        undo.undo()
        assertEquals(5, undo.now)
        undo.undo()
        assertEquals(0, undo.now)
        assertFalse(undo.canUndo)
        undo.redo()
        undo.redo()
        assertEquals(15, undo.now)
        assertFalse(undo.canRedo)
        undo.settle()
        undo.change("other") { 20 }
        undo.undo()
        assertEquals(15, undo.now)
    }

    private companion object {
        const val RED = 0xFFC83020.toInt()
        const val BLUE = 0xFF2050B0.toInt()
    }
}
