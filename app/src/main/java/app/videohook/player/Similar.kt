package app.videohook.player

import app.videohook.data.PhoneSongs
import app.videohook.engine.Links
import app.videohook.engine.MediaInfo

/** Finds what to go on with after a song or video. */
class Similar(
    private val related: suspend (videoId: String) -> List<MediaInfo>,
    private val search: suspend (words: String) -> List<MediaInfo>,
    /** The page a saved file was downloaded from. */
    private val source: (Track) -> String?,
) {
    /** Whether YouTube can be asked at all. For other sites there is nobody to ask. */
    fun has(track: Track) = videoId(track) != null || PhoneSongs.isSong(track.address) && !track.isRecording

    /** Leaves out the [known] ones, by [Track.key]. */
    suspend fun to(track: Track, known: Set<String>): List<Track> {
        // A song on the phone is on YouTube too, most of the time under the same name.
        val video = videoId(track) ?: search("${track.title} ${track.author}".trim()).firstNotNullOfOrNull { Links.videoId(it.url) } ?: return emptyList()
        return related(video).filter { !it.live && (it.seconds ?: 0) in 1..LONGEST_SECONDS }.map(Track::of)
            .filter { it.key != video && it.key !in known }.distinctBy { it.key }.take(MOST)
    }

    fun videoId(track: Track): String? = (if (track.stream) track.address else source(track))?.let(Links::videoId)

    private companion object {
        const val MOST = 10
        const val LONGEST_SECONDS = 60 * 60
    }
}
