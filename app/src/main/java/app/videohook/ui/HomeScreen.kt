package app.videohook.ui

import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.videohook.BuildConfig
import app.videohook.R
import app.videohook.data.DownloadItem
import app.videohook.data.Status
import app.videohook.engine.EngineStatus
import app.videohook.engine.Failure
import app.videohook.engine.Format
import app.videohook.engine.Kind
import app.videohook.engine.Links
import app.videohook.update.UpdateState

class HomeActions(
    val onLinkChange: (String) -> Unit = {},
    val onFormatChange: (Format) -> Unit = {},
    val onDownload: (url: String) -> Unit = {},
    val onCancel: (id: String) -> Unit = {},
    val onRetry: (id: String) -> Unit = {},
    val onRemove: (id: String) -> Unit = {},
    val onOpen: (DownloadItem) -> Unit = {},
    val onShare: (DownloadItem) -> Unit = {},
    val onUpdateEngine: () -> Unit = {},
    val onUpdateApp: () -> Unit = {},
)

@Composable
fun HomeScreen(
    link: String,
    format: Format,
    items: List<DownloadItem>,
    engine: EngineStatus,
    update: UpdateState,
    actions: HomeActions,
) {
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val direction = LocalLayoutDirection.current
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding = PaddingValues(
                start = insets.calculateStartPadding(direction) + 16.dp,
                end = insets.calculateEndPadding(direction) + 16.dp,
                top = insets.calculateTopPadding() + 16.dp,
                bottom = insets.calculateBottomPadding() + 24.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") { Header(engine, update, busyDownloading = items.any { it.isActive }, actions) }
            item(key = "link") { LinkCard(link, format, actions) }
            if (items.isEmpty()) {
                item(key = "empty") { EmptyState() }
            } else {
                item(key = "title") {
                    Text(
                        stringResource(R.string.downloads),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.column().padding(top = 12.dp).semantics { heading() },
                    )
                }
                items(items, key = { it.id }) { DownloadCard(it, actions, Modifier.animateItem()) }
            }
        }
    }
}

/** Keeps lines readable on tablets and in landscape. */
private fun Modifier.column() = widthIn(max = 640.dp).fillMaxWidth()

@Composable
private fun Header(engine: EngineStatus, update: UpdateState, busyDownloading: Boolean, actions: HomeActions) {
    Column(Modifier.column()) {
        Text(
            stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        HeaderLine(
            text = appText(update),
            button = stringResource(
                when {
                    !update.hasToken -> R.string.update_enable
                    update.problem == UpdateState.Problem.TOKEN -> R.string.update_change_token
                    update.release != null -> R.string.update_show
                    else -> R.string.update_check
                },
            ),
            enabled = update.step != UpdateState.Step.CHECKING,
            onClick = actions.onUpdateApp,
        )
        HeaderLine(
            text = when (engine.busy) {
                EngineStatus.Busy.PREPARING -> stringResource(R.string.engine_preparing)
                EngineStatus.Busy.UPDATING -> stringResource(R.string.engine_updating)
                null -> when {
                    engine.updateFailed -> stringResource(R.string.engine_update_failed)
                    engine.version != null -> stringResource(R.string.engine_version, engine.version)
                    else -> stringResource(R.string.engine_preparing)
                }
            },
            button = stringResource(R.string.engine_update),
            enabled = engine.busy == null && !busyDownloading,
            onClick = actions.onUpdateEngine,
        )
    }
}

@Composable
private fun HeaderLine(text: String, button: String, enabled: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onClick, enabled = enabled) { Text(button) }
    }
}

