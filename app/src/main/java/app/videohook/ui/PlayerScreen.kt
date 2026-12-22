package app.videohook.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.videohook.R
import app.videohook.player.NowPlaying
import app.videohook.player.PlayFailure
import kotlinx.coroutines.delay

class PlayerActions(
    val onToggle: () -> Unit = {},
    val onSeek: (positionMs: Long) -> Unit = {},
    val onBack: () -> Unit = {},
    val onForward: () -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onSpeed: (Float) -> Unit = {},
    val onFullscreen: (Boolean) -> Unit = {},
    /** Offers the qualities of the streamed page that is playing. */
    val onDownload: (page: String) -> Unit = {},
    val onOpen: () -> Unit = {},
    val onHide: () -> Unit = {},
    val onStop: () -> Unit = {},
)

private val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/** The whole player. [video] draws the moving picture into the space it is given. */
@Composable
fun PlayerScreen(now: NowPlaying, fullscreen: Boolean, actions: PlayerActions, video: @Composable (Modifier) -> Unit) {
    if (fullscreen) FullscreenPlayer(now, actions, video) else PagePlayer(now, actions, video)
}

@Composable
private fun PagePlayer(now: NowPlaying, actions: PlayerActions, video: @Composable (Modifier) -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                Action(R.drawable.ic_collapse, R.string.player_hide, onClick = actions.onHide)
                Text(
                    stringResource(R.string.player),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Action(R.drawable.ic_close, R.string.player_close, onClick = actions.onStop)
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                val frame = Modifier.clip(RoundedCornerShape(16.dp))
                when {
                    now.failure != null -> Problem(now.failure, actions)
                    now.shape != null -> Box(frame.background(Color.Black).aspectRatio(now.shape), contentAlignment = Alignment.Center) {
                        video(Modifier.fillMaxSize())
                        if (now.waiting) Waiting(Color.White)
                    }

                    else -> Box(contentAlignment = Alignment.Center) {
                        // Tells the player where to draw before it knows that there is a picture. Hidden behind the rest.
                        video(Modifier.size(1.dp))
                        Picture(now.picture, frame.fillMaxWidth().aspectRatio(16f / 9f), icon = R.drawable.ic_note)
                        if (now.waiting && now.picture == null) Waiting(MaterialTheme.colorScheme.primary)
                        if (now.waiting && now.picture != null) {
                            Box(Modifier.background(Color(0x73000000), CircleShape).padding(8.dp)) { Waiting(Color.White) }
                        }
                    }
                }
            }
            Text(
                now.title,
                style = MaterialTheme.typography.titleMedium.anyScript(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.column(),
            )
            Text(
                // Both are the name of the site until the page was looked at.
                now.author.takeIf { it != now.title }.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.column().padding(top = 2.dp),
            )
            Timeline(now, actions, Modifier.column().padding(top = 10.dp))
            Controls(now, actions, MaterialTheme.colorScheme.onSurface, Modifier.column().padding(top = 8.dp))
            Row(Modifier.column().padding(top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Speed(now.speed, actions.onSpeed)
                Box(Modifier.weight(1f))
                now.page?.let { page -> Action(R.drawable.ic_download, R.string.download) { actions.onDownload(page) } }
                if (now.shape != null) Action(R.drawable.ic_fullscreen, R.string.fullscreen) { actions.onFullscreen(true) }
            }
        }
    }
}

/** Only the video. A tap shows the controls, which leave by themselves while it plays. */
@Composable
private fun FullscreenPlayer(now: NowPlaying, actions: PlayerActions, video: @Composable (Modifier) -> Unit) {
    var controls by remember { mutableStateOf(true) }
    LaunchedEffect(controls, now.playing, now.id) {
        if (controls && now.playing) {
            delay(3_500)
            controls = false
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = stringResource(R.string.player)) { controls = !controls },
        contentAlignment = Alignment.Center,
    ) {
        if (now.failure != null) {
            Surface(shape = RoundedCornerShape(16.dp)) { Problem(now.failure, actions) }
        } else {
            video(Modifier.aspectRatio(now.shape ?: (16f / 9f)))
        }
        if (now.waiting) Waiting(Color.White)
        AnimatedVisibility(controls, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
            Column(
                Modifier.fillMaxSize().background(Color(0x73000000)).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        now.title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall.anyScript(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Action(R.drawable.ic_fullscreen_exit, R.string.fullscreen_exit, tint = Color.White) { actions.onFullscreen(false) }
                }
                Controls(now, actions, Color.White, Modifier.fillMaxWidth())
                Timeline(now, actions, Modifier.fillMaxWidth(), Color.White)
            }
        }
    }
}

@Composable
private fun Waiting(color: Color) = CircularProgressIndicator(Modifier.size(40.dp), color = color, strokeWidth = 3.dp)

@Composable
private fun Problem(failure: PlayFailure, actions: PlayerActions) {
    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            when (failure.site) {
                null -> stringResource(R.string.error_play)
                app.videohook.engine.Failure.UNSUPPORTED -> stringResource(R.string.error_play_site)
                else -> failureText(LocalResources.current, failure.site)
            },
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = actions.onToggle) { Text(stringResource(R.string.retry)) }
    }
}

