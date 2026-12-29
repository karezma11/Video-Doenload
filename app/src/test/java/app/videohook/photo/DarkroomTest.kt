package app.videohook.photo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import app.videohook.edit.Crop
import java.io.IOException
import kotlin.math.abs
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DarkroomTest {
    /** From black on the left to white on the right, with a red, a green and a blue field below. */
    private val photo = Bitmap.createBitmap(180, 120, Bitmap.Config.ARGB_8888).also {
        Canvas(it).run {
            drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 180f, 0f, Color.BLACK, Color.WHITE, Shader.TileMode.CLAMP) })
            listOf(0xFFC04030, 0xFF40A050, 0xFF3060C0).forEachIndexed { at, color -> drawRect(60f * at, 60f, 60f * (at + 1), 120f, Paint().apply { this.color = color.toInt() }) }
        }
    }

    private fun develop(vararg dials: Pair<Dial, Float>) = Darkroom.develop(photo, Bath(Adjust(*dials)))

    private fun Bitmap.light(x: Int, y: Int) = getPixel(x, y).let { 0.2126f * Color.red(it) + 0.7152f * Color.green(it) + 0.0722f * Color.blue(it) }

    private fun near(message: String, wanted: Int, found: Int, by: Int = 3) =
        assertTrue("$message: ${Integer.toHexString(wanted)} and ${Integer.toHexString(found)}", listOf(16, 8, 0).all { abs(((wanted shr it) and 0xFF) - ((found shr it) and 0xFF)) <= by })

    @Test
    fun `nothing is done without a reason`() {
        assertSame(photo, develop())
        val color = floatArrayOf(0.3f, 0.6f, 0.9f)
        Tones(Adjust.PLAIN).on(color)
        assertEquals(listOf(0.3f, 0.6f, 0.9f), color.toList())
        // Going through the table changes nothing that could be seen.
        val (red, green, blue) = List(3) { i -> floatArrayOf(color[i]) }
        Cube.plain().on(red, green, blue, 1)
        assertEquals(0.3f, red[0], 0.001f)
        assertEquals(0.6f, green[0], 0.001f)
        assertEquals(0.9f, blue[0], 0.001f)
    }

    @Test
    fun `each slider does what its name says`() {
        val middle = photo.light(90, 20)
        assertTrue(develop(Dial.EXPOSURE to 0.5f).light(90, 20) > middle + 20)
        assertTrue(develop(Dial.EXPOSURE to -0.5f).light(90, 20) < middle - 20)
        assertTrue("white stays white", develop(Dial.EXPOSURE to 1f).light(178, 20) in 250f..255f)
        develop(Dial.CONTRAST to 0.6f).let { assertTrue(it.light(40, 20) < photo.light(40, 20) - 8 && it.light(140, 20) > photo.light(140, 20) + 8) }
        develop(Dial.SHADOWS to 0.8f).let { shadows ->
            val gains = listOf(40, 150).map { shadows.light(it, 20) - photo.light(it, 20) }
            assertTrue("mostly dark places: $gains", gains[0] > 20 && gains[0] > gains[1] * 2)
        }
        develop(Dial.HIGHLIGHTS to -0.8f).let { calm ->
            val losses = listOf(40, 140).map { photo.light(it, 20) - calm.light(it, 20) }
            assertTrue("mostly light places: $losses", losses[1] > 20 && losses[1] > losses[0] * 2)
        }
        develop(Dial.WARMTH to 0.7f).getPixel(90, 20).let { assertTrue(Color.red(it) > Color.blue(it) + 30) }
        develop(Dial.TINT to -0.8f).getPixel(90, 20).let { assertTrue(Color.green(it) > Color.red(it) + 10) }
        develop(Dial.SATURATION to -1f).getPixel(30, 90).let { assertTrue(abs(Color.red(it) - Color.blue(it)) <= 2) }
        develop(Dial.FADE to 1f).let { assertTrue(it.light(1, 20) > 30) }
        develop(Dial.VIGNETTE to 0.8f).let { assertTrue(it.light(178, 2) < photo.light(178, 2) - 40 && abs(it.light(90, 59) - photo.light(90, 59)) < 4) }
        develop(Dial.GRAIN to 0.8f).let { dusty -> assertTrue((60..100).map { dusty.light(it, 20) - photo.light(it, 20) }.let { it.max() - it.min() } > 10) }
        develop(Dial.SHADE to 0.8f, Dial.SHADE_HUE to 0.66f).getPixel(30, 20).let { assertTrue(Color.blue(it) > Color.green(it) + 8) }
    }

    @Test
    fun `lights never go the wrong way`() {
        val greys = List(33) { it / 32f }
        val dials = listOf(Dial.EXPOSURE, Dial.CONTRAST, Dial.HIGHLIGHTS, Dial.SHADOWS, Dial.WHITES, Dial.BLACKS, Dial.FADE)
        for (dial in dials) for (value in listOf(dial.range.start, dial.range.endInclusive)) {
            val tones = Tones(Adjust(dial to value))
            val lights = greys.map { grey -> floatArrayOf(grey, grey, grey).also(tones::on)[1] }
            assertTrue("$dial at $value: $lights", lights.zipWithNext().all { (darker, lighter) -> lighter >= darker - 0.0005f })
        }
        Filter.entries.forEach { filter ->
            val tones = Tones(filter.adjust)
            val lights = greys.map { grey -> floatArrayOf(grey, grey, grey).also(tones::on).let(Tones::luma) }
            assertTrue("${filter.name}: $lights", lights.zipWithNext().all { (darker, lighter) -> lighter >= darker - 0.004f })
            assertTrue("${filter.name} leaves enough between dark and light", lights.last() - lights.first() > 0.45f)
        }
    }

    @Test
    fun `one color is changed without the others`() {
        val greener = Darkroom.develop(photo, Bath(Adjust.PLAIN.with(Hue.RED, Band(saturation = -1f)).with(Hue.ORANGE, Band(saturation = -1f))))
        greener.getPixel(30, 90).let { assertTrue(Color.red(it) - Color.blue(it) < 60) }
        near("green stays", photo.getPixel(90, 90), greener.getPixel(90, 90))
        near("blue stays", photo.getPixel(150, 90), greener.getPixel(150, 90))
        near("grey stays", photo.getPixel(90, 20), greener.getPixel(90, 20))
        val turned = Darkroom.develop(photo, Bath(Adjust.PLAIN.with(Hue.BLUE, Band(hue = 1f)))).getPixel(150, 90)
        assertTrue("blue becomes purple", Color.red(turned) > Color.green(turned))
        val lighter = Darkroom.develop(photo, Bath(Adjust.PLAIN.with(Hue.GREEN, Band(light = 1f))))
        assertTrue(lighter.light(90, 90) > photo.light(90, 90) + 20)
    }

    @Test
    fun `curves go through their points and stay between them`() {
        val table = Tones.table(listOf(Bend(0f, 0.1f), Bend(0.5f, 0.7f), Bend(1f, 0.9f)))
        assertEquals(0.1f, table.first(), 0.001f)
        assertEquals(0.7f, table[128], 0.001f)
        assertEquals(0.9f, table.last(), 0.001f)
        assertTrue(table.asList().zipWithNext().all { (a, b) -> b >= a })
        val red = Darkroom.develop(photo, Bath(Adjust.PLAIN.with(Channel.RED, listOf(Bend(0f, 0f), Bend(0.5f, 0.8f), Bend(1f, 1f))))).getPixel(90, 20)
        assertTrue(Color.red(red) > 195 && abs(Color.green(red) - Color.green(photo.getPixel(90, 20))) <= 2)
        assertTrue(Adjust.PLAIN.with(Channel.ALL, Adjust.STRAIGHT).isPlain)
    }

    @Test
    fun `half of a filter is halfway there`() {
        val look = Adjust(Dial.SATURATION to -1f)
        val whole = Darkroom.develop(photo, Bath(look = look)).getPixel(30, 90)
        val half = Darkroom.develop(photo, Bath(look = look, strength = 0.5f)).getPixel(30, 90)
        val own = photo.getPixel(30, 90)
        assertEquals((Color.red(own) + Color.red(whole)) / 2f, Color.red(half).toFloat(), 3f)
        assertSame(photo, Darkroom.develop(photo, Bath(look = look, strength = 0f)))
    }

    @Test
    fun `a part of the photo is changed alone`() {
        val area = Area(Area.Kind.CIRCLE, 0.25f, 0.25f, 0.2f, 0.2f, soft = 0.3f)
        val mask = area.paint(90, 60) { null }
        val lighter = Darkroom.develop(photo, Bath(locals = listOf(Local(mask, Adjust(Dial.EXPOSURE to 0.8f)))))
        assertTrue(lighter.light(45, 30) > photo.light(45, 30) + 30)
        near("outside", photo.getPixel(150, 30), lighter.getPixel(150, 30))
        val blurred = Darkroom.develop(photo, Bath(locals = listOf(Local(Area(Area.Kind.CIRCLE, 0.33f, 0.75f, 0.3f, 0.3f).paint(90, 60) { null }, Adjust(Dial.BLUR to 1f)))))
        assertTrue("the edge between red and green is gone", abs(blurred.light(57, 90) - blurred.light(62, 90)) < abs(photo.light(57, 90) - photo.light(62, 90)) / 2)
        near("the other edge stays", photo.getPixel(117, 90), blurred.getPixel(117, 90))
    }

    @Test
    fun `areas are where they were painted`() {
        fun Bitmap.alpha(x: Int, y: Int) = Color.alpha(getPixel(x, y))
        val brush = Area(Area.Kind.BRUSH, strokes = listOf(Stroke(listOf(0.2f, 0.5f, 0.8f, 0.5f), 0.2f, 0.2f), Stroke(listOf(0.5f, 0.5f), 0.3f, 0.1f, erase = true)))
        val painted = brush.paint(200, 100) { null }
        assertTrue(painted.alpha(60, 50) > 240)
        assertEquals(0, painted.alpha(100, 50))
        assertEquals(0, painted.alpha(60, 90))
        assertTrue(brush.copy(inverted = true, strokes = emptyList()).paint(200, 100) { null }.alpha(5, 5) > 250)
        val slope = Area(Area.Kind.SLOPE, 0.5f, 0.5f, high = 0.3f).paint(200, 100) { null }
        assertTrue(slope.alpha(100, 5) > 250 && slope.alpha(100, 50) in 100..155 && slope.alpha(100, 95) == 0)
        val band = Area(Area.Kind.BAND, 0.5f, 0.5f, high = 0.3f, soft = 0.4f).paint(200, 100) { null }
        assertTrue("${band.alpha(100, 50)} ${band.alpha(100, 5)}", band.alpha(100, 50) > 250 && band.alpha(100, 5) == 0 && band.alpha(100, 95) == 0)
        val turned = Area(Area.Kind.SLOPE, 0.5f, 0.5f, high = 0.2f, turn = 90f).paint(200, 100) { null }
        assertTrue(turned.alpha(190, 50) > 250 && turned.alpha(10, 50) == 0)
        val found = Area(Area.Kind.FOUND, file = "a", inverted = true).paint(200, 100) { painted }
        assertTrue(found.alpha(60, 50) < 15 && found.alpha(60, 90) == 255)
    }

    @Test
    fun `a photo is turned, mirrored and straightened`() {
        fun at(pose: Pose, x: Float, y: Float): Pair<Float, Float> {
            val (wide, high) = pose.size(180, 120)
            val point = floatArrayOf(x * 180, y * 120).also(pose.matrix(180f, 120f, wide.toFloat(), high.toFloat())::mapPoints)
            return point[0] / wide to point[1] / high
        }
        fun same(wanted: Pair<Float, Float>, found: Pair<Float, Float>) {
            assertEquals("$wanted $found", wanted.first, found.first, 0.01f)
            assertEquals("$wanted $found", wanted.second, found.second, 0.01f)
        }
        same(0.1f to 0.2f, at(Pose.PLAIN, 0.1f, 0.2f))
        same(0.8f to 0.1f, at(Pose.PLAIN.turned(), 0.1f, 0.2f))
        same(0.9f to 0.2f, at(Pose.PLAIN.flipped(), 0.1f, 0.2f))
        assertEquals(120 to 180, Pose.PLAIN.turned().size(180, 120))
        // Whatever was done before, a quarter more and a mirror do the same to what is seen.
        val some = Pose(1, true, 7f, 0.4f, -0.3f, Crop(0.1f, 0.2f, 0.7f, 0.9f))
        val (x, y) = at(some, 0.4f, 0.5f)
        same(1 - x to y, at(some.flipped(), 0.4f, 0.5f))
        same(1 - y to x, at(some.turned(), 0.4f, 0.5f))
        // No corner is ever empty.
        val studio = Pose(lean = 20f, upright = 0.8f, across = -0.5f)
        val back = android.graphics.Matrix().also { studio.matrix(180f, 120f, 180f, 120f).invert(it) }
        val corners = floatArrayOf(0f, 0f, 180f, 0f, 180f, 120f, 0f, 120f).also(back::mapPoints)
        assertTrue(corners.asList().chunked(2).all { (cx, cy) -> cx in -0.1f..180.1f && cy in -0.1f..120.1f })
        assertTrue("some corner touches the edge", corners.asList().chunked(2).any { (cx, cy) -> cx < 0.5f || cx > 179.5f || cy < 0.5f || cy > 119.5f })
    }

    @Test
    fun `tables of other programs are read`() {
        val swap = Cube.read(sequenceOf("TITLE \"Swap\"", "# red becomes blue", "LUT_3D_SIZE 2", "0 0 0", "0 0 1", "0 1 0", "0 1 1", "1 0 0", "1 0 1", "1 1 0", "1 1 1"))
        val swapped = Darkroom.develop(photo, Bath(table = swap)).getPixel(30, 90)
        near("red and blue", Color.rgb(0x30, 0x40, 0xC0), swapped)
        val row = Cube.read(sequenceOf("LUT_1D_SIZE 3", "1 0 0", "0.5 0.5 0.5", "0 1 1"))
        val (red, green, blue) = List(3) { floatArrayOf(0.25f) }
        row.on(red, green, blue, 1)
        assertEquals(0.75f, red[0], 0.01f)
        assertEquals(0.25f, green[0], 0.01f)
        listOf(sequenceOf("LUT_3D_SIZE 2", "0 0 0"), sequenceOf("LUT_3D_SIZE 9999"), sequenceOf("hello"), sequenceOf(), sequenceOf("LUT_3D_SIZE 2", "a b c")).forEach { lines ->
            assertThrows(IOException::class.java) { Cube.read(lines) }
        }
    }

    @Test
    fun `everything is kept`() {
        val shot = Shot(
            "a", "base.jpg", 4000, 3000, "Sea", listOf(Patch("p.png", 0.1f, 0.2f, 0.3f, 0.4f)), Beauty("skin.png", smooth = 0.5f), Backdrop(Area(Area.Kind.FOUND, file = "m.png"), Backdrop.Kind.GRADIENT, 5, 6),
            Pose(1, true, 3f, 0.1f, 0.2f, Crop(0.1f, 0.2f, 0.7f, 0.9f)),
            Adjust(Dial.EXPOSURE to 0.25f).with(Hue.RED, Band(0.5f, 0.25f, -0.5f)).with(Channel.BLUE, listOf(Bend(0f, 0.25f), Bend(1f, 0.5f))).copy(leak = 2),
            listOf(Touch(Area(Area.Kind.BRUSH, strokes = listOf(Stroke(listOf(0.5f, 0.25f, 0.75f, 0.125f), 0.2f, erase = true)), inverted = true), Adjust(Dial.BLUR to 0.5f))),
            Worn(Filter.SEA, strength = 0.75f), app.videohook.edit.Frame.POLAROID, 7, Rim(0.05f, 9, 0.1f), changedAt = 12,
        )
        assertEquals(shot, Shot.fromJson(JSONObject(shot.toJson().toString())))
        assertFalse(shot.isPlain)
        assertTrue(Shot("a", "base.jpg", 40, 30).isPlain)
        val recipe = Recipe("r", "Mine", shot.adjust, Worn(table = "t"))
        assertEquals(recipe, Recipe.fromJson(JSONObject(recipe.toJson().toString())))
    }

    @Test
    fun `filters all look different and leave skin alone`() {
        assertTrue(Filter.entries.size > 80)
        assertTrue(Filter.Group.entries.all { it.filters.size >= 9 })
        val pictures = Filter.entries.associateWith { filter -> Darkroom.develop(photo, Bath(look = filter.adjust, steps = 17)) }
        val points = listOf(20 to 20, 90 to 20, 160 to 20, 30 to 90, 90 to 90, 150 to 90)
        val colors = pictures.mapValues { (_, picture) -> points.map { (x, y) -> picture.getPixel(x, y) } }
        for (one in Filter.entries) for (other in Filter.entries) if (one < other) assertNotEquals("$one and $other", colors[one], colors[other])
        // Skin may become warmer or paler, but not green or blue.
        Filter.entries.filter { it.group != Filter.Group.MONO && it.group != Filter.Group.NIGHT }.forEach { filter ->
            val skin = floatArrayOf(0.82f, 0.62f, 0.5f).also(Tones(filter.adjust)::on)
            assertTrue("$filter ${skin.toList()}", skin[0] >= skin[2] - 0.02f && skin[0] >= skin[1] - 0.02f)
        }
    }
}
