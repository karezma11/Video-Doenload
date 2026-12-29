package app.videohook.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.edit.Words
import app.videohook.photo.Aim
import app.videohook.photo.Area
import app.videohook.photo.Erasing
import app.videohook.photo.Exporter
import app.videohook.photo.Kit
import app.videohook.photo.PhotoFormat
import app.videohook.photo.PhotoOutput
import app.videohook.photo.PhotoState
import app.videohook.photo.PhotoTool
import app.videohook.photo.Piece
import app.videohook.photo.Recipe
import app.videohook.photo.Shot
import app.videohook.photo.Stroke
import app.videohook.photo.Table

class PhotoActions(
    val onBack: () -> Unit = {},
    val onUndo: () -> Unit = {},
    val onRedo: () -> Unit = {},
    val onSave: (PhotoOutput) -> Unit = {},
    val onShare: () -> Unit = {},
    val onDone: () -> Unit = {},
    /** Goes on with a song on the finished photo. */
    val onSong: () -> Unit = {},
    val onStop: () -> Unit = {},
    val onTool: (PhotoTool) -> Unit = {},
    /** Changes with the same topic that follow each other are taken back together. */
    val onChange: (topic: Any?, change: (Shot) -> Shot) -> Unit = { _, _ -> },
    val onSettle: () -> Unit = {},
    val onStroke: (Stroke) -> Unit = {},
    /** A finger touched the photo here, which is counted in parts of it. */
    val onTap: (x: Float, y: Float) -> Unit = { _, _ -> },
    /** The area that is being changed was moved. */
    val onArea: (Area) -> Unit = {},
    val onPart: (Int?) -> Unit = {},
    val onAddPart: (Area) -> Unit = {},
    val onAddPeople: () -> Unit = {},
    val onWords: (Int?) -> Unit = {},
    val onAddWords: (Words) -> Unit = {},
    val onSticker: (Int?) -> Unit = {},
    val onAddSticker: () -> Unit = {},
    val onAddPicture: () -> Unit = {},
    val onErasing: (Erasing) -> Unit = {},
    val onLetters: () -> Unit = {},
    val onPickAll: () -> Unit = {},
    val onErase: () -> Unit = {},
    val onClearChosen: () -> Unit = {},
    val onAim: (Aim) -> Unit = {},
    val onPeople: () -> Unit = {},
    val onBackdropPicture: () -> Unit = {},
    val onFaces: () -> Unit = {},
    val onEnlarge: () -> Unit = {},
    val onImprove: () -> Unit = {},
    val onRevive: () -> Unit = {},
    val onKeep: (name: String) -> Unit = {},
    val onBring: () -> Unit = {},
    val onForgetRecipe: (Recipe) -> Unit = {},
    val onForgetTable: (Table) -> Unit = {},
    val sample: suspend (Shot) -> Bitmap? = { null },
)

/** Edits a photo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoScreen(state: PhotoState?, recipes: List<Recipe>, tables: List<Table>, actions: PhotoActions) {
    var brush by remember { mutableStateOf(Brush()) }
    var ratio by rememberSaveable { mutableStateOf(Ratio.FREE) }
    var comparing by remember { mutableStateOf(false) }
    var saving by rememberSaveable { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val panel = (maxHeight * 0.32f).coerceIn(150.dp, 300.dp)
            val typing = WindowInsets.isImeVisible
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TopRow(state, { comparing = it }, { saving = true }, actions)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (state != null) PhotoView(state, brush, ratio.of(state.shot), comparing, actions, Modifier.fillMaxSize().padding(horizontal = 12.dp))
                    if (state == null) Waiting(R.string.photo_opening) else if (state.busy != null && state.busy.done == null) Waiting(state.busy.text)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(Modifier.height(panel).widthIn(max = 640.dp).fillMaxWidth()) {
                    if (state != null) PhotoPanel(state, recipes, tables, brush, { brush = it }, ratio, { ratio = it }, actions)
                }
                if (!typing && state != null) {
                    ToolRow(PhotoTool.entries, state.tool, { it.icon }, { it.title }) { tool ->
                        brush = if (tool == PhotoTool.ERASE && state.erasing == Erasing.SPOTS) Brush(0.025f) else Brush()
                        actions.onTool(tool)
                    }
                }
            }
        }
    }
    if (state == null) return
    if (saving) PhotoSave(state.shot, onSave = { saving = false; actions.onSave(it) }, onClose = { saving = false })
    state.busy?.done?.let { done -> Progress(state.busy.text, done, actions.onStop) }
    if (state.saved != null) {
        AlertDialog(
            onDismissRequest = actions.onDone,
            title = { Text(stringResource(R.string.photo_saved), style = MaterialTheme.typography.titleMedium) },
            text = { Text(stringResource(R.string.photo_saved_about), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = actions.onSong) { Text(stringResource(R.string.photo_song)) }
                TextButton(onClick = actions.onShare) { Text(stringResource(R.string.share)) }
            },
            dismissButton = { TextButton(onClick = actions.onDone) { Text(stringResource(R.string.editor_done)) } },
        )
    }
}

@Composable
private fun TopRow(state: PhotoState?, onCompare: (Boolean) -> Unit, onSave: () -> Unit, actions: PhotoActions) {
    Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().height(56.dp).padding(start = 6.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Action(R.drawable.ic_close, R.string.back, onClick = actions.onBack)
        Spacer(Modifier.weight(1f))
        // Arrows that point back stay that way in every language, like on a keyboard.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Action(
                R.drawable.ic_compare, R.string.photo_compare, enabled = state != null && state.tool != PhotoTool.CROP,
                modifier = Modifier.holding(onCompare), onClick = {},
            )
            Action(R.drawable.ic_undo, R.string.undo, enabled = state?.canUndo == true, onClick = actions.onUndo)
            Action(R.drawable.ic_redo, R.string.redo, enabled = state?.canRedo == true, onClick = actions.onRedo)
        }
        Spacer(Modifier.width(6.dp))
        Button(onClick = onSave, enabled = state != null && state.busy == null, shape = RoundedCornerShape(14.dp)) { Text(stringResource(R.string.save), style = MaterialTheme.typography.titleSmall) }
    }
}

/** A question with one answer that does something. */
@Composable
internal fun Deciding(title: Int, yes: Int, about: Int? = null, onClose: () -> Unit, onYes: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(title), style = MaterialTheme.typography.titleMedium) },
        text = about?.let { { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) } },
        confirmButton = { TextButton(onClick = { onClose(); onYes() }) { Text(stringResource(yes)) } },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Something that takes so long that people want to know how far it is. */
