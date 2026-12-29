package app.videohook.photo

import app.videohook.R

/** Ready-made ways for a photo to look. Each can be used in part. */
enum class Filter(val group: Group, val title: Int, val adjust: Adjust) {
    GOLD_FILM(Group.FILM, R.string.filter_gold_film, Adjust(Dial.EXPOSURE to 0.04f, Dial.CONTRAST to 0.14f, Dial.HIGHLIGHTS to -0.12f, Dial.WARMTH to 0.26f, Dial.SATURATION to 0.06f, Dial.FADE to 0.14f, Dial.GRAIN to 0.18f, Dial.GLOW to 0.22f, Dial.GLOW_HUE to 0.12f).with(Hue.YELLOW, Band(-0.15f, 0.1f, 0f)).with(Channel.BLUE, listOf(Bend(0f, 0.07f), Bend(0.5f, 0.47f), Bend(1f, 0.92f)))),
    SOFT_FILM(Group.FILM, R.string.filter_soft_film, Adjust(Dial.EXPOSURE to 0.1f, Dial.CONTRAST to -0.08f, Dial.HIGHLIGHTS to -0.2f, Dial.SHADOWS to 0.12f, Dial.WARMTH to 0.1f, Dial.SATURATION to -0.08f, Dial.FADE to 0.12f, Dial.GRAIN to 0.12f, Dial.GLOW to 0.15f, Dial.GLOW_HUE to 0.07f).with(Hue.ORANGE, Band(0f, -0.05f, 0.1f))),
    SLIDE_FILM(Group.FILM, R.string.filter_slide_film, Adjust(Dial.CONTRAST to 0.32f, Dial.SATURATION to 0.14f, Dial.VIBRANCE to 0.2f, Dial.WARMTH to -0.05f, Dial.BLACKS to -0.2f, Dial.CLARITY to 0.1f)),
    VIVID_FILM(Group.FILM, R.string.filter_vivid_film, Adjust(Dial.CONTRAST to 0.2f, Dial.SATURATION to 0.32f, Dial.VIBRANCE to 0.15f, Dial.BLACKS to -0.12f).with(Hue.GREEN, Band(0.08f, 0.15f, -0.08f)).with(Hue.BLUE, Band(0f, 0.15f, -0.1f))),
    GREEN_FILM(Group.FILM, R.string.filter_green_film, Adjust(Dial.CONTRAST to 0.12f, Dial.TINT to -0.16f, Dial.FADE to 0.12f, Dial.GRAIN to 0.2f, Dial.SHADE to 0.3f, Dial.SHADE_HUE to 0.4f, Dial.GLOW to 0.12f, Dial.GLOW_HUE to 0.16f)),
    TRIP_CAMERA(Group.FILM, R.string.filter_trip_camera, Adjust(Dial.EXPOSURE to 0.12f, Dial.CONTRAST to 0.26f, Dial.WARMTH to 0.14f, Dial.VIGNETTE to 0.38f, Dial.GRAIN to 0.34f, Dial.FADE to 0.15f, Dial.SATURATION to 0.06f)),
    INSTANT(Group.FILM, R.string.filter_instant, Adjust(Dial.EXPOSURE to 0.08f, Dial.CONTRAST to -0.1f, Dial.WARMTH to 0.12f, Dial.SATURATION to -0.15f, Dial.FADE to 0.42f, Dial.SHADE to 0.28f, Dial.SHADE_HUE to 0.52f, Dial.VIGNETTE to 0.12f, Dial.GLOW to 0.2f, Dial.GLOW_HUE to 0.12f)),
    EXPIRED(Group.FILM, R.string.filter_expired, Adjust(Dial.CONTRAST to 0.05f, Dial.TINT to 0.16f, Dial.SATURATION to -0.18f, Dial.FADE to 0.36f, Dial.GRAIN to 0.4f, Dial.SHADE to 0.42f, Dial.SHADE_HUE to 0.78f, Dial.GLOW to 0.34f, Dial.GLOW_HUE to 0.15f)),
    SEVENTIES(Group.FILM, R.string.filter_seventies, Adjust(Dial.WARMTH to 0.34f, Dial.FADE to 0.3f, Dial.SATURATION to -0.1f, Dial.SHADE to 0.22f, Dial.SHADE_HUE to 0.04f, Dial.GLOW to 0.36f, Dial.GLOW_HUE to 0.11f, Dial.GRAIN to 0.24f, Dial.HIGHLIGHTS to -0.15f).with(Hue.BLUE, Band(-0.2f, -0.35f, 0f))),
    EIGHTIES(Group.FILM, R.string.filter_eighties, Adjust(Dial.TINT to 0.12f, Dial.SATURATION to 0.14f, Dial.BLOOM to 0.28f, Dial.SHADE to 0.36f, Dial.SHADE_HUE to 0.72f, Dial.GLOW to 0.26f, Dial.GLOW_HUE to 0.92f, Dial.CONTRAST to 0.1f)),
    NINETIES(Group.FILM, R.string.filter_nineties, Adjust(Dial.WARMTH to -0.08f, Dial.TINT to -0.1f, Dial.CONTRAST to 0.16f, Dial.FADE to 0.2f, Dial.GRAIN to 0.3f, Dial.SATURATION to -0.12f, Dial.GLOW to 0.12f, Dial.GLOW_HUE to 0.17f)),
    LIGHT_LEAK(Group.FILM, R.string.filter_light_leak, Adjust(Dial.WARMTH to 0.14f, Dial.FADE to 0.2f, Dial.GRAIN to 0.24f, Dial.LEAK to 0.75f).copy(leak = 1)),
    RED_HALO(Group.FILM, R.string.filter_red_halo, Adjust(Dial.HALATION to 0.62f, Dial.CONTRAST to 0.16f, Dial.WARMTH to -0.12f, Dial.SHADE to 0.3f, Dial.SHADE_HUE to 0.52f, Dial.GRAIN to 0.26f, Dial.FADE to 0.06f)),

