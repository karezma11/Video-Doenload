package app.videohook.photo

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import java.util.concurrent.CancellationException
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** A part of the photo that is developed in its own way. [mask] is as wide and as high as the photo, or smaller. */
internal class Local(val mask: Bitmap, val adjust: Adjust)

/** What is done to a photo, one after the other: [adjust] to all of it, [locals] to parts of it, and [look] of which [strength] can be seen. */
internal class Bath(val adjust: Adjust = Adjust.PLAIN, val locals: List<Local> = emptyList(), val look: Adjust = Adjust.PLAIN, val table: Cube? = null, val strength: Float = 1f, val steps: Int = Cube.STEPS) {
    val isPlain get() = adjust.isPlain && locals.all { it.adjust.isPlain } && (look.isPlain && table == null || strength <= 0)

    /** How much of an effect there is over the whole photo. */
    operator fun get(dial: Dial) = (adjust[dial] + look[dial] * strength).coerceIn(dial.range)
}

/**
 * Develops photos. All sizes in here are parts of the photo's own size, so a small picture on the screen looks the same as the large
 * one that is saved. Large photos are worked on in rows, since phones have no room for all of their points as numbers at once.
 */
internal object Darkroom {
    /** The shorter pictures in which everything is found that is wider than a few points. */
    private const val SMALL = 384
    private const val FINER = 1_200
    private const val ROWS = 24

    /** [cancelled] is asked now and then, and ends it with a [CancellationException]. */
    fun develop(photo: Bitmap, bath: Bath, cancelled: () -> Boolean = { false }): Bitmap {
        if (bath.isPlain) return photo
        val job = Job(photo, bath)
        val result = createBitmap(photo.width, photo.height)
        parallel((photo.height + ROWS - 1) / ROWS) { part ->
            if (cancelled()) throw CancellationException()
            val from = part * ROWS
            job.develop(from, minOf(from + ROWS, photo.height), result)
        }
        result.setHasAlpha(photo.hasAlpha())
        return result
    }

    /** The three colors of a small copy. */
    private class Colors(val red: Plane, val green: Plane, val blue: Plane) {
        fun all(change: (Plane) -> Plane) = Colors(change(red), change(green), change(blue))

        fun luma() = Plane(red.width, red.height, FloatArray(red.values.size) { 0.2126f * red.values[it] + 0.7152f * green.values[it] + 0.0722f * blue.values[it] })

        companion object {
            fun of(photo: Bitmap, longer: Int): Colors {
                val by = longer.toFloat() / maxOf(photo.width, photo.height)
                val small = if (by >= 1) photo else halved(photo, longer).run { scale((photo.width * by).roundToInt().coerceAtLeast(1), (photo.height * by).roundToInt().coerceAtLeast(1)) }
                val points = IntArray(small.width * small.height).also { small.getPixels(it, 0, small.width, 0, 0, small.width, small.height) }
                fun plane(shift: Int) = Plane(small.width, small.height, FloatArray(points.size) { ((points[it] shr shift) and 0xFF) / 255f })
                return Colors(plane(16), plane(8), plane(0))
            }

            /** Half as large, again and again, until it is not much larger than [longer]. Without this many points would just be left out. */
            private fun halved(photo: Bitmap, longer: Int): Bitmap {
                var small = photo
                while (maxOf(small.width, small.height) > longer * 2) small = small.scale((small.width / 2).coerceAtLeast(1), (small.height / 2).coerceAtLeast(1))
                return small
            }
        }
    }

    private class Part(val mask: Plane, val adjust: Adjust) {
        val cube = if (adjust.dials.keys.any { it in Dial.COLORS } || adjust.bands.isNotEmpty() || adjust.curves.isNotEmpty()) Cube.of(adjust) else null
    }

    /** Everything that has to be known about the photo as a whole. */
    private class Job(private val photo: Bitmap, private val bath: Bath) {
        private val width = photo.width
        private val height = photo.height
        private val side = minOf(width, height)
        private val parts = bath.locals.filter { !it.adjust.isPlain }.map { Part(alpha(it.mask), it.adjust) }
        private val small by lazy { Colors.of(photo, SMALL) }
        private val finer by lazy { Colors.of(photo, FINER) }
        private val smallSide by lazy { minOf(small.red.width, small.red.height) }

