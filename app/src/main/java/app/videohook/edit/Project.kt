package app.videohook.edit

import app.videohook.data.mapObjects
import app.videohook.data.text
import app.videohook.data.toJsonArray
import kotlin.math.abs
import kotlin.math.roundToLong
import org.json.JSONArray
import org.json.JSONObject

/** The size of a finished video, with [width] being how wide it is at full quality. */
enum class Shape(val width: Int, val height: Int) {
    TALL(1080, 1920), PORTRAIT(1080, 1350), SQUARE(1080, 1080), WIDE(1920, 1080);

    val ratio get() = width.toFloat() / height
}

/** How a picture moves while it is shown. */
enum class Motion {
    NONE, ZOOM_IN, ZOOM_OUT, PAN, RISE, PUNCH, PULSE, SHAKE, FLOAT, LEFT, SINK, DROP, SPIN_IN, HEARTBEAT, STEPS, SWING, LEAN, TIP, JITTER, HANDHELD, DOLLY
}

/** How a clip takes the place of the one before it. */
enum class Cut(val ms: Long) {
    NONE(0), DISSOLVE(600), BLACK(700), FLASH(350), PUSH(450), WHIP(360), ZOOM(420), SPIN(460), GLITCH(320), WIPE(700), CIRCLE(600),
    LIFT(480), DROP(620), COVER(560), DOORS(620), BLINDS(700), SLICES(620), TILES(760), PIXELS(560), RIPPLE(760), INK(900), BURN(900), HEART(760),
    CLOCK(700), SLANT(620), CUBE(660), FLIP(620), BLUR(520), SWIRL(680), TEAR(760), FLARE(620), STROBE(420), FISHEYE(500), SHUTTER(460), PAGE(820),
}

/** What is done to the picture of a clip itself, all the time or with the beat. */
enum class Effect {
    NONE, SPLIT, MIRROR, TRIPLE, QUAD, FISHEYE, KALEIDO, WAVE, PIXELS, EDGES, SKETCH, COMIC, BLOOM, RUSH, REVEAL, FOCUS, SWEEP, RAIN, STROBE, TILT, DREAM, SPLASH,
    NEGATIVE, PRISM, DUOTONE, SPOTLIGHT, SCAN, OLD_FILM, ECHO,
}

/** The color of effects that need one, when the project has none. */
const val EFFECT_TINT = 0xFFFF5C8A.toInt()

/** How fast a clip runs, in [speeds] of parts of the file that are equally long. */
enum class Pace(vararg val speeds: Float) {
    EVEN(1f),

    /** Fast, slow in the middle, and fast again. */
    WAVE(2.6f, 2.3f, 1.7f, 1.05f, 0.66f, 0.5f, 0.5f, 0.66f, 1.05f, 1.7f, 2.3f, 2.6f),

    /** Runs in fast and stays on the moment. */
    LAND(2.7f, 2.6f, 2.3f, 1.8f, 1.2f, 0.75f, 0.55f, 0.5f, 0.5f, 0.5f),

    /** Lingers for a moment and takes off. */
    LAUNCH(0.5f, 0.5f, 0.5f, 0.55f, 0.75f, 1.2f, 1.8f, 2.3f, 2.6f, 2.7f);

    /** How long a second of the file is shown. */
    val stretch: Float get() = speeds.sumOf { 1.0 / it }.toFloat() / speeds.size
}

/** What a picture without the shape of the video does with the empty space. */
enum class Fill { CROP, BLUR }

