package app.videohook

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsToggleable
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.videohook.edit.Clip
import app.videohook.edit.Project
import app.videohook.edit.Silences
import app.videohook.edit.Sound
import app.videohook.ui.EditorScreen
import app.videohook.ui.EditorScreenActions
import app.videohook.ui.EditorState
import app.videohook.ui.HookTheme
import app.videohook.ui.SilenceDialog
import app.videohook.ui.Tool
import org.junit.Assert.assertEquals
import org.junit.Test

/** Noise and silence in the editor. */
class NoiseScreensTest : ScreenTest() {
    private val done = mutableListOf<Any?>()
    private var state by mutableStateOf(EditorState(Project("one")))

    private fun edit(first: EditorState, dark: Boolean = false) {
        state = first
        val actions = EditorScreenActions(onChange = { _, change -> state = state.copy(project = change(state.project)) }, onSilences = { done += "silences" })
        compose.setContent { HookTheme(dark) { EditorScreen(state, emptyList(), { 0 }, actions) { Box(it.background(Color(0xFF6E8FA3))) } } }
        settle()
    }

    private fun settle() {
        compose.waitForIdle()
        // Pictures load on other threads.
        Thread.sleep(300)
        compose.waitForIdle()
    }

    @Test
    fun `noise is removed from a clip and from all of them`() {
        edit(EditorState(Project("one", clips = listOf(Clip.photo(night), Clip.video(sea, 12_000), Clip.video(sea, 9_000))), clip = 1, tool = Tool.SOUND))
        val row = compose.onNode(isToggleable() and hasText("تنقية الصوت من الضوضاء"))
        row.performScrollTo().assertIsToggleable().assertIsOff().performClick()
        settle()
        capture("noise-clip")
        row.assertIsOn()
        assertEquals(listOf(false, true, false), state.project.clips.map { it.clean })
        compose.onNodeWithText("تطبيق على كل المقاطع").performScrollTo().performClick()
        assertEquals(listOf(false, true, true), state.project.clips.map { it.clean })
    }

    @Test
    fun `noise is removed from a recording, but effects have none`() {
        val sounds = listOf(Sound("file:///voice", "", Sound.Kind.VOICE, 5_000), Sound("file:///pop", "فرقعة", Sound.Kind.EFFECT, 900, atMs = 6_000))
        edit(EditorState(Project("one", clips = listOf(Clip.photo(night, 9_000)), sounds = sounds), sound = 0, tool = Tool.SOUND), dark = true)
        compose.onNodeWithText("تنقية الصوت من الضوضاء").performScrollTo().performClick()
        settle()
        capture("noise-recording")
        assertEquals(listOf(true, false), state.project.sounds.map { it.clean })
        compose.runOnIdle { state = state.copy(sound = 1) }
        compose.onNodeWithText("تنقية الصوت من الضوضاء").assertDoesNotExist()
    }

    @Test
    fun `silences are looked for from the tools of a video`() {
        edit(EditorState(Project("one", clips = listOf(Clip.photo(night), Clip.video(sea, 12_000))), clip = 1, tool = Tool.CLIP))
        capture("silence-tool")
        compose.onNodeWithText("حذف الصمت").performScrollTo().performClick()
        assertEquals(listOf<Any?>("silences"), done)
        compose.runOnIdle { state = state.copy(clip = 0) }
        compose.onNodeWithText("حذف الصمت").assertDoesNotExist()
    }

    @Test
    fun `silences are shown before they are removed`() {
        val long = listOf(1_000L until 3_600L)
        val medium = long + listOf(6_000L until 7_000L, 8_000L until 8_640L)
        compose.setContent {
            HookTheme {
                SilenceDialog(1f, { if (it == Silences.Pause.LONG) long else if (it == Silences.Pause.MEDIUM) medium else emptyList() }, onCut = { done.add(it) }, onClose = { done += "close" })
            }
        }
        settle()
        capture("silence-found")
        compose.onNodeWithText("3 فترات صمت، مجموعها \u20664.2\u2069 ثانية").assertExists()
        compose.onNodeWithText("طويلة").performClick()
        compose.onNodeWithText("فترة صمت واحدة، مدتها \u20662.6\u2069 ثانية").assertExists()
        compose.onNodeWithText("حذف").performClick()
        compose.onNodeWithText("قصيرة").performClick()
        settle()
        capture("silence-none")
        compose.onNodeWithText("لم يُعثر على فترات صمت.").assertExists()
        compose.onNodeWithText("حذف").assertIsNotEnabled()
        compose.onNodeWithText("إلغاء").performClick()
        assertEquals(listOf<Any?>(long, "close"), done)
    }
}
