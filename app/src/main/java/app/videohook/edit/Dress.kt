package app.videohook.edit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import kotlin.math.roundToInt
import org.json.JSONObject

/** Which part of a picture is used, after it was turned. The edges are parts of its width and height from the top left. */
data class Crop(val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f) {
    val width get() = right - left
    val height get() = bottom - top

    /** The same part of the picture after one more quarter turn to the right. */
    fun turned() = Crop(1 - bottom, left, 1 - top, right)

    /** The same part of the picture in a mirror. */
    fun mirrored() = Crop(1 - right, top, 1 - left, bottom)

    /** The largest part around the middle of this one that is [ratio] times as wide as high, in a picture that is [own] times as wide as high. */
    fun shaped(ratio: Float, own: Float): Crop {
        // How wide the part is for each part of the height.
        val wide = ratio / own
        val high = minOf(1f, 1f / wide)
        val x = ((left + right) / 2).coerceIn(high * wide / 2, 1 - high * wide / 2)
        val y = ((top + bottom) / 2).coerceIn(high / 2, 1 - high / 2)
        return Crop(x - high * wide / 2, y - high / 2, x + high * wide / 2, y + high / 2)
    }

    companion object {
        val WHOLE = Crop()

        /** Less than this can't be held with two fingers. */
        const val LEAST = 0.08f
    }
}

/** Changes to the colors of one clip, each from -1 to 1. */
data class Tune(val light: Float = 0f, val contrast: Float = 0f, val color: Float = 0f, val warmth: Float = 0f) {
    /** What is drawn on the phone's graphics chip and what is drawn without it use the same numbers. */
    fun matrix() = ColorMatrix().apply {
        val all = 1 + light * 0.35f
        setScale(all * (1 + warmth * 0.2f), all * (1 + warmth * 0.02f), all * (1 - warmth * 0.2f), 1f)
        postConcat(ColorMatrix().apply { setSaturation(1 + color) })
        val steep = 1 + contrast * 0.6f
        val base = 127.5f * (1 - steep) + light * 28
        postConcat(ColorMatrix(floatArrayOf(steep, 0f, 0f, 0f, base, 0f, steep, 0f, 0f, base, 0f, 0f, steep, 0f, base, 0f, 0f, 0f, 1f, 0f)))
    }

    companion object {
        val NONE = Tune()
    }
}

/** What is done to the picture of one clip before anything else. */
data class Dress(val turns: Int = 0, val mirrored: Boolean = false, val crop: Crop = Crop.WHOLE, val tune: Tune = Tune.NONE) {
    /** One quarter further to the right. In a mirror that is the other way around. */
    fun turned() = copy(turns = (turns + if (mirrored) 3 else 1) % 4, crop = crop.turned())

    fun flipped() = copy(mirrored = !mirrored, crop = crop.mirrored())

    /** How many times as wide as high a picture is after this, which was [ratio] before. */
    fun ratio(ratio: Float) = (if (turns % 2 == 0) ratio else 1 / ratio) * crop.width / crop.height

    /**
     * Where a point of the finished picture comes from, as x = [0] + [2] * across + [4] * up and y = [1] + [3] * across + [5] * up,
     * with everything between 0 and 1 from the bottom left. This is how the graphics chip counts.
     */
    fun source(): FloatArray {
        fun from(across: Float, up: Float): Pair<Float, Float> {
            var x = crop.left + across * crop.width
            // The crop is counted from the top.
            var y = 1 - crop.bottom + up * crop.height
            if (mirrored) x = 1 - x
            repeat(turns) {
                // A quarter to the right brings the left edge to the top.
                val old = x
                x = 1 - y
                y = old
            }
            return x to y
        }
        val (x, y) = from(0f, 0f)
        val (rightX, rightY) = from(1f, 0f)
        val (upX, upY) = from(0f, 1f)
        return floatArrayOf(x, y, rightX - x, rightY - y, upX - x, upY - y)
    }

    /** [picture] as it looks after this. */
    fun on(picture: Bitmap): Bitmap {
        if (this == NONE) return picture
        val turned = if (turns % 2 == 0) picture.width to picture.height else picture.height to picture.width
        val width = (turned.first * crop.width).roundToInt().coerceAtLeast(1)
        val height = (turned.second * crop.height).roundToInt().coerceAtLeast(1)
        val place = Matrix().apply {
            postTranslate(-picture.width / 2f, -picture.height / 2f)
            postRotate(90f * turns)
            if (mirrored) postScale(-1f, 1f)
            postTranslate(turned.first / 2f - crop.left * turned.first, turned.second / 2f - crop.top * turned.second)
        }
        val result = createBitmap(width, height)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        if (tune != Tune.NONE) paint.colorFilter = ColorMatrixColorFilter(tune.matrix())
        Canvas(result).drawBitmap(picture, place, paint)
        return result
    }

    fun toJson(): JSONObject = JSONObject().put("turns", turns).put("mirrored", mirrored)
        .put("left", crop.left.toDouble()).put("top", crop.top.toDouble()).put("right", crop.right.toDouble()).put("bottom", crop.bottom.toDouble())
        .put("light", tune.light.toDouble()).put("contrast", tune.contrast.toDouble()).put("color", tune.color.toDouble()).put("warmth", tune.warmth.toDouble())

    companion object {
        val NONE = Dress()

        fun fromJson(json: JSONObject) = Dress(
            json.optInt("turns").mod(4), json.optBoolean("mirrored"),
            Crop(json.float("left", 0f), json.float("top", 0f), json.float("right", 1f), json.float("bottom", 1f)).takeIf { it.width > 0 && it.height > 0 } ?: Crop.WHOLE,
            Tune(json.float("light", 0f), json.float("contrast", 0f), json.float("color", 0f), json.float("warmth", 0f)),
        )
    }
}
