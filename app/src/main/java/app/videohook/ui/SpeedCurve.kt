package app.videohook.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.videohook.edit.DRAWN_SPEEDS
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/** So many speeds make a curve that looks and sounds smooth. */
internal const val DRAWN_PARTS = 24

/** Where [speed] is between the slowest, 0, and the fastest, 1. Twice as fast is as far everywhere. */
private fun height(speed: Float) = (ln(speed / DRAWN_SPEEDS.start) / ln(DRAWN_SPEEDS.endInclusive / DRAWN_SPEEDS.start)).coerceIn(0f, 1f)

private fun speed(height: Float) = DRAWN_SPEEDS.start * (DRAWN_SPEEDS.endInclusive / DRAWN_SPEEDS.start).pow(height.coerceIn(0f, 1f))

/** [speeds] in as many parts as can be drawn. */
internal fun parts(speeds: List<Float>): List<Float> = List(DRAWN_PARTS) { part ->
    val at = (part + 0.5f) / DRAWN_PARTS * speeds.size - 0.5f
    val before = speeds[at.toInt().coerceIn(speeds.indices)]
    val after = speeds[(at.toInt() + 1).coerceIn(speeds.indices)]
    before + (after - before) * (at - at.toInt()).coerceIn(0f, 1f)
}

/** Without the corners that a finger leaves. */
internal fun smooth(speeds: List<Float>): List<Float> = List(speeds.size) { at ->
    val near = (at - 2..at + 2).map { speeds[it.coerceIn(speeds.indices)] }
    val weights = listOf(1f, 3f, 4f, 3f, 1f)
    near.zip(weights).fold(0f) { sum, (speed, weight) -> sum + speed * weight } / 12
}

/** The speed of a clip from its beginning, on the left, to its end. A finger draws another one. */
@Composable
internal fun SpeedCurve(speeds: List<Float>, name: String, onDraw: (List<Float>) -> Unit, onEnd: (List<Float>) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val current by rememberUpdatedState(speeds)
    Canvas(
        Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(14.dp)).background(colors.surface).semantics { contentDescription = name }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var drawn = parts(current)
                    var last: Offset = down.position
                    fun draw(to: Offset) {
                        fun part(at: Offset) = (at.x / size.width * DRAWN_PARTS).toInt().coerceIn(0, DRAWN_PARTS - 1)
                        val (from, until) = part(last) to part(to)
                        val new = drawn.toMutableList()
                        // A fast finger leaves some parts out.
                        for (at in minOf(from, until)..maxOf(from, until)) {
                            val way = if (from == until) 1f else (at - from).toFloat() / (until - from)
                            new[at] = speed(1 - (last.y + (to.y - last.y) * way) / size.height)
                        }
                        drawn = new
                        last = to
                        onDraw(drawn)
                    }
                    draw(down.position)
                    drag(down.id) { change ->
                        change.consume()
                        draw(change.position)
                    }
                    onEnd(smooth(drawn))
                }
            },
    ) {
        val line = colors.outlineVariant
        // Half, as it was, and twice as fast.
        listOf(0.5f, 1f, 2f).forEach { mark ->
            val y = size.height * (1 - height(mark))
            drawLine(line, Offset(0f, y), Offset(size.width, y), if (mark == 1f) 1.6.dp.toPx() else 0.8.dp.toPx())
        }
        val shown = if (speeds.size == 1) listOf(speeds[0], speeds[0]) else speeds
        val path = Path()
        shown.forEachIndexed { at, speed ->
            val x = size.width * at / (shown.size - 1)
            val y = size.height * (1 - height(speed))
            if (at == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, colors.tertiary, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

internal fun timesText(speed: Float) = "${(speed * 100).roundToInt() / 100f}×"
