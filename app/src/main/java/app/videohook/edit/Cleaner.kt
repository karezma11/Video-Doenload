package app.videohook.edit

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import app.videohook.speech.Native
import java.nio.ByteBuffer

/** Removes noise from one channel of sound, as large as the numbers of 16-bit sound. */
internal interface Cleaner {
    /** Cleans the next [BLOCK] numbers in their place. What is in them afterwards was heard [LATE] numbers earlier. */
    fun clean(block: FloatArray)

    fun close()

    companion object {
        const val RATE = 48_000
        const val BLOCK = 480
        const val LATE = 2 * BLOCK
    }
}

internal class NoiseCleaner(weights: ByteArray) : Cleaner {
    private val cleaner = Native.openCleaner(weights)

    init {
        check(cleaner != 0L) { "The weights for cleaning are no good" }
    }

    override fun clean(block: FloatArray) {
        Native.clean(cleaner, block)
    }

    override fun close() = Native.closeCleaner(cleaner)
}

/**
 * Leaves only the voices in a sound, which is as long afterwards and at the same time as before, with 48000 numbers a second.
 * Each channel gets its own cleaner from [open].
 */
@OptIn(UnstableApi::class)
internal class NoiseProcessor(private val open: () -> Cleaner) : BaseAudioProcessor() {
    // Media3 doesn't know of it, since it would forget its rate as soon as it is reset.
    private val resampler = SonicAudioProcessor()
    private var resampling = false

    /** Only there while something is heard: Media3 drops the processors of a clip that is over without a word. */
    private var cleaners = emptyList<Cleaner>()
    private var blocks = emptyList<FloatArray>()
    private var filled = 0

    /** How much came in, and how much of it was given back. That is below 0 as long as only the delay comes out. */
    private var taken = 0L
    private var given = 0L

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw UnhandledAudioFormatException(inputAudioFormat)
        resampler.setOutputSampleRateHz(Cleaner.RATE)
        return resampler.configure(inputAudioFormat)
    }

    override fun onFlush(streamMetadata: StreamMetadata) {
        close()
        resampler.flush(streamMetadata)
        resampling = resampler.isActive
        filled = 0
        taken = 0
        given = -Cleaner.LATE.toLong()
    }

    override fun onReset() {
        close()
        resampler.reset()
    }

    private fun close() {
        cleaners.forEach(Cleaner::close)
        cleaners = emptyList()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        if (cleaners.isEmpty()) {
            blocks = List(outputAudioFormat.channelCount) { FloatArray(Cleaner.BLOCK) }
            cleaners = blocks.map { open() }
        }
        if (resampling) resampler.queueInput(inputBuffer)
        val sound = if (resampling) resampler.output else inputBuffer
        val frames = sound.remaining() / outputAudioFormat.bytesPerFrame
        val output = replaceOutputBuffer((filled + frames) / Cleaner.BLOCK * Cleaner.BLOCK * outputAudioFormat.bytesPerFrame)
        clean(sound, output)
        output.flip()
    }

    private fun clean(sound: ByteBuffer, output: ByteBuffer) {
        taken += sound.remaining() / outputAudioFormat.bytesPerFrame
        while (sound.hasRemaining()) {
            for (block in blocks) block[filled] = sound.getShort().toFloat()
            if (++filled == Cleaner.BLOCK) give(output)
        }
    }

    /** Cleans what was collected. Neither the delay before the sound nor anything after its end goes to [output]. */
    private fun give(output: ByteBuffer) {
        cleaners.forEachIndexed { channel, cleaner -> cleaner.clean(blocks[channel]) }
        filled = 0
        for (at in 0 until Cleaner.BLOCK) {
            if (given in 0 until taken) for (block in blocks) output.putShort(block[at].coerceIn(-32_768f, 32_767f).toInt().toShort())
            given++
        }
    }

    // The end is given here, and not as soon as it is known: what came out before may not have been read by then.
    override fun getOutput(): ByteBuffer {
        if (super.isEnded() && cleaners.isNotEmpty()) finish()
        return super.getOutput()
    }

    override fun isEnded(): Boolean = super.isEnded() && cleaners.isEmpty()

    /** Gets the rest out of the cleaners with silence. */
    private fun finish() {
        if (resampling) resampler.queueEndOfStream()
        val rest = if (resampling) resampler.output else AudioProcessor.EMPTY_BUFFER
        val frames = taken + rest.remaining() / outputAudioFormat.bytesPerFrame - given.coerceAtLeast(0)
        val output = replaceOutputBuffer(frames.toInt() * outputAudioFormat.bytesPerFrame)
        clean(rest, output)
        while (given < taken) {
            for (block in blocks) block.fill(0f, filled)
            give(output)
        }
        output.flip()
        close()
    }
}
