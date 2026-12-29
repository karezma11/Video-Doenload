package app.videohook.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.videohook.edit.Layer
import app.videohook.edit.Painter
import app.videohook.edit.Project
import app.videohook.edit.Spot
import app.videohook.edit.Words
import app.videohook.edit.at
import app.videohook.edit.snapped
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal fun Project.withWords(index: Int?, change: (Words) -> Words): Project = copy(words = words.mapIndexed { at, words -> if (at == index) change(words) else words })

internal fun Project.withLayer(index: Int?, change: (Layer) -> Layer): Project = copy(layers = layers.mapIndexed { at, layer -> if (at == index) change(layer) else layer })

/** Something that lies over the video and is being changed: its place, its size as parts of the video, and how it gets another place. */
private class Held(val spot: Spot, val width: Float, val height: Float, val put: (Spot) -> (Project) -> Project)

private fun held(state: EditorState, painter: Painter, ms: Long): Held? {
    val project = state.project
    when (state.tool) {
        Tool.WORDS -> {
            val index = state.words ?: return null
            if (index == Project.SPEECH) {
                val said = project.saidAt(ms) ?: return null
                val (width, height) = painter.part(said, project.shape.ratio)
                return Held(said.rest, width, height) { new -> { it.withSpeech { old -> old.copy(size = said.size).put(0, new) } } }
            }
            val words = project.words.getOrNull(index) ?: return null
            val since = (ms - project.time(words).first).coerceAtLeast(0)
            val spot = words.keys.at(since, words.rest)
            val (width, height) = painter.part(words, project.shape.ratio)
            // The size is counted from the one that the fingers found.
            return Held(spot, width * spot.size, height * spot.size) { new -> { it.withWords(index) { old -> old.copy(size = words.size).put(since, new) } } }
        }

        Tool.LAYERS -> {
            val index = state.layer ?: return null
            val layer = project.layers.getOrNull(index)?.takeIf { ms in it.atMs..it.endMs } ?: return null
            val spot = layer.spotAt(ms)
            val (width, height) = layer.size(spot, project.shape.ratio)
            return Held(spot, width, height) { new -> { it.withLayer(index) { old -> old.put(ms, new) } } }
        }

        else -> return null
    }
}

/** How large [words] are as parts of a video of this [shape]. */
internal fun Painter.part(words: Words, shape: Float): Pair<Float, Float> {
    val (width, height) = if (shape < 1) 720 to (720 / shape).toInt() else (720 * shape).toInt() to 720
    return size(words, width, height).let { (wide, high) -> wide.toFloat() / width to high.toFloat() / height }
}

/** The topmost of what lies over the video at [at], which is where a finger is as parts of the video. */
private fun Project.under(at: Offset, ms: Long, tool: Tool, painter: Painter): Int? {
    fun hit(spot: Spot, width: Float, height: Float): Boolean {
        val turn = -spot.turn * PI.toFloat() / 180
        val (x, y) = (at.x - spot.x) * shape.ratio to at.y - spot.y
        return abs(x * cos(turn) - y * sin(turn)) <= width * shape.ratio / 2 + 0.02f && abs(x * sin(turn) + y * cos(turn)) <= height / 2 + 0.02f
    }
    return when (tool) {
        Tool.LAYERS -> layers.indices.lastOrNull { index ->
            val layer = layers[index]
            ms in layer.atMs until layer.endMs && layer.spotAt(ms).let { spot -> layer.size(spot, shape.ratio).let { hit(spot, it.first, it.second) } }
        }

        Tool.WORDS -> words.indices.lastOrNull { index ->
            val time = time(words[index])
            ms in time && words[index].run { keys.at(ms - time.first, rest) }.let { spot -> painter.part(words[index], shape.ratio).let { hit(spot, it.first * spot.size, it.second * spot.size) } }
        } ?: saidAt(ms)?.let { said -> Project.SPEECH.takeIf { painter.part(said, shape.ratio).let { hit(said.rest, it.first, it.second) } } }

        else -> null
    }
}

/** Plays and stops with a tap. What lies over the video is chosen with a tap too, moved with one finger, and made larger or turned with two. */
@Composable
internal fun Touch(state: EditorState, position: () -> Long, actions: EditorScreenActions) {
    val current by rememberUpdatedState(state)
    val context = LocalContext.current
    val painter = remember { Painter(context) }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                var began = Offset.Zero
                detectTapGestures(onPress = { began = it }) { place ->
                    // A finger that went somewhere wanted to move something.
                    if (current.broken || (place - began).getDistance() > 2 * viewConfiguration.touchSlop) return@detectTapGestures
                    val found = if (current.playing) null else current.project.under(Offset(place.x / size.width, place.y / size.height), position(), current.tool, painter)
                    when {
                        found != null && current.tool == Tool.WORDS && found != current.words -> actions.onWords(found)
                        found != null && current.tool == Tool.LAYERS && found != current.layer -> actions.onLayer(found)
                        else -> actions.onToggle()
                    }
                }
            }
            .pointerInput(state.words, state.layer, state.tool) {
                if (state.tool != Tool.WORDS && state.tool != Tool.LAYERS) return@pointerInput
                detectMoves(begin = { held(current, painter, position()) }, onEnd = actions.onSettle) { change -> actions.onChange("move", change) }
            },
    ) {
        val held = held(state, painter, position()) ?: return@BoxWithConstraints
        // The picture itself follows a moment later. This shows at once where it will be.
        val (wide, high) = with(LocalDensity.current) { (maxWidth.toPx() * held.width).toDp() to (maxHeight.toPx() * held.height).toDp() }
        Box(
            Modifier.align(Alignment.TopStart)
                .physicalOffset { width, height, w, h -> (held.spot.x * width - w / 2f).toInt() to (held.spot.y * height - h / 2f).toInt() }
                .rotate(held.spot.turn).size(wide, high).border(1.5.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.9f), RoundedCornerShape(8.dp)),
        )
    }
}

private suspend fun PointerInputScope.detectMoves(begin: () -> Held?, onEnd: () -> Unit, onChange: ((Project) -> Project) -> Unit) = awaitEachGesture {
    awaitFirstDown(requireUnconsumed = false)
    val held = begin() ?: return@awaitEachGesture
    // Counted without the pull to the middle, or a slow finger would never get away from there.
    var (x, y) = held.spot.x to held.spot.y
    var size = 1f
    var turn = 0f
    var far = 0f
    var moving = false
    do {
        val event = awaitPointerEvent()
        val pan = event.calculatePan()
        x += pan.x / this.size.width
        y += pan.y / this.size.height
        size *= event.calculateZoom()
        turn += event.calculateRotation()
        far += pan.getDistance()
        // A tap also moves a little.
        moving = moving || far > viewConfiguration.touchSlop || abs(size - 1) > 0.04f || abs(turn) > 3
        if (moving) {
            onChange(held.put(held.spot.copy(x = snapped(x), y = snapped(y), size = (held.spot.size * size).coerceIn(SIZES), turn = straight(held.spot.turn + turn))))
            event.changes.forEach { if (it.positionChanged()) it.consume() }
        }
    } while (event.changes.any { it.pressed })
    if (moving) onEnd()
}

/** From something small in a corner to a background that is larger than the video. */
internal val SIZES = 0.04f..4f

/** Angles near to a quarter turn go there, and none is more than half a turn. */
internal fun straight(turn: Float): Float {
    val around = ((turn + 180).mod(360f)) - 180
    val quarter = Math.round(around / 90) * 90f
    return if (abs(around - quarter) < 3) quarter else around
}
