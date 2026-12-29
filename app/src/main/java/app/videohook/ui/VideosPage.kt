package app.videohook.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.videohook.R
import app.videohook.data.PhoneGallery
import app.videohook.data.PhoneVideo
import app.videohook.data.Vault
import app.videohook.data.VideoOrder
import app.videohook.data.Watched
import app.videohook.data.folders
import app.videohook.data.matching
import app.videohook.data.ordered
import app.videohook.data.plain
import app.videohook.data.videos
import app.videohook.lan.Lan
import app.videohook.player.Track

/** What is open on the page. [key] is the path of a folder, or a place on the network. */
data class VideoPlace(val kind: Kind, val key: String = "") {
    enum class Kind { FOLDER, PRIVATE, NETWORK }

    fun save() = "${kind.name} $key"

    /** Where the way back leads. Null is the page itself. */
    fun parent(): VideoPlace? = if (kind != Kind.NETWORK || key.isEmpty()) null else {
        val address = key.toUri()
        copy(key = if (address.pathSegments.isEmpty()) "" else Lan.folderOf(address).toString())
    }

    companion object {
        fun restore(text: String?) = text?.let { VideoPlace(Kind.valueOf(it.substringBefore(' ')), it.substringAfter(' ')) }
    }
}

class VideoActions(
    /** Asks for the permission to see the videos. */
    val onAllow: () -> Unit = {},
    val onOpen: (VideoPlace?) -> Unit = {},
    /** Asks for the fingerprint first. */
    val onPrivate: () -> Unit = {},
    /** Plays what a link leads to, without looking at a page first if it is a file or a live stream. */
    val onLink: (String) -> Unit = {},
    /** Takes a video off the row of those to be continued. */
    val onForget: (Track) -> Unit = {},
    val tracks: TrackActions = TrackActions(),
)

/** Everything the page shows. */
data class VideoShelf(
    val gallery: PhoneGallery = PhoneGallery.Loading,
    val watched: List<Watched> = emptyList(),
    val private: List<Track> = emptyList(),
    /** Sizes of the private ones, by [Track.id]. */
    val moving: Vault.Moving? = null,
)

private enum class VideoTab(val title: Int) { ALL(R.string.tab_all), FOLDERS(R.string.tab_folders) }

private val orders = mapOf(
    VideoOrder.NEWEST to R.string.sort_newest, VideoOrder.NAME to R.string.sort_name,
    VideoOrder.LONGEST to R.string.sort_longest, VideoOrder.LARGEST to R.string.sort_largest,
)

@Composable
fun VideosPage(shelf: VideoShelf, marks: Marks, place: VideoPlace?, padding: PaddingValues, actions: VideoActions, network: @Composable (PaddingValues) -> Unit = {}) {
    val kept = rememberSaveableStateHolder()
    val picks = remember { Picks() }
    LaunchedEffect(place) { picks.end() }
    val direction = LocalLayoutDirection.current
    val room = if (!picks.active) padding else PaddingValues(
        padding.calculateStartPadding(direction), padding.calculateTopPadding(), padding.calculateEndPadding(direction), padding.calculateBottomPadding() + 72.dp,
    )
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalPicks provides picks) {
            kept.SaveableStateProvider(place?.save() ?: "all") {
                when (place?.kind) {
                    null -> AllVideos(shelf, marks, room, actions)
                    VideoPlace.Kind.FOLDER -> OpenFolder(shelf, place.key, marks, room, actions)
                    VideoPlace.Kind.PRIVATE -> OpenPrivate(shelf, marks, room, actions)
                    VideoPlace.Kind.NETWORK -> network(padding)
                }
            }
        }
        if (picks.active) {
            BackHandler { picks.end() }
            PickBar(picks, actions.tracks, Modifier.align(Alignment.BottomCenter).padding(padding).column())
        }
    }
}

@Composable
private fun aboutVideo(video: PhoneVideo, folder: Boolean): String = facts(
    video.folder.substringAfterLast('/').takeIf { folder }, sizeText(LocalResources.current, video.bytes).takeIf { video.bytes > 0 },
    // The marks keep the letter behind the number in Arabic too.
    video.lines.takeIf { it > 0 }?.let { "\u2066${it}p\u2069" },
)

