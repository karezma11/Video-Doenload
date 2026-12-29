package app.videohook.photo

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.tanh

/** What an [Adjust] does to a single color. Red, green and blue go from 0 to 1. */
internal class Tones(private val adjust: Adjust) {
    private val exposure = 2f.pow(adjust[Dial.EXPOSURE] * 2f).pow(1 / 2.2f)
    private val warmth = adjust[Dial.WARMTH]
    private val tint = adjust[Dial.TINT]
    private val contrast = adjust[Dial.CONTRAST]
    private val highlights = adjust[Dial.HIGHLIGHTS]
    private val shadows = adjust[Dial.SHADOWS]
    private val whites = adjust[Dial.WHITES]
    private val blacks = adjust[Dial.BLACKS]
    private val saturation = adjust[Dial.SATURATION]
    private val vibrance = adjust[Dial.VIBRANCE]
    private val fade = adjust[Dial.FADE]
    private val shade = adjust[Dial.SHADE]
    private val glow = adjust[Dial.GLOW]
    private val shadeColor = pure(adjust[Dial.SHADE_HUE])
    private val glowColor = pure(adjust[Dial.GLOW_HUE])
    private val bands = Hue.entries.map { adjust.bands[it] ?: Band.NONE }.takeIf { adjust.bands.isNotEmpty() }
    private val curves = Channel.entries.map { channel -> adjust.curves[channel]?.let(::table) }.takeIf { adjust.curves.isNotEmpty() }

    /** Changes the three numbers in [color]. */
    fun on(color: FloatArray) {
        if (warmth != 0f || tint != 0f) balance(color)
        if (exposure != 1f) for (i in 0..2) color[i] = expose(color[i])
        if (highlights != 0f || shadows != 0f || whites != 0f || blacks != 0f) light(color)
        if (contrast != 0f) for (i in 0..2) color[i] = steepen(color[i].coerceIn(0f, 1f))
        curves?.let { bend(color, it) }
        bands?.let { shift(color, it) }
        if (saturation != 0f || vibrance != 0f) saturate(color)
        if (shade != 0f || glow != 0f) grade(color)
        if (fade != 0f) for (i in 0..2) color[i] = color[i] * (1 - 0.3f * fade) + 0.17f * fade
        for (i in 0..2) color[i] = color[i].coerceIn(0f, 1f)
    }

    /** Warmer or cooler, and greener or pinker, but as light as before. */
    private fun balance(color: FloatArray) {
        val before = luma(color)
        color[0] *= 1 + 0.24f * warmth + 0.07f * tint
        color[1] *= 1 + 0.03f * warmth - 0.12f * tint
        color[2] *= 1 - 0.28f * warmth + 0.07f * tint
        val after = luma(color)
        if (after > 0) for (i in 0..2) color[i] *= before / after
    }

    /** Light places come closer to white without all becoming the same. */
    private fun expose(value: Float): Float = if (exposure <= 1) value * exposure else shoulder(value * exposure) / shoulder(exposure)

    private fun shoulder(value: Float) = if (value <= KNEE) value else KNEE + (1 - KNEE) * (1 - exp(-(value - KNEE) / (1 - KNEE)))

    private fun light(color: FloatArray) {
        val before = luma(color).coerceIn(0f, 1f)
        val dark = 1 - before
        var after = before + 0.3f * shadows * 6.75f * before * dark * dark + 0.3f * highlights * 6.75f * before * before * dark
        after = if (whites >= 0) after / (1 - 0.28f * whites) else after * (1 + 0.28f * whites * before)
        after = if (blacks >= 0) after + 0.16f * blacks * (1 - after) * (1 - after) else (after + 0.14f * blacks) / (1 + 0.14f * blacks)
        after = after.coerceIn(0f, 1f)
        // Only making a color stronger would leave black as it is, and only adding light would take its color away.
        val times = if (before > 0.001f) after / before else 1f
        for (i in 0..2) color[i] = color[i] * (1 + (times - 1) * 0.65f) + (after - before) * if (before > 0.001f) 0.35f else 1f
    }

    private fun steepen(value: Float): Float {
        if (contrast < 0) return 0.5f + (value - 0.5f) * (1 + 0.65f * contrast)
        val steep = 0.4f + 4.2f * contrast
        return value + (0.5f + 0.5f * tanh((value - 0.5f) * steep) / tanh(0.5f * steep) - value) * minOf(1f, contrast * 2.5f)
    }

    private fun bend(color: FloatArray, curves: List<FloatArray?>) {
        for (i in 0..2) {
            var value = color[i]
            curves[0]?.let { value = it.at(value) }
            curves[i + 1]?.let { value = it.at(value) }
            color[i] = value
        }
    }

