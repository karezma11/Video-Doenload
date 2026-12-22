package app.videohook

import app.videohook.engine.YouTubeChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class YouTubeChannelTest {
    @Test
    fun `reads the name`() {
        assertEquals("Rick Astley", YouTubeChannel.name("""{"title":"Never","author_name":"Rick Astley","type":"video"}"""))
        assertNull(YouTubeChannel.name("""{"title":"Never"}"""))
        assertNull(YouTubeChannel.name("Unauthorized"))
    }
}
