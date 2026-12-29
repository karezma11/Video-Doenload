package app.videohook.player

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import androidx.core.net.toUri
import app.videohook.data.JsonFile
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.tan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * How loud a sound seems to people, as radio stations measure it (ITU-R BS.1770): low tones count less, high ones more,
 * and quiet parts don't count at all.
 */
class LoudnessMeter(rate: Int, private val channels: Int) {
    private class Filter(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        fun next(x: Double): Double {
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            return y
        }
    }

    private val filters = List(channels) { listOf(shelf(rate), highPass(rate)) }
    private val stepFrames = rate / 10
    private val steps = mutableListOf<Double>()
    private var sum = 0.0
    private var frames = 0

    /** Samples between -1 and 1, one after the other for each channel. */
    fun add(samples: FloatArray, count: Int = samples.size) {
        for (at in 0..count - channels step channels) {
            for (channel in 0 until channels) {
                var value = samples[at + channel].toDouble()
                for (filter in filters[channel]) value = filter.next(value)
                sum += value * value
            }
            if (++frames == stepFrames) {
                steps += sum / stepFrames
                sum = 0.0
                frames = 0
            }
        }
    }

    /** In LUFS, or null when there was nothing to hear. */
    fun result(): Float? {
        // Each part is 0.4 seconds long, and begins 0.1 seconds after the last.
        val parts = steps.windowed(4) { it.average() }.filter { loudness(it) > SILENCE }
        if (parts.isEmpty()) return null
        val least = loudness(parts.average()) - BELOW
        return loudness(parts.filter { loudness(it) > least }.average()).toFloat()
    }

    private fun loudness(power: Double) = -0.691 + 10 * log10(power)

    /** The two filters of the standard, for any [rate]. */
    private fun shelf(rate: Int): Filter {
        val k = tan(PI * 1681.974450955533 / rate)
        val q = 0.7071752369554196
        val high = 10.0.pow(3.999843853973347 / 20)
        val band = high.pow(0.4996667741545416)
        val a0 = 1 + k / q + k * k
        return Filter((high + band * k / q + k * k) / a0, 2 * (k * k - high) / a0, (high - band * k / q + k * k) / a0, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0)
    }

    private fun highPass(rate: Int): Filter {
        val k = tan(PI * 38.13547087602444 / rate)
        val q = 0.5003270373238773
        val a0 = 1 + k / q + k * k
        return Filter(1.0, -2.0, 1.0, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0)
    }

    private companion object {
        const val SILENCE = -70.0
        const val BELOW = 10.0
    }
}

