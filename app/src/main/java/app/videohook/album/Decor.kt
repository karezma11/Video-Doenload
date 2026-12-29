package app.videohook.album

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.withRotation
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import app.videohook.edit.balloon
import app.videohook.edit.blend
import app.videohook.edit.chance
import app.videohook.edit.crescent
import app.videohook.edit.faint
import app.videohook.edit.filled
import app.videohook.edit.flower
import app.videohook.edit.glint
import app.videohook.edit.heart
import app.videohook.edit.leaf
import app.videohook.edit.star
import app.videohook.edit.stroked

/** What decorates albums. */
internal object Decor {
    /** Decorates two corners of a page that lie across from each other, small enough to leave the photos alone. */
    fun Canvas.corners(kind: AlbumKind, theme: Theme, w: Float, h: Float) {
        val side = minOf(w, h)
        val size = side * 0.15f
        when (kind) {
            AlbumKind.WEDDING, AlbumKind.ENGAGEMENT, AlbumKind.FAMILY -> {
                corner(kind, theme, size)
                withRotation(180f, w / 2, h / 2) { corner(kind, theme, size) }
            }

            // These have an up and a down.
            AlbumKind.RAMADAN -> {
                lantern(side * 0.05f, side * 0.022f, side * 0.028f, theme.accent)
                lantern(w - side * 0.05f, side * 0.03f, side * 0.022f, theme.accent)
                drawPath(crescent(side * 0.045f, h - side * 0.045f, side * 0.022f), filled(theme.accent))
                drawPath(star(w - side * 0.045f, h - side * 0.045f, side * 0.018f, 8, 0.62f), filled(theme.accent))
            }

            AlbumKind.PILGRIMAGE -> {
                val line = RectF(side * 0.024f, side * 0.024f, w - side * 0.024f, h - side * 0.024f)
                drawRect(line, stroked(faint(theme.accent, 0.6f), side * 0.0022f))
                for (x in listOf(line.left, line.right)) for (y in listOf(line.top, line.bottom)) {
                    drawCircle(x, y, side * 0.02f, filled(theme.paper))
                    drawPath(star(x, y, side * 0.017f, 8, 0.62f), filled(theme.accent))
                }
            }

            else -> {
                corner(kind, theme, size)
                withTranslation(w, h) { withScale(-1f, -1f) { small(kind, theme, size) } }
            }
        }
    }

    /** What grows out of the upper left corner. */
    fun Canvas.corner(kind: AlbumKind, theme: Theme, size: Float) {
        when (kind) {
            AlbumKind.WEDDING, AlbumKind.ENGAGEMENT -> bouquet(theme, size)
            AlbumKind.FAMILY -> branch(0f, size * 0.95f, size * 0.95f, 0f, theme.accent, size)
            AlbumKind.NEWBORN -> {
                cloud(size * 0.36f, size * 0.24f, size * 0.42f, 0xFFFFFFFF.toInt(), theme.accent)
                drawPath(star(size * 0.8f, size * 0.17f, size * 0.09f, 5, 0.48f), filled(theme.second))
                drawPath(star(size * 0.16f, size * 0.68f, size * 0.07f, 5, 0.48f), filled(theme.second))
            }

            AlbumKind.BIRTHDAY -> confetti(size, theme, 14)
            AlbumKind.TRAVEL -> {
                route(size * 0.08f, size * 0.95f, size * 0.98f, size * 0.12f, theme.accent, size * 0.02f)
                plane(size * 0.98f, size * 0.12f, size * 0.13f, 62f, theme.second)
            }

            AlbumKind.GRADUATION -> {
                drawLine(size * 0.1f, size * 0.1f, size * 0.9f, size * 0.1f, stroked(theme.accent, size * 0.018f))
                drawLine(size * 0.1f, size * 0.1f, size * 0.1f, size * 0.9f, stroked(theme.accent, size * 0.018f))
                drawPath(star(size * 0.1f, size * 0.1f, size * 0.075f, 5, 0.45f), filled(theme.accent))
            }

            AlbumKind.FRIENDS -> {
                withRotation(-42f, size * 0.24f, size * 0.24f) { tape(size * 0.24f, size * 0.24f, size * 0.95f, size * 0.17f, theme.second) }
                drawPath(star(size * 0.86f, size * 0.16f, size * 0.07f, 5, 0.5f), filled(theme.accent))
            }

            AlbumKind.LOVE -> for ((x, y, big) in listOf(Triple(0.1f, 0.12f, 0.26f), Triple(0.42f, 0.08f, 0.14f), Triple(0.08f, 0.46f, 0.12f), Triple(0.66f, 0.12f, 0.09f))) {
                withTranslation(size * x, size * y) { drawPath(heart(size * big), filled(if (big > 0.2f) theme.accent else theme.second)) }
            }

            AlbumKind.YEAR -> drawRect(0f, size * 0.24f, size * 0.09f, size * 0.95f, filled(theme.accent))
            AlbumKind.RAMADAN, AlbumKind.PILGRIMAGE -> Unit
        }
    }

