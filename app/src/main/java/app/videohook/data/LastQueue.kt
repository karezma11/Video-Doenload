package app.videohook.data

import app.videohook.player.Repeat
import app.videohook.player.Track
import java.io.File
import kotlinx.coroutines.CoroutineScope
import org.json.JSONArray
import org.json.JSONObject

/** Where the player was when the app was last used. */
data class Stopped(
    val tracks: List<Track>,
    val index: Int = 0,
    val positionMs: Long = 0,
    val shuffle: Boolean = false,
    val repeat: Repeat = Repeat.OFF,
    /** The order while shuffling, as places in [tracks]. */
    val order: List<Int> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject()
        .put("tracks", tracks.toJsonArray(Track::toJson)).put("order", JSONArray(order)).put("index", index).put("position", positionMs)
        .put("shuffle", shuffle).put("repeat", repeat.name)

    companion object {
        fun fromJson(json: JSONObject): Stopped? {
            val tracks = json.optJSONArray("tracks").mapObjects(Track::fromJson).ifEmpty { return null }
            val order = json.optJSONArray("order").let { array -> List(array?.length() ?: 0) { array!!.getInt(it) } }
            return Stopped(
                tracks, json.optInt("index").coerceIn(tracks.indices), json.optLong("position"), json.optBoolean("shuffle"), repeat(json),
                order.takeIf { it.sorted() == tracks.indices.toList() }.orEmpty(),
            )
        }

        fun repeat(json: JSONObject) = Repeat.entries.firstOrNull { it.name == json.optString("repeat") } ?: Repeat.OFF
    }
}

/** Keeps the queue and the place in it, so that the app opens where it was left. */
class LastQueue(folder: File, scope: CoroutineScope) {
    // The queue can be long but rarely changes. The place changes all the time.
    private val queue = JsonFile(File(folder, "queue.json"), scope)
    private val place = JsonFile(File(folder, "queue-place.json"), scope)

    /** Null when nothing was left open. Reading a long queue takes a moment. */
    fun read(): Stopped? {
        val (tracks, order) = queue.read { text ->
            val json = JSONObject(text)
            val order = json.optJSONArray("order")
            json.optJSONArray("tracks").mapObjects(Track::fromJson) to List(order?.length() ?: 0) { order!!.getInt(it) }
        } ?: return null
        if (tracks.isEmpty()) return null
        val stopped = Stopped(tracks, order = order.takeIf { it.sorted() == tracks.indices.toList() }.orEmpty())
        return place.read { text ->
            val json = JSONObject(text)
            // The two files can be from different moments.
            val index = json.optInt("index").takeIf { tracks.getOrNull(it)?.key == json.text("key") }
                ?: tracks.indexOfFirst { it.key == json.text("key") }
            stopped.copy(
                index = index.coerceAtLeast(0), positionMs = if (index < 0) 0 else json.optLong("position"),
                shuffle = json.optBoolean("shuffle"), repeat = Stopped.repeat(json),
            )
        } ?: stopped
    }

    /** [content] is only asked for off the main thread. */
    fun keep(content: () -> Pair<List<Track>, List<Int>>) = queue.write {
        val (tracks, order) = content()
        JSONObject().put("tracks", tracks.toJsonArray(Track::toJson)).put("order", JSONArray(order)).toString()
    }

    fun keepPlace(track: Track, index: Int, positionMs: Long, shuffle: Boolean, repeat: Repeat) = place.write {
        JSONObject().put("key", track.key).put("index", index).put("position", positionMs).put("shuffle", shuffle).put("repeat", repeat.name).toString()
    }
}