    CINEMA(Group.CINEMA, R.string.filter_cinema, Adjust(Dial.CONTRAST to 0.2f, Dial.SATURATION to -0.05f, Dial.SHADE to 0.55f, Dial.SHADE_HUE to 0.52f, Dial.GLOW to 0.4f, Dial.GLOW_HUE to 0.08f, Dial.HIGHLIGHTS to -0.1f).with(Hue.ORANGE, Band(0f, 0.1f, 0.04f))),
    BIG_SCREEN(Group.CINEMA, R.string.filter_big_screen, Adjust(Dial.CONTRAST to 0.3f, Dial.CLARITY to 0.2f, Dial.SATURATION to -0.08f, Dial.SHADE to 0.7f, Dial.SHADE_HUE to 0.54f, Dial.GLOW to 0.5f, Dial.GLOW_HUE to 0.09f, Dial.VIGNETTE to 0.22f)),
    MYSTERY(Group.CINEMA, R.string.filter_mystery, Adjust(Dial.EXPOSURE to -0.12f, Dial.CONTRAST to 0.25f, Dial.SATURATION to -0.38f, Dial.SHADE to 0.4f, Dial.SHADE_HUE to 0.58f, Dial.VIGNETTE to 0.36f)),
    DESERT(Group.CINEMA, R.string.filter_desert, Adjust(Dial.WARMTH to 0.34f, Dial.CONTRAST to 0.16f, Dial.SATURATION to -0.08f, Dial.GLOW to 0.42f, Dial.GLOW_HUE to 0.1f).with(Hue.BLUE, Band(-0.1f, -0.45f, 0.1f)).with(Hue.GREEN, Band(-0.4f, -0.3f, 0f))),
    DIGITAL_GREEN(Group.CINEMA, R.string.filter_digital_green, Adjust(Dial.TINT to -0.3f, Dial.CONTRAST to 0.22f, Dial.SATURATION to -0.26f, Dial.SHADE to 0.5f, Dial.SHADE_HUE to 0.36f, Dial.BLACKS to -0.1f)),
    SILVER_BLEACH(Group.CINEMA, R.string.filter_silver_bleach, Adjust(Dial.CONTRAST to 0.42f, Dial.SATURATION to -0.52f, Dial.CLARITY to 0.2f, Dial.HIGHLIGHTS to -0.1f)),
    DRAMA(Group.CINEMA, R.string.filter_drama, Adjust(Dial.CLARITY to 0.48f, Dial.CONTRAST to 0.18f, Dial.HIGHLIGHTS to -0.32f, Dial.SHADOWS to 0.15f, Dial.SATURATION to -0.16f, Dial.VIGNETTE to 0.26f, Dial.SHARPNESS to 0.2f)),
    EPIC(Group.CINEMA, R.string.filter_epic, Adjust(Dial.CLARITY to 0.3f, Dial.CONTRAST to 0.24f, Dial.HIGHLIGHTS to -0.2f, Dial.WARMTH to -0.06f, Dial.SATURATION to -0.2f, Dial.SHADE to 0.42f, Dial.SHADE_HUE to 0.56f, Dial.GLOW to 0.3f, Dial.GLOW_HUE to 0.11f, Dial.VIGNETTE to 0.3f)),
    COLD_FILM(Group.CINEMA, R.string.filter_cold_film, Adjust(Dial.WARMTH to -0.34f, Dial.CONTRAST to 0.12f, Dial.SATURATION to -0.16f, Dial.SHADE to 0.3f, Dial.SHADE_HUE to 0.6f)),
    CINEMA_DUSK(Group.CINEMA, R.string.filter_cinema_dusk, Adjust(Dial.WARMTH to 0.14f, Dial.CONTRAST to 0.1f, Dial.GLOW to 0.5f, Dial.GLOW_HUE to 0.05f, Dial.SHADE to 0.42f, Dial.SHADE_HUE to 0.7f, Dial.HIGHLIGHTS to -0.15f)),
    THRILLER(Group.CINEMA, R.string.filter_thriller, Adjust(Dial.EXPOSURE to -0.08f, Dial.CONTRAST to 0.3f, Dial.SATURATION to -0.22f, Dial.SHADE to 0.52f, Dial.SHADE_HUE to 0.45f, Dial.VIGNETTE to 0.32f, Dial.CLARITY to 0.15f)),
    ROMANCE(Group.CINEMA, R.string.filter_romance, Adjust(Dial.EXPOSURE to 0.06f, Dial.BLOOM to 0.32f, Dial.WARMTH to 0.14f, Dial.TINT to 0.08f, Dial.FADE to 0.15f, Dial.CONTRAST to -0.05f, Dial.GLOW to 0.2f, Dial.GLOW_HUE to 0.02f)),

