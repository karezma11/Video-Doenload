package app.videohook.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.data.Choices
import app.videohook.data.Lyrics
import app.videohook.player.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private sealed interface Words {
    data object Loading : Words
    data object None : Words
    data object Failed : Words
    data class Found(val lyrics: Lyrics) : Words
}

/** Where the words of songs come from, and what the person changes about them. */
class LyricsActions(
    val find: suspend (Track) -> Lyrics? = { null },
    /** Goes up when they are different now. */
    val changes: StateFlow<Int> = MutableStateFlow(0),
    /** How much later the lines come than they say, in milliseconds. */
    val delay: suspend (Track) -> Long = { 0 },
    val onDelay: (Track, ms: Long) -> Unit = { _, _ -> },
    val isOwn: suspend (Track) -> Boolean = { false },
    /** Asks for a file with the words. */
    val onFile: (Track) -> Unit = {},
    /** Goes back to the words that can be found. */
    val onForget: (Track) -> Unit = {},
)

/** The words of [track] with everything that belongs to them. */
private class Shown(val words: State<Words>, delay: MutableLongState, val own: State<Boolean>, val again: () -> Unit) {
    var delay by delay
}

@Composable
private fun rememberWords(track: Track, actions: LyricsActions): Shown {
    var attempt by remember(track.key) { mutableIntStateOf(0) }
    val changes by actions.changes.collectAsState()
    val delay = remember(track.key) { mutableLongStateOf(0L) }
    val own = produceState(false, track.key, changes) { value = actions.isOwn(track) }
    LaunchedEffect(track.key) { delay.longValue = actions.delay(track) }
    val words = produceState<Words>(Words.Loading, track.key, attempt, changes) {
        value = Words.Loading
        value = try {
            actions.find(track)?.let(Words::Found) ?: Words.None
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Words.Failed
        }
    }
    return Shown(words, delay, own) { attempt++ }
}

/** The words of [track], which move with the song when they are timed. Touching a line goes there. */
@Composable
fun LyricsView(
    track: Track, actions: LyricsActions, position: () -> Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier,
    choices: Choices = Choices(), onChoices: (Choices) -> Unit = {},
) {
    val shown = rememberWords(track, actions)
    val words = shown.words.value
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when (words) {
                Words.Loading -> CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
                Words.None -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyText(stringResource(R.string.lyrics_none), Modifier.weight(1f, fill = false))
                    TextButton(onClick = { actions.onFile(track) }) { Text(stringResource(R.string.lyrics_file)) }
                }

                Words.Failed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyText(stringResource(R.string.lyrics_failed), Modifier.weight(1f, fill = false))
                    TextButton(onClick = shown.again) { Text(stringResource(R.string.retry)) }
                }

                is Words.Found -> Lines(words.lyrics, { position() - shown.delay }, { onSeek((it + shown.delay).coerceAtLeast(0)) })
            }
        }
        if (words is Words.Found || words == Words.None) {
            Row(Modifier.column(), verticalAlignment = Alignment.CenterVertically) {
                if (words is Words.Found && words.lyrics.isTimed) {
                    Timing(R.string.lyrics_earlier, R.string.lyrics_later, shown.delay) {
                        shown.delay = it
                        actions.onDelay(track, it)
                    }
                }
                Spacer(Modifier.weight(1f))
                LyricsMenu(track, shown.own.value, actions, choices, onChoices)
            }
        }
    }
}

