package app.videohook.edit.templates

import app.videohook.R
import app.videohook.edit.Cut
import app.videohook.edit.During
import app.videohook.edit.Effect
import app.videohook.edit.Entry
import app.videohook.edit.Face
import app.videohook.edit.Frame
import app.videohook.edit.Ink
import app.videohook.edit.Kind
import app.videohook.edit.Line
import app.videohook.edit.Look
import app.videohook.edit.Motion
import app.videohook.edit.Slot
import app.videohook.edit.Sparks
import app.videohook.edit.Template
import app.videohook.edit.Words

internal fun intros(): List<Template> = listOf(
    Template(
        "TRAILER", R.string.t_trailer, R.string.t_trailer_about, Kind.INTROS, listOf(Slot(2_200, Cut.BLACK, Motion.ZOOM_IN), Slot(1_600, Cut.BLACK, Motion.ZOOM_OUT), Slot(1_000, Cut.FLASH, Motion.PUNCH), Slot(1_000, Cut.FLASH, Motion.PUNCH)),
        5..12, Look.CINEMA, frame = Frame.BARS,
        lines = listOf(
            Line(R.string.w_trailer, During.Start(3_600), Words("", Face.RAKKAS, size = 0.11f, entry = Entry.LINES)),
            Line(R.string.w_trailer_end, During.End(2_000), Words("", Face.RAKKAS, Ink.GLOW, 0xFFFFC36B.toInt(), 0.2f, entry = Entry.POP)),
        ),
    ),
    Template(
        "LOGO", R.string.t_logo, R.string.t_logo_about, Kind.INTROS,
        listOf(Slot(3_500, Cut.BLUR, Motion.DOLLY, effect = Effect.FOCUS), Slot(2_500, Cut.FLARE, Motion.ZOOM_IN)), 1..3,
        Look.MOODY, sparks = Sparks.GLINTS,
        lines = listOf(Line(R.string.w_logo, During.At(800, 6_000), Words("", Face.ALEXANDRIA, Ink.SILVER, size = 0.145f, y = 0.5f, entry = Entry.WIPE))),
    ),
    Template(
        "CHANNEL", R.string.t_channel, R.string.t_channel_about, Kind.INTROS,
        listOf(Slot(600, Cut.WHIP, Motion.PUNCH), Slot(600, Cut.GLITCH, Motion.PUNCH), Slot(600, Cut.ZOOM, Motion.PUNCH)), 4..8,
        Look.VIVID, onBeat = true,
        lines = listOf(Line(R.string.w_channel, During.End(1_800), Words("", Face.LALEZAR, Ink.SHADOW, 0xFFF7C548.toInt(), size = 0.17f, y = 0.5f, entry = Entry.STAMP))),
    ),
    Template(
        "SUBSCRIBE", R.string.t_subscribe, R.string.t_subscribe_about, Kind.INTROS,
        listOf(Slot(3_500, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(2_500, Cut.PUSH, Motion.ZOOM_OUT)), 1..6,
        Look.NONE,
        lines = listOf(
            Line(R.string.w_subscribe, During.Whole, Words("", Face.ALEXANDRIA, Ink.TAG, 0xFFE5392F.toInt(), size = 0.1f, y = 0.74f, entry = Entry.POP)),
            Line(R.string.w_subscribe_2, During.At(1_500, 60_000), Words("", Face.MARHEY, Ink.BUBBLE, size = 0.065f, x = 0.62f, y = 0.62f, entry = Entry.POP)),
        ),
    ),
    Template(
        "END_SCREEN", R.string.t_end_screen, R.string.t_end_screen_about, Kind.INTROS,
        listOf(Slot(5_000, Cut.DISSOLVE, Motion.FLOAT), Slot(5_000, Cut.DISSOLVE, Motion.ZOOM_IN)), 1..3,
        Look.COOL, frame = Frame.POST, tint = 0xFF1F2F4A.toInt(),
        lines = listOf(Line(R.string.w_end_screen, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFF22282B.toInt(), size = 0.06f, y = 0.835f, entry = Entry.FADE))),
    ),
    Template(
        "EPISODE", R.string.t_episode, R.string.t_episode_about, Kind.INTROS, listOf(Slot(2_200, Cut.BLACK, Motion.DOLLY), Slot(2_200, Cut.COVER, Motion.ZOOM_IN)), 2..8,
        Look.MOODY, frame = Frame.BARS,
        lines = listOf(
            Line(R.string.w_episode, During.Start(4_400), Words("", Face.READEX, Ink.PLAIN, 0xFFE5392F.toInt(), size = 0.06f, y = 0.42f, entry = Entry.FADE)),
            Line(R.string.w_episode_2, During.Start(4_400), Words("", Face.RAKKAS, size = 0.17f, y = 0.52f, entry = Entry.WIPE)),
        ),
    ),
    Template(
        "COMING_SOON", R.string.t_coming_soon, R.string.t_coming_soon_about, Kind.INTROS,
        listOf(Slot(900, Cut.BLACK, Motion.ZOOM_IN), Slot(900, Cut.FLASH, Motion.DOLLY), Slot(900, Cut.SHUTTER)), 3..10,
        Look.BLEACH, frame = Frame.BARS,
        lines = listOf(Line(R.string.w_coming_soon, During.End(2_700), Words("", Face.KATIBEH, Ink.GLOW, size = 0.24f, y = 0.5f, entry = Entry.FLICKER))),
    ),
    Template(
        "THREE_TWO_ONE", R.string.t_three_two_one, R.string.t_three_two_one_about, Kind.INTROS,
        listOf(Slot(1_000, Cut.CLOCK, Motion.PUNCH, effect = Effect.OLD_FILM), Slot(1_000, Cut.CLOCK, Motion.PUNCH, effect = Effect.OLD_FILM)), 3..3,
        Look.NOIR,
        lines = listOf(Line(R.string.w_three_two_one, During.Each(down = true), Words("", Face.ALEXANDRIA, size = 0.55f, y = 0.5f, entry = Entry.STAMP))),
    ),
    Template(
        "GLITCH_TITLE", R.string.t_glitch_title, R.string.t_glitch_title_about, Kind.INTROS,
        listOf(Slot(1_800, Cut.GLITCH, Motion.JITTER, effect = Effect.SPLIT), Slot(1_800, Cut.PIXELS, Motion.HANDHELD, effect = Effect.SPLIT)), 1..6,
        Look.CYBER, frame = Frame.CORNERS, tint = 0xFF7FE7FF.toInt(),
        lines = listOf(Line(R.string.w_glitch_title, During.Whole, Words("", Face.ALEXANDRIA, Ink.GLOW, 0xFF7FE7FF.toInt(), size = 0.12f, y = 0.5f, entry = Entry.FLICKER))),
    ),
    Template(
        "GOLD_DUST", R.string.t_gold_dust, R.string.t_gold_dust_about, Kind.INTROS,
        listOf(Slot(3_600, Cut.DISSOLVE, Motion.DOLLY), Slot(3_600, Cut.FLARE, Motion.ZOOM_IN)), 1..5,
        Look.MOODY, sparks = Sparks.GLITTER,
        lines = listOf(Line(R.string.w_gold_dust, During.Whole, Words("", Face.RUQAA, Ink.GOLD, size = 0.2f, y = 0.5f, entry = Entry.WIPE))),
    ),
    Template(
        "SIMPLE_TITLE", R.string.t_simple_title, R.string.t_simple_title_about, Kind.INTROS,
        listOf(Slot(3_000, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(3_000, Cut.DISSOLVE, Motion.PAN)), 1..8,
        Look.SOFT, frame = Frame.LINE,
        lines = listOf(
            Line(R.string.w_simple_title, During.Whole, Words("", Face.REEM, size = 0.13f, y = 0.47f, entry = Entry.RISE)),
            Line(R.string.w_simple_title_2, During.Whole, Words("", Face.TAJAWAL, size = 0.055f, y = 0.56f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "PODCAST", R.string.t_podcast, R.string.t_podcast_about, Kind.INTROS, listOf(Slot(4_000, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(4_000, Cut.DISSOLVE, Motion.FLOAT)), 1..4,
        Look.MOODY, frame = Frame.ROUND, tint = 0xFF2B2436.toInt(), sparks = Sparks.BARS, sound = true,
        lines = listOf(
            Line(R.string.w_podcast, During.Whole, Words("", Face.MESSIRI, size = 0.095f, y = 0.775f, entry = Entry.FADE)),
            Line(R.string.w_podcast_2, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFFC9B8F5.toInt(), size = 0.052f, y = 0.83f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "CREDITS", R.string.t_credits, R.string.t_credits_about, Kind.INTROS, listOf(Slot(5_000, Cut.BLACK, Motion.SINK), Slot(5_000, Cut.BLACK, Motion.DOLLY)), 1..5,
        Look.MONO, frame = Frame.BAND, tint = 0xFF0A0C0D.toInt(),
        lines = listOf(Line(R.string.w_credits, During.Whole, Words("", Face.AMIRI, size = 0.075f, y = 0.5f, entry = Entry.LINES))),
    ),
)
