package app.videohook.ui

import androidx.compose.runtime.Composable
import app.videohook.speech.Scribe

/** Explains why speech needs a download once, and shows how far that is. Whoever opens it closes it when [model] is ready. */
@Composable
fun SpeechModelSheet(model: Scribe.Model, onFetch: () -> Unit, onStop: () -> Unit, onDismiss: () -> Unit) = Unit
