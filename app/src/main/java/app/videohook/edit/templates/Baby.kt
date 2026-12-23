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

internal fun baby(): List<Template> = listOf(
    Template(
        "SEBOU", R.string.t_sebou, R.string.t_sebou_about, Kind.BABY, listOf(Slot(2_000, Cut.CIRCLE, Motion.ZOOM_IN), Slot(2_000, Cut.LIFT, Motion.SWING)), 3..14,
        Look.WARM, frame = Frame.CANDLES, sparks = Sparks.CONFETTI,
        lines = listOf(Line(R.string.w_sebou, During.Whole, Words("", Face.LALEZAR, Ink.PLAIN, 0xFFB5562B.toInt(), size = 0.12f, y = 0.925f, entry = Entry.POP))),
    ),
    Template(
        "SEBOU_BOY", R.string.t_sebou_boy, R.string.t_sebou_boy_about, Kind.BABY, listOf(Slot(2_400, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(2_400, Cut.LIFT, Motion.FLOAT)), 2..12,
        Look.PASTEL, frame = Frame.NURSERY, tint = 0xFF9CCBE8.toInt(), sparks = Sparks.STARS,
        lines = listOf(Line(R.string.w_sebou_boy, During.Whole, Words("", Face.LEMONADA, Ink.PLAIN, 0xFF2F6690.toInt(), size = 0.064f, y = 0.93f, entry = Entry.DROP))),
    ),
    Template(
        "SEBOU_GIRL", R.string.t_sebou_girl, R.string.t_sebou_girl_about, Kind.BABY,
        listOf(Slot(2_400, Cut.HEART, Motion.ZOOM_IN), Slot(2_400, Cut.DISSOLVE, Motion.SWING)), 2..12,
        Look.ROSE, 0.5f, frame = Frame.NURSERY, tint = 0xFFF4B6C8.toInt(), sparks = Sparks.HEARTS,
        lines = listOf(Line(R.string.w_sebou_girl, During.Whole, Words("", Face.LEMONADA, Ink.PLAIN, 0xFFA83E67.toInt(), size = 0.064f, y = 0.93f, entry = Entry.DROP))),
    ),
    Template(
        "SEVEN_CANDLES", R.string.t_seven_candles, R.string.t_seven_candles_about, Kind.BABY,
        listOf(Slot(1_400, Cut.FLARE, Motion.ZOOM_IN), Slot(1_400, Cut.DISSOLVE, Motion.DOLLY)), 7..7,
        Look.GOLD, 0.6f, frame = Frame.CANDLES, tint = 0xFFA9CFE6.toInt(), sparks = Sparks.GLITTER,
        lines = listOf(Line(R.string.w_seven_candles, During.Each(), Words("", Face.ALEXANDRIA, Ink.PLAIN, 0xFF2F5D7C.toInt(), size = 0.1f, y = 0.925f, entry = Entry.RISE))),
    ),
    Template(
        "SEBOU_INVITE", R.string.t_sebou_invite, R.string.t_sebou_invite_about, Kind.BABY,
        listOf(Slot(3_600, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(3_600, Cut.DISSOLVE, Motion.FLOAT)), 1..4,
        Look.CREAM, 0.6f, frame = Frame.HALF, tint = 0xFFCFE3EE.toInt(),
        lines = listOf(
            Line(R.string.w_sebou_invite, During.Whole, Words("", Face.RUQAA, Ink.PLAIN, 0xFF2F5D7C.toInt(), size = 0.13f, y = 0.755f, entry = Entry.FADE)),
            Line(R.string.w_sebou_invite_2, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFF3F6E8A.toInt(), size = 0.05f, y = 0.875f, entry = Entry.RISE)),
        ),
    ),
    Template(
        "SEBOU_JOY", R.string.t_sebou_joy, R.string.t_sebou_joy_about, Kind.BABY,
        listOf(Slot(500, motion = Motion.PULSE), Slot(500, motion = Motion.PULSE), Slot(1_000, Cut.LIFT, Motion.DROP)), 7..20,
        Look.VIVID, sparks = Sparks.STREAMERS, onBeat = true,
        lines = listOf(Line(R.string.w_sebou_joy, During.Start(3_000), Words("", Face.LALEZAR, Ink.OUTLINE, 0xFFFFE27A.toInt(), size = 0.17f, y = 0.24f, entry = Entry.BEAT))),
    ),
    Template(
        "SEBOU_ALBUM", R.string.t_sebou_album, R.string.t_sebou_album_about, Kind.BABY, listOf(Slot(1_300), Slot(1_300)), 4..12,
        Look.WARM, layout = Layout.DECK, tint = 0xFFF6DCE0.toInt(),
        lines = listOf(Line(R.string.w_sebou_album, During.Whole, Words("", Face.LEMONADA, Ink.PLAIN, 0xFFA83E67.toInt(), size = 0.09f, y = 0.15f, entry = Entry.FADE))),
    ),
    Template(
        "AQIQAH", R.string.t_aqiqah, R.string.t_aqiqah_about, Kind.BABY, listOf(Slot(2_600, Cut.CIRCLE, Motion.ZOOM_IN), Slot(2_600, Cut.COVER, Motion.DOLLY)), 2..10,
        Look.GOLD, 0.5f, frame = Frame.GEOMETRY, tint = 0xFF4A3423.toInt(), sparks = Sparks.GLITTER,
        lines = listOf(Line(R.string.w_aqiqah, During.Whole, Words("", Face.RUQAA, Ink.TAG, 0xFF4A3423.toInt(), size = 0.12f, y = 0.75f, entry = Entry.WIPE))),
    ),
    Template(
        "BABY_PRAYER", R.string.t_baby_prayer, R.string.t_baby_prayer_about, Kind.BABY,
        listOf(Slot(5_000, Cut.DISSOLVE, Motion.FLOAT), Slot(4_000, Cut.DISSOLVE, Motion.ZOOM_IN)), 1..4,
        Look.SOFT, frame = Frame.HALF, tint = 0xFF2C4A5E.toInt(), sparks = Sparks.FEATHERS,
        lines = listOf(Line(R.string.w_baby_prayer, During.Whole, Words("", Face.AMIRI, Ink.PLAIN, 0xFFFFF3D6.toInt(), size = 0.06f, y = 0.845f, entry = Entry.WORDS))),
    ),
    Template(
        "BIRTH_NEWS", R.string.t_birth_news, R.string.t_birth_news_about, Kind.BABY, listOf(Slot(2_800, Cut.FLASH, Motion.DOLLY), Slot(2_400, Cut.PAGE, Motion.ZOOM_IN)), 1..6,
        Look.SEPIA, 0.5f, frame = Frame.NEWSPAPER,
        lines = listOf(
            Line(R.string.w_birth_news, During.Whole, Words("", Face.LALEZAR, Ink.PLAIN, 0xFF1A1A1A.toInt(), size = 0.13f, y = 0.155f, entry = Entry.STAMP)),
            Line(R.string.w_birth_news_2, During.Whole, Words("", Face.AMIRI, Ink.PLAIN, 0xFF1A1A1A.toInt(), size = 0.062f, y = 0.76f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "NEWBORN_CARD", R.string.t_newborn_card, R.string.t_newborn_card_about, Kind.BABY,
        listOf(Slot(3_200, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(3_200, Cut.HEART, Motion.FLOAT)), 1..6,
        Look.CREAM, 0.6f, frame = Frame.HEART, tint = 0xFFF6E3CF.toInt(),
        lines = listOf(
            Line(R.string.w_newborn_card, During.Whole, Words("", Face.LEMONADA, Ink.PLAIN, 0xFF8A5A2B.toInt(), size = 0.13f, y = 0.77f, entry = Entry.POP)),
            Line(R.string.w_newborn_card_2, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFF8A5A2B.toInt(), size = 0.055f, y = 0.86f, entry = Entry.RISE)),
        ),
    ),
    Template(
        "BOY_OR_GIRL", R.string.t_boy_or_girl, R.string.t_boy_or_girl_about, Kind.BABY,
        listOf(Slot(2_200, Cut.ZOOM, Motion.STEPS), Slot(2_200, Cut.SWIRL, Motion.SPIN_IN)), 3..8,
        Look.VIVID, sparks = Sparks.BALLOONS,
        lines = listOf(
            Line(R.string.w_boy_or_girl, During.Start(4_200), Words("", Face.LEMONADA, Ink.SHADOW, size = 0.115f, y = 0.24f, entry = Entry.BEAT)),
            Line(R.string.w_boy_or_girl_2, During.End(2_300), Words("", Face.LALEZAR, Ink.OUTLINE, 0xFFF7A8C4.toInt(), size = 0.2f, y = 0.24f, entry = Entry.STAMP)),
        ),
    ),
    Template(
        "WAITING_BABY", R.string.t_waiting_baby, R.string.t_waiting_baby_about, Kind.BABY,
        listOf(Slot(2_600, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(2_600, Cut.INK, Motion.FLOAT)), 3..9,
        Look.SOFT, frame = Frame.FLOWERS, tint = 0xFFB9A3DC.toInt(), sparks = Sparks.BUTTERFLIES,
        lines = listOf(Line(R.string.w_waiting_baby, During.Whole, Words("", Face.RUQAA, Ink.OUTLINE, 0xFF6B4FA0.toInt(), size = 0.11f, x = 0.37f, y = 0.82f, entry = Entry.WORDS))),
    ),
    Template(
        "FIRST_HOURS", R.string.t_first_hours, R.string.t_first_hours_about, Kind.BABY,
        listOf(Slot(2_600, Cut.DISSOLVE, Motion.DOLLY), Slot(2_600, Cut.BLUR, Motion.ZOOM_IN)), 3..8,
        Look.FADED, frame = Frame.CORNERS,
        lines = listOf(Line(R.string.w_first_hours, During.Each(lines = true), Words("", Face.MESSIRI, Ink.TAG, 0xFF6A5670.toInt(), size = 0.085f, y = 0.84f, entry = Entry.FADE))),
    ),
    Template(
        "TINY_FEET", R.string.t_tiny_feet, R.string.t_tiny_feet_about, Kind.BABY,
        listOf(Slot(3_000, Cut.DISSOLVE, Motion.ZOOM_IN, effect = Effect.FOCUS), Slot(3_000, Cut.BLACK, Motion.FLOAT, effect = Effect.FOCUS)), 2..8,
        Look.SILVER,
        lines = listOf(Line(R.string.w_tiny_feet, During.Whole, Words("", Face.KATIBEH, Ink.OUTLINE, 0xFF3A3F47.toInt(), size = 0.14f, y = 0.83f, entry = Entry.WORDS))),
    ),
    Template(
        "TWINS", R.string.t_twins, R.string.t_twins_about, Kind.BABY, listOf(Slot(1_800), Slot(1_800)), 4..12,
        Look.PASTEL, layout = Layout.HALVES,
        lines = listOf(Line(R.string.w_twins, During.Whole, Words("", Face.LEMONADA, Ink.TAG, 0xFFF6C9A0.toInt(), size = 0.09f, y = 0.5f, entry = Entry.POP))),
    ),
    Template(
        "BABY_NAME", R.string.t_baby_name, R.string.t_baby_name_about, Kind.BABY, listOf(Slot(3_000, Cut.DISSOLVE, Motion.DOLLY), Slot(3_000, Cut.FLARE, Motion.ZOOM_IN)), 2..6,
        Look.ROSE, 0.4f, frame = Frame.HALF, tint = 0xFF4B2238.toInt(), sparks = Sparks.GLINTS,
        lines = listOf(
            Line(R.string.w_baby_name, During.Start(2_800), Words("", Face.TAJAWAL, Ink.PLAIN, 0xFFF7DCE6.toInt(), size = 0.068f, y = 0.84f, entry = Entry.FADE)),
            Line(R.string.w_baby_name_2, During.End(3_000), Words("", Face.RUQAA, Ink.GOLD, size = 0.23f, y = 0.84f, entry = Entry.WIPE)),
        ),
    ),
    Template(
        "WELCOME_HOME", R.string.t_welcome_home, R.string.t_welcome_home_about, Kind.BABY,
        listOf(Slot(2_400, Cut.PUSH, Motion.ZOOM_IN), Slot(2_400, Cut.DISSOLVE, Motion.PAN)), 2..10,
        Look.WARM, 0.7f, frame = Frame.DOODLES,
        lines = listOf(Line(R.string.w_welcome_home, During.Whole, Words("", Face.MARHEY, Ink.SHADOW, 0xFFFFF3C9.toInt(), size = 0.1f, y = 0.77f, entry = Entry.SWING))),
    ),
    Template(
        "SLEEPY_BABY", R.string.t_sleepy_baby, R.string.t_sleepy_baby_about, Kind.BABY,
        listOf(Slot(3_600, Cut.DISSOLVE, Motion.FLOAT, speed = 0.5f), Slot(3_600, Cut.DISSOLVE, Motion.ZOOM_IN, speed = 0.5f)), 1..6,
        Look.SOFT, frame = Frame.CLOUD, tint = 0xFFDCD2F0.toInt(), sparks = Sparks.FEATHERS,
        lines = listOf(Line(R.string.w_sleepy_baby, During.Whole, Words("", Face.MARHEY, Ink.PLAIN, 0xFF5F4E8C.toInt(), size = 0.1f, y = 0.8f, entry = Entry.FADE))),
    ),
    Template(
        "SEBOU_THANKS", R.string.t_sebou_thanks, R.string.t_sebou_thanks_about, Kind.BABY,
        listOf(Slot(3_000, Cut.DISSOLVE, Motion.ZOOM_OUT), Slot(3_000, Cut.DISSOLVE, Motion.FLOAT)), 1..6,
        Look.CREAM, 0.6f, frame = Frame.NURSERY, tint = 0xFFF3C79A.toInt(), sparks = Sparks.BUBBLES,
        lines = listOf(
            Line(R.string.w_sebou_thanks, During.Whole, Words("", Face.RUQAA, Ink.PLAIN, 0xFF8A5A2B.toInt(), size = 0.1f, y = 0.915f, entry = Entry.WIPE)),
            Line(R.string.w_sebou_thanks_2, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFFA87A48.toInt(), size = 0.046f, y = 0.97f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "NEWBORN", R.string.t_newborn, R.string.t_newborn_about, Kind.BABY, listOf(Slot(2_600, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(2_600, Cut.DISSOLVE, Motion.FLOAT)), 2..10,
        Look.PASTEL, frame = Frame.CLOUD,
        lines = listOf(
            Line(R.string.w_newborn, During.Whole, Words("", Face.MARHEY, Ink.PLAIN, 0xFF2F5D7C.toInt(), size = 0.14f, y = 0.78f, entry = Entry.DROP)),
            Line(R.string.w_newborn_2, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFF4A6E86.toInt(), size = 0.055f, y = 0.87f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "BABY_GIRL", R.string.t_baby_girl, R.string.t_baby_girl_about, Kind.BABY, listOf(Slot(2_400, Cut.HEART, Motion.ZOOM_IN), Slot(2_400, Cut.DISSOLVE, Motion.SWING)), 2..10,
        Look.ROSE, 0.6f, frame = Frame.CLOUD, tint = 0xFFF6CEDB.toInt(), sparks = Sparks.BALLOONS,
        lines = listOf(Line(R.string.w_baby_girl, During.Whole, Words("", Face.LEMONADA, Ink.PLAIN, 0xFFA83E67.toInt(), size = 0.095f, y = 0.8f, entry = Entry.POP))),
    ),
    Template(
        "MONTH_BY_MONTH", R.string.t_month_by_month, R.string.t_month_by_month_about, Kind.BABY,
        listOf(Slot(1_500, Cut.LIFT, Motion.ZOOM_IN), Slot(1_500, Cut.LIFT, Motion.ZOOM_OUT)), 6..12,
        Look.CREAM, frame = Frame.ROUND, tint = 0xFFF8E3C8.toInt(),
        lines = listOf(Line(R.string.w_month_by_month, During.Each(), Words("", Face.LEMONADA, Ink.PLAIN, 0xFFB5652B.toInt(), size = 0.13f, y = 0.83f, entry = Entry.DROP))),
    ),
)
