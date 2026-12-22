package app.videohook.ui

import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.videohook.Find
import app.videohook.R
import app.videohook.engine.Failure
import app.videohook.engine.Format
import app.videohook.engine.Kind
import app.videohook.engine.Links
import app.videohook.engine.MediaInfo
import app.videohook.engine.Quality

class HomeActions(
    val onType: (String) -> Unit = {},
    val onGo: () -> Unit = {},
    val onOpenResult: (MediaInfo) -> Unit = {},
    val onDownload: (MediaInfo, Format) -> Unit = { _, _ -> },
    val onPlay: (MediaInfo) -> Unit = {},
    val onPlayResults: (List<MediaInfo>, Int) -> Unit = { _, _ -> },
)

/** The quality to offer first: the usual one, or the best this video has when it doesn't reach that. */
fun firstChoice(qualities: List<Quality>, usual: Format): Format =
    qualities.firstOrNull { it.format == usual }?.format
        ?: qualities.firstOrNull { it.format.kind == usual.kind }?.format
        ?: qualities.first().format

@Composable
fun HomePage(text: String, find: Find, usual: Format, padding: PaddingValues, actions: HomeActions) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "name") {
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.column().padding(top = 4.dp).semantics { heading() },
            )
        }
        item(key = "field") { Field(text, actions) }
        when (find) {
            Find.Nothing -> item(key = "start") { if (text.isEmpty()) Start() }
            Find.Looking -> item(key = "looking") { Looking() }
            is Find.Found -> item(key = find.info.url) { Preview(find.info, usual, actions) }
            is Find.Results -> results(find.list, actions)
            is Find.Failed -> item(key = "failed") { Failed(find, actions) }
        }
    }
}

@Composable
private fun Field(text: String, actions: HomeActions) {
    val keyboard = LocalSoftwareKeyboardController.current
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    val label = stringResource(R.string.field_label)
    val isLink = Links.firstUrl(text) != null
    Surface(Modifier.column(), shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(if (isLink) R.drawable.ic_link else R.drawable.ic_search),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Box(Modifier.weight(1f).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                if (text.isEmpty()) {
                    Text(
                        stringResource(R.string.field_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = actions.onType,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        textDirection = if (isLink) TextDirection.Ltr else TextDirection.Content,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboard?.hide()
                        actions.onGo()
                    }),
                )
            }
            if (text.isEmpty()) {
                Action(R.drawable.ic_paste, R.string.paste, tint = MaterialTheme.colorScheme.onSurfaceVariant) {
                    val pasted = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                    if (!pasted.isNullOrBlank()) {
                        actions.onType(Links.firstUrl(pasted) ?: pasted.trim().take(200))
                        actions.onGo()
                    }
                }
            } else {
                Action(R.drawable.ic_close, R.string.clear, tint = MaterialTheme.colorScheme.onSurfaceVariant) { actions.onType("") }
            }
        }
    }
}

@Composable
private fun Start() {
    Column(
        Modifier.column().padding(horizontal = 20.dp, vertical = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            painterResource(R.drawable.ic_stat_hook),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(36.dp),
        )
        Text(stringResource(R.string.start_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.start_hint, stringResource(R.string.app_name)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Looking() {
    Column(
        Modifier.column().padding(vertical = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
        Text(
            stringResource(R.string.looking),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Failed(find: Find.Failed, actions: HomeActions) {
    Column(
        Modifier.column().padding(horizontal = 20.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(lookFailureText(LocalResources.current, find.failure), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        // yt-dlp's own words are only useful when the app has nothing clearer to say.
        if (find.failure == Failure.UNKNOWN && find.detail != null) {
            Text(
                find.detail,
                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        TextButton(onClick = actions.onGo) { Text(stringResource(R.string.retry)) }
    }
}

@Composable
private fun Preview(info: MediaInfo, usual: Format, actions: HomeActions) {
    var format by rememberSaveable(info.url) { mutableStateOf(firstChoice(info.qualities, usual)) }
    Column(Modifier.column(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Picture(info.picture, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp))) {
            lengthText(info)?.let { Badge(it) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                info.title,
                style = MaterialTheme.typography.titleMedium.anyScript(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                facts(info.author, Links.site(info.url)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.selectableGroup()) {
                info.qualities.forEachIndexed { index, quality ->
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    QualityRow(quality, selected = quality.format == format) { format = quality.format }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { actions.onDownload(info, format) },
                modifier = Modifier.weight(1.5f).heightIn(min = 52.dp),
                shape = RoundedCornerShape(14.dp),
            ) { ButtonContent(R.drawable.ic_download, R.string.download) }
            if (info.stream != null) {
                FilledTonalButton(
                    onClick = { actions.onPlay(info) },
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                    shape = RoundedCornerShape(14.dp),
                ) { ButtonContent(R.drawable.ic_play, R.string.play) }
            }
        }
    }
}

@Composable
private fun ButtonContent(icon: Int, text: Int) {
    Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp))
    Spacer(Modifier.width(8.dp))
    Text(stringResource(text), style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun lengthText(info: MediaInfo): String? =
    if (info.live) stringResource(R.string.live) else info.seconds?.let(::timeText)

@Composable
private fun QualityRow(quality: Quality, selected: Boolean, onClick: () -> Unit) {
    val resources = LocalResources.current
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioMark(selected)
        Text(
            qualityText(resources, quality),
            style = if (selected) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        quality.bytes?.let {
            Text(sizeText(resources, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun RadioMark(selected: Boolean) {
    val colors = MaterialTheme.colorScheme
    val shape = if (selected) {
        Modifier.background(colors.primary, CircleShape)
    } else {
        Modifier.border(1.5.dp, colors.outline, CircleShape)
    }
    Box(Modifier.size(20.dp).then(shape), contentAlignment = Alignment.Center) {
        if (selected) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(14.dp), tint = colors.onPrimary)
    }
}

private fun LazyListScope.results(list: List<MediaInfo>, actions: HomeActions) {
    if (list.isEmpty()) {
        item(key = "none") {
            Text(
                stringResource(R.string.results_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.column().padding(top = 56.dp),
            )
        }
    }
    items(list, key = { it.url }) { info ->
        Row(
            Modifier
                .column()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = stringResource(R.string.play)) { actions.onPlayResults(list, list.indexOf(info)) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Picture(info.picture, Modifier.width(120.dp).height(68.dp).clip(RoundedCornerShape(10.dp))) {
                lengthText(info)?.let { Badge(it) }
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    info.title,
                    style = MaterialTheme.typography.titleSmall.anyScript(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                info.author?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Action(R.drawable.ic_download, R.string.download, tint = MaterialTheme.colorScheme.onSurfaceVariant) { actions.onOpenResult(info) }
        }
    }
}
