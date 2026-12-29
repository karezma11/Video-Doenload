package app.videohook

import app.videohook.data.Tags
import app.videohook.data.Lyrics
import app.videohook.data.LyricsFinder
import app.videohook.data.LyricsLine
import app.videohook.data.OwnSubtitles
import app.videohook.data.SongNames
import app.videohook.data.Web
import app.videohook.engine.CaptionTrack
import app.videohook.engine.Captions
import app.videohook.engine.Cue
import app.videohook.player.Part
import app.videohook.player.Similar
import app.videohook.player.Sponsors
import app.videohook.player.Track
import app.videohook.engine.MediaInfo
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Lyrics, subtitles, and what else other services know about a video. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WordsTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** Android refuses a pattern with a loose brace, and the app ends. Java, which runs these tests, doesn't mind. */
    @Test
    fun `every pattern is one that Android understands`() {
        val pattern = Regex("""Regex\(\s*"{3}(.*?)"{3}""", RegexOption.DOT_MATCHES_ALL)
        val fine = listOf("""\\p\{\w+\}|\\.""", """\[[^\]]*\]""", """\{\d+(,\d*)?\}""").map(::Regex)
        val found = File("src/main/java").walk().filter { it.extension == "kt" }.flatMap { pattern.findAll(it.readText()) }.map { it.groupValues[1] }.toList()
        assertTrue(found.size > 10)
        assertEquals(emptyList<String>(), found.filter { text -> fine.fold(text) { rest, part -> rest.replace(part, "") }.any { it in "{}" } })
    }

    @Test
    fun `reads timed lyrics`() {
        val lyrics = Lyrics.timed("[ar: Someone]\n[00:12.5] First\n[00:15.25][01:10.00] <00:15.30>Again\n[00:20.00]\n[00:21.00]\nno time\n[00:30.123] Last")
        assertEquals(
            listOf(LyricsLine(12_500, "First"), LyricsLine(15_250, "Again"), LyricsLine(20_000, ""), LyricsLine(30_123, "Last"), LyricsLine(70_000, "Again")),
            lyrics.lines,
        )
        assertTrue(lyrics.isTimed)
        assertEquals(-1, lyrics.at(5_000))
        assertEquals(1, lyrics.at(16_000))
        assertEquals(4, lyrics.at(99_000))
        assertFalse(Lyrics.plain("a\n\n\nb").isTimed)
        assertEquals(listOf("a", "", "b"), Lyrics.plain("a\n\n\nb\n").lines.map { it.text })
    }

    @Test
    fun `finds the name of the song in a title`() {
        assertEquals("Amr Diab Tamally Maak", SongNames.questions("Amr Diab - Tamally Maak (Official Video) [HD]", "Amr Diab").first())
        assertEquals("عمرو دياب تملي معاك", SongNames.questions("عمرو دياب - تملي معاك | فيديو كليب", "Rotana").let { it[1] })
        assertEquals("Blue Morning The Quiet Hours", SongNames.questions("Blue Morning", "The Quiet Hours - Topic").first())
        assertTrue(SongNames.fits("تملّي معاك", "عمرو دياب - تملي معاك"))
        assertFalse(SongNames.fits("Another Day in Paradise", "Blue Morning"))
    }

    @Test
    fun `an Arabic song is recognized in Latin letters, and the other way around`() {
        assertTrue(SongNames.fits("Tamally maak", "تملي معاك عمرو دياب"))
        assertTrue(SongNames.fits("Saaban alaya", "عمرو دياب - صعبان عليا"))
        assertTrue(SongNames.fits("أهواك", "Abdel Halim Hafez - Ahwak ahwak kteer").not())
        assertTrue(SongNames.fits("نور العين", "Amr Diab - Nour El Ein"))
        assertFalse(SongNames.fits("El alem alla", "تملي معاك عمرو دياب"))
        assertFalse(SongNames.fits("Kalby ekhtarak", "تملي معاك عمرو دياب"))
        val album = """[{"trackName":"El alem alla","artistName":"عمرو دياب","duration":247,"plainLyrics":"other"},
            {"trackName":"Tamally maak","artistName":"عمرو دياب","duration":272,"syncedLyrics":"[00:01.00] far"},
            {"trackName":"Tamally maak","artistName":"عمرو دياب","duration":269,"syncedLyrics":"[00:01.00] near"}]"""
        assertEquals("near", LyricsFinder.choose(album, "تملي معاك عمرو دياب", 268)!!.lines.single().text)
    }

    @Test
    fun `asks for lyrics once, and prefers timed ones of the same length`() = runBlocking {
        val asked = mutableListOf<String>()
        val answer = """[
            {"trackName":"Something Else","artistName":"The Quiet Hours","duration":200,"syncedLyrics":"[00:01.00] wrong","plainLyrics":"wrong"},
            {"trackName":"Blue Morning","artistName":"The Quiet Hours","duration":260,"syncedLyrics":"[00:01.00] too long","plainLyrics":"long"},
            {"trackName":"Blue Morning","artistName":"The Quiet Hours","duration":202,"syncedLyrics":"[00:01.00] right","plainLyrics":"plain"}]"""
        val finder = LyricsFinder(folder.root) { asked += URLDecoder.decode(it, "UTF-8"); if ("Blue" in it) answer else "[]" }
        val track = Track("1", "content://1", false, "Blue Morning", "The Quiet Hours", seconds = 200)
        assertEquals("right", finder.of(track)!!.lines.single().text)
        assertEquals("right", finder.of(track)!!.lines.single().text)
        assertEquals(listOf("https://lrclib.net/api/search?q=Blue Morning The Quiet Hours"), asked)
        assertEquals("plain", LyricsFinder.choose(answer, "Blue Morning The Quiet Hours", 230)!!.lines.single().text)
        // The same name, but somebody else sings it and it has another length.
        assertNull(LyricsFinder.choose(answer, "Blue Morning Nobody", 230))

        val unknown = Track("2", "content://2", false, "Slow Train", "Nobody", seconds = 200)
        assertNull(finder.of(unknown))
        val before = asked.size
        assertNull(finder.of(unknown))
        assertEquals(before, asked.size)
        try {
            LyricsFinder(folder.newFolder()) { throw IOException("offline") }.of(track)
            assertTrue("should fail", false)
        } catch (_: IOException) {
        }
    }

    @Test
    fun `reads every kind of subtitles`() {
        val vtt = "WEBVTT\n\n1\n00:01.000 --> 00:03.000 align:start\n<c>Hello</c> &amp; welcome\nto the sea\n\n00:00:02.500 --> 00:00:04.000\nNext\n"
        assertEquals(listOf(Cue(1_000, 2_500, "Hello & welcome\nto the sea"), Cue(2_500, 4_000, "Next")), Captions.read(vtt))
        val srt = "1\n00:00:01,000 --> 00:00:02,000\n{\\an8}مرحبًا\n\n2\n01:00:00,000 --> 01:00:01,000\nBye"
        assertEquals(listOf(Cue(1_000, 2_000, "مرحبًا"), Cue(3_600_000, 3_601_000, "Bye")), Captions.read(srt))
        val youtube = """<?xml version="1.0"?><transcript><text start="1.5" dur="2">It&amp;#39;s</text><text start="9">late &amp;#128075;</text></transcript>"""
        assertEquals(listOf(Cue(1_500, 3_500, "It's"), Cue(9_000, 12_000, "late 👋")), Captions.read(youtube))
        val cues = Captions.read(srt)
        assertNull(Captions.at(cues, 500))
        assertEquals("مرحبًا", Captions.at(cues, 1_500))
        assertNull(Captions.at(cues, 2_000))
        assertEquals("Bye", Captions.at(cues, 3_600_500))
        assertNull(Captions.at(emptyList(), 5))
    }

    @Test
    fun `written subtitles come before made ones, and known languages before others`() {
        fun form(address: String) = """[{"ext":"json3","url":"https://a/json"},{"ext":"vtt","url":"$address"}]"""
        val output = """
            VHCAPTIONS{"fr":${form("https://a/fr")},"en-GB":${form("https://a/en")},"live_chat":[{"ext":"json","url":"https://a/chat"}]}
            VHMACHINEar ${form("https://a/ar")}
            VHMACHINEen ${form("https://a/en-auto")}
        """.trimIndent().replace("VHCAPTIONS", app.videohook.engine.YtDlpArgs.CAPTIONS).replace("VHMACHINE", app.videohook.engine.YtDlpArgs.MACHINE_CAPTIONS)
        assertEquals(
            listOf(CaptionTrack("ar", true, "https://a/ar"), CaptionTrack("en-GB", false, "https://a/en"), CaptionTrack("fr", false, "https://a/fr")),
            Captions.tracks(output, listOf("ar", "en")),
        )
        assertEquals(emptyList<CaptionTrack>(), Captions.tracks("nothing", listOf("ar")))
        assertEquals(listOf("https://a/x/1.vtt", "https://b/2.vtt"), Captions.pieces("https://a/x/list.m3u8", "#EXTM3U\n1.vtt\n#EXTINF\nhttps://b/2.vtt\n"))
    }

    private fun <T> eventually(expected: T, actual: () -> T) {
        val end = System.currentTimeMillis() + 5_000
        while (actual() != expected && System.currentTimeMillis() < end) Thread.sleep(10)
        assertEquals(expected, actual())
    }

    private fun video(name: String) = Track(name, "https://a/$name", true, name, "")

    @Test
    fun `a chosen language goes on with the next video`() {
        val asked = mutableListOf<String>()
        val ar = CaptionTrack("ar", false, "https://a/ar")
        var broken = false
        val subtitles = Subtitles(
            CoroutineScope(Job() + Dispatchers.Unconfined),
            ask = { asked += it; listOf(ar, CaptionTrack("en", true, "https://a/en")) },
            read = { if (broken) throw IOException("x") else "1\n00:00:01,000 --> 00:00:02,000\n$it" },
            own = OwnSubtitles(folder.root),
        )
        subtitles.follow(video("one"), "one")
        Thread.sleep(100)
        assertEquals(emptyList<String>(), asked)
        subtitles.look()
        assertEquals(2, subtitles.state.value.tracks!!.size)
        assertNull(subtitles.state.value.chosen)
        subtitles.choose(ar)
        assertEquals("https://a/ar", subtitles.state.value.cues.single().text)
        subtitles.follow(video("two"), "two")
        eventually(listOf("one", "two")) { asked }
        eventually(ar) { subtitles.state.value.chosen }
        broken = true
        subtitles.choose(ar)
        assertTrue(subtitles.state.value.failed)
        assertNull(subtitles.state.value.chosen)
        subtitles.choose(null)
        assertFalse(subtitles.state.value.failed)
        subtitles.follow(null, null)
        assertEquals(Subtitles.State(), subtitles.state.value)
        assertEquals(2, asked.size)
    }

    @Test
    fun `a file with subtitles stays with its video, and so does its timing`() = runBlocking {
        fun subtitles(beside: Pair<String, ByteArray>? = null) =
            Subtitles(CoroutineScope(Job() + Dispatchers.Unconfined), ask = { emptyList() }, read = { "" }, own = OwnSubtitles(folder.root), beside = { beside })
        val film = Track("film", "content://film", false, "film", "")
        val text = "1\n00:00:01,000 --> 00:00:02,000\nصباح الخير".toByteArray(charset("windows-1256"))
        subtitles().run {
            follow(film, null)
            assertFalse(use(film, "holiday.srt", "no subtitles".toByteArray()))
            assertNull(state.value.file)
            assertTrue(use(film, "film.srt", text))
            assertEquals("صباح الخير", state.value.cues.single().text)
            delay(750)
        }
        eventually(750L) { OwnSubtitles(folder.root).of(film)?.delayMs }
        subtitles("other.srt" to text).run {
            follow(film, null)
            eventually("film.srt") { state.value.file }
            assertEquals(750L, state.value.delayMs)
            choose(null)
            assertEquals(emptyList<Cue>(), state.value.cues)
        }
        eventually(null) { OwnSubtitles(folder.root).of(film) }
        // What lies next to the video is found by itself.
        subtitles("other.srt" to text).run {
            follow(film, null)
            eventually("other.srt") { state.value.file }
        }
    }

    @Test
    fun `reads the subtitles that fans draw`() {
        val script = """
            [Script Info]
            Title: x
            [V4+ Styles]
            Format: Name, Fontname
            Style: Default,Arial
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Comment: 0,0:00:00.00,0:00:09.00,Default,,0,0,0,,not shown
            Dialogue: 0,0:00:03.50,0:00:05.00,Default,,0,0,0,,{\\an8\\i1}Second, with a comma
            Dialogue: 0,0:00:01.25,0:00:02.00,Default,,0,0,0,,First\\Nin two lines
        """.trimIndent().replace("\\\\", "\\")
        assertEquals(listOf(Cue(1_250, 2_000, "First\nin two lines"), Cue(3_500, 5_000, "Second, with a comma")), Captions.read(script))
    }

    @Test
    fun `knows the ads of one video among those with a similar hash`() = runBlocking {
        val answer = """[{"videoID":"other","segments":[{"segment":[0,99],"actionType":"skip"}]},
            {"videoID":"mine","segments":[{"segment":[60.5,80],"actionType":"skip"},{"segment":[10,20.25],"actionType":"skip"},{"segment":[20.5,30],"actionType":"skip"},{"segment":[40,40.2],"actionType":"skip"},{"segment":[90,99],"actionType":"mute"}]}]"""
        assertEquals(listOf(Part(10_000, 30_000), Part(60_500, 80_000)), Sponsors.parse(answer, "mine"))
        assertEquals(emptyList<Part>(), Sponsors.parse(answer, "third"))
        var address = ""
        Sponsors { address = it; answer }.of("mine")
        assertTrue(address, "mine" !in address && "/skipSegments/" + Web.hash("mine").take(4) + "?" in address)
        assertEquals(emptyList<Part>(), Sponsors { throw Web.Refused(404) }.of("mine"))
    }

    @Test
    fun `goes on with similar songs that weren't there yet`() = runBlocking {
        fun video(id: String, seconds: Int? = 200, live: Boolean = false) = MediaInfo("https://www.youtube.com/watch?v=$id", id, seconds, live = live)
        val words = mutableListOf<String>()
        val similar = Similar(
            related = { listOf(video(it), video("bbbbbbbbbbb"), video("ccccccccccc"), video("ddddddddddd", 9_000), video("eeeeeeeeeee", live = true), video("fffffffffff")) },
            search = { words += it; listOf(video("aaaaaaaaaaa")) },
            source = { if (it.id == "7/0") "https://youtu.be/aaaaaaaaaaa" else null },
        )
        val saved = Track("7/0", "content://a", false, "t", "x")
        assertEquals(listOf("ccccccccccc", "fffffffffff"), similar.to(saved, setOf("bbbbbbbbbbb")).map { it.key })
        assertEquals(emptyList<String>(), words)
        val song = Track("song/1", "content://media/external/audio/media/1", false, "Blue Morning", "The Quiet Hours")
        assertTrue(similar.has(song))
        assertEquals(3, similar.to(song, emptySet()).size)
        assertEquals(listOf("Blue Morning The Quiet Hours"), words)
        assertFalse(similar.has(Track("9/0", "content://b", false, "t", "x")))
    }

    @Test
    fun `a file can move all of its lines, and can be from an old computer`() {
        assertEquals(listOf(4_500L, 9_500L), Lyrics.timed("[ar:x]\n[offset:+500]\n[00:05.00]a\n[00:10.00]b").lines.map { it.atMs })
        val words = "[00:05.00]يا ليل يا عين"
        assertEquals("يا ليل يا عين", Lyrics.of(words.toByteArray(java.nio.charset.Charset.forName("windows-1256")))!!.lines.single().text)
        assertEquals("يا ليل يا عين", Lyrics.of(words.toByteArray(Charsets.UTF_16))!!.lines.single().text)
        assertEquals("يا ليل يا عين", Lyrics.of("\uFEFF$words".toByteArray())!!.lines.single().text)
        assertFalse(Lyrics.of("يا ليل\nيا عين".toByteArray())!!.isTimed)
        assertNull(Lyrics.of("\n \n".toByteArray()))
    }

    @Test
    fun `the words that the person chose come first, then those in the song`() = runBlocking {
        var inside: String? = null
        val finder = LyricsFinder(folder.root, inside = { inside }) { "[]" }
        val track = Track("1", "content://1", false, "Blue Morning", "The Quiet Hours", seconds = 200)
        assertNull(finder.of(track))
        inside = "from the song"
        assertEquals("from the song", finder.of(track)!!.lines.single().text)
        finder.use(track, Lyrics.plain("my own"))
        assertTrue(finder.isOwn(track))
        assertEquals("my own", LyricsFinder(folder.root, inside = { inside }) { "[]" }.of(track)!!.lines.single().text)
        finder.use(track, null)
        assertEquals("from the song", finder.of(track)!!.lines.single().text)
        assertEquals(2, finder.changes.value)
        assertEquals(0L, finder.delay(track))
        finder.delay(track, -750)
        assertEquals(-750L, finder.delay(track))
    }

    @Test
    fun `most songs have no words in them`() {
        assertNull(Tags.lyrics(mapOf("TITLE" to arrayOf("Song"), "LYRICS" to arrayOf(" "))))
        assertEquals("one\ntwo", Tags.lyrics(mapOf("TITLE" to arrayOf("Song"), "UNSYNCEDLYRICS" to arrayOf("one\ntwo"))))
    }

    @Test
    fun `changing the name of a song keeps what else it says`() {
        val old = mapOf("TITLE" to arrayOf("Old"), "ARTIST" to arrayOf("A", "B"), "GENRE" to arrayOf("Pop"), "COMPOSER" to arrayOf("C"))
        val tags = Tags.of(old)
        assertEquals(Tags("Old", "A، B", genre = "Pop"), tags)
        val new = tags.copy(title = " New ", genre = "", year = "2026").into(old)
        assertEquals(mapOf("TITLE" to listOf("New"), "ARTIST" to listOf("A", "B"), "COMPOSER" to listOf("C"), "DATE" to listOf("2026")), new.mapValues { it.value.toList() })
    }
}
