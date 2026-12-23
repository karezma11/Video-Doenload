package app.videohook

import app.videohook.data.JsonFile
import app.videohook.data.LastQueue
import app.videohook.data.PlayCounts
import app.videohook.data.Preset
import app.videohook.data.Sound
import app.videohook.data.Spots
import app.videohook.player.Repeat
import app.videohook.player.SleepPlan
import app.videohook.player.SleepTimer
import app.videohook.player.Track
import java.io.File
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
        spots.stopped("song", 60_000, 200_000, video = false)
        assertNull(spots["song"])
        spots.stopped("film", 60_000, 3_600_000, video = true)
        assertEquals(60_000L, spots["film"])
        spots.stopped("talk", 600_000, 3_600_000, video = false)
        eventually(true) { file.exists() && "600000" in file.readText() }
        assertEquals(600_000L, Spots(file, scope)["talk"])
        // Watched to the end, so the next time starts over.
        spots.stopped("film", 3_590_000, 3_600_000, video = true)
        assertNull(spots["film"])
        spots.stopped("talk", 3_000, 3_600_000, video = false)
        assertNull(spots["talk"])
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
        timer.atEndOfSong()
        assertNull(timer.left(timer.plan.value))
        timer.cancel()
        assertFalse(timer.plan.value != null)
    }
}
