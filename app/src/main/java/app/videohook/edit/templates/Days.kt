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

internal fun days(): List<Template> = listOf(
    Template(
        "MY_DAY", R.string.t_my_day, R.string.t_my_day_about, Kind.DAYS, listOf(Slot(2_000, Cut.PUSH), Slot(2_000)), 4..12, Look.SOFT, 0.7f, Frame.CARD, sound = true,
        lines = listOf(Line(R.string.w_my_day, During.Whole, Words("", Face.MARHEY, size = 0.075f, y = 0.88f, entry = Entry.LINES))),
    ),
    Template(
        "MORNING", R.string.t_morning, R.string.t_morning_about, Kind.DAYS, listOf(Slot(2_400, Cut.DISSOLVE, Motion.ZOOM_IN), Slot(2_400, Cut.FLARE, Motion.FLOAT)), 3..10,
        Look.CREAM, sparks = Sparks.LIGHT,
        lines = listOf(
            Line(R.string.w_morning, During.Whole, Words("", Face.ALEXANDRIA, size = 0.2f, y = 0.24f, entry = Entry.FADE)),
            Line(R.string.w_morning_2, During.Whole, Words("", Face.TAJAWAL, size = 0.06f, y = 0.34f, entry = Entry.FADE)),
        ),
    ),
    Template(
        "NIGHT_ROUTINE", R.string.t_night_routine, R.string.t_night_routine_about, Kind.DAYS,
        listOf(Slot(2_400, Cut.DISSOLVE, Motion.FLOAT), Slot(2_400, Cut.BLUR, Motion.ZOOM_IN)), 3..10,
        Look.GOLD, frame = Frame.LIGHTS, sparks = Sparks.BOKEH,
        lines = listOf(Line(R.string.w_night_routine, During.Start(4_500), Words("", Face.MESSIRI, size = 0.12f, y = 0.76f, entry = Entry.FADE))),
    ),
    Template(
        "WEEK", R.string.t_week, R.string.t_week_about, Kind.DAYS, listOf(Slot(1_500, Cut.COVER, Motion.ZOOM_IN), Slot(1_500, Cut.LIFT, Motion.ZOOM_OUT)), 7..7,
        Look.WARM,
        lines = listOf(Line(R.string.w_week, During.Each(lines = true), Words("", Face.ALEXANDRIA, Ink.TAG, size = 0.085f, y = 0.8f, entry = Entry.SLIDE))),
    ),
    Template(
        "STUDY", R.string.t_study, R.string.t_study_about, Kind.DAYS, listOf(Slot(2_200, Cut.PAGE, Motion.ZOOM_IN), Slot(2_200, Cut.PAGE, Motion.PAN)), 3..10,
        Look.CREAM, 0.7f, frame = Frame.NOTEBOOK,
        lines = listOf(Line(R.string.w_study, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFF2E4C7E.toInt(), size = 0.07f, y = 0.8f, entry = Entry.TYPE))),
    ),
    Template(
        "WORK_DAY", R.string.t_work_day, R.string.t_work_day_about, Kind.DAYS, listOf(Slot(2_000, Cut.PUSH, Motion.ZOOM_IN), Slot(2_000, Cut.COVER, Motion.PAN)), 4..8,
        Look.COOL, frame = Frame.LINE,
        lines = listOf(Line(R.string.w_work_day, During.Each(lines = true), Words("", Face.TAJAWAL, Ink.BOX, size = 0.085f, y = 0.8f, entry = Entry.WIPE))),
    ),
    Template(
        "ROOM_TOUR", R.string.t_room_tour, R.string.t_room_tour_about, Kind.DAYS, listOf(Slot(2_200, Cut.DOORS, Motion.PAN), Slot(2_200, Cut.DOORS, Motion.LEFT)), 3..10,
        Look.CREAM,
        lines = listOf(Line(R.string.w_room_tour, During.Start(3_500), Words("", Face.MARHEY, Ink.MARKER, 0xFFF6DCE0.toInt(), size = 0.12f, y = 0.78f, entry = Entry.STAMP))),
    ),
    Template(
        "PHONE_DIARY", R.string.t_phone_diary, R.string.t_phone_diary_about, Kind.DAYS, listOf(Slot(2_000, Cut.LIFT), Slot(2_000, Cut.LIFT)), 2..10,
        Look.NONE, frame = Frame.PHONE,
        lines = listOf(Line(R.string.w_phone_diary, During.Whole, Words("", Face.ALEXANDRIA, Ink.PLAIN, 0xFF22383A.toInt(), size = 0.065f, y = 0.935f, entry = Entry.FADE))),
    ),
    Template(
        "FRIENDS", R.string.t_friends, R.string.t_friends_about, Kind.DAYS, listOf(Slot(1_400), Slot(1_400)), 4..12,
        Look.VIVID, layout = Layout.PILE, sparks = Sparks.CONFETTI,
        lines = listOf(Line(R.string.w_friends, During.Whole, Words("", Face.LEMONADA, size = 0.11f, y = 0.9f, entry = Entry.POP))),
    ),
    Template(
        "GAMING", R.string.t_gaming, R.string.t_gaming_about, Kind.DAYS, listOf(Slot(1_300, Cut.GLITCH, Motion.PUNCH), Slot(1_300, Cut.PIXELS, Motion.SHAKE)), 3..14,
        Look.CYBER, frame = Frame.GAME,
        lines = listOf(
            Line(R.string.w_gaming, During.Start(3_000), Words("", Face.ALEXANDRIA, Ink.GLOW, 0xFF6BE38A.toInt(), size = 0.15f, y = 0.5f, entry = Entry.STAMP)),
            Line(R.string.w_gaming_2, During.End(2_600), Words("", Face.ALEXANDRIA, Ink.GLOW, 0xFFFFD479.toInt(), size = 0.14f, y = 0.5f, entry = Entry.BEAT)),
        ),
    ),
    Template(
        "READING", R.string.t_reading, R.string.t_reading_about, Kind.DAYS, listOf(Slot(3_000, Cut.PAGE, Motion.ZOOM_IN), Slot(3_000, Cut.PAGE, Motion.FLOAT)), 2..8,
        Look.SEPIA, 0.6f, frame = Frame.PAPER,
        lines = listOf(Line(R.string.w_reading, During.Whole, Words("", Face.AMIRI, Ink.PLAIN, 0xFF4B3627.toInt(), size = 0.085f, y = 0.84f, entry = Entry.WORDS))),
    ),
    Template(
        "GARDEN", R.string.t_garden, R.string.t_garden_about, Kind.DAYS, listOf(Slot(2_200, Cut.CIRCLE, Motion.SWING), Slot(2_200, Cut.DISSOLVE, Motion.RISE)), 3..12,
        Look.FOREST, 0.7f, frame = Frame.LEAVES, tint = 0xFF7FA35B.toInt(), sparks = Sparks.BUTTERFLIES,
    ),
    Template(
        "MOOD", R.string.t_mood, R.string.t_mood_about, Kind.DAYS, listOf(Slot(2_200, Cut.SWIRL, Motion.FLOAT), Slot(2_200, Cut.DISSOLVE, Motion.SWING)), 2..10,
        Look.PASTEL, frame = Frame.WAVES, tint = 0xFFD9C8F0.toInt(),
        lines = listOf(Line(R.string.w_mood, During.Whole, Words("", Face.KATIBEH, size = 0.14f, y = 0.72f, entry = Entry.FADE))),
    ),
    Template(
        "DAY_POST", R.string.t_day_post, R.string.t_day_post_about, Kind.DAYS, listOf(Slot(2_200, Cut.PUSH), Slot(2_200, Cut.PUSH)), 1..10,
        Look.SOFT, frame = Frame.POST, sparks = Sparks.HEARTS,
        lines = listOf(Line(R.string.w_day_post, During.Whole, Words("", Face.TAJAWAL, Ink.PLAIN, 0xFF22282B.toInt(), size = 0.055f, y = 0.835f, entry = Entry.TYPE))),
    ),
    Template(
        "MINI_VLOG", R.string.t_mini_vlog, R.string.t_mini_vlog_about, Kind.DAYS,
        listOf(Slot(1_200, Cut.WHIP, Motion.HANDHELD), Slot(1_200, motion = Motion.ZOOM_IN), Slot(1_200, Cut.LIFT, Motion.HANDHELD)), 5..14,
        Look.WARM, frame = Frame.STORY, sound = true,
        lines = listOf(Line(R.string.w_mini_vlog, During.Start(3_000), Words("", Face.LEMONADA, Ink.OUTLINE, size = 0.09f, y = 0.2f, entry = Entry.POP))),
    ),
)
