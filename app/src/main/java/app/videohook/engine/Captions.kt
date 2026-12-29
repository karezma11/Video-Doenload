package app.videohook.engine

import java.net.URI
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Words to show while a video plays, from [fromMs] until [toMs]. */
data class Cue(val fromMs: Long, val toMs: Long, val text: String)

/** Subtitles a site has in the language called [code]. [machine] ones were made by a computer. */
data class CaptionTrack(val code: String, val machine: Boolean, val address: String, val isList: Boolean = false)

/** Reads the lines that [YtDlpArgs.captions] asks yt-dlp to print, and the subtitles themselves. */
object Captions {
    // The first is the easiest to read well. YouTube repeats lines in the others.
    private val kinds = listOf("srv1", "vtt", "srt")

    /** One for each language, written by people if there are any. The languages in [first] come first. */
    fun tracks(output: String, first: List<String>): List<CaptionTrack> {
        val written = json(output, YtDlpArgs.CAPTIONS)?.let { all ->
            all.keys().asSequence().filter { it != "live_chat" }.mapNotNull { code -> track(code, false, all.optJSONArray(code)) }.toList()
        }.orEmpty()
        val made = output.lineSequence().filter { it.startsWith(YtDlpArgs.MACHINE_CAPTIONS) }.mapNotNull { line ->
            val (code, list) = line.removePrefix(YtDlpArgs.MACHINE_CAPTIONS).split(' ', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
            track(code, true, try { JSONArray(list) } catch (_: JSONException) { null })
        }
        fun language(code: String) = code.substringBefore('-').lowercase()
        val known = written.map { language(it.code) }.toSet()
        return (written + made.filter { language(it.code) !in known })
            .sortedBy { track -> first.indexOf(language(track.code)).takeIf { it >= 0 } ?: first.size }
    }

    private fun track(code: String, machine: Boolean, list: JSONArray?): CaptionTrack? {
        val forms = (0 until (list?.length() ?: 0)).mapNotNull { list!!.optJSONObject(it) }
        val form = kinds.firstNotNullOfOrNull { kind -> forms.firstOrNull { it.optString("ext") == kind && it.optString("url").startsWith("http") } } ?: return null
        return CaptionTrack(code, machine, form.getString("url"), isList = form.optString("protocol").startsWith("m3u8"))
    }

    private fun json(output: String, prefix: String): JSONObject? = output.lineSequence().firstOrNull { it.startsWith(prefix) }?.let {
        try {
            JSONObject(it.removePrefix(prefix))
        } catch (_: JSONException) {
            null
        }
    }

    /** The addresses in an HLS list of subtitles. */
    fun pieces(address: String, list: String): List<String> =
        list.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.map { URI(address).resolve(it).toString() }

    private val xml = Regex("""<text start="([\d.]+)"(?: dur="([\d.]+)")?[^>]*>(.*?)</text>""", RegexOption.DOT_MATCHES_ALL)
    private val times = Regex("""(?:(\d+):)?(\d{1,2}):(\d{1,2})[.,](\d{3})\s*-->\s*(?:(\d+):)?(\d{1,2}):(\d{1,2})[.,](\d{3})""")
    private val marks = Regex("""<[^>]*>|\{\\[^}]*\}""")

    private val script = Regex("""^Dialogue:\s*(.*)$""", RegexOption.IGNORE_CASE)
    private val scriptTime = Regex("""(\d+):(\d{1,2}):(\d{1,2})[.:](\d{1,3})""")

    /** Understands YouTube's own form, WebVTT, SubRip, and the scripts (ASS and SSA) that many series come with. Two lines never overlap, since they would hide each other. */
    fun read(text: String): List<Cue> {
        val cues = if ("-->" in text) lines(text) else if ("Dialogue:" in text) script(text) else xml.findAll(text).map { match ->
            val (start, length, words) = match.destructured
            val from = (start.toDouble() * 1000).toLong()
            Cue(from, from + ((length.toDoubleOrNull() ?: 3.0) * 1000).toLong(), clean(words))
        }.toList()
        val sorted = cues.filter { it.text.isNotEmpty() && it.toMs > it.fromMs }.sortedBy { it.fromMs }
        // Lines that start together belong together.
        return sorted.groupBy { it.fromMs }.values.map { same -> Cue(same.first().fromMs, same.maxOf { it.toMs }, same.map { it.text }.distinct().joinToString("\n")) }
            .let { all -> all.mapIndexed { index, cue -> all.getOrNull(index + 1)?.let { cue.copy(toMs = minOf(cue.toMs, it.fromMs)) } ?: cue } }
    }

    private fun lines(text: String): List<Cue> {
        val lines = text.lines()
        return lines.mapIndexedNotNull { index, line ->
            val match = times.find(line) ?: return@mapIndexedNotNull null
            val parts = match.groupValues.drop(1).map { it.toLongOrNull() ?: 0 }
            fun at(i: Int) = ((parts[i] * 60 + parts[i + 1]) * 60 + parts[i + 2]) * 1000 + parts[i + 3]
            Cue(at(0), at(4), clean(lines.drop(index + 1).takeWhile { it.isNotBlank() && "-->" !in it }.joinToString("\n")))
        }
    }

    /** The words of a script come last, and can have commas in them. How many things stand before them is written above. */
    private fun script(text: String): List<Cue> {
        val lines = text.substringAfter("[Events]").lines().map { it.trim() }
        val names = lines.firstOrNull { it.startsWith("Format:", ignoreCase = true) }?.substringAfter(':')?.split(',')?.map { it.trim().lowercase() } ?: SCRIPT_NAMES
        val (start, end) = names.indexOf("start") to names.indexOf("end")
        fun at(time: String?): Long? = scriptTime.find(time.orEmpty())?.destructured?.let { (hours, minutes, seconds, rest) ->
            ((hours.toLong() * 60 + minutes.toLong()) * 60 + seconds.toLong()) * 1000 + rest.padEnd(3, '0').toLong()
        }
        return lines.mapNotNull { line ->
            val parts = script.find(line)?.groupValues?.get(1)?.split(',', limit = names.size) ?: return@mapNotNull null
            // Signs and pictures are drawn with the same lines.
            val words = parts.getOrNull(names.size - 1)?.takeUnless { drawing.containsMatchIn(it) } ?: return@mapNotNull null
            Cue(at(parts.getOrNull(start)) ?: return@mapNotNull null, at(parts.getOrNull(end)) ?: return@mapNotNull null, clean(words.replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " ")))
        }
    }

    private val drawing = Regex("""\{[^}]*\\p[1-9]""")
    private val SCRIPT_NAMES = listOf("layer", "start", "end", "style", "name", "marginl", "marginr", "marginv", "effect", "text")

    private fun clean(words: String): String {
        var text = words.replace(marks, "")
        // YouTube writes "&amp;#39;" for an apostrophe.
        repeat(2) {
            text = text.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&nbsp;", " ")
                .replace(Regex("&#(\\d+);")) { match ->
                    match.groupValues[1].toIntOrNull()?.takeIf(Character::isValidCodePoint)?.let { String(Character.toChars(it)) }.orEmpty()
                }
        }
        return text.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
    }

    /** What to show at [positionMs]. */
    fun at(cues: List<Cue>, positionMs: Long): String? {
        val place = cues.binarySearch { it.fromMs.compareTo(positionMs) }.let { if (it >= 0) it else -it - 2 }
        return cues.getOrNull(place)?.takeIf { positionMs < it.toMs }?.text
    }
}
