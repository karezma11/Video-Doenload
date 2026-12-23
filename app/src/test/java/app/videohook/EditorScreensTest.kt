package app.videohook

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import app.videohook.edit.Clip
import app.videohook.edit.Cut
import app.videohook.edit.Editor
import app.videohook.edit.Frame
import app.videohook.edit.Kind
import app.videohook.edit.Look
import app.videohook.edit.Motion
import app.videohook.edit.Project
import app.videohook.edit.Shape
import app.videohook.edit.Song
import app.videohook.edit.Style
import app.videohook.edit.Template
import app.videohook.edit.Words
import app.videohook.player.Track
import app.videohook.ui.EditorActions
import app.videohook.ui.EditorPage
import app.videohook.ui.EditorScreen
import app.videohook.ui.EditorScreenActions
import app.videohook.ui.EditorState
import app.videohook.ui.HookTheme
import app.videohook.ui.Page
import app.videohook.ui.SongChoice
import app.videohook.ui.TemplateDetails
import app.videohook.ui.Tool
import app.videohook.ui.searchTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorScreensTest : ScreenTest() {
    private val done = mutableListOf<Any?>()
    private val clips by lazy { listOf(Clip.photo(sea, 2_500), Clip.photo(night, 1_800).copy(cut = Cut.WHIP), Clip.video(sea, 12_000).copy(cut = Cut.DISSOLVE, takeMs = 4_000)) }
    private val project by lazy { Project("one", clips = clips, words = listOf(Words("مساء الخير", y = 0.7f))) }

    private lateinit var editor: Editor
    private var state by mutableStateOf<EditorState?>(null)

    /** Works like the real one, only without a video. */
    private fun edit(first: EditorState, styles: List<Style> = emptyList(), dark: Boolean = false) {
        editor = Editor(first.project)
        state = first
        val actions = EditorScreenActions(
            onChange = { topic, change ->
                editor.change(topic, change)
                state = state!!.copy(project = editor.project, canUndo = editor.canUndo)
            },
            onTool = { state = state!!.copy(tool = it) }, onClip = { state = state!!.copy(clip = it) }, onWords = { state = state!!.copy(words = it) },
            onSettle = { editor.settle() }, onToggle = { done += "toggle" }, onSave = { done += "save" }, onUndo = { done += "undo" }, onStop = { done += "stop" },
            onShare = { done += "share" }, onSplit = { done += "split" }, onAdd = { done += "add" }, onReplace = { done += "replace" }, onTemplate = { done += it },
            onStyle = { done += it.name }, onKeep = { done += it }, onSong = { done += "song" }, onBeat = { done += it }, onShow = { done += "show" }, onRetry = { done += "retry" },
            onSeek = { done += it },
        )
        compose.setContent {
            HookTheme(dark) { EditorScreen(state!!, styles, { 1_200 }, actions) { Box(it.testTag("preview").background(Brush.verticalGradient(listOf(Color(0xFF6E8FA3), Color(0xFFE3B58F))))) } }
        }
        settle()
    }

    private fun settle() {
        compose.waitForIdle()
        // Pictures load on other threads.
        Thread.sleep(400)
        compose.waitForIdle()
    }

    /** Also what is further down, or at the end of a row. */
    private fun tap(text: String) = compose.onAllNodesWithText(text).onLast().performSemanticsAction(SemanticsActions.OnClick)

    @Test
    fun `the page offers templates, and opens what was begun`() {
        show(Page.EDITOR) { padding ->
            EditorPage(listOf(project, project.copy(id = "two", name = "رحلة الصيف")), emptyList(), padding, EditorActions({ done += "new" }, { done += it }, {}, { done += it }, { done += "remove $it" }))
        }
        capture("editor-page")
        compose.onNodeWithText("فيديو جديد").performClick()
        compose.onNodeWithText("رحلة الصيف").performClick()
        compose.onAllNodesWithContentDescription("حذف").onFirst().performClick()
        compose.onNodeWithText("هل تريد حذف هذا المشروع؟").assertIsDisplayed()
        compose.onAllNodesWithText("حذف").onLast().performClick()
        assertEquals(listOf<Any?>("new", "two", "remove one"), done)
    }

    @Test
    fun `the page at night with own templates`() {
        val style = Style("s", "أسلوبي", project.copy(look = Look.GOLD, frame = Frame.BARS))
        show(Page.EDITOR, dark = true) { EditorPage(emptyList(), listOf(style), it, EditorActions(onStyle = { style -> done += style.name })) }
        capture("editor-page-dark")
        compose.onNodeWithText("قوالبك").performClick()
        settle()
        capture("editor-page-own")
        compose.onNodeWithText("أسلوبي").performClick()
        assertEquals(listOf<Any?>("أسلوبي"), done)
    }

    @Test
    fun `templates are found by their words, and the best ones are kept together`() {
        var favorites by mutableStateOf(listOf<String>())
        show(Page.EDITOR) { EditorPage(listOf(project), emptyList(), it, EditorActions(onFavorite = { template -> favorites = if (template.name in favorites) favorites - template.name else listOf(template.name) + favorites }), favorites) }
        compose.onNodeWithText("المفضلة").assertDoesNotExist()
        compose.onNodeWithContentDescription("البحث في القوالب").performClick()
        compose.onNodeWithContentDescription("البحث في القوالب").performTextReplacement("مكه لا يوجد")
        compose.onNodeWithText("لا يوجد قالب يطابق هذه الكلمات.").assertIsDisplayed()
        compose.onNodeWithContentDescription("البحث في القوالب").performTextReplacement("تذكره سفر")
        settle()
        capture("editor-page-search")
        compose.onNodeWithText(text(Template.named("BOARDING_PASS")!!.title)).performClick()
        settle()
        compose.onNodeWithContentDescription("إضافة إلى المفضلة").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("BOARDING_PASS"), favorites)
    }

    @Test
    fun `the templates someone likes best have a place of their own`() {
        show(Page.EDITOR) { EditorPage(emptyList(), emptyList(), it, EditorActions(), listOf("KAABA_IS_NOT_ONE", "RAMADAN", "VELOCITY")) }
        tap("المفضلة")
        settle()
        capture("editor-page-favorites")
        compose.onNodeWithText(text(Template.named("RAMADAN")!!.title)).assertIsDisplayed()
        compose.onNodeWithText(text(Template.named("TREMOR")!!.title)).assertDoesNotExist()
    }

    @Test
    fun `a search ignores how the letters are written`() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val bag = searchTemplates(context, "تذكره سفر")
        assertEquals("BOARDING_PASS", bag.first().name)
        assertEquals(bag.map { it.name }, searchTemplates(context, "تِذكرة  سَفر ").map { it.name })
        assertEquals(Template.entries.size, searchTemplates(context, " ").size)
        // Also by the kind.
        assertTrue(searchTemplates(context, text(Kind.FAITH.title)).size >= Template.entries.count { it.kind == Kind.FAITH })
    }

    @Test
    fun `a template says what it is and asks for files`() {
        compose.setContent { HookTheme { Surface { TemplateDetails(Template.named("RAMADAN")!!) { done += "choose" } } } }
        settle()
        capture("editor-template")
        compose.onNodeWithText("اختيار الصور ومقاطع الفيديو").performScrollTo().performClick()
        assertEquals(listOf<Any?>("choose"), done)
    }

    @Test
    fun `templates are put on the video from the editor`() {
        edit(EditorState(project), listOf(Style("s", "أسلوبي", project.copy(look = Look.GOLD))))
        capture("editor-templates")
        compose.onNodeWithText(text(Template.named("VELOCITY")!!.title)).performClick()
        tap("قوالبك")
        settle()
        compose.onNodeWithText("أسلوبي").performClick()
        assertEquals(listOf<Any?>(Template.named("VELOCITY")!!, "أسلوبي"), done)
        compose.onNodeWithText("حفظ قالبًا").assertIsEnabled()
    }

    private fun text(id: Int) = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>().getString(id)

    @Test
    fun `a clip is made shorter, moved and removed`() {
        edit(EditorState(project, clip = 2, tool = Tool.CLIP))
        capture("editor-clip")
        tap("تقديم")
        assertEquals(listOf(sea, sea, night), state!!.project.clips.map { it.address })
        assertEquals(1, state!!.clip)
        tap("تكرار")
        assertEquals(4, state!!.project.clips.size)
        tap("تقسيم")
        tap("استبدال")
        tap("حذف")
        assertEquals(3, state!!.project.clips.size)
        compose.onNodeWithContentDescription("إضافة مقاطع").performClick()
        assertEquals(listOf<Any?>("split", "replace", "add"), done)
    }

    @Test
    fun `words are written, styled and moved with a finger`() {
        edit(EditorState(project, tool = Tool.WORDS))
        tap("مساء الخير")
        settle()
        capture("editor-words")
        compose.onNode(hasSetTextAction()).performTextReplacement("صباح النور")
        tap("متوهج")
        tap("كلمة كلمة")
        tap("في النهاية")
        settle()
        capture("editor-words-more")
        val words = state!!.project.words.single()
        assertEquals("صباح النور", words.text)
        assertTrue(words.fromMs < 0)
        // The words stay under the finger, however few of its steps arrive.
        for (steps in listOf(300L, 30L)) {
            val from = state!!.project.words.single().y
            var slop = 0f
            compose.onNodeWithTag("preview").performTouchInput {
                slop = viewConfiguration.touchSlop / height
                swipe(Offset(centerX, height * 0.6f), Offset(centerX, height * 0.4f), steps)
            }
            compose.waitForIdle()
            assertEquals("after $steps ms", from - 0.2f + slop, state!!.project.words.single().y, 0.005f)
        }
        tap("إضافة نص")
        assertEquals(2, state!!.project.words.size)
    }

    @Test
    fun `sound, transitions, motion and speed`() {
        edit(EditorState(project, clip = 1, tool = Tool.SOUND))
        tap("اختيار أغنية")
        compose.runOnIdle { state = state!!.copy(project = project.copy(song = Song("song:", "على ضفاف النيل", 200_000)), clip = 2) }
        editor.change { it.copy(song = Song("song:", "على ضفاف النيل", 200_000)) }
        settle()
        capture("editor-sound")
        tap("تبديل المقاطع مع الإيقاع")
        compose.onNodeWithText("الانتقال").performScrollTo().performClick()
        settle()
        capture("editor-cut")
        tap("ومضة")
        assertEquals(Cut.FLASH, state!!.project.clips[2].cut)
        tap("تطبيق على كل المقاطع")
        assertEquals(listOf(Cut.NONE, Cut.FLASH, Cut.FLASH), state!!.project.clips.map { it.cut })
        compose.onNodeWithText("الحركة").performScrollTo().performClick()
        tap("نبض")
        assertEquals(Motion.PULSE, state!!.project.clips[2].motion)
        compose.onAllNodesWithText("السرعة").onLast().performScrollTo().performClick()
        settle()
        capture("editor-speed")
        tap("بطيئة في الوسط")
        assertEquals(listOf<Any?>("song", true, "show", "show", "show"), done)
    }

    @Test
    fun `colors, effects, frames and sizes at night`() {
        edit(EditorState(project.copy(look = Look.WARM), tool = Tool.LOOK, canUndo = true), dark = true)
        capture("editor-look")
        tap("سينما")
        assertEquals(Look.CINEMA, state!!.project.look)
        compose.onNodeWithText("المؤثرات").performScrollTo().performClick()
        settle()
        capture("editor-sparks")
        compose.onNodeWithText("الإطار").performScrollTo().performClick()
        settle()
        capture("editor-frame")
        tap("سينما")
        assertEquals(Frame.BARS, state!!.project.frame)
        compose.onNodeWithText("الأبعاد").performScrollTo().performClick()
        settle()
        tap("مربع 1:1")
        settle()
        capture("editor-shape")
        assertEquals(Shape.SQUARE, state!!.project.shape)
        compose.onNodeWithContentDescription("تراجع").assertIsEnabled().performClick()
        compose.onNodeWithContentDescription("إعادة").assertIsNotEnabled()
        assertEquals(listOf<Any?>("undo"), done)
    }

    @Test
    fun `the video is watched, saved and shared`() {
        edit(EditorState(project))
        compose.onNodeWithContentDescription("تشغيل").performClick()
        compose.onNodeWithText("حفظ").performClick()
        compose.runOnIdle { state = state!!.copy(saving = 0.4f) }
        settle()
        capture("editor-saving")
        compose.onNodeWithText("إلغاء").performClick()
        compose.runOnIdle { state = state!!.copy(saving = null, saved = true) }
        settle()
        capture("editor-saved")
        compose.onNodeWithText("مشاركة").performClick()
        compose.runOnIdle { state = state!!.copy(saved = false, broken = true) }
        settle()
        capture("editor-broken")
        compose.onNodeWithText("إعادة المحاولة").performClick()
        assertEquals(listOf<Any?>("toggle", "save", "stop", "share", "retry"), done)
    }

    @Test
    @org.robolectric.annotation.Config(qualifiers = "ar-w360dp-h640dp-xhdpi")
    fun `a small phone has room for everything`() {
        edit(EditorState(project, words = 0, tool = Tool.WORDS))
        capture("editor-small")
        compose.onNodeWithContentDescription("تشغيل").assertIsDisplayed()
        compose.onNodeWithText("القوالب").assertExists()
    }

    @Test
    fun `a song is found by its name`() {
        val songs = listOf(Track("1", "content://1", false, "على ضفاف النيل", "فرقة النهر", seconds = 230), Track("2", "content://2", false, "ليلة صيف", "", seconds = 180))
        compose.setContent { HookTheme { Surface { SongChoice(songs, { done += it.title }, { done += "file" }, { done += "allow" }) } } }
        settle()
        capture("editor-songs")
        // Nothing stands before the length when it isn't known who sings.
        compose.onNodeWithText("\u20683:00\u2069").assertIsDisplayed()
        compose.onNodeWithText("إظهار أغاني الهاتف").performClick()
        compose.onNodeWithText("ملف آخر").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("أغنية غير موجودة")
        compose.onNodeWithText("لا توجد نتائج مطابقة.").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextReplacement("ليله")
        compose.onNodeWithText("على ضفاف النيل").assertDoesNotExist()
        compose.onNodeWithText("ليلة صيف").performClick()
        assertEquals(listOf<Any?>("allow", "file", "ليلة صيف"), done)
    }
}
