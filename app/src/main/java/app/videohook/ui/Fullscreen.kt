package app.videohook.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.videohook.R
import app.videohook.player.Loop
import app.videohook.player.NowPlaying
import kotlinx.coroutines.delay

/** Only the video. A tap shows the controls, which leave by themselves while it plays. */
@Composable
internal fun FullscreenPlayer(
    now: NowPlaying, place: State<Long>, actions: PlayerActions, extras: PlayerExtras, onMore: () -> Unit,
    video: @Composable (Modifier) -> Unit,
) {
    var controls by remember { mutableStateOf(true) }
    // Goes up with everything that is done with the controls, so that they stay for the next time.
    var used by remember { mutableStateOf(0) }
    var locked by rememberSaveable { mutableStateOf(false) }
    val zoom = remember(now.id) { Zoom() }
    LaunchedEffect(controls, used, now.playing, now.id, locked) {
        if (controls && (now.playing || locked)) {
            delay(3_500)
            controls = false
        }
    }
    // Nothing gets past it, not even the way back.
    BackHandler(locked) { controls = true }
    val name = stringResource(R.string.player)
    VideoTouch(
        actions,
        Modifier.fillMaxSize().background(Color.Black).semantics {
            onClick(name) {
                controls = !controls
                true
            }
        },
        slides = true, zoom = zoom, locked = locked, onTap = { controls = !controls },
    ) {
        if (now.failure != null) {
            Surface(shape = RoundedCornerShape(16.dp)) { Problem(now.failure, actions) }
        } else {
            video(Modifier.zoomed(zoom, now.shape ?: (16f / 9f)))
        }
        if (now.waiting) Waiting(Color.White)
        AnimatedVisibility(controls && !locked, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
            Column(
                Modifier.fillMaxSize().background(Color(0x73000000)).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        now.track.title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall.anyScript(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (zoom.canFill || zoom.scale > 1f) {
                        Action(if (zoom.scale > 1f) R.drawable.ic_frame else R.drawable.ic_fill, if (zoom.scale > 1f) R.string.zoom_fit else R.string.zoom_fill, tint = Color.White) {
                            used++
                            zoom.toggle()
                        }
                    }
                    Action(R.drawable.ic_lock, R.string.lock, tint = Color.White) { locked = true }
                    Action(R.drawable.ic_more, R.string.more, tint = Color.White, onClick = onMore)
                    Action(R.drawable.ic_fullscreen_exit, R.string.fullscreen_exit, tint = Color.White) { actions.onFullscreen(false) }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Controls(now, place, actions, Color.White, Modifier.fillMaxWidth())
                    // Only a picture that stands still can be looked at closely.
                    if (!now.playing && now.shape != null) Frames(actions.film)
                }
                Column {
                    extras.film.loop?.let { LoopBar(it, actions.film, Color.White) }
                    Timeline(now, place, extras.film.loop, actions, Modifier.fillMaxWidth(), Color.White)
                }
            }
        }
        // Above the line of time while that is there.
        val below = if (!controls || locked) 24.dp else if (extras.film.loop != null) 140.dp else 92.dp
        CaptionLine(extras, actions.position, 20.sp, Modifier.padding(start = 40.dp, end = 40.dp, bottom = below))
        NoticeLine(actions.notices, Modifier.padding(top = if (locked) 104.dp else 40.dp))
        // Away from the captions.
        AnimatedVisibility(controls && locked, Modifier.align(Alignment.TopCenter).padding(top = 40.dp), enter = fadeIn(), exit = fadeOut()) {
            Pill(R.drawable.ic_unlock, stringResource(R.string.unlock)) { locked = false }
        }
    }
}

@Composable
private fun Pill(icon: Int, text: String, onClick: () -> Unit) = Row(
    Modifier.background(Color(0xCC10181B), CircleShape).clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 20.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    Icon(painterResource(icon), contentDescription = null, tint = Color.White)
    Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge)
}

/** One picture back, saving the one on the screen, and one picture further. */
@Composable
private fun Frames(actions: FilmActions) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Row(Modifier.background(Color(0x99000000), CircleShape).padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Action(R.drawable.ic_step_back, R.string.frame_back, tint = Color.White) { actions.onStep(-1) }
        Action(R.drawable.ic_camera, R.string.frame_save, tint = Color.White, onClick = actions.onSavePicture)
        Action(R.drawable.ic_step_forward, R.string.frame_forward, tint = Color.White) { actions.onStep(1) }
    }
}

/** For the part that is repeated: where it begins and ends. Both are marked while it plays. */
@Composable
internal fun LoopBar(loop: Loop, actions: FilmActions, color: Color, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    @Composable
    fun mark(name: Int, atMs: Long?, onClick: () -> Unit) = Text(
        facts(stringResource(name), atMs?.let { timeText((it / 1000).toInt()) }), color = color, style = MaterialTheme.typography.labelLarge, maxLines = 1,
        modifier = Modifier.background(color.copy(alpha = if (atMs == null) 0.24f else 0.12f), CircleShape).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
    )
    mark(R.string.loop_from, loop.fromMs, actions.onLoopFrom)
    Box(Modifier.width(8.dp))
    mark(R.string.loop_to, loop.toMs, actions.onLoopTo)
    Box(Modifier.weight(1f))
    Action(R.drawable.ic_close, R.string.loop_off, tint = color, onClick = actions.onLoopOff)
}

/** The same on the line of time. */
@Composable
internal fun BoxScope.LoopMarks(loop: Loop, lengthMs: Long, color: Color) = listOfNotNull(loop.fromMs, loop.toMs).forEach { at ->
    // Pushes the mark along the whole line, whichever way the language runs.
    Box(Modifier.align(BiasAbsoluteAlignment((at.toFloat() / lengthMs).coerceIn(0f, 1f) * 2 - 1, 0f)).requiredSize(3.dp, 14.dp).background(color, RoundedCornerShape(2.dp)))
}
