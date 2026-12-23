package app.videohook

import app.videohook.data.Song
import app.videohook.engine.MediaInfo
import app.videohook.engine.Turns
import app.videohook.player.Track
import java.io.File
import java.io.IOException
import kotlin.random.Random
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SuggestionsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun id(name: String) = name.padEnd(11, '_')
    private fun address(name: String) = "https://www.youtube.com/watch?v=${id(name)}"
    private fun video(name: String) = Track(address(name), address(name), true, name, "Channel")
    private fun info(name: String, seconds: Int? = 200, live: Boolean = false) = MediaInfo(address(name), name, seconds, author = "Channel", live = live)

    private val asked = mutableListOf<String>()
    private var played = emptyList<Track>()
    private var liked = emptyList<Track>()
    private var time = 1_000_000_000L
    private var online = true

    private fun answer(question: String): List<MediaInfo> {
        asked += question
        if (!online) throw IOException("offline")
        return listOf(info(question.trim('_')), info("${question.take(6)}_1"), info("${question.take(6)}_2"), info("${question.take(6)}_3"), info("live", live = true), info("long", 90_000), info("short", null))
    }

    private fun suggestions(scope: CoroutineScope) = Suggestions(
        File(folder.root, "s.json"), scope, related = ::answer, search = ::answer,
        words = { reason, about -> listOfNotNull(reason.name, about).joinToString(" ") },
        played = { played }, liked = { liked }, clock = { time }, random = Random(3),
    )

    private fun <T> with(action: (Suggestions) -> T): T = runBlocking {
        val scope = CoroutineScope(Job() + Dispatchers.Unconfined)
        action(suggestions(scope)).also { scope.coroutineContext.job.children.forEach { it.join() } }
    }

    @Test
    fun `a new person gets something for everyone, which is kept for hours`() {
        with { it.refresh() }
        assertEquals(listOf("NEW", "CALM", "CLASSIC"), asked)
        with {
            assertEquals(listOf(Reason.NEW, Reason.CALM, Reason.CLASSIC), it.state.value.shelves.map { shelf -> shelf.reason })
            it.refresh()
            assertEquals(3, asked.size)
            time += 7 * 3_600_000
            it.refresh()
            assertEquals(6, asked.size)
            it.refresh(always = true)
            assertEquals(9, asked.size)
        }
    }

    @Test
    fun `they follow what was played and liked`() {
        with { it.refresh() }
        asked.clear()
        val song = Song(1, "S", "فرقة النهر").track
        played = listOf(song, video("last"), video("before"), song.copy(id = "2", address = song.address + "2"))
        liked = listOf(video("last"), video("liked"))
        with {
            // Kept ones that don't know the person yet are no reason to wait.
            it.refresh()
            assertEquals(listOf(id("last"), id("liked"), "ARTIST فرقة النهر", "NEW"), asked)
            val shelves = it.state.value.shelves
            assertEquals(listOf(Reason.SONG to "last", Reason.SONG to "liked", Reason.ARTIST to "فرقة النهر", Reason.NEW to null), shelves.map { s -> s.reason to s.about })
            // Not the song itself, and nothing live, endless or without a length.
            assertEquals(3, shelves[0].tracks.size)
            assertTrue(shelves.flatMap { s -> s.tracks }.none { t -> t.title in listOf("last", "live", "long", "short") })
        }
        with {
            it.refresh()
            assertEquals(4, asked.size)
        }
    }

    @Test
    fun `without a connection the old ones stay, and there is a word about it`() {
        online = false
        with {
            it.refresh()
            assertEquals(Suggestions.State(failed = true), it.state.value)
            online = true
            it.refresh()
            assertEquals(3, it.state.value.shelves.size)
            val before = it.state.value.shelves
            online = false
            it.refresh(always = true)
            assertEquals(Suggestions.State(before, failed = true), it.state.value)
        }
    }

    @Test
    fun `what a person waits for goes first`() = runBlocking {
        val turns = Turns()
        val events = mutableListOf<String>()
        val hold = CompletableDeferred<Unit>()
        var tries = 0
        val quiet = async {
            turns.quietly {
                if (++tries == 1) try { awaitCancellation() } finally { events += "stopped" }
                events += "again"
                "done"
            }
        }
        yield()
        yield()
        val urgent = launch { turns.urgently { events += "urgent"; hold.await(); events += "answered" } }
        repeat(10) { yield() }
        assertEquals(listOf("urgent", "stopped"), events)
        hold.complete(Unit)
        assertEquals("done", quiet.await())
        urgent.join()
        assertEquals(listOf("urgent", "stopped", "answered", "again"), events)
    }

    @Test
    fun `quiet questions fail and stop like any other`() = runBlocking {
        val turns = Turns()
        val failed = runCatching { turns.quietly { throw IOException("offline") } }
        assertEquals("offline", failed.exceptionOrNull()?.message)
        var ended = false
        val job = launch { turns.quietly { try { awaitCancellation() } finally { ended = true } } }
        yield()
        yield()
        yield()
        job.cancelAndJoin()
        assertTrue(ended)
        assertFalse(job.isActive)
    }
}
