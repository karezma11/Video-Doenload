package app.videohook.edit

import java.io.OutputStream

/** Writes a moving picture in the way that every chat app understands: each frame with at most 256 colors. */
class Gif(private val out: OutputStream, private val width: Int, private val height: Int) {
    private var begun = false

    /** The last picture as it can be seen, to write only what changes. */
    private var shown: IntArray? = null

    /** Adds a picture, line by line, that is shown for [ms]. */
    fun add(pixels: IntArray, ms: Int) {
        if (!begun) begin()
        val palette = palette(pixels)
        val picker = Picker(palette)
        val last = shown
        val now = IntArray(pixels.size)
        val parts = ByteArray(pixels.size)
        // What a color is off by goes on to its neighbors, so that soft shades don't turn into stripes.
        val rest = Array(2) { IntArray((width + 2) * 3) }
        var at = 0
        for (y in 0 until height) {
            val (here, below) = if (y % 2 == 0) rest[0] to rest[1] else rest[1] to rest[0]
            below.fill(0)
            for (x in 0 until width) {
                val color = pixels[at]
                val cell = (x + 1) * 3
                val red = ((color shr 16 and 255) + here[cell] / 16).coerceIn(0, 255)
                val green = ((color shr 8 and 255) + here[cell + 1] / 16).coerceIn(0, 255)
                val blue = ((color and 255) + here[cell + 2] / 16).coerceIn(0, 255)
                val old = last?.get(at)
                if (old != null && near(old, color)) {
                    parts[at] = SAME.toByte()
                    now[at] = old
                } else {
                    val index = picker.pick(red, green, blue)
                    val picked = palette[index]
                    parts[at] = index.toByte()
                    now[at] = picked
                    for (part in 0..2) {
                        val off = (when (part) { 0 -> red - (picked shr 16 and 255); 1 -> green - (picked shr 8 and 255); else -> blue - (picked and 255) }) * 3 / 4
                        here[cell + 3 + part] += off * 7
                        below[cell - 3 + part] += off * 3
                        below[cell + part] += off * 5
                        below[cell + 3 + part] += off
                    }
                }
                at++
            }
        }
        shown = now
        write(palette, parts, ms)
    }

    fun end() {
        out.write(0x3B)
        out.flush()
    }

