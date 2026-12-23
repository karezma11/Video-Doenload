package app.videohook

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import app.videohook.data.Choices
import app.videohook.engine.EngineStatus
import app.videohook.ui.HookTheme
import app.videohook.ui.SettingsActions
import app.videohook.ui.SettingsPage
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
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                SettingsPage(Choices(), EngineStatus(version = "2026.12.12"), state, busyDownloading = false, PaddingValues(20.dp), SettingsActions())
            }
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
        compose.onNodeWithText("تحديث").performClick()
        assertTrue(started)
    }

    @Test
    fun `progress and problems show in the same window`() {
        val state = found.copy(step = Step.DOWNLOADING, received = 5_400_000, total = 13_500_000, bytesPerSecond = 2_100_000)
        show(state) { UpdateDialog(state, "1.1.0", busyDownloading = false, UpdateActions()) }
        compose.onNodeWithText("40% · 5.4 م.ب من 13 م.ب · 2.1 م.ب/ث").assertIsDisplayed()
        captureScreenRoboImage("build/screens/update-progress.png")
    }

    @Test
    fun `the settings say which version is installed`() {
        show(UpdateState(step = Step.CURRENT))
        compose.onNodeWithText("${BuildConfig.VERSION_NAME}، وهو الأحدث").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("الإصدار 2026.12.12").performScrollTo().assertIsDisplayed()
    }
}
