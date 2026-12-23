package app.videohook.ui

import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.videohook.Find
import app.videohook.R
import app.videohook.Reason
import app.videohook.Shelf
import app.videohook.Suggestions
import app.videohook.engine.Failure
import app.videohook.engine.Format
import app.videohook.engine.Links
import app.videohook.engine.Listing
import app.videohook.engine.MediaInfo
import app.videohook.engine.Quality
import app.videohook.player.Track

class HomeActions(
    val onType: (String) -> Unit = {},
    val onGo: () -> Unit = {},
    val onOpenResult: (MediaInfo) -> Unit = {},
    val onDownload: (MediaInfo, Format) -> Unit = { _, _ -> },
    val onPlay: (MediaInfo) -> Unit = {},
    /** Shows all of the playlist that a video belongs to. */
    val onOpenPlaylist: (url: String) -> Unit = {},
    val onDownloadAll: (List<MediaInfo>, Format) -> Unit = { _, _ -> },
    /** Makes a playlist in the app out of one from YouTube. */
    val onKeepPlaylist: (Listing) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onFavorites: () -> Unit = {},
    val onMusic: () -> Unit = {},
    val tracks: TrackActions = TrackActions(),
)

/** What the page offers before anything is typed. */
data class HomeStart(val recent: List<Track> = emptyList(), val suggestions: Suggestions.State = Suggestions.State())

/** The quality to offer first: the usual one, or the best this video has when it doesn't reach that. */
fun firstChoice(qualities: List<Quality>, usual: Format): Format =
    qualities.firstOrNull { it.format == usual }?.format
        ?: qualities.firstOrNull { it.format.kind == usual.kind }?.format
        ?: qualities.first().format

@Composable
fun HomePage(text: String, find: Find, usual: Format, start: HomeStart, marks: Marks, padding: PaddingValues, actions: HomeActions) {
    // Of a playlist, everything is wanted until some of it is not.
    var picked by rememberSaveable((find as? Find.Listed)?.listing) { mutableStateOf((find as? Find.Listed)?.listing?.videos.orEmpty().map { it.url }) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "name") {
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.column().padding(top = 4.dp).semantics { heading() },
            )
        }
        item(key = "field") { Field(text, actions) }
        when (find) {
            Find.Nothing -> if (text.isEmpty()) start(start, marks, actions)
            Find.Looking -> item(key = "looking") { Looking() }
            is Find.Found -> item(key = find.info.url) { Preview(find.info, usual, actions) }
            is Find.Results -> results(find.list, marks, actions)
            is Find.Listed -> listed(find.listing, usual, picked, { picked = it }, actions)
            is Find.Failed -> item(key = "failed") { Failed(find, actions) }
        }
    }
}

@Composable
private fun Field(text: String, actions: HomeActions) {
    val keyboard = LocalSoftwareKeyboardController.current
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    val label = stringResource(R.string.field_label)
    val isLink = Links.firstUrl(text) != null
    Surface(Modifier.column(), shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(if (isLink) R.drawable.ic_link else R.drawable.ic_search),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Box(Modifier.weight(1f).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                if (text.isEmpty()) {
                    Text(
                        stringResource(R.string.field_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = actions.onType,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        textDirection = if (isLink) TextDirection.Ltr else TextDirection.Content,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboard?.hide()
                        actions.onGo()
                    }),
                )
            }
            if (text.isEmpty()) {
                Action(R.drawable.ic_paste, R.string.paste, tint = MaterialTheme.colorScheme.onSurfaceVariant) {
                    val pasted = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                    if (!pasted.isNullOrBlank()) {
                        actions.onType(Links.firstUrl(pasted) ?: pasted.trim().take(200))
                        actions.onGo()
                    }
                }
            } else {
                Action(R.drawable.ic_close, R.string.clear, tint = MaterialTheme.colorScheme.onSurfaceVariant) { actions.onType("") }
            }
        }
    }
}

private fun LazyListScope.start(start: HomeStart, marks: Marks, actions: HomeActions) {
    item(key = "shortcuts") {
        Row(Modifier.column(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Shortcut(R.drawable.ic_heart_filled, R.string.favorites, actions.onFavorites)
            Shortcut(R.drawable.ic_note, R.string.music_allow_title, actions.onMusic)
        }
    }
    if (start.recent.isNotEmpty()) {
        shelf("recent", start.recent.take(RECENT), marks, actions, 116.dp, 1f) { Heading(stringResource(R.string.recent)) }
    } else {
        item(key = "hint") {
            Text(
                stringResource(R.string.start_hint, stringResource(R.string.app_name)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.column(),
            )
        }
    }
    val (shelves, loading, failed) = start.suggestions
    item(key = "suggest") {
        Heading(stringResource(R.string.suggest)) {
            if (loading) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }
            } else {
                Action(R.drawable.ic_refresh, R.string.suggest_refresh, tint = MaterialTheme.colorScheme.onSurfaceVariant, onClick = actions.onRefresh)
            }
        }
    }
    shelves.forEachIndexed { index, shelf ->
        shelf("shelf $index", shelf.tracks, marks, actions, 212.dp, 16f / 9f) {
            Text(
                shelfText(shelf),
                style = MaterialTheme.typography.labelLarge.anyScript(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.column(),
            )
        }
    }
    when {
        shelves.isNotEmpty() -> Unit
        loading -> items(2, key = { "loading $it" }) { Blank() }
        failed -> item(key = "failed") {
            Column(Modifier.column().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.suggest_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = actions.onRefresh) { Text(stringResource(R.string.retry)) }
            }
        }
    }
}

