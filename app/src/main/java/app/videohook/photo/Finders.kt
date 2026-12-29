package app.videohook.photo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Finds all of something that a finger touched. */
internal object Picker {
    const val SIDE = 512
    private const val POINT = 6

    /** Less than this of a photo is looked at a second time, from closer by. */
    private const val SMALL = 0.03f

    /** How sure it is that each point of [photo] belongs to what is at [x] and [y], as a picture that is white there. */
    fun pick(photo: Bitmap, x: Float, y: Float, mind: Mind): Bitmap {
        val whole = look(photo, x, y, mind)
        val found = around(whole, x, y)
        if (found == null || found.second >= SMALL) return painted(whole, photo)
        val box = found.first
        val (wide, high) = photo.width to photo.height
        val side = maxOf(box.width * wide, box.height * high).let { if (it > 0) it * 1.7f else maxOf(wide, high) * 0.45f }.coerceIn(0.22f * maxOf(wide, high), maxOf(wide, high).toFloat())
        val left = ((box.left + box.right) / 2 * wide - side / 2).roundToInt().coerceAtLeast(0)
        val top = ((box.top + box.bottom) / 2 * high - side / 2).roundToInt().coerceAtLeast(0)
        val (across, down) = minOf(side.roundToInt(), wide - left).coerceAtLeast(1) to minOf(side.roundToInt(), high - top).coerceAtLeast(1)
        val part = Bitmap.createBitmap(photo, left, top, across, down)
        val closer = look(part, (x * wide - left) / across, (y * high - top) / down, mind)
        val result = createBitmap(wide, high)
        Canvas(result).drawBitmap(painted(closer, part), left.toFloat(), top.toFloat(), null)
        return result
    }

    private fun look(photo: Bitmap, x: Float, y: Float, mind: Mind): Plane {
        val small = photo.scale(SIDE, SIDE)
        val points = IntArray(SIDE * SIDE).also { small.getPixels(it, 0, SIDE, 0, 0, SIDE, SIDE) }
        val (px, py) = (x * SIDE).toInt() to (y * SIDE).toInt()
        val input = FloatArray(SIDE * SIDE * 4)
        for (i in points.indices) {
            input[i * 4] = ((points[i] shr 16) and 0xFF) / 255f
            input[i * 4 + 1] = ((points[i] shr 8) and 0xFF) / 255f
            input[i * 4 + 2] = (points[i] and 0xFF) / 255f
            val (dx, dy) = i % SIDE - px to i / SIDE - py
            if (dx * dx + dy * dy <= POINT * POINT) input[i * 4 + 3] = 1f
        }
        return Plane(SIDE, SIDE, mind(input)[0])
    }

    /** The box around what was found at this place, and how much of the picture it covers. Null when it is nearly everything. */
    private fun around(found: Plane, x: Float, y: Float): Pair<Box, Float>? {
        val (px, py) = (x * SIDE).toInt().coerceIn(0, SIDE - 1) to (y * SIDE).toInt().coerceIn(0, SIDE - 1)
        if (found.values[py * SIDE + px] <= 0.5f) return Box(x, y, x, y) to 0f
        val seen = BooleanArray(SIDE * SIDE)
        val queue = IntArray(SIDE * SIDE)
        var (head, tail) = 0 to 1
        queue[0] = py * SIDE + px
        seen[queue[0]] = true
        var (left, top, right, bottom) = listOf(px, py, px, py)
        while (head < tail) {
            val at = queue[head++]
            val (cx, cy) = at % SIDE to at / SIDE
            left = minOf(left, cx); right = maxOf(right, cx); top = minOf(top, cy); bottom = maxOf(bottom, cy)
            if (cx > 0) (at - 1).let { if (!seen[it] && found.values[it] > 0.5f) { seen[it] = true; queue[tail++] = it } }
            if (cx < SIDE - 1) (at + 1).let { if (!seen[it] && found.values[it] > 0.5f) { seen[it] = true; queue[tail++] = it } }
            if (cy > 0) (at - SIDE).let { if (!seen[it] && found.values[it] > 0.5f) { seen[it] = true; queue[tail++] = it } }
            if (cy < SIDE - 1) (at + SIDE).let { if (!seen[it] && found.values[it] > 0.5f) { seen[it] = true; queue[tail++] = it } }
        }
        val part = tail.toFloat() / (SIDE * SIDE)
        return if (part > 0.9f) null else Box(left.toFloat() / SIDE, top.toFloat() / SIDE, (right + 1f) / SIDE, (bottom + 1f) / SIDE) to part
    }