    private fun begin() {
        begun = true
        out.write("GIF89a".toByteArray())
        short(width)
        short(height)
        out.write(byteArrayOf(0x70, 0, 0))
        // Again and again.
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 11))
        out.write("NETSCAPE2.0".toByteArray())
        out.write(byteArrayOf(3, 1, 0, 0, 0))
    }

    private fun write(palette: IntArray, parts: ByteArray, ms: Int) {
        out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0x05))
        short((ms + 5) / 10)
        out.write(byteArrayOf(SAME.toByte(), 0, 0x2C))
        short(0)
        short(0)
        short(width)
        short(height)
        out.write(0x87)
        for (index in 0 until 256) palette.getOrElse(index) { 0 }.let { out.write(it shr 16 and 255); out.write(it shr 8 and 255); out.write(it and 255) }
        Packer(out).pack(parts)
    }

    private fun short(number: Int) {
        out.write(number and 255)
        out.write(number shr 8 and 255)
    }

    /** Finds the next color of a palette, and remembers it for all that are about the same. */
    private class Picker(private val palette: IntArray) {
        private val known = ShortArray(1 shl 15) { -1 }

        fun pick(red: Int, green: Int, blue: Int): Int {
            val key = (red shr 3 shl 10) or (green shr 3 shl 5) or (blue shr 3)
            if (known[key] >= 0) return known[key].toInt()
            var best = 0
            var least = Int.MAX_VALUE
            for (index in palette.indices) {
                val color = palette[index]
                val far = distance((color shr 16 and 255) - red, (color shr 8 and 255) - green, (color and 255) - blue)
                if (far < least) {
                    least = far
                    best = index
                }
            }
            known[key] = best.toShort()
            return best
        }
    }

    /** The usual way of GIF to say things that repeat themselves with fewer numbers. */
    private class Packer(private val out: OutputStream) {
        private val block = ByteArray(255)
        private var filled = 0
        private var bits = 0
        private var count = 0

        fun pack(parts: ByteArray) {
            out.write(8)
            val clear = 256
            val table = HashMap<Int, Int>(8192)
            var size = 9
            var next = clear + 2
            put(clear, size)
            var known = parts[0].toInt() and 255
            for (at in 1 until parts.size) {
                val part = parts[at].toInt() and 255
                val longer = table[known shl 8 or part]
                if (longer != null) {
                    known = longer
                    continue
                }
                put(known, size)
                if (next == 4096) {
                    put(clear, size)
                    table.clear()
                    size = 9
                    next = clear + 2
                } else {
                    table[known shl 8 or part] = next
                    if (next == 1 shl size && size < 12) size++
                    next++
                }
                known = part
            }
            put(known, size)
            put(clear + 1, size)
            if (count > 0) byte(bits and 255)
            flush()
            out.write(0)
        }

        private fun put(code: Int, size: Int) {
            bits = bits or (code shl count)
            count += size
            while (count >= 8) {
                byte(bits and 255)
                bits = bits ushr 8
                count -= 8
            }
        }

        private fun byte(value: Int) {
            block[filled++] = value.toByte()
            if (filled == block.size) flush()
        }

        private fun flush() {
            if (filled == 0) return
            out.write(filled)
            out.write(block, 0, filled)
            filled = 0
        }
    }

    internal companion object {
        /** The place in the palette that means that nothing changes here. */
        private const val SAME = 255

        private fun distance(red: Int, green: Int, blue: Int) = red * red * 3 + green * green * 6 + blue * blue

        /** Whether nobody would see a change from [old] to [new]. */
        private fun near(old: Int, new: Int) = distance((old shr 16 and 255) - (new shr 16 and 255), (old shr 8 and 255) - (new shr 8 and 255), (old and 255) - (new and 255)) < 420

        /** Up to 255 colors that come close to all of [pixels]: the box of colors that is the widest is cut into two, again and again. */
        fun palette(pixels: IntArray): IntArray {
            val counts = IntArray(1 shl 15)
            for (color in pixels) counts[(color shr 19 and 31 shl 10) or (color shr 11 and 31 shl 5) or (color shr 3 and 31)]++
            val colors = counts.indices.filter { counts[it] > 0 }.toIntArray()
            class Box(val from: Int, val to: Int) {
                var axis = 0
                val weight: Long

                init {
                    var most = -1
                    var sum = 0L
                    for (shift in intArrayOf(10, 5, 0)) {
                        var low = 31
                        var high = 0
                        for (at in from until to) (colors[at] shr shift and 31).let { low = minOf(low, it); high = maxOf(high, it) }
                        // Eyes tell greens apart the best, and blues the worst.
                        val wide = (high - low) * (if (shift == 5) 5 else if (shift == 10) 4 else 3)
                        if (wide > most) {
                            most = wide
                            axis = shift
                        }
                    }
                    for (at in from until to) sum += counts[colors[at]]
                    weight = if (to - from < 2) 0 else most * (1 + kotlin.math.sqrt(sum.toDouble()).toLong())
                }
            }
            val boxes = mutableListOf(Box(0, colors.size))
            while (boxes.size < 255) {
                val box = boxes.maxBy { it.weight }
                if (box.weight == 0L) break
                val sorted = colors.copyOfRange(box.from, box.to).sortedBy { it shr box.axis and 31 }
                sorted.forEachIndexed { at, color -> colors[box.from + at] = color }
                val half = sorted.sumOf { counts[it].toLong() } / 2
                var sum = 0L
                var cut = box.from
                while (cut < box.to - 1 && sum < half) sum += counts[colors[cut++]]
                boxes.remove(box)
                boxes += Box(box.from, cut.coerceAtLeast(box.from + 1))
                boxes += Box(cut.coerceAtLeast(box.from + 1), box.to)
            }
            return IntArray(boxes.size) { index ->
                val box = boxes[index]
                var (red, green, blue) = Triple(0L, 0L, 0L)
                var sum = 0L
                for (at in box.from until box.to) {
                    val color = colors[at]
                    val count = counts[color].toLong()
                    red += (color shr 10 and 31) * count
                    green += (color shr 5 and 31) * count
                    blue += (color and 31) * count
                    sum += count
                }
                fun full(part: Long) = ((part * 255 + sum * 15) / (sum * 31).coerceAtLeast(1)).toInt().coerceIn(0, 255)
                (full(red) shl 16) or (full(green) shl 8) or full(blue)
            }
        }
    }
}
