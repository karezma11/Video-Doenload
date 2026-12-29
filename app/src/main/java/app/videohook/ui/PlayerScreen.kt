package app.videohook.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.videohook.Notice
import app.videohook.R
import app.videohook.data.Lyrics
import app.videohook.data.PhoneSongs
import app.videohook.data.Sound
import app.videohook.engine.CaptionTrack
import app.videohook.player.NowPlaying
import app.videohook.player.PlayFailure
import app.videohook.player.Queued
import app.videohook.player.Repeat
import app.videohook.player.Track
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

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
    val onShuffle: (Boolean) -> Unit = {},
    val onRepeat: (Repeat) -> Unit = {},
    val onFavorite: (Track) -> Unit = {},
    /** Asks for a playlist to add them to. */
    val onAdd: (List<Track>) -> Unit = {},
    /** Goes to a place in the queue. */
    val onJump: (index: Int) -> Unit = {},
    val onRemove: (index: Int) -> Unit = {},
    val onMove: (from: Int, to: Int) -> Unit = { _, _ -> },
    val onOpen: () -> Unit = {},
    val onHide: () -> Unit = {},
    val onStop: () -> Unit = {},
    val onSleepAfter: (minutes: Int) -> Unit = {},
    val onSleepAtEnd: () -> Unit = {},
    val onSleepOff: () -> Unit = {},
    val onSound: (Sound) -> Unit = {},
    val onEndless: (Boolean) -> Unit = {},
    /** Asks the site which subtitles it has. */
    val onLookForCaptions: () -> Unit = {},
    val onCaptions: (CaptionTrack?) -> Unit = {},
    /** Leaves the video in a small window. */
    val onFloat: () -> Unit = {},
    val onCut: (Track) -> Unit = {},
    val onEdit: (Track) -> Unit = {},
    val findLyrics: suspend (Track) -> Lyrics? = { null },
    /** Where it is right now, for what has to be on time. */
    val position: () -> Long = { 0 },
    val notices: Flow<Notice> = emptyFlow(),
    val volume: Dial = Dial(),
    val brightness: Dial = Dial(),
)

/** The whole player. [video] draws the moving picture into the space it is given. */
@Composable
fun PlayerScreen(
    now: NowPlaying,
    favorite: Boolean,
    queue: Flow<List<Queued>>,
    fullscreen: Boolean,
    actions: PlayerActions,
    extras: PlayerExtras = PlayerExtras(),
    video: @Composable (Modifier) -> Unit,
) {
    var more by rememberSaveable { mutableStateOf(false) }
    // Moves all the time while something plays. Only what shows it follows, so that the rest isn't made again and again.
    val place = rememberUpdatedState(now.positionMs)
    val still = now.copy(positionMs = 0)
    if (fullscreen) {
        FullscreenPlayer(still, place, actions, extras, { more = true }, video)
    } else {
        PagePlayer(still, place, favorite, queue, actions, extras, { more = true }, video)
    }
    if (more) MoreSheet(still, extras, actions, onClose = { more = false })
}

/** Nothing but the video, for the small window over other apps. */
@Composable
fun FloatingPlayer(now: NowPlaying, extras: PlayerExtras, actions: PlayerActions, video: @Composable (Modifier) -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        video(Modifier.aspectRatio(now.shape ?: (16f / 9f)))
        CaptionLine(extras.subtitles.cues, actions.position, 9.sp, Modifier.padding(4.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PagePlayer(
    now: NowPlaying, place: State<Long>, favorite: Boolean, queue: Flow<List<Queued>>, actions: PlayerActions, extras: PlayerExtras, onMore: () -> Unit,
    video: @Composable (Modifier) -> Unit,
) {
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var lyrics by rememberSaveable { mutableStateOf(false) }

    @Composable
    fun scene(modifier: Modifier) = Scene(now, lyrics && !now.track.isRecording, actions, extras, video, modifier)

    @Composable
    fun about() = About(now, place, favorite, lyrics, actions, onLyrics = { lyrics = it }, onQueue = { showQueue = true }, onMore = onMore)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                Action(R.drawable.ic_collapse, R.string.player_hide, Modifier.offset(x = (-12).dp), onClick = actions.onHide)
                Text(
                    stringResource(R.string.player),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Action(R.drawable.ic_close, R.string.player_close, Modifier.offset(x = 12.dp), onClick = actions.onStop)
            }
            BoxWithConstraints(Modifier.weight(1f)) {
                if (maxWidth > maxHeight) {
                    Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                        scene(Modifier.weight(1f).fillMaxHeight())
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { about() }
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        scene(Modifier.weight(1f).fillMaxWidth())
                        about()
                    }
                }
            }
        }
    }
    if (showQueue) {
        ModalBottomSheet(onDismissRequest = { showQueue = false }, containerColor = MaterialTheme.colorScheme.surface) {
            val list by queue.collectAsStateWithLifecycle(emptyList())
            QueueList(list, now, actions, extras.endless)
        }
    }
}