    private fun Canvas.small(kind: AlbumKind, theme: Theme, size: Float) {
        when (kind) {
            AlbumKind.BIRTHDAY -> confetti(size, theme, 9)
            AlbumKind.NEWBORN -> for ((x, y) in listOf(0.18f to 0.16f, 0.5f to 0.12f, 0.14f to 0.5f)) drawCircle(size * x, size * y, size * 0.05f, filled(theme.accent))
            AlbumKind.GRADUATION -> {
                drawLine(size * 0.1f, size * 0.1f, size * 0.9f, size * 0.1f, stroked(theme.accent, size * 0.018f))
                drawLine(size * 0.1f, size * 0.1f, size * 0.1f, size * 0.9f, stroked(theme.accent, size * 0.018f))
            }

            AlbumKind.FRIENDS -> withRotation(-42f, size * 0.2f, size * 0.2f) { tape(size * 0.2f, size * 0.2f, size * 0.8f, size * 0.15f, theme.accent) }
            AlbumKind.LOVE -> withTranslation(size * 0.1f, size * 0.1f) { withRotation(180f, size * 0.09f, size * 0.09f) { drawPath(heart(size * 0.18f), filled(theme.second)) } }
            AlbumKind.YEAR -> drawRect(0f, size * 0.24f, size * 0.09f, size * 0.95f, filled(theme.second))
            else -> Unit
        }
    }

    fun Canvas.bouquet(theme: Theme, size: Float) {
        val green = 0xFF8FA584.toInt()
        for ((x, y, long, turn) in listOf(listOf(0.3f, 0.2f, 0.62f, 78f), listOf(0.2f, 0.32f, 0.62f, 172f), listOf(0.3f, 0.3f, 0.46f, 128f), listOf(0.42f, 0.14f, 0.4f, 108f), listOf(0.14f, 0.44f, 0.4f, 146f))) leaf(size * x, size * y, size * long, turn, green)
        flower(size * 0.5f, size * 0.13f, size * 0.17f, blend(theme.second, Color.WHITE, 0.4f), 20f)
        flower(size * 0.13f, size * 0.52f, size * 0.16f, blend(theme.second, Color.WHITE, 0.4f), 50f)
        flower(size * 0.22f, size * 0.22f, size * 0.27f, theme.second, 8f, petals = 7)
    }

    /** A branch from one point to another, with leaves on both sides. */
    fun Canvas.branch(fromX: Float, fromY: Float, toX: Float, toY: Float, color: Int, size: Float) {
        val (bendX, bendY) = size * 0.16f to size * 0.16f
        drawPath(Path().apply { moveTo(fromX, fromY); quadTo(bendX, bendY, toX, toY) }, stroked(blend(color, Color.BLACK, 0.2f), size * 0.014f))
        for (i in 1..8) {
            val part = i / 9f
            fun at(a: Float, b: Float, c: Float) = (1 - part) * (1 - part) * a + 2 * part * (1 - part) * b + part * part * c
            val (x, y) = at(fromX, bendX, toX) to at(fromY, bendY, toY)
            val along = 0f + 90f * part
            leaf(x, y, size * 0.2f, along + if (i % 2 == 0) 48f else -34f, if (i % 3 == 0) blend(color, Color.WHITE, 0.24f) else color)
        }
    }

    /** Pieces as large as [size] needs them, which fall over a place that is [wide], more of them near its top. */
    fun Canvas.confetti(size: Float, theme: Theme, count: Int, wide: Float = size) {
        val colors = listOf(theme.accent, theme.second, 0xFF4FA3C8.toInt(), 0xFF8E72C9.toInt(), 0xFF5FB59A.toInt())
        for (i in 0 until count) {
            val (x, y) = wide * chance(i * 7 + 1) to size * chance(i * 7 + 2) * (1 - 0.75f * chance(i * 7 + 1))
            val big = size * (0.035f + 0.035f * chance(i * 7 + 3))
            withRotation(360 * chance(i * 7 + 4), x, y) {
                if (i % 3 == 0) drawCircle(x, y, big * 0.7f, filled(colors[i % colors.size])) else drawRect(x - big, y - big * 0.45f, x + big, y + big * 0.45f, filled(colors[i % colors.size]))
            }
        }
    }

