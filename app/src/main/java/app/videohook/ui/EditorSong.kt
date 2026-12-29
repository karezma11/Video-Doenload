package app.videohook.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.edit.Clip
import app.videohook.edit.Motion
import app.videohook.edit.Project
import app.videohook.edit.Ripple
import app.videohook.edit.Scene
import app.videohook.edit.Song
import app.videohook.edit.SongKind
import app.videohook.edit.SongPhoto
import app.videohook.edit.SongTemplate
import app.videohook.edit.Verse
import app.videohook.edit.Waves
import app.videohook.edit.Words
import app.videohook.edit.heardFor
import kotlin.math.roundToInt

internal val Scene.title get() = listOf(
    R.string.scene_vinyl, R.string.scene_sleeve, R.string.scene_disc, R.string.scene_player, R.string.scene_phone, R.string.scene_cassette, R.string.scene_radio, R.string.scene_tv,
    R.string.scene_gramophone, R.string.scene_polaroid, R.string.scene_neon, R.string.scene_ring, R.string.scene_headphones, R.string.scene_heart, R.string.scene_arch, R.string.scene_moon,
    R.string.scene_globe, R.string.scene_gold, R.string.scene_film, R.string.scene_ticket, R.string.scene_concert, R.string.scene_cover, R.string.scene_full, R.string.scene_page,
)[ordinal]

internal val Ripple.title get() = listOf(
    R.string.ripple_none, R.string.ripple_bars, R.string.ripple_mirror, R.string.ripple_dots, R.string.ripple_line, R.string.ripple_ring, R.string.ripple_halo, R.string.ripple_circles,
)[ordinal]

internal val Verse.title get() = listOf(
    R.string.verse_none, R.string.verse_line, R.string.verse_fill, R.string.verse_three, R.string.verse_words, R.string.verse_large, R.string.verse_page,
)[ordinal]

private fun Project.withSongPhoto(change: (SongPhoto) -> SongPhoto) = copy(songPhoto = songPhoto?.let(change))

private fun EditorScreenActions.changeSong(topic: String? = null, change: (SongPhoto) -> SongPhoto) = onChange(topic) { it.withSongPhoto(change) }

/** Finished styles, each drawn with the person's own photo. */
@Composable
internal fun SongTemplates(state: EditorState, clip: Clip, actions: EditorScreenActions) {
    val project = state.project
    val resources = LocalResources.current
    var kind by rememberSaveable { mutableStateOf(SongTemplate.named(project.template)?.kind) }
    val shown = remember(kind) { SongTemplate.entries.filter { kind == null || it.kind == kind } }
    val list = rememberLazyListState()
    LaunchedEffect(kind) { list.scrollToItem(shown.indexOfFirst { it.name == project.template }.coerceAtLeast(0)) }
    // Words that are changed don't have to be drawn on all of them again.
    val song = project.songPhoto ?: return
    val plain = remember(project.shape, song.title, song.singer) { project.copy(words = emptyList(), template = null, songPhoto = SongPhoto(title = song.title, singer = song.singer)) }
    Column(Modifier.fillMaxSize().padding(vertical = 10.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice(stringResource(R.string.song_scene_all), kind == null) { kind = null }
            SongKind.entries.forEach { entry -> Choice(stringResource(entry.title), entry == kind) { kind = entry } }
        }
        LazyRow(Modifier.weight(1f).padding(top = 10.dp), list, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.name }) { template ->
                val sketch = remember(template, plain) { template.on(plain, resources::getString) }
                SketchCard(stringResource(template.title), project.template == template.name, project.shape.ratio, { actions.onSongTemplate(template) }) { ProjectPicture(sketch, clip, Modifier.fillMaxSize()) }
            }
        }
    }
}

