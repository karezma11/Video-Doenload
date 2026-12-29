package app.videohook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.album.Album

class AlbumsActions(val onNew: () -> Unit = {}, val onCollage: () -> Unit = {}, val onOpen: (id: String) -> Unit = {}, val onRemove: (id: String) -> Unit = {})

/** The albums and collages that someone made. [thumb] is where the picture of the cover of one is. */
@Composable
fun AlbumsPage(albums: List<Album>, thumb: (Album) -> String, padding: PaddingValues, actions: AlbumsActions, tabs: @Composable () -> Unit = {}) {
    var deleting by remember { mutableStateOf<Album?>(null) }
    LazyVerticalGrid(
        GridCells.Adaptive(140.dp), Modifier.fillMaxSize(), contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        whole("title") { Text(stringResource(R.string.page_editor), Modifier.heightIn(min = 48.dp).wrapContentHeight().semantics { heading() }, style = MaterialTheme.typography.titleLarge) }
        whole("tabs", tabs)
        whole("new") { NewCard(R.string.albums_new, R.string.albums_new_about, R.drawable.ic_book, actions.onNew) }
        whole("collage") { NewCard(R.string.photo_collage, R.string.collage_about, R.drawable.ic_collage, actions.onCollage) }
        whole("yours") { SectionTitle(stringResource(R.string.albums_yours), Modifier.padding(top = 6.dp)) }
        if (albums.isEmpty()) whole("none") { Text(stringResource(R.string.albums_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(albums, key = { it.id }) { album -> Own(album, thumb(album), { actions.onOpen(album.id) }) { deleting = album } }
    }
    deleting?.let { album -> Deciding(R.string.album_remove, R.string.clip_delete, R.string.album_remove_about, { deleting = null }) { actions.onRemove(album.id) } }
}

@Composable
private fun Own(album: Album, thumb: String, onOpen: () -> Unit, onRemove: () -> Unit) {
    val title = album.title.ifBlank { stringResource(if (album.isCollage) R.string.photo_collage else R.string.album_unnamed) }
    val open = stringResource(R.string.album_open, title)
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = open, onClick = onOpen)) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.76f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))) {
            // The same file gets another picture whenever the album changes.
            Picture("$thumb?${album.changedAt}", Modifier.fillMaxSize(), R.drawable.ic_book, large = true)
            Box(Modifier.align(Alignment.TopEnd).size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onRemove), contentAlignment = Alignment.Center) {
                Box(Modifier.size(26.dp).background(Color(0x9910181B), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clip_delete), Modifier.size(15.dp), tint = Color.White)
                }
            }
        }
        Text(title, Modifier.padding(top = 6.dp, start = 2.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val count = album.photos
        Text(pluralStringResource(R.plurals.album_photos, count, count.toString()), Modifier.padding(start = 2.dp, bottom = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
