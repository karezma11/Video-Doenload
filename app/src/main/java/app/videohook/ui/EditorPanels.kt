package app.videohook.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.videohook.R
import app.videohook.edit.Clip
import app.videohook.edit.Cut
import app.videohook.edit.Effect
import app.videohook.edit.EFFECT_TINT
import app.videohook.edit.Entry
import app.videohook.edit.Face
import app.videohook.edit.Fill
import app.videohook.edit.Frame
import app.videohook.edit.Ink
import app.videohook.edit.Kind
import app.videohook.edit.Layout
import app.videohook.edit.Look
import app.videohook.edit.Motion
import app.videohook.edit.Pace
import app.videohook.edit.Project
import app.videohook.edit.Shape
import app.videohook.edit.Sparks
import app.videohook.edit.Stills
import app.videohook.edit.Style
import app.videohook.edit.Template
import app.videohook.edit.Tune
import app.videohook.edit.Window
import app.videohook.edit.Words
import app.videohook.edit.at
import app.videohook.edit.font
import app.videohook.edit.grade
import app.videohook.edit.matrix
import app.videohook.edit.window
import kotlin.math.abs
import kotlin.math.roundToInt

/** What the chosen tool offers. */
@Composable
internal fun Panel(state: EditorState, styles: List<Style>, favorites: List<String>, position: () -> Long, actions: EditorScreenActions) {
    val clip = state.project.clips.getOrNull(state.clip) ?: return
    when (state.tool) {
        Tool.TEMPLATES -> if (state.project.songPhoto == null) Templates(state, clip, styles, favorites, actions) else SongTemplates(state, clip, actions)
        Tool.SCENE -> ToolPage { SceneTools(state, clip, actions) }
        Tool.SONG -> ToolPage { SongPartTools(state, actions) }
        Tool.VERSE -> ToolPage { VerseTools(state, actions) }
        Tool.RIPPLE -> ToolPage { RippleTools(state, actions) }
        Tool.PHOTO -> ToolPage { SongPhotoTools(state, clip, actions) }
        Tool.CLIP -> ToolPage { ClipTools(state, clip, actions) }
        Tool.WORDS -> ToolPage { WordTools(state, stillAt(state, position), actions) }
        Tool.LAYERS -> ToolPage { LayerTools(state, stillAt(state, position), actions) }
        Tool.SOUND -> ToolPage { SoundTools(state, clip, position(), actions) }
        Tool.CUT -> ToolPage {
            if (state.clip == 0) {
                About(R.string.first_clip)
            } else {
                Chips(Cut.entries, clip.cut, { it.title }, wrapped = true) { cut -> actions.changeClip(state) { it.copy(cut = cut) }; actions.onShow() }
                ForAll { actions.onChange(null) { project -> project.copy(clips = project.clips.mapIndexed { index, other -> if (index == 0) other else other.copy(cut = clip.cut) }) } }
            }
        }

        Tool.EFFECT -> ToolPage {
            Chips(Effect.entries, clip.effect, { it.title }, wrapped = true) { effect -> actions.changeClip(state) { it.copy(effect = effect) }; actions.onShow() }
            if (clip.effect in COLORED) {
                Heading(R.string.tint_title)
                Tints(state.project, actions)
            }
            ForAll { actions.onChange(null) { project -> project.copy(clips = project.clips.map { it.copy(effect = clip.effect) }) } }
        }

        Tool.LOOK -> Looks(state, clip, actions)
        Tool.SPARKS -> Sketches(Sparks.entries, state.project.sparks, { it.title }, { state.project.copy(sparks = it, frame = Frame.NONE) }, clip) { sparks ->
            actions.onChange(null) { it.copy(sparks = sparks) }
        }

        Tool.FRAME -> Column {
            // A scene fills the video, so only frames without a window of their own go around it.
            val frames = if (state.project.songPhoto?.scene?.isWhole != false) Frame.entries else Frame.entries.filter { it.window(state.project.shape.ratio) === Window.WHOLE }
            Sketches(frames, state.project.frame, { it.title }, { state.project.copy(frame = it, sparks = Sparks.NONE) }, clip, Modifier.weight(1f)) { frame ->
                actions.onChange(null) { it.copy(frame = frame) }
            }
            if (state.project.frame.tint != 0) Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) { Tints(state.project, actions) }
        }

        Tool.SPEED -> ToolPage {
            if (clip.photo) {
                About(R.string.only_videos)
            } else {
                Level(R.string.speed_value, timesText(clip.speed), clip.speed, 0.25f..4f, actions.onSettle) { speed ->
                    actions.changeClip(state, "speed") { it.copy(speed = (speed * 20).roundToInt() / 20f) }
                }
                Chips(Pace.entries, clip.pace.takeIf { clip.drawn.isEmpty() }, { it.title }) { pace -> actions.changeClip(state) { it.copy(pace = pace, drawn = emptyList()) }; actions.onShow() }
                Heading(R.string.speed_draw)
                // The video is only prepared again when the finger is up.
                var drawing by remember(clip.speeds) { mutableStateOf<List<Float>?>(null) }
                SpeedCurve(drawing ?: clip.speeds, stringResource(R.string.speed_draw), { drawing = it }) { drawn -> actions.changeClip(state) { it.copy(drawn = drawn) }; actions.onShow() }
                About(R.string.speed_draw_about)
                ForAll { actions.onChange(null) { project -> project.changeAll({ !it.photo }) { it.copy(speed = clip.speed, pace = clip.pace, drawn = clip.drawn) } } }
            }
        }

        Tool.MOTION -> ToolPage {
            if (state.project.songPhoto != null) return@ToolPage SongMotionTools(state, clip, actions)
            Chips(Motion.entries, clip.motion, { it.title }, wrapped = true) { motion -> actions.changeClip(state) { it.copy(motion = motion) }; actions.onShow() }
            ForAll { actions.onChange(null) { project -> project.copy(clips = project.clips.map { it.copy(motion = clip.motion) }) } }
        }

        Tool.SHAPE -> ToolPage { ShapeTools(state, clip, actions) }
    }
}

