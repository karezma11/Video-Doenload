package app.videohook

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.material3.Surface
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import app.videohook.data.PhonePhoto
import app.videohook.data.PhotoGallery
import app.videohook.data.SavedFile
import app.videohook.edit.Crop
import app.videohook.edit.Frame
import app.videohook.edit.Painter
import app.videohook.photo.Adjust
import app.videohook.photo.Aim
import app.videohook.photo.Area
import app.videohook.photo.Backdrop
import app.videohook.photo.BatchState
import app.videohook.photo.Bend
import app.videohook.photo.Busy
import app.videohook.photo.Channel
import app.videohook.photo.Dial
import app.videohook.photo.Erasing
import app.videohook.photo.Filter
import app.videohook.photo.Kit
import app.videohook.photo.Letters
import app.videohook.photo.PhotoFormat
import app.videohook.photo.PhotoOutput
import app.videohook.photo.PhotoState
import app.videohook.photo.PhotoTool
import app.videohook.photo.Piece
import app.videohook.photo.Recipe
import app.videohook.photo.Rim
import app.videohook.photo.Seen
import app.videohook.photo.Shot
import app.videohook.photo.Studio
import app.videohook.photo.Table
import app.videohook.photo.Touch
import app.videohook.photo.Undo
import app.videohook.photo.Worn
import app.videohook.ui.BatchActions
import app.videohook.ui.BatchSaveChoice
import app.videohook.ui.BatchScreen
import app.videohook.ui.EditTab
import app.videohook.ui.HookTheme
import app.videohook.ui.KitContent
import app.videohook.ui.Page
import app.videohook.ui.PhotoActions
import app.videohook.ui.PhotoSaveChoice
import app.videohook.ui.PhotoScreen
import app.videohook.ui.PhotosActions
import app.videohook.ui.PhotosPage
import app.videohook.ui.Tabs
import app.videohook.ui.pulled
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoScreensTest : ScreenTest() {
    private val done = mutableListOf<Any?>()
    private val scene by lazy { scene(900, 1_200) }
    private val plain = Shot("one", "photo", 900, 1_200)
    private lateinit var undo: Undo<Shot>
    private var state by mutableStateOf<PhotoState?>(null)

    /** The sea in the evening, and somebody who looks at it. */
    private fun scene(wide: Int, high: Int): Bitmap = createBitmap(wide, high).apply {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val at = high / 1_200f
        Canvas(this).run {
            drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, 700 * at, 0xFF5B7FA8.toInt(), 0xFFF4C58E.toInt(), Shader.TileMode.CLAMP) })
            drawCircle(wide * 0.7f, 520 * at, 70 * at, paint.apply { color = 0xFFFFF0C8.toInt() })
            drawRect(0f, 700 * at, wide.toFloat(), high.toFloat(), Paint().apply { shader = LinearGradient(0f, 700 * at, 0f, high.toFloat(), 0xFF3F6D86.toInt(), 0xFF1E3B4C.toInt(), Shader.TileMode.CLAMP) })
            drawRect(0f, 1_020 * at, wide.toFloat(), high.toFloat(), paint.apply { color = 0xFFC9A877.toInt() })
            drawCircle(wide * 0.32f, 640 * at, 62 * at, paint.apply { color = 0xFFC98F6B.toInt() })
            drawRoundRect(wide * 0.32f - 90 * at, 710 * at, wide * 0.32f + 90 * at, 1_080 * at, 60 * at, 60 * at, paint.apply { color = 0xFFB5433C.toInt() })
        }
    }

    private val studio by lazy { Studio(folder.root, Painter(ApplicationProvider.getApplicationContext())) { null } }

    private fun draw(state: PhotoState): PhotoState {
        val shot = if (state.tool == PhotoTool.CROP) state.shot.copy(pose = state.shot.pose.copy(crop = Crop.WHOLE)) else state.shot
        val picture = studio.show(shot, scene, dressed = state.dressed)
        return state.copy(seen = Seen(picture, shot, state.dressed, state.area?.let { studio.mask(shot, it, picture.width, picture.height) }))
    }

    /** Works like the real one, only without its models. */
    private fun edit(first: PhotoState, recipes: List<Recipe> = emptyList(), tables: List<Table> = emptyList(), dark: Boolean = false) {
        undo = Undo(first.shot)
        state = draw(first.copy(original = scene))
        fun publish(change: (PhotoState) -> PhotoState) {
            state = draw(change(state!!).copy(shot = undo.now, canUndo = undo.canUndo, canRedo = undo.canRedo))
        }
        val actions = PhotoActions(
            onChange = { topic, change -> undo.change(topic, change); publish { it } }, onSettle = { undo.settle() }, onUndo = { undo.undo(); publish { it } },
            onTool = { tool -> publish { it.copy(tool = tool) } }, onPart = { part -> publish { it.copy(part = part) } },
            onAddPart = { area ->
                undo.change(null) { it.copy(touches = it.touches + Touch(area, Adjust.PLAIN)) }
                publish { it.copy(part = undo.now.touches.lastIndex) }
            },
            onArea = { area ->
                undo.change("area") { shot -> shot.copy(touches = shot.touches.map { it.copy(area = area) }) }
                publish { it }
            },
            onAddWords = { words ->
                undo.change(null) { it.copy(words = it.words + words) }
                publish { it.copy(words = undo.now.words.lastIndex) }
            },
            onWords = { index -> publish { it.copy(words = index) } }, onErasing = { erasing -> publish { it.copy(erasing = erasing) } }, onAim = { aim -> publish { it.copy(aim = aim) } },
            onStroke = { done += it }, onTap = { x, y -> done += x to y }, onSave = { done += it }, onImprove = { done += "improve" }, onLetters = { done += "letters" }, onErase = { done += "erase" },
            onPeople = { done += "people" }, onFaces = { done += "faces" }, onEnlarge = { done += "enlarge" }, onKeep = { done += it }, onBring = { done += "bring" }, onForgetRecipe = { done += it },
            onStop = { done += "stop" }, onDone = { done += "done" }, onShare = { done += "share" }, onSong = { done += "song" },
            sample = { studio.show(it, Bitmap.createScaledBitmap(scene, 150, 200, true)) },
        )
        compose.setContent { HookTheme(dark) { PhotoScreen(state, recipes, tables, actions) } }
        settle()
    }

    private fun settle() {
        compose.waitForIdle()
        // Small pictures are drawn on other threads.
        Thread.sleep(300)
        compose.waitForIdle()
    }

    private fun tap(text: String, described: Boolean = false) {
        (if (described) compose.onAllNodesWithContentDescription(text) else compose.onAllNodesWithText(text)).onLast().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    private fun slide(name: String, to: Float) {
        compose.onAllNodesWithContentDescription(name).onLast().performSemanticsAction(SemanticsActions.SetProgress) { it(to) }
        compose.waitForIdle()
    }

    @Test
    fun `filters show what they make of the photo`() {
        edit(PhotoState(plain))
        capture("90 photo filters")
        tap("أفلام")
        settle()
        val film = Filter.Group.entries.first { ApplicationProvider.getApplicationContext<android.content.Context>().getString(it.title) == "أفلام" }.filters.first()
        tap(ApplicationProvider.getApplicationContext<android.content.Context>().getString(film.title))
        assertEquals(film, undo.now.worn.filter)
        slide("القوة", 0.5f)
        assertEquals(0.5f, undo.now.worn.strength, 0.01f)
        capture("91 photo filter chosen")
        tap("تراجع", described = true)
        assertEquals(1f, undo.now.worn.strength, 0.01f)
    }

    @Test
    fun `colors can be kept and are offered again`() {
        val recipe = Recipe("r", "غروب", Adjust.PLAIN.with(Dial.WARMTH, 0.6f), Worn(Filter.entries[3]))
        edit(PhotoState(plain), recipes = listOf(recipe), tables = listOf(Table("t", "Teal")), dark = true)
        tap("فلاترك")
        settle()
        capture("92 photo own filters")
        tap("غروب")
        assertEquals(recipe.adjust to recipe.worn, undo.now.adjust to undo.now.worn)
        compose.onNodeWithText("غروب").performTouchInput { longClick() }
        tap("حذف")
        assertEquals(recipe, done.last())
    }

    @Test
    fun `light and colors have their own controls`() {
        edit(PhotoState(plain, tool = PhotoTool.ADJUST))
        capture("93 photo adjust")
        tap("تحسين تلقائي")
        assertEquals("improve", done.last())
        slide("التعريض", 0.4f)
        assertEquals(0.4f, undo.now.adjust[Dial.EXPOSURE], 0.01f)
        slide("التعريض", 0.01f)
        assertEquals(0f, undo.now.adjust[Dial.EXPOSURE], 0f)
        tap("كل لون وحده")
        capture("94 photo each color")
        tap("المنحنيات")
        capture("95 photo curves")
        compose.onNodeWithContentDescription("المنحنيات").performTouchInput { swipe(Offset(width * 0.5f, height * 0.5f), Offset(width * 0.5f, height * 0.2f), 200) }
        compose.waitForIdle()
        val curve = undo.now.adjust.curves[Channel.ALL]!!
        assertEquals(3, curve.size)
        assertTrue("$curve", curve[1].to > 0.7f && abs(curve[1].from - 0.5f) < 0.05f)
        capture("96 photo curve pulled")
        tap("تلوين الظلال")
        capture("97 photo grading")
    }

    @Test
    fun `points of a curve stay in their order`() {
        val curve = listOf(Bend(0f, 0f), Bend(0.5f, 0.5f), Bend(1f, 1f))
        assertEquals(0.97f, pulled(curve, 1, Bend(1.4f, 2f))[1].from, 0.001f)
        assertEquals(1f, pulled(curve, 1, Bend(1.4f, 2f))[1].to, 0f)
        assertEquals(0f, pulled(curve, 0, Bend(-0.2f, 0.3f))[0].from, 0f)
    }

    @Test
    fun `the photo is cut to a shape`() {
        edit(PhotoState(plain, tool = PhotoTool.CROP))
        capture("98 photo crop")
        tap("مربع 1:1")
        settle()
        val (wide, high) = undo.now.size
        assertTrue("$wide $high", abs(wide - high) <= 2)
        slide("الميل", 12f)
        assertEquals(12f, undo.now.pose.lean, 0.1f)
        capture("99 photo crop leaning")
    }

    @Test
    fun `a part of the photo changes alone`() {
        edit(PhotoState(plain, tool = PhotoTool.PARTS))
        tap("دائرة")
        capture("100 photo part")
        assertEquals(Area.Kind.CIRCLE, undo.now.touches.single().area.kind)
        compose.onNodeWithTag("photo").performTouchInput { swipe(center, center + Offset(0f, 150f), 200) }
        assertTrue("${undo.now.touches.single().area}", undo.now.touches.single().area.y > 0.55f)
        slide("التعريض", 0.8f)
        capture("101 photo part lighter")
        assertEquals(0.8f, undo.now.touches.single().adjust[Dial.EXPOSURE], 0.01f)
    }

    @Test
    fun `things are chosen with a touch or the brush, and then erased`() {
        edit(PhotoState(plain, tool = PhotoTool.ERASE))
        compose.onNodeWithText("امسح المحدد").assertIsNotEnabled()
        compose.onNodeWithTag("photo").performTouchInput { click(center) }
        val (x, y) = done.last() as Pair<*, *>
        assertEquals(0.5f, x as Float, 0.02f)
        assertEquals(0.5f, y as Float, 0.02f)
        tap("بالفرشاة")
        compose.onNodeWithTag("photo").performTouchInput { swipe(center - Offset(80f, 0f), center + Offset(80f, 0f), 200) }
        val stroke = done.last() as app.videohook.photo.Stroke
        assertTrue("$stroke", stroke.points.size >= 4 && stroke.points.first() < 0.5f && stroke.points[stroke.points.size - 2] > 0.5f)
        state = draw(state!!.copy(chosen = Area(Area.Kind.BRUSH, strokes = listOf(stroke))))
        compose.waitForIdle()
        capture("102 photo erase brush")
        tap("امسح المحدد")
        assertEquals("erase", done.last())
        state = draw(state!!.copy(chosen = null, erasing = Erasing.LETTERS, letters = listOf(Letters(listOf(0.2f, 0.2f, 0.7f, 0.2f, 0.7f, 0.3f, 0.2f, 0.3f)), Letters(listOf(0.3f, 0.8f, 0.6f, 0.8f, 0.6f, 0.86f, 0.3f, 0.86f))), picked = setOf(0)))
        compose.waitForIdle()
        capture("103 photo erase letters")
    }

    @Test
    fun `two fingers look closer and don't paint`() {
        edit(PhotoState(plain, tool = PhotoTool.ERASE, erasing = Erasing.BRUSH))
        compose.onNodeWithTag("photo").performTouchInput { pinch(center - Offset(40f, 0f), center - Offset(200f, 0f), center + Offset(40f, 0f), center + Offset(200f, 0f), 300) }
        settle()
        assertTrue("$done", done.isEmpty())
        capture("104 photo from closer by")
    }

    @Test
    fun `the background is chosen`() {
        edit(PhotoState(plain, tool = PhotoTool.BACKDROP))
        capture("105 photo background")
        tap("حدّد الأشخاص تلقائيًا")
        assertEquals("people", done.last())
        val person = Area(Area.Kind.CIRCLE, x = 0.32f, y = 0.72f, wide = 0.14f, high = 0.32f, soft = 0f)
        undo.change(null) { it.copy(backdrop = Backdrop(person, Backdrop.Kind.CLEAR)) }
        state = draw(state!!.copy(shot = undo.now))
        compose.waitForIdle()
        capture("106 photo background clear")
        tap("تدرّج")
        capture("107 photo background gradient")
        assertTrue(undo.now.backdrop!!.color != undo.now.backdrop!!.second)
        tap("تعديل الحدود")
        assertEquals(Aim.BRUSH, state!!.aim)
        capture("108 photo background edges")
    }

    @Test
    fun `words are written on the photo`() {
        edit(PhotoState(plain, tool = PhotoTool.WORDS))
        tap("إضافة نص")
        compose.onNode(hasSetTextAction()).performTextReplacement("مساء الخير")
        assertEquals("مساء الخير", undo.now.words.single().text)
        settle()
        capture("109 photo words")
        compose.onNodeWithTag("photo").performTouchInput { swipe(center, center - Offset(0f, 200f), 200) }
        assertTrue("${undo.now.words.single().y}", undo.now.words.single().y < 0.7f)
    }

    @Test
    fun `frames and borders go around it`() {
        edit(PhotoState(plain, tool = PhotoTool.FRAME))
        settle()
        capture("110 photo frames")
        tap("سينما")
        assertEquals(Frame.entries[1], undo.now.frame)
        undo.change(null) { it.copy(frame = Frame.NONE, rim = Rim(width = 0.06f, round = 0.08f)) }
        state = draw(state!!.copy(shot = undo.now))
        tap("الحافة")
        capture("111 photo border")
    }

    @Test
    fun `faces, stickers and enlarging explain themselves`() {
        edit(PhotoState(plain, tool = PhotoTool.FACE))
        capture("112 photo face")
        tap("ابحث عن الوجوه")
        assertEquals("faces", done.last())
        tap("تكبير")
        capture("113 photo enlarge")
        tap("كبّر الصورة")
        assertEquals("enlarge", done.last())
    }

    @Test
    fun `it says that it is busy, and that it is finished`() {
        edit(PhotoState(plain, busy = Busy(R.string.photo_enlarging, 0.4f)))
        capture("114 photo busy")
        tap("إلغاء")
        assertEquals("stop", done.last())
        state = state!!.copy(busy = null, saved = SavedFile("content://one", "image/jpeg"))
        compose.waitForIdle()
        capture("115 photo saved")
        tap("أضف أغنية")
        assertEquals("song", done.last())
    }

    @Test
    fun `it is saved in the size and the format that someone wants`() {
        var saved: PhotoOutput? = null
        compose.setContent { HookTheme { Surface { PhotoSaveChoice(plain.copy(width = 3_000, height = 4_000)) { saved = it } } } }
        capture("116 photo save")
        tap("WebP")
        tap("\u20661080\u2069")
        compose.onNodeWithText("810 × 1080", substring = true).assertIsDisplayed()
        compose.onAllNodesWithText("حفظ").onLast().performClick()
        assertEquals(PhotoOutput(PhotoFormat.WEBP, 1_080), saved)
    }

    @Test
    fun `it asks before it downloads anything`() {
        var states by mutableStateOf(emptyMap<Piece, Kit.State>())
        compose.setContent { HookTheme { Surface { KitContent(listOf(Piece.TOUCH, Piece.ERASER), states, { done += "fetch" }, { done += "stop" }) } } }
        capture("117 photo kit")
        tap("تنزيل الملف")
        states = mapOf(Piece.TOUCH to Kit.State.Ready, Piece.ERASER to Kit.State.Coming(0.5f))
        compose.waitForIdle()
        capture("118 photo kit coming")
        tap("إلغاء")
        states = mapOf(Piece.TOUCH to Kit.State.Failed, Piece.ERASER to Kit.State.Failed)
        compose.waitForIdle()
        assertEquals(listOf<Any?>("fetch", "stop"), done)
        capture("119 photo kit failed")
    }

    @Test
    fun `the page has edits and the photos of the phone`() {
        val photos = (0..30).map { PhonePhoto(it.toLong(), if (it % 3 == 0) "/storage/emulated/0/DCIM/Camera" else "/storage/emulated/0/Pictures/WhatsApp", 1_766_000_000L - it * 200_000L) }
        var gallery by mutableStateOf<PhotoGallery>(PhotoGallery.NotAllowed)
        val actions = PhotosActions({ done += "new" }, { done += "batch" }, { done += "song" }, { done += "collage" }, { done += it }, { done += "remove $it" }, { done += it }, { done += "allow" })
        show(Page.EDITOR) { padding -> PhotosPage(listOf(plain, plain.copy(id = "two")), gallery, { if (it.id == "one") sea else night }, padding, actions) { Tabs(EditTab.entries.map { it.title }, 1) {} } }
        capture("120 photos page not allowed")
        listOf("عدّل صورة", "أغنية على صورة", "صورة مجمّعة", "عدة صور معًا", "السماح بالوصول").forEach(::tap)
        assertEquals(listOf<Any?>("new", "song", "collage", "batch", "allow"), done)
        gallery = PhotoGallery.Ready(photos)
        settle()
        capture("121 photos page")
        tap("Camera")
        compose.onAllNodesWithContentDescription("حذف").onLast().performClick()
        tap("حذف")
        assertEquals("remove two", done.last())
    }

    @Test
    fun `many photos get the same look`() {
        val photos = (1..7).map { Uri.parse("content://photos/$it") }
        var batch by mutableStateOf(BatchState(photos))
        val actions = BatchActions(
            { done += "back" }, { photo -> batch = batch.copy(photos = batch.photos - photo) }, { batch = batch.copy(look = it) }, { done += it }, { done += "stop" }, { done += "share" },
            { _, look -> studio.show(Shot("batch", "", 150, 200, adjust = look.adjust, worn = look.worn), Bitmap.createScaledBitmap(scene, 150, 200, true)) },
        )
        compose.setContent { HookTheme { BatchScreen(batch, emptyList(), emptyList(), actions) } }
        settle()
        tap("تحسين كل صورة تلقائيًا")
        assertTrue(batch.look.improve)
        tap(ApplicationProvider.getApplicationContext<android.content.Context>().getString(Filter.Group.entries.first().filters.first().title))
        assertNotNull(batch.look.worn.filter)
        settle()
        capture("122 many photos")
        batch = batch.copy(done = 3)
        compose.waitForIdle()
        capture("123 many photos saving")
        batch = batch.copy(done = null, saved = List(6) { SavedFile("content://$it", "image/jpeg") }, failed = 1)
        compose.waitForIdle()
        capture("124 many photos saved")
        tap("مشاركة")
        assertEquals("share", done.last())
    }

    @Test
    fun `many photos are saved in one size`() {
        var output by mutableStateOf(PhotoOutput())
        compose.setContent { HookTheme { Surface { BatchSaveChoice(7, output, { output = it }) { done += output } } } }
        capture("125 many photos save")
        tap("PNG")
        compose.onAllNodesWithText("حفظ").onLast().assertIsEnabled().performClick()
        assertEquals(PhotoOutput(PhotoFormat.PNG), done.single())
        assertNull(output.longest)
    }
}
