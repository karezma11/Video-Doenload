package app.videohook.ui

import app.videohook.R
import app.videohook.edit.Cut
import app.videohook.edit.Effect
import app.videohook.edit.Entry
import app.videohook.edit.Fill
import app.videohook.edit.Frame
import app.videohook.edit.Ink
import app.videohook.edit.Layout
import app.videohook.edit.Look
import app.videohook.edit.Motion
import app.videohook.edit.Pace
import app.videohook.edit.Shape
import app.videohook.edit.Sparks

internal val Pace.title get() = listOf(R.string.pace_even, R.string.pace_wave, R.string.pace_land, R.string.pace_launch)[ordinal]
internal val Shape.title get() = listOf(R.string.shape_tall, R.string.shape_portrait, R.string.shape_square, R.string.shape_wide)[ordinal]
internal val Fill.title get() = listOf(R.string.fill_crop, R.string.fill_blur)[ordinal]
internal val Motion.title
    get() = listOf(
        R.string.motion_none, R.string.motion_zoom_in, R.string.motion_zoom_out, R.string.motion_pan, R.string.motion_rise, R.string.motion_punch,
        R.string.motion_pulse, R.string.motion_shake, R.string.motion_float, R.string.motion_left, R.string.motion_sink, R.string.motion_drop,
        R.string.motion_spin_in, R.string.motion_heartbeat, R.string.motion_steps, R.string.motion_swing, R.string.motion_lean, R.string.motion_tip,
        R.string.motion_jitter, R.string.motion_handheld, R.string.motion_dolly,
    )[ordinal]
internal val Cut.title
    get() = listOf(
        R.string.cut_none, R.string.cut_dissolve, R.string.cut_black, R.string.cut_flash, R.string.cut_push, R.string.cut_whip, R.string.cut_zoom, R.string.cut_spin,
        R.string.cut_glitch, R.string.cut_wipe, R.string.cut_circle, R.string.cut_lift, R.string.cut_drop, R.string.cut_cover, R.string.cut_doors,
        R.string.cut_blinds, R.string.cut_slices, R.string.cut_tiles, R.string.cut_pixels, R.string.cut_ripple, R.string.cut_ink, R.string.cut_burn,
        R.string.cut_heart, R.string.cut_clock, R.string.cut_slant, R.string.cut_cube, R.string.cut_flip, R.string.cut_blur, R.string.cut_swirl, R.string.cut_tear,
        R.string.cut_flare, R.string.cut_strobe, R.string.cut_fisheye, R.string.cut_shutter, R.string.cut_page,
    )[ordinal]
internal val Effect.title
    get() = listOf(
        R.string.effect_none, R.string.effect_split, R.string.effect_mirror, R.string.effect_triple, R.string.effect_quad, R.string.effect_fisheye,
        R.string.effect_kaleido, R.string.effect_wave, R.string.effect_pixels, R.string.effect_edges, R.string.effect_sketch, R.string.effect_comic,
        R.string.effect_bloom, R.string.effect_rush, R.string.effect_reveal, R.string.effect_focus, R.string.effect_sweep, R.string.effect_rain,
        R.string.effect_strobe, R.string.effect_tilt, R.string.effect_dream, R.string.effect_splash, R.string.effect_negative, R.string.effect_prism,
        R.string.effect_duotone, R.string.effect_spotlight, R.string.effect_scan, R.string.effect_old_film, R.string.effect_echo,
    )[ordinal]
internal val Look.title
    get() = listOf(
        R.string.look_none, R.string.look_warm, R.string.look_cool, R.string.look_cinema, R.string.look_vivid, R.string.look_soft, R.string.look_gold,
        R.string.look_night, R.string.look_faded, R.string.look_vintage, R.string.look_mono, R.string.look_noir, R.string.look_tape, R.string.look_rose,
        R.string.look_pastel, R.string.look_forest, R.string.look_ocean, R.string.look_sepia, R.string.look_moody, R.string.look_cyber, R.string.look_cream,
        R.string.look_bleach, R.string.look_autumn, R.string.look_silver,
    )[ordinal]
internal val Frame.title
    get() = listOf(
        R.string.frame_none, R.string.frame_bars, R.string.frame_line, R.string.frame_card, R.string.frame_polaroid, R.string.frame_film, R.string.frame_finder,
        R.string.frame_paper, R.string.frame_arch, R.string.frame_lanterns, R.string.frame_half, R.string.frame_band, R.string.frame_side, R.string.frame_phone,
        R.string.frame_player, R.string.frame_post, R.string.frame_news, R.string.frame_ticket, R.string.frame_stamp, R.string.frame_gold, R.string.frame_flowers,
        R.string.frame_leaves, R.string.frame_balloons, R.string.frame_lights, R.string.frame_skyline, R.string.frame_heart, R.string.frame_round, R.string.frame_tv,
        R.string.frame_notebook, R.string.frame_newspaper, R.string.frame_comic, R.string.frame_neon, R.string.frame_doodles, R.string.frame_torn,
        R.string.frame_corners, R.string.frame_window, R.string.frame_game, R.string.frame_calendar, R.string.frame_chalk, R.string.frame_brush,
        R.string.frame_story, R.string.frame_geometry, R.string.frame_waves, R.string.frame_cloud, R.string.frame_magazine, R.string.frame_diploma,
        R.string.frame_nursery, R.string.frame_candles,
    )[ordinal]
internal val Sparks.title
    get() = listOf(
        R.string.sparks_none, R.string.sparks_glitter, R.string.sparks_confetti, R.string.sparks_hearts, R.string.sparks_petals, R.string.sparks_snow,
        R.string.sparks_bokeh, R.string.sparks_light, R.string.sparks_rain, R.string.sparks_bubbles, R.string.sparks_leaves, R.string.sparks_fireworks,
        R.string.sparks_embers, R.string.sparks_stars, R.string.sparks_notes, R.string.sparks_balloons, R.string.sparks_butterflies, R.string.sparks_fireflies,
        R.string.sparks_dust, R.string.sparks_crescents, R.string.sparks_daisies, R.string.sparks_smoke, R.string.sparks_streamers, R.string.sparks_speed,
        R.string.sparks_bars, R.string.sparks_crystals, R.string.sparks_glints, R.string.sparks_feathers,
    )[ordinal]
internal val Layout.title
    get() = listOf(
        R.string.layout_full, R.string.layout_pile, R.string.layout_grid, R.string.layout_halves, R.string.layout_bands, R.string.layout_columns,
        R.string.layout_fan, R.string.layout_deck, R.string.layout_carousel, R.string.layout_reel, R.string.layout_wall, R.string.layout_scrapbook,
        R.string.layout_ring,
    )[ordinal]
internal val Ink.title
    get() = listOf(
        R.string.ink_plain, R.string.ink_box, R.string.ink_tag, R.string.ink_outline, R.string.ink_glow, R.string.ink_hollow, R.string.ink_gold, R.string.ink_silver,
        R.string.ink_sunset, R.string.ink_shadow, R.string.ink_marker, R.string.ink_bubble, R.string.ink_underline, R.string.ink_glass,
    )[ordinal]
internal val Entry.title
    get() = listOf(
        R.string.entry_none, R.string.entry_fade, R.string.entry_rise, R.string.entry_pop, R.string.entry_slide, R.string.entry_words, R.string.entry_lines,
        R.string.entry_type, R.string.entry_drop, R.string.entry_stamp, R.string.entry_wipe, R.string.entry_spin, R.string.entry_swing, R.string.entry_flicker,
        R.string.entry_beat,
    )[ordinal]