        /** Without anything in between, both become one. */
        private val first: Cube?
        private val last: Cube?

        init {
            val look = bath.table ?: bath.look.takeIf { !it.isPlain }?.let { Cube.of(it, bath.steps) }
            val colors = bath.adjust.run { bands.isNotEmpty() || curves.isNotEmpty() || dials.keys.any { it in Dial.COLORS } }
            if (parts.any { it.cube != null }) {
                first = if (colors) Cube.of(bath.adjust, bath.steps) else null
                last = look?.let { if (bath.strength >= 1) it else Cube.plain(bath.steps).then(it, bath.strength) }
            } else {
                val plain = if (colors) Cube.of(bath.adjust, bath.steps) else Cube.plain(bath.steps)
                first = look?.let { plain.then(it, bath.strength) } ?: plain.takeIf { colors }
                last = null
            }
        }

        private fun uses(dial: Dial) = bath[dial] != 0f || parts.any { it.adjust[dial] != 0f }

        /** How much of [dial] each point gets. */
        private inner class Amount(private val dial: Dial) {
            private val all = bath[dial]
            private val some = parts.filter { it.adjust[dial] != 0f }

            fun row(masks: Map<Part, FloatArray>, count: Int, into: FloatArray) {
                into.fill(all, 0, count)
                some.forEach { part ->
                    val mask = masks.getValue(part)
                    val more = part.adjust[dial]
                    for (i in 0 until count) into[i] += mask[i] * more
                }
            }
        }

        private fun amount(dial: Dial) = if (uses(dial)) Amount(dial) else null

        private val haze = amount(Dial.DEHAZE)?.let { it to Haze() }
        private val smooth = amount(Dial.SMOOTH)?.let { it to finer.luma().let { luma -> Guided(luma, luma, radius(finer, 0.006f), 0.0022f) } }
        private val softColors = smooth?.let { finer.all { plane -> plane.mean(radius(finer, 0.006f)) } }
        private val clarity = amount(Dial.CLARITY)?.let { amount -> small.luma().let { amount to Guided(it, it, radius(small, 0.035f), 0.012f) } }
        private val sharpness = amount(Dial.SHARPNESS)
        private val sharpRadius = (side / 1_400f).roundToInt().coerceIn(1, 4)
        private val blurs = parts.filter { it.adjust[Dial.BLUR] > 0 }.associateWith { blurred(it.adjust[Dial.BLUR]) }
        private val blur = bath[Dial.BLUR].takeIf { it > 0 }?.let(::blurred)
        private val bloom = bath[Dial.BLOOM].takeIf { it > 0 }?.let { shine(0.5f, 0.045f) }
        private val halation = bath[Dial.HALATION].takeIf { it > 0 }?.let { shine(0.7f, 0.022f) }
        private val grain = bath[Dial.GRAIN]

        /** In very small pictures the grains are too small to be seen as they are. */
        private val dusty = 0.13f * (side / 640f).coerceIn(0.3f, 1f)
        private val vignette = bath[Dial.VIGNETTE]
        private val leak = bath[Dial.LEAK].takeIf { it > 0 }?.let { leaked(if (bath.look[Dial.LEAK] > 0) bath.look.leak else bath.adjust.leak) }

        private fun radius(colors: Colors, part: Float) = (minOf(colors.red.width, colors.red.height) * part).roundToInt().coerceAtLeast(1)

        private fun blurred(much: Float): Colors = (0.004f + 0.05f * much * much).let { part ->
            val from = if (part < 0.012f) finer else small
            from.all { it.blurred(minOf(from.red.width, from.red.height) * part * 1.8f) }
        }

        /** What shines in the finished photo, spread around itself. */
        private fun shine(from: Float, wide: Float): Colors {
            val bright = small.all { Plane(it.width, it.height, it.values.copyOf()) }
            val (red, green, blue) = Triple(bright.red.values, bright.green.values, bright.blue.values)
            listOfNotNull(first, last).forEach { it.on(red, green, blue, red.size) }
            for (i in red.indices) {
                val light = 0.2126f * red[i] + 0.7152f * green[i] + 0.0722f * blue[i]
                val much = smoothly((maxOf(light, maxOf(red[i], green[i], blue[i]) * 0.85f) - from) / (1 - from))
                red[i] *= much
                green[i] *= much
                blue[i] *= much
            }
            val near = bright.all { it.blurred(smallSide * wide) }
            val far = bright.all { it.blurred(smallSide * wide * 2.8f) }
            fun both(a: Plane, b: Plane) = a.with(b) { x, y -> x * 0.6f + y * 0.4f }
            return Colors(both(near.red, far.red), both(near.green, far.green), both(near.blue, far.blue))
        }

