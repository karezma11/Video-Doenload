package app.videohook

import app.videohook.engine.Format
import app.videohook.engine.Effort
import app.videohook.engine.YtDlpArgs
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YtDlpArgsTest {
    private val folder = File("/work/1")

    private fun List<String>.valueOf(option: String) = this[indexOf(option) + 1]

    @Test
    fun `video quality limits the resolution`() {
        assertEquals("res:720,vcodec:h264,acodec:aac", YtDlpArgs.build(Format.VIDEO_720, folder).valueOf("-S"))
        assertEquals("res,vcodec:h264,acodec:aac", YtDlpArgs.build(Format.VIDEO_BEST, folder).valueOf("-S"))
    }

    @Test
    fun `audio is extracted in the chosen format`() {
        val args = YtDlpArgs.build(Format.AUDIO_MP3, folder)
        assertTrue("--extract-audio" in args)
        assertEquals("mp3", args.valueOf("--audio-format"))
        assertFalse("--merge-output-format" in args)
    }

    @Test
    fun `files go to the given folder`() {
        assertTrue(YtDlpArgs.build(Format.VIDEO_BEST, folder).valueOf("-o").startsWith("/work/1/"))
    }

    @Test
    fun `the quick YouTube path is opt-in`() {
        assertFalse("--extractor-args" in YtDlpArgs.build(Format.VIDEO_BEST, folder))
        assertEquals(
            "youtube:player_skip=js",
            YtDlpArgs.build(Format.VIDEO_BEST, folder, Effort.LESS).valueOf("--extractor-args"),
        )
    }

    @Test
    fun `a preview fails with the reason the site gave`() {
        // With this flag a refused video looks like a page without any, and the full attempt never runs.
        assertFalse("--ignore-no-formats-error" in YtDlpArgs.info())
        assertFalse("--ignore-no-formats-error" in YtDlpArgs.info(Effort.LESS))
    }

    @Test
    fun `asking for subtitles never saves a file`() {
        val args = YtDlpArgs.captions(listOf("ar", "en"))
        assertTrue("--write-subs" in args)
        assertFalse("--no-simulate" in args)
        assertEquals(3, args.count { it == "--print" })
    }

    @Test
    fun `a list only gets as long as it was asked to`() {
        assertEquals("1:200", YtDlpArgs.list(YtDlpArgs.MOST_LISTED).valueOf("--playlist-items"))
        assertEquals("1:25", YtDlpArgs.list().valueOf("--playlist-items"))
    }
}
