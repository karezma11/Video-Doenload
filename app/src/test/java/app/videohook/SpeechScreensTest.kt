package app.videohook

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import app.videohook.edit.Clip
import app.videohook.edit.Phrase
import app.videohook.edit.Project
import app.videohook.edit.Speech
import app.videohook.speech.Scribe
import app.videohook.ui.EditorScreen
import app.videohook.ui.EditorScreenActions
import app.videohook.ui.EditorState
import app.videohook.ui.HookTheme
import app.videohook.ui.SpeechModel
import app.videohook.ui.Tool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Speech that is written over a video. */
class SpeechScreensTest : ScreenTest() {
    private val done = mutableListOf<Any?>()
    private var state by mutableStateOf(EditorState(Project("one")))
    private var position by mutableLongStateOf(0)
    private val project by lazy {
        Project(
            "one", clips = listOf(Clip.video(sea, 12_000)),
            speech = Speech(listOf(Phrase(sea, 500, 2_000, "أهلا بيكم في الفيديو الجديد"), Phrase(sea, 2_000, 4_000, "النهارده هنتكلم عن السفر"), Phrase(sea, 6_000, 8_000, "وهنبدأ من اسكندرية"))),
        )
    }

    private fun edit(first: EditorState, dark: Boolean = false) {
        state = first
        val actions = EditorScreenActions(
            onChange = { _, change -> state = state.copy(project = change(state.project)) }, onWords = { state = state.copy(words = it, tool = Tool.WORDS) }, onSeek = { position = it },
            onToggle = { done += "toggle" }, onSpeech = { done += "speech" }, onStopSpeech = { done += "stop" },
        )
        compose.setContent { HookTheme(dark) { EditorScreen(state, emptyList(), { position }, actions) { Box(it.testTag("preview").background(Color(0xFF6E8FA3))) } } }
        settle()
    }

    private fun settle() {
        compose.waitForIdle()
        // Pictures load on other threads.
        Thread.sleep(300)
        compose.waitForIdle()
    }

    private fun tap(text: String) = compose.onAllNodesWithText(text).onLast().performSemanticsAction(SemanticsActions.OnClick)

    @Test
    fun `speech is written down with one button, which can be stopped`() {
        edit(EditorState(project.copy(speech = null), tool = Tool.WORDS))
        capture("speech-begin")
        tap("كتابة الكلام تلقائيًا")
        assertEquals(listOf<Any?>("speech"), done)
        state = state.copy(writing = 0.4f)
        settle()
        capture("speech-writing")
        tap("إلغاء")
        assertEquals("stop", done.last())
    }

    @Test
    fun `lines are corrected one after another`() {
        position = 1_000
        edit(EditorState(project, words = Project.SPEECH, tool = Tool.WORDS))
        capture("speech-lines")
        compose.onNodeWithText("السطر \u20661\u2069 من \u20663\u2069").assertExists()
        compose.onNodeWithContentDescription("السطر السابق").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("أهلا بكم")
        compose.onNodeWithContentDescription("السطر التالي").performClick()
        settle()
        assertEquals(2_120, position)
        compose.onNodeWithText("النهارده هنتكلم عن السفر").assertExists()
        assertEquals("أهلا بكم", state.project.speech?.lines?.first()?.text)
        compose.onNodeWithContentDescription("سماع هذا السطر").performClick()
        assertEquals(2_000, position)
        assertEquals("toggle", done.last())
        compose.onNodeWithContentDescription("حذف").performClick()
        assertEquals(listOf("أهلا بكم", "وهنبدأ من اسكندرية"), state.project.speech?.lines?.map { it.text })
        // Between two lines it stays with the one that was shown last.
        compose.onNodeWithText("السطر \u20661\u2069 من \u20662\u2069").assertExists()
    }

    @Test
    fun `all lines look alike, and are moved together`() {
        position = 1_000
        edit(EditorState(project, words = Project.SPEECH, tool = Tool.WORDS), dark = true)
        tap("متوهج")
        tap("كلمة كلمة")
        tap("أعلى")
        settle()
        capture("speech-style")
        assertEquals(0.14f, state.project.speech!!.style.y)
        compose.onNodeWithTag("preview").performTouchInput { swipe(Offset(centerX, height * 0.3f), Offset(centerX, height * 0.6f), 300) }
        compose.waitForIdle()
        assertEquals(0.44f, state.project.speech!!.style.y, 0.005f)
        assertEquals(project.speech!!.lines, state.project.speech!!.lines)
        assertEquals("", state.project.speech!!.style.text)
        tap("كتابته من جديد")
        assertEquals(listOf<Any?>("speech"), done)
        tap("حذف الكلام المكتوب")
        settle()
        assertNull(state.project.speech)
        assertNull(state.words)
        compose.onNodeWithText("كتابة الكلام تلقائيًا").assertExists()
    }

    @Test
    fun `the model is downloaded once`() {
        var model by mutableStateOf<Scribe.Model>(Scribe.Model.Missing)
        compose.setContent { HookTheme { Surface { Column { SpeechModel(model, onFetch = { done += "fetch" }, onStop = { done += "stop" }) } } } }
        settle()
        capture("speech-model")
        compose.onNodeWithText("تنزيل الملف").performClick()
        model = Scribe.Model.Coming(0.37f)
        settle()
        capture("speech-model-coming")
        compose.onNodeWithText("إلغاء").performClick()
        assertEquals(listOf<Any?>("fetch", "stop"), done)
        model = Scribe.Model.NoSpace
        settle()
        capture("speech-model-full")
        compose.onNodeWithText("تنزيل الملف").assertExists()
        model = Scribe.Model.Failed
        settle()
        compose.onNodeWithText("تنزيل الملف").assertExists()
    }
}