        /** Haze lies over everything that is far away. Without it every place has something dark in at least one color. */
        private inner class Haze {
            val color: FloatArray
            val clear: Guided

            init {
                val reach = maxOf(2, (smallSide * 0.02f).roundToInt())
                val dark = small.red.with(small.green) { a, b -> minOf(a, b) }.with(small.blue) { a, b -> minOf(a, b) }.least(reach)
                val hazy = dark.values.indices.sortedByDescending { dark.values[it] }.take(maxOf(1, dark.values.size / 500))
                color = floatArrayOf(hazy.map { small.red.values[it] }.average().toFloat(), hazy.map { small.green.values[it] }.average().toFloat(), hazy.map { small.blue.values[it] }.average().toFloat())
                    .also { for (i in it.indices) it[i] = it[i].coerceIn(0.35f, 1f) }
                val part = Plane(dark.width, dark.height, FloatArray(dark.values.size) { minOf(small.red.values[it] / color[0], small.green.values[it] / color[1], small.blue.values[it] / color[2]) }).least(reach)
                clear = Guided(small.luma(), part.map { 1 - 0.95f * it.coerceIn(0f, 1f) }, reach * 4, 0.001f)
            }
        }

        fun develop(from: Int, to: Int, result: Bitmap) {
            val rows = to - from
            val edge = if (sharpness != null) sharpRadius * 2 else 0
            val top = maxOf(0, from - edge)
            val bottom = minOf(height, to + edge)
            val points = IntArray(width * (bottom - top))
            photo.getPixels(points, 0, width, 0, top, width, bottom - top)
            val detail = if (sharpness != null) details(points, bottom - top) else null
            val out = IntArray(width * rows)
            val (red, green, blue) = List(3) { FloatArray(width) }
            val luma = FloatArray(width)
            val much = FloatArray(width)
            val (one, two, three) = List(3) { FloatArray(width) }
            val masks = parts.associateWith { FloatArray(width) }
            for (y in from until to) {
                val start = (y - top) * width
                val down = (y + 0.5f) / height
                for (x in 0 until width) {
                    val color = points[start + x]
                    red[x] = ((color shr 16) and 0xFF) / 255f
                    green[x] = ((color shr 8) and 0xFF) / 255f
                    blue[x] = (color and 0xFF) / 255f
                }
                masks.forEach { (part, row) -> part.mask.row(down, width, row) }

                fun weigh() {
                    for (x in 0 until width) luma[x] = 0.2126f * red[x] + 0.7152f * green[x] + 0.0722f * blue[x]
                }

                fun toward(colors: Colors, part: (Int) -> Float) {
                    colors.red.row(down, width, one)
                    colors.green.row(down, width, two)
                    colors.blue.row(down, width, three)
                    for (x in 0 until width) {
                        val share = part(x)
                        red[x] += (one[x] - red[x]) * share
                        green[x] += (two[x] - green[x]) * share
                        blue[x] += (three[x] - blue[x]) * share
                    }
                }
                blurs.forEach { (part, colors) -> masks.getValue(part).let { mask -> toward(colors) { smoothly(mask[it]) } } }
                blur?.let { toward(it) { 1f } }
                haze?.let { (amount, haze) ->
                    amount.row(masks, width, much)
                    weigh()
                    haze.clear.slope.row(down, width, one)
                    haze.clear.base.row(down, width, two)
                    for (x in 0 until width) {
                        val wanted = much[x]
                        if (wanted == 0f) continue
                        if (wanted < 0) {
                            // Someone wants more of it.
                            val fog = -wanted * 0.6f * (1.15f - (one[x] * luma[x] + two[x]).coerceIn(0.15f, 1f))
                            red[x] += (haze.color[0] - red[x]) * fog
                            green[x] += (haze.color[1] - green[x]) * fog
                            blue[x] += (haze.color[2] - blue[x]) * fog
                        } else {
                            val clear = (one[x] * luma[x] + two[x]).coerceIn(0.2f, 1f)
                            val times = 1 / (1 + (clear - 1) * minOf(1f, wanted) * 0.85f)
                            red[x] = haze.color[0] + (red[x] - haze.color[0]) * times
                            green[x] = haze.color[1] + (green[x] - haze.color[1]) * times
                            blue[x] = haze.color[2] + (blue[x] - haze.color[2]) * times
                        }
                    }
                }
                smooth?.let { (amount, guided) ->
                    amount.row(masks, width, much)
                    weigh()
                    softColors!!.red.row(down, width, one)
                    softColors.green.row(down, width, two)
                    softColors.blue.row(down, width, three)
                    val slope = FloatArray(width).also { guided.slope.row(down, width, it) }
                    val base = FloatArray(width).also { guided.base.row(down, width, it) }
                    for (x in 0 until width) {
                        val wanted = much[x].coerceIn(0f, 1f)
                        if (wanted == 0f) continue
                        val calm = slope[x] * luma[x] + base[x]
                        val change = (calm - luma[x]) * wanted
                        // The color of places without edges is calmed as well.
                        val flat = (1 - slope[x]).coerceIn(0f, 1f) * wanted * 0.8f
                        val soft = 0.2126f * one[x] + 0.7152f * two[x] + 0.0722f * three[x]
                        red[x] += change + (one[x] - soft - red[x] + luma[x]) * flat
                        green[x] += change + (two[x] - soft - green[x] + luma[x]) * flat
                        blue[x] += change + (three[x] - soft - blue[x] + luma[x]) * flat
                    }
                }
                clarity?.let { (amount, guided) ->
                    amount.row(masks, width, much)
                    weigh()
                    guided.slope.row(down, width, one)
                    guided.base.row(down, width, two)
                    for (x in 0 until width) {
                        if (much[x] == 0f) continue
                        val around = one[x] * luma[x] + two[x]
                        val middle = 1 - abs(luma[x] - 0.5f).let { it * it } * 2.4f
                        val change = (luma[x] - around) * much[x].coerceIn(-1f, 1.5f) * (if (much[x] > 0) 1.5f else 0.75f) * middle
                        red[x] += change
                        green[x] += change
                        blue[x] += change
                    }
                }
                if (detail != null) {
                    sharpness!!.row(masks, width, much)
                    for (x in 0 until width) {
                        val edgy = detail[start + x]
                        // Small differences are more likely noise than anything that was there.
                        val change = edgy * much[x].coerceIn(0f, 1.5f) * 2.2f * (abs(edgy) / (abs(edgy) + 0.012f))
                        red[x] += change
                        green[x] += change
                        blue[x] += change
                    }
                }
                first?.on(red, green, blue, width)
                masks.forEach { (part, mask) -> part.cube?.on(red, green, blue, width, mask) }
                last?.on(red, green, blue, width)
                halation?.let { colors ->
                    val strength = bath[Dial.HALATION]
                    colors.red.row(down, width, one)
                    for (x in 0 until width) {
                        val glow = one[x] * strength
                        red[x] = over(red[x], glow * 0.95f)
                        green[x] = over(green[x], glow * 0.3f)
                        blue[x] = over(blue[x], glow * 0.1f)
                    }
                }
                bloom?.let { colors ->
                    val strength = bath[Dial.BLOOM] * 0.85f
                    colors.red.row(down, width, one)
                    colors.green.row(down, width, two)
                    colors.blue.row(down, width, three)
                    for (x in 0 until width) {
                        red[x] = over(red[x], one[x] * strength)
                        green[x] = over(green[x], two[x] * strength)
                        blue[x] = over(blue[x], three[x] * strength)
                    }
                }
                leak?.let { colors ->
                    val strength = bath[Dial.LEAK]
                    colors.red.row(down, width, one)
                    colors.green.row(down, width, two)
                    colors.blue.row(down, width, three)
                    for (x in 0 until width) {
                        red[x] = over(red[x], one[x] * strength)
                        green[x] = over(green[x], two[x] * strength)
                        blue[x] = over(blue[x], three[x] * strength)
                    }
                }
                if (vignette != 0f) shade(down, red, green, blue)
                if (grain > 0) dust(y, red, green, blue)
                val at = (y - from) * width
                for (x in 0 until width) {
                    out[at + x] = (points[start + x] and ALPHA) or (red[x].byte() shl 16) or (green[x].byte() shl 8) or blue[x].byte()
                }
            }
            result.setPixels(out, 0, width, 0, from, width, rows)
        }

