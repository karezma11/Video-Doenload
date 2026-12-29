package app.videohook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.data.Playlist
import app.videohook.data.Playlists

/** The favorites have no name of their own, since that follows the language. */
@Composable
fun nameOf(list: Playlist): String = if (list.id == Playlists.FAVORITES) stringResource(R.string.favorites) else list.name

@Composable
fun songsText(count: Int): String = LocalResources.current.getQuantityString(R.plurals.songs_count, count, count.toString())

/** Asks which playlist [count] songs should go to. [onNew] gets the name of one to make for them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToListSheet(lists: List<Playlist>, onPick: (Playlist) -> Unit, onNew: (name: String) -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(), containerColor = MaterialTheme.colorScheme.surface) {
        AddToList(lists, onPick, onNew)
    }
}

@Composable
fun AddToList(lists: List<Playlist>, onPick: (Playlist) -> Unit, onNew: (name: String) -> Unit) {
    var naming by rememberSaveable { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        item {
            Text(
                stringResource(R.string.list_add_to),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.column().padding(bottom = 8.dp).semantics { heading() },
            )
        }
        item { NewListRow { naming = true } }
        items(lists, key = { "list ${it.id}" }) { list -> ListRow(list) { onPick(list) } }
    }
    if (naming) NameDialog(R.string.list_new, "", onDone = onNew, onClose = { naming = false })
}

@Composable
fun NewListRow(onClick: () -> Unit) = IconRow(R.drawable.ic_add, stringResource(R.string.list_new), null, onClick)

@Composable
fun ListRow(list: Playlist, onClick: () -> Unit) {
    if (list.id == Playlists.FAVORITES) {
        IconRow(R.drawable.ic_heart_filled, nameOf(list), songsText(list.tracks.size), onClick)
    } else {
        PictureRow(list.tracks.firstOrNull { it.picture != null }?.picture, R.drawable.ic_queue, nameOf(list), songsText(list.tracks.size), onClick = onClick)
    }
}

@Composable
fun IconRow(icon: Int, name: String, about: String?, onClick: () -> Unit) = LineRow(name, about, onClick) {
    Box(
        Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
}

/** For anything that holds several songs. */
@Composable
fun PictureRow(picture: String?, icon: Int, name: String, about: String?, round: Boolean = false, end: @Composable () -> Unit = {}, onClick: () -> Unit) = LineRow(name, about, onClick, end) {
    Picture(picture, Modifier.size(52.dp).clip(RoundedCornerShape(if (round) 26.dp else 10.dp)), icon = icon)
}

@Composable
private fun LineRow(name: String, about: String?, onClick: () -> Unit, end: @Composable () -> Unit = {}, start: @Composable () -> Unit) {
    Row(
        Modifier.row().clickable(onClick = onClick).heightIn(min = 64.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        start()
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                name,
                style = MaterialTheme.typography.titleSmall.anyScript(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            about?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        end()
    }
}

/** Asks for a name, which can't be empty. */
@Composable
fun NameDialog(title: Int, before: String, onDone: (String) -> Unit, onClose: () -> Unit, label: Int = R.string.list_name) {
    var name by rememberSaveable { mutableStateOf(before) }
    val focus = remember { FocusRequester() }
    val done = {
        if (name.isNotBlank()) {
            onClose()
            onDone(name.trim())
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(title), style = MaterialTheme.typography.titleMedium) },
        text = {
            OutlinedTextField(
                name,
                onValueChange = { name = it.take(60) },
                label = { Text(stringResource(label)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                textStyle = MaterialTheme.typography.bodyMedium.anyScript(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { done() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            LaunchedEffect(Unit) { focus.requestFocus() }
        },
        confirmButton = { TextButton(onClick = done, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
