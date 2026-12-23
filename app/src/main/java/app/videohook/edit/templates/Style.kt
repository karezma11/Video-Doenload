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
import app.videohook.edit.Sparks
import app.videohook.edit.Template
import app.videohook.edit.Words

internal fun style(): List<Template> = listOf(
    Template(
        "COVER", R.string.t_cover, R.string.t_cover_about, Kind.STYLE, listOf(Slot(2_400, Cut.WIPE, Motion.ZOOM_IN), Slot(2_400, Cut.PUSH, Motion.ZOOM_OUT)),
        1..6, Look.WARM, 0.6f, Frame.LINE,
        lines = listOf(
            Line(R.string.w_cover, During.Whole, Words("", Face.RAKKAS, size = 0.27f, y = 0.2f, entry = Entry.FADE)),
            Line(R.string.w_cover_below, During.Whole, Words("", Face.TAJAWAL, Ink.TAG, 0xFF11181A.toInt(), 0.062f, y = 0.79f, entry = Entry.RISE)),
        ),
    ),
    Template(
        "BEFORE_AFTER", R.string.t_before_after, R.string.t_before_after_about, Kind.STYLE, listOf(Slot(2_200, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(3_200, Cut.WIPE, Motion.ZOOM_OUT)), 2..8,
        lines = listOf(
            Line(R.string.w_before, During.Each(every = 2, nth = 0), Words("", Face.TAJAWAL, Ink.TAG, 0xFF2B3A3E.toInt(), 0.085f, y = 0.24f, entry = Entry.POP)),
            Line(R.string.w_after, During.Each(every = 2, nth = 1), Words("", Face.TAJAWAL, Ink.TAG, 0xFFE9B44C.toInt(), 0.085f, y = 0.24f, entry = Entry.POP)),
        ),
    ),
    Template(
        "LOOKBOOK", R.string.t_lookbook, R.string.t_lookbook_about, Kind.STYLE, listOf(Slot(1_800, Cut.COVER, Motion.DOLLY), Slot(1_800, Cut.SLICES, Motion.ZOOM_IN)), 3..10,
        Look.SILVER, frame = Frame.SIDE, tint = 0xFF22282B.toInt(),
        lines = listOf(
            Line(R.string.w_lookbook, During.Each(), Words("", Face.KATIBEH, size = 0.17f, x = 0.9f, y = 0.14f, entry = Entry.DROP)),
            Line(R.string.w_lookbook_2, During.Start(4_500), Words("", Face.KATIBEH, size = 0.15f, x = 0.4f, y = 0.82f, entry = Entry.WIPE)),
        ),
    ),
    Template(
        "RUNWAY", R.string.t_runway, R.string.t_runway_about, Kind.STYLE,
        listOf(Slot(1_100, Cut.SHUTTER, Motion.DOLLY), Slot(1_100, Cut.FLASH, Motion.PUNCH), Slot(1_100, Cut.SHUTTER, Motion.STEPS)), 4..12,
        Look.NOIR, onBeat = true,
        lines = listOf(Line(R.string.w_runway, During.Whole, Words("", Face.ALEXANDRIA, Ink.HOLLOW, size = 0.17f, y = 0.8f, entry = Entry.FADE))),
    ),
    Template(
        "COVER_STAR", R.string.t_cover_star, R.string.t_cover_star_about, Kind.STYLE, listOf(Slot(3_000, Cut.FLASH, Motion.ZOOM_IN), Slot(3_000, Cut.COVER, Motion.DOLLY)), 1..6,
        Look.SOFT, frame = Frame.MAGAZINE,
        lines = listOf(
            Line(R.string.w_cover_star, During.Whole, Words("", Face.KATIBEH, size = 0.26f, y = 0.13f, entry = Entry.FADE)),
            Line(R.string.w_cover_star_2, During.Whole, Words("", Face.TAJAWAL, size = 0.055f, x = 0.62f, y = 0.78f, entry = Entry.RISE)),
        ),
    ),
    Template(
        "MAKEUP", R.string.t_makeup, R.string.t_makeup_about, Kind.STYLE,
        listOf(Slot(1_800, Cut.WIPE, Motion.ZOOM_IN, effect = Effect.BLOOM), Slot(1_800, Cut.CIRCLE, Motion.ZOOM_IN, effect = Effect.BLOOM)), 3..10,
        Look.ROSE, sparks = Sparks.GLINTS, tint = 0xFFFFC7D9.toInt(),
        lines = listOf(Line(R.string.w_makeup, During.Start(4_000), Words("", Face.KATIBEH, size = 0.16f, y = 0.78f, entry = Entry.WIPE))),
    ),
    Template(
        "GLOW_UP", R.string.t_glow_up, R.string.t_glow_up_about, Kind.STYLE,
        listOf(Slot(1_800, motion = Motion.ZOOM_IN), Slot(1_400, Cut.FLARE, Motion.PUNCH, effect = Effect.BLOOM)), 2..8,
        Look.VIVID, onBeat = true,
        lines = listOf(
            Line(R.string.w_glow_up, During.Each(every = 2, nth = 0), Words("", Face.TAJAWAL, Ink.BOX, size = 0.075f, y = 0.8f, entry = Entry.FADE)),
            Line(R.string.w_glow_up_2, During.Each(every = 2, nth = 1), Words("", Face.ALEXANDRIA, Ink.GLOW, 0xFFFFD479.toInt(), size = 0.13f, y = 0.8f, entry = Entry.BEAT)),
        ),
    ),
    Template(
        "PERFUME", R.string.t_perfume, R.string.t_perfume_about, Kind.STYLE,
        listOf(Slot(3_200, Cut.BLUR, Motion.DOLLY, effect = Effect.SWEEP), Slot(3_200, Cut.DISSOLVE, Motion.ZOOM_IN, effect = Effect.FOCUS)), 1..6,
        Look.MOODY, sparks = Sparks.SMOKE,
        lines = listOf(Line(R.string.w_perfume, During.Start(5_000), Words("", Face.KATIBEH, Ink.GOLD, size = 0.18f, y = 0.28f, entry = Entry.FADE))),
    ),
    Template(
        "JEWELRY", R.string.t_jewelry, R.string.t_jewelry_about, Kind.STYLE,
        listOf(Slot(2_400, Cut.FLARE, Motion.ZOOM_IN, effect = Effect.SWEEP), Slot(2_400, Cut.BLUR, Motion.SPIN_IN, effect = Effect.SWEEP)), 2..10,
        Look.GOLD, frame = Frame.LINE, sparks = Sparks.GLINTS,
        lines = listOf(Line(R.string.w_jewelry, During.Start(4_500), Words("", Face.MESSIRI, Ink.GOLD, size = 0.12f, y = 0.78f, entry = Entry.WIPE))),
    ),
    Template(
        "OUTFITS", R.string.t_outfits, R.string.t_outfits_about, Kind.STYLE, listOf(Slot(1_500), Slot(1_500)), 4..9,
        Look.CREAM, layout = Layout.DECK, tint = 0xFFF0D9CF.toInt(),
        lines = listOf(Line(R.string.w_outfits, During.Each(), Words("", Face.TAJAWAL, Ink.PLAIN, 0xFF6B3A33.toInt(), size = 0.085f, y = 0.1f, entry = Entry.DROP))),
    ),
    Template(
        "SOFT_PORTRAIT", R.string.t_soft_portrait, R.string.t_soft_portrait_about, Kind.STYLE,
        listOf(Slot(3_000, Cut.DISSOLVE, Motion.ZOOM_IN, effect = Effect.DREAM), Slot(3_000, Cut.BLUR, Motion.FLOAT, effect = Effect.DREAM)), 1..8,
        Look.CREAM, sparks = Sparks.BOKEH, tint = 0xFFFFE9D6.toInt(),
    ),
    Template(
        "MONO_PORTRAIT", R.string.t_mono_portrait, R.string.t_mono_portrait_about, Kind.STYLE,
        listOf(Slot(3_000, Cut.BLACK, Motion.DOLLY, effect = Effect.SPOTLIGHT), Slot(3_000, Cut.DISSOLVE, Motion.ZOOM_IN, effect = Effect.SPOTLIGHT)), 1..8,
        Look.MONO,
        lines = listOf(Line(R.string.w_mono_portrait, During.Whole, Words("", Face.REEM, size = 0.07f, y = 0.86f, entry = Entry.FADE))),
    ),
    Template(
        "GENTLEMAN", R.string.t_gentleman, R.string.t_gentleman_about, Kind.STYLE, listOf(Slot(1_700, Cut.SLANT, Motion.DOLLY), Slot(1_700, Cut.COVER, Motion.LEAN)), 3..10,
        Look.MOODY, frame = Frame.CORNERS, tint = 0xFFC9A66B.toInt(),
        lines = listOf(Line(R.string.w_gentleman, During.Start(4_000), Words("", Face.MESSIRI, Ink.PLAIN, 0xFFE9C98A.toInt(), size = 0.13f, y = 0.8f, entry = Entry.WIPE))),
    ),
    Template(
        "HAIR", R.string.t_hair, R.string.t_hair_about, Kind.STYLE, listOf(Slot(1_500), Slot(1_500)), 3..9,
        Look.WARM, layout = Layout.COLUMNS,
        lines = listOf(Line(R.string.w_hair, During.Whole, Words("", Face.KATIBEH, Ink.TAG, size = 0.12f, y = 0.5f, entry = Entry.FADE))),
    ),
    Template(
        "DUO_COLOR", R.string.t_duo_color, R.string.t_duo_color_about, Kind.STYLE,
        listOf(Slot(1_400, Cut.BLINDS, Motion.PUNCH, effect = Effect.DUOTONE), Slot(1_400, Cut.SLANT, Motion.PUNCH, effect = Effect.DUOTONE)), 2..8,
        Look.BLEACH, tint = 0xFF3F6FFF.toInt(),
        lines = listOf(Line(R.string.w_duo_color, During.Each(lines = true), Words("", Face.ALEXANDRIA, Ink.OUTLINE, 0xFF2A4FD0.toInt(), size = 0.2f, y = 0.82f, entry = Entry.SPIN))),
    ),
)
