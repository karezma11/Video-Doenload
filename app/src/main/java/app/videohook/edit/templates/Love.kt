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

internal fun love(): List<Template> = listOf(
    Template(
        "WEDDING", R.string.t_wedding, R.string.t_wedding_about, Kind.LOVE, listOf(Slot(3_000, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(3_000, Cut.DISSOLVE, Motion.FLOAT)),
        4..16, Look.SOFT, frame = Frame.LINE, sparks = Sparks.PETALS,
        lines = listOf(Line(R.string.w_wedding, During.Start(5_000), Words("", Face.RUQAA, size = 0.14f, y = 0.8f, entry = Entry.FADE))),
    ),
    Template(
        "LOVE", R.string.t_love, R.string.t_love_about, Kind.LOVE, listOf(Slot(2_400, Cut.DISSOLVE, Motion.PULSE), Slot(2_400, Cut.CIRCLE, Motion.ZOOM_IN)),
        3..12, Look.WARM, sparks = Sparks.HEARTS,
        lines = listOf(Line(R.string.w_love, During.Whole, Words("", Face.RUQAA, size = 0.11f, y = 0.78f, entry = Entry.WORDS))),
    ),
    Template(
        "ENGAGEMENT", R.string.t_engagement, R.string.t_engagement_about, Kind.LOVE,
        listOf(Slot(2_600, Cut.HEART, Motion.ZOOM_IN), Slot(2_600, Cut.DISSOLVE, Motion.FLOAT)), 3..12,
        Look.ROSE, frame = Frame.FLOWERS, tint = 0xFFF2C6B4.toInt(), sparks = Sparks.GLINTS,
        lines = listOf(Line(R.string.w_engagement, During.Whole, Words("", Face.RUQAA, size = 0.14f, y = 0.6f, entry = Entry.FADE))),
    ),
    Template(
        "HENNA", R.string.t_henna, R.string.t_henna_about, Kind.LOVE, listOf(Slot(2_000, Cut.CIRCLE, Motion.SWING), Slot(2_000, Cut.SWIRL, Motion.ZOOM_IN)), 3..12,
        Look.AUTUMN, frame = Frame.GEOMETRY, tint = 0xFF7A2E1F.toInt(), sparks = Sparks.GLITTER,
        lines = listOf(Line(R.string.w_henna, During.Whole, Words("", Face.RUQAA, Ink.GOLD, size = 0.15f, y = 0.74f, entry = Entry.WIPE))),
    ),
    Template(
        "WEDDING_CARD", R.string.t_wedding_card, R.string.t_wedding_card_about, Kind.LOVE,
        listOf(Slot(3_800, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(3_800, Cut.DISSOLVE, Motion.FLOAT)), 1..5,
        Look.CREAM, frame = Frame.HALF, sparks = Sparks.PETALS,
        lines = listOf(
            Line(R.string.w_wedding_card, During.Whole, Words("", Face.RUQAA, Ink.PLAIN, 0xFF8A6A2F.toInt(), size = 0.13f, y = 0.765f, entry = Entry.FADE)),
            Line(R.string.w_wedding_card_2, During.Whole, Words("", Face.AMIRI, Ink.PLAIN, 0xFF4A4238.toInt(), size = 0.055f, y = 0.87f, entry = Entry.RISE)),
        ),
    ),
    Template(
        "SAVE_DATE", R.string.t_save_date, R.string.t_save_date_about, Kind.LOVE, listOf(Slot(2_200, Cut.BLUR, Motion.ZOOM_IN), Slot(2_200, Cut.DISSOLVE, Motion.DOLLY)), 2..8,
        Look.FADED, frame = Frame.LINE,
        lines = listOf(
            Line(R.string.w_save_date, During.Start(2_400), Words("", Face.TAJAWAL, size = 0.065f, y = 0.17f, entry = Entry.FADE)),
            Line(R.string.w_save_date_2, During.Whole, Words("", Face.ALEXANDRIA, size = 0.2f, y = 0.25f, entry = Entry.WIPE)),
        ),
    ),
    Template(
        "ANNIVERSARY", R.string.t_anniversary, R.string.t_anniversary_about, Kind.LOVE,
        listOf(Slot(2_400, Cut.HEART, Motion.HEARTBEAT), Slot(2_400, Cut.DISSOLVE, Motion.ZOOM_IN)), 3..12,
        Look.WARM, sparks = Sparks.HEARTS,
        lines = listOf(
            Line(R.string.w_anniversary, During.Whole, Words("", Face.LALEZAR, Ink.GOLD, size = 0.34f, y = 0.36f, entry = Entry.POP)),
            Line(R.string.w_anniversary_2, During.Whole, Words("", Face.RUQAA, size = 0.1f, y = 0.52f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "IN_HEART", R.string.t_in_heart, R.string.t_in_heart_about, Kind.LOVE,
        listOf(Slot(2_000, Cut.CIRCLE, Motion.ZOOM_IN), Slot(2_000, Cut.DISSOLVE, Motion.HEARTBEAT)), 3..12,
        Look.ROSE, 0.7f, frame = Frame.HEART,
        lines = listOf(Line(R.string.w_in_heart, During.Whole, Words("", Face.LEMONADA, Ink.PLAIN, 0xFFB53B5C.toInt(), size = 0.11f, y = 0.8f, entry = Entry.WORDS))),
    ),
    Template(
        "LOVE_LETTER", R.string.t_love_letter, R.string.t_love_letter_about, Kind.LOVE, listOf(Slot(3_400, Cut.PAGE, Motion.ZOOM_IN), Slot(3_400, Cut.PAGE, Motion.TIP)), 2..8,
        Look.SEPIA, 0.5f, frame = Frame.PAPER, sparks = Sparks.PETALS,
        lines = listOf(Line(R.string.w_love_letter, During.Whole, Words("", Face.AMIRI, Ink.PLAIN, 0xFF5A2E2E.toInt(), size = 0.07f, y = 0.865f, entry = Entry.TYPE))),
    ),
    Template(
        "OUR_SONG", R.string.t_our_song, R.string.t_our_song_about, Kind.LOVE,
        listOf(Slot(2_600, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(2_600, Cut.DISSOLVE, Motion.ZOOM_OUT)), 2..10,
        Look.ROSE, 0.6f, frame = Frame.PLAYER, tint = 0xFF6B2A44.toInt(),
        lines = listOf(
            Line(R.string.w_our_song, During.Whole, Words("", Face.MESSIRI, size = 0.085f, y = 0.64f, entry = Entry.FADE)),
            Line(R.string.w_our_song_2, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFFF3C9D6.toInt(), size = 0.048f, y = 0.695f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "APART", R.string.t_apart, R.string.t_apart_about, Kind.LOVE, listOf(Slot(1_900), Slot(1_900)), 4..10,
        Look.COOL, layout = Layout.HALVES,
        lines = listOf(Line(R.string.w_apart, During.Whole, Words("", Face.KATIBEH, Ink.TAG, 0xFF22324A.toInt(), size = 0.12f, y = 0.5f, entry = Entry.FADE))),
    ),
    Template(
        "BRIDE", R.string.t_bride, R.string.t_bride_about, Kind.LOVE,
        listOf(Slot(2_800, Cut.BLUR, Motion.RISE, effect = Effect.DREAM), Slot(2_800, Cut.DISSOLVE, Motion.DOLLY, effect = Effect.DREAM)), 3..12,
        Look.PASTEL, sparks = Sparks.BUTTERFLIES, tint = 0xFFFFFFFF.toInt(),
        lines = listOf(Line(R.string.w_bride, During.Start(4_500), Words("", Face.KATIBEH, size = 0.17f, y = 0.76f, entry = Entry.FADE))),
    ),
    Template(
        "GOLD_RINGS", R.string.t_gold_rings, R.string.t_gold_rings_about, Kind.LOVE, listOf(Slot(2_600, Cut.FLARE, Motion.ZOOM_IN), Slot(2_600, Cut.COVER, Motion.DOLLY)), 4..16,
        Look.GOLD, frame = Frame.GOLD, sparks = Sparks.BOKEH,
        lines = listOf(Line(R.string.w_gold_rings, During.Start(5_000), Words("", Face.MESSIRI, Ink.GOLD, size = 0.11f, y = 0.76f, entry = Entry.WIPE))),
    ),
    Template(
        "OUR_STORY", R.string.t_our_story, R.string.t_our_story_about, Kind.LOVE,
        listOf(Slot(2_600, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(2_600, Cut.PUSH, Motion.ZOOM_OUT)), 5..10,
        Look.FADED, frame = Frame.STORY,
        lines = listOf(Line(R.string.w_our_story, During.Each(lines = true), Words("", Face.REEM, Ink.TAG, size = 0.075f, y = 0.78f, entry = Entry.SLIDE))),
    ),
    Template(
        "ROSES", R.string.t_roses, R.string.t_roses_about, Kind.LOVE, listOf(Slot(2_200, Cut.INK, Motion.ZOOM_IN), Slot(2_200, Cut.HEART, Motion.FLOAT)), 3..12,
        Look.MOODY, sparks = Sparks.PETALS,
        lines = listOf(Line(R.string.w_roses, During.Whole, Words("", Face.LEMONADA, Ink.SUNSET, 0xFFFF8AA5.toInt(), size = 0.17f, y = 0.5f, entry = Entry.BEAT))),
    ),
)
