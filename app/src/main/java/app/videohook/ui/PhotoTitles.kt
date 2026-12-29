package app.videohook.ui

import app.videohook.R
import app.videohook.photo.Area
import app.videohook.photo.Backdrop
import app.videohook.photo.Channel
import app.videohook.photo.Dial
import app.videohook.photo.Erasing
import app.videohook.photo.Hue

internal val Dial.title get() = when (this) {
    Dial.EXPOSURE -> R.string.dial_exposure
    Dial.CONTRAST -> R.string.dial_contrast
    Dial.HIGHLIGHTS -> R.string.dial_highlights
    Dial.SHADOWS -> R.string.dial_shadows
    Dial.WHITES -> R.string.dial_whites
    Dial.BLACKS -> R.string.dial_blacks
    Dial.WARMTH -> R.string.dial_warmth
    Dial.TINT -> R.string.dial_tint
    Dial.SATURATION -> R.string.dial_saturation
    Dial.VIBRANCE -> R.string.dial_vibrance
    Dial.CLARITY -> R.string.dial_clarity
    Dial.SHARPNESS -> R.string.dial_sharpness
    Dial.DEHAZE -> R.string.dial_dehaze
    Dial.SMOOTH -> R.string.dial_smooth
    Dial.BLOOM -> R.string.dial_bloom
    Dial.HALATION -> R.string.dial_halation
    Dial.GRAIN -> R.string.dial_grain
    Dial.VIGNETTE -> R.string.dial_vignette
    Dial.FADE -> R.string.dial_fade
    Dial.LEAK -> R.string.dial_leak
    Dial.BLUR -> R.string.dial_blur
    Dial.SHADE, Dial.SHADE_HUE -> R.string.dial_shade
    Dial.GLOW, Dial.GLOW_HUE -> R.string.dial_glow
}

internal val Hue.title get() = listOf(
    R.string.hue_red, R.string.hue_orange, R.string.hue_yellow, R.string.hue_green, R.string.hue_aqua, R.string.hue_blue, R.string.hue_purple, R.string.hue_pink,
)[ordinal]

internal val Channel.title get() = listOf(R.string.channel_all, R.string.hue_red, R.string.hue_green, R.string.hue_blue)[ordinal]

internal val Area.Kind.title get() = listOf(R.string.part_brush, R.string.part_circle, R.string.part_slope, R.string.part_band, R.string.part_people)[ordinal]

internal val Backdrop.Kind.title get() = listOf(R.string.back_own, R.string.back_clear, R.string.back_color, R.string.back_gradient, R.string.back_picture, R.string.back_blur)[ordinal]

internal val Erasing.title get() = listOf(R.string.erase_touch, R.string.erase_brush, R.string.erase_letters, R.string.erase_spots)[ordinal]

internal val Erasing.about get() = listOf(R.string.erase_touch_about, R.string.erase_brush_about, R.string.erase_letters_about, R.string.erase_spots_about)[ordinal]
