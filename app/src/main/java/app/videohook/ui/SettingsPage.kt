package app.videohook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.videohook.BuildConfig
import app.videohook.R
import app.videohook.data.Choices
import app.videohook.data.LanguageChoice
import app.videohook.data.Place
import app.videohook.data.ThemeChoice
import app.videohook.engine.EngineStatus
import app.videohook.engine.Format
import app.videohook.engine.Kind
import app.videohook.player.Crossfade
import app.videohook.speech.Scribe
import app.videohook.update.UpdateState

class SettingsActions(
    val onChange: (Choices) -> Unit = {},
    val onUpdateApp: () -> Unit = {},
    val onUpdateEngine: () -> Unit = {},
    val onBackup: () -> Unit = {},
    val onRestore: () -> Unit = {},
    /** Deletes what is needed to write speech down. */
    val onForgetSpeech: () -> Unit = {},
    val onForgetPhotos: () -> Unit = {},
)

private enum class Question { QUALITY, AT_ONCE, PLACE, CROSSFADE, THEME, LANGUAGE, SPEECH, PHOTOS }

@Composable
fun SettingsPage(
    choices: Choices,
    engine: EngineStatus,
    update: UpdateState,
    busyDownloading: Boolean,
    padding: PaddingValues,
    actions: SettingsActions,
    /** Whether speech can be written down, which takes a lot of room. */
    speech: Boolean = false,
    /** How much of the phone the tools for photos take, which are downloaded when they are used. */
    photoBytes: Long = 0,
) {
    val resources = LocalResources.current
    var question by rememberSaveable { mutableStateOf<Question?>(null) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(R.string.page_settings),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.column().padding(top = 4.dp, bottom = 4.dp).semantics { heading() },
        )
        Group(R.string.settings_download) {
            Setting(R.string.settings_quality, usualText(choices.format)) { question = Question.QUALITY }
            Line()
            SwitchRow(R.string.settings_wifi, null, choices.wifiOnly, { actions.onChange(choices.copy(wifiOnly = it)) })
            Line()
            Setting(R.string.settings_at_once, atOnceText(choices.atOnce)) { question = Question.AT_ONCE }
            Line()
            Setting(R.string.settings_place, stringResource(placeText(choices.place))) { question = Question.PLACE }
        }
        Group(R.string.settings_player) {
            Setting(R.string.crossfade, crossfadeText(choices.crossfade)) { question = Question.CROSSFADE }
            Line()
            SwitchRow(R.string.even_loudness, R.string.even_loudness_hint, choices.evenLoudness, { actions.onChange(choices.copy(evenLoudness = it)) })
            Line()
            SwitchRow(R.string.skip_silence, R.string.skip_silence_hint, choices.skipSilence, { actions.onChange(choices.copy(skipSilence = it)) })
            Line()
            SwitchRow(R.string.endless, R.string.endless_hint, choices.endless, { actions.onChange(choices.copy(endless = it)) })
            Line()
            SwitchRow(R.string.settings_skip_ads, R.string.settings_skip_ads_hint, choices.skipAds, { actions.onChange(choices.copy(skipAds = it)) })
            Line()
            SwitchRow(R.string.floating, R.string.settings_floating_hint, choices.floating, { actions.onChange(choices.copy(floating = it)) })
        }
        Group(R.string.settings_look) {
            Setting(R.string.settings_theme, stringResource(themeText(choices.theme))) { question = Question.THEME }
            Line()
            Setting(R.string.settings_language, languageText(choices.language)) { question = Question.LANGUAGE }
        }
        Group(R.string.settings_backup) {
            Setting(R.string.backup_save, "", onClick = actions.onBackup)
            Line()
            Setting(R.string.backup_restore, "", onClick = actions.onRestore)
        }
        if (speech) {
            Group(R.string.speech_model_title) { Setting(R.string.speech_model_forget, sizeText(resources, Scribe.SMALL_SIZE)) { question = Question.SPEECH } }
        }
        if (photoBytes > 0) {
            Group(R.string.kit_name) { Setting(R.string.kit_forget, sizeText(resources, photoBytes)) { question = Question.PHOTOS } }
        }
        Group(R.string.settings_updates) {
            Setting(R.string.settings_app, appText(update), enabled = update.step != UpdateState.Step.CHECKING, onClick = actions.onUpdateApp)
            Line()
            Setting(R.string.settings_engine, engineText(engine), enabled = engine.busy == null && !busyDownloading, onClick = actions.onUpdateEngine)
        }
    }

    val close = { question = null }
    when (question) {
        Question.QUALITY -> Ask(R.string.settings_quality, Format.entries, choices.format, { usualText(it) }, close) {
            actions.onChange(choices.copy(format = it))
        }

        Question.AT_ONCE -> Ask(R.string.settings_at_once, listOf(1, 2, 3), choices.atOnce, { atOnceText(it) }, close) {
            actions.onChange(choices.copy(atOnce = it))
        }

        Question.PLACE -> Ask(R.string.settings_place, Place.entries, choices.place, { resources.getString(placeText(it)) }, close) {
            actions.onChange(choices.copy(place = it))
        }

        Question.CROSSFADE -> Ask(R.string.crossfade, Crossfade.CHOICES, choices.crossfade, { crossfadeText(it) }, close) {
            actions.onChange(choices.copy(crossfade = it))
        }

        Question.THEME -> Ask(R.string.settings_theme, ThemeChoice.entries, choices.theme, { resources.getString(themeText(it)) }, close) {
            actions.onChange(choices.copy(theme = it))
        }

        Question.LANGUAGE -> Ask(R.string.settings_language, LanguageChoice.entries, choices.language, { languageText(it) }, close) {
            actions.onChange(choices.copy(language = it))
        }

        Question.SPEECH -> AlertDialog(
            onDismissRequest = close,
            title = { Text(stringResource(R.string.speech_model_forget), style = MaterialTheme.typography.titleMedium) },
            text = { Text(stringResource(R.string.speech_model_forget_about, sizeText(resources, Scribe.SIZE)), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = {
                    close()
                    actions.onForgetSpeech()
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } },
        )

        Question.PHOTOS -> Deciding(R.string.kit_forget, R.string.delete, R.string.kit_forget_about, close, actions.onForgetPhotos)

        null -> Unit
    }
}

