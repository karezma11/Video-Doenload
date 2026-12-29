package app.videohook.data

import app.videohook.player.Track
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** A video that was left before its end. */
data class Watched(val track: Track, val positionMs: Long, val lengthMs: Long)

/** Where long videos were stopped, so that they go on from there. */
class Spots(file: File, scope: CoroutineScope) {
    /** Only videos that may be shown to be continued have a [track]. */
    private class Spot(val key: String, val positionMs: Long, val track: Track? = null, val lengthMs: Long = 0) {
        fun toJson(): JSONObject = JSONObject().put("key", key).put("position", positionMs).putOpt("track", track?.toJson()).put("length", lengthMs)
    }

    private val storage = JsonFile(file, scope)

    // The latest is the last.
    private val spots = LinkedHashMap<String, Spot>().apply {
        storage.read { text ->
            JSONArray(text).mapObjects { json -> json.text("key")?.let { Spot(it, json.optLong("position"), json.optJSONObject("track")?.let(Track::fromJson), json.optLong("length")) } }
        }?.forEach { put(it.key, it) }
    }

    private val _watched = MutableStateFlow(list())

    /** The latest first. */
    val watched: StateFlow<List<Watched>> = _watched.asStateFlow()

    /** Null for what should start at its beginning. */
    operator fun get(key: String): Long? = spots[key]?.positionMs

    /** Only the middle of something long is worth keeping. People expect songs to start over. */
    fun stopped(track: Track, positionMs: Long, durationMs: Long, video: Boolean) {
        val key = track.key
        val recording = track.isRecording
        val long = durationMs >= if (recording) LONG_RECORDING_MS else if (video) LONG_VIDEO_MS else LONG_SOUND_MS
        val before = spots.remove(key)
        val (start, end) = if (recording) RECORDING_START_MS to RECORDING_END_MS else START_MS to END_MS
        if (long && positionMs >= start && positionMs < durationMs - maxOf(end, durationMs / 50)) {
            spots[key] = Spot(key, positionMs, track.takeIf { video && !it.isPrivate }, durationMs)
            while (spots.size > MAX_KEPT) spots.remove(spots.keys.first())
        } else if (before == null) {
            return
        }
        save()
    }

    /** Lets a video start over, and takes it off the list of those to be continued. */
    fun forget(key: String) {
        if (spots.remove(key) != null) save()
    }

    /** For files that are gone. [change] gives null for them. */
    fun correct(change: (Track) -> Track?) {
        val gone = spots.values.filter { spot -> spot.track != null && change(spot.track) == null }
        gone.forEach { spots.remove(it.key) }
        if (gone.isNotEmpty()) save()
    }

    private fun save() {
        val all = spots.values.toList()
        _watched.value = list()
        storage.write { all.toJsonArray(Spot::toJson).toString() }
    }

    private fun list() = spots.values.mapNotNull { spot -> spot.track?.let { Watched(it, spot.positionMs, spot.lengthMs) } }.asReversed()

    private companion object {
        const val LONG_VIDEO_MS = 5 * 60_000L
        const val LONG_SOUND_MS = 20 * 60_000L
        const val LONG_RECORDING_MS = 30_000L
        const val RECORDING_START_MS = 5_000L
        const val RECORDING_END_MS = 5_000L
        const val START_MS = 15_000L
        const val END_MS = 15_000L
        const val MAX_KEPT = 200
    }
}
