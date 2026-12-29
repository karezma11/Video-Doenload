package app.videohook.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.media3.common.text.Cue
import app.videohook.Notice
import app.videohook.R
import app.videohook.engine.Captions
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

/** Something that goes from 0 to 1, such as the volume. What starts at 1 can go on to [most]. */
class Dial(val read: () -> Float = { 0f }, val write: (Float) -> Unit = {}, val most: Float = 1f)

private enum class Turning(val icon: Int, val title: Int) {
    VOLUME(R.drawable.ic_volume, R.string.volume), BRIGHTNESS(R.drawable.ic_brightness, R.string.brightness), ZOOM(R.drawable.ic_fill, R.string.zoom_fill)
}

/** [level] is 1 where nothing is changed, or where it usually ends. */
private data class Turned(val what: Turning, val level: Float, val most: Float)

/**
 * What touching a video does. Two quick taps go ten seconds back on the left half, and forward on
 * the right one. With [slides], a finger that moves up or down there changes the brightness and the
 * volume. Two fingers change the [zoom]. Left and right are the same in every language, like on the
 * line of time. While it is [locked], only a tap does something.
 */
@Composable
fun VideoTouch(
    actions: PlayerActions, modifier: Modifier = Modifier, slides: Boolean = false, zoom: Zoom? = null, locked: Boolean = false, onTap: () -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val act by rememberUpdatedState(actions)
    val tap by rememberUpdatedState(onTap)
    var jump by remember { mutableStateOf<Pair<Boolean, Long>?>(null) }
    var turned by remember { mutableStateOf<Turned?>(null) }
    LaunchedEffect(jump) {
        delay(650)
        jump = null
    }
    LaunchedEffect(turned) {
        delay(900)
        turned = null
    }
    val touch = if (locked) Modifier.pointerInput(Unit) { detectTapGestures { tap() } } else Modifier.pointerInput(Unit) {
        detectTapGestures(
            onTap = { tap() },
            onDoubleTap = { place ->
                val forward = place.x > size.width / 2
                if (forward) act.onForward() else act.onBack()
                jump = forward to System.nanoTime()
            },
        )
    }
    val slide = if (!slides || locked) Modifier else Modifier.pointerInput(Unit) {
        var volume = false
        var level = -1f
        var most = 1f
        detectVerticalDragGestures(
            onDragStart = { place ->
                volume = place.x > size.width / 2
                // The system's own bars come in from the edges.
                val edge = EDGE.toPx()
                val dial = if (volume) act.volume else act.brightness
                level = if (place.y in edge..size.height - edge) dial.read() else -1f
                // Nobody should get there with a slide that began low.
                most = if (level > 0.99f) dial.most else 1f
            },
            onVerticalDrag = { change, amount ->
                if (level >= 0) {
                    change.consume()
                    level = (level - amount / (size.height * 0.8f)).coerceIn(0f, most)
                    (if (volume) act.volume else act.brightness).write(level)
                    turned = Turned(if (volume) Turning.VOLUME else Turning.BRIGHTNESS, level, most)
                }
            },
        )
    }
    val pinch = if (zoom == null || locked) Modifier else Modifier.pointerInput(zoom) {
        fun show() {
            turned = Turned(Turning.ZOOM, zoom.scale, Zoom.MOST)
        }
        detectPinch(
            onPinch = { by, pan, center ->
                zoom.pinch(by, pan, center)
                show()
            },
            onEnd = {
                zoom.settle()
                show()
            },
        )
    }
    Box(modifier.then(touch).then(slide).then(pinch), contentAlignment = Alignment.Center) {
        content()
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            val side = remember { mutableStateOf(true) }
            jump?.let { side.value = it.first }
            AnimatedVisibility(jump != null, Modifier.align(if (side.value) Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = 28.dp), fadeIn(), fadeOut()) {
                Box(Modifier.size(64.dp).background(Shade, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(if (side.value) R.drawable.ic_forward else R.drawable.ic_rewind), stringResource(if (side.value) R.string.forward else R.string.rewind), Modifier.size(38.dp), tint = Color.White)
                    Text("10", color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 3.dp))
                }
            }
            val level = remember { mutableStateOf(Turned(Turning.VOLUME, 0f, 1f)) }
            turned?.let { level.value = it }
            AnimatedVisibility(turned != null, Modifier.align(Alignment.TopCenter).padding(top = 28.dp), fadeIn(), fadeOut()) {
                Row(Modifier.background(Shade, CircleShape).padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    val (what, now, most) = level.value
                    Icon(painterResource(what.icon), stringResource(what.title), tint = Color.White)
                    Box(Modifier.width(140.dp).height(4.dp).background(Color(0x55FFFFFF), CircleShape)) {
                        Box(Modifier.fillMaxWidth((now / most).coerceIn(0f, 1f)).height(4.dp).background(if (what == Turning.VOLUME && now > 1.005f) Loud else Color.White, CircleShape))
                    }
                    Text("${(now * 100).roundToInt()}%", color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.widthIn(min = 34.dp))
                }
            }
        }
    }
}

