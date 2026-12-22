package app.videohook.engine

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Remembers what is at each link for a while. Looking takes a phone several seconds, and the
 * preview, the share window and the player all ask about the same link, even at the same time.
 */
class Streams(
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
    private val handover: Long = HANDOVER_MS,
    private val look: suspend (url: String) -> MediaInfo,
) {
    private class Entry(val info: MediaInfo, val at: Long)
    private class Search(val result: Deferred<MediaInfo>, var waiting: Int = 0)

    private val known = ConcurrentHashMap<String, Entry>()
    private val searches = HashMap<String, Search>()

    suspend fun find(url: String): MediaInfo {
        known[url]?.takeIf { now() - it.at in 0..KEEP_MS }?.let { return it.info }
        val search = synchronized(searches) { searches.getOrPut(url) { Search(start(url)) }.also { it.waiting++ } }
        try {
            return search.result.await()
        } finally {
            val abandoned = synchronized(searches) { --search.waiting == 0 } && search.result.isActive
            if (abandoned) scope.launch { stopUnlessWanted(url, search) }
        }
    }

    // Lazy, so that it is in the list before it can end.
    private fun start(url: String) = scope.async(start = CoroutineStart.LAZY) {
        try {
            look(url).also { known[url] = Entry(it, now()) }
        } finally {
            // Another one can have taken its place if this one was stopped.
            synchronized(searches) { if (searches[url]?.result === coroutineContext[Job]) searches.remove(url) }
        }
    }

    /** The share window closes when the player opens, which asks for the same link a moment later. */
    private suspend fun stopUnlessWanted(url: String, search: Search) {
        delay(handover)
        synchronized(searches) {
            if (search.waiting > 0 || searches[url] !== search) return
            searches.remove(url)
        }
        search.result.cancel()
    }

    /** For when the site no longer accepts the addresses it gave. */
    fun forget(url: String) {
        known.remove(url)
    }

    private companion object {
        // Sites let the addresses expire. YouTube's last about six hours, others less.
        val KEEP_MS = TimeUnit.HOURS.toMillis(1)

        const val HANDOVER_MS = 5_000L
    }
}
