package app.videohook.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.data.Song

private enum class Age(val title: Int, val days: Int) {
    ALL(R.string.tab_all, 0), MONTH(R.string.clean_month, 30), QUARTER(R.string.clean_quarter, 91), YEAR(R.string.clean_year, 365)
}

/** Finds old messages, and deletes many at once. Choosing an age marks all of them, and each can be kept with a touch. */
@Composable
fun CleanUp(recordings: List<Song>, padding: PaddingValues, onDelete: (List<Song>) -> Unit, onBack: () -> Unit, now: Long = System.currentTimeMillis()) {
    val resources = LocalResources.current
    var age by rememberSaveable { mutableStateOf(Age.ALL) }
    val shown = remember(recordings, age) { recordings.filter { now / 1000 - it.addedAt >= age.days * 86_400L }.sortedBy { it.addedAt } }
    var kept by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var picked by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    val marked = if (age == Age.ALL) picked.toSet() else shown.map { it.id }.toSet() - kept.toSet()
    val chosen = shown.filter { it.id in marked }
    val direction = LocalLayoutDirection.current

    fun size(songs: List<Song>) = sizeText(resources, songs.sumOf { it.bytes })
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                padding.calculateStartPadding(direction), padding.calculateTopPadding(), padding.calculateEndPadding(direction), padding.calculateBottomPadding() + 72.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "back") { Box(Modifier.column()) { Action(R.drawable.ic_back, R.string.back, Modifier.offset(x = (-12).dp), onClick = onBack) } }
            item(key = "about") {
                Column(Modifier.column().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.clean_title), style = MaterialTheme.typography.titleLarge)
                    val count = resources.getQuantityString(R.plurals.recordings_count, recordings.size, recordings.size.toString())
                    Text(facts(count, size(recordings)), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.clean_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item(key = "ages") {
                Row(Modifier.column().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Age.entries.forEach { Choice(stringResource(it.title), it == age) { age = it } }
                }
            }
            if (shown.isEmpty()) item(key = "none") { EmptyText(stringResource(R.string.clean_none)) }
            items(shown, key = { it.id }) { song ->
                val on = song.id in marked
                TrackLine(
                    remember(song) { song.track }, playing = false,
                    Modifier.row().toggleable(on, role = Role.Checkbox) {
                        if (age == Age.ALL) picked = if (it) picked + song.id else picked - song.id else kept = if (it) kept - song.id else kept + song.id
                    },
                    about = facts(timeText(song.seconds), sizeText(resources, song.bytes)),
                ) { Box(Modifier.padding(horizontal = 14.dp)) { RadioMark(on) } }
            }
        }
        if (chosen.isNotEmpty()) {
            Button(
                onClick = { onDelete(chosen) },
                modifier = Modifier.align(Alignment.BottomCenter).padding(padding).column().heightIn(min = 52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(stringResource(R.string.clean_delete, resources.getQuantityString(R.plurals.recordings_count, chosen.size, chosen.size.toString()), size(chosen)), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}
