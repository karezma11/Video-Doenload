package app.videohook.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The loaded yt-dlp takes one request at a time, so what a person waits for goes before anything else. */
class Turns {
    private val urgent = MutableStateFlow(0)

    suspend fun <T> urgently(action: suspend () -> T): T {
        urgent.update { it + 1 }
        try {
            return action()
        } finally {
            urgent.update { it - 1 }
        }
    }

    /** Waits while something is urgent. If that comes in the middle, [action] is canceled, and starts over later. */
    suspend fun <T : Any> quietly(action: suspend () -> T): T {
        while (true) {
            urgent.first { it == 0 }
            val result = coroutineScope {
                val running = async { action() }
                val watch = launch {
                    urgent.first { it > 0 }
                    running.cancel()
                }
                try {
                    running.await()
                } catch (e: CancellationException) {
                    // Someone may also have canceled all of it.
                    currentCoroutineContext().ensureActive()
                    null
                } finally {
                    watch.cancel()
                }
            }
            if (result != null) return result
        }
    }
}