/** Knows how loud the files on the phone are. Each one is listened to once, which takes less than a second. */
class Loudness(
    file: File,
    scope: CoroutineScope,
    private val measure: suspend (address: String) -> Float?,
) {
    private val storage = JsonFile(file, scope)
    private val known = LinkedHashMap<String, Float>().apply {
        storage.read { text -> JSONObject(text).let { json -> json.keys().asSequence().associateWith { json.optDouble(it).toFloat() } } }?.let(::putAll)
    }

    /** Null for streams, which would have to be loaded for this, and for what can't be read. */
    suspend fun of(track: Track): Float? {
        if (track.stream) return null
        known[track.address]?.let { return it.takeUnless(Float::isNaN) }
        val found = measure(track.address)
        known[track.address] = found ?: Float.NaN
        while (known.size > MAX_KEPT) known.remove(known.keys.first())
        val all = known.filterValues { !it.isNaN() }
        storage.write { JSONObject(all).toString() }
        return found
    }

    companion object {
        /** Between old recordings and today's songs, so that neither changes much. */
        private const val WANTED = -16f
        private const val MOST_BOOST = 9f
        private const val MAX_KEPT = 5_000

        /** What to change on a song that is this loud, in decibels. */
        fun change(loudness: Float?): Float = if (loudness == null) 0f else (WANTED - loudness).coerceAtMost(MOST_BOOST)

        /** What a change in decibels means for the volume. */
        fun factor(decibels: Float): Float = 10f.pow(decibels / 20)

        /** Listens to a few places of the song at [address], as fast as the phone can. */
        @OptIn(ExperimentalCoroutinesApi::class)
        suspend fun measure(context: Context, address: String): Float? = withContext(one) {
            val extractor = MediaExtractor()
            var codec: MediaCodec? = null
            try {
                extractor.setDataSource(context, address.toUri(), null)
                val index = (0 until extractor.trackCount).first { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/") }
                extractor.selectTrack(index)
                val format = extractor.getTrackFormat(index)
                val lengthUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0
                codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!).apply {
                    configure(format, null, null, 0)
                    start()
                }
                val listener = Listener(extractor, codec)
                val places = if (lengthUs < PART_US * PLACES * 2) listOf(0L to lengthUs.coerceAtLeast(PART_US)) else List(PLACES) { lengthUs * (it + 1) / (PLACES + 1) to PART_US }
                for ((from, length) in places) {
                    coroutineContext.ensureActive()
                    listener.hear(from, length)
                }
                listener.meter?.result()
            } catch (e: IOException) {
                Log.w("Loudness", "Can't open $address", e)
                null
            } catch (e: RuntimeException) {
                // Decoders have many ways to refuse.
                Log.w("Loudness", "Can't listen to $address", e)
                null
            } finally {
                try {
                    codec?.release()
                } catch (e: RuntimeException) {
                    Log.w("Loudness", "The decoder didn't close", e)
                }
                extractor.release()
            }
        }

        private const val PLACES = 6
        private const val PART_US = 3_000_000L

        /** Never several at once, since the player needs the phone more. */
        @OptIn(ExperimentalCoroutinesApi::class)
        private val one = Dispatchers.Default.limitedParallelism(1)
    }

    private class Listener(private val extractor: MediaExtractor, private val codec: MediaCodec) {
        var meter: LoudnessMeter? = null
        private var floats = false
        private var samples = FloatArray(0)
        private val info = MediaCodec.BufferInfo()

        fun hear(fromUs: Long, lengthUs: Long) {
            extractor.seekTo(fromUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            codec.flush()
            var fed = false
            var waits = 0
            while (waits < MOST_WAITS) {
                if (!fed) {
                    val input = codec.dequeueInputBuffer(WAIT_US)
                    if (input >= 0) {
                        val size = extractor.readSampleData(codec.getInputBuffer(input)!!, 0)
                        fed = size < 0 || extractor.sampleTime > fromUs + lengthUs
                        codec.queueInputBuffer(input, 0, if (fed) 0 else size, extractor.sampleTime.coerceAtLeast(0), if (fed) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        if (!fed) extractor.advance()
                    }
                }
                val output = codec.dequeueOutputBuffer(info, WAIT_US)
                waits = if (output == MediaCodec.INFO_TRY_AGAIN_LATER) waits + 1 else 0
                if (output < 0) continue
                if (info.size > 0) take(codec.getOutputBuffer(output)!!)
                codec.releaseOutputBuffer(output, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            }
        }

        private fun take(buffer: ByteBuffer) {
            val meter = meter ?: codec.outputFormat.let { format ->
                floats = format.containsKey(MediaFormat.KEY_PCM_ENCODING) && format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                LoudnessMeter(format.getInteger(MediaFormat.KEY_SAMPLE_RATE), format.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
            }.also { meter = it }
            buffer.position(info.offset).limit(info.offset + info.size)
            buffer.order(ByteOrder.nativeOrder())
            val count = info.size / if (floats) 4 else 2
            if (samples.size < count) samples = FloatArray(count)
            if (floats) buffer.asFloatBuffer().get(samples, 0, count) else buffer.asShortBuffer().let { shorts -> for (i in 0 until count) samples[i] = shorts[i] / 32768f }
            meter.add(samples, count)
        }

        private companion object {
            const val WAIT_US = 5_000L
            const val MOST_WAITS = 400
        }
    }
}
