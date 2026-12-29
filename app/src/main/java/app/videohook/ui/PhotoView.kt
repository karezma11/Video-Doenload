package app.videohook.ui

import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.videohook.edit.Crop
import app.videohook.edit.Painter
import app.videohook.edit.Spot
import app.videohook.edit.snapped
import app.videohook.photo.Aim
import app.videohook.photo.Area
import app.videohook.photo.Erasing
import app.videohook.photo.PhotoState
import app.videohook.photo.PhotoTool
import app.videohook.photo.Pose
import app.videohook.photo.Seen
import app.videohook.photo.Shot
import app.videohook.photo.Stroke as FingerStroke
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** What a finger paints with. [size] is a part of the photo's shorter side while all of it is seen. */
internal data class Brush(val size: Float = 0.08f, val soft: Float = 0.5f, val erase: Boolean = false)

/** What one finger does to the photo. */
private enum class Hand { LOOK, PAINT, TOUCH, AREA, ITEM }

private val PhotoState.hand: Hand get() = when (tool) {
    PhotoTool.ERASE -> if (erasing == Erasing.BRUSH || erasing == Erasing.SPOTS) Hand.PAINT else Hand.TOUCH
    PhotoTool.BACKDROP -> when (aim) { Aim.LOOK -> Hand.LOOK; Aim.TOUCH -> Hand.TOUCH; Aim.BRUSH -> Hand.PAINT }
    PhotoTool.PARTS -> when (area?.kind) {
        null -> Hand.LOOK
        Area.Kind.BRUSH, Area.Kind.FOUND -> Hand.PAINT
        else -> Hand.AREA
    }
    PhotoTool.WORDS, PhotoTool.STICKERS -> Hand.ITEM
    else -> Hand.LOOK
}

/** Where the photo without its border is on the screen, before anyone looks closer. */
private class Place(val left: Float, val top: Float, val width: Float, val height: Float, shot: Shot) {
    /** From the photo as it was taken, counted in its own points, to the screen. */
    val matrix: Matrix = shot.pose.matrix(shot.width.toFloat(), shot.height.toFloat(), width, height).apply { postTranslate(left, top) }
    private val back = Matrix().also { matrix.invert(it) }
    private val wide = shot.width.toFloat()
    private val high = shot.height.toFloat()

    /** The shorter side of the photo on the screen. */
    val side = matrix.mapRadius(minOf(wide, high))

    /** As parts of the photo, and as parts of what is seen of it. */
    fun photo(at: Offset): Offset = floatArrayOf(at.x, at.y).also(back::mapPoints).let { Offset(it[0] / wide, it[1] / high) }

    fun screen(x: Float, y: Float): Offset = floatArrayOf(x * wide, y * high).also(matrix::mapPoints).let { Offset(it[0], it[1]) }

    fun seen(at: Offset) = Offset((at.x - left) / width, (at.y - top) / height)

    companion object {
        fun of(seen: Seen, space: Size): Place {
            val fit = minOf(space.width / seen.picture.width, space.height / seen.picture.height)
            val (wide, high) = seen.picture.width * fit to seen.picture.height * fit
            val edge = if (seen.dressed) seen.shot.rim.width.let { it * minOf(wide, high) / (1 + 2 * it) } else 0f
            return Place((space.width - wide) / 2 + edge, (space.height - high) / 2 + edge, wide - 2 * edge, high - 2 * edge, seen.shot)
        }
    }
}

/** Something on the photo that fingers move: its place, its size as parts of what is seen, and how it gets another place. */
private class Item(val spot: Spot, val width: Float, val height: Float, val put: (Spot) -> (Shot) -> Shot)