@Composable
private fun Group(title: Int, content: @Composable ColumnScope.() -> Unit) {
    SectionTitle(stringResource(title), Modifier.column().padding(top = 8.dp))
    Surface(Modifier.column(), shape = RoundedCornerShape(16.dp)) { Column(content = content) }
}

@Composable
private fun Line() = HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun Setting(name: Int, value: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled, onClick = onClick).heightIn(min = 54.dp).padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(name), style = MaterialTheme.typography.bodyMedium)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f).padding(vertical = 6.dp),
        )
        Icon(
            painterResource(R.drawable.ic_chevron),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.35f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun <T> Ask(title: Int, options: List<T>, chosen: T, name: @Composable (T) -> String, onClose: () -> Unit, onPick: (T) -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(title), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                options.forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(option == chosen, role = Role.RadioButton) {
                                onClose()
                                if (option != chosen) onPick(option)
                            }
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioMark(option == chosen)
                        Text(name(option), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun usualText(format: Format): String {
    val name = formatText(LocalResources.current, format)
    return if (format.kind == Kind.AUDIO) stringResource(R.string.quality_sound, name) else name
}

@Composable
private fun atOnceText(count: Int): String = LocalResources.current.getQuantityString(R.plurals.downloads_count, count, count.toString())

private fun placeText(place: Place) = when (place) {
    Place.DOWNLOADS -> R.string.place_downloads
    Place.MEDIA -> R.string.place_media
}

private fun themeText(theme: ThemeChoice) = when (theme) {
    ThemeChoice.AUTO -> R.string.theme_auto
    ThemeChoice.LIGHT -> R.string.theme_light
    ThemeChoice.DARK -> R.string.theme_dark
}

/** Each language in its own words, so that it can be found from the other one. */
@Composable
private fun languageText(language: LanguageChoice) = when (language) {
    LanguageChoice.AUTO -> stringResource(R.string.language_auto)
    LanguageChoice.ARABIC -> "العربية"
    LanguageChoice.ENGLISH -> "English"
}

@Composable
private fun appText(update: UpdateState): String = when {
    update.step == UpdateState.Step.CHECKING -> stringResource(R.string.update_checking)
    update.release != null -> stringResource(R.string.version_new, update.release.version)
    update.problem != null -> stringResource(updateProblem(update.problem))
    update.step == UpdateState.Step.CURRENT -> stringResource(R.string.version_current, BuildConfig.VERSION_NAME)
    else -> BuildConfig.VERSION_NAME
}

@Composable
private fun engineText(engine: EngineStatus): String = when (engine.busy) {
    EngineStatus.Busy.PREPARING -> stringResource(R.string.engine_preparing)
    EngineStatus.Busy.UPDATING -> stringResource(R.string.engine_updating)
    null -> when {
        engine.updateFailed -> stringResource(R.string.engine_update_failed)
        engine.version != null -> stringResource(R.string.engine_idle, engine.version)
        else -> stringResource(R.string.engine_preparing)
    }
}
