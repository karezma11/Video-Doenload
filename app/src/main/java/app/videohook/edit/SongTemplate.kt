package app.videohook.edit

import androidx.annotation.StringRes
import app.videohook.R

/** What the styles for photos with a song are sorted by. */
enum class SongKind(@param:StringRes val title: Int) {
    PLAYERS(R.string.song_kind_players), CLASSIC(R.string.song_kind_classic), MODERN(R.string.song_kind_modern), NIGHT(R.string.song_kind_night), CALM(R.string.song_kind_calm),
    LOVE(R.string.song_kind_love), OCCASIONS(R.string.song_kind_occasions), FAITH(R.string.song_kind_faith), MEMORY(R.string.song_kind_memory),
}

/** A finished style for one photo with a song. */
class SongTemplate(
    /** Projects remember it by this. */
    val name: String,
    @param:StringRes val title: Int,
    val kind: SongKind,
    scene: Scene,
    tint: Int,
    ripple: Ripple,
    verse: Verse,
    private val look: Look = Look.NONE,
    private val strength: Float = 1f,
    private val sparks: Sparks = Sparks.NONE,
    private val frame: Frame = Frame.NONE,
    private val motion: Motion = Motion.NONE,
    face: Face = Face.READEX,
    ink: Ink = Ink.PLAIN,
    color: Long = 0xFFFFFFFF,
    depth: Boolean = false,
    /** What stands above everything on special days, in the letters of [greet]. */
    @param:StringRes private val greeting: Int? = null,
    private val greet: Face = Face.READEX,
) {
    val style = SongPhoto(scene, tint, ripple, verse, face = face, ink = ink, color = color.toInt(), depth = depth)

    override fun toString() = name

    /** Puts this style on the photo of [project]. The song and its words stay, and [text] looks up what the greeting says. */
    fun on(project: Project, text: (Int) -> String): Project {
        val old = project.songPhoto ?: SongPhoto()
        val before = named(project.template)?.greeting?.let(text)
        val words = project.words.filter { it.text != before }
        val greeted = greeting?.let { listOf(Words(text(it), greet, Ink.PLAIN, 0xFFFFF1CC.toInt(), size = 0.095f, y = GREETING_Y, entry = Entry.RISE)) }.orEmpty()
        return project.copy(
            clips = project.clips.take(1).map { it.copy(motion = motion, cut = Cut.NONE, effect = Effect.NONE) }, words = greeted + words, layout = Layout.FULL, look = look, strength = strength,
            frame = frame, tint = 0, sparks = sparks, grain = 0f, onBeat = false, template = name,
            songPhoto = style.copy(title = old.title, singer = old.singer, lines = old.lines, lateMs = old.lateMs, size = old.size, up = old.up),
        )
    }

    companion object {
        /** How far down greetings stand. */
        const val GREETING_Y = 0.07f

        private val byName by lazy { entries.associateBy(SongTemplate::name) }

        fun named(name: String?): SongTemplate? = byName[name]

        val entries: List<SongTemplate> = listOf(
            SongTemplate("VINYL_GOLD", R.string.song_t_vinyl_gold, SongKind.PLAYERS, Scene.VINYL, 0, Ripple.MIRROR, Verse.LINE),
            SongTemplate("VINYL_RED", R.string.song_t_vinyl_red, SongKind.PLAYERS, Scene.VINYL, 0xFFD8503F.toInt(), Ripple.BARS, Verse.FILL),
            SongTemplate("VINYL_NIGHT", R.string.song_t_vinyl_night, SongKind.PLAYERS, Scene.VINYL, 0xFF9FB2FF.toInt(), Ripple.RING, Verse.WORDS, sparks = Sparks.STARS),
            SongTemplate("SLEEVE_CORAL", R.string.song_t_sleeve_coral, SongKind.PLAYERS, Scene.SLEEVE, 0, Ripple.MIRROR, Verse.LINE),
            SongTemplate("SLEEVE_MINT", R.string.song_t_sleeve_mint, SongKind.PLAYERS, Scene.SLEEVE, 0xFF6CC5A8.toInt(), Ripple.LINE, Verse.THREE),
            SongTemplate("DISC_SILVER", R.string.song_t_disc_silver, SongKind.PLAYERS, Scene.DISC, 0, Ripple.HALO, Verse.LINE),
            SongTemplate("DISC_PINK", R.string.song_t_disc_pink, SongKind.PLAYERS, Scene.DISC, 0xFFF29BB6.toInt(), Ripple.CIRCLES, Verse.FILL, sparks = Sparks.GLINTS),
            SongTemplate("PLAYER_GLASS", R.string.song_t_player_glass, SongKind.PLAYERS, Scene.PLAYER, 0, Ripple.MIRROR, Verse.LINE),
            SongTemplate("PLAYER_PURPLE", R.string.song_t_player_purple, SongKind.PLAYERS, Scene.PLAYER, 0xFF8E72C9.toInt(), Ripple.DOTS, Verse.FILL),
            SongTemplate("PHONE_DARK", R.string.song_t_phone_dark, SongKind.PLAYERS, Scene.PHONE, 0, Ripple.MIRROR, Verse.LINE),
            SongTemplate("PHONE_ROSE", R.string.song_t_phone_rose, SongKind.PLAYERS, Scene.PHONE, 0xFFE9A0AE.toInt(), Ripple.DOTS, Verse.THREE, sparks = Sparks.HEARTS),
            SongTemplate("HEADPHONES_BLUE", R.string.song_t_headphones_blue, SongKind.PLAYERS, Scene.HEADPHONES, 0, Ripple.HALO, Verse.LINE),
            SongTemplate("HEADPHONES_ORANGE", R.string.song_t_headphones_orange, SongKind.PLAYERS, Scene.HEADPHONES, 0xFFDB7440.toInt(), Ripple.BARS, Verse.LARGE, face = Face.LALEZAR),
            SongTemplate("CASSETTE_YELLOW", R.string.song_t_cassette_yellow, SongKind.CLASSIC, Scene.CASSETTE, 0, Ripple.MIRROR, Verse.LINE, look = Look.VINTAGE, strength = 0.7f),
            SongTemplate("CASSETTE_PINK", R.string.song_t_cassette_pink, SongKind.CLASSIC, Scene.CASSETTE, 0xFFE4779B.toInt(), Ripple.BARS, Verse.FILL, look = Look.TAPE, strength = 0.6f, sparks = Sparks.DUST),
            SongTemplate("RADIO_WOOD", R.string.song_t_radio_wood, SongKind.CLASSIC, Scene.RADIO, 0, Ripple.LINE, Verse.LINE, look = Look.SEPIA, strength = 0.5f, face = Face.AMIRI),
            SongTemplate("RADIO_GREEN", R.string.song_t_radio_green, SongKind.CLASSIC, Scene.RADIO, 0xFF4E7A62.toInt(), Ripple.DOTS, Verse.THREE, look = Look.FADED),
            SongTemplate("TV_ORANGE", R.string.song_t_tv_orange, SongKind.CLASSIC, Scene.TV, 0, Ripple.MIRROR, Verse.LINE, look = Look.TAPE, strength = 0.7f),
            SongTemplate("TV_BLUE", R.string.song_t_tv_blue, SongKind.CLASSIC, Scene.TV, 0xFF4C7FC4.toInt(), Ripple.BARS, Verse.WORDS, look = Look.VINTAGE),
            SongTemplate("GRAMOPHONE_GOLD", R.string.song_t_gramophone_gold, SongKind.CLASSIC, Scene.GRAMOPHONE, 0, Ripple.LINE, Verse.LINE, look = Look.SEPIA, strength = 0.7f, sparks = Sparks.NOTES, face = Face.AMIRI),
            SongTemplate("GRAMOPHONE_COPPER", R.string.song_t_gramophone_copper, SongKind.CLASSIC, Scene.GRAMOPHONE, 0xFFC87248.toInt(), Ripple.CIRCLES, Verse.FILL, look = Look.MONO),
            SongTemplate("FILM_BLACK", R.string.song_t_film_black, SongKind.CLASSIC, Scene.FILM, 0, Ripple.MIRROR, Verse.LINE, look = Look.MONO),
            SongTemplate("FILM_SEPIA", R.string.song_t_film_sepia, SongKind.CLASSIC, Scene.FILM, 0xFF3A2A1E.toInt(), Ripple.LINE, Verse.THREE, look = Look.SEPIA, sparks = Sparks.DUST, face = Face.AMIRI),
            SongTemplate("RING_WHITE", R.string.song_t_ring_white, SongKind.MODERN, Scene.RING, 0, Ripple.RING, Verse.LINE),
            SongTemplate("RING_TEAL", R.string.song_t_ring_teal, SongKind.MODERN, Scene.RING, 0xFF4FD0C5.toInt(), Ripple.HALO, Verse.FILL),
            SongTemplate("RING_SUN", R.string.song_t_ring_sun, SongKind.MODERN, Scene.RING, 0xFFF2A33A.toInt(), Ripple.CIRCLES, Verse.LARGE, sparks = Sparks.LIGHT, face = Face.LALEZAR),
            SongTemplate("COVER_YELLOW", R.string.song_t_cover_yellow, SongKind.MODERN, Scene.COVER, 0, Ripple.NONE, Verse.LINE, depth = true, motion = Motion.ZOOM_IN, face = Face.ALEXANDRIA),
            SongTemplate("COVER_RED", R.string.song_t_cover_red, SongKind.MODERN, Scene.COVER, 0xFFE5392F.toInt(), Ripple.BARS, Verse.LARGE, depth = true, motion = Motion.ZOOM_IN, look = Look.MONO, face = Face.LALEZAR),
            SongTemplate("FULL_CLEAN", R.string.song_t_full_clean, SongKind.MODERN, Scene.FULL, 0, Ripple.MIRROR, Verse.LINE, motion = Motion.ZOOM_IN),
            SongTemplate("FULL_DEPTH", R.string.song_t_full_depth, SongKind.MODERN, Scene.FULL, 0, Ripple.LINE, Verse.FILL, depth = true, motion = Motion.ZOOM_IN),
            SongTemplate("FULL_BIG", R.string.song_t_full_big, SongKind.MODERN, Scene.FULL, 0xFFF6D27A.toInt(), Ripple.NONE, Verse.LARGE, motion = Motion.FLOAT, face = Face.LALEZAR, ink = Ink.OUTLINE),
            SongTemplate("PAGE_GREEN", R.string.song_t_page_green, SongKind.MODERN, Scene.PAGE, 0, Ripple.LINE, Verse.PAGE),
            SongTemplate("PAGE_PLUM", R.string.song_t_page_plum, SongKind.MODERN, Scene.PAGE, 0xFF5A2B57.toInt(), Ripple.MIRROR, Verse.PAGE, face = Face.TAJAWAL),
            SongTemplate("TICKET_PAPER", R.string.song_t_ticket_paper, SongKind.MODERN, Scene.TICKET, 0, Ripple.MIRROR, Verse.LINE),
            SongTemplate("TICKET_BLUE", R.string.song_t_ticket_blue, SongKind.MODERN, Scene.TICKET, 0xFF2F5D8C.toInt(), Ripple.DOTS, Verse.WORDS),
            SongTemplate("NEON_PINK", R.string.song_t_neon_pink, SongKind.NIGHT, Scene.NEON, 0, Ripple.MIRROR, Verse.FILL, ink = Ink.GLOW, color = 0xFFFF8AB5),
            SongTemplate("NEON_BLUE", R.string.song_t_neon_blue, SongKind.NIGHT, Scene.NEON, 0xFF38C8FF.toInt(), Ripple.RING, Verse.LINE, ink = Ink.GLOW, color = 0xFF9BE4FF),
            SongTemplate("NEON_GREEN", R.string.song_t_neon_green, SongKind.NIGHT, Scene.NEON, 0xFF6BE38A.toInt(), Ripple.BARS, Verse.LARGE, ink = Ink.GLOW, color = 0xFFB4F5C4),
            SongTemplate("CONCERT_PURPLE", R.string.song_t_concert_purple, SongKind.NIGHT, Scene.CONCERT, 0, Ripple.NONE, Verse.LARGE, face = Face.LALEZAR),
            SongTemplate("CONCERT_RED", R.string.song_t_concert_red, SongKind.NIGHT, Scene.CONCERT, 0xFFFF5A4D.toInt(), Ripple.NONE, Verse.WORDS, sparks = Sparks.GLINTS),
            SongTemplate("MOON_GOLD", R.string.song_t_moon_gold, SongKind.NIGHT, Scene.MOON, 0, Ripple.HALO, Verse.LINE, sparks = Sparks.STARS),
            SongTemplate("MOON_BLUE", R.string.song_t_moon_blue, SongKind.NIGHT, Scene.MOON, 0xFFB9D4FF.toInt(), Ripple.NONE, Verse.THREE, look = Look.COOL, strength = 0.5f),
            SongTemplate("FULL_RAIN", R.string.song_t_full_rain, SongKind.NIGHT, Scene.FULL, 0xFF9FC6E8.toInt(), Ripple.LINE, Verse.LINE, motion = Motion.ZOOM_IN, look = Look.MOODY, sparks = Sparks.RAIN),
            SongTemplate("POLAROID_WHITE", R.string.song_t_polaroid_white, SongKind.CALM, Scene.POLAROID, 0, Ripple.LINE, Verse.LINE),
            SongTemplate("POLAROID_SNOW", R.string.song_t_polaroid_snow, SongKind.CALM, Scene.POLAROID, 0, Ripple.NONE, Verse.FILL, look = Look.COOL, strength = 0.6f, sparks = Sparks.SNOW),
            SongTemplate("GLOBE_WOOD", R.string.song_t_globe_wood, SongKind.CALM, Scene.GLOBE, 0, Ripple.CIRCLES, Verse.LINE),
            SongTemplate("GOLD_FRAME", R.string.song_t_gold_frame, SongKind.CALM, Scene.GOLD, 0, Ripple.LINE, Verse.LINE, face = Face.AMIRI),
            SongTemplate("FULL_PETALS", R.string.song_t_full_petals, SongKind.CALM, Scene.FULL, 0xFFF6C4CC.toInt(), Ripple.LINE, Verse.THREE, motion = Motion.ZOOM_OUT, look = Look.PASTEL, sparks = Sparks.PETALS),
            SongTemplate("FULL_GLITTER", R.string.song_t_full_glitter, SongKind.CALM, Scene.FULL, 0xFFFFE9B0.toInt(), Ripple.MIRROR, Verse.LINE, motion = Motion.FLOAT, look = Look.SOFT, sparks = Sparks.GLITTER),
            SongTemplate("FULL_LEAVES", R.string.song_t_full_leaves, SongKind.CALM, Scene.FULL, 0xFFE0A03A.toInt(), Ripple.DOTS, Verse.LINE, motion = Motion.PAN, look = Look.AUTUMN, sparks = Sparks.LEAVES),
            SongTemplate("HEART_RED", R.string.song_t_heart_red, SongKind.LOVE, Scene.HEART, 0, Ripple.MIRROR, Verse.LINE, sparks = Sparks.HEARTS),
            SongTemplate("HEART_ROSE", R.string.song_t_heart_rose, SongKind.LOVE, Scene.HEART, 0xFFF29BB6.toInt(), Ripple.LINE, Verse.FILL, sparks = Sparks.PETALS, face = Face.LEMONADA),
            SongTemplate("POLAROID_LOVE", R.string.song_t_polaroid_love, SongKind.LOVE, Scene.POLAROID, 0xFFFDEEF0.toInt(), Ripple.MIRROR, Verse.LINE, look = Look.ROSE, strength = 0.6f, sparks = Sparks.HEARTS),
            SongTemplate("PLAYER_LOVE", R.string.song_t_player_love, SongKind.LOVE, Scene.PLAYER, 0xFFE4576B.toInt(), Ripple.DOTS, Verse.LINE, sparks = Sparks.HEARTS),
            SongTemplate("BIRTHDAY", R.string.song_t_birthday, SongKind.OCCASIONS, Scene.RING, 0xFFF2B544.toInt(), Ripple.RING, Verse.LINE, sparks = Sparks.CONFETTI, frame = Frame.BALLOONS, greeting = R.string.song_w_birthday, greet = Face.LALEZAR),
            SongTemplate("BIRTHDAY_VINYL", R.string.song_t_birthday_vinyl, SongKind.OCCASIONS, Scene.VINYL, 0xFFE4576B.toInt(), Ripple.BARS, Verse.LINE, sparks = Sparks.STREAMERS, greeting = R.string.song_w_birthday, greet = Face.MARHEY),
            SongTemplate("WEDDING", R.string.song_t_wedding, SongKind.OCCASIONS, Scene.GOLD, 0, Ripple.LINE, Verse.LINE, sparks = Sparks.PETALS, frame = Frame.FLOWERS, greeting = R.string.song_w_wedding, greet = Face.RUQAA),
            SongTemplate("ENGAGEMENT", R.string.song_t_engagement, SongKind.OCCASIONS, Scene.HEART, 0xFFD9A05B.toInt(), Ripple.LINE, Verse.LINE, sparks = Sparks.GLINTS, frame = Frame.FLOWERS, greeting = R.string.song_w_engagement, greet = Face.RUQAA),
            SongTemplate("SEBOU", R.string.song_t_sebou, SongKind.OCCASIONS, Scene.MOON, 0xFFBFE0F5.toInt(), Ripple.NONE, Verse.LINE, sparks = Sparks.BALLOONS, greeting = R.string.song_w_sebou, greet = Face.LEMONADA),
            SongTemplate("GRADUATION", R.string.song_t_graduation, SongKind.OCCASIONS, Scene.CONCERT, 0xFFE3B65A.toInt(), Ripple.NONE, Verse.LINE, sparks = Sparks.CONFETTI, greeting = R.string.song_w_graduation, greet = Face.LALEZAR),
            SongTemplate("RAMADAN", R.string.song_t_ramadan, SongKind.FAITH, Scene.ARCH, 0, Ripple.LINE, Verse.LINE, sparks = Sparks.CRESCENTS, frame = Frame.LANTERNS, greeting = R.string.song_w_ramadan, greet = Face.RUQAA),
            SongTemplate("RAMADAN_NIGHT", R.string.song_t_ramadan_night, SongKind.FAITH, Scene.MOON, 0xFFF1D590.toInt(), Ripple.NONE, Verse.LINE, sparks = Sparks.STARS, frame = Frame.LANTERNS, greeting = R.string.song_w_ramadan, greet = Face.KATIBEH),
            SongTemplate("EID", R.string.song_t_eid, SongKind.FAITH, Scene.ARCH, 0xFF5B2348.toInt(), Ripple.MIRROR, Verse.LINE, sparks = Sparks.CONFETTI, greeting = R.string.song_w_eid, greet = Face.RAKKAS),
            SongTemplate("REMEMBRANCE", R.string.song_t_remembrance, SongKind.MEMORY, Scene.GOLD, 0xFFC4CAD2.toInt(), Ripple.NONE, Verse.LINE, look = Look.MONO, sparks = Sparks.FIREFLIES, face = Face.AMIRI, greeting = R.string.song_w_remembrance, greet = Face.AMIRI),
            SongTemplate("ALWAYS_HERE", R.string.song_t_always_here, SongKind.MEMORY, Scene.POLAROID, 0, Ripple.NONE, Verse.LINE, look = Look.MONO, strength = 0.8f, sparks = Sparks.DUST, face = Face.AMIRI, greeting = R.string.song_w_always, greet = Face.RUQAA),
            SongTemplate("OLD_DAYS", R.string.song_t_old_days, SongKind.MEMORY, Scene.FILM, 0xFF2C2620.toInt(), Ripple.LINE, Verse.LINE, look = Look.FADED, sparks = Sparks.LIGHT, greeting = R.string.song_w_days, greet = Face.RUQAA),
        )
    }
}
