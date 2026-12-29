package app.videohook.photo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.graphics.withClip
import androidx.core.graphics.withRotation
import app.videohook.edit.Cutout
import app.videohook.edit.Entry
import app.videohook.edit.Frame
import app.videohook.edit.Layer
import app.videohook.edit.Painter
import app.videohook.edit.Window
import app.videohook.edit.Words
import app.videohook.edit.window
import java.io.File
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Makes the finished picture out of a [Shot], whose files are in [folder]. What an earlier step made is kept, so that moving a slider only
 * repeats the steps after it. One at a time: it isn't made for being asked from two sides at once.
 */
internal class Studio(private val folder: File, private val painter: Painter, private val table: (String) -> Cube?) {
    /** The result of a step, and everything that it was made from. */
    private class Kept(val from: List<Any?>, val picture: Bitmap)

    private var mended: Kept? = null
    private var posed: Kept? = null
    private var developed: Kept? = null
    private val files = HashMap<String, Bitmap?>()

    private fun open(name: String): Bitmap? = files.getOrPut(name) { BitmapFactory.decodeFile(File(folder, name).path) }

    private inline fun kept(old: Kept?, from: List<Any?>, make: () -> Bitmap): Kept = if (old != null && old.from == from) old else Kept(from, make())

    /** What [shot] looks like, made from [base], which is its photo in any size. Every other call gets another bitmap. */
    fun show(shot: Shot, base: Bitmap, cancelled: () -> Boolean = { false }, dressed: Boolean = true): Bitmap {
        val clean = kept(mended, listOf(base, shot.patches, shot.backdrop)) { mend(shot, base) }.also { mended = it }.picture
        val stood = kept(posed, listOf(clean, shot.pose)) { pose(clean, shot.pose) }.also { posed = it }.picture
        val done = kept(developed, listOf(stood, shot.adjust, shot.worn, shot.touches, shot.beauty)) { Darkroom.develop(stood, bath(shot, stood), cancelled) }.also { developed = it }.picture
        return if (dressed) dress(shot, done) else done
    }

    /** The same without keeping anything, for large photos. [base] is used up by this. */
    fun finish(shot: Shot, base: Bitmap): Bitmap {
        fun step(from: Bitmap, make: (Bitmap) -> Bitmap): Bitmap = make(from).also { if (it !== from) from.recycle() }
        val done = step(step(step(base) { mend(shot, it) }) { pose(it, shot.pose) }) { Darkroom.develop(it, bath(shot, it)) }
        return step(done) { dress(shot, it) }
    }

    /** Only the photo itself with everything that was taken out of it. */
    fun mended(shot: Shot, base: Bitmap): Bitmap = patched(shot.patches, base)

    fun forget() {
        mended = null
        posed = null
        developed = null
        files.clear()
    }

    private fun mend(shot: Shot, base: Bitmap): Bitmap {
        val clean = patched(shot.patches, base)
        val backdrop = shot.backdrop?.takeIf { it.kind != Backdrop.Kind.OWN } ?: return clean
        return behind(clean, backdrop)
    }

