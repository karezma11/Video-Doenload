package app.videohook

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import app.videohook.data.LyricsLine
import app.videohook.edit.Clip
import app.videohook.edit.Editor
import app.videohook.edit.Painter
import app.videohook.edit.Project
import app.videohook.edit.Ripple
import app.videohook.edit.Scene
import app.videohook.edit.Song
import app.videohook.edit.SongPhoto
import app.videohook.edit.SongTemplate
import app.videohook.edit.Verse
import app.videohook.edit.sings
import app.videohook.edit.sketch
import app.videohook.edit.sung as withLines
import app.videohook.ui.EditorScreen
import app.videohook.ui.EditorScreenActions
import app.videohook.ui.EditorState
import app.videohook.ui.HookTheme
import app.videohook.ui.Tool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** The editor while a photo has a song. */
class SongScreensTest : ScreenTest() {
    private val done = mutableListOf<Any?>()
    private val photo by lazy { Clip.photo(sea, 30_000) }
    private val silent by lazy { Project("one", clips = listOf(photo), songPhoto = SongPhoto()) }
    private val lines = listOf(LyricsLine(2_000, "ياللي معاك القمر"), LyricsLine(7_000, "والنجوم حواليك"), LyricsLine(12_000, "خدني معاك للسما"))
    private val sung by lazy { silent.sings(Song("song:", "أغنية", 200_000), "ليلة قمر", "المغني").withLines(lines, 0) }

    private lateinit var editor: Editor
    private var state by mutableStateOf<EditorState?>(null)

    /** Works like the real one, only that a drawing stands in for the video. */
    private fun edit(first: EditorState, dark: Boolean = false) {
        editor = Editor(first.project)
        state = first
        val painter = Painter(ApplicationProvider.getApplicationContext())
        val sky = ApplicationProvider.getApplicationContext<android.app.Application>().contentResolver.openInputStream(Uri.parse(sea)).use { android.graphics.BitmapFactory.decodeStream(it) }!!
        fun change(topic: Any?, change: (Project) -> Project) {
            editor.change(topic, change)
            state = state!!.copy(project = editor.project, canUndo = editor.canUndo)
        }
        val actions = EditorScreenActions(
            onChange = ::change, onTool = { state = state!!.copy(tool = it) }, onClip = { state = state!!.copy(clip = it) }, onWords = { state = state!!.copy(words = it) }, onSettle = { editor.settle() },
            onSong = { done += "song" }, onVerse = { done += "verse" }, onReplace = { done += "replace" }, onCrop = { done += "crop $it" },
            onSongTemplate = { template ->
                done += template
                change(null) { project -> template.on(project) { ApplicationProvider.getApplicationContext<android.content.Context>().getString(it) } }
            },
        )
        compose.setContent {
            HookTheme(dark) {
                EditorScreen(state!!, emptyList(), { 200_000 }, actions) { modifier ->
                    val project = state!!.project
                    Image(remember(project) { createBitmap(360, (360 / project.shape.ratio).toInt(), Bitmap.Config.ARGB_8888).also { painter.sketch(Canvas(it), project, sky) {} }.asImageBitmap() }, null, modifier)
                }
            }
        }
        settle()
    }

    private fun settle() {
        repeat(3) {
            compose.waitForIdle()
            Thread.sleep(200)
        }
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
    fun `finished styles are drawn with one's own photo`() {
        edit(EditorState(sung, tool = Tool.TEMPLATES))
        capture("140 song templates")
        tap("حب")
        settle()
        capture("141 song templates love")
        tap(ApplicationProvider.getApplicationContext<android.content.Context>().getString(SongTemplate.named("HEART_RED")!!.title))
        assertEquals("HEART_RED", editor.project.template)
        assertEquals(Scene.HEART, editor.project.songPhoto!!.scene)
        assertEquals("the words stay", lines, editor.project.songPhoto!!.lines)
        settle()
        capture("142 song template chosen")
    }

    @Test
    fun `the part of the song and its length are chosen`() {
        edit(EditorState(sung, tool = Tool.SONG))
        capture("143 song part")
        tap("60 ثانية")
        assertEquals(60_000, editor.project.lengthMs)
        slide("بداية الجزء", 45f)
        assertEquals(45_000, editor.project.song!!.fromMs)
    }

    @Test
    fun `without a song one is asked for first`() {
        edit(EditorState(silent, tool = Tool.SONG), dark = true)
        capture("144 song missing")
        tap("اختر أغنية لتبدأ")
        assertEquals("song", done.last())
    }

    @Test
    fun `words are looked for, written and shown in many ways`() {
        edit(EditorState(sung, tool = Tool.VERSE))
        capture("145 song verse")
        tap("ابحث عن الكلمات")
        assertEquals("verse", done.last())
        tap("ثلاثة أسطر")
        assertEquals(Verse.THREE, editor.project.songPhoto!!.verse)
        slide("تقديم الكلمات أو تأخيرها", 1.5f)
        assertEquals(1_500.0, editor.project.songPhoto!!.lateMs.toDouble(), 100.0)
        state = state!!.copy(looking = true)
        compose.waitForIdle()
        compose.onNodeWithText("جارٍ البحث عن الكلمات…").assertIsDisplayed()
    }

    @Test
    fun `the scene and its names change`() {
        edit(EditorState(sung, tool = Tool.SCENE), dark = true)
        capture("146 song scene")
        tap("غلاف وأسطوانة")
        assertEquals(Scene.SLEEVE, editor.project.songPhoto!!.scene)
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("ليلتنا")
        assertEquals("ليلتنا", editor.project.songPhoto!!.title)
    }

    @Test
    fun `waves, motion and the photo have their own tools`() {
        edit(EditorState(sung, tool = Tool.RIPPLE))
        tap("نقاط")
        assertEquals(Ripple.DOTS, editor.project.songPhoto!!.ripple)
        capture("147 song ripple")
        tap("الحركة")
        settle()
        compose.onNodeWithText("الحركة تظهر في المشاهد التي تملأ الشاشة بالصورة.").assertIsDisplayed()
        editor.change(null) { it.copy(songPhoto = it.songPhoto!!.copy(scene = Scene.FULL)) }
        state = state!!.copy(project = editor.project)
        settle()
        capture("148 song motion")
        tap("الصورة")
        settle()
        capture("149 song photo")
        tap("غيّر الصورة")
        assertEquals("replace", done.last())
    }

    @Test
    @Config(qualifiers = "en-w400dp-h860dp-xhdpi")
    fun `the same in English`() {
        edit(EditorState(sung, tool = Tool.TEMPLATES), dark = true)
        capture("150 song templates English")
        tap("Lyrics")
        settle()
        capture("151 song verse English")
        assertTrue(done.isEmpty())
    }
}