private const val RECENT = 15

@Composable
private fun shelfText(shelf: Shelf): String = when (shelf.reason) {
    Reason.SONG -> stringResource(R.string.suggest_song, "\u2068${shelf.about}\u2069")
    Reason.ARTIST -> stringResource(R.string.suggest_artist, "\u2068${shelf.about}\u2069")
    Reason.NEW -> stringResource(R.string.suggest_new)
    Reason.CALM -> stringResource(R.string.suggest_calm)
    Reason.CLASSIC -> stringResource(R.string.suggest_classic)
}

@Composable
private fun RowScope.Shortcut(icon: Int, name: Int, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(name), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Heading(text: String, end: @Composable () -> Unit = {}) {
    Row(Modifier.column().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
        end()
    }
}

/** Songs side by side. The last one that fits is cut off, which shows that there are more. */
private fun LazyListScope.shelf(
    key: String, tracks: List<Track>, marks: Marks, actions: HomeActions, width: Dp, shape: Float, title: @Composable () -> Unit,
) = item(key = key) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        title()
        LazyRow(Modifier.bleed(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(tracks, key = { _, track -> track.key }) { index, track ->
                TrackCard(track, marks, actions.tracks, width, shape) { actions.tracks.onPlay(tracks, index, null) }
            }
        }
    }
}

/** Where a shelf will be. */
@Composable
private fun Blank() {
    val color = MaterialTheme.colorScheme.secondaryContainer
    Row(Modifier.bleed().fillMaxWidth().horizontalScroll(rememberScrollState(), enabled = false).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(3) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.width(212.dp).aspectRatio(16f / 9f).background(color, RoundedCornerShape(12.dp)))
                Box(Modifier.width(150.dp).height(12.dp).background(color, RoundedCornerShape(6.dp)))
            }
        }
    }
}

