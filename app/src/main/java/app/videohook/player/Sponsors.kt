package app.videohook.player

import app.videohook.data.Web
import org.json.JSONArray

/** A part of a video, in milliseconds. */
data class Part(val fromMs: Long, val toMs: Long)

/**
 * Knows where the ads are that people put into their own videos. That comes from the people who
 * watch them, through SponsorBlock (sponsor.ajay.app). It only gets the first four characters of a
 * hash, which hundreds of videos share.
 */
class Sponsors(private val read: suspend (address: String) -> String = Web::text) {
    suspend fun of(videoId: String): List<Part> = try {
        parse(read("https://sponsor.ajay.app/api/skipSegments/${Web.hash(videoId).take(4)}?categories=%5B%22sponsor%22%2C%22selfpromo%22%5D"), videoId)
    } catch (e: Web.Refused) {
        // Nobody marked anything in any of those videos.
        if (e.code == 404) emptyList() else throw e
    }

    companion object {
        private const val SHORTEST_MS = 1_000L

        /** The answer is about every video whose hash starts the same. Parts that touch become one. */
        fun parse(answer: String, videoId: String): List<Part> {
            val videos = JSONArray(answer)
            val video = (0 until videos.length()).map(videos::getJSONObject).firstOrNull { it.optString("videoID") == videoId } ?: return emptyList()
            val segments = video.optJSONArray("segments") ?: return emptyList()
            val parts = (0 until segments.length()).map(segments::getJSONObject).filter { it.optString("actionType", "skip") == "skip" }.mapNotNull { segment ->
                val times = segment.optJSONArray("segment") ?: return@mapNotNull null
                Part((times.optDouble(0, 0.0) * 1000).toLong(), (times.optDouble(1, 0.0) * 1000).toLong())
            }
            return parts.filter { it.toMs - it.fromMs >= SHORTEST_MS }.sortedBy { it.fromMs }.fold(emptyList()) { joined, part ->
                val last = joined.lastOrNull()
                if (last != null && part.fromMs <= last.toMs + SHORTEST_MS) joined.dropLast(1) + Part(last.fromMs, maxOf(last.toMs, part.toMs)) else joined + part
            }
        }
    }
}
