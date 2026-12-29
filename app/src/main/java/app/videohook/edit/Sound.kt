package app.videohook.edit

import app.videohook.data.text
import kotlin.math.roundToLong
import org.json.JSONObject

/** Something that is heard for a while, together with the song and the clips. */
data class Sound(
    val address: String,
    val title: String,
    val kind: Kind,
    /** The whole file. */
    val lengthMs: Long,
    val fromMs: Long = 0,
    /** How much of the file is used, before [speed]. */
    val takeMs: Long = lengthMs,
    /** When it begins in the project. */
    val atMs: Long = 0,
    val volume: Float = 1f,
    val fadeInMs: Long = 0,
    val fadeOutMs: Long = 0,
    /** For the sound of a clip that ran faster or slower. */
    val speed: Float = 1f,
    /** Only voices are heard, without the noise around them. */
    val clean: Boolean = false,
) {
    enum class Kind { MUSIC, EFFECT, VOICE, VIDEO }

    val heardMs: Long get() = (takeMs / speed).roundToLong()
    val endMs: Long get() = atMs + heardMs

    /** Not longer than up to [ms]. Null when nothing is left. */
    fun until(ms: Long): Sound? {
        if (endMs <= ms) return this
        val left = ms - atMs
        return if (left < LEAST_MS) null else copy(takeMs = (left * speed).roundToLong().coerceAtMost(takeMs))
    }

    fun toJson(): JSONObject = JSONObject().put("address", address).put("title", title).put("kind", kind.name).put("length", lengthMs).put("from", fromMs).put("take", takeMs)
        .put("at", atMs).put("volume", volume.toDouble()).put("fadeIn", fadeInMs).put("fadeOut", fadeOutMs).put("speed", speed.toDouble()).put("clean", clean)

    companion object {
        const val LEAST_MS = 60L
        const val LONGEST_FADE_MS = 5_000L

        fun fromJson(json: JSONObject): Sound? {
            val length = json.optLong("length").takeIf { it > 0 } ?: return null
            return Sound(
                address = json.text("address") ?: return null, title = json.optString("title"), kind = json.one("kind", Kind.MUSIC), lengthMs = length,
                fromMs = json.optLong("from"), takeMs = json.optLong("take", length), atMs = json.optLong("at"), volume = json.float("volume", 1f),
                fadeInMs = json.optLong("fadeIn"), fadeOutMs = json.optLong("fadeOut"), speed = json.float("speed", 1f).takeIf { it > 0 } ?: 1f,
                clean = json.optBoolean("clean"),
            )
        }
    }
}

/** As few rows as it takes for no two sounds of a row to be heard at once. Each row is in order. */
fun List<Sound>.rows(): List<List<Sound>> {
    val rows = mutableListOf<MutableList<Sound>>()
    for (sound in sortedBy(Sound::atMs)) rows.firstOrNull { it.last().endMs <= sound.atMs }?.add(sound) ?: rows.add(mutableListOf(sound))
    return rows
}

/** The row of each sound among [rows], in the order that the sounds have here. */
fun List<Sound>.lanes(): List<Int> {
    val ends = mutableListOf<Long>()
    val lanes = IntArray(size)
    for (index in indices.sortedBy { this[it].atMs }) {
        val free = ends.indexOfFirst { it <= this[index].atMs }
        if (free < 0) ends += this[index].endMs else ends[free] = this[index].endMs
        lanes[index] = if (free < 0) ends.lastIndex else free
    }
    return lanes.asList()
}
