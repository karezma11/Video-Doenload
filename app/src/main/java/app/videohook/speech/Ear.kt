package app.videohook.speech

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.core.net.toUri
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/** Reads the sound of the file at [address] between two moments the way speech models want it: one channel, [RATE] numbers a second. */
internal class Ear(private val context: Context, private val address: String, private val fromMs: Long, private val toMs: Long) {
    /** [use] gets some of it at a time, and how much of the file that has been, from 0 to 1. */
    @Throws(IOException::class)
    fun hear(use: (sound: FloatArray, count: Int, done: Float) -> Unit) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, address.toUri(), null)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?: throw IOException("No sound in $address")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            if (fromMs > 0) extractor.seekTo(fromMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            codec = MediaCodec.createDecoderByType(checkNotNull(format.getString(MediaFormat.KEY_MIME)))
            codec.configure(format, null, null, 0)
            codec.start()
            val lengthMs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) / 1000 else 0
            decode(extractor, codec, minOf(toMs, lengthMs.takeIf { it > 0 } ?: toMs), use)
        } catch (e: IllegalStateException) {
            // This is how a codec says that it can't go on with a file.
            throw IOException("Can't listen to $address", e)
        } catch (e: IllegalArgumentException) {
            throw IOException("Can't listen to $address", e)
        } catch (e: SecurityException) {
            throw IOException("Not allowed to read $address", e)
        } finally {
            codec?.release()
            extractor.release()
        }
    }

    private fun decode(extractor: MediaExtractor, codec: MediaCodec, endMs: Long, use: (FloatArray, Int, Float) -> Unit) {
        val info = MediaCodec.BufferInfo()
        var mixer: Mixer? = null
        var fed = false
        while (true) {
            if (!fed) {
                val input = codec.dequeueInputBuffer(WAIT_US)
                if (input >= 0) {
                    val size = extractor.readSampleData(checkNotNull(codec.getInputBuffer(input)), 0)
                    fed = size < 0 || extractor.sampleTime > toMs.coerceAtMost(Long.MAX_VALUE / 1000) * 1000
                    codec.queueInputBuffer(input, 0, if (fed) 0 else size, if (fed) 0 else extractor.sampleTime, if (fed) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    extractor.advance()
                }
            }
            val output = codec.dequeueOutputBuffer(info, WAIT_US)
            if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) mixer = Mixer(codec.outputFormat)
            if (output < 0) continue
            val part = codec.getOutputBuffer(output)?.takeIf { info.size > 0 }?.let { sound ->
                sound.position(info.offset).limit(info.offset + info.size)
                (mixer ?: Mixer(codec.outputFormat).also { mixer = it }).mix(sound.order(ByteOrder.nativeOrder()), info.presentationTimeUs)
            }
            codec.releaseOutputBuffer(output, false)
            if (part != null && part.isNotEmpty()) use(part, part.size, ((info.presentationTimeUs / 1000f - fromMs) / (endMs - fromMs).coerceAtLeast(1)).coerceIn(0f, 1f))
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
        }
    }

    private inner class Mixer(format: MediaFormat) {
        private val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        private val rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        private val floats = format.containsKey(MediaFormat.KEY_PCM_ENCODING) && format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
        private val thinner = Thinner(rate)

        fun mix(sound: ByteBuffer, atUs: Long): FloatArray {
            val count = sound.remaining() / (channels * if (floats) 4 else 2)
            val mixed = FloatArray(count) {
                var sum = 0f
                repeat(channels) { sum += if (floats) sound.getFloat() else sound.getShort() / 32768f }
                sum / channels
            }
            // What was read begins and ends where the file allows it, not where it was asked to.
            val from = ((fromMs * 1000 - atUs) * rate / 1_000_000).coerceIn(0, count.toLong()).toInt()
            val to = if (toMs >= Long.MAX_VALUE / 1_000_000) count else ((toMs * 1000 - atUs) * rate / 1_000_000).coerceIn(from.toLong(), count.toLong()).toInt()
            return thinner.thin(if (from == 0 && to == count) mixed else mixed.copyOfRange(from, to))
        }
    }

    companion object {
        const val RATE = 16_000
        private const val WAIT_US = 5_000L
    }
}

/** Turns sound of [rate] numbers a second into [Ear.RATE], without what is too high for that. */
internal class Thinner(rate: Int) {
    private val step = rate / Ear.RATE.toDouble()

    /** Each number is made out of those that are as near to it as this. */
    private val wide = maxOf(1.0, step)
    private val reach = ceil(LOBES * wide).toInt()

    /** What is still needed of the numbers that came before, and what came last. */
    private var kept = FloatArray(reach)
    private var next = reach.toDouble()

    fun thin(sound: FloatArray): FloatArray {
        if (step == 1.0) return sound
        val all = kept + sound
        val made = FloatArray(maxOf(0, ceil((all.size - reach - next) / step).toInt()))
        for (i in made.indices) {
            val at = next + i * step
            var sum = 0.0
            var weights = 0.0
            for (j in at.toInt() - reach + 1..at.toInt() + reach) {
                val far = (j - at) / wide
                if (far <= -LOBES || far >= LOBES) continue
                val weight = (if (far == 0.0) 1.0 else sin(PI * far) / (PI * far)) * (0.5 + 0.5 * cos(PI * far / LOBES))
                sum += all.getOrElse(j) { 0f } * weight
                weights += weight
            }
            made[i] = (sum / weights).toFloat()
        }
        next += made.size * step
        val drop = (next.toInt() - reach).coerceIn(0, all.size)
        kept = all.copyOfRange(drop, all.size)
        next -= drop
        return made
    }

    private companion object {
        const val LOBES = 6
    }
}
