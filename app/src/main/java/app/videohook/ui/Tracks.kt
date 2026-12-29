package app.videohook.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.data.PhoneSongs
import app.videohook.data.PhoneVideos
import app.videohook.player.Track

/** What can be done with a song or video, wherever it is listed. */
class TrackActions(
    /** Plays a list from its [start]. With [shuffle], the others follow in any order. */
    val onPlay: (tracks: List<Track>, start: Int, shuffle: Boolean?) -> Unit = { _, _, _ -> },
    val onNext: (List<Track>) -> Unit = {},
    val onLast: (List<Track>) -> Unit = {},
    /** Asks for a playlist to add them to. */
    val onAdd: (List<Track>) -> Unit = {},
    val onFavorite: (Track) -> Unit = {},
    /** Offers the qualities of a streamed one. */
    val onDownload: (page: String) -> Unit = {},
    /** Only what is on the phone can be shared, moved, changed and deleted. */
    val onShare: (List<Track>) -> Unit = {},
    val onCut: (Track) -> Unit = {},
    /** Makes a song out of what is heard in a video. */
    val onSound: (Track) -> Unit = {},
    val onEdit: (Track) -> Unit = {},
    /** Moves videos to the private folder. */
    val onMakePrivate: (List<Track>) -> Unit = {},
    /** Puts private videos back where every app can see them. */
    val onGiveBack: (List<Track>) -> Unit = {},
    /** Takes songs for recordings, or the other way around. */
    val onMove: (List<Track>) -> Unit = {},
    val onEditTags: (Track) -> Unit = {},
    /** Gives a recording a name, or takes it away again when it is empty. */
    val onName: (Track, name: String) -> Unit = { _, _ -> },
    /** Shows what is said in a recording. */
    val onRead: (Track) -> Unit = {},
    /** Deletes the files, after asking. */
    val onDelete: (List<Track>) -> Unit = {},
)

/** What is special about some of the tracks in a list, by [Track.key]. */
data class Marks(val playing: String? = null, val favorites: Set<String> = emptySet())

/** Everything to do with [track] that isn't playing it. [more] goes on top of the usual. */
@Composable
fun TrackMenu(open: Boolean, onClose: () -> Unit, track: Track, marks: Marks, actions: TrackActions, more: List<Pair<Int, () -> Unit>> = emptyList()) {
    val picks = LocalPicks.current
    var naming by remember { mutableStateOf(false) }
    if (naming) {
        NameDialog(R.string.recording_rename, track.title, onDone = { actions.onName(track, it) }, onClose = { naming = false }, label = R.string.recording_name)
    }
    DropdownMenu(open, onDismissRequest = onClose, shape = RoundedCornerShape(14.dp)) {
        val favorite = track.key in marks.favorites
        val choices = buildList {
            if (picks != null) add(R.string.pick to { picks.begin(track) })
            addAll(more)
            if (track.isPrivate) {
                add(R.string.private_give_back to { actions.onGiveBack(listOf(track)) })
                add(R.string.phone_delete to { actions.onDelete(listOf(track)) })
                return@buildList
            }
            if (track.isRecording) add(R.string.notes_read to { actions.onRead(track) })
            add(R.string.play_next to { actions.onNext(listOf(track)) })
            add(R.string.play_last to { actions.onLast(listOf(track)) })
            add((if (favorite) R.string.favorite_remove else R.string.favorite_add) to { actions.onFavorite(track) })
            add(R.string.list_add_to to { actions.onAdd(listOf(track)) })
            if (track.stream) add(R.string.download to { actions.onDownload(track.address) })
            if (PhoneVideos.isVideo(track.address)) {
                add(R.string.edit to { actions.onEdit(track) })
                add(R.string.cut to { actions.onCut(track) })
                add(R.string.cut_sound to { actions.onSound(track) })
                add(R.string.share to { actions.onShare(listOf(track)) })
                add(R.string.private_move to { actions.onMakePrivate(listOf(track)) })
                add(R.string.phone_delete to { actions.onDelete(listOf(track)) })
            }
            if (PhoneSongs.isSong(track.address)) {
                add(R.string.cut to { actions.onCut(track) })
                add(R.string.share to { actions.onShare(listOf(track)) })
                if (track.isRecording) add(R.string.recording_rename to { naming = true }) else add(R.string.tags_edit to { actions.onEditTags(track) })
                add((if (track.isRecording) R.string.recording_to_songs else R.string.song_to_recordings) to { actions.onMove(listOf(track)) })
                add(R.string.phone_delete to { actions.onDelete(listOf(track)) })
            }
        }
        choices.forEach { (name, action) ->
            DropdownMenuItem(
                text = { Text(stringResource(name), style = MaterialTheme.typography.bodyMedium) },
                onClick = {
                    onClose()
                    action()
                },
            )
        }
    }
}