/** The moment that is shown. While the video plays, everything that depends on it stays as it was, or the whole panel would be drawn again for every picture. */
@Composable
private fun stillAt(state: EditorState, position: () -> Long): Long {
    val last = remember { longArrayOf(position()) }
    if (!state.playing) last[0] = position()
    return last[0]
}

internal fun EditorScreenActions.changeClip(state: EditorState, topic: String? = null, change: (Clip) -> Clip) =
    onChange(topic?.let { "$it ${state.clip}" }) { it.change(state.clip, change) }

@Composable
internal fun ToolPage(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
}

@Composable
internal fun About(text: Int) = Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
internal fun Heading(text: Int) = Text(stringResource(text), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
internal fun ForAll(onClick: () -> Unit) = SmallButton(R.string.for_all, onClick)

@Composable
internal fun SmallButton(text: Int, onClick: () -> Unit) = TextButton(onClick, contentPadding = PaddingValues(horizontal = 8.dp)) { Text(stringResource(text)) }

/** Puts something new into the video. */
@Composable
internal fun Add(text: Int, onClick: () -> Unit) = Add(text, R.drawable.ic_add, onClick)

@Composable
internal fun Add(text: Int, icon: Int, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer) {
        Row(Modifier.heightIn(min = 40.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), null, Modifier.size(18.dp))
            Text(stringResource(text), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
internal fun Choice(text: String, chosen: Boolean, family: FontFamily? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick, shape = RoundedCornerShape(12.dp), color = if (chosen) colors.primary else colors.surface, contentColor = if (chosen) colors.onPrimary else colors.onSurface,
        border = if (chosen) null else BorderStroke(1.dp, colors.outlineVariant), modifier = Modifier.semantics { selected = chosen },
    ) {
        Box(Modifier.heightIn(min = 40.dp).padding(horizontal = 14.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.labelLarge.let { if (family == null) it else it.copy(fontFamily = family, fontSize = 17.sp) }, maxLines = 1)
        }
    }
}

@Composable
internal fun <T> Chips(options: List<T>, chosen: T?, title: (T) -> Int, wrapped: Boolean = false, onPick: (T) -> Unit) {
    if (wrapped) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option -> Choice(stringResource(title(option)), option == chosen) { onPick(option) } }
        }
        return
    }
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option -> Choice(stringResource(title(option)), option == chosen) { onPick(option) } }
    }
}

