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
import app.videohook.edit.Layout
import app.videohook.edit.Line
import app.videohook.edit.Look
import app.videohook.edit.Motion
import app.videohook.edit.Slot
import app.videohook.edit.Template
import app.videohook.edit.Words

internal fun retro(): List<Template> = listOf(
    Template(
        "STRIP", R.string.t_strip, R.string.t_strip_about, Kind.RETRO, listOf(Slot(1_800, Cut.PUSH, Motion.ZOOM_IN), Slot(1_800, Cut.PUSH, Motion.ZOOM_OUT)), 4..14, Look.FADED, frame = Frame.FILM,
        lines = listOf(Line(R.string.w_strip, During.Start(3_000), Words("", Face.REEM, size = 0.1f, y = 0.8f, entry = Entry.SLIDE))),
    ),
    Template(
        "ALBUM", R.string.t_album, R.string.t_album_about, Kind.RETRO, listOf(Slot(2_600, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(2_600, Cut.DISSOLVE)), 4..14, Look.VINTAGE, frame = Frame.PAPER,
        lines = listOf(Line(R.string.w_album, During.Whole, Words("", Face.RUQAA, Ink.PLAIN, 0xFF4A3524.toInt(), 0.09f, y = 0.93f, entry = Entry.FADE))),
    ),
    Template(
        "OLD_CAMERA", R.string.t_old_camera, R.string.t_old_camera_about, Kind.RETRO, listOf(Slot(2_400, Cut.GLITCH, Motion.FLOAT), Slot(2_000, Cut.GLITCH)), 3..12, Look.TAPE, frame = Frame.FINDER, sound = true,
        lines = listOf(Line(R.string.w_old_camera, During.Whole, Words("", Face.READEX, size = 0.05f, x = 0.72f, y = 0.9f, entry = Entry.NONE))),
    ),
    Template(
        "OLD_TV", R.string.t_old_tv, R.string.t_old_tv_about, Kind.RETRO,
        listOf(Slot(2_600, Cut.GLITCH, effect = Effect.SCAN), Slot(2_600, Cut.GLITCH, Motion.ZOOM_IN, effect = Effect.SCAN)), 1..8,
        Look.VINTAGE, frame = Frame.TV,
        lines = listOf(Line(R.string.w_old_tv, During.Whole, Words("", Face.LALEZAR, Ink.PLAIN, 0xFFF7E3C6.toInt(), size = 0.1f, y = 0.88f, entry = Entry.FLICKER))),
    ),
    Template(
        "NEWSPAPER", R.string.t_newspaper, R.string.t_newspaper_about, Kind.RETRO, listOf(Slot(3_000, Cut.SPIN), Slot(3_000, Cut.SPIN, Motion.ZOOM_IN)), 1..6,
        Look.MONO, frame = Frame.NEWSPAPER,
        lines = listOf(
            Line(R.string.w_newspaper, During.Whole, Words("", Face.RAKKAS, Ink.PLAIN, 0xFF1A1A1A.toInt(), size = 0.15f, y = 0.155f, entry = Entry.STAMP)),
            Line(R.string.w_newspaper_2, During.Whole, Words("", Face.AMIRI, Ink.PLAIN, 0xFF1A1A1A.toInt(), size = 0.062f, y = 0.76f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "SILENT_FILM", R.string.t_silent_film, R.string.t_silent_film_about, Kind.RETRO,
        listOf(Slot(2_600, Cut.BLACK, effect = Effect.OLD_FILM), Slot(2_600, Cut.CIRCLE, effect = Effect.OLD_FILM)), 2..8,
        Look.NOIR,
        lines = listOf(
            Line(R.string.w_silent_film, During.Start(2_600), Words("", Face.AMIRI, Ink.BOX, size = 0.1f, y = 0.5f, entry = Entry.FADE)),
            Line(R.string.w_silent_film_2, During.End(2_600), Words("", Face.AMIRI, Ink.BOX, size = 0.13f, y = 0.5f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "OLD_COMPUTER", R.string.t_old_computer, R.string.t_old_computer_about, Kind.RETRO, listOf(Slot(1_700, Cut.PIXELS), Slot(1_700, Cut.TILES)), 2..10,
        Look.PASTEL, frame = Frame.WINDOW, tint = 0xFFC9B8F5.toInt(),
        lines = listOf(Line(R.string.w_old_computer, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFF3A2F5B.toInt(), size = 0.065f, x = 0.3f, y = 0.885f, entry = Entry.TYPE))),
    ),
    Template(
        "VHS_NIGHT", R.string.t_vhs_night, R.string.t_vhs_night_about, Kind.RETRO,
        listOf(Slot(2_000, Cut.GLITCH, Motion.HANDHELD, effect = Effect.SCAN), Slot(2_000, Cut.STROBE, Motion.HANDHELD, effect = Effect.SCAN)), 2..10,
        Look.TAPE, frame = Frame.FINDER,
        lines = listOf(Line(R.string.w_vhs_night, During.Whole, Words("", Face.READEX, Ink.PLAIN, 0xFFF7E08A.toInt(), size = 0.05f, x = 0.3f, y = 0.9f, entry = Entry.NONE))),
    ),
    Template(
        "EIGHTIES", R.string.t_eighties, R.string.t_eighties_about, Kind.RETRO, listOf(Slot(1_300, Cut.SLANT, Motion.PUNCH), Slot(1_300, Cut.BLINDS, Motion.ZOOM_IN)), 3..12,
        Look.CYBER, frame = Frame.NEON, tint = 0xFFB45CFF.toInt(),
        lines = listOf(Line(R.string.w_eighties, During.Whole, Words("", Face.RAKKAS, Ink.SUNSET, 0xFF7FE7FF.toInt(), size = 0.18f, y = 0.5f, entry = Entry.BEAT))),
    ),
    Template(
        "SEVENTIES", R.string.t_seventies, R.string.t_seventies_about, Kind.RETRO, listOf(Slot(1_800, Cut.CLOCK, Motion.SWING), Slot(1_800, Cut.CIRCLE, Motion.ZOOM_IN)), 3..12,
        Look.AUTUMN, frame = Frame.WAVES, tint = 0xFFE08A3C.toInt(),
        lines = listOf(Line(R.string.w_seventies, During.Whole, Words("", Face.LEMONADA, Ink.SHADOW, 0xFFF7D07A.toInt(), size = 0.15f, y = 0.5f, entry = Entry.SPIN))),
    ),
    Template(
        "ARCADE", R.string.t_arcade, R.string.t_arcade_about, Kind.RETRO,
        listOf(Slot(1_200, Cut.PIXELS, Motion.STEPS, effect = Effect.PIXELS), Slot(1_200, Cut.TILES, Motion.STEPS, effect = Effect.PIXELS)), 4..14,
        Look.VIVID, frame = Frame.GAME, tint = 0xFFF7C548.toInt(),
        lines = listOf(Line(R.string.w_arcade, During.Each(), Words("", Face.ALEXANDRIA, Ink.OUTLINE, 0xFFF7C548.toInt(), size = 0.1f, y = 0.18f, entry = Entry.POP))),
    ),
    Template(
        "POP_ART", R.string.t_pop_art, R.string.t_pop_art_about, Kind.RETRO,
        listOf(Slot(1_500, Cut.TILES, Motion.PULSE, effect = Effect.QUAD), Slot(1_500, Cut.BLINDS, Motion.PULSE, effect = Effect.QUAD)), 2..8,
        Look.VIVID, tint = 0xFFFF4FA3.toInt(),
        lines = listOf(Line(R.string.w_pop_art, During.Whole, Words("", Face.LALEZAR, Ink.OUTLINE, 0xFFFFE27A.toInt(), size = 0.2f, y = 0.5f, entry = Entry.STAMP))),
    ),
    Template(
        "CASSETTE", R.string.t_cassette, R.string.t_cassette_about, Kind.RETRO, listOf(Slot(3_000, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(3_000, Cut.CLOCK)), 1..8,
        Look.VINTAGE, frame = Frame.PLAYER, tint = 0xFF8A4B2A.toInt(),
        lines = listOf(
            Line(R.string.w_cassette, During.Whole, Words("", Face.RUQAA, Ink.PLAIN, 0xFFFFE9CC.toInt(), size = 0.1f, y = 0.64f, entry = Entry.FADE)),
            Line(R.string.w_cassette_2, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFFF0CDA4.toInt(), size = 0.048f, y = 0.695f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "OLD_POSTER", R.string.t_old_poster, R.string.t_old_poster_about, Kind.RETRO, listOf(Slot(2_800, Cut.TEAR, Motion.ZOOM_IN), Slot(2_800, Cut.PAGE, Motion.DOLLY)), 1..6,
        Look.FADED, frame = Frame.TORN, tint = 0xFFE4CFA4.toInt(),
        lines = listOf(Line(R.string.w_old_poster, During.Whole, Words("", Face.BLAKA, Ink.PLAIN, 0xFFF7E3C6.toInt(), size = 0.22f, y = 0.78f, entry = Entry.WIPE))),
    ),
    Template(
        "PHOTO_BOOTH", R.string.t_photo_booth, R.string.t_photo_booth_about, Kind.RETRO, listOf(Slot(1_100), Slot(1_100)), 3..9,
        Look.MONO, layout = Layout.BANDS, tint = 0xFFF7F3EA.toInt(),
        lines = listOf(Line(R.string.w_photo_booth, During.Whole, Words("", Face.MARHEY, Ink.MARKER, size = 0.08f, y = 0.5f, entry = Entry.STAMP))),
    ),
)