/** A song in a list. [end] goes before the button for its menu. */
@Composable
fun TrackRow(
    track: Track,
    marks: Marks,
    actions: TrackActions,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    more: List<Pair<Int, () -> Unit>> = emptyList(),
    /** For videos, which are known by their picture. */
    wide: Boolean = false,
    about: String = trackAbout(track),
    /** What was found in a recording. */
    said: AnnotatedString? = null,
    end: @Composable RowScope.() -> Unit = {},
) {
    val picks = LocalPicks.current
    if (picks?.active == true) {
        val on = track in picks
        TrackLine(track, marks.playing == track.key, modifier.row().toggleable(on, role = Role.Checkbox) { picks.toggle(track) }, about, wide, said) {
            Box(Modifier.padding(horizontal = 14.dp)) { RadioMark(on) }
        }
        return
    }
    var menu by remember { mutableStateOf(false) }
    TrackLine(
        track, marks.playing == track.key,
        modifier.row().combinedClickable(
            onClickLabel = stringResource(R.string.play), onLongClickLabel = stringResource(if (picks == null) R.string.more else R.string.pick),
            onLongClick = { picks?.begin(track) ?: run { menu = true } }, onClick = onPlay,
        ),
        about, wide, said,
    ) {
        end()
        Box {
            Action(R.drawable.ic_more, R.string.more, tint = MaterialTheme.colorScheme.onSurfaceVariant) { menu = true }
            TrackMenu(menu, { menu = false }, track, marks, actions, more)
        }
    }
}

/** The shape of a row that can be touched. */
fun Modifier.row() = column().clip(RoundedCornerShape(12.dp))

@Composable
fun trackAbout(track: Track): String = facts(authorText(track), track.seconds?.let(::timeText))

/** How a song looks in every list. */
@Composable
fun TrackLine(
    track: Track, playing: Boolean, modifier: Modifier, about: String = trackAbout(track), wide: Boolean = false, said: AnnotatedString? = null, end: @Composable RowScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.heightIn(min = if (wide) 88.dp else 64.dp), verticalAlignment = Alignment.CenterVertically) {
        if (wide) {
            Picture(track.picture, Modifier.size(128.dp, 72.dp).clip(RoundedCornerShape(10.dp))) { track.seconds?.let { Badge(timeText(it)) } }
        } else {
            Picture(track.picture, Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)), icon = if (track.stream) R.drawable.ic_library else soundIcon(track))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                track.title,
                style = MaterialTheme.typography.titleSmall.anyScript(),
                color = if (playing) colors.primary else colors.onSurface,
                maxLines = if (wide) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                about,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            said?.let { Text(it, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall.anyScript(), maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        end()
    }
}

/** What stands for a sound without a picture. */
fun soundIcon(track: Track) = if (track.isRecording) R.drawable.ic_mic else R.drawable.ic_note

@Composable
fun authorText(track: Track): String = track.author.ifEmpty { stringResource(R.string.unknown_artist) }

/** A song or video in a row that runs sideways, with a picture as wide as the card and [shape] times as high. */
@Composable
fun TrackCard(
    track: Track, marks: Marks, actions: TrackActions, width: Dp, shape: Float, more: List<Pair<Int, () -> Unit>> = emptyList(),
    /** How much of it was seen, from 0 to 1. */
    seen: Float? = null,
    onPlay: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier.width(width).clip(RoundedCornerShape(12.dp)).combinedClickable(
            onClickLabel = stringResource(R.string.play), onLongClickLabel = stringResource(R.string.more), onLongClick = { menu = true }, onClick = onPlay,
        ),
    ) {
        Picture(
            track.picture, Modifier.fillMaxWidth().aspectRatio(shape).clip(RoundedCornerShape(12.dp)),
            icon = if (track.stream) R.drawable.ic_library else soundIcon(track), large = true,
        ) {
            if (shape > 1) track.seconds?.let { Badge(timeText(it)) }
            seen?.let { Seen(it) }
        }
        Row(Modifier.padding(top = 6.dp)) {
            Column(Modifier.weight(1f).padding(start = 2.dp)) {
                Text(
                    track.title,
                    style = MaterialTheme.typography.titleSmall.anyScript(),
                    color = if (marks.playing == track.key) colors.primary else colors.onSurface,
                    // The same height for all, so that the row doesn't jump while it scrolls.
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    authorText(track),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                // On a narrow card it would leave no room for the title. Holding the card opens the menu too.
                if (shape > 1) Action(R.drawable.ic_more, R.string.more, Modifier.size(36.dp, 40.dp), tint = colors.onSurfaceVariant) { menu = true }
                TrackMenu(menu, { menu = false }, track, marks, actions, more)
            }
        }
    }
}

/** How far somebody got, along the lower edge of a picture. It fills from the left, like the line of time. */
@Composable
private fun BoxScope.Seen(share: Float) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp)) {
        drawRect(Color(0xB3FFFFFF))
        drawRect(color, size = Size(size.width * share.coerceIn(0f, 1f), size.height))
    }
}

/** The two ways to play a whole list. */
@Composable
fun PlayButtons(onAll: () -> Unit, onShuffled: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.column(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        WideButton(R.drawable.ic_play, R.string.play_all, strong = true, onAll)
        WideButton(R.drawable.ic_shuffle, R.string.play_shuffled, strong = false, onShuffled)
    }
}

@Composable
fun RowScope.WideButton(icon: Int, text: Int, strong: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
        colors = if (strong) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
    ) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(text), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** For the versions of Android that don't ask by themselves. */
@Composable
fun DeleteDialog(count: Int, onClose: () -> Unit, onDelete: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(facts(stringResource(R.string.phone_delete), count.takeIf { it > 1 }?.toString()), style = MaterialTheme.typography.titleMedium) },
    text = { Text(stringResource(R.string.phone_delete_ask), style = MaterialTheme.typography.bodyMedium) },
    confirmButton = { TextButton(onClick = onDelete) { Text(stringResource(R.string.delete_yes), color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
)
