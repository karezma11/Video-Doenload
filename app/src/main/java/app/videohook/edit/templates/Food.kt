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

internal fun food(): List<Template> = listOf(
    Template(
        "RECIPE", R.string.t_recipe, R.string.t_recipe_about, Kind.FOOD, listOf(Slot(3_000, Cut.WIPE), Slot(3_000, Cut.PUSH)), 3..12, Look.WARM, 0.8f, sound = true,
        lines = listOf(Line(R.string.w_recipe, During.Each(), Words("", Face.TAJAWAL, Ink.TAG, 0xFFDB7440.toInt(), 0.07f, y = 0.77f, entry = Entry.SLIDE))),
    ),
    Template(
        "COFFEE_TIME", R.string.t_coffee_time, R.string.t_coffee_time_about, Kind.FOOD,
        listOf(Slot(2_600, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(2_600, Cut.CIRCLE, Motion.SPIN_IN)), 2..10,
        Look.AUTUMN, sparks = Sparks.SMOKE,
        lines = listOf(Line(R.string.w_coffee_time, During.Whole, Words("", Face.RUQAA, Ink.PLAIN, 0xFFFFE9CC.toInt(), size = 0.14f, y = 0.24f, entry = Entry.FADE))),
    ),
    Template(
        "MENU", R.string.t_menu, R.string.t_menu_about, Kind.FOOD, listOf(Slot(2_400, Cut.COVER, Motion.ZOOM_IN), Slot(2_400, Cut.COVER, Motion.SPIN_IN)), 3..8,
        Look.WARM, frame = Frame.HALF, tint = 0xFF2A1F1A.toInt(),
        lines = listOf(
            Line(R.string.w_menu, During.Each(lines = true), Words("", Face.MESSIRI, Ink.PLAIN, 0xFFF6D27A.toInt(), size = 0.1f, y = 0.785f, entry = Entry.WIPE)),
            Line(R.string.w_menu_2, During.Each(lines = true), Words("", Face.ALEXANDRIA, size = 0.075f, y = 0.88f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "RECIPE_STEPS", R.string.t_recipe_steps, R.string.t_recipe_steps_about, Kind.FOOD,
        listOf(Slot(2_600, Cut.PUSH, Motion.ZOOM_IN), Slot(2_600, Cut.LIFT, Motion.ZOOM_IN)), 4..10,
        Look.VIVID,
        lines = listOf(
            Line(R.string.w_recipe_steps, During.Each(), Words("", Face.LALEZAR, Ink.TAG, 0xFFDB7440.toInt(), size = 0.1f, y = 0.14f, entry = Entry.DROP)),
            Line(R.string.w_recipe_steps_2, During.Each(lines = true), Words("", Face.TAJAWAL, Ink.BOX, size = 0.065f, y = 0.82f, entry = Entry.SLIDE)),
        ),
    ),
    Template(
        "SWEETS", R.string.t_sweets, R.string.t_sweets_about, Kind.FOOD, listOf(Slot(1_700, Cut.CIRCLE, Motion.SWING), Slot(1_700, Cut.LIFT, Motion.SPIN_IN)), 3..12,
        Look.PASTEL, sparks = Sparks.DAISIES,
        lines = listOf(Line(R.string.w_sweets, During.Start(4_000), Words("", Face.LEMONADA, Ink.SHADOW, 0xFFFF8AA5.toInt(), size = 0.12f, y = 0.24f, entry = Entry.DROP))),
    ),
    Template(
        "BREAKFAST", R.string.t_breakfast, R.string.t_breakfast_about, Kind.FOOD, listOf(Slot(2_000, Cut.SLICES, Motion.ZOOM_IN), Slot(2_000, Cut.DISSOLVE, Motion.PAN)), 3..10,
        Look.CREAM, frame = Frame.TORN, sparks = Sparks.LIGHT,
        lines = listOf(Line(R.string.w_breakfast, During.Whole, Words("", Face.MARHEY, size = 0.13f, y = 0.76f, entry = Entry.WORDS))),
    ),
    Template(
        "STREET_FOOD", R.string.t_street_food, R.string.t_street_food_about, Kind.FOOD,
        listOf(Slot(1_200, Cut.FISHEYE, Motion.HANDHELD, effect = Effect.FISHEYE), Slot(1_200, Cut.WHIP, Motion.HANDHELD), Slot(1_200, motion = Motion.PUNCH)), 4..14,
        Look.VIVID,
        lines = listOf(Line(R.string.w_street_food, During.Start(3_000), Words("", Face.LALEZAR, Ink.MARKER, 0xFFE5392F.toInt(), size = 0.13f, y = 0.76f, entry = Entry.STAMP))),
    ),
    Template(
        "TASTE", R.string.t_taste, R.string.t_taste_about, Kind.FOOD, listOf(Slot(2_000, Cut.ZOOM, Motion.HANDHELD), Slot(2_000, Cut.COVER, Motion.ZOOM_IN)), 3..10,
        Look.WARM,
        lines = listOf(
            Line(R.string.w_taste, During.Start(3_000), Words("", Face.LEMONADA, Ink.BUBBLE, size = 0.1f, y = 0.22f, entry = Entry.POP)),
            Line(R.string.w_taste_2, During.End(3_500), Words("", Face.ALEXANDRIA, Ink.PLAIN, 0xFFF7C548.toInt(), size = 0.15f, y = 0.72f, entry = Entry.TYPE)),
        ),
    ),
    Template(
        "JUICE", R.string.t_juice, R.string.t_juice_about, Kind.FOOD, listOf(Slot(1_600, Cut.RIPPLE, Motion.RISE), Slot(1_600, Cut.DROP, Motion.ZOOM_IN)), 3..10,
        Look.VIVID, sparks = Sparks.BUBBLES,
        lines = listOf(Line(R.string.w_juice, During.Start(3_500), Words("", Face.LEMONADA, Ink.SUNSET, 0xFFB9F27C.toInt(), size = 0.16f, y = 0.24f, entry = Entry.DROP))),
    ),
    Template(
        "GRILL", R.string.t_grill, R.string.t_grill_about, Kind.FOOD, listOf(Slot(1_800, Cut.BURN, Motion.ZOOM_IN), Slot(1_800, Cut.FLASH, Motion.HANDHELD)), 3..10,
        Look.MOODY, sparks = Sparks.EMBERS,
        lines = listOf(Line(R.string.w_grill, During.Start(3_500), Words("", Face.RAKKAS, Ink.SUNSET, 0xFFFFD27A.toInt(), size = 0.16f, y = 0.24f, entry = Entry.STAMP))),
    ),
    Template(
        "BAKERY", R.string.t_bakery, R.string.t_bakery_about, Kind.FOOD, listOf(Slot(2_200, Cut.TEAR, Motion.ZOOM_IN), Slot(2_200, Cut.PAGE, Motion.ZOOM_OUT)), 3..10,
        Look.AUTUMN, 0.7f, frame = Frame.PAPER, sparks = Sparks.DUST,
        lines = listOf(Line(R.string.w_bakery, During.Whole, Words("", Face.MESSIRI, Ink.PLAIN, 0xFF5A3D22.toInt(), size = 0.11f, y = 0.84f, entry = Entry.WIPE))),
    ),
    Template(
        "INGREDIENTS", R.string.t_ingredients, R.string.t_ingredients_about, Kind.FOOD,
        listOf(Slot(4_000, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(3_000, Cut.DISSOLVE, Motion.PAN)), 1..6,
        Look.CREAM,
        lines = listOf(Line(R.string.w_ingredients, During.Whole, Words("", Face.TAJAWAL, Ink.TAG, 0xFF4B3A2F.toInt(), size = 0.066f, y = 0.76f, entry = Entry.WORDS))),
    ),
    Template(
        "RESTAURANT", R.string.t_restaurant, R.string.t_restaurant_about, Kind.FOOD,
        listOf(Slot(2_400, Cut.BLACK, Motion.DOLLY), Slot(2_400, Cut.DISSOLVE, Motion.ZOOM_IN)), 3..10,
        Look.MOODY, frame = Frame.GOLD,
        lines = listOf(
            Line(R.string.w_restaurant, During.Start(5_000), Words("", Face.KATIBEH, Ink.GOLD, size = 0.17f, y = 0.14f, entry = Entry.FADE)),
            Line(R.string.w_restaurant_2, During.End(4_000), Words("", Face.TAJAWAL, Ink.BOX, size = 0.06f, y = 0.78f, entry = Entry.RISE)),
        ),
    ),
)
