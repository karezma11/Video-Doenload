package app.videohook.edit.templates

import app.videohook.R
import app.videohook.edit.Cut
import app.videohook.edit.During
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

internal fun faith(): List<Template> = listOf(
    Template(
        "RAMADAN", R.string.t_ramadan, R.string.t_ramadan_about, Kind.FAITH, listOf(Slot(2_600, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(2_600, Cut.DISSOLVE, Motion.ZOOM_OUT)),
        2..10, Look.GOLD, 0.6f, Frame.ARCH, sparks = Sparks.GLITTER,
        lines = listOf(Line(R.string.w_ramadan, During.Whole, Words("", Face.RUQAA, Ink.PLAIN, 0xFFF1D590.toInt(), 0.12f, y = 0.925f, entry = Entry.FADE))),
    ),
    Template(
        "EID", R.string.t_eid, R.string.t_eid_about, Kind.FAITH, listOf(Slot(1_800, Cut.CIRCLE, Motion.ZOOM_IN), Slot(1_800, Cut.PUSH, Motion.PULSE)),
        3..12, Look.WARM, frame = Frame.LANTERNS, sparks = Sparks.CONFETTI, onBeat = true,
        lines = listOf(Line(R.string.w_eid, During.Whole, Words("", Face.LALEZAR, Ink.OUTLINE, 0xFFF6D27A.toInt(), 0.15f, y = 0.8f, entry = Entry.POP))),
    ),
    Template(
        "FRIDAY", R.string.t_friday, R.string.t_friday_about, Kind.FAITH, listOf(Slot(3_400, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(3_400, Cut.DISSOLVE, Motion.FLOAT)), 1..6,
        Look.GOLD, frame = Frame.GEOMETRY,
        lines = listOf(Line(R.string.w_friday, During.Whole, Words("", Face.RUQAA, Ink.GOLD, size = 0.16f, y = 0.74f, entry = Entry.FADE))),
    ),
    Template(
        "UMRAH", R.string.t_umrah, R.string.t_umrah_about, Kind.FAITH, listOf(Slot(3_000, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(3_000, Cut.DISSOLVE, Motion.RISE)), 3..12,
        Look.GOLD, frame = Frame.SKYLINE, sparks = Sparks.DUST,
        lines = listOf(Line(R.string.w_umrah, During.Whole, Words("", Face.KATIBEH, Ink.GOLD, size = 0.14f, y = 0.2f, entry = Entry.WIPE))),
    ),
    Template(
        "HAJJ", R.string.t_hajj, R.string.t_hajj_about, Kind.FAITH, listOf(Slot(2_800, Cut.COVER, Motion.PAN), Slot(2_800, Cut.DISSOLVE, Motion.DOLLY)), 4..14,
        Look.CREAM, frame = Frame.BAND, tint = 0xFF12403C.toInt(),
        lines = listOf(
            Line(R.string.w_hajj, During.Whole, Words("", Face.MESSIRI, Ink.PLAIN, 0xFFF6D27A.toInt(), size = 0.07f, y = 0.1f, entry = Entry.FADE)),
            Line(R.string.w_hajj_2, During.Whole, Words("", Face.AMIRI, Ink.PLAIN, 0xFFF3EBDD.toInt(), size = 0.07f, y = 0.9f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "EID_ADHA", R.string.t_eid_adha, R.string.t_eid_adha_about, Kind.FAITH, listOf(Slot(2_400, Cut.CIRCLE, Motion.ZOOM_IN), Slot(2_400, Cut.DISSOLVE, Motion.RISE)), 2..10,
        Look.WARM, frame = Frame.SKYLINE, tint = 0xFF3B1F2B.toInt(), sparks = Sparks.GLITTER,
        lines = listOf(Line(R.string.w_eid_adha, During.Whole, Words("", Face.RUQAA, Ink.GOLD, size = 0.115f, y = 0.22f, entry = Entry.POP))),
    ),
    Template(
        "MAWLID", R.string.t_mawlid, R.string.t_mawlid_about, Kind.FAITH, listOf(Slot(3_200, Cut.DISSOLVE, Motion.FLOAT), Slot(3_200, Cut.FLARE, Motion.ZOOM_IN)), 1..8,
        Look.FOREST, frame = Frame.GOLD, sparks = Sparks.CRESCENTS,
        lines = listOf(Line(R.string.w_mawlid, During.Whole, Words("", Face.RUQAA, Ink.GLOW, 0xFFF6D27A.toInt(), size = 0.12f, y = 0.5f, entry = Entry.WORDS))),
    ),
    Template(
        "HIJRI_YEAR", R.string.t_hijri_year, R.string.t_hijri_year_about, Kind.FAITH,
        listOf(Slot(2_800, Cut.DISSOLVE, Motion.RISE), Slot(2_800, Cut.CLOCK, Motion.ZOOM_IN)), 2..8,
        Look.NIGHT, sparks = Sparks.CRESCENTS,
        lines = listOf(Line(R.string.w_hijri_year, During.Whole, Words("", Face.RUQAA, Ink.GOLD, size = 0.115f, y = 0.3f, entry = Entry.WIPE))),
    ),
    Template(
        "IFTAR", R.string.t_iftar, R.string.t_iftar_about, Kind.FAITH, listOf(Slot(2_200, Cut.CIRCLE, Motion.ZOOM_IN), Slot(2_200, Cut.DISSOLVE, Motion.SPIN_IN)), 3..10,
        Look.GOLD, frame = Frame.LANTERNS,
        lines = listOf(Line(R.string.w_iftar, During.Whole, Words("", Face.LEMONADA, Ink.PLAIN, 0xFFFFE7B8.toInt(), size = 0.12f, y = 0.76f, entry = Entry.POP))),
    ),
    Template(
        "RAMADAN_NIGHTS", R.string.t_ramadan_nights, R.string.t_ramadan_nights_about, Kind.FAITH,
        listOf(Slot(2_400, Cut.DISSOLVE, Motion.SWING), Slot(2_400, Cut.BLUR, Motion.ZOOM_IN)), 3..12,
        Look.NIGHT, frame = Frame.LIGHTS, sparks = Sparks.CRESCENTS,
        lines = listOf(Line(R.string.w_ramadan_nights, During.Start(5_000), Words("", Face.RUQAA, Ink.GLOW, 0xFFFFD479.toInt(), size = 0.14f, y = 0.74f, entry = Entry.FADE))),
    ),
    Template(
        "QADR_NIGHT", R.string.t_qadr_night, R.string.t_qadr_night_about, Kind.FAITH,
        listOf(Slot(4_200, Cut.DISSOLVE, Motion.DOLLY), Slot(4_200, Cut.DISSOLVE, Motion.RISE)), 1..5,
        Look.NIGHT, sparks = Sparks.STARS,
        lines = listOf(Line(R.string.w_qadr_night, During.Whole, Words("", Face.AMIRI, Ink.PLAIN, 0xFFFFF4D6.toInt(), size = 0.1f, y = 0.5f, entry = Entry.WORDS))),
    ),
    Template(
        "DHIKR", R.string.t_dhikr, R.string.t_dhikr_about, Kind.FAITH, listOf(Slot(3_000, Cut.DISSOLVE, Motion.FLOAT), Slot(3_000, Cut.DISSOLVE, Motion.ZOOM_IN)), 4..8,
        Look.SOFT, frame = Frame.ARCH,
        lines = listOf(Line(R.string.w_dhikr, During.Each(lines = true), Words("", Face.KATIBEH, size = 0.16f, y = 0.8f, entry = Entry.FADE))),
    ),
    Template(
        "MORNING_PRAYER", R.string.t_morning_prayer, R.string.t_morning_prayer_about, Kind.FAITH,
        listOf(Slot(3_600, Cut.DISSOLVE, Motion.RISE), Slot(3_600, Cut.FLARE, Motion.ZOOM_IN)), 1..6,
        Look.PASTEL, sparks = Sparks.LIGHT,
        lines = listOf(Line(R.string.w_morning_prayer, During.Whole, Words("", Face.AMIRI, Ink.GLASS, size = 0.085f, y = 0.72f, entry = Entry.LINES))),
    ),
    Template(
        "EID_GIFT", R.string.t_eid_gift, R.string.t_eid_gift_about, Kind.FAITH, listOf(Slot(1_700, Cut.LIFT, Motion.SWING), Slot(1_700, Cut.DROP, Motion.PUNCH)), 3..12,
        Look.VIVID, frame = Frame.BALLOONS, sparks = Sparks.STARS,
        lines = listOf(Line(R.string.w_eid_gift, During.Whole, Words("", Face.MARHEY, Ink.SHADOW, 0xFFFFE27A.toInt(), size = 0.11f, y = 0.74f, entry = Entry.DROP))),
    ),
    Template(
        "MOSQUES", R.string.t_mosques, R.string.t_mosques_about, Kind.FAITH, listOf(Slot(3_000, Cut.COVER, Motion.RISE), Slot(3_000, Cut.DISSOLVE, Motion.DOLLY)), 3..12,
        Look.SEPIA, 0.7f, frame = Frame.ARCH, sparks = Sparks.DUST,
    ),
)
