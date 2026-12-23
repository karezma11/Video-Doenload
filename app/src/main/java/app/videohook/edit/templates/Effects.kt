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

internal fun effects(): List<Template> = listOf(
    Template(
        "MIRROR_WORLD", R.string.t_mirror_world, R.string.t_mirror_world_about, Kind.EFFECTS,
        listOf(Slot(2_200, Cut.DOORS, Motion.DOLLY, effect = Effect.MIRROR), Slot(2_200, Cut.FLIP, Motion.FLOAT, effect = Effect.MIRROR)), 1..8,
        Look.VIVID,
    ),
    Template(
        "KALEIDOSCOPE", R.string.t_kaleidoscope, R.string.t_kaleidoscope_about, Kind.EFFECTS,
        listOf(Slot(2_600, Cut.SWIRL, Motion.SPIN_IN, effect = Effect.KALEIDO), Slot(2_200, Cut.SWIRL, Motion.ZOOM_IN)), 1..8,
        Look.VIVID,
    ),
    Template(
        "FISH_LENS", R.string.t_fish_lens, R.string.t_fish_lens_about, Kind.EFFECTS,
        listOf(Slot(1_400, Cut.FISHEYE, Motion.PUNCH, effect = Effect.FISHEYE), Slot(1_400, Cut.FISHEYE, Motion.HANDHELD, effect = Effect.FISHEYE)), 3..12,
        Look.BLEACH,
    ),
    Template(
        "UNDER_WATER", R.string.t_under_water, R.string.t_under_water_about, Kind.EFFECTS,
        listOf(Slot(2_800, Cut.RIPPLE, Motion.FLOAT, effect = Effect.WAVE), Slot(2_800, Cut.RIPPLE, Motion.SWING, effect = Effect.WAVE)), 1..8,
        Look.OCEAN, sparks = Sparks.BUBBLES,
    ),
    Template(
        "PIXEL_WORLD", R.string.t_pixel_world, R.string.t_pixel_world_about, Kind.EFFECTS,
        listOf(Slot(1_800, Cut.PIXELS, Motion.ZOOM_IN, effect = Effect.PIXELS), Slot(1_800, Cut.TILES, Motion.STEPS, effect = Effect.PIXELS)), 2..12,
        Look.VIVID,
    ),
    Template(
        "PENCIL", R.string.t_pencil, R.string.t_pencil_about, Kind.EFFECTS,
        listOf(Slot(3_200, Cut.PAGE, Motion.ZOOM_IN, effect = Effect.SKETCH), Slot(3_200, Cut.PAGE, Motion.FLOAT, effect = Effect.SKETCH)), 1..10,
        Look.CREAM,
        lines = listOf(Line(R.string.w_pencil, During.Start(3_600), Words("", Face.MARHEY, Ink.PLAIN, 0xFF3A4145.toInt(), size = 0.09f, y = 0.16f, entry = Entry.TYPE))),
    ),
    Template(
        "COMIC_BOOK", R.string.t_comic_book, R.string.t_comic_book_about, Kind.EFFECTS,
        listOf(Slot(2_000, Cut.SLANT, Motion.PUNCH, effect = Effect.COMIC), Slot(2_000, Cut.SLICES, Motion.TIP, effect = Effect.COMIC)), 2..8,
        Look.VIVID, frame = Frame.COMIC,
        lines = listOf(Line(R.string.w_comic_book, During.Each(every = 2, nth = 0), Words("", Face.LALEZAR, Ink.BUBBLE, size = 0.085f, x = 0.62f, y = 0.2f, entry = Entry.POP))),
    ),
    Template(
        "GLOW", R.string.t_glow, R.string.t_glow_about, Kind.EFFECTS,
        listOf(Slot(1_800, Cut.FLARE, Motion.ZOOM_IN, effect = Effect.BLOOM), Slot(1_800, Cut.BLUR, Motion.PULSE, effect = Effect.BLOOM)), 2..10,
        Look.SOFT, sparks = Sparks.GLINTS, tint = 0xFFFFB36B.toInt(),
    ),
    Template(
        "COLORS_RETURN", R.string.t_colors_return, R.string.t_colors_return_about, Kind.EFFECTS,
        listOf(Slot(3_000, Cut.DISSOLVE, Motion.ZOOM_IN, effect = Effect.REVEAL), Slot(3_000, Cut.CIRCLE, Motion.DOLLY, effect = Effect.REVEAL)), 1..10,
        Look.VIVID,
    ),
    Template(
        "RAINY_WINDOW", R.string.t_rainy_window, R.string.t_rainy_window_about, Kind.EFFECTS,
        listOf(Slot(3_400, Cut.DISSOLVE, Motion.PAN, effect = Effect.RAIN), Slot(3_400, Cut.INK, Motion.ZOOM_IN, effect = Effect.RAIN)), 1..6,
        Look.FOREST,
        lines = listOf(Line(R.string.w_rainy_window, During.Whole, Words("", Face.KATIBEH, size = 0.11f, y = 0.24f, entry = Entry.FADE))),
    ),
    Template(
        "TINY_WORLD", R.string.t_tiny_world, R.string.t_tiny_world_about, Kind.EFFECTS,
        listOf(Slot(2_400, Cut.LIFT, Motion.PAN, effect = Effect.TILT), Slot(2_400, Cut.LIFT, Motion.LEFT, effect = Effect.TILT)), 1..10,
        Look.VIVID,
    ),
    Template(
        "ONE_COLOR", R.string.t_one_color, R.string.t_one_color_about, Kind.EFFECTS,
        listOf(Slot(2_400, Cut.WIPE, Motion.ZOOM_IN, effect = Effect.SPLASH), Slot(2_400, Cut.CLOCK, Motion.DOLLY, effect = Effect.SPLASH)), 1..10,
        Look.BLEACH,
    ),
    Template(
        "NEGATIVE", R.string.t_negative, R.string.t_negative_about, Kind.EFFECTS,
        listOf(Slot(900, Cut.STROBE, Motion.JITTER, effect = Effect.NEGATIVE), Slot(900, Cut.GLITCH, Motion.PUNCH, effect = Effect.NEGATIVE)), 4..14,
        Look.BLEACH, onBeat = true,
    ),
    Template(
        "PRISM", R.string.t_prism, R.string.t_prism_about, Kind.EFFECTS,
        listOf(Slot(2_000, Cut.SWIRL, Motion.PULSE, effect = Effect.PRISM), Slot(2_000, Cut.FLARE, Motion.SPIN_IN, effect = Effect.PRISM)), 2..10,
        Look.PASTEL, sparks = Sparks.GLINTS,
    ),
    Template(
        "TWO_TONE", R.string.t_two_tone, R.string.t_two_tone_about, Kind.EFFECTS,
        listOf(Slot(1_500, Cut.SLANT, Motion.PUNCH, effect = Effect.DUOTONE), Slot(1_500, Cut.BLINDS, Motion.TIP, effect = Effect.DUOTONE)), 2..10,
        Look.BLEACH, tint = 0xFFFF4F5E.toInt(),
        lines = listOf(Line(R.string.w_two_tone, During.Whole, Words("", Face.ALEXANDRIA, size = 0.15f, y = 0.78f, entry = Entry.WIPE))),
    ),
    Template(
        "LIGHT_SWEEP", R.string.t_light_sweep, R.string.t_light_sweep_about, Kind.EFFECTS,
        listOf(Slot(2_400, Cut.FLARE, Motion.ZOOM_IN, effect = Effect.SWEEP), Slot(2_400, Cut.WIPE, Motion.DOLLY, effect = Effect.SWEEP)), 2..10,
        Look.SILVER,
    ),
    Template(
        "ECHO", R.string.t_echo, R.string.t_echo_about, Kind.EFFECTS,
        listOf(Slot(1_500, Cut.ZOOM, Motion.PULSE, effect = Effect.ECHO), Slot(1_500, Cut.ZOOM, Motion.SPIN_IN, effect = Effect.ECHO)), 2..10,
        Look.MOODY, onBeat = true,
    ),
    Template(
        "INK_DROPS", R.string.t_ink_drops, R.string.t_ink_drops_about, Kind.EFFECTS, listOf(Slot(2_200, Cut.INK, Motion.ZOOM_IN), Slot(2_200, Cut.INK, Motion.FLOAT)), 3..12,
        Look.FADED, frame = Frame.LINE,
    ),
    Template(
        "ON_FIRE", R.string.t_on_fire, R.string.t_on_fire_about, Kind.EFFECTS, listOf(Slot(1_900, Cut.BURN, Motion.PUNCH), Slot(1_900, Cut.BURN, Motion.HANDHELD)), 3..12,
        Look.WARM, sparks = Sparks.EMBERS,
    ),
    Template(
        "TORN_PAPER", R.string.t_torn_paper, R.string.t_torn_paper_about, Kind.EFFECTS, listOf(Slot(1_900, Cut.TEAR, Motion.ZOOM_IN), Slot(1_900, Cut.TEAR, Motion.TIP)), 3..12,
        Look.CREAM, frame = Frame.TORN,
        lines = listOf(Line(R.string.w_torn_paper, During.Start(3_000), Words("", Face.LALEZAR, Ink.MARKER, 0xFFF7C548.toInt(), size = 0.1f, y = 0.8f, entry = Entry.STAMP))),
    ),
    Template(
        "CUBE", R.string.t_cube, R.string.t_cube_about, Kind.EFFECTS, listOf(Slot(1_500, Cut.CUBE), Slot(1_500, Cut.CUBE, Motion.ZOOM_IN), Slot(1_500, Cut.FLIP)), 4..14,
        Look.COOL,
    ),
)
