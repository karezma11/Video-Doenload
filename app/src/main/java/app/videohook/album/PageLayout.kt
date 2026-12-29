package app.videohook.album

import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/** Where one photo is on a page, as its edges and how far it is turned. */
open class Slot(val box: RectF, val turn: Float = 0f)

/**
 * How photos share a page. It is written the way it looks: `v(2*,h(*,*))` is a photo above two others that are half as
 * high, `*` stands for a photo, and `_` is room for words. With `!` before it, the photos reach the edges of the page, and
 * `~3` are three prints that someone laid down by hand.
 */
class PageLayout private constructor(val name: String) {
    private val scattered = name.startsWith('~')

    /** Whether the photos go up to the edges of the page. */
    val isWhole = name.startsWith('!')

    /** Whether it looks like prints on a table. They keep their own shapes. */
    val isPrints get() = scattered
    private val root: Part? = if (scattered) null else Reader(name.removePrefix("!")).read()

    /** For how many photos it is. */
    val count: Int = if (scattered) name.drop(1).toIntOrNull()?.takeIf { it in 1..SCATTERED.size } ?: throw IllegalArgumentException(name) else root!!.photos

    /** Whether it has room for words between the photos. */
    val hasRoom = !scattered && '_' in name

    private class Part(val weight: Float, val kind: Char, val parts: List<Part> = emptyList()) {
        val photos: Int get() = if (kind == PHOTO) 1 else parts.sumOf(Part::photos)
    }

    private class Reader(private val text: String) {
        private var at = 0

        fun read(): Part = part().also { require(at == text.length) { text } }

        private fun part(): Part {
            val from = at
            while (at < text.length && text[at].isDigit()) at++
            val weight = text.substring(from, at).toFloatOrNull() ?: 1f
            require(at < text.length) { text }
            val kind = text[at++]
            if (kind == PHOTO || kind == ROOM) return Part(weight, kind)
            require((kind == ROWS || kind == COLUMNS) && text.getOrNull(at) == '(') { text }
            val parts = ArrayList<Part>()
            do {
                at++
                parts += part()
            } while (text.getOrNull(at) == ',')
            require(text.getOrNull(at) == ')') { text }
            at++
            return Part(weight, kind, parts)
        }
    }

    /** Where the photos are within [page], with [gap] between them. [shapes] are how wide the photos are for their height. */
    fun slots(page: RectF, gap: Float, shapes: List<Float> = emptyList()): List<Slot> = if (scattered) prints(page, shapes) else ArrayList<Slot>().also { place(root!!, page, gap, it, null) }

    /** Where words can be within [page]. */
    fun rooms(page: RectF, gap: Float): List<RectF> = if (scattered) emptyList() else ArrayList<RectF>().also { place(root!!, page, gap, null, it) }

    private fun place(part: Part, box: RectF, gap: Float, slots: MutableList<Slot>?, rooms: MutableList<RectF>?) {
        when (part.kind) {
            PHOTO -> slots?.add(Slot(box))
            ROOM -> rooms?.add(box)
            else -> {
                val down = part.kind == ROWS
                val whole = (if (down) box.height() else box.width()) - gap * (part.parts.size - 1)
                val sum = part.parts.sumOf { it.weight.toDouble() }.toFloat()
                var at = if (down) box.top else box.left
                part.parts.forEach { inner ->
                    val long = whole * inner.weight / sum
                    place(inner, if (down) RectF(box.left, at, box.right, at + long) else RectF(at, box.top, at + long, box.bottom), gap, slots, rooms)
                    at += long + gap
                }
            }
        }
    }

    private fun prints(page: RectF, shapes: List<Float>): List<Slot> = SCATTERED[count - 1].mapIndexed { index, (x, y, size, turn) ->
        val shape = (shapes.getOrNull(index) ?: 1f).coerceIn(0.5f, 2f)
        // As large as a square of that size, whatever its shape is.
        val side = size * minOf(page.width(), page.height())
        val root = sqrt(shape)
        // A print that is turned needs a little more room, and none of it may be cut off by the edge of the page.
        val angle = Math.toRadians(turn.toDouble()).toFloat()
        val (along, across) = abs(cos(angle)) to abs(sin(angle))
        val by = minOf(1f, page.width() / (side * RIM * (root * along + across / root)), page.height() / (side * RIM * (root * across + along / root)))
        val (wide, high) = side * by * root to side * by / root
        val (farX, farY) = RIM / 2 * (wide * along + high * across) to RIM / 2 * (wide * across + high * along)
        val middleX = (page.left + x * page.width()).coerceIn(page.left + farX, maxOf(page.left + farX, page.right - farX))
        val middleY = (page.top + y * page.height()).coerceIn(page.top + farY, maxOf(page.top + farY, page.bottom - farY))
        Slot(RectF(middleX - wide / 2, middleY - high / 2, middleX + wide / 2, middleY + high / 2), turn)
    }

