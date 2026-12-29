package app.videohook.edit

import app.videohook.data.LyricsLine
import app.videohook.data.mapObjects
import app.videohook.data.toJsonArray
import org.json.JSONObject

/** What a photo stands in while a song plays. Each has a color of its own in [tint] that can be changed. */
enum class Scene(val tint: Long, val look: Shows = Shows.THING) {
    VINYL(0xFFE0A24A), SLEEVE(0xFFD9705A), DISC(0xFF9FB8E8), PLAYER(0xFFFFFFFF, Shows.CARD), PHONE(0xFF2B2F3A, Shows.CARD), CASSETTE(0xFFE4B04F), RADIO(0xFF9A5B34), TV(0xFFC2703D),
    GRAMOPHONE(0xFFD8A646), POLAROID(0xFFF7F2E7), NEON(0xFFFF4D8D), RING(0xFFFFFFFF), HEADPHONES(0xFF6E7BF2), HEART(0xFFE4576B), ARCH(0xFF12403C), MOON(0xFFF6E3B0),
    GLOBE(0xFF8C5A3C), GOLD(0xFFD7AE57), FILM(0xFF15181B), TICKET(0xFFF2E3C6), CONCERT(0xFF8B5CF6), COVER(0xFFF6D27A, Shows.PHOTO), FULL(0xFFFFFFFF, Shows.PHOTO), PAGE(0xFF1E3A3A, Shows.CARD);

    /** Whether waves can go around the photo. */
    val isRound get() = this in listOf(VINYL, DISC, GRAMOPHONE, RING, HEADPHONES, MOON, GLOBE, NEON)

    /** Whether the photo is as large as the video, so that it can move, and the people in it before everything else. */
    val isWhole get() = look == Shows.PHOTO

    /** Where the name of the song goes: below the [THING] that holds the photo, on the [CARD] with it, or over the [PHOTO] itself. */
    enum class Shows { THING, CARD, PHOTO }
}

/** How the sound can be seen. */
enum class Ripple(val isRound: Boolean = false) { NONE, BARS, MIRROR, DOTS, LINE, RING(true), HALO(true), CIRCLES(true) }

/** How the words of the song are shown while they are sung. */
enum class Verse { NONE, LINE, FILL, THREE, WORDS, LARGE, PAGE }

/** One line of the song, in the time of the video. */
data class SungLine(val fromMs: Long, val toMs: Long, val text: String)