/** A slider with its name and value. Numbers run from left to right in every language, like in the player. */
@Composable
internal fun Level(name: Int, value: String, at: Float, range: ClosedFloatingPointRange<Float>, onSettle: () -> Unit, onChange: (Float) -> Unit) {
    Column {
        Row {
            Text(stringResource(name), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text("\u2066$value\u2069", style = MaterialTheme.typography.titleSmall)
        }
        val described = stringResource(name)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Slider(at.coerceIn(range), onChange, Modifier.height(36.dp).semantics { contentDescription = described }, valueRange = range, onValueChangeFinished = onSettle)
        }
    }
}

@Composable
internal fun Colors(name: Int, options: List<Int>, chosen: Int, own: Int = 0, onPick: (Int) -> Unit) {
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val title = stringResource(name)
        val original = stringResource(R.string.tint_own)
        options.forEachIndexed { at, color ->
            val picked = color == chosen
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.RadioButton) { onPick(color) }.padding(if (picked) 0.dp else 4.dp)
                    .border(if (picked) 3.dp else 1.dp, if (picked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .padding(if (picked) 5.dp else 1.dp).background(Color(if (color == 0) own else color), CircleShape)
                    .semantics {
                        contentDescription = if (color == 0) original else "$title ${at + 1}"
                        selected = picked
                    },
            )
        }
    }
}

/** The color of the frame, of what is behind the pictures, and of some effects. */
@Composable
private fun Tints(project: Project, actions: EditorScreenActions) {
    val own = if (project.layout == Layout.FULL && project.frame.tint != 0) project.frame.tint else EFFECT_TINT
    Colors(R.string.tint_title, listOf(0) + INKS + TINTS, project.tint, own) { tint -> actions.onChange(null) { it.copy(tint = tint) } }
}

internal fun percent(part: Float) = "${(part * 100).roundToInt()}%"

