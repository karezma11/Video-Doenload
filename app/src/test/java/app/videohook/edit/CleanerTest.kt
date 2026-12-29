package app.videohook.edit

import android.app.Application
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessingPipeline
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.GainProcessor
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import com.google.common.collect.ImmutableList
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CleanerTest {
    private val opened = mutableListOf<Late>()

    /** As late as the real one, and changes nothing but the size of the numbers. */
    private inner class Late(private val times: Float) : Cleaner {
        private val line = ArrayDeque(List(Cleaner.LATE) { 0f })
        var closed = 0

        override fun clean(block: FloatArray) {
            assertEquals(Cleaner.BLOCK, block.size)
            assertEquals("nothing is cleaned after the end", 0, closed)
            for (at in block.indices) {
                line.addLast(block[at] * times)
                block[at] = line.removeFirst()
            }
        }

        override fun close() {
            closed++
        }
    }

    /** The first channel stays as it is, and the second one is turned around. */
    private fun processor(): NoiseProcessor {
        var count = 0
        return NoiseProcessor { Late(if (count++ % 2 == 0) 1f else -1f).also(opened::add) }
    }

    private fun bytes(samples: ShortArray): ByteBuffer = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder()).also { it.asShortBuffer().put(samples) }

    /** What comes out in the end, read in small pieces as the encoder may do. */
    private fun AudioProcessingPipeline.run(samples: ShortArray, each: Int): ShortArray {
        val result = ArrayList<Short>()
        fun read(): Boolean {
            val output = getOutput()
            var left = 700
            while (output.hasRemaining() && left-- > 0) result += output.getShort()
            return left < 700
        }
        for (from in samples.indices step each) {
            val input = bytes(samples.copyOfRange(from, minOf(from + each, samples.size)))
            while (input.hasRemaining()) {
                queueInput(input)
                read()
            }
        }
        queueEndOfStream()
        var turns = 0
        while (!isEnded) {
            read()
            assertTrue("it comes to an end", turns++ < 100_000)
        }
        return result.toShortArray()
    }

    private fun pipeline(rate: Int, channels: Int, vararg more: GainProcessor): AudioProcessingPipeline {
        val pipeline = AudioProcessingPipeline(ImmutableList.builder<AudioProcessor>().add(processor()).addAll(more.asList()).build())
        assertEquals(AudioFormat(48_000, channels, C.ENCODING_PCM_16BIT), pipeline.configure(AudioFormat(rate, channels, C.ENCODING_PCM_16BIT)))
        pipeline.flush(StreamMetadata.DEFAULT)
        return pipeline
    }

    private fun steps(count: Int) = ShortArray(count) { ((it * 37 + 11) % 20_000 - 10_000).toShort() }

    @Test
    fun `a cleaned sound is as long as before, and nothing of it moves`() {
        for (count in listOf(1, 479, 480, 481, 959, 960, 961, 5_000, 48_000)) for (each in listOf(100, 480, 1_024)) {
            assertArrayEquals("$count in parts of $each", steps(count), pipeline(48_000, 1).run(steps(count), each))
        }
    }

    @Test
    fun `each channel has a cleaner of its own`() {
        val sound = steps(20_002)
        val clean = pipeline(48_000, 2).run(sound, 2_048)
        assertEquals(2, opened.size)
        assertArrayEquals(ShortArray(sound.size) { (if (it % 2 == 0) sound[it].toInt() else -sound[it]).toShort() }, clean)
    }

    @Test
    fun `other rates become the one that it needs`() {
        for (rate in listOf(44_100, 16_000, 32_000)) {
            fun tone(rate: Int, count: Int) = ShortArray(count) { (10_000 * sin(2 * PI * 300 * it / rate)).toInt().toShort() }
            val clean = pipeline(rate, 1).run(tone(rate, rate * 2), 1_000)
            assertEquals("$rate", 96_000f, clean.size.toFloat(), 4f)
            val wanted = tone(48_000, clean.size)
            // The very end is where the sound stops all at once.
            val off = (0 until clean.size - 100).maxOf { abs(clean[it] - wanted[it]) }
            assertTrue("$rate is $off off", off < 300)
        }
    }

    @Test
    fun `the volume changes after the noise is gone`() {
        val sound = steps(10_000)
        assertArrayEquals(ShortArray(sound.size) { (sound[it] * 0.5f).toInt().toShort() }, pipeline(48_000, 1, GainProcessor(Volume(0.5f))).run(sound, 1_024))
    }

    @Test
    fun `cleaners are closed when a clip ends, is left or is let go`() {
        val pipeline = pipeline(48_000, 2)
        assertEquals("not before something is heard", 0, opened.size)
        pipeline.run(steps(4_000), 1_024)
        assertEquals(listOf(1, 1), opened.map { it.closed })

        // Someone goes to another moment while it plays, and what comes from there begins without delay as well.
        pipeline.flush(StreamMetadata.DEFAULT)
        pipeline.queueInput(bytes(steps(3_000)))
        assertEquals(listOf(1, 1, 0, 0), opened.map { it.closed })
        pipeline.flush(StreamMetadata.Builder().setPositionOffsetUs(2_000_000).build())
        assertEquals(listOf(1, 1, 1, 1), opened.map { it.closed })
        assertArrayEquals(ShortArray(3_000) { (if (it % 2 == 0) steps(3_000)[it].toInt() else -steps(3_000)[it]).toShort() }, pipeline.run(steps(3_000), 1_024))

        pipeline.flush(StreamMetadata.DEFAULT)
        pipeline.queueInput(bytes(steps(3_000)))
        pipeline.reset()
        assertEquals(List(8) { 1 }, opened.map { it.closed })
    }

    @Test
    fun `it can be used again after it was let go`() {
        val processor = processor()
        val format = AudioFormat(44_100, 1, C.ENCODING_PCM_16BIT)
        repeat(2) {
            val pipeline = AudioProcessingPipeline(ImmutableList.of<AudioProcessor>(processor))
            assertEquals(48_000, pipeline.configure(format).sampleRate)
            pipeline.flush(StreamMetadata.DEFAULT)
            assertEquals(48_000f, pipeline.run(steps(44_100), 1_024).size.toFloat(), 4f)
            pipeline.reset()
        }
    }

    @Test
    fun `only sound in 16 bits is taken`() {
        assertThrows(UnhandledAudioFormatException::class.java) { processor().configure(AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT)) }
    }

    private val video = Clip.video("content://a", 10_000)
    private val voice = Sound("content://v", "", Sound.Kind.VOICE, 5_000)

    @Test
    fun `clips and sounds are only cleaned when they should be`() {
        val project = Project("p", clips = listOf(video.copy(clean = true, volume = 0.5f), video, video.copy(clean = true, volume = 0f)), sounds = listOf(voice.copy(clean = true)))
        val film = Projector(ApplicationProvider.getApplicationContext()).film(project, 0.5f, smooth = true, emptyMap())
        val (clips, sounds) = film.composition.sequences.map { it.editedMediaItems }
        assertEquals(listOf(listOf("NoiseProcessor", "GainProcessor"), emptyList(), listOf("GainProcessor")), clips.map { clip -> clip.effects.audioProcessors.map { it.javaClass.simpleName } })
        assertEquals(listOf("NoiseProcessor", "GainProcessor"), sounds[0].effects.audioProcessors.map { it.javaClass.simpleName })
    }

    @Test
    fun `cleaning is remembered, and stays with what is made out of a clip`() {
        val project = Project("p", clips = listOf(video.copy(clean = true), video), sounds = listOf(voice.copy(clean = true), voice))
        assertEquals(project, Project.fromJson(JSONObject(project.toJson().toString())))
        assertEquals("older projects are not cleaned", listOf(false, false), Project.fromJson(JSONObject("""{"id":"x","clips":[{"address":"a","length":5000,"take":5000}],"sounds":[{"address":"b","length":900}]}"""))!!.run { listOf(clips[0].clean, sounds[0].clean) })

        assertEquals(listOf(true, true, false), project.split(4_000).clips.map { it.clean })
        assertTrue(project.unmixed(0, "").sounds.last().clean)
        assertFalse(project.unmixed(1, "").sounds.last().clean)
        val lifted = project.lifted(0, 1f)
        assertTrue(lifted.layers.single().clean && lifted.layers.single().sound().clean)
        assertEquals(lifted.layers, Project.fromJson(JSONObject(lifted.toJson().toString()))!!.layers)
        assertTrue(project.backed(0, Clip.photo("b"), 1f, Screen()).layers.single().clean)
    }

    @Test
    fun `the preview is prepared again when cleaning changes`() {
        val project = Project("p", clips = listOf(video), sounds = listOf(voice))
        assertNotEquals(Reel.of(project), Reel.of(project.change(0) { it.copy(clean = true) }))
        assertNotEquals(Reel.of(project), Reel.of(project.copy(sounds = listOf(voice.copy(clean = true)))))
        assertEquals(Reel.of(project), Reel.of(project.change(0) { it.copy(focus = 0.4f) }))
    }
}
