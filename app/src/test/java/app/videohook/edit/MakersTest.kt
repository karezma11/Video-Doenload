package app.videohook.edit

import app.videohook.ui.DRAWN_PARTS
import app.videohook.ui.Sides
import app.videohook.ui.parts
import app.videohook.ui.pulled
import app.videohook.ui.smooth
import app.videohook.ui.straight
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** What the editor makes by itself: moving pictures, sounds, and curves. Java's own readers say whether they are right. */
class MakersTest {
    @get:Rule
    val folder = TemporaryFolder()

    private class Shown(val width: Int, val height: Int, val pixels: IntArray)

    /** Every picture of a GIF, only with what is new in it. Android's own classes stand in for Java's when this is built, so they are asked by name. */
    private fun open(gif: ByteArray): List<Shown> {
        val io = Class.forName("javax.imageio.ImageIO")
        val reader = (io.getMethod("getImageReadersByFormatName", String::class.java).invoke(null, "gif") as Iterator<*>).next()
        val kind = Class.forName("javax.imageio.ImageReader")
        kind.getMethod("setInput", Any::class.java).invoke(reader, io.getMethod("createImageInputStream", Any::class.java).invoke(null, ByteArrayInputStream(gif)))
        val count = kind.getMethod("getNumImages", Boolean::class.java).invoke(reader, true) as Int
        val picture = Class.forName("java.awt.image.BufferedImage")
        return List(count) { index ->
            val image = kind.getMethod("read", Int::class.java).invoke(reader, index)
            val (width, height) = listOf("getWidth", "getHeight").map { picture.getMethod(it).invoke(image) as Int }
            val pixels = picture.getMethod("getRGB", Int::class.java, Int::class.java, Int::class.java, Int::class.java, IntArray::class.java, Int::class.java, Int::class.java)
                .invoke(image, 0, 0, width, height, null, 0, width) as IntArray
            Shown(width, height, pixels)
        }
    }

    @Test
    fun `moving pictures can be opened, and look like the video`() {
        val (width, height) = 90 to 60
        // A background that changes from side to side, and a square that moves over it.
        fun picture(frame: Int) = IntArray(width * height) { at ->
            val (x, y) = at % width to at / width
            if (x in frame * 8 until frame * 8 + 16 && y in 20 until 36) 0xFFE03030.toInt() else 0xFF000000.toInt() or (x * 255 / width shl 16) or (y * 255 / height shl 8) or 120
        }
        val bytes = ByteArrayOutputStream()
        Gif(bytes, width, height).run {
            repeat(6) { add(picture(it), 100) }
            end()
        }
        val pictures = open(bytes.toByteArray())
        assertEquals(6, pictures.size)
        // Each one only holds what is new, so they are laid over each other.
        val shown = IntArray(width * height)
        pictures.forEachIndexed { frame, image ->
            assertEquals(width to height, image.width to image.height)
            for (at in shown.indices) image.pixels[at].let { if (it ushr 24 != 0) shown[at] = it }
            val wanted = picture(frame)
            val off = shown.indices.sumOf { at -> listOf(16, 8, 0).sumOf { abs((shown[at] shr it and 255) - (wanted[at] shr it and 255)) } } / (shown.size * 3f)
            assertTrue("picture $frame is $off off", off < 12)
            val red = shown[28 * width + frame * 8 + 8]
            assertTrue("the square is where it should be in $frame: ${Integer.toHexString(red)}", (red shr 16 and 255) > 190 && (red shr 8 and 255) < 90)
        }
        assertTrue("what stays the same takes no room: ${bytes.size()}", bytes.size() < 45_000)
    }

    @Test
    fun `pictures with many colors and of one color work too`() {
        val random = kotlin.random.Random(5)
        for (pixels in listOf(IntArray(300 * 200) { 0xFF000000.toInt() or random.nextInt(0xFFFFFF) }, IntArray(300 * 200) { 0xFF112233.toInt() })) {
            val bytes = ByteArrayOutputStream()
            Gif(bytes, 300, 200).run {
                add(pixels, 70)
                end()
            }
            val image = open(bytes.toByteArray()).single()
            assertEquals(300 to 200, image.width to image.height)
            if (pixels[0] == pixels[1]) assertTrue(Integer.toHexString(image.pixels[30_150]), listOf(16, 8, 0).all { abs((image.pixels[30_150] shr it and 255) - (0x112233 shr it and 255)) < 5 })
        }
    }