/** Time runs from left to right in every language, like the buttons of a real player. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Timeline(now: NowPlaying, actions: PlayerActions, modifier: Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val length = now.durationMs
        var dragged by remember(now.id) { mutableStateOf(false) }
        var target by remember(now.id) { mutableFloatStateOf(0f) }
        val position = if (dragged) target.toLong() else now.positionMs
        val name = stringResource(R.string.position)
        val spoken = timeText((position / 1000).toInt())
        val thumb = if (color == Color.White) color else MaterialTheme.colorScheme.primary
        Column(modifier) {
            Slider(
                value = if (length == null) 0f else position.toFloat().coerceAtMost(length.toFloat()),
                onValueChange = {
                    dragged = true
                    target = it
                },
                onValueChangeFinished = {
                    actions.onSeek(target.toLong())
                    dragged = false
                },
                valueRange = 0f..(length ?: 1L).toFloat(),
                enabled = length != null,
                thumb = { Box(Modifier.size(14.dp).background(thumb, CircleShape)) },
                track = { state ->
                    val done = if (length == null) 0f else state.value / length
                    Box(Modifier.fillMaxWidth().height(3.dp).background(color.copy(alpha = 0.25f), CircleShape)) {
                        Box(Modifier.fillMaxWidth(done.coerceIn(0f, 1f)).height(3.dp).background(thumb, CircleShape))
                    }
                },
                modifier = Modifier.height(36.dp).semantics {
                    contentDescription = name
                    stateDescription = spoken
                },
            )
            Row(Modifier.fillMaxWidth()) {
                Text(spoken, style = MaterialTheme.typography.bodySmall, color = color, modifier = Modifier.weight(1f))
                Text(
                    length?.let { timeText((it / 1000).toInt()) } ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = color,
                )
            }
        }
    }

@Composable
private fun Controls(now: NowPlaying, actions: PlayerActions, color: Color, modifier: Modifier) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(modifier, horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Action(R.drawable.ic_previous, R.string.previous, Modifier.size(52.dp), enabled = now.hasPrevious || now.positionMs > 3_000, tint = color, onClick = actions.onPrevious)
            Jump(R.drawable.ic_rewind, R.string.rewind, color, actions.onBack)
            FilledIconButton(onClick = actions.onToggle, modifier = Modifier.size(68.dp), shape = CircleShape) {
                Icon(
                    painterResource(if (now.playing) R.drawable.ic_pause else R.drawable.ic_play),
                    stringResource(if (now.playing) R.string.pause else R.string.play),
                    Modifier.size(32.dp),
                )
            }
            Jump(R.drawable.ic_forward, R.string.forward, color, actions.onForward)
            Action(R.drawable.ic_next, R.string.next, Modifier.size(52.dp), enabled = now.hasNext, tint = color, onClick = actions.onNext)
        }
    }

/** Ten seconds back or forward, with the number inside the arrow. */
@Composable
private fun Jump(icon: Int, label: Int, color: Color, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(52.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), stringResource(label), Modifier.size(34.dp), tint = color)
            Text("10", fontSize = 9.sp, lineHeight = 9.sp, color = color, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 3.dp))
        }
    }
}

@Composable
private fun Speed(speed: Float, onSpeed: (Float) -> Unit) {
    var open by remember { mutableStateOf(false) }
    fun text(value: Float) = "${if (value % 1f == 0f) value.toInt().toString() else value.toString()}x"
    Box {
        TextButton(onClick = { open = true }) { Text("${stringResource(R.string.speed_label)} ${text(speed)}") }
        DropdownMenu(open, onDismissRequest = { open = false }, shape = RoundedCornerShape(14.dp)) {
            speeds.forEach { value ->
                DropdownMenuItem(
                    text = { Text(text(value), color = if (value == speed) MaterialTheme.colorScheme.primary else Color.Unspecified) },
                    onClick = {
                        open = false
                        onSpeed(value)
                    },
                )
            }
        }
    }
}

/** What is playing, above the page buttons. A tap opens the whole player. */
@Composable
fun MiniPlayer(now: NowPlaying, actions: PlayerActions) {
    Column(Modifier.background(MaterialTheme.colorScheme.surface).clickable(onClickLabel = stringResource(R.string.player), onClick = actions.onOpen)) {
        val length = now.durationMs
        // Fills the same way as the line in the whole player.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.outlineVariant)) {
                if (length != null) {
                    Box(Modifier.fillMaxWidth((now.positionMs.toFloat() / length).coerceIn(0f, 1f)).height(2.dp).background(MaterialTheme.colorScheme.primary))
                }
            }
        }
        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Picture(now.picture, Modifier.width(64.dp).height(40.dp).clip(RoundedCornerShape(8.dp)), icon = if (now.shape != null || now.page != null) R.drawable.ic_library else R.drawable.ic_note)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    now.title,
                    style = MaterialTheme.typography.titleSmall.anyScript(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    if (now.failure != null) stringResource(R.string.error_play_short) else now.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (now.failure != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (now.waiting && now.playing) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) }
            } else {
                Action(if (now.playing) R.drawable.ic_pause else R.drawable.ic_play, if (now.playing) R.string.pause else R.string.play, onClick = actions.onToggle)
            }
            Action(R.drawable.ic_close, R.string.player_close, tint = MaterialTheme.colorScheme.onSurfaceVariant, onClick = actions.onStop)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