    /** [found] as a white picture of the shape of [photo], whose edges follow those in the photo. */
    fun painted(found: Plane, photo: Bitmap): Bitmap {
        val by = minOf(1f, 1_024f / maxOf(photo.width, photo.height))
        val (wide, high) = (photo.width * by).roundToInt().coerceAtLeast(1) to (photo.height * by).roundToInt().coerceAtLeast(1)
        val small = photo.scale(wide, high)
        val points = IntArray(wide * high).also { small.getPixels(it, 0, wide, 0, 0, wide, high) }
        val guide = Plane(wide, high, FloatArray(points.size) { val c = points[it]; (0.3f * ((c shr 16) and 0xFF) + 0.59f * ((c shr 8) and 0xFF) + 0.11f * (c and 0xFF)) / 255 })
        val large = Plane(wide, high)
        val row = FloatArray(wide)
        for (y in 0 until high) {
            found.row((y + 0.5f) / high, wide, row)
            row.copyInto(large.values, y * wide)
        }
        val radius = (maxOf(wide, high) / 170).coerceAtLeast(2)
        val fine = Guided(guide, large, radius, 0.0008f).on(guide)
        for (i in points.indices) {
            // Far inside and far outside nobody has to look for edges.
            val sure = large.values[i]
            val part = if (sure > 0.97f) 1f else if (sure < 0.03f) 0f else ((fine.values[i] - 0.3f) / 0.4f).coerceIn(0f, 1f)
            points[i] = Color.argb((part * part * (3 - 2 * part) * 255).roundToInt(), 255, 255, 255)
        }
        val mask = Bitmap.createBitmap(points, wide, high, Bitmap.Config.ARGB_8888)
        return if (by == 1f) mask else mask.scale(photo.width, photo.height)
    }
}

/** Finds the people in a photo. */
internal object PeopleFinder {
    const val SIDE = 256

    /** Everyone in [photo], as a picture that is white there. Null when there is nobody. */
    fun find(photo: Bitmap, mind: Mind): Bitmap? {
        val whole = look(photo, mind)
        val box = whole.box() ?: return null
        val (wide, high) = photo.width to photo.height
        // Seen from closer by, there is more of the edges.
        val edge = 0.12f * maxOf(box.width * wide, box.height * high)
        val (left, top) = (box.left * wide - edge).toInt().coerceAtLeast(0) to (box.top * high - edge).toInt().coerceAtLeast(0)
        val (right, bottom) = (box.right * wide + edge).toInt().coerceAtMost(wide) to (box.bottom * high + edge).toInt().coerceAtMost(high)
        if ((right - left).toFloat() * (bottom - top) > 0.75f * wide * high) return Picker.painted(whole, photo)
        val part = Bitmap.createBitmap(photo, left, top, right - left, bottom - top)
        val closer = look(part, mind).takeIf { it.box() != null } ?: return Picker.painted(whole, photo)
        val result = createBitmap(wide, high)
        Canvas(result).drawBitmap(Picker.painted(closer, part), left.toFloat(), top.toFloat(), null)
        return result
    }

    private fun look(photo: Bitmap, mind: Mind): Plane {
        val small = photo.scale(SIDE, SIDE)
        val points = IntArray(SIDE * SIDE).also { small.getPixels(it, 0, SIDE, 0, 0, SIDE, SIDE) }
        return Plane(SIDE, SIDE, mind(FloatArray(SIDE * SIDE * 3) { ((points[it / 3] shr (16 - 8 * (it % 3))) and 0xFF) / 255f })[0])
    }

    private fun Plane.box(): Box? {
        var (left, top, right, bottom) = listOf(SIDE, SIDE, -1, -1)
        var count = 0
        for (y in 0 until SIDE) for (x in 0 until SIDE) if (values[y * SIDE + x] > 0.6f) {
            count++
            left = minOf(left, x); right = maxOf(right, x); top = minOf(top, y); bottom = maxOf(bottom, y)
        }
        // A few points are no person.
        return if (count < SIDE * SIDE / 150) null else Box(left.toFloat() / SIDE, top.toFloat() / SIDE, (right + 1f) / SIDE, (bottom + 1f) / SIDE)
    }
}

