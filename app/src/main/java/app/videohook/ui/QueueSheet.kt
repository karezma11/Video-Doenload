package app.videohook.ui

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.data.KeptQueue
import app.videohook.data.withPlainDigits
import app.videohook.player.NowPlaying
import app.videohook.player.Queued

/** What comes next, and the queues from before. */
@Composable
fun QueueSheet(queue: List<Queued>, kept: List<KeptQueue>, now: NowPlaying, actions: PlayerActions, endless: Boolean, onClose: () -> Unit) {
    var before by rememberSaveable { mutableStateOf(false) }
    if (before) {
        KeptQueues(kept, actions, onBack = { before = false }, onClose = onClose)
    } else {
        QueueList(queue, now, actions, endless) { Action(R.drawable.ic_previous_queues, R.string.queues_kept) { before = true } }
    }
}

@Composable
private fun KeptQueues(kept: List<KeptQueue>, actions: PlayerActions, onBack: () -> Unit, onClose: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 8.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        item(key = "title") {
            Row(Modifier.column(), verticalAlignment = Alignment.CenterVertically) {
                Action(R.drawable.ic_back, R.string.back, Modifier.offset(x = (-12).dp), onClick = onBack)
                Text(stringResource(R.string.queues_kept), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            }
        }
        if (kept.isEmpty()) item(key = "none") { EmptyText(stringResource(R.string.queues_none)) }
        items(kept, key = { it.at }) { queue ->
            val place = stringResource(R.string.queue_place, (queue.stopped.index + 1).toString(), queue.stopped.tracks.size.toString())
            val ago = remember(queue) { DateUtils.getRelativeTimeSpanString(queue.at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString().withPlainDigits() }
            TrackLine(
                queue.track, playing = false,
                Modifier.animateItem().row().clickable(onClickLabel = stringResource(R.string.play)) {
                    onClose()
                    actions.onQueue(queue)
                },
                about = facts(place, ago),
            ) { Action(R.drawable.ic_close, R.string.queue_forget, tint = MaterialTheme.colorScheme.onSurfaceVariant) { actions.onForgetQueue(queue) } }
        }
    }
}

/** What is still to come, with the current one marked. */
@Composable
fun QueueList(queue: List<Queued>, now: NowPlaying, actions: PlayerActions, endless: Boolean = true, before: @Composable () -> Unit = {}) {
    val state = rememberLazyListState(queue.indexOfFirst { it.index == now.index }.coerceAtLeast(0))
    LaunchedEffect(queue.isEmpty()) { queue.indexOfFirst { it.index == now.index }.takeIf { it > 0 }?.let { state.scrollToItem(it) } }
    // The same song can be in the queue more than once.
    val rows = remember(queue) {
        val seen = mutableMapOf<String, Int>()
        queue.associateBy { "${it.track.key} ${seen.merge(it.track.key, 1, Int::plus)}" }
    }
    val reorder = rememberReorder(state, remember(rows) { rows.keys.toList() })
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.column().padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                Text(stringResource(R.string.queue), style = MaterialTheme.typography.titleMedium)
                Text(songsText(queue.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            before()
            Action(R.drawable.ic_add_to_list, R.string.list_add_to, enabled = queue.isNotEmpty()) { actions.onAdd(queue.map { it.track }) }
        }
        SwitchRow(R.string.endless, R.string.endless_hint, endless, actions.onEndless, Modifier.column(), sides = 20.dp)
        LazyColumn(
            state = state,
            contentPadding = PaddingValues(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(reorder.keys, key = { it }) { key ->
                val row = rows[key] ?: return@items
                TrackLine(
                    row.track, playing = row.index == now.index,
                    (if (reorder.dragged == key) Modifier.reordered(reorder) else Modifier.animateItem()).row()
                        .clickable(onClickLabel = stringResource(R.string.play)) { actions.onJump(row.index) },
                ) {
                    if (row.index != now.index) {
                        Action(R.drawable.ic_close, R.string.queue_remove, tint = MaterialTheme.colorScheme.onSurfaceVariant) { actions.onRemove(row.index) }
                    }
                    // While shuffling, the places in the list aren't those in the queue.
                    if (!now.shuffle && queue.size > 1) {
                        DragHandle(reorder, key) { keys -> keys.indexOf(key).takeIf { it != row.index }?.let { actions.onMove(row.index, it) } }
                    }
                }
            }
        }
    }
}
