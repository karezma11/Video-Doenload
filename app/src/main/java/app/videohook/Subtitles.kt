package app.videohook

import android.util.Log
import app.videohook.engine.CaptionTrack
import app.videohook.engine.Captions
import app.videohook.engine.Cue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The subtitles of the video that plays. Sites are only asked for them when somebody wants to see
 * them. Once a language was chosen, the next videos show it too.
 */
class Subtitles(
    private val scope: CoroutineScope,
    /** What is there for the video at a page. */
    private val ask: suspend (page: String) -> List<CaptionTrack>,
    private val read: suspend (address: String) -> String,
) {
    data class State(
        /** Null for something that didn't come from a page. */
        val page: String? = null,
        val looking: Boolean = false,
        /** Null until somebody asked. */
        val tracks: List<CaptionTrack>? = null,
        val chosen: CaptionTrack? = null,
        val cues: List<Cue> = emptyList(),
        val failed: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var job: Job? = null
    private var wanted: String? = null

    /** Tells which video is on. */
    fun follow(page: String?) {
        if (page == _state.value.page) return
        job?.cancel()
        _state.value = State(page)
        if (page != null && wanted != null) look()
    }

    /** Finds out which languages there are. */
    fun look() {
        val page = _state.value.page ?: return
        if (_state.value.looking || _state.value.tracks != null) return
        job = scope.launch {
            _state.update { it.copy(looking = true, failed = false) }
            val tracks = attempt { ask(page) }
            _state.update { it.copy(looking = false, tracks = tracks, failed = tracks == null) }
            tracks?.firstOrNull { it.code == wanted }?.let { show(it) }
        }
    }

    /** Null hides them. */
    fun choose(track: CaptionTrack?) {
        wanted = track?.code
        job?.cancel()
        _state.update { it.copy(looking = false, chosen = null, cues = emptyList(), failed = false) }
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
