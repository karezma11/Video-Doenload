package app.videohook.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.edit.Clip
import app.videohook.edit.Noise
import app.videohook.edit.Project
import app.videohook.edit.Song
import app.videohook.edit.Sound
import app.videohook.edit.Waves
import app.videohook.edit.lanes
import kotlin.math.roundToInt

private val Sound.Kind.title get() = listOf(R.string.sound_music, R.string.sound_effect, R.string.sound_spoken, R.string.sound_video)[ordinal]

private fun Project.withSound(index: Int, change: (Sound) -> Sound) = copy(sounds = sounds.mapIndexed { at, sound -> if (at == index) change(sound) else sound })

@Composable
internal fun SoundTools(state: EditorState, clip: Clip, now: Long, actions: EditorScreenActions) {
    val project = state.project
    if (state.recording != null) return Recording(state.recording, actions.onRecord)
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (project.song == null) Add(R.string.sound_song, actions.onSong)
        Add(R.string.sound_effect, actions.onNoise)
        Add(R.string.sound_record, actions.onRecord)
        Add(R.string.sound_of_video, actions.onSoundOfVideo)
        Add(R.string.sound_other, actions.onOtherSound)
    }
    if (project.song != null || project.sounds.isNotEmpty()) SoundLine(state, now, actions)
    val index = state.sound
    val sound = index?.let(project.sounds::getOrNull)
    if (sound != null) SoundChoices(sound, index, now, actions) else project.song?.let { SongChoices(it, project, actions) }
    if (!clip.photo) {
        Level(R.string.clip_volume, percent(clip.volume), clip.volume, 0f..1f, actions.onSettle) { volume -> actions.changeClip(state, "volume") { it.copy(volume = volume) } }
        if (clip.volume > 0) CleanRow(clip.clean) { clean -> actions.changeClip(state) { it.copy(clean = clean) } }
        Row {
            ForAll { actions.onChange(null) { project -> project.changeAll({ !it.photo }) { it.copy(volume = clip.volume, clean = clip.clean) } } }
            if (clip.volume > 0) SmallButton(R.string.sound_unmix, actions.onUnmix)
        }
    }
}

@Composable
private fun Recording(level: Float, onStop: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        val stop = stringResource(R.string.sound_record_stop)
        Surface(onClick = onStop, shape = RoundedCornerShape(22.dp), color = colors.error, contentColor = colors.onError, modifier = Modifier.size(64.dp).semantics { contentDescription = stop }) {
            Box(contentAlignment = Alignment.Center) { Box(Modifier.size(22.dp).background(colors.onError, RoundedCornerShape(5.dp))) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.sound_recording), style = MaterialTheme.typography.titleSmall)
            LineProgress(level, Modifier.fillMaxWidth())
        }
    }
    About(R.string.sound_recording_about)
}

@Composable
private fun SongChoices(song: Song, project: Project, actions: EditorScreenActions) {
    fun change(topic: String, change: (Song) -> Song) = actions.onChange(topic) { it.copy(song = it.song?.let(change)) }
    Named(song.title, actions.onSong, R.string.song_remove) { actions.onChange(null) { it.copy(song = null) } }
    Level(R.string.song_volume, percent(song.volume), song.volume, 0f..1f, actions.onSettle) { volume -> change("song volume") { it.copy(volume = volume) } }
    if (song.lengthMs > 2_000) {
        Level(R.string.song_from, preciseText(song.fromMs), song.fromMs / 1000f, 0f..(song.lengthMs - 1_000) / 1000f, actions.onSettle) { from -> change("song from") { it.copy(fromMs = (from * 10).roundToInt() * 100L) } }
    }
    Fades(song.fadeInMs, song.fadeOutMs, Sound.LONGEST_FADE_MS, actions.onSettle, { change("song in") { old -> old.copy(fadeInMs = it) } }, { change("song out") { old -> old.copy(fadeOutMs = it) } })
    SwitchRow(R.string.song_beat, R.string.song_beat_about, project.onBeat, actions.onBeat, sides = 0.dp)
}

