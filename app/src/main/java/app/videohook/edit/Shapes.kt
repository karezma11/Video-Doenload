package app.videohook.edit

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import kotlin.math.cos
import kotlin.math.sin

/** What frames and things in the air are drawn from. */

internal fun filled(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

internal fun stroked(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color
    style = Paint.Style.STROKE
    strokeWidth = width
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
}

internal fun isLight(color: Int): Boolean = Color.red(color) * 0.299 + Color.green(color) * 0.587 + Color.blue(color) * 0.114 > 150

internal fun blend(from: Int, to: Int, part: Float): Int {
    fun mix(a: Int, b: Int) = (a + (b - a) * part).toInt()
    return Color.rgb(mix(Color.red(from), Color.red(to)), mix(Color.green(from), Color.green(to)), mix(Color.blue(from), Color.blue(to)))
}

/** [color] with only [part] of it left. */
internal fun faint(color: Int, part: Float): Int = (color and 0xFFFFFF) or ((part * 255).toInt() shl 24)

internal fun star(x: Float, y: Float, size: Float, points: Int, waist: Float) = Path().apply {
    for (i in 0 until points * 2) {
        val far = if (i % 2 == 0) size else size * waist
        val turn = Math.PI * i / points - Math.PI / 2
        val atX = x + far * cos(turn).toFloat()
        val atY = y + far * sin(turn).toFloat()
        if (i == 0) moveTo(atX, atY) else lineTo(atX, atY)
    }
    close()
}

/** A star with four long rays and a soft waist, like a reflection. */
internal fun glint(x: Float, y: Float, size: Float) = Path().apply {
    moveTo(x, y - size)
    quadTo(x + size * 0.09f, y - size * 0.09f, x + size, y)
    quadTo(x + size * 0.09f, y + size * 0.09f, x, y + size)
    quadTo(x - size * 0.09f, y + size * 0.09f, x - size, y)
    quadTo(x - size * 0.09f, y - size * 0.09f, x, y - size)
    close()
}

/** A heart in a square that is [size] wide. */
internal fun heart(size: Float) = Path().apply {
    moveTo(0.5f, 0.92f)
    cubicTo(-0.18f, 0.48f, 0.08f, -0.06f, 0.5f, 0.26f)
    cubicTo(0.92f, -0.06f, 1.18f, 0.48f, 0.5f, 0.92f)
    close()
    transform(Matrix().apply { setScale(size, size) })
}

internal fun crescent(x: Float, y: Float, size: Float) = Path().apply {
    addCircle(x, y, size, Path.Direction.CW)
    op(Path().apply { addCircle(x + size * 0.42f, y - size * 0.12f, size * 0.82f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
}

/** A pointed leaf from where it grows to [size] above, before any turn. */
internal fun leaf(size: Float, wide: Float = 0.3f) = Path().apply {
    moveTo(0f, 0f)
    cubicTo(size * wide * 1.4f, -size * 0.3f, size * wide, -size * 0.75f, 0f, -size)
    cubicTo(-size * wide, -size * 0.75f, -size * wide * 1.4f, -size * 0.3f, 0f, 0f)
    close()
}

internal fun Canvas.leaf(x: Float, y: Float, size: Float, turn: Float, color: Int) = withTranslation(x, y) {
    withRotation(turn) {
        val paint = filled(color)
        paint.shader = LinearGradient(-size * 0.3f, 0f, size * 0.3f, 0f, blend(color, Color.WHITE, 0.2f), blend(color, Color.BLACK, 0.18f), Shader.TileMode.CLAMP)
        drawPath(leaf(size), paint)
        drawLine(0f, 0f, 0f, -size * 0.86f, stroked(faint(blend(color, Color.WHITE, 0.6f), 0.55f), size * 0.02f))
    }
}

/** A flower that opens towards the one who looks at it, [size] from its middle to the end of a petal. */
internal fun Canvas.flower(x: Float, y: Float, size: Float, color: Int, turn: Float = 0f, petals: Int = 6) = withTranslation(x, y) {
    val petal = Path().apply {
        moveTo(0f, 0f)
        cubicTo(size * 0.62f, -size * 0.35f, size * 0.42f, -size * 1.02f, 0f, -size * 0.96f)
        cubicTo(-size * 0.42f, -size * 1.02f, -size * 0.62f, -size * 0.35f, 0f, 0f)
        close()
    }
    for (layer in 0..1) {
        val scale = 1f - 0.36f * layer
        val shade = blend(color, Color.WHITE, 0.16f + 0.2f * layer)
        val paint = filled(shade)
        paint.shader = RadialGradient(0f, 0f, size, intArrayOf(blend(color, Color.BLACK, 0.22f), color, shade), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        val edge = stroked(faint(blend(color, Color.BLACK, 0.35f), 0.28f), size * 0.015f)
        for (i in 0 until petals) withRotation(turn + (i + layer * 0.5f) * 360f / petals) {
            scale(scale, scale)
            drawPath(petal, paint)
            drawPath(petal, edge)
        }
    }
    drawCircle(0f, 0f, size * 0.17f, filled(0xFFF0C05A.toInt()))
    for (i in 0 until 9) drawCircle(size * 0.14f * cos(i * 0.7f), size * 0.14f * sin(i * 0.7f), size * 0.032f, filled(0xFFC98A2E.toInt()))
}

internal fun Canvas.balloon(x: Float, y: Float, size: Float, color: Int) {
    val string = Path().apply { moveTo(x, y + size * 1.2f); cubicTo(x + size * 0.5f, y + size * 1.8f, x - size * 0.4f, y + size * 2.3f, x + size * 0.1f, y + size * 3f) }
    drawPath(string, stroked(0x90FFFFFF.toInt(), size * 0.03f))
    drawPath(Path().apply { moveTo(x, y + size * 1.12f); lineTo(x + size * 0.13f, y + size * 1.28f); lineTo(x - size * 0.13f, y + size * 1.28f); close() }, filled(blend(color, Color.BLACK, 0.2f)))
    val body = filled(color)
    body.shader = RadialGradient(x - size * 0.32f, y - size * 0.4f, size * 1.7f, intArrayOf(blend(color, Color.WHITE, 0.55f), color, blend(color, Color.BLACK, 0.28f)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
    drawPath(Path().apply {
        moveTo(x, y + size * 1.18f)
        cubicTo(x + size * 1.15f, y + size * 0.5f, x + size * 1.15f, y - size * 1.12f, x, y - size * 1.12f)
        cubicTo(x - size * 1.15f, y - size * 1.12f, x - size * 1.15f, y + size * 0.5f, x, y + size * 1.18f)
        close()
    }, body)
    withRotation(28f, x - size * 0.4f, y - size * 0.55f) { drawOval(RectF(x - size * 0.52f, y - size * 0.78f, x - size * 0.3f, y - size * 0.34f), filled(0x90FFFFFF.toInt())) }
}

/** The outline of [sheet], as if it was torn by hand. */
internal fun torn(sheet: RectF, depth: Float, steps: Int = 46): Path = Path().apply {
    var seed = 11
    fun edge(fromX: Float, fromY: Float, toX: Float, toY: Float) {
        for (i in 0 until steps) {
            val part = i / steps.toFloat()
            val off = (chance(seed++) - 0.5f) * depth * 2
            val across = fromX == toX
            val x = fromX + (toX - fromX) * part + if (across) off else 0f
            val y = fromY + (toY - fromY) * part + if (across) 0f else off
            if (isEmpty) moveTo(x, y) else lineTo(x, y)
        }
    }
    edge(sheet.left, sheet.top, sheet.right, sheet.top)
    edge(sheet.right, sheet.top, sheet.right, sheet.bottom)
    edge(sheet.right, sheet.bottom, sheet.left, sheet.bottom)
    edge(sheet.left, sheet.bottom, sheet.left, sheet.top)
    close()
}
