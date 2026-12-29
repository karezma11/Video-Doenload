package app.videohook

import app.videohook.data.Paragraph
import app.videohook.data.Recording
import app.videohook.data.Song
import app.videohook.data.Transcript
import app.videohook.data.Transcripts
import app.videohook.data.corrected
import app.videohook.data.paragraphs
import app.videohook.data.quotes
import app.videohook.player.Track
import app.videohook.speech.Heard
import app.videohook.speech.Scribe
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class NotesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Job() + Dispatchers.Unconfined)
    private val recordings = List(4) { Song(it + 1L, "Message ${it + 1}", "WhatsApp", seconds = 30, recording = Recording.WHATSAPP) }
    private val tracks = recordings.map { it.track }

    @After
    fun end() = scope.cancel()

    /** Each word takes half a second, and a number instead of a word is a pause. */
    private fun spoken(text: String): List<Heard> {
        var at = 0L
        return text.split(' ').mapNotNull { part ->
            val pause = part.toLongOrNull()
            at += pause ?: 500
            if (pause == null) Heard(part, at - 500, at) else null
        }
    }

    private fun texts(vararg said: Pair<Int, String>) = said.associate { (index, text) -> recordings[index].address to Transcript(tracks[index], spoken(text)) }

    private fun words(count: Int) = List(count) { "w" }.joinToString(" ")

    private fun List<Paragraph>.shape() = map { it.words.size }

    @Test
    fun `texts are kept, and go with their recordings`() = runBlocking {
        val place = File(folder.root, "texts")
        val texts = Transcripts(place, scope)
        assertEquals(emptyMap<String, Transcript>(), withTimeout(5_000) { texts.ready() })
        val first = Transcript(tracks[0], spoken("أهلًا 700 وسهلًا"))
        val silent = Transcript(tracks[1], emptyList())
        texts.keep(first)
        texts.keep(silent)
        texts.keep(Transcript(tracks[2], spoken("gone")))
        texts.keep(first.corrected(mapOf(0 to "أهلًا وسهلًا بكم")))
        texts.correct { track -> track.takeUnless { it.address == tracks[2].address } }
        scope.coroutineContext.job.children.toList().joinAll()
        assertEquals(2, place.list()!!.size)

        val again = withTimeout(5_000) { Transcripts(place, scope).ready() }
        assertEquals(texts.all.value, again)
        assertEquals("أهلًا وسهلًا بكم", again.getValue(tracks[0].address).words.joinToString(" ") { it.text })
        assertTrue(again.getValue(tracks[0].address).edited)
        assertEquals(silent, again[tracks[1].address])
    }

    @Test
    fun `a damaged file doesn't take the others with it`() = runBlocking {
        val place = folder.newFolder()
        val texts = Transcripts(place, scope).also { it.ready() }
        tracks.take(3).forEach { texts.keep(Transcript(it, spoken("one two"))) }
        scope.coroutineContext.job.children.toList().joinAll()
        val files = place.listFiles()!!
        files[0].writeText("{\"track\"")
        files[1].writeText(files[1].readText().replace("0 500 ", "0 "))
        assertEquals(1, Transcripts(place, scope).ready().size)
    }

    @Test
    fun `what was heard as one word can be several`() {
        assertEquals(listOf(Heard("in", 0, 300), Heard("sha", 300, 600), Heard("allah", 600, 900), Heard("yes", 900, 1_000)), Transcript.of(tracks[0], listOf(Heard("in sha allah", 0, 900), Heard(" yes", 900, 1_000), Heard(" ", 1_000, 1_100))).words)
    }

    @Test
    fun `paragraphs end at pauses, but not at each one`() {
        assertEquals(emptyList<Paragraph>(), emptyList<Heard>().paragraphs())
        // Too short to stand alone, unless there was silence.
        assertEquals(listOf(4), spoken("a b 1000 c d").paragraphs().shape())
        assertEquals(listOf(2, 2), spoken("a b 3500 c d").paragraphs().shape())
        assertEquals(listOf(12, 3), spoken("${words(12)} 1000 a b c").paragraphs().shape())
        assertEquals(listOf(15), spoken("${words(12)} 400 a b c").paragraphs().shape())
        // Someone who speaks for long without one.
        assertEquals(listOf(45, 2), spoken("${words(44)} نعم؟ ثم قال").paragraphs().shape())
        assertEquals(listOf(80, 20), spoken(words(100)).paragraphs().shape())
        val second = spoken("${words(12)} 1000 a b c").paragraphs()[1]
        assertEquals("a b c" to 7_000L, second.text to second.fromMs)
    }

    @Test
    fun `words that were changed keep the times`() {
        val old = spoken("one two three four")
        assertEquals(old, old.corrected("one  two three\nfour"))
        assertEquals(old.map { if (it.text == "two") it.copy(text = "too") else it }, old.corrected("one too three four"))
        assertEquals(listOf(old[0], Heard("2", 500, 1_000), Heard("and", 1_000, 1_500), old[3]), old.corrected("one 2 and four"))
        assertEquals(listOf(old[0], Heard("a", 500, 1_000), Heard("b", 1_000, 1_500), Heard("c", 1_500, 2_000)), old.corrected("one a b c"))
        assertEquals(listOf(old[0], Heard("x", 500, 625), Heard("y", 625, 750), Heard("z", 750, 875), Heard("w", 875, 1_000)) + old.drop(2), old.corrected("one x y z w three four"))
        assertEquals(old.take(2) + Heard("and", 1_000, 1_000) + old.drop(2), old.corrected("one two and three four"))
        assertEquals(old + Heard("five", 2_000, 2_000), old.corrected("one two three four five"))
        assertEquals(listOf(old[0], old[3]), old.corrected("one four"))
        assertEquals(emptyList<Heard>(), old.corrected(" "))
        // The same word twice is not the first and the last at once.
        assertEquals(listOf(old[0]), listOf(old[0], old[0].copy(fromMs = 500, toMs = 1_000)).corrected("one"))
    }

    @Test
    fun `a text can be corrected in one paragraph`() {
        val text = Transcript(tracks[0], spoken("a b 3500 c d 3500 e f"))
        val changed = text.corrected(mapOf(1 to "c D", 2 to ""))
        assertEquals(listOf("a b", "c D"), changed.words.paragraphs().map { it.text })
        assertTrue(changed.edited)
        assertFalse(text.edited)
    }

    @Test
    fun `a search finds what was said, however it is spelled`() {
        val texts = texts(
            0 to "السلام عليكم يا أحمد موعد الطبيبة يوم الأحد القادم إن شاء الله",
            1 to "الـــطبيب قال إنَّ المستشفى قريبة",
            2 to "لا شيء",
        )
        fun found(words: String) = recordings.quotes(words, texts)
        assertEquals(setOf(1L, 2L), found("الطبيب").keys)
        val quote = found("طبيبه يوم الاحد").getValue(1)
        assertEquals("…يا أحمد موعد الطبيبة يوم الأحد القادم إن شاء الله", quote.text)
        assertEquals(listOf("الطبيبة", "يوم", "الأحد"), quote.marks.map(quote.text::substring))
        // Half a second before the word.
        assertEquals(5 * 500L - 500, quote.atMs)
        assertEquals(setOf(2L), found("المستشفي قريبه").keys)
        // The words can be far from each other, but all of them have to be there.
        assertEquals(setOf(1L), found("القادم السلام").keys)
        assertEquals(emptySet<Long>(), found("القادم المستشفى").keys)
        assertEquals(emptyMap<Long, Any>(), found("  "))
    }

    @Test
    fun `a search can find some words in the name and the others in the text`() {
        val texts = texts(0 to "see you on sunday", 1 to "message me on sunday")
        assertEquals(setOf(1L), recordings.quotes("message 1 sunday", texts).keys)
        // The name is enough.
        assertEquals(emptySet<Long>(), recordings.quotes("message", texts).keys)
        val long = Transcript(tracks[0], spoken((1..40).joinToString(" ") { "word$it" }))
        val quote = recordings.quotes("word20", mapOf(recordings[0].address to long)).getValue(1)
        assertTrue(quote.text, quote.text.startsWith("…word17 ") && quote.text.endsWith(" word33…"))
        assertEquals(9_000L, quote.atMs)
    }

    /** Hears what the test tells it to. */
    private inner class Desk(start: Scribe.Model = Scribe.Model.Ready) {
        val model = MutableStateFlow(start)
        val texts = Transcripts(folder.newFolder(), scope).also { runBlocking { it.ready() } }
        val asked = CopyOnWriteArrayList<Pair<String, CompletableDeferred<List<Heard>>>>()
        var progress: (Float) -> Unit = {}
        var starts = 0
        val writer = NoteWriter(texts, model, scope, write = { address, onProgress ->
            progress = onProgress
            CompletableDeferred<List<Heard>>().also { asked += address to it }.await()
        }, onStart = { starts++ })
        val state get() = writer.state.value

        fun answer(text: String) = asked.last().second.complete(spoken(text))

        /** Making a text takes a moment on another thread, where the next one is asked for. */
        fun until(done: (Writing) -> Boolean): Writing = runBlocking {
            withTimeout(5_000) {
                while (!done(state) || state.now != null && asked.last().first != state.now?.address) delay(5)
                state
            }
        }
    }

    @Test
    fun `recordings are written down one after the other`() {
        val desk = Desk()
        desk.writer.write(tracks.take(3))
        assertEquals(Writing(active = true, now = tracks[0], waiting = tracks.subList(1, 3)), desk.state)
        assertEquals(listOf(0, 1, 2, null), tracks.map { desk.state.before(it.address) })
        desk.progress(0.4271f)
        assertEquals(0.42f, desk.state.done)
        // Asked for once more.
        desk.writer.write(tracks.take(3))
        assertEquals(3, desk.state.left)
        // Someone waits for this one.
        desk.writer.write(listOf(tracks[3]))
        assertEquals(listOf(0, 2, 3, 1), tracks.map { desk.state.before(it.address) })
        desk.answer("hello there")
        assertEquals(0f, desk.until { it.now == tracks[3] }.done)
        assertEquals("hello there", desk.texts.all.value!!.getValue(tracks[0].address).words.joinToString(" ") { it.text })
        desk.answer("")
        desk.until { it.now == tracks[1] }
        desk.answer("a")
        desk.until { it.now == tracks[2] }
        desk.answer("b")
        val end = desk.until { !it.active }
        assertEquals(Writing(written = 4), end.copy(done = 0f))
        assertEquals(4, desk.texts.all.value!!.size)
        assertEquals(1, desk.starts)
        desk.writer.write(listOf(tracks[0]))
        assertEquals(2, desk.starts)
        assertEquals(0, desk.state.written)
    }

    @Test
    fun `one that can't be read doesn't stop the others`() {
        val desk = Desk()
        desk.writer.write(tracks.take(2))
        desk.asked[0].second.completeExceptionally(IOException("Broken"))
        assertEquals(setOf(tracks[0].address), desk.until { it.now == tracks[1] }.failed)
        desk.asked[1].second.completeExceptionally(IllegalStateException("Broken decoder"))
        assertEquals(2, desk.until { !it.active }.failed.size)
        desk.writer.write(listOf(tracks[0]))
        assertEquals(setOf(tracks[1].address), desk.state.failed)
        assertEquals(tracks[0], desk.state.now)
    }

    @Test
    fun `one of them can be stopped, or all`() {
        val desk = Desk()
        desk.writer.write(tracks)
        desk.writer.stop(tracks[2])
        assertEquals(listOf(tracks[1], tracks[3]), desk.state.waiting)
        desk.writer.stop(tracks[0])
        assertEquals(listOf(tracks[3]), desk.until { it.now == tracks[1] }.waiting)
        // A recording that is gone.
        desk.writer.correct { track -> track.takeUnless { it.address == tracks[1].address } }
        assertEquals(tracks[3], desk.until { it.now == tracks[3] }.now)
        desk.writer.stop()
        assertEquals(Writing(), desk.until { !it.active })
        assertEquals(emptyMap<String, Transcript>(), desk.texts.all.value)
    }

    @Test
    fun `what was asked for waits until the model is there`() {
        val desk = Desk(Scribe.Model.Missing)
        desk.writer.write(tracks.take(2))
        assertFalse(desk.state.active)
        assertEquals(0, desk.starts)
        desk.model.value = Scribe.Model.Coming(0.2f)
        assertTrue(desk.state.active)
        assertNull(desk.state.now)
        assertEquals(1, desk.starts)
        desk.model.value = Scribe.Model.Coming(0.7f)
        desk.model.value = Scribe.Model.Failed
        assertFalse(desk.state.active)
        assertEquals(2, desk.state.left)
        // Tried again.
        desk.model.value = Scribe.Model.Coming(0f)
        desk.model.value = Scribe.Model.Ready
        assertEquals(tracks[0], desk.state.now)
        assertEquals(2, desk.starts)

        val other = Desk(Scribe.Model.Missing)
        other.writer.write(tracks)
        other.writer.stop()
        other.model.value = Scribe.Model.Ready
        assertEquals(Writing(), other.state)
        assertEquals(0, other.starts)
        assertTrue(other.asked.isEmpty())
        // The next time works as before.
        other.writer.write(listOf<Track>(tracks[1]))
        assertEquals(tracks[1], other.state.now)
    }
}
