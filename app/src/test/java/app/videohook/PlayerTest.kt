package app.videohook

import app.videohook.data.DownloadItem
import app.videohook.data.SavedFile
import app.videohook.data.Status
import app.videohook.data.Thumbs
import app.videohook.engine.Format
import app.videohook.engine.MediaInfo
import app.videohook.player.PlaybackService
import app.videohook.player.Track
import androidx.test.core.app.ApplicationProvider
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PlayerTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `a page keeps its whole address on the way to the player`() {
        val page = "https://www.youtube.com/watch?v=1&list=a b#ص"
        val item = Track.of(MediaInfo(page, "عنوان", author = "القناة")).toMediaItem()
        assertEquals(page, Track.page(item))
        assertEquals("عنوان", item.mediaMetadata.title)
        assertEquals("القناة", item.mediaMetadata.artist)
    }

    @Test
    fun `every file of a post is its own track`() {
        val item = DownloadItem(
            "7", "https://www.instagram.com/p/1", Format.VIDEO_BEST, Status.DONE, title = "t",
            files = listOf(SavedFile("content://a", "video/mp4"), SavedFile("content://b", "video/mp4")),
        )
        val tracks = Track.of(item, Thumbs(folder.newFolder()))
        assertEquals(listOf("7/0", "7/1"), tracks.map { it.id })
        assertEquals(listOf("content://a", "content://b"), tracks.map { it.toMediaItem().requestMetadata.mediaUri.toString() })
        assertNull(Track.page(tracks[0].toMediaItem()))
    }

    @Test
    fun `the player's service can be found by the app and by cars`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        for (action in listOf("androidx.media3.session.MediaSessionService", "androidx.media3.session.MediaLibraryService", "android.media.browse.MediaBrowserService")) {
            val found = app.packageManager.queryIntentServices(Intent(action).setPackage(app.packageName), 0)
            assertEquals(PlaybackService::class.java.name, found.single().serviceInfo.name)
            assertEquals(true, found.single().serviceInfo.exported)
        }
    }
}
