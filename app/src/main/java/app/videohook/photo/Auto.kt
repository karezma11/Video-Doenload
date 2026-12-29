package app.videohook.photo

import android.graphics.Bitmap
import androidx.core.graphics.scale
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Finds out what would do a photo good. */
internal object Auto {
    private const val SIDE = 256f

    private class Counts(photo: Bitmap) {
        val points: IntArray
        val red = IntArray(256)
        val green = IntArray(256)
        val blue = IntArray(256)
        val light = IntArray(256)

        init {
            val by = minOf(1f, SIDE / maxOf(photo.width, photo.height))
            val small = photo.scale((photo.width * by).roundToInt().coerceAtLeast(1), (photo.height * by).roundToInt().coerceAtLeast(1))
            points = IntArray(small.width * small.height).also { small.getPixels(it, 0, small.width, 0, 0, small.width, small.height) }.filter { it ushr 24 > 128 }.toIntArray()
            points.forEach { color ->
                val (r, g, b) = Triple((color shr 16) and 0xFF, (color shr 8) and 0xFF, color and 0xFF)
                red[r]++
                green[g]++
                blue[b]++
                light[(0.2126f * r + 0.7152f * g + 0.0722f * b).roundToInt().coerceIn(0, 255)]++
            }
        }

        /** The value that this [part] of all points is below of, from 0 to 1. */
        fun IntArray.at(part: Float): Float {
            var left = part * points.size
            forEachIndexed { value, count ->
                left -= count
                if (left <= 0) return value / 255f
            }
            return 1f
        }

        fun IntArray.share(range: IntRange) = range.sumOf { this[it] }.toFloat() / points.size
    }

    /** What makes [photo] look its best without becoming another one. It takes the place of what was done to its light and colors before. */
    fun improve(photo: Bitmap, before: Adjust = Adjust.PLAIN): Adjust = Counts(photo).run {
        if (points.isEmpty()) return before
        val (dark, middle, bright) = Triple(light.at(0.005f), light.at(0.5f), light.at(0.992f))
        val mean = light.withIndex().sumOf { (value, count) -> value.toDouble() * count } / points.size / 255
        val spread = sqrt(light.withIndex().sumOf { (value, count) -> (value / 255.0 - mean).let { it * it } * count } / points.size).toFloat()
        // Photos of the night are meant to be dark, so they only become a little lighter.
        val wanted = if (middle < 0.12f) middle + 0.08f else 0.45f
        val exposure = (log2(wanted / middle.coerceAtLeast(0.02f)) * 0.42f).coerceIn(-0.22f, 0.3f)
        val greys = points.filter { color -> listOf((color shr 16) and 0xFF, (color shr 8) and 0xFF, color and 0xFF).let { it.max() - it.min() < 46 && it.max() in 50..240 } }
        val (red, green, blue) = List(3) { i -> if (greys.isEmpty()) 1.0 else greys.sumOf { ((it shr (16 - 8 * i)) and 0xFF).toDouble() } / greys.size / 255 }
        // Only what should be grey tells what light it was. All of that light doesn't have to go, or evenings would look like noon.
        val sure = (greys.size.toFloat() / points.size * 4).coerceAtMost(1f)
        val grey = (red + green + blue) / 3
        val warmth = (-(red - blue) / grey / 0.52 * 0.55 * sure).toFloat().coerceIn(-0.22f, 0.22f)
        val tint = ((green - (red + blue) / 2) / grey / 0.19 * 0.5 * sure).toFloat().coerceIn(-0.2f, 0.2f)
        val colorful = points.sumOf { color -> listOf((color shr 16) and 0xFF, (color shr 8) and 0xFF, color and 0xFF).let { it.max() - it.min() } }.toFloat() / points.size / 255
        val changes = mapOf(
            Dial.EXPOSURE to exposure, Dial.WHITES to ((1 - bright / 0.97f) / 0.28f).coerceIn(0f, 0.8f), Dial.BLACKS to (-dark / 0.14f * 0.8f).coerceIn(-0.7f, 0f),
            Dial.SHADOWS to (light.share(0..50) * 0.75f).coerceIn(0f, 0.38f), Dial.HIGHLIGHTS to -(light.share(236..255) * 2.2f).coerceIn(0f, 0.4f),
            Dial.CONTRAST to ((0.21f - spread) * 1.2f).coerceIn(0f, 0.16f), Dial.WARMTH to warmth, Dial.TINT to tint, Dial.VIBRANCE to ((0.32f - colorful) * 0.9f).coerceIn(0.04f, 0.24f),
            Dial.CLARITY to 0.12f, Dial.SHARPNESS to 0.18f, Dial.DEHAZE to ((dark - 0.12f) * 1.4f).coerceIn(0f, 0.3f),
        )
        changes.entries.fold(before) { adjust, (dial, value) -> adjust.with(dial, (value * 100).roundToInt() / 100f) }
    }

    /** Gives old photos the colors back that they had, by what is left of each of them. */
    fun revive(photo: Bitmap, before: Adjust = Adjust.PLAIN): Adjust = Counts(photo).run {
        if (points.isEmpty()) return before
        fun curve(counts: IntArray): List<Bend> {
            val (dark, middle, bright) = Triple(counts.at(0.006f), counts.at(0.5f), counts.at(0.992f))
            if (bright - dark < 0.1f) return Adjust.STRAIGHT
            // The middle of each color comes halfway to where the middle of all of them is.
            val fair = (light.at(0.5f) - light.at(0.006f)) / (light.at(0.992f) - light.at(0.006f)).coerceAtLeast(0.1f)
            val own = (middle - dark) / (bright - dark)
            val to = (own + (fair - own) * 0.55f).coerceIn(0.2f, 0.8f) * 0.94f + 0.025f
            return listOf(Bend(0f, 0f), Bend(dark.coerceIn(0.004f, 0.6f), 0.02f), Bend(middle.coerceIn(dark + 0.03f, bright - 0.03f), to), Bend(bright.coerceIn(0.2f, 0.996f), 0.97f), Bend(1f, 1f))
        }
        before.with(Channel.RED, curve(red)).with(Channel.GREEN, curve(green)).with(Channel.BLUE, curve(blue)).with(Dial.VIBRANCE, 0.3f).with(Dial.CONTRAST, 0.06f).with(Dial.CLARITY, 0.15f)
    }
}