    GLOWING_SKIN(Group.PORTRAIT, R.string.filter_glowing_skin, Adjust(Dial.EXPOSURE to 0.12f, Dial.SMOOTH to 0.35f, Dial.BLOOM to 0.12f, Dial.HIGHLIGHTS to -0.1f).with(Hue.ORANGE, Band(0f, -0.04f, 0.22f)).with(Hue.RED, Band(0.05f, -0.05f, 0.1f))),
    SOFTNESS(Group.PORTRAIT, R.string.filter_softness, Adjust(Dial.EXPOSURE to 0.08f, Dial.CONTRAST to -0.08f, Dial.SMOOTH to 0.55f, Dial.CLARITY to -0.12f).with(Hue.ORANGE, Band(0f, -0.05f, 0.08f))),
    PEACH(Group.PORTRAIT, R.string.filter_peach, Adjust(Dial.EXPOSURE to 0.06f, Dial.TINT to 0.1f, Dial.WARMTH to 0.14f, Dial.FADE to 0.08f, Dial.GLOW to 0.2f, Dial.GLOW_HUE to 0.05f).with(Hue.ORANGE, Band(-0.12f, 0.04f, 0.14f))),
    ROSE(Group.PORTRAIT, R.string.filter_rose, Adjust(Dial.EXPOSURE to 0.06f, Dial.TINT to 0.22f, Dial.SATURATION to -0.06f, Dial.FADE to 0.1f, Dial.GLOW to 0.24f, Dial.GLOW_HUE to 0.95f).with(Hue.ORANGE, Band(-0.18f, 0f, 0.1f))),
    HONEY(Group.PORTRAIT, R.string.filter_honey, Adjust(Dial.WARMTH to 0.24f, Dial.EXPOSURE to 0.05f, Dial.GLOW to 0.26f, Dial.GLOW_HUE to 0.11f, Dial.CONTRAST to 0.06f).with(Hue.ORANGE, Band(0.08f, 0.08f, 0.06f)).with(Hue.YELLOW, Band(-0.2f, 0.05f, 0f))),
    PORCELAIN(Group.PORTRAIT, R.string.filter_porcelain, Adjust(Dial.EXPOSURE to 0.18f, Dial.SATURATION to -0.16f, Dial.CONTRAST to -0.04f, Dial.SMOOTH to 0.25f, Dial.WARMTH to -0.06f).with(Hue.ORANGE, Band(0f, -0.24f, 0.26f)).with(Hue.RED, Band(0f, -0.12f, 0.1f))),
    STUDIO(Group.PORTRAIT, R.string.filter_studio, Adjust(Dial.CONTRAST to 0.18f, Dial.CLARITY to 0.14f, Dial.WHITES to 0.1f, Dial.VIGNETTE to 0.16f, Dial.SHARPNESS to 0.2f).with(Hue.ORANGE, Band(0f, -0.03f, 0.06f))),
    BRONZE(Group.PORTRAIT, R.string.filter_bronze, Adjust(Dial.WARMTH to 0.18f, Dial.CONTRAST to 0.14f, Dial.GLOW to 0.18f, Dial.GLOW_HUE to 0.08f, Dial.CLARITY to 0.1f).with(Hue.ORANGE, Band(0f, 0.2f, -0.14f)).with(Hue.YELLOW, Band(-0.2f, 0f, 0f))),
    CLEAN(Group.PORTRAIT, R.string.filter_clean, Adjust(Dial.EXPOSURE to 0.1f, Dial.VIBRANCE to 0.14f, Dial.HIGHLIGHTS to -0.12f, Dial.SHADOWS to 0.1f, Dial.SHARPNESS to 0.12f).with(Hue.ORANGE, Band(0f, -0.05f, 0.08f))),
    DREAMY(Group.PORTRAIT, R.string.filter_dreamy, Adjust(Dial.EXPOSURE to 0.05f, Dial.BLOOM to 0.52f, Dial.CONTRAST to -0.1f, Dial.FADE to 0.12f, Dial.SMOOTH to 0.3f, Dial.GLOW to 0.14f, Dial.GLOW_HUE to 0.93f)),
    MAGAZINE(Group.PORTRAIT, R.string.filter_magazine, Adjust(Dial.CONTRAST to 0.24f, Dial.SATURATION to -0.12f, Dial.CLARITY to 0.18f, Dial.SMOOTH to 0.22f, Dial.WHITES to 0.12f, Dial.SHADE to 0.18f, Dial.SHADE_HUE to 0.58f).with(Hue.ORANGE, Band(0f, -0.08f, 0.12f))),

