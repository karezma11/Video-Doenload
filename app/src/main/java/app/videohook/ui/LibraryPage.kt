package app.videohook.ui

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.data.DownloadItem
import app.videohook.data.Status
import app.videohook.engine.Failure
import app.videohook.engine.Kind
import app.videohook.engine.Links
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class LibraryActions(
    /** Plays [DownloadItem] and then the others in the list it was tapped in. */
    val onPlay: (DownloadItem, List<DownloadItem>) -> Unit = { _, _ -> },
    val onOpen: (DownloadItem) -> Unit = {},
    val onShare: (DownloadItem) -> Unit = {},
    val onPause: (id: String) -> Unit = {},
    val onResume: (id: String) -> Unit = {},
    val onCancel: (id: String) -> Unit = {},
    val onRemove: (id: String) -> Unit = {},
    val onDelete: (id: String) -> Unit = {},
)

/** [item]s under a heading. [day] is null for the ones that are still downloading. */
data class DayGroup(val day: Day, val items: List<DownloadItem>)

sealed interface Day {
    data object Active : Day
    data object Today : Day
    data object Yesterday : Day
    data class On(val time: Long) : Day
    data object Older : Day
}

fun groups(items: List<DownloadItem>, now: Long): List<DayGroup> {
    fun midnight(time: Long) = Calendar.getInstance().apply {
        timeInMillis = time
        listOf(Calendar.HOUR_OF_DAY, Calendar.MINUTE, Calendar.SECOND, Calendar.MILLISECOND).forEach { set(it, 0) }
    }

    val today = midnight(now).timeInMillis
    val yesterday = midnight(now).apply { add(Calendar.DAY_OF_MONTH, -1) }.timeInMillis
    return items.groupBy { item ->
        when {
            item.isActive || item.status == Status.PAUSED -> Day.Active
            item.addedAt <= 0 -> Day.Older
            item.addedAt >= today -> Day.Today
            item.addedAt >= yesterday -> Day.Yesterday
            else -> Day.On(midnight(item.addedAt).timeInMillis)
        }
    }.map { DayGroup(it.key, it.value) }.sortedBy { if (it.day == Day.Active) 0 else 1 }
}

