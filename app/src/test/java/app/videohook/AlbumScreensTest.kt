package app.videohook

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.material3.Surface
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import app.videohook.album.Album
import app.videohook.album.AlbumKind
import app.videohook.album.AlbumPainter
import app.videohook.album.AlbumState
import app.videohook.album.Page
import app.videohook.album.Paper
import app.videohook.album.Pattern
import app.videohook.album.Print
import app.videohook.album.Way
import app.videohook.photo.Undo
import app.videohook.ui.AlbumActions
import app.videohook.ui.AlbumSaved
import app.videohook.ui.AlbumScreen
import app.videohook.ui.AlbumWays
import app.videohook.ui.AlbumsActions
import app.videohook.ui.AlbumsPage
import app.videohook.ui.HookTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

class AlbumScreensTest : ScreenTest() {
    private val done = mutableListOf<Any?>()
    private val painter by lazy { AlbumPainter(ApplicationProvider.getApplicationContext<Context>(), showsEmpty = true) }
    private lateinit var undo: Undo<Album>
    private var state by mutableStateOf(AlbumState())

    private val prints = List(9) { Print("photo$it", if (it % 3 == 0) 3_000 else 2_000, if (it % 3 == 0) 2_000 else 3_000, takenAt = 1_740_000_000_000 + it * 3_600_000L) }
    private val made = Album.made("a", AlbumKind.TRAVEL, Paper.A4, "رحلتنا", "مارس 2025", prints)

