package app.videohook

import android.util.Log
import app.videohook.data.JsonFile
import app.videohook.data.PhoneSongs
import app.videohook.data.mapObjects
import app.videohook.data.text
import app.videohook.data.toJsonArray
import app.videohook.engine.Links
import app.videohook.engine.MediaInfo
import app.videohook.player.Track
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Why a row of suggestions is there. */
enum class Reason(val isPersonal: Boolean = false) {
    /** Goes with a song the person played or liked. */
    SONG(isPersonal = true),

    /** More of an artist whose songs are on the phone. */
    ARTIST(isPersonal = true),

    // For everyone, and all there is at first.
    NEW, CALM, CLASSIC,
}

/** One row of suggestions. [about] is the song or artist it goes with. */
data class Shelf(val reason: Reason, val about: String?, val tracks: List<Track>) {
    fun toJson(): JSONObject = JSONObject().put("reason", reason.name).putOpt("about", about).put("tracks", tracks.toJsonArray(Track::toJson))

    companion object {
        fun fromJson(json: JSONObject): Shelf? {
            val reason = Reason.entries.firstOrNull { it.name == json.optString("reason") } ?: return null
            return Shelf(reason, json.text("about"), json.optJSONArray("tracks").mapObjects(Track::fromJson))
        }
    }
}

/** What to ask YouTube for a [Shelf]: what goes with [videoId], or a search for [words]. */
data class Wish(val reason: Reason, val about: String? = null, val videoId: String? = null, val words: String? = null)

/**
 * Songs from YouTube for the first page. They follow what was played and liked, which never leaves
 * the phone other than as the question to YouTube. The last ones are kept to show at once.
 */
class Suggestions(
    file: File,
    private val scope: CoroutineScope,
    private val related: suspend (videoId: String) -> List<MediaInfo>,
    private val search: suspend (words: String) -> List<MediaInfo>,
    /** The search for one of the rows that are for everyone, or for an artist. */
    private val words: (Reason, about: String?) -> String,
    private val played: () -> List<Track>,
    private val liked: () -> List<Track>,
    private val clock: () -> Long = System::currentTimeMillis,
    private val random: Random = Random.Default,
) {
    data class State(val shelves: List<Shelf> = emptyList(), val loading: Boolean = false, val failed: Boolean = false)

    private val storage = JsonFile(file, scope)
    private var madeAt = 0L

    /** Whether the kept ones were made knowing anything about the person. */
    private var isPersonal = false
    private val _state = MutableStateFlow(State(kept()))
    val state: StateFlow<State> = _state.asStateFlow()
    private var job: Job? = null

    private fun kept(): List<Shelf> = storage.read { text ->
        val json = JSONObject(text)
        madeAt = json.optLong("at")
        isPersonal = json.optBoolean("personal")
        json.optJSONArray("shelves").mapObjects(Shelf::fromJson)
    }.orEmpty()

    /** Asks YouTube again when the kept ones are old or don't know the person yet, or [always]. */
    fun refresh(always: Boolean = false) {
        if (job?.isActive == true) return
        val wishes = wishes()
        val isNews = !isPersonal && wishes.any { it.reason.isPersonal }
        if (!always && _state.value.shelves.isNotEmpty() && !isNews && clock() - madeAt in 0..KEEP_MS) return
        job = scope.launch { load(wishes) }
    }

    private suspend fun load(wishes: List<Wish>) {
        _state.update { it.copy(loading = true, failed = false) }
        val found = mutableListOf<Shelf>()
        try {
            val shown = mutableSetOf<String>()
            for (wish in wishes) {
                val tracks = ask(wish).filter { it.key != wish.videoId && shown.add(it.key) }.take(SHELF_SIZE)
                if (tracks.size < LEAST) continue
                found += Shelf(wish.reason, wish.about, tracks)
                // The new rows take over one by one, so nothing disappears while the others are on their way.
                _state.update { old -> old.copy(shelves = found + old.shelves.drop(found.size)) }
            }
        } finally {
            _state.update { old -> State(shelves = found.ifEmpty { old.shelves }, failed = found.isEmpty()) }
        }
        if (found.isEmpty()) return
        madeAt = clock()
        isPersonal = wishes.any { it.reason.isPersonal }
        storage.write { JSONObject().put("at", madeAt).put("personal", isPersonal).put("shelves", found.toJsonArray(Shelf::toJson)).toString() }
    }

    private suspend fun ask(wish: Wish): List<Track> = try {
        (wish.videoId?.let { related(it) } ?: search(wish.words!!))
            .filter { !it.live && (it.seconds ?: 0) in 1..LONGEST_SECONDS }.map(Track::of)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("Suggestions", "Nothing for ${wish.reason}", e)
        emptyList()
    }

    /** What is worth asking for now, the most personal first. */
    fun wishes(): List<Wish> {
        val played = played()
        val liked = liked()
        fun of(track: Track) = Wish(Reason.SONG, track.title, videoId = Links.videoId(track.address))
        val streamed = { track: Track -> track.stream && Links.videoId(track.address) != null }
        val last = played.firstOrNull(streamed)
        val other = (liked.filter(streamed).ifEmpty { played.filter(streamed).take(10) }).filter { it.key != last?.key }.randomOrNull(random)
        val artist = (played + liked).filter { PhoneSongs.isSong(it.address) && it.author.isNotBlank() }
            .groupingBy { it.author }.eachCount().maxByOrNull { it.value }?.key
        val personal = listOfNotNull(
            last?.let(::of), other?.let(::of),
            artist?.let { Wish(Reason.ARTIST, it, words = words(Reason.ARTIST, it)) },
        )
        val general = Reason.entries.filterNot { it.isPersonal }.map { Wish(it, words = words(it, null)) }
        return personal + general.take((SHELVES - personal.size).coerceAtLeast(1))
    }

    private companion object {
        const val KEEP_MS = 6 * 3_600_000L
        const val SHELVES = 4
        const val SHELF_SIZE = 15

        /** A row with less looks broken. */
        const val LEAST = 3
        const val LONGEST_SECONDS = 60 * 60
    }
}
