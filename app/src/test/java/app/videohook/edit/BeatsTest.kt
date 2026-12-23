package app.videohook.edit

import kotlin.math.abs
import kotlin.math.exp
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BeatsTest {
    /** 30 seconds with a drum every [apart] ms from [first] on, a quieter one between, and some noise. */
    private fun drums(apart: Int, first: Int = 0): FloatArray {
        val random = Random(3)
        return FloatArray(3_000) { step ->
            val ms = step * 10 - first
            fun hit(since: Int, force: Float) = if (since < 0) 0f else force * exp(-since / 60f)
            0.02f + 0.01f * random.nextFloat() + hit(if (ms < 0) -1 else ms % apart, 0.5f) + hit(if (ms < apart / 2) -1 else (ms - apart / 2) % apart, 0.08f)
        }
    }

    private fun check(apart: Int, first: Int) {
        val beats = Beats.find(drums(apart, first))
        val middle = beats.filter { it in 3_000..27_000 }
        assertEquals("beats of $apart ms", 24_000f / apart, middle.size.toFloat(), 2f)
        middle.forEach { beat ->
            val off = (beat - first).mod(apart)
            assertTrue("$beat is ${minOf(off, apart - off)} ms off", minOf(off, abs(apart - off)) <= 30)
        }
    }

    @Test
    fun `beats of different speeds are found where they are`() {
        check(500, 0)
        check(600, 230)
        check(430, 70)
        check(720, 410)
    }

    @Test
    fun `nothing is found where nothing repeats`() {
        assertEquals(emptyList<Long>(), Beats.find(FloatArray(3_000) { 0.2f }))
        assertEquals(emptyList<Long>(), Beats.find(FloatArray(0)))
        val random = Random(8)
        assertEquals(emptyList<Long>(), Beats.find(FloatArray(6_000) { random.nextFloat() }))
    }
}
