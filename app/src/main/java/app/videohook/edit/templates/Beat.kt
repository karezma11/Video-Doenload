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
import app.videohook.edit.Pace
import app.videohook.edit.Slot
import app.videohook.edit.Sparks
import app.videohook.edit.Template
import app.videohook.edit.Words

internal fun beat(): List<Template> = listOf(
    Template(
        "VELOCITY", R.string.t_velocity, R.string.t_velocity_about, Kind.BEAT, listOf(Slot(1_500, pace = Pace.WAVE, motion = Motion.PULSE), Slot(1_500, Cut.FLASH, Motion.PULSE, Pace.WAVE), Slot(1_000, Cut.ZOOM, Motion.PUNCH, Pace.LAND)),
        3..8, Look.VIVID, onBeat = true,
    ),
    Template(
        "BEATS", R.string.t_beats, R.string.t_beats_about, Kind.BEAT, listOf(Slot(500, motion = Motion.PULSE), Slot(500, motion = Motion.PULSE), Slot(1_000, Cut.ZOOM, Motion.PULSE)),
        8..20, Look.CINEMA, 0.7f, onBeat = true,
    ),
    Template(
        "FLASHES", R.string.t_flashes, R.string.t_flashes_about, Kind.BEAT, listOf(Slot(500, Cut.FLASH, Motion.PUNCH), Slot(500, Cut.FLASH, Motion.PUNCH), Slot(500, Cut.FLASH, Motion.PUNCH), Slot(1_000, Cut.FLASH, Motion.PULSE)),
        8..20, Look.COOL, 0.8f, onBeat = true,
    ),
    Template(
        "TREMOR", R.string.t_tremor, R.string.t_tremor_about, Kind.BEAT, listOf(Slot(1_000, Cut.GLITCH, Motion.SHAKE), Slot(500, motion = Motion.SHAKE), Slot(500, motion = Motion.SHAKE), Slot(1_000, Cut.GLITCH, Motion.SHAKE)),
        5..14, Look.NIGHT, onBeat = true,
    ),
    Template(
        "WHIPS", R.string.t_whips, R.string.t_whips_about, Kind.BEAT, listOf(Slot(1_000, Cut.WHIP, Motion.PAN), Slot(1_000, Cut.WHIP, Motion.RISE)),
        5..12, Look.VIVID, 0.8f, onBeat = true,
    ),
    Template(
        "THROUGH", R.string.t_through, R.string.t_through_about, Kind.BEAT, listOf(Slot(1_500, Cut.ZOOM, Motion.ZOOM_IN, Pace.LAUNCH), Slot(1_000, Cut.ZOOM, Motion.ZOOM_IN)),
        4..10, Look.CINEMA, onBeat = true,
    ),
    Template(
        "TURNS", R.string.t_turns, R.string.t_turns_about, Kind.BEAT, listOf(Slot(1_000, Cut.SPIN, Motion.PUNCH), Slot(1_000, Cut.SPIN, Motion.PULSE)),
        5..12, Look.WARM, onBeat = true,
    ),
    Template(
        "SLOW_FAST", R.string.t_slow_fast, R.string.t_slow_fast_about, Kind.BEAT,
        listOf(Slot(1_600, Cut.ZOOM, Motion.PUNCH, Pace.LAUNCH, effect = Effect.RUSH), Slot(1_600, Cut.BLUR, Motion.PUNCH, Pace.WAVE, effect = Effect.RUSH)), 3..10,
        Look.VIVID, onBeat = true,
    ),
    Template(
        "BASS", R.string.t_bass, R.string.t_bass_about, Kind.BEAT,
        listOf(Slot(900, Cut.ZOOM, Motion.PULSE, effect = Effect.RUSH), Slot(900, Cut.FISHEYE, Motion.PUNCH, effect = Effect.RUSH), Slot(900, Cut.SHUTTER, Motion.PULSE, effect = Effect.RUSH)), 4..14,
        Look.MOODY, onBeat = true,
    ),
    Template(
        "STROBE", R.string.t_strobe, R.string.t_strobe_about, Kind.BEAT,
        listOf(Slot(700, Cut.STROBE, Motion.PULSE, effect = Effect.STROBE), Slot(700, Cut.FLASH, Motion.PUNCH, effect = Effect.STROBE), Slot(700, motion = Motion.SHAKE, effect = Effect.STROBE)), 5..16,
        Look.NOIR, onBeat = true,
    ),
    Template(
        "NEON_DANCE", R.string.t_neon_dance, R.string.t_neon_dance_about, Kind.BEAT,
        listOf(Slot(1_000, Cut.GLITCH, Motion.PULSE, effect = Effect.EDGES), Slot(1_000, Cut.FLASH, Motion.STEPS, effect = Effect.EDGES)), 4..12,
        Look.CYBER, tint = 0xFFFF3D9A.toInt(), frame = Frame.NEON, onBeat = true,
    ),
    Template(
        "COLOR_SPLIT", R.string.t_color_split, R.string.t_color_split_about, Kind.BEAT,
        listOf(Slot(850, Cut.GLITCH, Motion.PUNCH, effect = Effect.SPLIT), Slot(850, motion = Motion.JITTER, effect = Effect.SPLIT), Slot(850, Cut.PIXELS, Motion.PUNCH, effect = Effect.SPLIT)), 4..14,
        Look.BLEACH, onBeat = true,
    ),
    Template(
        "THREE_SCREENS", R.string.t_three_screens, R.string.t_three_screens_about, Kind.BEAT,
        listOf(Slot(1_100, Cut.SLICES, Motion.PULSE, effect = Effect.TRIPLE), Slot(1_100, Cut.BLINDS, Motion.PULSE, effect = Effect.TRIPLE)), 3..10,
        Look.VIVID, onBeat = true,
    ),
    Template(
        "FOUR_SCREENS", R.string.t_four_screens, R.string.t_four_screens_about, Kind.BEAT,
        listOf(Slot(1_000, Cut.TILES, Motion.PULSE, effect = Effect.QUAD), Slot(1_000, Cut.CUBE, Motion.PULSE, effect = Effect.QUAD), Slot(1_000, motion = Motion.PUNCH, effect = Effect.QUAD)), 3..10,
        Look.VIVID, tint = 0xFF7A4DFF.toInt(), onBeat = true,
    ),
    Template(
        "HEART_BEAT", R.string.t_heart_beat, R.string.t_heart_beat_about, Kind.BEAT,
        listOf(Slot(1_500, Cut.HEART, Motion.HEARTBEAT), Slot(1_500, Cut.DISSOLVE, Motion.HEARTBEAT)), 3..10,
        Look.ROSE, sparks = Sparks.HEARTS, onBeat = true,
    ),
    Template(
        "SOUND_BARS", R.string.t_sound_bars, R.string.t_sound_bars_about, Kind.BEAT, listOf(Slot(1_800, Cut.WHIP, Motion.PULSE), Slot(1_800, Cut.BLUR, Motion.ZOOM_IN)), 2..10,
        Look.CYBER, sparks = Sparks.BARS, tint = 0xFF7FD6F0.toInt(), onBeat = true,
        lines = listOf(Line(R.string.w_sound_bars, During.Whole, Words("", Face.ALEXANDRIA, Ink.GLOW, 0xFF7FD6F0.toInt(), size = 0.085f, y = 0.76f, entry = Entry.FADE))),
    ),
    Template(
        "STAIRS", R.string.t_stairs, R.string.t_stairs_about, Kind.BEAT,
        listOf(Slot(800, Cut.LIFT, Motion.STEPS), Slot(800, Cut.DROP, Motion.STEPS), Slot(800, Cut.PUSH, Motion.STEPS)), 4..14,
        Look.COOL, onBeat = true,
    ),
    Template(
        "WORD_BEAT", R.string.t_word_beat, R.string.t_word_beat_about, Kind.BEAT, listOf(Slot(900, Cut.FLASH, Motion.PUNCH), Slot(900, Cut.WHIP, Motion.PUNCH)), 4..12,
        Look.MOODY, onBeat = true,
        lines = listOf(Line(R.string.w_word_beat, During.Each(lines = true), Words("", Face.ALEXANDRIA, Ink.SHADOW, 0xFFF7C548.toInt(), size = 0.19f, y = 0.5f, entry = Entry.BEAT))),
    ),
    Template(
        "SWIRLS", R.string.t_swirls, R.string.t_swirls_about, Kind.BEAT, listOf(Slot(1_000, Cut.SWIRL, Motion.SPIN_IN), Slot(1_000, Cut.SPIN, Motion.PUNCH)), 4..14,
        Look.ROSE, onBeat = true,
    ),
    Template(
        "DANCE_NIGHT", R.string.t_dance_night, R.string.t_dance_night_about, Kind.BEAT,
        listOf(Slot(750, Cut.STROBE, Motion.PULSE, effect = Effect.BLOOM), Slot(750, Cut.FLARE, Motion.SWING, effect = Effect.BLOOM), Slot(750, motion = Motion.PUNCH, effect = Effect.PRISM)), 5..16,
        Look.VIVID, sparks = Sparks.STREAMERS, tint = 0xFFFF7AC8.toInt(), onBeat = true,
    ),
)
