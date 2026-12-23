package app.videohook.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.videohook.Notice
import app.videohook.R
import app.videohook.engine.Captions
import app.videohook.engine.Cue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

/** Something that goes from 0 to 1, such as the volume. */
class Dial(val read: () -> Float = { 0f }, val write: (Float) -> Unit = {})

private data class Turned(val volume: Boolean, val level: Float)

/**
 * What touching a video does. Two quick taps go ten seconds back on the left half, and forward on
 * the right one. With [slides], a finger that moves up or down there changes the brightness and the
 * volume. Left and right are the same in every language, like on the line of time.
 */
@Composable
fun VideoTouch(actions: PlayerActions, modifier: Modifier = Modifier, slides: Boolean = false, onTap: () -> Unit = {}, content: @Composable BoxScope.() -> Unit) {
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
    val touch = Modifier.pointerInput(Unit) {
        detectTapGestures(
            onTap = { tap() },
            onDoubleTap = { place ->
                val forward = place.x > size.width / 2
                if (forward) act.onForward() else act.onBack()
                jump = forward to System.nanoTime()
            },
        )
    }
    val slide = if (!slides) Modifier else Modifier.pointerInput(Unit) {
        var volume = false
        var level = -1f
        detectVerticalDragGestures(
            onDragStart = { place ->
                volume = place.x > size.width / 2
                // The system's own bars come in from the edges.
                val edge = EDGE.toPx()
                level = if (place.y in edge..size.height - edge) (if (volume) act.volume else act.brightness).read() else -1f
            },
            onVerticalDrag = { change, amount ->
                if (level >= 0) {
                    change.consume()
                    level = (level - amount / (size.height * 0.8f)).coerceIn(0f, 1f)
                    (if (volume) act.volume else act.brightness).write(level)
                    turned = Turned(volume, level)
                }
            },
        )
    }
    Box(modifier.then(touch).then(slide), contentAlignment = Alignment.Center) {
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
            val level = remember { mutableStateOf(Turned(true, 0f)) }
            turned?.let { level.value = it }
            AnimatedVisibility(turned != null, Modifier.align(Alignment.TopCenter).padding(top = 28.dp), fadeIn(), fadeOut()) {
                Row(Modifier.background(Shade, CircleShape).padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Icon(
                        painterResource(if (level.value.volume) R.drawable.ic_volume else R.drawable.ic_brightness),
                        stringResource(if (level.value.volume) R.string.volume else R.string.brightness), tint = Color.White,
                    )
                    Box(Modifier.width(140.dp).height(4.dp).background(Color(0x55FFFFFF), CircleShape)) {
                        Box(Modifier.fillMaxWidth(level.value.level).height(4.dp).background(Color.White, CircleShape))
                    }
                }
            }
        }
    }
}

private val EDGE = 40.dp
private val Shade = Color(0x99000000)

/** What is said at the moment, over the lower part of a video. */
@Composable
fun BoxScope.CaptionLine(cues: List<Cue>, position: () -> Long, size: TextUnit, modifier: Modifier = Modifier) {
    if (cues.isEmpty()) return
    val text by produceState<String?>(null, cues) {
        while (true) {
            value = Captions.at(cues, position())
            delay(100)
        }
    }
    text?.let {
        Text(
            it,
            color = Color.White,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = size, lineHeight = size * 1.45f, textDirection = TextDirection.Content, textAlign = TextAlign.Center),
            modifier = modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp).background(Color(0xB3000000), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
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
