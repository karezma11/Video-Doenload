package app.videohook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.edit.Project
import app.videohook.edit.SongTemplate
import app.videohook.edit.Style
import app.videohook.edit.Template

enum class Tool(val icon: Int, val title: Int) {
    TEMPLATES(R.drawable.ic_template, R.string.tool_templates),
    CLIP(R.drawable.ic_cut, R.string.tool_clip),
    WORDS(R.drawable.ic_text, R.string.tool_words),
    LAYERS(R.drawable.ic_layers, R.string.tool_layers),
    SOUND(R.drawable.ic_note, R.string.tool_sound),
    CUT(R.drawable.ic_change, R.string.tool_cut),
    LOOK(R.drawable.ic_looks, R.string.tool_look),
    EFFECT(R.drawable.ic_magic, R.string.tool_effect),
    SPARKS(R.drawable.ic_effects, R.string.tool_sparks),
    FRAME(R.drawable.ic_frame, R.string.tool_frame),
    SPEED(R.drawable.ic_speed, R.string.tool_speed),
    MOTION(R.drawable.ic_motion, R.string.tool_motion),
    SHAPE(R.drawable.ic_shape, R.string.tool_shape),

    // Only a photo with a song has these.
    SCENE(R.drawable.ic_vinyl, R.string.tool_scene),
    SONG(R.drawable.ic_note, R.string.tool_song),
    VERSE(R.drawable.ic_lyrics, R.string.tool_verse),
    RIPPLE(R.drawable.ic_equalizer, R.string.tool_ripple),
    PHOTO(R.drawable.ic_image, R.string.tool_photo),
}

/** The tools for this project, the most important first. */
internal val Project.tools: List<Tool> get() = if (songPhoto == null) CLIP_TOOLS else SONG_TOOLS

private val CLIP_TOOLS = Tool.entries.filter { it < Tool.SCENE }
private val SONG_TOOLS = listOf(Tool.TEMPLATES, Tool.SONG, Tool.VERSE, Tool.SCENE, Tool.RIPPLE, Tool.SPARKS, Tool.MOTION, Tool.PHOTO, Tool.LOOK, Tool.WORDS, Tool.LAYERS, Tool.FRAME, Tool.SHAPE)

data class EditorState(
    val project: Project,
    /** The clip that is shown, and that the tools change. */
    val clip: Int = 0,
    /** The words that are being changed, or [Project.SPEECH]. */
    val words: Int? = null,
    /** What lies over the clips and is being changed. */
    val layer: Int? = null,
    /** The sound that is being changed. Without one it is the song. */
    val sound: Int? = null,
    /** How loud it is right now, while someone speaks over the video. */
    val recording: Float? = null,
    val tool: Tool = Tool.TEMPLATES,
    val playing: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    /** What the person has to wait for, as a text. */
    val busy: Int? = null,
    /** How much of the video is ready, while it is being saved. */
    val saving: Float? = null,
    /** How much of what is said has been written down, while that goes on. */
    val writing: Float? = null,
    /** The video was just saved, or the moving picture with [gif]. */
    val saved: Boolean = false,
    val gif: Boolean = false,
    /** The preview can't go on. */
    val broken: Boolean = false,
    /** Another video is being saved, for which the preview waits. */
    val held: Boolean = false,
    /** The words of the song are being looked for, and what came of that when it needs to be said. */
    val looking: Boolean = false,
    val verseNews: Int? = null,
    /** Nobody was found in the photo, so nobody can move before the rest of it. */
    val nobody: Boolean = false,
)

