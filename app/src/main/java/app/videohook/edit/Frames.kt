package app.videohook.edit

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
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Draws what stands around the clips. Everything is made of shapes, so it is sharp in every size. */
internal class Frames(private val live: String, private val face: (Face) -> Typeface) {
    /** Null for frames that are only a window. */
    fun paint(frame: Frame, width: Int, height: Int, tint: Int): Bitmap? {
        if (frame == Frame.NONE || frame == Frame.CARD || frame == Frame.STORY) return null
        return createBitmap(width, height).also { Sheet(Canvas(it), width.toFloat(), height.toFloat(), frame, tint).paint(frame) }
    }

    private inner class Sheet(private val canvas: Canvas, private val w: Float, private val h: Float, frame: Frame, private val tint: Int) {
        private val side = minOf(w, h)
        private val tall = h > w
        private val window = frame.window(w / h).run { RectF(left * w, top * h, right * w, bottom * h) }
        private val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }

        /** What can be seen on the tint. */
        private val dark = isLight(tint)
        private val onTint = if (dark) 0xFF1B2528.toInt() else 0xFFFFFFFF.toInt()

        fun paint(frame: Frame) {
            when (frame) {
                Frame.NONE, Frame.CARD, Frame.STORY -> Unit
                Frame.BARS -> bars()
                Frame.LINE -> line()
                Frame.POLAROID -> polaroid()
                Frame.FILM -> film()
                Frame.FINDER -> finder()
                Frame.PAPER -> album()
                Frame.ARCH -> arch()
                Frame.LANTERNS -> lanterns(listOf(0.09f to 0.2f, 0.24f to 0.09f, 0.78f to 0.12f, 0.92f to 0.24f))
                Frame.HALF -> half()
                Frame.BAND -> band()
                Frame.SIDE -> side()
                Frame.PHONE -> phone()
                Frame.PLAYER -> player()
                Frame.POST -> post()
                Frame.NEWS -> news()
                Frame.TICKET -> ticket()
                Frame.STAMP -> stamp()
                Frame.GOLD -> gold()
                Frame.FLOWERS -> flowers()
                Frame.LEAVES -> leaves()
                Frame.BALLOONS -> balloons()
                Frame.LIGHTS -> lights()
                Frame.SKYLINE -> skyline()
                Frame.HEART -> heartWindow()
                Frame.ROUND -> roundWindow()
                Frame.CLOUD -> cloudWindow()
                Frame.TV -> television()
                Frame.NOTEBOOK -> notebook()
                Frame.NEWSPAPER -> newspaper()
                Frame.COMIC -> comic()
                Frame.NEON -> neon()
                Frame.DOODLES -> doodles(tint)
                Frame.TORN -> tornEdges()
                Frame.CORNERS -> corners()
                Frame.WINDOW -> computer()
                Frame.GAME -> game()
                Frame.CALENDAR -> calendar()
                Frame.CHALK -> chalk()
                Frame.BRUSH -> brush()
                Frame.GEOMETRY -> geometry()
                Frame.WAVES -> waves()
                Frame.MAGAZINE -> magazine()
                Frame.DIPLOMA -> diploma()
                Frame.NURSERY -> nursery()
                Frame.CANDLES -> candles()
            }
        }

