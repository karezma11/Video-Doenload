package app.videohook.edit

import android.content.Context
import android.media.AudioFormat
import android.media.MediaFormat
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.roundToLong
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Finds where nobody speaks in a clip, so that it can be taken out. */
object Silences {
    /** Each step of the loudness curve is this long. */
    const val STEP_MS = 10

    /** This much of a silence stays before and after a voice. */
    const val AIR_MS = 120L

    /** The shortest silences that are taken out last [ms]. */
    enum class Pause(val ms: Long) { SHORT(350), MEDIUM(600), LONG(1_200) }

    /** How loud the part of the file is that [clip] shows, step by step. */
    @Throws(IOException::class)
    suspend fun loudness(context: Context, clip: Clip): FloatArray = withContext(Dispatchers.Default) {
        val meter = Meter(clip.takeMs)
        Beats.decode(context, clip.address, clip.fromMs, clip.fromMs + clip.takeMs, { ensureActive() }) { sound, format, atUs -> meter.add(sound, format, atUs - clip.fromMs * 1000) }
        meter.steps()
    }

    /** What can be taken out of [clip], whose file is as loud as [loudness] says: in milliseconds of the file since the clip begins there. */
    fun of(clip: Clip, loudness: FloatArray, pause: Pause): List<LongRange> = find(loudness, pause.ms, clip.takeMs, ceil(Clip.SHORTEST_MS * clip.speed).toLong())

    /**
     * The silences in a curve of [loudness] that last at least [pauseMs], without the [AIR_MS] that stay. They leave
     * nothing between them that is shorter than [partMs], and end with the sound at [lengthMs].
     */
    fun find(loudness: FloatArray, pauseMs: Long, lengthMs: Long = loudness.size * STEP_MS.toLong(), partMs: Long = Clip.SHORTEST_MS): List<LongRange> {
        val level = evened(loudness, SYLLABLE).map(::decibels)
        val limit = limit(level, loudness) ?: return emptyList()
        val found = mutableListOf<LongRange>()
        var from = 0
        for (at in 0..level.size) {
            if (at < level.size && level[at] < limit) continue
            if ((at - from) * STEP_MS >= pauseMs) {
                // Nobody speaks before the beginning or after the end.
                val start = if (from == 0) 0L else from * STEP_MS + AIR_MS
                val end = if (at == level.size) lengthMs else at * STEP_MS - AIR_MS
                val part = start - (found.lastOrNull()?.let { it.last + 1 } ?: 0L)
                if (start == 0L || part >= partMs) found += start until end
            }
            from = at + 1
        }
        if (found.isNotEmpty() && lengthMs - found.last().last - 1 in 1 until partMs) found.removeAt(found.lastIndex)
        return found
    }

    /** What is quieter than this, in decibels, is silence: a little more than the quietest moment. Null when no voice stands out from the rest. */
    private fun limit(level: List<Float>, loudness: FloatArray): Float? {
        if (level.size <= MOMENT) return null
        val voices = level.sorted()[level.size * 99 / 100]
        // Phones can make one pause completely silent, which doesn't make the next one loud.
        val noise = maxOf(decibels(evened(loudness, MOMENT).drop(MOMENT / 2).dropLast(MOMENT / 2).min()), voices - 45)
        val apart = voices - noise
        // The clearer they stand out, the more of what lies between them can be told from quiet voices.
        return if (apart < CLEAR) null else noise + 4 + (apart - CLEAR) * 0.4f
    }

    /** The loudness around each step, as an average over [steps] of them. */
    private fun evened(loudness: FloatArray, steps: Int): List<Float> {
        val sums = DoubleArray(loudness.size + 1)
        for (at in loudness.indices) sums[at + 1] = sums[at] + loudness[at].toDouble() * loudness[at]
        return loudness.indices.map { at ->
            val from = maxOf(0, at - steps / 2)
            val to = minOf(loudness.size, at + steps / 2 + 1)
            sqrt((sums[to] - sums[from]) / (to - from)).toFloat()
        }
    }

    private fun decibels(loudness: Float) = 20 * log10(loudness.coerceAtLeast(1e-5f))

    /** Shorter gaps than this are part of speaking. */
    private const val SYLLABLE = 5

    /** Any pause has a moment like this. */
    private const val MOMENT = 25