class EditorScreenActions(
    val onBack: () -> Unit = {},
    val onUndo: () -> Unit = {},
    val onRedo: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onStop: () -> Unit = {},
    /** Leaves the editor while the video is still being saved. */
    val onLeave: () -> Unit = {},
    val onShare: () -> Unit = {},
    val onDone: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onToggle: () -> Unit = {},
    val onSeek: (ms: Long) -> Unit = {},
    val onTool: (Tool) -> Unit = {},
    val onClip: (Int) -> Unit = {},
    val onWords: (Int?) -> Unit = {},
    /** Writes down what is said. */
    val onSpeech: () -> Unit = {},
    val onStopSpeech: () -> Unit = {},
    val onLayer: (Int?) -> Unit = {},
    val onAddLayer: () -> Unit = {},
    val onSticker: () -> Unit = {},
    /** Looks for the color behind someone in the layer at this place, so that it can't be seen any longer. */
    val onScreen: (Int) -> Unit = {},
    /** Lays the clip over the others. */
    val onLift: () -> Unit = {},
    /** Puts something else behind the person in the clip. */
    val onBehind: () -> Unit = {},
    /** Crops the layer at this place, or the clip without one. */
    val onCrop: (layer: Int?) -> Unit = {},
    val onSound: (Int?) -> Unit = {},
    val onNoise: () -> Unit = {},
    /** Begins to record, or ends that. */
    val onRecord: () -> Unit = {},
    val onSoundOfVideo: () -> Unit = {},
    val onOtherSound: () -> Unit = {},
    val onUnmix: () -> Unit = {},
    /** Changes with the same topic that follow each other are taken back together. */
    val onChange: (topic: Any?, change: (Project) -> Project) -> Unit = { _, _ -> },
    /** Shows what a change does, from a little before the clip that it is about. */
    val onShow: () -> Unit = {},
    val onSettle: () -> Unit = {},
    val onSplit: () -> Unit = {},
    /** Looks for the moments of the clip when nobody speaks. */
    val onSilences: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val onReplace: () -> Unit = {},
    val onTemplate: (Template?) -> Unit = {},
    val onStyle: (Style) -> Unit = {},
    val onKeep: (name: String) -> Unit = {},
    val onSong: () -> Unit = {},
    val onSongTemplate: (SongTemplate) -> Unit = {},
    /** Looks for the words of the song. */
    val onVerse: () -> Unit = {},
    val onBeat: (Boolean) -> Unit = {},
)

/** Edits a video. [preview] draws it into the space it is given, and [position] is asked for as it plays. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(state: EditorState, styles: List<Style>, position: () -> Long, actions: EditorScreenActions, favorites: List<String> = emptyList(), preview: @Composable (Modifier) -> Unit) {
    val project = state.project
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val panel = (maxHeight * 0.31f).coerceIn(150.dp, 290.dp)
            val typing = WindowInsets.isImeVisible
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TopRow(state, actions)
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.aspectRatio(project.shape.ratio).background(Color.Black)) {
                        preview(Modifier.fillMaxSize())
                        Touch(state, position, actions)
                        if (state.held) {
                            Text(stringResource(R.string.editor_still_saving), Modifier.align(Alignment.Center).padding(16.dp), color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                        } else if (state.broken) {
                            Column(Modifier.align(Alignment.Center).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(stringResource(R.string.editor_broken), color = Color.White, style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = actions.onRetry) { Text(stringResource(R.string.retry), color = Color.White) }
                            }
                        }
                    }
                    state.busy?.let { Waiting(it) }
                }
                if (!typing) {
                    PlayRow(state, position, actions)
                    if (project.songPhoto == null) Strip(state, actions)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(Modifier.height(panel).widthIn(max = 640.dp).fillMaxWidth()) { Panel(state, styles, favorites, position, actions) }
                if (!typing) ToolRow(project.tools, state.tool, { it.icon }, { it.title }, actions.onTool)
            }
        }
    }
    if (state.saving != null) Saving(state.saving, state.gif, actions)
    if (state.writing != null) WritingDialog(state.writing, actions.onStopSpeech)
    if (state.saved) {
        AlertDialog(
            onDismissRequest = actions.onDone,
            title = { Text(stringResource(if (state.gif) R.string.editor_saved_gif else R.string.editor_saved), style = MaterialTheme.typography.titleMedium) },
            text = { Text(stringResource(if (state.gif) R.string.editor_saved_gif_about else R.string.editor_saved_about), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = actions.onShare) { Text(stringResource(R.string.share)) } },
            dismissButton = { TextButton(onClick = actions.onDone) { Text(stringResource(R.string.editor_done)) } },
        )
    }
}

@Composable
private fun TopRow(state: EditorState, actions: EditorScreenActions) {
    Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().height(56.dp).padding(start = 6.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Action(R.drawable.ic_close, R.string.back, onClick = actions.onBack)
        Spacer(Modifier.weight(1f))
        // Arrows that point back stay that way in every language, like on a keyboard.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Action(R.drawable.ic_undo, R.string.undo, enabled = state.canUndo, onClick = actions.onUndo)
            Action(R.drawable.ic_redo, R.string.redo, enabled = state.canRedo, onClick = actions.onRedo)
        }
        Spacer(Modifier.width(6.dp))
        Button(onClick = actions.onSave, enabled = state.project.clips.isNotEmpty() && state.busy == null && state.recording == null, shape = RoundedCornerShape(14.dp)) {
            Text(stringResource(R.string.save), style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun PlayRow(state: EditorState, position: () -> Long, actions: EditorScreenActions) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().height(48.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Action(if (state.playing) R.drawable.ic_pause else R.drawable.ic_play, if (state.playing) R.string.pause else R.string.play, onClick = actions.onToggle)
            Slider(
                value = position().toFloat().coerceIn(0f, state.project.lengthMs.toFloat()), onValueChange = { actions.onSeek(it.toLong()) },
                valueRange = 0f..state.project.lengthMs.coerceAtLeast(1).toFloat(), modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
            )
            Text(
                "${preciseText(position())} / ${preciseText(state.project.lengthMs)}", Modifier.padding(horizontal = 6.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The clips in their order. Time runs from left to right in every language, like in the player. */