/** The video, the cover, the words of the song, or what went wrong. */
@Composable
private fun Scene(now: NowPlaying, lyrics: Boolean, actions: PlayerActions, extras: PlayerExtras, video: @Composable (Modifier) -> Unit, modifier: Modifier) {
    Box(modifier.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        val frame = Modifier.clip(RoundedCornerShape(20.dp))
        when {
            now.failure != null -> Problem(now.failure, actions)
            lyrics -> {
                video(Modifier.size(1.dp))
                LyricsView(now.track, actions.findLyrics, actions.position, actions.onSeek, Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
            }

            now.shape != null -> VideoTouch(actions, frame.background(Color.Black).aspectRatio(now.shape)) {
                video(Modifier.fillMaxSize())
                CaptionLine(extras.subtitles.cues, actions.position, 14.sp, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp))
                if (now.waiting) Waiting(Color.White)
                Box(Modifier.align(Alignment.BottomEnd).padding(6.dp).background(Color(0x73000000), CircleShape)) {
                    Action(R.drawable.ic_fullscreen, R.string.fullscreen, tint = Color.White) { actions.onFullscreen(true) }
                }
            }

            else -> Box(contentAlignment = Alignment.Center) {
                // Tells the player where to draw before it knows that there is a picture. Hidden behind the rest.
                video(Modifier.size(1.dp))
                // Covers are square, and the pictures of videos are wide.
                val shape = if (PhoneSongs.isSong(now.track.address)) 1f else 16f / 9f
                Picture(
                    now.track.picture, Modifier.widthIn(max = 460.dp).aspectRatio(shape).then(frame),
                    icon = soundIcon(now.track), large = true, iconSize = 72.dp,
                )
                if (now.waiting) Box(Modifier.background(Color(0x73000000), CircleShape).padding(8.dp)) { Waiting(Color.White) }
            }
        }
        NoticeLine(actions.notices)
    }
}

