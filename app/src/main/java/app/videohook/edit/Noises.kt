package app.videohook.edit

import androidx.annotation.StringRes
import app.videohook.R
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Short sounds for videos. They are made out of numbers right here, so they belong to nobody and take no room. */
enum class Noise(@param:StringRes val title: Int, val seconds: Float) {
    WHOOSH(R.string.noise_whoosh, 0.7f), SWISH(R.string.noise_swish, 0.32f), POP(R.string.noise_pop, 0.16f), CLICK(R.string.noise_click, 0.06f), SHUTTER(R.string.noise_shutter, 0.28f),
    DING(R.string.noise_ding, 1.6f), CHIME(R.string.noise_chime, 1.9f), RIGHT(R.string.noise_right, 0.55f), WRONG(R.string.noise_wrong, 0.6f), BOOM(R.string.noise_boom, 1.8f),
    HIT(R.string.noise_hit, 0.5f), RISE(R.string.noise_rise, 2.2f), DRUMS(R.string.noise_drums, 1.7f), HEART(R.string.noise_heart, 1.7f), CLOCK(R.string.noise_clock, 2f),
    TYPING(R.string.noise_typing, 1.5f), COIN(R.string.noise_coin, 0.7f), LASER(R.string.noise_laser, 0.4f), BUBBLES(R.string.noise_bubbles, 0.9f), CROWD(R.string.noise_crowd, 3f),
    WIND(R.string.noise_wind, 4f), RAIN(R.string.noise_rain, 4f);

    val lengthMs: Long get() = (seconds * 1000).toLong()

    /** The sound itself, as loud as it can be without breaking up. */
    fun samples(): FloatArray {
        val random = Random(ordinal + 1)
        val count = (seconds * RATE).toInt()
        val pitch = Turns()
        val filter = Filter()
        val other = Filter()
        fun hiss() = random.nextFloat() * 2 - 1
        // When single hits come, for those that are made of many.
        val hits = when (this) {
            CROWD -> List(230) { random.nextFloat() * 2.4f }
            RAIN -> List(420) { random.nextFloat() * 4f }
            TYPING -> generateSequence(0.02f) { it + 0.07f + random.nextFloat() * 0.11f }.takeWhile { it < 1.4f }.toList()
            BUBBLES -> List(9) { it * 0.09f + random.nextFloat() * 0.04f }
            else -> emptyList()
        }.sorted()
        val tones = hits.map { 0.7f + 0.9f * random.nextFloat() }
        val made = FloatArray(count)
        var first = 0
        for (i in 0 until count) {
            val t = i / RATE.toFloat()
            val part = t / seconds
            /** One of [hits] after the other, each heard for [ms]. */
            fun each(ms: Float, sound: (since: Float, tone: Float) -> Float): Float {
                while (first < hits.size && t - hits[first] > ms / 1000) first++
                var sum = 0f
                var at = first
                while (at < hits.size && hits[at] <= t) {
                    sum += sound(t - hits[at], tones[at])
                    at++
                }
                return sum
            }
            fun knock(at: Float, tone: Float, fast: Float) = if (t < at) 0f else (t - at).let { sin(2 * PI.toFloat() * tone * it) * exp(-fast * it) }
            made[i] = when (this) {
                WHOOSH -> filter.band(hiss(), 300f + 2600f * sin(PI.toFloat() * part).pow(2), 0.5f) * sin(PI.toFloat() * part).pow(2)
                SWISH -> filter.band(hiss(), 900f + 5200f * part, 0.45f) * sin(PI.toFloat() * part.pow(0.6f)).pow(1.5f)
                POP -> sin(pitch.on(260f + 900f * exp(-38f * t))) * exp(-26f * t)
                CLICK -> (hiss() * 0.5f + sin(pitch.on(2_100f))) * exp(-190f * t)
                SHUTTER -> filter.band(hiss(), 2_800f, 0.8f) * (exp(-60f * t) + (if (t > 0.11f) exp(-48f * (t - 0.11f)) * 0.8f else 0f))
                DING -> bell(t, 1_318f) * exp(-3.2f * t)
                CHIME -> listOf(0f to 1_046f, 0.13f to 1_318f, 0.26f to 1_568f, 0.39f to 2_093f).sumOf { (at, tone) -> if (t < at) 0.0 else (bell(t - at, tone) * exp(-3.4f * (t - at))).toDouble() }.toFloat()
                RIGHT -> if (t < 0.16f) bell(t, 880f) * exp(-7f * t) else bell(t - 0.16f, 1_320f) * exp(-7f * (t - 0.16f))
                WRONG -> square(pitch.on(if (t < 0.24f) 185f else 139f)) * (if (t < 0.24f) 1f else exp(-7f * (t - 0.24f))) * 0.6f
                BOOM -> sin(pitch.on(34f + 90f * exp(-7f * t))) * exp(-2.6f * t) + filter.low(hiss(), 420f) * exp(-9f * t) * 1.4f
                HIT -> sin(pitch.on(48f + 190f * exp(-34f * t))) * exp(-9f * t) + hiss() * exp(-70f * t) * 0.5f
                RISE -> (filter.band(hiss(), 250f + 5_200f * part.pow(2), 0.35f) * 0.8f + sin(pitch.on(180f + 900f * part.pow(2))) * 0.3f) * part.pow(1.8f)
                DRUMS -> (0 until 24).sumOf { n -> val at = n * 0.052f; if (t < at) 0.0 else ((filter.low(hiss(), 5_000f) * 0.7f + sin(2 * PI.toFloat() * 190f * (t - at))) * exp(-44f * (t - at)) * (0.25f + 0.6f * n / 24)).toDouble() }.toFloat() +
                    (if (t < 1.25f) 0f else hiss() * exp(-5f * (t - 1.25f)) * 0.7f + sin(2 * PI.toFloat() * 60f * (t - 1.25f)) * exp(-8f * (t - 1.25f)))
                HEART -> listOf(0.02f, 0.27f, 0.87f, 1.12f).withIndex().sumOf { (n, at) -> (knock(at, 52f, 17f) * if (n % 2 == 0) 1f else 0.75f).toDouble() }.toFloat()
                CLOCK -> listOf(0f, 0.5f, 1f, 1.5f).withIndex().sumOf { (n, at) -> (knock(at, if (n % 2 == 0) 2_600f else 1_900f, 120f) + knock(at, 900f, 90f) * 0.6f).toDouble() }.toFloat()
                TYPING -> each(60f) { since, tone -> (hiss() * 0.7f + sin(2 * PI.toFloat() * 1_500f * tone * since)) * exp(-130f * since) }
                COIN -> square(pitch.on(if (t < 0.08f) 988f else 1_319f)) * (if (t < 0.08f) 1f else exp(-6f * (t - 0.08f))) * 0.5f
                LASER -> square(pitch.on(2_300f * exp(-7f * t) + 120f)) * exp(-6f * t) * 0.6f
                BUBBLES -> each(90f) { since, tone -> sin(2 * PI.toFloat() * (420f * tone * since + 2_600f * since * since)) * exp(-34f * since) }
                CROWD -> each(26f) { since, tone -> hiss() * exp(-190f * since / tone) }.let { filter.band(it, 1_500f, 0.9f) } * (1 - part).pow(0.7f) * minOf(1f, part * 14)
                WIND -> filter.band(hiss(), 420f + 260f * sin(t * 1.7f) + 120f * sin(t * 4.1f), 0.22f) * (0.7f + 0.3f * sin(t * 2.3f)) * edge(part)
                RAIN -> (other.low(hiss(), 6_500f) * 0.16f + each(14f) { since, tone -> sin(2 * PI.toFloat() * 3_100f * tone * since) * exp(-420f * since) * 0.5f }) * edge(part)
            }
        }
        val most = made.maxOf { abs(it) }.coerceAtLeast(1e-6f)
        // The last moment goes to zero, or it would end with a click.
        val fade = RATE / 100
        return FloatArray(count) { made[it] / most * 0.89f * minOf(1f, (count - 1 - it) / fade.toFloat()) }
    }

