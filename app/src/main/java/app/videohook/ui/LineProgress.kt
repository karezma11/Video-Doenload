package app.videohook.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Progress as a float riding along a fishing line. It drifts back and forth while [fraction] is
 * unknown, and loses its orange while nothing is [moving].
 */
@Composable
fun LineProgress(fraction: Float?, modifier: Modifier = Modifier, moving: Boolean = true) {
    val position = if (fraction != null) {
        animateFloatAsState(fraction, tween(400), label = "progress").value
    } else {
        val drift by rememberInfiniteTransition(label = "drift").animateFloat(
            initialValue = 0.1f, targetValue = 0.9f,
            animationSpec = infiniteRepeatable(tween(1_400), RepeatMode.Reverse), label = "drift",
        )
        drift
    }
    val track = MaterialTheme.colorScheme.outlineVariant
    val line = MaterialTheme.colorScheme.primary
    val float = if (moving) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    Canvas(
        modifier
            .fillMaxWidth()
            .height(12.dp)
            .semantics {
                progressBarRangeInfo =
                    if (fraction != null) ProgressBarRangeInfo(fraction, 0f..1f) else ProgressBarRangeInfo.Indeterminate
            },
    ) {
        val radius = 4.5.dp.toPx()
        val stroke = 3.dp.toPx()
        fun at(value: Float): Offset {
            val x = radius + (size.width - 2 * radius) * value
            return Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - x else x, center.y)
        }
        drawLine(track, at(0f), at(1f), stroke, StrokeCap.Round)
        if (fraction != null) drawLine(line, at(0f), at(position), stroke, StrokeCap.Round)
        drawCircle(float, radius, at(position))
    }
}
