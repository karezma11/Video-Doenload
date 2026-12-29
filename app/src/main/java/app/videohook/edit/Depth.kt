package app.videohook.edit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import app.videohook.photo.Fill
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Takes a photo apart into the people in it and what is behind them, so that each can move on its own. */
internal object Depth {
    private const val SIDE = 256

    /** The people in [photo], where [mask] is solid. */
    fun people(photo: Bitmap, mask: Bitmap): Bitmap = createBitmap(photo.width, photo.height).also {
        Canvas(it).run {
            drawBitmap(photo, 0f, 0f, null)
            drawBitmap(mask, null, whole(photo), Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        }
    }

    private fun whole(photo: Bitmap) = RectF(0f, 0f, photo.width.toFloat(), photo.height.toFloat())

    /** Where [mask] is solid and a little more, since the edges of people have some of their colors. */
    fun hole(mask: Bitmap, wide: Int, high: Int): Bitmap = createBitmap(wide, high).also {
        Canvas(it).run {
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            val reach = maxOf(wide, high) * 0.022f
            for (far in listOf(reach, reach / 2)) for (i in 0 until 12) {
                val (x, y) = far * cos(i * 0.5236f) to far * sin(i * 0.5236f)
                drawBitmap(mask, null, RectF(x, y, wide + x, high + y), paint)
            }
            drawBitmap(mask, null, RectF(0f, 0f, wide.toFloat(), high.toFloat()), paint)
        }
    }

    /** [photo] with what [fills] show in the place of the people. */
    fun behind(photo: Bitmap, fills: List<Fill>): Bitmap = photo.copy(Bitmap.Config.ARGB_8888, true).also { copy ->
        val (wide, high) = photo.width to photo.height
        fills.forEach { Canvas(copy).drawBitmap(it.picture, null, RectF(it.left * wide, it.top * high, it.right * wide, it.bottom * high), Paint(Paint.FILTER_BITMAP_FLAG)) }
    }

    /**
     * [photo] without the people. The colors around them flow into their place, which is enough here, since they
     * still stand before nearly all of it.
     */
    fun behind(photo: Bitmap, mask: Bitmap): Bitmap {
        val by = SIDE.toFloat() / maxOf(photo.width, photo.height)
        val (wide, high) = (photo.width * by).roundToInt().coerceAtLeast(2) to (photo.height * by).roundToInt().coerceAtLeast(2)
        val gone = hole(mask, wide, high)
        val points = IntArray(wide * high).also { photo.scale(wide, high).getPixels(it, 0, wide, 0, 0, wide, high) }
        val holes = IntArray(wide * high).also { gone.getPixels(it, 0, wide, 0, 0, wide, high) }
        val level = Level(wide, high)
        for (i in points.indices) {
            val seen = if ((holes[i] ushr 24) > 40) 0f else 1f
            for (color in 0 until 3) level.colors[i * 4 + color] = seen * ((points[i] shr (16 - 8 * color)) and 0xFF)
            level.colors[i * 4 + 3] = seen
        }
        level.fill()
        val filled = Bitmap.createBitmap(IntArray(points.size) { i ->
            fun color(at: Int) = level.colors[i * 4 + at].roundToInt().coerceIn(0, 255)
            // Only where something is gone, with an edge as soft as the mask.
            val alpha = holes[i] ushr 24
            (alpha shl 24) or (color(0) shl 16) or (color(1) shl 8) or color(2)
        }, wide, high, Bitmap.Config.ARGB_8888)
        return photo.copy(Bitmap.Config.ARGB_8888, true).also { Canvas(it).drawBitmap(filled, null, whole(photo), Paint(Paint.FILTER_BITMAP_FLAG)) }
    }

    /** A picture whose fourth color says how much is known of each point. */
    private class Level(val wide: Int, val high: Int) {
        val colors = FloatArray(wide * high * 4)

        /** What is unknown gets the mean of what is known around it, from farther and farther away. */
        fun fill() {
            if (wide > 1 || high > 1) {
                val smaller = Level((wide + 1) / 2, (high + 1) / 2)
                for (y in 0 until high) for (x in 0 until wide) for (color in 0 until 4) {
                    smaller.colors[((y / 2) * smaller.wide + x / 2) * 4 + color] += colors[(y * wide + x) * 4 + color]
                }
                for (i in 0 until smaller.wide * smaller.high) {
                    val known = smaller.colors[i * 4 + 3]
                    if (known > 1) for (color in 0 until 4) smaller.colors[i * 4 + color] /= known
                }
                smaller.fill()
                for (y in 0 until high) for (x in 0 until wide) {
                    val at = (y * wide + x) * 4
                    val missing = 1 - colors[at + 3]
                    if (missing <= 0) continue
                    // Between the four nearest ones, so that no squares can be seen.
                    val (px, py) = ((x + 0.5f) / 2 - 0.5f).coerceIn(0f, smaller.wide - 1f) to ((y + 0.5f) / 2 - 0.5f).coerceIn(0f, smaller.high - 1f)
                    val (left, top) = px.toInt() to py.toInt()
                    val (right, bottom) = minOf(left + 1, smaller.wide - 1) to minOf(top + 1, smaller.high - 1)
                    for (color in 0 until 3) {
                        fun of(column: Int, row: Int) = smaller.colors[(row * smaller.wide + column) * 4 + color]
                        val above = of(left, top) + (of(right, top) - of(left, top)) * (px - left)
                        val below = of(left, bottom) + (of(right, bottom) - of(left, bottom)) * (px - left)
                        colors[at + color] += missing * (above + (below - above) * (py - top))
                    }
                    colors[at + 3] = 1f
                }
            }
        }
    }
}
