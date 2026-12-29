package app.videohook.photo

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import app.videohook.data.mapObjects
import app.videohook.data.text
import app.videohook.data.toJsonArray
import app.videohook.edit.float
import app.videohook.edit.one
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/** One movement of a finger over the photo. */
data class Stroke(
    /** Across and down, one after the other, as parts of the photo. */
    val points: List<Float>,
    /** How wide it is, as a part of the photo's shorter side. */
    val size: Float,
    /** From a hard edge to one that only begins in the middle, between 0 and 1. */
    val soft: Float = 0.5f,
    val erase: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().put("points", JSONArray(points.map { (it * FINE).roundToInt() })).put("size", size.toDouble()).put("soft", soft.toDouble()).put("erase", erase)

    companion object {
        /** Nobody's finger is more exact than this. */
        private const val FINE = 10_000f

        fun fromJson(json: JSONObject): Stroke? {
            val points = json.optJSONArray("points")?.floats()?.map { it / FINE }?.takeIf { it.size > 1 && it.size % 2 == 0 } ?: return null
            return Stroke(points, json.float("size", 0.1f), json.float("soft", 0.5f), json.optBoolean("erase"))
        }
    }
}

/** A part of a photo. All places are parts of its width and height, before it was turned or cropped. */
data class Area(
    val kind: Kind,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    /** How far it reaches from there, as parts of the photo's shorter side. */
    val wide: Float = 0.3f,
    val high: Float = 0.3f,
    val turn: Float = 0f,
    val soft: Float = 0.6f,
    val inverted: Boolean = false,
    val strokes: List<Stroke> = emptyList(),
    /** Where the picture of an area is that was found and not drawn. */
    val file: String? = null,
) {
    enum class Kind {
        /** Only what was painted. */
        BRUSH, CIRCLE,

        /** Everything above a line, and everything around a line. */
        SLOPE, BAND,

        /** Something that was found in the photo. Strokes add to it and take away from it. */
        FOUND
    }

    /** A picture of it, for a photo of [width] by [height]. What belongs to it is white, everything else can be seen through. */
    fun paint(width: Int, height: Int, open: (String) -> Bitmap?): Bitmap {
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        val side = minOf(width, height).toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { color = Color.WHITE }
        val inner = (1 - soft).coerceIn(0f, 0.999f)
        val place = Matrix().apply { setRotate(turn); postTranslate(x * width, y * height) }
        when (kind) {
            Kind.BRUSH -> Unit
            Kind.FOUND -> file?.let(open)?.let { canvas.drawBitmap(it, null, android.graphics.RectF(0f, 0f, width.toFloat(), height.toFloat()), paint) }
            Kind.CIRCLE -> {
                place.preScale(wide * side, high * side)
                paint.shader = RadialGradient(0f, 0f, 1f, SMOOTH, FloatArray(SMOOTH.size) { inner + (1 - inner) * it / (SMOOTH.size - 1) }, Shader.TileMode.CLAMP).apply { setLocalMatrix(place) }
                canvas.drawPaint(paint)
            }
            Kind.SLOPE -> {
                place.preScale(1f, high * side)
                paint.shader = LinearGradient(0f, -1f, 0f, 1f, SMOOTH, null, Shader.TileMode.CLAMP).apply { setLocalMatrix(place) }
                canvas.drawPaint(paint)
            }
            Kind.BAND -> {
                place.preScale(1f, high * side)
                val steps = FloatArray(SMOOTH.size) { (inner + (1 - inner) * it / (SMOOTH.size - 1)) / 2 }
                paint.shader = LinearGradient(0f, -1f, 0f, 1f, SMOOTH.reversedArray() + SMOOTH, FloatArray(steps.size) { 0.5f - steps[steps.lastIndex - it] } + FloatArray(steps.size) { 0.5f + steps[it] }, Shader.TileMode.CLAMP)
                    .apply { setLocalMatrix(place) }
                canvas.drawPaint(paint)
            }
        }
        if (inverted) canvas.drawColor(Color.WHITE, PorterDuff.Mode.XOR)
        strokes.forEach { canvas.draw(it, width, height) }
        return bitmap
    }

    fun toJson(): JSONObject = JSONObject().put("kind", kind.name).put("x", x.toDouble()).put("y", y.toDouble()).put("wide", wide.toDouble()).put("high", high.toDouble()).put("turn", turn.toDouble())
        .put("soft", soft.toDouble()).put("inverted", inverted).put("strokes", strokes.toJsonArray(Stroke::toJson)).putOpt("file", file)

    companion object {
        /** From white to nothing, without an edge at either end. */
        private val SMOOTH = IntArray(9) { val t = it / 8f; Color.argb((255 * (1 - t * t * (3 - 2 * t))).roundToInt(), 255, 255, 255) }

        fun fromJson(json: JSONObject) = Area(
            json.one("kind", Kind.BRUSH), json.float("x", 0.5f), json.float("y", 0.5f), json.float("wide", 0.3f), json.float("high", 0.3f), json.float("turn", 0f), json.float("soft", 0.6f),
            json.optBoolean("inverted"), json.optJSONArray("strokes").mapObjects(Stroke::fromJson), json.text("file"),
        )
    }
}

/** Paints [stroke] in white over a picture of [width] by [height], or takes away what is there. */
internal fun Canvas.draw(stroke: Stroke, width: Int, height: Int) {
    val size = (stroke.size * minOf(width, height)).coerceAtLeast(1f)
    val soft = size * 0.5f * stroke.soft
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = (size - soft).coerceAtLeast(1f)
        if (soft > 0.6f) maskFilter = BlurMaskFilter(soft, BlurMaskFilter.Blur.NORMAL)
        if (stroke.erase) xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }
    val points = stroke.points
    val path = Path().apply {
        moveTo(points[0] * width, points[1] * height)
        // A touch without any movement is a dot.
        if (points.size == 2) lineTo(points[0] * width + 0.1f, points[1] * height)
        for (i in 2 until points.size - 1 step 2) {
            // Through the middle between two points and bent at each of them, so that quick movements have no corners.
            val (fromX, fromY) = points[i - 2] * width to points[i - 1] * height
            val (toX, toY) = points[i] * width to points[i + 1] * height
            quadTo(fromX, fromY, (fromX + toX) / 2, (fromY + toY) / 2)
        }
        if (points.size > 2) lineTo(points[points.size - 2] * width, points.last() * height)
    }
    drawPath(path, paint)
}