        /** By how much each point is lighter than what is right next to it. */
        private fun details(points: IntArray, rows: Int): FloatArray {
            val light = Plane(width, rows, FloatArray(points.size) { val color = points[it]; (0.2126f * ((color shr 16) and 0xFF) + 0.7152f * ((color shr 8) and 0xFF) + 0.0722f * (color and 0xFF)) / 255f })
            val around = near(light)
            return FloatArray(points.size) { light.values[it] - around[it] }
        }

        /** Like [Plane.mean], but in one go, since other rows are being worked on at the same time. */
        private fun near(light: Plane): FloatArray {
            val radius = sharpRadius
            val (w, h) = light.width to light.height
            val wide = FloatArray(light.values.size)
            val share = 1f / (2 * radius + 1)
            for (y in 0 until h) for (x in 0 until w) {
                var sum = 0f
                for (i in -radius..radius) sum += light.values[y * w + (x + i).coerceIn(0, w - 1)]
                wide[y * w + x] = sum * share
            }
            val result = FloatArray(light.values.size)
            for (y in 0 until h) for (i in -radius..radius) {
                val row = (y + i).coerceIn(0, h - 1) * w
                for (x in 0 until w) result[y * w + x] += wide[row + x] * share
            }
            return result
        }

        private fun shade(down: Float, red: FloatArray, green: FloatArray, blue: FloatArray) {
            val y = (down - 0.5f) * 2
            for (x in 0 until width) {
                val across = ((x + 0.5f) / width - 0.5f) * 2
                val far = smoothly((sqrt(across * across + y * y) - 0.35f) / 1.0f)
                if (vignette > 0) {
                    val left = 1 - 0.8f * vignette * far
                    red[x] *= left
                    green[x] *= left
                    blue[x] *= left
                } else {
                    val more = -vignette * far * 0.75f
                    red[x] += (1 - red[x]) * more
                    green[x] += (1 - green[x]) * more
                    blue[x] += (1 - blue[x]) * more
                }
            }
        }

