package app.videohook.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.Writing
import app.videohook.data.Paragraph
import app.videohook.data.Quote
import app.videohook.data.Song
import app.videohook.data.Transcript
import app.videohook.data.corrected
import app.videohook.data.paragraphs
import app.videohook.player.Track
import app.videohook.speech.Scribe
import kotlinx.coroutines.delay

/** What was said in the recordings, and what is being written down now. */
data class Notes(
    /** By the address of the recording. Null until they are read. */
    val texts: Map<String, Transcript>? = emptyMap(),
    val writing: Writing = Writing(),
    val model: Scribe.Model = Scribe.Model.Ready,
) {
    /** Those that have no text and that nobody asked for yet. */
    fun left(recordings: List<Song>): List<Song> =
        if (texts == null) emptyList() else (writing.waiting + listOfNotNull(writing.now)).map { it.address }.toSet().let { asked -> recordings.filter { it.address !in texts && it.address !in asked } }
}

class NotesActions(
    /** Writes down what is said in them. */
    val onWrite: (List<Track>) -> Unit = {},
    /** Null stops all of them. */
    val onStop: (Track?) -> Unit = {},
    val onKeep: (Transcript) -> Unit = {},
    val onCopy: (String) -> Unit = {},
    val onShare: (String) -> Unit = {},
    /** Plays from a moment, and with [open] also shows the player. */
    val onPlay: (Track, atMs: Long, open: Boolean) -> Unit = { _, _, _ -> },
    /** Where the player is right now. */
    val position: () -> Long = { 0 },
)

private val CHANGES = listSaver<SnapshotStateMap<Int, String>, Any>(
    save = { it.toMap().flatMap { (index, text) -> listOf(index, text) } },
    restore = { saved -> mutableStateMapOf<Int, String>().apply { saved.chunked(2).forEach { (index, text) -> put(index as Int, text as String) } } },
)

/** What was said in a [recording]. Touching a paragraph plays it. */
@Composable
fun NotesPage(recording: Song, notes: Notes, playing: Boolean, padding: PaddingValues, actions: NotesActions, onBack: () -> Unit) {
    val track = remember(recording) { recording.track }
    val text = notes.texts?.get(recording.address)
    val paragraphs = remember(text) { text?.words.orEmpty().paragraphs() }
    val before = notes.writing.before(recording.address)
    // Kept when another page is looked at in between.
    var editing by rememberSaveable(recording.address) { mutableStateOf(false) }
    val changes = rememberSaveable(recording.address, saver = CHANGES) { mutableStateMapOf<Int, String>() }
    var asking by rememberSaveable { mutableStateOf(false) }
    val heard by produceState(-1, playing, paragraphs) {
        value = -1
        while (playing) {
            value = paragraphs.indexOfLast { it.fromMs <= actions.position() }
            delay(200)
        }
    }

    fun save() {
        val new = text?.takeIf { changes.isNotEmpty() }?.corrected(changes)
        changes.clear()
        editing = false
        new?.let(actions.onKeep)
    }
    // Nobody wants to lose what they typed. Only there while it is needed, so that it comes before the way back to the list.
    if (editing) BackHandler(LocalInFront.current, ::save)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, horizontalAlignment = Alignment.CenterHorizontally) {
        item(key = "back") {
            Row(Modifier.column(), verticalAlignment = Alignment.CenterVertically) {
                if (editing) {
                    Action(R.drawable.ic_close, R.string.cancel, Modifier.offset(x = (-12).dp)) {
                        changes.clear()
                        editing = false
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = ::save) { Text(stringResource(R.string.save), style = MaterialTheme.typography.titleSmall) }
                    return@Row
                }
                Action(R.drawable.ic_back, R.string.back, Modifier.offset(x = (-12).dp), onClick = onBack)
                Spacer(Modifier.weight(1f))
                if (text == null || paragraphs.isEmpty() || before != null) return@Row
                val tint = MaterialTheme.colorScheme.onSurfaceVariant
                fun whole() = paragraphs.joinToString("\n") { it.text }
                Row(Modifier.offset(x = 12.dp)) {
                    Action(R.drawable.ic_copy, R.string.notes_copy, tint = tint) { actions.onCopy(whole()) }
                    Action(R.drawable.ic_share, R.string.notes_share, tint = tint) { actions.onShare(whole()) }
                    Action(R.drawable.ic_pencil, R.string.notes_edit, tint = tint) { editing = true }
                    Action(R.drawable.ic_refresh, R.string.notes_again, tint = tint) { if (text.edited) asking = true else actions.onWrite(listOf(track)) }
                }
            }
        }
        item(key = "title") {
            Column(Modifier.column().padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(track.title, Modifier.fillMaxWidth().semantics { heading() }, style = MaterialTheme.typography.titleLarge.anyScript(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Quiet(trackAbout(track))
            }
        }
        if (before != null) item(key = "progress") { Progress(notes, before) { actions.onStop(track) } }
        when {
            text == null && notes.texts != null && before == null -> item(key = "none") {
                val failed = recording.address in notes.writing.failed
                Nothing(if (failed) R.string.notes_failed else R.string.notes_none, if (failed) R.string.retry else R.string.notes_write) { actions.onWrite(listOf(track)) }
            }

            text != null && paragraphs.isEmpty() && before == null -> item(key = "silent") { Nothing(R.string.notes_silent, R.string.notes_again) { actions.onWrite(listOf(track)) } }
            text != null && paragraphs.isNotEmpty() -> {
                if (!text.edited) item(key = "about") { Quiet(stringResource(R.string.notes_about), Modifier.column().padding(bottom = 10.dp)) }
                paragraphRows(paragraphs, heard, if (editing) changes else null) { actions.onPlay(track, it.fromMs, false) }
            }
        }
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.notes_again), style = MaterialTheme.typography.titleMedium) },
            text = { Text(stringResource(R.string.notes_again_ask), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    actions.onWrite(listOf(track))
                }) { Text(stringResource(R.string.notes_again)) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** With [changes], each paragraph is a field to write in. */
private fun LazyListScope.paragraphRows(paragraphs: List<Paragraph>, heard: Int, changes: MutableMap<Int, String>?, onPlay: (Paragraph) -> Unit) = itemsIndexed(paragraphs) { index, paragraph ->
    val colors = MaterialTheme.colorScheme
    val time = timeText((paragraph.fromMs / 1000).toInt())
    val style = MaterialTheme.typography.bodyLarge.anyScript()
    val on = index == heard && changes == null
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.row().background(if (on) colors.secondaryContainer else Color.Transparent)
            .then(if (changes == null) Modifier.clickable(onClickLabel = stringResource(R.string.notes_play_from, time)) { onPlay(paragraph) } else Modifier)
            .padding(horizontal = if (changes == null) 10.dp else 0.dp, vertical = if (changes == null) 9.dp else 5.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            // As wide for all of them, so that the text begins at the same place.
            time, Modifier.widthIn(min = if (paragraphs.last().fromMs < 3_600_000) 36.dp else 52.dp).padding(top = if (changes == null) 3.dp else 13.dp),
            style = MaterialTheme.typography.labelMedium, color = colors.primary,
        )
        if (changes == null) {
            Text(paragraph.text, Modifier.weight(1f), style = style, color = colors.onSurface)
            return@Row
        }
        val label = stringResource(R.string.notes_paragraph, time)
        Surface(Modifier.weight(1f), shape = shape) {
            BasicTextField(
                changes[index] ?: paragraph.text, onValueChange = { if (it == paragraph.text) changes -= index else changes[index] = it },
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp).semantics { contentDescription = label },
                textStyle = style.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary),
            )
        }
    }
}

