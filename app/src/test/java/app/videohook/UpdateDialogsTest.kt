package app.videohook

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import app.videohook.engine.EngineStatus
import app.videohook.engine.Format
import app.videohook.ui.HomeActions
import app.videohook.ui.HomeScreen
import app.videohook.ui.HookTheme
import app.videohook.ui.TokenSteps
import app.videohook.ui.UpdateActions
import app.videohook.ui.UpdateDialog
import app.videohook.update.Release
import app.videohook.update.UpdateState
import app.videohook.update.UpdateState.Problem
import app.videohook.update.UpdateState.Step
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Also writes pictures of the windows to app/build/screens. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "ar-w400dp-h860dp-xhdpi")
class UpdateDialogsTest {
    @get:Rule
    val compose = createComposeRule()

    private val found = UpdateState(
        hasToken = true, step = Step.AVAILABLE, prompt = true,
        release = Release("1.2.0", "- نافذة صغيرة عند المشاركة\n- تحديث التطبيق من جواه", null),
    )

    private fun show(state: UpdateState, dialog: @Composable () -> Unit = {}) = compose.setContent {
        HookTheme {
            HomeScreen("", Format.VIDEO_BEST, emptyList(), EngineStatus(version = "2026.12.12"), state, HomeActions())
            dialog()
        }
    }

    @Test
    fun `a new version shows its notes and starts with one tap`() {
        var started = false
        show(found) { UpdateDialog(found, "1.1.0", busyDownloading = true, UpdateActions(onDownload = { started = true })) }
        compose.onNodeWithText("تحديث التطبيق من جواه", substring = true).assertIsDisplayed()
        compose.onNodeWithText("التثبيت بيوقف التنزيلات الشغالة.").assertIsDisplayed()
        captureScreenRoboImage("build/screens/update.png")
        compose.onNodeWithText("بعدين").assertIsDisplayed()
        compose.onAllNodes(hasText("تحديث")).let { it[1].performClick() }
        assertTrue(started)
    }

    @Test
    fun `progress and problems show in the same window`() {
        val state = found.copy(step = Step.DOWNLOADING, progress = 0.4f)
        show(state) { UpdateDialog(state, "1.1.0", busyDownloading = false, UpdateActions()) }
        compose.onNodeWithText("40%").assertIsDisplayed()
        captureScreenRoboImage("build/screens/update-progress.png")
    }

    /** Without its window: the test tools hang on any text field inside a dialog. */
    @Test
    fun `the token steps name the repository and explain a refused token`() {
        var token = ""
        compose.setContent {
            HookTheme {
                Surface { Box(Modifier.padding(24.dp)) { TokenSteps(token, { token = it }, Problem.TOKEN, onOpenPage = {}) } }
            }
        }
        compose.onNodeWithText("Video-Doenload", substring = true).assertIsDisplayed()
        compose.onNodeWithText("رمز GitHub انتهى أو مش مسموح له يقرا الريبو.").assertIsDisplayed()
        captureScreenRoboImage("build/screens/token.png")
        compose.onNodeWithText("الرمز").performTextInput("abc")
        assertEquals("abc", token)
    }

    @Test
    fun `the header says when updates are off`() {
        show(UpdateState())
        compose.onNodeWithText("تفعيل").assertIsDisplayed()
        captureScreenRoboImage("build/screens/updates-off.png")
    }
}
