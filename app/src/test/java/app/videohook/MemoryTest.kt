package app.videohook

import app.videohook.data.JsonFile
import app.videohook.data.LastQueue
import app.videohook.data.PlayCounts
import app.videohook.data.Played
import app.videohook.data.Preset
import app.videohook.data.Queues
import app.videohook.data.Song
import app.videohook.data.Sound
import app.videohook.data.Spots
import app.videohook.data.Watched
import app.videohook.data.Stopped
import app.videohook.data.forgotten
import app.videohook.data.unheard
import app.videohook.player.Loudness
import app.videohook.player.LoudnessMeter
import app.videohook.player.Repeat
import app.videohook.player.SleepPlan
import app.videohook.player.SleepTimer
import app.videohook.player.Track
import app.videohook.player.Volume
import java.io.File
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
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

/** What the app remembers about playing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MemoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Job() + Dispatchers.Unconfined)
    private fun song(name: String) = Track("song/$name", "content://media/external/audio/media/$name", false, name, "x", seconds = 200)

    /** Files are written in the background, in order. */
    private fun <T> eventually(expected: T, actual: () -> T) {
        val until = System.currentTimeMillis() + 3_000
        while (actual() != expected && System.currentTimeMillis() < until) Thread.sleep(20)
        assertEquals(expected, actual())
    }

    @Test
    fun `the queue comes back with its place and order`() {
        val tracks = listOf(song("1"), song("2"), song("3"))
        LastQueue(folder.root, scope).run {
            keep { tracks to listOf(2, 0, 1) }
            keepPlace(tracks[1], 1, 42_000, shuffle = true, Repeat.ALL)
            eventually(42_000L) { read()?.positionMs }
        }
        val back = LastQueue(folder.root, scope).read()!!
        assertEquals(tracks, back.tracks)
        assertEquals(1, back.index)
        assertEquals(listOf(2, 0, 1), back.order)
        assertTrue(back.shuffle)
        assertEquals(Repeat.ALL, back.repeat)
    }

    @Test
    fun `reading while something is written loses nothing`() {
        val file = JsonFile(File(folder.root, "file.json"), scope)
        repeat(200) { number ->
            file.write { "$number" }
            val until = System.currentTimeMillis() + 1_000
            while (file.read { it } != "$number" && System.currentTimeMillis() < until) Unit
            assertEquals("$number", file.read { it })
        }
    }

    @Test
    fun `a place from another moment is found by its song, and never by its number`() {
        val queue = LastQueue(folder.root, scope)
        queue.keepPlace(song("3"), 7, 5_000, shuffle = false, Repeat.OFF)
        queue.keep { listOf(song("1"), song("3")) to listOf(0, 0) }
        eventually(1) { queue.read()?.index }
        assertEquals(5_000L, queue.read()!!.positionMs)
        assertEquals(emptyList<Int>(), queue.read()!!.order)

        queue.keep { listOf(song("1")) to emptyList() }
        eventually(1) { queue.read()?.tracks?.size }
        assertEquals(0, queue.read()!!.index)
        assertEquals(0L, queue.read()!!.positionMs)
        queue.keep { emptyList<Track>() to emptyList() }
        eventually(null) { queue.read() }
    }

    @Test
    fun `only the middle of something long is kept`() {
        val file = File(folder.root, "spots.json")
        val spots = Spots(file, scope)
        val (short, film, talk) = listOf("1", "2", "3").map(::song)
        spots.stopped(short, 60_000, 200_000, video = false)
        assertNull(spots[short.key])
        spots.stopped(film, 60_000, 3_600_000, video = true)
        assertEquals(60_000L, spots[film.key])
        spots.stopped(talk, 600_000, 3_600_000, video = false)
        eventually(true) { file.exists() && "600000" in file.readText() }
        assertEquals(600_000L, Spots(file, scope)[talk.key])
        // Only what can be seen is worth a place in the row of what isn't finished.
        assertEquals(listOf(Watched(film, 60_000, 3_600_000)), Spots(file, scope).watched.value)
        // Watched to the end, so the next time starts over.
        spots.stopped(film, 3_590_000, 3_600_000, video = true)
        assertNull(spots[film.key])
        assertEquals(emptyList<Watched>(), spots.watched.value)
        spots.stopped(talk, 3_000, 3_600_000, video = false)
        assertNull(spots[talk.key])
    }

    @Test
    fun `the video that was left last comes first, and private ones never show`() {
        val spots = Spots(File(folder.root, "spots.json"), scope)
        val private = Track("${Track.PRIVATE}x", "file:///x", false, "x", "")
        listOf(song("1"), song("2"), private, song("1")).forEach { spots.stopped(it, 60_000, 3_600_000, video = true) }
        assertEquals(listOf(song("1"), song("2")), spots.watched.value.map { it.track })
        assertEquals(60_000L, spots[private.key])
        spots.forget(song("1").key)
        assertEquals(listOf(song("2")), spots.watched.value.map { it.track })
        assertNull(spots[song("1").key])
        spots.correct { it.takeUnless { track -> track == song("2") } }
        assertEquals(emptyList<Watched>(), spots.watched.value)
    }

    @Test
    fun `the most played comes first`() {
        var now = 0L
        val file = File(folder.root, "counts.json")
        val counts = PlayCounts(file, scope) { ++now }
        listOf("a", "b", "b", "c").forEach { counts.count(song(it)) }
        assertEquals(listOf("b" to 2, "c" to 1, "a" to 1), counts.all.value.map { it.track.title to it.times })
        counts.restore(listOf(counts.all.value[2].copy(times = 5), counts.all.value[0].copy(times = 1)))
        assertEquals(listOf("a" to 5, "b" to 2, "c" to 1), counts.all.value.map { it.track.title to it.times })
        eventually(true) { file.exists() && "\"times\":5" in file.readText() }
        assertEquals(listOf("a" to 5, "b" to 2, "c" to 1), PlayCounts(file, scope).all.value.map { it.track.title to it.times })
    }

    @Test
    fun `the sound is kept, and fits an equalizer with other bands`() {
        val sound = Sound(true, Preset.BASS.levels, 40)
        assertEquals(sound, Sound.restore(sound.save()))
        assertEquals(Preset.BASS, sound.preset)
        assertNull(sound.copy(levels = listOf(1, 2, 3, 4, 5)).preset)
        assertEquals(Sound(), Sound.restore("nonsense"))
        assertEquals(Sound(true, listOf(12, -12, 0, 0, 0), 100), Sound.restore("1 900 90 -90 0 0 0"))
        assertEquals(6f, sound.at(20))
        assertEquals(6f, sound.at(60))
        assertEquals(1f, sound.at(20_000))
        assertTrue(sound.at(120) in 4f..6f)
    }

    @Test
    fun `the timer fades out, stops, and gives the volume back`() = runBlocking {
        var now = 0L
        // The clock jumps, so that nobody has to wait.
        val timer = SleepTimer { now }
        timer.after(10)
        val plan = timer.plan.value as SleepPlan.At
        assertEquals(600_000L, timer.left(plan))
        now = 599_500
        val volumes = mutableListOf<Float>()
        var stopped = false
        timer.run(plan, { volumes += it; now += 100 }, { stopped = true })
        assertTrue(stopped)
        assertNull(timer.plan.value)
        assertEquals(1f, volumes.last())
        assertEquals(volumes.dropLast(1).sortedDescending(), volumes.dropLast(1))
        timer.afterSongs(1)
        assertNull(timer.left(timer.plan.value))
        timer.cancel()
        assertFalse(timer.plan.value != null)
    }

    @Test
    fun `the timer counts songs, and knows the hour`() {
        val timer = SleepTimer { 1_000 }
        timer.afterSongs(3)
        timer.songEnded()
        assertEquals(SleepPlan.Songs(2), timer.plan.value)
        timer.songEnded()
        assertEquals(SleepPlan.Songs(1), timer.plan.value)
        timer.songEnded()
        assertNull(timer.plan.value)
        val evening = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 29, 23, 30, 0) }
        timer.at(23, 45, evening)
        assertEquals(15 * 60_000L, timer.left(timer.plan.value))
        timer.at(0, 15, evening)
        assertEquals(45 * 60_000L, timer.left(timer.plan.value))
        // This very minute means tomorrow.
        timer.at(23, 30, evening)
        assertEquals(24 * 3_600_000L, timer.left(timer.plan.value))
        // Another song doesn't matter to a time.
        timer.songEnded()
        assertTrue(timer.plan.value is SleepPlan.At)
    }

    @Test
    fun `several reasons to be quiet don't undo each other`() {
        var level = 1f
        val volume = Volume { level = it }
        volume.even = 0.5f
        volume.sleep = 0.5f
        assertEquals(0.25f, level)
        volume.sleep = 1f
        assertEquals(0.5f, level)
        volume.even = 4f
        assertEquals(1f, level)
    }

    @Test
    fun `the queues from before are kept without doubles`() {
        var now = 0L
        val file = File(folder.root, "queues.json")
        val queues = Queues(file, scope) { ++now }
        val first = Stopped(listOf(song("1"), song("2"), song("3")), 1, 42_000, shuffle = true, Repeat.ALL, listOf(2, 1, 0))
        queues.keep(first)
        queues.keep(Stopped(listOf(song("9"))))
        assertEquals(1, queues.all.value.size)
        queues.keep(Stopped(listOf(song("4"), song("5"))))
        queues.keep(first.copy(index = 2))
        assertEquals(listOf("3", "4"), queues.all.value.map { it.track.title })
        repeat(12) { queues.keep(Stopped(listOf(song("a$it"), song("b$it")))) }
        assertEquals(10, queues.all.value.size)
        queues.keep(first)
        // Someone else who opens the file while it is being written would throw that away.
        eventually(true) { file.exists() && file.readText().let { "42000" in it && "a11" in it } }
        assertEquals(first, Queues(file, scope).all.value.first().stopped)
        queues.remove(queues.all.value.first())
        assertEquals("a11", queues.all.value.first().track.title)
    }

    @Test
    fun `songs are found that nobody played, or not for long`() {
        val songs = (1L..4L).map { Song(it, "$it", addedAt = it) }
        val day = 86_400_000L
        val counts = listOf(Played(songs[0].track, 3, 100 * day), Played(songs[1].track, 1, 60 * day), Played(songs[2].track, 1, 20 * day), Played(song("gone"), 1, 1))
        assertEquals(listOf("4"), counts.unheard(songs).map { it.title })
        assertEquals(listOf("3", "2"), counts.forgotten(songs, 101 * day).map { it.title })
    }

    @Test
    fun `loudness is measured like radio stations do`() {
        fun tone(level: Double, hertz: Int = 1_000, seconds: Int = 5, rate: Int = 48_000) = FloatArray(rate * seconds * 2) { (level * sin(2 * PI * hertz * (it / 2) / rate)).toFloat() }
        fun measure(vararg parts: FloatArray, rate: Int = 48_000) = LoudnessMeter(rate, 2).run { parts.forEach { add(it) }; result()!! }
        // The tone of the test for such meters: -23 dB in both channels is -23 LUFS.
        assertEquals(-23f, measure(tone(10.0.pow(-23 / 20.0))), 0.1f)
        assertEquals(-23f, measure(tone(10.0.pow(-23 / 20.0), rate = 44_100), rate = 44_100), 0.1f)
        // Low tones seem quieter, and silence between the parts doesn't count.
        assertTrue(measure(tone(0.1, hertz = 40)) < measure(tone(0.1)) - 3)
        assertEquals(measure(tone(0.1)), measure(tone(0.1), FloatArray(48_000 * 20), tone(0.1)), 0.4f)
        assertNull(LoudnessMeter(48_000, 2).apply { add(FloatArray(96_000)) }.result())
        assertEquals(-8f, Loudness.change(-8f))
        assertEquals(9f, Loudness.change(-40f))
        assertEquals(0f, Loudness.change(null))
        assertEquals(0.5f, Loudness.factor(-6f), 0.01f)
    }

    @Test
    fun `each file is only measured once, even when it can't be`() = runBlocking {
        val asked = mutableListOf<String>()
        val file = File(folder.root, "loudness.json")
        fun loudness() = Loudness(file, scope) { asked += it; if (it.endsWith("1")) -12f else null }
        loudness().run {
            repeat(2) { assertEquals(-12f, of(song("1"))) }
            repeat(2) { assertNull(of(song("2"))) }
            assertNull(of(Track("s", "https://a", true, "s", "")))
        }
        assertEquals(2, asked.size)
        eventually(true) { file.exists() && "-12" in file.readText() }
        assertEquals(-12f, loudness().of(song("1")))
        assertEquals(2, asked.size)
    }

    @Test
    fun `a recording goes on where it was, however short`() {
        val spots = Spots(File(folder.root, "spots.json"), scope)
        val message = song("1").copy(id = Track.RECORDING + "1")
        assertTrue(message.isRecording)
        spots.stopped(message, 20_000, 60_000, video = false)
        assertEquals(20_000L, spots[message.key])
        spots.stopped(message, 57_000, 60_000, video = false)
        assertNull(spots[message.key])
        spots.stopped(message, 8_000, 20_000, video = false)
        assertNull(spots[message.key])
    }
}