private val EDGE = 40.dp
private val Shade = Color(0x99000000)

/** For more than the file has. */
private val Loud = Color(0xFFF2B45A)

/** What is said at the moment, over the lower part of a video. It comes from the video itself, from its site, or from a file. */
@Composable
fun BoxScope.CaptionLine(extras: PlayerExtras, position: () -> Long, usual: TextUnit, modifier: Modifier = Modifier) {
    val size = usual * extras.choices.captionSize
    val (cues, late) = extras.subtitles.run { cues to delayMs }
    if (cues.isEmpty()) {
        extras.film.cues.mapNotNull { it.text?.toString()?.trim()?.ifEmpty { null } }.takeIf { it.isNotEmpty() }?.let { Caption(it.joinToString("\n"), size, modifier) }
        // The subtitles of many discs are pictures.
        extras.film.cues.forEach { cue -> cue.bitmap?.let { DrawnCaption(cue, it) } }
        return
    }
    val text by produceState<String?>(null, cues, late) {
        while (true) {
            value = Captions.at(cues, position() - late)
            delay(100)
        }
    }
    text?.let { Caption(it, size, modifier) }
}

@Composable
private fun DrawnCaption(cue: Cue, bitmap: Bitmap) {
    if (cue.size == Cue.DIMEN_UNSET || cue.position == Cue.DIMEN_UNSET || cue.line == Cue.DIMEN_UNSET) return
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth * cue.size
        val height = if (cue.bitmapHeight != Cue.DIMEN_UNSET) maxHeight * cue.bitmapHeight else width * bitmap.height / bitmap.width
        // Which part of the picture is at the place.
        fun part(anchor: Int) = when (anchor) {
            Cue.ANCHOR_TYPE_MIDDLE -> 0.5f
            Cue.ANCHOR_TYPE_END -> 1f
            else -> 0f
        }
        Image(
            remember(bitmap) { bitmap.asImageBitmap() }, contentDescription = null, contentScale = ContentScale.FillBounds,
            modifier = Modifier.size(width, height).absoluteOffset(maxWidth * cue.position - width * part(cue.positionAnchor), maxHeight * cue.line - height * part(cue.lineAnchor)),
        )
    }
}

@Composable
private fun BoxScope.Caption(text: String, size: TextUnit, modifier: Modifier) {
    Text(
        text,
        color = Color.White,
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = size, lineHeight = size * 1.45f, textDirection = TextDirection.Content, textAlign = TextAlign.Center),
        modifier = modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp).background(Color(0xB3000000), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Says what the player did by itself, for a moment. */
@Composable
fun BoxScope.NoticeLine(notices: Flow<Notice>, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf<Notice?>(null) }
    var last by remember { mutableStateOf<Notice>(Notice.Skipped) }
    LaunchedEffect(notices) {
        notices.collect {
            last = it
            shown = it
        }
    }
    LaunchedEffect(shown) {
        delay(3_500)
        shown = null
    }
    AnimatedVisibility(shown != null, modifier.align(Alignment.TopCenter).padding(12.dp), fadeIn(), fadeOut()) {
        Text(
            when (val notice = last) {
                Notice.Skipped -> stringResource(R.string.notice_skipped)
                is Notice.Continued -> stringResource(R.string.notice_continued, "\u2068${timeText((notice.positionMs / 1000).toInt())}\u2069")
            },
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.background(Color(0xCC10181B), CircleShape).padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}
