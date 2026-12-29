package app.videohook.edit

import app.videohook.data.LyricsLine
import app.videohook.data.SongNames
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SongPhotoTest {
    private val photo = Project("id", clips = listOf(Clip.photo("photo:", 30_000)), songPhoto = SongPhoto())
    private val song = Song("song:", "Song", 200_000)
    private fun lines(vararg lines: Pair<Long?, String>) = lines.map { LyricsLine(it.first, it.second) }

    @Test
    fun `lines are shown while they are sung in the part that is heard`() {
        val words = SongPhoto(lines = lines(5_000L to "one", 20_000L to "two", 24_000L to "", 26_000L to "three", 100_000L to "four"))
        assertEquals(listOf(SungLine(0, 1_000, "two"), SungLine(3_000, 12_000, "three")), words.sung(23_000, 30_000))
        assertEquals(listOf(SungLine(0, 1_500, "two"), SungLine(3_500, 12_500, "three")), words.copy(lateMs = 500).sung(23_000, 30_000))
        assertEquals(emptyList<SungLine>(), words.sung(50_000, 15_000))
    }

    @Test
    fun `without times the lines share the video`() {
        val shared = SongPhoto(lines = lines(null to "short", null to "", null to "a much longer line of the song")).sung(60_000, 15_000)
        assertEquals(listOf("short", "a much longer line of the song"), shared.map { it.text })
        assertEquals(0, shared.first().fromMs)
        assertEquals(shared[0].toMs, shared[1].fromMs)
        assertEquals(15_000.0, shared.last().toMs.toDouble(), 2.0)
        assertTrue(shared[1].run { toMs - fromMs } > shared[0].run { toMs - fromMs })
        // More of them than anyone could read are left out.
        assertTrue(SongPhoto(lines = List(80) { LyricsLine(null, "line $it") }).sung(0, 15_000).size <= 11)
    }

    @Test
    fun `lines that someone writes anew keep their times`() {
        val words = SongPhoto(lines = lines(1_000L to "one", 4_000L to "two", 8_000L to "three"))
        assertEquals(words, words.rewritten(words.text))
        assertEquals(lines(1_000L to "one", 4_000L to "2", 8_000L to "three"), words.rewritten("one\n2\nthree").lines)
        assertEquals(lines(1_000L to "one", 8_000L to "three"), words.rewritten("one\nthree").lines)
        val split = words.rewritten("one\ntwo a\ntwo b\nthree").lines
        assertEquals(listOf("one", "two a", "two b", "three"), split.map { it.text })
        assertEquals(split.map { it.atMs }, split.map { it.atMs }.sortedBy { it })
        assertEquals(emptyList<LyricsLine>(), words.rewritten(" \n ").lines)
        assertEquals(lines(null to "a", null to "b"), SongPhoto().rewritten("a\n\nb").lines)
    }

    @Test
    fun `a project is known by its name, its song, or its words`() {
        val words = listOf(Words(" \n"), Words("first\nline"))
        assertEquals("", photo.called)
        assertEquals("first line", photo.copy(words = words).called)
        assertEquals("Name", photo.copy(words = words).sings(song, "Name", "Singer").called)
        assertEquals("Mine", photo.copy(name = " Mine ").sings(song, "Name", "Singer").called)
    }

    @Test
    fun `a song is heard for as long as the photo is seen`() {
        val sung = photo.sings(song, "Name", "Singer")
        assertEquals(30_000, sung.lengthMs)
        assertEquals("Name" to "Singer", sung.songPhoto!!.run { title to singer })
        assertEquals(60_000, sung.heardFor(60_000).lengthMs)
        // Another song doesn't make a video short that was made long before.
        assertEquals(60_000, sung.heardFor(60_000).sings(song, "Other", "").lengthMs)
        assertEquals(12_000, photo.sings(song.copy(lengthMs = 12_000), "", "").lengthMs)
        assertEquals(140_000, sung.copy(song = sung.song!!.copy(fromMs = 180_000)).heardFor(60_000).song!!.fromMs)
    }

    @Test
    fun `words without times are taken from about where the song is heard`() {
        val found = List(20) { LyricsLine(null, "line $it") }
        val sung = photo.sings(song, "", "").let { it.copy(song = it.song!!.copy(fromMs = 100_000)) }.sung(found, 0)
        assertEquals("line 10", sung.songPhoto!!.lines.first().text)
        assertEquals(3, sung.songPhoto!!.lines.size)
        assertEquals(3, sung.sung.size)
    }

    @Test
    fun `a photo with a song can be kept`() {
        val made = SongTemplate.entries.last().on(photo.sings(song, "Name", "Singer").sung(lines(1_000L to "one", 2_000L to ""), 300)) { "words" }
        val read = Project.fromJson(JSONObject(made.toJson().toString()))!!
        assertEquals(made.songPhoto, read.songPhoto)
        assertEquals(made.copy(changedAt = 0), read.copy(changedAt = 0))
        assertNull(Project.fromJson(photo.copy(songPhoto = null).toJson())!!.songPhoto)
    }

    @Test
    fun `there are more than sixty templates and each does something else`() {
        assertTrue("${SongTemplate.entries.size}", SongTemplate.entries.size > 60)
        assertEquals(SongTemplate.entries.size, SongTemplate.entries.map { it.name }.distinct().size)
        assertEquals(SongTemplate.entries.size, SongTemplate.entries.map { it.title }.distinct().size)
        for (kind in SongKind.entries) assertTrue("$kind", SongTemplate.entries.count { it.kind == kind } >= 3)
        for (scene in Scene.entries) assertTrue("$scene", SongTemplate.entries.any { it.on(photo) { "" }.songPhoto!!.scene == scene })
        val made = SongTemplate.entries.groupBy { it.on(photo) { "words" }.copy(template = null) }
        assertTrue(made.values.filter { it.size > 1 }.toString(), made.values.none { it.size > 1 })
        for (template in SongTemplate.entries) assertEquals(template, SongTemplate.named(template.name))
    }

    @Test
    fun `another template keeps the song and its words`() {
        val sung = photo.sings(song, "Name", "Singer").sung(lines(1_000L to "one"), 300)
        for (template in SongTemplate.entries) {
            val made = template.on(sung) { "words" }
            assertEquals("$template", sung.songPhoto!!.run { listOf(title, singer, lines, lateMs) }, made.songPhoto!!.run { listOf(title, singer, lines, lateMs) })
            assertEquals(sung.song, made.song)
            assertEquals(30_000, made.lengthMs)
        }
    }

    @Test
    fun `titles are cut into the song and who sings it`() {
        assertEquals("Tamally Maak" to "Amr Diab", SongNames.shown("Amr Diab - Tamally Maak (Official Music Video)", "Amr Diab"))
        assertEquals("تملي معاك" to "عمرو دياب", SongNames.shown("عمرو دياب - تملي معاك", "روتانا"))
        assertEquals("Hello" to "Adele", SongNames.shown("Hello - Adele", "AdeleVEVO"))
        assertEquals("Imagine" to "John Lennon", SongNames.shown("Imagine", "John Lennon - Topic"))
        assertEquals("Untitled" to "", SongNames.shown("(Untitled)", ""))
    }

    @Test
    fun `drums that hit are found, and bands move between loud and quiet`() {
        // A deep sound for a moment twice a second.
        val steps = List(100) { step -> FloatArray(Bands.COUNT) { band -> if (band < 3 && step % 12 < 2) -10f else -60f } }
        val bands = Bands.of(steps)
        assertTrue("${bands.hits}", bands.hits.size in 7..9)
        assertTrue(bands.hits.zipWithNext { one, next -> next - one }.all { it == 480L })
        assertTrue(bands.at(bands.hits[1])[0] > 0.8f)
        for (ms in listOf(-5L, 0L, 1_234L, 99_999L)) assertTrue(bands.at(ms).all { it in 0f..1f })
        assertEquals(Bands.COUNT, Bands.of(emptyList()).at(100).size)
    }

    @Test
    fun `a wave turns every sound into bands`() {
        fun loudest(hz: Double) = Bands.measure(FloatArray(2_048) { kotlin.math.sin(2 * Math.PI * hz * it / 44_100).toFloat() }, 44_100).let { bands -> bands.indices.maxBy { bands[it] } }
        assertTrue(loudest(80.0) < loudest(400.0))
        assertTrue(loudest(400.0) < loudest(3_000.0))
        assertTrue(loudest(3_000.0) < loudest(9_000.0))
    }
}
