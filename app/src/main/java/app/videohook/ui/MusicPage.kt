package app.videohook.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.data.PhoneMusic
import app.videohook.data.Playlist
import app.videohook.data.Playlists
import app.videohook.data.Song
import app.videohook.data.Recording
import app.videohook.data.SongGroup
import app.videohook.data.SongOrder
import app.videohook.data.albums
import app.videohook.data.artists
import app.videohook.data.folders
import app.videohook.data.hidden
import app.videohook.data.matching
import app.videohook.data.monthText
import app.videohook.data.ordered
import app.videohook.data.plain
import app.videohook.data.recordings
import app.videohook.data.songs
import app.videohook.player.Track

/** A list that is open on the music page. */
data class MusicPlace(val kind: Kind, val key: String) {
    enum class Kind { LIST, ARTIST, ALBUM, FOLDER, /** Choosing songs for a playlist. */ PICK, /** The ones that make themselves. */ MOST, NEWEST, UNHEARD, FORGOTTEN, /** Old recordings. */ CLEAN }

    /** Where the back button leads. Null is the page itself. */
    fun parent() = if (kind == Kind.PICK) MusicPlace(Kind.LIST, key) else null

    fun save() = "${kind.name} $key"

    companion object {
        val FAVORITES = MusicPlace(Kind.LIST, Playlists.FAVORITES)

        fun restore(text: String?) = text?.let { MusicPlace(Kind.valueOf(it.substringBefore(' ')), it.substringAfter(' ')) }
    }
}

class MusicActions(
    /** Asks for the permission to see the songs. */
    val onAllow: () -> Unit = {},
    val onOpen: (MusicPlace?) -> Unit = {},
    val onCreate: (name: String) -> Unit = {},
    val onRename: (id: String, name: String) -> Unit = { _, _ -> },
    val onDelete: (id: String) -> Unit = {},
    val onReorder: (id: String, keys: List<String>) -> Unit = { _, _ -> },
    val onRemove: (id: String, key: String) -> Unit = { _, _ -> },
    val onAddTo: (id: String, tracks: List<Track>) -> Unit = { _, _ -> },
    /** Takes a folder out of all lists, or brings it back. */
    val onHide: (folder: String, hidden: Boolean) -> Unit = { _, _ -> },
    val tracks: TrackActions = TrackActions(),
)

/** What follows from what was played. */
data class AutoLists(
    /** In the order of how often they were listened to. */
    val most: List<Track> = emptyList(),
    val unheard: List<Track> = emptyList(),
    val forgotten: List<Track> = emptyList(),
)

/** How many artists, albums and playlists a search shows. */
private const val FEW = 3

private enum class MusicTab(val title: Int) {
    SONGS(R.string.tab_songs), LISTS(R.string.tab_lists), ARTISTS(R.string.tab_artists), ALBUMS(R.string.tab_albums),
    FOLDERS(R.string.tab_folders), RECORDINGS(R.string.tab_recordings)
}

private val kinds = mapOf(
    Recording.WHATSAPP to R.string.recordings_whatsapp, Recording.CALL to R.string.recordings_calls, Recording.VOICE to R.string.recordings_voice,
)

private val orders = mapOf(
    SongOrder.NAME to R.string.sort_name, SongOrder.ARTIST to R.string.sort_artist,
    SongOrder.NEWEST to R.string.sort_newest, SongOrder.LONGEST to R.string.sort_longest,
)

