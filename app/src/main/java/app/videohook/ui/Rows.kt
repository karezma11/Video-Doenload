package app.videohook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.player.Track

/** What stands where a list from the phone would be, until the person lets the app see it. */
@Composable
fun NotAllowed(icon: Int, title: Int, hint: Int, loading: Boolean, onAllow: () -> Unit) {
    Column(
        Modifier.column().padding(horizontal = 20.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
            return@Column
        }
        Icon(painterResource(icon), contentDescription = null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onAllow, Modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp)) { Text(stringResource(R.string.music_allow)) }
    }
}

/** How many there are, in quiet letters. */
@Composable
fun Count(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)

/** How many there are, and which come first. */
@Composable
fun <T> CountAndOrder(count: String, orders: Map<T, Int>, order: T, onOrder: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.column().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Count(count, Modifier.weight(1f))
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

/** A button with three dots, and what it offers. */
@Composable
fun MoreMenu(choices: List<Pair<Int, () -> Unit>>) {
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

/** A large button that leads to another place. */
@Composable
fun RowScope.Shortcut(icon: Int, name: Int, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(name), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Songs or videos side by side. The last one that fits is cut off, which shows that there are more. */
fun LazyListScope.shelf(
    key: String, tracks: List<Track>, marks: Marks, actions: TrackActions, width: Dp, shape: Float,
    more: (Track) -> List<Pair<Int, () -> Unit>> = { emptyList() }, seen: (Track) -> Float? = { null },
    onPlay: (Int) -> Unit = { actions.onPlay(tracks, it, null) }, title: @Composable () -> Unit,
) = item(key = key) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        title()
        LazyRow(Modifier.bleed(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(tracks, key = { _, track -> track.key }) { index, track ->
                TrackCard(track, marks, actions, width, shape, more(track), seen(track)) { onPlay(index) }
            }
        }
    }
}
