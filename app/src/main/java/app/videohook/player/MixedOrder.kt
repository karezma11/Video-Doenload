package app.videohook.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.ShuffleOrder
import kotlin.random.Random

/**
 * The order while shuffling. It starts at the song that was chosen, so that all others still come
 * after it, and what is added to the queue comes when it was meant to: next, or last.
 */
@OptIn(UnstableApi::class)
class MixedOrder(private val order: List<Int> = emptyList(), private val random: Random = Random.Default) : ShuffleOrder {
    private val places = IntArray(order.size).also { places -> order.forEachIndexed { place, index -> places[index] = place } }

    override fun getLength() = order.size
    override fun getNextIndex(index: Int) = order.getOrElse(places[index] + 1) { C.INDEX_UNSET }
    override fun getPreviousIndex(index: Int) = order.getOrElse(places[index] - 1) { C.INDEX_UNSET }
    override fun getFirstIndex() = order.firstOrNull() ?: C.INDEX_UNSET
    override fun getLastIndex() = order.lastOrNull() ?: C.INDEX_UNSET

    override fun cloneAndSet(count: Int, start: Int): ShuffleOrder {
        val mixed = (0 until count).shuffled(random)
        return with(if (start in 0 until count) listOf(start) + (mixed - start) else mixed)
    }

    override fun cloneAndInsert(at: Int, count: Int): ShuffleOrder {
        if (order.isEmpty()) return cloneAndSet(count, C.INDEX_UNSET)
        val place = when (at) {
            0 -> 0
            order.size -> order.size
            else -> places[at - 1] + 1
        }
        val moved = order.map { if (it >= at) it + count else it }
        return with(moved.take(place) + (at until at + count) + moved.drop(place))
    }

    /** Moving songs in the list doesn't change when they come while shuffling. */
    override fun cloneAndMove(from: Int, to: Int, newFrom: Int): ShuffleOrder {
        val list = order.indices.toMutableList()
        val taken = List(to - from) { list.removeAt(from) }
        list.addAll(newFrom, taken)
        val moved = IntArray(list.size).also { new -> list.forEachIndexed { index, before -> new[before] = index } }
        return with(order.map { moved[it] })
    }

    override fun cloneAndRemove(from: Int, to: Int): ShuffleOrder =
        with(order.filter { it !in from until to }.map { if (it >= to) it - (to - from) else it })

    override fun cloneAndClear(): ShuffleOrder = with(emptyList())

    private fun with(order: List<Int>) = MixedOrder(order, random)
}
