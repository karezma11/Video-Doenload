package app.videohook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.data.plain
import app.videohook.player.Track

/** Chooses the song of a video from [songs], or from any file. [onAllow] is there while the phone's songs can't be seen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongSheet(songs: List<Track>, onPick: (Track) -> Unit, onFile: () -> Unit, onAllow: (() -> Unit)?, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) {
        SongChoice(songs, onPick, onFile, onAllow)
    }
}

@Composable
internal fun SongChoice(songs: List<Track>, onPick: (Track) -> Unit, onFile: () -> Unit, onAllow: (() -> Unit)?) {
    var words by rememberSaveable { mutableStateOf("") }
    val wanted = plain(words.trim())
    val shown = if (wanted.isEmpty()) songs else songs.filter { wanted in plain(it.title) || wanted in plain(it.author) }
    Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.song_choose), style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WideButton(R.drawable.ic_library, R.string.song_file, strong = false, onClick = onFile)
            if (onAllow != null) WideButton(R.drawable.ic_note, R.string.song_allow, strong = true, onClick = onAllow)
        }
        if (songs.isEmpty()) return@Column EmptyText(stringResource(R.string.song_none))
        OutlinedTextField(
            words, { words = it }, Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.song_search)) }, singleLine = true, shape = RoundedCornerShape(14.dp),
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
        )
        if (shown.isEmpty()) return@Column EmptyText(stringResource(R.string.library_nothing))
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            items(shown, key = { it.key }) { song ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPick(song) }.heightIn(min = 60.dp).padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Picture(song.picture, Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)), icon = R.drawable.ic_note)
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.titleSmall.anyScript(), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
                        Text(facts(song.author, song.seconds?.let(::timeText)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
