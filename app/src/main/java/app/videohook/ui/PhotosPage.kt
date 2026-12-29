package app.videohook.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.data.FolderName
import app.videohook.data.PhonePhoto
import app.videohook.data.PhotoGallery
import app.videohook.data.monthText
import app.videohook.photo.Shot

/** What the page for editing shows. */
enum class EditTab(val title: Int) { VIDEO(R.string.tab_edit_video), PHOTOS(R.string.tab_edit_photos), ALBUMS(R.string.tab_edit_albums) }

class PhotosActions(
    val onNew: () -> Unit = {},
    val onBatch: () -> Unit = {},
    val onSong: () -> Unit = {},
    val onCollage: () -> Unit = {},
    val onShot: (id: String) -> Unit = {},
    val onRemove: (id: String) -> Unit = {},
    val onPhoto: (address: String) -> Unit = {},
    /** Asks for the permission to see the photos on the phone. */
    val onAllow: () -> Unit = {},
)

/** The photos that were edited, everything to begin with, and the photos on the phone. [thumb] is where the small picture of one is. */
@Composable
fun PhotosPage(shots: List<Shot>, gallery: PhotoGallery, thumb: (Shot) -> String, padding: PaddingValues, actions: PhotosActions, tabs: @Composable () -> Unit = {}) {
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<Shot?>(null) }
    val photos = (gallery as? PhotoGallery.Ready)?.photos.orEmpty()
    val folders = remember(photos) { photos.groupBy(PhonePhoto::folder).entries.sortedByDescending { it.value.size }.map { it.key }.take(MOST_FOLDERS) }
    val locale = LocalConfiguration.current.locales[0]
    val months = remember(photos, folder, locale) { photos.filter { folder == null || it.folder == folder }.groupBy { monthText(it.takenAt, locale) } }
    LazyVerticalGrid(
        GridCells.Adaptive(82.dp), Modifier.fillMaxSize(), contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        whole("title") { Text(stringResource(R.string.page_editor), Modifier.heightIn(min = 48.dp).wrapContentHeight().semantics { heading() }, style = MaterialTheme.typography.titleLarge) }
        whole("tabs", tabs)
        whole("new") { Box(Modifier.padding(top = 10.dp)) { NewCard(R.string.photo_new, R.string.photo_new_about, R.drawable.ic_image, actions.onNew) } }
        whole("more") {
            Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(R.drawable.ic_vinyl, R.string.photo_with_song, Modifier.weight(1f), actions.onSong)
                Tile(R.drawable.ic_collage, R.string.photo_collage, Modifier.weight(1f), actions.onCollage)
                Tile(R.drawable.ic_copy, R.string.batch_short, Modifier.weight(1f), actions.onBatch)
            }
        }
        if (shots.isNotEmpty()) whole("shots") {
            Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle(stringResource(R.string.photos_yours))
                LazyRow(Modifier.bleed(20.dp), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(shots, key = { it.id }) { shot -> Own(shot, thumb(shot), { actions.onShot(shot.id) }) { deleting = shot } }
                }
            }
        }
        whole("phone") { SectionTitle(stringResource(R.string.photos_phone), Modifier.padding(bottom = 6.dp)) }
        if (gallery !is PhotoGallery.Ready) {
            whole("allow") { Allow(gallery == PhotoGallery.Loading, actions.onAllow) }
            return@LazyVerticalGrid
        }
        if (gallery.some) whole("some") { TextButton(onClick = actions.onAllow, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.photos_some)) } }
        if (photos.isEmpty()) whole("none") { Text(stringResource(R.string.photos_none), Modifier.fillMaxWidth().padding(vertical = 24.dp), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
        if (folders.size > 1) whole("folders") {
            Row(Modifier.bleed(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice(stringResource(R.string.editor_all), folder == null) { folder = null }
                folders.forEach { path -> Choice(FolderName.of(path).name ?: stringResource(R.string.folder_storage), path == folder) { folder = path } }
            }
        }
        months.forEach { (month, shown) ->
            whole("month $month") { Text(month, Modifier.padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall) }
            items(shown, key = { it.id }, contentType = { "photo" }) { photo ->
                val name = stringResource(R.string.photo_of, month)
                Picture(photo.address, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { actions.onPhoto(photo.address) }.semantics { contentDescription = name }, R.drawable.ic_image)
            }
        }
    }
    deleting?.let { shot -> Deciding(R.string.photo_remove, R.string.clip_delete, R.string.photo_remove_about, { deleting = null }) { actions.onRemove(shot.id) } }
}

private const val MOST_FOLDERS = 12

@Composable
internal fun Tile(icon: Int, title: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(16.dp), color = colors.surface, border = BorderStroke(1.dp, colors.outlineVariant)) {
        Column(Modifier.heightIn(min = 84.dp).padding(horizontal = 6.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically)) {
            Icon(painterResource(icon), null, tint = colors.primary)
            Text(stringResource(title), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

@Composable
private fun Own(shot: Shot, thumb: String, onOpen: () -> Unit, onRemove: () -> Unit) {
    val name = stringResource(R.string.photo_edit)
    Box(Modifier.width(92.dp).aspectRatio(0.82f).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onOpen).semantics { contentDescription = name }) {
        // The same file gets another picture whenever the photo changes.
        Picture("$thumb?${shot.changedAt}", Modifier.fillMaxSize(), R.drawable.ic_image)
        Box(Modifier.align(Alignment.TopEnd).size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onRemove), contentAlignment = Alignment.Center) {
            Box(Modifier.size(24.dp).background(Color(0x9910181B), CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clip_delete), Modifier.size(14.dp), tint = Color.White)
            }
        }
    }
}

@Composable
private fun Allow(loading: Boolean, onAllow: () -> Unit) {
    if (loading) return Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { Waiting(R.string.photo_wait) }
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.photos_allow), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Strong(R.string.photos_allow_button, onClick = onAllow)
    }
}
