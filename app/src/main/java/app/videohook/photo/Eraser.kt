package app.videohook.photo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import kotlin.math.roundToInt

/** What was put in the place of something: [picture] covers the part of the photo that [place] says, and can be seen through where nothing changed. */
internal class Fill(val picture: Bitmap, val left: Float, val top: Float, val right: Float, val bottom: Float)

/** Takes things out of photos. */
internal object Eraser {
    /** How wide and high the pictures are that the model knows. */
    const val SIDE = 512
    private const val COARSE = 256
    private const val ROOM = 1f

    /**
     * Fills what [hole] covers of [photo]. Places that are far from each other are filled one by one, so that each is looked
     * at closely, unless all of them should be done [atOnce], which is as fast as one of them.
     */
    suspend fun erase(photo: Bitmap, hole: Bitmap, mind: Mind, atOnce: Boolean = false, onEach: suspend () -> Unit = {}): List<Fill> {
        val result = ArrayList<Fill>()
        // Later ones see what became of the earlier ones.
        var seen = photo
        val places = places(hole)
        val wanted = if (atOnce && places.isNotEmpty()) listOf(Box(places.minOf(Box::left), places.minOf(Box::top), places.maxOf(Box::right), places.maxOf(Box::bottom))) else places
        wanted.forEach { place ->
            onEach()
            val fill = fill(seen, hole, place, mind)
            result += fill
            if (seen === photo) seen = photo.copy(Bitmap.Config.ARGB_8888, true)
            Canvas(seen).drawBitmap(fill.picture, null, rect(fill, photo), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return result
    }

    private fun rect(fill: Fill, photo: Bitmap) = Rect((fill.left * photo.width).roundToInt(), (fill.top * photo.height).roundToInt(), (fill.right * photo.width).roundToInt(), (fill.bottom * photo.height).roundToInt())

    /** The boxes around everything in [mask] that isn't close to anything else in it, as parts of the photo. */
    fun places(mask: Bitmap): List<Box> {
        val by = COARSE.toFloat() / maxOf(mask.width, mask.height)
        val (wide, high) = (mask.width * by).roundToInt().coerceAtLeast(1) to (mask.height * by).roundToInt().coerceAtLeast(1)
        // Nothing may get lost in making it smaller.
        val full = Darkroom.alpha(mask)
        val solid = BooleanArray(wide * high)
        for (y in 0 until mask.height) for (x in 0 until mask.width) if (full.values[y * mask.width + x] > 0.05f) solid[(y * high / mask.height) * wide + x * wide / mask.width] = true
        val near = Plane(wide, high, FloatArray(solid.size) { if (solid[it]) -1f else 0f }).least(COARSE / 50)
        val label = IntArray(solid.size)
        val boxes = ArrayList<Box>()
        val queue = IntArray(solid.size)
        for (start in solid.indices) {
            if (near.values[start] == 0f || label[start] != 0) continue
            var (left, top, right, bottom) = listOf(wide, high, -1, -1)
            var (head, tail) = 0 to 1
            queue[0] = start
            label[start] = boxes.size + 1
            while (head < tail) {
                val at = queue[head++]
                val (x, y) = at % wide to at / wide
                if (solid[at]) {
                    left = minOf(left, x)
                    top = minOf(top, y)
                    right = maxOf(right, x)
                    bottom = maxOf(bottom, y)
                }
                for ((dx, dy) in SIDES) {
                    val (nx, ny) = x + dx to y + dy
                    if (nx !in 0 until wide || ny !in 0 until high) continue
                    val next = ny * wide + nx
                    if (near.values[next] == 0f || label[next] != 0) continue
                    label[next] = boxes.size + 1
                    queue[tail++] = next
                }
            }
            if (right >= 0) boxes += Box(left.toFloat() / wide, top.toFloat() / high, (right + 1f) / wide, (bottom + 1f) / high)
        }
        return boxes
    }

    private val SIDES = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

    private fun fill(photo: Bitmap, hole: Bitmap, place: Box, mind: Mind): Fill {
        val (wide, high) = photo.width to photo.height
        val longer = maxOf(place.width * wide, place.height * high)
        val side = (longer * (1 + 2 * ROOM)).roundToInt().coerceIn(minOf(256, maxOf(wide, high)), maxOf(wide, high))
        // The model gets a square. Where the photo is too narrow for that, everything in it is only wider or higher than it was.
        val (across, down) = minOf(side, wide) to minOf(side, high)
        val left = ((place.left + place.right) / 2 * wide - across / 2f).roundToInt().coerceIn(0, wide - across)
        val top = ((place.top + place.bottom) / 2 * high - down / 2f).roundToInt().coerceIn(0, high - down)
        val part = small(Bitmap.createBitmap(photo, left, top, across, down))
        val mask = createBitmap(SIDE, SIDE)
        val from = Rect((left.toFloat() / wide * hole.width).roundToInt(), (top.toFloat() / high * hole.height).roundToInt(), ((left + across).toFloat() / wide * hole.width).roundToInt(), ((top + down).toFloat() / high * hole.height).roundToInt())
        Canvas(mask).drawBitmap(hole, from, Rect(0, 0, SIDE, SIDE), Paint(Paint.FILTER_BITMAP_FLAG))
        // Only this place, and not what is near to it but will be filled on its own.
        val inside = Plane(SIDE, SIDE, FloatArray(SIDE * SIDE).also { solid ->
            val alpha = Darkroom.alpha(mask)
            val box = floatArrayOf((place.left * wide - left) / across - NEAR, (place.top * high - top) / down - NEAR, (place.right * wide - left) / across + NEAR, (place.bottom * high - top) / down + NEAR)
            for (y in 0 until SIDE) for (x in 0 until SIDE) {
                val (px, py) = (x + 0.5f) / SIDE to (y + 0.5f) / SIDE
                if (px in box[0]..box[2] && py in box[1]..box[3] && alpha.values[y * SIDE + x] > 0.02f) solid[y * SIDE + x] = 1f
            }
        })
        // More than what was painted, since the model leaves a thin line where its work begins.
        val gone = inside.map { -it }.least(EDGE).map { -it }
        val points = IntArray(SIDE * SIDE).also { part.getPixels(it, 0, SIDE, 0, 0, SIDE, SIDE) }
        val input = FloatArray(4 * SIDE * SIDE)
        val count = SIDE * SIDE
        for (i in 0 until count) {
            val keep = 1 - gone.values[i]
            input[i] = keep - 0.5f
            input[count + i] = (((points[i] shr 16) and 0xFF) / 127.5f - 1) * keep
            input[2 * count + i] = (((points[i] shr 8) and 0xFF) / 127.5f - 1) * keep
            input[3 * count + i] = ((points[i] and 0xFF) / 127.5f - 1) * keep
        }
        val output = mind(input)[0]
        // That line is left out again: what was made ends softly just before it.
        val soft = inside.map { -it }.least(EDGE - 3).map { -it }.mean(2)
        fun color(at: Int) = ((output[at] + 1) * 127.5f).roundToInt().coerceIn(0, 255)
        for (i in 0 until count) points[i] = Color.argb((soft.values[i] * 255).roundToInt().coerceIn(0, 255), color(i), color(count + i), color(2 * count + i))
        val picture = Bitmap.createBitmap(points, SIDE, SIDE, Bitmap.Config.ARGB_8888)
        return Fill(picture, left.toFloat() / wide, top.toFloat() / high, (left + across).toFloat() / wide, (top + down).toFloat() / high)
    }

    private const val NEAR = 0.02f
    private const val EDGE = 6

    /** In steps, or most points of a large photo would be left out. */
    private fun small(picture: Bitmap): Bitmap {
        var part = picture
        while (part.width > SIDE * 2 && part.height > SIDE * 2) part = part.scale(part.width / 2, part.height / 2)
        return part.scale(SIDE, SIDE)
    }
}

/** A part of a photo, whose edges are parts of its width and height. */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
}
