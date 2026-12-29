package app.videohook.edit

import android.content.Context
import android.media.AudioFormat
import android.media.MediaFormat
import android.util.Log
import android.util.LruCache
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** How strong each pitch of a song is, from the deepest to the highest, for every [EACH_MS] of the part that is heard. */
class Bands internal constructor(private val parts: List<FloatArray>) {
    /** When the drums hit, in the time of the part. */
    val hits: List<Long> by lazy {
        val found = ArrayList<Long>()
        for (at in 1 until parts.size) {
            val rise = low(at) - low(at - 1)
            if (rise > 0.16f && low(at) > 0.42f && at * EACH_MS - (found.lastOrNull() ?: -1_000) >= 240) found += at.toLong() * EACH_MS
        }
        found
    }

    private fun low(at: Int): Float = parts[at].let { (it[0] + it[1] + it[2]) / 3 }

    /** All [COUNT] of them at [ms], each from 0 to 1. */
    fun at(ms: Long): FloatArray {
        if (parts.isEmpty()) return FloatArray(COUNT)
        val at = (ms.toFloat() / EACH_MS).coerceIn(0f, parts.lastIndex.toFloat())
        val before = parts[floor(at).toInt()]
        val after = parts[(floor(at).toInt() + 1).coerceAtMost(parts.lastIndex)]
        val part = at - floor(at)
        return FloatArray(COUNT) { before[it] + (after[it] - before[it]) * part }
    }

    companion object {
        const val COUNT = 24
        const val EACH_MS = 40
        private const val SIZE = 2048
        private const val LOWEST_HZ = 45.0
        private const val HIGHEST_HZ = 11_000.0

        /** What is quieter than the loudest by this much can't be seen. */
        private const val REACH = 42f
        private val cache = LruCache<String, Bands>(4)

        @OptIn(ExperimentalCoroutinesApi::class)
        private val worker = Dispatchers.Default.limitedParallelism(1)

        fun cached(song: Song, lengthMs: Long): Bands? = cache.get(key(song, lengthMs))

        private fun key(song: Song, lengthMs: Long) = "${song.address} ${song.fromMs} $lengthMs"

        /** Of [song] from where it was set to begin. Null when it can't be read. */
        suspend fun of(context: Context, song: Song, lengthMs: Long): Bands? = cached(song, lengthMs) ?: withContext(worker) {
            cached(song, lengthMs) ?: try {
                val ear = Ear(song.fromMs, lengthMs)
                Beats.decode(context, song.address, song.fromMs, song.fromMs + lengthMs + 200, { ensureActive() }, ear::hear)
                of(ear.steps).also { cache.put(key(song, lengthMs), it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Bands", "Can't listen to ${song.address}", e)
                null
            }
        }

        /** Out of the strength of every band in decibels, step by step. */
        internal fun of(steps: List<FloatArray>): Bands {
            if (steps.isEmpty()) return Bands(emptyList())
            // Every band is compared to its own loudest moments, or only the deep ones would move.
            val most = FloatArray(COUNT) { band -> steps.map { it[band] }.sorted()[((steps.size - 1) * 0.97f).toInt()] }
            val loudest = most.max()
            val last = FloatArray(COUNT)
            return Bands(steps.map { step ->
                FloatArray(COUNT) { band ->
                    val top = maxOf(most[band], loudest - REACH)
                    val now = ((step[band] - top + REACH * 0.62f) / (REACH * 0.62f)).coerceIn(0f, 1f).pow(1.35f)
                    // It jumps up at once and falls slowly, as eyes like it.
                    maxOf(now, last[band] - FALL).also { last[band] = it }
                }
            })
        }

        private const val FALL = 0.085f

        /** For a picture of something that has no song yet. */
        val SAMPLE: Bands by lazy {
            Bands(List(50) { step ->
                FloatArray(COUNT) { band -> (0.42f + 0.3f * sin(band * 0.9f + step * 0.55f) + 0.24f * sin(band * 2.3f - step * 0.35f) + 0.18f * chance(band * 7 + step)).coerceIn(0.08f, 1f) }
            })
        }

        private val window = FloatArray(SIZE) { (0.5 - 0.5 * cos(2 * PI * it / SIZE)).toFloat() }

        /** The strength of every band in [sound], which has [SIZE] samples at [rate], in decibels. */
        internal fun measure(sound: FloatArray, rate: Int): FloatArray {
            val real = FloatArray(SIZE) { sound[it] * window[it] }
            val other = FloatArray(SIZE)
            transform(real, other)
            val power = FloatArray(SIZE / 2) { real[it] * real[it] + other[it] * other[it] }
            fun place(band: Double) = LOWEST_HZ * (HIGHEST_HZ / LOWEST_HZ).pow(band / COUNT) * SIZE / rate
            return FloatArray(COUNT) { band ->
                val from = place(band.toDouble())
                val to = place(band + 1.0)
                var sum = 0f
                // Deep bands are narrower than what can be told apart.
                val first = from.toInt().coerceIn(1, SIZE / 2 - 1)
                val last = maxOf(first, to.toInt() - 1).coerceAtMost(SIZE / 2 - 1)
                for (i in first..last) sum += power[i]
                10 * log10(sum + 1e-6f)
            }
        }

        /** The Fourier transform, in place. */
        private fun transform(real: FloatArray, other: FloatArray) {
            val n = real.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j xor bit
                if (i < j) {
                    real[i] = real[j].also { real[j] = real[i] }
                    other[i] = other[j].also { other[j] = other[i] }
                }
            }
            var length = 2
            while (length <= n) {
                val angle = -2 * PI / length
                val (stepX, stepY) = cos(angle).toFloat() to sin(angle).toFloat()
                for (start in 0 until n step length) {
                    var x = 1f
                    var y = 0f
                    for (k in start until start + length / 2) {
                        val far = k + length / 2
                        val farX = real[far] * x - other[far] * y
                        val farY = real[far] * y + other[far] * x
                        real[far] = real[k] - farX
                        other[far] = other[k] - farY
                        real[k] += farX
                        other[k] += farY
                        val next = x * stepX - y * stepY
                        y = x * stepY + y * stepX
                        x = next
                    }
                }
                length *= 2
            }
        }
    }

    /** Listens to a song and measures it at every step from [fromMs] on. */
    private class Ear(private val fromMs: Long, private val lengthMs: Long) {
        val steps = ArrayList<FloatArray>()
        private val kept = FloatArray(SIZE)
        private val sound = FloatArray(SIZE)
        private var count = 0L
        private var began = -1L

        fun hear(buffer: java.nio.ByteBuffer, format: MediaFormat, atUs: Long) {
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val floats = format.containsKey(MediaFormat.KEY_PCM_ENCODING) && format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
            if (began < 0) {
                began = atUs
                count = 0
            }
            val size = channels * if (floats) 4 else 2
            while (buffer.remaining() >= size) {
                var sample = 0f
                repeat(channels) { sample += if (floats) buffer.getFloat() else buffer.getShort() / 32768f }
                kept[(count % SIZE).toInt()] = sample / channels
                count++
                // The middle of what is measured is at the moment that it is for.
                val due = (((fromMs * 1000 - began) / 1_000_000.0 + steps.size * EACH_MS / 1000.0) * rate).roundToInt() + SIZE / 2
                if (count >= due && steps.size * EACH_MS <= lengthMs) {
                    for (i in 0 until SIZE) sound[i] = kept[((count + i) % SIZE).toInt()]
                    steps += measure(sound, rate)
                }
            }
        }
    }
}