/** What holds the photo, its color, and the names that stand below it. */
@Composable
internal fun SceneTools(state: EditorState, clip: Clip, actions: EditorScreenActions) {
    val project = state.project
    val song = project.songPhoto ?: return
    val plain = remember(project.shape, project.look, project.strength, song.title, song.singer) { project.copy(words = emptyList(), songPhoto = SongPhoto(title = song.title, singer = song.singer)) }
    val list = rememberLazyListState(song.scene.ordinal)
    LazyRow(Modifier.bleed(16.dp).height(136.dp), list, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(Scene.entries, key = { it.name }) { scene ->
            val sketch = remember(scene, plain) { plain.withSongPhoto { it.copy(scene = scene) } }
            SketchCard(stringResource(scene.title), scene == song.scene, project.shape.ratio, { actions.changeSong { it.copy(scene = scene, tint = 0) } }) { ProjectPicture(sketch, clip, Modifier.fillMaxSize(), words = false) }
        }
    }
    Heading(R.string.song_color)
    Colors(R.string.song_color, listOf(0) + SCENE_COLORS, song.tint, song.scene.tint.toInt()) { tint -> actions.changeSong { it.copy(tint = tint) } }
    Name(R.string.song_name, song.title, state.canRedo) { title -> actions.changeSong("song title") { it.copy(title = title) } }
    Name(R.string.song_singer, song.singer, state.canRedo) { singer -> actions.changeSong("song singer") { it.copy(singer = singer) } }
}

@Composable
private fun Name(label: Int, value: String, again: Boolean, onChange: (String) -> Unit) {
    // Kept here while it is written, since what comes back from the project is a moment late.
    var text by remember(again) { mutableStateOf(value) }
    LaunchedEffect(value) { if (value != text) text = value }
    OutlinedTextField(
        text, { text = it.take(80).replace('\n', ' '); onChange(text) }, Modifier.fillMaxWidth(), label = { Text(stringResource(label)) }, singleLine = true,
        shape = RoundedCornerShape(12.dp), textStyle = MaterialTheme.typography.bodyMedium.anyScript(),
    )
}

/** Which song it is, which part of it is heard, and for how long. */
@Composable
internal fun SongPartTools(state: EditorState, actions: EditorScreenActions) {
    val project = state.project
    val song = project.song
    if (song == null) {
        About(R.string.song_photo_pick_about)
        return Add(R.string.song_photo_pick, R.drawable.ic_note, actions.onSong)
    }
    fun change(topic: String, change: (Song) -> Song) = actions.onChange(topic) { it.copy(song = it.song?.let(change)) }
    Named(song.title, actions.onSong, null) {}
    Heading(R.string.song_length)
    val length = project.lengthMs
    val most = minOf(SongPhoto.LENGTHS.last() * 1000L, song.lengthMs)
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SongPhoto.LENGTHS.filter { it * 1000L <= song.lengthMs }.forEach { seconds ->
            Choice(stringResource(R.string.song_length_seconds, "$seconds"), length == seconds * 1000L) { actions.onChange(null) { it.heardFor(seconds * 1000L) } }
        }
    }
    if (most > LEAST_MS) Level(R.string.song_length_own, preciseText(length), length / 1000f, LEAST_MS / 1000f..most / 1000f, actions.onSettle) { seconds -> actions.onChange("song length") { it.heardFor(seconds.roundToInt() * 1000L) } }
    if (song.lengthMs > length + 500) {
        val last = song.lengthMs - length
        fun begin(ms: Long) = change("song from") { it.copy(fromMs = ms.coerceIn(0, last)) }
        Heading(R.string.song_part)
        SongPart(song, length, actions.onSettle, ::begin)
        Level(R.string.song_begin, preciseText(song.fromMs), song.fromMs / 1000f, 0f..last / 1000f, actions.onSettle) { from -> begin((from * 10).roundToInt() * 100L) }
        val context = LocalContext.current
        val wave by produceState(Waves.cached(song.address), song.address) { value = Waves.of(context, song.address) }
        wave?.let { heard -> SmallButton(R.string.song_loudest) { actions.onChange(null) { it.copy(song = it.song?.copy(fromMs = heard.loudest(length).coerceIn(0, last))) } } }
    }
    Level(R.string.song_volume, percent(song.volume), song.volume, 0f..1f, actions.onSettle) { volume -> change("song volume") { it.copy(volume = volume) } }
    Fades(song.fadeInMs, song.fadeOutMs, app.videohook.edit.Sound.LONGEST_FADE_MS, actions.onSettle, { change("song in") { old -> old.copy(fadeInMs = it) } }, { change("song out") { old -> old.copy(fadeOutMs = it) } })
}

