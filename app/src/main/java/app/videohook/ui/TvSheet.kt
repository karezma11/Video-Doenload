package app.videohook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.player.NowPlaying
import app.videohook.tv.Tv
import app.videohook.tv.TvView

class TvActions(
    val onLook: () -> Unit = {},
    val onStopLooking: () -> Unit = {},
    val onChoose: (Tv) -> Unit = {},
    /** Goes on with the phone. */
    val onLeave: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvSheet(view: TvView, actions: TvActions, onClose: () -> Unit) {
    DisposableEffect(Unit) {
        actions.onLook()
        onDispose(actions.onStopLooking)
    }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) {
        TvList(view, actions, onClose)
    }
}

@Composable
fun TvList(view: TvView, actions: TvActions, onClose: () -> Unit) = Column(
    // As high from the start as it is with a few of them, since the sheet doesn't follow what grows while it opens.
    Modifier.fillMaxWidth().heightIn(min = 300.dp).verticalScroll(rememberScrollState()).padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally,
) {
    Text(stringResource(R.string.tv_show), style = MaterialTheme.typography.titleMedium, modifier = Modifier.column().padding(horizontal = 20.dp).semantics { heading() })
    if (view.on != null) {
        TvRow(view.on.name, stringResource(R.string.tv_on), strong = true) { }
        TvRow(stringResource(R.string.tv_leave), null, icon = R.drawable.ic_close) {
            actions.onLeave()
            onClose()
        }
    }
    view.found.filter { it != view.on }.forEach { tv ->
        TvRow(tv.name, null) {
            actions.onChoose(tv)
            onClose()
        }
    }
    if (view.found.isEmpty() && view.on == null) {
        if (view.looking) CircularProgressIndicator(Modifier.padding(top = 28.dp, bottom = 12.dp).size(28.dp), strokeWidth = 3.dp)
        Text(
            stringResource(R.string.tv_looking), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 420.dp).padding(horizontal = 28.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun TvRow(name: String, about: String?, icon: Int = R.drawable.ic_cast, strong: Boolean = false, onClick: () -> Unit) = Row(
    Modifier.column().clickable(onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    val color = if (strong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Icon(painterResource(icon), contentDescription = null, tint = if (strong) color else MaterialTheme.colorScheme.onSurfaceVariant)
    Column {
        Text(name, style = MaterialTheme.typography.titleSmall.anyScript(), color = color)
        about?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Stands where the picture would be, since that is on the TV now. */
@Composable
internal fun OnTv(tv: Tv, now: NowPlaying, modifier: Modifier) = Column(
    Modifier.widthIn(max = 460.dp).aspectRatio(16f / 10f).then(modifier).background(MaterialTheme.colorScheme.secondaryContainer).padding(20.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
) {
    if (now.waiting) CircularProgressIndicator(Modifier.size(44.dp), strokeWidth = 3.dp)
    else Icon(painterResource(R.drawable.ic_cast), contentDescription = null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
    Text(stringResource(if (now.waiting) R.string.tv_waiting else R.string.tv_playing, tv.name), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
}
