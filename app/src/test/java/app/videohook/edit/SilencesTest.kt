package app.videohook.edit

import android.app.Application
import android.media.AudioFormat
import android.media.MediaFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SilencesTest {
    /** Someone speaks and pauses in turns, for as long as [turns] say, with [noise] around it. Syllables have short gaps between them. */
    private fun speech(vararg turns: Int, noise: Float = 0.002f, voice: Float = 0.12f): FloatArray {
        val random = Random(4)
        return turns.flatMapIndexed { index, ms ->
            List(ms / 10) { step -> noise * (0.7f + 0.6f * random.nextFloat()) + if (index % 2 == 1) 0f else if (step % 25 in 20..23) voice * 0.05f else voice * (0.4f + 0.6f * random.nextFloat()) }
        }.toFloatArray()
    }

    private fun check(wanted: List<LongRange>, found: List<LongRange>) {
        assertEquals("$found", wanted.size, found.size)
        wanted.zip(found).forEach { (a, b) -> assertTrue("$b and not $a", abs(a.first - b.first) <= 50 && abs(a.last - b.last) <= 50) }
    }

    @Test
    fun `pauses are found, and leave some air next to the voice`() {
        val curve = speech(2_000, 1_000, 3_000, 300, 1_500, 700, 2_000)
        check(listOf(2_120L until 2_880L, 7_920L until 8_380L), Silences.find(curve, 600))
        check(listOf(2_120L until 2_880L), Silences.find(curve, 800))
        assertEquals(emptyList<LongRange>(), Silences.find(curve, 1_500))
        // No voice is before the beginning or after the end.
        check(listOf(0L until 1_380L, 3_620L until 5_000L), Silences.find(speech(0, 1_500, 2_000, 1_500), 600))
    }

    @Test
    fun `it doesn't matter how loud a file is, or how much noise is in it`() {
        val turns = intArrayOf(2_000, 1_000, 3_000, 900, 2_000)
        val wanted = listOf(2_120L until 2_880L, 6_120L until 6_780L)
        for ((noise, voice) in listOf(0.0001f to 0.3f, 0.001f to 0.02f, 0.015f to 0.3f, 0.0004f to 0.01f)) check(wanted, Silences.find(speech(*turns, noise = noise, voice = voice), 600))
        val gated = speech(*turns)
        for (at in 200 until 300) gated[at] = 0f
        check(wanted, Silences.find(gated, 600))
    }

    @Test
    fun `nothing is found where nobody stands out`() {
        val random = Random(2)
        assertEquals(emptyList<LongRange>(), Silences.find(FloatArray(0), 600))
        assertEquals(emptyList<LongRange>(), Silences.find(FloatArray(10) { 0.1f }, 600))
        assertEquals("all of it is silent", emptyList<LongRange>(), Silences.find(FloatArray(1_000), 600))
        assertEquals("only a fan", emptyList<LongRange>(), Silences.find(FloatArray(3_000) { 0.05f * (0.6f + 0.8f * random.nextFloat()) }, 600))
        assertEquals("speech without a pause", emptyList<LongRange>(), Silences.find(speech(20_000), 350))
    }

    @Test
    fun `no part is too short for a clip`() {
        // A short word between long pauses, at the end, and a clip that runs fast.
        for (partMs in listOf(200L, 500L, 900L)) {
            for (curve in listOf(speech(2_000, 1_000, 100, 1_000, 2_000), speech(2_000, 1_000, 100), speech(100, 1_000, 100, 1_000, 100), speech(0, 2_000, 100, 2_000))) {
                val length = curve.size * 10L
                val found = Silences.find(curve, 350, partMs = partMs)
                val ends = listOf(0L) + found.flatMap { listOf(it.first, it.last + 1) } + length
                val parts = ends.chunked(2).map { (from, to) -> to - from }.filter { it > 0 }
                assertTrue("$parts for $partMs", parts.isNotEmpty() && parts.all { it >= minOf(partMs, length) })
            }
        }
        val clip = Clip.video("a", 3_100).copy(speed = 4f)
        assertTrue(Project("p", clips = listOf(clip)).without(0, Silences.of(clip, speech(1_000, 1_000, 100, 1_000), Silences.Pause.SHORT)).clips.all { it.shownMs >= Clip.SHORTEST_MS })
    }

    @Test
    fun `the end of a clip is not left over`() {
        val clip = Clip.video("a", 5_004)
        val found = Silences.of(clip, speech(2_000, 3_010), Silences.Pause.MEDIUM)
        assertEquals(5_003L, found.single().last)
        assertEquals(1, Project("p", clips = listOf(clip)).without(0, found).clips.size)
    }

    @Test
    fun `loudness is counted by the time in the file, whatever is missing there`() {
        for (floats in listOf(false, true)) {
            val meter = Silences.Meter(1_000)
            val format = MediaFormat.createAudioFormat("audio/raw", 44_100, 2)
            if (floats) format.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_FLOAT)
            /** A tone of half the possible size. */
            fun tone(ms: Int, hertz: Int): ByteBuffer {
                val frames = 44_100 * ms / 1000
                val buffer = ByteBuffer.allocate(frames * if (floats) 8 else 4).order(ByteOrder.nativeOrder())
                repeat(frames) { at -> (0.5 * sin(2 * PI * hertz * at / 44_100)).let { value -> repeat(2) { if (floats) buffer.putFloat(value.toFloat()) else buffer.putShort((value * 32_767).toInt().toShort()) } } }
                buffer.flip()
                return buffer
            }
            // It begins 100 ms before the clip, and there is a hole from 200 to 500 ms.
            meter.add(tone(300, 1_000), format, -100_000)
            meter.add(tone(200, 1_000), format, 500_000)
            meter.add(tone(500, 40), format, 700_000)
            val steps = meter.steps()
            assertEquals(100, steps.size)
            assertEquals(0.35f, steps[5], 0.02f)
            assertEquals(0.35f, steps[19], 0.02f)
            assertEquals(listOf(0f, 0f), listOf(steps[21], steps[49]))
            assertEquals(0.35f, steps[60], 0.02f)
            assertTrue("what is deeper than a voice hardly counts: ${steps[90]}", steps[90] in 0.01f..0.12f)
        }
    }

    private val photo = Clip.photo("content://b", 2_000)
    private val video = Clip.video("content://a", 20_000).copy(fromMs = 1_000, takeMs = 10_000, cut = Cut.ZOOM, clean = true, dress = Dress(turns = 1))

    /** Leaves 0 to 2 and 3 to 6 and 8 to 10 seconds of the video. */
    private val silences = listOf(2_000L until 3_000L, 6_000L until 8_000L)

    @Test
    fun `a clip becomes its parts, which are like it`() {
        val project = Project("p", clips = listOf(photo, video, photo), material = listOf(video)).without(1, silences)
        assertEquals(listOf(photo, video.copy(takeMs = 2_000), video.copy(fromMs = 4_000, takeMs = 3_000, cut = Cut.NONE), video.copy(fromMs = 9_000, takeMs = 2_000, cut = Cut.NONE), photo), project.clips)
        assertEquals(emptyList<Clip>(), project.material)
        assertEquals("the beginning and the end", listOf(video.copy(fromMs = 2_000, takeMs = 6_000)), Project("p", clips = listOf(video)).without(0, listOf(0L until 1_000L, 7_000L until 10_000L)).clips)
    }

    @Test
    fun `nothing happens to other clips`() {
        for (clip in listOf(photo, video.copy(pace = Pace.WAVE), video.copy(drawn = listOf(1f, 2f)))) Project("p", clips = listOf(clip)).let { assertEquals(it, it.without(0, silences)) }
        val project = Project("p", clips = listOf(video))
        assertEquals(project, project.without(0, emptyList()))
        assertEquals(project, project.without(4, silences))
    }

    @Test
    fun `what belongs to a moment stays with it`() {
        // Twice as fast, so the parts are shown at 2, 3 and 4.5 seconds, and what follows from 5.5 instead of 7 on.
        val clips = listOf(photo, video.copy(speed = 2f), photo)
        val star = Layer("⭐", Layer.Kind.STICKER)
        val pop = Sound("content://p", "", Sound.Kind.EFFECT, 900)
        val project = Project(
            "p", clips = clips, coverMs = 4_000,
            layers = listOf(
                star.copy(atMs = 1_000, takeMs = 500), star.copy(atMs = 2_500, takeMs = 4_000, keys = listOf(Key(0, Spot(x = 0.1f)), Key(1_000, Spot(x = 0.9f)))), star.copy(atMs = 5_200, takeMs = 600), star.copy(atMs = 7_500, takeMs = 700),
            ),
            sounds = listOf(pop.copy(atMs = 500), pop.copy(atMs = 4_000), pop.copy(atMs = 5_500), pop.copy(atMs = 8_000)),
            words = listOf(
                Words("clip", clip = 1), Words("next", clip = 2), Words("before", clip = 0), Words("all"), Words("end", fromMs = -1_000), Words("said", fromMs = 3_600, toMs = 4_600), Words("start", toMs = 3_500), Words("on", fromMs = 4_000),
            ),
        ).without(1, silences)
        assertEquals(listOf(0L, 2_000L, 3_000L, 4_500L, 5_500L, 7_500L), project.starts)
        assertEquals(listOf(1_000L to 500L, 2_500L to 2_500L, 4_500L to 600L, 6_000L to 700L), project.layers.map { it.atMs to it.takeMs })
        assertEquals(listOf(0L, 500L), project.layers[1].keys.map { it.ms })
        assertEquals(listOf(500L, 3_500L, 4_500L, 6_500L), project.sounds.map { it.atMs })
        assertEquals("sounds stay as long as they are", listOf(900L), project.sounds.map { it.takeMs }.distinct())
        val words = project.words.associateBy { it.text }
        assertEquals("on all parts of its clip", 2_000L until 5_500L, project.time(words.getValue("clip")))
        assertEquals(listOf(4, 0), listOf("next", "before").map { words.getValue(it).clip })
        assertEquals(Words("all") to Words("end", fromMs = -1_000), words["all"] to words["end"])
        assertEquals(3_100L until 4_100L, project.time(words.getValue("said")))
        assertEquals(0L until 3_000L, project.time(words.getValue("start")))
        assertEquals(3_500L until 7_500L, project.time(words.getValue("on")))
        assertEquals(3_500L, project.coverMs)
    }

    @Test
    fun `it is taken back in one step`() {
        val editor = Editor(Project("p", clips = listOf(video)))
        editor.change { it.without(0, silences) }
        assertEquals(3, editor.project.clips.size)
        editor.undo()
        assertEquals(listOf(video), editor.project.clips)
    }
}
