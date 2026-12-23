package app.videohook.edit.templates

import app.videohook.R
import app.videohook.edit.Cut
import app.videohook.edit.During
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

internal fun photos(): List<Template> = listOf(
    Template(
        "MEMORIES", R.string.t_memories, R.string.t_memories_about, Kind.PHOTOS, listOf(Slot(2_800, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(2_800, Cut.DISSOLVE, Motion.ZOOM_OUT), Slot(2_800, Cut.DISSOLVE, Motion.PAN)),
        4..20, Look.SOFT,
        lines = listOf(Line(R.string.w_memories, During.Start(4_000), Words("", Face.RUQAA, size = 0.13f, y = 0.78f, entry = Entry.FADE))),
    ),
    Template(
        "PILE", R.string.t_pile, R.string.t_pile_about, Kind.PHOTOS, listOf(Slot(1_100)), 5..15, Look.VINTAGE, 0.6f, layout = Layout.PILE,
        lines = listOf(Line(R.string.w_pile, During.Whole, Words("", Face.MARHEY, size = 0.085f, y = 0.86f, entry = Entry.RISE))),
    ),
    Template(
        "GRID", R.string.t_grid, R.string.t_grid_about, Kind.PHOTOS, listOf(Slot(700)), 4..12, layout = Layout.GRID, onBeat = true,
        lines = listOf(Line(R.string.w_grid, During.End(2_000), Words("", Face.LALEZAR, Ink.TAG, 0xFFF7F3EA.toInt(), 0.1f, entry = Entry.POP))),
    ),
    Template(
        "DEPTH", R.string.t_depth, R.string.t_depth_about, Kind.PHOTOS, listOf(Slot(1_800, Cut.ZOOM, Motion.FLOAT), Slot(1_800, Cut.ZOOM, Motion.FLOAT)), 4..12, Look.SOFT, 0.6f, Frame.CARD, onBeat = true,
    ),
    Template(
        "SNAPS", R.string.t_snaps, R.string.t_snaps_about, Kind.PHOTOS, listOf(Slot(500, motion = Motion.PUNCH), Slot(500, motion = Motion.PUNCH), Slot(500, motion = Motion.PUNCH), Slot(1_000, Cut.FLASH, Motion.PUNCH)),
        8..20, frame = Frame.POLAROID, onBeat = true,
        lines = listOf(Line(R.string.w_snaps, During.Whole, Words("", Face.MARHEY, Ink.PLAIN, 0xFF2B2B2B.toInt(), 0.07f, y = 0.75f, entry = Entry.NONE))),
    ),
    Template(
        "FAN", R.string.t_fan, R.string.t_fan_about, Kind.PHOTOS, listOf(Slot(1_300), Slot(1_300)), 4..7,
        Look.WARM, layout = Layout.FAN, tint = 0xFFF3EBDD.toInt(),
        lines = listOf(Line(R.string.w_fan, During.Whole, Words("", Face.MESSIRI, Ink.PLAIN, 0xFF3A3530.toInt(), size = 0.1f, y = 0.84f, entry = Entry.FADE))),
    ),
    Template(
        "DECK", R.string.t_deck, R.string.t_deck_about, Kind.PHOTOS, listOf(Slot(1_500), Slot(1_500)), 4..12,
        Look.SOFT, layout = Layout.DECK, tint = 0xFFD9E3E1.toInt(),
    ),
    Template(
        "CAROUSEL", R.string.t_carousel, R.string.t_carousel_about, Kind.PHOTOS, listOf(Slot(1_600), Slot(1_600)), 4..16,
        Look.VIVID, layout = Layout.CAROUSEL, tint = 0xFF0D1C33.toInt(),
        lines = listOf(Line(R.string.w_carousel, During.Whole, Words("", Face.ALEXANDRIA, size = 0.085f, y = 0.12f, entry = Entry.RISE))),
    ),
    Template(
        "REEL", R.string.t_reel, R.string.t_reel_about, Kind.PHOTOS, listOf(Slot(1_500), Slot(1_500)), 4..16,
        Look.NONE, layout = Layout.REEL, tint = 0xFFF7F3EA.toInt(),
    ),
    Template(
        "PHOTO_WALL", R.string.t_photo_wall, R.string.t_photo_wall_about, Kind.PHOTOS, listOf(Slot(900), Slot(900)), 6..12,
        Look.VIVID, layout = Layout.WALL, tint = 0xFFF7F3EA.toInt(),
    ),
    Template(
        "SCRAPBOOK", R.string.t_scrapbook, R.string.t_scrapbook_about, Kind.PHOTOS, listOf(Slot(1_200), Slot(1_200)), 5..10,
        Look.CREAM, layout = Layout.SCRAPBOOK, tint = 0xFFE9DCC3.toInt(),
        lines = listOf(Line(R.string.w_scrapbook, During.Whole, Words("", Face.MARHEY, Ink.PLAIN, 0xFF4B3F35.toInt(), size = 0.085f, y = 0.94f, entry = Entry.TYPE))),
    ),
    Template(
        "RING", R.string.t_ring, R.string.t_ring_about, Kind.PHOTOS, listOf(Slot(1_300), Slot(1_300)), 6..9,
        Look.SOFT, layout = Layout.RING, tint = 0xFF2B2436.toInt(),
        lines = listOf(Line(R.string.w_ring, During.Whole, Words("", Face.RUQAA, size = 0.1f, y = 0.06f, entry = Entry.FADE))),
    ),
    Template(
        "HALVES", R.string.t_halves, R.string.t_halves_about, Kind.PHOTOS, listOf(Slot(1_500), Slot(1_500)), 4..12,
        Look.WARM, layout = Layout.HALVES,
    ),
    Template(
        "BANDS", R.string.t_bands, R.string.t_bands_about, Kind.PHOTOS, listOf(Slot(1_200), Slot(1_200)), 3..12,
        Look.COOL, layout = Layout.BANDS,
        lines = listOf(Line(R.string.w_bands, During.Whole, Words("", Face.ALEXANDRIA, Ink.TAG, size = 0.085f, y = 0.5f, entry = Entry.POP))),
    ),
    Template(
        "COLUMNS", R.string.t_columns, R.string.t_columns_about, Kind.PHOTOS, listOf(Slot(1_200), Slot(1_200)), 3..12,
        Look.MOODY, layout = Layout.COLUMNS,
    ),
    Template(
        "STAMPS", R.string.t_stamps, R.string.t_stamps_about, Kind.PHOTOS, listOf(Slot(2_200, Cut.LIFT, Motion.ZOOM_IN), Slot(2_200, Cut.DROP, Motion.ZOOM_OUT)), 3..12,
        Look.SEPIA, 0.6f, frame = Frame.STAMP,
        lines = listOf(Line(R.string.w_stamps, During.Whole, Words("", Face.RUQAA, Ink.PLAIN, 0xFF5B3A2A.toInt(), size = 0.1f, y = 0.86f, entry = Entry.FADE))),
    ),
    Template(
        "DIARY", R.string.t_diary, R.string.t_diary_about, Kind.PHOTOS, listOf(Slot(2_400, Cut.PAGE, Motion.ZOOM_IN), Slot(2_400, Cut.PAGE, Motion.TIP)), 3..12,
        Look.CREAM, 0.7f, frame = Frame.NOTEBOOK,
        lines = listOf(Line(R.string.w_diary, During.Whole, Words("", Face.MARHEY, Ink.PLAIN, 0xFF2E4C7E.toInt(), size = 0.085f, y = 0.8f, entry = Entry.TYPE))),
    ),
    Template(
        "BRUSH", R.string.t_brush, R.string.t_brush_about, Kind.PHOTOS, listOf(Slot(2_400, Cut.INK, Motion.ZOOM_IN), Slot(2_400, Cut.INK, Motion.PAN)), 3..12,
        Look.PASTEL, frame = Frame.BRUSH,
        lines = listOf(Line(R.string.w_brush, During.Whole, Words("", Face.KATIBEH, Ink.PLAIN, 0xFF2B3437.toInt(), size = 0.12f, y = 0.905f, entry = Entry.FADE))),
    ),
    Template(
        "CIRCLES", R.string.t_circles, R.string.t_circles_about, Kind.PHOTOS, listOf(Slot(2_200, Cut.CIRCLE, Motion.ZOOM_IN), Slot(2_200, Cut.DISSOLVE, Motion.SPIN_IN)), 2..12,
        Look.SOFT, frame = Frame.ROUND, tint = 0xFFDCE7E3.toInt(),
        lines = listOf(Line(R.string.w_circles, During.Whole, Words("", Face.MESSIRI, Ink.PLAIN, 0xFF22383A.toInt(), size = 0.1f, y = 0.83f, entry = Entry.RISE))),
    ),
    Template(
        "PAGES", R.string.t_pages, R.string.t_pages_about, Kind.PHOTOS, listOf(Slot(2_400, Cut.PAGE, Motion.ZOOM_IN), Slot(2_400, Cut.PAGE, Motion.ZOOM_OUT)), 4..16,
        Look.FADED, frame = Frame.LINE,
    ),
)
