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
    LAUNCH(0.5f, 0.5f, 0.5f, 0.55f, 0.75f, 1.2f, 1.8f, 2.3f, 2.6f, 2.7f),
}

/** The slowest and the fastest that a speed can be drawn. */
val DRAWN_SPEEDS = 0.25f..4f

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
    /** Speeds that someone drew, in place of those of [pace]. */
    val drawn: List<Float> = emptyList(),
    val volume: Float = 1f,
    /** Only voices are heard, without the noise around them. */
    val clean: Boolean = false,
    val fill: Fill = Fill.CROP,
    /** Which side of a picture stays when the others are cropped: from -1 to 1. */
    val focus: Float = 0f,
    val motion: Motion = Motion.NONE,
    val cut: Cut = Cut.NONE,
    val effect: Effect = Effect.NONE,
    val dress: Dress = Dress.NONE,
) {
    /** How fast each part of the file runs, before [speed]. All parts are equally long. */
    val speeds: List<Float> get() = drawn.ifEmpty { pace.speeds.asList() }

    val isEven: Boolean get() = drawn.isEmpty() && pace == Pace.EVEN

    /** How long a second of the file is shown, before [speed]. */
    private val stretch: Float get() = speeds.sumOf { 1.0 / it }.toFloat() / speeds.size

    /** How long it is on the screen. */
    val shownMs: Long get() = if (photo) takeMs else (takeMs * stretch / speed).roundToLong()

    /** How long the first [takenMs] of what is used of the file are shown. */
    fun shownAfter(takenMs: Long): Long {
        if (photo) return takenMs
        val each = takeMs / speeds.size.toDouble()
        return (speeds.withIndex().sumOf { (part, fast) -> (takenMs - part * each).coerceIn(0.0, each) / fast } / speed).roundToLong()
    }

    /** Shown for [ms], as far as the file is long enough. */
    fun lasting(ms: Long): Clip {
        if (photo) return copy(takeMs = ms.coerceIn(SHORTEST_MS, LONGEST_PHOTO_MS))
        val take = (ms * speed / stretch).roundToLong().coerceIn(minOf(SHORTEST_MS, lengthMs), lengthMs)
        return copy(takeMs = take, fromMs = fromMs.coerceAtMost(lengthMs - take))
    }

    /** The same out of a file that turned out to be [ms] long. */
    fun within(ms: Long): Clip {
        if (ms >= lengthMs) return this
        val take = minOf(takeMs, (ms - fromMs).coerceAtLeast(minOf(SHORTEST_MS, ms)))
        return copy(lengthMs = ms, takeMs = take, fromMs = fromMs.coerceAtMost(ms - take))
    }

    fun toJson(): JSONObject = JSONObject().put("address", address).put("photo", photo).put("length", lengthMs).put("from", fromMs).put("take", takeMs)
        .put("speed", speed.toDouble()).put("pace", pace.name).put("drawn", JSONArray(drawn.map(Float::toDouble))).put("volume", volume.toDouble()).put("clean", clean).put("fill", fill.name)
        .put("focus", focus.toDouble()).put("motion", motion.name).put("cut", cut.name).put("effect", effect.name).put("dress", dress.toJson())

    companion object {
        const val SHORTEST_MS = 200L
        const val LONGEST_PHOTO_MS = 60_000L

        fun photo(address: String, ms: Long = 3_000) = Clip(address, photo = true, lengthMs = LONGEST_PHOTO_MS, takeMs = ms)

        fun video(address: String, lengthMs: Long) = Clip(address, photo = false, lengthMs = lengthMs)

        fun fromJson(json: JSONObject): Clip? {
            val drawn = json.optJSONArray("drawn")
            return Clip(
                address = json.text("address") ?: return null, photo = json.optBoolean("photo"),
                lengthMs = json.optLong("length").takeIf { it > 0 } ?: return null,
                fromMs = json.optLong("from"), takeMs = json.optLong("take"), speed = json.float("speed", 1f), pace = json.one("pace", Pace.EVEN),
                drawn = List(drawn?.length() ?: 0) { drawn!!.optDouble(it, 1.0).toFloat().coerceIn(DRAWN_SPEEDS) },
                volume = json.float("volume", 1f), clean = json.optBoolean("clean"), fill = json.one("fill", Fill.CROP), focus = json.float("focus", 0f),
                motion = json.one("motion", Motion.NONE), cut = json.one("cut", Cut.NONE), effect = json.one("effect", Effect.NONE),
                dress = json.optJSONObject("dress")?.let(Dress::fromJson) ?: Dress.NONE,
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
    val turn: Float = 0f,
    val entry: Entry = Entry.FADE,
    /** The clip they belong to. They are shown as long as it is, whatever [fromMs] and [toMs] say. */
    val clip: Int? = null,
    /** Below 0, counted from the end of the video. */
    val fromMs: Long = 0,
    /** 0 is the end of the video. */
    val toMs: Long = 0,
    /** Places on the way, whose sizes are parts of [size]. */
    val keys: List<Key> = emptyList(),
) {
    val rest: Spot get() = Spot(x, y, 1f, turn)

    /** At [spot] when [since] has passed since they came. */
    fun put(since: Long, spot: Spot): Words = if (keys.isEmpty()) copy(x = spot.x, y = spot.y, turn = spot.turn, size = (size * spot.size).coerceIn(SIZES)) else copy(keys = keys.with(since, spot))

    fun toJson(): JSONObject = JSONObject().put("text", text).put("face", face.name).put("ink", ink.name).put("color", color).put("size", size.toDouble())
        .put("x", x.toDouble()).put("y", y.toDouble()).put("turn", turn.toDouble()).put("entry", entry.name).putOpt("clip", clip).put("from", fromMs).put("to", toMs).put("keys", keys.toJsonArray(Key::toJson))

    companion object {
        const val WHITE = -1
        val SIZES = 0.03f..0.32f

        fun fromJson(json: JSONObject) = Words(
            text = json.optString("text"), face = json.one("face", Face.READEX), ink = json.one("ink", Ink.PLAIN), color = json.optInt("color", WHITE),
            size = json.float("size", 0.075f), x = json.float("x", 0.5f), y = json.float("y", 0.5f), turn = json.float("turn", 0f), entry = json.one("entry", Entry.FADE),
            clip = if (json.has("clip")) json.optInt("clip") else null, fromMs = json.optLong("from"), toMs = json.optLong("to"),
            keys = json.optJSONArray("keys").mapObjects(Key::fromJson),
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
    /** So that it neither begins nor ends all at once. */
    val fadeInMs: Long = 0,
    val fadeOutMs: Long = 1_500,
) {
    fun toJson(): JSONObject = JSONObject().put("address", address).put("title", title).put("length", lengthMs).put("from", fromMs)
        .put("volume", volume.toDouble()).put("beats", JSONArray(beats)).put("fadeIn", fadeInMs).put("fadeOut", fadeOutMs)

    companion object {
        fun fromJson(json: JSONObject): Song? {
            val beats = json.optJSONArray("beats")
            return Song(
                address = json.text("address") ?: return null, title = json.optString("title"), lengthMs = json.optLong("length").takeIf { it > 0 } ?: return null,
                fromMs = json.optLong("from"), volume = json.float("volume", 1f), beats = List(beats?.length() ?: 0) { beats!!.getLong(it) },
                fadeInMs = json.optLong("fadeIn"), fadeOutMs = json.optLong("fadeOut", 1_500),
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
    /** What is said, written down. */
    val speech: Speech? = null,
    /** What lies over the clips, the lowest first. */
    val layers: List<Layer> = emptyList(),
    val song: Song? = null,
    /** What is heard besides the song and the clips. */
    val sounds: List<Sound> = emptyList(),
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
    /** The moment that stands for the whole video. Null leaves that to the phone. */
    val coverMs: Long? = null,
    /** Makes this the video of a song with one photo. */
    val songPhoto: SongPhoto? = null,
    val changedAt: Long = 0,
) {
    /** When each clip begins, and after them when the video ends. */
    val starts: List<Long> by lazy { clips.runningFold(0L) { at, clip -> at + clip.shownMs } }

    val lengthMs: Long get() = starts.last()

    /** What it is known by, on one line: its own name, that of its song on a photo, or the first words in it. Empty without any of them. */
    val called: String get() = sequenceOf(name, songPhoto?.title.orEmpty(), words.firstOrNull { it.text.isNotBlank() }?.text.orEmpty())
        .map { it.replace(Regex("\\s+"), " ").trim() }.firstOrNull(String::isNotEmpty).orEmpty()

    /** Whether flowers are around the photo of a song and not in the corners, where its words are. */
    val blooms: Boolean get() = frame == Frame.FLOWERS && songPhoto?.scene?.isWhole == false

    /** Whether pictures are cut out of the clips before anything is shown, so that their colors are part of those. */
    val hasCards: Boolean get() = layout != Layout.FULL || songPhoto?.run { !scene.isWhole || isDeep } == true

    /** The clip that is shown at [ms]. */
    fun clipAt(ms: Long): Int = (starts.indexOfLast { it <= ms }).coerceIn(0, (clips.size - 1).coerceAtLeast(0))

    /** When [words] are shown. Empty when their clip is gone. */
    fun time(words: Words): LongRange {
        if (words.clip != null) return if (words.clip in clips.indices) starts[words.clip] until starts[words.clip + 1] else LongRange.EMPTY
        val from = (if (words.fromMs < 0) lengthMs + words.fromMs else words.fromMs).coerceAtLeast(0)
        val to = if (words.toMs <= 0) lengthMs else minOf(words.toMs, lengthMs)
        return from until to
    }

    /** When each line of the [speech] is shown. */
    val said: List<Said> by lazy(::sayings)

    /** The line that is shown at [ms], as words like all others. */
    fun saidAt(ms: Long): Words? {
        val said = said.lastOrNull { it.fromMs <= ms }?.takeIf { ms < it.toMs } ?: return null
        val text = speech?.lines?.getOrNull(said.index)?.text?.trim().orEmpty()
        return if (text.isEmpty()) null else speech?.style?.copy(text = text, clip = null, fromMs = said.fromMs, toMs = said.toMs)
    }

    /** The lines of the [songPhoto] that are sung while the video plays. */
    val sung: List<SungLine> by lazy { songPhoto?.sung(song?.fromMs ?: 0, lengthMs).orEmpty() }

    /** The beats that can be heard while the video plays, in its own time. */
    val beats: List<Long> by lazy { song?.run { beats.map { it - fromMs }.filter { it in 0..lengthMs } }.orEmpty() }

    /** Everything besides the song and the clips themselves, no longer than the video. */
    val heard: List<Sound> by lazy { (sounds + layers.filter(Layer::isHeard).map(Layer::sound)).filter { it.volume > 0 }.mapNotNull { it.until(lengthMs) } }

    /**
     * What lies over the clips and what is heard with them stays with the clip that it began in. [place] is where
     * each of the clips is among [changed], or null when it is gone.
     */
    private fun with(changed: List<Clip>, place: (Int) -> Int? = { it }): Project {
        val next = copy(clips = changed, material = emptyList())
        fun moved(ms: Long): Long {
            if (ms >= lengthMs || changed.isEmpty()) return ms
            val index = clipAt(ms)
            place(index)?.let { return next.starts[it] + minOf(ms - starts[index], next.clips[it].shownMs) }
            val after = (index + 1..clips.lastIndex).firstNotNullOfOrNull(place)
            return if (after != null) next.starts[after] else (next.lengthMs - 1_000).coerceAtLeast(0)
        }
        return next.copy(
            layers = layers.map { it.copy(atMs = moved(it.atMs)) }, sounds = sounds.map { it.copy(atMs = moved(it.atMs)) },
            words = words.map { if (it.clip == null && it.fromMs > 0 && it.toMs > it.fromMs) moved(it.fromMs).let { from -> it.copy(fromMs = from, toMs = from + it.toMs - it.fromMs) } else it },
        )
    }

    fun change(index: Int, change: (Clip) -> Clip): Project = with(clips.mapIndexed { at, clip -> if (at == index) change(clip) else clip })

    /** Changes all clips, or those that [which] allows. */
    fun changeAll(which: (Clip) -> Boolean = { true }, change: (Clip) -> Clip): Project = with(clips.map { if (which(it)) change(it) else it })

    /** Words that belong to a clip go where it goes. */
    fun move(from: Int, to: Int): Project {
        if (from !in clips.indices || to !in clips.indices) return this
        val order = clips.indices.toMutableList().apply { add(to, removeAt(from)) }
        return with(order.map(clips::get), order::indexOf).run { copy(words = words.map { if (it.clip == null) it else it.copy(clip = order.indexOf(it.clip)) }) }
    }

    fun remove(index: Int): Project = with(clips.filterIndexed { at, _ -> at != index }) { if (it == index) null else if (it > index) it - 1 else it }
        .run { copy(words = words.filter { it.clip != index }.map { if (it.clip != null && it.clip > index) it.copy(clip = it.clip - 1) else it }) }

    /** Puts [added] after the clip at [index]. */
    fun insert(index: Int, added: List<Clip>): Project = with(clips.take(index + 1) + added + clips.drop(index + 1)) { if (it > index) it + added.size else it }
        .run { copy(words = words.map { if (it.clip != null && it.clip > index) it.copy(clip = it.clip + added.size) else it }) }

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
            val even = clip.copy(pace = Pace.EVEN, drawn = emptyList(), speed = clip.takeMs.toFloat() / clip.shownMs)
            val taken = (shown * even.speed).roundToLong()
            even.copy(takeMs = taken) to even.copy(fromMs = clip.fromMs + taken, takeMs = clip.takeMs - taken, cut = Cut.NONE)
        }
        // All of it is still shown at the same time as before.
        return copy(
            clips = clips.take(index) + first + second + clips.drop(index + 1), material = emptyList(),
            words = words.map { if (it.clip != null && it.clip > index) it.copy(clip = it.clip + 1) else it },
        )
    }

    /** Takes the clip at [index], whose file has pictures of [ratio], out of the row and lays it over the others. */
    fun lifted(index: Int, ratio: Float): Project {
        val clip = clips.getOrNull(index) ?: return this
        if (clips.size < 2) return this
        val at = starts[index]
        val left = remove(index)
        return left.copy(layers = left.layers + clip.layer(at.coerceAtMost((left.lengthMs - 500).coerceAtLeast(0)), ratio))
    }

    /** Puts [behind] in the place of the clip at [index], which lies over it from now on without its [screen], or else as only the people in it. */
    fun backed(index: Int, behind: Clip, ratio: Float, screen: Screen?): Project {
        val clip = clips.getOrNull(index) ?: return this
        val shown = clip.dress.ratio(ratio)
        // As large as it was: from edge to edge.
        val size = maxOf(1f, shown / shape.ratio)
        return copy(
            clips = clips.mapIndexed { at, old -> if (at == index) behind.lasting(clip.shownMs) else old }, material = emptyList(),
            layers = layers + clip.layer(starts[index], ratio).let { it.copy(screen = screen, person = screen == null, spot = it.spot.copy(size = size)) },
        )
    }

    private fun Clip.layer(at: Long, ratio: Float) = Layer(
        address, if (photo) Layer.Kind.PHOTO else Layer.Kind.VIDEO, ratio, if (photo) 0 else lengthMs, if (photo) 0 else fromMs, at, shownMs,
        if (photo) 1f else takeMs.toFloat() / shownMs.coerceAtLeast(1), dress, Spot(size = 0.5f), volume = volume, clean = clean,
    )

    /** Makes a sound of its own out of what is heard in the clip at [index]. */
    fun unmixed(index: Int, title: String): Project {
        val clip = clips.getOrNull(index)?.takeIf { !it.photo && it.volume > 0 } ?: return this
        val sound = Sound(clip.address, title, Sound.Kind.VIDEO, clip.lengthMs, clip.fromMs, clip.takeMs, starts[index], clip.volume, speed = clip.takeMs.toFloat() / clip.shownMs.coerceAtLeast(1), clean = clip.clean)
        return change(index) { it.copy(volume = 0f) }.copy(sounds = sounds + sound)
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
        id, name, shape, clips = material.ifEmpty { clips }.map { it.copy(speed = 1f, pace = Pace.EVEN, drawn = emptyList(), volume = 1f, motion = Motion.NONE, cut = Cut.NONE, effect = Effect.NONE) },
        speech = speech, song = song, layers = layers, sounds = sounds, coverMs = coverMs, songPhoto = songPhoto, changedAt = changedAt,
    )

    /** Lets every clip end on a beat, near to where it ends now. */
    fun toBeat(): Project {
        if (beats.size < 2) return this
        var at = 0L
        var planned = 0L
        return with(clips.map { clip ->
            planned += clip.shownMs
            val end = beats.filter { it - at >= SHORTEST_ON_BEAT_MS }.minByOrNull { abs(it - planned) } ?: (at + clip.shownMs)
            val changed = clip.lasting(end - at)
            // Past the last beat, or when a file is too short, the others just follow.
            at += changed.shownMs
            changed
        })
    }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("shape", shape.name).put("layout", layout.name)
        .put("clips", clips.toJsonArray(Clip::toJson)).put("words", words.toJsonArray(Words::toJson)).putOpt("speech", speech?.toJson()).put("layers", layers.toJsonArray(Layer::toJson))
        .putOpt("song", song?.toJson()).put("sounds", sounds.toJsonArray(Sound::toJson)).putOpt("cover", coverMs).put("onBeat", onBeat)
        .put("look", look.name).put("strength", strength.toDouble()).put("frame", frame.name).put("tint", tint).put("sparks", sparks.name).put("grain", grain.toDouble())
        .putOpt("template", template).putOpt("songPhoto", songPhoto?.toJson()).put("material", material.toJsonArray(Clip::toJson)).put("changedAt", changedAt)

    companion object {
        const val SHORTEST_ON_BEAT_MS = 280L

        /** Stands for the [speech] where one of the [words] is chosen by its place. */
        const val SPEECH = -1

        /** A moment that is taken out of a video is at least this long. */
        const val LEAST_MOMENT_MS = 1_200L

        fun fromJson(json: JSONObject): Project? {
            return Project(
                id = json.text("id") ?: return null, name = json.optString("name"), shape = json.one("shape", Shape.TALL), layout = json.one("layout", Layout.FULL),
                clips = json.optJSONArray("clips").mapObjects(Clip::fromJson), words = json.optJSONArray("words").mapObjects(Words::fromJson),
                speech = json.optJSONObject("speech")?.let(Speech::fromJson),
                layers = json.optJSONArray("layers").mapObjects(Layer::fromJson), sounds = json.optJSONArray("sounds").mapObjects(Sound::fromJson),
                coverMs = if (json.has("cover")) json.optLong("cover") else null,
                song = json.optJSONObject("song")?.let(Song::fromJson), onBeat = json.optBoolean("onBeat"),
                look = json.one("look", Look.NONE), strength = json.float("strength", 1f), frame = json.one("frame", Frame.NONE), tint = json.optInt("tint"),
                sparks = json.one("sparks", Sparks.NONE), grain = json.float("grain", 0f), template = json.text("template"),
                material = json.optJSONArray("material").mapObjects(Clip::fromJson), songPhoto = json.optJSONObject("songPhoto")?.let(SongPhoto::fromJson), changedAt = json.optLong("changedAt"),
            )
        }
    }
}

internal fun JSONObject.float(name: String, otherwise: Float): Float = optDouble(name, otherwise.toDouble()).toFloat()

/** What an older or newer version of the app knows by another name becomes [otherwise]. */
internal inline fun <reified T : Enum<T>> JSONObject.one(name: String, otherwise: T): T = enumValues<T>().find { it.name == optString(name) } ?: otherwise
