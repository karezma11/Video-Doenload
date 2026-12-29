package app.videohook

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.videohook.data.Recording
import app.videohook.data.Song
import app.videohook.data.Transcript
import app.videohook.player.PlaybackService
import app.videohook.speech.Heard
import app.videohook.speech.Scribe
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The texts of recordings in the whole app, without anything that hears them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-w400dp-h860dp-xhdpi")
class NotesFlowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<HookApp>()
    private val recordings = List(3) { Song(it + 1L, "Message ${it + 1}", "WhatsApp", seconds = 30, recording = Recording.WHATSAPP) }
    private val tracks = recordings.map { it.track }

    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TITLE).toString() to extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    @Test
    fun `the notification says what is being written, and how many are left`() {
        fun texts(state: Writing, model: Scribe.Model = Scribe.Model.Ready) = Notifications.writing(app, state, model).text()
        assertEquals("تحويل الكلام إلى نص" to "Message 1", texts(Writing(active = true, now = tracks[0])))
        assertEquals("تحويل الكلام إلى نص" to "المتبقي: 3 تسجيلات", texts(Writing(active = true, now = tracks[0], waiting = tracks.drop(1))))
        val coming = Notifications.writing(app, Writing(active = true, waiting = tracks.drop(1)), Scribe.Model.Coming(0.5f))
        assertEquals("تنزيل ما يلزم للتعرّف على الكلام" to "243 م.ب من 487 م.ب", coming.text())
        assertEquals(50, coming.extras.getInt(Notification.EXTRA_PROGRESS))
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val shown = shadowOf(app.getSystemService(NotificationManager::class.java))
        Notifications.showWritten(app, 12)
        assertEquals("اكتمل تحويل الكلام إلى نص" to "12 تسجيلًا", shown.allNotifications.single().text())
        Notifications.showWritingPaused(app, 2)
        assertTrue(shown.allNotifications.single().text().second, "المتبقي: تسجيلان" in shown.allNotifications.single().text().second)
    }

    @Test
    fun `the service ends when there is nothing to write`() {
        val service = Robolectric.buildService(WritingService::class.java, Intent(app, WritingService::class.java)).create().startCommand(0, 1)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        service.destroy()
    }

    @Test
    fun `the service stays while the model is downloaded, also when no recording waits for it`() {
        // Nothing is really downloaded here.
        @Suppress("UNCHECKED_CAST")
        val model = Scribe::class.java.getDeclaredField("_model").apply { isAccessible = true }.get(app.scribe) as MutableStateFlow<Scribe.Model>
        val looper = shadowOf(Looper.getMainLooper())
        model.value = Scribe.Model.Coming(0.1f)
        val service = Robolectric.buildService(WritingService::class.java, Intent(app, WritingService::class.java)).create().startCommand(0, 1)
        looper.idleFor(5, TimeUnit.SECONDS)
        assertFalse(shadowOf(service.get()).isStoppedBySelf)
        assertEquals(Notifications.WRITING_ID, shadowOf(service.get()).lastForegroundNotificationId)
        // Someone asks for a recording meanwhile, and the download fails.
        app.writer.write(listOf(tracks[0]))
        assertTrue(app.writer.state.value.active)
        model.value = Scribe.Model.Failed
        looper.idleFor(1, TimeUnit.SECONDS)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        assertEquals(1, app.writer.state.value.left)
        service.destroy()

        // The button in the notification.
        model.value = Scribe.Model.Coming(0.1f)
        val next = Robolectric.buildService(WritingService::class.java, Intent(app, WritingService::class.java).setAction(WritingService.ACTION_STOP)).create().startCommand(0, 1)
        assertEquals(Writing(), app.writer.state.value)
        next.destroy()
    }

    @Test
    fun `a recording is read from its menu, and gone with it`() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_AUDIO)
        // Nothing plays here.
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        val sounds = Robolectric.buildContentProvider(RecordingsTest.Sounds::class.java).create(MediaStore.AUTHORITY).get()
        sounds.rows += mapOf(
            MediaStore.Audio.Media._ID to 1L, MediaStore.Audio.Media.TITLE to "Lecture", MediaStore.Audio.Media.ARTIST to "<unknown>", MediaStore.Audio.Media.ALBUM to "x",
            MediaStore.Audio.Media.ALBUM_ID to 1L, MediaStore.Audio.Media.DURATION to 34_000L, MediaStore.Audio.Media.DATE_ADDED to 1_798_000_000L,
            MediaStore.Audio.Media.DATE_MODIFIED to 1_798_000_000L, MediaStore.Audio.Media.DATA to "/storage/emulated/0/Recordings/Lecture.m4a",
        )
        ActivityScenario.launch<MainActivity>(MainActivity.textIntent(app, null))
        compose.onNodeWithText("التسجيلات").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Lecture").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("المزيد").performClick()
        compose.onNodeWithText("قراءة كنص").performClick()
        compose.waitUntil(5_000) { app.writer.state.value.waiting.isNotEmpty() }
        val track = app.writer.state.value.waiting.single()
        assertEquals("Lecture", track.title)

        app.writer.stop()
        compose.onNodeWithText("لم يُكتب نص هذا التسجيل بعد.").assertIsDisplayed()
        app.texts.keep(Transcript(track, listOf(Heard("hello", 0, 500), Heard("there", 500, 900))))
        compose.onNodeWithText("hello there").assertIsDisplayed()
        compose.onNodeWithContentDescription("نسخ النص").performClick()
        assertEquals("hello there", app.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text)
        compose.onNodeWithContentDescription("رجوع").performClick()
        compose.onNodeWithContentDescription("له نص مكتوب").assertIsDisplayed()
        app.correct { null }
        compose.onNodeWithContentDescription("له نص مكتوب").assertDoesNotExist()
        assertEquals(emptyMap<String, Transcript>(), app.texts.all.value)
    }
}
