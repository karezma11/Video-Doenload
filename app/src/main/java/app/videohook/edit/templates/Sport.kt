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
import app.videohook.edit.Pace
import app.videohook.edit.Slot
import app.videohook.edit.Sparks
import app.videohook.edit.Template
import app.videohook.edit.Words

internal fun sport(): List<Template> = listOf(
    Template(
        "SPORT", R.string.t_sport, R.string.t_sport_about, Kind.SPORT, listOf(Slot(2_000, Cut.FLASH, Motion.SHAKE, Pace.LAND), Slot(1_500, Cut.WHIP, Motion.PULSE), Slot(1_500, Cut.ZOOM, Motion.PULSE, Pace.WAVE)),
        3..10, Look.VIVID, onBeat = true,
        lines = listOf(Line(R.string.w_sport, During.Start(3_000), Words("", Face.LALEZAR, Ink.OUTLINE, 0xFFF7E45A.toInt(), 0.18f, y = 0.3f, entry = Entry.POP))),
    ),
    Template(
        "GYM", R.string.t_gym, R.string.t_gym_about, Kind.SPORT,
        listOf(Slot(900, Cut.FLASH, Motion.PUNCH), Slot(900, Cut.GLITCH, Motion.SHAKE), Slot(900, Cut.ZOOM, Motion.PUNCH)), 4..14,
        Look.BLEACH, onBeat = true,
        lines = listOf(Line(R.string.w_gym, During.Whole, Words("", Face.ALEXANDRIA, Ink.PLAIN, 0xFFFF3B30.toInt(), size = 0.15f, y = 0.8f, entry = Entry.STAMP))),
    ),
    Template(
        "WORKOUT", R.string.t_workout, R.string.t_workout_about, Kind.SPORT, listOf(Slot(2_600, Cut.SLANT, Motion.ZOOM_IN), Slot(2_600, Cut.SLANT, Motion.HANDHELD)), 3..8,
        Look.COOL,
        lines = listOf(
            Line(R.string.w_workout, During.Each(lines = true), Words("", Face.ALEXANDRIA, Ink.TAG, 0xFFB9F27C.toInt(), size = 0.085f, y = 0.74f, entry = Entry.SLIDE)),
            Line(R.string.w_workout_2, During.Each(lines = true), Words("", Face.READEX, Ink.BOX, size = 0.06f, y = 0.835f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "MATCH_DAY", R.string.t_match_day, R.string.t_match_day_about, Kind.SPORT, listOf(Slot(1_700, Cut.SLANT, Motion.ZOOM_IN), Slot(1_700, Cut.WHIP, Motion.HANDHELD)), 3..10,
        Look.FOREST, frame = Frame.NEWS, tint = 0xFF0F6B3C.toInt(),
        lines = listOf(
            Line(R.string.w_match_day, During.Whole, Words("", Face.LALEZAR, size = 0.085f, y = 0.77f, entry = Entry.FADE)),
            Line(R.string.w_match_day_2, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFF1A2427.toInt(), size = 0.045f, y = 0.842f, entry = Entry.SLIDE)),
        ),
    ),
    Template(
        "GOAL", R.string.t_goal, R.string.t_goal_about, Kind.SPORT,
        listOf(Slot(3_600, Cut.FLASH, Motion.PUNCH, Pace.LAND, effect = Effect.RUSH), Slot(2_200, Cut.FLASH, Motion.SHAKE)), 1..4,
        Look.VIVID, sparks = Sparks.CONFETTI,
        lines = listOf(Line(R.string.w_goal, During.End(2_200), Words("", Face.LALEZAR, Ink.SHADOW, 0xFFF7C548.toInt(), size = 0.3f, y = 0.36f, entry = Entry.STAMP))),
    ),
    Template(
        "CAR", R.string.t_car, R.string.t_car_about, Kind.SPORT,
        listOf(Slot(1_800, Cut.WHIP, Motion.LEFT, effect = Effect.SWEEP), Slot(1_800, Cut.FLARE, Motion.DOLLY, effect = Effect.SWEEP), Slot(1_800, Cut.SLANT, Motion.PAN, effect = Effect.SWEEP)), 3..12,
        Look.MOODY, frame = Frame.BARS,
        lines = listOf(Line(R.string.w_car, During.Start(3_500), Words("", Face.ALEXANDRIA, Ink.SILVER, size = 0.13f, y = 0.5f, entry = Entry.WIPE))),
    ),
    Template(
        "DRIFT", R.string.t_drift, R.string.t_drift_about, Kind.SPORT,
        listOf(Slot(1_500, Cut.SPIN, Motion.LEAN, Pace.WAVE), Slot(1_500, Cut.WHIP, Motion.JITTER, Pace.LAUNCH), Slot(1_500, Cut.SWIRL, Motion.LEAN)), 3..12,
        Look.CYBER, sparks = Sparks.SMOKE, onBeat = true,
    ),
    Template(
        "RIDER", R.string.t_rider, R.string.t_rider_about, Kind.SPORT,
        listOf(Slot(1_200, Cut.ZOOM, Motion.HANDHELD, effect = Effect.RUSH), Slot(1_200, Cut.WHIP, Motion.PUNCH)), 3..12,
        Look.BLEACH, sparks = Sparks.SPEED,
        lines = listOf(Line(R.string.w_rider, During.Start(3_000), Words("", Face.RAKKAS, Ink.OUTLINE, size = 0.15f, y = 0.8f, entry = Entry.SLIDE))),
    ),
    Template(
        "RUNNING", R.string.t_running, R.string.t_running_about, Kind.SPORT, listOf(Slot(2_000, Cut.COVER, Motion.HANDHELD), Slot(2_000, Cut.PUSH, Motion.HANDHELD)), 2..10,
        Look.GOLD,
        lines = listOf(
            Line(R.string.w_running, During.Whole, Words("", Face.ALEXANDRIA, size = 0.2f, y = 0.7f, entry = Entry.TYPE)),
            Line(R.string.w_running_2, During.Whole, Words("", Face.TAJAWAL, size = 0.06f, y = 0.8f, entry = Entry.RISE)),
        ),
    ),
    Template(
        "SCORE", R.string.t_score, R.string.t_score_about, Kind.SPORT, listOf(Slot(2_000, Cut.BLINDS, Motion.ZOOM_IN), Slot(2_000, Cut.SLICES, Motion.PAN)), 2..8,
        Look.VIVID, frame = Frame.BAND, tint = 0xFF101B33.toInt(),
        lines = listOf(
            Line(R.string.w_score, During.Whole, Words("", Face.ALEXANDRIA, Ink.PLAIN, 0xFFF7C548.toInt(), size = 0.17f, y = 0.9f, entry = Entry.DROP)),
            Line(R.string.w_score_2, During.Whole, Words("", Face.TAJAWAL, size = 0.07f, y = 0.1f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "CHALLENGE", R.string.t_challenge, R.string.t_challenge_about, Kind.SPORT, listOf(Slot(1_300, Cut.FLIP, Motion.PUNCH), Slot(1_300, Cut.CUBE, Motion.ZOOM_IN)), 5..20,
        Look.BLEACH,
        lines = listOf(Line(R.string.w_challenge, During.Each(), Words("", Face.LALEZAR, Ink.SHADOW, 0xFFF7C548.toInt(), size = 0.17f, y = 0.78f, entry = Entry.STAMP))),
    ),
    Template(
        "BODY_CHANGE", R.string.t_body_change, R.string.t_body_change_about, Kind.SPORT, listOf(Slot(3_500), Slot(3_500)), 2..2,
        Look.BLEACH, layout = Layout.HALVES,
        lines = listOf(
            Line(R.string.w_body_change, During.Each(every = 2, nth = 0), Words("", Face.ALEXANDRIA, Ink.TAG, size = 0.07f, y = 0.44f, entry = Entry.SLIDE)),
            Line(R.string.w_body_change_2, During.Each(every = 2, nth = 1), Words("", Face.ALEXANDRIA, Ink.TAG, 0xFFB9F27C.toInt(), size = 0.07f, y = 0.93f, entry = Entry.SLIDE)),
        ),
    ),
    Template(
        "HORSES", R.string.t_horses, R.string.t_horses_about, Kind.SPORT, listOf(Slot(2_600, Cut.DISSOLVE, Motion.DOLLY, Pace.WAVE), Slot(2_600, Cut.COVER, Motion.PAN)), 2..8,
        Look.GOLD, frame = Frame.BARS, sparks = Sparks.DUST,
        lines = listOf(Line(R.string.w_horses, During.Start(4_500), Words("", Face.RUQAA, Ink.GOLD, size = 0.14f, y = 0.935f, entry = Entry.WIPE))),
    ),
    Template(
        "CHAMPIONS", R.string.t_champions, R.string.t_champions_about, Kind.SPORT, listOf(Slot(1_500, Cut.FLARE, Motion.ZOOM_IN), Slot(1_500, Cut.FLASH, Motion.PUNCH)), 3..12,
        Look.VIVID, frame = Frame.GOLD, sparks = Sparks.STREAMERS,
        lines = listOf(Line(R.string.w_champions, During.Whole, Words("", Face.RAKKAS, Ink.GOLD, size = 0.18f, y = 0.78f, entry = Entry.STAMP))),
    ),
)
