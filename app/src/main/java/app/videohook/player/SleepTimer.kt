package app.videohook.player

import android.os.SystemClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** When the player should stop by itself. */
sealed interface SleepPlan {
    /** At a time of the phone's own clock, which doesn't change with the time of day. */
    data class At(val time: Long) : SleepPlan
    data object EndOfSong : SleepPlan
}

/** Set on the screen, and carried out by [PlaybackService]. */
class SleepTimer(private val clock: () -> Long = SystemClock::elapsedRealtime) {
    private val _plan = MutableStateFlow<SleepPlan?>(null)
    val plan: StateFlow<SleepPlan?> = _plan.asStateFlow()

    fun after(minutes: Int) {
        _plan.value = SleepPlan.At(clock() + minutes * 60_000L)
    }

    fun atEndOfSong() {
        _plan.value = SleepPlan.EndOfSong
    }

    fun cancel() {
        _plan.value = null
    }

    /** What is left of [plan], or null when it has no time. */
    fun left(plan: SleepPlan?): Long? = (plan as? SleepPlan.At)?.let { (it.time - clock()).coerceAtLeast(0) }

    /** Waits for the time of [plan] while the sound fades out over the last seconds. [volume] always ends at 1. */
    suspend fun run(plan: SleepPlan.At, volume: (Float) -> Unit, stop: () -> Unit) {
        try {
            while (true) {
                val left = left(plan)!!
                if (left == 0L) break
                if (left <= FADE_MS) volume(left / FADE_MS.toFloat())
                delay(if (left > FADE_MS) left - FADE_MS else minOf(left, STEP_MS))
            }
            stop()
            cancel()
        } finally {
            volume(1f)
        }
    }

    companion object {
        val MINUTES = listOf(10, 15, 30, 45, 60, 90)
        private const val FADE_MS = 10_000L
        private const val STEP_MS = 200L
    }
}