/** One video or photo in a project. */
data class Clip(
    val address: String,
    val photo: Boolean,
    /** The whole file. For a photo, only how long it can be shown. */
    val lengthMs: Long,
    val fromMs: Long = 0,
    /** How much of the file is used, before [speed] and [pace]. */
    val takeMs: Long = lengthMs,
    val speed: Float = 1f,
    val pace: Pace = Pace.EVEN,
    val volume: Float = 1f,
    val fill: Fill = Fill.CROP,
    /** Which side of a picture stays when the others are cropped: from -1 to 1. */
    val focus: Float = 0f,
    val motion: Motion = Motion.NONE,
    val cut: Cut = Cut.NONE,
    val effect: Effect = Effect.NONE,
) {
    /** How long it is on the screen. */
    val shownMs: Long get() = if (photo) takeMs else (takeMs * pace.stretch / speed).roundToLong()

    /** Shown for [ms], as far as the file is long enough. */
    fun lasting(ms: Long): Clip {
        if (photo) return copy(takeMs = ms.coerceIn(SHORTEST_MS, LONGEST_PHOTO_MS))
        val take = (ms * speed / pace.stretch).roundToLong().coerceIn(minOf(SHORTEST_MS, lengthMs), lengthMs)
        return copy(takeMs = take, fromMs = fromMs.coerceAtMost(lengthMs - take))
    }

    fun toJson(): JSONObject = JSONObject().put("address", address).put("photo", photo).put("length", lengthMs).put("from", fromMs).put("take", takeMs)
        .put("speed", speed.toDouble()).put("pace", pace.name).put("volume", volume.toDouble()).put("fill", fill.name)
        .put("focus", focus.toDouble()).put("motion", motion.name).put("cut", cut.name).put("effect", effect.name)

    companion object {
        const val SHORTEST_MS = 200L
        const val LONGEST_PHOTO_MS = 60_000L

        fun photo(address: String, ms: Long = 3_000) = Clip(address, photo = true, lengthMs = LONGEST_PHOTO_MS, takeMs = ms)

        fun video(address: String, lengthMs: Long) = Clip(address, photo = false, lengthMs = lengthMs)

        fun fromJson(json: JSONObject): Clip? {
            return Clip(
                address = json.text("address") ?: return null, photo = json.optBoolean("photo"),
                lengthMs = json.optLong("length").takeIf { it > 0 } ?: return null,
                fromMs = json.optLong("from"), takeMs = json.optLong("take"), speed = json.float("speed", 1f), pace = json.one("pace", Pace.EVEN),
                volume = json.float("volume", 1f), fill = json.one("fill", Fill.CROP), focus = json.float("focus", 0f),
                motion = json.one("motion", Motion.NONE), cut = json.one("cut", Cut.NONE), effect = json.one("effect", Effect.NONE),
            )
        }
    }
}

enum class Face { READEX, TAJAWAL, REEM, AMIRI, RUQAA, LALEZAR, RAKKAS, MARHEY, ALEXANDRIA, MESSIRI, LEMONADA, KATIBEH, BLAKA, QAHIRI }

enum class Ink { PLAIN, BOX, TAG, OUTLINE, GLOW, HOLLOW, GOLD, SILVER, SUNSET, SHADOW, MARKER, BUBBLE, UNDERLINE, GLASS }

/** How words come in. With [WORDS] one follows the other, [LINES] shows one line at a time, and [TYPE] writes letter by letter. */
enum class Entry { NONE, FADE, RISE, POP, SLIDE, WORDS, LINES, TYPE, DROP, STAMP, WIPE, SPIN, SWING, FLICKER, BEAT }

/** Words over the video. */
data class Words(
    val text: String,
    val face: Face = Face.READEX,
    val ink: Ink = Ink.PLAIN,
    val color: Int = WHITE,
    /** The height of a letter, as a part of the video's shorter side. */
    val size: Float = 0.075f,
    /** The middle of the words, from the left and from the top. */
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val entry: Entry = Entry.FADE,
    /** The clip they belong to. They are shown as long as it is, whatever [fromMs] and [toMs] say. */
    val clip: Int? = null,
    /** Below 0, counted from the end of the video. */
    val fromMs: Long = 0,
    /** 0 is the end of the video. */
    val toMs: Long = 0,
) {
    fun toJson(): JSONObject = JSONObject().put("text", text).put("face", face.name).put("ink", ink.name).put("color", color).put("size", size.toDouble())
        .put("x", x.toDouble()).put("y", y.toDouble()).put("entry", entry.name).putOpt("clip", clip).put("from", fromMs).put("to", toMs)

    companion object {
        const val WHITE = -1

        fun fromJson(json: JSONObject) = Words(
            text = json.optString("text"), face = json.one("face", Face.READEX), ink = json.one("ink", Ink.PLAIN), color = json.optInt("color", WHITE),
            size = json.float("size", 0.075f), x = json.float("x", 0.5f), y = json.float("y", 0.5f), entry = json.one("entry", Entry.FADE),
            clip = if (json.has("clip")) json.optInt("clip") else null, fromMs = json.optLong("from"), toMs = json.optLong("to"),
        )
    }
}

