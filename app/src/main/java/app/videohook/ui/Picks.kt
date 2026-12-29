package app.videohook.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.data.PhoneSongs
import app.videohook.data.PhoneVideos
import app.videohook.player.Track

/** The songs that are marked in a list, to do something with all of them at once. */
class Picks {
    // The number keeps the order in which they were marked.
    private val marked = mutableStateMapOf<String, Pair<Int, Track>>()
    private var count = 0

    var active by mutableStateOf(false)
        private set
    val size get() = marked.size
    val tracks: List<Track> get() = marked.values.sortedBy { it.first }.map { it.second }

    /** Everything in the list on the screen, and how to take songs out of it when it is a playlist. */
    internal var list: List<Track> = emptyList()
    internal var takeOut: ((List<Track>) -> Unit)? = null

    operator fun contains(track: Track) = track.key in marked

    fun begin(track: Track) {
        active = true
        mark(track)
    }

    fun toggle(track: Track) {
        if (marked.remove(track.key) == null) mark(track)
    }

    fun toggleAll() = if (list.all { it in this }) marked.clear() else list.forEach { if (it !in this) mark(it) }

    fun end() {
        active = false
        marked.clear()
    }

    private fun mark(track: Track) {
        marked[track.key] = count++ to track
    }
}

/** Null where songs are only played one by one. */
val LocalPicks = staticCompositionLocalOf<Picks?> { null }

/** Says which songs the list on the screen has. */
@Composable
fun PickFrom(tracks: List<Track>, takeOut: ((List<Track>) -> Unit)? = null) {
    val picks = LocalPicks.current ?: return
    SideEffect {
        picks.list = tracks
        picks.takeOut = takeOut
    }
}

/** What can be done with the marked songs. */
@Composable
fun PickBar(picks: Picks, actions: TrackActions, modifier: Modifier = Modifier) {
    val tracks = picks.tracks
    val songs = tracks.filter { PhoneSongs.isSong(it.address) }
    val videos = tracks.filter { PhoneVideos.isVideo(it.address) }
    val files = songs + videos
    val private = tracks.any { it.isPrivate }
    var more by remember { mutableStateOf(false) }

    fun act(action: () -> Unit): () -> Unit = {
        action()
        picks.end()
    }
    Surface(modifier, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp) {
        Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Action(R.drawable.ic_close, R.string.pick_end, onClick = picks::end)
            Text(stringResource(R.string.picked_count, tracks.size.toString()), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Action(R.drawable.ic_select_all, R.string.pick_all, onClick = picks::toggleAll)
            if (!private) {
                Action(R.drawable.ic_add_to_list, R.string.list_add_to, enabled = tracks.isNotEmpty(), onClick = act { actions.onAdd(tracks) })
                Action(R.drawable.ic_share, R.string.share, enabled = files.isNotEmpty(), onClick = act { actions.onShare(files) })
            }
            Box {
                Action(R.drawable.ic_more, R.string.more, enabled = tracks.isNotEmpty()) { more = true }
                DropdownMenu(more, onDismissRequest = { more = false }, shape = RoundedCornerShape(14.dp)) {
                    buildList {
                        if (private) {
                            add(R.string.private_give_back to { actions.onGiveBack(tracks) })
                            add(R.string.phone_delete to { actions.onDelete(tracks) })
                            return@buildList
                        }
                        add(R.string.play_next to { actions.onNext(tracks) })
                        add(R.string.play_last to { actions.onLast(tracks) })
                        picks.takeOut?.let { add(R.string.list_remove_song to { it(tracks) }) }
                        if (songs.isNotEmpty()) {
                            val spoken = songs.all { it.isRecording }
                            // Some of each would only change places.
                            if (spoken || songs.none { it.isRecording }) add((if (spoken) R.string.recording_to_songs else R.string.song_to_recordings) to { actions.onMove(songs) })
                        }
                        if (videos.isNotEmpty()) add(R.string.private_move to { actions.onMakePrivate(videos) })
                        if (files.isNotEmpty()) add(R.string.phone_delete to { actions.onDelete(files) })
                    }.forEach { (name, action) ->
                        DropdownMenuItem(
                            text = { Text(stringResource(name), style = MaterialTheme.typography.bodyMedium) },
                            onClick = {
                                more = false
                                act(action)()
                            },
                        )
                    }
                }
            }
        }
    }
}