@Composable
private fun SoundChoices(sound: Sound, index: Int, now: Long, actions: EditorScreenActions) {
    fun change(topic: String? = null, change: (Sound) -> Sound) = actions.onChange(topic?.let { "$it sound $index" }) { it.withSound(index, change) }
    Named(sound.title.ifEmpty { stringResource(sound.kind.title) }, null, R.string.clip_delete) {
        actions.onSound(null)
        actions.onChange(null) { it.copy(sounds = it.sounds.filterIndexed { at, _ -> at != index }) }
    }
    Level(R.string.sound_volume, percent(sound.volume), sound.volume, 0f..1f, actions.onSettle) { volume -> change("volume") { it.copy(volume = volume) } }
    if (sound.kind != Sound.Kind.EFFECT) CleanRow(sound.clean) { clean -> change { it.copy(clean = clean) } }
    if (sound.lengthMs > 1_000) {
        TimeRange(R.string.sound_part, sound.fromMs, sound.fromMs + sound.takeMs, sound.lengthMs, actions.onSettle) { from, to -> change("part") { it.copy(fromMs = from, takeMs = to - from) } }
    }
    val longest = minOf(Sound.LONGEST_FADE_MS, sound.heardMs / 2)
    if (longest >= 300) Fades(sound.fadeInMs, sound.fadeOutMs, longest, actions.onSettle, { change("in") { old -> old.copy(fadeInMs = it) } }, { change("out") { old -> old.copy(fadeOutMs = it) } })
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
        Tap(R.drawable.ic_timer, R.string.sound_here, now != sound.atMs) { change { it.copy(atMs = now) } }
        Tap(R.drawable.ic_copy, R.string.clip_copy) {
            actions.onChange(null) { it.copy(sounds = it.sounds + sound.copy(atMs = minOf(sound.endMs, (it.lengthMs - Sound.LEAST_MS).coerceAtLeast(0)))) }
        }
    }
}

@Composable
internal fun CleanRow(on: Boolean, onChange: (Boolean) -> Unit) = SwitchRow(R.string.noise_clean, R.string.noise_clean_about, on, onChange, sides = 0.dp)

@Composable
internal fun Fades(inMs: Long, outMs: Long, longest: Long, onSettle: () -> Unit, onIn: (Long) -> Unit, onOut: (Long) -> Unit) {
    fun tenths(seconds: Float) = (seconds * 10).roundToInt() * 100L
    Level(R.string.sound_fade_in, preciseText(inMs), inMs / 1000f, 0f..longest / 1000f, onSettle) { onIn(tenths(it)) }
    Level(R.string.sound_fade_out, preciseText(outMs), outMs / 1000f, 0f..longest / 1000f, onSettle) { onOut(tenths(it)) }
}

@Composable
internal fun Named(name: String, onChoose: (() -> Unit)?, remove: Int?, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface).then(if (onChoose == null) Modifier else Modifier.clickable(onClick = onChoose))
            .heightIn(min = 52.dp).padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_note), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            name.ifEmpty { stringResource(R.string.editor_untitled) }, Modifier.weight(1f).padding(horizontal = 12.dp),
            style = MaterialTheme.typography.titleSmall.anyScript(), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (remove != null) Action(R.drawable.ic_trash, remove, onClick = onRemove)
    }
}