        /** Grains of film are as large as a part of the photo, however many points it has. */
        private fun dust(y: Int, red: FloatArray, green: FloatArray, blue: FloatArray) {
            val step = minOf(1.6f, 1_250f / side)
            val down = y * step
            val row = down.toInt()
            val low = down - row
            val above = (row and NOISE_MASK) * NOISE_SIDE
            val below = ((row + 1) and NOISE_MASK) * NOISE_SIDE
            for (x in 0 until width) {
                val across = x * step
                val at = across.toInt()
                val part = across - at
                val left = at and NOISE_MASK
                val right = (at + 1) and NOISE_MASK
                val upper = NOISE[above + left].let { it + (NOISE[above + right] - it) * part }
                val lower = NOISE[below + left].let { it + (NOISE[below + right] - it) * part }
                val light = 0.2126f * red[x] + 0.7152f * green[x] + 0.0722f * blue[x]
                // The most of it is seen where it is neither dark nor light.
                val change = (upper + (lower - upper) * low) * grain * dusty * (0.35f + 2.6f * light * (1 - light))
                red[x] += change
                green[x] += change
                blue[x] += change
            }
        }

        /** Light that fell into the camera where it shouldn't have. */
        private fun leaked(kind: Int): Colors {
            val (w, h) = small.red.width to small.red.height
            val colors = Colors(Plane(w, h), Plane(w, h), Plane(w, h))
            val spots = LEAKS[kind.mod(LEAKS.size)]
            for (y in 0 until h) for (x in 0 until w) {
                val (across, down) = (x + 0.5f) / w to (y + 0.5f) / h
                spots.forEach { spot ->
                    val (dx, dy) = across - spot.x to down - spot.y
                    val (s, c) = sin(spot.turn) to cos(spot.turn)
                    val far = hypot((dx * c + dy * s) / spot.wide, (dy * c - dx * s) / spot.high)
                    val light = smoothly(1 - far) * spot.much
                    colors.red.values[y * w + x] += Color.red(spot.color) / 255f * light
                    colors.green.values[y * w + x] += Color.green(spot.color) / 255f * light
                    colors.blue.values[y * w + x] += Color.blue(spot.color) / 255f * light
                }
            }
            return colors.all { plane -> plane.map { it.coerceAtMost(1f) } }
        }
    }

