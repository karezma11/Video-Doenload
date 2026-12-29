package app.videohook.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.videohook.photo.Bend
import app.videohook.photo.Channel
import app.videohook.photo.Tones
import kotlin.math.abs

/** [curve] after the point at [index] was pulled to [to]. It stays between its neighbors, and the ends only move up and down their sides. */
internal fun pulled(curve: List<Bend>, index: Int, to: Bend): List<Bend> = curve.mapIndexed { at, bend ->
    if (at != index) return@mapIndexed bend
    val least = if (at == 0) 0f else curve[at - 1].from + NEAREST
    val most = if (at == curve.lastIndex) 1f else curve[at + 1].from - NEAREST
    Bend(to.from.coerceIn(minOf(least, most), maxOf(least, most)), to.to.coerceIn(0f, 1f))
}

private const val NEAREST = 0.03f
private const val MOST_POINTS = 8

/** From dark, on the left, to light: how light everything becomes. Fingers add points to the line and pull them. */
@Composable
internal fun CurveField(curve: List<Bend>, channel: Channel, name: String, onEnd: () -> Unit, modifier: Modifier = Modifier, onChange: (List<Bend>) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val current by rememberUpdatedState(curve)
    val change by rememberUpdatedState(onChange)
    val end by rememberUpdatedState(onEnd)
    val line = channel.color ?: colors.onSurface
    Canvas(
        modifier.clip(RoundedCornerShape(14.dp)).background(colors.surface).semantics { contentDescription = name }.pointerInput(channel) {
            val edge = EDGE.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                fun bend(at: Offset) = Bend((at.x - edge) / (size.width - 2 * edge), 1 - (at.y - edge) / (size.height - 2 * edge))
                val place = bend(down.position)
                var bends = current
                var index = bends.indices.minBy { abs(bends[it].from - place.from) + abs(bends[it].to - place.to) * 0.3f }
                if (abs(bends[index].from - place.from) > 0.07f) {
                    if (bends.size >= MOST_POINTS || place.from !in 0f..1f) return@awaitEachGesture
                    index = bends.count { it.from < place.from }
                    bends = bends.take(index) + Bend(place.from, place.to.coerceIn(0f, 1f)) + bends.drop(index)
                    change(bends)
                }
                var gone = false
                drag(down.id) { finger ->
                    finger.consume()
                    val to = bend(finger.position)
                    gone = index in 1 until bends.lastIndex && (to.to < -0.25f || to.to > 1.25f)
                    change(if (gone) bends.filterIndexed { at, _ -> at != index } else pulled(bends, index, to))
                }
                end()
            }
        },
    ) {
        val edge = EDGE.dp.toPx()
        val (wide, high) = size.width - 2 * edge to size.height - 2 * edge
        fun at(from: Float, to: Float) = Offset(edge + from * wide, edge + (1 - to) * high)
        for (quarter in 0..4) {
            drawLine(colors.outlineVariant, at(quarter / 4f, 0f), at(quarter / 4f, 1f), 0.8.dp.toPx())
            drawLine(colors.outlineVariant, at(0f, quarter / 4f), at(1f, quarter / 4f), 0.8.dp.toPx())
        }
        val table = Tones.table(curve)
        val path = Path()
        for (step in 0..STEPS) {
            val from = step.toFloat() / STEPS
            val to = table[(from * (table.size - 1)).toInt()].coerceIn(0f, 1f)
            at(from, to).let { if (step == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) }
        }
        drawPath(path, line, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        curve.forEach { bend ->
            drawCircle(colors.surface, 7.dp.toPx(), at(bend.from, bend.to))
            drawCircle(colors.tertiary, 5.5.dp.toPx(), at(bend.from, bend.to))
        }
    }
}

/** Null for all of them together. */
internal val Channel.color: Color? get() = when (this) { Channel.ALL -> null; Channel.RED -> Color(0xFFD9483B); Channel.GREEN -> Color(0xFF3E9A57); Channel.BLUE -> Color(0xFF3F6FC5) }

private const val EDGE = 12
private const val STEPS = 96
