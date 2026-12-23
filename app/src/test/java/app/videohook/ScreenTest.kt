package app.videohook

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.espresso.IdlingPolicies
import app.videohook.player.NowPlaying
import app.videohook.ui.HookTheme
import app.videohook.ui.Page
import app.videohook.ui.Pages
import app.videohook.ui.PlayerActions
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Shows screens, and writes pictures of them to app/build/screens. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "ar-w400dp-h860dp-xhdpi")
abstract class ScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    /** A screen that never comes to rest should fail soon. */
    @Before
    fun hurry() = IdlingPolicies.setMasterPolicyTimeout(5, TimeUnit.SECONDS)

    protected fun picture(name: String, top: Int, bottom: Int): String {
        val bitmap = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, 360f, top, bottom, Shader.TileMode.CLAMP) })
        val file = File(folder.root, "$name.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return Uri.fromFile(file).toString()
    }

    protected val sea by lazy { picture("sea", 0xFF6E8FA3.toInt(), 0xFFE3B58F.toInt()) }
    protected val night by lazy { picture("night", 0xFF2A3A4A.toInt(), 0xFF4A6076.toInt()) }

    protected fun show(page: Page, dark: Boolean = false, now: NowPlaying? = null, player: PlayerActions = PlayerActions(), content: @Composable (PaddingValues) -> Unit) {
        compose.setContent { HookTheme(dark) { Pages(page, {}, { now }, player) { _, padding -> content(padding) } } }
        compose.waitForIdle()
        // Pictures load on another thread.
        Thread.sleep(300)
        compose.waitForIdle()
    }

    protected fun capture(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage("build/screens/$name.png")
    }
}