/** What plays under the video. */
data class Song(
    val address: String,
    val title: String,
    val lengthMs: Long,
    val fromMs: Long = 0,
    val volume: Float = 1f,
    /** When its beats come, in the song itself. Empty until someone has listened for them. */
    val beats: List<Long> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject().put("address", address).put("title", title).put("length", lengthMs).put("from", fromMs)
        .put("volume", volume.toDouble()).put("beats", JSONArray(beats))

    companion object {
        fun fromJson(json: JSONObject): Song? {
            val beats = json.optJSONArray("beats")
            return Song(
                address = json.text("address") ?: return null, title = json.optString("title"), lengthMs = json.optLong("length").takeIf { it > 0 } ?: return null,
                fromMs = json.optLong("from"), volume = json.float("volume", 1f), beats = List(beats?.length() ?: 0) { beats!!.getLong(it) },
            )
        }
    }
}

enum class Look {
    NONE, WARM, COOL, CINEMA, VIVID, SOFT, GOLD, NIGHT, FADED, VINTAGE, MONO, NOIR, TAPE, ROSE, PASTEL, FOREST, OCEAN, SEPIA, MOODY, CYBER, CREAM, BLEACH, AUTUMN, SILVER
}

/** What stands around the clips. Those with a [tint] can take any other color. */
enum class Frame(val tint: Int = 0) {
    NONE, BARS, LINE, CARD, POLAROID, FILM, FINDER, PAPER, ARCH, LANTERNS,
    HALF(0xFFF3EBDD.toInt()), BAND(0xFF11181A.toInt()), SIDE(0xFFDB7440.toInt()), PHONE(0xFFD9E3E1.toInt()), PLAYER(0xFF2B2436.toInt()), POST(0xFFE8EDF0.toInt()),
    NEWS(0xFFC62F2F.toInt()), TICKET(0xFFF2E3C6.toInt()), STAMP(0xFFC9B48C.toInt()), GOLD, FLOWERS(0xFFE9A0AE.toInt()), LEAVES(0xFF5E8A6A.toInt()), BALLOONS, LIGHTS,
    SKYLINE(0xFF0D1C33.toInt()), HEART(0xFFF6DCE0.toInt()), ROUND(0xFFF3EBDD.toInt()), TV(0xFFC2703D.toInt()), NOTEBOOK, NEWSPAPER, COMIC(0xFFF7C548.toInt()),
    NEON(0xFFFF4D8D.toInt()), DOODLES(0xFFFFFFFF.toInt()), TORN(0xFFF7F2E7.toInt()), CORNERS(0xFFFFFFFF.toInt()), WINDOW(0xFFF3B9D9.toInt()), GAME(0xFF6BE38A.toInt()),
    CALENDAR(0xFFC8443C.toInt()), CHALK, BRUSH(0xFFFBF9F4.toInt()), STORY(0xFFFFFFFF.toInt()), GEOMETRY(0xFF12403C.toInt()), WAVES(0xFFF0C9B8.toInt()), CLOUD(0xFFBFDDEE.toInt()),
    MAGAZINE(0xFFFFFFFF.toInt()), DIPLOMA(0xFFF5ECD6.toInt()), NURSERY(0xFF9CCBE8.toInt()), CANDLES(0xFFF4C9A6.toInt()),
}

enum class Sparks {
    NONE, GLITTER, CONFETTI, HEARTS, PETALS, SNOW, BOKEH, LIGHT, RAIN, BUBBLES, LEAVES, FIREWORKS, EMBERS, STARS, NOTES, BALLOONS, BUTTERFLIES, FIREFLIES, DUST, CRESCENTS,
    DAISIES, SMOKE, STREAMERS, SPEED, BARS, CRYSTALS, GLINTS, FEATHERS,
}

/** How clips share the screen. In all but [FULL], each stays as a picture while the next ones come, or passes by. */
enum class Layout { FULL, PILE, GRID, HALVES, BANDS, COLUMNS, FAN, DECK, CAROUSEL, REEL, WALL, SCRAPBOOK, RING }

