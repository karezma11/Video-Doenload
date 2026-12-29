package app.videohook.photo

import java.util.stream.IntStream

/** Does [work] for every number below [count], on as many cores as there are. */
internal inline fun parallel(count: Int, crossinline work: (Int) -> Unit) = IntStream.range(0, count).parallel().forEach { work(it) }

/** One number for each point of a small picture. */
internal class Plane(val width: Int, val height: Int, val values: FloatArray = FloatArray(width * height)) {
    inline fun map(crossinline change: (Float) -> Float) = Plane(width, height, FloatArray(values.size) { change(values[it]) })

    inline fun with(other: Plane, crossinline both: (Float, Float) -> Float) = Plane(width, height, FloatArray(values.size) { both(values[it], other.values[it]) })

    /** The mean of everything that is no further away than [radius], across and down. */
    fun mean(radius: Int): Plane {
        if (radius < 1) return this
        val wide = FloatArray(values.size)
        parallel(height) { y ->
            val row = y * width
            // Small numbers would get lost beside large ones that come and go, if this was not more exact than they are.
            var sum = 0.0
            for (x in 0 until minOf(radius, width)) sum += values[row + x]
            for (x in 0 until width) {
                if (x + radius < width) sum += values[row + x + radius]
                if (x - radius - 1 >= 0) sum -= values[row + x - radius - 1]
                wide[row + x] = (sum / (minOf(x + radius, width - 1) - maxOf(x - radius, 0) + 1)).toFloat()
            }
        }
        val result = FloatArray(values.size)
        // Columns next to each other are added up together, which is a lot faster than one after the other.
        parallel((width + BLOCK - 1) / BLOCK) { block ->
            val from = block * BLOCK
            val count = minOf(BLOCK, width - from)
            val sums = DoubleArray(count)
            for (y in 0 until minOf(radius, height)) for (i in 0 until count) sums[i] += wide[y * width + from + i]
            for (y in 0 until height) {
                if (y + radius < height) for (i in 0 until count) sums[i] += wide[(y + radius) * width + from + i]
                if (y - radius - 1 >= 0) for (i in 0 until count) sums[i] -= wide[(y - radius - 1) * width + from + i]
                val share = 1.0 / (minOf(y + radius, height - 1) - maxOf(y - radius, 0) + 1)
                for (i in 0 until count) result[y * width + from + i] = (sums[i] * share).toFloat()
            }
        }
        return Plane(width, height, result)
    }

    /** Soft all around. Three times the mean looks like a real blur. */
    fun blurred(radius: Float): Plane {
        val each = radius.coerceAtLeast(1f)
        return mean(maxOf(1, (each * 0.62f).toInt())).mean(maxOf(1, (each * 0.58f).toInt())).mean(maxOf(1, (each * 0.55f + 0.5f).toInt()))
    }

    /** The least of everything that is no further away than [radius]. */
    fun least(radius: Int): Plane {
        val wide = FloatArray(values.size)
        parallel(height) { y ->
            for (x in 0 until width) {
                var least = Float.MAX_VALUE
                for (i in maxOf(0, x - radius)..minOf(width - 1, x + radius)) least = minOf(least, values[y * width + i])
                wide[y * width + x] = least
            }
        }
        val result = FloatArray(values.size)
        parallel(height) { y ->
            for (x in 0 until width) {
                var least = Float.MAX_VALUE
                for (i in maxOf(0, y - radius)..minOf(height - 1, y + radius)) least = minOf(least, wide[i * width + x])
                result[y * width + x] = least
            }
        }
        return Plane(width, height, result)
    }

    /** Fills [row] with what is at [down] of the height, for a picture that is [count] points wide. */
    fun row(down: Float, count: Int, row: FloatArray) {
        val y = (down * height - 0.5f).coerceIn(0f, height - 1f)
        val upper = y.toInt().coerceAtMost(height - 1)
        val lower = minOf(upper + 1, height - 1)
        val low = y - upper
        val step = width.toFloat() / count
        for (i in 0 until count) {
            val x = ((i + 0.5f) * step - 0.5f).coerceIn(0f, width - 1f)
            val left = x.toInt()
            val right = if (left + 1 < width) left + 1 else left
            val part = x - left
            val above = values[upper * width + left].let { it + (values[upper * width + right] - it) * part }
            val below = values[lower * width + left].let { it + (values[lower * width + right] - it) * part }
            row[i] = above + (below - above) * low
        }
    }

    private companion object {
        const val BLOCK = 64
    }
}

/**
 * What [target] becomes when it is made smooth everywhere but at the edges that can be seen in [guide]: at each point it is
 * [slope] times the guide and [base] more. These two can be used with a larger picture than the one they were made from.
 */
internal class Guided(guide: Plane, target: Plane, radius: Int, smooth: Float) {
    val slope: Plane
    val base: Plane

    init {
        val guideMean = guide.mean(radius)
        val targetMean = if (target === guide) guideMean else target.mean(radius)
        val both = guide.with(target) { a, b -> a * b }.mean(radius)
        val square = if (target === guide) both else guide.map { it * it }.mean(radius)
        val slopes = Plane(guide.width, guide.height)
        val bases = Plane(guide.width, guide.height)
        for (i in slopes.values.indices) {
            val spread = square.values[i] - guideMean.values[i] * guideMean.values[i]
            val together = both.values[i] - guideMean.values[i] * targetMean.values[i]
            slopes.values[i] = together / (spread + smooth)
            bases.values[i] = targetMean.values[i] - slopes.values[i] * guideMean.values[i]
        }
        slope = slopes.mean(radius)
        base = bases.mean(radius)
    }

    fun on(guide: Plane) = Plane(guide.width, guide.height, FloatArray(guide.values.size) { slope.values[it] * guide.values[it] + base.values[it] })
}