/** Moves are slow with long videos, and can go on while the person does something else. */
private fun LazyListScope.moving(moving: Vault.Moving?) {
    if (moving == null) return
    item(key = "moving") {
        Column(Modifier.column().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.private_moving), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LinearProgressIndicator(progress = { if (moving.total > 0) moving.done.toFloat() / moving.total else 0f }, Modifier.fillMaxWidth())
        }
    }
}

private fun LazyListScope.videoRows(videos: List<PhoneVideo>, marks: Marks, actions: VideoActions, folder: Boolean) =
    itemsIndexed(videos, key = { _, video -> video.id }, contentType = { _, _ -> "video" }) { index, video ->
        TrackRow(remember(video) { video.track }, marks, actions.tracks, { actions.tracks.onPlay(videos.map { it.track }, index, null) }, wide = true, about = aboutVideo(video, folder))
    }

@Composable
private fun AllVideos(shelf: VideoShelf, marks: Marks, padding: PaddingValues, actions: VideoActions) {
    var tab by rememberSaveable { mutableStateOf(VideoTab.ALL) }
    var words by rememberSaveable { mutableStateOf<String?>(null) }
    var order by rememberSaveable { mutableStateOf(VideoOrder.NEWEST) }
    var linking by rememberSaveable { mutableStateOf(false) }
    val query = plain(words.orEmpty()).trim()
    val gallery = shelf.gallery
    val videos = remember(gallery, query, order) { gallery.videos.matching(query).ordered(order) }
    val folders = remember(gallery) { gallery.videos.folders() }
    val picks = LocalPicks.current
    PickFrom(remember(videos) { videos.map { it.track } })
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, horizontalAlignment = Alignment.CenterHorizontally) {
        item(key = "title") { PageTitle(stringResource(R.string.page_videos), R.string.videos_search, words, onWords = { words = it }) }
        if (query.isEmpty()) {
            item(key = "places") {
                Row(Modifier.column().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Shortcut(R.drawable.ic_lock, R.string.private_short, actions.onPrivate)
                    Shortcut(R.drawable.ic_link, R.string.link_short) { linking = true }
                    Shortcut(R.drawable.ic_computer, R.string.network_short) { actions.onOpen(VideoPlace(VideoPlace.Kind.NETWORK)) }
                }
            }
            moving(shelf.moving)
            if (shelf.watched.isNotEmpty()) {
                val seen = shelf.watched.associateBy { it.track.key }
                shelf(
                    "watched", shelf.watched.map { it.track }, marks, actions.tracks, 188.dp, 16f / 9f,
                    more = { listOf(R.string.watched_forget to { actions.onForget(it) }) },
                    seen = { track -> seen[track.key]?.let { it.positionMs.toFloat() / it.lengthMs } },
                    // They have nothing to do with each other.
                    onPlay = { index -> actions.tracks.onPlay(listOf(shelf.watched[index].track), 0, null) },
                ) { Heading(stringResource(R.string.watched)) }
            }
        }
        when {
            gallery !is PhoneGallery.Ready -> item(key = "phone") {
                NotAllowed(R.drawable.ic_library, R.string.videos_allow_title, R.string.videos_allow_hint, loading = gallery == PhoneGallery.Loading, actions.onAllow)
            }

            query.isNotEmpty() -> if (videos.isEmpty()) item(key = "none") { EmptyText(stringResource(R.string.library_nothing)) } else videoRows(videos, marks, actions, folder = true)
            else -> {
                item(key = "tabs") {
                    Box(Modifier.padding(top = 8.dp, bottom = 4.dp)) { Tabs(VideoTab.entries.map { it.title }, tab.ordinal) {
                        tab = VideoTab.entries[it]
                        picks?.end()
                    } }
                }
                if (gallery.some) {
                    item(key = "some") {
                        TextButton(onClick = actions.onAllow, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.videos_some)) }
                    }
                }
                when {
                    gallery.videos.isEmpty() -> item(key = "empty") { EmptyText(stringResource(R.string.videos_empty)) }
                    tab == VideoTab.FOLDERS -> items(folders, key = { "folder ${it.path}" }) { folder ->
                        PictureRow(folder.videos.first().address, R.drawable.ic_folder, folder.place.name ?: stringResource(R.string.folder_storage), facts(folder.place.inside, videosText(folder.videos.size)), round = false) {
                            actions.onOpen(VideoPlace(VideoPlace.Kind.FOLDER, folder.path))
                        }
                    }

                    else -> {
                        item(key = "sort") { CountAndOrder(videosText(videos.size), orders, order) { order = it } }
                        videoRows(videos, marks, actions, folder = true)
                    }
                }
            }
        }
    }
    if (linking) {
        LinkDialog(onClose = { linking = false }) {
            linking = false
            actions.onLink(it)
        }
    }
}