@Composable
fun MusicPage(
    phone: PhoneMusic,
    lists: List<Playlist>,
    /** What was played, to choose from next to the songs on the phone. */
    recent: List<Track>,
    auto: AutoLists,
    marks: Marks,
    place: MusicPlace?,
    padding: PaddingValues,
    actions: MusicActions,
) {
    // Coming back from a list leads to where the page was.
    val kept = rememberSaveableStateHolder()
    val picks = remember { Picks() }
    LaunchedEffect(place) { picks.end() }
    val direction = LocalLayoutDirection.current
    val room = if (!picks.active) padding else PaddingValues(
        padding.calculateStartPadding(direction), padding.calculateTopPadding(), padding.calculateEndPadding(direction), padding.calculateBottomPadding() + 72.dp,
    )
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalPicks provides picks) {
            kept.SaveableStateProvider(place?.save() ?: "tabs") { Place(phone, lists, recent, auto, marks, place, room, actions) }
        }
        if (picks.active) {
            // Only there while it is needed, so that it comes before the way back to the page.
            BackHandler { picks.end() }
            PickBar(picks, actions.tracks, Modifier.align(Alignment.BottomCenter).padding(padding).column())
        }
    }
}

@Composable
private fun Place(
    phone: PhoneMusic, lists: List<Playlist>, recent: List<Track>, auto: AutoLists, marks: Marks, place: MusicPlace?, padding: PaddingValues, actions: MusicActions,
) {
    when (place?.kind) {
        null -> MusicTabs(phone, lists, auto, marks, padding, actions)
        MusicPlace.Kind.MOST -> OpenAutomatic(R.string.list_most, R.drawable.ic_most, auto.most, R.string.list_most_empty, marks, padding, actions)
        MusicPlace.Kind.UNHEARD -> OpenAutomatic(R.string.list_unheard, R.drawable.ic_headphones, auto.unheard, R.string.list_unheard_empty, marks, padding, actions)
        MusicPlace.Kind.FORGOTTEN -> OpenAutomatic(R.string.list_forgotten, R.drawable.ic_history, auto.forgotten, R.string.list_forgotten_empty, marks, padding, actions)
        MusicPlace.Kind.NEWEST -> OpenAutomatic(R.string.list_newest, R.drawable.ic_newest, remember(phone) { newest(phone) }, R.string.music_empty, marks, padding, actions)
        MusicPlace.Kind.ARTIST -> OpenGroup(remember(phone) { phone.songs.artists() }, place, R.string.unknown_artist, R.drawable.ic_person, marks, padding, actions)
        MusicPlace.Kind.ALBUM -> OpenGroup(remember(phone) { phone.songs.albums() }, place, R.string.unknown_album, R.drawable.ic_album, marks, padding, actions)
        MusicPlace.Kind.FOLDER -> {
            val away = remember(phone, place) { phone.hidden.any { it.folder == place.key } }
            val groups = remember(phone) { (phone.songs + phone.hidden).folders() }
            OpenGroup(groups, place, R.string.folder_storage, R.drawable.ic_folder, marks, padding, actions) {
                MoreMenu(listOf((if (away) R.string.folder_show else R.string.folder_hide) to { actions.onHide(place.key, !away) }))
            }
        }

        MusicPlace.Kind.LIST -> lists.firstOrNull { it.id == place.key }?.let { OpenPlaylist(it, marks, padding, actions) }
        MusicPlace.Kind.PICK -> lists.firstOrNull { it.id == place.key }?.let { PickSongs(it, phone, recent, padding, actions) }
        MusicPlace.Kind.CLEAN -> CleanUp(
            remember(phone) { phone.recordings.filter { it.recording == Recording.WHATSAPP } }, padding,
            onDelete = { songs -> actions.tracks.onDelete(songs.map(Song::track)) }, onBack = { actions.onOpen(null) },
        )
    }
}

