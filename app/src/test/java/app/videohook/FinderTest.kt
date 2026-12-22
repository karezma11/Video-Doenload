package app.videohook

import app.videohook.engine.Failure
import app.videohook.engine.MediaInfo
import app.videohook.engine.Streams
import com.yausername.youtubedl_android.YoutubeDLException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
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
    )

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
        val streams = Streams(now = { time }) { url -> MediaInfo(url, "${++looks}") }
        assertEquals("1", streams.find("a").title)
        time = 3_600_000
        assertEquals("1", streams.find("a").title)
        time = 3_600_001
        assertEquals("2", streams.find("a").title)
        streams.forget("a")
        assertEquals("3", streams.find("a").title)
    }
}
