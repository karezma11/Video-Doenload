package app.videohook.data

import app.videohook.player.Track
import app.videohook.speech.Heard
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** What was said in a recording. There are no [words] when nobody spoke. */
data class Transcript(
    val track: Track,
    val words: List<Heard>,
    /** Whether the person changed something in it. */
    val edited: Boolean = false,
) {
    /** What a search looks through. No word has a space inside, so each space here is the end of one. */
    internal val plain = words.joinToString(" ") { plain(it.text) }

    fun toJson(): JSONObject = JSONObject().put("track", track.toJson()).put("edited", edited)
        // An hour has thousands of words, for which an object each would be too much.
        .put("text", words.joinToString(" ") { it.text }).put("times", words.joinToString(" ") { "${it.fromMs} ${it.toMs}" })

    companion object {
        /** From what was [heard], in which a word can turn out to be several or none. */
        fun of(track: Track, heard: List<Heard>) = Transcript(track, heard.flatMap { listOf(it).corrected(it.text) })

        fun fromJson(json: JSONObject): Transcript? {
            fun parts(name: String) = json.optString(name).split(' ').filter { it.isNotEmpty() }
            val times = parts("times").mapNotNull { it.toLongOrNull() }.chunked(2)
            val words = parts("text")
            if (words.size * 2 != times.sumOf { it.size }) return null
            return Transcript(Track.fromJson(json.optJSONObject("track") ?: return null) ?: return null, words.zip(times) { word, (from, to) -> Heard(word, from, to) }, json.optBoolean("edited"))
        }
    }
}

/** Some sentences that belong together. */
data class Paragraph(val words: List<Heard>) {
    val fromMs: Long get() = words.first().fromMs
    val text: String by lazy { words.joinToString(" ") { it.text } }
}

/** Begins a new one where someone paused. Whoever speaks without a pause gets one at the end of a sentence, or at the latest after [LONGEST_MS]. */
fun List<Heard>.paragraphs(): List<Paragraph> = buildList {
    var start = 0
    for (index in this@paragraphs.indices) {
        val word = this@paragraphs[index]
        val next = this@paragraphs.getOrNull(index + 1)
        if (next != null) {
            val pause = next.fromMs - word.toMs
            val length = word.toMs - this@paragraphs[start].fromMs
            val over = when {
                length >= LONGEST_MS -> true
                length >= LONG_MS -> pause >= BREATH_MS || word.text.last() in SENTENCE_ENDS
                length >= SHORT_MS -> pause >= PAUSE_MS
                else -> pause >= SILENCE_MS
            }
            if (!over) continue
        }
        add(Paragraph(this@paragraphs.subList(start, index + 1).toList()))
        start = index + 1
    }
}

private const val SENTENCE_ENDS = ".!?؟…"
private const val BREATH_MS = 300L
private const val PAUSE_MS = 900L
private const val SILENCE_MS = 3_000L
private const val SHORT_MS = 5_000L
private const val LONG_MS = 20_000L
private const val LONGEST_MS = 40_000L

private val spaces = Regex("\\s+")

/** With another text in some of its [paragraphs], by their place. */
fun Transcript.corrected(texts: Map<Int, String>): Transcript =
    copy(words = words.paragraphs().flatMapIndexed { index, old -> texts[index]?.let { old.words.corrected(it) } ?: old.words }, edited = true)

/** The words of [text], with the times of those that they stand for. */
internal fun List<Heard>.corrected(text: String): List<Heard> {
    val new = text.split(spaces).filter { it.isNotEmpty() }
    val same = zip(new).takeWhile { (old, word) -> old.text == word }.size
    val sameAtEnd = drop(same).asReversed().zip(new.drop(same).asReversed()).takeWhile { (old, word) -> old.text == word }.size
    val old = subList(same, size - sameAtEnd)
    val changed = new.subList(same, new.size - sameAtEnd)
    val from = old.firstOrNull()?.fromMs ?: getOrNull(same - 1)?.toMs ?: first().fromMs
    val to = old.lastOrNull()?.toMs ?: getOrNull(same)?.fromMs ?: last().toMs
    return take(same) + changed.mapIndexed { index, word ->
        // Nobody can tell what stands for what when there are more or fewer than before, so they share the time.
        if (changed.size == old.size) old[index].copy(text = word) else Heard(word, from + (to - from) * index / changed.size, from + (to - from) * (index + 1) / changed.size)
    } + takeLast(sameAtEnd)
}