    /** Changes each color by what is done to the two that it is between. */
    private fun shift(color: FloatArray, bands: List<Band>) {
        val most = maxOf(color[0], color[1], color[2])
        val least = minOf(color[0], color[1], color[2])
        val chroma = most - least
        if (chroma < 0.004f) return
        val hue = hue(color, most, chroma)
        val next = Hue.entries.indexOfFirst { it.middle > hue }.let { if (it < 0) 0 else it }
        val last = (next + Hue.entries.size - 1) % Hue.entries.size
        val from = Hue.entries[last].middle
        val far = (Hue.entries[next].middle - from).mod(360f)
        val part = (hue - from).mod(360f) / far
        fun mixed(of: (Band) -> Float) = of(bands[last]) * (1 - part) + of(bands[next]) * part
        // Grey has no color that could be meant.
        val sure = minOf(1f, chroma * 6)
        val turned = hue + mixed(Band::hue) * 32 * sure
        val strength = 1 + mixed(Band::saturation) * sure
        val lighter = mixed(Band::light) * 0.42f * minOf(1f, chroma * 2.2f)
        val before = luma(color)
        val rgb = pure(turned / 360)
        // As far from grey as before, in the new direction.
        val middle = least + chroma / 2
        for (i in 0..2) color[i] = middle + (rgb[i] - 0.5f) * chroma
        val after = luma(color)
        val wanted = (before + if (lighter > 0) lighter * (1 - before) else lighter * before)
        for (i in 0..2) color[i] = wanted + (color[i] - after) * strength.coerceAtLeast(0f)
    }

    private fun saturate(color: FloatArray) {
        val grey = luma(color)
        val chroma = (maxOf(color[0], color[1], color[2]) - minOf(color[0], color[1], color[2])).coerceIn(0f, 1f)
        // What has little color gets the most of it, so that skin and the sky don't become too much.
        val times = (1 + saturation * if (saturation > 0) 0.9f else 1f) * (1 + vibrance * (1 - chroma) * (1 - chroma) * 0.9f)
        for (i in 0..2) color[i] = grey + (color[i] - grey) * times
    }

    private fun grade(color: FloatArray) {
        val light = luma(color).coerceIn(0f, 1f)
        val dark = (1 - light) * (1 - light) * shade * 0.4f
        val bright = light * light * glow * 0.32f
        val (shadeLight, glowLight) = luma(shadeColor) to luma(glowColor)
        for (i in 0..2) color[i] += (shadeColor[i] - shadeLight) * dark + (glowColor[i] - glowLight) * bright
    }

    internal companion object {
        private const val KNEE = 0.72f

        fun luma(color: FloatArray) = 0.2126f * color[0] + 0.7152f * color[1] + 0.0722f * color[2]

        /** Where a color is on the circle, in degrees. */
        fun hue(color: FloatArray, most: Float = maxOf(color[0], color[1], color[2]), chroma: Float = most - minOf(color[0], color[1], color[2])): Float = when {
            chroma <= 0 -> 0f
            most == color[0] -> (60 * ((color[1] - color[2]) / chroma)).mod(360f)
            most == color[1] -> 60 * ((color[2] - color[0]) / chroma + 2)
            else -> 60 * ((color[0] - color[1]) / chroma + 4)
        }

        /** The strongest color at [around] on the circle, where 0 and 1 are red. */
        fun pure(around: Float): FloatArray {
            val at = around.mod(1f) * 6
            return floatArrayOf((abs(at - 3) - 1).coerceIn(0f, 1f), (2 - abs(at - 2)).coerceIn(0f, 1f), (2 - abs(at - 4)).coerceIn(0f, 1f))
        }

        /** Every step of a curve through [points], which never goes past them on its way from one to the next. */
        fun table(points: List<Bend>): FloatArray {
            val sorted = points.sortedBy(Bend::from).distinctBy(Bend::from)
            if (sorted.size < 2) return FloatArray(STEPS) { it / (STEPS - 1f) }
            val slopes = sorted.zipWithNext { a, b -> (b.to - a.to) / (b.from - a.from) }
            // Where it turns around it has to be level, or else it would swing.
            val leans = sorted.indices.map { i ->
                when (i) {
                    0 -> slopes.first()
                    sorted.lastIndex -> slopes.last()
                    else -> if (slopes[i - 1] * slopes[i] <= 0) 0f else 2 / (1 / slopes[i - 1] + 1 / slopes[i])
                }
            }
            return FloatArray(STEPS) { step ->
                val x = step / (STEPS - 1f)
                val next = sorted.indexOfFirst { it.from >= x }
                if (next <= 0) return@FloatArray (if (next == 0) sorted.first() else sorted.last()).to
                val (a, b) = sorted[next - 1] to sorted[next]
                val wide = b.from - a.from
                val t = (x - a.from) / wide
                val (t2, t3) = t * t to t * t * t
                ((2 * t3 - 3 * t2 + 1) * a.to + (t3 - 2 * t2 + t) * wide * leans[next - 1] + (3 * t2 - 2 * t3) * b.to + (t3 - t2) * wide * leans[next]).coerceIn(0f, 1f)
            }
        }

        private const val STEPS = 257

        private fun FloatArray.at(value: Float): Float {
            val place = value.coerceIn(0f, 1f) * (size - 1)
            val below = place.toInt().coerceAtMost(size - 2)
            return this[below] + (this[below + 1] - this[below]) * (place - below)
        }
    }
}
