package app.videohook.album

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import app.videohook.edit.Face
import app.videohook.edit.Layer
import app.videohook.edit.Painter
import app.videohook.edit.blend
import app.videohook.edit.faint
import app.videohook.edit.filled
import app.videohook.edit.heart
import app.videohook.edit.isLight
import app.videohook.edit.star
import app.videohook.edit.stroked
import kotlin.math.roundToInt

/** Draws the pages of albums, in every size from a small picture to a sheet for the printer. */
class AlbumPainter(context: Context, /** Whether places without a photo can be seen. */ private val showsEmpty: Boolean = false) {
    private val painter = Painter(context)

    /** Opens a photo, with no side much longer than that many points. Null when it is gone. */
    fun interface Prints {
        fun open(print: Print, longest: Int): Bitmap?
    }

    /** The page at [index], [width] points wide. */
    fun page(album: Album, index: Int, width: Int, prints: Prints): Bitmap = createBitmap(width, (width / album.paper.ratio).roundToInt().coerceAtLeast(1)).also { Canvas(it).draw(album, index, it.width.toFloat(), it.height.toFloat(), prints) }

    /** Where the photos of the page at [index] are when it is [w] by [h] large. */
    fun slots(album: Album, index: Int, w: Float, h: Float): List<Slot> {
        val page = album.pages.getOrNull(index) ?: return emptyList()
        if (index == 0 && !album.isCollage) return listOf(Cover.of(album.kind).slot(w, h))
        val shape = page.shape
        val side = minOf(w, h)
        val room = room(album, page, w, h)
        // Prints that lie on the table have edges of their own.
        return shape.slots(room, album.gap * side, page.prints.map { it?.shape ?: 1f })
    }

    /** What the photos of a page can use: all of it, or what the edges and the words leave. */
    private fun room(album: Album, page: Page, w: Float, h: Float): RectF {
        if (page.shape.isWhole) return RectF(0f, 0f, w, h)
        val side = minOf(w, h)
        val edge = album.edge * side
        val inRoom = page.shape.hasRoom
        return RectF(edge, edge + if (page.title.isNotBlank() && !inRoom) side * TITLE else 0f, w - edge, h - edge - if (page.note.isNotBlank() && !inRoom) side * NOTE else 0f)
    }

    /** How many points per inch the photo at [place] would have on paper. Null for an empty place. */
    fun sharpness(album: Album, index: Int, place: Int): Float? {
        val print = album.pages.getOrNull(index)?.prints?.getOrNull(place) ?: return null
        val slot = slots(album, index, album.paper.wide, album.paper.high).getOrNull(place) ?: return null
        val shown = print.shown(slot.box.width() / slot.box.height())
        return (shown[2] - shown[0]) / (slot.box.width() / 25.4f)
    }

    private fun Canvas.draw(album: Album, index: Int, w: Float, h: Float, prints: Prints) {
        val page = album.pages.getOrNull(index) ?: return
        val theme = Theme.of(album.kind)
        if (index == 0 && !album.isCollage) {
            Cover.of(album.kind).run { this@draw.draw(CoverSheet(album, theme, w, h)) { slot -> photo(page.prints.firstOrNull(), slot, 0f, prints, theme) } }
        } else {
            sheet(album, theme, w, h)
            inside(album, page, index, theme, w, h, prints)
        }
        page.stickers.forEach { sticker(it, w, h) }
    }

    private fun Canvas.sheet(album: Album, theme: Theme, w: Float, h: Float) {
        val paper = if (album.back == 0) theme.paper else album.back
        drawColor(paper)
        pattern(album.pattern, if (isLight(paper)) blend(paper, theme.accent, 0.3f) else blend(paper, Color.WHITE, 0.14f), w, h)
        if (album.isDecorated) with(Decor) { corners(album.kind, theme, w, h) }
    }

