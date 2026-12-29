package app.videohook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.data.Tags
import app.videohook.player.Track

/** What [track] says about itself while the person changes it. */
data class TagsEdit(
    val track: Track,
    /** Null until they are read. */
    val tags: Tags? = null,
    val unreadable: Boolean = false,
    /** A new cover, as a file and as what is shown. */
    val cover: ByteArray? = null,
    val picture: ImageBitmap? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagsSheet(edit: TagsEdit, onCover: () -> Unit, onSave: (Tags) -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) {
        TagsForm(edit, onCover, onSave)
    }
}

@Composable
fun TagsForm(edit: TagsEdit, onCover: () -> Unit, onSave: (Tags) -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(R.string.tags_edit), style = MaterialTheme.typography.titleMedium, modifier = Modifier.column().semantics { heading() })
        if (edit.unreadable) {
            EmptyText(stringResource(R.string.tags_unreadable))
            return@Column
        }
        if (edit.tags == null) {
            Box(Modifier.padding(40.dp)) { CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp) }
            return@Column
        }
        var tags by remember { mutableStateOf(edit.tags) }
        Row(Modifier.column(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val frame = Modifier.size(84.dp).clip(RoundedCornerShape(14.dp))
            if (edit.picture != null) {
                androidx.compose.foundation.Image(edit.picture, contentDescription = null, frame, contentScale = ContentScale.Crop)
            } else {
                Picture(edit.track.picture, frame, icon = R.drawable.ic_note, large = true, iconSize = 32.dp)
            }
            TextButton(onClick = onCover) { Text(stringResource(R.string.tags_cover)) }
        }
        Field(R.string.tags_title, tags.title) { tags = tags.copy(title = it) }
        Field(R.string.tags_artist, tags.artist) { tags = tags.copy(artist = it) }
        Field(R.string.tags_album, tags.album) { tags = tags.copy(album = it) }
        Row(Modifier.column(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(R.string.tags_genre, tags.genre, Modifier.weight(1.4f)) { tags = tags.copy(genre = it) }
            Field(R.string.tags_year, tags.year, Modifier.weight(1f), KeyboardType.Number) { tags = tags.copy(year = it) }
        }
        Button(
            onClick = { onSave(tags) }, enabled = tags.title.isNotBlank() && (tags != edit.tags || edit.cover != null),
            modifier = Modifier.column().padding(top = 6.dp).heightIn(min = 50.dp), shape = RoundedCornerShape(14.dp),
        ) { Text(stringResource(R.string.save), style = MaterialTheme.typography.titleSmall) }
    }
}

@Composable
private fun Field(label: Int, value: String, modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text, onValue: (String) -> Unit) = OutlinedTextField(
    value, onValueChange = { onValue(it.take(200)) }, modifier.column(), label = { Text(stringResource(label)) }, singleLine = true, shape = RoundedCornerShape(12.dp),
    textStyle = MaterialTheme.typography.bodyMedium.anyScript(), keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Next),
)
