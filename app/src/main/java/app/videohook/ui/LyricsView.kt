package app.videohook.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.data.Lyrics
import app.videohook.player.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private sealed interface Words {
    data object Loading : Words
    data object None : Words
    data object Failed : Words
    data class Found(val lyrics: Lyrics) : Words
}

/** The words of [track], which move with the song when they are timed. Touching a line goes there. */
@Composable
fun LyricsView(track: Track, find: suspend (Track) -> Lyrics?, position: () -> Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    var attempt by remember(track.key) { mutableIntStateOf(0) }
    val words by produceState<Words>(Words.Loading, track.key, attempt) {
        value = Words.Loading
        value = try {
            find(track)?.let(Words::Found) ?: Words.None
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Words.Failed
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        when (val shown = words) {
            Words.Loading -> CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
            Words.None -> EmptyText(stringResource(R.string.lyrics_none))
            Words.Failed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                EmptyText(stringResource(R.string.lyrics_failed), Modifier.weight(1f, fill = false))
                TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.retry)) }
            }

            is Words.Found -> Lines(shown.lyrics, position, onSeek)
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
