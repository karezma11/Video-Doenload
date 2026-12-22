package app.videohook.ui

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.videohook.R

/**
 * Lets the rows of a list be dragged into another order. While that happens, the order is only [keys]
 * here. The keys are also those of the rows in the lazy list.
 */
class Reorder(val list: LazyListState) {
    var keys by mutableStateOf(emptyList<String>())
        internal set

    var dragged by mutableStateOf<String?>(null)
        internal set
    internal var offset by mutableFloatStateOf(0f)

    private fun rows() = list.layoutInfo.visibleItemsInfo

    internal fun drag(by: Float) {
        offset += by
        val row = rows().firstOrNull { it.key == dragged } ?: return
        val middle = row.offset + offset + row.size / 2
        val other = rows().firstOrNull { it.key != dragged && it.key in keys && middle >= it.offset && middle < it.offset + it.size } ?: return
        swap(row, other)
    }

    private fun swap(row: LazyListItemInfo, other: LazyListItemInfo) {
        move(row.key as String, keys.indexOf(other.key))
        // Its place in the list changed, but not the one under the finger.
        offset += row.offset - other.offset
        // Otherwise the list follows its first row when that is one of the two.
        if (row.index == list.firstVisibleItemIndex || other.index == list.firstVisibleItemIndex) {
            list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        }
    }

    internal fun move(key: String, to: Int) {
        keys = (keys - key).toMutableList().apply { add(to.coerceIn(0, size), key) }
    }

    /** How far to scroll now, for a row that is held near an edge. */
    internal fun pull(): Float {
        val row = rows().firstOrNull { it.key == dragged } ?: return 0f
        val top = row.offset + offset
        val room = list.layoutInfo
        return when {
            top < room.viewportStartOffset + room.beforeContentPadding -> -SCROLL
            top + row.size > room.viewportEndOffset - room.afterContentPadding -> SCROLL
            else -> 0f
        }
    }

    private companion object {
        const val SCROLL = 14f
    }
}

@Composable
fun rememberReorder(list: LazyListState, keys: List<String>): Reorder {
    val reorder = remember(list) { Reorder(list) }
    // The new order comes back from where it is kept, which can also change it by itself.
    remember(keys) { reorder.keys = keys }
    LaunchedEffect(reorder.dragged) {
        while (reorder.dragged != null) {
            withFrameNanos { }
            val pull = reorder.pull()
            if (pull != 0f) reorder.drag(reorder.list.scrollBy(pull))
        }
    }
    return reorder
}

/** For the row that is dragged, which floats over the others. */
fun Modifier.reordered(reorder: Reorder): Modifier = zIndex(1f).graphicsLayer { translationY = reorder.offset }

/**
 * The part of a row to drag it by. [onDone] gets the new order. For a screen reader, the row itself
 * gets the ways to move it.
 */
@Composable
fun DragHandle(reorder: Reorder, key: String, onDone: (List<String>) -> Unit) {
    val touch = LocalHapticFeedback.current
    val done by rememberUpdatedState(onDone)
    val up = stringResource(R.string.move_up)
    val down = stringResource(R.string.move_down)
    fun step(by: Int): Boolean {
        val to = reorder.keys.indexOf(key) + by
        if (to !in reorder.keys.indices) return false
        reorder.move(key, to)
        done(reorder.keys)
        return true
    }
    Box(
        Modifier
            .size(48.dp)
            .draggable(
                rememberDraggableState { reorder.drag(it) },
                Orientation.Vertical,
                startDragImmediately = true,
                onDragStarted = {
                    reorder.offset = 0f
                    reorder.dragged = key
                    touch.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                },
                onDragStopped = {
                    reorder.dragged = null
                    done(reorder.keys)
                },
            )
            .semantics { customActions = listOf(CustomAccessibilityAction(up) { step(-1) }, CustomAccessibilityAction(down) { step(1) }) },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_drag), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
