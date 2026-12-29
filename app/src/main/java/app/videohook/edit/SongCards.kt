package app.videohook.edit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import kotlin.math.max
import kotlin.math.roundToInt

/** [photo] in this [shape] and in the colors of [grade]. What is cut off is on both sides, or with [focus] more on one of them. */
internal fun crop(photo: Bitmap, shape: Float, grade: Grade, strength: Float, focus: Float = 0f): Bitmap {
    val wide = photo.width.toFloat() / photo.height > shape
    val width = if (wide) (photo.height * shape).roundToInt() else photo.width
    val height = if (wide) photo.height else (photo.width / shape).roundToInt()
    val left = ((photo.width - width) / 2 * (1 + focus)).roundToInt()
    val top = ((photo.height - height) / 2 * (1 + focus)).roundToInt()
    val result = createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1))
    Canvas(result).drawBitmap(photo, Rect(left, top, left + width, top + height), Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = grade.filter(strength) })
    return result
}

/** [photo] as the scene of [project] holds it. Null when the scene has no place for it, since the photo is behind everything. */
internal fun Painter.card(project: Project, photo: Bitmap): Bitmap? {
    val scene = project.songPhoto?.scene ?: return null
    return cut(crop(photo, scene.photoRatio ?: return null, project.look.grade, project.strength, project.clips.firstOrNull()?.focus ?: 0f), scene)
}

/** About what a [project] with a song looks like, drawn on [canvas] without the graphics chip. [air] draws what flies through the air. */
internal fun Painter.sketch(canvas: Canvas, project: Project, photo: Bitmap?, air: () -> Unit) {
    val song = project.songPhoto ?: return
    val (width, height) = canvas.width to canvas.height
    val whole = RectF(0f, 0f, width.toFloat(), height.toFloat())
    val colors = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    if (photo != null) {
        val shown = crop(photo, project.shape.ratio, project.look.grade, project.strength, project.clips.firstOrNull()?.focus ?: 0f)
        // Made tiny and large again, it is as soft as the chip makes it.
        val ground = if (song.scene.isWhole) shown else shown.scale(max(2, 10 * width / max(width, height)), max(2, 10 * height / max(width, height)))
        canvas.drawBitmap(ground, null, whole, colors)
    }
    val cards = photo?.let { card(project, it) }?.let { mapOf(SongShow.PHOTO to it) }.orEmpty()
    val layers = SongShow(this, width, height).at(project, song, cards, Bands.SAMPLE, minOf(project.lengthMs / 3, SKETCHED_MS))
    fun draw(pieces: List<Piece>) = pieces.forEach { piece -> piece.paint()?.let { canvas.draw(piece, width, height, it) } }
    draw(layers.behind)
    draw(layers.before)
    air()
    if (!project.blooms && (song.scene.isWhole || project.frame.window(project.shape.ratio) === Window.WHOLE)) frame(project.frame, width, height, project.tint)?.let { canvas.drawBitmap(it, 0f, 0f, null) }
    draw(layers.written)
}

/** By then everything has come, and the arm lies on the record. */
private const val SKETCHED_MS = 9_000L
