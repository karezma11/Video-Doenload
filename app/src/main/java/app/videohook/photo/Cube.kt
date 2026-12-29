package app.videohook.photo

import java.io.IOException
import java.util.Locale

/**
 * What every color becomes. It knows [size] steps of red, green and blue each, and finds what is between them. Looking a color
 * up takes the same time whatever was done to it. [values] has three numbers for each step, and red changes the fastest.
 */
class Cube(val size: Int, val values: FloatArray) {
    init {
        require(size >= 2 && values.size == size * size * size * 3) { "$size steps don't go with ${values.size} numbers" }
    }

    /** Changes the first [count] points of a row. */
    fun on(red: FloatArray, green: FloatArray, blue: FloatArray, count: Int) = on(red, green, blue, count, null)

    /** The same, but only as much as [part] says for each point. */
    internal fun on(red: FloatArray, green: FloatArray, blue: FloatArray, count: Int, part: FloatArray?) {
        val last = size - 1
        val (up, over) = size * 3 to size * size * 3
        for (i in 0 until count) {
            val much = if (part == null) 1f else part[i]
            if (much <= 0f) continue
            val x = red[i].coerceIn(0f, 1f) * last
            val y = green[i].coerceIn(0f, 1f) * last
            val z = blue[i].coerceIn(0f, 1f) * last
            val xi = minOf(x.toInt(), last - 1)
            val yi = minOf(y.toInt(), last - 1)
            val zi = minOf(z.toInt(), last - 1)
            val a = x - xi
            val b = y - yi
            val c = z - zi
            // Four corners around the color are enough. Which ones depends on where it is between all eight.
            val from = zi * over + yi * up + xi * 3
            val to = from + over + up + 3
            val first: Int
            val second: Int
            val most: Float
            val middle: Float
            val least: Float
            if (a >= b) {
                if (b >= c) {
                    first = from + 3; second = first + up; most = a; middle = b; least = c
                } else if (a >= c) {
                    first = from + 3; second = first + over; most = a; middle = c; least = b
                } else {
                    first = from + over; second = first + 3; most = c; middle = a; least = b
                }
            } else if (a >= c) {
                first = from + up; second = first + 3; most = b; middle = a; least = c
            } else if (b >= c) {
                first = from + up; second = first + over; most = b; middle = c; least = a
            } else {
                first = from + over; second = first + up; most = c; middle = b; least = a
            }
            val p0 = 1 - most
            val p1 = most - middle
            val p2 = middle - least
            red[i] += (values[from] * p0 + values[first] * p1 + values[second] * p2 + values[to] * least - red[i]) * much
            green[i] += (values[from + 1] * p0 + values[first + 1] * p1 + values[second + 1] * p2 + values[to + 1] * least - green[i]) * much
            blue[i] += (values[from + 2] * p0 + values[first + 2] * p1 + values[second + 2] * p2 + values[to + 2] * least - blue[i]) * much
        }
    }

    /** This one, and then [next] on what comes out, of which only [strength] can be seen. */
    fun then(next: Cube, strength: Float = 1f): Cube {
        val count = values.size / 3
        val (red, green, blue) = List(3) { color -> FloatArray(count) { values[it * 3 + color] } }
        next.on(red, green, blue, count, FloatArray(count) { strength })
        return Cube(size, FloatArray(values.size) { (if (it % 3 == 0) red else if (it % 3 == 1) green else blue)[it / 3] })
    }