private fun items(state: PhotoState, painter: Painter, ratio: Float): List<Item> = when (state.tool) {
    PhotoTool.WORDS -> state.shot.words.mapIndexed { index, words ->
        val (width, height) = painter.part(words, ratio)
        Item(words.rest, width, height) { new -> { shot -> shot.copy(words = shot.words.mapIndexed { at, old -> if (at == index) old.copy(size = words.size).put(0, new) else old }) } }
    }

    PhotoTool.STICKERS -> state.shot.stickers.mapIndexed { index, layer ->
        val (width, height) = layer.size(layer.spot, ratio)
        Item(layer.spot, width, height) { new -> { shot -> shot.copy(stickers = shot.stickers.mapIndexed { at, old -> if (at == index) old.copy(spot = new) else old }) } }
    }

    else -> emptyList()
}

private fun Item.has(at: Offset, ratio: Float): Boolean {
    val turn = -spot.turn * PI.toFloat() / 180
    val (x, y) = (at.x - spot.x) * ratio to at.y - spot.y
    return abs(x * cos(turn) - y * sin(turn)) <= width * ratio / 2 + 0.03f && abs(x * sin(turn) + y * cos(turn)) <= height / 2 + 0.03f
}

/** The photo, which fingers look at from closer by, paint on, and move things around in. */
@Composable
internal fun PhotoView(state: PhotoState, brush: Brush, ratio: Float?, compare: Boolean, actions: PhotoActions, modifier: Modifier = Modifier) {
    val seen = state.seen ?: return
    if (state.tool == PhotoTool.CROP) return CropView(state, seen, ratio, actions, modifier)
    val current by rememberUpdatedState(state)
    val painting by rememberUpdatedState(brush)
    val context = LocalContext.current
    val painter = remember { Painter(context) }
    val zoom = remember(state.shot.id, seen.picture.width.toFloat() / seen.picture.height > 1) { Zoom(MOST) }
    // What a finger has just painted. It stays until the picture shows it.
    val line = remember { mutableStateListOf<Offset>() }
    var touching by remember { mutableStateOf(false) }
    var comparing by remember { mutableStateOf(false) }
    LaunchedEffect(seen) { if (!touching) line.clear() }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier.clipToBounds().testTag("photo")) {
            val space = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
            val place = remember(seen, space) { Place.of(seen, space) }
            val placed by rememberUpdatedState(place)
            zoom.fit(Size(place.width + 1, place.height + 1), space)

            fun unzoomed(at: Offset) = (at - zoom.shift - Offset(space.width / 2, space.height / 2)) / zoom.scale + Offset(space.width / 2, space.height / 2)
            Canvas(
                Modifier.fillMaxSize().pointerInput(state.tool, state.shot.id) {
                    var lastTap = 0L
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        val hand = current.hand
                        val start = unzoomed(down.position)
                        val items = if (hand == Hand.ITEM) items(current, painter, placed.width / placed.height) else emptyList()
                        val picked = if (current.tool == PhotoTool.WORDS) current.words else current.sticker
                        val under = items.indices.lastOrNull { items[it].has(placed.seen(start), placed.width / placed.height) }
                        val held = (picked ?: under)?.let(items::getOrNull)
                        val area = current.area
                        var spot = held?.spot
                        var moved = area
                        var several = false
                        var far = 0f
                        var acting = false
                        touching = true
                        if (hand == Hand.PAINT) {
                            line.clear()
                            line += start
                        }
                        // Holding still shows what the photo was before.
                        if (hand == Hand.LOOK || hand == Hand.TOUCH) {
                            val early = withTimeoutOrNull(HOLD_MS) {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.changes.count { it.pressed } != 1) return@withTimeoutOrNull
                                    if ((event.changes.first().position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull
                                }
                            }
                            if (early == null) {
                                comparing = true
                                while (awaitPointerEvent().changes.any { it.pressed }) Unit
                                comparing = false
                                touching = false
                                return@awaitEachGesture
                            }
                            if ((currentEvent.changes.first().position - down.position).getDistance() > viewConfiguration.touchSlop) far = viewConfiguration.touchSlop + 1
                        }
                        while (currentEvent.changes.any { it.pressed }) {
                            val pressed = currentEvent.changes.count { it.pressed }
                            if (pressed > 1 && !several) {
                                several = true
                                // The first finger didn't mean to paint.
                                if (hand == Hand.PAINT) line.clear()
                            }
                            val event = awaitPointerEvent()
                            val pan = event.calculatePan()
                            far += pan.getDistance()
                            val slow = far <= viewConfiguration.touchSlop && !several
                            if (event.changes.count { it.pressed } > 1) several = true
                            when {
                                hand == Hand.ITEM && held != null && spot != null -> {
                                    if (!slow) {
                                        val by = event.calculateZoom()
                                        spot = spot.copy(
                                            x = spot.x + pan.x / zoom.scale / placed.width, y = spot.y + pan.y / zoom.scale / placed.height,
                                            size = (spot.size * by).coerceIn(SIZES), turn = spot.turn + event.calculateRotation(),
                                        )
                                        acting = true
                                        actions.onChange("move ${picked ?: under}", held.put(spot.copy(x = snapped(spot.x), y = snapped(spot.y), turn = straight(spot.turn))))
                                    }
                                }

                                several && hand == Hand.AREA && moved != null -> {
                                    acting = true
                                    val by = event.calculateZoom()
                                    moved = moved.copy(wide = (moved.wide * by).coerceIn(0.02f, 3f), high = (moved.high * by).coerceIn(0.02f, 3f), turn = moved.turn + event.calculateRotation() * if (current.shot.pose.mirrored) -1 else 1)
                                    actions.onArea(moved)
                                }

                                several -> if (event.changes.any { it.positionChanged() }) zoom.pinch(event.calculateZoom(), pan, event.calculateCentroid(useCurrent = false).takeIf { it != Offset.Unspecified } ?: down.position)
                                slow -> Unit
                                hand == Hand.PAINT -> event.changes.firstOrNull { it.pressed }?.let { line += unzoomed(it.position) }
                                hand == Hand.AREA && moved != null -> {
                                    acting = true
                                    val (from, to) = placed.photo(Offset.Zero) to placed.photo(pan / zoom.scale)
                                    moved = moved.copy(x = (moved.x + to.x - from.x).coerceIn(-0.5f, 1.5f), y = (moved.y + to.y - from.y).coerceIn(-0.5f, 1.5f))
                                    actions.onArea(moved)
                                }

                                zoom.scale > 1 -> zoom.pinch(1f, pan, event.changes.first().position)
                            }
                            event.changes.forEach { it.consume() }
                        }
                        touching = false
                        val tapped = far <= viewConfiguration.touchSlop && !several
                        if (acting) actions.onSettle()
                        when {
                            several -> zoom.settle()
                            hand == Hand.PAINT -> {
                                val size = painting.size / zoom.scale
                                actions.onStroke(FingerStroke(line.toList().thinned().flatMap { at -> placed.photo(at).let { listOf(it.x, it.y) } }.let { if (it.size == 2) it + it else it }, size, painting.soft, painting.erase))
                            }

                            tapped && hand == Hand.TOUCH -> placed.photo(start).let { if (it.x in 0f..1f && it.y in 0f..1f) actions.onTap(it.x, it.y) }
                            tapped && hand == Hand.ITEM -> if (current.tool == PhotoTool.WORDS) actions.onWords(under) else actions.onSticker(under)
                            tapped && hand == Hand.LOOK -> {
                                if (down.uptimeMillis - lastTap < viewConfiguration.doubleTapTimeoutMillis) {
                                    if (zoom.scale > 1) zoom.pinch(0.01f, Offset.Zero, down.position) else zoom.pinch(CLOSER, Offset.Zero, down.position)
                                }
                                lastTap = down.uptimeMillis
                            }
                        }
                    }
                },
            ) {
                withTransform({
                    translate(zoom.shift.x, zoom.shift.y)
                    scale(zoom.scale, zoom.scale, center)
                }) {
                    val whole = Size(seen.picture.width.toFloat(), seen.picture.height.toFloat()).let { it * minOf(size.width / it.width, size.height / it.height) }
                    val corner = Offset((size.width - whole.width) / 2, (size.height - whole.height) / 2)
                    val original = state.original
                    if ((comparing || compare) && original != null) {
                        drawIntoCanvas { canvas ->
                            canvas.save()
                            canvas.clipRect(place.left, place.top, place.left + place.width, place.top + place.height)
                            val matrix = seen.shot.pose.matrix(original.width.toFloat(), original.height.toFloat(), place.width, place.height).apply { postTranslate(place.left, place.top) }
                            canvas.nativeCanvas.drawBitmap(original, matrix, FILTERED)
                            canvas.restore()
                        }
                        return@withTransform
                    }
                    if (seen.shot.isClear) checkers(corner, whole)
                    draw(seen.picture, corner, whole)
                    val plain = state.tool != PhotoTool.PARTS || state.part?.let(state.shot.touches::getOrNull)?.adjust?.isPlain != false
                    if (seen.mask != null && (plain || touching)) {
                        val color = if (state.tool == PhotoTool.BACKDROP) KEPT else GONE
                        drawImage(seen.mask.asImageBitmap(), dstOffset = corner.round(), dstSize = whole.round(), alpha = 0.5f, colorFilter = ColorFilter.tint(color, BlendMode.SrcIn))
                    }
                    if (line.isNotEmpty()) {
                        val path = Path().apply { line.forEachIndexed { at, point -> if (at == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y) }; if (line.size == 1) lineTo(line[0].x + 0.1f, line[0].y) }
                        val color = if (brush.erase) Color.White else if (state.tool == PhotoTool.BACKDROP) KEPT else GONE
                        drawPath(path, color.copy(alpha = 0.45f), style = Stroke((brush.size / zoom.scale * place.side).coerceAtLeast(1f), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    state.area?.takeIf { state.tool == PhotoTool.PARTS }?.let { outline(it, state.shot, place, zoom.scale) }
                    if (state.tool == PhotoTool.ERASE && state.erasing == Erasing.LETTERS) state.letters?.forEachIndexed { index, letters ->
                        val path = Path().apply { letters.corners.chunked(2).forEachIndexed { at, (x, y) -> place.screen(x, y).let { if (at == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }; close() }
                        if (index in state.picked) drawPath(path, GONE.copy(alpha = 0.45f))
                        drawPath(path, Color.White, style = Stroke(3.dp.toPx() / zoom.scale))
                        drawPath(path, GONE, style = Stroke(1.6.dp.toPx() / zoom.scale))
                    }
                }
            }
            // The picture itself follows a moment later. This shows at once where it will be.
            val chosen = (if (state.tool == PhotoTool.WORDS) state.words else state.sticker)?.let { items(state, painter, place.width / place.height).getOrNull(it) }
            if (chosen != null) {
                val (wide, high) = with(LocalDensity.current) { (chosen.width * place.width).toDp() to (chosen.height * place.height).toDp() }
                Box(
                    Modifier.graphicsLayer { translationX = zoom.shift.x; translationY = zoom.shift.y; scaleX = zoom.scale; scaleY = zoom.scale }.fillMaxSize(),
                ) {
                    Box(
                        Modifier.align(Alignment.TopStart)
                            .physicalOffset { _, _, w, h -> (place.left + chosen.spot.x * place.width - w / 2f).roundToInt() to (place.top + chosen.spot.y * place.height - h / 2f).roundToInt() }
                            .rotate(chosen.spot.turn).size(wide, high).border(1.5.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.9f), RoundedCornerShape(8.dp)),
                    )
                }
            }
        }
    }
}

/** All of the photo as it stands, with the frame that chooses a part of it. */
@Composable
private fun CropView(state: PhotoState, seen: Seen, ratio: Float?, actions: PhotoActions, modifier: Modifier) {
    BoxWithConstraints(modifier.padding(14.dp), contentAlignment = Alignment.Center) {
        // The picture from before still shows only the part that was chosen.
        if (seen.shot.pose.crop != Crop.WHOLE) return@BoxWithConstraints
        val fit = minOf(constraints.maxWidth.toFloat() / seen.picture.width, constraints.maxHeight.toFloat() / seen.picture.height)
        val (wide, high) = with(LocalDensity.current) { (seen.picture.width * fit).toDp() to (seen.picture.height * fit).toDp() }
        Box(Modifier.size(wide, high)) {
            Image(seen.picture.asImageBitmap(), null, Modifier.fillMaxSize().background(Color.White), contentScale = ContentScale.FillBounds)
            val pose = state.shot.pose
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Grip(pose.crop, ratio?.let { it / pose.own(state.shot) }) { crop -> actions.onChange("crop") { it.copy(pose = it.pose.copy(crop = crop)) } }
            }
        }
    }
}

