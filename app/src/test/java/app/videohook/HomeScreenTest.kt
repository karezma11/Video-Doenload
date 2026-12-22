package app.videohook

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import app.videohook.data.DownloadItem
import app.videohook.data.SavedFile
import app.videohook.data.Status
import app.videohook.engine.EngineStatus
import app.videohook.engine.Failure
import app.videohook.engine.Format
import app.videohook.ui.HomeActions
import app.videohook.ui.HomeScreen
import app.videohook.ui.HookTheme
import app.videohook.update.UpdateState
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Also writes pictures of the screen to app/build/screens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "ar-w400dp-h860dp-xhdpi")
class HomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val engine = EngineStatus(version = "2026.12.12")
    private val link = "https://www.tiktok.com/@name/video/6742501081818877190"

    private val items = listOf(
        DownloadItem("1", link, Format.VIDEO_720, Status.RUNNING, title = "أجمل لحظات الشروق على البحر", progress = 0.62f, bytesPerSecond = 3_400_000, etaSeconds = 8),
        DownloadItem("2", "https://youtu.be/1", Format.AUDIO_MP3, Status.QUEUED),
        DownloadItem("3", "https://www.instagram.com/reel/1/", Format.VIDEO_BEST, Status.DONE, title = "Video by someone", files = listOf(SavedFile("content://a", "video/mp4"))),
        DownloadItem("4", "https://vimeo.com/22439234", Format.VIDEO_1080, Status.FAILED, failure = Failure.LOGIN, failureDetail = "[vimeo] 22439234: The web client only works when logged-in."),
        DownloadItem("5", "https://example.org/v/1", Format.VIDEO_BEST, Status.FAILED, failure = Failure.UNKNOWN, failureDetail = "[example] 1: Something new"),
    )

    private fun show(
        link: String = "", format: Format = Format.VIDEO_BEST, items: List<DownloadItem> = emptyList(),
        dark: Boolean = false, update: UpdateState = UpdateState(), actions: HomeActions = HomeActions(),
    ) = compose.setContent { HookTheme(dark) { HomeScreen(link, format, items, engine, update, actions) } }

    private fun capture(name: String) = compose.onRoot().captureRoboImage("build/screens/$name.png")

    @Test
    fun `empty list explains how to start`() {
        show()
        compose.onNodeWithText("لا توجد تنزيلات بعد").assertIsDisplayed()
        compose.onNodeWithText("تنزيل").assertIsNotEnabled()
        capture("empty")
    }

    @Test
    fun `list shows every state`() {
        show(link = link, format = Format.VIDEO_720, items = items)
        compose.onNodeWithText("62%", substring = true).assertIsDisplayed()
        capture("list")
    }

    @Test
    @Config(qualifiers = "+h1400dp")
    fun `technical detail shows only when the reason is unknown`() {
        show(items = items)
        compose.onNodeWithText("The web client", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Something new", substring = true).assertIsDisplayed()
    }

    @Test
    fun `list in dark theme`() {
        show(format = Format.AUDIO_MP3, items = items, dark = true)
        capture("list-dark")
    }

    @Test
    @Config(qualifiers = "+en-w400dp-h960dp-xhdpi")
    fun `list in English`() {
        show(link = link, items = items)
        compose.onNodeWithText("The site wants a login, or the post is private.").assertIsDisplayed()
        capture("list-en")
    }

    @Test
    fun `download sends the link that was found`() {
        var sent: String? = null
        show(link = "شوف $link", actions = HomeActions(onDownload = { sent = it }))
        compose.onNodeWithText("تنزيل").performClick()
        assertEquals(link, sent)
    }

    @Test
    fun `text without a link is refused`() {
        var sent: String? = null
        show(link = "hello", actions = HomeActions(onDownload = { sent = it }))
        compose.onNodeWithText("تنزيل").performClick()
        compose.onNodeWithText("لا يوجد رابط هنا.").assertIsDisplayed()
        assertEquals(null, sent)
    }

    @Test
    fun `cancel stops the running item`() {
        var canceled: String? = null
        show(items = items.take(1), actions = HomeActions(onCancel = { canceled = it }))
        compose.onNodeWithContentDescription("إلغاء").performClick()
        assertEquals("1", canceled)
    }
}
