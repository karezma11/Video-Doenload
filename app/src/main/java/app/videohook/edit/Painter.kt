package app.videohook.edit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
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
import android.util.Log
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import androidx.core.graphics.withRotation
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import androidx.core.net.toUri
import app.videohook.R
import java.io.IOException
import java.text.BreakIterator
import kotlin.math.ceil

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
        Face.ALEXANDRIA -> R.font.alexandria
        Face.MESSIRI -> R.font.el_messiri
        Face.LEMONADA -> R.font.lemonada
        Face.KATIBEH -> R.font.katibeh
        Face.BLAKA -> R.font.blaka
        Face.QAHIRI -> R.font.qahiri
    }

/** Draws everything that is laid over the video: words, frames, and what is in the air. */
class Painter(private val context: Context) {
    private val faces = HashMap<Face, Typeface>()
    private val frames = Frames(context.getString(R.string.frame_live), ::face)

    internal fun face(face: Face): Typeface = faces.getOrPut(face) { ResourcesCompat.getFont(context, face.font) ?: Typeface.DEFAULT_BOLD }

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
        Entry.WORDS, Entry.TYPE -> ends(words).size.coerceAtLeast(1)
        Entry.LINES -> script(words).parts.size.coerceAtLeast(1)
        else -> 1
    }

    /** Where each word ends, or each letter when they are typed. */
    private fun ends(words: Words): List<Int> {
        val parts = (if (words.entry == Entry.TYPE) BreakIterator.getCharacterInstance() else BreakIterator.getLineInstance()).apply { setText(words.text.trim()) }
        return generateSequence { parts.next().takeIf { it != BreakIterator.DONE } }.toList()
    }

    private data class Laid(val layout: StaticLayout, val paint: TextPaint, val size: Float, val edge: Float) {
        val width = (layout.width + 2 * edge).toInt().coerceAtLeast(1)
        val height = (layout.height + 2 * edge).toInt().coerceAtLeast(1)
    }

    /** How large the words are in a video that is [width] by [height]. They take no more than [room] of its width. */
    fun size(words: Words, width: Int, height: Int, room: Float = ROOM): Pair<Int, Int> {
        val lines = script(words).parts.map { lay(words, it, width, height, room) }
        return (lines.maxOfOrNull { it.width } ?: 0) to (lines.maxOfOrNull { it.height } ?: 0)
    }

    private fun lay(words: Words, text: String, width: Int, height: Int, part: Float): Laid {
        val size = words.size * minOf(width, height)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = face(words.face)
            textSize = size
            color = words.color
        }
        val room = (width * part - size * 0.8f).toInt().coerceAtLeast(1)
        // Some fonts leave far more room between lines than others.
        val spacing = if (words.face == Face.AMIRI || words.face == Face.RUQAA) 1f else minOf(1.12f, 1.36f * size / paint.fontSpacing)
        fun lay(width: Int) = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(TextLayout.Alignment.ALIGN_CENTER).setIncludePad(false).setLineSpacing(0f, spacing).build()
        val wide = lay(room).run { (0 until lineCount).maxOf { ceil(getLineWidth(it)).toInt() } }.coerceIn(1, room)
        return Laid(lay(wide), paint, size, size * if (words.ink == Ink.GLOW) 0.8f else 0.42f)
    }

    /** [words] for a video that is [width] by [height], as far as [step]. Null when there is nothing to draw. */
    fun words(words: Words, step: Int, width: Int, height: Int, room: Float = ROOM): Bitmap? {
        val script = script(words).parts
        val text = (if (words.entry == Entry.LINES) script.getOrNull(step - 1) else script.firstOrNull()) ?: return null
        val laid = lay(words, text, width, height, room)
        val (layout, paint, size, edge) = laid
        val bitmap = createBitmap(laid.width, laid.height)
        val canvas = Canvas(bitmap)
        val box = RectF(edge * 0.12f, edge * 0.3f, bitmap.width - edge * 0.12f, bitmap.height - edge * 0.3f)
        when (words.ink) {
            Ink.BOX -> canvas.drawRoundRect(box, size * 0.3f, size * 0.3f, filled(0x99101618.toInt()))
            Ink.TAG -> canvas.drawRoundRect(box, size * 0.18f, size * 0.18f, filled(words.color))
            Ink.GLASS -> {
                canvas.drawRoundRect(box, size * 0.4f, size * 0.4f, filled(0x3DFFFFFF))
                canvas.drawRoundRect(box, size * 0.4f, size * 0.4f, stroked(0xB0FFFFFF.toInt(), size * 0.025f))
            }
            Ink.BUBBLE -> {
                box.bottom -= size * 0.06f
                val x = box.left + box.width() * 0.26f
                canvas.drawPath(Path().apply { moveTo(x - size * 0.12f, box.bottom - size * 0.1f); lineTo(x + size * 0.3f, box.bottom - size * 0.1f); lineTo(x - size * 0.1f, bitmap.height.toFloat()); close() }, filled(words.color))
                canvas.drawRoundRect(box, size * 0.5f, size * 0.5f, filled(words.color))
            }
            // The felt pen goes over each line by itself, and never quite straight.
            Ink.MARKER -> for (line in 0 until layout.lineCount) {
                val from = edge + layout.getLineLeft(line) - size * 0.16f
                val to = edge + layout.getLineRight(line) + size * 0.16f
                val top = edge + layout.getLineBaseline(line) - size * 0.62f
                canvas.drawPath(Path().apply {
                    moveTo(from, top + size * 0.05f * chance(line)); lineTo(to, top - size * 0.05f * chance(line + 9)); lineTo(to - size * 0.05f, top + size * 0.86f); lineTo(from + size * 0.06f, top + size * (0.84f + 0.06f * chance(line + 5))); close()
                }, filled(words.color))
            }
            else -> Unit
        }
        canvas.withTranslation(edge, edge) {
            if (words.entry == Entry.WORDS || words.entry == Entry.TYPE) {
                val shown = Path().also { layout.getSelectionPath(0, ends(words).getOrElse(step - 1) { text.length }, it) }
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
            Ink.BOX, Ink.GLASS -> Unit
            Ink.TAG, Ink.BUBBLE, Ink.MARKER -> paint.color = if (isLight(words.color)) 0xFF1A2427.toInt() else Color.WHITE
            Ink.HOLLOW -> {
                paint.style = Paint.Style.STROKE
                paint.strokeJoin = Paint.Join.ROUND
                paint.strokeWidth = size * 0.06f
                paint.setShadowLayer(size * 0.1f, 0f, size * 0.02f, 0x90000000.toInt())
                layout.draw(this)
                paint.clearShadowLayer()
                // Letters lie over each other where they are joined. Without what is inside, only the outline of the whole word stays.
                paint.style = Paint.Style.FILL
                paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            }
            Ink.GOLD -> metal(layout, 0xFF9C6A1E.toInt(), 0xFFFBE9B0.toInt(), 0xFFD79F3C.toInt(), 0xFFFFF4D0.toInt(), 0xFFB9832B.toInt())
            Ink.SILVER -> metal(layout, 0xFF5E6B78.toInt(), 0xFFF7FBFF.toInt(), 0xFF9AA9B8.toInt(), 0xFFFFFFFF.toInt(), 0xFF7E8FA3.toInt())
            Ink.SUNSET -> metal(layout, words.color, blend(words.color, 0xFFFF9A5A.toInt(), 0.5f), blend(words.color, 0xFFE0409A.toInt(), 0.75f))
            Ink.SHADOW -> {
                paint.color = if (isLight(words.color)) 0xFF16181A.toInt() else Color.WHITE
                for (i in 1..6) withTranslation(size * 0.0115f * i, size * 0.0115f * i) { layout.draw(this) }
                paint.color = words.color
            }
            Ink.UNDERLINE -> {
                paint.setShadowLayer(size * 0.14f, 0f, size * 0.03f, 0xA0000000.toInt())
                val last = layout.lineCount - 1
                val y = layout.getLineBaseline(last) + size * 0.42f
                val from = layout.getLineLeft(last)
                val to = layout.getLineRight(last)
                drawPath(Path().apply { moveTo(to, y); quadTo((from + to) / 2, y - size * 0.13f, from, y + size * 0.02f); quadTo((from + to) / 2, y - size * 0.05f, to - (to - from) * 0.15f, y + size * 0.1f) }, stroked(words.color, size * 0.05f))
            }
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
        paint.shader = null
        paint.xfermode = null
    }

    /** Lets each line shine from its top to its bottom in [colors]. */
    private fun Canvas.metal(layout: StaticLayout, vararg colors: Int) {
        val paint = layout.paint
        paint.setShadowLayer(paint.textSize * 0.1f, 0f, paint.textSize * 0.035f, 0xB0000000.toInt())
        layout.draw(this)
        paint.clearShadowLayer()
        paint.shader = LinearGradient(0f, 0f, 0f, layout.height.toFloat() / layout.lineCount, colors, null, Shader.TileMode.REPEAT)
    }

    /** What lies over the video in [frame]. Null for those that have nothing. */
    fun frame(frame: Frame, width: Int, height: Int, tint: Int = 0): Bitmap? = frames.paint(frame, width, height, if (tint == 0) frame.tint else tint)

    /** The red light of a camera that is recording. */
    fun light(size: Int): Bitmap = createBitmap(size, size).also {
        Canvas(it).drawCircle(size / 2f, size / 2f, size * 0.42f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE5392F.toInt() })
    }

    fun dot(size: Int): Bitmap = createBitmap(size, size).also { Canvas(it).drawCircle(size / 2f, size / 2f, size * 0.46f, filled(Color.WHITE)) }

    /** The picture of a photo or a sticker that lies over a video whose shorter side is [side]. Null when its file is gone. */
    fun layer(layer: Layer, side: Int): Bitmap? = if (layer.kind == Layer.Kind.STICKER) {
        sticker(layer.address, (side / 2).coerceAtMost(512))
    } else {
        try {
            Photos.read(context, layer.address.toUri(), side)
        } catch (e: IOException) {
            Log.w("Painter", "${layer.address} is gone", e)
            null
        }
    }

    /** One of the phone's own little pictures, as large as [size] allows. */
    fun sticker(text: String, size: Int): Bitmap = createBitmap(size, size).also { bitmap ->
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            textSize = size * 0.8f
            textAlign = Paint.Align.CENTER
            color = Color.WHITE
        }
        val wide = paint.measureText(text)
        if (wide > size) paint.textSize *= size / wide
        Canvas(bitmap).drawText(text, size / 2f, size / 2f - (paint.ascent() + paint.descent()) / 2, paint)
    }

    /** For lines that are as long as they need to be. */
    fun bar(color: Int): Bitmap = createBitmap(4, 4).also { it.eraseColor(color) }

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
            Spark.LEAK, Spark.SMOKE, Spark.EMBER, Spark.FIREFLY -> canvas.drawCircle(s / 2, s / 2, s / 2, soft(s, tint, 0f))
            Spark.DRIP, Spark.STREAK, Spark.ROCKET -> canvas.drawRoundRect(0f, 0f, s, s, s * 0.4f, s * 0.4f, paint.apply { shader = LinearGradient(0f, 0f, 0f, s, faint(tint, 0f), tint, Shader.TileMode.CLAMP) })
            Spark.BAR -> canvas.drawRoundRect(0f, 0f, s, s, s * 0.12f, s * 0.12f, paint)
            Spark.BUBBLE -> {
                canvas.drawCircle(s / 2, s / 2, s * 0.46f, filled(tint).apply { shader = RadialGradient(s / 2, s / 2, s * 0.46f, intArrayOf(faint(tint, 0.04f), faint(tint, 0.1f), faint(tint, 0.6f)), floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP) })
                canvas.drawCircle(s / 2, s / 2, s * 0.46f, stroked(faint(tint, 0.8f), s * 0.02f))
                canvas.withRotation(-40f, s * 0.34f, s * 0.3f) { drawOval(RectF(s * 0.24f, s * 0.25f, s * 0.44f, s * 0.35f), filled(0xE0FFFFFF.toInt())) }
            }
            Spark.LEAF -> canvas.leaf(s / 2, s, s, 0f, tint)
            Spark.TWINKLE -> canvas.drawCircle(s / 2, s / 2, s / 2, soft(s, tint, 0.3f))
            Spark.GLINT -> {
                canvas.drawCircle(s / 2, s / 2, s * 0.3f, filled(tint).apply { shader = RadialGradient(s / 2, s / 2, s * 0.3f, faint(tint, 0.65f), faint(tint, 0f), Shader.TileMode.CLAMP) })
                canvas.drawPath(glint(s / 2, s / 2, s * 0.49f), paint)
            }
            Spark.NOTE -> {
                val stem = stroked(tint, s * 0.07f)
                canvas.drawLine(s * 0.36f, s * 0.24f, s * 0.36f, s * 0.8f, stem)
                canvas.drawLine(s * 0.84f, s * 0.14f, s * 0.84f, s * 0.7f, stem)
                canvas.drawPath(Path().apply { moveTo(s * 0.325f, s * 0.2f); lineTo(s * 0.875f, s * 0.08f); lineTo(s * 0.875f, s * 0.25f); lineTo(s * 0.325f, s * 0.37f); close() }, paint)
                for ((x, y) in listOf(0.25f to 0.81f, 0.73f to 0.71f)) canvas.withRotation(-20f, x * s, y * s) { drawOval(RectF((x - 0.15f) * s, (y - 0.11f) * s, (x + 0.15f) * s, (y + 0.11f) * s), paint) }
            }
            // The place is as wide as the balloon and higher, for its string.
            Spark.BALLOON -> canvas.withScale(1f, 1f / 1.6f) { balloon(s * 0.5f, s * 0.48f, s * 0.42f, tint) }
            Spark.BUTTERFLY -> {
                val dark = blend(tint, Color.BLACK, 0.55f)
                for (way in listOf(-1f, 1f)) canvas.withScale(way, 1f, s / 2, 0f) {
                    drawPath(Path().apply { moveTo(s * 0.5f, s * 0.5f); cubicTo(s * 0.55f, s * 0.1f, s * 0.98f, s * 0.02f, s * 0.97f, s * 0.25f); cubicTo(s * 0.96f, s * 0.48f, s * 0.7f, s * 0.56f, s * 0.5f, s * 0.52f); close() }, paint)
                    drawPath(Path().apply { moveTo(s * 0.5f, s * 0.52f); cubicTo(s * 0.72f, s * 0.52f, s * 0.9f, s * 0.66f, s * 0.8f, s * 0.84f); cubicTo(s * 0.7f, s * 0.98f, s * 0.53f, s * 0.8f, s * 0.5f, s * 0.6f); close() }, filled(blend(tint, Color.WHITE, 0.3f)))
                    drawPath(Path().apply { moveTo(s * 0.5f, s * 0.5f); cubicTo(s * 0.55f, s * 0.1f, s * 0.98f, s * 0.02f, s * 0.97f, s * 0.25f); cubicTo(s * 0.96f, s * 0.48f, s * 0.7f, s * 0.56f, s * 0.5f, s * 0.52f) }, stroked(dark, s * 0.025f))
                    drawCircle(s * 0.84f, s * 0.22f, s * 0.045f, filled(0xD0FFFFFF.toInt()))
                }
                canvas.drawRoundRect(s * 0.475f, s * 0.3f, s * 0.525f, s * 0.76f, s * 0.03f, s * 0.03f, filled(dark))
            }
            Spark.SPECK -> canvas.drawOval(RectF(0f, s * 0.1f, s, s * 0.9f), paint)
            Spark.CRESCENT -> {
                paint.setShadowLayer(s * 0.1f, 0f, 0f, tint)
                canvas.drawPath(crescent(s * 0.45f, s * 0.5f, s * 0.36f), paint)
                canvas.drawPath(star(s * 0.7f, s * 0.44f, s * 0.13f, 5, 0.45f), paint)
            }
            Spark.DAISY -> canvas.flower(s / 2, s / 2, s * 0.49f, tint, petals = 8)
            Spark.STREAMER -> canvas.drawPath(Path().apply {
                moveTo(s * 0.5f, 0f)
                for (i in 0 until 4) cubicTo(s * (if (i % 2 == 0) 1.05f else -0.05f), s * (i + 0.2f) / 4, s * (if (i % 2 == 0) 1.05f else -0.05f), s * (i + 0.8f) / 4, s * 0.5f, s * (i + 1) / 4)
            }, stroked(tint, s * 0.16f))
            Spark.CRYSTAL -> for (i in 0 until 6) canvas.withRotation(i * 60f, s / 2, s / 2) {
                val pen = stroked(tint, s * 0.035f)
                drawLine(s / 2, s / 2, s / 2, s * 0.04f, pen)
                for ((at, size) in listOf(0.3f to 0.13f, 0.16f to 0.09f)) for (way in listOf(-1, 1)) drawLine(s / 2, s * at, s / 2 + way * s * size, s * (at - size * 0.8f), pen)
            }
            Spark.FEATHER -> canvas.withTranslation(s / 2, s) {
                drawPath(leaf(s, 0.26f), filled(tint).apply { alpha = 225 })
                val pen = stroked(blend(tint, 0xFF8A7F78.toInt(), 0.35f), s * 0.018f)
                drawLine(0f, 0f, 0f, -s * 0.95f, pen)
                for (i in 0 until 7) for (way in listOf(-1, 1)) drawLine(0f, -s * (0.16f + i * 0.1f), way * s * 0.2f, -s * (0.28f + i * 0.1f), pen.apply { strokeWidth = s * 0.008f })
            }
        }
    }

    /** A round light that is even up to [solid] of its size, and fades from there. */
    private fun soft(size: Float, tint: Int, solid: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(size / 2, size / 2, size / 2, intArrayOf(tint, tint, tint and 0xFFFFFF), floatArrayOf(0f, solid, 1f), Shader.TileMode.CLAMP)
    }

    /** [photo] with corners that are round for [part] of its width. */
    fun rounded(photo: Bitmap, part: Float): Bitmap {
        if (part <= 0) return photo
        val round = photo.width * part
        return createBitmap(photo.width, photo.height).also {
            Canvas(it).drawRoundRect(0f, 0f, photo.width.toFloat(), photo.height.toFloat(), round, round, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) })
        }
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

    private companion object {
        /** Words leave some place free beside them. */
        const val ROOM = 0.86f
    }
}
