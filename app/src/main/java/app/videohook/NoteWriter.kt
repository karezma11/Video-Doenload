package app.videohook

import android.util.Log
import app.videohook.data.Transcript
import app.videohook.data.Transcripts
import app.videohook.player.Track
import app.videohook.speech.Heard
import app.videohook.speech.Scribe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the [NoteWriter] is doing. */
data class Writing(
    /** Whether it works, or waits for the model that is on its way. */
    val active: Boolean = false,
    val now: Track? = null,
    /** How much of [now] is done, from 0 to 1. */
    val done: Float = 0f,
    val waiting: List<Track> = emptyList(),
    /** The addresses of those that could not be written down. */
    val failed: Set<String> = emptySet(),
    /** How many were written down since it became [active]. */
    val written: Int = 0,
) {
    val left: Int get() = waiting.size + if (now == null) 0 else 1

    /** How many come before the recording at [address]. Null when nobody asked for it. */
    fun before(address: String): Int? =
        if (now?.address == address) 0 else waiting.indexOfFirst { it.address == address }.takeIf { it >= 0 }?.let { it + if (now == null) 0 else 1 }
}

/** Writes down what is said in recordings, one after the other, whether or not anyone is watching. [WritingService] keeps the phone from stopping it. */
class NoteWriter(
    private val texts: Transcripts,
    private val model: StateFlow<Scribe.Model>,
    private val scope: CoroutineScope,
    private val write: suspend (address: String, onProgress: (Float) -> Unit) -> List<Heard>,
    /** Called each time it becomes active. */
    private val onStart: () -> Unit,
) {
    private val _state = MutableStateFlow(Writing())
    val state: StateFlow<Writing> = _state.asStateFlow()
    private var job: Job? = null
    private var writing: Job? = null

    /** What is asked for alone goes before the others, since somebody waits for it. Without the model, all of them wait until it is there. */
    fun write(tracks: List<Track>) {
        _state.update { state ->
            val new = tracks.distinctBy { it.address }.filter { it.address != state.now?.address }
            val addresses = new.map { it.address }.toSet()
            val others = state.waiting.filter { it.address !in addresses }
            state.copy(waiting = if (tracks.size == 1) new + others else others + new, failed = state.failed - addresses)
        }
        if (job?.isActive != true) job = scope.launch { work() }
    }

    /** Without a [track], stops all of them. */
    fun stop(track: Track? = null) {
        _state.update { state -> if (track == null) state.copy(waiting = emptyList(), written = 0) else state.copy(waiting = state.waiting.filter { it.address != track.address }) }
        if (track == null || _state.value.now?.address == track.address) writing?.cancel()
    }

    /** For recordings that are gone. [change] gives null for them. */
    fun correct(change: (Track) -> Track?) = _state.value.run { listOfNotNull(now) + waiting }.filter { change(it) == null }.forEach(::stop)

    private suspend fun work() {
        while (_state.value.waiting.isNotEmpty()) {
            val found = model.value
            val coming = found is Scribe.Model.Coming
            if (!coming && found != Scribe.Model.Ready) {
                // The person hasn't agreed to the download yet, or it failed.
                _state.update { it.copy(active = false) }
                until { it is Scribe.Model.Coming || it == Scribe.Model.Ready }
                continue
            }
            if (!_state.value.active) {
                _state.update { it.copy(active = true, written = 0) }
                onStart()
            }
            if (coming) until { it !is Scribe.Model.Coming } else writeNext()
        }
        _state.update { it.copy(active = false) }
    }

    /** Also returns when nothing waits any more. */
    private suspend fun until(there: (Scribe.Model) -> Boolean) {
        combine(model, _state) { model, state -> there(model) || state.waiting.isEmpty() }.first { it }
    }

    private suspend fun writeNext() {
        val track = _state.value.waiting.first()
        _state.update { it.copy(now = track, done = 0f, waiting = it.waiting.drop(1)) }
        val job = scope.launch {
            try {
                val heard = write(track.address) { done -> _state.update { if (it.now == track) it.copy(done = (done * 100).toInt() / 100f) else it } }
                texts.keep(withContext(Dispatchers.Default) { Transcript.of(track, heard) })
                _state.update { it.copy(written = it.written + 1) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Any app can have made the file, and decoders each have their own ways to fail.
                Log.w("NoteWriter", "Can't write down ${track.address}", e)
                _state.update { it.copy(failed = it.failed + track.address) }
            }
        }
        writing = job
        job.join()
        _state.update { it.copy(now = null) }
    }
}