@Composable
private fun appText(update: UpdateState): String {
    val installed = BuildConfig.VERSION_NAME
    return when {
        !update.hasToken -> stringResource(R.string.update_off, installed)
        update.step == UpdateState.Step.CHECKING -> stringResource(R.string.update_checking)
        update.release != null -> stringResource(R.string.update_title, update.release.version)
        update.problem != null -> stringResource(updateProblem(update.problem))
        update.step == UpdateState.Step.CURRENT -> stringResource(R.string.update_current, installed)
        else -> stringResource(R.string.update_version, installed)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkCard(link: String, format: Format, actions: HomeActions) {
    var rejected by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    val submit = {
        val url = Links.firstUrl(link)
        rejected = url == null
        if (url != null) {
            keyboard?.hide()
            actions.onDownload(url)
        }
    }

    Surface(Modifier.column(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            OutlinedTextField(
                value = link,
                onValueChange = {
                    rejected = false
                    actions.onLinkChange(it)
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.link_label)) },
                isError = rejected,
                supportingText = if (rejected) ({ Text(stringResource(R.string.link_invalid)) }) else null,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr),
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { submit() }),
                trailingIcon = {
                    if (link.isEmpty()) {
                        IconButton(onClick = {
                            val text = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                            val url = Links.firstUrl(text)
                            rejected = url == null
                            if (url != null) actions.onLinkChange(url)
                        }) { Icon(painterResource(R.drawable.ic_paste), stringResource(R.string.paste)) }
                    } else {
                        IconButton(onClick = {
                            rejected = false
                            actions.onLinkChange("")
                        }) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clear)) }
                    }
                },
            )

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Kind.entries.forEachIndexed { index, kind ->
                    SegmentedButton(
                        selected = format.kind == kind,
                        onClick = { if (format.kind != kind) actions.onFormatChange(Format.of(kind).first()) },
                        shape = SegmentedButtonDefaults.itemShape(index, Kind.entries.size),
                        label = {
                            Text(stringResource(if (kind == Kind.VIDEO) R.string.kind_video else R.string.kind_audio))
                        },
                    )
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Format.of(format.kind).forEach { option ->
                    FilterChip(
                        selected = option == format,
                        onClick = { actions.onFormatChange(option) },
                        label = { Text(formatText(LocalResources.current, option)) },
                    )
                }
            }

            Button(
                onClick = submit,
                enabled = link.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(painterResource(R.drawable.ic_download), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.download), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun EmptyState() {
    Column(
        Modifier.column().padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painterResource(R.drawable.ic_stat_hook),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(40.dp),
        )
        Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.empty_hint, stringResource(R.string.app_name)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DownloadCard(item: DownloadItem, actions: HomeActions, modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    Surface(modifier.column(), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 12.dp, end = 4.dp)) {
            Column(Modifier.weight(1f).padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    item.title ?: Links.site(item.url),
                    style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    // Without a title yet, the site name is already the heading.
                    if (item.title == null) {
                        formatText(resources, item.format)
                    } else {
                        stringResource(R.string.item_meta, Links.site(item.url), formatText(resources, item.format))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (item.status == Status.RUNNING) {
                    LineProgress(item.progress.takeUnless { item.processing }, Modifier.padding(top = 4.dp, end = 12.dp))
                }
                Text(
                    stateText(item),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (item.status == Status.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // yt-dlp's own words are only useful when the app has nothing clearer to say.
                if (item.status == Status.FAILED && item.failure == Failure.UNKNOWN && item.failureDetail != null) {
                    Text(
                        item.failureDetail,
                        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            when (item.status) {
                Status.QUEUED, Status.RUNNING -> Action(R.drawable.ic_close, R.string.cancel) { actions.onCancel(item.id) }
                Status.DONE -> {
                    Action(R.drawable.ic_play, R.string.open) { actions.onOpen(item) }
                    Action(R.drawable.ic_share, R.string.share) { actions.onShare(item) }
                    Action(R.drawable.ic_close, R.string.remove) { actions.onRemove(item.id) }
                }

                Status.FAILED, Status.CANCELED -> {
                    Action(R.drawable.ic_refresh, R.string.retry) { actions.onRetry(item.id) }
                    Action(R.drawable.ic_close, R.string.remove) { actions.onRemove(item.id) }
                }
            }
        }
    }
}

@Composable
private fun Action(icon: Int, label: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(painterResource(icon), stringResource(label)) }
}

@Composable
private fun stateText(item: DownloadItem): String {
    val resources = LocalResources.current
    return when (item.status) {
        Status.QUEUED -> stringResource(R.string.state_queued)
        Status.CANCELED -> stringResource(R.string.state_canceled)
        Status.FAILED -> failureText(resources, item)
        Status.DONE -> resources.getQuantityString(R.plurals.state_saved, item.files.size, item.files.size)
        Status.RUNNING -> when {
            item.processing -> stringResource(R.string.state_processing)
            item.progress == null -> stringResource(R.string.state_preparing)
            else -> listOfNotNull(
                percentText(resources, item.progress),
                item.bytesPerSecond?.let { speedText(resources, it) },
                item.etaSeconds?.let(::timeText),
            ).joinToString(" · ")
        }
    }
}