@Composable
private fun MusicTabs(phone: PhoneMusic, lists: List<Playlist>, auto: AutoLists, marks: Marks, padding: PaddingValues, actions: MusicActions) {
    var tab by rememberSaveable { mutableStateOf(MusicTab.SONGS) }
    var words by rememberSaveable { mutableStateOf<String?>(null) }
    var order by rememberSaveable { mutableStateOf(SongOrder.NAME) }
    var kind by rememberSaveable { mutableStateOf<Recording?>(null) }
    var naming by rememberSaveable { mutableStateOf(false) }
    val query = plain(words.orEmpty()).trim()
    val songs = remember(phone, query, order) { phone.songs.matching(query).ordered(order) }
    val artists = remember(phone) { phone.songs.artists() }
    val albums = remember(phone) { phone.songs.albums() }
    val present = remember(phone) { kinds.keys.filter { kind -> phone.recordings.any { it.recording == kind } } }
    val recordings = remember(phone, query, kind) {
        val only = kind.takeIf { query.isEmpty() && it in present }
        phone.recordings.matching(query).filter { only == null || it.recording == only }
    }
    val folders = remember(phone) { phone.songs.folders() }
    val hidden = remember(phone) { phone.hidden.folders() }
    val messages = remember(phone) { phone.recordings.filter { it.recording == Recording.WHATSAPP } }
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val months = remember(recordings, locale) { recordings.groupBy { monthText(it.addedAt, locale) } }
    val picks = LocalPicks.current
    PickFrom(
        remember(songs, recordings, tab, query.isEmpty()) {
            (if (query.isNotEmpty()) songs + recordings else if (tab == MusicTab.RECORDINGS) recordings else songs).map(Song::track)
        },
    )

    fun LazyListScope.songRows() = itemsIndexed(songs, key = { _, song -> song.id }, contentType = { _, _ -> "song" }) { index, song ->
        TrackRow(remember(song) { song.track }, marks, actions.tracks, onPlay = { actions.tracks.onPlay(songs.map { it.track }, index, null) })
    }

    // Nobody listens to messages and calls in a row, so only the one plays.
    fun LazyListScope.recordingRows(shown: List<Song> = recordings) = items(shown, key = { "recording ${it.id}" }, contentType = { "song" }) { recording ->
        val track = remember(recording) { recording.track }
        val unname = listOf(R.string.recording_unname to { actions.tracks.onName(track, "") }).takeIf { recording.isNamed }.orEmpty()
        TrackRow(track, marks, actions.tracks, onPlay = { actions.tracks.onPlay(listOf(track), 0, null) }, more = unname)
    }

    fun LazyListScope.folderRows(shown: List<SongGroup>) = items(shown, key = { "folder ${it.key}" }, contentType = { "group" }) { folder ->
        IconRow(R.drawable.ic_folder, folder.name ?: stringResource(R.string.folder_storage), facts(folder.about, songsText(folder.songs.size))) {
            actions.onOpen(MusicPlace(MusicPlace.Kind.FOLDER, folder.key))
        }
    }

    fun LazyListScope.automaticRow(kind: MusicPlace.Kind, icon: Int, name: Int, size: Int) = item(key = "$kind") {
        IconRow(icon, stringResource(name), songsText(size)) { actions.onOpen(MusicPlace(kind, "")) }
    }

    fun LazyListScope.groupRows(kind: MusicPlace.Kind, groups: List<SongGroup>) = items(groups, key = { "$kind ${it.key}" }, contentType = { "group" }) { group ->
        val artist = kind == MusicPlace.Kind.ARTIST
        PictureRow(
            group.songs.first().address, if (artist) R.drawable.ic_person else R.drawable.ic_album,
            group.name ?: stringResource(if (artist) R.string.unknown_artist else R.string.unknown_album),
            facts(group.about, songsText(group.songs.size)), round = artist,
        ) { actions.onOpen(MusicPlace(kind, group.key)) }
    }

    fun LazyListScope.listRows(shown: List<Playlist>) = items(shown, key = { "list ${it.id}" }, contentType = { "group" }) { list ->
        ListRow(list) { actions.onOpen(MusicPlace(MusicPlace.Kind.LIST, list.id)) }
    }

    /** A search goes through everything, whichever tab is open. The few that carry the name come before the songs. */
    fun LazyListScope.found(lists: List<Playlist>) {
        fun named(groups: List<SongGroup>) = groups.filter { query in plain(it.name.orEmpty()) }.take(FEW)
        fun part(title: Int, size: Int, rows: () -> Unit) {
            if (size == 0) return
            item(key = "part $title") { SectionTitle(stringResource(title), Modifier.column().padding(top = 16.dp, bottom = 8.dp)) }
            rows()
        }
        val people = named(artists)
        val records = named(albums)
        part(R.string.tab_lists, lists.size) { listRows(lists) }
        part(R.string.tab_artists, people.size) { groupRows(MusicPlace.Kind.ARTIST, people) }
        part(R.string.tab_albums, records.size) { groupRows(MusicPlace.Kind.ALBUM, records) }
        part(R.string.tab_songs, songs.size) { songRows() }
        part(R.string.tab_recordings, recordings.size) { recordingRows() }
        when {
            phone !is PhoneMusic.Ready -> item(key = "phone") { NotReady(phone, actions.onAllow) }
            lists.isEmpty() && people.isEmpty() && records.isEmpty() && songs.isEmpty() && recordings.isEmpty() -> item(key = "none") { EmptyText(stringResource(R.string.library_nothing)) }
        }
    }

    val foundLists = if (query.isEmpty()) emptyList() else lists.filter { query in plain(nameOf(it)) }.take(FEW)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, horizontalAlignment = Alignment.CenterHorizontally) {
        item(key = "title") { PageTitle(stringResource(R.string.page_music), R.string.music_search, words, onWords = { words = it }) }
        if (query.isNotEmpty()) {
            found(foundLists)
            return@LazyColumn
        }
        item(key = "tabs") {
            Box(Modifier.padding(top = 4.dp, bottom = 12.dp)) { Tabs(MusicTab.entries.map { it.title }, tab.ordinal) {
                tab = MusicTab.entries[it]
                picks?.end()
            } }
        }
        when {
            tab == MusicTab.LISTS -> {
                item(key = "new") { NewListRow { naming = true } }
                listRows(lists.take(1))
                automaticRow(MusicPlace.Kind.MOST, R.drawable.ic_most, R.string.list_most, auto.most.size)
                if (phone.songs.isNotEmpty()) {
                    automaticRow(MusicPlace.Kind.NEWEST, R.drawable.ic_newest, R.string.list_newest, minOf(phone.songs.size, NEWEST))
                    automaticRow(MusicPlace.Kind.UNHEARD, R.drawable.ic_headphones, R.string.list_unheard, auto.unheard.size)
                    automaticRow(MusicPlace.Kind.FORGOTTEN, R.drawable.ic_history, R.string.list_forgotten, auto.forgotten.size)
                }
                listRows(lists.drop(1))
            }

            phone !is PhoneMusic.Ready -> item(key = "phone") { NotReady(phone, actions.onAllow) }
            tab == MusicTab.RECORDINGS -> {
                if (present.size > 1) item(key = "kinds") { Kinds(present, kind.takeIf { it in present }) { kind = it } }
                if (recordings.isEmpty()) {
                    item(key = "empty") { EmptyText(stringResource(R.string.recordings_empty)) }
                } else {
                    if (messages.isEmpty() || kind != null && kind != Recording.WHATSAPP) {
                        item(key = "count") { Count(recordingsText(recordings.size), Modifier.column().padding(top = 12.dp)) }
                    } else {
                        item(key = "clean") {
                            Box(Modifier.padding(top = 8.dp)) {
                                IconRow(R.drawable.ic_clean, stringResource(R.string.clean_title), facts(recordingsText(messages.size), sizeText(resources, messages.sumOf { it.bytes }))) {
                                    actions.onOpen(MusicPlace(MusicPlace.Kind.CLEAN, ""))
                                }
                            }
                        }
                    }
                }
                months.forEach { (month, shown) ->
                    item(key = "month $month") { SectionTitle(month, Modifier.column().padding(top = 16.dp, bottom = 6.dp)) }
                    recordingRows(shown)
                }
            }

            tab == MusicTab.FOLDERS -> {
                folderRows(folders)
                if (hidden.isNotEmpty()) {
                    item(key = "hidden") { SectionTitle(stringResource(R.string.folders_hidden), Modifier.column().padding(top = 20.dp, bottom = 8.dp)) }
                    folderRows(hidden)
                }
            }

            phone.songs.isEmpty() -> item(key = "empty") { EmptyText(stringResource(R.string.music_empty)) }
            tab == MusicTab.SONGS -> {
                item(key = "play") {
                    PlayButtons(
                        onAll = { actions.tracks.onPlay(songs.map { it.track }, 0, false) },
                        onShuffled = { actions.tracks.onPlay(songs.map { it.track }, songs.indices.random(), true) },
                    )
                }
                item(key = "sort") { CountAndOrder(songs.size, order) { order = it } }
                songRows()
            }

            tab == MusicTab.ARTISTS -> groupRows(MusicPlace.Kind.ARTIST, artists)
            else -> groupRows(MusicPlace.Kind.ALBUM, albums)
        }
    }
    if (naming) NameDialog(R.string.list_new, "", onDone = actions.onCreate, onClose = { naming = false })
}

