package app.videohook.engine

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Remembers what is at each link for a while. Looking takes a phone several seconds, and the
 * preview, the share window and the player all ask about the same link.
 */
class Streams(
    private val now: () -> Long = System::currentTimeMillis,
    private val look: suspend (url: String) -> MediaInfo,
) {
    private class Entry(val info: MediaInfo, val at: Long)

    private val known = ConcurrentHashMap<String, Entry>()

    suspend fun find(url: String): MediaInfo {
        known[url]?.takeIf { now() - it.at in 0..KEEP_MS }?.let { return it.info }
        return look(url).also { known[url] = Entry(it, now()) }
    }

    /** For when the site no longer accepts the addresses it gave. */
    fun forget(url: String) {
        known.remove(url)
    }

    private companion object {
        // Sites let the addresses expire. YouTube's last about six hours, others less.
        val KEEP_MS = TimeUnit.HOURS.toMillis(1)
    }
}