@Composable
private fun Strip(state: EditorState, actions: EditorScreenActions) {
    val list = rememberLazyListState()
    LaunchedEffect(state.clip, state.project.clips.size) {
        if (list.layoutInfo.visibleItemsInfo.none { it.index == state.clip && it.offset >= 0 && it.offset + it.size <= list.layoutInfo.viewportEndOffset }) {
            list.animateScrollToItem((state.clip - 1).coerceAtLeast(0))
        }
    }
    val colors = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        LazyRow(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(bottom = 10.dp), list,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(state.project.clips) { index, clip ->
                val chosen = index == state.clip
                val label = stringResource(R.string.clip_number, "${index + 1}", preciseText(clip.shownMs))
                Box(
                    Modifier.size(46.dp, 58.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Tab) { actions.onClip(index) }
                        .border(if (chosen) 2.5.dp else 0.dp, if (chosen) colors.tertiary else Color.Transparent, RoundedCornerShape(10.dp))
                        .semantics {
                            contentDescription = label
                            selected = chosen
                        },
                ) {
                    ClipPicture(clip, Modifier.fillMaxSize())
                    Text(
                        preciseText(clip.shownMs), Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x9910181B)).padding(vertical = 1.dp),
                        color = Color.White, style = MaterialTheme.typography.labelMedium.copy(fontSize = androidx.compose.ui.unit.TextUnit(10f, androidx.compose.ui.unit.TextUnitType.Sp)), textAlign = TextAlign.Center,
                    )
                }
            }
            item(key = "add") {
                val label = stringResource(R.string.clip_add)
                Box(
                    Modifier.size(46.dp, 58.dp).clip(RoundedCornerShape(10.dp)).background(colors.secondaryContainer).clickable(role = Role.Button, onClick = actions.onAdd)
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(R.drawable.ic_add), null, tint = colors.onSecondaryContainer) }
            }
        }
    }
}

/** The buttons at the bottom that choose what the panel offers. */
@Composable
internal fun <T> ToolRow(tools: List<T>, chosen: T, icon: (T) -> Int, title: (T) -> Int, onTool: (T) -> Unit) {
    val colors = MaterialTheme.colorScheme
    HorizontalDivider(color = colors.outlineVariant)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.Center) {
        tools.forEach { entry ->
            val tint = if (entry == chosen) colors.primary else colors.onSurfaceVariant
            Column(
                Modifier.widthIn(min = 66.dp).heightIn(min = 60.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Tab) { onTool(entry) }
                    .semantics { selected = entry == chosen }.padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Icon(painterResource(icon(entry)), null, Modifier.size(22.dp), tint = tint)
                Text(stringResource(title(entry)), Modifier.padding(top = 3.dp), color = tint, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun Waiting(text: Int) {
    Row(
        Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xE610181B)).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
        Text(stringResource(text), color = Color.White, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Saving(done: Float, gif: Boolean, actions: EditorScreenActions) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(if (gif) R.string.editor_saving_gif else R.string.editor_saving), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                LineProgress(done, Modifier.fillMaxWidth())
                Text(stringResource(R.string.editor_saving_about), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = actions.onLeave) { Text(stringResource(R.string.editor_background)) } },
        dismissButton = { TextButton(onClick = actions.onStop) { Text(stringResource(R.string.cancel)) } },
    )
}
