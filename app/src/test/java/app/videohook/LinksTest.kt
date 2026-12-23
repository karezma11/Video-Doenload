package app.videohook

import app.videohook.engine.Links
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinksTest {
    @Test
    fun `finds the link inside shared text`() {
        assertEquals(
            "https://vm.tiktok.com/ZMabc123/",
            Links.firstUrl("شوف الفيديو ده https://vm.tiktok.com/ZMabc123/ على TikTok"),
        )
        assertEquals(
            "https://www.instagram.com/reel/Chunk8-jurw/?igsh=x%3D",
            Links.firstUrl("Look!\nhttps://www.instagram.com/reel/Chunk8-jurw/?igsh=x%3D"),
        )
    }

    @Test
    fun `drops punctuation around the link`() {
        assertEquals("https://youtu.be/jNQXAC9IVRw", Links.firstUrl("(https://youtu.be/jNQXAC9IVRw)."))
        assertEquals("https://x.com/a/status/1", Links.firstUrl("https://x.com/a/status/1، جميل"))
    }

    @Test
    fun `accepts an address without https`() {
        assertEquals("https://youtu.be/jNQXAC9IVRw", Links.firstUrl(" youtu.be/jNQXAC9IVRw "))
    }

    @Test
    fun `rejects text without a link`() {
        assertNull(Links.firstUrl("no link here"))
        assertNull(Links.firstUrl("and/or"))
        assertNull(Links.firstUrl(""))
        assertNull(Links.firstUrl(null))
    }

    @Test
    fun `recognizes YouTube only by its own addresses`() {
        assertTrue(Links.isYouTube("https://youtu.be/1"))
        assertTrue(Links.isYouTube("https://music.youtube.com/watch?v=1"))
        assertTrue(Links.isYouTube("https://m.youtube.com/shorts/1"))
        assertFalse(Links.isYouTube("https://notyoutube.com/watch?v=1"))
        assertFalse(Links.isYouTube("https://x.com/a/status/1?u=youtube.com"))
    }

    @Test
    fun `names the site`() {
        assertEquals("youtube.com", Links.site("https://www.youtube.com/watch?v=1"))
        assertEquals("facebook.com", Links.site("https://m.facebook.com/watch/?v=1"))
    }

    @Test
    fun `knows a YouTube video by its name, however it is linked`() {
        listOf(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ", "https://youtu.be/dQw4w9WgXcQ?si=abc", "https://m.youtube.com/watch?app=desktop&v=dQw4w9WgXcQ&t=1",
            "https://www.youtube.com/shorts/dQw4w9WgXcQ", "https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=RD", "https://www.youtube.com/live/dQw4w9WgXcQ",
        ).forEach { assertEquals(it, "dQw4w9WgXcQ", Links.videoId(it)) }
        listOf("https://vimeo.com/watch?v=dQw4w9WgXcQ", "https://www.youtube.com/@channel", "https://youtu.be/short").forEach { assertNull(it, Links.videoId(it)) }
    }

    @Test
    fun `knows playlists, except the endless and the private ones`() {
        val address = "https://www.youtube.com/playlist?list=PLabc-1_2"
        listOf("https://youtube.com/playlist?list=PLabc-1_2&si=x", "https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PLabc-1_2&index=3").forEach { assertEquals(it, address, Links.playlist(it)) }
        listOf(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=RDdQw4w9WgXcQ", "https://www.youtube.com/playlist?list=WL",
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ", "https://example.com/playlist?list=PLabc",
        ).forEach { assertNull(it, Links.playlist(it)) }
    }
}