/** How many times as wide as high all of the photo is after it was turned. */
internal fun Pose.own(shot: Shot): Float = turned(shot.width, shot.height).let { (wide, high) -> wide.toFloat() / high }

private const val HOLD_MS = 260L
private const val MOST = 10f
private const val CLOSER = 2.6f
private val GONE = Color(0xFFE5392F)
private val KEPT = Color(0xFF2E9E8F)
private val FILTERED = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)

private fun Offset.round() = androidx.compose.ui.unit.IntOffset(x.roundToInt(), y.roundToInt())

private fun Size.round() = IntSize(width.roundToInt().coerceAtLeast(1), height.roundToInt().coerceAtLeast(1))

private fun DrawScope.draw(picture: android.graphics.Bitmap, corner: Offset, whole: Size) =
    drawImage(picture.asImageBitmap(), dstOffset = corner.round(), dstSize = whole.round(), filterQuality = FilterQuality.Medium)

/** Shows that nothing is there. */
private fun DrawScope.checkers(corner: Offset, whole: Size) {
    val step = 10.dp.toPx()
    drawRect(Color.White, corner, whole)
    var y = 0
    while (y * step < whole.height) {
        var x = y % 2
        while (x * step < whole.width) {
            drawRect(Color(0xFFD5DADA), corner + Offset(x * step, y * step), Size(minOf(step, whole.width - x * step), minOf(step, whole.height - y * step)))
            x += 2
        }
        y++
    }
}