/** Everything that makes up an edited video. Nothing here changes the files it uses. */
data class Project(
    val id: String,
    val name: String = "",
    val shape: Shape = Shape.TALL,
    val layout: Layout = Layout.FULL,
    val clips: List<Clip> = emptyList(),
    val words: List<Words> = emptyList(),
    val song: Song? = null,
    /** Clips change with the beats of the song. */
    val onBeat: Boolean = false,
    val look: Look = Look.NONE,
    val strength: Float = 1f,
    val frame: Frame = Frame.NONE,
    /** The color of the frame, of what lies behind a [layout], and of effects that need one. 0 is their own. */
    val tint: Int = 0,
    val sparks: Sparks = Sparks.NONE,
    /** Such as the dust of old film: from 0 to 1. */
    val grain: Float = 0f,
    val template: String? = null,
    /** The clips as they were before a template made more out of them, so that the next template can start from them. */
    val material: List<Clip> = emptyList(),
    val changedAt: Long = 0,
) {
    /** When each clip begins, and after them when the video ends. */
    val starts: List<Long> by lazy { clips.runningFold(0L) { at, clip -> at + clip.shownMs } }

    val lengthMs: Long get() = starts.last()

    /** The clip that is shown at [ms]. */
    fun clipAt(ms: Long): Int = (starts.indexOfLast { it <= ms }).coerceIn(0, (clips.size - 1).coerceAtLeast(0))

    /** When [words] are shown. Empty when their clip is gone. */
    fun time(words: Words): LongRange {
        if (words.clip != null) return if (words.clip in clips.indices) starts[words.clip] until starts[words.clip + 1] else LongRange.EMPTY
        val from = (if (words.fromMs < 0) lengthMs + words.fromMs else words.fromMs).coerceAtLeast(0)
        val to = if (words.toMs <= 0) lengthMs else minOf(words.toMs, lengthMs)
        return from until to
    }

    /** The beats that can be heard while the video plays, in its own time. */
    val beats: List<Long> by lazy { song?.run { beats.map { it - fromMs }.filter { it in 0..lengthMs } }.orEmpty() }

    fun change(index: Int, change: (Clip) -> Clip): Project = copy(clips = clips.mapIndexed { at, clip -> if (at == index) change(clip) else clip }, material = emptyList())

    /** Words that belong to a clip go where it goes. */
    fun move(from: Int, to: Int): Project {
        if (from !in clips.indices || to !in clips.indices) return this
        val order = clips.indices.toMutableList().apply { add(to, removeAt(from)) }
        return copy(clips = order.map(clips::get), material = emptyList(), words = words.map { if (it.clip == null) it else it.copy(clip = order.indexOf(it.clip)) })
    }

    fun remove(index: Int): Project = copy(
        clips = clips.filterIndexed { at, _ -> at != index }, material = emptyList(),
        words = words.filter { it.clip != index }.map { if (it.clip != null && it.clip > index) it.copy(clip = it.clip - 1) else it },
    )

    /** Puts [added] after the clip at [index]. */
    fun insert(index: Int, added: List<Clip>): Project = copy(
        clips = clips.take(index + 1) + added + clips.drop(index + 1), material = emptyList(),
        words = words.map { if (it.clip != null && it.clip > index) it.copy(clip = it.clip + added.size) else it },
    )

    /** Makes two clips of the one that is shown at [ms]. The same project when either would be too short. */
    fun split(ms: Long): Project {
        val index = clipAt(ms)
        val clip = clips.getOrNull(index) ?: return this
        val shown = ms - starts[index]
        if (minOf(shown, clip.shownMs - shown) < Clip.SHORTEST_MS) return this
        val (first, second) = if (clip.photo) {
            clip.copy(takeMs = shown) to clip.copy(takeMs = clip.takeMs - shown, cut = Cut.NONE)
        } else {
            // Each part of a changing pace would start it again, so both run evenly.
            val even = clip.copy(pace = Pace.EVEN, speed = clip.takeMs.toFloat() / clip.shownMs)
            val taken = (shown * even.speed).roundToLong()
            even.copy(takeMs = taken) to even.copy(fromMs = clip.fromMs + taken, takeMs = clip.takeMs - taken, cut = Cut.NONE)
        }
        return change(index) { first }.insert(index, listOf(second))
    }

    /**
     * As many clips as [wanted], made out of different moments of the videos that are here. Nothing changes
     * when there are enough, or when the videos are too short to be split.
     */
    fun spread(wanted: Int): Project {
        val first = material.ifEmpty { clips }
        val missing = wanted - first.size
        val room = first.map { if (it.photo) 0 else (it.takeMs / LEAST_MOMENT_MS).toInt() - 1 }
        if (missing <= 0 || room.sum() <= 0) return copy(clips = first, material = emptyList())
        // The longer a video is, the more moments of it are taken.
        val more = IntArray(first.size)
        repeat(missing) {
            val longest = first.indices.filter { more[it] < room[it] }.maxByOrNull { first[it].takeMs / (more[it] + 1) } ?: return@repeat
            more[longest]++
        }
        val spread = first.flatMapIndexed { index, clip ->
            val each = clip.takeMs / (more[index] + 1)
            if (more[index] == 0) listOf(clip) else List(more[index] + 1) { clip.copy(fromMs = clip.fromMs + it * each, takeMs = each) }
        }
        return copy(clips = spread, material = first)
    }

    /** Without anything that a template did to it. */
    fun plain(): Project = Project(
        id, name, shape, clips = material.ifEmpty { clips }.map { it.copy(speed = 1f, pace = Pace.EVEN, volume = 1f, motion = Motion.NONE, cut = Cut.NONE, effect = Effect.NONE) },
        song = song, changedAt = changedAt,
    )

    /** Lets every clip end on a beat, near to where it ends now. */
    fun toBeat(): Project {
        if (beats.size < 2) return this
        var at = 0L
        var planned = 0L
        return copy(clips = clips.map { clip ->
            planned += clip.shownMs
            val end = beats.filter { it - at >= SHORTEST_ON_BEAT_MS }.minByOrNull { abs(it - planned) } ?: (at + clip.shownMs)
            val changed = clip.lasting(end - at)
            // Past the last beat, or when a file is too short, the others just follow.
            at += changed.shownMs
            changed
        })
    }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("shape", shape.name).put("layout", layout.name)
        .put("clips", clips.toJsonArray(Clip::toJson)).put("words", words.toJsonArray(Words::toJson)).putOpt("song", song?.toJson()).put("onBeat", onBeat)
        .put("look", look.name).put("strength", strength.toDouble()).put("frame", frame.name).put("tint", tint).put("sparks", sparks.name).put("grain", grain.toDouble())
        .putOpt("template", template).put("material", material.toJsonArray(Clip::toJson)).put("changedAt", changedAt)

    companion object {
        const val SHORTEST_ON_BEAT_MS = 280L

        /** A moment that is taken out of a video is at least this long. */
        const val LEAST_MOMENT_MS = 1_200L

        fun fromJson(json: JSONObject): Project? {
            return Project(
                id = json.text("id") ?: return null, name = json.optString("name"), shape = json.one("shape", Shape.TALL), layout = json.one("layout", Layout.FULL),
                clips = json.optJSONArray("clips").mapObjects(Clip::fromJson), words = json.optJSONArray("words").mapObjects(Words::fromJson),
                song = json.optJSONObject("song")?.let(Song::fromJson), onBeat = json.optBoolean("onBeat"),
                look = json.one("look", Look.NONE), strength = json.float("strength", 1f), frame = json.one("frame", Frame.NONE), tint = json.optInt("tint"),
                sparks = json.one("sparks", Sparks.NONE), grain = json.float("grain", 0f), template = json.text("template"),
                material = json.optJSONArray("material").mapObjects(Clip::fromJson), changedAt = json.optLong("changedAt"),
            )
        }
    }
}

internal fun JSONObject.float(name: String, otherwise: Float): Float = optDouble(name, otherwise.toDouble()).toFloat()

/** What an older or newer version of the app knows by another name becomes [otherwise]. */
internal inline fun <reified T : Enum<T>> JSONObject.one(name: String, otherwise: T): T = enumValues<T>().find { it.name == optString(name) } ?: otherwise
