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
import app.videohook.edit.Shape
import app.videohook.edit.Slot
import app.videohook.edit.Sparks
import app.videohook.edit.Template
import app.videohook.edit.Words

internal fun shop(): List<Template> = listOf(
    Template(
        "OFFER", R.string.t_offer, R.string.t_offer_about, Kind.SHOP, listOf(Slot(2_200, Cut.CIRCLE, Motion.ZOOM_IN), Slot(2_200, Cut.PUSH, Motion.PULSE)), 2..8, Look.VIVID, 0.5f, shape = Shape.PORTRAIT,
        lines = listOf(
            Line(R.string.w_offer, During.Whole, Words("", Face.LALEZAR, Ink.TAG, 0xFFC8506A.toInt(), 0.11f, y = 0.15f, entry = Entry.POP)),
            Line(R.string.w_offer_below, During.End(3_400), Words("", Face.TAJAWAL, Ink.BOX, size = 0.07f, y = 0.85f, entry = Entry.RISE)),
        ),
    ),
    Template(
        "SALE", R.string.t_sale, R.string.t_sale_about, Kind.SHOP, listOf(Slot(1_500, Cut.SLANT, Motion.PUNCH), Slot(1_500, Cut.ZOOM, Motion.PUNCH)), 2..8,
        Look.VIVID, frame = Frame.COMIC, tint = 0xFFE5392F.toInt(),
        lines = listOf(
            Line(R.string.w_sale, During.Whole, Words("", Face.LALEZAR, Ink.OUTLINE, 0xFFFFE27A.toInt(), size = 0.28f, y = 0.42f, entry = Entry.BEAT)),
            Line(R.string.w_sale_2, During.Whole, Words("", Face.ALEXANDRIA, Ink.TAG, size = 0.085f, y = 0.915f, entry = Entry.SLIDE)),
        ),
    ),
    Template(
        "NEW_ARRIVAL", R.string.t_new_arrival, R.string.t_new_arrival_about, Kind.SHOP,
        listOf(Slot(2_000, Cut.COVER, Motion.ZOOM_IN), Slot(2_000, Cut.LIFT, Motion.ZOOM_IN)), 2..8,
        Look.CREAM, frame = Frame.ROUND, tint = 0xFFEFE3D3.toInt(),
        lines = listOf(
            Line(R.string.w_new_arrival, During.Whole, Words("", Face.ALEXANDRIA, Ink.PLAIN, 0xFF3A2C1E.toInt(), size = 0.11f, y = 0.83f, entry = Entry.RISE)),
            Line(R.string.w_new_arrival_2, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFF8A6A4A.toInt(), size = 0.052f, y = 0.905f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "REAL_ESTATE", R.string.t_real_estate, R.string.t_real_estate_about, Kind.SHOP, listOf(Slot(2_600, Cut.DOORS, Motion.PAN), Slot(2_600, Cut.COVER, Motion.LEFT)), 3..10,
        Look.CREAM, frame = Frame.HALF, tint = 0xFF1F2F3A.toInt(),
        lines = listOf(
            Line(R.string.w_real_estate, During.Whole, Words("", Face.MESSIRI, Ink.PLAIN, 0xFFE9C98A.toInt(), size = 0.1f, y = 0.76f, entry = Entry.WIPE)),
            Line(R.string.w_real_estate_2, During.Whole, Words("", Face.TAJAWAL, size = 0.052f, y = 0.875f, entry = Entry.LINES)),
        ),
    ),
    Template(
        "REVIEWS", R.string.t_reviews, R.string.t_reviews_about, Kind.SHOP, listOf(Slot(3_400, Cut.PUSH, Motion.ZOOM_IN), Slot(3_400, Cut.PUSH, Motion.ZOOM_OUT)), 1..5,
        Look.SOFT,
        lines = listOf(
            Line(R.string.w_reviews, During.Whole, Words("", Face.ALEXANDRIA, Ink.PLAIN, 0xFFF7C548.toInt(), size = 0.13f, y = 0.62f, entry = Entry.TYPE)),
            Line(R.string.w_reviews_2, During.Whole, Words("", Face.TAJAWAL, Ink.TAG, size = 0.062f, y = 0.75f, entry = Entry.RISE)),
        ),
    ),
    Template(
        "PRICE_LIST", R.string.t_price_list, R.string.t_price_list_about, Kind.SHOP, listOf(Slot(2_200, Cut.PUSH, Motion.ZOOM_IN), Slot(2_200, Cut.COVER, Motion.ZOOM_IN)), 3..8,
        Look.SOFT, frame = Frame.SIDE, tint = 0xFF12403C.toInt(),
        lines = listOf(
            Line(R.string.w_price_list, During.Each(lines = true), Words("", Face.TAJAWAL, Ink.TAG, size = 0.08f, x = 0.4f, y = 0.76f, entry = Entry.SLIDE)),
            Line(R.string.w_price_list_2, During.Each(lines = true), Words("", Face.ALEXANDRIA, Ink.TAG, 0xFFF6D27A.toInt(), size = 0.1f, x = 0.4f, y = 0.86f, entry = Entry.POP)),
        ),
    ),
    Template(
        "HANDMADE", R.string.t_handmade, R.string.t_handmade_about, Kind.SHOP, listOf(Slot(2_200, Cut.TEAR, Motion.ZOOM_IN), Slot(2_200, Cut.PAGE, Motion.TIP)), 3..10,
        Look.AUTUMN, 0.6f, frame = Frame.STAMP, tint = 0xFFDDBF94.toInt(),
        lines = listOf(Line(R.string.w_handmade, During.Whole, Words("", Face.RUQAA, Ink.PLAIN, 0xFF4B2F1A.toInt(), size = 0.13f, y = 0.86f, entry = Entry.WIPE))),
    ),
    Template(
        "GRAND_OPENING", R.string.t_grand_opening, R.string.t_grand_opening_about, Kind.SHOP,
        listOf(Slot(1_800, Cut.DOORS, Motion.ZOOM_IN), Slot(1_800, Cut.FLARE, Motion.ZOOM_IN)), 2..8,
        Look.VIVID, frame = Frame.BALLOONS, sparks = Sparks.STREAMERS,
        lines = listOf(
            Line(R.string.w_grand_opening, During.Whole, Words("", Face.RAKKAS, Ink.GOLD, size = 0.16f, y = 0.62f, entry = Entry.STAMP)),
            Line(R.string.w_grand_opening_2, During.Whole, Words("", Face.ALEXANDRIA, Ink.TAG, size = 0.065f, y = 0.74f, entry = Entry.RISE)),
        ),
    ),
    Template(
        "HIRING", R.string.t_hiring, R.string.t_hiring_about, Kind.SHOP, listOf(Slot(3_200, Cut.COVER, Motion.ZOOM_IN), Slot(3_200, Cut.COVER, Motion.PAN)), 1..5,
        Look.COOL, frame = Frame.HALF, tint = 0xFF2B2436.toInt(),
        lines = listOf(
            Line(R.string.w_hiring, During.Whole, Words("", Face.ALEXANDRIA, Ink.PLAIN, 0xFFF7C548.toInt(), size = 0.11f, y = 0.755f, entry = Entry.DROP)),
            Line(R.string.w_hiring_2, During.Whole, Words("", Face.TAJAWAL, size = 0.055f, y = 0.87f, entry = Entry.LINES)),
        ),
    ),
    Template(
        "SERVICES", R.string.t_services, R.string.t_services_about, Kind.SHOP, listOf(Slot(2_200, Cut.WIPE, Motion.ZOOM_IN), Slot(2_200, Cut.WIPE, Motion.DOLLY)), 3..8,
        Look.COOL, frame = Frame.BAND, tint = 0xFF0D1C33.toInt(),
        lines = listOf(
            Line(R.string.w_services, During.Whole, Words("", Face.MESSIRI, Ink.PLAIN, 0xFF7FD6F0.toInt(), size = 0.09f, y = 0.1f, entry = Entry.FADE)),
            Line(R.string.w_services_2, During.Each(lines = true), Words("", Face.ALEXANDRIA, size = 0.085f, y = 0.9f, entry = Entry.SLIDE)),
        ),
    ),
    Template(
        "HOW_TO", R.string.t_how_to, R.string.t_how_to_about, Kind.SHOP, listOf(Slot(2_800, Cut.PUSH, Motion.ZOOM_IN), Slot(2_800, Cut.PUSH)), 3..10,
        Look.NONE, frame = Frame.STORY, tint = 0xFF4FA3A5.toInt(), sound = true,
        lines = listOf(
            Line(R.string.w_how_to, During.Each(), Words("", Face.ALEXANDRIA, Ink.TAG, 0xFF4FA3A5.toInt(), size = 0.085f, y = 0.12f, entry = Entry.POP)),
            Line(R.string.w_how_to_2, During.Each(lines = true), Words("", Face.TAJAWAL, Ink.BOX, size = 0.065f, y = 0.84f, entry = Entry.RISE)),
        ),
    ),
    Template(
        "FLASH_SALE", R.string.t_flash_sale, R.string.t_flash_sale_about, Kind.SHOP,
        listOf(Slot(1_000, Cut.STROBE, Motion.PUNCH, effect = Effect.DUOTONE), Slot(1_000, Cut.GLITCH, Motion.PUNCH, effect = Effect.DUOTONE)), 3..6,
        Look.BLEACH, tint = 0xFFFF3B30.toInt(),
        lines = listOf(
            Line(R.string.w_flash_sale, During.Each(down = true), Words("", Face.ALEXANDRIA, size = 0.4f, y = 0.42f, entry = Entry.BEAT)),
            Line(R.string.w_flash_sale_2, During.Whole, Words("", Face.LALEZAR, Ink.MARKER, 0xFFF7E04A.toInt(), size = 0.11f, y = 0.74f, entry = Entry.STAMP)),
        ),
    ),
    Template(
        "APP_SHOW", R.string.t_app_show, R.string.t_app_show_about, Kind.SHOP, listOf(Slot(2_400, Cut.PUSH), Slot(2_400, Cut.LIFT)), 2..8,
        Look.NONE, frame = Frame.PHONE, tint = 0xFFCFE0F7.toInt(),
        lines = listOf(
            Line(R.string.w_app_show, During.Whole, Words("", Face.ALEXANDRIA, Ink.PLAIN, 0xFF1F2F4A.toInt(), size = 0.055f, y = 0.06f, entry = Entry.FADE)),
            Line(R.string.w_app_show_2, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFF1F2F4A.toInt(), size = 0.055f, y = 0.94f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "PRODUCT_LIGHT", R.string.t_product_light, R.string.t_product_light_about, Kind.SHOP,
        listOf(Slot(2_800, Cut.BLACK, Motion.DOLLY, effect = Effect.SPOTLIGHT), Slot(2_200, Cut.FLARE, Motion.SPIN_IN, effect = Effect.SWEEP)), 1..6,
        Look.MOODY, sparks = Sparks.GLINTS,
        lines = listOf(Line(R.string.w_product_light, During.End(3_500), Words("", Face.MESSIRI, Ink.SILVER, size = 0.13f, y = 0.24f, entry = Entry.WIPE))),
    ),
)
