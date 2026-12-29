package app.videohook.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.abs
import kotlin.math.roundToInt

/** How large a video is shown, next to the size that just fits, and which part of it. */
class Zoom(private val most: Float = MOST) {
    var scale by mutableFloatStateOf(1f)
        private set
    var shift by mutableStateOf(Offset.Zero)
        private set

    /** At this size nothing around the picture stays black. */
    private var fill by mutableFloatStateOf(1f)
    private var fitting = Size.Zero
    private var space = Size.Zero

    val canFill: Boolean get() = fill > 1 + NEAR

    fun toggle() {
        scale = if (scale > 1f) 1f else fill
        shift = Offset.Zero
    }

    internal fun fit(fitting: Size, space: Size) {
        this.fitting = fitting
        this.space = space
        val new = maxOf(space.width / fitting.width, space.height / fitting.height)
        if (abs(new - fill) > 0.001f) fill = new
    }

    /** What is between the fingers at [center] stays there. */
    fun pinch(by: Float, pan: Offset, center: Offset) {
        val next = (scale * by).coerceIn(1f, most)
        val from = center - Offset(space.width / 2, space.height / 2)
        shift = inside(from - (from - shift) * (next / scale) + pan, next)
        scale = next
    }

    /** The two sizes that people want most often are hard to meet exactly. */
    fun settle() {
        scale = listOf(1f, fill).firstOrNull { abs(scale - it) < NEAR * it } ?: return
        shift = inside(shift, scale)
    }

    /** Shows no more black than there has to be. */
    private fun inside(place: Offset, scale: Float): Offset {
        val x = ((fitting.width * scale - space.width) / 2).coerceAtLeast(0f)
        val y = ((fitting.height * scale - space.height) / 2).coerceAtLeast(0f)
        return Offset(place.x.coerceIn(-x, x), place.y.coerceIn(-y, y))
    }

    companion object {
        const val MOST = 4f
        private const val NEAR = 0.05f
    }
}

/** Fits something of this [shape] into the space, and then as large as [zoom] says. The video is drawn anew at that size, so nothing gets blurred. */
fun Modifier.zoomed(zoom: Zoom, shape: Float) = layout { measurable, constraints ->
    val space = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
    val fitting = if (space.width > space.height * shape) Size(space.height * shape, space.height) else Size(space.width, space.width / shape)
    zoom.fit(fitting, space)
    val width = (fitting.width * zoom.scale).roundToInt()
    val height = (fitting.height * zoom.scale).roundToInt()
    val video = measurable.measure(Constraints.fixed(width, height))
    layout(constraints.maxWidth, constraints.maxHeight) {
        video.place(((space.width - width) / 2 + zoom.shift.x).roundToInt(), ((space.height - height) / 2 + zoom.shift.y).roundToInt())
    }
}

/** Two fingers change the size and the place. One finger is left to the others. */
internal suspend fun PointerInputScope.detectPinch(onPinch: (by: Float, pan: Offset, center: Offset) -> Unit, onEnd: () -> Unit) = awaitEachGesture {
    awaitFirstDown(requireUnconsumed = false)
    var pinched = false
    do {
        val event = awaitPointerEvent()
        if (event.changes.count { it.pressed } >= 2) {
            pinched = true
            onPinch(event.calculateZoom(), event.calculatePan(), event.calculateCentroid(useCurrent = true))
        }
        // The rest of it is no slide and no tap anymore.
        if (pinched) event.changes.forEach { if (it.positionChanged() || !it.pressed) it.consume() }
    } while (event.changes.any { it.pressed })
    if (pinched) onEnd()
}
