package app.videohook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.update.UpdateState
import app.videohook.update.UpdateState.Step

class UpdateActions(
    val onDownload: () -> Unit = {},
    val onStop: () -> Unit = {},
    val onInstall: () -> Unit = {},
    val onHide: () -> Unit = {},
)

/** Says that a newer version is out, and stays up while it downloads. */
@Composable
fun UpdateDialog(state: UpdateState, installed: String, busyDownloading: Boolean, actions: UpdateActions) {
    val release = state.release ?: return
    AlertDialog(
        onDismissRequest = actions.onHide,
        title = { Text(stringResource(R.string.update_title, release.version), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.update_installed, installed), style = MaterialTheme.typography.bodySmall)
                if (release.notes.isNotEmpty()) {
                    Text(release.notes, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content))
                }
                if (state.step == Step.DOWNLOADING) {
                    LineProgress(state.progress)
                    Text(amountText(state), style = MaterialTheme.typography.bodySmall)
                } else if (busyDownloading) {
                    Text(stringResource(R.string.update_interrupts), style = MaterialTheme.typography.bodySmall)
                }
                state.problem?.let { ProblemText(it) }
            }
        },
        confirmButton = {
            when (state.step) {
                Step.DOWNLOADING -> TextButton(onClick = actions.onStop) { Text(stringResource(R.string.cancel)) }
                Step.READY -> Button(onClick = actions.onInstall) { Text(stringResource(R.string.update_install)) }
                else -> Button(onClick = actions.onDownload) {
                    Text(stringResource(if (state.problem == null) R.string.engine_update else R.string.retry))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = actions.onHide) {
                Text(stringResource(if (state.step == Step.DOWNLOADING) R.string.update_hide else R.string.update_later))
            }
        },
    )
}

/** Such as "40% · 5.4 MB of 13 MB · 2.1 MB/s". */
@Composable
private fun amountText(state: UpdateState): String {
    val resources = LocalResources.current
    if (state.total == 0L) return stringResource(R.string.state_preparing)
    return listOfNotNull(
        percentText(resources, state.progress),
        stringResource(R.string.update_amount, sizeText(resources, state.received), sizeText(resources, state.total)),
        if (state.bytesPerSecond > 0) speedText(resources, state.bytesPerSecond) else null,
    ).joinToString(" · ")
}

@Composable
private fun ProblemText(problem: UpdateState.Problem) = Text(
    stringResource(updateProblem(problem)),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.error,
)

fun updateProblem(problem: UpdateState.Problem): Int = when (problem) {
    UpdateState.Problem.NOT_PUBLISHED -> R.string.update_problem_not_published
    UpdateState.Problem.NETWORK -> R.string.update_problem_network
    UpdateState.Problem.NO_FILE -> R.string.update_problem_no_file
    UpdateState.Problem.DAMAGED -> R.string.update_problem_damaged
}
