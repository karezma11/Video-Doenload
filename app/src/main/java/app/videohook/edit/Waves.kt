package app.videohook.edit

import android.content.Context
import android.util.Log
import android.util.LruCache
import kotlin.math.ceil
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** How loud a sound is from its beginning to its end, to be drawn. */
class Wave(private val parts: FloatArray) {
    /** The loudest that it gets within these parts of a second and later, from 0 to 1. */
    fun between(fromMs: Float, toMs: Float): Float {
        val from = (fromMs / EACH_MS).toInt().coerceAtLeast(0)
        val to = ceil(toMs / EACH_MS).toInt().coerceIn(from + 1, maxOf(parts.size, from + 1))
        var most = 0f
        for (at in from until to) most = maxOf(most, parts.getOrElse(at) { 0f })
        return most
    }

    /** Where the loudest [takeMs] of it begin, which is mostly where people sing along. */
    fun loudest(takeMs: Long): Long {
        val count = (takeMs / EACH_MS).toInt()
        if (count >= parts.size) return 0
        var sum = 0.0
        for (at in 0 until count) sum += parts[at]
        var most = sum
        var best = 0
        for (at in count until parts.size) {
            sum += parts[at] - parts[at - count]
            if (sum > most) {
                most = sum
                best = at - count + 1
            }
        }
        return best.toLong() * EACH_MS
    }

    companion object {
        const val EACH_MS = 40

        /** Out of a loudness for each [stepMs]. */
        internal fun of(loudness: FloatArray, stepMs: Int): Wave {
            val each = EACH_MS / stepMs
            val parts = FloatArray((loudness.size + each - 1) / each) { part -> (part * each until minOf(loudness.size, (part + 1) * each)).maxOf { loudness[it] } }
            // One loud moment shouldn't make a line out of all the others.
            val most = parts.sorted().getOrElse((parts.size * 0.98f).toInt().coerceAtMost(parts.lastIndex)) { 0f }.coerceAtLeast(0.02f)
            return Wave(FloatArray(parts.size) { sqrt((parts[it] / most).coerceIn(0f, 1f)) })
        }
    }
}

object Waves {
    private val cache = LruCache<String, Wave>(24)

    /** Every one of them reads a whole file. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val worker = Dispatchers.Default.limitedParallelism(1)

    fun cached(address: String): Wave? = cache.get(address)

    /** Null when the sound can't be read. */
    suspend fun of(context: Context, address: String): Wave? = cached(address) ?: withContext(worker) {
        cached(address) ?: try {
            Wave.of(Beats.loudness(context, address) { ensureActive() }, Beats.STEP_MS).also { cache.put(address, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Waves", "Can't read $address", e)
            null
        }
    }
}