    FOREST(Group.NATURE, R.string.filter_forest, Adjust(Dial.CONTRAST to 0.12f, Dial.SATURATION to 0.04f, Dial.SHADE to 0.22f, Dial.SHADE_HUE to 0.4f, Dial.CLARITY to 0.15f, Dial.HIGHLIGHTS to -0.15f).with(Hue.GREEN, Band(0.18f, 0.12f, -0.16f)).with(Hue.YELLOW, Band(0.25f, 0.05f, -0.05f))),
    SPRING(Group.NATURE, R.string.filter_spring, Adjust(Dial.EXPOSURE to 0.1f, Dial.VIBRANCE to 0.28f, Dial.WARMTH to 0.05f, Dial.SHADOWS to 0.12f).with(Hue.GREEN, Band(-0.1f, 0.14f, 0.16f)).with(Hue.PINK, Band(0f, 0.22f, 0.08f))),
    AUTUMN(Group.NATURE, R.string.filter_autumn, Adjust(Dial.WARMTH to 0.18f, Dial.CONTRAST to 0.12f, Dial.SATURATION to 0.05f).with(Hue.GREEN, Band(-0.75f, 0.1f, 0f)).with(Hue.YELLOW, Band(-0.42f, 0.18f, 0f)).with(Hue.ORANGE, Band(-0.12f, 0.18f, 0f))),
    SEA(Group.NATURE, R.string.filter_sea, Adjust(Dial.VIBRANCE to 0.16f, Dial.CONTRAST to 0.1f, Dial.WARMTH to -0.08f, Dial.DEHAZE to 0.12f).with(Hue.AQUA, Band(0.12f, 0.28f, 0.05f)).with(Hue.BLUE, Band(-0.16f, 0.18f, 0.05f))),
    SKY(Group.NATURE, R.string.filter_sky, Adjust(Dial.CONTRAST to 0.08f, Dial.DEHAZE to 0.18f, Dial.HIGHLIGHTS to -0.2f, Dial.VIBRANCE to 0.1f).with(Hue.BLUE, Band(0f, 0.32f, -0.2f)).with(Hue.AQUA, Band(0.3f, 0.18f, -0.12f))),
    MOUNTAINS(Group.NATURE, R.string.filter_mountains, Adjust(Dial.DEHAZE to 0.4f, Dial.CLARITY to 0.32f, Dial.CONTRAST to 0.08f, Dial.HIGHLIGHTS to -0.18f, Dial.SHARPNESS to 0.2f, Dial.VIBRANCE to 0.12f)),
    SUNRISE(Group.NATURE, R.string.filter_sunrise, Adjust(Dial.WARMTH to 0.22f, Dial.TINT to 0.1f, Dial.EXPOSURE to 0.06f, Dial.GLOW to 0.42f, Dial.GLOW_HUE to 0.07f, Dial.SHADE to 0.2f, Dial.SHADE_HUE to 0.75f, Dial.SHADOWS to 0.14f)),
    GOLDEN_HOUR(Group.NATURE, R.string.filter_golden_hour, Adjust(Dial.WARMTH to 0.34f, Dial.EXPOSURE to 0.04f, Dial.GLOW to 0.4f, Dial.GLOW_HUE to 0.105f, Dial.BLOOM to 0.18f, Dial.CONTRAST to 0.06f).with(Hue.GREEN, Band(-0.3f, -0.05f, 0f))),
    SNOW(Group.NATURE, R.string.filter_snow, Adjust(Dial.EXPOSURE to 0.12f, Dial.WARMTH to -0.2f, Dial.CONTRAST to 0.1f, Dial.WHITES to 0.15f, Dial.CLARITY to 0.12f).with(Hue.BLUE, Band(-0.05f, -0.2f, 0.2f))),
    TROPICAL(Group.NATURE, R.string.filter_tropical, Adjust(Dial.VIBRANCE to 0.3f, Dial.SATURATION to 0.1f, Dial.CONTRAST to 0.12f, Dial.WARMTH to 0.06f).with(Hue.AQUA, Band(0f, 0.25f, 0.1f)).with(Hue.GREEN, Band(0.12f, 0.18f, -0.04f)).with(Hue.ORANGE, Band(0f, 0.1f, 0f))),
    MIST(Group.NATURE, R.string.filter_mist, Adjust(Dial.DEHAZE to -0.55f, Dial.SATURATION to -0.18f, Dial.WARMTH to -0.08f, Dial.CONTRAST to -0.05f, Dial.FADE to 0.1f)),

