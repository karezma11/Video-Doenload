package app.videohook

import app.videohook.engine.Format
import app.videohook.engine.InfoParser
import app.videohook.engine.YtDlpArgs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** On Robolectric because the plain unit test classpath has no JSON. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class InfoParserTest {
    private val url = "https://youtu.be/1"

    private fun output(about: String, parts: String = "[]", formats: String = "[]") =
        "WARNING: something\n[hook-info]$about\n[hook-parts]$parts\n[hook-formats]$formats\n"

    private val formats = """[
        {"width":1920,"height":1080,"filesize":80000000,"vcodec":"vp9","acodec":"none","ext":"webm"},
        {"width":1920,"height":1080,"filesize":70000000,"vcodec":"avc1.64","acodec":"none","ext":"mp4"},
        {"width":1280,"height":720,"filesize_approx":30000000,"vcodec":"avc1.4d","acodec":"none","ext":"mp4"},
        {"width":640,"height":360,"filesize":9000000,"vcodec":"avc1.42","acodec":"mp4a.40.2","ext":"mp4"},
        {"filesize":5000000,"vcodec":"none","acodec":"opus","ext":"webm"},
        {"filesize":4000000,"vcodec":"none","acodec":"mp4a.40.2","ext":"m4a"}
    ]""".replace("\n", "")

    @Test
    fun `reads title, length, picture and separate picture and sound`() {
        val info = InfoParser.info(
            url,
            output(
                """{"title":"عنوان","duration":61.7,"thumbnail":"https://i.example/1.jpg","uploader":"القناة","live_status":"not_live"}""",
                """[{"url":"https://a.example/v","protocol":"https","http_headers":{"User-Agent":"UA"}},{"url":"https://a.example/s","protocol":"https"}]""",
                formats,
            ),
        )!!
        assertEquals("عنوان", info.title)
        assertEquals(61, info.seconds)
        assertEquals("القناة", info.author)
        assertEquals("https://i.example/1.jpg", info.picture)
        assertEquals("https://a.example/v", info.stream?.main?.url)
        assertEquals(mapOf("User-Agent" to "UA"), info.stream?.main?.headers)
        assertEquals("https://a.example/s", info.stream?.sound?.url)
    }

    @Test
    fun `offers only resolutions the video has, with the size of picture and sound together`() {
        val qualities = InfoParser.info(url, output("""{"title":"t","duration":100}""", formats = formats))!!.qualities
        assertEquals(
            listOf(Format.VIDEO_BEST, Format.VIDEO_720, Format.VIDEO_480, Format.AUDIO_MP3, Format.AUDIO_M4A),
            qualities.map { it.format },
        )
        assertEquals(listOf(1080, 720, 360, null, null), qualities.map { it.height })
        // The 360p one already has its sound, and MP3 is a guess from the length.
        assertEquals(listOf<Long?>(74_000_000, 34_000_000, 9_000_000, 2_875_000, 4_000_000), qualities.map { it.bytes })
    }

    @Test
    fun `an upright video counts by its short side`() {
        val upright = """[{"width":1080,"height":1920,"vcodec":"h264","acodec":"aac","ext":"mp4"}]"""
        val qualities = InfoParser.info(url, output("""{"title":"t"}""", formats = upright))!!.qualities
        assertEquals(1080, qualities.first().height)
        assertEquals(listOf(Format.VIDEO_BEST, Format.AUDIO_MP3, Format.AUDIO_M4A), qualities.map { it.format })
        assertNull(qualities.first().bytes)
    }

    @Test
    fun `one file is streamed with its cookies`() {
        val about = """{"title":"t","url":"https://v.example/1.m3u8","protocol":"m3u8_native",
            "http_headers":{"Referer":"https://www.tiktok.com/"},
            "cookies":"tt=\"a b\"; Domain=.example; Path=/; Secure; Expires=1; id=7; Domain=.example; Path=/"}""".replace("\n", "")
        val part = InfoParser.info(url, output(about))!!.stream!!.main
        assertTrue(part.hls)
        assertEquals(mapOf("Referer" to "https://www.tiktok.com/", "Cookie" to "tt=\"a b\"; id=7"), part.headers)
    }

    @Test
    fun `nothing to stream or download means there is no video`() {
        assertNull(InfoParser.info(url, output("""{"title":"a photo"}""")))
        assertNull(InfoParser.info(url, "ERROR: nothing"))
    }

    @Test
    fun `a kind of stream the player can't open can still be downloaded`() {
        val info = InfoParser.info(url, output("""{"title":"t","url":"https://a/x","protocol":"http_dash_segments"}""", formats = formats))!!
        assertNull(info.stream)
        assertEquals(5, info.qualities.size)
    }

    @Test
    fun `reads search results and skips broken lines`() {
        val results = InfoParser.results(
            """
            [hook-info]{"url":"https://www.youtube.com/watch?v=1","title":"One","duration":40619,"channel":"C","live_status":null,"thumbnails":[{"url":"https://i/big","width":720},{"url":"https://i/small","width":360}]}
            [hook-info]{broken
            [hook-info]{"url":"https://www.youtube.com/watch?v=2","title":"Two","duration":null,"channel":null,"live_status":"is_live","thumbnails":null}
            """.trimIndent(),
        )
        assertEquals(listOf("One", "Two"), results.map { it.title })
        assertEquals("https://i/small", results[0].picture)
        assertEquals(40619, results[0].seconds)
        assertTrue(results[1].live)
        assertNull(results[1].seconds)
    }

    @Test
    fun `a playlist leaves out what can't be played`() {
        fun line(id: String, length: String) = YtDlpArgs.INFO +
            """{"url":"https://www.youtube.com/watch?v=$id","title":"$id","duration":$length,"playlist_title":"Songs","playlist_count":182}"""
        val listing = InfoParser.listing(listOf(line("a", "235"), line("[Private video]", "null"), line("b", "12.0"), line("a", "235")).joinToString("\n"))!!
        assertEquals("Songs", listing.title)
        assertEquals(182, listing.count)
        assertEquals(listOf("a" to 235, "b" to 12), listing.videos.map { it.title to it.seconds })
        assertNull(InfoParser.listing(line("[Deleted video]", "null")))
        assertNull(InfoParser.listing(""))
    }
}