    /** How far voices have to be above the noise, in decibels. */
    private const val CLEAR = 20

    /** Adds up how strong the sound is at each moment of [lengthMs], whatever is missing in the file. */
    internal class Meter(lengthMs: Long) {
        private val sums = DoubleArray(((lengthMs + STEP_MS - 1) / STEP_MS).toInt())
        private val counts = IntArray(sums.size)
        private var low = 0f

        fun add(sound: ByteBuffer, format: MediaFormat, atUs: Long) {
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val floats = format.containsKey(MediaFormat.KEY_PCM_ENCODING) && format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
            val size = channels * if (floats) 4 else 2
            var frame = atUs * rate / 1_000_000
            while (sound.remaining() >= size) {
                var sample = 0f
                repeat(channels) { sample += if (floats) sound.getFloat() else sound.getShort() / 32768f }
                sample /= channels
                // Wind and engines are deeper than voices.
                low += (sample - low) * 1_000f / rate
                val step = frame * 1000 / (rate * STEP_MS)
                if (frame >= 0 && step < sums.size) {
                    sums[step.toInt()] += ((sample - low) * (sample - low)).toDouble()
                    counts[step.toInt()]++
                }
                frame++
            }
        }

        /** Where nothing was heard, it is 0. */
        fun steps() = FloatArray(sums.size) { if (counts[it] == 0) 0f else sqrt(sums[it] / counts[it]).toFloat() }
    }
}

/**
 * Takes [silences] out of the clip at [index], which becomes one clip for each part between them. What lies over it, is
 * heard with it or is written on it stays with the moment that it belongs to. Only for clips that run evenly.
 */
fun Project.without(index: Int, silences: List<LongRange>): Project {
    val clip = clips.getOrNull(index)?.takeIf { !it.photo && it.isEven } ?: return this
    val parts = (listOf(0L) + silences.map { it.last + 1 }).zip(silences.map { it.first } + clip.takeMs) { from, to -> from until to }.filterNot(LongRange::isEmpty)
    if (silences.isEmpty() || parts.isEmpty()) return this
    val pieces = parts.mapIndexed { at, part -> clip.copy(fromMs = clip.fromMs + part.first, takeMs = part.last + 1 - part.first, cut = if (at == 0) clip.cut else Cut.NONE) }
    val next = copy(clips = clips.take(index) + pieces + clips.drop(index + 1), material = emptyList())
    val after = index + pieces.size

    /** When something is shown that was shown at [ms]. A silence becomes the moment after it. */
    fun moved(ms: Long): Long {
        if (ms < starts[index]) return ms
        if (ms >= starts[index + 1]) return ms - starts[index + 1] + next.starts[after]
        val taken = ((ms - starts[index]) * clip.speed).roundToLong()
        val part = parts.indexOfFirst { taken <= it.last }
        return if (part < 0) next.starts[after] else next.starts[index + part] + ((taken - parts[part].first).coerceAtLeast(0) / clip.speed).roundToLong()
    }

    /** What was only there in a silence stays as long as it was. */
    fun lasting(from: Long, to: Long): Long = (moved(to) - moved(from)).let { if (it < Clip.SHORTEST_MS) to - from else it }
    fun List<Key>.moved(from: Long) = map { it.copy(ms = moved(from + it.ms) - moved(from)) }
    return next.copy(
        layers = layers.map { it.copy(atMs = moved(it.atMs), takeMs = lasting(it.atMs, it.endMs), keys = it.keys.moved(it.atMs)) },
        sounds = sounds.map { it.copy(atMs = moved(it.atMs)) },
        words = words.map {
            val time = time(it)
            when {
                // They are shown with all that is left of the clip.
                it.clip == index -> it.copy(clip = null, fromMs = next.starts[index], toMs = next.starts[after], keys = it.keys.moved(time.first))
                it.clip != null -> if (it.clip > index) it.copy(clip = it.clip + pieces.size - 1) else it
                it.fromMs < 0 -> it
                else -> it.copy(fromMs = moved(it.fromMs), toMs = if (it.toMs <= it.fromMs) it.toMs else moved(it.fromMs) + lasting(it.fromMs, it.toMs), keys = it.keys.moved(it.fromMs))
            }
        },
        coverMs = coverMs?.let(::moved),
    )
}
