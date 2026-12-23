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

internal fun words(): List<Template> = listOf(
    Template(
        "QUOTE", R.string.t_quote, R.string.t_quote_about, Kind.WORDS, listOf(Slot(6_000, Cut.DISSOLVE, Motion.ZOOM_IN)), 1..4, Look.FADED, frame = Frame.LINE,
        lines = listOf(Line(R.string.w_quote, During.Whole, Words("", Face.AMIRI, Ink.BOX, size = 0.085f, entry = Entry.WORDS))),
    ),
    Template(
        "LYRICS", R.string.t_lyrics, R.string.t_lyrics_about, Kind.WORDS, listOf(Slot(4_000, Cut.DISSOLVE, Motion.FLOAT), Slot(4_000, Cut.DISSOLVE, Motion.ZOOM_IN)), 1..8, Look.NIGHT, 0.8f, sparks = Sparks.BOKEH,
        lines = listOf(Line(R.string.w_lyrics, During.Whole, Words("", Face.REEM, Ink.GLOW, 0xFFF3B9C9.toInt(), 0.1f, entry = Entry.LINES))),
    ),
    Template(
        "STATUS", R.string.t_status, R.string.t_status_about, Kind.WORDS, listOf(Slot(5_000, Cut.DISSOLVE, Motion.ZOOM_IN)), 1..5, Look.GOLD, 0.7f, Frame.CARD,
        lines = listOf(Line(R.string.w_status, During.Whole, Words("", Face.TAJAWAL, size = 0.07f, y = 0.86f, entry = Entry.LINES))),
    ),
    Template(
        "TOP", R.string.t_top, R.string.t_top_about, Kind.WORDS, listOf(Slot(2_600, Cut.ZOOM, Motion.PUNCH)), 3..10, Look.VIVID, 0.8f, sound = true,
        lines = listOf(
            Line(R.string.w_top_number, During.Each(down = true), Words("", Face.LALEZAR, Ink.OUTLINE, 0xFFF7C548.toInt(), 0.3f, y = 0.26f, entry = Entry.POP)),
            Line(R.string.w_top, During.Each(down = true), Words("", Face.TAJAWAL, Ink.BOX, size = 0.07f, y = 0.78f, entry = Entry.RISE)),
        ),
    ),
    Template(
        "POEM", R.string.t_poem, R.string.t_poem_about, Kind.WORDS, listOf(Slot(5_000, Cut.DISSOLVE, Motion.DOLLY), Slot(4_000, Cut.DISSOLVE, Motion.FLOAT)), 1..4,
        Look.FADED, frame = Frame.LINE,
        lines = listOf(Line(R.string.w_poem, During.Whole, Words("", Face.AMIRI, Ink.PLAIN, 0xFFF7F0DC.toInt(), size = 0.1f, y = 0.5f, entry = Entry.LINES))),
    ),
    Template(
        "TYPEWRITER", R.string.t_typewriter, R.string.t_typewriter_about, Kind.WORDS,
        listOf(Slot(3_600, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(3_600, Cut.PAGE, Motion.ZOOM_IN)), 1..6,
        Look.SEPIA, 0.6f, frame = Frame.PAPER,
        lines = listOf(Line(R.string.w_typewriter, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFF33291F.toInt(), size = 0.075f, y = 0.84f, entry = Entry.TYPE))),
    ),
    Template(
        "MARKER", R.string.t_marker, R.string.t_marker_about, Kind.WORDS, listOf(Slot(2_200, Cut.COVER, Motion.ZOOM_IN), Slot(2_200, Cut.WIPE, Motion.PAN)), 2..8,
        Look.CREAM,
        lines = listOf(Line(R.string.w_marker, During.Each(lines = true), Words("", Face.LALEZAR, Ink.MARKER, 0xFFF7E04A.toInt(), size = 0.12f, y = 0.5f, entry = Entry.WIPE))),
    ),
    Template(
        "CHAT", R.string.t_chat, R.string.t_chat_about, Kind.WORDS, listOf(Slot(6_500, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(3_000, Cut.DISSOLVE)), 1..4,
        Look.COOL,
        lines = listOf(
            Line(R.string.w_chat, During.At(300, 6_500), Words("", Face.TAJAWAL, Ink.BUBBLE, size = 0.065f, x = 0.4f, y = 0.3f, entry = Entry.POP)),
            Line(R.string.w_chat_2, During.At(1_700, 6_500), Words("", Face.TAJAWAL, Ink.BUBBLE, 0xFF3F9BFF.toInt(), size = 0.065f, x = 0.62f, y = 0.42f, entry = Entry.POP)),
            Line(R.string.w_chat_3, During.At(3_200, 6_500), Words("", Face.TAJAWAL, Ink.BUBBLE, size = 0.065f, x = 0.4f, y = 0.54f, entry = Entry.POP)),
        ),
    ),
    Template(
        "BREAKING", R.string.t_breaking, R.string.t_breaking_about, Kind.WORDS, listOf(Slot(3_000, Cut.PUSH, Motion.ZOOM_IN), Slot(3_000, Cut.SLANT, Motion.PAN)), 1..6,
        Look.COOL, 0.6f, frame = Frame.NEWS,
        lines = listOf(
            Line(R.string.w_breaking, During.Whole, Words("", Face.ALEXANDRIA, size = 0.085f, y = 0.77f, entry = Entry.FLICKER)),
            Line(R.string.w_breaking_2, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFF1A2427.toInt(), size = 0.045f, y = 0.842f, entry = Entry.SLIDE)),
        ),
    ),
    Template(
        "DID_YOU_KNOW", R.string.t_did_you_know, R.string.t_did_you_know_about, Kind.WORDS,
        listOf(Slot(3_000, Cut.COVER, Motion.ZOOM_IN), Slot(3_000, Cut.COVER, Motion.PAN)), 1..5,
        Look.VIVID, frame = Frame.HALF, tint = 0xFF3F6FB5.toInt(),
        lines = listOf(
            Line(R.string.w_did_you_know, During.Whole, Words("", Face.LALEZAR, Ink.PLAIN, 0xFFF7E04A.toInt(), size = 0.12f, y = 0.755f, entry = Entry.POP)),
            Line(R.string.w_did_you_know_2, During.Whole, Words("", Face.TAJAWAL, size = 0.06f, y = 0.87f, entry = Entry.WORDS)),
        ),
    ),
    Template(
        "TIPS", R.string.t_tips, R.string.t_tips_about, Kind.WORDS, listOf(Slot(2_600, Cut.LIFT, Motion.ZOOM_IN), Slot(2_600, Cut.LIFT, Motion.PAN)), 3..8,
        Look.CREAM,
        lines = listOf(
            Line(R.string.w_tips, During.Each(), Words("", Face.ALEXANDRIA, Ink.TAG, 0xFF12403C.toInt(), size = 0.1f, y = 0.2f, entry = Entry.DROP)),
            Line(R.string.w_tips_2, During.Each(lines = true), Words("", Face.TAJAWAL, Ink.TAG, size = 0.075f, y = 0.78f, entry = Entry.WIPE)),
        ),
    ),
    Template(
        "QUESTION", R.string.t_question, R.string.t_question_about, Kind.WORDS,
        listOf(Slot(3_000, motion = Motion.ZOOM_IN, effect = Effect.FOCUS), Slot(3_000, Cut.FLIP, Motion.PUNCH)), 1..4,
        Look.MOODY,
        lines = listOf(
            Line(R.string.w_question, During.Start(2_800), Words("", Face.LEMONADA, size = 0.13f, y = 0.4f, entry = Entry.TYPE)),
            Line(R.string.w_question_2, During.At(3_000, 6_000), Words("", Face.ALEXANDRIA, Ink.SHADOW, 0xFFF7C548.toInt(), size = 0.15f, y = 0.6f, entry = Entry.STAMP)),
        ),
    ),
    Template(
        "NEON_SIGN", R.string.t_neon_sign, R.string.t_neon_sign_about, Kind.WORDS,
        listOf(Slot(3_000, Cut.GLITCH, Motion.DOLLY), Slot(3_000, Cut.DISSOLVE, Motion.ZOOM_IN)), 1..6,
        Look.NIGHT, frame = Frame.NEON, tint = 0xFFFF4D8D.toInt(),
        lines = listOf(Line(R.string.w_neon_sign, During.Whole, Words("", Face.LEMONADA, Ink.GLOW, 0xFFFF8AC2.toInt(), size = 0.16f, y = 0.5f, entry = Entry.FLICKER))),
    ),
    Template(
        "LETTER", R.string.t_letter, R.string.t_letter_about, Kind.WORDS, listOf(Slot(4_200, Cut.PAGE, Motion.FLOAT), Slot(4_200, Cut.PAGE, Motion.ZOOM_IN)), 1..5,
        Look.CREAM, frame = Frame.PAPER, sparks = Sparks.FEATHERS,
        lines = listOf(Line(R.string.w_letter, During.Whole, Words("", Face.RUQAA, Ink.PLAIN, 0xFF3A3226.toInt(), size = 0.08f, y = 0.83f, entry = Entry.LINES))),
    ),
    Template(
        "MOTIVATION", R.string.t_motivation, R.string.t_motivation_about, Kind.WORDS,
        listOf(Slot(1_200, Cut.FLASH, Motion.PUNCH), Slot(1_200, Cut.SHUTTER, Motion.SHAKE), Slot(1_200, Cut.BURN, Motion.PUNCH)), 3..10,
        Look.BLEACH, sparks = Sparks.EMBERS, onBeat = true,
        lines = listOf(Line(R.string.w_motivation, During.Each(lines = true), Words("", Face.RAKKAS, size = 0.2f, y = 0.5f, entry = Entry.STAMP))),
    ),
    Template(
        "BIG_WORDS", R.string.t_big_words, R.string.t_big_words_about, Kind.WORDS, listOf(Slot(1_300, Cut.SLICES, Motion.ZOOM_IN), Slot(1_300, Cut.PUSH, Motion.ZOOM_OUT)), 3..8,
        Look.VIVID,
        lines = listOf(Line(R.string.w_big_words, During.Each(lines = true), Words("", Face.ALEXANDRIA, Ink.HOLLOW, size = 0.24f, y = 0.5f, entry = Entry.DROP))),
    ),
    Template(
        "KARAOKE", R.string.t_karaoke, R.string.t_karaoke_about, Kind.WORDS, listOf(Slot(4_000, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(4_000, Cut.BLUR, Motion.FLOAT)), 1..6,
        Look.CYBER, sparks = Sparks.BARS, tint = 0xFFFF7AC8.toInt(),
        lines = listOf(Line(R.string.w_karaoke, During.Whole, Words("", Face.LEMONADA, Ink.OUTLINE, 0xFFFFE27A.toInt(), size = 0.09f, y = 0.5f, entry = Entry.LINES))),
    ),
    Template(
        "THANKS", R.string.t_thanks, R.string.t_thanks_about, Kind.WORDS, listOf(Slot(3_000, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(3_000, Cut.DISSOLVE, Motion.FLOAT)), 1..6,
        Look.PASTEL, frame = Frame.FLOWERS, tint = 0xFF9DB8E8.toInt(),
        lines = listOf(Line(R.string.w_thanks, During.Whole, Words("", Face.RUQAA, size = 0.2f, y = 0.5f, entry = Entry.WIPE))),
    ),
)
