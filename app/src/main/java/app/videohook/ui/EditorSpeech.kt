package app.videohook.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.edit.Face
import app.videohook.edit.Ink
import app.videohook.edit.Phrase
import app.videohook.edit.Project
import app.videohook.edit.Speech
import app.videohook.edit.Words
import app.videohook.edit.font

internal fun Project.withLine(index: Int, change: (Phrase) -> Phrase): Project = copy(speech = speech?.run { copy(lines = lines.mapIndexed { at, line -> if (at == index) change(line) else line }) })

internal fun Project.withSpeech(change: (Words) -> Words): Project = copy(speech = speech?.run { copy(style = change(style)) })

/** Corrects what was written down, line by line, and changes how it looks. */
@Composable
internal fun SpeechTools(state: EditorState, now: Long, actions: EditorScreenActions) {
    val project = state.project
    val speech = project.speech ?: return
    val said = project.said
    if (said.isEmpty()) About(R.string.speech_nothing) else {
        val at = said.indexOfLast { it.fromMs <= now }.coerceAtLeast(0)
        val index = said[at].index
        fun go(to: Int) = actions.onSeek(said[to].run { fromMs + minOf(120, (toMs - fromMs) / 2) })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.speech_line, (at + 1).toString(), said.size.toString()), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // In the direction of the video, like everything that belongs to its time.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Row {
                Action(R.drawable.ic_previous, R.string.speech_previous, enabled = at > 0) { go(at - 1) }
                Action(R.drawable.ic_volume, R.string.speech_hear) {
                    actions.onSeek(said[at].fromMs)
                    if (!state.playing) actions.onToggle()
                }
                Action(R.drawable.ic_next, R.string.speech_next, enabled = at < said.lastIndex) { go(at + 1) }
            } }
            Action(R.drawable.ic_trash, R.string.clip_delete) { actions.onChange(null) { it.copy(speech = it.speech?.run { copy(lines = lines.filterIndexed { place, _ -> place != index }) }) } }
        }
        val line = speech.lines[index]
        // Kept here while it is written, since what comes back from the project is a moment late.
        var text by remember(index, state.canRedo) { mutableStateOf(line.text) }
        LaunchedEffect(line.text) { if (line.text != text) text = line.text }
        OutlinedTextField(
            text, { new -> text = new.take(200); actions.onChange("line $index") { it.withLine(index) { line -> line.copy(text = text) } } }, Modifier.fillMaxWidth(),
            supportingText = { Text(stringResource(R.string.speech_correct)) }, maxLines = 3, shape = RoundedCornerShape(12.dp), textStyle = MaterialTheme.typography.bodyMedium.anyScript(),
        )
    }
    val style = speech.style
    Heading(R.string.speech_place)
    Chips(Height.entries, Height.entries.find { it.y == style.y }, { it.title }) { height -> actions.onChange(null) { it.withSpeech { style -> style.copy(x = 0.5f, y = height.y, turn = 0f) } } }
    Lettering(style, actions.onSettle) { topic, change -> actions.onChange(topic?.let { "speech $it" }) { it.withSpeech(change) } }
    Heading(R.string.words_entry)
    Chips(Speech.ENTRIES, style.entry, { it.title }) { entry -> actions.onChange(null) { it.withSpeech { style -> style.copy(entry = entry) } } }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallButton(R.string.speech_again, actions.onSpeech)
        SmallButton(R.string.speech_remove) {
            actions.onWords(null)
            actions.onChange(null) { it.copy(speech = null) }
        }
    }
}

private enum class Height(val y: Float, val title: Int) { TOP(0.14f, R.string.speech_top), MIDDLE(0.5f, R.string.speech_middle), BOTTOM(0.8f, R.string.speech_bottom) }

/** The font, the kind of letters, their color and their size. */
@Composable
internal fun Lettering(words: Words, onSettle: () -> Unit, onChange: (topic: String?, change: (Words) -> Words) -> Unit) {
    Letters(words, onChange)
    Level(R.string.words_size, percent(words.size / 0.1f), words.size, Words.SIZES, onSettle) { size -> onChange("size") { it.copy(size = size) } }
}

/** The same without the size. */
@Composable
internal fun Letters(words: Words, onChange: (topic: String?, change: (Words) -> Words) -> Unit) {
    Heading(R.string.words_font)
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val abc = stringResource(R.string.words_font_sample)
        Face.entries.forEach { face -> Choice(abc, face == words.face, remember(face) { FontFamily(Font(face.font)) }) { onChange(null) { it.copy(face = face) } } }
    }
    Heading(R.string.words_style)
    Chips(Ink.entries, words.ink, { it.title }) { ink -> onChange(null) { it.copy(ink = ink) } }
    Colors(R.string.words_color, INKS, words.color) { color -> onChange(null) { it.copy(color = color) } }
}

/** While speech is written down. How long that takes only shows after the first part of it. */
@Composable
internal fun WritingDialog(done: Float, onStop: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.speech_writing), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                LineProgress(done.takeIf { it > 0 }, Modifier.fillMaxWidth())
                Text(stringResource(R.string.speech_writing_about), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onStop) { Text(stringResource(R.string.cancel)) } },
    )
}
