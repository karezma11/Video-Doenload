package app.videohook.edit

import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Test

class FilmTest {
    @Test
    fun `a song fades at its end, and is only called untouched where it is`() {
        val volume = Volume(1f, usIn = 0, usOut = 1_000_000, lengthUs = 3_000_000)
        assertEquals(1f, volume.getGainFactorAtSamplePosition(0, 1_000), 0f)
        assertEquals(2_000, volume.isUnityUntil(0, 1_000))
        assertEquals(0.5f, volume.getGainFactorAtSamplePosition(2_500, 1_000), 0.01f)
        assertEquals(C.TIME_UNSET, volume.isUnityUntil(2_500, 1_000))
        assertEquals(C.TIME_END_OF_SOURCE, Volume(1f).isUnityUntil(0, 1_000))
        assertEquals(C.TIME_UNSET, Volume(0.4f).isUnityUntil(0, 1_000))
    }

    @Test
    fun `clips are as long on the screen as the app says`() {
        for (pace in Pace.entries) for (speed in listOf(0.5f, 1f, 1.35f, 3f)) {
            val clip = Clip.video("video:", 30_000).copy(takeMs = 3_333, pace = pace, speed = speed)
            assertEquals("$pace at $speed", clip.shownMs.toDouble(), Projector.shownUs(clip) / 1000.0, 3.0)
        }
        assertEquals(2_500_000, Projector.shownUs(Clip.photo("photo:", 2_500)))
    }
}