@Composable
private fun Quiet(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Nothing(text: Int, button: Int, onClick: () -> Unit) = Column(Modifier.column().padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Text(
        stringResource(text), Modifier.padding(start = 20.dp, end = 20.dp, top = 40.dp, bottom = 24.dp),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
    )
    Button(onClick = onClick, Modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp)) { Text(stringResource(button), style = MaterialTheme.typography.titleSmall) }
}

/** How far the writing is. The recording it is about comes after [before] others, or null stands for all of them together. */
@Composable
private fun Progress(notes: Notes, before: Int?, onStop: () -> Unit) {
    val resources = LocalResources.current
    val coming = notes.model as? Scribe.Model.Coming
    val waits = before != null && before > 0
    val done = if (coming != null) coming.done else if (waits) 0f else notes.writing.done
    // Most recordings are heard in one go, and nobody knows how far that is.
    val unknown = done == 0f && !waits
    fun recordings(count: Int) = resources.getQuantityString(R.plurals.recordings_count, count, count.toString())
    Surface(Modifier.column().padding(bottom = 16.dp), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(if (coming != null) R.string.notes_getting_model else if (waits) R.string.notes_waiting else R.string.notes_working), style = MaterialTheme.typography.titleSmall)
                LineProgress(done.takeUnless { unknown }, moving = !waits)
                Quiet(
                    facts(
                        percentText(resources, done).takeUnless { unknown || waits && coming == null },
                        when {
                            before == null -> stringResource(R.string.notes_left, recordings(notes.writing.left))
                            waits -> stringResource(R.string.notes_before, recordings(before))
                            else -> stringResource(R.string.notes_goes_on)
                        },
                    ),
                )
            }
            Action(R.drawable.ic_close, R.string.notes_stop, tint = MaterialTheme.colorScheme.onSurfaceVariant, onClick = onStop)
        }
    }
}

/** For the page of all recordings. */
@Composable
fun NotesProgress(notes: Notes, onStop: () -> Unit) = Progress(notes, before = null, onStop)

/** Offers to write down the recordings that are [left]. */
@Composable
fun NotesMenu(left: List<Song>, onWrite: (List<Track>) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Action(R.drawable.ic_more, R.string.notes_menu) { open = true }
        DropdownMenu(open, onDismissRequest = { open = false }, shape = RoundedCornerShape(14.dp)) {
            DropdownMenuItem(
                text = {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Text(stringResource(R.string.notes_all), style = MaterialTheme.typography.bodyMedium)
                        val count = LocalResources.current.getQuantityString(R.plurals.recordings_count, left.size, left.size.toString())
                        Quiet(facts(stringResource(R.string.notes_left, count), timeText(left.sumOf { it.seconds })))
                    }
                },
                onClick = {
                    open = false
                    onWrite(left.map(Song::track))
                },
            )
        }
    }
}

/** A piece of a text, with the words of the search in the color of the app. */
@Composable
fun quoteText(quote: Quote): AnnotatedString {
    val colors = MaterialTheme.colorScheme
    return remember(quote, colors) {
        buildAnnotatedString {
            append(quote.text)
            addStyle(SpanStyle(colors.onSurfaceVariant), 0, quote.text.length)
            quote.marks.forEach { addStyle(SpanStyle(colors.primary), it.first, it.last + 1) }
        }
    }
}
