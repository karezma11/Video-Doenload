package app.videohook.photo

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Pictures of where the skin, the teeth and red eyes are in a photo. There are none of what can't be seen in it. */
internal class FaceMaps(val skin: Bitmap, val teeth: Bitmap?, val eyes: Bitmap?) {
    companion object {
        /** Enough for the eyes of people who stand further away. */
        private const val LONGEST = 2_048f

        private val OVAL = intArrayOf(10, 338, 297, 332, 284, 251, 389, 356, 454, 323, 361, 288, 397, 365, 379, 378, 400, 377, 152, 148, 176, 149, 150, 136, 172, 58, 132, 93, 234, 127, 162, 21, 54, 103, 67, 109)
        private val EYES = listOf(
            intArrayOf(263, 249, 390, 373, 374, 380, 381, 382, 362, 398, 384, 385, 386, 387, 388, 466),
            intArrayOf(33, 7, 163, 144, 145, 153, 154, 155, 133, 173, 157, 158, 159, 160, 161, 246),
        )
        private val BROWS = listOf(intArrayOf(276, 283, 282, 295, 285, 336, 296, 334, 293, 300), intArrayOf(46, 53, 52, 65, 55, 107, 66, 105, 63, 70))
        private val LIPS = intArrayOf(61, 146, 91, 181, 84, 17, 314, 405, 321, 375, 291, 409, 270, 269, 267, 0, 37, 39, 40, 185)
        private val MOUTH = intArrayOf(78, 95, 88, 178, 87, 14, 317, 402, 318, 324, 308, 415, 310, 311, 312, 13, 82, 81, 80, 191)

        /** The middle of each iris, and a point at its edge. */
        private val IRISES = listOf(468 to 469, 473 to 474)

        fun of(photo: Bitmap, faces: List<Features>): FaceMaps {
            val by = minOf(1f, LONGEST / maxOf(photo.width, photo.height))
            val (wide, high) = (photo.width * by).roundToInt().coerceAtLeast(1) to (photo.height * by).roundToInt().coerceAtLeast(1)
            val small = if (by == 1f) photo else photo.scale(wide, high)
            fun Features.outline(around: IntArray) = Path().apply {
                around.forEachIndexed { at, point -> this@outline[point].let { (x, y) -> if (at == 0) moveTo(x * wide, y * high) else lineTo(x * wide, y * high) } }
                close()
            }
            fun Features.width() = this[454].let { (ax, ay) -> this[234].let { (bx, by) -> hypot((ax - bx) * wide, (ay - by) * high) } }

            val skin = createBitmap(wide, high)
            Canvas(skin).run {
                faces.forEach { face ->
                    val size = face.width()
                    // The outline of the model ends at the edge of the face, where hair may already begin.
                    val soft = (size * 0.045f).coerceAtLeast(1f)
                    drawPath(face.outline(OVAL), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; maskFilter = BlurMaskFilter(soft, BlurMaskFilter.Blur.INNER) })
                    val without = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.WHITE
                        style = Paint.Style.FILL_AND_STROKE
                        strokeWidth = size * 0.025f
                        strokeJoin = Paint.Join.ROUND
                        maskFilter = BlurMaskFilter((size * 0.018f).coerceAtLeast(0.6f), BlurMaskFilter.Blur.NORMAL)
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
                    }
                    (EYES + BROWS + LIPS).forEach { drawPath(face.outline(it), without) }
                }
            }
            val teeth = createBitmap(wide, high)
            Canvas(teeth).run { faces.forEach { drawPath(it.outline(MOUTH), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }) } }
            val eyes = createBitmap(wide, high)
            Canvas(eyes).run {
                faces.forEach { face ->
                    IRISES.forEach { (middle, edge) ->
                        val (x, y) = face[middle]
                        val (ex, ey) = face[edge]
                        drawCircle(x * wide, y * high, hypot((x - ex) * wide, (y - ey) * high) * 1.15f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
                    }
                }
            }
            return FaceMaps(
                skin,
                only(teeth, small) { red, green, blue ->
                    val most = maxOf(red, green, blue)
                    val least = minOf(red, green, blue)
                    // Lips and gums are red, and between the teeth it is dark.
                    ((most - 0.3f) / 0.2f).coerceIn(0f, 1f) * ((0.45f - (most - least) / most.coerceAtLeast(0.01f)) / 0.15f).coerceIn(0f, 1f) * ((0.16f - (red - green)) / 0.08f).coerceIn(0f, 1f)
                },
                only(eyes, small) { red, green, blue -> ((red - 1.45f * maxOf(green, blue)) / 0.12f).coerceIn(0f, 1f) * ((red - 0.22f) / 0.1f).coerceIn(0f, 1f) },
            )
        }

        /** What is left of [mask] where the colors of [photo] are as they should be. Null when that is next to nothing. */
        private fun only(mask: Bitmap, photo: Bitmap, right: (Float, Float, Float) -> Float): Bitmap? {
            val (wide, high) = mask.width to mask.height
            val points = IntArray(wide * high).also { mask.getPixels(it, 0, wide, 0, 0, wide, high) }
            val colors = IntArray(wide)
            val parts = Plane(wide, high)
            var sum = 0f
            for (y in 0 until high) {
                photo.getPixels(colors, 0, wide, 0, y, wide, 1)
                for (x in 0 until wide) {
                    val inside = points[y * wide + x] ushr 24
                    if (inside == 0) continue
                    val color = colors[x]
                    parts.values[y * wide + x] = inside / 255f * right(((color shr 16) and 0xFF) / 255f, ((color shr 8) and 0xFF) / 255f, (color and 0xFF) / 255f)
                    sum += parts.values[y * wide + x]
                }
            }
            if (sum < 6) return null
            val soft = parts.mean(1)
            for (i in points.indices) points[i] = Color.argb((soft.values[i] * 255).roundToInt().coerceIn(0, 255), 255, 255, 255)
            return Bitmap.createBitmap(points, wide, high, Bitmap.Config.ARGB_8888)
        }
    }
}