/** Something written in a photo, as the four corners around it: across and down, as parts of the photo. */
data class Letters(val corners: List<Float>) {
    /** Whether a finger at [x] and [y] means it. */
    fun has(x: Float, y: Float): Boolean {
        var inside = false
        var last = 3
        for (i in 0..3) {
            val (ax, ay) = corners[i * 2] to corners[i * 2 + 1]
            val (bx, by) = corners[last * 2] to corners[last * 2 + 1]
            if ((ay > y) != (by > y) && x < (bx - ax) * (y - ay) / (by - ay) + ax) inside = !inside
            last = i
        }
        return inside
    }
}

/** Finds everything that is written in a photo, whatever it says. */
internal object LetterFinder {
    const val SIDE = 640
    private val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val SPREAD = floatArrayOf(0.229f, 0.224f, 0.225f)

    /** Looks at all of it first, and then at each quarter, where small letters are large enough to be read. */
    fun find(photo: Bitmap, mind: Mind): List<Letters> {
        val all = look(photo, 0f, 0f, 1f, 1f, mind)
        if (maxOf(photo.width, photo.height) <= SIDE * 1.3f) return all
        val closer = listOf(0f to 0f, 0.45f to 0f, 0f to 0.45f, 0.45f to 0.45f).flatMap { (x, y) -> look(photo, x, y, 0.55f, 0.55f, mind) }
        return all + closer.filter { new -> all.none { it.touches(new) } }.let { found -> found.filterIndexed { at, new -> found.take(at).none { it.touches(new) } } }
    }

    private fun Letters.touches(other: Letters): Boolean {
        fun Letters.box() = listOf(corners.filterIndexed { i, _ -> i % 2 == 0 }, corners.filterIndexed { i, _ -> i % 2 == 1 }).let { (x, y) -> Box(x.min(), y.min(), x.max(), y.max()) }
        val (a, b) = box() to other.box()
        return minOf(a.right, b.right) > maxOf(a.left, b.left) && minOf(a.bottom, b.bottom) > maxOf(a.top, b.top)
    }

    private fun look(photo: Bitmap, left: Float, top: Float, width: Float, height: Float, mind: Mind): List<Letters> {
        val (fromX, fromY) = (left * photo.width).toInt() to (top * photo.height).toInt()
        val (wide, high) = minOf((width * photo.width).toInt(), photo.width - fromX) to minOf((height * photo.height).toInt(), photo.height - fromY)
        val by = SIDE.toFloat() / maxOf(wide, high)
        val (across, down) = (wide * by).roundToInt().coerceIn(1, SIDE) to (high * by).roundToInt().coerceIn(1, SIDE)
        val part = Bitmap.createBitmap(photo, fromX, fromY, wide, high).scale(across, down)
        val points = IntArray(across * down).also { part.getPixels(it, 0, across, 0, 0, across, down) }
        val input = FloatArray(3 * SIDE * SIDE)
        for (y in 0 until down) for (x in 0 until across) for (color in 0..2) {
            input[(color * SIDE + y) * SIDE + x] = (((points[y * across + x] shr (16 - 8 * color)) and 0xFF) / 255f - MEAN[color]) / SPREAD[color]
        }
        val sure = mind(input)[0]
        return outlines(sure, across, down).map { corners -> Letters(corners.mapIndexed { i, at -> if (i % 2 == 0) (fromX + at / by) / photo.width else (fromY + at / by) / photo.height }) }
    }

    /** The boxes around everything that is likely to be written, in the order of the corners. */
    internal fun outlines(sure: FloatArray, across: Int, down: Int): List<List<Float>> {
        val seen = BooleanArray(SIDE * SIDE)
        val queue = IntArray(SIDE * SIDE)
        val found = ArrayList<List<Float>>()
        for (y in 0 until down) for (x in 0 until across) {
            val start = y * SIDE + x
            if (seen[start] || sure[start] < 0.3f) continue
            var (head, tail) = 0 to 1
            queue[0] = start
            seen[start] = true
            var sum = 0f
            while (head < tail) {
                val at = queue[head++]
                sum += sure[at]
                val (cx, cy) = at % SIDE to at / SIDE
                for (dy in -1..1) for (dx in -1..1) {
                    val (nx, ny) = cx + dx to cy + dy
                    if (nx !in 0 until across || ny !in 0 until down) continue
                    val next = ny * SIDE + nx
                    if (!seen[next] && sure[next] >= 0.3f) {
                        seen[next] = true
                        queue[tail++] = next
                    }
                }
            }
            if (tail < 12 || sum / tail < 0.5f) continue
            found += box(queue, tail)
        }
        return found
    }