        private fun text(size: Float, color: Int, font: Face = Face.READEX) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face(font); textSize = size; this.color = color }

        private fun bars() {
            val bar = if (!tall) ((h - w / 2.39f) / 2).coerceAtLeast(h * 0.06f) else h * 0.115f
            canvas.drawRect(0f, 0f, w, bar, filled(Color.BLACK))
            canvas.drawRect(0f, h - bar, w, h, filled(Color.BLACK))
        }

        private fun line() {
            val inset = side * 0.055f
            canvas.drawRect(inset, inset, w - inset, h - inset, stroked(0xE6FFFFFF.toInt(), side * 0.0045f))
            val inner = inset + side * 0.016f
            canvas.drawRect(inner, inner, w - inner, h - inner, stroked(0xE6FFFFFF.toInt(), side * 0.0018f))
        }

        private fun polaroid() {
            paper(0xFFE9E3D8.toInt())
            val edge = side * 0.045f
            val card = RectF(window.left - edge, window.top - edge, window.right + edge, window.bottom + side * 0.2f)
            shadow(card)
            canvas.drawRect(card, filled(0xFFFDFCF9.toInt()))
            canvas.drawRect(window, hole)
            canvas.drawRect(window, stroked(0x30000000, side * 0.002f))
            tape(w / 2, card.top, -4f)
        }

        private fun album() {
            paper(0xFFD8C7A8.toInt())
            val sheet = RectF(window).apply { inset(-side * 0.035f, -side * 0.035f) }
            shadow(sheet)
            canvas.drawPath(torn(sheet, side * 0.016f), filled(0xFFF7F2E7.toInt()))
            canvas.drawPath(torn(window, side * 0.007f), hole)
            tape(window.left + side * 0.08f, window.top - side * 0.02f, -38f)
            tape(window.right - side * 0.08f, window.bottom + side * 0.02f, -38f)
        }

        private fun finder() {
            val inset = side * 0.07f
            val arm = side * 0.1f
            brackets(inset, arm, stroked(0xF0FFFFFF.toInt(), side * 0.006f))
            val thin = stroked(0xF0FFFFFF.toInt(), side * 0.0035f)
            canvas.drawLine(w / 2 - arm * 0.3f, h / 2, w / 2 + arm * 0.3f, h / 2, thin)
            canvas.drawLine(w / 2, h / 2 - arm * 0.3f, w / 2, h / 2 + arm * 0.3f, thin)
            canvas.drawText("REC", inset + side * 0.075f, inset + side * 0.078f, text(side * 0.042f, Color.WHITE).apply { setShadowLayer(4f, 0f, 1f, 0x90000000.toInt()) })
            val battery = RectF(w - inset - side * 0.115f, inset + side * 0.04f, w - inset - side * 0.035f, inset + side * 0.078f)
            canvas.drawRoundRect(battery, side * 0.008f, side * 0.008f, thin)
            val white = filled(Color.WHITE)
            canvas.drawRect(battery.right + side * 0.004f, battery.centerY() - side * 0.008f, battery.right + side * 0.011f, battery.centerY() + side * 0.008f, white)
            battery.inset(side * 0.007f, side * 0.007f)
            battery.right -= battery.width() * 0.3f
            canvas.drawRect(battery, white)
        }

        /** An angle in each corner, [inset] from the edge. */
        private fun brackets(inset: Float, arm: Float, paint: Paint) {
            for (x in listOf(inset to 1, w - inset to -1)) for (y in listOf(inset to 1, h - inset to -1)) {
                canvas.drawPath(Path().apply { moveTo(x.first + arm * x.second, y.first); lineTo(x.first, y.first); lineTo(x.first, y.first + arm * y.second) }, paint)
            }
        }

        private fun half() {
            val panel = if (window.right == w) RectF(0f, window.bottom, w, h) else RectF(window.right, 0f, w, h)
            canvas.drawRect(panel, filled(tint))
            val thin = stroked(faint(onTint, 0.28f), side * 0.0022f)
            val inner = RectF(panel).apply { inset(side * 0.045f, side * 0.045f) }
            canvas.drawRect(inner, thin)
            // A small mark where the picture ends.
            val x = if (tall) w / 2 else panel.left
            val y = if (tall) panel.top else h / 2
            canvas.drawCircle(x, y, side * 0.034f, filled(tint))
            canvas.drawPath(glint(x, y, side * 0.022f), filled(faint(onTint, 0.7f)))
        }

        private fun band() {
            canvas.drawRect(0f, 0f, w, window.top, filled(tint))
            canvas.drawRect(0f, window.bottom, w, h, filled(tint))
        }

        private fun side() {
            val panel = RectF(window.right, 0f, w, h)
            canvas.drawRect(panel, filled(tint))
            val thin = stroked(faint(onTint, 0.55f), side * 0.003f)
            for (part in listOf(0.06f, 0.94f)) canvas.drawLine(panel.centerX() - side * 0.05f, h * part, panel.centerX() + side * 0.05f, h * part, thin)
            for (i in 0 until 5) canvas.drawCircle(panel.centerX(), h * 0.5f + (i - 2) * side * 0.07f, side * (if (i == 2) 0.014f else 0.007f), filled(faint(onTint, 0.75f)))
        }

        private fun phone() {
            backdrop(tint)
            val body = RectF(window).apply { inset(-side * 0.026f, -side * 0.026f) }
            shadow(body, side * 0.08f)
            canvas.drawRoundRect(body, side * 0.085f, side * 0.085f, filled(0xFF111416.toInt()))
            canvas.drawRoundRect(body, side * 0.085f, side * 0.085f, stroked(0xFF565D61.toInt(), side * 0.005f))
            for ((from, to) in listOf(0.2f to 0.27f, 0.31f to 0.4f)) canvas.drawRect(body.left - side * 0.008f, body.top + body.height() * from, body.left, body.top + body.height() * to, filled(0xFF3A4043.toInt()))
            canvas.drawRoundRect(window, side * 0.06f, side * 0.06f, hole)
            val island = RectF(w / 2 - side * 0.075f, window.top + side * 0.02f, w / 2 + side * 0.075f, window.top + side * 0.055f)
            canvas.drawRoundRect(island, side * 0.02f, side * 0.02f, filled(0xFF0B0D0E.toInt()))
            canvas.drawRoundRect(w / 2 - side * 0.09f, window.bottom - side * 0.022f, w / 2 + side * 0.09f, window.bottom - side * 0.015f, side * 0.004f, side * 0.004f, filled(0xD0FFFFFF.toInt()))
        }

        private fun player() {
            val back = filled(tint)
            back.shader = LinearGradient(0f, 0f, 0f, h, blend(tint, Color.WHITE, 0.16f), blend(tint, Color.BLACK, 0.45f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, back)
            shadow(window, side * 0.06f)
            canvas.drawRoundRect(window, side * 0.035f, side * 0.035f, hole)
            val white = filled(Color.WHITE)
            val y = playerLine(w / h) * h
            canvas.drawRoundRect(window.left, y - side * 0.005f, window.right, y + side * 0.005f, side * 0.005f, side * 0.005f, filled(0x50FFFFFF))
            val middle = y + side * 0.15f
            // Pause, with the songs before and after it.
            canvas.drawCircle(w / 2, middle, side * 0.075f, white)
            for (x in listOf(-1, 1)) {
                canvas.drawRoundRect(w / 2 + x * side * 0.02f - side * 0.009f, middle - side * 0.027f, w / 2 + x * side * 0.02f + side * 0.009f, middle + side * 0.027f, side * 0.004f, side * 0.004f, filled(blend(tint, Color.BLACK, 0.45f)))
                val from = w / 2 + x * side * 0.17f
                canvas.drawPath(Path().apply { moveTo(from - x * side * 0.028f, middle - side * 0.03f); lineTo(from + x * side * 0.022f, middle); lineTo(from - x * side * 0.028f, middle + side * 0.03f); close() }, white)
                canvas.drawRect(from + x * side * 0.026f - side * 0.004f, middle - side * 0.03f, from + x * side * 0.026f + side * 0.004f, middle + side * 0.03f, white)
            }
            canvas.withTranslation(w / 2 + side * 0.3f, middle - side * 0.026f) { drawPath(heart(side * 0.056f), filled(0xFFE4576B.toInt())) }
            for (i in 0..2) canvas.drawLine(w / 2 - side * 0.35f, middle + (i - 1) * side * 0.02f, w / 2 - side * 0.3f, middle + (i - 1) * side * 0.02f, stroked(0xB0FFFFFF.toInt(), side * 0.006f))
        }

        private fun post() {
            backdrop(tint)
            val card = RectF(window.left - side * 0.025f, window.top - side * 0.135f, window.right + side * 0.025f, window.bottom + side * 0.25f)
            shadow(card, side * 0.05f)
            canvas.drawRoundRect(card, side * 0.03f, side * 0.03f, filled(Color.WHITE))
            canvas.drawRect(window, hole)
            val y = window.top - side * 0.067f
            val x = card.right - side * 0.08f
            val ring = stroked(Color.WHITE, side * 0.007f).apply { shader = LinearGradient(x - side * 0.05f, y + side * 0.05f, x + side * 0.05f, y - side * 0.05f, 0xFFF2A33A.toInt(), 0xFFD0418F.toInt(), Shader.TileMode.CLAMP) }
            canvas.drawCircle(x, y, side * 0.04f, ring)
            canvas.drawCircle(x, y, side * 0.031f, filled(0xFFD5DCE0.toInt()))
            canvas.drawCircle(x, y - side * 0.007f, side * 0.011f, filled(0xFF9AA5AB.toInt()))
            canvas.withClip(Path().apply { addCircle(x, y, side * 0.031f, Path.Direction.CW) }) { drawCircle(x, y + side * 0.031f, side * 0.022f, filled(0xFF9AA5AB.toInt())) }
            val grey = filled(0xFFD9DFE2.toInt())
            canvas.drawRoundRect(x - side * 0.27f, y - side * 0.022f, x - side * 0.065f, y - side * 0.004f, side * 0.009f, side * 0.009f, filled(0xFF7D888E.toInt()))
            canvas.drawRoundRect(x - side * 0.2f, y + side * 0.01f, x - side * 0.065f, y + side * 0.023f, side * 0.007f, side * 0.007f, grey)
            for (i in 0..2) canvas.drawCircle(card.left + side * 0.05f + i * side * 0.018f, y, side * 0.0055f, filled(0xFF7D888E.toInt()))
            val below = window.bottom + side * 0.055f
            val icon = stroked(0xFF262E32.toInt(), side * 0.006f)
            canvas.withTranslation(card.right - side * 0.105f, below - side * 0.028f) { drawPath(heart(side * 0.06f), filled(0xFFE4405F.toInt())) }
            canvas.drawCircle(card.right - side * 0.165f, below, side * 0.023f, icon)
            canvas.drawPath(Path().apply { moveTo(card.right - side * 0.265f, below - side * 0.022f); lineTo(card.right - side * 0.215f, below - side * 0.022f); lineTo(card.right - side * 0.243f, below + side * 0.024f); close() }, icon)
            canvas.drawPath(Path().apply { val left = card.left + side * 0.04f; moveTo(left, below - side * 0.026f); lineTo(left + side * 0.036f, below - side * 0.026f); lineTo(left + side * 0.036f, below + side * 0.026f); lineTo(left + side * 0.018f, below + side * 0.009f); lineTo(left, below + side * 0.026f); close() }, icon)
        }

        private fun news() {
            val top = h * (if (tall) 0.72f else 0.76f)
            val high = side * 0.17f
            canvas.drawRect(0f, top - side * 0.012f, w, top, filled(Color.WHITE))
            canvas.drawRect(0f, top, w, top + high, filled(tint).apply { shader = LinearGradient(0f, top, w, top, blend(tint, Color.BLACK, 0.3f), tint, Shader.TileMode.CLAMP) })
            canvas.drawRect(0f, top + high, w, top + high + side * 0.085f, filled(0xF0FFFFFF.toInt()))
            // The corner of the channel, with a light for what is live.
            val pen = text(side * 0.046f, Color.WHITE)
            val tag = RectF(w - side * 0.15f - pen.measureText(live), h * 0.06f, w - side * 0.05f, h * 0.06f + side * 0.08f)
            canvas.drawRoundRect(tag, side * 0.012f, side * 0.012f, filled(tint))
            canvas.drawCircle(tag.right - side * 0.036f, tag.centerY(), side * 0.013f, filled(Color.WHITE))
            canvas.drawText(live, tag.left + side * 0.03f, tag.centerY() + side * 0.015f, pen)
            val globe = stroked(0x60FFFFFF, side * 0.0025f)
            canvas.withClip(0f, top, w, top + high) { for (i in 1..4) drawCircle(side * 0.02f, top + high / 2, side * 0.06f * i, globe) }
        }

        private fun ticket() {
            backdrop(blend(tint, 0xFF7A5A3A.toInt(), 0.32f))
            val card = RectF(window.left - side * 0.05f, window.top - side * 0.13f, window.right + side * 0.05f, (window.bottom + side * 0.52f).coerceAtMost(h * 0.97f))
            shadow(card, side * 0.05f)
            val notch = window.bottom + side * 0.07f
            val shape = Path().apply {
                addRoundRect(card, side * 0.03f, side * 0.03f, Path.Direction.CW)
                for (x in listOf(card.left, card.right)) op(Path().apply { addCircle(x, notch, side * 0.032f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
            }
            canvas.drawPath(shape, filled(tint))
            val ink = faint(onTint, 0.8f)
            var x = card.left + side * 0.05f
            while (x < card.right - side * 0.05f) {
                canvas.drawLine(x, notch, x + side * 0.016f, notch, stroked(faint(onTint, 0.45f), side * 0.004f))
                x += side * 0.032f
            }
            canvas.drawRoundRect(window, side * 0.02f, side * 0.02f, hole)
            plane(card.left + side * 0.09f, card.top + side * 0.065f, side * 0.032f, ink)
            canvas.drawLine(card.left + side * 0.15f, card.top + side * 0.065f, card.right - side * 0.12f, card.top + side * 0.065f, stroked(faint(onTint, 0.35f), side * 0.003f))
            canvas.drawCircle(card.right - side * 0.09f, card.top + side * 0.065f, side * 0.012f, stroked(ink, side * 0.005f))
            barcode(RectF(card.left + side * 0.07f, card.bottom - side * 0.125f, card.right - side * 0.07f, card.bottom - side * 0.045f), ink)
        }

        private fun plane(x: Float, y: Float, size: Float, color: Int) = canvas.withRotation(90f, x, y) {
            drawPath(Path().apply {
                moveTo(x, y - size); lineTo(x + size * 0.18f, y - size * 0.3f); lineTo(x + size, y + size * 0.25f); lineTo(x + size, y + size * 0.45f); lineTo(x + size * 0.16f, y + size * 0.2f)
                lineTo(x + size * 0.12f, y + size * 0.7f); lineTo(x + size * 0.4f, y + size * 0.95f); lineTo(x, y + size * 0.85f)
                lineTo(x - size * 0.4f, y + size * 0.95f); lineTo(x - size * 0.12f, y + size * 0.7f); lineTo(x - size * 0.16f, y + size * 0.2f); lineTo(x - size, y + size * 0.45f)
                lineTo(x - size, y + size * 0.25f); lineTo(x - size * 0.18f, y - size * 0.3f); close()
            }, filled(color))
        }

        private fun barcode(place: RectF, color: Int) {
            var x = place.left
            var i = 0
            while (x < place.right) {
                val wide = side * (0.002f + 0.006f * chance(i * 3 + 1))
                canvas.drawRect(x, place.top, minOf(x + wide, place.right), place.bottom, filled(color))
                x += wide + side * (0.003f + 0.005f * chance(i * 3 + 2))
                i++
            }
        }

        private fun stamp() {
            paper(tint)
            // Envelopes have such a border.
            val edge = side * 0.035f
            for (i in -2..((w + h) / (edge * 2)).toInt() + 2) for (far in 0..1) canvas.withClip(0f, if (far == 0) 0f else h - edge, w, if (far == 0) edge else h) {
                val x = i * edge * 2.4f
                val y = if (far == 0) 0f else h - edge
                drawPath(Path().apply { moveTo(x + edge * 0.6f, y); lineTo(x + edge * 1.5f, y); lineTo(x + edge * 0.9f, y + edge); lineTo(x, y + edge); close() }, filled(if (i % 2 == 0) 0xFFC5443F.toInt() else 0xFF2F5A8C.toInt()))
            }
            val card = RectF(window).apply { inset(-side * 0.055f, -side * 0.055f) }
            shadow(card)
            val teeth = Path().apply { addRect(card, Path.Direction.CW) }
            val step = side * 0.036f
            fun bite(x: Float, y: Float) = teeth.op(Path().apply { addCircle(x, y, step * 0.31f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
            val across = (card.width() / step).toInt()
            val down = (card.height() / step).toInt()
            for (i in 0..across) for (y in listOf(card.top, card.bottom)) bite(card.left + card.width() * i / across, y)
            for (i in 0..down) for (x in listOf(card.left, card.right)) bite(x, card.top + card.height() * i / down)
            canvas.drawPath(teeth, filled(0xFFFCFAF4.toInt()))
            canvas.drawRect(window, hole)
            canvas.drawRect(window, stroked(0x40000000, side * 0.002f))
            // The mark of the post office lies over a corner.
            val x = card.right - side * 0.08f
            val y = card.bottom - side * 0.02f
            val mark = stroked(0x99303A55.toInt(), side * 0.005f)
            for (size in listOf(0.12f, 0.085f)) canvas.drawCircle(x, y, side * size, mark)
            for (i in 0..3) canvas.drawPath(Path().apply {
                moveTo(x - side * 0.4f, y - side * 0.05f + i * side * 0.034f)
                for (k in 0..3) rQuadTo(side * 0.035f, side * (if (k % 2 == 0) -0.022f else 0.022f), side * 0.07f, 0f)
            }, mark)
        }

        private fun gold() {
            val shine = LinearGradient(0f, 0f, w, h, intArrayOf(0xFFF6E3A8.toInt(), 0xFFC8973F.toInt(), 0xFFF9ECC2.toInt(), 0xFFB9852F.toInt(), 0xFFF3D98F.toInt()), null, Shader.TileMode.CLAMP)
            val inset = side * 0.045f
            val cut = side * 0.09f
            fun outline(by: Float, size: Float) = Path().apply {
                // Corners that are cut in a quarter of a circle.
                moveTo(by + size, by)
                lineTo(w - by - size, by)
                arcTo(RectF(w - by - size, by - size, w - by + size, by + size), 180f, -90f)
                lineTo(w - by, h - by - size)
                arcTo(RectF(w - by - size, h - by - size, w - by + size, h - by + size), 270f, -90f)
                lineTo(by + size, h - by)
                arcTo(RectF(by - size, h - by - size, by + size, h - by + size), 0f, -90f)
                lineTo(by, by + size)
                arcTo(RectF(by - size, by - size, by + size, by + size), 90f, -90f)
                close()
            }
            canvas.drawPath(outline(inset, cut), stroked(0, side * 0.009f).apply { color = Color.WHITE; shader = shine; setShadowLayer(side * 0.012f, 0f, side * 0.004f, 0x70000000) })
            canvas.drawPath(outline(inset + side * 0.02f, cut), stroked(0, side * 0.003f).apply { color = Color.WHITE; shader = shine })
            val solid = filled(Color.WHITE).apply { shader = shine }
            for (x in listOf(inset + side * 0.018f, w - inset - side * 0.018f)) for (y in listOf(inset + side * 0.018f, h - inset - side * 0.018f)) {
                canvas.drawPath(glint(x, y, side * 0.036f), solid)
                canvas.drawCircle(x, y, side * 0.008f, solid)
            }
            for (y in listOf(inset, h - inset)) {
                canvas.drawPath(star(w / 2, y, side * 0.026f, 8, 0.72f), solid)
                for (x in listOf(-1, 1)) canvas.drawCircle(w / 2 + x * side * 0.045f, y, side * 0.007f, solid)
            }
        }

        private fun flowers() {
            val other = blend(tint, 0xFFFFF3E2.toInt(), 0.6f)
            val third = blend(tint, 0xFF9A3F63.toInt(), 0.35f)
            for (corner in 0..1) canvas.withRotation(corner * 180f, w / 2, h / 2) {
                for ((x, y, size, turn) in listOf(
                    listOf(0.02f, 0.3f, 0.2f, 160f), listOf(0.13f, 0.3f, 0.19f, 130f), listOf(0.3f, 0.13f, 0.2f, 100f), listOf(0.38f, 0.04f, 0.2f, 86f), listOf(0.25f, 0.21f, 0.17f, 118f), listOf(0.04f, 0.42f, 0.16f, 178f),
                )) leaf(x * side, y * side, size * side, turn, if (turn > 110) 0xFF7A9B76.toInt() else 0xFF9DB58F.toInt())
                flower(side * 0.1f, side * 0.1f, side * 0.17f, tint, 12f)
                flower(side * 0.3f, side * 0.06f, side * 0.11f, other, 40f, 5)
                flower(side * 0.06f, side * 0.3f, side * 0.12f, third, 25f)
                flower(side * 0.225f, side * 0.2f, side * 0.075f, other, 8f, 5)
                for ((x, y) in listOf(0.43f to 0.05f, 0.4f to 0.12f, 0.12f to 0.44f, 0.05f to 0.5f, 0.32f to 0.2f)) drawCircle(x * side, y * side, side * 0.013f, filled(third))
            }
        }

        private fun leaves() {
            fun branch(x: Float, y: Float, turn: Float, long: Float, seed: Int) = canvas.withTranslation(x, y) {
                withRotation(turn) {
                    drawPath(Path().apply { moveTo(0f, 0f); quadTo(long * 0.12f, -long * 0.5f, 0f, -long) }, stroked(blend(tint, 0xFF5B4630.toInt(), 0.5f), side * 0.006f))
                    val count = 9
                    for (i in 0 until count) {
                        val part = (i + 1f) / (count + 0.6f)
                        val out = long * 0.24f * part * (1 - part)
                        val size = side * 0.13f * (1.15f - 0.55f * part)
                        val shade = blend(tint, if (i % 3 == 0) Color.WHITE else 0xFF24402F.toInt(), 0.12f + 0.16f * chance(seed + i))
                        for (way in listOf(-1, 1)) leaf(out, -long * part, size, way * (62f - 22 * part), if (way < 0) shade else blend(shade, Color.WHITE, 0.1f))
                    }
                    leaf(0f, -long * 0.96f, side * 0.09f, 0f, blend(tint, Color.WHITE, 0.2f))
                }
            }
            branch(-side * 0.03f, side * 0.5f, 24f, side * 0.62f, 3)
            branch(side * 0.5f, -side * 0.02f, 250f, side * 0.5f, 20)
            branch(w + side * 0.03f, h - side * 0.5f, 204f, side * 0.62f, 40)
            branch(w - side * 0.5f, h + side * 0.02f, 70f, side * 0.5f, 60)
        }

        private fun balloons() {
            val colors = listOf(0xFFE4576B, 0xFFF2B544, 0xFF4FA3C8, 0xFF8E72C9, 0xFF5FB59A, 0xFFF08A5D).map { it.toInt() }
            val places = listOf(
                Triple(0.05f, 0.13f, 0.12f), Triple(0.19f, 0.07f, 0.1f), Triple(0.13f, 0.27f, 0.095f), Triple(0.95f, 0.12f, 0.12f), Triple(0.81f, 0.06f, 0.1f), Triple(0.88f, 0.26f, 0.09f), Triple(0.33f, 0.03f, 0.08f), Triple(0.68f, 0.02f, 0.085f),
            )
            places.forEachIndexed { i, (x, y, size) -> canvas.balloon(x * w, y * side * 1.6f, size * side, colors[i % colors.size]) }
            // Flags on a string along the lower edge.
            val string = Path().apply { moveTo(0f, h - side * 0.2f); quadTo(w / 2, h - side * 0.02f, w, h - side * 0.2f) }
            canvas.drawPath(string, stroked(0xE0FFFFFF.toInt(), side * 0.004f))
            val count = if (tall) 9 else 15
            for (i in 0 until count) {
                val part = (i + 0.5f) / count
                val y = h - side * 0.2f + side * 0.36f * part * (1 - part)
                val half = w / count * 0.36f
                canvas.withRotation((0.5f - part) * 26, part * w, y) {
                    drawPath(Path().apply { moveTo(part * w - half, y); lineTo(part * w + half, y); lineTo(part * w, y + half * 2.1f); close() }, filled(colors[i % colors.size]))
                }
            }
        }

        private fun lights() {
            for (row in 0..1) {
                val drop = side * (0.16f + 0.1f * row)
                val from = side * (0.04f - 0.03f * row)
                val to = side * (0.02f + 0.1f * row)
                fun at(part: Float) = from + (to - from) * part + drop * 4 * part * (1 - part)
                canvas.drawPath(Path().apply { moveTo(0f, at(0f)); for (i in 1..24) lineTo(w * i / 24, at(i / 24f)) }, stroked(0xFF23201C.toInt(), side * 0.004f))
                val count = if (tall) 8 else 14
                for (i in 0 until count) {
                    val part = (i + 0.3f + 0.4f * row) / count
                    val x = part * w
                    val y = at(part) + side * 0.026f
                    canvas.drawRect(x - side * 0.009f, y - side * 0.026f, x + side * 0.009f, y - side * 0.008f, filled(0xFF23201C.toInt()))
                    canvas.drawCircle(x, y + side * 0.012f, side * 0.075f, filled(Color.WHITE).apply { shader = RadialGradient(x, y + side * 0.012f, side * 0.075f, 0x90FFCF7A.toInt(), 0x00FFCF7A, Shader.TileMode.CLAMP) })
                    canvas.drawOval(RectF(x - side * 0.017f, y - side * 0.01f, x + side * 0.017f, y + side * 0.034f), filled(0xFFFFE9B8.toInt()))
                }
            }
        }

        private fun skyline() {
            val base = h
            val gold = 0xFFE6C06C.toInt()
            // It fades into the picture above it.
            canvas.drawRect(0f, h - side * 0.75f, w, h, Paint().apply { shader = LinearGradient(0f, h - side * 0.75f, 0f, h, faint(tint, 0f), tint, Shader.TileMode.CLAMP) })
            val ink = filled(tint)
            val rim = stroked(gold, side * 0.0035f)
            fun dome(x: Float, y: Float, wide: Float) {
                val path = Path().apply {
                    moveTo(x - wide, y)
                    cubicTo(x - wide * 1.25f, y - wide * 0.75f, x - wide * 0.3f, y - wide * 1.05f, x, y - wide * 1.5f)
                    cubicTo(x + wide * 0.3f, y - wide * 1.05f, x + wide * 1.25f, y - wide * 0.75f, x + wide, y)
                }
                canvas.drawPath(path, ink)
                canvas.drawPath(path, rim)
                canvas.drawLine(x, y - wide * 1.5f, x, y - wide * 1.75f, rim)
                canvas.drawPath(crescent(x, y - wide * 1.86f, wide * 0.11f), filled(gold))
            }
            fun tower(x: Float, high: Float) {
                val wide = side * 0.022f
                val top = base - high
                canvas.drawRect(x - wide, top, x + wide, base, ink)
                for (part in listOf(0f, 0.32f)) canvas.drawRoundRect(x - wide * 1.6f, top + high * part, x + wide * 1.6f, top + high * part + wide * 0.8f, 2f, 2f, filled(gold))
                canvas.drawPath(Path().apply { moveTo(x - wide, top); lineTo(x, top - wide * 4.4f); lineTo(x + wide, top); close() }, ink)
                canvas.drawPath(Path().apply { moveTo(x - wide, top); lineTo(x, top - wide * 4.4f); lineTo(x + wide, top) }, rim)
                canvas.drawPath(crescent(x, top - wide * 5f, wide * 0.6f), filled(gold))
            }
            val wall = base - side * 0.13f
            for (x in listOf(-0.44f, 0.44f)) tower(w / 2 + x * side, side * 0.42f)
            for (x in listOf(-0.27f, 0.27f)) dome(w / 2 + x * side, wall, side * 0.1f)
            dome(w / 2, wall, side * 0.19f)
            canvas.drawRect(0f, wall, w, h, ink)
            canvas.drawLine(0f, wall, w, wall, rim)
            val count = if (tall) 9 else 17
            for (i in 0 until count) {
                val x = (i + 0.5f) / count * w
                val half = w / count * 0.24f
                canvas.drawPath(Path().apply { moveTo(x - half, h); lineTo(x - half, wall + side * 0.07f); quadTo(x - half, wall + side * 0.04f, x, wall + side * 0.02f); quadTo(x + half, wall + side * 0.04f, x + half, wall + side * 0.07f); lineTo(x + half, h); close() }, filled(0xFFF3CE7E.toInt()).apply { alpha = 215 })
            }
        }

        /** A plain color with a little more light in the middle. */
        private fun backdrop(color: Int) = canvas.drawRect(0f, 0f, w, h, filled(color).apply { shader = RadialGradient(w / 2, h * 0.42f, maxOf(w, h) * 0.75f, blend(color, Color.WHITE, 0.3f), blend(color, Color.BLACK, 0.1f), Shader.TileMode.CLAMP) })

        private fun heartWindow() {
            backdrop(tint)
            val soft = blend(tint, 0xFFE4576B.toInt(), 0.35f)
            for (i in 0 until 16) canvas.withRotation((chance(i * 5) - 0.5f) * 50, chance(i * 3) * w, chance(i * 3 + 1) * h) {
                withTranslation(chance(i * 3) * w, chance(i * 3 + 1) * h) { drawPath(heart(side * (0.03f + 0.05f * chance(i * 3 + 2))), filled(faint(soft, 0.5f))) }
            }
            val shape = heart(window.width() * 1.06f).apply { offset(window.left - window.width() * 0.03f, window.top - window.width() * 0.06f) }
            canvas.drawPath(shape, stroked(Color.WHITE, side * 0.03f).apply { setShadowLayer(side * 0.03f, 0f, side * 0.012f, 0x55000000) })
            canvas.drawPath(shape, hole)
        }

        private fun roundWindow() {
            backdrop(tint)
            val size = window.width() / 2
            val x = window.centerX()
            val y = window.centerY()
            canvas.drawCircle(x, y, size + side * 0.022f, filled(tint).apply { setShadowLayer(side * 0.03f, 0f, side * 0.012f, 0x55000000) })
            canvas.drawCircle(x, y, size + side * 0.022f, filled(Color.WHITE))
            canvas.drawCircle(x, y, size, hole)
            val thin = stroked(faint(onTint, 0.4f), side * 0.003f)
            canvas.drawCircle(x, y, size + side * 0.045f, thin)
            for (i in 0 until 60) {
                val turn = i * PI.toFloat() / 30
                val far = size + side * (if (i % 5 == 0) 0.066f else 0.06f)
                canvas.drawCircle(x + far * cos(turn), y + far * sin(turn), side * (if (i % 5 == 0) 0.005f else 0.0022f), filled(faint(onTint, 0.5f)))
            }
        }

        private fun cloudWindow() {
            backdrop(tint)
            for ((x, y, size) in listOf(Triple(0.12f, 0.08f, 0.09f), Triple(0.86f, 0.14f, 0.075f), Triple(0.2f, 0.8f, 0.08f), Triple(0.84f, 0.86f, 0.1f))) {
                val white = filled(0xC0FFFFFF.toInt())
                for ((dx, dy, part) in listOf(Triple(0f, 0f, 1f), Triple(-1f, 0.25f, 0.72f), Triple(1f, 0.3f, 0.68f))) canvas.drawCircle(x * w + dx * size * side, y * h + dy * size * side, size * side * part, white)
            }
            for (i in 0 until 14) canvas.drawPath(star(chance(i * 3) * w, chance(i * 3 + 1) * h, side * (0.01f + 0.014f * chance(i)), 5, 0.5f), filled(0xB0FFF3C4.toInt()))
            val size = window.width() / 2 * 0.8f
            val shape = Path().apply {
                addCircle(window.centerX(), window.centerY(), size, Path.Direction.CW)
                for (i in 0 until 14) {
                    val turn = i * 2 * PI.toFloat() / 14
                    op(Path().apply { addCircle(window.centerX() + size * cos(turn), window.centerY() + size * sin(turn), size * 0.24f, Path.Direction.CW) }, Path.Op.UNION)
                }
            }
            canvas.drawPath(shape, stroked(Color.WHITE, side * 0.036f).apply { setShadowLayer(side * 0.025f, 0f, side * 0.01f, 0x45000000) })
            canvas.drawPath(shape, hole)
        }

        private fun television() {
            backdrop(blend(tint, 0xFFF1E3C8.toInt(), 0.72f))
            canvas.drawRect(0f, window.bottom + side * 0.26f, w, h, filled(blend(tint, 0xFF5A3A22.toInt(), 0.6f)))
            val box = RectF(window.left - side * 0.085f, window.top - side * 0.085f, window.right + side * 0.085f, window.bottom + side * 0.19f)
            val dark = 0xFF2A2420.toInt()
            for (x in listOf(-1, 1)) {
                canvas.drawLine(w / 2 + x * side * 0.02f, box.top, w / 2 + x * side * 0.17f, box.top - side * 0.2f, stroked(dark, side * 0.008f))
                canvas.drawCircle(w / 2 + x * side * 0.17f, box.top - side * 0.2f, side * 0.013f, filled(dark))
                canvas.drawLine(w / 2 + x * box.width() * 0.32f, box.bottom, w / 2 + x * box.width() * 0.38f, box.bottom + side * 0.1f, stroked(dark, side * 0.018f))
            }
            shadow(box, side * 0.06f)
            canvas.drawRoundRect(box, side * 0.06f, side * 0.06f, filled(tint).apply { shader = LinearGradient(0f, box.top, 0f, box.bottom, blend(tint, Color.WHITE, 0.18f), blend(tint, Color.BLACK, 0.2f), Shader.TileMode.CLAMP) })
            val rim = RectF(window).apply { inset(-side * 0.026f, -side * 0.026f) }
            canvas.drawRoundRect(rim, side * 0.075f, side * 0.075f, filled(dark))
            canvas.drawRoundRect(window, side * 0.06f, side * 0.06f, hole)
            val y = (window.bottom + side * 0.026f + box.bottom) / 2
            for (i in 0..1) {
                val x = box.right - side * (0.09f + 0.12f * i)
                canvas.drawCircle(x, y, side * 0.042f, filled(0xFFE9DCC0.toInt()))
                canvas.drawCircle(x, y, side * 0.042f, stroked(dark, side * 0.005f))
                canvas.withRotation(35f + 80 * i, x, y) { drawLine(x, y - side * 0.032f, x, y, stroked(dark, side * 0.009f)) }
            }
            for (i in 0..5) canvas.drawLine(box.left + side * 0.06f, y - side * 0.035f + i * side * 0.014f, box.left + side * 0.36f, y - side * 0.035f + i * side * 0.014f, stroked(faint(dark, 0.7f), side * 0.005f))
        }

        private fun notebook() {
            canvas.drawColor(0xFFFBF8EF.toInt())
            val rule = stroked(0x553F78B5, side * 0.002f)
            var y = side * 0.16f
            while (y < h) { canvas.drawLine(0f, y, w, y, rule); y += side * 0.062f }
            canvas.drawLine(w - side * 0.115f, 0f, w - side * 0.115f, h, stroked(0x80D9534F.toInt(), side * 0.003f))
            y = side * 0.06f
            while (y < h) {
                canvas.drawCircle(side * 0.05f, y, side * 0.016f, filled(0xFF54504A.toInt()))
                canvas.drawArc(RectF(-side * 0.04f, y - side * 0.018f, side * 0.055f, y + side * 0.012f), 180f, 200f, false, stroked(0xFF9BA2A6.toInt(), side * 0.008f))
                y += side * 0.085f
            }
            canvas.withRotation(-2f, window.centerX(), window.centerY()) {
                val card = RectF(window).apply { inset(-side * 0.022f, -side * 0.022f) }
                shadow(card)
                drawRect(card, filled(Color.WHITE))
                drawRect(window, hole)
                tape(card.left + side * 0.06f, card.top + side * 0.01f, -32f)
                tape(card.right - side * 0.06f, card.top + side * 0.01f, 30f)
            }
            val pen = stroked(0xFF3A5A9C.toInt(), side * 0.007f)
            canvas.drawPath(star(w - side * 0.075f, h * 0.09f, side * 0.036f, 5, 0.45f), pen)
            canvas.withTranslation(w - side * 0.17f, h * 0.9f) { drawPath(heart(side * 0.08f), stroked(0xFFC8506A.toInt(), side * 0.007f)) }
            canvas.drawPath(Path().apply { moveTo(side * 0.13f, h * 0.93f); quadTo(side * 0.2f, h * 0.9f, side * 0.26f, h * 0.93f); quadTo(side * 0.32f, h * 0.96f, side * 0.38f, h * 0.93f) }, pen)
        }

        private fun newspaper() {
            paper(0xFFEDE7DA.toInt())
            val ink = 0xFF23211E.toInt()
            val left = window.left
            val right = window.right
            val top = side * 0.1f
            canvas.drawLine(left, top, right, top, stroked(ink, side * 0.009f))
            canvas.drawLine(left, top + side * 0.013f, right, top + side * 0.013f, stroked(ink, side * 0.0025f))
            val below = window.top - side * 0.055f
            canvas.drawLine(left, below, right, below, stroked(ink, side * 0.0025f))
            canvas.drawLine(left, below + side * 0.03f, right, below + side * 0.03f, stroked(ink, side * 0.0025f))
            columns(RectF(left, window.bottom + side * 0.17f, right, h - side * 0.07f), 3, ink)
            canvas.drawRect(window, hole)
            canvas.drawRect(window, stroked(ink, side * 0.004f))
        }

        /** What looks like text from far away. */
        private fun columns(place: RectF, count: Int, ink: Int) {
            if (place.height() <= 0) return
            val gap = side * 0.035f
            val wide = (place.width() - gap * (count - 1)) / count
            val line = stroked(faint(ink, 0.55f), side * 0.0065f).apply { strokeCap = Paint.Cap.BUTT }
            for (column in 0 until count) {
                val right = place.right - column * (wide + gap)
                var y = place.top
                var i = 0
                while (y < place.bottom) {
                    val long = if (i % 7 == 6) 0.55f else 0.94f + 0.06f * chance(column * 100 + i)
                    canvas.drawLine(right, y, right - wide * long, y, line)
                    y += side * 0.0185f
                    i++
                }
                if (column > 0) canvas.drawLine(right + gap / 2, place.top, right + gap / 2, place.bottom, stroked(faint(ink, 0.5f), side * 0.002f))
            }
        }

        private fun comic() {
            canvas.drawColor(tint)
            val shade = filled(blend(tint, 0xFFE4572E.toInt(), 0.55f))
            val step = side * 0.042f
            for (row in 0..(h / step).toInt() + 1) for (column in 0..(w / step).toInt() + 1) {
                val x = (column + if (row % 2 == 0) 0f else 0.5f) * step
                canvas.drawCircle(x, row * step * 0.86f, step * 0.42f * (row * step * 0.86f / h).coerceIn(0.12f, 1f), shade)
            }
            // Rays from behind the picture.
            val rays = filled(0x38FFFFFF)
            for (i in 0 until 18 step 2) canvas.drawPath(Path().apply {
                moveTo(w / 2, h / 2)
                for (k in 0..1) { val turn = (i + k) * 2 * PI.toFloat() / 18; lineTo(w / 2 + cos(turn) * h, h / 2 + sin(turn) * h) }
                close()
            }, rays)
            val edge = Path().apply { moveTo(window.left, window.top + side * 0.02f); lineTo(window.right, window.top - side * 0.02f); lineTo(window.right - side * 0.015f, window.bottom - side * 0.01f); lineTo(window.left + side * 0.01f, window.bottom + side * 0.02f); close() }
            canvas.drawPath(Path(edge).apply { offset(side * 0.018f, side * 0.022f) }, filled(0xFF16181A.toInt()))
            canvas.drawPath(edge, stroked(Color.WHITE, side * 0.05f).apply { strokeJoin = Paint.Join.MITER })
            canvas.drawPath(edge, hole)
            canvas.drawPath(edge, stroked(0xFF16181A.toInt(), side * 0.014f).apply { strokeJoin = Paint.Join.MITER })
        }

        private fun neon() {
            val inset = side * 0.07f
            val place = RectF(inset, inset, w - inset, h - inset)
            val round = side * 0.09f
            for ((wide, part) in listOf(0.075f to 0.16f, 0.045f to 0.26f, 0.024f to 0.55f)) {
                canvas.drawRoundRect(place, round, round, stroked(faint(tint, part), side * wide).apply { maskFilter = BlurMaskFilter(side * wide * 0.5f, BlurMaskFilter.Blur.NORMAL) })
            }
            canvas.drawRoundRect(place, round, round, stroked(blend(tint, Color.WHITE, 0.78f), side * 0.0085f))
            val inner = RectF(place).apply { inset(side * 0.035f, side * 0.035f) }
            val other = Color.rgb(Color.green(tint), Color.blue(tint), Color.red(tint)).let { if (it == tint) 0xFF7FD6F0.toInt() else it }
            canvas.drawRoundRect(inner, round * 0.7f, round * 0.7f, stroked(faint(other, 0.5f), side * 0.016f).apply { maskFilter = BlurMaskFilter(side * 0.01f, BlurMaskFilter.Blur.NORMAL) })
            canvas.drawRoundRect(inner, round * 0.7f, round * 0.7f, stroked(blend(other, Color.WHITE, 0.6f), side * 0.0035f))
        }

        /** Little things drawn by hand along the edges. */
        private fun doodles(color: Int) {
            val pen = stroked(color, side * 0.0075f).apply { if (color == Color.WHITE) setShadowLayer(side * 0.006f, 0f, side * 0.002f, 0x60000000) }
            fun at(x: Float, y: Float, turn: Float = 0f, draw: Canvas.() -> Unit) = canvas.withTranslation(x * w, y * h) { withRotation(turn) { draw() } }
            at(0.13f, 0.08f, -12f) { drawPath(star(0f, 0f, side * 0.055f, 5, 0.46f), pen) }
            at(0.86f, 0.1f, 14f) { translate(-side * 0.05f, -side * 0.05f); drawPath(heart(side * 0.1f), pen) }
            at(0.5f, 0.05f) { drawPath(Path().apply { moveTo(-side * 0.075f, side * 0.03f); lineTo(-side * 0.09f, -side * 0.035f); lineTo(-side * 0.04f, 0f); lineTo(0f, -side * 0.055f); lineTo(side * 0.04f, 0f); lineTo(side * 0.09f, -side * 0.035f); lineTo(side * 0.075f, side * 0.03f); close() }, pen) }
            at(0.06f, 0.36f) { drawPath(Path().apply { moveTo(0f, 0f); for (i in 0..4) rQuadTo(side * (if (i % 2 == 0) 0.035f else -0.035f), side * 0.022f, 0f, side * 0.044f) }, pen) }
            at(0.94f, 0.4f) { for (i in 0..2) drawLine(-side * 0.035f, i * side * 0.035f, side * 0.025f, i * side * 0.035f - side * 0.02f, pen) }
            at(0.09f, 0.68f) { for (i in 0 until 8) { val turn = i * PI.toFloat() / 4; drawLine(cos(turn) * side * 0.022f, sin(turn) * side * 0.022f, cos(turn) * side * 0.05f, sin(turn) * side * 0.05f, pen) } }
            at(0.92f, 0.7f, 20f) { drawPath(crescent(0f, 0f, side * 0.042f), pen) }
            at(0.13f, 0.92f) { drawPath(Path().apply { addArc(RectF(-side * 0.055f, -side * 0.02f, side * 0.055f, side * 0.075f), 180f, 180f); addArc(RectF(-side * 0.033f, side * 0.002f, side * 0.033f, side * 0.06f), 180f, 180f) }, pen) }
            at(0.5f, 0.955f) { drawPath(Path().apply { moveTo(-side * 0.16f, 0f); for (i in 0..5) rQuadTo(side * 0.027f, side * (if (i % 2 == 0) -0.03f else 0.03f), side * 0.054f, 0f) }, pen) }
            at(0.87f, 0.91f, -8f) {
                for (i in 0 until 5) withRotation(i * 72f) { drawOval(RectF(-side * 0.017f, -side * 0.055f, side * 0.017f, -side * 0.014f), pen) }
                drawCircle(0f, 0f, side * 0.013f, pen)
            }
        }

        private fun tornEdges() {
            for (below in listOf(false, true)) {
                val deep = side * 0.17f
                val path = Path().apply {
                    moveTo(-side * 0.02f, -side * 0.02f)
                    lineTo(-side * 0.02f, deep)
                    val steps = 60
                    for (i in 0..steps) lineTo(w * i / steps, deep + side * 0.045f * sin(i * 0.23f + if (below) 2f else 0f) + (chance(i + if (below) 200 else 0) - 0.5f) * side * 0.03f)
                    lineTo(w + side * 0.02f, -side * 0.02f)
                    close()
                }
                canvas.withRotation(if (below) 180f else 0f, w / 2, h / 2) {
                    drawPath(Path(path).apply { offset(0f, side * 0.016f) }, filled(blend(tint, 0xFF8A7F70.toInt(), 0.35f)).apply { setShadowLayer(side * 0.025f, 0f, side * 0.01f, 0x70000000) })
                    drawPath(path, filled(tint))
                    withClip(path) { fibers(0f, 0f, w, deep * 1.5f, 160) }
                }
            }
        }

        private fun corners() {
            brackets(side * 0.075f, side * 0.075f, stroked(tint, side * 0.0045f))
            val thin = stroked(faint(tint, 0.85f), side * 0.003f)
            for (y in listOf(side * 0.075f, h - side * 0.075f)) canvas.drawLine(w / 2 - side * 0.06f, y, w / 2 + side * 0.06f, y, thin)
            for (x in listOf(side * 0.075f, w - side * 0.075f)) for (y in listOf(0.38f, 0.62f)) {
                canvas.drawLine(x - side * 0.013f, h * y, x + side * 0.013f, h * y, thin)
                canvas.drawLine(x, h * y - side * 0.013f, x, h * y + side * 0.013f, thin)
            }
        }

        private fun computer() {
            backdrop(tint)
            val grid = stroked(0x50FFFFFF, side * 0.0025f)
            val step = side * 0.07f
            var at = step / 2
            while (at < maxOf(w, h)) { canvas.drawLine(at, 0f, at, h, grid); canvas.drawLine(0f, at, w, at, grid); at += step }
            val ink = 0xFF2B2B3A.toInt()
            val edge = side * 0.014f
            fun box(place: RectF, bar: Float) {
                canvas.drawRect(RectF(place).apply { offset(side * 0.014f, side * 0.014f) }, filled(faint(ink, 0.35f)))
                canvas.drawRect(place, filled(0xFFF4F2F7.toInt()))
                canvas.drawRect(place.left, place.top, place.right, place.top + bar, filled(ink).apply { shader = LinearGradient(place.left, 0f, place.right, 0f, blend(tint, 0xFF5B4BD6.toInt(), 0.65f), blend(tint, 0xFF6FC8F2.toInt(), 0.6f), Shader.TileMode.CLAMP) })
                canvas.drawRect(place, stroked(ink, side * 0.005f).apply { strokeJoin = Paint.Join.MITER })
                canvas.drawLine(place.left, place.top + bar, place.right, place.top + bar, stroked(ink, side * 0.005f))
                for (i in 0..2) {
                    val key = RectF(place.left + bar * (0.2f + 0.78f * i), place.top + bar * 0.2f, place.left + bar * (0.8f + 0.78f * i), place.top + bar * 0.8f)
                    canvas.drawRect(key, filled(0xFFF4F2F7.toInt()))
                    canvas.drawRect(key, stroked(ink, side * 0.0035f))
                    val mark = RectF(key).apply { inset(key.width() * 0.28f, key.height() * 0.28f) }
                    val pen = stroked(ink, side * 0.005f)
                    when (i) {
                        0 -> { canvas.drawLine(mark.left, mark.top, mark.right, mark.bottom, pen); canvas.drawLine(mark.right, mark.top, mark.left, mark.bottom, pen) }
                        1 -> canvas.drawRect(mark, pen)
                        else -> canvas.drawLine(mark.left, mark.bottom, mark.right, mark.bottom, pen)
                    }
                }
            }
            val bar = side * 0.075f
            box(RectF(side * 0.03f, h * 0.045f, side * 0.4f, h * 0.045f + side * 0.21f), side * 0.05f)
            box(RectF(w - side * 0.45f, h * 0.955f - side * 0.22f, w - side * 0.03f, h * 0.955f), side * 0.05f)
            box(RectF(window.left - edge, window.top - edge - bar, window.right + edge, window.bottom + edge), bar)
            canvas.drawRect(window, hole)
            canvas.drawRect(window, stroked(ink, side * 0.004f))
            canvas.withTranslation(side * 0.17f, h * 0.045f + side * 0.08f) { drawPath(heart(side * 0.1f), filled(0xFFF0659A.toInt())) }
            canvas.drawPath(glint(w - side * 0.24f, h * 0.955f - side * 0.085f, side * 0.065f), filled(0xFFF7C548.toInt()))
            val pointer = Path().apply {
                moveTo(0f, 0f); lineTo(0f, 0.1f); lineTo(0.024f, 0.078f); lineTo(0.042f, 0.115f); lineTo(0.06f, 0.106f); lineTo(0.042f, 0.07f); lineTo(0.074f, 0.068f); close()
                transform(Matrix().apply { setScale(side, side); postTranslate(window.right - side * 0.06f, window.bottom - side * 0.05f) })
            }
            canvas.drawPath(pointer, filled(Color.WHITE))
            canvas.drawPath(pointer, stroked(ink, side * 0.006f))
        }

        private fun game() {
            val back = filled(0x8010181B.toInt())
            val pen = stroked(tint, side * 0.005f)
            // Health and energy at the top, a small map, a sight in the middle, and what is in the bag.
            for ((i, part) in listOf(0.78f, 0.52f).withIndex()) {
                val bar = RectF(side * 0.14f, side * (0.09f + 0.05f * i), side * 0.52f, side * (0.12f + 0.05f * i))
                canvas.drawRoundRect(bar, side * 0.006f, side * 0.006f, back)
                canvas.drawRoundRect(RectF(bar).apply { right = left + width() * part }, side * 0.006f, side * 0.006f, filled(if (i == 0) tint else 0xFF58B7F0.toInt()))
                canvas.drawRoundRect(bar, side * 0.006f, side * 0.006f, stroked(0xD0FFFFFF.toInt(), side * 0.003f))
            }
            canvas.withTranslation(side * 0.055f, side * 0.095f) { drawPath(heart(side * 0.07f), filled(0xFFF0506A.toInt())) }
            val x = w - side * 0.17f
            val y = side * 0.18f
            canvas.drawCircle(x, y, side * 0.115f, back)
            canvas.withClip(Path().apply { addCircle(x, y, side * 0.115f, Path.Direction.CW) }) {
                for (i in -2..2) { drawLine(x + i * side * 0.05f, y - side * 0.12f, x + i * side * 0.05f, y + side * 0.12f, stroked(faint(tint, 0.3f), side * 0.002f)); drawLine(x - side * 0.12f, y + i * side * 0.05f, x + side * 0.12f, y + i * side * 0.05f, stroked(faint(tint, 0.3f), side * 0.002f)) }
                drawPath(Path().apply { moveTo(x - side * 0.1f, y + side * 0.05f); lineTo(x - side * 0.03f, y + side * 0.01f); lineTo(x + side * 0.02f, y + side * 0.05f); lineTo(x + side * 0.1f, y - side * 0.04f) }, stroked(0x90FFFFFF.toInt(), side * 0.01f))
            }
            canvas.drawCircle(x, y, side * 0.115f, pen)
            canvas.drawPath(Path().apply { moveTo(x, y - side * 0.025f); lineTo(x + side * 0.018f, y + side * 0.018f); lineTo(x, y + side * 0.007f); lineTo(x - side * 0.018f, y + side * 0.018f); close() }, filled(Color.WHITE))
            canvas.drawCircle(w / 2, h / 2, side * 0.055f, stroked(0xB0FFFFFF.toInt(), side * 0.003f))
            for (i in 0 until 4) canvas.withRotation(i * 90f, w / 2, h / 2) { drawLine(w / 2, h / 2 - side * 0.075f, w / 2, h / 2 - side * 0.035f, stroked(tint, side * 0.0045f)) }
            for (i in 0 until 5) {
                val slot = RectF(w / 2 + (i - 2.5f) * side * 0.125f + side * 0.006f, h - side * 0.2f, w / 2 + (i - 1.5f) * side * 0.125f - side * 0.006f, h - side * 0.087f)
                canvas.drawRoundRect(slot, side * 0.012f, side * 0.012f, back)
                canvas.drawRoundRect(slot, side * 0.012f, side * 0.012f, if (i == 2) stroked(tint, side * 0.006f) else stroked(0x90FFFFFF.toInt(), side * 0.003f))
                when (i) {
                    0 -> canvas.drawPath(star(slot.centerX(), slot.centerY(), side * 0.034f, 5, 0.45f), filled(0xFFF7C548.toInt()))
                    1 -> canvas.withTranslation(slot.centerX() - side * 0.03f, slot.centerY() - side * 0.03f) { drawPath(heart(side * 0.06f), filled(0xFFF0506A.toInt())) }
                    2 -> canvas.drawPath(Path().apply { moveTo(slot.centerX() + side * 0.012f, slot.top + side * 0.02f); lineTo(slot.centerX() - side * 0.026f, slot.centerY() + side * 0.008f); lineTo(slot.centerX(), slot.centerY() + side * 0.008f); lineTo(slot.centerX() - side * 0.012f, slot.bottom - side * 0.02f); lineTo(slot.centerX() + side * 0.026f, slot.centerY() - side * 0.008f); lineTo(slot.centerX(), slot.centerY() - side * 0.008f); close() }, filled(0xFFFFE45A.toInt()))
                    3 -> canvas.drawPath(star(slot.centerX(), slot.centerY(), side * 0.034f, 4, 0.55f), filled(0xFF8FD8FF.toInt()))
                }
            }
        }

        private fun calendar() {
            backdrop(blend(tint, 0xFFF4ECE0.toInt(), 0.8f))
            val page = RectF(window.left - side * 0.05f, window.top - side * 0.19f, window.right + side * 0.05f, (window.bottom + side * 0.42f).coerceAtMost(h * 0.96f))
            shadow(page, side * 0.05f)
            canvas.drawRoundRect(page, side * 0.025f, side * 0.025f, filled(0xFFFFFDF8.toInt()))
            canvas.withClip(Path().apply { addRoundRect(page, side * 0.025f, side * 0.025f, Path.Direction.CW) }) { drawRect(page.left, page.top, page.right, window.top - side * 0.035f, filled(tint)) }
            for (i in 0 until 9) {
                val x = page.left + page.width() * (i + 0.5f) / 9
                canvas.drawCircle(x, page.top + side * 0.03f, side * 0.013f, filled(blend(tint, Color.BLACK, 0.45f)))
                canvas.drawRoundRect(x - side * 0.006f, page.top - side * 0.032f, x + side * 0.006f, page.top + side * 0.032f, side * 0.006f, side * 0.006f, filled(0xFFC9CDD0.toInt()))
            }
            canvas.drawRect(window, hole)
            val top = window.bottom + side * 0.17f
            val step = page.width() / 8
            for (row in 0..3) for (column in 0..6) {
                val y = top + row * side * 0.062f
                if (y > page.bottom - side * 0.03f) continue
                val x = page.left + step * (column + 1)
                val today = row == 1 && column == 3
                if (today) canvas.drawCircle(x, y, side * 0.03f, stroked(tint, side * 0.006f))
                canvas.drawRoundRect(x - side * 0.013f, y - side * 0.007f, x + side * 0.013f, y + side * 0.007f, side * 0.007f, side * 0.007f, filled(if (today || column == 0) tint else 0xFFB9B3A8.toInt()))
            }
        }

        private fun chalk() {
            canvas.drawColor(0xFF264038.toInt())
            for (i in 0 until 60) canvas.withRotation(chance(i) * 40 - 20, chance(i * 3) * w, chance(i * 3 + 1) * h) { drawOval(RectF(chance(i * 3) * w - side * 0.2f, chance(i * 3 + 1) * h - side * 0.03f, chance(i * 3) * w + side * 0.2f, chance(i * 3 + 1) * h + side * 0.03f), filled(0x08FFFFFF)) }
            val wood = side * 0.035f
            canvas.drawRect(wood / 2, wood / 2, w - wood / 2, h - wood / 2, stroked(0xFF9A6B3F.toInt(), wood).apply { strokeJoin = Paint.Join.MITER })
            canvas.drawRect(wood, wood, w - wood, h - wood, stroked(0xFF6E4926.toInt(), side * 0.004f))
            val pen = stroked(0xE8F7F5EC.toInt(), side * 0.0085f)
            canvas.drawPath(torn(RectF(window).apply { inset(-side * 0.02f, -side * 0.02f) }, side * 0.003f), pen)
            canvas.drawRoundRect(window, side * 0.01f, side * 0.01f, hole)
            // What is on every blackboard.
            canvas.withTranslation(side * 0.14f, h * 0.075f) { drawPath(star(0f, 0f, side * 0.045f, 5, 0.45f), pen) }
            canvas.drawPath(Path().apply { val x = w - side * 0.17f; val y = h * 0.1f; moveTo(x - side * 0.07f, y); lineTo(x + side * 0.07f, y); lineTo(x - side * 0.07f, y - side * 0.09f); close() }, pen)
            canvas.drawCircle(side * 0.16f, h * 0.9f, side * 0.05f, pen)
            for (i in 0..2) canvas.withRotation(i * 60f, side * 0.16f, h * 0.9f) { drawOval(RectF(side * 0.075f, h * 0.9f - side * 0.025f, side * 0.245f, h * 0.9f + side * 0.025f), stroked(0xB0F7D774.toInt(), side * 0.005f)) }
            canvas.drawPath(Path().apply { val x = w - side * 0.2f; val y = h * 0.91f; moveTo(x - side * 0.07f, y); lineTo(x - side * 0.035f, y + side * 0.04f); lineTo(x + side * 0.07f, y - side * 0.06f) }, stroked(0xD8A8E0A0.toInt(), side * 0.0105f))
        }

        private fun brush() {
            paper(tint)
            // Strokes of a wide brush, one below the other, open the view.
            val rows = 11
            for (i in 0 until rows) {
                val y = window.top + window.height() * (i + 0.5f) / rows
                val thick = window.height() / rows * 1.35f
                val left = window.left + side * 0.09f * chance(i * 5 + 2)
                val right = window.right - side * 0.09f * chance(i * 5 + 3)
                val tilt = side * 0.03f
                canvas.drawLine(left + thick / 2, y + tilt, right - thick / 2, y - tilt, Paint(hole).apply { style = Paint.Style.STROKE; strokeWidth = thick; strokeCap = Paint.Cap.ROUND })
                for (k in 0 until 7) {
                    val from = y + (k - 3) * thick / 7.5f
                    val long = side * (0.02f + 0.07f * chance(i * 31 + k))
                    val hair = Paint(hole).apply { style = Paint.Style.STROKE; strokeWidth = side * (0.004f + 0.009f * chance(i * 17 + k)); strokeCap = Paint.Cap.ROUND }
                    canvas.drawLine(right - thick * 0.4f, from - tilt, right + long, from - tilt * 1.2f, hair)
                    canvas.drawLine(left + thick * 0.4f, from + tilt, left - long * 0.8f, from + tilt * 1.2f, hair)
                }
            }
        }

        private fun geometry() {
            val gold = 0xFFE3C074.toInt()
            val places = if (window.width() == w) listOf(RectF(0f, 0f, w, window.top), RectF(0f, window.bottom, w, h)) else listOf(RectF(0f, 0f, window.left, h), RectF(window.right, 0f, w, h))
            for (place in places) canvas.withClip(place) {
                drawRect(place, filled(tint))
                val tile = side / 5
                val thin = stroked(faint(gold, 0.85f), side * 0.004f)
                val soft = stroked(faint(gold, 0.35f), side * 0.0025f)
                for (row in -1..(place.height() / tile).toInt() + 1) for (column in -1..(place.width() / tile).toInt() + 1) {
                    val x = place.left + (column + 0.5f) * tile
                    val y = place.centerY() + (row - (place.height() / tile).toInt() / 2) * tile
                    for (turn in listOf(0f, 45f)) withRotation(turn, x, y) { drawRect(x - tile * 0.34f, y - tile * 0.34f, x + tile * 0.34f, y + tile * 0.34f, thin) }
                    drawPath(star(x, y, tile * 0.24f, 8, 0.62f), filled(faint(gold, 0.9f)))
                    drawPath(star(x, y, tile * 0.13f, 8, 0.62f), filled(tint))
                    drawPath(star(x + tile / 2, y + tile / 2, tile * 0.2f, 4, 0.4f), soft)
                    drawLine(x + tile * 0.48f, y, x + tile * 0.52f, y, thin)
                }
            }
            val edge = stroked(gold, side * 0.009f)
            for (by in listOf(0f, side * 0.018f)) {
                if (window.width() == w) for (y in listOf(window.top - by, window.bottom + by)) canvas.drawLine(0f, y, w, y, edge) else for (x in listOf(window.left - by, window.right + by)) canvas.drawLine(x, 0f, x, h, edge)
                edge.strokeWidth = side * 0.003f
            }
        }

        private fun waves() {
            val other = blend(tint, if (dark) 0xFF9A5B6C.toInt() else Color.WHITE, 0.35f)
            for (corner in 0..1) canvas.withRotation(corner * 180f, w / 2, h / 2) {
                drawPath(Path().apply { moveTo(0f, 0f); lineTo(w * 0.86f, 0f); cubicTo(w * 0.74f, side * 0.24f, w * 0.44f, side * 0.1f, w * 0.34f, side * 0.3f); cubicTo(w * 0.26f, side * 0.48f, w * 0.1f, side * 0.4f, 0f, side * 0.62f); close() }, filled(faint(other, 0.62f)))
                drawPath(Path().apply { moveTo(0f, 0f); lineTo(w * 0.66f, 0f); cubicTo(w * 0.6f, side * 0.17f, w * 0.32f, side * 0.06f, w * 0.25f, side * 0.22f); cubicTo(w * 0.19f, side * 0.36f, w * 0.07f, side * 0.28f, 0f, side * 0.45f); close() }, filled(tint))
                val pen = stroked(faint(onTint, 0.55f), side * 0.0035f)
                drawPath(Path().apply { moveTo(w * 0.93f, 0f); cubicTo(w * 0.8f, side * 0.3f, w * 0.5f, side * 0.14f, w * 0.4f, side * 0.35f); cubicTo(w * 0.31f, side * 0.53f, w * 0.14f, side * 0.46f, 0f, side * 0.7f) }, pen)
                for (row in 0..3) for (column in 0..3) drawCircle(side * (0.05f + 0.032f * column), side * (0.06f + 0.032f * row), side * 0.0045f, filled(faint(onTint, 0.5f)))
            }
        }

        private fun magazine() {
            val inset = side * 0.04f
            canvas.drawRect(inset, inset, w - inset, h - inset, stroked(tint, side * 0.008f).apply { strokeJoin = Paint.Join.MITER })
            canvas.drawRect(0f, 0f, w, h * 0.34f, Paint().apply { shader = LinearGradient(0f, 0f, 0f, h * 0.34f, 0x66000000, 0, Shader.TileMode.CLAMP) })
            canvas.drawRect(0f, h * 0.62f, w, h, Paint().apply { shader = LinearGradient(0f, h * 0.62f, 0f, h, 0, 0x8C000000.toInt(), Shader.TileMode.CLAMP) })
            val code = RectF(inset + side * 0.045f, h - inset - side * 0.17f, inset + side * 0.25f, h - inset - side * 0.045f)
            canvas.drawRect(code, filled(Color.WHITE))
            barcode(RectF(code).apply { inset(side * 0.013f, side * 0.013f); bottom -= side * 0.016f }, Color.BLACK)
            for (i in 0..9) canvas.drawRect(code.left + side * (0.016f + 0.0185f * i), code.bottom - side * 0.021f, code.left + side * (0.026f + 0.0185f * i), code.bottom - side * 0.009f, filled(Color.BLACK))
        }

        private fun diploma() {
            paper(tint)
            val ink = 0xFF8A6A2F.toInt()
            for ((inset, wide) in listOf(0.035f to 0.013f, 0.06f to 0.003f, 0.075f to 0.003f)) canvas.drawRect(side * inset, side * inset, w - side * inset, h - side * inset, stroked(ink, side * wide).apply { strokeJoin = Paint.Join.MITER })
            for (x in listOf(side * 0.075f, w - side * 0.075f)) for (y in listOf(side * 0.075f, h - side * 0.075f)) {
                canvas.drawCircle(x, y, side * 0.043f, filled(tint))
                for (size in listOf(0.043f, 0.026f)) canvas.drawCircle(x, y, side * size, stroked(ink, side * 0.004f))
                canvas.drawPath(star(x, y, side * 0.02f, 8, 0.5f), filled(ink))
            }
            canvas.drawRect(window, hole)
            canvas.drawRect(RectF(window).apply { inset(-side * 0.012f, -side * 0.012f) }, stroked(ink, side * 0.006f))
            // The seal with its ribbons.
            val x = w * 0.5f
            val y = h - side * 0.24f
            for (way in listOf(-1, 1)) canvas.withRotation(way * 16f, x, y) { drawPath(Path().apply { moveTo(x - side * 0.03f, y); lineTo(x - side * 0.03f, y + side * 0.16f); lineTo(x, y + side * 0.13f); lineTo(x + side * 0.03f, y + side * 0.16f); lineTo(x + side * 0.03f, y); close() }, filled(0xFF9C2F33.toInt())) }
            canvas.drawPath(star(x, y, side * 0.085f, 20, 0.88f), filled(0xFFD2A544.toInt()).apply { setShadowLayer(side * 0.012f, 0f, side * 0.005f, 0x55000000) })
            canvas.drawCircle(x, y, side * 0.06f, stroked(0xFFF6E3AE.toInt(), side * 0.004f))
            canvas.drawPath(star(x, y, side * 0.038f, 5, 0.46f), filled(0xFFF6E3AE.toInt()))
        }

        /** Stars, clouds and hearts on strings, like above a cot, and soft clouds along the lower edge. */
        private fun nursery() {
            val soft = blend(tint, Color.WHITE, 0.5f)
            val scallops = if (tall) 9 else 17
            for (i in 0..scallops) canvas.drawCircle(i * w / scallops, 0f, w / scallops * 0.62f, filled(if (i % 2 == 0) tint else soft).apply { setShadowLayer(side * 0.01f, 0f, side * 0.004f, 0x30000000) })
            val cream = filled(0xFFFFE9AE.toInt()).apply { setShadowLayer(side * 0.018f, 0f, 0f, 0x80FFE9AE.toInt()) }
            listOf(0.09f to 0.36f, 0.22f to 0.2f, 0.36f to 0.29f, 0.5f to 0.17f, 0.64f to 0.29f, 0.78f to 0.2f, 0.91f to 0.36f).forEachIndexed { i, (across, down) ->
                val x = across * w
                val y = down * side
                canvas.drawLine(x, 0f, x, y, stroked(0xE0FFFFFF.toInt(), side * 0.0035f))
                when (i) {
                    0, 6 -> canvas.drawPath(star(x, y + side * 0.036f, side * 0.046f, 5, 0.52f), cream)
                    1, 5 -> cloud(x, y + side * 0.03f, side * 0.034f, Color.WHITE)
                    2, 4 -> canvas.withTranslation(x - side * 0.036f, y) { drawPath(heart(side * 0.072f), filled(tint).apply { setShadowLayer(side * 0.012f, 0f, side * 0.004f, 0x40000000) }) }
                    else -> canvas.drawPath(crescent(x, y + side * 0.042f, side * 0.046f), cream)
                }
            }
            // How high each row of clouds is. The nearest one is light enough for dark words.
            listOf(0.34f to tint, 0.29f to soft, 0.23f to 0xFFFBFDFF.toInt()).forEachIndexed { index, (high, color) ->
                val puffs = if (tall) 6 else 11
                val hill = Path().apply { addRect(0f, h - side * (high - 0.05f), w, h, Path.Direction.CW) }
                for (i in 0..puffs) {
                    val size = w / puffs * (0.5f + 0.22f * chance(i * 7 + index * 31))
                    hill.op(Path().apply { addCircle((i + 0.33f * index - 0.3f) * w / puffs, h - side * (high - 0.06f), size, Path.Direction.CW) }, Path.Op.UNION)
                }
                canvas.drawPath(hill, filled(color).apply { setShadowLayer(side * 0.02f, 0f, -side * 0.004f, 0x26000000) })
            }
        }

        private fun cloud(x: Float, y: Float, size: Float, color: Int) {
            val shape = Path().apply { addRoundRect(RectF(x - size * 1.7f, y - size * 0.1f, x + size * 1.7f, y + size * 0.95f), size * 0.5f, size * 0.5f, Path.Direction.CW) }
            for ((dx, dy, part) in listOf(Triple(-0.75f, 0f, 0.72f), Triple(0.15f, -0.3f, 0.95f), Triple(0.95f, 0.15f, 0.6f))) shape.op(Path().apply { addCircle(x + dx * size, y + dy * size, size * part, Path.Direction.CW) }, Path.Op.UNION)
            canvas.drawPath(shape, filled(color).apply { setShadowLayer(size * 0.35f, 0f, size * 0.12f, 0x38000000) })
        }

        /** Seven lit candles on a lace cloth, one for each day of the first week. */
        private fun candles() {
            val cloth = h - side * 0.27f
            val stripe = blend(tint, Color.WHITE, 0.62f)
            for (i in 0 until 7) {
                val x = w / 2 + (i - 3) * side * 0.132f
                val high = side * (0.2f + 0.018f * (3 - abs(i - 3)) + 0.01f * (i % 2))
                val wide = side * 0.022f
                val body = RectF(x - wide, cloth - high, x + wide, cloth + side * 0.03f)
                canvas.drawCircle(x, body.top - side * 0.05f, side * 0.13f, filled(0).apply { shader = RadialGradient(x, body.top - side * 0.05f, side * 0.13f, 0x90FFD98A.toInt(), 0x00FFD98A, Shader.TileMode.CLAMP) })
                canvas.withClip(Path().apply { addRoundRect(body, wide * 0.4f, wide * 0.4f, Path.Direction.CW) }) {
                    drawColor(tint)
                    var y = body.top - wide * 2
                    while (y < body.bottom) {
                        drawPath(Path().apply { moveTo(body.left, y + wide * 1.6f); lineTo(body.right, y); lineTo(body.right, y + wide * 1.1f); lineTo(body.left, y + wide * 2.7f); close() }, filled(stripe))
                        y += wide * 2.7f
                    }
                    drawRect(body.left, body.top, body.left + wide * 0.5f, body.bottom, filled(0x40FFFFFF))
                }
                canvas.drawLine(x, body.top, x, body.top - side * 0.016f, stroked(0xFF5A4636.toInt(), side * 0.005f))
                for ((size, color) in listOf(0.03f to 0xFFFF9F3C.toInt(), 0.019f to 0xFFFFF3C2.toInt())) {
                    val foot = body.top - side * 0.01f
                    val flame = size * side
                    canvas.drawPath(Path().apply { moveTo(x, foot - flame * 2.3f); cubicTo(x + flame * 0.95f, foot - flame, x + flame * 0.62f, foot, x, foot); cubicTo(x - flame * 0.62f, foot, x - flame * 0.95f, foot - flame, x, foot - flame * 2.3f) }, filled(color).apply { setShadowLayer(flame * 0.8f, 0f, 0f, 0xA0FFB84D.toInt()) })
                }
            }
            val teeth = if (tall) 13 else 25
            val step = w / teeth
            val lace = Path().apply { addRect(0f, cloth, w, h, Path.Direction.CW) }
            for (i in 0..teeth) lace.op(Path().apply { addCircle(i * step, cloth, step * 0.52f, Path.Direction.CW) }, Path.Op.UNION)
            canvas.drawPath(lace, filled(0xFFFFFBF5.toInt()).apply { setShadowLayer(side * 0.02f, 0f, -side * 0.005f, 0x40000000) })
            for (i in 0..teeth) {
                canvas.drawCircle(i * step, cloth - step * 0.12f, step * 0.17f, filled(stripe))
                canvas.drawCircle((i + 0.5f) * step, cloth + step * 0.36f, step * 0.08f, filled(tint))
            }
            canvas.drawLine(0f, cloth + step * 0.72f, w, cloth + step * 0.72f, stroked(tint, side * 0.004f))
        }

        private fun paper(color: Int) {
            canvas.drawColor(color)
            fibers(0f, 0f, w, h, 900)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = RadialGradient(w / 2, h / 2, maxOf(w, h) * 0.75f, intArrayOf(0, 0, 0x38000000), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, paint)
        }

        private fun fibers(left: Float, top: Float, wide: Float, high: Float, count: Int) {
            for (i in 0 until count) {
                val x = left + chance(i * 3) * wide
                val y = top + chance(i * 3 + 1) * high
                canvas.withRotation(chance(i + 7) * 180, x, y) { drawRect(x, y, x + w * 0.02f * chance(i), y + 1.5f, filled(if (i % 2 == 0) 0x0E000000 else 0x18FFFFFF)) }
            }
        }

        private fun shadow(card: RectF, soft: Float = side * 0.03f) =
            canvas.drawRect(RectF(card).apply { offset(0f, side * 0.012f) }, filled(0x66000000).apply { maskFilter = BlurMaskFilter(soft, BlurMaskFilter.Blur.NORMAL) })

        private fun tape(x: Float, y: Float, turn: Float) = canvas.withRotation(turn, x, y) {
            drawRect(x - side * 0.1f, y - side * 0.026f, x + side * 0.1f, y + side * 0.026f, filled(0xB8EADFB4.toInt()))
        }

        private fun moon(x: Float, y: Float, size: Float) {
            val gold = filled(0xFFEBCB82.toInt()).apply { setShadowLayer(size * 0.5f, 0f, 0f, 0x90EBCB82.toInt()) }
            canvas.drawPath(crescent(x, y, size), gold)
            canvas.drawPath(star(x + size * 0.55f, y - size * 0.1f, size * 0.34f, 5, 0.42f), gold)
        }

        /** A strip of film that runs along the longer side. */
        private fun film() {
            canvas.drawColor(0xFF14110F.toInt())
            canvas.drawRoundRect(window, side * 0.02f, side * 0.02f, hole)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEDE6D8.toInt() }
            val upright = w <= h
            val long = if (upright) h else w
            val band = if (upright) window.left else window.top
            val count = (long / (band * 0.95f)).toInt()
            val step = long / count
            for (i in 0 until count) for (far in listOf(false, true)) {
                val along = step * (i + 0.5f)
                val across = if (far) (if (upright) w else h) - band * 0.52f else band * 0.52f
                val (x, y) = if (upright) across to along else along to across
                val (halfX, halfY) = (band * 0.2f to step * 0.28f).let { if (upright) it else it.second to it.first }
                canvas.drawRoundRect(x - halfX, y - halfY, x + halfX, y + halfY, band * 0.09f, band * 0.09f, paint)
            }
        }

        /** A pointed arch like those of old mosques, cut out of a dark blue night. */
        private fun arch() {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = LinearGradient(0f, 0f, 0f, h, 0xFF0B1B33.toInt(), 0xFF16375A.toInt(), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
            // Eight-pointed stars, one beside the other.
            val gold = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = side * 0.0018f; color = 0x3AE6C170 }
            val tile = side / 7.5f
            for (row in 0..(h / tile).toInt()) for (column in 0..(w / tile).toInt()) {
                val x = (column + 0.5f) * tile
                val y = (row + 0.5f) * tile
                for (turn in listOf(0f, 45f)) canvas.withRotation(turn, x, y) { drawRect(x - tile * 0.33f, y - tile * 0.33f, x + tile * 0.33f, y + tile * 0.33f, gold) }
            }
            fun outline(by: Float) = Path().apply {
                val frame = RectF(window).apply { inset(-by, -by) }
                val spring = frame.top + frame.width() * 0.52f
                moveTo(frame.left, frame.bottom)
                lineTo(frame.left, spring)
                cubicTo(frame.left, spring - frame.width() * 0.3f, frame.centerX() - frame.width() * 0.2f, frame.top + frame.width() * 0.12f, frame.centerX(), frame.top)
                cubicTo(frame.centerX() + frame.width() * 0.2f, frame.top + frame.width() * 0.12f, frame.right, spring - frame.width() * 0.3f, frame.right, spring)
                lineTo(frame.right, frame.bottom)
                close()
            }
            canvas.drawPath(outline(side * 0.03f), paint.apply { color = 0xFFE3BE6B.toInt() })
            canvas.drawPath(outline(side * 0.022f), paint.apply { color = 0xFF0F2745.toInt() })
            canvas.drawPath(outline(side * 0.008f), paint.apply { color = 0xFFE3BE6B.toInt() })
            canvas.drawPath(outline(0f), hole)
            if (w <= h) {
                lanterns(listOf(0.1f to 0.15f, 0.9f to 0.15f))
                moon(w / 2, window.top * 0.45f, side * 0.052f)
            }
        }

        /** Lanterns and stars on strings: how far from the left, and how far down. */
        private fun lanterns(places: List<Pair<Float, Float>>) {
            val string = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD9B565.toInt(); strokeWidth = side * 0.003f }
            val gold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE0B95F.toInt() }
            places.forEachIndexed { index, (across, down) ->
                val x = across * w
                val y = down * side * 1.6f
                canvas.drawLine(x, 0f, x, y, string)
                if (places.size > 2 && index in 1..places.size - 2) {
                    canvas.drawPath(star(x, y + side * 0.02f, side * 0.032f, 5, 0.45f), Paint(gold).apply { setShadowLayer(side * 0.02f, 0f, 0f, 0xA0FFE3A0.toInt()) })
                    return@forEachIndexed
                }
                val size = side * 0.062f
                canvas.drawCircle(x, y, size * 0.16f, gold)
                canvas.drawPath(Path().apply { moveTo(x, y); lineTo(x + size * 0.62f, y + size * 0.62f); lineTo(x - size * 0.62f, y + size * 0.62f); close() }, gold)
                val glass = Path().apply { moveTo(x - size * 0.55f, y + size * 0.7f); lineTo(x + size * 0.55f, y + size * 0.7f); lineTo(x + size * 0.4f, y + size * 1.9f); lineTo(x - size * 0.4f, y + size * 1.9f); close() }
                canvas.drawPath(glass, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(x, y + size * 1.3f, size, 0xFFFFF0C2.toInt(), 0xFFE79A3C.toInt(), Shader.TileMode.CLAMP)
                    setShadowLayer(size * 0.7f, 0f, 0f, 0xB0FFC76B.toInt())
                })
                val rib = Paint(string).apply { style = Paint.Style.STROKE; strokeWidth = size * 0.09f; strokeJoin = Paint.Join.ROUND }
                canvas.drawPath(glass, rib)
                canvas.drawLine(x, y + size * 0.7f, x, y + size * 1.9f, rib)
                canvas.drawRoundRect(x - size * 0.5f, y + size * 1.88f, x + size * 0.5f, y + size * 2.1f, size * 0.08f, size * 0.08f, gold)
            }
        }
    }

    companion object {
        /** How far down the line stands that shows how much of the video has been played. */
        fun playerLine(ratio: Float): Float = Frame.PLAYER.window(ratio).bottom + minOf(ratio, 1f) * (if (ratio < 1) 0.31f else 0.12f)
    }
}
