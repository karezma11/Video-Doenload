package app.videohook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.player.Track

data class CutState(
    val track: Track,
    /** 0 until the file is open. */
    val lengthMs: Long = 0,
    val fromMs: Long = 0,
    val toMs: Long = 0,
    val positionMs: Long = 0,
    val playing: Boolean = false,
    /** Width divided by height, or null when there is only sound. */
    val shape: Float? = null,
    /** Only what is heard in a video. */
    val soundOnly: Boolean = false,
    /** How much of the clip is ready, while it is being saved. */
    val saving: Float? = null,
    /** The file can't be opened. */
    val broken: Boolean = false,
) {
    val isWhole get() = fromMs == 0L && toMs == lengthMs
}

class CutActions(
    val onBack: () -> Unit = {},
    val onToggle: () -> Unit = {},
    val onRange: (fromMs: Long, toMs: Long) -> Unit = { _, _ -> },
    val onSoundOnly: (Boolean) -> Unit = {},
    val onSave: () -> Unit = {},
    val onRingtone: () -> Unit = {},
    val onStop: () -> Unit = {},
)

/** Such as 1:05.3. */
fun preciseText(ms: Long): String = "${timeText((ms / 1000).toInt())}.${ms % 1000 / 100}"

/** Chooses a part of a video or song. [video] draws the picture into the space it is given. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CutScreen(state: CutState, actions: CutActions, video: @Composable (Modifier) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.column().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                Action(R.drawable.ic_back, R.string.back, Modifier.offset(x = (-12).dp), onClick = actions.onBack)
                Text(stringResource(R.string.cut), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            }
            Box(Modifier.weight(1f).padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                val frame = Modifier.clip(RoundedCornerShape(20.dp))
                if (state.shape != null) {
                    Box(frame.background(Color.Black).aspectRatio(state.shape)) { video(Modifier.fillMaxSize()) }
                } else {
                    video(Modifier.size(1.dp))
                    Picture(state.track.picture, Modifier.widthIn(max = 320.dp).aspectRatio(1f).then(frame), icon = R.drawable.ic_note, large = true, iconSize = 72.dp)
                }
            }
            Column(Modifier.column().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    state.track.title, style = MaterialTheme.typography.titleSmall.anyScript(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                when {
                    state.broken -> EmptyText(stringResource(R.string.error_play))
                    state.saving != null -> Saving(state.saving, actions.onStop)
                    else -> Chooser(state, actions)
                }
            }
        }
    }
}

@Composable
private fun Saving(done: Float, onStop: () -> Unit) {
    Text(stringResource(R.string.cut_saving), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 32.dp, bottom = 16.dp))
    LineProgress(done, Modifier.fillMaxWidth())
    TextButton(onClick = onStop, Modifier.padding(vertical = 16.dp)) { Text(stringResource(R.string.cancel)) }
}

/** Times run from left to right in every language, like in the player. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Chooser(state: CutState, actions: CutActions) {
    val ready = state.lengthMs > 0
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledIconButton(onClick = actions.onToggle, Modifier.size(52.dp), enabled = ready, shape = CircleShape) {
                Icon(painterResource(if (state.playing) R.drawable.ic_pause else R.drawable.ic_play), stringResource(if (state.playing) R.string.pause else R.string.play))
            }
            Text(
                "${preciseText(state.positionMs)} / ${preciseText(state.lengthMs)}", Modifier.padding(start = 16.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        RangeSlider(
            state.fromMs.toFloat()..state.toMs.toFloat(),
            onValueChange = { actions.onRange(it.start.toLong(), it.endInclusive.toLong()) },
            valueRange = 0f..state.lengthMs.coerceAtLeast(1).toFloat(), enabled = ready,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
    Edge(R.string.cut_start, state.fromMs, state.positionMs, ready) { actions.onRange(it, state.toMs) }
    Edge(R.string.cut_end, state.toMs, state.positionMs, ready) { actions.onRange(state.fromMs, it) }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.cut_length, "\u2068${preciseText(state.toMs - state.fromMs)}\u2069"), Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (ready && !state.isWhole) TextButton(onClick = { actions.onRange(0, state.lengthMs) }) { Text(stringResource(R.string.cut_whole)) }
    }
    if (state.shape != null) SwitchRow(R.string.cut_sound_only, null, state.soundOnly, actions.onSoundOnly, sides = 0.dp)
    Row(Modifier.padding(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        WideButton(R.drawable.ic_cut, R.string.cut_save, strong = true) { if (ready) actions.onSave() }
        WideButton(R.drawable.ic_ringtone, R.string.cut_ringtone, strong = false) { if (ready) actions.onRingtone() }
    }
}

/** One end of the clip, with small steps for what a finger can't do on the line. */
@Composable
private fun Edge(name: Int, at: Long, position: Long, enabled: Boolean, onMove: (Long) -> Unit) {
    val label = stringResource(name)
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Step("−", stringResource(R.string.cut_earlier, label), enabled) { onMove(at - STEP_MS) }
            Text(preciseText(at), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 8.dp))
            Step("+", stringResource(R.string.cut_later, label), enabled) { onMove(at + STEP_MS) }
        }
        TextButton(onClick = { onMove(position) }, enabled = enabled) { Text(stringResource(R.string.cut_here)) }
    }
}

@Composable
private fun Step(sign: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick, Modifier.clearAndSetSemantics {
            contentDescription = label
            role = Role.Button
            onClick {
                onClick()
                true
            }
        },
        enabled = enabled,
    ) { Text(sign, style = MaterialTheme.typography.titleMedium) }
}

private const val STEP_MS = 500L
