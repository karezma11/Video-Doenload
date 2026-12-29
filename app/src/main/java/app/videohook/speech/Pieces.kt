package app.videohook.speech

import kotlin.math.sqrt

/**
 * Cuts sound into pieces that are short enough for the model, in moments when nobody speaks if there are any.
 * [use] gets each piece: numbers that are only good for the length of the call, how many, and when it begins.
 */
internal class Pieces(private val use: (sound: FloatArray, count: Int, atMs: Long) -> Unit) {
    private val sound = FloatArray(LONGEST)
    private var count = 0

    /** How much came before [sound]. */
    private var before = 0L

    /** Adds the first [size] numbers of [more]. True when that made a piece whole. */
    fun add(more: FloatArray, size: Int): Boolean {
        var from = 0
        var any = false
        while (from < size) {
            val fits = minOf(size - from, LONGEST - count)
            more.copyInto(sound, count, from, from + fits)
            count += fits
            from += fits
            if (count == LONGEST) {
                give(pause())
                any = true
            }
        }
        return any
    }

    fun end() {
        if (count > 0) give(count)
    }

    private fun give(until: Int) {
        use(sound, until, before * 1000 / Ear.RATE)
        sound.copyInto(sound, 0, until, count)
        count -= until
        before += until
    }

    /** The middle of the quietest moment of the second half. */
    private fun pause(): Int {
        val parts = LONGEST / PART
        val loud = FloatArray(parts) { part -> loudness(sound, part * PART, (part + 1) * PART) }
        val quietest = (parts / 2 until parts - MOMENT).minBy { first -> (first until first + MOMENT).maxOf { loud[it] } }
        return (quietest + MOMENT / 2) * PART
    }

    companion object {
        /** 25 seconds. The model can't listen to more than 30 at once. */
        const val LONGEST = 25 * Ear.RATE

        /** 50 ms. */
        private const val PART = Ear.RATE / 20

        /** How many of those are a pause. */
        private const val MOMENT = 5

        /** Where there is nothing to hear, the model would make something up. */
        fun isSilent(sound: FloatArray, count: Int) = (0 until count step PART).none { loudness(sound, it, minOf(it + PART, count)) > 0.004f }

        private fun loudness(sound: FloatArray, from: Int, to: Int): Float {
            var sum = 0f
            for (i in from until to) sum += sound[i] * sound[i]
            return sqrt(sum / (to - from).coerceAtLeast(1))
        }
    }
}
