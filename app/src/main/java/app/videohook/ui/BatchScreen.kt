package app.videohook.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.photo.BatchLook
import app.videohook.photo.BatchState
import app.videohook.photo.PhotoOutput
import app.videohook.photo.Recipe
import app.videohook.photo.Table

class BatchActions(
    val onBack: () -> Unit = {},
    val onRemove: (Uri) -> Unit = {},
    val onLook: (BatchLook) -> Unit = {},
    val onSave: (PhotoOutput) -> Unit = {},
    val onStop: () -> Unit = {},
    val onShare: () -> Unit = {},
    val sample: suspend (Uri, BatchLook) -> Bitmap? = { _, _ -> null },
)

/** Gives many photos the same look at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchScreen(state: BatchState, recipes: List<Recipe>, tables: List<Table>, actions: BatchActions) {
    var saving by rememberSaveable { mutableStateOf(false) }
    var output by remember { mutableStateOf(PhotoOutput()) }
    val look = state.look
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            // More than elsewhere, since there is a row above the filters.
            val panel = (maxHeight * 0.4f).coerceIn(180.dp, 360.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().height(56.dp).padding(start = 6.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Action(R.drawable.ic_close, R.string.back, onClick = actions.onBack)
                    Text(stringResource(R.string.batch_title), Modifier.weight(1f).padding(horizontal = 6.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Button(onClick = { saving = true }, enabled = state.photos.isNotEmpty() && state.done == null, shape = RoundedCornerShape(14.dp)) { Text(stringResource(R.string.save), style = MaterialTheme.typography.titleSmall) }
                }
                LazyVerticalGrid(
                    GridCells.Adaptive(104.dp), Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                ) { itemsIndexed(state.photos, key = { _, photo -> photo.toString() }) { _, photo -> Photo(photo, look, actions) } }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(Modifier.height(panel).widthIn(max = 640.dp).fillMaxWidth()) {
                    Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp)) { Choice(stringResource(R.string.batch_improve), look.improve) { actions.onLook(look.copy(improve = !look.improve)) } }
                    val first = state.photos.firstOrNull()
                    FilterChoice(
                        Wearing(look.adjust, look.worn, first, { adjust, worn -> first?.let { actions.sample(it, BatchLook(false, adjust, worn)) } }, { _, adjust, worn -> actions.onLook(look.copy(adjust = adjust, worn = worn)) }),
                        recipes, tables,
                    )
                }
            }
        }
    }
    if (saving) ModalBottomSheet(onDismissRequest = { saving = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) {
        BatchSaveChoice(state.photos.size, output, { output = it }) {
            saving = false
            actions.onSave(output)
        }
    }
    if (state.done != null) {
        // A phone that goes to sleep would stop in the middle.
        val view = LocalView.current
        DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
        Progress(R.string.batch_saving, state.done.toFloat() / state.photos.size.coerceAtLeast(1), actions.onStop, "\u2066${state.done} / ${state.photos.size}\u2069")
    }
    if (state.saved != null) {
        AlertDialog(
            onDismissRequest = actions.onBack,
            title = { Text(if (state.saved.isEmpty()) stringResource(R.string.photo_failed) else pluralStringResource(R.plurals.batch_saved, state.saved.size, state.saved.size.toString()), style = MaterialTheme.typography.titleMedium) },
            text = {
                val lost = if (state.failed > 0) "\n\n" + pluralStringResource(R.plurals.batch_failed, state.failed, state.failed.toString()) else ""
                Text(stringResource(R.string.batch_saved_about) + lost, style = MaterialTheme.typography.bodyMedium)
            },
            confirmButton = { if (state.saved.isNotEmpty()) TextButton(onClick = actions.onShare) { Text(stringResource(R.string.share)) } },
            dismissButton = { TextButton(onClick = actions.onBack) { Text(stringResource(R.string.editor_done)) } },
        )
    }
}

@Composable
internal fun BatchSaveChoice(count: Int, output: PhotoOutput, onOutput: (PhotoOutput) -> Unit, onSave: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(pluralStringResource(R.plurals.batch_save, count, count.toString()), style = MaterialTheme.typography.titleLarge)
        OutputChoice(output, onOutput)
        Button(onClick = onSave, Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 52.dp), shape = RoundedCornerShape(14.dp)) { Text(stringResource(R.string.save), style = MaterialTheme.typography.titleSmall) }
    }
}

@Composable
private fun Photo(photo: Uri, look: BatchLook, actions: BatchActions) {
    // The picture before stays until the next one is there.
    val picture by produceState<ImageBitmap?>(null, photo, look) { value = actions.sample(photo, look)?.asImageBitmap() ?: value }
    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.secondaryContainer)) {
        picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Box(Modifier.align(Alignment.TopEnd).size(40.dp).clip(CircleShape).clickable(role = Role.Button) { actions.onRemove(photo) }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(24.dp).background(Color(0x9910181B), CircleShape), contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.batch_remove), Modifier.size(14.dp), tint = Color.White) }
        }
    }
}