    FRESH(Group.FOOD, R.string.filter_fresh, Adjust(Dial.EXPOSURE to 0.12f, Dial.VIBRANCE to 0.24f, Dial.WARMTH to -0.04f, Dial.CLARITY to 0.1f, Dial.WHITES to 0.1f).with(Hue.GREEN, Band(0f, 0.16f, 0.08f)).with(Hue.RED, Band(0f, 0.12f, 0f))),
    TASTY(Group.FOOD, R.string.filter_tasty, Adjust(Dial.WARMTH to 0.16f, Dial.VIBRANCE to 0.22f, Dial.CONTRAST to 0.12f, Dial.CLARITY to 0.16f, Dial.SHARPNESS to 0.2f).with(Hue.ORANGE, Band(0f, 0.14f, 0.05f)).with(Hue.RED, Band(0f, 0.16f, 0f))),
    BAKERY(Group.FOOD, R.string.filter_bakery, Adjust(Dial.WARMTH to 0.28f, Dial.EXPOSURE to 0.08f, Dial.CONTRAST to 0.06f, Dial.GLOW to 0.24f, Dial.GLOW_HUE to 0.1f, Dial.SMOOTH to 0.1f).with(Hue.ORANGE, Band(0f, 0.08f, 0.08f))),
    COFFEE(Group.FOOD, R.string.filter_coffee, Adjust(Dial.WARMTH to 0.2f, Dial.SATURATION to -0.24f, Dial.CONTRAST to 0.14f, Dial.SHADE to 0.32f, Dial.SHADE_HUE to 0.06f, Dial.FADE to 0.12f, Dial.EXPOSURE to -0.02f)),
    SWEETS(Group.FOOD, R.string.filter_sweets, Adjust(Dial.EXPOSURE to 0.12f, Dial.TINT to 0.12f, Dial.VIBRANCE to 0.2f, Dial.CONTRAST to -0.05f, Dial.BLOOM to 0.1f).with(Hue.PINK, Band(0f, 0.22f, 0.1f)).with(Hue.RED, Band(-0.1f, 0.05f, 0.08f))),
    GRILL(Group.FOOD, R.string.filter_grill, Adjust(Dial.WARMTH to 0.18f, Dial.CONTRAST to 0.26f, Dial.CLARITY to 0.32f, Dial.SHARPNESS to 0.25f, Dial.VIGNETTE to 0.22f, Dial.EXPOSURE to -0.03f).with(Hue.ORANGE, Band(-0.06f, 0.14f, 0f)).with(Hue.RED, Band(0f, 0.1f, -0.05f))),
    FRUIT(Group.FOOD, R.string.filter_fruit, Adjust(Dial.VIBRANCE to 0.32f, Dial.SATURATION to 0.1f, Dial.CONTRAST to 0.1f, Dial.EXPOSURE to 0.06f).with(Hue.RED, Band(0f, 0.18f, 0f)).with(Hue.ORANGE, Band(0f, 0.14f, 0.05f)).with(Hue.YELLOW, Band(0f, 0.16f, 0.05f)).with(Hue.GREEN, Band(0f, 0.12f, 0f))),
    SALAD(Group.FOOD, R.string.filter_salad, Adjust(Dial.EXPOSURE to 0.1f, Dial.WARMTH to -0.05f, Dial.VIBRANCE to 0.16f, Dial.CLARITY to 0.12f).with(Hue.GREEN, Band(0.06f, 0.26f, 0.1f)).with(Hue.YELLOW, Band(0.12f, 0.1f, 0.05f))),
    CAFE(Group.FOOD, R.string.filter_cafe, Adjust(Dial.FADE to 0.2f, Dial.WARMTH to 0.14f, Dial.SATURATION to -0.14f, Dial.CONTRAST to 0.08f, Dial.GLOW to 0.18f, Dial.GLOW_HUE to 0.1f, Dial.SHADE to 0.14f, Dial.SHADE_HUE to 0.5f, Dial.GRAIN to 0.08f)),