/** All of the song from left to right, and the part that is heard, which a finger can move. */
@Composable
private fun SongPart(song: Song, takeMs: Long, onSettle: () -> Unit, onMove: (Long) -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val wave by produceState(Waves.cached(song.address), song.address) { value = Waves.of(context, song.address) }
    val described = stringResource(R.string.song_part)
    val current by rememberUpdatedState(song)
    val move by rememberUpdatedState(onMove)
    val take by rememberUpdatedState(takeMs)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Canvas(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp)).background(colors.surface).semantics { contentDescription = described }
                .pointerInput(Unit) {
                    detectTapGestures {
                        move((it.x / size.width * current.lengthMs).toLong() - take / 2)
                        onSettle()
                    }
                }
                .pointerInput(Unit) {
                    var at = 0f
                    detectHorizontalDragGestures(onDragStart = { at = current.fromMs.toFloat() }, onDragEnd = onSettle) { change, by ->
                        change.consume()
                        at = (at + by / size.width * current.lengthMs).coerceIn(0f, (current.lengthMs - take).toFloat().coerceAtLeast(0f))
                        move(at.toLong())
                    }
                },
        ) {
            val from = size.width * song.fromMs / song.lengthMs
            val wide = (size.width * takeMs / song.lengthMs).coerceAtLeast(6.dp.toPx())
            drawRoundRect(colors.primary.copy(alpha = 0.18f), Offset(from, 0f), Size(wide, size.height), CornerRadius(8.dp.toPx()))
            val step = 4.dp.toPx()
            val count = (size.width / step).toInt()
            for (bar in 0 until count) {
                val high = (size.height * 0.8f * (wave?.between(song.lengthMs * bar / count.toFloat(), song.lengthMs * (bar + 1) / count.toFloat()) ?: 0f)).coerceAtLeast(2.dp.toPx())
                val x = bar * step + step * 0.2f
                drawRoundRect(if (x in from..from + wide) colors.primary else colors.outline.copy(alpha = 0.55f), Offset(x, (size.height - high) / 2), Size(step * 0.6f, high), CornerRadius(step * 0.3f))
            }
        }
    }
}

/** The words of the song: where they come from, how they are shown, and when. */
@Composable
internal fun VerseTools(state: EditorState, actions: EditorScreenActions) {
    val project = state.project
    val song = project.songPhoto ?: return
    if (project.song == null) {
        About(R.string.song_photo_pick_about)
        return Add(R.string.song_photo_pick, R.drawable.ic_note, actions.onSong)
    }
    var writing by remember { mutableStateOf(false) }
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Add(if (song.lines.isEmpty()) R.string.verse_write else R.string.verse_edit, R.drawable.ic_pencil) { writing = true }
        if (!state.looking) Add(R.string.verse_find, R.drawable.ic_search, actions.onVerse)
    }
    when {
        state.looking -> About(R.string.verse_looking)
        state.verseNews != null -> About(state.verseNews)
        song.lines.isNotEmpty() && project.sung.isEmpty() -> About(R.string.verse_silent)
    }
    if (writing) VerseDialog(project, onDone = { text -> actions.changeSong { it.rewritten(text) } }, onClose = { writing = false })
    if (song.lines.isEmpty()) return
    Chips(Verse.entries, song.verse, { it.title }, wrapped = true) { verse -> actions.changeSong { it.copy(verse = verse) } }
    if (song.verse == Verse.NONE) return
    Level(R.string.verse_late, secondsText(song.lateMs), song.lateMs / 1000f, -LATEST_S..LATEST_S, actions.onSettle) { late -> actions.changeSong("verse late") { it.copy(lateMs = (late * 10).roundToInt() * 100L) } }
    Letters(Words("", song.face, song.ink, song.color)) { topic, change ->
        actions.changeSong(topic?.let { "verse $it" }) { old -> change(Words("", old.face, old.ink, old.color)).let { old.copy(face = it.face, ink = it.ink, color = it.color) } }
    }
    Level(R.string.verse_size, percent(song.size), song.size, 0.6f..1.7f, actions.onSettle) { size -> actions.changeSong("verse size") { it.copy(size = size) } }
    if (song.scene != Scene.PAGE) Level(R.string.verse_up, percent(song.up), song.up, 0f..1f, actions.onSettle) { up -> actions.changeSong("verse up") { it.copy(up = up) } }
}