/** For words that come too early or too late. */
@Composable
fun Timing(earlier: Int, later: Int, delayMs: Long, modifier: Modifier = Modifier, onDelay: (Long) -> Unit) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    Action(R.drawable.ic_minus, earlier, tint = MaterialTheme.colorScheme.onSurfaceVariant) { onDelay(delayMs - DELAY_STEP_MS) }
    Text(facts(stringResource(R.string.lyrics_timing), delayText(delayMs)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Action(R.drawable.ic_add, later, tint = MaterialTheme.colorScheme.onSurfaceVariant) { onDelay(delayMs + DELAY_STEP_MS) }
}

/** Such as "+0.5". */
private fun delayText(ms: Long) = "\u2066${if (ms > 0) "+" else ""}${ms / 1000.0}\u2069"

@Composable
private fun LyricsMenu(track: Track, own: Boolean, actions: LyricsActions, choices: Choices, onChoices: (Choices) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Action(R.drawable.ic_more, R.string.more, tint = MaterialTheme.colorScheme.onSurfaceVariant) { open = true }
        DropdownMenu(open, onDismissRequest = { open = false }, shape = RoundedCornerShape(14.dp)) {
            fun close(action: () -> Unit): () -> Unit = {
                open = false
                action()
            }

            @Composable
            fun entry(name: Int, on: Boolean = false, action: () -> Unit) = DropdownMenuItem(
                text = { Text(stringResource(name), style = MaterialTheme.typography.bodyMedium) }, onClick = close(action),
                trailingIcon = if (on) ({ Icon(painterResource(R.drawable.ic_check), stringResource(R.string.toggle_on), Modifier.size(18.dp)) }) else null,
            )
            entry(R.string.lyrics_file) { actions.onFile(track) }
            if (own) entry(R.string.lyrics_forget) { actions.onForget(track) }
            entry(R.string.lyrics_line, choices.lyricsLine) { onChoices(choices.copy(lyricsLine = !choices.lyricsLine)) }
        }
    }
}

/** The line that is sung now and the one after it, while the cover stays. There is nothing when nobody knows the words. */
@Composable
fun LyricsLines(track: Track, actions: LyricsActions, position: () -> Long, onOpen: () -> Unit) {
    val shown = rememberWords(track, actions)
    val lyrics = (shown.words.value as? Words.Found)?.lyrics?.takeIf { it.isTimed }
    val current by produceState(-1, lyrics) {
        while (lyrics != null) {
            value = lyrics.at(position() - shown.delay)
            delay(150)
        }
    }
    // Always as high, so that nothing moves when a song has none.
    Column(
        Modifier.column().height(56.dp).then(if (lyrics == null) Modifier else Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = stringResource(R.string.lyrics), onClick = onOpen)),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        for ((index, color) in listOf(current to MaterialTheme.colorScheme.primary, current + 1 to MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))) {
            Text(
                lyrics?.lines?.getOrNull(index)?.text.orEmpty(), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content, textAlign = TextAlign.Center),
            )
        }
    }
}

@Composable
private fun Lines(lyrics: Lyrics, position: () -> Long, onSeek: (Long) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val state = rememberLazyListState()
    val current by produceState(-1, lyrics) {
        while (lyrics.isTimed) {
            value = lyrics.at(position())
            delay(150)
        }
    }
    val dragged by state.interactionSource.collectIsDraggedAsState()
    var readingUntil by remember { mutableLongStateOf(0L) }
    LaunchedEffect(dragged) {
        if (dragged) readingUntil = Long.MAX_VALUE else if (readingUntil != 0L) readingUntil = System.currentTimeMillis() + READING_MS
    }
    LaunchedEffect(current) {
        // Someone who is reading elsewhere is left alone for a while.
        if (current < 0 || System.currentTimeMillis() < readingUntil) return@LaunchedEffect
        val line = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == current }
        if (line == null) state.animateScrollToItem(current) else state.animateScrollBy((line.offset + line.size / 2).toFloat())
    }
    val half = maxHeight / 2
    LazyColumn(
        Modifier.fillMaxSize(), state,
        // Lets the first and the last line reach the middle.
        contentPadding = if (lyrics.isTimed) PaddingValues(vertical = half) else PaddingValues(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        itemsIndexed(lyrics.lines) { index, line ->
            val colors = MaterialTheme.colorScheme
            val color by animateColorAsState(
                when {
                    index == current -> colors.primary
                    lyrics.isTimed -> colors.onSurfaceVariant.copy(alpha = 0.7f)
                    else -> colors.onSurface
                },
                label = "line",
            )
            val touch = if (line.atMs == null || line.text.isEmpty()) Modifier else Modifier.clip(RoundedCornerShape(12.dp)).clickable { onSeek(line.atMs) }
            Text(
                line.text,
                style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content, textAlign = TextAlign.Center),
                color = color,
                modifier = Modifier.column().then(touch).padding(horizontal = 12.dp, vertical = if (lyrics.isTimed) 9.dp else 3.dp).fillMaxWidth(),
            )
        }
    }
}

private const val READING_MS = 4_000L
private const val DELAY_STEP_MS = 250L
