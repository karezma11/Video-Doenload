package app.videohook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.speech.Scribe

/** Explains why speech needs a download once, and shows how far that is. Whoever opens it closes it when [model] is ready. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeechModelSheet(model: Scribe.Model, onFetch: () -> Unit, onStop: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) {
        SpeechModel(model, onFetch, onStop)
    }
}

@Composable
internal fun SpeechModel(model: Scribe.Model, onFetch: () -> Unit, onStop: () -> Unit) {
    val resources = LocalResources.current
    // A sheet that grows while it opens would stay small.
    Column(Modifier.fillMaxWidth().heightIn(min = 300.dp).padding(start = 24.dp, end = 24.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.speech_model_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.speech_model_about, sizeText(resources, Scribe.SIZE), sizeText(resources, Scribe.SMALL_SIZE)), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.speech_model_private), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (model is Scribe.Model.Coming) {
            LineProgress(model.done, Modifier.fillMaxWidth())
            Text(stringResource(R.string.speech_model_coming, percent(model.done)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row { WideButton(R.drawable.ic_close, R.string.cancel, strong = false, onClick = onStop) }
        } else {
            val problem = when (model) {
                Scribe.Model.Failed -> R.string.speech_model_failed
                Scribe.Model.NoSpace -> R.string.error_no_space
                else -> null
            }
            if (problem != null) Text(stringResource(problem), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            Row { WideButton(R.drawable.ic_download, R.string.speech_model_fetch, strong = true, onClick = onFetch) }
        }
    }
}
