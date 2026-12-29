package app.videohook.data

import app.videohook.player.Track
import org.json.JSONException
import org.json.JSONObject

/** Playlists, favorites, play counts and the texts of recordings in one file, to keep somewhere else or take to another phone. */
data class Backup(
    val playlists: List<Playlist>,
    val counts: List<Played>,
    /** Songs of the playlists that this phone doesn't have. */
    val missing: Int = 0,
    val texts: List<Transcript> = emptyList(),
) {
    /** [pageOf] tells where a downloaded file came from, which still works when the file is gone. */
    fun save(now: Long, pageOf: (Track) -> String?): String {
        fun JSONObject.withPage(track: Track) = apply { if (!track.stream) putOpt("page", pageOf(track)) }
        return JSONObject()
            .put("app", APP).put("version", 1).put("at", now)
            .put("playlists", playlists.toJsonArray { list -> list.toJson().put("tracks", list.tracks.toJsonArray { it.toJson().withPage(it) }) })
            .put("counts", counts.toJsonArray { it.toJson().withPage(it.track) })
            .put("texts", texts.toJsonArray(Transcript::toJson))
            .toString(1)
    }

    /**
     * Adds everything to what is there, and takes nothing away. Tells how many songs came into the
     * playlists.
     */
    fun restore(playlists: Playlists, counts: PlayCounts, texts: Transcripts): Int {
        val before = playlists.all.value.sumOf { it.tracks.size }
        for (list in this.playlists) {
            val same = playlists[list.id] ?: playlists.all.value.firstOrNull { it.id != Playlists.FAVORITES && it.name == list.name }
            if (same == null) playlists.create(list.name, list.tracks) else playlists.add(same.id, list.tracks)
        }
        counts.restore(this.counts)
        texts.restore(this.texts)
        return playlists.all.value.sumOf { it.tracks.size } - before
    }

    companion object {
        private const val APP = "video-hook"

        /**
         * Null when [text] is something else. Songs have other numbers on another phone, so [here]
         * looks for each one, and gives null for those that aren't there.
         */
        fun read(text: String, here: (Track) -> Track?): Backup? {
            val json = try {
                JSONObject(text)
            } catch (_: JSONException) {
                return null
            }
            if (json.optString("app") != APP) return null

            fun track(from: JSONObject): Track? {
                val track = Track.fromJson(from) ?: return null
                if (track.stream) return track
                here(track)?.let { return it }
                // Something from a site can still be played from there. Any other address could be another song by now.
                val page = from.text("page") ?: return null
                return track.copy(id = page, address = page, stream = true, picture = null)
            }
            val lists = json.optJSONArray("playlists").mapObjects { it }.filter { it.text("id") != null }
            val playlists = lists.map { Playlist(it.optString("id"), it.optString("name"), it.optJSONArray("tracks").mapObjects(::track)) }
            return Backup(
                playlists,
                json.optJSONArray("counts").mapObjects { from ->
                    track(from)?.let { Played(it, from.optInt("times", 1), from.optLong("lastAt")) }
                },
                missing = lists.sumOf { it.optJSONArray("tracks")?.length() ?: 0 } - playlists.sumOf { it.tracks.size },
                texts = json.optJSONArray("texts").mapObjects(Transcript::fromJson).mapNotNull { text -> here(text.track)?.let { text.copy(track = it) } },
            )
        }

        /** The song on this phone that [track] stands for: the same one, or one with the same names and length. */
        fun find(track: Track, songs: List<Song>): Track? {
            fun isSame(song: Song) = plain(song.title) == plain(track.title) && plain(song.artist.orEmpty()) == plain(track.author)
            // The title of a recording is made up here, and can change.
            fun isSameRecording(song: Song) = song.recording != null && track.isRecording && song.seconds == track.seconds
            songs.firstOrNull { it.address == track.address && (isSame(it) || isSameRecording(it)) }?.let { return it.track }
            return songs.firstOrNull { isSame(it) && kotlin.math.abs(it.seconds - (track.seconds ?: it.seconds)) <= 2 }?.track
        }
    }
}