@Composable
internal fun SketchCard(title: String, chosen: Boolean, shape: Float, onClick: () -> Unit, onHold: (() -> Unit)? = null, picture: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxHeight().widthIn(max = 150.dp).clip(RoundedCornerShape(12.dp)).combinedClickable(role = Role.Button, onLongClick = onHold, onClick = onClick).semantics { selected = chosen },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.weight(1f).aspectRatio(shape, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(12.dp))
                .border(if (chosen) 2.5.dp else 0.dp, if (chosen) colors.tertiary else Color.Transparent, RoundedCornerShape(12.dp)),
        ) { picture() }
        Text(
            title, Modifier.width(84.dp).padding(top = 5.dp), style = MaterialTheme.typography.labelMedium, color = if (chosen) colors.onBackground else colors.onSurfaceVariant,
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Templates(state: EditorState, clip: Clip, styles: List<Style>, favorites: List<String>, actions: EditorScreenActions) {
    var chosen by rememberSaveable { mutableStateOf(Template.named(state.project.template)?.kind?.name ?: Group.ALL) }
    var naming by remember { mutableStateOf(false) }
    val own = chosen == Group.OWN
    val group = if (chosen == Group.FAVORITES && favorites.isEmpty()) Group.ALL else chosen
    Column(Modifier.fillMaxSize().padding(vertical = 10.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Groups(group, favorites.isNotEmpty(), own = true) { chosen = it }
        }
        LazyRow(Modifier.weight(1f).padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (own) {
                item(key = "keep") {
                    SketchCard(stringResource(R.string.template_keep), false, 9 / 16f, { naming = true }) { IconCard(R.drawable.ic_add) }
                }
                items(styles, key = { it.id }) { style ->
                    SketchCard(style.name, state.project.template == style.id, 9 / 16f, { actions.onStyle(style) }) { ProjectPicture(style.project, clip, Modifier.fillMaxSize()) }
                }
            } else {
                item(key = "none") {
                    SketchCard(stringResource(R.string.template_none), state.project.template == null, 9 / 16f, { actions.onTemplate(null) }) { ClipPicture(clip, Modifier.fillMaxSize()) }
                }
                items(Group.templates(group, favorites), key = { it.name }) { template ->
                    SketchCard(stringResource(template.title), state.project.template == template.name, 9 / 16f, { actions.onTemplate(template) }) {
                        // The video itself plays above, and that is enough to do for a phone.
                        TemplatePicture(template, Modifier.fillMaxSize(), moving = false)
                    }
                }
            }
        }
    }
    if (naming) NameDialog(R.string.template_keep, "", onDone = actions.onKeep, onClose = { naming = false }, label = R.string.template_keep_name)
}

@Composable
internal fun IconCard(icon: Int) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

@Composable
private fun ClipTools(state: EditorState, clip: Clip, actions: EditorScreenActions) {
    if (clip.photo) {
        Level(R.string.clip_length, preciseText(clip.takeMs), clip.takeMs / 1000f, 0.3f..12f, actions.onSettle) { seconds ->
            actions.changeClip(state, "length") { it.lasting((seconds * 10).roundToInt() * 100L) }
        }
    } else {
        TimeRange(R.string.clip_part, clip.fromMs, clip.fromMs + clip.takeMs, clip.lengthMs, actions.onSettle, least = minOf(Clip.SHORTEST_MS * 2, clip.lengthMs)) { from, to ->
            actions.changeClip(state, "part") { it.copy(fromMs = from, takeMs = to - from) }
        }
    }
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
        val last = state.project.clips.lastIndex
        Tap(R.drawable.ic_split, R.string.clip_split, onClick = actions.onSplit)
        if (!clip.photo) Tap(R.drawable.ic_silence, R.string.silence_cut, onClick = actions.onSilences)
        Tap(R.drawable.ic_crop, R.string.clip_crop) { actions.onCrop(null) }
        Tap(R.drawable.ic_copy, R.string.clip_copy) { actions.onChange(null) { it.insert(state.clip, listOf(clip)) } }
        // Time runs from left to right, so earlier is to the left.
        Tap(R.drawable.ic_previous, R.string.clip_earlier, state.clip > 0) {
            actions.onChange(null) { it.move(state.clip, state.clip - 1) }
            actions.onClip(state.clip - 1)
        }
        Tap(R.drawable.ic_next, R.string.clip_later, state.clip < last) {
            actions.onChange(null) { it.move(state.clip, state.clip + 1) }
            actions.onClip(state.clip + 1)
        }
        Tap(R.drawable.ic_refresh, R.string.clip_replace, onClick = actions.onReplace)
        Tap(R.drawable.ic_lift, R.string.layer_lift, last > 0, actions.onLift)
        Tap(R.drawable.ic_behind, R.string.layer_behind, onClick = actions.onBehind)
        Tap(R.drawable.ic_trash, R.string.clip_delete, last > 0) { actions.onChange(null) { it.remove(state.clip) } }
    }
}

