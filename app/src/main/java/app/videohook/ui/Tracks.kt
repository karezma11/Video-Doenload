package app.videohook.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.data.PhoneSongs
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
    val onShare: (Track) -> Unit = {},
    val onCut: (Track) -> Unit = {},
    /** Takes a song on the phone for a recording, or the other way around. */
    val onMove: (Track) -> Unit = {},
)

/** What is special about some of the tracks in a list, by [Track.key]. */
data class Marks(val playing: String? = null, val favorites: Set<String> = emptySet())

/** Everything to do with [track] that isn't playing it. [more] goes on top of the usual. */
@Composable
fun TrackMenu(open: Boolean, onClose: () -> Unit, track: Track, marks: Marks, actions: TrackActions, more: List<Pair<Int, () -> Unit>> = emptyList()) {
    DropdownMenu(open, onDismissRequest = onClose, shape = RoundedCornerShape(14.dp)) {
        val favorite = track.key in marks.favorites
        val choices = buildList {
            addAll(more)
            add(R.string.play_next to { actions.onNext(listOf(track)) })
            add(R.string.play_last to { actions.onLast(listOf(track)) })
            add((if (favorite) R.string.favorite_remove else R.string.favorite_add) to { actions.onFavorite(track) })
            add(R.string.list_add_to to { actions.onAdd(listOf(track)) })
            if (track.stream) add(R.string.download to { actions.onDownload(track.address) })
            if (PhoneSongs.isSong(track.address)) {
                add(R.string.cut to { actions.onCut(track) })
                add(R.string.share to { actions.onShare(track) })
                add((if (track.isRecording) R.string.recording_to_songs else R.string.song_to_recordings) to { actions.onMove(track) })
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
    end: @Composable RowScope.() -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    TrackLine(
        track, marks.playing == track.key,
        modifier.row().combinedClickable(
            onClickLabel = stringResource(R.string.play), onLongClickLabel = stringResource(R.string.more), onLongClick = { menu = true }, onClick = onPlay,
        ),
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

/** How a song looks in every list. */
@Composable
fun TrackLine(track: Track, playing: Boolean, modifier: Modifier, end: @Composable RowScope.() -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        Picture(track.picture, Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)), icon = if (track.stream) R.drawable.ic_library else soundIcon(track))
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                track.title,
                style = MaterialTheme.typography.titleSmall.anyScript(),
                color = if (playing) colors.primary else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                facts(authorText(track), track.seconds?.let(::timeText)),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
fun TrackCard(track: Track, marks: Marks, actions: TrackActions, width: Dp, shape: Float, onPlay: () -> Unit) {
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
                TrackMenu(menu, { menu = false }, track, marks, actions)
            }
        }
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