    fun Canvas.cloud(x: Float, y: Float, wide: Float, color: Int, edge: Int) {
        val shape = Path()
        for ((atX, atY, far) in listOf(Triple(-0.3f, 0.06f, 0.2f), Triple(-0.06f, -0.1f, 0.28f), Triple(0.24f, 0f, 0.22f))) shape.op(Path().apply { addCircle(x + atX * wide, y + atY * wide, far * wide, Path.Direction.CW) }, Path.Op.UNION)
        shape.op(Path().apply { addRoundRect(RectF(x - 0.5f * wide, y + 0.02f * wide, x + 0.46f * wide, y + 0.24f * wide), 0.11f * wide, 0.11f * wide, Path.Direction.CW) }, Path.Op.UNION)
        drawPath(shape, filled(color))
        drawPath(shape, stroked(faint(edge, 0.6f), wide * 0.02f))
    }

    /** A lantern that hangs from the upper edge, with its middle at [x]. */
    fun Canvas.lantern(x: Float, top: Float, size: Float, color: Int) {
        drawLine(x, 0f, x, top, stroked(color, size * 0.08f))
        val metal = filled(color).apply { shader = LinearGradient(x - size, 0f, x + size, 0f, intArrayOf(blend(color, Color.BLACK, 0.25f), blend(color, Color.WHITE, 0.35f), blend(color, Color.BLACK, 0.25f)), null, Shader.TileMode.CLAMP) }
        drawPath(Path().apply { moveTo(x, top); quadTo(x + size * 0.15f, top + size * 0.5f, x + size * 0.6f, top + size * 0.62f); lineTo(x - size * 0.6f, top + size * 0.62f); quadTo(x - size * 0.15f, top + size * 0.5f, x, top); close() }, metal)
        val glass = Path().apply { moveTo(x - size * 0.55f, top + size * 0.66f); lineTo(x + size * 0.55f, top + size * 0.66f); lineTo(x + size * 0.72f, top + size * 1.3f); lineTo(x + size * 0.4f, top + size * 2f); lineTo(x - size * 0.4f, top + size * 2f); lineTo(x - size * 0.72f, top + size * 1.3f); close() }
        drawPath(glass, filled(0xFFFFE7A8.toInt()))
        drawPath(glass, stroked(color, size * 0.08f))
        drawLine(x, top + size * 0.66f, x, top + size * 2f, stroked(color, size * 0.06f))
        drawLine(x - size * 0.72f, top + size * 1.3f, x + size * 0.72f, top + size * 1.3f, stroked(color, size * 0.06f))
        drawRoundRect(x - size * 0.5f, top + size * 2f, x + size * 0.5f, top + size * 2.2f, size * 0.06f, size * 0.06f, metal)
        drawCircle(x, top + size * 2.36f, size * 0.1f, filled(color))
    }

    fun Canvas.route(fromX: Float, fromY: Float, toX: Float, toY: Float, color: Int, thick: Float) = drawPath(
        Path().apply { moveTo(fromX, fromY); cubicTo(fromX + (toX - fromX) * 0.1f, fromY + (toY - fromY) * 0.7f, fromX + (toX - fromX) * 0.6f, fromY + (toY - fromY) * 0.3f, toX, toY) },
        stroked(color, thick).apply { pathEffect = DashPathEffect(floatArrayOf(thick * 2.5f, thick * 3f), 0f) },
    )

    /** A plane that flies up when [turn] is 0. */
    fun Canvas.plane(x: Float, y: Float, size: Float, turn: Float, color: Int) = withTranslation(x, y) {
        withRotation(turn) {
            val body = Path().apply {
                moveTo(0f, -size); cubicTo(size * 0.16f, -size * 0.8f, size * 0.13f, -size * 0.4f, size * 0.13f, -size * 0.22f)
                lineTo(size * 0.95f, size * 0.3f); lineTo(size * 0.95f, size * 0.46f); lineTo(size * 0.13f, size * 0.22f); lineTo(size * 0.1f, size * 0.66f); lineTo(size * 0.36f, size * 0.86f); lineTo(size * 0.36f, size)
                lineTo(0f, size * 0.9f); lineTo(-size * 0.36f, size); lineTo(-size * 0.36f, size * 0.86f); lineTo(-size * 0.1f, size * 0.66f); lineTo(-size * 0.13f, size * 0.22f)
                lineTo(-size * 0.95f, size * 0.46f); lineTo(-size * 0.95f, size * 0.3f); lineTo(-size * 0.13f, -size * 0.22f); cubicTo(-size * 0.13f, -size * 0.4f, -size * 0.16f, -size * 0.8f, 0f, -size); close()
            }
            drawPath(body, filled(color))
        }
    }

