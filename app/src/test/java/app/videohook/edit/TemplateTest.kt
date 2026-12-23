package app.videohook.edit

import app.videohook.R
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateTest {
    private fun photos(count: Int) = Project("p", clips = List(count) { Clip.photo("photo:$it") })

    @Test
    fun `every template takes one clip, its best number of them, and far more`() {
        for (template in Template.entries) for (count in listOf(1, template.best.first, template.best.last, 40)) {
            val made = template.on(photos(count)) { "words" }
            assertEquals("$template with $count", count, made.clips.size)
            assertEquals("$template begins with a transition", Cut.NONE, made.clips.first().cut)
            assertTrue("$template with $count is ${made.lengthMs} ms", made.lengthMs >= count * Clip.SHORTEST_MS)
            assertTrue("$template with $count shows words when there is no clip", made.words.none { made.time(it).isEmpty() })
            assertEquals(template.name, made.template)
        }
    }

    @Test
    fun `one long video fills the slots with different moments`() {
        for (template in Template.entries) {
            val made = template.on(Project("p", clips = listOf(Clip.video("video:", 120_000)))) { "words" }
            assertEquals("$template", template.best.first, made.clips.size)
            assertEquals("$template", made.clips.size, made.clips.map { it.fromMs }.distinct().size)
            assertTrue("$template goes past the end", made.clips.all { it.fromMs + it.takeMs <= it.lengthMs })
        }
    }

    @Test
    fun `another template starts from the same video again`() {
        val first = Template.named("VELOCITY")!!.on(Project("p", clips = listOf(Clip.video("video:", 60_000)))) { "words" }
        val second = Template.named("QUOTE")!!.on(first) { "words" }
        assertEquals(Template.named("QUOTE")!!.on(Project("p", clips = listOf(Clip.video("video:", 60_000)))) { "words" }.clips, second.clips)
        val plain = second.plain()
        assertEquals(1, plain.clips.size)
        assertEquals(Look.NONE, plain.look)
        assertTrue(plain.words.isEmpty())
    }

    @Test
    fun `clips change on the beats of a song`() {
        val song = Song("song:", "Song", 60_000, beats = List(120) { it * 500L })
        val made = Template.entries.first { it.onBeat }.on(photos(8).copy(song = song)) { "words" }
        assertTrue(made.starts.toString(), made.starts.all { it % 500 == 0L })
    }

    @Test
    fun `words that count go up or down with the clips`() {
        val made = Template.named("TOP")!!.on(photos(3)) { if (it == R.string.w_top_number) "%d" else "Name" }
        assertEquals(listOf("3", "2", "1"), made.words.filter { it.clip != null && it.text.all(Char::isDigit) }.map { it.text })
    }

    @Test
    fun `there are more than two hundred and forty templates, each with a name of its own and in every kind`() {
        assertTrue("${Template.entries.size}", Template.entries.size > 240)
        assertEquals(Template.entries.size, Template.entries.map { it.name }.distinct().size)
        for (kind in Kind.entries) assertTrue("$kind", Template.entries.count { it.kind == kind } >= 10)
        for (template in Template.entries) assertEquals(template, Template.named(template.name))
    }

    @Test
    fun `no two templates do the same`() {
        val made = Template.entries.groupBy { it.on(photos(it.best.first)) { "words" }.copy(template = null) }
        assertTrue(made.values.filter { it.size > 1 }.toString(), made.values.none { it.size > 1 })
    }

    @Test
    fun `every template has a picture that moves and one that stands still`() {
        val folder = File("src/main/assets/templates")
        val wanted = Template.entries.flatMap { listOf("${it.name.lowercase()}.webp", "${it.name.lowercase()}_still.webp") }.toSet()
        val found = folder.list().orEmpty().toSet()
        assertEquals("without a picture", emptySet<String>(), wanted - found)
        assertEquals("without a template", emptySet<String>(), found - wanted)
        // Everyone downloads these with each update.
        assertTrue(folder.walk().sumOf { it.length() } < 16_000_000)
    }

    @Test
    fun `words that belong to a part of the video leave when it ends before them`() {
        val late = Template.entries.filter { template -> template.lines.any { it.during is During.At } }
        assertTrue(late.isNotEmpty())
        for (template in late) {
            val made = template.on(photos(template.best.last)) { "words" }
            assertTrue("$template", made.words.all { made.time(it).last <= made.lengthMs })
        }
    }

    @Test
    fun `the next year is written into the words that name it`() {
        val made = Template.entries.map { it.on(photos(it.best.first)) { "%y" } }.flatMap { it.words }
        assertTrue(made.isNotEmpty())
        assertTrue(made.none { "%y" in it.text })
        assertTrue(made.map { it.text }.distinct().toString(), made.all { it.text.toInt() in 2026..2100 })
    }
}