@Composable
private fun Looking() {
    Column(
        Modifier.column().padding(vertical = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
        Text(
            stringResource(R.string.looking),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Failed(find: Find.Failed, actions: HomeActions) {
    Column(
        Modifier.column().padding(horizontal = 20.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(lookFailureText(LocalResources.current, find.failure), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        // yt-dlp's own words are only useful when the app has nothing clearer to say.
        if (find.failure == Failure.UNKNOWN && find.detail != null) {
            Text(
                find.detail,
                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        TextButton(onClick = actions.onGo) { Text(stringResource(R.string.retry)) }
    }
}

@Composable
private fun Preview(info: MediaInfo, usual: Format, actions: HomeActions) {
    var format by rememberSaveable(info.url) { mutableStateOf(firstChoice(info.qualities, usual)) }
    Column(Modifier.column(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Picture(info.picture, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp))) {
            lengthText(info)?.let { Badge(it) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                info.title,
                style = MaterialTheme.typography.titleMedium.anyScript(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                facts(info.author, Links.site(info.url)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.selectableGroup()) {
                info.qualities.forEachIndexed { index, quality ->
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    QualityRow(quality, selected = quality.format == format) { format = quality.format }
                }
            }
        }
        Links.playlist(info.url)?.let { playlist ->
            TextButton(onClick = { actions.onOpenPlaylist(playlist) }) {
                Icon(painterResource(R.drawable.ic_queue), contentDescription = null, Modifier.size(20.dp))
                Text(stringResource(R.string.playlist_open), Modifier.padding(start = 8.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { actions.onDownload(info, format) },
                modifier = Modifier.weight(1.5f).heightIn(min = 52.dp),
                shape = RoundedCornerShape(14.dp),
            ) { ButtonContent(R.drawable.ic_download, R.string.download) }
            if (info.stream != null) {
                FilledTonalButton(
                    onClick = { actions.onPlay(info) },
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                    shape = RoundedCornerShape(14.dp),
                ) { ButtonContent(R.drawable.ic_play, R.string.play) }
            }
        }
    }
}

@Composable
private fun ButtonContent(icon: Int, text: Int) {
    Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp))
    Spacer(Modifier.width(8.dp))
    Text(stringResource(text), style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun lengthText(info: MediaInfo): String? =
    if (info.live) stringResource(R.string.live) else info.seconds?.let(::timeText)

@Composable
private fun QualityRow(quality: Quality, selected: Boolean, onClick: () -> Unit) {
    val resources = LocalResources.current
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioMark(selected)
        Text(
            qualityText(resources, quality),
            style = if (selected) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        quality.bytes?.let {
            Text(sizeText(resources, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun RadioMark(selected: Boolean) {
    val colors = MaterialTheme.colorScheme
    val shape = if (selected) {
        Modifier.background(colors.primary, CircleShape)
    } else {
        Modifier.border(1.5.dp, colors.outline, CircleShape)
    }
    Box(Modifier.size(20.dp).then(shape), contentAlignment = Alignment.Center) {
        if (selected) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(14.dp), tint = colors.onPrimary)
    }
}

private fun LazyListScope.results(list: List<MediaInfo>, marks: Marks, actions: HomeActions) {
    if (list.isEmpty()) item(key = "none") { EmptyText(stringResource(R.string.results_none)) }
    itemsIndexed(list, key = { _, info -> info.url }) { index, info ->
        val track = remember(info) { Track.of(info) }
        val play = { actions.tracks.onPlay(list.map(Track::of), index, null) }
        var menu by remember { mutableStateOf(false) }
        Row(
            Modifier.column().clip(RoundedCornerShape(12.dp)).combinedClickable(
                onClickLabel = stringResource(R.string.play), onLongClickLabel = stringResource(R.string.more), onLongClick = { menu = true }, onClick = play,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Picture(info.picture, Modifier.width(120.dp).height(68.dp).clip(RoundedCornerShape(10.dp))) {
                lengthText(info)?.let { Badge(it) }
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    info.title,
                    style = MaterialTheme.typography.titleSmall.anyScript(),
                    color = if (marks.playing == track.key) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                info.author?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Action(R.drawable.ic_download, R.string.download, Modifier.size(44.dp, 48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) { actions.onOpenResult(info) }
            Box {
                Action(R.drawable.ic_more, R.string.more, Modifier.size(36.dp, 48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) { menu = true }
                TrackMenu(menu, { menu = false }, track, marks, actions.tracks)
            }
        }
    }
}

/** A playlist from YouTube, to download some or all of it. */
private fun LazyListScope.listed(listing: Listing, usual: Format, picked: List<String>, onPicked: (List<String>) -> Unit, actions: HomeActions) {
    val videos = listing.videos
    item(key = "listing") {
        Column(Modifier.column(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                listing.title ?: stringResource(R.string.tab_lists),
                style = MaterialTheme.typography.titleMedium.anyScript(), maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().semantics { heading() },
            )
            Text(
                if (listing.count > videos.size) stringResource(R.string.playlist_part, videos.size.toString(), listing.count.toString()) else videosText(videos.size),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WideButton(R.drawable.ic_play, R.string.play_all, strong = false) { actions.tracks.onPlay(videos.map(Track::of), 0, false) }
                WideButton(R.drawable.ic_add_to_list, R.string.save, strong = false) { actions.onKeepPlaylist(listing) }
            }
        }
    }
    // Stays in reach however far down the choice is made.
    stickyHeader(key = "choice") {
        var format by rememberSaveable { mutableStateOf(usual) }
        var open by remember { mutableStateOf(false) }
        Column(Modifier.background(MaterialTheme.colorScheme.background).column()) {
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { actions.onDownloadAll(videos.filter { it.url in picked }, format) }, enabled = picked.isNotEmpty(),
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp), shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_download), contentDescription = null, Modifier.size(20.dp))
                    Text(stringResource(R.string.download_count, picked.size.toString()), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleSmall)
                }
                Box {
                    FilledTonalButton(onClick = { open = true }, Modifier.heightIn(min = 50.dp), shape = RoundedCornerShape(14.dp)) {
                        Text(formatText(LocalResources.current, format), style = MaterialTheme.typography.titleSmall)
                        Icon(painterResource(R.drawable.ic_collapse), contentDescription = null, Modifier.padding(start = 6.dp).size(18.dp))
                    }
                    DropdownMenu(open, onDismissRequest = { open = false }, shape = RoundedCornerShape(14.dp)) {
                        Format.entries.forEach { choice ->
                            DropdownMenuItem(
                                text = { Text(formatText(LocalResources.current, choice), color = if (choice == format) MaterialTheme.colorScheme.primary else Color.Unspecified) },
                                onClick = {
                                    open = false
                                    format = choice
                                },
                            )
                        }
                    }
                }
            }
            val all = picked.size == videos.size
            TextButton(onClick = { onPicked(if (all) emptyList() else videos.map { it.url }) }) { Text(stringResource(if (all) R.string.playlist_none else R.string.playlist_all)) }
        }
    }
    itemsIndexed(videos, key = { _, info -> info.url }) { _, info ->
        val on = info.url in picked
        Row(
            Modifier.row().toggleable(on, role = Role.Checkbox) { onPicked(if (it) picked + info.url else picked - info.url) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Picture(info.picture, Modifier.width(104.dp).height(59.dp).clip(RoundedCornerShape(10.dp))) { lengthText(info)?.let { Badge(it) } }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    info.title, style = MaterialTheme.typography.titleSmall.anyScript(), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                info.author?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            RadioMark(on)
            Spacer(Modifier.width(4.dp))
        }
    }
}

@Composable
private fun videosText(count: Int): String = LocalResources.current.getQuantityString(R.plurals.videos_count, count, count.toString())