    companion object {
        /** Enough that nobody sees a difference, and few enough to be made while a finger moves. */
        const val STEPS = 33
        private const val MOST = 129

        fun plain(size: Int = STEPS) = Cube(size, FloatArray(size * size * size * 3) { at ->
            val step = at / 3
            (if (at % 3 == 0) step % size else if (at % 3 == 1) step / size % size else step / size / size) / (size - 1f)
        })

        fun of(adjust: Adjust, size: Int = STEPS): Cube {
            val cube = plain(size)
            if (adjust.isPlain) return cube
            val tones = Tones(adjust)
            val color = FloatArray(3)
            for (at in cube.values.indices step 3) {
                cube.values.copyInto(color, 0, at, at + 3)
                tones.on(color)
                color.copyInto(cube.values, at)
            }
            return cube
        }

        /** Reads what other programs write into files that end with ".cube". */
        @Throws(IOException::class)
        fun read(lines: Sequence<String>): Cube {
            var size = 0
            var row = 0
            var from = listOf(0f, 0f, 0f)
            var to = listOf(1f, 1f, 1f)
            val numbers = ArrayList<Float>()
            for (line in lines) {
                val text = line.trim().removePrefix("\uFEFF")
                if (text.isEmpty() || text.startsWith("#")) continue
                val parts = text.split(' ', '\t').filter(String::isNotEmpty)
                when (parts[0].uppercase(Locale.ROOT)) {
                    "TITLE", "LUT_IN_VIDEO_RANGE", "LUT_OUT_VIDEO_RANGE" -> Unit
                    "LUT_3D_SIZE" -> size = parts.count(MOST)
                    "LUT_1D_SIZE" -> row = parts.count(65_536)
                    "DOMAIN_MIN" -> from = parts.color()
                    "DOMAIN_MAX" -> to = parts.color()
                    "LUT_3D_INPUT_RANGE", "LUT_1D_INPUT_RANGE" -> parts.mapNotNull(String::toFloatOrNull).takeIf { it.size == 2 }?.let { (least, most) -> from = List(3) { least }; to = List(3) { most } }
                    else -> {
                        if (parts.size < 3) throw IOException("\"${text.take(40)}\" is not a color")
                        for (i in 0..2) numbers += parts[i].toFloatOrNull()?.takeIf(Float::isFinite) ?: throw IOException("\"${text.take(40)}\" is not a color")
                        if (numbers.size > MOST * MOST * MOST * 3) throw IOException("Too many colors")
                    }
                }
            }
            if ((0..2).any { to[it] <= from[it] }) throw IOException("The colors begin after they end")
            return if (size > 0) {
                if (numbers.size != size * size * size * 3) throw IOException("There are ${numbers.size / 3} colors in place of ${size * size * size}")
                Cube(size, numbers.toFloatArray()).ranged(from, to)
            } else {
                if (row < 2 || numbers.size != row * 3) throw IOException("There are no colors")
                val plain = plain()
                Cube(STEPS, FloatArray(plain.values.size) { at ->
                    val color = at % 3
                    val place = ((plain.values[at] - from[color]) / (to[color] - from[color])).coerceIn(0f, 1f) * (row - 1)
                    val below = minOf(place.toInt(), row - 2)
                    numbers[below * 3 + color] + (numbers[(below + 1) * 3 + color] - numbers[below * 3 + color]) * (place - below)
                }.clean())
            }
        }

        private fun List<String>.count(most: Int) = getOrNull(1)?.toIntOrNull()?.takeIf { it in 2..most } ?: throw IOException("\"${joinToString(" ")}\" is too much or too little")

        private fun List<String>.color() = drop(1).mapNotNull(String::toFloatOrNull).takeIf { it.size == 3 } ?: throw IOException("\"${joinToString(" ")}\" is not a color")

        private fun FloatArray.clean() = apply { for (i in indices) this[i] = this[i].coerceIn(0f, 1f) }

        /** The same for colors that go from 0 to 1, when the file counts them from [from] to [to]. */
        private fun Cube.ranged(from: List<Float>, to: List<Float>): Cube {
            values.clean()
            if (from.all { it == 0f } && to.all { it == 1f }) return this
            val steps = plain(size)
            val count = steps.values.size / 3
            val (red, green, blue) = List(3) { color -> FloatArray(count) { (steps.values[it * 3 + color] - from[color]) / (to[color] - from[color]) } }
            on(red, green, blue, count)
            return Cube(size, FloatArray(count * 3) { (if (it % 3 == 0) red else if (it % 3 == 1) green else blue)[it / 3] })
        }
    }
}