    CITY(Group.NIGHT, R.string.filter_city, Adjust(Dial.CONTRAST to 0.18f, Dial.SHADOWS to 0.16f, Dial.HIGHLIGHTS to -0.25f, Dial.SHADE to 0.42f, Dial.SHADE_HUE to 0.58f, Dial.GLOW to 0.32f, Dial.GLOW_HUE to 0.08f, Dial.CLARITY to 0.15f)),
    NEON(Group.NIGHT, R.string.filter_neon, Adjust(Dial.SATURATION to 0.22f, Dial.CONTRAST to 0.18f, Dial.BLOOM to 0.36f, Dial.SHADE to 0.46f, Dial.SHADE_HUE to 0.74f, Dial.GLOW to 0.26f, Dial.GLOW_HUE to 0.87f)),
    MOONLIGHT(Group.NIGHT, R.string.filter_moonlight, Adjust(Dial.WARMTH to -0.42f, Dial.EXPOSURE to -0.06f, Dial.SATURATION to -0.25f, Dial.SHADE to 0.4f, Dial.SHADE_HUE to 0.62f, Dial.BLOOM to 0.16f, Dial.CONTRAST to 0.08f)),
    FUTURE(Group.NIGHT, R.string.filter_future, Adjust(Dial.SHADE to 0.7f, Dial.SHADE_HUE to 0.68f, Dial.GLOW to 0.52f, Dial.GLOW_HUE to 0.88f, Dial.CONTRAST to 0.2f, Dial.SATURATION to 0.1f, Dial.BLOOM to 0.22f).with(Hue.BLUE, Band(0.3f, 0.2f, 0f)).with(Hue.AQUA, Band(0.2f, 0.2f, 0f))),
    LAMPS(Group.NIGHT, R.string.filter_lamps, Adjust(Dial.WARMTH to 0.2f, Dial.BLOOM to 0.34f, Dial.HALATION to 0.22f, Dial.CONTRAST to 0.1f, Dial.GLOW to 0.28f, Dial.GLOW_HUE to 0.09f, Dial.HIGHLIGHTS to -0.15f)),
    DEEP_NIGHT(Group.NIGHT, R.string.filter_deep_night, Adjust(Dial.EXPOSURE to -0.18f, Dial.CONTRAST to 0.22f, Dial.BLACKS to -0.25f, Dial.SHADE to 0.36f, Dial.SHADE_HUE to 0.64f, Dial.SATURATION to -0.08f, Dial.VIGNETTE to 0.3f)),
    BLUE_HOUR(Group.NIGHT, R.string.filter_blue_hour, Adjust(Dial.WARMTH to -0.26f, Dial.TINT to 0.06f, Dial.SHADE to 0.36f, Dial.SHADE_HUE to 0.63f, Dial.GLOW to 0.18f, Dial.GLOW_HUE to 0.94f, Dial.SHADOWS to 0.12f)),
    PURPLE_NIGHT(Group.NIGHT, R.string.filter_purple_night, Adjust(Dial.TINT to 0.22f, Dial.SHADE to 0.56f, Dial.SHADE_HUE to 0.77f, Dial.GLOW to 0.24f, Dial.GLOW_HUE to 0.92f, Dial.CONTRAST to 0.1f)),
    CLEAR_NIGHT(Group.NIGHT, R.string.filter_clear_night, Adjust(Dial.EXPOSURE to 0.18f, Dial.SHADOWS to 0.42f, Dial.HIGHLIGHTS to -0.3f, Dial.SMOOTH to 0.42f, Dial.VIBRANCE to 0.12f, Dial.CLARITY to 0.12f)),
    EMBERS(Group.NIGHT, R.string.filter_embers, Adjust(Dial.WARMTH to 0.36f, Dial.CONTRAST to 0.22f, Dial.HALATION to 0.35f, Dial.GLOW to 0.4f, Dial.GLOW_HUE to 0.05f, Dial.SHADE to 0.2f, Dial.SHADE_HUE to 0.98f, Dial.EXPOSURE to -0.05f)),