    private fun Canvas.inside(album: Album, page: Page, index: Int, theme: Theme, w: Float, h: Float, prints: Prints) {
        val side = minOf(w, h)
        val paper = if (album.back == 0) theme.paper else album.back
        val ink = if (isLight(paper) == isLight(theme.ink)) (if (isLight(paper)) 0xFF20272B.toInt() else Color.WHITE) else theme.ink
        val shape = page.shape
        slots(album, index, w, h).forEachIndexed { at, slot -> photo(page.prints.getOrNull(at), slot, if (shape.isWhole || shape.isPrints) 0f else album.round * side, prints, theme, shape.isPrints) }
        val edge = album.edge * side
        val rooms = shape.rooms(room(album, page, w, h), album.gap * side)
        if (rooms.isNotEmpty()) {
            val room = rooms.first()
            if (page.title.isBlank() && page.note.isBlank()) return
            val both = page.title.isNotBlank() && page.note.isNotBlank()
            val split = room.top + room.height() * if (both) 0.42f else 0f
            if (page.title.isNotBlank()) text(page.title, if (both) RectF(room.left, room.top, room.right, split) else room, theme.face, ink, side * 0.075f)
            if (page.note.isNotBlank()) text(page.note, RectF(room.left, split, room.right, room.bottom), theme.text, faint(ink, 0.85f), side * 0.038f)
            return
        }
        // On photos that fill the page, words need something dark behind them.
        if (shape.isWhole) {
            if (page.title.isBlank() && page.note.isBlank()) return
            drawRect(0f, h - side * 0.34f, w, h, filled(0).apply { this.shader = LinearGradient(0f, h - side * 0.34f, 0f, h, 0, 0xB0000000.toInt(), Shader.TileMode.CLAMP) })
            if (page.title.isNotBlank()) text(page.title, RectF(edge, h - side * (if (page.note.isBlank()) 0.17f else 0.22f), w - edge, h - side * (if (page.note.isBlank()) 0.05f else 0.11f)), theme.face, Color.WHITE, side * 0.07f)
            if (page.note.isNotBlank()) text(page.note, RectF(edge, h - side * 0.11f, w - edge, h - side * 0.03f), theme.text, 0xE6FFFFFF.toInt(), side * 0.034f)
            return
        }
        if (page.title.isNotBlank()) text(page.title, RectF(edge, edge * 0.6f, w - edge, edge + side * (TITLE - 0.012f)), theme.face, ink, side * 0.066f)
        if (page.note.isNotBlank()) text(page.note, RectF(edge, h - edge - side * (NOTE - 0.012f), w - edge, h - edge * 0.55f), theme.text, faint(ink, 0.85f), side * 0.034f)
    }

    private fun Canvas.photo(print: Print?, slot: Slot, round: Float, prints: Prints, theme: Theme, isPrint: Boolean = false) {
        val box = slot.box
        withRotation(slot.turn, box.centerX(), box.centerY()) {
            if (isPrint && (print != null || showsEmpty)) {
                val edge = minOf(box.width(), box.height()) * 0.045f
                val card = RectF(box).apply { inset(-edge, -edge) }
                // Shadows in steps, since blurring doesn't work the same way in every size.
                for (i in 4 downTo 1) drawRoundRect(RectF(card).apply { inset(-edge * 0.16f * i, -edge * 0.16f * i); offset(0f, edge * 0.2f) }, edge * 0.3f, edge * 0.3f, filled(0x12000000))
                drawRect(card, filled(Color.WHITE))
            }
            val path = slot.form(round)
            val shown = print?.let { it to it.shown(box.width() / box.height()) }
            val picture = shown?.let { (print, part) ->
                val by = maxOf(box.width() / (part[2] - part[0]), box.height() / (part[3] - part[1]))
                prints.open(print, (maxOf(print.width, print.height) * minOf(by, 1f)).roundToInt().coerceAtLeast(1))
            }
            if (picture == null) {
                if (showsEmpty || print != null) drawPath(path, filled(blend(theme.paper, theme.accent, 0.22f)))
            } else {
                val (print, part) = shown
                val by = picture.width.toFloat() / print.width
                withClip(path) { drawBitmap(picture, Rect((part[0] * by).roundToInt(), (part[1] * by).roundToInt(), (part[2] * by).roundToInt(), (part[3] * by).roundToInt()), box, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)) }
            }
        }
    }

    private fun Slot.form(round: Float): Path = if (this is FormedSlot) path else Path().apply { if (round > 0) addRoundRect(box, round, round, Path.Direction.CW) else addRect(box, Path.Direction.CW) }

    private fun Canvas.sticker(layer: Layer, w: Float, h: Float) {
        val picture = painter.layer(layer, minOf(w, h).roundToInt().coerceAtLeast(1)) ?: return
        val (wide, high) = layer.size(layer.spot, w / h)
        val (x, y) = layer.spot.x * w to layer.spot.y * h
        withRotation(layer.spot.turn, x, y) { drawBitmap(picture, null, RectF(x - wide * w / 2, y - high * h / 2, x + wide * w / 2, y + high * h / 2), Paint(Paint.FILTER_BITMAP_FLAG)) }
    }

    /** Draws [text] in the middle of [box], as large as [most] where it fits. */
    internal fun Canvas.text(text: String, box: RectF, face: Face, color: Int, most: Float) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = painter.face(face); this.color = color }
        val wide = box.width().roundToInt().coerceAtLeast(1)
        // Letters that are written like by hand are small for their size.
        var size = most * if (face == Face.RUQAA || face == Face.AMIRI) 1.28f else 1f
        var laid: StaticLayout
        do {
            paint.textSize = size
            laid = StaticLayout.Builder.obtain(text, 0, text.length, paint, wide).setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0f, 0.94f).setIncludePad(false).build()
            size *= 0.92f
        } while ((laid.height > box.height() || (0 until laid.lineCount).any { laid.getLineWidth(it) > wide + 1 }) && size > most * 0.25f)
        withTranslation(box.left, box.top + (box.height() - laid.height) / 2) { laid.draw(this) }
    }

    /** What a [Cover] is drawn from. */
    internal inner class CoverSheet(val album: Album, val theme: Theme, val w: Float, val h: Float) {
        val side = minOf(w, h)

        fun Canvas.title(box: RectF, color: Int = theme.coverInk, most: Float = side * 0.13f) {
            if (album.title.isNotBlank()) text(album.title, box, theme.face, color, most)
        }

        fun Canvas.subtitle(box: RectF, color: Int = faint(theme.coverInk, 0.82f), most: Float = side * 0.045f) {
            if (album.subtitle.isNotBlank()) text(album.subtitle, box, theme.text, color, most)
        }
    }

    private companion object {
        /** What the title and the words below the photos of a page need, as parts of its shorter side. */
        const val TITLE = 0.105f
        const val NOTE = 0.07f
    }
}

