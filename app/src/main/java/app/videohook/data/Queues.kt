package app.videohook.data

import app.videohook.player.Track
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** What was playing before something else was chosen. */
data class KeptQueue(val at: Long, val stopped: Stopped) {
    val track: Track get() = stopped.tracks[stopped.index]

    fun toJson(): JSONObject = stopped.toJson().put("at", at)

    companion object {
        fun fromJson(json: JSONObject): KeptQueue? = Stopped.fromJson(json)?.let { KeptQueue(json.optLong("at"), it) }
    }
}

/** The last queues, so that choosing one song doesn't lose the place in a long list. */
class Queues(file: File, scope: CoroutineScope, private val clock: () -> Long = System::currentTimeMillis) {
    private val storage = JsonFile(file, scope)
    private val _all = MutableStateFlow(storage.read { JSONArray(it).mapObjects(KeptQueue::fromJson) }.orEmpty())

    /** The latest first. */
    val all: StateFlow<List<KeptQueue>> = _all.asStateFlow()

    /** A single song is easy to find again, so only lists are kept. */
    fun keep(stopped: Stopped) {
        if (stopped.tracks.size < 2) return
        val same = stopped.tracks.map { it.key }.toSet()
        var room = MOST_TRACKS
        change(
            (listOf(KeptQueue(clock(), stopped)) + _all.value.filterNot { kept -> kept.stopped.tracks.map { it.key }.toSet() == same }).take(MOST)
                // Always the latest, however long it is.
                .filterIndexed { index, kept -> (index == 0 || kept.stopped.tracks.size <= room).also { if (it) room -= kept.stopped.tracks.size } },
        )
    }

    fun remove(kept: KeptQueue) = change(_all.value - kept)

    private fun change(all: List<KeptQueue>) {
        _all.value = all
        storage.write { all.toJsonArray(KeptQueue::toJson).toString() }
    }

    private companion object {
        const val MOST = 10
        const val MOST_TRACKS = 5_000
    }
}