    /** Skies of many colors, so that each photo can be told from the others. */
    private val opener = AlbumPainter.Prints { print, longest ->
        val by = longest.toFloat() / maxOf(print.width, print.height)
        val number = print.file.removePrefix("photo").toInt()
        val (wide, high) = (print.width * by).toInt().coerceAtLeast(1) to (print.height * by).toInt().coerceAtLeast(1)
        createBitmap(wide, high).also { picture ->
            Canvas(picture).run {
                val sky = android.graphics.Color.HSVToColor(floatArrayOf(number * 40f, 0.45f, 0.75f))
                drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, high * 0.7f, sky, 0xFFF6DDB8.toInt(), Shader.TileMode.CLAMP) })
                drawRect(0f, high * 0.7f, wide.toFloat(), high.toFloat(), Paint().apply { color = 0xFF35566B.toInt() })
                drawCircle(wide * 0.5f, high * 0.6f, minOf(wide, high) * 0.12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFF3D2.toInt() })
            }
        }
    }

    /** Works like the real one, only that nothing is copied or saved. */
    private fun show(first: AlbumState, dark: Boolean = false, blurred: Map<Int, List<Int>> = emptyMap()) {
        state = first
        undo = Undo(first.album ?: made)
        fun publish() {
            val album = undo.now
            state = state.copy(album = album, page = state.page.coerceIn(0, album.pages.lastIndex), canUndo = undo.canUndo, canRedo = undo.canRedo)
        }
        val actions = AlbumActions(
            onMake = { kind, paper, title, subtitle -> done.add(listOf(kind, paper, title, subtitle)) },
            onUndo = { undo.undo(); publish() }, onRedo = { undo.redo(); publish() }, onRead = { state = state.copy(reading = it, photo = null, sticker = null) },
            onTurn = { state = state.copy(page = it, photo = if (it == state.page) state.photo else null) }, onChoose = { photo, sticker -> state = state.copy(photo = photo, sticker = sticker) },
            onMove = { x, y, closer, turned, ratio -> done.add(listOf(x, y, closer, turned, ratio)) }, onSettle = { undo.settle() },
            onChange = { topic, change -> undo.change(topic, change); publish() }, onAdd = { done += "add $it" }, onReplace = { done += "replace" }, onSwap = { done += "swap" }, onRemove = { done += "remove" },
            onSticker = { done += "sticker" }, onSave = { done += it }, onStop = { done += "stop" }, onShare = { done += "share" }, onDone = { done += "done" },
            draw = { album, index, width -> painter.page(album, index, width, opener) },
            cover = { kind, paper, title, subtitle -> painter.page(Album("c", kind, paper, title, subtitle, listOf(Page("*", listOf(prints.first())))), 0, 220, opener) },
            slots = { album, index, w, h -> painter.slots(album, index, w, h) }, blurred = { blurred },
        )
        compose.setContent { HookTheme(dark) { AlbumScreen(state, actions) } }
        settle()
    }

    private fun settle() {
        repeat(3) {
            compose.waitForIdle()
            // Pages are drawn one after the other.
            Thread.sleep(150)
        }
        compose.waitForIdle()
    }

    private fun tap(text: String, described: Boolean = false) {
        (if (described) compose.onAllNodesWithContentDescription(text) else compose.onAllNodesWithText(text)).onLast().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    @Test
    fun `a new album asks what it is about`() {
        show(AlbumState(prints = prints.take(4), expected = 9, bringing = true))
        compose.onNodeWithText("إنشاء الألبوم").assertIsNotEnabled()
        capture("120 album setup copying")
        state = AlbumState(prints = prints, expected = 9)
        settle()
        capture("121 album setup")
        tap("سفر")
        tap("إنشاء الألبوم")
        val (kind, paper, title, subtitle) = done.last() as List<*>
        assertEquals(listOf(AlbumKind.TRAVEL, Paper.A4, "رحلتنا"), listOf(kind, paper, title))
        assertTrue("$subtitle", (subtitle as String).contains("2025"))
    }

    @Test
    fun `pages get other layouts`() {
        show(AlbumState(made, page = 1))
        capture("122 album page")
        val before = undo.now.pages[1]
        tap("التخطيط 1", described = true)
        assertTrue(undo.now.pages[1] != before)
        assertEquals("no photo is lost", made.prints.map(Print::file).toSet(), undo.now.prints.map(Print::file).toSet())
        tap("تراجع", described = true)
        assertEquals(before, undo.now.pages[1])
        tap("إضافة صور")
        assertEquals("add false", done.last())
    }

    @Test
    fun `the cover has its own layout and words`() {
        show(AlbumState(made), dark = true)
        capture("123 album cover")
        tap("الكتابة")
        compose.onNodeWithText("رحلتنا").performTextReplacement("صيفنا")
        assertEquals("صيفنا", undo.now.title)
        settle()
        capture("124 album cover words")
    }

    @Test
    fun `photos are touched and moved`() {
        show(AlbumState(made, page = 1))
        val place = compose.onAllNodesWithContentDescription("الصورة ", substring = true)
        place.onLast().performTouchInput { click(center) }
        compose.waitForIdle()
        assertNotNull(state.photo)
        settle()
        capture("125 album photo chosen")
        tap("تبديل")
        assertEquals("swap", done.last())
        tap("استبدال")
        assertEquals("replace", done.last())
        compose.onNodeWithTag("pages").performTouchInput { swipe(center, center + Offset(60f, 0f), 200) }
        assertTrue("$done", done.any { it is List<*> })
        assertEquals("the page stays", 1, state.page)
    }

    @Test
    fun `pages are added, moved and taken away`() {
        show(AlbumState(made, page = 1))
        tap("الصفحات")
        settle()
        capture("126 album pages")
        val first = undo.now.pages[1]
        tap("تأخير", described = true)
        settle()
        assertEquals(first, undo.now.pages[2])
        assertEquals(2, state.page)
        tap("حذف الصفحة", described = true)
        assertEquals(made.pages.size - 1, undo.now.pages.size)
        tap("صفحة جديدة")
        assertEquals("add true", done.last())
        tap("إعادة الترتيب")
        capture("127 album arrange")
    }

    @Test
    fun `the look and the paper change`() {
        show(AlbumState(made, page = 2))
        tap("التصميم")
        settle()
        capture("128 album look")
        tap("رمضان والعيد")
        assertEquals(AlbumKind.RAMADAN, undo.now.kind)
        tap("نقاط")
        assertEquals(Pattern.DOTS, undo.now.pattern)
        tap("المقاس")
        tap("ستوري")
        assertEquals(Paper.STORY, undo.now.paper)
        settle()
        capture("129 album paper")
    }

    @Test
    fun `pages turn like those of a book`() {
        show(AlbumState(made, page = 1, reading = true))
        capture("130 album read")
        compose.mainClock.autoAdvance = false
        // Arabic books are turned from the left to the right.
        compose.onNodeWithTag("pages").performTouchInput { down(center - Offset(width * 0.3f, 0f)); repeat(12) { moveBy(Offset(width * 0.045f, 0f)) } }
        compose.mainClock.advanceTimeBy(32)
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/screens/131 album turning.png")
        compose.onNodeWithTag("pages").performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        settle()
        assertEquals(2, state.page)
        tap("الصفحة التالية", described = true)
        settle()
        assertEquals(3, state.page)
        tap("تعديل")
        assertTrue(!state.reading)
    }

    @Test
    @Config(qualifiers = "en-w400dp-h860dp-xhdpi")
    fun `English books are bound on the other side`() {
        show(AlbumState(made.copy(title = "Our trip"), page = 1, reading = true), dark = true)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("pages").performTouchInput { down(center + Offset(width * 0.3f, 0f)); repeat(12) { moveBy(Offset(-width * 0.045f, 0f)) } }
        compose.mainClock.advanceTimeBy(32)
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/screens/132 album turning English.png")
        compose.onNodeWithTag("pages").performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        settle()
        assertEquals(2, state.page)
    }

    @Test
    fun `a collage has one page and no cover`() {
        show(AlbumState(Album.collage("c", prints.take(5))))
        capture("133 collage")
        compose.onAllNodesWithText("الصفحات").assertCountEquals(0)
        tap("التصميم")
        settle()
        capture("134 collage look")
        assertNull(state.photo)
    }

    @Test
    fun `an album becomes a file for paper, pictures or a video`() {
        val album = mutableStateOf(made)
        compose.setContent { HookTheme(false) { Surface { AlbumWays(AlbumState(made, page = 1), album.value, { done += it }, { done += it }) { mapOf(2 to listOf(0, 1)) } } } }
        settle()
        capture("135 album save")
        for ((text, way) in listOf("ملف PDF للطباعة" to Way.PDF, "طباعة الآن" to Way.PRINT, "فيديو مع أغنية" to Way.VIDEO, "الصفحات صورًا" to Way.PICTURES, "هذه الصفحة فقط" to Way.PAGE)) {
            compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
            assertEquals(way, done.last())
        }
        tap("عرضها")
        assertEquals(2, done.last())
        album.value = made.on(Paper.STORY)
        settle()
        compose.onAllNodesWithText("ملف PDF للطباعة").assertCountEquals(0)
    }

    @Test
    fun `one hears when the file is there`() {
        compose.setContent { HookTheme(true) { Surface { AlbumSaved(Way.PDF, { done += "share" }, { done += "done" }) } } }
        capture("136 album saved")
        tap("مشاركة")
        assertEquals("share", done.last())
    }

    @Test
    fun `albums can be opened again`() {
        val albums = listOf(made, Album.made("b", AlbumKind.WEDDING, Paper.SQUARE, "زفافنا", "", prints), Album.collage("c", prints.take(4)))
        val thumbs = albums.associate { album -> album.id to File(folder.root, "${album.id}.jpg").also { file -> file.outputStream().use { painter.page(album, 0, 320, opener).compress(Bitmap.CompressFormat.JPEG, 90, it) } }.path }
        show(app.videohook.ui.Page.EDITOR) { padding -> AlbumsPage(albums, { thumbs.getValue(it.id) }, padding, AlbumsActions({ done += "new" }, { done += "collage" }, { done += it }, { done += "remove $it" })) }
        settle()
        capture("137 albums")
        tap("ألبوم جديد")
        assertEquals("new", done.last())
        tap("رحلتنا")
        assertEquals("a", done.last())
    }

    @Test
    fun `without any albums one learns what will be here`() {
        show(app.videohook.ui.Page.EDITOR, dark = true) { padding -> AlbumsPage(emptyList(), { "" }, padding, AlbumsActions()) }
        compose.onNodeWithText("ستظهر هنا ألبوماتك وصورك المجمّعة.").assertIsDisplayed()
        capture("138 albums none")
    }
}
