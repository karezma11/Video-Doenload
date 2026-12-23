package app.videohook.edit

import androidx.annotation.StringRes
import app.videohook.R
import app.videohook.edit.Cut.BLACK
import app.videohook.edit.Cut.CIRCLE
import app.videohook.edit.Cut.DISSOLVE
import app.videohook.edit.Cut.FLASH
import app.videohook.edit.Cut.GLITCH
import app.videohook.edit.Cut.PUSH
import app.videohook.edit.Cut.SPIN
import app.videohook.edit.Cut.WHIP
import app.videohook.edit.Cut.WIPE
import app.videohook.edit.Cut.ZOOM
import app.videohook.edit.Motion.FLOAT
import app.videohook.edit.Motion.PAN
import app.videohook.edit.Motion.PULSE
import app.videohook.edit.Motion.PUNCH
import app.videohook.edit.Motion.RISE
import app.videohook.edit.Motion.SHAKE
import app.videohook.edit.Motion.ZOOM_IN
import app.videohook.edit.Motion.ZOOM_OUT

/** One place in a template that a clip goes into. */
class Slot(val ms: Long, val cut: Cut = Cut.NONE, val motion: Motion = Motion.NONE, val pace: Pace = Pace.EVEN, val speed: Float = 1f)

/** When words of a template are shown. */
sealed interface During {
    /** The first [ms]. */
    class Start(val ms: Long) : During

    /** The last [ms]. */
    class End(val ms: Long) : During

    data object Whole : During

    /** With every clip whose place among [every] is [nth]. Its number takes the place of `%d`, counted down with [down]. */
    class Each(val every: Int = 1, val nth: Int = 0, val down: Boolean = false) : During
}

/** Words that a template brings with it. What they say can be changed. */
class Line(@param:StringRes val text: Int, val during: During, val style: Words)

enum class Kind(@param:StringRes val title: Int) {
    BEAT(R.string.kind_beat), CINEMA(R.string.kind_cinema), PHOTOS(R.string.kind_photos), OCCASIONS(R.string.kind_occasions), DAYS(R.string.kind_days),
    WORDS(R.string.kind_words)
}

/**
 * A finished style that someone's own clips go into. It takes any number of them: after the last slot
 * the first one comes again.
 */
