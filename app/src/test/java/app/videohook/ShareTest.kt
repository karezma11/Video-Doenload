package app.videohook

import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.videohook.data.Choices
import app.videohook.engine.Format
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/** Shares a link into the app the way TikTok does. Also writes pictures to app/build/screens. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "ar-w400dp-h860dp-xhdpi")
class ShareTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<HookApp>()
    private val link = "https://www.tiktok.com/@name/video/6742501081818877190"

    private fun shareIntent(text: String) = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, text).setPackage(app.packageName)

    private fun share(text: String): ActivityScenario<ShareActivity> =
        ActivityScenario.launch(shareIntent(text).setClass(app, ShareActivity::class.java))

    @Test
    fun `only the small window takes shared links`() {
        val targets = app.packageManager.queryIntentActivities(shareIntent(link), PackageManager.MATCH_DEFAULT_ONLY)
        assertEquals(listOf(ShareActivity::class.java.name), targets.map { it.activityInfo.name })
    }

    @Test
    fun `one tap adds the download and closes`() {
        app.settings.change(Choices(format = Format.VIDEO_720))
        val scenario = share("شوف الفيديو ده $link عجبني")
        compose.onNodeWithText("tiktok.com").assertIsDisplayed()
        captureScreenRoboImage("build/screens/share.png")
        compose.onNodeWithText("MP3").performTouchInput { doubleClick() }
        compose.waitForIdle()

        val added = app.store.items.value.single()
        assertEquals(link, added.url)
        assertEquals(Format.AUDIO_MP3, added.format)
        assertEquals(Format.VIDEO_720, app.settings.choices.value.format)
        assertEquals(DownloadService::class.java.name, shadowOf(app).nextStartedService.component?.className)
        assertEquals("بدأ التنزيل في الخلفية", ShadowToast.getTextOfLatestToast())
        scenario.onActivity { assertTrue(it.isFinishing) }
    }

    @Test
    fun `a second link says that it waits`() {
        app.settings.change(Choices(atOnce = 1))
        app.download(listOf(Wanted("https://youtu.be/1")), Format.VIDEO_BEST)
        share(link)
        compose.onNodeWithText("720p").performClick()
        compose.waitForIdle()
        assertEquals(2, app.store.items.value.size)
        assertEquals("أُضيف إلى القائمة، وسيبدأ بعد انتهاء التنزيلات الحالية.", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `text without a link closes at once`() {
        val scenario = share("hello")
        assertEquals("لا يحتوي النص المشارَك على رابط.", ShadowToast.getTextOfLatestToast())
        assertEquals(Lifecycle.State.DESTROYED, scenario.state)
        assertTrue(app.store.items.value.isEmpty())
    }

    @Test
    fun `play opens the player with the same link`() {
        val scenario = share(link)
        compose.onNodeWithText("تشغيل").performClick()
        val started = shadowOf(app).nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component?.className)
        assertEquals(link, started.getStringExtra("url"))
        scenario.onActivity { assertTrue(it.isFinishing) }
        assertTrue(app.store.items.value.isEmpty())
    }

    @Test
    @Config(sdk = [34])
    fun `new Android asks for notifications first, and downloads after the answer`() {
        share(link).onActivity { activity ->
            compose.onNodeWithText("1080p").performClick()
            assertTrue(app.store.items.value.isEmpty())
            val asked = shadowOf(activity).lastRequestedPermission
            assertEquals(listOf("android.permission.POST_NOTIFICATIONS"), asked.requestedPermissions.toList())
            @Suppress("DEPRECATION")
            activity.onRequestPermissionsResult(
                asked.requestCode, asked.requestedPermissions, intArrayOf(PackageManager.PERMISSION_DENIED),
            )
        }
        compose.waitForIdle()
        assertEquals(Format.VIDEO_1080, app.store.items.value.single().format)
    }

    @Test
    @Config(qualifiers = "+night")
    fun `dark theme`() {
        share(link)
        compose.onNodeWithText("tiktok.com").assertIsDisplayed()
        captureScreenRoboImage("build/screens/share-dark.png")
    }

    @Test
    @Config(qualifiers = "+en-w800dp-h360dp-land-xhdpi")
    fun `every quality is reachable on a phone held sideways`() {
        share(link)
        compose.onNodeWithText("tiktok.com").assertIsDisplayed()
        captureScreenRoboImage("build/screens/share-land-en.png")
        compose.onNodeWithText("M4A").performScrollTo().assertIsDisplayed()
    }
}