/** Which of the recordings to show. Null is all of them. */
@Composable
private fun Kinds(present: List<Recording>, chosen: Recording?, onPick: (Recording?) -> Unit) {
    Row(Modifier.column().horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Choice(stringResource(R.string.tab_all), chosen == null) { onPick(null) }
        present.forEach { kind -> Choice(stringResource(kinds.getValue(kind)), kind == chosen) { onPick(kind) } }
    }
}

@Composable
private fun recordingsText(count: Int): String = LocalResources.current.getQuantityString(R.plurals.recordings_count, count, count.toString())

@Composable
private fun Count(text: String, modifier: Modifier) =
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)

@Composable
private fun NotReady(phone: PhoneMusic, onAllow: () -> Unit) {
    Column(
        Modifier.column().padding(horizontal = 20.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (phone == PhoneMusic.Loading) {
            CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
            return@Column
        }
        Icon(painterResource(R.drawable.ic_note), contentDescription = null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.music_allow_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.music_allow_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onAllow, Modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp)) { Text(stringResource(R.string.music_allow)) }
    }
}

@Composable
private fun CountAndOrder(count: Int, order: SongOrder, onOrder: (SongOrder) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.column().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Count(songsText(count), Modifier.weight(1f))
        Box {
            TextButton(onClick = { open = true }) {
                Icon(painterResource(R.drawable.ic_sort), stringResource(R.string.sort), Modifier.size(18.dp))
                Text(stringResource(orders.getValue(order)), Modifier.padding(start = 6.dp))
            }
            DropdownMenu(open, onDismissRequest = { open = false }, shape = RoundedCornerShape(14.dp)) {
                orders.forEach { (value, name) ->
                    DropdownMenuItem(
                        text = { Text(stringResource(name), color = if (value == order) MaterialTheme.colorScheme.primary else Color.Unspecified) },
                        onClick = {
                            open = false
                            onOrder(value)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun OpenGroup(
    groups: List<SongGroup>, place: MusicPlace, unknown: Int, icon: Int, marks: Marks, padding: PaddingValues, actions: MusicActions, menu: @Composable () -> Unit = {},
) {
    val group = groups.firstOrNull { it.key == place.key } ?: return
    val tracks = remember(group) { group.songs.map { it.track } }
    PickFrom(tracks)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, horizontalAlignment = Alignment.CenterHorizontally) {
        heading(group.name, unknown, tracks, icon, actions, menu)
        itemsIndexed(tracks, key = { _, track -> track.key }) { index, track ->
            TrackRow(track, marks, actions.tracks, onPlay = { actions.tracks.onPlay(tracks, index, null) })
        }
    }
}

/** How many songs count as new. */
private const val NEWEST = 50

private fun newest(phone: PhoneMusic): List<Track> = phone.songs.ordered(SongOrder.NEWEST).take(NEWEST).map(Song::track)

/** A list that nobody has to look after. */
@Composable
private fun OpenAutomatic(name: Int, icon: Int, tracks: List<Track>, empty: Int, marks: Marks, padding: PaddingValues, actions: MusicActions) {
    PickFrom(tracks)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, horizontalAlignment = Alignment.CenterHorizontally) {
        heading(null, name, tracks, icon, actions)
        if (tracks.isEmpty()) item(key = "empty") { EmptyText(stringResource(empty)) }
        itemsIndexed(tracks, key = { _, track -> track.key }) { index, track ->
            TrackRow(track, marks, actions.tracks, onPlay = { actions.tracks.onPlay(tracks, index, null) })
        }
    }
}

private fun LazyListScope.heading(name: String?, unknown: Int, tracks: List<Track>, icon: Int, actions: MusicActions, menu: @Composable () -> Unit = {}) {
    item(key = "back") {
        Row(Modifier.column(), verticalAlignment = Alignment.CenterVertically) {
            // Lines the arrow itself up with the rest of the page.
            Action(R.drawable.ic_back, R.string.back, Modifier.offset(x = (-12).dp)) { actions.onOpen(null) }
            Spacer(Modifier.weight(1f))
            menu()
        }
    }
    item(key = "about") {
        Row(Modifier.column().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Picture(tracks.firstOrNull { it.picture != null }?.picture, Modifier.size(96.dp).clip(RoundedCornerShape(16.dp)), icon = icon, large = true, iconSize = 36.dp)
            Column(Modifier.weight(1f).padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    name ?: stringResource(unknown),
                    style = MaterialTheme.typography.titleLarge.anyScript(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().semantics { heading() },
                )
                Text(
                    facts(songsText(tracks.size), tracks.sumOf { it.seconds ?: 0 }.takeIf { it > 0 }?.let(::timeText)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (tracks.isNotEmpty()) {
        item(key = "play") {
            PlayButtons(
                onAll = { actions.tracks.onPlay(tracks, 0, false) },
                onShuffled = { actions.tracks.onPlay(tracks, tracks.indices.random(), true) },
                Modifier.padding(bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun OpenPlaylist(playlist: Playlist, marks: Marks, padding: PaddingValues, actions: MusicActions) {
    val favorites = playlist.id == Playlists.FAVORITES
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val state = rememberLazyListState()
    val byKey = remember(playlist) { playlist.tracks.associateBy { it.key } }
    val reorder = rememberReorder(state, remember(playlist) { playlist.tracks.map { it.key } })
    val tracks = reorder.keys.mapNotNull(byKey::get)
    val name = nameOf(playlist)
    PickFrom(tracks, takeOut = { out -> out.forEach { actions.onRemove(playlist.id, it.key) } })
    LazyColumn(Modifier.fillMaxSize(), state, contentPadding = padding, horizontalAlignment = Alignment.CenterHorizontally) {
        heading(name, 0, tracks, if (favorites) R.drawable.ic_heart_filled else R.drawable.ic_queue, actions) {
            if (!favorites) MoreMenu(listOf(R.string.list_rename to { renaming = true }, R.string.list_delete to { deleting = true }))
        }
        item(key = "add") {
            TextButton(onClick = { actions.onOpen(MusicPlace(MusicPlace.Kind.PICK, playlist.id)) }, Modifier.heightIn(min = 48.dp)) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = null, Modifier.size(20.dp))
                Text(stringResource(R.string.list_add_songs), Modifier.padding(start = 8.dp))
            }
        }
        if (tracks.isEmpty()) item(key = "empty") { EmptyText(stringResource(if (favorites) R.string.favorites_empty else R.string.list_empty)) }
        itemsIndexed(tracks, key = { _, track -> track.key }) { index, track ->
            TrackRow(
                track, marks, actions.tracks,
                onPlay = { actions.tracks.onPlay(tracks, index, null) },
                modifier = if (reorder.dragged == track.key) Modifier.reordered(reorder) else Modifier.animateItem(),
                more = if (favorites) emptyList() else listOf(R.string.list_remove_song to { actions.onRemove(playlist.id, track.key) }),
            ) {
                if (tracks.size > 1) DragHandle(reorder, track.key) { actions.onReorder(playlist.id, it) }
            }
        }
    }
    if (renaming) NameDialog(R.string.list_rename, playlist.name, onDone = { actions.onRename(playlist.id, it) }, onClose = { renaming = false })
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(name, style = MaterialTheme.typography.titleMedium.anyScript()) },
            text = { Text(stringResource(R.string.list_delete_ask), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    actions.onDelete(playlist.id)
                }) { Text(stringResource(R.string.delete_yes), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun MoreMenu(choices: List<Pair<Int, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    Box {
        Action(R.drawable.ic_more, R.string.more, tint = MaterialTheme.colorScheme.onSurfaceVariant) { open = true }
        DropdownMenu(open, onDismissRequest = { open = false }, shape = RoundedCornerShape(14.dp)) {
            choices.forEach { (name, action) ->
                DropdownMenuItem(
                    text = { Text(stringResource(name), style = MaterialTheme.typography.bodyMedium) },
                    onClick = {
                        open = false
                        action()
                    },
                )
            }
        }
    }
}

/** Marks any number of songs, and adds them to [playlist] at once. */
@Composable
private fun PickSongs(playlist: Playlist, phone: PhoneMusic, recent: List<Track>, padding: PaddingValues, actions: MusicActions) {
    var words by rememberSaveable { mutableStateOf<String?>(null) }
    var picked by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val query = words.orEmpty()
    val present = remember(playlist) { playlist.tracks.map { it.key }.toSet() }
    val songs = remember(phone, query) { phone.songs.matching(query).map(Song::track) }
    val others = remember(recent, query) {
        val onPhone = phone.songs.map { it.address }.toSet()
        recent.filter { it.key !in onPhone && plain(query).trim() in plain("${it.title} ${it.author}") }
    }
    val direction = LocalLayoutDirection.current
    val bottom = padding.calculateBottomPadding()

    @Composable
    fun row(track: Track) {
        val there = track.key in present
        val on = there || track.key in picked
        TrackLine(
            track, playing = false,
            Modifier.row().alpha(if (there) 0.5f else 1f).toggleable(on, enabled = !there, role = Role.Checkbox) { picked = if (it) picked + track.key else picked - track.key },
        ) { Box(Modifier.padding(horizontal = 12.dp)) { RadioMark(on) } }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                padding.calculateStartPadding(direction), padding.calculateTopPadding(), padding.calculateEndPadding(direction), bottom + 72.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "back") {
                Box(Modifier.column()) {
                    Action(R.drawable.ic_back, R.string.back, Modifier.offset(x = (-12).dp)) { actions.onOpen(MusicPlace(MusicPlace.Kind.LIST, playlist.id)) }
                }
            }
            item(key = "title") { PageTitle(stringResource(R.string.list_add_songs), R.string.music_search, words, onWords = { words = it }) }
            if (others.isNotEmpty()) {
                item(key = "recent") { SectionTitle(stringResource(R.string.recent), Modifier.column().padding(vertical = 8.dp)) }
                items(others, key = { "recent ${it.key}" }) { row(it) }
            }
            item(key = "phone") { SectionTitle(stringResource(R.string.music_allow_title), Modifier.column().padding(top = 16.dp, bottom = 8.dp)) }
            when {
                phone !is PhoneMusic.Ready -> item(key = "wait") { NotReady(phone, actions.onAllow) }
                songs.isEmpty() -> item(key = "none") { EmptyText(stringResource(if (query.isBlank()) R.string.music_empty else R.string.library_nothing)) }
                else -> items(songs, key = { it.key }) { row(it) }
            }
        }
        if (picked.isNotEmpty()) {
            Button(
                onClick = {
                    val all = (recent + phone.songs.map(Song::track)).associateBy { it.key }
                    actions.onAddTo(playlist.id, picked.mapNotNull(all::get))
                },
                modifier = Modifier.align(Alignment.BottomCenter).padding(padding).width(240.dp).heightIn(min = 52.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text(stringResource(R.string.list_add_count, picked.size.toString()), style = MaterialTheme.typography.titleSmall) }
        }
    }
}
