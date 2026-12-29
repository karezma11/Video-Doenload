package app.videohook.photo

import android.graphics.Matrix
import app.videohook.edit.Crop
import app.videohook.edit.float
import kotlin.math.roundToInt
import org.json.JSONObject

/**
 * How a photo stands behind its frame, and which part of it is seen. First it is put into a mirror, then it is turned, then it leans,
 * and in the end it is cropped. A photo that leans is made larger, so that its corners never show.
 */
data class Pose(
    /** Quarters to the right. */
    val turns: Int = 0,
    val mirrored: Boolean = false,
    /** To the right, in degrees. */
    val lean: Float = 0f,
    /** How much the right and the upper side come closer, from -1 to 1. This makes houses stand upright again. */
    val across: Float = 0f,
    val upright: Float = 0f,
    val crop: Crop = Crop.WHOLE,
) {
    val isStraight get() = lean == 0f && across == 0f && upright == 0f

    fun turned() = copy(turns = (turns + 1) % 4, crop = crop.turned(), across = upright, upright = -across)

    /** In a mirror that stands next to the photo as it is seen now. */
    fun flipped() = copy(mirrored = !mirrored, turns = (4 - turns) % 4, crop = crop.mirrored(), lean = -lean, across = -across)

    /** How large all of it is after it was turned. */
    fun turned(width: Int, height: Int): Pair<Int, Int> = if (turns % 2 == 0) width to height else height to width

    /** How large the part is that is seen, out of [width] by [height] points. */
    fun size(width: Int, height: Int): Pair<Int, Int> {
        val (wide, high) = turned(width, height)
        return (wide * crop.width).roundToInt().coerceAtLeast(1) to (high * crop.height).roundToInt().coerceAtLeast(1)
    }

    /** Where each point of a photo of [width] by [height] is found in a picture of what is seen, that is [shownWidth] by [shownHeight]. */
    fun matrix(width: Float, height: Float, shownWidth: Float, shownHeight: Float): Matrix = Matrix().apply {
        val (wide, high) = if (turns % 2 == 0) width to height else height to width
        postTranslate(-width / 2, -height / 2)
        if (mirrored) postScale(-1f, 1f)
        postRotate(90f * turns)
        if (!isStraight) {
            val (x, y) = wide / 2 to high / 2
            val corners = floatArrayOf(-x, -y, x, -y, x, y, -x, y)
            val (left, right) = -across * DEEP * y to across * DEEP * y
            val (top, bottom) = upright * DEEP * x to -upright * DEEP * x
            postConcat(Matrix().apply { setPolyToPoly(corners, 0, floatArrayOf(-x - top, -y - left, x + top, -y - right, x + bottom, y + right, -x - bottom, y + left), 0, 4) })
            postRotate(lean)
            val larger = cover(this, width, height, x, y)
            postScale(larger, larger)
        }
        postTranslate(wide / 2 - crop.left * wide, high / 2 - crop.top * high)
        postScale(shownWidth / (wide * crop.width), shownHeight / (high * crop.height))
    }

    /** How many times as large a photo has to be to fill a frame that reaches [x] and [y] from the middle, when it was moved by [moved]. */
    private fun cover(moved: Matrix, width: Float, height: Float, x: Float, y: Float): Float {
        val back = Matrix().also { if (!moved.invert(it)) return 1f }
        fun fills(times: Float): Boolean {
            val corners = floatArrayOf(-x, -y, x, -y, x, y, -x, y).also { for (i in it.indices) it[i] /= times }
            back.mapPoints(corners)
            return (0..3).all { corners[it * 2] in -EDGE..width + EDGE && corners[it * 2 + 1] in -EDGE..height + EDGE }
        }
        if (fills(1f)) return 1f
        var (less, more) = 1f to 8f
        repeat(18) { ((less + more) / 2).let { if (fills(it)) more = it else less = it } }
        return more
    }

    fun toJson(): JSONObject = JSONObject().put("turns", turns).put("mirrored", mirrored).put("lean", lean.toDouble()).put("across", across.toDouble()).put("upright", upright.toDouble())
        .put("left", crop.left.toDouble()).put("top", crop.top.toDouble()).put("right", crop.right.toDouble()).put("bottom", crop.bottom.toDouble())

    companion object {
        val PLAIN = Pose()
        private const val DEEP = 0.3f
        private const val EDGE = 0.01f

        fun fromJson(json: JSONObject) = Pose(
            json.optInt("turns").mod(4), json.optBoolean("mirrored"), json.float("lean", 0f).coerceIn(-45f, 45f), json.float("across", 0f).coerceIn(-1f, 1f), json.float("upright", 0f).coerceIn(-1f, 1f),
            Crop(json.float("left", 0f), json.float("top", 0f), json.float("right", 1f), json.float("bottom", 1f)).takeIf { it.width > 0 && it.height > 0 } ?: Crop.WHOLE,
        )
    }
}