/** A place whose photo is cut out along [path]. */
internal class FormedSlot(box: RectF, val path: Path, turn: Float = 0f) : Slot(box, turn)

internal fun Canvas.pattern(pattern: Pattern, color: Int, w: Float, h: Float) {
    val side = minOf(w, h)
    val step = side / 22
    when (pattern) {
        Pattern.PLAIN -> Unit
        Pattern.DOTS -> for (row in 0..(h / step).toInt()) for (column in 0..(w / step).toInt()) drawCircle((column + if (row % 2 == 0) 0.25f else 0.75f) * step, (row + 0.5f) * step, step * 0.09f, filled(faint(color, 0.7f)))
        Pattern.STRIPES -> for (i in 0..(w / step).toInt() step 2) drawRect(i * step, 0f, (i + 1) * step, h, filled(faint(color, 0.3f)))
        Pattern.SQUARES -> {
            val line = stroked(faint(color, 0.55f), side * 0.0014f)
            for (i in 0..(w / step).toInt()) drawLine(i * step, 0f, i * step, h, line)
            for (i in 0..(h / step).toInt()) drawLine(0f, i * step, w, i * step, line)
        }

        Pattern.TILES -> {
            val tile = side / 6
            val line = stroked(faint(color, 0.6f), side * 0.0018f)
            for (row in 0..(h / tile).toInt()) for (column in 0..(w / tile).toInt()) {
                val (x, y) = (column + 0.5f) * tile to (row + 0.5f) * tile
                for (turn in listOf(0f, 45f)) withRotation(turn, x, y) { drawRect(x - tile * 0.34f, y - tile * 0.34f, x + tile * 0.34f, y + tile * 0.34f, line) }
                drawPath(star(x, y, tile * 0.19f, 8, 0.62f), line)
            }
        }
    }
}

internal fun Canvas.fall(w: Float, h: Float, vararg colors: Int) = drawRect(0f, 0f, w, h, filled(Color.BLACK).apply { isDither = true; shader = LinearGradient(0f, 0f, 0f, h, colors, null, Shader.TileMode.CLAMP) })

internal fun Canvas.glow(x: Float, y: Float, far: Float, color: Int) = drawCircle(x, y, far, filled(color).apply { shader = RadialGradient(x, y, far, color, color and 0xFFFFFF, Shader.TileMode.CLAMP) })

/** Gold that shines from one corner to the other. */
internal fun gold(box: RectF, color: Int, width: Float) = stroked(color, width).apply {
    strokeJoin = Paint.Join.MITER
    shader = LinearGradient(box.left, box.top, box.right, box.bottom, intArrayOf(blend(color, Color.WHITE, 0.5f), blend(color, Color.BLACK, 0.18f), blend(color, Color.WHITE, 0.4f), blend(color, Color.BLACK, 0.25f)), null, Shader.TileMode.CLAMP)
}

internal fun heart(box: RectF): Path = heart(1f).apply { transform(Matrix().apply { setRectToRect(RectF(0f, 0f, 1f, 1f), box, Matrix.ScaleToFit.FILL) }) }
