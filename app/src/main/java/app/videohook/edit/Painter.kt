package app.videohook.edit

import android.content.Context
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
import android.text.Layout as TextLayout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import app.videohook.R
import java.text.BreakIterator
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

val Face.font: Int
    get() = when (this) {
        Face.READEX -> R.font.readex_pro_semibold
        Face.TAJAWAL -> R.font.tajawal
        Face.REEM -> R.font.reem_kufi
        Face.AMIRI -> R.font.amiri
        Face.RUQAA -> R.font.aref_ruqaa
        Face.LALEZAR -> R.font.lalezar
        Face.RAKKAS -> R.font.rakkas
        Face.MARHEY -> R.font.marhey
    }

/** Draws everything that is laid over the video: words, frames, and what is in the air. */
class Painter(private val context: Context) {
    private val faces = HashMap<Face, Typeface>()

    private fun face(face: Face): Typeface = faces.getOrPut(face) { ResourcesCompat.getFont(context, face.font) ?: Typeface.DEFAULT_BOLD }

    /** Words are drawn whole, line by line, or up to a word. */
    class Script(val parts: List<String>)

    fun script(words: Words): Script = Script(
        when (words.entry) {
            Entry.LINES -> words.text.lines().map(String::trim).filter(String::isNotEmpty)
            else -> listOf(words.text.trim())
        }.filter(String::isNotEmpty),
    )

    /** How many steps it takes until all of [words] can be seen. */
    fun steps(words: Words): Int = when (words.entry) {
        Entry.WORDS -> ends(words.text.trim()).size.coerceAtLeast(1)
        Entry.LINES -> script(words).parts.size.coerceAtLeast(1)
        else -> 1
    }

    /** Where each word ends. */
    private fun ends(text: String): List<Int> {
        val words = BreakIterator.getLineInstance().apply { setText(text) }
        return generateSequence { words.next().takeIf { it != BreakIterator.DONE } }.toList()
    }

    private data class Laid(val layout: StaticLayout, val paint: TextPaint, val size: Float, val edge: Float) {
        val width = (layout.width + 2 * edge).toInt().coerceAtLeast(1)
        val height = (layout.height + 2 * edge).toInt().coerceAtLeast(1)
    }

    /** How large the words are in a video that is [width] by [height]. */
    fun size(words: Words, width: Int, height: Int): Pair<Int, Int> {
        val lines = script(words).parts.map { lay(words, it, width, height) }
        return (lines.maxOfOrNull { it.width } ?: 0) to (lines.maxOfOrNull { it.height } ?: 0)
    }

