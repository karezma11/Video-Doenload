package app.videohook.photo

import android.content.Context
import android.util.Log
import app.videohook.speech.Fetcher
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the smarter tools for photos need. Each is downloaded once, when it is used for the first time. */
enum class Piece(internal val address: String, val size: Long, internal val sha256: String) {
    /** Fills the place of something that was erased. MI-GAN, trained on Places2, under the MIT license. */
    ERASER("https://huggingface.co/litert-community/MI-GAN-512-Places2-LiteRT/resolve/main/migan_fp16.tflite", 16_312_640, "ef53f8dca69e5ce29629441128322c4d9a0a527b2a043703e0ab497f2463c25f"),

    /** Finds all of something that was touched. MediaPipe's "magic touch", under the Apache License 2.0. */
    TOUCH("https://storage.googleapis.com/mediapipe-models/interactive_segmenter/magic_touch/float32/1/magic_touch.tflite", 6_227_884, "e24338a717c1b7ad8d159666677ef400babb7f33b8ad60c4d96db4ecf694cd25"),

    /** Finds what is written. PP-OCRv5, under the Apache License 2.0. */
    LETTERS("https://huggingface.co/litert-community/PP-OCRv5-LiteRT/resolve/7dedb53676c56e22f4b3ed7050aecdc4e6e0b93f/ppocr_det_fp16.tflite", 10_094_464, "b635b1d7f0e171a19beda7e8f386a62d4f0a3a1c46ed42a09603a902f2059ccc"),

    /** Finds faces and every part of them. MediaPipe's face landmarker, under the Apache License 2.0. */
    FACE("https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task", 3_758_596, "64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff"),

    /** Makes photos larger. Real-ESRGAN, under the BSD 3-clause license. */
    LARGER("https://huggingface.co/litert-community/real-esrgan-x4v3-litert/resolve/main/realesr_general_x4v3.tflite", 3_549_456, "6d597b46d812ada42bdde641ec6e78c0ef0b78ff5a825fcfd74b9a1b3bcbe9a4"),
}

/** Downloads the [Piece]s and keeps them. */
class Kit(private val folder: File, private val scope: CoroutineScope) {
    constructor(context: Context, scope: CoroutineScope) : this(File(context.noBackupFilesDir, "photo"), scope)

    sealed interface State {
        data object Missing : State

        /** [done] goes from 0 to 1. */
        data class Coming(val done: Float) : State
        data object Ready : State
        data object Failed : State
        data object NoSpace : State
    }

    private val _states = MutableStateFlow(Piece.entries.associateWith { if (file(it).exists()) State.Ready else State.Missing })
    val states: StateFlow<Map<Piece, State>> = _states.asStateFlow()
    private var work: List<Job> = emptyList()

    /** Where [piece] is when it is ready. */
    fun file(piece: Piece) = File(folder, piece.name.lowercase())

    fun has(pieces: Collection<Piece>) = pieces.all { _states.value[it] == State.Ready }

    /** How much of the phone's memory they take. */
    val bytes: Long get() = Piece.entries.filter { _states.value[it] == State.Ready }.sumOf { it.size }

    fun fetch(pieces: Collection<Piece>) {
        val wanted = pieces.filter { _states.value[it] !is State.Coming && _states.value[it] != State.Ready }
        if (wanted.isEmpty()) return
        _states.update { it + wanted.associateWith { State.Coming(0f) } }
        val before = work.filter { it.isActive }
        work = before + scope.launch {
            before.joinAll()
            for (piece in wanted) {
                val state = try {
                    withContext(Dispatchers.IO) { load(piece) }
                } catch (e: CancellationException) {
                    _states.update { states -> states + wanted.filter { states[it] is State.Coming }.associateWith { State.Missing } }
                    throw e
                } catch (e: IOException) {
                    Log.w("Kit", "No $piece", e)
                    State.Failed
                }
                _states.update { it + (piece to state) }
                // The others would most likely fail as well, and nobody should wait for that.
                if (state != State.Ready) return@launch _states.update { states -> states + wanted.filter { states[it] is State.Coming }.associateWith { state } }
            }
        }
    }

    private suspend fun load(piece: Piece): State {
        folder.mkdirs()
        val part = File(folder, "${piece.name.lowercase()}.part")
        val fetcher = Fetcher(piece.address, piece.size, piece.sha256, part)
        if (folder.usableSpace + fetcher.arrived() < piece.size + SPARE) return State.NoSpace
        fetcher.run { done -> _states.update { it + (piece to State.Coming(done)) } }
        if (!part.renameTo(file(piece))) throw IOException("$piece could not be kept")
        return State.Ready
    }

    /** What has arrived stays there for the next time. */
    fun stop() = work.forEach { it.cancel() }

    fun forget() {
        val before = work
        stop()
        _states.value = Piece.entries.associateWith { State.Missing }
        work = listOf(
            scope.launch(Dispatchers.IO) {
                before.joinAll()
                folder.deleteRecursively()
            },
        )
    }

    private companion object {
        const val SPARE = 30L * 1024 * 1024
    }
}