/** Everything that is heard, from the beginning of the video on the left to its end. Sounds are moved with a finger. */
@Composable
private fun SoundLine(state: EditorState, now: Long, actions: EditorScreenActions) {
    val project by rememberUpdatedState(state.project)
    val length = state.project.lengthMs.coerceAtLeast(1)
    val colors = MaterialTheme.colorScheme
    val lanes = remember(state.project.sounds) { state.project.sounds.lanes() }
    val songs = if (state.project.song == null) 0 else 1
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surface).padding(8.dp).height((LANE + GAP) * (songs + (lanes.maxOrNull() ?: -1) + 1) - GAP)
                .pointerInput(Unit) { detectTapGestures { actions.onSeek((it.x / size.width * project.lengthMs).toLong()) } },
        ) {
            val wide = maxWidth
            state.project.song?.let { song ->
                val heard = minOf(length, song.lengthMs - song.fromMs)
                Heard(song.address, song.fromMs, heard, song.title, state.sound == null, colors.primary, Modifier.width(wide * (heard.toFloat() / length)).height(LANE)) { actions.onSound(null) }
            }
            state.project.sounds.forEachIndexed { index, sound ->
                key(index) {
                    val left = wide * (sound.atMs.toFloat() / length).coerceIn(0f, 1f)
                    Heard(
                        sound.address, sound.fromMs, sound.takeMs, sound.title.ifEmpty { stringResource(sound.kind.title) }, state.sound == index, colors.tertiary,
                        Modifier.offset(minOf(left, wide - LEAST), (LANE + GAP) * (songs + lanes[index]))
                            .width((wide * (sound.heardMs.toFloat() / length)).coerceIn(LEAST, maxOf(LEAST, wide - left))).height(LANE)
                            .pointerInput(index) {
                                var at = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        at = project.sounds.getOrNull(index)?.atMs?.toFloat() ?: 0f
                                        actions.onSound(index)
                                    },
                                    onDragEnd = actions.onSettle,
                                ) { change, by ->
                                    change.consume()
                                    at += by / wide.toPx() * project.lengthMs
                                    actions.onChange("sound at $index") { it.withSound(index) { old -> old.copy(atMs = at.toLong().coerceIn(0, (it.lengthMs - Sound.LEAST_MS).coerceAtLeast(0))) } }
                                }
                            },
                    ) { actions.onSound(index) }
                }
            }
            Box(Modifier.offset(x = wide * (now.toFloat() / length).coerceIn(0f, 1f)).width(1.5.dp).fillMaxHeight().background(colors.onSurface))
        }
    }
}

private val LANE = 34.dp
private val GAP = 4.dp

/** What a finger can still find. */
private val LEAST = 16.dp

@Composable
private fun Heard(address: String, fromMs: Long, takeMs: Long, name: String, chosen: Boolean, color: Color, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val wave by produceState(Waves.cached(address), address) { value = Waves.of(context, address) }
    val click by rememberUpdatedState(onClick)
    Box(
        modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = if (chosen) 0.3f else 0.14f))
            .border(if (chosen) 1.5.dp else 0.dp, if (chosen) color else Color.Transparent, RoundedCornerShape(8.dp))
            .pointerInput(Unit) { detectTapGestures { click() } }
            .semantics {
                contentDescription = name
                selected = chosen
                onClick { click(); true }
            },
    ) {
        Canvas(Modifier.fillMaxSize().padding(vertical = 4.dp)) {
            val step = 3.dp.toPx()
            val count = (size.width / step).toInt()
            for (bar in 0 until count) {
                val loud = wave?.between(fromMs + takeMs * bar / count.toFloat(), fromMs + takeMs * (bar + 1) / count.toFloat()) ?: 0f
                val high = (size.height * loud).coerceAtLeast(1.5.dp.toPx())
                drawRoundRect(color, Offset(bar * step + step * 0.2f, (size.height - high) / 2), Size(step * 0.6f, high), CornerRadius(step * 0.3f))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NoiseSheet(onHear: (Noise) -> Unit, onPick: (Noise) -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) { NoiseChoice(onHear, onPick) }
}

/** The name lets it be heard, and the sign next to it puts it into the video. */
@Composable
internal fun NoiseChoice(onHear: (Noise) -> Unit, onPick: (Noise) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().fillMaxHeight(0.7f).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.noise_choose), style = MaterialTheme.typography.titleLarge)
        About(R.string.noise_about)
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp), contentPadding = PaddingValues(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(Noise.entries, key = { it.name }) { noise ->
                val name = stringResource(noise.title)
                Row(
                    Modifier.clip(RoundedCornerShape(14.dp)).background(colors.secondaryContainer).clickable(role = Role.Button) { onHear(noise) }.heightIn(min = 52.dp).padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.ic_volume), null, Modifier.size(20.dp), tint = colors.onSecondaryContainer)
                    Text(name, Modifier.weight(1f).padding(horizontal = 10.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Action(R.drawable.ic_add, R.string.noise_add) { onPick(noise) }
                }
            }
        }
    }
}