@Composable
internal fun Progress(text: Int, done: Float, onStop: () -> Unit, far: String = "\u2066${percent(done)}\u2069") {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(text), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LineProgress(done, Modifier.fillMaxWidth())
                Text(far, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { TextButton(onClick = onStop) { Text(stringResource(R.string.cancel)) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhotoSave(shot: Shot, onSave: (PhotoOutput) -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) { PhotoSaveChoice(shot, onSave) }
}

private val SIZES_SAVED = listOf(null, 2_048, 1_080)

@Composable
internal fun PhotoSaveChoice(shot: Shot, onSave: (PhotoOutput) -> Unit) {
    var output by remember { mutableStateOf(PhotoOutput(if (shot.isClear) PhotoFormat.PNG else PhotoFormat.JPG)) }
    val context = LocalContext.current
    val most = remember { Exporter.most(context) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.save), style = MaterialTheme.typography.titleLarge)
        OutputChoice(output) { output = it }
        val (wide, high) = Exporter.size(shot, output, most)
        Text(stringResource(R.string.photo_points, "\u2066$wide × $high\u2069"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (shot.isClear && output.format == PhotoFormat.JPG) About(R.string.photo_clear_jpg)
        Button(onClick = { onSave(output) }, Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 52.dp), shape = RoundedCornerShape(14.dp)) { Text(stringResource(R.string.save), style = MaterialTheme.typography.titleSmall) }
    }
}

@Composable
internal fun OutputChoice(output: PhotoOutput, onOutput: (PhotoOutput) -> Unit) {
    Heading(R.string.photo_format)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { PhotoFormat.entries.forEach { format -> Choice(format.label, format == output.format) { onOutput(output.copy(format = format)) } } }
    Heading(R.string.photo_size)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SIZES_SAVED.forEach { size -> Choice(size?.let { "\u2066$it\u2069" } ?: stringResource(R.string.photo_size_full), size == output.longest) { onOutput(output.copy(longest = size)) } }
    }
}

/** Explains why a tool needs a download once, and shows how far that is. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun KitSheet(need: List<Piece>, states: Map<Piece, Kit.State>, onFetch: () -> Unit, onStop: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) {
        KitContent(need, states, onFetch, onStop)
    }
}

@Composable
internal fun KitContent(need: List<Piece>, states: Map<Piece, Kit.State>, onFetch: () -> Unit, onStop: () -> Unit) {
    val resources = LocalResources.current
    // A sheet that grows while it opens would stay small.
    Column(Modifier.fillMaxWidth().heightIn(min = 260.dp).padding(start = 24.dp, end = 24.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.kit_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.kit_about, "\u2068${sizeText(resources, need.sumOf { it.size })}\u2069"), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.kit_private), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val now = need.map { states[it] ?: Kit.State.Missing }
        if (now.any { it is Kit.State.Coming }) {
            val done = need.zip(now).sumOf { (piece, state) -> piece.size * when (state) { is Kit.State.Coming -> state.done.toDouble(); Kit.State.Ready -> 1.0; else -> 0.0 } } / need.sumOf { it.size }
            LineProgress(done.toFloat(), Modifier.fillMaxWidth())
            Text(stringResource(R.string.kit_coming, "\u2066${percent(done.toFloat())}\u2069"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row { WideButton(R.drawable.ic_close, R.string.cancel, strong = false, onClick = onStop) }
        } else {
            val problem = if (Kit.State.NoSpace in now) R.string.error_no_space else if (Kit.State.Failed in now) R.string.speech_model_failed else null
            if (problem != null) Text(stringResource(problem), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            Row { WideButton(R.drawable.ic_download, R.string.speech_model_fetch, strong = true, onClick = onFetch) }
        }
    }
}