    MONO(Group.MONO, R.string.filter_mono, Adjust(Dial.SATURATION to -1f, Dial.CONTRAST to 0.12f)),
    STRONG_MONO(Group.MONO, R.string.filter_strong_mono, Adjust(Dial.SATURATION to -1f, Dial.CONTRAST to 0.5f, Dial.CLARITY to 0.28f, Dial.BLACKS to -0.15f, Dial.GRAIN to 0.1f)),
    SOFT_MONO(Group.MONO, R.string.filter_soft_mono, Adjust(Dial.SATURATION to -1f, Dial.CONTRAST to -0.14f, Dial.FADE to 0.2f, Dial.EXPOSURE to 0.08f)),
    MONO_FILM(Group.MONO, R.string.filter_mono_film, Adjust(Dial.SATURATION to -1f, Dial.CONTRAST to 0.24f, Dial.GRAIN to 0.46f, Dial.FADE to 0.1f, Dial.VIGNETTE to 0.15f)),
    DARK_SKY(Group.MONO, R.string.filter_dark_sky, Adjust(Dial.SATURATION to -1f, Dial.CONTRAST to 0.26f, Dial.CLARITY to 0.24f, Dial.DEHAZE to 0.2f).with(Hue.BLUE, Band(0f, 0f, -1f)).with(Hue.AQUA, Band(0f, 0f, -0.75f)).with(Hue.ORANGE, Band(0f, 0f, 0.15f))),
    SILVER(Group.MONO, R.string.filter_silver, Adjust(Dial.SATURATION to -1f, Dial.CONTRAST to 0.16f, Dial.WHITES to 0.18f, Dial.CLARITY to 0.3f, Dial.SHADE to 0.1f, Dial.SHADE_HUE to 0.6f, Dial.SHARPNESS to 0.2f)),
    SEPIA(Group.MONO, R.string.filter_sepia, Adjust(Dial.SATURATION to -1f, Dial.CONTRAST to 0.06f, Dial.FADE to 0.22f, Dial.SHADE to 0.42f, Dial.SHADE_HUE to 0.08f, Dial.GLOW to 0.62f, Dial.GLOW_HUE to 0.1f, Dial.VIGNETTE to 0.2f, Dial.GRAIN to 0.16f)),
    BLUE_MONO(Group.MONO, R.string.filter_blue_mono, Adjust(Dial.SATURATION to -1f, Dial.CONTRAST to 0.1f, Dial.SHADE to 0.62f, Dial.SHADE_HUE to 0.6f, Dial.GLOW to 0.3f, Dial.GLOW_HUE to 0.58f)),
    NEWSPRINT(Group.MONO, R.string.filter_newsprint, Adjust(Dial.SATURATION to -1f, Dial.CONTRAST to 0.6f, Dial.FADE to 0.32f, Dial.GRAIN to 0.5f, Dial.SHARPNESS to 0.4f)),
    MONO_PORTRAIT(Group.MONO, R.string.filter_mono_portrait, Adjust(Dial.SATURATION to -1f, Dial.CONTRAST to 0.12f, Dial.SMOOTH to 0.18f, Dial.EXPOSURE to 0.06f).with(Hue.RED, Band(0f, 0f, 0.32f)).with(Hue.ORANGE, Band(0f, 0f, 0.36f)).with(Hue.YELLOW, Band(0f, 0f, 0.14f))),
    CHARCOAL(Group.MONO, R.string.filter_charcoal, Adjust(Dial.SATURATION to -1f, Dial.EXPOSURE to -0.12f, Dial.CONTRAST to 0.4f, Dial.CLARITY to 0.5f, Dial.VIGNETTE to 0.42f, Dial.GRAIN to 0.22f)),

