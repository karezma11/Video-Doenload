package app.videohook.data

import app.videohook.player.Track
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

data class Played(val track: Track, val times: Int, val lastAt: Long) {
    fun toJson(): JSONObject = track.toJson().put("times", times).put("lastAt", lastAt)

    companion object {
        fun fromJson(json: JSONObject): Played? = Track.fromJson(json)?.let { Played(it, json.optInt("times", 1), json.optLong("lastAt")) }
    }
}

/** How often each song was listened to. */
class PlayCounts(file: File, scope: CoroutineScope, private val clock: () -> Long = System::currentTimeMillis) {
    private val storage = JsonFile(file, scope)
    private val _all = MutableStateFlow(storage.read { JSONArray(it).mapObjects(Played::fromJson) }.orEmpty())

    /** The most played first, and among equals the latest. */
    val all: StateFlow<List<Played>> = _all.asStateFlow()

    fun count(track: Track) = change { known ->
        val old = known.firstOrNull { it.track.key == track.key }
        known.filterNot { it === old } + Played(track, (old?.times ?: 0) + 1, clock())
    }

    /** Takes over the counts of a backup, unless the ones here are higher. */
    fun restore(others: List<Played>) = change { known ->
        (known + others).groupBy { it.track.key }.values.map { same -> same.maxBy { it.times } }
    }

    fun forget(downloadId: String) = change { all -> all.filterNot { it.track.isFrom(downloadId) } }

    private fun change(transform: (List<Played>) -> List<Played>) {
        _all.update { before ->
            transform(before).sortedByDescending { it.times * WEIGHT_MS + it.lastAt }.take(MAX_KEPT)
                .sortedWith(compareByDescending(Played::times).thenByDescending(Played::lastAt))
        }
        storage.write { _all.value.toJsonArray(Played::toJson).toString() }
    }

    private companion object {
        const val MAX_KEPT = 500

        /** Playing it once more keeps a song this much longer. */
        const val WEIGHT_MS = 7 * 86_400_000L
    }
}
