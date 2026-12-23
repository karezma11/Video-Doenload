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

internal fun travel(): List<Template> = listOf(
    Template(
        "CITY_NIGHT", R.string.t_city_night, R.string.t_city_night_about, Kind.TRAVEL, listOf(Slot(2_400, Cut.DISSOLVE, Motion.FLOAT), Slot(2_000, Cut.DISSOLVE, Motion.ZOOM_IN)),
        4..10, Look.NIGHT, sparks = Sparks.BOKEH,
        lines = listOf(Line(R.string.w_city_night, During.Start(3_600), Words("", Face.REEM, Ink.GLOW, 0xFF7FD6F0.toInt(), 0.12f, y = 0.4f, entry = Entry.FADE))),
    ),
    Template(
        "SUNSET", R.string.t_sunset, R.string.t_sunset_about, Kind.TRAVEL, listOf(Slot(2_600, Cut.DISSOLVE, Motion.FLOAT), Slot(2_600, Cut.DISSOLVE, Motion.RISE)),
        3..9, Look.GOLD, sparks = Sparks.LIGHT,
        lines = listOf(Line(R.string.w_sunset, During.Start(4_000), Words("", Face.RUQAA, size = 0.13f, y = 0.32f, entry = Entry.RISE))),
    ),
    Template(
        "TRIP", R.string.t_trip, R.string.t_trip_about, Kind.TRAVEL, listOf(Slot(2_000, Cut.WHIP, Motion.PAN), Slot(1_500, Cut.WHIP, Motion.ZOOM_IN), Slot(1_500, Cut.ZOOM, Motion.RISE)),
        5..16, Look.WARM, onBeat = true,
        lines = listOf(
            Line(R.string.w_trip, During.Start(3_600), Words("", Face.TAJAWAL, Ink.TAG, 0xFFF7F3EA.toInt(), 0.095f, y = 0.3f, entry = Entry.SLIDE)),
            Line(R.string.w_trip_end, During.End(2_600), Words("", Face.TAJAWAL, size = 0.075f, y = 0.78f, entry = Entry.RISE)),
        ),
    ),
    Template(
        "BOARDING_PASS", R.string.t_boarding_pass, R.string.t_boarding_pass_about, Kind.TRAVEL,
        listOf(Slot(2_000, Cut.PUSH, Motion.ZOOM_IN), Slot(2_000, Cut.LIFT, Motion.PAN)), 3..10,
        Look.WARM, frame = Frame.TICKET,
        lines = listOf(Line(R.string.w_boarding_pass, During.Each(lines = true), Words("", Face.ALEXANDRIA, Ink.PLAIN, 0xFF3B3226.toInt(), size = 0.13f, y = 0.75f, entry = Entry.DROP))),
    ),
    Template(
        "POSTCARD", R.string.t_postcard, R.string.t_postcard_about, Kind.TRAVEL, listOf(Slot(2_600, Cut.FLIP, Motion.ZOOM_IN), Slot(2_600, Cut.FLIP, Motion.PAN)), 2..8,
        Look.VINTAGE, frame = Frame.STAMP, tint = 0xFFBFD3D6.toInt(),
        lines = listOf(Line(R.string.w_postcard, During.Whole, Words("", Face.RUQAA, Ink.PLAIN, 0xFF26404A.toInt(), size = 0.12f, y = 0.12f, entry = Entry.TYPE))),
    ),
    Template(
        "SEA_DAYS", R.string.t_sea_days, R.string.t_sea_days_about, Kind.TRAVEL, listOf(Slot(2_200, Cut.RIPPLE, Motion.PAN), Slot(2_200, Cut.RIPPLE, Motion.LEFT)), 3..12,
        Look.OCEAN, frame = Frame.WAVES, tint = 0xFFBFDDEE.toInt(),
        lines = listOf(Line(R.string.w_sea_days, During.Start(4_500), Words("", Face.KATIBEH, size = 0.18f, y = 0.5f, entry = Entry.WIPE))),
    ),
    Template(
        "PEAKS", R.string.t_peaks, R.string.t_peaks_about, Kind.TRAVEL, listOf(Slot(2_600, Cut.COVER, Motion.RISE), Slot(2_600, Cut.LIFT, Motion.DOLLY)), 3..12,
        Look.COOL, frame = Frame.LINE,
        lines = listOf(
            Line(R.string.w_peaks, During.Start(4_500), Words("", Face.REEM, size = 0.13f, y = 0.3f, entry = Entry.RISE)),
            Line(R.string.w_peaks_2, During.Start(4_500), Words("", Face.TAJAWAL, size = 0.05f, y = 0.39f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "FOREST_PATH", R.string.t_forest_path, R.string.t_forest_path_about, Kind.TRAVEL,
        listOf(Slot(2_600, Cut.DISSOLVE, Motion.DOLLY), Slot(2_600, Cut.INK, Motion.RISE)), 3..12,
        Look.FOREST, frame = Frame.LEAVES, sparks = Sparks.SMOKE,
        lines = listOf(Line(R.string.w_forest_path, During.Start(4_500), Words("", Face.MESSIRI, size = 0.12f, y = 0.5f, entry = Entry.FADE))),
    ),
    Template(
        "ROAD_TRIP", R.string.t_road_trip, R.string.t_road_trip_about, Kind.TRAVEL,
        listOf(Slot(1_300, Cut.WHIP, Motion.HANDHELD), Slot(1_300, Cut.PUSH, Motion.LEFT), Slot(1_300, Cut.COVER, Motion.HANDHELD)), 4..14,
        Look.AUTUMN, sparks = Sparks.LIGHT,
        lines = listOf(Line(R.string.w_road_trip, During.Start(3_500), Words("", Face.LALEZAR, Ink.UNDERLINE, 0xFFF7C548.toInt(), size = 0.15f, y = 0.74f, entry = Entry.SLIDE))),
    ),
    Template(
        "CITY_GUIDE", R.string.t_city_guide, R.string.t_city_guide_about, Kind.TRAVEL, listOf(Slot(2_600, Cut.WIPE, Motion.ZOOM_IN), Slot(2_600, Cut.WIPE, Motion.PAN)), 3..8,
        Look.VIVID, frame = Frame.SIDE,
        lines = listOf(
            Line(R.string.w_city_guide, During.Each(), Words("", Face.ALEXANDRIA, size = 0.13f, x = 0.9f, y = 0.14f, entry = Entry.DROP)),
            Line(R.string.w_city_guide_2, During.Each(lines = true), Words("", Face.TAJAWAL, Ink.TAG, size = 0.07f, x = 0.4f, y = 0.82f, entry = Entry.SLIDE)),
        ),
    ),
    Template(
        "FROM_ABOVE", R.string.t_from_above, R.string.t_from_above_about, Kind.TRAVEL,
        listOf(Slot(2_800, Cut.DROP, Motion.ZOOM_OUT, effect = Effect.TILT), Slot(2_800, Cut.LIFT, Motion.SINK, effect = Effect.TILT)), 2..10,
        Look.VIVID,
        lines = listOf(Line(R.string.w_from_above, During.Start(4_500), Words("", Face.MESSIRI, size = 0.12f, y = 0.8f, entry = Entry.FADE))),
    ),
    Template(
        "TRAVEL_BOOK", R.string.t_travel_book, R.string.t_travel_book_about, Kind.TRAVEL, listOf(Slot(1_200), Slot(1_200)), 5..10,
        Look.VINTAGE, layout = Layout.SCRAPBOOK, tint = 0xFFD8C6A4.toInt(),
        lines = listOf(Line(R.string.w_travel_book, During.Whole, Words("", Face.MARHEY, Ink.PLAIN, 0xFF4B3F35.toInt(), size = 0.085f, y = 0.94f, entry = Entry.TYPE))),
    ),
    Template(
        "CAMPING", R.string.t_camping, R.string.t_camping_about, Kind.TRAVEL, listOf(Slot(2_200, Cut.DISSOLVE, Motion.HANDHELD), Slot(2_200, Cut.BURN, Motion.ZOOM_IN)), 3..12,
        Look.AUTUMN, sparks = Sparks.EMBERS,
        lines = listOf(Line(R.string.w_camping, During.Start(4_500), Words("", Face.RAKKAS, Ink.PLAIN, 0xFFFFD9A0.toInt(), size = 0.13f, y = 0.26f, entry = Entry.FLICKER))),
    ),
    Template(
        "WINDOW_SEAT", R.string.t_window_seat, R.string.t_window_seat_about, Kind.TRAVEL,
        listOf(Slot(2_800, Cut.DISSOLVE, Motion.PAN), Slot(2_800, Cut.DISSOLVE, Motion.LEFT)), 2..10,
        Look.OCEAN, 0.6f, frame = Frame.ROUND, tint = 0xFFDDE3E6.toInt(),
        lines = listOf(Line(R.string.w_window_seat, During.Whole, Words("", Face.REEM, Ink.PLAIN, 0xFF2B3D47.toInt(), size = 0.09f, y = 0.83f, entry = Entry.FADE))),
    ),
    Template(
        "SNOW_TRIP", R.string.t_snow_trip, R.string.t_snow_trip_about, Kind.TRAVEL,
        listOf(Slot(2_400, Cut.DISSOLVE, Motion.FLOAT), Slot(2_400, Cut.PAGE, Motion.ZOOM_IN)), 3..12,
        Look.SILVER, sparks = Sparks.CRYSTALS,
        lines = listOf(Line(R.string.w_snow_trip, During.Start(4_500), Words("", Face.KATIBEH, Ink.GLOW, 0xFFDDF1FF.toInt(), size = 0.15f, y = 0.28f, entry = Entry.FADE))),
    ),
    Template(
        "MAP_STOPS", R.string.t_map_stops, R.string.t_map_stops_about, Kind.TRAVEL, listOf(Slot(2_000, Cut.PUSH, Motion.PAN), Slot(2_000, Cut.PUSH, Motion.ZOOM_IN)), 4..10,
        Look.WARM, frame = Frame.STORY, tint = 0xFFF7C548.toInt(),
        lines = listOf(Line(R.string.w_map_stops, During.Each(), Words("", Face.TAJAWAL, Ink.GLASS, size = 0.07f, y = 0.8f, entry = Entry.SLIDE))),
    ),
)
