package app.videohook.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.edit.Crop
import app.videohook.edit.Dress
import app.videohook.edit.Tune
import kotlin.math.abs

/** Which sides of a frame a finger holds. All of them move it as a whole. */
internal data class Sides(val left: Boolean, val top: Boolean, val right: Boolean, val bottom: Boolean)

/** [crop] after a finger has pulled [sides] of it by these parts of the picture. With a [shape], a part of the width per part of the height, it keeps that. */
internal fun pulled(crop: Crop, sides: Sides, x: Float, y: Float, shape: Float?): Crop {
    if (sides.left && sides.right && sides.top && sides.bottom) {
        val left = (crop.left + x).coerceIn(0f, (1 - crop.width).coerceAtLeast(0f))
        val top = (crop.top + y).coerceIn(0f, (1 - crop.height).coerceAtLeast(0f))
        return Crop(left, top, left + crop.width, top + crop.height)
    }
    val left = if (sides.left) (crop.left + x).coerceIn(0f, (crop.right - Crop.LEAST).coerceAtLeast(0f)) else crop.left
    val top = if (sides.top) (crop.top + y).coerceIn(0f, (crop.bottom - Crop.LEAST).coerceAtLeast(0f)) else crop.top
    val right = if (sides.right) (crop.right + x).coerceIn((crop.left + Crop.LEAST).coerceAtMost(1f), 1f) else crop.right
    val bottom = if (sides.bottom) (crop.bottom + y).coerceIn((crop.top + Crop.LEAST).coerceAtMost(1f), 1f) else crop.bottom
    if (shape == null) return Crop(left, top, right, bottom)
    // The opposite sides stay where they are, and the smaller change decides.
    val roomX = if (sides.left) crop.right else 1 - crop.left
    val roomY = if (sides.top) crop.bottom else 1 - crop.top
    val wanted = if (sides.left || sides.right) right - left else (bottom - top) * shape
    val wide = wanted.coerceIn(maxOf(Crop.LEAST, Crop.LEAST * shape), maxOf(minOf(roomX, roomY * shape), maxOf(Crop.LEAST, Crop.LEAST * shape)))
    val high = wide / shape
    return Crop(if (sides.left) crop.right - wide else crop.left, if (sides.top) crop.bottom - high else crop.top, if (sides.left) crop.right else crop.left + wide, if (sides.top) crop.bottom else crop.top + high)
}

private enum class Aspect(val title: Int, val ratio: Float?) {
    FREE(R.string.crop_free, null), TALL(R.string.shape_tall, 9 / 16f), PORTRAIT(R.string.shape_portrait, 4 / 5f), SQUARE(R.string.shape_square, 1f), WIDE(R.string.shape_wide, 16 / 9f)
}

