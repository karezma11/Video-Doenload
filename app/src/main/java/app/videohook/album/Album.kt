package app.videohook.album

import app.videohook.data.mapObjects
import app.videohook.data.text
import app.videohook.data.toJsonArray
import app.videohook.edit.Layer
import app.videohook.edit.float
import app.videohook.edit.one
import kotlin.math.abs
import kotlin.math.ln
import org.json.JSONObject

/** What an album is about. Its colors, its letters, its cover and what decorates its pages follow from that. */
enum class AlbumKind { WEDDING, ENGAGEMENT, NEWBORN, BIRTHDAY, FAMILY, TRAVEL, GRADUATION, RAMADAN, PILGRIMAGE, FRIENDS, LOVE, YEAR }

/** The sheets that an album can be printed on, in millimeters. The last two are only for screens. */
enum class Paper(val wide: Float, val high: Float, val isPrinted: Boolean = true) {
    A4(210f, 297f), A4_WIDE(297f, 210f), A5(148f, 210f), SQUARE(200f, 200f), POST(108f, 135f, false), STORY(108f, 192f, false);

    val ratio get() = wide / high
}

/** What is behind the photos of a page. */
enum class Pattern { PLAIN, DOTS, STRIPES, SQUARES, TILES }

/** A photo in an album, whose [file] is in the folder of that album. */
data class Print(
    val file: String,
    val width: Int,
    val height: Int,
    val takenAt: Long = 0,
    /** How much closer it is than it has to be to fill its place, and which part of it is shown then: from -1 to 1. */
    val zoom: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
) {
    val shape get() = width.toFloat() / height.coerceAtLeast(1)

    /** The part that is shown in a place of this [ratio], as left, top, right and bottom in points of the photo. */
    fun shown(ratio: Float): FloatArray {
        val wide = shape > ratio
        val w = (if (wide) height * ratio else width.toFloat()) / zoom
        val h = (if (wide) height.toFloat() else width / ratio) / zoom
        val left = (width - w) / 2 * (1 + x)
        val top = (height - h) / 2 * (1 + y)
        return floatArrayOf(left, top, left + w, top + h)
    }

    /** Moved by parts of the place that it is in, which has this [ratio]. */
    fun moved(byX: Float, byY: Float, closer: Float, ratio: Float): Print {
        val near = copy(zoom = (zoom * closer).coerceIn(1f, MOST_ZOOM))
        val (left, top, right, bottom) = near.shown(ratio)
        val (freeX, freeY) = (width - (right - left)) / 2 to (height - (bottom - top)) / 2
        return near.copy(
            x = if (freeX < 0.5f) 0f else (near.x - byX * (right - left) / freeX).coerceIn(-1f, 1f),
            y = if (freeY < 0.5f) 0f else (near.y - byY * (bottom - top) / freeY).coerceIn(-1f, 1f),
        )
    }

    /** As it is without anyone having moved it. */
    fun plain() = copy(zoom = 1f, x = 0f, y = 0f)

    fun toJson(): JSONObject = JSONObject().put("file", file).put("width", width).put("height", height).put("at", takenAt).put("zoom", zoom.toDouble()).put("x", x.toDouble()).put("y", y.toDouble())

    companion object {
        const val MOST_ZOOM = 5f

        fun fromJson(json: JSONObject): Print? {
            val (width, height) = json.optInt("width") to json.optInt("height")
            if (width <= 0 || height <= 0) return null
            return Print(json.text("file") ?: return null, width, height, json.optLong("at"), json.float("zoom", 1f).coerceIn(1f, MOST_ZOOM), json.float("x", 0f).coerceIn(-1f, 1f), json.float("y", 0f).coerceIn(-1f, 1f))
        }
    }
}

/** One page. A place without a photo is null. */
data class Page(val layout: String, val prints: List<Print?>, val title: String = "", val note: String = "", val stickers: List<Layer> = emptyList()) {
    val shape: PageLayout get() = PageLayout.named(layout) ?: PageLayout.of(prints.size.coerceIn(1, PageLayout.MOST)).first()

    /** With another layout. Photos stay in their order, and those that find no place are left over. */
    fun into(layout: PageLayout): Pair<Page, List<Print>> {
        val here = prints.filterNotNull().map(Print::plain)
        return copy(layout = layout.name, prints = List(layout.count) { here.getOrNull(it) }) to here.drop(layout.count)
    }

    fun toJson(): JSONObject = JSONObject().put("layout", layout).put("prints", prints.toJsonArray { it?.toJson() ?: JSONObject() }).put("title", title).put("note", note).put("stickers", stickers.toJsonArray(Layer::toJson))

    companion object {
        fun fromJson(json: JSONObject): Page? {
            val layout = PageLayout.named(json.optString("layout")) ?: return null
            val prints = json.optJSONArray("prints")
            return Page(layout.name, List(layout.count) { prints?.optJSONObject(it)?.let(Print::fromJson) }, json.optString("title"), json.optString("note"), json.optJSONArray("stickers").mapObjects(Layer::fromJson))
        }
    }
}