    private fun lay(words: Words, text: String, width: Int, height: Int): Laid {
        val size = words.size * minOf(width, height)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = face(words.face)
            textSize = size
            color = words.color
        }
        val room = (width * 0.86f - size * 0.8f).toInt().coerceAtLeast(1)
        fun lay(width: Int) = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(TextLayout.Alignment.ALIGN_CENTER).setIncludePad(false).setLineSpacing(0f, if (words.face == Face.AMIRI || words.face == Face.RUQAA) 1f else 1.12f).build()
        val wide = lay(room).run { (0 until lineCount).maxOf { ceil(getLineWidth(it)).toInt() } }.coerceIn(1, room)
        return Laid(lay(wide), paint, size, size * if (words.ink == Ink.GLOW) 0.8f else 0.42f)
    }

    /** [words] for a video that is [width] by [height], as far as [step]. Null when there is nothing to draw. */
    fun words(words: Words, step: Int, width: Int, height: Int): Bitmap? {
        val script = script(words).parts
        val text = (if (words.entry == Entry.LINES) script.getOrNull(step - 1) else script.firstOrNull()) ?: return null
        val laid = lay(words, text, width, height)
        val (layout, paint, size, edge) = laid
        val bitmap = createBitmap(laid.width, laid.height)
        val canvas = Canvas(bitmap)
        val box = RectF(edge * 0.12f, edge * 0.3f, bitmap.width - edge * 0.12f, bitmap.height - edge * 0.3f)
        val back = Paint(Paint.ANTI_ALIAS_FLAG)
        when (words.ink) {
            Ink.BOX -> canvas.drawRoundRect(box, size * 0.3f, size * 0.3f, back.apply { color = 0x99101618.toInt() })
            Ink.TAG -> canvas.drawRoundRect(box, size * 0.18f, size * 0.18f, back.apply { color = words.color })
            else -> Unit
        }
        canvas.withTranslation(edge, edge) {
            if (words.entry == Entry.WORDS) {
                val shown = Path().also { layout.getSelectionPath(0, ends(text).getOrElse(step - 1) { text.length }, it) }
                // Marks above and below a line are drawn past it.
                withClip(Path(shown).apply { op(Path(shown).apply { offset(0f, -size * 0.2f) }, Path.Op.UNION); op(Path(shown).apply { offset(0f, size * 0.2f) }, Path.Op.UNION) }) { draw(layout, words, size) }
            } else {
                draw(layout, words, size)
            }
        }
        return bitmap
    }

    private fun Canvas.draw(layout: StaticLayout, words: Words, size: Float) {
        val paint = layout.paint
        when (words.ink) {
            Ink.PLAIN -> paint.setShadowLayer(size * 0.14f, 0f, size * 0.03f, 0xA0000000.toInt())
            Ink.BOX -> Unit
            Ink.TAG -> paint.color = if (isLight(words.color)) 0xFF1A2427.toInt() else Color.WHITE
            Ink.OUTLINE -> {
                paint.style = Paint.Style.STROKE
                paint.strokeJoin = Paint.Join.ROUND
                paint.strokeWidth = size * 0.16f
                paint.color = if (isLight(words.color)) 0xFF11181A.toInt() else Color.WHITE
                layout.draw(this)
                paint.style = Paint.Style.FILL
                paint.color = words.color
            }
            Ink.GLOW -> {
                // Light can only be seen where it is darker around it.
                paint.setShadowLayer(size * 0.5f, 0f, size * 0.04f, 0xCC0B0714.toInt())
                layout.draw(this)
                paint.setShadowLayer(size * 0.55f, 0f, 0f, words.color)
                layout.draw(this)
                paint.setShadowLayer(size * 0.2f, 0f, 0f, words.color)
                paint.color = blend(words.color, Color.WHITE, 0.72f)
            }
        }
        layout.draw(this)
        paint.clearShadowLayer()
    }

    /** What lies over the video in [frame]. Null for those that have nothing. */
    fun frame(frame: Frame, width: Int, height: Int): Bitmap? {
        if (frame == Frame.NONE || frame == Frame.CARD) return null
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        val side = minOf(width, height).toFloat()
        val w = width.toFloat()
        val h = height.toFloat()
        val window = frame.window(w / h).run { RectF(left * w, top * h, right * w, bottom * h) }
        val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        when (frame) {
            Frame.NONE, Frame.CARD -> Unit
            Frame.BARS -> {
                val bar = if (w > h) ((h - w / 2.39f) / 2).coerceAtLeast(h * 0.06f) else h * 0.115f
                paint.color = Color.BLACK
                canvas.drawRect(0f, 0f, w, bar, paint)
                canvas.drawRect(0f, h - bar, w, h, paint)
            }

            Frame.LINE -> {
                val inset = side * 0.055f
                line.color = 0xE6FFFFFF.toInt()
                line.strokeWidth = side * 0.0045f
                canvas.drawRect(inset, inset, w - inset, h - inset, line)
                line.strokeWidth = side * 0.0018f
                val inner = inset + side * 0.016f
                canvas.drawRect(inner, inner, w - inner, h - inner, line)
            }

            Frame.POLAROID -> {
                paper(canvas, w, h, 0xFFE9E3D8.toInt())
                val edge = side * 0.045f
                val card = RectF(window.left - edge, window.top - edge, window.right + edge, window.bottom + side * 0.2f)
                shadow(canvas, card, side)
                canvas.drawRect(card, paint.apply { color = 0xFFFDFCF9.toInt() })
                canvas.drawRect(window, hole)
                line.strokeWidth = side * 0.002f
                line.color = 0x30000000
                canvas.drawRect(window, line)
                tape(canvas, w / 2, card.top, side, -4f)
            }

            Frame.PAPER -> {
                paper(canvas, w, h, 0xFFD8C7A8.toInt())
                val sheet = RectF(window).apply { inset(-side * 0.035f, -side * 0.035f) }
                shadow(canvas, sheet, side)
                canvas.drawPath(torn(sheet, side * 0.016f), paint.apply { color = 0xFFF7F2E7.toInt() })
                canvas.drawPath(torn(window, side * 0.007f), hole)
                tape(canvas, window.left + side * 0.08f, window.top - side * 0.02f, side, -38f)
                tape(canvas, window.right - side * 0.08f, window.bottom + side * 0.02f, side, -38f)
            }

            Frame.FILM -> film(canvas, w, h, window, side, hole)
            Frame.FINDER -> {
                val inset = side * 0.07f
                val arm = side * 0.1f
                line.color = 0xF0FFFFFF.toInt()
                line.strokeWidth = side * 0.006f
                for (x in listOf(inset to 1, w - inset to -1)) for (y in listOf(inset to 1, h - inset to -1)) {
                    canvas.drawPath(Path().apply { moveTo(x.first + arm * x.second, y.first); lineTo(x.first, y.first); lineTo(x.first, y.first + arm * y.second) }, line)
                }
                line.strokeWidth = side * 0.0035f
                canvas.drawLine(w / 2 - arm * 0.3f, h / 2, w / 2 + arm * 0.3f, h / 2, line)
                canvas.drawLine(w / 2, h / 2 - arm * 0.3f, w / 2, h / 2 + arm * 0.3f, line)
                val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face(Face.READEX); textSize = side * 0.042f; color = Color.WHITE; setShadowLayer(4f, 0f, 1f, 0x90000000.toInt()) }
                canvas.drawText("REC", inset + side * 0.075f, inset + side * 0.078f, text)
                val battery = RectF(w - inset - side * 0.115f, inset + side * 0.04f, w - inset - side * 0.035f, inset + side * 0.078f)
                canvas.drawRoundRect(battery, side * 0.008f, side * 0.008f, line)
                paint.color = Color.WHITE
                canvas.drawRect(battery.right + side * 0.004f, battery.centerY() - side * 0.008f, battery.right + side * 0.011f, battery.centerY() + side * 0.008f, paint)
                battery.inset(side * 0.007f, side * 0.007f)
                battery.right -= battery.width() * 0.3f
                canvas.drawRect(battery, paint)
            }

            Frame.ARCH -> arch(canvas, w, h, window, side, hole)
            Frame.LANTERNS -> lanterns(canvas, w, side, listOf(0.09f to 0.2f, 0.24f to 0.09f, 0.78f to 0.12f, 0.92f to 0.24f))
        }
        return bitmap
    }

    private fun paper(canvas: Canvas, w: Float, h: Float, color: Int) {
        canvas.drawColor(color)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 900) {
            paint.color = if (i % 2 == 0) 0x0E000000 else 0x18FFFFFF
            canvas.withRotation(chance(i + 7) * 180, chance(i * 3) * w, chance(i * 3 + 1) * h) {
                drawRect(chance(i * 3) * w, chance(i * 3 + 1) * h, chance(i * 3) * w + w * 0.02f * chance(i), chance(i * 3 + 1) * h + 1.5f, paint)
            }
        }
        paint.shader = RadialGradient(w / 2, h / 2, maxOf(w, h) * 0.75f, intArrayOf(0, 0, 0x38000000), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
    }

    private fun shadow(canvas: Canvas, card: RectF, side: Float) =
        canvas.drawRect(RectF(card).apply { offset(0f, side * 0.012f) }, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66000000; maskFilter = BlurMaskFilter(side * 0.03f, BlurMaskFilter.Blur.NORMAL) })

    private fun tape(canvas: Canvas, x: Float, y: Float, side: Float, turn: Float) = canvas.withRotation(turn, x, y) {
        drawRect(x - side * 0.1f, y - side * 0.026f, x + side * 0.1f, y + side * 0.026f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB8EADFB4.toInt() })
    }

    /** The outline of [sheet], as if it was torn by hand. */
    private fun torn(sheet: RectF, depth: Float): Path = Path().apply {
        val steps = 46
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

    /** A strip of film that runs along the longer side. */
    private fun film(canvas: Canvas, w: Float, h: Float, window: RectF, side: Float, hole: Paint) {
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
    private fun arch(canvas: Canvas, w: Float, h: Float, window: RectF, side: Float, hole: Paint) {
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
            lanterns(canvas, w, side, listOf(0.1f to 0.15f, 0.9f to 0.15f))
            crescent(canvas, w / 2, window.top * 0.45f, side * 0.052f)
        }
    }

    private fun crescent(canvas: Canvas, x: Float, y: Float, size: Float) {
        val moon = Path().apply { addCircle(x, y, size, Path.Direction.CW) }
        moon.op(Path().apply { addCircle(x + size * 0.42f, y - size * 0.12f, size * 0.82f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
        val gold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEBCB82.toInt(); setShadowLayer(size * 0.5f, 0f, 0f, 0x90EBCB82.toInt()) }
        canvas.drawPath(moon, gold)
        canvas.drawPath(star(x + size * 0.55f, y - size * 0.1f, size * 0.34f, 5, 0.42f), gold)
    }

    /** Lanterns and stars on strings: how far from the left, and how far down. */
    private fun lanterns(canvas: Canvas, w: Float, side: Float, places: List<Pair<Float, Float>>) {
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

    /** The red light of a camera that is recording. */
    fun light(size: Int): Bitmap = createBitmap(size, size).also {
        Canvas(it).drawCircle(size / 2f, size / 2f, size * 0.42f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE5392F.toInt() })
    }

    fun spark(spark: Spark, tint: Int, size: Int): Bitmap = createBitmap(size, size).also { bitmap ->
        val canvas = Canvas(bitmap)
        val s = size.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint }
        when (spark) {
            Spark.STAR -> {
                paint.setShadowLayer(s * 0.12f, 0f, 0f, tint)
                canvas.drawPath(star(s / 2, s / 2, s * 0.42f, 4, 0.16f), paint)
            }
            Spark.PIECE -> canvas.drawRect(s * 0.22f, 0f, s * 0.78f, s, paint)
            Spark.HEART -> canvas.drawPath(heart(s), paint)
            Spark.PETAL -> canvas.drawPath(Path().apply {
                moveTo(s * 0.5f, s * 0.04f)
                cubicTo(s * 1.02f, s * 0.25f, s * 0.9f, s * 0.85f, s * 0.5f, s * 0.97f)
                cubicTo(s * 0.1f, s * 0.85f, s * -0.02f, s * 0.25f, s * 0.5f, s * 0.04f)
                close()
            }, paint)
            Spark.FLAKE -> canvas.drawCircle(s / 2, s / 2, s / 2, soft(s, tint, 0.35f))
            Spark.CIRCLE -> canvas.drawCircle(s / 2, s / 2, s / 2, soft(s, tint, 0.82f))
            Spark.LEAK -> canvas.drawCircle(s / 2, s / 2, s / 2, soft(s, tint, 0f))
        }
    }

    /** A round light that is even up to [solid] of its size, and fades from there. */
    private fun soft(size: Float, tint: Int, solid: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(size / 2, size / 2, size / 2, intArrayOf(tint, tint, tint and 0xFFFFFF), floatArrayOf(0f, solid, 1f), Shader.TileMode.CLAMP)
    }

    /** A photo with the white edge of a print. */
    fun card(photo: Bitmap, edge: Float, below: Float): Bitmap {
        val side = photo.width * edge
        val bitmap = createBitmap((photo.width + 2 * side).toInt(), (photo.height + side + photo.width * below).toInt())
        Canvas(bitmap).run {
            drawColor(0xFFFBF9F4.toInt())
            drawBitmap(photo, side, side, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return bitmap
    }

    companion object {
        fun isLight(color: Int): Boolean = Color.red(color) * 0.299 + Color.green(color) * 0.587 + Color.blue(color) * 0.114 > 150

        private fun blend(from: Int, to: Int, part: Float): Int {
            fun mix(a: Int, b: Int) = (a + (b - a) * part).toInt()
            return Color.rgb(mix(Color.red(from), Color.red(to)), mix(Color.green(from), Color.green(to)), mix(Color.blue(from), Color.blue(to)))
        }

        private fun star(x: Float, y: Float, size: Float, points: Int, waist: Float) = Path().apply {
            for (i in 0 until points * 2) {
                val far = if (i % 2 == 0) size else size * waist
                val turn = Math.PI * i / points - Math.PI / 2
                val atX = x + far * cos(turn).toFloat()
                val atY = y + far * sin(turn).toFloat()
                if (i == 0) moveTo(atX, atY) else lineTo(atX, atY)
            }
            close()
        }

        private fun heart(size: Float) = Path().apply {
            moveTo(0.5f, 0.92f)
            cubicTo(-0.18f, 0.48f, 0.08f, -0.06f, 0.5f, 0.26f)
            cubicTo(0.92f, -0.06f, 1.18f, 0.48f, 0.5f, 0.92f)
            close()
            transform(Matrix().apply { setScale(size, size) })
        }
    }
}
