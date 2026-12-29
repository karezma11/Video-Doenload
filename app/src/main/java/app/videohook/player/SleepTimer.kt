package app.videohook.player

import android.os.SystemClock
import java.util.Calendar
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** When the player should stop by itself. */
sealed interface SleepPlan {
    /** At a time of the phone's own clock, which doesn't change with the time of day. */
    data class At(val time: Long) : SleepPlan

    /** After this many songs. The one that is playing counts as the first. */
    data class Songs(val left: Int) : SleepPlan
}

/** Set on the screen, and carried out by [PlaybackService]. */
class SleepTimer(private val clock: () -> Long = SystemClock::elapsedRealtime) {
    private val _plan = MutableStateFlow<SleepPlan?>(null)
    val plan: StateFlow<SleepPlan?> = _plan.asStateFlow()

    fun after(minutes: Int) {
        _plan.value = SleepPlan.At(clock() + minutes * 60_000L)
    }

    /** The next time that it is this late. */
    fun at(hour: Int, minute: Int, now: Calendar = Calendar.getInstance()) {
        val then = now.clone() as Calendar
        then.set(now[Calendar.YEAR], now[Calendar.MONTH], now[Calendar.DATE], hour, minute, 0)
        if (then <= now) then.add(Calendar.DATE, 1)
        _plan.value = SleepPlan.At(clock() + then.timeInMillis - now.timeInMillis)
    }

    fun afterSongs(count: Int) {
        _plan.value = SleepPlan.Songs(count)
    }

    /** The next song began by itself. */
    fun songEnded() {
        val plan = _plan.value as? SleepPlan.Songs ?: return
        _plan.value = if (plan.left > 1) SleepPlan.Songs(plan.left - 1) else null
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

    /** Fades out with the end of the last song. [left] is what remains of it, or null while nobody knows. */
    suspend fun fadeWith(left: () -> Long?, volume: (Float) -> Unit) {
        try {
            while (true) {
                volume(((left() ?: FADE_MS) / FADE_MS.toFloat()).coerceIn(0f, 1f))
                delay(STEP_MS)
            }
        } finally {
            volume(1f)
        }
    }

    companion object {
        val MINUTES = listOf(10, 15, 30, 45, 60, 90)
        val SONGS = listOf(1, 2, 3, 5, 10)
        private const val FADE_MS = 10_000L
        private const val STEP_MS = 200L
    }
}
