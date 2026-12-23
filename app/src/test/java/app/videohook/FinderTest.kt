package app.videohook

import app.videohook.engine.Failure
import app.videohook.engine.Listing
import app.videohook.engine.MediaInfo
import app.videohook.engine.Streams
import com.yausername.youtubedl_android.YoutubeDLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinderTest {
    private val asked = mutableListOf<String>()
    private val results = listOf(MediaInfo("https://youtu.be/1", "One"), MediaInfo("https://youtu.be/2", "Two"))
    private val slow = CompletableDeferred<Unit>()

    private val finder = Finder(
        CoroutineScope(Job() + Dispatchers.Unconfined),
        look = { url ->
            asked += url
            if ("slow" in url) slow.await()
            if ("private" in url) throw YoutubeDLException("ERROR: [x] 1: This post is private")
            MediaInfo(url, "Title of $url")
        },
        search = { words ->
            asked += words
            results
        },
        list = { url ->
            asked += url
            Listing("Sea", results, 5)
        },
    )

    @Test
    fun `a playlist shows all of its videos, but a video in one only shows itself`() {
        finder.type("https://www.youtube.com/playlist?list=PLabc")
        finder.go()
        val listed = finder.find.value as Find.Listed
        assertEquals(5, listed.listing.count)
        finder.open(results[0])
        assertTrue(finder.back())
        assertEquals(listed, finder.find.value)

        val inside = "https://www.youtube.com/watch?v=aaaaaaaaaa1&list=PLabc"
        finder.type(inside)
        finder.go()
        assertEquals(inside, (finder.find.value as Find.Found).info.url)
        finder.openPlaylist("https://www.youtube.com/playlist?list=PLabc")
        assertTrue(finder.find.value is Find.Listed)
    }

    @Test
    fun `a link shows its video, words show results`() {
        finder.type("شوف https://youtu.be/9")
        finder.go()
        assertEquals("https://youtu.be/9", (finder.find.value as Find.Found).info.url)
        finder.type("أغاني هادئة")
        assertEquals(Find.Nothing, finder.find.value)
        finder.go()
        assertEquals(Find.Results(results), finder.find.value)
        assertEquals(listOf("https://youtu.be/9", "أغاني هادئة"), asked)
    }

    @Test
    fun `going back leads from a video to the results, then to an empty field`() {
        finder.type("sea")
        finder.go()
        finder.open(results[1])
        assertEquals("https://youtu.be/2", (finder.find.value as Find.Found).info.url)
        assertTrue(finder.back())
        assertEquals(Find.Results(results), finder.find.value)
        assertTrue(finder.back())
        assertEquals("", finder.text.value)
        assertEquals(Find.Nothing, finder.find.value)
        assertFalse(finder.back())
    }

    @Test
    fun `an answer that comes after the text changed is dropped`() {
        finder.type("https://slow.example/1")
        finder.go()
        assertEquals(Find.Looking, finder.find.value)
        finder.type("")
        slow.complete(Unit)
        assertEquals(Find.Nothing, finder.find.value)
    }

    @Test
    fun `says why a link can't be shown`() {
        finder.type("https://private.example/1")
        finder.go()
        assertEquals(Failure.LOGIN, (finder.find.value as Find.Failed).failure)
    }

    @Test
    fun `remembers a link for an hour, unless told to forget it`() = runBlocking {
        var time = 0L
        var looks = 0
        val streams = Streams(this, now = { time }) { url -> MediaInfo(url, "${++looks}") }
        assertEquals("1", streams.find("a").title)
        time = 3_600_000
        assertEquals("1", streams.find("a").title)
        time = 3_600_001
        assertEquals("2", streams.find("a").title)
        streams.forget("a")
        assertEquals("3", streams.find("a").title)
    }

    @Test
    fun `the player joins the look that the share window began`() = runBlocking {
        var looks = 0
        val answer = CompletableDeferred<MediaInfo>()
        val streams = Streams(this, handover = 200) { looks++; answer.await() }
        val window = launch { streams.find("a") }
        yield()
        window.cancelAndJoin()
        val player = async { streams.find("a") }
        delay(400)
        answer.complete(MediaInfo("a", "Found"))
        assertEquals("Found", player.await().title)
        assertEquals(1, looks)
    }

    @Test
    fun `a look that nobody waits for is stopped, and the next one starts anew`() = runBlocking {
        val stopped = mutableListOf<Int>()
        var looks = 0
        val streams = Streams(this, handover = 50) {
            val number = ++looks
            try {
                if (number == 1) awaitCancellation() else MediaInfo("a", "$number")
            } catch (e: CancellationException) {
                stopped += number
                throw e
            }
        }
        val window = launch { streams.find("a") }
        yield()
        window.cancelAndJoin()
        delay(200)
        assertEquals(listOf(1), stopped)
        assertEquals("2", streams.find("a").title)
    }

    @Test
    fun `a failed look is not remembered`() = runBlocking {
        var looks = 0
        val streams = Streams(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)) {
            if (++looks == 1) throw YoutubeDLException("ERROR: no") else MediaInfo("a", "Found")
        }
        assertTrue(runCatching { streams.find("a") }.exceptionOrNull() is YoutubeDLException)
        assertEquals("Found", streams.find("a").title)
    }
}
