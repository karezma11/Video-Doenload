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

internal fun occasions(): List<Template> = listOf(
    Template(
        "BIRTHDAY", R.string.t_birthday, R.string.t_birthday_about, Kind.OCCASIONS, listOf(Slot(1_500, Cut.ZOOM, Motion.PULSE), Slot(1_500, Cut.CIRCLE, Motion.ZOOM_IN), Slot(1_500, Cut.SPIN, Motion.PUNCH)),
        4..14, Look.WARM, sparks = Sparks.CONFETTI, onBeat = true,
        lines = listOf(
            Line(R.string.w_birthday, During.Start(4_000), Words("", Face.MARHEY, Ink.OUTLINE, 0xFFFFD166.toInt(), 0.13f, y = 0.28f, entry = Entry.POP)),
            Line(R.string.w_birthday_end, During.End(3_000), Words("", Face.MARHEY, Ink.OUTLINE, size = 0.1f, y = 0.76f, entry = Entry.RISE)),
        ),
    ),
    Template(
        "GRADUATION", R.string.t_graduation, R.string.t_graduation_about, Kind.OCCASIONS, listOf(Slot(1_800, Cut.FLASH, Motion.PUNCH), Slot(1_800, Cut.DISSOLVE, Motion.ZOOM_IN)),
        4..14, Look.COOL, 0.7f, sparks = Sparks.CONFETTI,
        lines = listOf(
            Line(R.string.w_graduation, During.Start(4_000), Words("", Face.TAJAWAL, Ink.TAG, 0xFF1D3557.toInt(), 0.09f, y = 0.27f, entry = Entry.SLIDE)),
            Line(R.string.w_graduation_end, During.End(3_000), Words("", Face.TAJAWAL, Ink.TAG, 0xFFE9B44C.toInt(), 0.075f, y = 0.78f, entry = Entry.POP)),
        ),
    ),
    Template(
        "NEW_YEAR", R.string.t_new_year, R.string.t_new_year_about, Kind.OCCASIONS, listOf(Slot(1_500, Cut.FLASH, Motion.PUNCH), Slot(1_500, Cut.ZOOM, Motion.ZOOM_IN)),
        5..14, Look.NIGHT, sparks = Sparks.GLITTER, onBeat = true,
        lines = listOf(Line(R.string.w_new_year, During.End(4_000), Words("", Face.LALEZAR, Ink.GLOW, 0xFFFFD98A.toInt(), 0.16f, y = 0.45f, entry = Entry.POP))),
    ),
    Template(
        "WINTER", R.string.t_winter, R.string.t_winter_about, Kind.OCCASIONS, listOf(Slot(2_800, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(2_800, Cut.DISSOLVE, Motion.PAN)),
        3..10, Look.COOL, sparks = Sparks.SNOW,
        lines = listOf(Line(R.string.w_winter, During.Start(4_000), Words("", Face.REEM, size = 0.12f, y = 0.32f, entry = Entry.FADE))),
    ),
    Template(
        "COUNT_TO_YEAR", R.string.t_count_to_year, R.string.t_count_to_year_about, Kind.OCCASIONS,
        listOf(Slot(1_000, Cut.FLASH, Motion.PUNCH), Slot(1_000, Cut.ZOOM, Motion.PUNCH)), 5..10,
        Look.NIGHT, sparks = Sparks.FIREWORKS,
        lines = listOf(
            Line(R.string.w_count_to_year, During.Each(down = true), Words("", Face.ALEXANDRIA, Ink.GLOW, 0xFFFFD479.toInt(), size = 0.42f, y = 0.45f, entry = Entry.BEAT)),
            Line(R.string.w_count_to_year_2, During.End(1_000), Words("", Face.ALEXANDRIA, Ink.GOLD, size = 0.12f, y = 0.72f, entry = Entry.POP)),
        ),
    ),
    Template(
        "YEAR_REVIEW", R.string.t_year_review, R.string.t_year_review_about, Kind.OCCASIONS,
        listOf(Slot(1_300, Cut.WHIP, Motion.ZOOM_IN), Slot(1_300, Cut.COVER, Motion.ZOOM_OUT)), 12..12,
        Look.WARM, frame = Frame.CALENDAR,
        lines = listOf(Line(R.string.w_year_review, During.Each(lines = true), Words("", Face.ALEXANDRIA, Ink.PLAIN, 0xFFC8443C.toInt(), size = 0.1f, y = 0.67f, entry = Entry.DROP))),
    ),
    Template(
        "FIREWORKS", R.string.t_fireworks, R.string.t_fireworks_about, Kind.OCCASIONS,
        listOf(Slot(1_800, Cut.FLARE, Motion.RISE), Slot(1_800, Cut.FLASH, Motion.ZOOM_IN)), 3..12,
        Look.NIGHT, sparks = Sparks.FIREWORKS,
        lines = listOf(Line(R.string.w_fireworks, During.Whole, Words("", Face.MESSIRI, Ink.GOLD, size = 0.13f, y = 0.8f, entry = Entry.POP))),
    ),
    Template(
        "BALLOON_PARTY", R.string.t_balloon_party, R.string.t_balloon_party_about, Kind.OCCASIONS,
        listOf(Slot(1_800, Cut.LIFT, Motion.SWING), Slot(1_800, Cut.CIRCLE, Motion.ZOOM_IN)), 3..12,
        Look.VIVID, frame = Frame.BALLOONS, sparks = Sparks.CONFETTI,
        lines = listOf(Line(R.string.w_balloon_party, During.Start(4_500), Words("", Face.LEMONADA, Ink.SHADOW, 0xFFF7C548.toInt(), size = 0.115f, y = 0.74f, entry = Entry.DROP))),
    ),
    Template(
        "GOLDEN_BIRTHDAY", R.string.t_golden_birthday, R.string.t_golden_birthday_about, Kind.OCCASIONS,
        listOf(Slot(2_200, Cut.FLARE, Motion.ZOOM_IN), Slot(2_200, Cut.DISSOLVE, Motion.DOLLY)), 3..10,
        Look.MOODY, frame = Frame.GOLD, sparks = Sparks.GLITTER,
        lines = listOf(Line(R.string.w_golden_birthday, During.Whole, Words("", Face.RUQAA, Ink.GOLD, size = 0.125f, y = 0.87f, entry = Entry.WIPE))),
    ),
    Template(
        "YEARS_OLD", R.string.t_years_old, R.string.t_years_old_about, Kind.OCCASIONS,
        listOf(Slot(1_300, Cut.LIFT, Motion.ZOOM_IN), Slot(1_300, Cut.LIFT, Motion.ZOOM_OUT)), 5..20,
        Look.WARM, frame = Frame.HALF, tint = 0xFFF6DCE0.toInt(),
        lines = listOf(Line(R.string.w_years_old, During.Each(), Words("", Face.LALEZAR, Ink.PLAIN, 0xFFC8506A.toInt(), size = 0.24f, y = 0.82f, entry = Entry.DROP))),
    ),
    Template(
        "MOTHER", R.string.t_mother, R.string.t_mother_about, Kind.OCCASIONS, listOf(Slot(2_800, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(2_800, Cut.HEART, Motion.FLOAT)), 3..12,
        Look.ROSE, frame = Frame.FLOWERS, sparks = Sparks.PETALS,
        lines = listOf(Line(R.string.w_mother, During.Whole, Words("", Face.RUQAA, Ink.OUTLINE, 0xFFB5425F.toInt(), size = 0.115f, x = 0.36f, y = 0.8f, entry = Entry.WORDS))),
    ),
    Template(
        "FATHER", R.string.t_father, R.string.t_father_about, Kind.OCCASIONS, listOf(Slot(2_800, Cut.DISSOLVE, Motion.DOLLY), Slot(2_800, Cut.COVER, Motion.ZOOM_IN)), 3..12,
        Look.CINEMA, frame = Frame.LINE,
        lines = listOf(Line(R.string.w_father, During.Whole, Words("", Face.AMIRI, Ink.UNDERLINE, 0xFFE9C98A.toInt(), size = 0.11f, y = 0.77f, entry = Entry.WIPE))),
    ),
    Template(
        "SPRING", R.string.t_spring, R.string.t_spring_about, Kind.OCCASIONS, listOf(Slot(2_200, Cut.DISSOLVE, Motion.SWING), Slot(2_200, Cut.CIRCLE, Motion.RISE)), 3..12,
        Look.PASTEL, sparks = Sparks.BUTTERFLIES,
        lines = listOf(Line(R.string.w_spring, During.Start(4_500), Words("", Face.MARHEY, size = 0.15f, y = 0.24f, entry = Entry.SWING))),
    ),
    Template(
        "SUMMER", R.string.t_summer, R.string.t_summer_about, Kind.OCCASIONS, listOf(Slot(1_400, Cut.SLICES, Motion.PUNCH), Slot(1_400, Cut.LIFT, Motion.ZOOM_IN)), 4..14,
        Look.VIVID, sparks = Sparks.LIGHT,
        lines = listOf(Line(R.string.w_summer, During.Whole, Words("", Face.LEMONADA, Ink.SUNSET, 0xFFFFE27A.toInt(), size = 0.16f, y = 0.24f, entry = Entry.DROP))),
    ),
    Template(
        "AUTUMN", R.string.t_autumn, R.string.t_autumn_about, Kind.OCCASIONS, listOf(Slot(2_600, Cut.DISSOLVE, Motion.SINK), Slot(2_600, Cut.TEAR, Motion.FLOAT)), 3..12,
        Look.AUTUMN, sparks = Sparks.LEAVES,
        lines = listOf(Line(R.string.w_autumn, During.Start(4_500), Words("", Face.KATIBEH, Ink.PLAIN, 0xFFFFF1D8.toInt(), size = 0.15f, y = 0.3f, entry = Entry.FADE))),
    ),
    Template(
        "NATIONAL_DAY", R.string.t_national_day, R.string.t_national_day_about, Kind.OCCASIONS,
        listOf(Slot(2_000, Cut.SLANT, Motion.ZOOM_IN), Slot(2_000, Cut.FLASH, Motion.DOLLY)), 3..12,
        Look.VIVID, frame = Frame.GEOMETRY, sparks = Sparks.FIREWORKS,
        lines = listOf(Line(R.string.w_national_day, During.Whole, Words("", Face.RAKKAS, size = 0.115f, y = 0.75f, entry = Entry.STAMP))),
    ),
    Template(
        "CERTIFICATE", R.string.t_certificate, R.string.t_certificate_about, Kind.OCCASIONS,
        listOf(Slot(3_600, Cut.PAGE, Motion.ZOOM_IN), Slot(3_600, Cut.PAGE, Motion.FLOAT)), 1..6,
        Look.WARM, 0.6f, frame = Frame.DIPLOMA, sparks = Sparks.CONFETTI,
        lines = listOf(
            Line(R.string.w_certificate, During.Whole, Words("", Face.KATIBEH, Ink.PLAIN, 0xFF7A5A1E.toInt(), size = 0.13f, y = 0.12f, entry = Entry.FADE)),
            Line(R.string.w_certificate_2, During.Whole, Words("", Face.AMIRI, Ink.PLAIN, 0xFF3A3226.toInt(), size = 0.085f, y = 0.7f, entry = Entry.WORDS)),
        ),
    ),
    Template(
        "INVITATION", R.string.t_invitation, R.string.t_invitation_about, Kind.OCCASIONS,
        listOf(Slot(3_600, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(3_600, Cut.DISSOLVE, Motion.FLOAT)), 1..5,
        Look.CREAM, frame = Frame.HALF, tint = 0xFF12403C.toInt(),
        lines = listOf(
            Line(R.string.w_invitation, During.Whole, Words("", Face.RUQAA, Ink.GOLD, size = 0.12f, y = 0.775f, entry = Entry.FADE)),
            Line(R.string.w_invitation_2, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFFE9DFC8.toInt(), size = 0.05f, y = 0.875f, entry = Entry.RISE)),
        ),
    ),
    Template(
        "FAREWELL", R.string.t_farewell, R.string.t_farewell_about, Kind.OCCASIONS,
        listOf(Slot(2_600, Cut.DISSOLVE, Motion.ZOOM_OUT), Slot(2_600, Cut.INK, Motion.FLOAT)), 4..14,
        Look.FADED, sparks = Sparks.FEATHERS,
        lines = listOf(Line(R.string.w_farewell, During.End(4_000), Words("", Face.AMIRI, size = 0.11f, y = 0.5f, entry = Entry.WORDS))),
    ),
)
