package app.videohook.data

import app.videohook.player.Track
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.util.Collections
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** The text in a file. Old Arabic ones are often not in the form that everything has today. */
fun readable(bytes: ByteArray): String = try {
    Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
} catch (_: CharacterCodingException) {
    val wide = bytes.size > 1 && (bytes[0].toInt() and 0xFF) + (bytes[1].toInt() and 0xFF) == 0xFF + 0xFE
    String(bytes, if (wide) Charsets.UTF_16 else Charset.forName("windows-1256"))
}.removePrefix("\uFEFF")

/** One line of a song. Without [atMs], nobody knows when it is sung. */
data class LyricsLine(val atMs: Long?, val text: String)

data class Lyrics(val lines: List<LyricsLine>) {
    /** Whether the lines can move with the song. */
    val isTimed = lines.any { it.atMs != null }

    /** The line that is sung at [positionMs], or -1 before the first. */
    fun at(positionMs: Long): Int = lines.indexOfLast { it.atMs != null && it.atMs <= positionMs }

    companion object {
        private val time = Regex("""\[(\d+):(\d{1,2})(?:[.:](\d{1,3}))?]""")
        private val wordTime = Regex("""<\d+:\d{1,2}(?:[.:]\d{1,3})?>""")
        private val tag = Regex("""^\[[a-zA-Z#]+:.*]$""")
        private val shift = Regex("""^\[offset:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)

        /** The usual form of timed lyrics, such as "[01:23.45] words". A line can have several times. */
        fun timed(text: String): Lyrics {
            val lines = text.lines().map { it.trim() }
            // A file can say that all of its times are too late.
            val late = lines.firstNotNullOfOrNull { shift.matchEntire(it) }?.groupValues?.get(1)?.toLongOrNull() ?: 0
            return Lyrics(lines.filterNot { tag.matches(it) }.flatMap { line ->
                val times = generateSequence(time.matchAt(line, 0)) { time.matchAt(line, it.range.last + 1) }.toList()
                val words = line.drop(times.lastOrNull()?.range?.last?.plus(1) ?: 0).replace(wordTime, "").trim()
                times.map { LyricsLine((milliseconds(it) - late).coerceAtLeast(0), words) }
            }.sortedBy { it.atMs }.withoutDoubleGaps())
        }

        /** Whichever of the two forms [text] has. Null when there are no words in it. */
        fun of(text: String): Lyrics? = timed(text).takeIf { it.isTimed } ?: plain(text).takeIf { lyrics -> lyrics.lines.any { it.text.isNotEmpty() } }

        /** What a file holds. */
        fun of(bytes: ByteArray): Lyrics? = of(readable(bytes))

        fun plain(text: String) = Lyrics(text.lines().map { LyricsLine(null, it.trim()) }.withoutDoubleGaps())

        private fun milliseconds(match: MatchResult): Long {
            val (minutes, seconds, rest) = match.destructured
            return minutes.toLong() * 60_000 + seconds.toLong() * 1000 + rest.padEnd(3, '0').take(3).toLong()
        }

        private fun List<LyricsLine>.withoutDoubleGaps() =
            filterIndexed { index, line -> line.text.isNotEmpty() || (index > 0 && this[index - 1].text.isNotEmpty() && index < lastIndex) }
    }
}

/** Takes the names of songs apart, as people write them above their videos. */
object SongNames {
    private val brackets = Regex("""[(\[{【].*?[)\]}】]""")
    private val separator = Regex("""\s+[-–—|:~/]+\s+|[|｜]|\s-|-\s""")
    private val noise = Regex(
        """\b(official|music|video|lyrics?|audio|clip|hd|hq|4k|8k|visuali[sz]er|full|exclusive|remaster(ed)?|live|cover|karaoke|ft|feat)\b\.?|""" +
            """(?<!\p{L})(فيديو كليب|فيديو|كليب|الكليب|حصريا|حصريًا|حصري|كلمات|بالكلمات|مع الكلمات|الرسمي|أغنية|اغنية|جودة عالية|النسخة الأصلية|كاملة)(?!\p{L})|\b(19|20)\d\d\b""",
        RegexOption.IGNORE_CASE,
    )
    private val channel = Regex("""\s+-\s+Topic$|VEVO$|\bofficial\b|\bchannel\b|\bmusic\b|(?<!\p{L})(قناة|الرسمية|الرسمي)(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val others = Regex("""[^\p{L}\p{N}]+""")

    /** What to ask for, the most exact first. */
    fun questions(title: String, author: String): List<String> {
        val bare = title.replace(brackets, " ").ifBlank { title }
        val parts = bare.split(separator).map { it.replace(noise, " ").tidy() }.filter { it.isNotEmpty() }
        val name = author.replace(channel, " ").tidy()
        val first = parts.take(2).joinToString(" ")
        return listOf(
            // The name of the singer often stands in the title too.
            if (words(name).all { it in words(first) }) first else "${parts.firstOrNull().orEmpty()} $name",
            first,
            // Many titles say the same in Arabic and in Latin letters.
            parts.drop(2).take(2).joinToString(" "),
            parts.firstOrNull().orEmpty(),
        ).map { it.tidy() }.filter { it.length > 1 }.distinct()
    }

    /** The name of a song and of who sings it, as they can stand below a photo. */
    fun shown(title: String, author: String): Pair<String, String> {
        val parts = title.replace(brackets, " ").ifBlank { title }.split(separator).map { it.replace(noise, " ").tidy() }.filter { it.isNotEmpty() }.ifEmpty { listOf(title.trim()) }
        val name = author.replace(channel, " ").tidy()
        if (parts.size < 2) return parts.first() to name
        // Whoever is named beside the song sings it, on whichever side that is. Otherwise singers come first.
        val singer = parts.take(2).firstOrNull { name.isNotEmpty() && (words(it).all(words(name)::contains) || words(name).all(words(it)::contains)) } ?: parts.first()
        return parts.first { it !== singer } to singer
    }

    /** Whether a song called [found] can be the one in [title]. */
    fun fits(found: String, title: String): Boolean {
        val wanted = words(title)
        val name = found.replace(brackets, " ").ifBlank { found }
        val words = words(name)
        return words.isNotEmpty() && words.count { it in wanted } * 2 >= words.size || soundsLike(name, title)
    }

    /** Arabic songs are often written down in Latin letters, such as "Tamally Maak". Vowels differ too much to count. */
    private fun soundsLike(found: String, title: String): Boolean {
        if (found.any(::isArabic) == title.any(::isArabic)) return false
        val sounds = sounds(found)
        return sounds.length >= LEAST_SOUNDS && sounds in sounds(title)
    }

    private fun isArabic(letter: Char) = letter in '\u0600'..'\u06FF'

    private fun sounds(text: String): String {
        val letters = plain(text).mapNotNull(sounds::get)
        return letters.filterIndexed { index, letter -> index == 0 || letters[index - 1] != letter }.joinToString("")
    }

    // Letters that people swap when they write one alphabet with the other count as the same.
    private val sounds = buildMap {
        mapOf(
            'b' to "بbp", 't' to "تطt", 's' to "ثسشصs", 'g' to "جغgj", 'k' to "خقكkqc", 'd' to "دضd", 'z' to "ذزظz",
            'r' to "رr", 'f' to "فfv", 'l' to "لl", 'm' to "مm", 'n' to "نn",
        ).forEach { (sound, letters) -> letters.forEach { put(it, sound) } }
    }

    private const val LEAST_SOUNDS = 3

    fun words(text: String): Set<String> = plain(text).replace("'", "").replace("’", "").split(others).filter { it.isNotEmpty() }.toSet()

    private fun String.tidy() = trim { !it.isLetterOrDigit() }.replace(Regex("""\s+"""), " ")
}

/** Asks lrclib.net for the words of a song, and keeps the answer on the phone. It only gets the names. */
class LyricsFinder(
    private val folder: File,
    /** The words that are written in a song on the phone. */
    private val inside: suspend (Track) -> String? = { null },
    private val read: suspend (address: String) -> String = Web::text,
) {
    // Until the app is closed. Somebody may add them by the next time.
    private val without: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    private fun file(track: Track, kind: String) = File(folder, "${Web.hash(track.key).take(24)}$kind")

    /** Goes up when the person changes the words of a song, so that the screen shows the new ones. */
    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes.asStateFlow()

    /** Shows [lyrics] with [track] from now on, or with null again what can be found. */
    suspend fun use(track: Track, lyrics: Lyrics?) {
        withContext(Dispatchers.IO) { if (lyrics == null) file(track, OWN).delete() else JsonLyrics(file(track, OWN)).write(lyrics) }
        _changes.value++
    }

    /** Whether the person chose the words of [track]. */
    suspend fun isOwn(track: Track): Boolean = withContext(Dispatchers.IO) { file(track, OWN).exists() }

    /** How much later the lines of [track] come than they say, in milliseconds. */
    suspend fun delay(track: Track): Long = withContext(Dispatchers.IO) {
        try {
            file(track, DELAY).takeIf { it.exists() }?.readText()?.toLongOrNull()
        } catch (_: IOException) {
            null
        } ?: 0
    }

    suspend fun delay(track: Track, ms: Long) = withContext(Dispatchers.IO) {
        try {
            folder.mkdirs()
            if (ms == 0L) file(track, DELAY).delete() else file(track, DELAY).writeText("$ms")
        } catch (_: IOException) {
            // It is right again until the app is closed.
        }
        Unit
    }

    /** Null when nobody wrote them down yet. */
    @Throws(IOException::class)
    suspend fun of(track: Track): Lyrics? {
        withContext(Dispatchers.IO) { JsonLyrics(file(track, OWN)).read() }?.let { return it }
        inside(track)?.let(Lyrics::of)?.let { return it }
        if (track.key in without) return null
        val file = JsonLyrics(file(track, ".json"))
        withContext(Dispatchers.IO) { file.read() }?.let { return it }
        for (question in SongNames.questions(track.title, track.author).take(MOST_QUESTIONS)) {
            val answer = read("https://lrclib.net/api/search?q=${URLEncoder.encode(question, "UTF-8")}")
            val found = choose(answer, "${track.title} ${track.author}", track.seconds) ?: continue
            withContext(Dispatchers.IO) { file.write(found) }
            return found
        }
        without += track.key
        return null
    }

    private class JsonLyrics(private val file: File) {
        fun read(): Lyrics? = try {
            if (file.exists()) Lyrics(JSONArray(file.readText()).mapObjects { LyricsLine(it.optLong("at", -1).takeIf { at -> at >= 0 }, it.optString("text")) }) else null
        } catch (_: Exception) {
            null
        }

        fun write(lyrics: Lyrics) {
            try {
                file.parentFile?.mkdirs()
                file.writeText(lyrics.lines.toJsonArray { JSONObject().putOpt("at", it.atMs).put("text", it.text) }.toString())
            } catch (_: IOException) {
                // They are only asked for again.
            }
        }
    }

    companion object {
        private const val MOST_QUESTIONS = 3
        private const val OWN = "-own.json"
        private const val DELAY = "-delay"

        /** Lines for a longer or shorter recording would come at the wrong time. */
        private const val SAME_SECONDS = 4

        /** Timed lyrics that fit the length, or else the words alone. */
        fun choose(answer: String, title: String, seconds: Int?): Lyrics? {
            fun distance(json: JSONObject) = if (seconds == null) 0.0 else abs(json.optDouble("duration", 0.0) - seconds)
            fun isSame(json: JSONObject) = SongNames.fits(json.optString("trackName"), title) &&
                // Different songs often have the same name.
                (SongNames.fits(json.optString("artistName"), title) || seconds != null && distance(json) <= SAME_SECONDS)
            val found = JSONArray(answer).mapObjects { it }.filter(::isSame)
            val timed = found.filter { it.text("syncedLyrics") != null }.minByOrNull(::distance)
            timed?.takeIf { distance(it) <= SAME_SECONDS }?.let { best -> Lyrics.timed(best.text("syncedLyrics")!!).takeIf { it.isTimed }?.let { return it } }
            return found.filter { it.text("plainLyrics") != null }.minByOrNull(::distance)?.text("plainLyrics")?.let(Lyrics::plain)
        }
    }
}