private fun secondsText(ms: Long) = "${if (ms > 0) "+" else ""}${ms / 1000.0}"

@Composable
private fun VerseDialog(project: Project, onDone: (String) -> Unit, onClose: () -> Unit) {
    val song = project.songPhoto ?: return
    var text by remember {
        // It begins where the part that is heard does.
        val first = project.song?.fromMs?.let { from -> song.lines.indexOfLast { it.atMs != null && it.atMs + song.lateMs <= from } } ?: -1
        val at = if (first <= 0) 0 else song.lines.take(first).sumOf { it.text.length + 1 }
        mutableStateOf(TextFieldValue(song.text, TextRange(at)))
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(if (song.lines.isEmpty()) R.string.verse_write else R.string.verse_edit), style = MaterialTheme.typography.titleMedium) },
        text = {
            OutlinedTextField(
                text, { text = if (it.text.length > LONGEST_TEXT) it.copy(text = it.text.take(LONGEST_TEXT)) else it }, Modifier.fillMaxWidth().height(260.dp),
                supportingText = { Text(stringResource(R.string.verse_lines)) }, shape = RoundedCornerShape(12.dp), textStyle = MaterialTheme.typography.bodyMedium.anyScript(),
            )
        },
        confirmButton = { TextButton(onClick = { onDone(text.text); onClose() }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
internal fun RippleTools(state: EditorState, actions: EditorScreenActions) {
    val song = state.project.songPhoto ?: return
    Chips(Ripple.entries.filter { !it.isRound || song.scene.isRound || it == song.ripple }, song.ripple, { it.title }, wrapped = true) { ripple -> actions.changeSong { it.copy(ripple = ripple) } }
    About(if (song.ripple.isRound && !song.scene.isRound) R.string.ripple_flat else R.string.ripple_about)
}

/** How a photo that fills the video moves, and the people in it before what is behind them. */
@Composable
internal fun SongMotionTools(state: EditorState, clip: Clip, actions: EditorScreenActions) {
    val song = state.project.songPhoto ?: return
    if (!song.scene.isWhole) return About(R.string.song_motion_whole)
    Chips(Motion.entries, clip.motion, { it.title }, wrapped = true) { motion -> actions.changeClip(state) { it.copy(motion = motion) }; actions.onShow() }
    SwitchRow(R.string.song_depth, R.string.song_depth_about, song.depth, { on ->
        // Without movement nobody could see it.
        actions.onChange(null) { old -> old.withSongPhoto { it.copy(depth = on) }.let { new -> if (on && clip.motion == Motion.NONE) new.copy(clips = new.clips.map { it.copy(motion = Motion.ZOOM_IN) }) else new } }
    }, sides = 0.dp)
    if (song.isDeep && state.nobody) About(R.string.song_depth_nobody)
}

/** The photo itself. */
@Composable
internal fun SongPhotoTools(state: EditorState, clip: Clip, actions: EditorScreenActions) {
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
        Tap(R.drawable.ic_image, R.string.song_photo_replace, onClick = actions.onReplace)
        Tap(R.drawable.ic_crop, R.string.clip_crop) { actions.onCrop(null) }
    }
    Level(R.string.fill_focus, percent((clip.focus + 1) / 2), clip.focus, -1f..1f, actions.onSettle) { focus -> actions.changeClip(state, "focus") { it.copy(focus = focus) } }
}

private const val LEAST_MS = 5_000L
private const val LATEST_S = 5f
private const val LONGEST_TEXT = 12_000

private val SCENE_COLORS = listOf(
    0xFFFFFFFF, 0xFF15181B, 0xFFE4576B, 0xFFF29BB6, 0xFFD8503F, 0xFFDB7440, 0xFFF2B544, 0xFFE3C074, 0xFF6CC5A8, 0xFF12403C, 0xFF38C8FF, 0xFF4C7FC4, 0xFF2F5D8C, 0xFF8E72C9, 0xFF5A2B57, 0xFF9A5B34,
).map { it.toInt() }
