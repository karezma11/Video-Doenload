package app.videohook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.edit.Silences.Pause
import kotlin.math.roundToInt

private val Pause.title get() = listOf(R.string.silence_short, R.string.silence_medium, R.string.silence_long)[ordinal]

/** Says how much silence there is in a clip that runs with [speed], and takes it out. [find] looks for it in the time of the file. */
@Composable
internal fun SilenceDialog(speed: Float, find: (Pause) -> List<LongRange>, onCut: (List<LongRange>) -> Unit, onClose: () -> Unit) {
    var pause by remember { mutableStateOf(Pause.MEDIUM) }
    val found = remember(pause) { find(pause) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.silence_title), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val seconds = (found.sumOf { it.last + 1 - it.first } / speed / 100).roundToInt() / 10f
                Text(
                    if (found.isEmpty()) stringResource(R.string.silence_none) else LocalResources.current.getQuantityString(R.plurals.silence_found, found.size, found.size.toString(), "\u2066$seconds\u2069"),
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface,
                )
                Heading(R.string.silence_least)
                Chips(Pause.entries, pause, { it.title }, wrapped = true) { pause = it }
                About(R.string.silence_about)
            }
        },
        confirmButton = { TextButton(onClick = { onCut(found) }, enabled = found.isNotEmpty()) { Text(stringResource(R.string.silence_remove)) } },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