    fun Canvas.tape(x: Float, y: Float, long: Float, high: Float, color: Int) {
        drawRect(x - long / 2, y - high / 2, x + long / 2, y + high / 2, filled(faint(color, 0.82f)))
        for (i in 0..(long / high * 1.6f).toInt()) drawCircle(x - long / 2 + (i + 0.5f) * high / 1.6f, y, high * 0.12f, filled(0xA0FFFFFF.toInt()))
    }

    fun Canvas.rings(x: Float, y: Float, size: Float, color: Int) {
        for (way in listOf(-1, 1)) {
            val box = RectF(x + way * size * 0.52f - size, y - size, x + way * size * 0.52f + size, y + size)
            drawOval(box, gold(box, color, size * 0.16f))
        }
        // The first one goes over the second at one of the two places where they meet.
        val box = RectF(x - size * 1.52f, y - size, x + size * 0.48f, y + size)
        drawArc(box, -75f, 40f, false, gold(box, color, size * 0.16f))
        val top = y - size * 1.2f
        val stone = x + size * 0.52f
        drawPath(Path().apply { moveTo(stone, top + size * 0.22f); lineTo(stone - size * 0.26f, top - size * 0.08f); lineTo(stone - size * 0.14f, top - size * 0.24f); lineTo(stone + size * 0.14f, top - size * 0.24f); lineTo(stone + size * 0.26f, top - size * 0.08f); close() }, filled(0xFFDCEFF7.toInt()))
        drawPath(glint(stone + size * 0.24f, top - size * 0.24f, size * 0.2f), filled(Color.WHITE))
    }

    fun Canvas.cap(x: Float, y: Float, size: Float, color: Int, tassel: Int) {
        drawPath(Path().apply { moveTo(x - size * 0.52f, y + size * 0.06f); lineTo(x - size * 0.52f, y + size * 0.42f); quadTo(x, y + size * 0.68f, x + size * 0.52f, y + size * 0.42f); lineTo(x + size * 0.52f, y + size * 0.06f); close() }, filled(blend(color, Color.BLACK, 0.25f)))
        val board = Path().apply { moveTo(x, y - size * 0.42f); lineTo(x + size, y); lineTo(x, y + size * 0.42f); lineTo(x - size, y); close() }
        drawPath(board, filled(color))
        drawPath(board, stroked(tassel, size * 0.025f))
        drawPath(Path().apply { moveTo(x, y); lineTo(x + size * 0.74f, y + size * 0.14f); lineTo(x + size * 0.74f, y + size * 0.6f) }, stroked(tassel, size * 0.05f))
        drawRoundRect(x + size * 0.67f, y + size * 0.56f, x + size * 0.81f, y + size * 0.84f, size * 0.03f, size * 0.03f, filled(tassel))
        drawCircle(x, y, size * 0.06f, filled(tassel))
    }

    fun Canvas.balloons(x: Float, y: Float, size: Float, vararg colors: Int) = colors.forEachIndexed { index, color ->
        val (atX, atY) = listOf(0f to 0f, 1.35f to 0.55f, -0.95f to 1.05f, 0.62f to 1.6f)[index % 4]
        balloon(x + atX * size, y + atY * size, size * (1f - 0.09f * index), color)
    }

    fun Canvas.smile(x: Float, y: Float, size: Float, color: Int) {
        drawCircle(x, y, size, filled(color))
        for (way in listOf(-1, 1)) drawOval(x + way * size * 0.34f - size * 0.09f, y - size * 0.36f, x + way * size * 0.34f + size * 0.09f, y - size * 0.08f, filled(0xFF2F3A45.toInt()))
        drawArc(x - size * 0.52f, y - size * 0.44f, x + size * 0.52f, y + size * 0.56f, 25f, 130f, false, stroked(0xFF2F3A45.toInt(), size * 0.1f))
    }
}