    /** The smallest box around these points, turned any way it needs to be. It is a little larger, since the model only marks the middle of the letters. */
    private fun box(points: IntArray, count: Int): List<Float> {
        var best = Float.MAX_VALUE
        var result = emptyList<Float>()
        // Only the ends of each row can touch a box.
        val ends = HashMap<Int, IntArray>()
        for (i in 0 until count) {
            val (x, y) = points[i] % SIDE to points[i] / SIDE
            ends.getOrPut(y) { intArrayOf(x, x) }.let { it[0] = minOf(it[0], x); it[1] = maxOf(it[1], x) }
        }
        val corners = ends.flatMap { (y, x) -> listOf(x[0].toFloat() to y.toFloat(), x[1] + 1f to y.toFloat(), x[0].toFloat() to y + 1f, x[1] + 1f to y + 1f) }
        for (degrees in -45 until 45 step 3) {
            val turn = degrees * PI.toFloat() / 180
            val (c, s) = cos(turn) to sin(turn)
            var (left, top) = Float.MAX_VALUE to Float.MAX_VALUE
            var (right, bottom) = -Float.MAX_VALUE to -Float.MAX_VALUE
            for ((x, y) in corners) {
                val (u, v) = x * c + y * s to y * c - x * s
                left = minOf(left, u); right = maxOf(right, u); top = minOf(top, v); bottom = maxOf(bottom, v)
            }
            // Straight is more likely than a little turned.
            val area = (right - left) * (bottom - top) * if (degrees == 0) 0.93f else 1f
            if (area >= best) continue
            best = area
            val more = (0.45f * minOf(right - left, bottom - top)).coerceIn(2f, 30f)
            left -= more; right += more; top -= more; bottom += more
            result = listOf(left to top, right to top, right to bottom, left to bottom).flatMap { (u, v) -> listOf(u * c - v * s, u * s + v * c) }
        }
        return result
    }
}

/** A face, as 478 points: across and down, as parts of the photo. */
internal class Features(val points: FloatArray) {
    operator fun get(at: Int) = points[at * 2] to points[at * 2 + 1]
}

/** Finds faces and where everything in them is. */
internal object FaceFinder {
    private const val SMALL = 128
    private const val LARGE = 256
    private const val MOST = 12

    /** Where the first model may find faces: the middles of [SMALL] / 8 squares twice, and of [SMALL] / 16 squares six times. */
    private val PLACES = listOf(16 to 2, 8 to 6).flatMap { (side, times) -> List(side * side * times) { ((it / times) % side + 0.5f) / side to ((it / times) / side + 0.5f) / side } }

    /** [x] and [y] are the middle, and [turn] is by how much the head leans, all in points of the photo. */
    private class Spot(val x: Float, val y: Float, val size: Float, val turn: Float, val sure: Float)

    fun find(photo: Bitmap, detector: Mind, landmarks: Mind): List<Features> {
        val (wide, high) = photo.width.toFloat() to photo.height.toFloat()
        // The first model only sees faces that aren't small, so parts of the photo are looked at too.
        val parts = listOf(floatArrayOf(0f, 0f, 1f)) + if (maxOf(wide, high) > 500) listOf(0f to 0f, 0.5f to 0f, 0f to 0.5f, 0.5f to 0.5f, 0.25f to 0.25f).map { (x, y) -> floatArrayOf(x, y, 0.5f) } else emptyList()
        val spots = parts.flatMap { (x, y, size) -> spots(photo, x * wide, y * high, size * wide, size * high, detector) }.sortedByDescending { it.sure }
        val chosen = ArrayList<Spot>()
        for (spot in spots) if (chosen.size < MOST && chosen.none { hypot(it.x - spot.x, it.y - spot.y) < maxOf(it.size, spot.size) * 0.5f }) chosen += spot
        return chosen.mapNotNull { features(photo, it, landmarks) }
    }

