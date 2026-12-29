package app.videohook.edit

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import java.nio.ByteBuffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PersonTest {
    private val layer = Layer("content://a", Layer.Kind.VIDEO, 16 / 9f, 9_000)

    /** Someone in red in front of [behind]. */
    private fun someone(behind: Int): Bitmap = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888).also {
        Canvas(it).run {
            drawColor(behind)
            drawRect(50f, 20f, 110f, 90f, Paint().apply { color = Color.rgb(200, 60, 50) })
        }
    }

    @Test
    fun `it is written and read again, and off in older projects`() {
        val json = layer.only(true).toJson()
        assertTrue(Layer.fromJson(JSONObject(json.toString()))!!.person)
        json.remove("person")
        assertEquals(layer, Layer.fromJson(JSONObject(json.toString())))
    }

    @Test
    fun `either a color is hidden or everything behind people`() {
        val green = layer.without(Screen())
        assertEquals(Screen() to false, green.run { screen to person })
        val alone = green.only(true)
        assertEquals(null to true, alone.run { screen to person })
        assertEquals(green, alone.without(Screen()))
        assertEquals("taking off a color that isn't there changes nothing", alone, alone.without(null))
        assertEquals(green, green.only(false))
    }

    @Test
    fun `a screen in the background is hidden by its color, and any other place by the model`() {
        assertEquals(Color.rgb(20, 180, 70), Screen.behind(someone(Color.rgb(20, 180, 70)))?.color)
        assertEquals(Color.rgb(20, 60, 190), Screen.behind(someone(Color.rgb(20, 60, 190)))?.color)
        for (place in listOf(Color.LTGRAY, Color.rgb(120, 165, 215), Color.rgb(86, 125, 70), Color.rgb(150, 100, 60))) assertNull(Screen.behind(someone(place)))
        val project = Project("p", clips = listOf(Clip.photo("content://b", 2_000), Clip.video("content://a", 10_000)))
        assertEquals(null to true, project.backed(1, Clip.photo("content://sea"), 16 / 9f, null).layers.single().run { screen to person })
        assertEquals(Screen() to false, project.backed(1, Clip.photo("content://sea"), 16 / 9f, Screen()).layers.single().run { screen to person })
    }

    @Test
    fun `a mask changes slowly only where the model is not sure`() {
        val now = floatArrayOf(0f, 1f, 0.5f, 0.5f, 0.9f)
        PersonFinder.steady(now, floatArrayOf(1f, 0f, 1f, 0f, 0.1f))
        assertEquals("nothing drags behind someone who moves", listOf(0f, 1f), now.take(2))
        assertEquals(0.85f, now[2], 0.001f)
        assertEquals(0.15f, now[3], 0.001f)
        assertTrue("${now[4]}", now[4] in 0.75f..0.9f)
        var last = floatArrayOf(0.4f, 0.6f)
        repeat(30) { round -> last = (if (round % 2 == 0) floatArrayOf(0.6f, 0.4f) else floatArrayOf(0.4f, 0.6f)).also { PersonFinder.steady(it, last) } }
        assertEquals("what flickers comes to rest", last[0], last[1], 0.06f)
    }

    @Test
    fun `without the model the picture stays as it is`() {
        // The library is made for phones, so it can't be loaded here.
        val finder = PersonFinder(ApplicationProvider.getApplicationContext())
        val picture = ByteBuffer.allocateDirect(PersonFinder.SIDE * PersonFinder.SIDE * 4)
        assertFalse(finder.find(picture, FloatArray(PersonFinder.SIDE * PersonFinder.SIDE), follows = false).get())
        assertTrue(finder.isBroken)
        assertEquals(0, picture.get(3).toInt())
        finder.release()
    }
}
