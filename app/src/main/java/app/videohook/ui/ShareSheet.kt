package app.videohook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.videohook.Find
import app.videohook.R
import app.videohook.engine.Format
import app.videohook.engine.Kind
import app.videohook.engine.Links

/**
 * Every quality as its own button, ready at once. The title and picture come in when [find] has
 * them, and nothing waits for that. The [usual] quality stands out.
 */
@Composable
fun ShareSheet(
    url: String,
    find: Find,
    usual: Format,
    onPick: (Format) -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val info = (find as? Find.Found)?.info
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Picture(info?.picture, Modifier.size(68.dp).clip(RoundedCornerShape(12.dp))) {
                info?.seconds?.let { Badge(timeText(it)) }
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    info?.title ?: Links.site(url),
                    style = MaterialTheme.typography.titleSmall.anyScript(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().semantics { heading() },
                )
                Text(
                    when (find) {
                        is Find.Found -> Links.site(url)
                        is Find.Failed -> lookFailureText(resources, find.failure)
                        else -> stringResource(R.string.looking)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (find is Find.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onPlay) {
                Icon(painterResource(R.drawable.ic_play), contentDescription = null, Modifier.size(18.dp))
                Text(stringResource(R.string.play), Modifier.padding(start = 6.dp))
            }
        }
        Kind.entries.forEach { kind ->
            SectionTitle(stringResource(if (kind == Kind.VIDEO) R.string.kind_video else R.string.kind_audio), Modifier.padding(top = 6.dp))
            Format.of(kind).chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    pair.forEach { format ->
                        Button(
                            onClick = { onPick(format) },
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                            shape = RoundedCornerShape(13.dp),
                            colors = if (format == usual) {
                                ButtonDefaults.buttonColors()
                            } else {
                                ButtonDefaults.buttonColors(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.onSurface)
                            },
                        ) {
                            Text(formatText(resources, format), style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
        }
        Text(
            stringResource(R.string.share_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp),
        )
    }
}
