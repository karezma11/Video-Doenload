package app.videohook.data

import kotlin.math.ln

/** Ready-made sounds. [levels] are in decibels, one for each of [Sound.BANDS]. */
enum class Preset(val levels: List<Int>) {
    FLAT(listOf(0, 0, 0, 0, 0)),
    BASS(listOf(6, 4, 0, 0, 1)),
    VOICE(listOf(-2, 0, 4, 4, 1)),
    CLEAR(listOf(0, 0, 1, 3, 5)),
    DANCE(listOf(5, 2, -1, 2, 4)),
    CALM(listOf(2, 1, 0, -1, -3)),
}

/** How the person wants everything to sound. */
data class Sound(
    val on: Boolean = false,
    val levels: List<Int> = Preset.FLAT.levels,
    /** From 0 to 100. */
    val bass: Int = 0,
) {
    /** Null when the levels were set by hand. */
    val preset get() = Preset.entries.firstOrNull { it.levels == levels }

    /** The level at any frequency, for phones whose equalizer has other bands. */
    fun at(hertz: Int): Float {
        val after = BANDS.indexOfFirst { it >= hertz }
        if (after == 0) return levels.first().toFloat()
        if (after < 0) return levels.last().toFloat()
        // The ear hears frequencies by their ratio, so halfway is halfway between the logarithms.
        val (low, high) = BANDS[after - 1] to BANDS[after]
        val share = ln(hertz / low.toFloat()) / ln(high / low.toFloat())
        return levels[after - 1] + (levels[after] - levels[after - 1]) * share
    }

    fun save() = (listOf(if (on) 1 else 0, bass) + levels).joinToString(" ")

    companion object {
        /** In hertz. */
        val BANDS = listOf(60, 230, 910, 3_600, 14_000)

        /** In decibels, both ways. */
        const val MOST = 12

        fun restore(text: String?): Sound {
            val numbers = text?.split(' ')?.mapNotNull(String::toIntOrNull).orEmpty()
            if (numbers.size != 2 + BANDS.size) return Sound()
            return Sound(numbers[0] == 1, numbers.drop(2).map { it.coerceIn(-MOST, MOST) }, numbers[1].coerceIn(0, 100))
        }
    }
}