@Composable
internal fun Tap(icon: Int, title: Int, enabled: Boolean = true, onClick: () -> Unit) {
    val tint = MaterialTheme.colorScheme.onBackground.copy(alpha = if (enabled) 1f else 0.35f)
    Column(
        Modifier.widthIn(min = 68.dp).heightIn(min = 58.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = tint)
        Text(stringResource(title), Modifier.padding(top = 4.dp), color = tint, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

private enum class When(val title: Int) { WHOLE(R.string.when_whole), START(R.string.when_start), END(R.string.when_end), CLIP(R.string.when_clip) }

private val Words.whenShown
    get() = when {
        clip != null -> When.CLIP
        fromMs < 0 -> When.END
        toMs > 0 -> When.START
        else -> When.WHOLE
    }

/** Colors that can be read over most pictures. */
internal val INKS = listOf(
    0xFFFFFFFF, 0xFF11181A, 0xFFF6D27A, 0xFFE9B44C, 0xFFDB7440, 0xFFE5392F, 0xFFC8506A, 0xFFF3B9C9, 0xFF9B7BD0, 0xFF3F6FB5, 0xFF7FD6F0, 0xFF4FA3A5, 0xFF6BAF6B, 0xFFF7F3EA,
).map { it.toInt() }

/** More of them for larger areas. */
internal val TINTS = listOf(0xFFF3EBDD, 0xFFF6DCE0, 0xFFD9E3E1, 0xFFBFDDEE, 0xFF12403C, 0xFF0D1C33, 0xFF2B2436, 0xFF5B2333).map { it.toInt() }

/** What [Project.tint] gives its color to. */
private val COLORED = setOf(Effect.QUAD, Effect.EDGES, Effect.BLOOM, Effect.DREAM, Effect.DUOTONE)

@Composable
private fun WordTools(state: EditorState, now: Long, actions: EditorScreenActions) {
    val project = state.project
    val sample = stringResource(R.string.words_new)
    fun add() {
        actions.onChange(null) { it.copy(words = it.words + Words(sample, y = 0.78f)) }
        actions.onWords(project.words.size)
    }
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Add(R.string.words_add, ::add)
        if (project.speech == null) Add(R.string.speech_add, actions.onSpeech) else Choice(stringResource(R.string.speech_title), state.words == Project.SPEECH) { actions.onWords(Project.SPEECH) }
        project.words.forEachIndexed { index, words -> Choice(words.text.replace('\n', ' ').trim().take(22).ifEmpty { "…" }, index == state.words) { actions.onWords(index) } }
    }
    val index = state.words
    if (index == Project.SPEECH) return SpeechTools(state, now, actions)
    val words = index?.let(project.words::getOrNull) ?: return About(R.string.words_empty)
    fun change(topic: String? = null, change: (Words) -> Words) = actions.onChange(topic?.let { "$it $index" }) { it.withWords(index, change) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        // Kept here while it is written, since what comes back from the project is a moment late.
        var text by remember(index, state.canRedo) { mutableStateOf(words.text) }
        LaunchedEffect(words.text) { if (words.text != text) text = words.text }
        OutlinedTextField(
            text, { text = it.take(400); change("text") { words -> words.copy(text = text) } }, Modifier.weight(1f), label = { Text(stringResource(R.string.words_text)) },
            maxLines = 4, shape = RoundedCornerShape(12.dp), textStyle = MaterialTheme.typography.bodyMedium.anyScript(), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Action(R.drawable.ic_trash, R.string.clip_delete) {
            actions.onWords(null)
            actions.onChange(null) { it.copy(words = it.words.filterIndexed { at, _ -> at != index }) }
        }
    }
    Lettering(words, actions.onSettle, ::change)
    val time = project.time(words)
    val since = (now - time.first).coerceIn(0, (time.last - time.first).coerceAtLeast(0))
    val spot = words.keys.at(since, words.rest)
    Level(R.string.layer_turn, "${spot.turn.roundToInt()}°", spot.turn, -180f..180f, actions.onSettle) { turn -> change("turn") { it.put(since, spot.copy(turn = straight(turn))) } }
    Heading(R.string.words_entry)
    Chips(Entry.entries, words.entry, { it.title }) { entry ->
        change { it.copy(entry = entry) }
        actions.onSeek(time.first)
        if (!state.playing) actions.onToggle()
    }
    Heading(R.string.words_when)
    Chips(When.entries, words.whenShown, { it.title }) { chosen ->
        change {
            when (chosen) {
                When.WHOLE -> it.copy(clip = null, fromMs = 0, toMs = 0)
                When.START -> it.copy(clip = null, fromMs = 0, toMs = minOf(3_000, project.lengthMs))
                When.END -> it.copy(clip = null, fromMs = -minOf(3_000, project.lengthMs), toMs = 0)
                When.CLIP -> it.copy(clip = state.clip, fromMs = 0, toMs = 0)
            }
        }
    }
    if (words.clip == null) {
        TimeRange(R.string.layer_time, time.first, minOf(time.last + 1, project.lengthMs), project.lengthMs, actions.onSettle) { from, to ->
            // Up to the end stays up to the end, also when the video gets longer.
            change("time") { it.copy(fromMs = from, toMs = if (to >= project.lengthMs) 0 else to) }
        }
    }
    Moves(words.keys, since, spot, actions, time.first) { keys -> change { if (keys.isEmpty()) it.copy(x = spot.x, y = spot.y, turn = spot.turn, size = (it.size * spot.size).coerceIn(Words.SIZES), keys = keys) else it.copy(keys = keys) } }
}

@Composable
private fun Looks(state: EditorState, clip: Clip, actions: EditorScreenActions) {
    val context = LocalContext.current
    val picture by produceState(Stills.cached(clip)?.asImageBitmap(), clip.address, clip.fromMs, clip.dress) { value = Stills.of(context, clip)?.asImageBitmap() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LazyRow(Modifier.height(116.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Look.entries, key = { it.name }) { look ->
                SketchCard(stringResource(look.title), look == state.project.look, 0.9f, { actions.onChange(null) { it.copy(look = look) } }) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer)) {
                        picture?.let { shown -> Image(shown, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = remember(look) { ColorFilter.colorMatrix(ColorMatrix(look.grade.matrix(1f).array)) }) }
                    }
                }
            }
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.project.look != Look.NONE) {
                Level(R.string.look_strength, percent(state.project.strength), state.project.strength, 0f..1f, actions.onSettle) { strength -> actions.onChange("strength") { it.copy(strength = strength) } }
            }
            Level(R.string.look_grain, percent(state.project.grain), state.project.grain, 0f..1f, actions.onSettle) { grain -> actions.onChange("grain") { it.copy(grain = grain) } }
            Heading(R.string.tune_title)
            val tune = clip.dress.tune
            fun change(topic: String, change: (Tune) -> Tune) = actions.changeClip(state, topic) { it.copy(dress = it.dress.copy(tune = change(it.dress.tune))) }
            Level(R.string.tune_light, signed(tune.light), tune.light, -1f..1f, actions.onSettle) { light -> change("light") { it.copy(light = middle(light)) } }
            Level(R.string.tune_contrast, signed(tune.contrast), tune.contrast, -1f..1f, actions.onSettle) { contrast -> change("contrast") { it.copy(contrast = middle(contrast)) } }
            Level(R.string.tune_color, signed(tune.color), tune.color, -1f..1f, actions.onSettle) { color -> change("color") { it.copy(color = middle(color)) } }
            Level(R.string.tune_warmth, signed(tune.warmth), tune.warmth, -1f..1f, actions.onSettle) { warmth -> change("warmth") { it.copy(warmth = middle(warmth)) } }
            Row {
                ForAll { actions.onChange(null) { project -> project.changeAll { it.copy(dress = it.dress.copy(tune = tune)) } } }
                if (tune != Tune.NONE) SmallButton(R.string.crop_reset) { actions.changeClip(state) { it.copy(dress = it.dress.copy(tune = Tune.NONE)) } }
            }
        }
    }
}

