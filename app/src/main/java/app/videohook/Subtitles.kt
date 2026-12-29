package app.videohook

import android.util.Log
import app.videohook.data.OwnSubtitles
import app.videohook.data.readable
import app.videohook.engine.CaptionTrack
import app.videohook.engine.Captions
import app.videohook.engine.Cue
import app.videohook.player.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The subtitles of the video that plays. Sites are only asked for them when somebody wants to see
 * them. Once a language was chosen, the next videos show it too.
 */
class Subtitles(
    private val scope: CoroutineScope,
    /** What is there for the video at a page. */
    private val ask: suspend (page: String) -> List<CaptionTrack>,
    private val read: suspend (address: String) -> String,
    private val own: OwnSubtitles,
    /** A file that lies next to the video and has the same name. */
    private val beside: suspend (Track) -> Pair<String, ByteArray>? = { null },
) {
    data class State(
        val track: Track? = null,
        /** Null for something that didn't come from a page. */
        val page: String? = null,
        val looking: Boolean = false,
        /** Null until somebody asked. */
        val tracks: List<CaptionTrack>? = null,
        val chosen: CaptionTrack? = null,
        /** The name of the file they come from. */
        val file: String? = null,
        val cues: List<Cue> = emptyList(),
        /** How much later they come than they say. */
        val delayMs: Long = 0,
        val failed: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var job: Job? = null
    private var wanted: String? = null

    /** Tells which video is on, and which [page] it is from. */
    fun follow(track: Track?, page: String?) {
        if (track?.key == _state.value.track?.key && page == _state.value.page) return
        job?.cancel()
        _state.value = State(track, page)
        if (track == null) return
        job = scope.launch {
            val kept = withContext(Dispatchers.IO) { own.of(track) } ?: attempt { beside(track)?.let { (name, bytes) -> OwnSubtitles.Kept(name, Captions.read(readable(bytes))) } }
            if (kept != null && kept.cues.isNotEmpty()) show(kept) else if (page != null && wanted != null) find(page)
        }
    }

    /** Shows what is in a file, now and the next time. False when there is nothing to show in it. */
    suspend fun use(track: Track, name: String, bytes: ByteArray): Boolean {
        val kept = withContext(Dispatchers.IO) { own.keep(track, name, readable(bytes)) } ?: return false
        if (_state.value.track?.key == track.key) {
            job?.cancel()
            show(kept)
        }
        return true
    }

    private fun show(kept: OwnSubtitles.Kept) = _state.update { it.copy(looking = false, chosen = null, file = kept.name, cues = kept.cues, delayMs = kept.delayMs, failed = false) }

    fun delay(ms: Long) {
        val now = _state.value
        _state.value = now.copy(delayMs = ms)
        if (now.track != null && now.file != null) scope.launch(Dispatchers.IO) { own.delay(now.track, ms) }
    }

    /** Finds out which languages there are. */
    fun look() {
        val page = _state.value.page ?: return
        if (_state.value.looking || _state.value.tracks != null) return
        job = scope.launch { find(page) }
    }

    private suspend fun find(page: String) {
        _state.update { it.copy(looking = true, failed = false) }
        val tracks = attempt { ask(page) }
        _state.update { it.copy(looking = false, tracks = tracks, failed = tracks == null) }
        if (_state.value.file == null) tracks?.firstOrNull { it.code == wanted }?.let { show(it) }
    }

    /** Null hides them. */
    fun choose(track: CaptionTrack?) {
        wanted = track?.code
        job?.cancel()
        val before = _state.value
        if (before.track != null && before.file != null) scope.launch(Dispatchers.IO) { own.forget(before.track) }
        _state.update { it.copy(looking = false, chosen = null, file = null, cues = emptyList(), delayMs = 0, failed = false) }
        if (track != null) job = scope.launch { show(track) }
    }

    private suspend fun show(track: CaptionTrack) {
        _state.update { it.copy(looking = true, chosen = track, failed = false) }
        val cues = attempt {
            if (track.isList) Captions.pieces(track.address, read(track.address)).take(MOST_PIECES).flatMap { Captions.read(read(it)) } else Captions.read(read(track.address))
        }
        _state.update { it.copy(looking = false, chosen = track.takeIf { cues != null }, cues = cues.orEmpty(), failed = cues == null) }
    }

    private suspend fun <T> attempt(action: suspend () -> T): T? = try {
        action()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("Subtitles", "No subtitles", e)
        null
    }

    private companion object {
        const val MOST_PIECES = 300
    }
}
