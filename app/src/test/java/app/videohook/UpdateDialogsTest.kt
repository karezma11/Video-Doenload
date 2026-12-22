package app.videohook

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.videohook.engine.EngineStatus
import app.videohook.engine.Format
import app.videohook.ui.HomeActions
import app.videohook.ui.HomeScreen
import app.videohook.ui.HookTheme
import app.videohook.ui.UpdateActions
import app.videohook.ui.UpdateDialog
import app.videohook.update.Release
import app.videohook.update.UpdateState
import app.videohook.update.UpdateState.Step
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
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
        step = Step.AVAILABLE, prompt = true,
        release = Release("1.2.0", "- نافذة صغيرة عند المشاركة\n- تحديث التطبيق من داخله", null),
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
        compose.onNodeWithText("تحديث التطبيق من داخله", substring = true).assertIsDisplayed()
        compose.onNodeWithText("سيؤدي التثبيت إلى إيقاف التنزيلات الجارية.").assertIsDisplayed()
        captureScreenRoboImage("build/screens/update.png")
        compose.onNodeWithText("لاحقًا").assertIsDisplayed()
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

    @Test
    fun `the header says which version is installed`() {
        show(UpdateState(step = Step.CURRENT))
        compose.onNodeWithText("إصدار التطبيق ${BuildConfig.VERSION_NAME}، وهو الأحدث").assertIsDisplayed()
        compose.onNodeWithText("فحص").assertIsDisplayed()
    }
}
