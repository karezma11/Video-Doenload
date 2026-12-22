package app.videohook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.update.AppUpdater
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
                    Text(percentText(LocalResources.current, state.progress), style = MaterialTheme.typography.bodySmall)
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

/** Explains how to get the token that lets the app read its private repository, and takes it. */
@Composable
fun TokenDialog(state: UpdateState, onOpenPage: () -> Unit, onSave: (String) -> Unit, onClose: () -> Unit) {
    var token by rememberSaveable { mutableStateOf("") }
    val checking = state.step == Step.CHECKING
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.token_title), style = MaterialTheme.typography.titleMedium) },
        text = {
            TokenSteps(token, onTokenChange = { token = it }, state.problem, onOpenPage)
        },
        confirmButton = {
            Button(onClick = { onSave(token) }, enabled = token.isNotBlank() && !checking) {
                Text(stringResource(if (checking) R.string.update_checking else R.string.token_save))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.update_later)) } },
    )
}

@Composable
fun TokenSteps(token: String, onTokenChange: (String) -> Unit, problem: UpdateState.Problem?, onOpenPage: () -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.token_why), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.token_step_open), style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = onOpenPage) { Text(stringResource(R.string.token_open)) }
        Text(
            stringResource(R.string.token_step_repository, AppUpdater.REPOSITORY.substringAfter('/')),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(stringResource(R.string.token_step_paste), style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            value = token,
            onValueChange = onTokenChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.token_label)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr),
            shape = RoundedCornerShape(12.dp),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
        )
        problem?.let { ProblemText(it) }
    }
}

@Composable
private fun ProblemText(problem: UpdateState.Problem) = Text(
    stringResource(updateProblem(problem)),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.error,
)

fun updateProblem(problem: UpdateState.Problem): Int = when (problem) {
    UpdateState.Problem.TOKEN -> R.string.update_problem_token
    UpdateState.Problem.NETWORK -> R.string.update_problem_network
    UpdateState.Problem.NO_FILE -> R.string.update_problem_no_file
    UpdateState.Problem.DAMAGED -> R.string.update_problem_damaged
}