    private fun picture(photo: Bitmap, side: Int, place: Matrix): IntArray {
        val part = createBitmap(side, side)
        Canvas(part).run {
            drawColor(Color.BLACK)
            drawBitmap(photo, place, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return IntArray(side * side).also { part.getPixels(it, 0, side, 0, 0, side, side) }
    }

    private fun spots(photo: Bitmap, left: Float, top: Float, wide: Float, high: Float, detector: Mind): List<Spot> {
        val longer = maxOf(wide, high)
        // With bars at the sides, so that nobody looks thinner than they are.
        val (fromX, fromY) = left - (longer - wide) / 2 to top - (longer - high) / 2
        val points = picture(photo, SMALL, Matrix().apply { setTranslate(-fromX, -fromY); postScale(SMALL / longer, SMALL / longer) })
        val input = FloatArray(SMALL * SMALL * 3) { ((points[it / 3] shr (16 - 8 * (it % 3))) and 0xFF) / 127.5f - 1 }
        val output = detector(input)
        val boxes = output.first { it.size == PLACES.size * 16 }
        val scores = output.first { it.size == PLACES.size }
        return PLACES.indices.mapNotNull { i ->
            val sure = 1 / (1 + exp(-scores[i].coerceIn(-80f, 80f)))
            if (sure < 0.55f) return@mapNotNull null
            fun x(at: Int) = (boxes[i * 16 + at] / SMALL + PLACES[i].first) * longer + fromX
            fun y(at: Int) = (boxes[i * 16 + at] / SMALL + PLACES[i].second) * longer + fromY
            Spot(x(0), y(1), maxOf(boxes[i * 16 + 2], boxes[i * 16 + 3]) / SMALL * longer, atan2(y(7) - y(5), x(6) - x(4)), sure)
        }
    }

    private fun features(photo: Bitmap, spot: Spot, landmarks: Mind): Features? {
        val side = spot.size * 1.5f
        if (side < 24) return null
        val place = Matrix().apply {
            setTranslate(-spot.x, -spot.y)
            postRotate(-spot.turn * 180 / PI.toFloat())
            postScale(LARGE / side, LARGE / side)
            postTranslate(LARGE / 2f, LARGE / 2f)
        }
        val points = picture(photo, LARGE, place)
        val output = landmarks(FloatArray(LARGE * LARGE * 3) { ((points[it / 3] shr (16 - 8 * (it % 3))) and 0xFF) / 255f })
        val found = output.first { it.size == 478 * 3 }
        // The larger of the two others says how sure it is, and isn't made to be a part of one.
        if (output.filter { it.size == 1 }.maxOf { it[0] } < 1f) return null
        val back = Matrix().also { place.invert(it) }
        val flat = FloatArray(478 * 2) { found[it / 2 * 3 + it % 2] }.also(back::mapPoints)
        return Features(FloatArray(flat.size) { flat[it] / if (it % 2 == 0) photo.width else photo.height })
    }
}

/** Makes photos four times as wide and as high, with edges that stay sharp. */
internal object Enlarger {
    const val SIDE = 128
    const val TIMES = 4
    private const val EDGE = 8

    /** [onProgress] is told how much is done, from 0 to 1. */
    suspend fun enlarge(photo: Bitmap, mind: Mind, onProgress: suspend (Float) -> Unit = {}): Bitmap {
        val (wide, high) = photo.width to photo.height
        val result = createBitmap(wide * TIMES, high * TIMES)
        val step = SIDE - 2 * EDGE
        val places = (0 until high step step).flatMap { y -> (0 until wide step step).map { x -> x to y } }
        val part = createBitmap(SIDE, SIDE)
        val points = IntArray(SIDE * SIDE)
        val out = IntArray(step * TIMES * step * TIMES)
        places.forEachIndexed { at, (x, y) ->
            onProgress(at.toFloat() / places.size)
            // Outside of the photo it goes on with the same colors.
            Canvas(part).drawBitmap(photo, EDGE - x.toFloat(), EDGE - y.toFloat(), null)
            part.getPixels(points, 0, SIDE, 0, 0, SIDE, SIDE)
            for (py in 0 until SIDE) for (px in 0 until SIDE) {
                val (cx, cy) = px.coerceIn(EDGE - x, EDGE - x + wide - 1) to py.coerceIn(EDGE - y, EDGE - y + high - 1)
                if (cx != px || cy != py) points[py * SIDE + px] = points[cy.coerceIn(0, SIDE - 1) * SIDE + cx.coerceIn(0, SIDE - 1)]
            }
            val output = mind(FloatArray(SIDE * SIDE * 3) { ((points[it / 3] shr (16 - 8 * (it % 3))) and 0xFF) / 255f })[0]
            val large = SIDE * TIMES
            val (across, down) = minOf(step, wide - x) * TIMES to minOf(step, high - y) * TIMES
            fun color(plane: Int, row: Int, column: Int) = (output[(plane * large + row) * large + column] * 255).roundToInt().coerceIn(0, 255)
            for (py in 0 until down) for (px in 0 until across) {
                val (row, column) = py + EDGE * TIMES to px + EDGE * TIMES
                out[py * across + px] = Color.rgb(color(0, row, column), color(1, row, column), color(2, row, column))
            }
            result.setPixels(out, 0, across, x * TIMES, y * TIMES, across, down)
        }
        return result
    }
}