/** How far from the middle a value between -1 and 1 is. */
internal fun signed(value: Float) = (value * 100).roundToInt().let { if (it > 0) "+$it" else "$it" }

/** Fingers can't find the exact middle, so it is a little wider. */
internal fun middle(value: Float) = if (abs(value) < 0.04f) 0f else value

@Composable
private fun <T> Sketches(options: List<T>, chosen: T, title: (T) -> Int, project: (T) -> Project, clip: Clip, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    LazyRow(modifier.fillMaxSize().padding(vertical = 12.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { option ->
            val sketch = project(option)
            SketchCard(stringResource(title(option)), option == chosen, sketch.shape.ratio.coerceAtMost(1f), { onPick(option) }) { ProjectPicture(sketch, clip, Modifier.fillMaxSize(), words = false) }
        }
    }
}

@Composable
private fun ShapeTools(state: EditorState, clip: Clip, actions: EditorScreenActions) {
    val project = state.project
    Chips(Shape.entries, project.shape, { it.title }) { shape -> actions.onChange(null) { it.copy(shape = shape) } }
    if (project.songPhoto != null) return
    if (project.layout == Layout.FULL) {
        Heading(R.string.fill_title)
        Chips(Fill.entries, clip.fill, { it.title }) { fill -> actions.onChange(null) { all -> all.copy(clips = all.clips.map { it.copy(fill = fill) }) } }
        if (clip.fill == Fill.CROP) {
            Level(R.string.fill_focus, percent((clip.focus + 1) / 2), clip.focus, -1f..1f, actions.onSettle) { focus -> actions.changeClip(state, "focus") { it.copy(focus = focus) } }
        }
    }
    Heading(R.string.layout_title)
    Chips(Layout.entries, project.layout, { it.title }, wrapped = true) { layout -> actions.onChange(null) { it.copy(layout = layout) } }
    if (project.layout != Layout.FULL) {
        Heading(R.string.tint_back)
        Tints(project, actions)
    }
}
