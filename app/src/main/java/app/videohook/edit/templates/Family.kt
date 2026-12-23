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
import app.videohook.edit.Sparks
import app.videohook.edit.Template
import app.videohook.edit.Words

internal fun family(): List<Template> = listOf(
    Template(
        "NEWBORN", R.string.t_newborn, R.string.t_newborn_about, Kind.FAMILY, listOf(Slot(2_600, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(2_600, Cut.DISSOLVE, Motion.FLOAT)), 2..10,
        Look.PASTEL, frame = Frame.CLOUD,
        lines = listOf(
            Line(R.string.w_newborn, During.Whole, Words("", Face.MARHEY, Ink.PLAIN, 0xFF2F5D7C.toInt(), size = 0.14f, y = 0.78f, entry = Entry.DROP)),
            Line(R.string.w_newborn_2, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFF4A6E86.toInt(), size = 0.055f, y = 0.87f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "BABY_GIRL", R.string.t_baby_girl, R.string.t_baby_girl_about, Kind.FAMILY,
        listOf(Slot(2_400, Cut.HEART, Motion.ZOOM_IN), Slot(2_400, Cut.DISSOLVE, Motion.SWING)), 2..10,
        Look.ROSE, 0.6f, frame = Frame.CLOUD, tint = 0xFFF6CEDB.toInt(), sparks = Sparks.BALLOONS,
        lines = listOf(Line(R.string.w_baby_girl, During.Whole, Words("", Face.LEMONADA, Ink.PLAIN, 0xFFA83E67.toInt(), size = 0.095f, y = 0.8f, entry = Entry.POP))),
    ),
    Template(
        "MONTH_BY_MONTH", R.string.t_month_by_month, R.string.t_month_by_month_about, Kind.FAMILY,
        listOf(Slot(1_500, Cut.LIFT, Motion.ZOOM_IN), Slot(1_500, Cut.LIFT, Motion.ZOOM_OUT)), 6..12,
        Look.CREAM, frame = Frame.ROUND, tint = 0xFFF8E3C8.toInt(),
        lines = listOf(Line(R.string.w_month_by_month, During.Each(), Words("", Face.LEMONADA, Ink.PLAIN, 0xFFB5652B.toInt(), size = 0.13f, y = 0.83f, entry = Entry.DROP))),
    ),
    Template(
        "KIDS_DRAWING", R.string.t_kids_drawing, R.string.t_kids_drawing_about, Kind.FAMILY,
        listOf(Slot(1_600, Cut.PIXELS, Motion.SWING), Slot(1_600, Cut.SLICES, Motion.TIP)), 3..12,
        Look.VIVID, frame = Frame.DOODLES,
        lines = listOf(Line(R.string.w_kids_drawing, During.Start(4_000), Words("", Face.MARHEY, size = 0.13f, y = 0.76f, entry = Entry.SWING))),
    ),
    Template(
        "PLAYTIME", R.string.t_playtime, R.string.t_playtime_about, Kind.FAMILY, listOf(Slot(1_400, Cut.CIRCLE, Motion.SWING), Slot(1_400, Cut.LIFT, Motion.DROP)), 4..14,
        Look.VIVID, sparks = Sparks.BUBBLES,
        lines = listOf(Line(R.string.w_playtime, During.Start(3_500), Words("", Face.LEMONADA, Ink.SHADOW, 0xFFFFE27A.toInt(), size = 0.12f, y = 0.24f, entry = Entry.DROP))),
    ),
    Template(
        "SCHOOL_DAY", R.string.t_school_day, R.string.t_school_day_about, Kind.FAMILY, listOf(Slot(2_400, Cut.PAGE, Motion.ZOOM_IN), Slot(2_400, Cut.WIPE, Motion.TIP)), 2..8,
        Look.WARM, 0.6f, frame = Frame.CHALK,
        lines = listOf(Line(R.string.w_school_day, During.Whole, Words("", Face.MARHEY, Ink.PLAIN, 0xFFF7F3EA.toInt(), size = 0.11f, y = 0.8f, entry = Entry.TYPE))),
    ),
    Template(
        "FAMILY_TREE", R.string.t_family_tree, R.string.t_family_tree_about, Kind.FAMILY,
        listOf(Slot(2_400, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(2_400, Cut.CIRCLE, Motion.FLOAT)), 4..16,
        Look.CREAM, frame = Frame.LEAVES,
        lines = listOf(Line(R.string.w_family_tree, During.Whole, Words("", Face.MESSIRI, size = 0.13f, y = 0.5f, entry = Entry.FADE))),
    ),
    Template(
        "GRANDPARENTS", R.string.t_grandparents, R.string.t_grandparents_about, Kind.FAMILY,
        listOf(Slot(2_800, Cut.PAGE, Motion.DOLLY), Slot(2_800, Cut.DISSOLVE, Motion.ZOOM_IN)), 3..14,
        Look.SEPIA, frame = Frame.PAPER, sparks = Sparks.DUST,
        lines = listOf(Line(R.string.w_grandparents, During.Whole, Words("", Face.RUQAA, Ink.PLAIN, 0xFF4B3627.toInt(), size = 0.12f, y = 0.84f, entry = Entry.FADE))),
    ),
    Template(
        "BROTHERS", R.string.t_brothers, R.string.t_brothers_about, Kind.FAMILY, listOf(Slot(1_600), Slot(1_600)), 4..12,
        Look.WARM, layout = Layout.HALVES,
        lines = listOf(Line(R.string.w_brothers, During.Whole, Words("", Face.LALEZAR, Ink.MARKER, 0xFFF7C548.toInt(), size = 0.11f, y = 0.5f, entry = Entry.STAMP))),
    ),
    Template(
        "GROWN_UP", R.string.t_grown_up, R.string.t_grown_up_about, Kind.FAMILY, listOf(Slot(2_200, Cut.CLOCK, Motion.ZOOM_IN), Slot(2_200, Cut.FLASH, Motion.ZOOM_IN)), 2..10,
        Look.WARM,
        lines = listOf(
            Line(R.string.w_grown_up, During.Each(every = 2, nth = 0), Words("", Face.ALEXANDRIA, Ink.GLASS, size = 0.085f, y = 0.8f, entry = Entry.SLIDE)),
            Line(R.string.w_grown_up_2, During.Each(every = 2, nth = 1), Words("", Face.ALEXANDRIA, Ink.TAG, 0xFFF7C548.toInt(), size = 0.085f, y = 0.8f, entry = Entry.SLIDE)),
        ),
    ),
    Template(
        "MY_PET", R.string.t_my_pet, R.string.t_my_pet_about, Kind.FAMILY, listOf(Slot(1_500, Cut.LIFT, Motion.TIP), Slot(1_500, Cut.FISHEYE, Motion.DROP)), 3..12,
        Look.WARM, frame = Frame.WINDOW, tint = 0xFFBFE3D0.toInt(),
        lines = listOf(Line(R.string.w_my_pet, During.Each(every = 2, nth = 0), Words("", Face.MARHEY, Ink.BUBBLE, size = 0.075f, x = 0.6f, y = 0.27f, entry = Entry.POP))),
    ),
    Template(
        "BEDTIME", R.string.t_bedtime, R.string.t_bedtime_about, Kind.FAMILY, listOf(Slot(3_200, Cut.DISSOLVE, Motion.FLOAT), Slot(3_200, Cut.INK, Motion.ZOOM_IN)), 2..8,
        Look.NIGHT, frame = Frame.CLOUD, tint = 0xFF1C2A4A.toInt(), sparks = Sparks.STARS,
        lines = listOf(Line(R.string.w_bedtime, During.Whole, Words("", Face.MARHEY, Ink.PLAIN, 0xFFFFE9A8.toInt(), size = 0.11f, y = 0.8f, entry = Entry.FADE))),
    ),
    Template(
        "FAMILY_DAY", R.string.t_family_day, R.string.t_family_day_about, Kind.FAMILY, listOf(Slot(1_000), Slot(1_000)), 6..12,
        Look.WARM, layout = Layout.WALL, tint = 0xFFF3EBDD.toInt(),
    ),
)