/** A book of photos, or with [isCollage] only one page of them. The first page is the cover, which has one photo and the name. */
data class Album(
    val id: String,
    val kind: AlbumKind = AlbumKind.FAMILY,
    val paper: Paper = Paper.A4,
    val title: String = "",
    val subtitle: String = "",
    val pages: List<Page> = emptyList(),
    val isCollage: Boolean = false,
    /** What is free around the photos and between them, and how round their corners are, as parts of the shorter side of a page. */
    val edge: Float = 0.06f,
    val gap: Float = 0.018f,
    val round: Float = 0f,
    /** The color of the pages, or 0 for the one of its [kind]. */
    val back: Int = 0,
    val pattern: Pattern = Pattern.PLAIN,
    /** Whether the pages are decorated. */
    val isDecorated: Boolean = true,
    val changedAt: Long = 0,
) {
    val prints: List<Print> get() = pages.flatMap { it.prints.filterNotNull() }

    /** How many photos there are. The one on the cover is mostly in the album too. */
    val photos: Int get() = prints.distinctBy(Print::file).size

    fun withPage(index: Int, change: (Page) -> Page) = copy(pages = pages.mapIndexed { at, page -> if (at == index) change(page) else page })

    fun withPrint(page: Int, place: Int, change: (Print?) -> Print?) = withPage(page) { old -> old.copy(prints = old.prints.mapIndexed { at, print -> if (at == place) change(print) else print }) }

    /** Two photos change their places, which can be on different pages. */
    fun swapped(page: Int, place: Int, otherPage: Int, otherPlace: Int): Album {
        val one = pages.getOrNull(page)?.prints?.getOrNull(place)
        val other = pages.getOrNull(otherPage)?.prints?.getOrNull(otherPlace)
        return withPrint(page, place) { other?.plain() }.withPrint(otherPage, otherPlace) { one?.plain() }
    }

    /** With new pages of [prints] after the one at [index], or with an empty one. */
    fun inserted(index: Int, prints: List<Print>): Album {
        val fresh = laid(prints.sortedBy(Print::takenAt), pageRatio).ifEmpty { listOf(Page("*", listOf(null))) }
        return copy(pages = pages.take(index + 1) + fresh + pages.drop(index + 1))
    }

    /** The page at [index] gets another [layout]. Photos that find no place there go to a page behind it. */
    fun laidOut(index: Int, layout: PageLayout): Album {
        val (page, left) = (pages.getOrNull(index) ?: return this).into(layout)
        val changed = withPage(index) { page }
        // In a collage there is nowhere else to go.
        return if (left.isEmpty()) changed else if (isCollage) this else changed.copy(pages = changed.pages.take(index + 1) + page(left, pageRatio) + changed.pages.drop(index + 1))
    }

    /** Fills the empty places of the page at [index] with [prints]. When they don't fit, it gets a layout for all of them. */
    fun filled(index: Int, prints: List<Print>): Album {
        val old = pages.getOrNull(index) ?: return this
        val free = old.prints.count { it == null }
        if (prints.size <= free) {
            val rest = ArrayDeque(prints)
            return withPage(index) { it.copy(prints = it.prints.map { print -> print ?: rest.removeFirstOrNull() }) }
        }
        val all = (old.prints.filterNotNull().map(Print::plain) + prints)
        val page = page(all.take(PageLayout.MOST), pageRatio).copy(title = old.title, note = old.note, stickers = old.stickers)
        val changed = withPage(index) { page }
        return if (all.size <= PageLayout.MOST || isCollage) changed else changed.inserted(index, all.drop(PageLayout.MOST))
    }

    /** Takes a photo out. What stays on the page is laid out again, and a page that nothing is left on goes too. */
    fun without(index: Int, place: Int): Album {
        val old = pages.getOrNull(index) ?: return this
        val left = old.prints.filterIndexed { at, _ -> at != place }.filterNotNull().map(Print::plain)
        if (index == 0 && !isCollage || left.isEmpty() && (isCollage || pages.size <= 2)) return withPrint(index, place) { null }
        if (left.isEmpty()) return without(index)
        return withPage(index) { page(left, pageRatio).copy(title = it.title, note = it.note, stickers = it.stickers) }
    }

    /** All photos behind the cover in new pages, in the order in which they were taken. Words and stickers of pages are gone then. */
    fun arranged(): Album = copy(pages = pages.take(1) + laid(pages.drop(1).flatMap { it.prints.filterNotNull() }.map(Print::plain).sortedBy(Print::takenAt), pageRatio))

    /** On other sheets, where other layouts can suit the photos better. Pages with words stay as they are. */
    fun on(paper: Paper): Album {
        val other = copy(paper = paper)
        return other.copy(
            pages = other.pages.mapIndexed { index, page ->
                val here = page.prints.filterNotNull()
                if (index == 0 && !isCollage || here.size < page.prints.size || page.shape.hasRoom || page.stickers.isNotEmpty()) page
                else page(here, other.pageRatio, other.pages.take(index).takeLast(5).map(Page::layout)).copy(title = page.title, note = page.note)
            },
        )
    }

    /** About something else. The colors and distances that belong to that come with it. */
    fun of(kind: AlbumKind): Album = Theme.of(kind).let { copy(kind = kind, edge = it.edge, gap = it.gap, round = it.round, back = 0) }

    /** The cover stays where it is. */
    fun moved(index: Int, by: Int): Album {
        val to = index + by
        if (index !in 1..pages.lastIndex || to !in 1..pages.lastIndex) return this
        return copy(pages = pages.toMutableList().apply { add(to, removeAt(index)) })
    }

    fun without(index: Int): Album = if (index !in 1..pages.lastIndex) this else copy(pages = pages.filterIndexed { at, _ -> at != index })

    /** How wide the part of a page that photos can use is for its height. */
    val pageRatio: Float get() = minOf(paper.wide, paper.high).let { side -> (paper.wide - 2 * edge * side) / (paper.high - 2 * edge * side) }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("kind", kind.name).put("paper", paper.name).put("title", title).put("subtitle", subtitle).put("pages", pages.toJsonArray(Page::toJson))
        .put("collage", isCollage).put("edge", edge.toDouble()).put("gap", gap.toDouble()).put("round", round.toDouble()).put("back", back).put("pattern", pattern.name).put("decorated", isDecorated).put("at", changedAt)

    companion object {
        fun fromJson(json: JSONObject): Album? {
            val pages = json.optJSONArray("pages").mapObjects(Page::fromJson).ifEmpty { return null }
            return Album(
                json.text("id") ?: return null, json.one("kind", AlbumKind.FAMILY), json.one("paper", Paper.A4), json.optString("title"), json.optString("subtitle"),
                pages, json.optBoolean("collage"), json.float("edge", 0.06f), json.float("gap", 0.018f), json.float("round", 0f),
                json.optInt("back"), json.one("pattern", Pattern.PLAIN), json.optBoolean("decorated", true), json.optLong("at"),
            )
        }

        /** The shape of the photo on covers, about. */
        private const val COVER_SHAPE = 0.85f

        /** Photos that were taken within this time belong together. */
        private const val SAME_EVENT_MS = 10 * 60 * 60_000L

        internal fun page(prints: List<Print>, ratio: Float, lately: List<String> = emptyList()): Page = Page(PageLayout.best(prints.map(Print::shape), ratio, lately).name, prints)

        /** Lays [prints] out in the order in which they were taken, with as many of them on each page as look good together. */
        fun made(id: String, kind: AlbumKind, paper: Paper, title: String, subtitle: String, prints: List<Print>): Album {
            val theme = Theme.of(kind)
            val album = Album(id, kind, paper, title, subtitle, edge = theme.edge, gap = theme.gap, round = theme.round)
            val sorted = prints.sortedBy(Print::takenAt)
            val cover = sorted.minByOrNull { abs(ln(it.shape / COVER_SHAPE)) + if (minOf(it.width, it.height) < 900) 0.5f else 0f }
            return album.copy(pages = listOf(Page("*", listOf(cover))) + laid(sorted, album.pageRatio))
        }

        internal fun laid(prints: List<Print>, ratio: Float): List<Page> {
            val pages = ArrayList<Page>()
            val usual = if (prints.size <= 10) 2 else if (prints.size <= 36) 3 else 4
            var at = 0
            while (at < prints.size) {
                // Some pages have fewer photos, and one of those now and then stands alone.
                val wanted = (usual + STEPS[pages.size % STEPS.size]).coerceIn(1, 6)
                val left = prints.size - at
                val lately = pages.takeLast(5).map(Page::layout)
                val best = (minOf(left, maxOf(1, wanted - 1))..minOf(left, wanted + 1)).minBy { count ->
                    val shapes = prints.subList(at, at + count).map(Print::shape)
                    val layout = PageLayout.best(shapes, ratio, lately)
                    // An afternoon at the sea and the birthday a week later don't belong on one page, and a last photo not on its own.
                    val apart = (at + 1 until at + count).count { prints[it].takenAt - prints[it - 1].takenAt > SAME_EVENT_MS }
                    layout.loss(shapes, ratio) / count + abs(count - wanted) * 0.09f + apart * 0.3f + (if (left - count == 1) 0.2f else 0f)
                }
                pages += page(prints.subList(at, at + best), ratio, lately)
                at += best
            }
            return pages
        }

        private val STEPS = listOf(-1, 0, 1, 0, -2, 1, 0)

        /** All of the [prints] on one page. */
        fun collage(id: String, prints: List<Print>, paper: Paper = Paper.SQUARE): Album {
            val album = Album(id, AlbumKind.FRIENDS, paper, isCollage = true, edge = 0.02f, gap = 0.014f, back = -1, isDecorated = false)
            // Prints on a table can be chosen, but one expects photos side by side.
            return album.copy(pages = listOf(page(prints.take(PageLayout.MOST), album.pageRatio, listOf("~"))))
        }
    }
}