@Composable
fun LibraryPage(
    items: List<DownloadItem>,
    pictures: (id: String) -> String?,
    waitingForWifi: Boolean,
    playingId: String?,
    padding: PaddingValues,
    actions: LibraryActions,
    now: Long = System.currentTimeMillis(),
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var words by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = items.filter { item ->
        val query = words.orEmpty().trim()
        (tab == 0 || item.format.kind == Kind.entries[tab - 1]) &&
            (query.isEmpty() || item.title.orEmpty().contains(query, ignoreCase = true) || query.lowercase() in Links.site(item.url))
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "title") { Title(words, onWords = { words = it }) }
        item(key = "tabs") { Tabs(tab, onTab = { tab = it }) }
        if (shown.isEmpty()) {
            item(key = "empty") {
                Text(
                    stringResource(if (items.isEmpty()) R.string.library_empty else R.string.library_nothing),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.column().padding(top = 72.dp),
                )
            }
        }
        groups(shown, now).forEach { group ->
            item(key = "day-${group.day}") { SectionTitle(dayText(group.day), Modifier.column().padding(top = 4.dp)) }
            items(group.items, key = { it.id }) { item ->
                ItemRow(
                    item = item,
                    picture = pictures(item.id),
                    waitingForWifi = waitingForWifi,
                    playing = playingId?.substringBefore('/') == item.id,
                    onPlay = { actions.onPlay(item, shown.filter { it.status == Status.DONE }) },
                    actions = actions,
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun dayText(day: Day): String = when (day) {
    Day.Active -> stringResource(R.string.day_active)
    Day.Today -> stringResource(R.string.day_today)
    Day.Yesterday -> stringResource(R.string.day_yesterday)
    Day.Older -> stringResource(R.string.day_older)
    is Day.On -> {
        // Western digits, like every other number in the app.
        val locale = Locale.Builder().setLocale(LocalConfiguration.current.locales[0]).setUnicodeLocaleKeyword("nu", "latn").build()
        remember(day, locale) { SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "d MMMM"), locale).format(Date(day.time)) }
    }
}

/** With [words], the title gives way to a search field. */
@Composable
private fun Title(words: String?, onWords: (String?) -> Unit) {
    Row(Modifier.column().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (words == null) {
            Text(
                stringResource(R.string.page_library),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Action(R.drawable.ic_search, R.string.library_search) { onWords("") }
        } else {
            val label = stringResource(R.string.library_search)
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            Surface(Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                Box(Modifier.heightIn(min = 46.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                    if (words.isEmpty()) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    BasicTextField(
                        value = words,
                        onValueChange = onWords,
                        modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = label },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface, textDirection = TextDirection.Content,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    )
                }
            }
            Action(R.drawable.ic_close, R.string.clear) { onWords(null) }
        }
    }
}

@Composable
private fun Tabs(selected: Int, onTab: (Int) -> Unit) {
    SecondaryTabRow(
        selectedTabIndex = selected,
        modifier = Modifier.column(),
        containerColor = Color.Transparent,
        divider = { androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) },
    ) {
        listOf(R.string.tab_all, R.string.tab_video, R.string.tab_audio).forEachIndexed { index, name ->
            Tab(
                selected = index == selected,
                onClick = { onTab(index) },
                selectedContentColor = MaterialTheme.colorScheme.onSurface,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                text = { Text(stringResource(name), style = MaterialTheme.typography.labelLarge) },
            )
        }
    }
}

@Composable
private fun ItemRow(
    item: DownloadItem,
    picture: String?,
    waitingForWifi: Boolean,
    playing: Boolean,
    onPlay: () -> Unit,
    actions: LibraryActions,
    modifier: Modifier,
) {
    val resources = LocalResources.current
    val colors = MaterialTheme.colorScheme
    val done = item.status == Status.DONE
    var menu by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    Row(
        modifier
            .column()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = stringResource(if (done) R.string.play else R.string.more)) { if (done) onPlay() else menu = true },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Picture(
            picture,
            Modifier.width(104.dp).height(62.dp).clip(RoundedCornerShape(10.dp)),
            icon = if (item.format.kind == Kind.AUDIO) R.drawable.ic_note else R.drawable.ic_library,
        ) {
            if (done) item.seconds?.let { Badge(timeText(it)) }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                item.title ?: Links.site(item.url),
                style = MaterialTheme.typography.titleSmall.anyScript(),
                color = if (playing) colors.primary else colors.onSurface,
                maxLines = if (done) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            val state = stateText(resources, item, waitingForWifi)
            if (item.status == Status.RUNNING || item.status == Status.PAUSED && item.progress != null) {
                LineProgress(item.progress.takeUnless { item.processing }, Modifier.padding(end = 4.dp), moving = item.status == Status.RUNNING)
            }
            Text(
                state ?: facts(
                    Links.site(item.url), formatText(resources, item.format),
                    item.files.size.takeIf { it > 1 }?.let { resources.getQuantityString(R.plurals.files_count, it, it.toString()) },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (item.status == Status.FAILED) colors.error else colors.onSurfaceVariant,
                maxLines = if (item.status == Status.FAILED) 3 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            // yt-dlp's own words are only useful when the app has nothing clearer to say.
            if (item.status == Status.FAILED && item.failure == Failure.UNKNOWN && item.failureDetail != null) {
                Text(
                    item.failureDetail,
                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                    color = colors.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        when (item.status) {
            Status.QUEUED, Status.RUNNING -> Small(R.drawable.ic_pause, R.string.pause) { actions.onPause(item.id) }
            Status.PAUSED -> Small(R.drawable.ic_play, R.string.resume) { actions.onResume(item.id) }
            Status.FAILED, Status.CANCELED -> Small(R.drawable.ic_refresh, R.string.retry) { actions.onResume(item.id) }
            Status.DONE -> Unit
        }
        Box {
            Small(R.drawable.ic_more, R.string.more) { menu = true }
            DropdownMenu(menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(14.dp)) {
                @Composable
                fun choice(text: Int, action: () -> Unit) = DropdownMenuItem(
                    text = { Text(stringResource(text), style = MaterialTheme.typography.bodyMedium) },
                    onClick = {
                        menu = false
                        action()
                    },
                )
                when {
                    done -> {
                        choice(R.string.play, onPlay)
                        choice(R.string.share) { actions.onShare(item) }
                        choice(R.string.open_elsewhere) { actions.onOpen(item) }
                        choice(R.string.remove) { actions.onRemove(item.id) }
                        choice(R.string.delete) { asking = true }
                    }

                    item.isActive || item.status == Status.PAUSED -> choice(R.string.cancel) { actions.onCancel(item.id) }
                    else -> choice(R.string.remove) { actions.onRemove(item.id) }
                }
            }
        }
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.delete_ask), style = MaterialTheme.typography.titleMedium) },
            text = { Text(item.title ?: Links.site(item.url), style = MaterialTheme.typography.bodyMedium.anyScript()) },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    actions.onDelete(item.id)
                }) { Text(stringResource(R.string.delete_yes), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Small(icon: Int, label: Int, onClick: () -> Unit) =
    Action(icon, label, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant, onClick = onClick)