    WEDDING(Group.OCCASION, R.string.filter_wedding, Adjust(Dial.EXPOSURE to 0.14f, Dial.CONTRAST to -0.04f, Dial.SATURATION to -0.1f, Dial.BLOOM to 0.22f, Dial.WARMTH to 0.08f, Dial.FADE to 0.08f, Dial.HIGHLIGHTS to -0.1f).with(Hue.ORANGE, Band(0f, -0.05f, 0.14f))),
    ENGAGEMENT(Group.OCCASION, R.string.filter_engagement, Adjust(Dial.EXPOSURE to 0.08f, Dial.TINT to 0.12f, Dial.WARMTH to 0.1f, Dial.BLOOM to 0.2f, Dial.GLOW to 0.24f, Dial.GLOW_HUE to 0.97f, Dial.FADE to 0.08f)),
    BIRTHDAY(Group.OCCASION, R.string.filter_birthday, Adjust(Dial.EXPOSURE to 0.08f, Dial.VIBRANCE to 0.3f, Dial.SATURATION to 0.08f, Dial.CONTRAST to 0.08f, Dial.WARMTH to 0.05f).with(Hue.PINK, Band(0f, 0.15f, 0.05f)).with(Hue.YELLOW, Band(0f, 0.12f, 0.05f))),
    NEWBORN(Group.OCCASION, R.string.filter_newborn, Adjust(Dial.EXPOSURE to 0.15f, Dial.CONTRAST to -0.14f, Dial.SATURATION to -0.16f, Dial.SMOOTH to 0.32f, Dial.FADE to 0.12f, Dial.WARMTH to 0.08f).with(Hue.ORANGE, Band(0f, -0.08f, 0.16f))),
    RAMADAN(Group.OCCASION, R.string.filter_ramadan, Adjust(Dial.WARMTH to 0.22f, Dial.CONTRAST to 0.12f, Dial.SHADE to 0.36f, Dial.SHADE_HUE to 0.56f, Dial.GLOW to 0.42f, Dial.GLOW_HUE to 0.115f, Dial.BLOOM to 0.16f, Dial.EXPOSURE to -0.02f)),
    EID(Group.OCCASION, R.string.filter_eid, Adjust(Dial.EXPOSURE to 0.1f, Dial.VIBRANCE to 0.24f, Dial.WARMTH to 0.12f, Dial.GLOW to 0.2f, Dial.GLOW_HUE to 0.12f, Dial.CLARITY to 0.08f)),
    GRADUATION(Group.OCCASION, R.string.filter_graduation, Adjust(Dial.CONTRAST to 0.16f, Dial.VIBRANCE to 0.12f, Dial.CLARITY to 0.14f, Dial.SHADE to 0.22f, Dial.SHADE_HUE to 0.61f, Dial.GLOW to 0.18f, Dial.GLOW_HUE to 0.12f, Dial.WHITES to 0.08f)),
    TRAVEL(Group.OCCASION, R.string.filter_travel, Adjust(Dial.VIBRANCE to 0.26f, Dial.CONTRAST to 0.12f, Dial.WARMTH to 0.12f, Dial.DEHAZE to 0.14f, Dial.FADE to 0.06f, Dial.SHADE to 0.16f, Dial.SHADE_HUE to 0.5f)),
    PILGRIMAGE(Group.OCCASION, R.string.filter_pilgrimage, Adjust(Dial.EXPOSURE to 0.12f, Dial.WARMTH to 0.1f, Dial.SATURATION to -0.08f, Dial.CLARITY to 0.14f, Dial.WHITES to 0.14f, Dial.GLOW to 0.16f, Dial.GLOW_HUE to 0.115f)),
    LOVE(Group.OCCASION, R.string.filter_love, Adjust(Dial.TINT to 0.2f, Dial.WARMTH to 0.12f, Dial.BLOOM to 0.28f, Dial.FADE to 0.12f, Dial.GLOW to 0.3f, Dial.GLOW_HUE to 0.98f, Dial.SHADE to 0.14f, Dial.SHADE_HUE to 0.93f)),
    FAMILY(Group.OCCASION, R.string.filter_family, Adjust(Dial.EXPOSURE to 0.08f, Dial.WARMTH to 0.14f, Dial.SHADOWS to 0.16f, Dial.HIGHLIGHTS to -0.12f, Dial.VIBRANCE to 0.1f, Dial.FADE to 0.05f).with(Hue.ORANGE, Band(0f, 0f, 0.08f))),
    MEMORY(Group.OCCASION, R.string.filter_memory, Adjust(Dial.SATURATION to -0.32f, Dial.FADE to 0.3f, Dial.WARMTH to 0.18f, Dial.GRAIN to 0.22f, Dial.VIGNETTE to 0.2f, Dial.CONTRAST to -0.04f, Dial.GLOW to 0.24f, Dial.GLOW_HUE to 0.1f));

    enum class Group(val title: Int) {
        FILM(R.string.filters_film),
        CINEMA(R.string.filters_cinema),
        PORTRAIT(R.string.filters_portrait),
        NATURE(R.string.filters_nature),
        FOOD(R.string.filters_food),
        NIGHT(R.string.filters_night),
        MONO(R.string.filters_mono),
        OCCASION(R.string.filters_occasion);

        val filters by lazy { Filter.entries.filter { it.group == this } }
    }

    companion object {
        fun named(name: String?): Filter? = entries.find { it.name == name }
    }
}
