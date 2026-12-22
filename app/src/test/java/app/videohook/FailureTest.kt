package app.videohook

import app.videohook.engine.Effort
import app.videohook.engine.Failure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The messages are ones yt-dlp really prints. */
class FailureTest {
    private fun check(expected: Failure, message: String) = assertEquals(message, expected, Failure.of(message))

    @Test
    fun `sorts yt-dlp errors into reasons`() {
        check(Failure.UNSUPPORTED, "WARNING: [generic] Falling back\nERROR: Unsupported URL: https://example.com/")
        check(Failure.LOGIN, "ERROR: [vimeo] 22439234: The web client only works when logged-in. Use --cookies")
        check(Failure.LOGIN, "ERROR: [Reddit] 6rrwyj: Account authentication is required. Use --cookies-from-browser")
        check(Failure.BLOCKED, "ERROR: [youtube] aqz: Sign in to confirm you’re not a bot. Use --cookies-from-browser")
        check(
            Failure.BROWSER_ONLY,
            "ERROR: [dailymotion] x5kesuj: The extractor is attempting impersonation, but none of these impersonate " +
                "targets are available: firefox. See  https://github.com/yt-dlp/yt-dlp#impersonation",
        )
        check(
            Failure.LOGIN,
            "WARNING: [vimeo] The extractor is attempting impersonation, but no impersonate target is available.\n" +
                "ERROR: [vimeo] 22439234: The web client only works when logged-in. Use --cookies",
        )
        check(Failure.NO_VIDEO, "ERROR: [twitter] 643: No video could be found in this tweet")
        check(Failure.UNAVAILABLE, "ERROR: [youtube] BaW: This video is unavailable")
        check(Failure.UNAVAILABLE, "ERROR: [x] 1: Unable to download webpage: HTTP Error 404: Not Found (caused by <HTTPError 404>)")
        check(Failure.BLOCKED, "ERROR: unable to download video data: HTTP Error 403: Forbidden")
        check(Failure.DRM, "ERROR: [site] 1: This video is DRM protected")
        check(
            Failure.NETWORK,
            "ERROR: [TikTok] 67: Unable to download webpage: [Errno 7] No address associated with hostname " +
                "(caused by TransportError('[Errno 7] No address associated with hostname'))",
        )
        check(Failure.NO_SPACE, "ERROR: unable to write data: [Errno 28] No space left on device")
        check(Failure.UNKNOWN, "")
    }

    @Test
    fun `detail is the last error without its prefix`() {
        assertEquals(
            "Unsupported URL: https://example.com/",
            Failure.detail("ERROR: first\nWARNING: x\nERROR: Unsupported URL: https://example.com/\n"),
        )
    }

    @Test
    fun `asks YouTube for more only when that can help`() {
        val bot = "WARNING: x\nERROR: [youtube] aqz: Sign in to confirm you’re not a bot. Use --cookies"
        assertTrue(Failure.isWorthMore(Effort.LEAST, bot))
        assertFalse(Failure.isWorthMore(Effort.LESS, bot))
        assertTrue(Failure.isWorthMore(Effort.LESS, "ERROR: unable to download video data: HTTP Error 403: Forbidden"))
        assertFalse(Failure.isWorthMore(Effort.LEAST, "ERROR: [youtube] aqz: Unable to download API page: timed out"))
    }
}
