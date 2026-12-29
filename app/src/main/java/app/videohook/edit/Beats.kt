package app.videohook.edit

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.core.net.toUri
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Finds the beats of a song, so that pictures can change with them. */
object Beats {
    /** Each step of the loudness curve is this long. */
    const val STEP_MS = 10

    /** No more of a song than this is listened to. */
    private const val LONGEST_MS = 6 * 60_000L

    /** The beats of the song at [address] in milliseconds. Empty when it has none that are clear, such as speech. */
    @Throws(IOException::class)
    suspend fun of(context: Context, address: String): List<Long> = withContext(Dispatchers.Default) { find(loudness(context, address) { ensureActive() }) }

    /**
     * The beats in a curve of [loudness], one value for each [STEP_MS]: first how far they are apart, from
     * how well the curve repeats itself, and then each one, near to where the last one makes it expected.
     */
    fun find(loudness: FloatArray): List<Long> {
        val hits = hits(loudness)
        val apart = apart(hits) ?: return emptyList()
        // The best way to each step, as the sum of the hits on the way minus what unevenness costs.
        val best = FloatArray(hits.size)
        val before = IntArray(hits.size) { -1 }
        for (i in hits.indices) {
            var most = 0f
            for (j in i - 2 * apart..i - apart / 2) {
                if (j < 0) continue
                val off = ln((i - j) / apart.toFloat())
                val score = best[j] - 60 * off * off
                if (score > most) {
                    most = score
                    before[i] = j
                }
            }
            best[i] = hits[i] + most
        }
        var at = (maxOf(0, hits.size - apart) until hits.size).maxByOrNull { best[it] } ?: return emptyList()
        val beats = ArrayDeque<Long>()
        while (at >= 0) {
            beats.addFirst(at.toLong() * STEP_MS)
            at = before[at]
        }
        return beats
    }

    /** Where it suddenly gets louder, compared to what is around it. */
    private fun hits(loudness: FloatArray): FloatArray {
        val rise = FloatArray(loudness.size) { if (it == 0) 0f else (ln(1e-4f + loudness[it]) - ln(1e-4f + loudness[it - 1])).coerceAtLeast(0f) }
        val even = FloatArray(rise.size) { i ->
            var sum = 0f
            for (j in -2..2) sum += rise.getOrElse(i + j) { 0f } * exp(-j * j / 2f)
            sum
        }
        val reach = 100
        val sums = even.runningFold(0f) { sum, hit -> sum + hit }
        return FloatArray(even.size) { i ->
            val from = maxOf(0, i - reach)
            val to = minOf(even.size, i + reach)
            (even[i] - (sums[to] - sums[from]) / (to - from)).coerceAtLeast(0f)
        }.also { hits ->
            val most = hits.maxOrNull() ?: 0f
            if (most > 0) for (i in hits.indices) hits[i] = hits[i] / most
        }
    }

    /** How many steps lie between two beats, from 66 to 180 in a minute. Null when the curve does not repeat itself. */
    private fun apart(hits: FloatArray): Int? {
        val shortest = 60_000 / 180 / STEP_MS
        val longest = 60_000 / 66 / STEP_MS
        if (hits.size < longest * 4) return null
        val usual = hits.average().toFloat()
        fun alike(lag: Int): Float {
            var sum = 0f
            for (i in lag until hits.size) sum += (hits[i] - usual) * (hits[i - lag] - usual)
            return sum / (hits.size - lag)
        }
        val own = alike(0)
        if (own <= 0) return null
        // People tap along at about 115 beats a minute when a song leaves the choice.
        val best = (shortest..longest).maxByOrNull { lag -> (alike(lag) + 0.5f * alike(2 * lag)) * exp(-0.5f * (ln(lag * STEP_MS * 115 / 60_000f) / 0.6f).let { it * it }) } ?: return null
        return best.takeIf { alike(it) > CLEAR * own }
    }

    private const val CLEAR = 0.12f

    /** How loud the song is, step by step. */
    internal fun loudness(context: Context, address: String, check: () -> Unit): FloatArray {
        val meter = Meter()
        decode(context, address, 0, LONGEST_MS, check) { sound, format, _ ->
            meter.set(format)
            meter.add(sound)
        }
        return meter.steps.toFloatArray()
    }

    /** Gives [use] all that is heard in a file, piece by piece, from a little before [fromMs] to a little after [toMs]. */
    @Throws(IOException::class)
    internal fun decode(context: Context, address: String, fromMs: Long, toMs: Long, check: () -> Unit, use: (sound: ByteBuffer, format: MediaFormat, atUs: Long) -> Unit) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, address.toUri(), null)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?: throw IOException("No sound in $address")
            extractor.selectTrack(track)
            if (fromMs > 0) extractor.seekTo(fromMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val format = extractor.getTrackFormat(track)
            codec = MediaCodec.createDecoderByType(checkNotNull(format.getString(MediaFormat.KEY_MIME)))
            codec.configure(format, null, null, 0)
            codec.start()
            listen(extractor, codec, toMs, check, use)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            // This is how a codec says that it can't go on with a file.
            throw IOException("Can't listen to $address", e)
        } catch (e: IllegalArgumentException) {
            throw IOException("Can't listen to $address", e)
        } finally {
            codec?.release()
            extractor.release()
        }
    }

    private fun listen(extractor: MediaExtractor, codec: MediaCodec, toMs: Long, check: () -> Unit, use: (ByteBuffer, MediaFormat, Long) -> Unit) {
        val info = MediaCodec.BufferInfo()
        var format = codec.outputFormat
        var fed = false
        while (true) {
            check()
            if (!fed) {
                val input = codec.dequeueInputBuffer(WAIT_US)
                if (input >= 0) {
                    val size = extractor.readSampleData(checkNotNull(codec.getInputBuffer(input)), 0)
                    fed = size < 0 || extractor.sampleTime > toMs * 1000
                    codec.queueInputBuffer(input, 0, if (fed) 0 else size, if (fed) 0 else extractor.sampleTime, if (fed) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    extractor.advance()
                }
            }
            val output = codec.dequeueOutputBuffer(info, WAIT_US)
            if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) format = codec.outputFormat
            if (output < 0) continue
            codec.getOutputBuffer(output)?.let { sound ->
                sound.position(info.offset).limit(info.offset + info.size)
                use(sound.order(ByteOrder.nativeOrder()), format, info.presentationTimeUs)
            }
            codec.releaseOutputBuffer(output, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
        }
    }

    private const val WAIT_US = 5_000L

    /** Adds up how strong the sound is, with more weight on drums than on voices. */
    private class Meter {
        val steps = ArrayList<Float>()
        private var channels = 2
        private var each = 441
        private var floats = false
        private var low = 0f
        private var last = 0f
        private var sum = 0f
        private var count = 0

        fun set(format: MediaFormat) {
            channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            each = (format.getInteger(MediaFormat.KEY_SAMPLE_RATE) * STEP_MS / 1000f).roundToInt()
            floats = format.containsKey(MediaFormat.KEY_PCM_ENCODING) && format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
        }

        fun add(sound: ByteBuffer) {
            val size = channels * if (floats) 4 else 2
            while (sound.remaining() >= size) {
                var sample = 0f
                repeat(channels) { sample += if (floats) sound.getFloat() else sound.getShort() / 32768f }
                sample /= channels
                low += (sample - low) * 0.025f
                sum += abs(low) * 3 + abs(sample - last) * 0.5f
                last = sample
                if (++count == each) {
                    steps += sum / each
                    sum = 0f
                    count = 0
                }
            }
        }
    }
}