enum class Template(
    @param:StringRes val title: Int,
    @param:StringRes val about: Int,
    val kind: Kind,
    val slots: List<Slot>,
    /** How many clips it looks best with. */
    val best: IntRange,
    val look: Look = Look.NONE,
    val strength: Float = 1f,
    val frame: Frame = Frame.NONE,
    val sparks: Sparks = Sparks.NONE,
    val layout: Layout = Layout.FULL,
    val shape: Shape = Shape.TALL,
    val lines: List<Line> = emptyList(),
    /** Its clips change with the beats of a song. */
    val onBeat: Boolean = false,
    /** Whether the sound of the clips is meant to be heard. */
    val sound: Boolean = false,
) {
    VELOCITY(
        R.string.t_velocity, R.string.t_velocity_about, Kind.BEAT, listOf(Slot(1_500, pace = Pace.WAVE, motion = PULSE), Slot(1_500, FLASH, PULSE, Pace.WAVE), Slot(1_000, ZOOM, PUNCH, Pace.LAND)),
        3..8, Look.VIVID, onBeat = true,
    ),
    BEATS(
        R.string.t_beats, R.string.t_beats_about, Kind.BEAT, listOf(Slot(500, motion = PULSE), Slot(500, motion = PULSE), Slot(1_000, ZOOM, PULSE)),
        8..20, Look.CINEMA, 0.7f, onBeat = true,
    ),
    FLASHES(
        R.string.t_flashes, R.string.t_flashes_about, Kind.BEAT, listOf(Slot(500, FLASH, PUNCH), Slot(500, FLASH, PUNCH), Slot(500, FLASH, PUNCH), Slot(1_000, FLASH, PULSE)),
        8..20, Look.COOL, 0.8f, onBeat = true,
    ),
    TREMOR(
        R.string.t_tremor, R.string.t_tremor_about, Kind.BEAT, listOf(Slot(1_000, GLITCH, SHAKE), Slot(500, motion = SHAKE), Slot(500, motion = SHAKE), Slot(1_000, GLITCH, SHAKE)),
        5..14, Look.NIGHT, onBeat = true,
    ),
    WHIPS(
        R.string.t_whips, R.string.t_whips_about, Kind.BEAT, listOf(Slot(1_000, WHIP, PAN), Slot(1_000, WHIP, RISE)),
        5..12, Look.VIVID, 0.8f, onBeat = true,
    ),
    THROUGH(
        R.string.t_through, R.string.t_through_about, Kind.BEAT, listOf(Slot(1_500, ZOOM, ZOOM_IN, Pace.LAUNCH), Slot(1_000, ZOOM, ZOOM_IN)),
        4..10, Look.CINEMA, onBeat = true,
    ),
    TURNS(
        R.string.t_turns, R.string.t_turns_about, Kind.BEAT, listOf(Slot(1_000, SPIN, PUNCH), Slot(1_000, SPIN, PULSE)),
        5..12, Look.WARM, onBeat = true,
    ),

    CINEMATIC(
        R.string.t_cinematic, R.string.t_cinematic_about, Kind.CINEMA, listOf(Slot(3_000, DISSOLVE, ZOOM_IN), Slot(3_000, DISSOLVE, PAN), Slot(3_000, DISSOLVE, ZOOM_OUT)),
        3..8, Look.CINEMA, frame = Frame.BARS, sound = true,
        lines = listOf(Line(R.string.w_cinematic, During.Start(3_600), Words("", Face.AMIRI, size = 0.1f, entry = Entry.FADE))),
    ),
    SLOW_WALK(
        R.string.t_slow_walk, R.string.t_slow_walk_about, Kind.CINEMA, listOf(Slot(4_000, DISSOLVE, ZOOM_IN, speed = 0.5f), Slot(3_000, DISSOLVE, speed = 0.5f)),
        1..4, Look.GOLD, frame = Frame.BARS,
        lines = listOf(Line(R.string.w_slow_walk, During.Whole, Words("", Face.TAJAWAL, size = 0.065f, y = 0.78f, entry = Entry.WORDS))),
    ),
    TRAILER(
        R.string.t_trailer, R.string.t_trailer_about, Kind.CINEMA, listOf(Slot(2_200, BLACK, ZOOM_IN), Slot(1_600, BLACK, ZOOM_OUT), Slot(1_000, FLASH, PUNCH), Slot(1_000, FLASH, PUNCH)),
        5..12, Look.CINEMA, frame = Frame.BARS,
        lines = listOf(
            Line(R.string.w_trailer, During.Start(3_600), Words("", Face.RAKKAS, size = 0.11f, entry = Entry.LINES)),
            Line(R.string.w_trailer_end, During.End(2_000), Words("", Face.RAKKAS, Ink.GLOW, 0xFFFFC36B.toInt(), 0.2f, entry = Entry.POP)),
        ),
    ),
    CITY_NIGHT(
        R.string.t_city_night, R.string.t_city_night_about, Kind.CINEMA, listOf(Slot(2_400, DISSOLVE, FLOAT), Slot(2_000, DISSOLVE, ZOOM_IN)),
        4..10, Look.NIGHT, sparks = Sparks.BOKEH,
        lines = listOf(Line(R.string.w_city_night, During.Start(3_600), Words("", Face.REEM, Ink.GLOW, 0xFF7FD6F0.toInt(), 0.12f, y = 0.4f, entry = Entry.FADE))),
    ),
    NOIR(
        R.string.t_noir, R.string.t_noir_about, Kind.CINEMA, listOf(Slot(2_600, DISSOLVE, ZOOM_IN), Slot(2_600, DISSOLVE, ZOOM_OUT)),
        3..10, Look.NOIR, frame = Frame.LINE,
        lines = listOf(Line(R.string.w_noir, During.End(3_200), Words("", Face.AMIRI, size = 0.085f, y = 0.8f, entry = Entry.FADE))),
    ),
    SERIES(
        R.string.t_series, R.string.t_series_about, Kind.CINEMA, listOf(Slot(2_000, BLACK, ZOOM_IN), Slot(2_000, BLACK, PAN), Slot(2_000, DISSOLVE, ZOOM_OUT)),
        3..7, Look.CINEMA,
        lines = listOf(
            Line(R.string.w_series, During.Whole, Words("", Face.LALEZAR, Ink.GLOW, 0xFFE5392F.toInt(), 0.2f, y = 0.47f, entry = Entry.POP)),
            Line(R.string.w_series_part, During.Whole, Words("", Face.READEX, size = 0.048f, y = 0.6f, entry = Entry.FADE)),
        ),
    ),
    SUNSET(
        R.string.t_sunset, R.string.t_sunset_about, Kind.CINEMA, listOf(Slot(2_600, DISSOLVE, FLOAT), Slot(2_600, DISSOLVE, RISE)),
        3..9, Look.GOLD, sparks = Sparks.LIGHT,
        lines = listOf(Line(R.string.w_sunset, During.Start(4_000), Words("", Face.RUQAA, size = 0.13f, y = 0.32f, entry = Entry.RISE))),
    ),

    MEMORIES(
        R.string.t_memories, R.string.t_memories_about, Kind.PHOTOS, listOf(Slot(2_800, DISSOLVE, ZOOM_IN), Slot(2_800, DISSOLVE, ZOOM_OUT), Slot(2_800, DISSOLVE, PAN)),
        4..20, Look.SOFT,
        lines = listOf(Line(R.string.w_memories, During.Start(4_000), Words("", Face.RUQAA, size = 0.13f, y = 0.78f, entry = Entry.FADE))),
    ),
    PILE(
        R.string.t_pile, R.string.t_pile_about, Kind.PHOTOS, listOf(Slot(1_100)), 5..15, Look.VINTAGE, 0.6f, layout = Layout.PILE,
        lines = listOf(Line(R.string.w_pile, During.Whole, Words("", Face.MARHEY, size = 0.085f, y = 0.86f, entry = Entry.RISE))),
    ),
    GRID(
        R.string.t_grid, R.string.t_grid_about, Kind.PHOTOS, listOf(Slot(700)), 4..12, layout = Layout.GRID, onBeat = true,
        lines = listOf(Line(R.string.w_grid, During.End(2_000), Words("", Face.LALEZAR, Ink.TAG, 0xFFF7F3EA.toInt(), 0.1f, entry = Entry.POP))),
    ),
    COVER(
        R.string.t_cover, R.string.t_cover_about, Kind.PHOTOS, listOf(Slot(2_400, WIPE, ZOOM_IN), Slot(2_400, PUSH, ZOOM_OUT)),
        1..6, Look.WARM, 0.6f, Frame.LINE,
        lines = listOf(
            Line(R.string.w_cover, During.Whole, Words("", Face.RAKKAS, size = 0.27f, y = 0.2f, entry = Entry.FADE)),
            Line(R.string.w_cover_below, During.Whole, Words("", Face.TAJAWAL, Ink.TAG, 0xFF11181A.toInt(), 0.062f, y = 0.79f, entry = Entry.RISE)),
        ),
    ),
    STRIP(
        R.string.t_strip, R.string.t_strip_about, Kind.PHOTOS, listOf(Slot(1_800, PUSH, ZOOM_IN), Slot(1_800, PUSH, ZOOM_OUT)), 4..14, Look.FADED, frame = Frame.FILM,
        lines = listOf(Line(R.string.w_strip, During.Start(3_000), Words("", Face.REEM, size = 0.1f, y = 0.8f, entry = Entry.SLIDE))),
    ),
    DEPTH(
        R.string.t_depth, R.string.t_depth_about, Kind.PHOTOS, listOf(Slot(1_800, ZOOM, FLOAT), Slot(1_800, ZOOM, FLOAT)), 4..12, Look.SOFT, 0.6f, Frame.CARD, onBeat = true,
    ),
    ALBUM(
        R.string.t_album, R.string.t_album_about, Kind.PHOTOS, listOf(Slot(2_600, DISSOLVE, ZOOM_IN), Slot(2_600, DISSOLVE)), 4..14, Look.VINTAGE, frame = Frame.PAPER,
        lines = listOf(Line(R.string.w_album, During.Whole, Words("", Face.RUQAA, Ink.PLAIN, 0xFF4A3524.toInt(), 0.09f, y = 0.93f, entry = Entry.FADE))),
    ),
    SNAPS(
        R.string.t_snaps, R.string.t_snaps_about, Kind.PHOTOS, listOf(Slot(500, motion = PUNCH), Slot(500, motion = PUNCH), Slot(500, motion = PUNCH), Slot(1_000, FLASH, PUNCH)),
        8..20, frame = Frame.POLAROID, onBeat = true,
        lines = listOf(Line(R.string.w_snaps, During.Whole, Words("", Face.MARHEY, Ink.PLAIN, 0xFF2B2B2B.toInt(), 0.07f, y = 0.75f, entry = Entry.NONE))),
    ),

    BIRTHDAY(
        R.string.t_birthday, R.string.t_birthday_about, Kind.OCCASIONS, listOf(Slot(1_500, ZOOM, PULSE), Slot(1_500, CIRCLE, ZOOM_IN), Slot(1_500, SPIN, PUNCH)),
        4..14, Look.WARM, sparks = Sparks.CONFETTI, onBeat = true,
        lines = listOf(
            Line(R.string.w_birthday, During.Start(4_000), Words("", Face.MARHEY, Ink.OUTLINE, 0xFFFFD166.toInt(), 0.13f, y = 0.28f, entry = Entry.POP)),
            Line(R.string.w_birthday_end, During.End(3_000), Words("", Face.MARHEY, Ink.OUTLINE, size = 0.1f, y = 0.76f, entry = Entry.RISE)),
        ),
    ),
    RAMADAN(
        R.string.t_ramadan, R.string.t_ramadan_about, Kind.OCCASIONS, listOf(Slot(2_600, DISSOLVE, ZOOM_IN), Slot(2_600, DISSOLVE, ZOOM_OUT)),
        2..10, Look.GOLD, 0.6f, Frame.ARCH, Sparks.GLITTER,
        lines = listOf(Line(R.string.w_ramadan, During.Whole, Words("", Face.RUQAA, Ink.PLAIN, 0xFFF1D590.toInt(), 0.12f, y = 0.925f, entry = Entry.FADE))),
    ),
    EID(
        R.string.t_eid, R.string.t_eid_about, Kind.OCCASIONS, listOf(Slot(1_800, CIRCLE, ZOOM_IN), Slot(1_800, PUSH, PULSE)),
        3..12, Look.WARM, frame = Frame.LANTERNS, sparks = Sparks.CONFETTI, onBeat = true,
        lines = listOf(Line(R.string.w_eid, During.Whole, Words("", Face.LALEZAR, Ink.OUTLINE, 0xFFF6D27A.toInt(), 0.15f, y = 0.8f, entry = Entry.POP))),
    ),
    GRADUATION(
        R.string.t_graduation, R.string.t_graduation_about, Kind.OCCASIONS, listOf(Slot(1_800, FLASH, PUNCH), Slot(1_800, DISSOLVE, ZOOM_IN)),
        4..14, Look.COOL, 0.7f, sparks = Sparks.CONFETTI,
        lines = listOf(
            Line(R.string.w_graduation, During.Start(4_000), Words("", Face.TAJAWAL, Ink.TAG, 0xFF1D3557.toInt(), 0.09f, y = 0.27f, entry = Entry.SLIDE)),
            Line(R.string.w_graduation_end, During.End(3_000), Words("", Face.TAJAWAL, Ink.TAG, 0xFFE9B44C.toInt(), 0.075f, y = 0.78f, entry = Entry.POP)),
        ),
    ),
    WEDDING(
        R.string.t_wedding, R.string.t_wedding_about, Kind.OCCASIONS, listOf(Slot(3_000, DISSOLVE, ZOOM_IN), Slot(3_000, DISSOLVE, FLOAT)),
        4..16, Look.SOFT, frame = Frame.LINE, sparks = Sparks.PETALS,
        lines = listOf(Line(R.string.w_wedding, During.Start(5_000), Words("", Face.RUQAA, size = 0.14f, y = 0.8f, entry = Entry.FADE))),
    ),
    LOVE(
        R.string.t_love, R.string.t_love_about, Kind.OCCASIONS, listOf(Slot(2_400, DISSOLVE, PULSE), Slot(2_400, CIRCLE, ZOOM_IN)),
        3..12, Look.WARM, sparks = Sparks.HEARTS,
        lines = listOf(Line(R.string.w_love, During.Whole, Words("", Face.RUQAA, size = 0.11f, y = 0.78f, entry = Entry.WORDS))),
    ),
    NEW_YEAR(
        R.string.t_new_year, R.string.t_new_year_about, Kind.OCCASIONS, listOf(Slot(1_500, FLASH, PUNCH), Slot(1_500, ZOOM, ZOOM_IN)),
        5..14, Look.NIGHT, sparks = Sparks.GLITTER, onBeat = true,
        lines = listOf(Line(R.string.w_new_year, During.End(4_000), Words("", Face.LALEZAR, Ink.GLOW, 0xFFFFD98A.toInt(), 0.16f, y = 0.45f, entry = Entry.POP))),
    ),
    WINTER(
        R.string.t_winter, R.string.t_winter_about, Kind.OCCASIONS, listOf(Slot(2_800, DISSOLVE, ZOOM_IN), Slot(2_800, DISSOLVE, PAN)),
        3..10, Look.COOL, sparks = Sparks.SNOW,
        lines = listOf(Line(R.string.w_winter, During.Start(4_000), Words("", Face.REEM, size = 0.12f, y = 0.32f, entry = Entry.FADE))),
    ),

    TRIP(
        R.string.t_trip, R.string.t_trip_about, Kind.DAYS, listOf(Slot(2_000, WHIP, PAN), Slot(1_500, WHIP, ZOOM_IN), Slot(1_500, ZOOM, RISE)),
        5..16, Look.WARM, onBeat = true,
        lines = listOf(
            Line(R.string.w_trip, During.Start(3_600), Words("", Face.TAJAWAL, Ink.TAG, 0xFFF7F3EA.toInt(), 0.095f, y = 0.3f, entry = Entry.SLIDE)),
            Line(R.string.w_trip_end, During.End(2_600), Words("", Face.TAJAWAL, size = 0.075f, y = 0.78f, entry = Entry.RISE)),
        ),
    ),
    MY_DAY(
        R.string.t_my_day, R.string.t_my_day_about, Kind.DAYS, listOf(Slot(2_000, PUSH), Slot(2_000)), 4..12, Look.SOFT, 0.7f, Frame.CARD, sound = true,
        lines = listOf(Line(R.string.w_my_day, During.Whole, Words("", Face.MARHEY, size = 0.075f, y = 0.88f, entry = Entry.LINES))),
    ),
    RECIPE(
        R.string.t_recipe, R.string.t_recipe_about, Kind.DAYS, listOf(Slot(3_000, WIPE), Slot(3_000, PUSH)), 3..12, Look.WARM, 0.8f, sound = true,
        lines = listOf(Line(R.string.w_recipe, During.Each(), Words("", Face.TAJAWAL, Ink.TAG, 0xFFDB7440.toInt(), 0.07f, y = 0.77f, entry = Entry.SLIDE))),
    ),
    BEFORE_AFTER(
        R.string.t_before_after, R.string.t_before_after_about, Kind.DAYS, listOf(Slot(2_200, DISSOLVE, ZOOM_IN), Slot(3_200, WIPE, ZOOM_OUT)), 2..8,
        lines = listOf(
            Line(R.string.w_before, During.Each(every = 2, nth = 0), Words("", Face.TAJAWAL, Ink.TAG, 0xFF2B3A3E.toInt(), 0.085f, y = 0.24f, entry = Entry.POP)),
            Line(R.string.w_after, During.Each(every = 2, nth = 1), Words("", Face.TAJAWAL, Ink.TAG, 0xFFE9B44C.toInt(), 0.085f, y = 0.24f, entry = Entry.POP)),
        ),
    ),
    OLD_CAMERA(
        R.string.t_old_camera, R.string.t_old_camera_about, Kind.DAYS, listOf(Slot(2_400, GLITCH, FLOAT), Slot(2_000, GLITCH)), 3..12, Look.TAPE, frame = Frame.FINDER, sound = true,
        lines = listOf(Line(R.string.w_old_camera, During.Whole, Words("", Face.READEX, size = 0.05f, x = 0.72f, y = 0.9f, entry = Entry.NONE))),
    ),
    SPORT(
        R.string.t_sport, R.string.t_sport_about, Kind.DAYS, listOf(Slot(2_000, FLASH, SHAKE, Pace.LAND), Slot(1_500, WHIP, PULSE), Slot(1_500, ZOOM, PULSE, Pace.WAVE)),
        3..10, Look.VIVID, onBeat = true,
        lines = listOf(Line(R.string.w_sport, During.Start(3_000), Words("", Face.LALEZAR, Ink.OUTLINE, 0xFFF7E45A.toInt(), 0.18f, y = 0.3f, entry = Entry.POP))),
    ),

    QUOTE(
        R.string.t_quote, R.string.t_quote_about, Kind.WORDS, listOf(Slot(6_000, DISSOLVE, ZOOM_IN)), 1..4, Look.FADED, frame = Frame.LINE,
        lines = listOf(Line(R.string.w_quote, During.Whole, Words("", Face.AMIRI, Ink.BOX, size = 0.085f, entry = Entry.WORDS))),
    ),
    LYRICS(
        R.string.t_lyrics, R.string.t_lyrics_about, Kind.WORDS, listOf(Slot(4_000, DISSOLVE, FLOAT), Slot(4_000, DISSOLVE, ZOOM_IN)), 1..8, Look.NIGHT, 0.8f, sparks = Sparks.BOKEH,
        lines = listOf(Line(R.string.w_lyrics, During.Whole, Words("", Face.REEM, Ink.GLOW, 0xFFF3B9C9.toInt(), 0.1f, entry = Entry.LINES))),
    ),
    STATUS(
        R.string.t_status, R.string.t_status_about, Kind.WORDS, listOf(Slot(5_000, DISSOLVE, ZOOM_IN)), 1..5, Look.GOLD, 0.7f, Frame.CARD,
        lines = listOf(Line(R.string.w_status, During.Whole, Words("", Face.TAJAWAL, size = 0.07f, y = 0.86f, entry = Entry.LINES))),
    ),
    TOP(
        R.string.t_top, R.string.t_top_about, Kind.WORDS, listOf(Slot(2_600, ZOOM, PUNCH)), 3..10, Look.VIVID, 0.8f, sound = true,
        lines = listOf(
            Line(R.string.w_top_number, During.Each(down = true), Words("", Face.LALEZAR, Ink.OUTLINE, 0xFFF7C548.toInt(), 0.3f, y = 0.26f, entry = Entry.POP)),
            Line(R.string.w_top, During.Each(down = true), Words("", Face.TAJAWAL, Ink.BOX, size = 0.07f, y = 0.78f, entry = Entry.RISE)),
        ),
    ),
    OFFER(
        R.string.t_offer, R.string.t_offer_about, Kind.WORDS, listOf(Slot(2_200, CIRCLE, ZOOM_IN), Slot(2_200, PUSH, PULSE)), 2..8, Look.VIVID, 0.5f, shape = Shape.PORTRAIT,
        lines = listOf(
            Line(R.string.w_offer, During.Whole, Words("", Face.LALEZAR, Ink.TAG, 0xFFC8506A.toInt(), 0.11f, y = 0.15f, entry = Entry.POP)),
            Line(R.string.w_offer_below, During.End(3_400), Words("", Face.TAJAWAL, Ink.BOX, size = 0.07f, y = 0.85f, entry = Entry.RISE)),
        ),
    );

    /**
     * Puts this style on the clips of [project], and takes more moments out of its videos when they are too few.
     * Its song stays. [text] looks up what words say.
     */
    fun on(project: Project, text: (Int) -> String): Project {
        val spread = project.spread(best.first)
        val clips = spread.clips.mapIndexed { index, clip ->
            val slot = slots[index % slots.size]
            clip.copy(
                pace = if (clip.photo) Pace.EVEN else slot.pace, speed = if (clip.photo) 1f else slot.speed, motion = slot.motion,
                cut = if (index == 0) Cut.NONE else slot.cut, volume = if (sound || project.song == null && slot.pace == Pace.EVEN && slot.speed == 1f) 1f else 0f,
            ).lasting(slot.ms)
        }
        val filled = spread.copy(
            clips = clips, shape = shape, layout = layout, look = look, strength = strength, frame = frame, sparks = sparks, grain = 0f, onBeat = onBeat, template = name,
            words = lines.flatMap { it.words(clips.size, text) },
        )
        return if (onBeat) filled.toBeat() else filled
    }

    private fun Line.words(clips: Int, text: (Int) -> String): List<Words> {
        val words = style.copy(text = text(this.text))
        return when (during) {
            is During.Start -> listOf(words.copy(toMs = during.ms))
            is During.End -> listOf(words.copy(fromMs = -during.ms))
            During.Whole -> listOf(words)
            is During.Each -> (0 until clips).filter { it % during.every == during.nth }.map { clip ->
                words.copy(clip = clip, text = words.text.replace("%d", (if (during.down) clips - clip else clip / during.every + 1).toString()))
            }
        }
    }

    companion object {
        fun named(name: String?): Template? = entries.find { it.name == name }
    }
}