    /** The file with this sound in [folder]. It is written the first time. */
    fun file(folder: File): File = File(folder, "${name.lowercase()}.wav").also { file ->
        if (file.exists()) return@also
        folder.mkdirs()
        val samples = samples()
        val bytes = ByteBuffer.allocate(44 + samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        bytes.put("RIFF".toByteArray()).putInt(36 + samples.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(samples.size * 2)
        samples.forEach { bytes.putShort((it * Short.MAX_VALUE).toInt().toShort()) }
        // Whole or not at all, even when the phone goes off in between.
        val part = File(folder, "${file.name}.part")
        part.writeBytes(bytes.array())
        part.renameTo(file)
    }

    private fun bell(t: Float, tone: Float) = (2 * PI.toFloat() * tone * t).let { sin(it) * 0.6f + sin(it * 2.01f) * 0.25f * exp(-4f * t) + sin(it * 3.02f) * 0.15f * exp(-8f * t) }

    private fun square(turn: Float) = if (sin(turn) >= 0) 0.5f else -0.5f

    /** Comes and goes over a tenth of the sound. */
    private fun edge(part: Float) = minOf(1f, part * 10, (1 - part) * 10)

    /** How far a tone has turned, so that it can change its pitch without a jump. */
    private class Turns {
        private var turn = 0.0

        fun on(tone: Float): Float {
            turn = (turn + 2 * PI * tone / RATE) % (2 * PI)
            return turn.toFloat()
        }
    }

    /** Lets only a part of a sound through. */
    private class Filter {
        private var low = 0f
        private var band = 0f

        fun low(sound: Float, tone: Float): Float {
            step(sound, tone, 1f)
            return low
        }

        fun band(sound: Float, tone: Float, width: Float): Float {
            step(sound, tone, width)
            return band
        }

        private fun step(sound: Float, tone: Float, width: Float) {
            val far = 2 * sin(PI.toFloat() * tone.coerceIn(20f, RATE / 7f) / RATE)
            low += far * band
            band += far * (sound - low - width * band)
        }
    }

    companion object {
        const val RATE = 44_100
    }
}