/** A photo that is shown while a song plays, in place of everything that a video with many clips has. */
data class SongPhoto(
    val scene: Scene = Scene.VINYL,
    /** The color of the scene, or 0 for its own. */
    val tint: Int = 0,
    val ripple: Ripple = Ripple.MIRROR,
    val verse: Verse = Verse.LINE,
    /** The words of the whole song, by the time in it. Lines without a time share the part that is heard. */
    val lines: List<LyricsLine> = emptyList(),
    /** How much later the lines come than they say. */
    val lateMs: Long = 0,
    val title: String = "",
    val singer: String = "",
    val face: Face = Face.READEX,
    val ink: Ink = Ink.PLAIN,
    /** The color of the words of the song. */
    val color: Int = Words.WHITE,
    /** How large the words of the song are, where 1 is usual. */
    val size: Float = 1f,
    /** How far up the words of the song are: 0 is where the scene has them, and 1 is at the top. */
    val up: Float = 0f,
    /** The people in the photo move before what is behind them. */
    val depth: Boolean = false,
) {
    val color1: Int get() = if (tint == 0) scene.tint.toInt() else tint

    /** A wave around the photo needs a scene where that is round. */
    val shownRipple: Ripple get() = if (ripple.isRound && !scene.isRound) Ripple.MIRROR else ripple

    val isDeep: Boolean get() = depth && scene.isWhole

    /** The lines that are sung while the song plays from [fromMs] on for [lengthMs]. */
    fun sung(fromMs: Long, lengthMs: Long): List<SungLine> {
        val timed = lines.filter { it.atMs != null }
        if (timed.isEmpty()) return shared(lengthMs)
        return timed.mapIndexedNotNull { index, line ->
            val from = line.atMs!! + lateMs - fromMs
            val next = timed.getOrNull(index + 1)?.let { it.atMs!! + lateMs - fromMs } ?: (from + LONGEST_MS)
            val to = minOf(next, from + LONGEST_MS, lengthMs)
            if (line.text.isBlank() || to - from.coerceAtLeast(0) < LEAST_MS) null else SungLine(from.coerceAtLeast(0), to, line.text.trim())
        }
    }

    /** Nobody knows when they are sung, so the longer ones are shown longer. */
    private fun shared(lengthMs: Long): List<SungLine> {
        val said = lines.map { it.text.trim() }.filter(String::isNotEmpty).take((lengthMs / LEAST_SHARED_MS).toInt().coerceAtLeast(1))
        val whole = said.sumOf { it.length + 6 }.coerceAtLeast(1)
        var at = lateMs.coerceIn(0, lengthMs / 2)
        val room = lengthMs - at
        return said.map { text ->
            val from = at
            at += room * (text.length + 6) / whole
            SungLine(from, at, text)
        }
    }

    /** All of the words, one line below the other, as they can be written by hand. */
    val text: String get() = lines.joinToString("\n") { it.text }

    /** With [text] in place of the words that were there. Lines keep their times as far as they are still the same ones, and new ones share the time between them. */
    fun rewritten(text: String): SongPhoto {
        val new = text.trim('\n').lines().map(String::trim)
        if (new.all(String::isEmpty)) return copy(lines = emptyList())
        if (lines.none { it.atMs != null }) return copy(lines = new.filter(String::isNotEmpty).map { LyricsLine(null, it) })
        val same = lines.zip(new).takeWhile { (old, now) -> old.text == now }.size
        val left = minOf(lines.size, new.size) - same
        val sameAfter = (0 until left).takeWhile { lines[lines.lastIndex - it].text == new[new.lastIndex - it] }.size
        val gone = lines.subList(same, lines.size - sameAfter)
        val come = new.subList(same, new.size - sameAfter)
        val timed = if (gone.size == come.size) {
            gone.zip(come) { old, now -> old.copy(text = now) }
        } else {
            val from = gone.firstOrNull()?.atMs ?: lines.getOrNull(same - 1)?.atMs?.plus(LEAST_SHARED_MS) ?: 0
            val to = lines.getOrNull(lines.size - sameAfter)?.atMs ?: maxOf((gone.lastOrNull()?.atMs ?: from) + USUAL_LINE_MS, from + come.size * USUAL_LINE_MS)
            come.mapIndexed { index, now -> LyricsLine(from + (to - from).coerceAtLeast(0) * index / come.size, now) }
        }
        return copy(lines = lines.take(same) + timed + lines.takeLast(sameAfter))
    }

    fun toJson(): JSONObject = JSONObject().put("scene", scene.name).put("tint", tint).put("ripple", ripple.name).put("verse", verse.name)
        .put("lines", lines.toJsonArray { JSONObject().putOpt("at", it.atMs).put("text", it.text) }).put("late", lateMs).put("title", title).put("singer", singer)
        .put("face", face.name).put("ink", ink.name).put("color", color).put("size", size.toDouble()).put("up", up.toDouble()).put("depth", depth)

    companion object {
        /** Nobody sings a line for longer than this without a pause. */
        const val LONGEST_MS = 9_000L
        private const val LEAST_MS = 250L
        private const val LEAST_SHARED_MS = 1_400L
        private const val USUAL_LINE_MS = 3_000L

        /** How long such a video can be. The first is what most places for short videos like. */
        val LENGTHS = listOf(15, 30, 60)
        const val USUAL_MS = 30_000L

        fun fromJson(json: JSONObject) = SongPhoto(
            scene = json.one("scene", Scene.VINYL), tint = json.optInt("tint"), ripple = json.one("ripple", Ripple.MIRROR), verse = json.one("verse", Verse.LINE),
            lines = json.optJSONArray("lines").mapObjects { LyricsLine(if (it.has("at")) it.optLong("at") else null, it.optString("text")) }, lateMs = json.optLong("late"),
            title = json.optString("title"), singer = json.optString("singer"), face = json.one("face", Face.READEX), ink = json.one("ink", Ink.PLAIN),
            color = json.optInt("color", Words.WHITE), size = json.float("size", 1f), up = json.float("up", 0f), depth = json.optBoolean("depth"),
        )
    }
}

/** Lets [song] be heard with the photo. The video is as long as before, or as the whole song. */
fun Project.sings(song: Song, title: String, singer: String): Project {
    val long = minOf(if (this.song == null) SongPhoto.USUAL_MS else lengthMs, song.lengthMs)
    return copy(
        song = song.copy(fadeInMs = SONG_FADE_IN_MS, fadeOutMs = SONG_FADE_OUT_MS), clips = clips.map { it.lasting(long) },
        songPhoto = (songPhoto ?: SongPhoto()).copy(title = title, singer = singer, lines = emptyList(), lateMs = 0),
    )
}

/** With a video that lasts [ms] as far as the song is that long, and with as much of the song as fits. */
fun Project.heardFor(ms: Long): Project {
    val long = minOf(ms, song?.lengthMs ?: ms)
    return copy(clips = clips.map { it.lasting(long) }, song = song?.let { it.copy(fromMs = it.fromMs.coerceIn(0, (it.lengthMs - long).coerceAtLeast(0))) })
}

/** With the words that were found for the song. Without times, only about those that are heard are of use. */
fun Project.sung(found: List<LyricsLine>, lateMs: Long): Project {
    val photo = songPhoto ?: return this
    val song = song ?: return this
    if (found.any { it.atMs != null }) return copy(songPhoto = photo.copy(lines = found, lateMs = lateMs))
    val said = found.filter { it.text.isNotBlank() }
    val from = (said.size * song.fromMs / song.lengthMs.coerceAtLeast(1)).toInt().coerceIn(0, (said.size - 1).coerceAtLeast(0))
    val count = kotlin.math.ceil(said.size * lengthMs / song.lengthMs.coerceAtLeast(1).toDouble()).toInt().coerceAtLeast(1)
    return copy(songPhoto = photo.copy(lines = said.drop(from).take(count), lateMs = 0))
}

private const val SONG_FADE_IN_MS = 400L
private const val SONG_FADE_OUT_MS = 1_500L