    @Test
    fun `every effect is a sound that can be played`() {
        for (noise in Noise.entries) {
            val samples = noise.samples()
            val loudest = samples.maxOf { abs(it) }
            assertTrue("$noise: $loudest", loudest in 0.5f..0.95f)
            assertTrue("$noise has no broken numbers", samples.all(Float::isFinite))
            assertTrue("$noise ends in silence", abs(samples.last()) < 0.02f)
            val file = noise.file(folder.root)
            val sound = Class.forName("javax.sound.sampled.AudioSystem").getMethod("getAudioInputStream", java.io.File::class.java).invoke(null, file)
            assertEquals(samples.size.toLong(), sound.javaClass.getMethod("getFrameLength").invoke(sound))
            val format = sound.javaClass.getMethod("getFormat").invoke(sound)
            assertEquals(noise.lengthMs / 1000f, samples.size / (format.javaClass.getMethod("getFrameRate").invoke(format) as Float), 0.01f)
        }
        assertEquals("nothing half written is left", Noise.entries.size, folder.root.list()!!.size)
    }

    @Test
    fun `a wave is high where the sound is loud`() {
        val wave = Wave.of(FloatArray(400) { if (it in 100 until 200) 0.8f else 0.02f }, 10)
        assertTrue(wave.between(1_100f, 1_200f) > 0.95f)
        assertTrue(wave.between(100f, 200f) < 0.2f)
        assertEquals("after its end there is nothing", 0f, wave.between(9_000f, 9_100f), 0f)
        assertEquals(0f, Wave.of(FloatArray(0), 10).between(0f, 100f), 0f)
    }

    @Test
    fun `a speed that was drawn has no corners`() {
        assertEquals(DRAWN_PARTS, parts(Pace.WAVE.speeds.asList()).size)
        assertEquals(List(DRAWN_PARTS) { 1f }, parts(listOf(1f)))
        val drawn = List(DRAWN_PARTS) { if (it < 12) 0.5f else 3f }
        val even = smooth(drawn)
        assertEquals(0.5f to 3f, even.first() to even.last())
        assertTrue("$even", even.zipWithNext().all { (before, after) -> after - before in -0.001f..1.1f })
    }

    @Test
    fun `a frame is pulled at its corners and moved as a whole`() {
        val low = Sides(left = false, top = false, right = true, bottom = true)
        assertEquals(Crop(0f, 0f, 0.5f, 0.75f), pulled(Crop.WHOLE, low, -0.5f, -0.25f, null))
        assertEquals("it never disappears", Crop(0f, 0f, Crop.LEAST, Crop.LEAST), pulled(Crop.WHOLE, low, -3f, -3f, null))
        val moved = pulled(Crop(0f, 0f, 0.5f, 0.5f), Sides(true, true, true, true), 0.9f, 0.25f, null)
        assertEquals(Crop(0.5f, 0.25f, 1f, 0.75f), moved)
        // Keeps its shape, whatever is pulled and however far.
        for (sides in listOf(low, Sides(true, true, false, false), Sides(true, false, false, false), Sides(false, false, false, true), Sides(false, true, true, false))) {
            for (by in listOf(-2f, -0.3f, -0.01f, 0.2f, 2f)) {
                val part = pulled(Crop(0.25f, 0.25f, 0.55f, 0.85f), sides, by, by / 2, 0.5f)
                assertEquals("$sides $by", 0.5f, part.width / part.height, 0.001f)
                assertTrue("$part", part.left >= -0.001f && part.top >= -0.001f && part.right <= 1.001f && part.bottom <= 1.001f && part.width >= Crop.LEAST * 0.49f)
            }
        }
    }

    @Test
    fun `the smallest frame at an edge can be pulled in every direction`() {
        // These numbers are not exact, so that such a frame is a little larger than the room that is left.
        for (turned in listOf(Crop(0f, 1 - Crop.LEAST, 1f, 1f), Crop(0f, 0f, 1f, 0.92f), Crop(1 - 0.92f - Crop.LEAST, 0f, 1 - 0.92f, 1f), Crop(0.92f, 0.92f, 1f, 1f))) {
            for (sides in listOf(Sides(true, false, false, false), Sides(false, true, false, false), Sides(false, false, true, false), Sides(false, false, false, true), Sides(true, true, true, true))) {
                for (shape in listOf(null, 1f, 0.5f)) for (by in listOf(-1f, 0f, 1f)) {
                    val part = pulled(turned, sides, by, by, shape)
                    assertTrue("$part", part.left >= -0.01f && part.top >= -0.01f && part.width > 0 && part.height > 0)
                }
            }
        }
    }

    @Test
    fun `angles near to a quarter turn go there`() {
        assertEquals(listOf(0f, 90f, 45f, -90f, 0f, -170f), listOf(2f, 91.5f, 45f, 272f, 361f, 190f).map(::straight))
    }
}