    /** How much of each point can be seen. */
    fun alpha(mask: Bitmap): Plane {
        val points = IntArray(mask.width * mask.height).also { mask.getPixels(it, 0, mask.width, 0, 0, mask.width, mask.height) }
        return Plane(mask.width, mask.height, FloatArray(points.size) { (points[it] ushr 24) / 255f })
    }

    private fun smoothly(part: Float): Float = part.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    /** Light over light. */
    private fun over(color: Float, light: Float) = 1 - (1 - color.coerceIn(0f, 1f)) * (1 - light.coerceIn(0f, 1f))

    private fun Float.byte() = (this * 255 + 0.5f).toInt().coerceIn(0, 255)

    private const val ALPHA = 0xFF000000.toInt()

    private const val NOISE_SIDE = 512
    private const val NOISE_MASK = NOISE_SIDE - 1

    /** Always the same, or a photo would look different each time. */
    private val NOISE: FloatArray by lazy {
        val random = Random(7)
        val raw = FloatArray(NOISE_SIDE * NOISE_SIDE) { sqrt(-2 * ln(1 - random.nextFloat())) * cos(6.2831855f * random.nextFloat()) }
        // Grains touch each other.
        FloatArray(raw.size) { at ->
            val (x, y) = at % NOISE_SIDE to at / NOISE_SIDE
            fun raw(dx: Int, dy: Int) = raw[((y + dy) and NOISE_MASK) * NOISE_SIDE + ((x + dx) and NOISE_MASK)]
            raw(0, 0) * 0.8f + (raw(1, 0) + raw(-1, 0) + raw(0, 1) + raw(0, -1)) * 0.28f
        }
    }

    private class Spot(val x: Float, val y: Float, val wide: Float, val high: Float, val color: Int, val much: Float, val turn: Float = 0f)

    private val LEAKS = listOf(
        listOf(Spot(1.02f, 0.3f, 0.55f, 0.75f, 0xFFFF7A2E.toInt(), 0.9f), Spot(1.05f, 0.45f, 0.3f, 0.5f, 0xFFFFD27A.toInt(), 0.9f)),
        listOf(Spot(0f, 0.75f, 0.6f, 0.6f, 0xFFFF4D3D.toInt(), 0.8f), Spot(-0.05f, 0.85f, 0.35f, 0.4f, 0xFFFFB347.toInt(), 1f)),
        listOf(Spot(0.2f, -0.05f, 0.9f, 0.45f, 0xFFFFC46B.toInt(), 0.8f, 0.2f), Spot(0.1f, -0.05f, 0.4f, 0.3f, 0xFFFFF0C4.toInt(), 0.7f)),
        listOf(Spot(0.95f, 0.95f, 0.8f, 0.5f, 0xFFFF5FA2.toInt(), 0.7f, -0.4f), Spot(1.05f, 0.8f, 0.4f, 0.5f, 0xFFFF9A5A.toInt(), 0.8f)),
        listOf(Spot(0.35f, 0.5f, 0.16f, 1.3f, 0xFFFF8A3D.toInt(), 0.75f, 0.35f), Spot(0.42f, 0.5f, 0.06f, 1.2f, 0xFFFFE2A8.toInt(), 0.6f, 0.35f)),
        listOf(Spot(0f, 0.1f, 0.7f, 0.5f, 0xFF4D8DFF.toInt(), 0.55f, 0.5f), Spot(1f, 0.95f, 0.7f, 0.5f, 0xFFFF6A8E.toInt(), 0.6f, 0.4f)),
    )

    /** How many kinds of light there are for [Dial.LEAK]. */
    val leaks get() = LEAKS.size
}