/** A piece of what was said, around the words of a search. */
data class Quote(
    val text: String,
    /** Where the words of the search are in the [text]. */
    val marks: List<IntRange>,
    val atMs: Long,
)

/** The pieces where all the [words] of a search were said, by the number of the recording. Leaves out those that already have them in their names. */
fun List<Song>.quotes(words: String, texts: Map<String, Transcript>): Map<Long, Quote> {
    val parts = plain(words).split(' ').filter { it.isNotEmpty() }
    if (parts.isEmpty() || texts.isEmpty()) return emptyMap()
    return buildMap {
        for (song in this@quotes) {
            val text = texts[song.address] ?: continue
            val said = parts.filter { it !in song.words }
            if (said.isNotEmpty() && said.all { it in text.plain }) put(song.id, text.quote(parts))
        }
    }
}

private fun Transcript.quote(parts: List<String>): Quote {
    // Together, or else the one that says the most.
    val place = plain.indexOf(parts.joinToString(" ")).takeIf { it >= 0 } ?: plain.indexOf(parts.filter { it in plain }.maxBy { it.length })
    val word = (0 until place).count { plain[it] == ' ' }.coerceAtMost(words.lastIndex)
    val from = (word - WORDS_BEFORE).coerceAtLeast(0)
    val to = (word + WORDS_AFTER).coerceAtMost(words.size)
    val marks = mutableListOf<IntRange>()
    val text = buildString {
        if (from > 0) append('…')
        for (index in from until to) {
            if (index > from) append(' ')
            val start = length
            append(words[index].text)
            if (parts.any { it in plain(words[index].text) }) marks += start until length
        }
        if (to < words.size) append('…')
    }
    // The times are not exact, and nobody wants to miss the word itself.
    return Quote(text, marks, (words[word].fromMs - EARLIER_MS).coerceAtLeast(0))
}

private const val WORDS_BEFORE = 3
private const val WORDS_AFTER = 14
private const val EARLIER_MS = 500L

/** What was said in the recordings, each in a file of its own. They go by their address, which stays the same when one is moved to the songs and back. */
class Transcripts(private val folder: File, private val scope: CoroutineScope) {
    private val files = mutableMapOf<String, JsonFile>()
    private val _all = MutableStateFlow<Map<String, Transcript>?>(null)

    /** By the address of the recording. Null until they are read. */
    val all: StateFlow<Map<String, Transcript>?> = _all.asStateFlow()

    init {
        scope.launch {
            _all.value = withContext(Dispatchers.IO) {
                // Of several files that are written at once, only one could make it.
                folder.mkdirs()
                folder.list().orEmpty().filter { it.endsWith(ENDING) }.mapNotNull { name -> JsonFile(File(folder, name), scope).read { Transcript.fromJson(JSONObject(it)) } }.associateBy { it.track.address }
            }
        }
    }

    suspend fun ready(): Map<String, Transcript> = all.filterNotNull().first()

    fun keep(text: Transcript) = change { put(text) }

    /** Adds those of a backup, except where there is a text already. */
    fun restore(others: List<Transcript>) = change { known -> others.filter { it.track.address !in known }.forEach(::put) }

    /** For recordings that are gone. [change] gives null for them. */
    fun correct(change: (Track) -> Track?) = change { known ->
        known.values.filter { change(it.track) == null }.forEach { text ->
            file(text.track.address).delete()
            _all.update { it.orEmpty() - text.track.address }
        }
    }

    private fun put(text: Transcript) {
        _all.update { it.orEmpty() + (text.track.address to text) }
        file(text.track.address).write { text.toJson().toString() }
    }

    /** Waits for what is still being read, or that would come back afterwards. */
    private fun change(action: (Map<String, Transcript>) -> Unit) {
        scope.launch { action(ready()) }
    }

    private fun file(address: String) = files.getOrPut(address) { JsonFile(File(folder, Web.hash(address).take(24) + ENDING), scope) }

    private companion object {
        const val ENDING = ".json"
    }
}