    /** How much of photos with these [shapes] would be cut off on a page that is [ratio] times as wide as it is high. The less the better. */
    fun loss(shapes: List<Float>, ratio: Float): Float {
        if (scattered) return 0.22f * shapes.size
        val slots = slots(RectF(0f, 0f, ratio, 1f), 0.02f)
        return shapes.zip(slots).sumOf { (shape, slot) -> abs(ln(shape / (slot.box.width() / slot.box.height()))).toDouble() }.toFloat()
    }

    override fun toString() = name

    companion object {
        /** How much larger a print is with the white around it. */
        private const val RIM = 1.09f
        private const val PHOTO = '*'
        private const val ROOM = '_'
        private const val ROWS = 'v'
        private const val COLUMNS = 'h'

        /** The middle of each print, its size, and its turn. */
        private val SCATTERED: List<List<List<Float>>> = listOf(
            listOf(listOf(0.5f, 0.5f, 0.74f, -3f)),
            listOf(listOf(0.4f, 0.28f, 0.6f, -5f), listOf(0.6f, 0.73f, 0.6f, 4f)),
            listOf(listOf(0.36f, 0.22f, 0.5f, -6f), listOf(0.65f, 0.5f, 0.5f, 5f), listOf(0.37f, 0.79f, 0.5f, -3f)),
            listOf(listOf(0.3f, 0.24f, 0.44f, -6f), listOf(0.71f, 0.33f, 0.44f, 5f), listOf(0.3f, 0.68f, 0.44f, 4f), listOf(0.7f, 0.77f, 0.44f, -4f)),
            listOf(listOf(0.29f, 0.18f, 0.4f, -7f), listOf(0.71f, 0.22f, 0.4f, 5f), listOf(0.5f, 0.5f, 0.42f, -2f), listOf(0.28f, 0.81f, 0.4f, 5f), listOf(0.72f, 0.8f, 0.4f, -6f)),
        )

        private val known = HashMap<String, PageLayout?>()

        /** Null when nobody can lay photos out like that. */
        fun named(name: String): PageLayout? = synchronized(known) {
            known.getOrPut(name) {
                try {
                    PageLayout(name)
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
        }

        val all: List<PageLayout> = listOf(
            "*", "!*", "~1", "v(5*,_)", "h(*,_)",
            "v(*,*)", "h(*,*)", "v(2*,*)", "v(*,2*)", "!v(*,*)", "~2",
            "v(*,*,*)", "v(2*,h(*,*))", "v(h(*,*),2*)", "h(2*,v(*,*))", "h(v(*,*),2*)", "!v(2*,h(*,*))", "~3",
            "v(h(*,*),h(*,*))", "v(2*,h(*,*,*))", "v(h(*,*,*),2*)", "h(2*,v(*,*,*))", "v(h(2*,*),h(*,2*))", "!v(h(*,*),h(*,*))", "~4",
            "v(3h(*,*),2h(*,*,*))", "v(2h(*,*,*),3h(*,*))", "h(v(*,*),v(*,*,*))", "v(h(*,*),2*,h(*,*))", "v(2*,h(*,*),h(*,*))", "~5",
            "v(h(*,*),h(*,*),h(*,*))", "v(h(*,*,*),h(*,*,*))", "v(2h(2*,v(*,*)),h(*,*,*))", "v(h(*,*,*),2h(v(*,*),2*))", "h(v(2*,*),v(*,2*),v(2*,*))",
            "v(h(*,*),h(*,*,*),h(*,*))", "v(2*,h(*,*,*),h(*,*,*))", "v(h(*,*,*),2*,h(*,*,*))",
            "v(h(*,*),h(*,*),h(*,*),h(*,*))", "v(h(*,*,*),h(*,*),h(*,*,*))", "v(h(2*,v(*,*)),h(*,*),h(v(*,*),2*))",
            "v(h(*,*,*),h(*,*,*),h(*,*,*))", "v(h(*,*,*),2h(2*,v(*,*)),h(*,*,*))", "v(2h(v(*,*),2*),h(*,*,*),2h(2*,v(*,*)))",
        ).map { checkNotNull(named(it)) }

        /** The most photos that fit on one page. */
        const val MOST = 9

        fun of(count: Int): List<PageLayout> = all.filter { it.count == count }

        /** The one that cuts off the least of photos with these [shapes]. Those in [lately] were just used, so another one is nicer. */
        fun best(shapes: List<Float>, ratio: Float, lately: List<String> = emptyList()): PageLayout =
            of(shapes.size.coerceIn(1, MOST)).filterNot(PageLayout::hasRoom).minBy { layout ->
                // Prints on a table are nice now and then, but not page after page.
                layout.loss(shapes, ratio) / shapes.size + (if (layout.name in lately) 0.16f else 0f) + (if (layout.isPrints && lately.any { it.startsWith('~') }) 0.3f else 0f)
            }
    }
}
