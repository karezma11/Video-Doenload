package app.videohook.edit

import app.videohook.data.mapObjects
import app.videohook.data.text
import app.videohook.data.toJsonArray
import app.videohook.speech.Heard
import kotlin.math.roundToLong
import org.json.JSONObject

/** What someone says in the file at [address], from one moment of it to another. */
data class Phrase(val address: String, val fromMs: Long, val toMs: Long, val text: String) {
    fun toJson(): JSONObject = JSONObject().put("address", address).put("from", fromMs).put("to", toMs).put("text", text)

    companion object {
        fun fromJson(json: JSONObject): Phrase? = json.text("address")?.let { Phrase(it, json.optLong("from"), json.optLong("to"), json.optString("text")) }
    }
}

/**
 * What is said in a project, written over the video while it is heard. Lines belong to the files, and not to moments of
 * the video, so that they stay right when clips are cut, moved or run faster.
 */
data class Speech(val lines: List<Phrase>, val style: Words = STYLE) {
    fun toJson(): JSONObject = JSONObject().put("style", style.toJson()).put("lines", lines.toJsonArray(Phrase::toJson))

    companion object {
        val STYLE = Words("", ink = Ink.BOX, size = 0.056f, y = 0.8f, entry = Entry.NONE)

        /** How they can come. The others take longer than most lines are shown. */
        val ENTRIES = listOf(Entry.NONE, Entry.FADE, Entry.POP, Entry.RISE, Entry.WORDS)

        fun fromJson(json: JSONObject) = Speech(json.optJSONArray("lines").mapObjects(Phrase::fromJson), json.optJSONObject("style")?.let(Words::fromJson) ?: STYLE)

        private const val PAUSE_MS = 450L
        private const val LONGEST_MS = 5_000L
        private const val SHORTEST_MS = 900L
        private const val STAYS_MS = 300L
        private const val ENDS = ".!?؟…"
        private const val PAUSES = "،,؛;:"

        /** [words] of the file at [address] as lines of about [most] letters, that end where the speaker does. */
        fun lines(address: String, words: List<Heard>, most: Int): List<Phrase> {
            val lines = mutableListOf<MutableList<Heard>>()
            for (word in words) {
                val line = lines.lastOrNull()
                val letters = line?.sumOf { it.text.length + 1 } ?: 0
                val fits = line != null && word.fromMs - line.last().toMs < PAUSE_MS && letters + word.text.length <= most && word.toMs - line.first().fromMs <= LONGEST_MS &&
                    line.last().text.last() !in ENDS && !(line.last().text.last() in PAUSES && letters > most / 2)
                if (fits) line.add(word) else lines += mutableListOf(word)
            }
            return lines.mapIndexed { index, line ->
                val from = line.first().fromMs
                val next = lines.getOrNull(index + 1)?.first()?.fromMs ?: Long.MAX_VALUE
                // Long enough to be read, but never together with the next one.
                Phrase(address, from, maxOf(line.last().toMs + STAYS_MS, from + SHORTEST_MS).coerceAtMost(next).coerceAtLeast(from + 1), line.joinToString(" ") { it.text })
            }
        }
    }
}

/** When the line at [index] is shown in a project. */
data class Said(val index: Int, val fromMs: Long, val toMs: Long)

/** A part of a file that is heard in a project. */
private class Source(val address: String, val fromMs: Long, val toMs: Long, val at: (ms: Long) -> Long)

/** All that is heard, apart from songs and effects. */
private fun Project.sources(): List<Source> =
    clips.mapIndexedNotNull { index, clip -> if (clip.photo || clip.volume <= 0) null else Source(clip.address, clip.fromMs, clip.fromMs + clip.takeMs) { ms -> starts[index] + clip.shownAfter(ms - clip.fromMs) } } +
        heard.filter { it.kind != Sound.Kind.EFFECT }.map { sound -> Source(sound.address, sound.fromMs, sound.fromMs + sound.takeMs) { ms -> sound.atMs + ((ms - sound.fromMs) / sound.speed).roundToLong() } }

/** When each line of the [Project.speech] is shown, in order. No two of them at once. */
internal fun Project.sayings(): List<Said> {
    val lines = speech?.lines?.withIndex()?.groupBy { it.value.address } ?: return emptyList()
    val all = sources().flatMap { source ->
        lines[source.address].orEmpty().mapNotNull { (index, line) ->
            val from = maxOf(line.fromMs, source.fromMs)
            val to = minOf(line.toMs, source.toMs)
            // Of a line whose words were cut away, only the end can be left.
            if (to - from < minOf(LEAST_MS, (line.toMs - line.fromMs) / 2)) null else Said(index, source.at(from), source.at(to))
        }
    }.sortedBy(Said::fromMs)
    return all.mapIndexed { at, said -> said.copy(toMs = minOf(said.toMs, all.getOrNull(at + 1)?.fromMs ?: lengthMs, lengthMs)) }.filter { it.toMs > it.fromMs }
}

/** The files that someone may speak in, with the parts that are used. Songs only count when there is nothing else. */
fun Project.spoken(): List<Pair<String, LongRange>> {
    val songs = sounds.filter { it.kind == Sound.Kind.MUSIC }.map(Sound::address).toSet()
    val sources = sources().let { all -> all.filter { it.address !in songs }.ifEmpty { all } }
    return sources.groupBy(Source::address).flatMap { (address, parts) ->
        val ranges = mutableListOf<LongRange>()
        // Parts that are near to each other are listened to in one go, which is better for what is said between them.
        for (part in parts.sortedBy(Source::fromMs)) {
            val last = ranges.lastOrNull()
            if (last != null && part.fromMs <= last.last + NEAR_MS) ranges[ranges.lastIndex] = last.first..maxOf(last.last, part.toMs) else ranges += part.fromMs..part.toMs
        }
        ranges.map { address to it }
    }
}

private const val LEAST_MS = 250L
private const val NEAR_MS = 2_000L

/** About how many letters fit into a line of the video. */
val Shape.letters: Int get() = if (ratio < 1) 30 else 44