/** The lines around an area, which a finger moves. */
private fun DrawScope.outline(area: Area, shot: Shot, place: Place, zoom: Float) {
    val side = minOf(shot.width, shot.height).toFloat()
    val far = hypot(shot.width.toFloat(), shot.height.toFloat())
    val path = android.graphics.Path().apply {
        fun line(y: Float) { moveTo(-far, y); lineTo(far, y) }
        when (area.kind) {
            Area.Kind.CIRCLE -> addOval(-area.wide * side, -area.high * side, area.wide * side, area.high * side, android.graphics.Path.Direction.CW)
            Area.Kind.SLOPE -> { line(-area.high * side); line(0f); line(area.high * side) }
            Area.Kind.BAND -> { line(-area.high * side); line(area.high * side) }
            Area.Kind.BRUSH, Area.Kind.FOUND -> return
        }
        transform(Matrix().apply { setRotate(area.turn); postTranslate(area.x * shot.width, area.y * shot.height); postConcat(place.matrix) })
    }.asComposePath()
    drawPath(path, Color(0x9910181B), style = Stroke(3.2.dp.toPx() / zoom))
    drawPath(path, Color.White, style = Stroke(1.6.dp.toPx() / zoom))
    val middle = place.screen(area.x, area.y)
    drawCircle(Color(0x9910181B), 7.dp.toPx() / zoom, middle)
    drawCircle(Color.White, 5.dp.toPx() / zoom, middle)
}

/** Without points that are so close together that nobody sees a difference. */
internal fun List<Offset>.thinned(): List<Offset> {
    val result = ArrayList<Offset>()
    forEachIndexed { at, point -> if (at == lastIndex || result.isEmpty() || (point - result.last()).getDistance() > 2.5f) result += point }
    return result
}

/** Tells whether a finger is on it. */
internal fun Modifier.holding(onHold: (Boolean) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        onHold(true)
        while (awaitPointerEvent().changes.any { it.pressed }) Unit
        onHold(false)
    }
}