/** Turns [picture], puts it into a mirror, and chooses a part of it. The picture is as it was filmed, and [dress] is what was chosen before. */
@Composable
internal fun CropScreen(picture: Bitmap, dress: Dress, onDone: (Dress) -> Unit, onClose: () -> Unit) {
    var chosen by remember { mutableStateOf(dress) }
    var aspect by remember { mutableStateOf(Aspect.FREE) }
    val shown = remember(chosen.turns, chosen.mirrored) { chosen.copy(crop = Crop.WHOLE, tune = Tune.NONE).on(picture).asImageBitmap() }
    val own = shown.width.toFloat() / shown.height
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().height(56.dp).padding(start = 6.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Action(R.drawable.ic_close, R.string.cancel, onClick = onClose)
                Text(stringResource(R.string.clip_crop), Modifier.weight(1f).padding(horizontal = 6.dp), style = MaterialTheme.typography.titleLarge)
                Button(onClick = { onDone(chosen) }, shape = RoundedCornerShape(14.dp)) { Text(stringResource(R.string.editor_done), style = MaterialTheme.typography.titleSmall) }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.aspectRatio(own)) {
                    Image(shown, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Grip(chosen.crop, aspect.ratio?.let { it / own }) { chosen = chosen.copy(crop = it) } }
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                Aspect.entries.forEach { entry ->
                    Choice(stringResource(entry.title), entry == aspect) {
                        aspect = entry
                        entry.ratio?.let { chosen = chosen.copy(crop = chosen.crop.shaped(it, own)) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center) {
                Tap(R.drawable.ic_turn, R.string.crop_turn) {
                    chosen = chosen.turned()
                    // What was tall is wide now.
                    aspect = Aspect.FREE
                }
                Tap(R.drawable.ic_mirror, R.string.crop_mirror) { chosen = chosen.flipped() }
                Tap(R.drawable.ic_undo, R.string.crop_reset, chosen.copy(tune = Tune.NONE) != Dress.NONE) {
                    chosen = Dress(tune = chosen.tune)
                    aspect = Aspect.FREE
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** The frame that a finger pulls. [shape] is how much of the width it takes for each part of the height. */
@Composable
internal fun Grip(crop: Crop, shape: Float?, onChange: (Crop) -> Unit) {
    val current by rememberUpdatedState(crop)
    val kept by rememberUpdatedState(shape)
    Canvas(
        Modifier.fillMaxSize().testTag("crop").pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val near = 30.dp.toPx()
                val (x, y) = down.position
                val now = current
                // Small frames have to leave room for being moved.
                val across = minOf(near, now.width * size.width / 3)
                val along = minOf(near, now.height * size.height / 3)
                val sides = Sides(
                    left = x < now.left * size.width + across && abs(x - now.left * size.width) < near * 1.5f,
                    top = y < now.top * size.height + along && abs(y - now.top * size.height) < near * 1.5f,
                    right = x > now.right * size.width - across && abs(x - now.right * size.width) < near * 1.5f,
                    bottom = y > now.bottom * size.height - along && abs(y - now.bottom * size.height) < near * 1.5f,
                ).let { if (it == Sides(false, false, false, false)) Sides(true, true, true, true) else it }
                down.consume()
                drag(down.id) { change ->
                    change.consume()
                    onChange(pulled(now, sides, (change.position.x - x) / size.width, (change.position.y - y) / size.height, kept))
                }
            }
        },
    ) {
        val from = Offset(crop.left * size.width, crop.top * size.height)
        val part = Size(crop.width * size.width, crop.height * size.height)
        val dim = Color(0xA610181B)
        drawRect(dim, Offset.Zero, Size(size.width, from.y))
        drawRect(dim, Offset(0f, from.y + part.height), Size(size.width, size.height - from.y - part.height))
        drawRect(dim, Offset(0f, from.y), Size(from.x, part.height))
        drawRect(dim, Offset(from.x + part.width, from.y), Size(size.width - from.x - part.width, part.height))
        for (third in 1..2) {
            drawLine(Color.White.copy(alpha = 0.45f), Offset(from.x + part.width * third / 3, from.y), Offset(from.x + part.width * third / 3, from.y + part.height), 0.8.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.45f), Offset(from.x, from.y + part.height * third / 3), Offset(from.x + part.width, from.y + part.height * third / 3), 0.8.dp.toPx())
        }
        drawRect(Color.White, from, part, style = Stroke(1.5.dp.toPx()))
        val arm = minOf(20.dp.toPx(), part.width / 3, part.height / 3)
        val thick = 4.dp.toPx()
        for (right in listOf(false, true)) for (low in listOf(false, true)) {
            val corner = Offset(if (right) from.x + part.width else from.x, if (low) from.y + part.height else from.y)
            drawLine(Color.White, corner, corner + Offset(if (right) -arm else arm, 0f), thick, StrokeCap.Round)
            drawLine(Color.White, corner, corner + Offset(0f, if (low) -arm else arm), thick, StrokeCap.Round)
        }
    }
}