/** The name of what is playing, and all buttons for it. */
@Composable
private fun About(
    now: NowPlaying, place: State<Long>, favorite: Boolean, lyrics: Boolean, actions: PlayerActions,
    onLyrics: (Boolean) -> Unit, onQueue: () -> Unit, onMore: () -> Unit,
) {
    Row(Modifier.column(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                now.track.title,
                style = MaterialTheme.typography.titleMedium.anyScript(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                // Both are the name of the site until the page was looked at.
                authorText(now.track).takeIf { it != now.track.title }.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Action(R.drawable.ic_add_to_list, R.string.list_add_to, tint = MaterialTheme.colorScheme.onSurfaceVariant) { actions.onAdd(listOf(now.track)) }
        Action(
            if (favorite) R.drawable.ic_heart_filled else R.drawable.ic_heart,
            if (favorite) R.string.favorite_remove else R.string.favorite_add,
            Modifier.offset(x = 12.dp),
            tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        ) { actions.onFavorite(now.track) }
    }
    Timeline(now, place, actions, Modifier.column().padding(top = 10.dp))
    Controls(now, place, actions, MaterialTheme.colorScheme.onSurface, Modifier.column().padding(top = 8.dp))
    Row(Modifier.column().padding(top = 8.dp, bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Toggle(R.drawable.ic_shuffle, R.string.shuffle, now.shuffle, if (now.shuffle) R.string.toggle_on else R.string.toggle_off) { actions.onShuffle(!now.shuffle) }
        Toggle(
            if (now.repeat == Repeat.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat, R.string.repeat, now.repeat != Repeat.OFF,
            when (now.repeat) {
                Repeat.OFF -> R.string.toggle_off
                Repeat.ALL -> R.string.repeat_all
                Repeat.ONE -> R.string.repeat_one
            },
        ) { actions.onRepeat(now.repeat.next()) }
        if (!now.track.isRecording) Toggle(R.drawable.ic_lyrics, R.string.lyrics, lyrics, if (lyrics) R.string.toggle_on else R.string.toggle_off) { onLyrics(!lyrics) }
        now.page?.let { page -> Action(R.drawable.ic_download, R.string.download, tint = MaterialTheme.colorScheme.onSurfaceVariant) { actions.onDownload(page) } }
        Action(R.drawable.ic_queue, R.string.queue, tint = MaterialTheme.colorScheme.onSurfaceVariant, onClick = onQueue)
        Action(R.drawable.ic_more, R.string.more, tint = MaterialTheme.colorScheme.onSurfaceVariant, onClick = onMore)
    }
}

/** A button that stays on. [state] says for a screen reader what the color shows. */
@Composable
private fun Toggle(icon: Int, label: Int, on: Boolean, state: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val spoken = stringResource(state)
    Action(
        icon, label,
        Modifier.background(if (on) colors.secondaryContainer else Color.Transparent, CircleShape).semantics { stateDescription = spoken },
        tint = if (on) colors.primary else colors.onSurfaceVariant,
        onClick = onClick,
    )
}

/** What is still to come, with the current one marked. */
@Composable
fun QueueList(queue: List<Queued>, now: NowPlaying, actions: PlayerActions, endless: Boolean = true) {
    val state = rememberLazyListState(queue.indexOfFirst { it.index == now.index }.coerceAtLeast(0))
    LaunchedEffect(queue.isEmpty()) { queue.indexOfFirst { it.index == now.index }.takeIf { it > 0 }?.let { state.scrollToItem(it) } }
    // The same song can be in the queue more than once.
    val rows = remember(queue) {
        val seen = mutableMapOf<String, Int>()
        queue.associateBy { "${it.track.key} ${seen.merge(it.track.key, 1, Int::plus)}" }
    }
    val reorder = rememberReorder(state, remember(rows) { rows.keys.toList() })
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.column().padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                Text(stringResource(R.string.queue), style = MaterialTheme.typography.titleMedium)
                Text(songsText(queue.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { actions.onAdd(queue.map { it.track }) }, enabled = queue.isNotEmpty()) { Text(stringResource(R.string.list_add_to)) }
        }
        SwitchRow(R.string.endless, R.string.endless_hint, endless, actions.onEndless, Modifier.column(), sides = 20.dp)
        LazyColumn(
            state = state,
            contentPadding = PaddingValues(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(reorder.keys, key = { it }) { key ->
                val row = rows[key] ?: return@items
                TrackLine(
                    row.track, playing = row.index == now.index,
                    (if (reorder.dragged == key) Modifier.reordered(reorder) else Modifier.animateItem()).row()
                        .clickable(onClickLabel = stringResource(R.string.play)) { actions.onJump(row.index) },
                ) {
                    if (row.index != now.index) {
                        Action(R.drawable.ic_close, R.string.queue_remove, tint = MaterialTheme.colorScheme.onSurfaceVariant) { actions.onRemove(row.index) }
                    }
                    // While shuffling, the places in the list aren't those in the queue.
                    if (!now.shuffle && queue.size > 1) {
                        DragHandle(reorder, key) { keys -> keys.indexOf(key).takeIf { it != row.index }?.let { actions.onMove(row.index, it) } }
                    }
                }
            }
        }
    }
}

/** Only the video. A tap shows the controls, which leave by themselves while it plays. */
@Composable
private fun FullscreenPlayer(
    now: NowPlaying, place: State<Long>, actions: PlayerActions, extras: PlayerExtras, onMore: () -> Unit,
    video: @Composable (Modifier) -> Unit,
) {
    var controls by remember { mutableStateOf(true) }
    LaunchedEffect(controls, now.playing, now.id) {
        if (controls && now.playing) {
            delay(3_500)
            controls = false
        }
    }
    val name = stringResource(R.string.player)
    VideoTouch(
        actions,
        Modifier.fillMaxSize().background(Color.Black).semantics {
            onClick(name) {
                controls = !controls
                true
            }
        },
        slides = true, onTap = { controls = !controls },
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
                        now.track.title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall.anyScript(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Action(R.drawable.ic_more, R.string.more, tint = Color.White, onClick = onMore)
                    Action(R.drawable.ic_fullscreen_exit, R.string.fullscreen_exit, tint = Color.White) { actions.onFullscreen(false) }
                }
                Controls(now, place, actions, Color.White, Modifier.fillMaxWidth())
                Timeline(now, place, actions, Modifier.fillMaxWidth(), Color.White)
            }
        }
        // Above the line of time while that is there.
        CaptionLine(extras.subtitles.cues, actions.position, 20.sp, Modifier.padding(start = 40.dp, end = 40.dp, bottom = if (controls) 92.dp else 24.dp))
        NoticeLine(actions.notices, Modifier.padding(top = 40.dp))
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
private fun Timeline(now: NowPlaying, place: State<Long>, actions: PlayerActions, modifier: Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val length = now.durationMs
        var dragged by remember(now.id) { mutableStateOf(false) }
        var target by remember(now.id) { mutableFloatStateOf(0f) }
        val position = if (dragged) target.toLong() else place.value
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
private fun Controls(now: NowPlaying, place: State<Long>, actions: PlayerActions, color: Color, modifier: Modifier) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val started by remember(place) { derivedStateOf { place.value > 3_000 } }
        Row(modifier, horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Action(R.drawable.ic_previous, R.string.previous, Modifier.size(52.dp), enabled = now.hasPrevious || started, tint = color, onClick = actions.onPrevious)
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
        // Doesn't change with the position.
        MiniRow(now.copy(positionMs = 0), actions)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun MiniRow(now: NowPlaying, actions: PlayerActions) {
    Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Picture(now.track.picture, Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)), icon = if (now.shape != null || now.page != null) R.drawable.ic_library else soundIcon(now.track))
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) {
            Text(
                now.track.title,
                style = MaterialTheme.typography.titleSmall.anyScript(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                if (now.failure != null) stringResource(R.string.error_play_short) else authorText(now.track),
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
        // Songs run from left to right in every language, like in the whole player.
        Action(R.drawable.ic_next, R.string.next, enabled = now.hasNext, onClick = actions.onNext)
        Action(R.drawable.ic_close, R.string.player_close, tint = MaterialTheme.colorScheme.onSurfaceVariant, onClick = actions.onStop)
    }
}
