package app.videohook.data

import app.videohook.player.Track
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/** Songs the person put together, from the phone and from sites. */
data class Playlist(val id: String, val name: String, val tracks: List<Track>) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("tracks", tracks.toJsonArray(Track::toJson))

    companion object {
        fun fromJson(json: JSONObject): Playlist? = json.text("id")?.let { id ->
            Playlist(id, json.optString("name"), json.optJSONArray("tracks").mapObjects(Track::fromJson))
        }
    }
}

/** All playlists, with the favorites as the first one. */
class Playlists(file: File, scope: CoroutineScope) {
    private val storage = JsonFile(file, scope)
    private val _all = MutableStateFlow(withFavorites(storage.read { JSONArray(it).mapObjects(Playlist::fromJson) }.orEmpty()))
    val all: StateFlow<List<Playlist>> = _all.asStateFlow()

    operator fun get(id: String): Playlist? = _all.value.firstOrNull { it.id == id }

    fun create(name: String, tracks: List<Track> = emptyList()): String {
        val id = UUID.randomUUID().toString()
        update { it + Playlist(id, name.trim(), tracks.distinctBy(Track::key)) }
        return id
    }

    fun rename(id: String, name: String) = change(id) { it.copy(name = name.trim()) }

    fun delete(id: String) = update { lists -> lists.filterNot { it.id == id && id != FAVORITES } }

    /** Leaves out the ones that are already there. The newest favorite comes first, and elsewhere last. */
    fun add(id: String, tracks: List<Track>) = change(id) { list ->
        val known = list.tracks.map { it.key }.toSet()
        val new = tracks.distinctBy(Track::key).filter { it.key !in known }
        list.copy(tracks = if (id == FAVORITES) new + list.tracks else list.tracks + new)
    }

    fun remove(id: String, key: String) = change(id) { list -> list.copy(tracks = list.tracks.filterNot { it.key == key }) }

    /** Puts the songs of a playlist in the order of [keys]. */
    fun reorder(id: String, keys: List<String>) = change(id) { list ->
        val places = keys.withIndex().associate { it.value to it.index }
        list.copy(tracks = list.tracks.sortedBy { places[it.key] ?: Int.MAX_VALUE })
    }

    fun isFavorite(track: Track) = this[FAVORITES]!!.tracks.any { it.key == track.key }

    fun toggleFavorite(track: Track) {
        if (isFavorite(track)) remove(FAVORITES, track.key) else add(FAVORITES, listOf(track))
    }

    /** For a download whose files are being deleted. */
    fun forget(downloadId: String) = update { lists ->
        lists.map { list -> list.copy(tracks = list.tracks.filterNot { it.isFrom(downloadId) }) }
    }

    /** [change] gives what each song is now, or null for one that is gone. */
    fun correct(change: (Track) -> Track?) = update { lists -> lists.map { it.copy(tracks = it.tracks.mapNotNull(change)) } }

    private fun change(id: String, transform: (Playlist) -> Playlist) = update { lists -> lists.map { if (it.id == id) transform(it) else it } }

    private fun update(transform: (List<Playlist>) -> List<Playlist>) {
        _all.update(transform)
        storage.write { _all.value.toJsonArray(Playlist::toJson).toString() }
    }

    companion object {
        const val FAVORITES = "favorites"

        private fun withFavorites(lists: List<Playlist>): List<Playlist> {
            val (favorites, others) = lists.partition { it.id == FAVORITES }
            return listOf(favorites.firstOrNull() ?: Playlist(FAVORITES, "", emptyList())) + others
        }
    }
}

/** What was played, the latest first. */
class History(file: File, scope: CoroutineScope) {
    private val storage = JsonFile(file, scope)
    private val _tracks = MutableStateFlow(storage.read { JSONArray(it).mapObjects(Track::fromJson) }.orEmpty())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    fun played(track: Track) {
        if (_tracks.value.firstOrNull() == track) return
        update { list -> (listOf(track) + list.filterNot { it.key == track.key }).take(MAX_KEPT) }
    }

    fun forget(downloadId: String) = update { list -> list.filterNot { it.isFrom(downloadId) } }

    fun correct(change: (Track) -> Track?) = update { it.mapNotNull(change) }

    private fun update(transform: (List<Track>) -> List<Track>) {
        _tracks.update(transform)
        storage.write { _tracks.value.toJsonArray(Track::toJson).toString() }
    }

    private companion object {
        const val MAX_KEPT = 50
    }
}

fun Track.isFrom(downloadId: String) = !stream && id.substringBefore('/') == downloadId
