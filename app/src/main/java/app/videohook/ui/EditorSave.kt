package app.videohook.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.videohook.MovieSaver
import app.videohook.Output
import app.videohook.Quality
import app.videohook.R
import app.videohook.edit.Project
import app.videohook.edit.Shape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SaveSheet(project: Project, now: Long, first: Quality, possible: List<Quality>, onCover: (Long?) -> Unit, onSave: (Output) -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) {
        SaveChoice(project, now, first, possible, onCover, onSave)
    }
}

/** How a video of [project] is saved. [now] is the moment that is shown, which can stand for the whole video. */
@Composable
internal fun SaveChoice(project: Project, now: Long, first: Quality, possible: List<Quality>, onCover: (Long?) -> Unit, onSave: (Output) -> Unit) {
    var gif by remember { mutableStateOf(false) }
    var quality by remember { mutableStateOf(first.takeIf { it in possible } ?: Quality.FULL) }
    val length = project.lengthMs
    var part by remember { mutableStateOf(now.coerceAtMost((length - 3_000).coerceAtLeast(0)).let { it until minOf(it + 3_000, length) }) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.save_title), style = MaterialTheme.typography.titleLarge)
        Chips(listOf(false, true), gif, { if (it) R.string.save_gif else R.string.save_video }) { gif = it }
        if (gif) {
            About(R.string.save_gif_about)
            TimeRange(R.string.save_gif_part, part.first, part.last + 1, length, {}, least = minOf(500, length)) { from, to ->
                // The end that is moved pulls the other one along.
                part = if (to - from <= MovieSaver.LONGEST_GIF_MS) from until to else if (from != part.first) from until from + MovieSaver.LONGEST_GIF_MS else to - MovieSaver.LONGEST_GIF_MS until to
            }
        } else {
            Heading(R.string.save_quality)
            Row(Modifier.bleed(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                possible.forEach { option -> Choice(option.label, option == quality) { quality = option } }
            }
            val size = sizeText(LocalResources.current, quality.bytes(project.shape, length))
            Text(stringResource(R.string.save_size, "\u2068$size\u2069"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Heading(R.string.save_cover)
            Row(Modifier.bleed(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val cover = project.coverMs?.takeIf { it < length }
                Choice(stringResource(R.string.save_cover_auto), cover == null) { onCover(null) }
                if (cover != null && cover != now) Choice("\u2066${preciseText(cover)}\u2069", true) {}
                Choice(stringResource(R.string.save_cover_now, "\u2066${preciseText(now)}\u2069"), cover == now) { onCover(now) }
            }
        }
        Button(onClick = { onSave(Output(quality, if (gif) part else null)) }, Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 52.dp), shape = RoundedCornerShape(14.dp)) {
            Text(stringResource(R.string.save), style = MaterialTheme.typography.titleSmall)
        }
    }
}
