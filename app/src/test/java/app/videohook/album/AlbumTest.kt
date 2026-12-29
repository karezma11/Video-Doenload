package app.videohook.album

import android.graphics.RectF
import app.videohook.edit.Layer
import app.videohook.edit.Spot
import java.io.ByteArrayOutputStream
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AlbumTest {
    private val day = 24 * 60 * 60_000L

    /** Some lie, some stand, and some are square. */
    private fun prints(count: Int, eachMs: Long = 60_000) = List(count) { Print("photo$it", if (it % 3 == 0) 4_000 else 3_000, if (it % 3 == 1) 4_000 else 3_000, takenAt = 1_000_000_000_000 + it * eachMs) }

    private fun files(album: Album) = album.pages.drop(1).flatMap { it.prints.filterNotNull() }.map(Print::file)

    @Test
    fun `there are more than forty layouts, for one to nine photos`() {
        assertTrue("${PageLayout.all.size}", PageLayout.all.size > 40)
        assertEquals(PageLayout.all.size, PageLayout.all.map { it.name }.distinct().size)
        for (count in 1..PageLayout.MOST) assertTrue("$count", PageLayout.of(count).count { !it.hasRoom } >= 2)
        for (layout in PageLayout.all) assertEquals(layout, PageLayout.named(layout.name))
    }

    @Test
    fun `photos stay on their page and don't cover each other`() {
        for (page in listOf(RectF(10f, 10f, 200f, 287f), RectF(10f, 10f, 287f, 200f))) for (layout in PageLayout.all) {
            val slots = layout.slots(page, 4f, List(layout.count) { if (it % 2 == 0) 1.5f else 0.67f })
            assertEquals(layout.count, slots.size)
            assertTrue("$layout", slots.all { it.box.width() > 8 && it.box.height() > 8 })
            if (layout.isPrints) {
                for (slot in slots) {
                    // With the white around them and turned as they are, all of them can be seen.
                    val turned = RectF(slot.box).apply { inset(-slot.box.width() * 0.04f, -slot.box.height() * 0.04f) }.also { box -> android.graphics.Matrix().apply { setRotate(slot.turn, box.centerX(), box.centerY()) }.mapRect(box) }
                    assertTrue("$layout $turned", turned.left >= 9.5f && turned.top >= 9.5f && turned.right <= page.right + 0.5f && turned.bottom <= page.bottom + 0.5f)
                }
                continue
            }
            val all = slots.map(Slot::box) + layout.rooms(page, 4f)
            for (box in all) assertTrue("$layout $box", box.left >= 9.99f && box.top >= 9.99f && box.right <= page.right + 0.01f && box.bottom <= page.bottom + 0.01f)
            for (one in all) for (other in all) if (one !== other) assertTrue("$layout", !RectF.intersects(RectF(one).apply { inset(0.01f, 0.01f) }, other))
        }
    }

    @Test
    fun `what is no layout is nothing`() {
        for (name in listOf("", "v", "v(", "v(*", "v(*,*", "v(*,*))", "x(*)", "~", "~0", "~99", "3", "v()", "**")) assertNull(name, PageLayout.named(name))
    }

    @Test
    fun `a layout that suits the photos cuts off little`() {
        val wide = PageLayout.best(listOf(1.5f, 1.5f), 0.7f)
        assertEquals("v(*,*)", wide.name)
        assertEquals("h(*,*)", PageLayout.best(listOf(0.6f, 0.6f), 1.2f).name)
    }

    @Test
    fun `an album has every photo once and in the order in which they were taken`() {
        for (count in listOf(1, 2, 3, 5, 9, 14, 30, 61, 100)) for (paper in Paper.entries) {
            val album = Album.made("id", AlbumKind.TRAVEL, paper, "Title", "", prints(count).shuffled())
            assertEquals("$count on $paper", prints(count).map(Print::file), files(album))
            assertEquals(1, album.pages.first().prints.size)
            assertTrue(album.pages.all { page -> page.shape.count == page.prints.size && page.prints.all { it != null } })
        }
    }

    @Test
    fun `pages differ, and photos of another day mostly begin a new one`() {
        val album = Album.made("id", AlbumKind.FAMILY, Paper.A4, "", "", prints(40))
        assertTrue(album.pages.toString(), album.pages.drop(1).map(Page::layout).distinct().size >= 6)
        val days = List(12) { Print("photo$it", 4_000, 3_000, takenAt = 1_000_000_000_000 + it / 4 * day + it * 60_000L) }
        val mixed = Album.made("id", AlbumKind.FAMILY, Paper.A4, "", "", days).pages.drop(1).count { page -> page.prints.map { it!!.takenAt / day }.distinct().size > 1 }
        assertTrue("$mixed", mixed <= 1)
    }

    @Test
    fun `another layout keeps every photo`() {
        val album = Album.made("id", AlbumKind.FAMILY, Paper.A4, "", "", prints(12))
        val page = album.pages.indexOfLast { it.prints.size > 1 }
        val one = album.laidOut(page, PageLayout.named("*")!!)
        assertEquals(files(album), files(one))
        val nine = album.laidOut(page, PageLayout.of(9).first())
        assertEquals(files(album), files(nine))
        assertEquals(9 - album.pages[page].prints.size, nine.pages[page].prints.count { it == null })
        // A collage has only one page.
        val collage = Album.collage("id", prints(4))
        assertEquals(collage, collage.laidOut(0, PageLayout.named("*")!!))
        assertEquals("~4", collage.laidOut(0, PageLayout.named("~4")!!).pages.single().layout)
    }

    @Test
    fun `photos can be added, changed and taken out`() {
        val album = Album.made("id", AlbumKind.FAMILY, Paper.A4, "", "", prints(6))
        val more = List(2) { Print("more$it", 100, 100) }
        assertEquals(8, files(album.filled(1, more)).size)
        assertEquals(8, files(album.inserted(1, more)).size)
        assertEquals("more0", album.inserted(1, more).pages[2].prints.first()?.file)
        val many = album.filled(1, List(12) { Print("many$it", 100, 100) })
        assertEquals(18, files(many).distinct().size)
        val wide = album.laidOut(1, PageLayout.of(9).first())
        assertEquals(wide.pages.size, wide.filled(1, more).pages.size)
        assertEquals(files(album).drop(1), files(album.without(1, 0)))
        assertEquals(files(album).size, album.without(0, 0).let(::files).size)
        assertNull(album.without(0, 0).pages.first().prints.single())
        val last = album.pages.lastIndex
        val swapped = album.swapped(1, 0, last, 0)
        assertEquals(album.pages[1].prints[0]?.file, swapped.pages[last].prints[0]?.file)
        assertEquals(files(album).toSet(), files(swapped).toSet())
    }

    @Test
    fun `the cover stays where it is`() {
        val album = Album.made("id", AlbumKind.FAMILY, Paper.A4, "", "", prints(12))
        assertEquals(album, album.moved(1, -1))
        assertEquals(album, album.moved(0, 1))
        assertEquals(album, album.without(0))
        assertEquals(album.pages[2], album.moved(1, 1).pages[1])
        assertEquals(album.pages.size - 1, album.without(1).pages.size)
        assertEquals(files(album), files(album.moved(1, 1).arranged()))
        for (paper in Paper.entries) assertEquals(files(album), files(album.on(paper)))
    }

    @Test
    fun `the shown part of a photo stays inside of it`() {
        var print = Print("photo", 4_000, 3_000)
        for (ratio in listOf(0.4f, 1f, 2.5f)) {
            assertEquals(ratio, print.shown(ratio).let { (it[2] - it[0]) / (it[3] - it[1]) }, 0.001f)
            repeat(40) { step ->
                print = print.moved(0.3f * (step % 3 - 1), 0.2f * (step % 5 - 2), if (step % 7 == 0) 1.6f else 0.9f, ratio)
                val (left, top, right, bottom) = print.shown(ratio)
                assertTrue("$print", left >= -0.5f && top >= -0.5f && right <= 4_000.5f && bottom <= 3_000.5f)
            }
        }
        // A finger that goes to the right shows more of the left side.
        assertTrue(Print("photo", 4_000, 3_000).moved(0.1f, 0f, 1f, 1f).x < 0)
        assertEquals(0f, Print("photo", 4_000, 3_000).moved(0.1f, 0.1f, 1f, 1f).y, 0f)
    }

    @Test
    fun `albums can be kept`() {
        val album = Album.made("id", AlbumKind.LOVE, Paper.SQUARE, "عنوان", "Below", prints(7)).laidOut(1, PageLayout.of(5).last())
            .withPage(1) { it.copy(title = "Title", note = "Note", stickers = listOf(Layer("❤️", Layer.Kind.STICKER, spot = Spot(0.2f, 0.3f, 0.1f, 20f)))) }
            .withPrint(1, 0) { it?.copy(zoom = 1.5f, x = -0.5f) }.copy(back = 0xFF112233.toInt(), pattern = Pattern.TILES, isDecorated = false, round = 0.02f, changedAt = 5)
        assertEquals(album, Album.fromJson(JSONObject(album.toJson().toString())))
        assertNull(Album.fromJson(JSONObject("{}")))
        assertNull(Album.fromJson(JSONObject("""{"id":"one","pages":[{"layout":"nonsense"}]}""")))
    }

    @Test
    fun `every kind has colors and a cover`() {
        for (kind in AlbumKind.entries) {
            assertTrue("$kind", Theme.of(kind).paper != Theme.of(kind).ink)
            for (paper in Paper.entries) Cover.of(kind).slot(paper.wide, paper.high).box.let { assertTrue("$kind $paper $it", it.left >= -0.01f && it.top >= -0.01f && it.right <= paper.wide + 0.01f && it.bottom <= paper.high * 0.86f) }
        }
        assertEquals(12, AlbumKind.entries.map { Theme.of(it).run { listOf(paper, ink, accent, cover) } }.distinct().size)
    }

    @Test
    fun `a PDF says where everything in it is`() {
        val output = ByteArrayOutputStream()
        Pdf(output).use { pdf -> repeat(3) { pdf.add(ByteArray(20 + it) { 7 }, 10, 20, 210f, 297f) } }
        val text = output.toString("ISO-8859-1")
        assertTrue(text.startsWith("%PDF-1.4\n") && text.endsWith("%%EOF\n"))
        val table = text.substringAfterLast("startxref\n").substringBefore("\n").toInt()
        assertTrue(text.startsWith("xref\n0 12\n", table))
        val rows = text.substring(table).lines().drop(2).takeWhile { it.length == 19 }
        assertEquals(12, rows.size)
        rows.drop(1).forEachIndexed { index, row -> assertTrue(row, text.startsWith("${index + 1} 0 obj\n", row.take(10).toInt())) }
        assertTrue("/Count 3" in text && "/MediaBox [0 0 595.28 841.89]" in text && "/Length 22 >>" in text)
    }
}
