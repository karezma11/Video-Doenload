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

internal fun cinema(): List<Template> = listOf(
    Template(
        "CINEMATIC", R.string.t_cinematic, R.string.t_cinematic_about, Kind.CINEMA, listOf(Slot(3_000, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(3_000, Cut.DISSOLVE, Motion.PAN), Slot(3_000, Cut.DISSOLVE, Motion.ZOOM_OUT)),
        3..8, Look.CINEMA, frame = Frame.BARS, sound = true,
        lines = listOf(Line(R.string.w_cinematic, During.Start(3_600), Words("", Face.AMIRI, size = 0.1f, entry = Entry.FADE))),
    ),
    Template(
        "SLOW_WALK", R.string.t_slow_walk, R.string.t_slow_walk_about, Kind.CINEMA, listOf(Slot(4_000, Cut.DISSOLVE, Motion.ZOOM_IN, speed = 0.5f), Slot(3_000, Cut.DISSOLVE, speed = 0.5f)),
        1..4, Look.GOLD, frame = Frame.BARS,
        lines = listOf(Line(R.string.w_slow_walk, During.Whole, Words("", Face.TAJAWAL, size = 0.065f, y = 0.78f, entry = Entry.WORDS))),
    ),
    Template(
        "NOIR", R.string.t_noir, R.string.t_noir_about, Kind.CINEMA, listOf(Slot(2_600, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(2_600, Cut.DISSOLVE, Motion.ZOOM_OUT)),
        3..10, Look.NOIR, frame = Frame.LINE,
        lines = listOf(Line(R.string.w_noir, During.End(3_200), Words("", Face.AMIRI, size = 0.085f, y = 0.8f, entry = Entry.FADE))),
    ),
    Template(
        "SERIES", R.string.t_series, R.string.t_series_about, Kind.CINEMA, listOf(Slot(2_000, Cut.BLACK, Motion.ZOOM_IN), Slot(2_000, Cut.BLACK, Motion.PAN), Slot(2_000, Cut.DISSOLVE, Motion.ZOOM_OUT)),
        3..7, Look.CINEMA,
        lines = listOf(
            Line(R.string.w_series, During.Whole, Words("", Face.LALEZAR, Ink.GLOW, 0xFFE5392F.toInt(), 0.2f, y = 0.47f, entry = Entry.POP)),
            Line(R.string.w_series_part, During.Whole, Words("", Face.READEX, size = 0.048f, y = 0.6f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "GOLDEN_AGE", R.string.t_golden_age, R.string.t_golden_age_about, Kind.CINEMA,
        listOf(Slot(3_200, Cut.BLACK, Motion.DOLLY), Slot(3_200, Cut.DISSOLVE, Motion.ZOOM_IN)), 3..10,
        Look.GOLD, frame = Frame.BARS, sparks = Sparks.DUST,
        lines = listOf(Line(R.string.w_golden_age, During.Start(4_000), Words("", Face.MESSIRI, Ink.GOLD, size = 0.15f, y = 0.5f, entry = Entry.WIPE))),
    ),
    Template(
        "OPENING_NIGHT", R.string.t_opening_night, R.string.t_opening_night_about, Kind.CINEMA,
        listOf(Slot(2_800, Cut.DOORS, Motion.ZOOM_IN, effect = Effect.SPOTLIGHT), Slot(2_800, Cut.DOORS, Motion.DOLLY)), 3..8,
        Look.MOODY,
        lines = listOf(Line(R.string.w_opening_night, During.Start(3_200), Words("", Face.KATIBEH, Ink.GOLD, size = 0.13f, y = 0.5f, entry = Entry.FADE))),
    ),
    Template(
        "THRILLER", R.string.t_thriller, R.string.t_thriller_about, Kind.CINEMA,
        listOf(Slot(2_200, Cut.BLACK, Motion.HANDHELD), Slot(1_500, Cut.FLASH, Motion.JITTER), Slot(2_200, Cut.INK, Motion.DOLLY)), 3..10,
        Look.MOODY, frame = Frame.BARS, sparks = Sparks.SMOKE,
        lines = listOf(Line(R.string.w_thriller, During.Start(3_500), Words("", Face.RAKKAS, Ink.PLAIN, 0xFFE8E3DA.toInt(), size = 0.15f, y = 0.5f, entry = Entry.FLICKER))),
    ),
    Template(
        "EPIC", R.string.t_epic, R.string.t_epic_about, Kind.CINEMA,
        listOf(Slot(2_400, Cut.BURN, Motion.DOLLY), Slot(1_800, Cut.FLASH, Motion.PUNCH), Slot(2_400, Cut.BURN, Motion.LEAN)), 4..10,
        Look.BLEACH, frame = Frame.BARS, sparks = Sparks.EMBERS,
        lines = listOf(Line(R.string.w_epic, During.End(3_600), Words("", Face.RAKKAS, Ink.GOLD, size = 0.17f, y = 0.5f, entry = Entry.STAMP))),
    ),
    Template(
        "FUTURE", R.string.t_future, R.string.t_future_about, Kind.CINEMA,
        listOf(Slot(2_000, Cut.GLITCH, Motion.HANDHELD, effect = Effect.SCAN), Slot(2_000, Cut.PIXELS, Motion.DOLLY, effect = Effect.SCAN)), 3..10,
        Look.CYBER, frame = Frame.CORNERS, tint = 0xFF7FE7FF.toInt(),
        lines = listOf(Line(R.string.w_future, During.Start(4_200), Words("", Face.REEM, Ink.GLOW, 0xFF7FE7FF.toInt(), size = 0.085f, y = 0.8f, entry = Entry.TYPE))),
    ),
    Template(
        "RAINY_NIGHT", R.string.t_rainy_night, R.string.t_rainy_night_about, Kind.CINEMA,
        listOf(Slot(3_600, Cut.DISSOLVE, Motion.DOLLY, effect = Effect.RAIN), Slot(3_600, Cut.BLUR, Motion.PAN, effect = Effect.RAIN)), 1..6,
        Look.COOL, sparks = Sparks.RAIN,
        lines = listOf(Line(R.string.w_rainy_night, During.Whole, Words("", Face.AMIRI, size = 0.085f, y = 0.78f, entry = Entry.WORDS))),
    ),
    Template(
        "DREAM_SCENE", R.string.t_dream_scene, R.string.t_dream_scene_about, Kind.CINEMA,
        listOf(Slot(3_000, Cut.DISSOLVE, Motion.FLOAT, effect = Effect.DREAM), Slot(3_000, Cut.BLUR, Motion.ZOOM_OUT, effect = Effect.DREAM)), 2..10,
        Look.CREAM, sparks = Sparks.FEATHERS, tint = 0xFFFFE3EC.toInt(),
        lines = listOf(Line(R.string.w_dream_scene, During.Start(4_000), Words("", Face.KATIBEH, size = 0.15f, y = 0.5f, entry = Entry.FADE))),
    ),
    Template(
        "ONE_SHOT", R.string.t_one_shot, R.string.t_one_shot_about, Kind.CINEMA, listOf(Slot(7_000, motion = Motion.DOLLY, effect = Effect.FOCUS)), 1..1,
        Look.CINEMA, frame = Frame.BARS,
        lines = listOf(Line(R.string.w_one_shot, During.At(1_200, 6_200), Words("", Face.READEX, size = 0.05f, y = 0.74f, entry = Entry.FADE))),
    ),
    Template(
        "CHAPTERS", R.string.t_chapters, R.string.t_chapters_about, Kind.CINEMA, listOf(Slot(2_800, Cut.BLACK, Motion.ZOOM_IN), Slot(2_800, Cut.BLACK, Motion.DOLLY)), 3..10,
        Look.FADED, frame = Frame.BAND, tint = 0xFF101416.toInt(),
        lines = listOf(Line(R.string.w_chapters, During.Each(), Words("", Face.AMIRI, Ink.PLAIN, 0xFFE9DFC8.toInt(), size = 0.08f, y = 0.895f, entry = Entry.FADE))),
    ),
    Template(
        "DOCUMENTARY", R.string.t_documentary, R.string.t_documentary_about, Kind.CINEMA,
        listOf(Slot(3_200, Cut.DISSOLVE, Motion.PAN), Slot(3_200, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(3_200, Cut.COVER, Motion.LEFT)), 3..10,
        Look.BLEACH, frame = Frame.CORNERS,
        lines = listOf(Line(R.string.w_documentary, During.Start(4_500), Words("", Face.TAJAWAL, Ink.UNDERLINE, size = 0.075f, y = 0.8f, entry = Entry.TYPE))),
    ),
    Template(
        "SOFT_FOCUS", R.string.t_soft_focus, R.string.t_soft_focus_about, Kind.CINEMA,
        listOf(Slot(2_800, Cut.BLUR, Motion.ZOOM_IN, effect = Effect.FOCUS), Slot(2_800, Cut.BLUR, Motion.FLOAT, effect = Effect.FOCUS)), 2..10,
        Look.PASTEL,
    ),
    Template(
        "MOONLIGHT", R.string.t_moonlight, R.string.t_moonlight_about, Kind.CINEMA, listOf(Slot(3_000, Cut.DISSOLVE, Motion.FLOAT), Slot(3_000, Cut.INK, Motion.ZOOM_IN)), 2..10,
        Look.NIGHT, sparks = Sparks.FIREFLIES,
        lines = listOf(Line(R.string.w_moonlight, During.Start(4_500), Words("", Face.RUQAA, Ink.GLOW, 0xFFCFE3FF.toInt(), size = 0.13f, y = 0.3f, entry = Entry.FADE))),
    ),
    Template(
        "SANDS", R.string.t_sands, R.string.t_sands_about, Kind.CINEMA, listOf(Slot(2_800, Cut.COVER, Motion.LEFT), Slot(2_800, Cut.DISSOLVE, Motion.DOLLY)), 3..10,
        Look.AUTUMN, frame = Frame.BARS, sparks = Sparks.DUST,
        lines = listOf(Line(R.string.w_sands, During.Start(4_000), Words("", Face.RAKKAS, Ink.GOLD, size = 0.22f, y = 0.5f, entry = Entry.WIPE))),
    ),
)