/** The name of what is open, with the way back above it. */
fun LazyListScope.opened(name: String, about: String, onBack: () -> Unit, menu: @Composable () -> Unit = {}) {
    item(key = "back") {
        Row(Modifier.column(), verticalAlignment = Alignment.CenterVertically) {
            // Lines the arrow itself up with the rest of the page.
            Action(R.drawable.ic_back, R.string.back, Modifier.offset(x = (-12).dp), onClick = onBack)
            Spacer(Modifier.weight(1f))
            menu()
        }
    }
    item(key = "about") {
        Column(Modifier.column().padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(name, style = MaterialTheme.typography.titleLarge.anyScript(), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().semantics { heading() })
            Text(about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun OpenFolder(shelf: VideoShelf, path: String, marks: Marks, padding: PaddingValues, actions: VideoActions) {
    val videos = remember(shelf.gallery, path) { shelf.gallery.videos.filter { it.folder == path } }
    val folder = remember(videos) { videos.folders().firstOrNull() }
    val resources = LocalResources.current
    PickFrom(remember(videos) { videos.map { it.track } })
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, horizontalAlignment = Alignment.CenterHorizontally) {
        item(key = "top") { }
        if (folder == null) {
            item(key = "empty") { EmptyText(stringResource(R.string.videos_empty)) }
            return@LazyColumn
        }
        opened(folder.place.name ?: resources.getString(R.string.folder_storage), "", { actions.onOpen(null) })
        item(key = "facts") { Count(facts(videosText(videos.size), sizeText(resources, videos.sumOf { it.bytes })), Modifier.column().padding(bottom = 8.dp)) }
        videoRows(videos, marks, actions, folder = false)
    }
}

@Composable
private fun OpenPrivate(shelf: VideoShelf, marks: Marks, padding: PaddingValues, actions: VideoActions) {
    val name = stringResource(R.string.private_title)
    val hint = stringResource(R.string.private_hint)
    PickFrom(shelf.private)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, horizontalAlignment = Alignment.CenterHorizontally) {
        opened(name, hint, { actions.onOpen(null) })
        moving(shelf.moving)
        if (shelf.private.isEmpty()) item(key = "empty") { EmptyText(stringResource(R.string.private_empty)) }
        itemsIndexed(shelf.private, key = { _, track -> track.id }) { index, track ->
            TrackRow(track, marks, actions.tracks, { actions.tracks.onPlay(shelf.private, index, null) }, wide = true, about = "")
        }
    }
}

/** Says what it means before anything is moved. */
@Composable
fun PrivateDialog(onClose: () -> Unit, onMove: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.private_move), style = MaterialTheme.typography.titleMedium) },
    text = { Text(stringResource(R.string.private_move_ask), style = MaterialTheme.typography.bodyMedium) },
    confirmButton = { TextButton(onClick = onMove) { Text(stringResource(R.string.private_move_yes)) } },
    dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
)

@Composable
private fun LinkDialog(onClose: () -> Unit, onLink: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.link_title), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.link_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    text, { text = it }, Modifier.fillMaxWidth(), singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                    label = { Text(stringResource(R.string.link_field)) },
                )
            }
        },
        confirmButton = { TextButton(onClick = { onLink(text.trim()) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.play)) } },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
