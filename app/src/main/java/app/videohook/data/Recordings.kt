package app.videohook.data

import android.text.format.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** What someone said and nobody sang. Android lists these with the songs. */
enum class Recording { WHATSAPP, CALL, VOICE }

private val calls = Regex("call[ _-]?rec.*|calls?", RegexOption.IGNORE_CASE)
private val voices = Regex(".*voice notes|(voice|sound)[ _-]?rec.*|recordings?", RegexOption.IGNORE_CASE)

/** PTT is what was spoken into WhatsApp, and AUD any other sound that was sent. */
private val sent = Regex("(PTT|AUD)-(\\d{8})-WA\\d+.*", RegexOption.IGNORE_CASE)

/** Tells by its place on the phone and its name whether a sound is a recording. Null for a song. */
fun recordingOf(folder: String, name: String, artist: String?): Recording? {
    val folders = folder.split('/')
    val message = sent.matchEntire(name)
    val spoken = folders.any(voices::matches)
    return when {
        message != null && message.groupValues[1].equals("PTT", ignoreCase = true) -> Recording.WHATSAPP
        // There are several of them, such as WhatsApp Business. People send each other songs too, and those say who sings.
        message != null || folders.any { "whatsapp" in it.lowercase() } -> Recording.WHATSAPP.takeIf { spoken || artist == null }
        folders.any(calls::matches) -> Recording.CALL
        spoken -> Recording.VOICE
        else -> null
    }
}

/** When a sound came with WhatsApp. Without [exact], only the day is known. */
data class SentAt(val seconds: Long, val exact: Boolean)

/** Reads and writes times for any number of files. For one thread only, as Java's formats are. */
class SentTimes(private val locale: Locale, now: Long = System.currentTimeMillis()) {
    private val days = SimpleDateFormat("yyyyMMdd", Locale.US).apply { isLenient = false }
    private val year = yearOf(now)
    private val formats = mutableMapOf<String, SimpleDateFormat>()

    /**
     * WhatsApp writes the day into the [name] of a file. One of the [times] that Android knows, in seconds,
     * also tells the hour, unless the file was copied from another phone since then.
     */
    fun of(name: String, vararg times: Long): SentAt? {
        val day = sent.matchEntire(name)?.groupValues?.get(2) ?: return null
        times.firstOrNull { days.format(Date(it * 1000)) == day }?.let { return SentAt(it, exact = true) }
        return runCatching { days.parse(day) }.getOrNull()?.let { SentAt(it.time / 1000, exact = false) }
    }

    /** Such as "1 December, 8:15 PM", which says more than the name of the file. */
    fun text(at: SentAt): String {
        val parts = "dMMMM" + (if (yearOf(at.seconds * 1000) == year) "" else "y") + if (at.exact) "hmma" else ""
        val format = formats.getOrPut(parts) { SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, parts), locale) }
        return format.format(Date(at.seconds * 1000)).withPlainDigits()
    }

    private fun yearOf(ms: Long) = Calendar.getInstance().apply { timeInMillis = ms }.get(Calendar.YEAR)
}

/** Such as "December 2026", for a time in [seconds]. */
fun monthText(seconds: Long, locale: Locale): String =
    SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "LLLLy"), locale).format(Date(seconds * 1000)).withPlainDigits()

/** The same digits as everywhere else in the app. */
fun String.withPlainDigits() = map { if (it.isDigit()) '0' + it.digitToInt() else it }.joinToString("")