    private fun patched(patches: List<Patch>, base: Bitmap): Bitmap {
        if (patches.isEmpty()) return base
        val result = base.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)
        val (wide, high) = base.width.toFloat() to base.height.toFloat()
        patches.forEach { patch -> open(patch.file)?.let { canvas.drawBitmap(it, null, RectF(patch.left * wide, patch.top * high, patch.right * wide, patch.bottom * high), SOFT) } }
        return result
    }

    private fun behind(picture: Bitmap, backdrop: Backdrop): Bitmap {
        val (wide, high) = picture.width to picture.height
        val by = minOf(1f, MASK / maxOf(wide, high))
        val mask = backdrop.subject.paint((wide * by).roundToInt().coerceAtLeast(1), (high * by).roundToInt().coerceAtLeast(1), ::open)
        val result = createBitmap(wide, high)
        val canvas = Canvas(result)
        val all = RectF(0f, 0f, wide.toFloat(), high.toFloat())
        when (backdrop.kind) {
            Backdrop.Kind.OWN, Backdrop.Kind.CLEAR -> Unit
            Backdrop.Kind.COLOR -> canvas.drawColor(backdrop.color)
            Backdrop.Kind.GRADIENT -> canvas.drawPaint(Paint().apply { isDither = true; shader = LinearGradient(0f, 0f, 0f, high.toFloat(), backdrop.color, backdrop.second, Shader.TileMode.CLAMP) })
            Backdrop.Kind.PICTURE -> backdrop.file?.let(::open)?.let { canvas.cover(it, all, SOFT) }
            Backdrop.Kind.BLUR -> canvas.drawBitmap(blurredBehind(picture, mask, backdrop.blur), null, all, SOFT)
        }
        val cut = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
        // In rows, since a layer as large as the photo would take as much memory again.
        for (top in 0 until high step ROWS) {
            val row = RectF(0f, top.toFloat(), wide.toFloat(), minOf(top + ROWS, high).toFloat())
            canvas.withClip(row) {
                val layer = saveLayer(row, null)
                drawBitmap(picture, 0f, 0f, null)
                drawBitmap(mask, null, all, cut)
                restoreToCount(layer)
            }
        }
        return result
    }

    /** What is around the subject, out of focus. The subject itself leaves nothing in it. */
    private fun blurredBehind(picture: Bitmap, mask: Bitmap, much: Float): Bitmap {
        val by = minOf(1f, BLURRED / maxOf(picture.width, picture.height))
        val (wide, high) = (picture.width * by).roundToInt().coerceAtLeast(1) to (picture.height * by).roundToInt().coerceAtLeast(1)
        val points = IntArray(wide * high).also { picture.scale(wide, high).getPixels(it, 0, wide, 0, 0, wide, high) }
        val around = Darkroom.alpha(mask.scale(wide, high)).map { (1 - it * 1.15f).coerceIn(0.0004f, 1f) }
        val radius = minOf(wide, high) * (0.006f + 0.06f * much)
        val shares = around.blurred(radius)
        // Lights become larger than dark places, like in a lens.
        val colors = listOf(16, 8, 0).map { shift ->
            Plane(wide, high, FloatArray(points.size) { ((points[it] shr shift) and 0xFF).let { c -> c * c } * around.values[it] }).blurred(radius).with(shares) { sum, share -> sqrt(sum.coerceAtLeast(0f) / share.coerceAtLeast(1e-6f)) }
        }
        for (i in points.indices) points[i] = Color.rgb(colors[0].values[i].roundToInt().coerceIn(0, 255), colors[1].values[i].roundToInt().coerceIn(0, 255), colors[2].values[i].roundToInt().coerceIn(0, 255))
        return Bitmap.createBitmap(points, wide, high, Bitmap.Config.ARGB_8888)
    }

    private fun pose(picture: Bitmap, pose: Pose): Bitmap {
        if (pose == Pose.PLAIN) return picture
        val (wide, high) = pose.size(picture.width, picture.height)
        val result = createBitmap(wide, high)
        Canvas(result).drawBitmap(picture, pose.matrix(picture.width.toFloat(), picture.height.toFloat(), wide.toFloat(), high.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        result.setHasAlpha(picture.hasAlpha())
        return result
    }

    private fun bath(shot: Shot, picture: Bitmap) = Bath(
        shot.adjust, (shot.beauty.touches() + shot.touches).filter { !it.adjust.isPlain }.map { Local(mask(shot, it.area, picture.width, picture.height), it.adjust) },
        shot.worn.filter?.adjust ?: Adjust.PLAIN, shot.worn.table?.let(table), shot.worn.strength,
    )

    /** Where [area] is in a photo that was posed, and is [width] by [height] now. */
    fun mask(shot: Shot, area: Area, width: Int, height: Int): Bitmap {
        val by = minOf(1f, MASK / maxOf(shot.width, shot.height))
        val mask = area.paint((shot.width * by).roundToInt().coerceAtLeast(1), (shot.height * by).roundToInt().coerceAtLeast(1), ::open)
        if (shot.pose == Pose.PLAIN) return mask
        val less = minOf(1f, MASK / maxOf(width, height))
        val (wide, high) = (width * less).roundToInt().coerceAtLeast(1) to (height * less).roundToInt().coerceAtLeast(1)
        val result = createBitmap(wide, high)
        Canvas(result).drawBitmap(mask, shot.pose.matrix(mask.width.toFloat(), mask.height.toFloat(), wide.toFloat(), high.toFloat()), SOFT)
        return result
    }

    /** Puts the frame, the border, stickers and words on. */
    private fun dress(shot: Shot, photo: Bitmap): Bitmap {
        if (shot.frame == Frame.NONE && shot.rim.isNone && shot.stickers.isEmpty() && shot.words.isEmpty()) return photo
        val side = minOf(photo.width, photo.height)
        val edge = (side * shot.rim.width).roundToInt()
        val (wide, high) = photo.width to photo.height
        val result = createBitmap(wide + 2 * edge, high + 2 * edge)
        val canvas = Canvas(result)
        if (edge > 0) canvas.drawColor(shot.rim.color)
        canvas.translate(edge.toFloat(), edge.toFloat())
        val all = RectF(0f, 0f, wide.toFloat(), high.toFloat())
        val saved = canvas.save()
        if (shot.rim.round > 0) {
            val round = shot.rim.round * side
            // With a soft edge, which clipping wouldn't have.
            canvas.saveLayer(all, null)
            canvas.framed(shot, photo, all)
            val outside = Path().apply { fillType = Path.FillType.INVERSE_WINDING; addRoundRect(all, round, round, Path.Direction.CW) }
            canvas.drawPath(outside, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
        } else {
            canvas.framed(shot, photo, all)
        }
        canvas.restoreToCount(saved)
        shot.stickers.forEach { canvas.sticker(it, wide, high) }
        shot.words.forEach { canvas.words(it, wide, high) }
        return result
    }

    private fun Canvas.framed(shot: Shot, photo: Bitmap, all: RectF) {
        if (shot.frame == Frame.NONE) return drawBitmap(photo, 0f, 0f, null)
        val window = shot.frame.window(all.width() / all.height())
        if (window === Window.WHOLE) {
            drawBitmap(photo, 0f, 0f, null)
        } else {
            val small = photo.scale((photo.width * 48f / maxOf(photo.width, photo.height)).roundToInt().coerceAtLeast(1), (photo.height * 48f / maxOf(photo.width, photo.height)).roundToInt().coerceAtLeast(1))
            drawBitmap(small, null, all, SOFT)
            drawColor(0x66000000)
            val place = RectF(window.left * all.width(), window.top * all.height(), window.right * all.width(), window.bottom * all.height())
            val round = window.round * all.width()
            withClip(Path().apply { addRoundRect(place, round, round, Path.Direction.CW) }) { cover(photo, place, SOFT) }
        }
        painter.frame(shot.frame, all.width().toInt(), all.height().toInt(), shot.tint)?.let { drawBitmap(it, 0f, 0f, null) }
    }

    private fun Canvas.sticker(layer: Layer, wide: Int, high: Int) {
        val key = "layer ${layer.address} ${layer.dress} ${layer.cutout} ${minOf(wide, high)}"
        val picture = files.getOrPut(key) {
            painter.layer(layer, minOf(wide, high))?.let { own ->
                if (layer.kind == Layer.Kind.STICKER) own else layer.shown.on(own).let { if (layer.cutout == Cutout.PLAIN) it else painter.rounded(it, layer.cutout.round) }
            }
        } ?: return
        val (partX, partY) = layer.size(layer.spot, wide.toFloat() / high)
        val (halfX, halfY) = partX * wide / 2 to partY * high / 2
        val (x, y) = layer.spot.x * wide to layer.spot.y * high
        withRotation(layer.spot.turn, x, y) {
            drawBitmap(picture, null, RectF(x - halfX, y - halfY, x + halfX, y + halfY), Paint(SOFT).apply { alpha = (layer.spot.alpha * 255).roundToInt().coerceIn(0, 255) })
        }
    }

    private fun Canvas.words(words: Words, wide: Int, high: Int) {
        val picture = painter.words(words.copy(entry = Entry.NONE), 1, wide, high) ?: return
        val (x, y) = words.x * wide to words.y * high
        withRotation(words.turn, x, y) { drawBitmap(picture, x - picture.width / 2f, y - picture.height / 2f, SOFT) }
    }

    companion object {
        private const val MASK = 1_600f
        private const val BLURRED = 640f
        private const val ROWS = 256
        private val SOFT = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

        /** Fills [place] with the middle of [picture]. */
        internal fun Canvas.cover(picture: Bitmap, place: RectF, paint: Paint) {
            val times = maxOf(place.width() / picture.width, place.height() / picture.height)
            val (halfX, halfY) = picture.width * times / 2 to picture.height * times / 2
            withClip(place) { drawBitmap(picture, null, RectF(place.centerX() - halfX, place.centerY() - halfY, place.centerX() + halfX, place.centerY() + halfY), paint) }
        }
    }
}
