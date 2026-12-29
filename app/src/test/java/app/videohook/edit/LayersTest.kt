package app.videohook.edit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LayersTest {
    private val photo = Clip.photo("content://b", 2_000)
    private val video = Clip.video("content://a", 10_000).copy(takeMs = 4_000)
    private val project = Project("p", clips = listOf(photo, video, photo))
    private val sticker = Layer("⭐", Layer.Kind.STICKER, atMs = 2_500, takeMs = 1_000)
    private val sound = Sound("file:///pop", "Pop", Sound.Kind.EFFECT, 300, atMs = 6_500)

    /** 40 x 20: red on the left, blue on the right, with a green corner at the top left. */
    private val picture = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).also {
        Canvas(it).run {
            drawColor(Color.RED)
            drawRect(20f, 0f, 40f, 20f, Paint().apply { color = Color.BLUE })
            drawRect(0f, 0f, 10f, 10f, Paint().apply { color = Color.GREEN })
        }
    }

    @Test
    fun `what is behind people has none of their colors`() {
        val person = Bitmap.createBitmap(270, 480, Bitmap.Config.ARGB_8888).also { Canvas(it).drawRect(100f, 200f, 170f, 480f, Paint().apply { color = Color.WHITE }) }
        val photo = Bitmap.createBitmap(270, 480, Bitmap.Config.ARGB_8888).also {
            Canvas(it).run {
                drawColor(Color.BLUE)
                drawRect(100f, 200f, 170f, 480f, Paint().apply { color = Color.RED })
            }
        }
        // Without the model the colors around them flow into their place.
        val soft = Depth.behind(photo, person)
        for (x in 0 until 270 step 9) for (y in 0 until 480 step 9) assertTrue("$x $y ${Integer.toHexString(soft.getPixel(x, y))}", Color.red(soft.getPixel(x, y)) < 30 && Color.blue(soft.getPixel(x, y)) > 225)
        val hole = Depth.hole(person, 270, 480)
        assertTrue("their edges are gone too", Color.alpha(hole.getPixel(95, 300)) > 200)
        assertEquals(0, Color.alpha(hole.getPixel(80, 300)))
        // What the model made only covers the place that it was made for.
        val made = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.GREEN) }
        val filled = Depth.behind(photo, listOf(app.videohook.photo.Fill(made, 0.3f, 0.4f, 0.7f, 1f)))
        assertEquals(Color.GREEN, filled.getPixel(135, 400))
        assertEquals(Color.BLUE, filled.getPixel(20, 20))
        assertEquals("the photo itself stays", Color.RED, photo.getPixel(135, 400))
        // The people are all that is left of the other one.
        val people = Depth.people(photo, person)
        assertEquals(Color.RED, people.getPixel(135, 400))
        assertEquals(0, Color.alpha(people.getPixel(20, 20)))
    }

    @Test
    fun `a picture is turned, mirrored and cropped`() {
        val turned = Dress().turned().on(picture)
        assertEquals(20 to 40, turned.width to turned.height)
        assertEquals("the top left goes to the top right", Color.GREEN, turned.getPixel(17, 3))
        assertEquals(Color.BLUE, turned.getPixel(10, 35))
        assertEquals(Color.GREEN, Dress().flipped().on(picture).getPixel(37, 3))
        val part = Dress(crop = Crop(0f, 0f, 0.25f, 0.5f)).on(picture)
        assertEquals(10 to 10, part.width to part.height)
        assertEquals(Color.GREEN, part.getPixel(5, 5))
        // The same corner stays chosen, whatever is done to the picture afterwards.
        var dress = Dress(crop = Crop(0f, 0f, 0.25f, 0.5f))
        repeat(2) {
            repeat(4) {
                dress = dress.turned()
                val shown = dress.on(picture)
                assertEquals("$dress", Color.GREEN, shown.getPixel(shown.width / 2, shown.height / 2))
                assertEquals(1f, dress.ratio(2f), 0.01f)
            }
            dress = dress.flipped()
        }
        assertEquals(Dress(crop = Crop(0f, 0f, 0.25f, 0.5f)), dress)
    }

    @Test
    fun `the graphics chip takes the same part of a picture as the preview`() {
        val dresses = listOf(Dress(), Dress(1), Dress(2), Dress(3, true), Dress(0, true, Crop(0.1f, 0.2f, 0.6f, 0.9f)), Dress(1, true, Crop(0.5f, 0f, 1f, 0.4f)), Dress(3, false, Crop(0f, 0.3f, 0.7f, 0.8f)))
        for (dress in dresses) {
            val shown = dress.on(picture)
            val source = dress.source()
            for (across in listOf(0.2f, 0.8f)) for (up in listOf(0.2f, 0.8f)) {
                val x = source[0] + source[2] * across + source[4] * up
                val y = source[1] + source[3] * across + source[5] * up
                val expected = picture.getPixel((x * 40).toInt().coerceIn(0, 39), ((1 - y) * 20).toInt().coerceIn(0, 19))
                assertEquals("$dress at $across $up", expected, shown.getPixel((across * shown.width).toInt(), ((1 - up) * shown.height).toInt()))
            }
        }
    }

    @Test
    fun `a part gets the shape that was asked for`() {
        val square = Crop.WHOLE.shaped(1f, 16 / 9f)
        assertEquals(1f, square.height, 0.001f)
        assertEquals(9 / 16f, square.width, 0.001f)
        val edge = Crop(0.8f, 0f, 1f, 1f).shaped(1f, 2f)
        assertEquals("it stays inside of the picture", 1f, edge.right, 0.001f)
    }

    @Test
    fun `colors are changed only when they should be`() {
        assertEquals(Color.RED, Dress(tune = Tune(0f, 0f, 0f, 0f)).on(picture).getPixel(15, 15))
        val gray = Dress(tune = Tune(color = -1f)).on(picture).getPixel(15, 15)
        assertEquals(Color.red(gray), Color.blue(gray))
        val lighter = Dress(tune = Tune(light = 1f)).on(Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }).getPixel(0, 0)
        assertTrue(Color.red(lighter) > Color.red(Color.GRAY) + 40)
    }

    @Test
    fun `something moves from one point to the next`() {
        val moving = sticker.put(2_500, Spot(0.2f, 0.5f)).copy(keys = listOf(Key(0, Spot(0.2f, 0.5f, 0.4f)))).put(3_300, Spot(0.8f, 0.5f, 0.2f))
        assertEquals(listOf(0L, 800L), moving.keys.map { it.ms })
        assertEquals(0.2f, moving.spotAt(2_500).x, 0.001f)
        assertEquals(0.5f, moving.spotAt(2_900).x, 0.01f)
        assertEquals("it stays at the last one", 0.8f, moving.spotAt(3_450).x, 0.001f)
        val changed = moving.put(3_320, Spot(0.7f, 0.5f))
        assertEquals("a point close by is the same one", 2, changed.keys.size)
        val words = Words("a", size = 0.1f).put(0, Spot(0.3f, 0.3f, 1.5f, 10f))
        assertEquals(listOf(0.3f, 0.3f, 0.15f, 10f), listOf(words.x, words.y, words.size, words.turn))
    }

    @Test
    fun `what lies over a clip goes where it goes`() {
        val all = project.copy(layers = listOf(sticker), sounds = listOf(sound), words = listOf(Words("a", fromMs = 2_200, toMs = 3_200)))
        val moved = all.move(1, 0)
        assertEquals(500L, moved.layers.single().atMs)
        assertEquals("the last clip stays where it is", 6_500L, moved.sounds.single().atMs)
        assertEquals(200L to 1_200L, moved.words.single().let { it.fromMs to it.toMs })
        val shorter = all.change(0) { it.lasting(1_000) }
        assertEquals(listOf(1_500L, 5_500L), listOf(shorter.layers.single().atMs, shorter.sounds.single().atMs))
        assertEquals("without its clip it goes to the next one", 2_000L, all.remove(1).layers.single().atMs)
        assertEquals(all.layers, all.split(4_000).layers)
        val longer = all.insert(0, listOf(photo))
        assertEquals(4_500L, longer.layers.single().atMs)
    }

    @Test
    fun `a clip is laid over the others, and another one is put behind it`() {
        val lifted = project.lifted(1, 16 / 9f)
        assertEquals(2, lifted.clips.size)
        val layer = lifted.layers.single()
        assertEquals(Layer.Kind.VIDEO to 2_000L, layer.kind to layer.atMs)
        assertEquals(4_000L, layer.takeMs)
        assertEquals("the only clip has to stay", 1, Project("p", clips = listOf(video)).lifted(0, 1f).clips.size)

        val backed = project.backed(1, Clip.photo("content://sea"), 16 / 9f, Screen())
        assertEquals("content://sea" to 4_000L, backed.clips[1].run { address to shownMs })
        assertEquals(project.lengthMs, backed.lengthMs)
        val (width, height) = backed.layers.single().run { size(spotAt(2_100), project.shape.ratio) }
        assertTrue("it still fills the video: $width x $height", width >= 0.999f && height >= 0.999f)
        val tall = project.backed(1, Clip.photo("content://sea"), 0.4f, Screen()).layers.single().run { size(spotAt(2_100), project.shape.ratio) }
        assertTrue("$tall", tall.first >= 0.999f && tall.second >= 0.999f)
    }

    @Test
    fun `the color behind someone is found`() {
        val scene = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888).also {
            Canvas(it).run {
                drawColor(Color.rgb(20, 180, 70))
                drawRect(50f, 20f, 110f, 90f, Paint().apply { color = Color.rgb(200, 60, 50) })
            }
        }
        assertEquals(Color.rgb(20, 180, 70), Screen.of(scene).color)
        assertEquals("gray is no color to hide", Screen.GREEN, Screen.of(Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.LTGRAY) }).color)
    }

    @Test
    fun `sounds are heard up to the end of the video`() {
        val music = Sound("file:///m", "m", Sound.Kind.MUSIC, 60_000, atMs = 7_000)
        val over = Layer("content://c", Layer.Kind.VIDEO, 1f, 9_000, 1_000, atMs = 1_000, takeMs = 2_000, speed = 2f)
        val all = project.copy(sounds = listOf(music, sound, sound.copy(atMs = 7_990)), layers = listOf(sticker, over, over.copy(volume = 0f)))
        assertEquals(listOf(1_000L, 300L, 4_000L), all.heard.map { it.takeMs })
        assertEquals("the sound of what is laid over runs as fast as its picture", 3_000L, all.heard.last().endMs)
        assertNull(sound.until(6_540))
    }

    @Test
    fun `sounds that are heard at once are in different rows`() {
        val sounds = listOf(sound.copy(atMs = 100), sound.copy(atMs = 200), sound.copy(atMs = 450), sound.copy(atMs = 0, takeMs = 90))
        assertEquals(listOf(0, 1, 0, 0), sounds.lanes())
        assertEquals(listOf(listOf(0L, 100L, 450L), listOf(200L)), sounds.rows().map { row -> row.map(Sound::atMs) })
    }

    @Test
    fun `the sound of a clip becomes one of its own`() {
        val apart = project.unmixed(1, "Clip 2")
        assertEquals(0f, apart.clips[1].volume, 0f)
        assertEquals(Triple(2_000L, 4_000L, "Clip 2"), apart.sounds.single().run { Triple(atMs, heardMs, title) })
        assertEquals("a photo has none", project, project.unmixed(0, ""))
    }

    @Test
    fun `speeds that were drawn change how long a clip is`() {
        val drawn = video.copy(drawn = listOf(2f, 2f, 1f, 1f))
        assertEquals(3_000L, drawn.shownMs)
        assertEquals(1_500L, drawn.lasting(1_500).shownMs)
        val split = Project("p", clips = listOf(drawn)).split(1_000)
        assertEquals(3_000.0, split.lengthMs.toDouble(), 2.0)
        assertTrue(split.clips.all(Clip::isEven))
    }

    @Test
    fun `everything is written and read again`() {
        val all = project.copy(
            clips = project.clips.map { it.copy(dress = Dress(1, true, Crop(0.1f, 0.2f, 0.9f, 0.8f), Tune(0.5f, -0.25f, 0.125f, 1f)), drawn = listOf(0.5f, 2f)) },
            layers = listOf(sticker.copy(keys = listOf(Key(0, Spot()), Key(500, Spot(0.25f, 0.75f, 0.5f, 45f, 0.5f))), cutout = Cutout.CIRCLE, screen = Screen(Color.BLUE, 0.5f, 0.125f), volume = 0.5f)),
            sounds = listOf(sound.copy(fadeInMs = 100, fadeOutMs = 200, volume = 0.5f, speed = 2f, fromMs = 20)), song = Song("content://s", "s", 9_000, fadeInMs = 700, fadeOutMs = 0),
            words = listOf(Words("a", turn = 12f, keys = listOf(Key(100, Spot(size = 1f))))), coverMs = 1_234,
        )
        assertEquals(all, Project.fromJson(JSONObject(all.toJson().toString())))
        assertEquals("what is over the video stays when the look is taken off", all.layers to all.sounds, all.plain().run { layers to sounds })
    }

    @Test
    fun `only what is heard or cut differently has to be prepared again`() {
        val reel = Reel.of(project)
        assertEquals(reel, Reel.of(project.copy(layers = listOf(sticker), clips = project.clips.map { it.copy(dress = Dress(1)) })))
        assertTrue(reel != Reel.of(project.copy(sounds = listOf(sound))))
        assertTrue(reel != Reel.of(project.change(1) { it.copy(drawn = listOf(2f, 1f)) }))
    }
}
