package app.videohook.data

import java.io.File
import kotlinx.coroutines.CoroutineScope
import org.json.JSONArray
import org.json.JSONObject

/** Where long videos were stopped, so that they go on from there. */
class Spots(file: File, scope: CoroutineScope) {
    private class Spot(val key: String, val positionMs: Long) {
        fun toJson(): JSONObject = JSONObject().put("key", key).put("position", positionMs)
    }

    private val storage = JsonFile(file, scope)

    // The latest is the last.
    private val spots = LinkedHashMap<String, Spot>().apply {
        storage.read { text -> JSONArray(text).mapObjects { json -> json.text("key")?.let { Spot(it, json.optLong("position")) } } }
            ?.forEach { put(it.key, it) }
    }

    /** Null for what should start at its beginning. */
    operator fun get(key: String): Long? = spots[key]?.positionMs

    /** Only the middle of something long is worth keeping. People expect songs to start over. */
    fun stopped(key: String, positionMs: Long, durationMs: Long, video: Boolean, recording: Boolean = false) {
        val long = durationMs >= if (recording) LONG_RECORDING_MS else if (video) LONG_VIDEO_MS else LONG_SOUND_MS
        val before = spots.remove(key)
        val (start, end) = if (recording) RECORDING_START_MS to RECORDING_END_MS else START_MS to END_MS
        if (long && positionMs >= start && positionMs < durationMs - maxOf(end, durationMs / 50)) {
            spots[key] = Spot(key, positionMs)
            while (spots.size > MAX_KEPT) spots.remove(spots.keys.first())
        } else if (before == null) {
            return
        }
        val all = spots.values.toList()
        storage.write { all.toJsonArray(Spot::toJson).toString() }
    }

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
