package app.videohook.speech

import android.content.Context
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A word that was heard in a file, and when. [sure] tells how likely it is right, from 0 to 1. */
data class Heard(val text: String, val fromMs: Long, val toMs: Long, val sure: Float = 1f)

/** Writes down what is said in a file, on the phone itself. For that it needs a model, which is downloaded once. */
class Scribe(private val context: Context, private val scope: CoroutineScope) {
    /** Whether the model is there. */
    sealed interface Model {
        data object Missing : Model

        /** [done] goes from 0 to 1. */
        data class Coming(val done: Float) : Model
        data object Ready : Model
        data object Failed : Model
    }

    private val _model = MutableStateFlow<Model>(Model.Missing)
    val model: StateFlow<Model> = _model

    /** Downloads the model. It goes on when everyone who asked for it has left. */
    fun fetch() = Unit

    fun stopFetching() = Unit

    /** Deletes the model. */
    fun forget() = Unit

    /** What is said in the file at [address] between two moments. Words come in order. [onProgress] is told how much is done, from 0 to 1. */
    @Throws(IOException::class)
    suspend fun write(address: String, fromMs: Long = 0, toMs: Long = Long.MAX_VALUE, onProgress: (Float) -> Unit = {}): List<Heard> = throw IOException("Not yet")

    companion object {
        /** What has to be downloaded once, in bytes. */
        const val SIZE = 487_601_984L
    }
}

/** The words as a text, with a new line where someone paused for longer. */
fun List<Heard>.asText(): String = buildString {
    this@asText.forEachIndexed { index, word ->
        if (index > 0) append(if (word.fromMs - this@asText[index - 1].toMs >= PAUSE_MS) '\n' else ' ')
        append(word.text)
    }
}

private const val PAUSE_MS = 900L
