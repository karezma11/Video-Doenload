package app.videohook.speech

import android.content.Context
import android.util.Log
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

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

        /** There is not enough room for it. */
        data object NoSpace : Model
    }

    private val folder = File(context.noBackupFilesDir, "speech")
    private val file = File(folder, "egyptian-1.bin")
    private val _model = MutableStateFlow(if (file.exists()) Model.Ready else Model.Missing)
    val model: StateFlow<Model> = _model.asStateFlow()
    private var fetching: Job? = null
    private var forgetting: Job? = null

    /** Two at once would need twice the memory and be no faster. */
    private val turn = Mutex()

    /** Downloads the model. It goes on when everyone who asked for it has left. */
    fun fetch() {
        if (fetching?.isActive == true || _model.value == Model.Ready) return
        _model.value = Model.Coming(0f)
        val before = listOfNotNull(fetching, forgetting)
        fetching = scope.launch {
            before.joinAll()
            _model.value = try {
                withContext(Dispatchers.IO) { load() }
            } catch (e: CancellationException) {
                _model.value = Model.Missing
                throw e
            } catch (e: IOException) {
                Log.w(TAG, "No model", e)
                Model.Failed
            }
        }
    }

    private suspend fun load(): Model {
        folder.mkdirs()
        val whole = File(folder, "whole.bin")
        // Both are there for a moment.
        val fetcher = Fetcher(ADDRESS, SIZE, SHA256, whole)
        if (folder.usableSpace + fetcher.arrived() < SIZE + SMALL_SIZE + SPARE) return Model.NoSpace
        fetcher.run { _model.value = Model.Coming(it * 0.97f) }
        val small = File(folder, "small.part")
        // The numbers of the large one are finer than what makes a difference, but would take three times the memory.
        val done = Native.shrink(whole.path, small.path) && small.renameTo(file)
        whole.delete()
        small.delete()
        if (!done) throw IOException("The model could not be made smaller")
        return Model.Ready
    }

    /** What has arrived stays there for the next time. */
    fun stopFetching() {
        fetching?.cancel()
    }

    /** Deletes the model. Whoever is being listened to right now is still written down, since the model is in the memory by then. */
    fun forget() {
        val before = fetching
        before?.cancel()
        _model.value = Model.Missing
        forgetting = scope.launch(Dispatchers.IO) {
            before?.join()
            folder.deleteRecursively()
        }
    }

    /** What is said in the file at [address] between two moments. Words come in order. [onProgress] is told how much is done, from 0 to 1. */
    @Throws(IOException::class)
    suspend fun write(address: String, fromMs: Long = 0, toMs: Long = Long.MAX_VALUE, onProgress: (Float) -> Unit = {}): List<Heard> = turn.withLock {
        withContext(Dispatchers.Default) {
            if (!file.exists()) throw IOException("There is no model")
            Native.prepare(context.applicationInfo.nativeLibraryDir)
            val listener = Native.open(file.path)
            if (listener == 0L) throw IOException("The model can't be read")
            try {
                coroutineScope {
                    // Listening to one piece can take a while, and does not look whether anyone still wants it.
                    val stopper = launch(Dispatchers.IO) {
                        try {
                            awaitCancellation()
                        } finally {
                            Native.stop(listener)
                        }
                    }
                    try {
                        listen(listener, address, fromMs, toMs, onProgress)
                    } finally {
                        withContext(NonCancellable) { stopper.cancelAndJoin() }
                    }
                }
            } finally {
                Native.close(listener)
            }
        }
    }

    private suspend fun CoroutineScope.listen(listener: Long, address: String, fromMs: Long, toMs: Long, onProgress: (Float) -> Unit): List<Heard> {
        val heard = mutableListOf<Heard>()
        val threads = threads()
        val pieces = Pieces { sound, count, atMs ->
            ensureActive()
            if (Pieces.isSilent(sound, count)) return@Pieces
            val lines = Native.listen(listener, sound, count, LANGUAGE, threads)
            ensureActive()
            heard += words(lines ?: throw IOException("Could not listen to $address"), fromMs + atMs, fromMs + atMs + count * 1000L / Ear.RATE)
        }
        Ear(context, address, fromMs, toMs).hear { sound, count, done ->
            ensureActive()
            if (pieces.add(sound, count)) onProgress(done)
        }
        pieces.end()
        onProgress(1f)
        return heard
    }

    companion object {
        private const val TAG = "Scribe"

        /** What has to be downloaded once, in bytes. */
        const val SIZE = 487_601_984L

        /** What stays of it. */
        const val SMALL_SIZE = 190_085_504L
        private const val SPARE = 50_000_000L

        // OpenAI's "small" Whisper model that was taught Egyptian Arabic mixed with English, by Ibrahim Amin and others. Apache License 2.0.
        private const val ADDRESS =
            "https://huggingface.co/whisper-free/whisper-small-arabic-codeswitched-ggml/resolve/7618ed5fd24ab45b16c1dac9c31644a65dd857ea/ggml-whisper-small-arabic-codeswitched.bin"
        private const val SHA256 = "c9df8ff788d592599730caba93a3ed90a3e0e7d412a1c192566c83fcc498bc39"
        private const val LANGUAGE = "ar"

        /** What [Native.listen] wrote, for a piece that lasts from [fromMs] to [toMs] in its file. */
        internal fun words(lines: ByteArray, fromMs: Long, toMs: Long): List<Heard> {
            val words = String(lines, Charsets.UTF_8).lineSequence().mapNotNull { line ->
                val (from, to, sure, text) = line.split('\t', limit = 4).takeIf { it.size == 4 } ?: return@mapNotNull null
                val since = fromMs + (from.toLongOrNull() ?: return@mapNotNull null) * 10
                Heard(text.trim(), since.coerceAtMost(toMs), (fromMs + (to.toLongOrNull() ?: return@mapNotNull null) * 10).coerceIn(since.coerceAtMost(toMs), toMs), sure.toFloatOrNull() ?: 1f)
            }.filter { it.text.isNotEmpty() }.toList()
            return if (loops(words)) emptyList() else words
        }

        /** Without any speech to hear, such models say the same again and again. */
        private fun loops(words: List<Heard>) = words.size >= 12 && words.map(Heard::text).distinct().size <= words.size / 6

        /** Slow processor cores would only hold up the fast ones. */
        private fun threads(): Int {
            val speeds = (0 until Runtime.getRuntime().availableProcessors()).mapNotNull { core ->
                try {
                    File(String.format(Locale.ROOT, "/sys/devices/system/cpu/cpu%d/cpufreq/cpuinfo_max_freq", core)).readText().trim().toLongOrNull()
                } catch (_: IOException) {
                    null
                }
            }
            val fast = speeds.maxOrNull()?.let { most -> speeds.count { it >= most * 7 / 10 } } ?: (Runtime.getRuntime().availableProcessors() / 2)
            return fast.coerceIn(2, 4)
        }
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
