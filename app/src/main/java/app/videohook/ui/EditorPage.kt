package app.videohook.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.edit.Project
import app.videohook.edit.Style
import app.videohook.edit.Template

class EditorActions(
    /** Chooses files for a video without a template. */
    val onNew: () -> Unit = {},
    val onTemplate: (Template) -> Unit = {},
    val onStyle: (Style) -> Unit = {},
    val onProject: (id: String) -> Unit = {},
    val onRemove: (id: String) -> Unit = {},
    val onForget: (id: String) -> Unit = {},
    val onFavorite: (Template) -> Unit = {},
)

/** What someone is asked before it is deleted. */
private data class Deleting(val title: Int, val about: Int?, val delete: () -> Unit)

/** The videos that are being made, and the templates to begin others with. */
@Composable
fun EditorPage(projects: List<Project>, styles: List<Style>, padding: PaddingValues, actions: EditorActions, favorites: List<String> = emptyList(), tabs: @Composable () -> Unit = {}) {
    var chosen by rememberSaveable { mutableStateOf(Group.ALL) }
    var words by rememberSaveable { mutableStateOf<String?>(null) }
    var shown by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<Deleting?>(null) }
    val group = chosen.takeUnless { it == Group.OWN && styles.isEmpty() || it == Group.FAVORITES && favorites.isEmpty() } ?: Group.ALL
    val query = words.orEmpty().trim()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val searches = words != null
    val search = remember(searches, configuration) { if (searches) TemplateSearch(context) else null }
    val templates = remember(query, group, favorites, search) {
        if (query.isEmpty() || search == null) Group.templates(group, favorites) else search.find(query)
    }
    val own = query.isEmpty() && group == Group.OWN
    LazyVerticalGrid(
        GridCells.Adaptive(100.dp), Modifier.fillMaxSize(), contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        whole("title") {
            PageTitle(stringResource(R.string.page_editor), R.string.editor_search, words, onWords = { words = it })
        }
        if (words == null) whole("tabs", tabs)
        // Someone who searches wants to see templates, and has a keyboard over half of the screen.
        if (words == null) whole("new") { NewCard(R.string.editor_new, R.string.editor_new_about, onClick = actions.onNew) }
        if (words == null && projects.isNotEmpty()) {
            whole("projects") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle(stringResource(R.string.editor_yours))
                    LazyRow(Modifier.bleed(20.dp), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(projects, key = { it.id }) { project ->
                            Own(project, { actions.onProject(project.id) }) {
                                deleting = Deleting(R.string.editor_remove, R.string.editor_remove_about) { actions.onRemove(project.id) }
                            }
                        }
                    }
                }
            }
        }
        whole("templates") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle(facts(stringResource(R.string.editor_templates), "${if (own) styles.size else templates.size}"))
                if (query.isEmpty()) {
                    Row(Modifier.bleed(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Groups(group, favorites.isNotEmpty(), styles.isNotEmpty()) { chosen = it }
                    }
                } else if (templates.isEmpty()) {
                    Text(stringResource(R.string.editor_search_nothing), Modifier.fillMaxWidth().padding(vertical = 32.dp), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                }
            }
        }
        if (own) {
            items(styles, key = { it.id }) { style ->
                Card(style.name, { actions.onStyle(style) }, { deleting = Deleting(R.string.editor_forget, null) { actions.onForget(style.id) } }) {
                    ProjectPicture(style.project, null, Modifier.fillMaxSize())
                }
            }
        } else {
            items(templates, key = { it.name }) { template ->
                Card(stringResource(template.title), { shown = template.name }) {
                    TemplatePicture(template, Modifier.fillMaxSize())
                    if (template.name in favorites) Liked()
                }
            }
        }
    }
    Template.named(shown)?.let { template ->
        TemplateSheet(template, template.name in favorites, { actions.onFavorite(template) }, onClose = { shown = null }) {
            shown = null
            actions.onTemplate(template)
        }
    }
    deleting?.let { ask ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(ask.title), style = MaterialTheme.typography.titleMedium) },
            text = ask.about?.let { { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) } },
            confirmButton = { TextButton(onClick = { deleting = null; ask.delete() }) { Text(stringResource(R.string.clip_delete)) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

internal fun LazyGridScope.whole(key: String, content: @Composable () -> Unit) = item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
internal fun NewCard(title: Int, about: Int, icon: Int = R.drawable.ic_add, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, shape = RoundedCornerShape(18.dp), color = colors.surface, border = BorderStroke(1.dp, colors.outlineVariant)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(46.dp).background(colors.primary, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), null, tint = colors.onPrimary)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(about), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Own(project: Project, onOpen: () -> Unit, onRemove: () -> Unit) {
    val untitled = stringResource(R.string.editor_untitled)
    val name = project.name.ifEmpty { project.words.firstOrNull { it.text.isNotBlank() }?.text?.replace('\n', ' ') ?: untitled }
    Column(Modifier.width(92.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onOpen)) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(12.dp))) {
            project.clips.firstOrNull()?.let { ClipPicture(it, Modifier.fillMaxSize()) }
            Badge(timeText(((project.lengthMs + 500) / 1000).toInt()))
            Box(
                Modifier.align(Alignment.TopEnd).size(40.dp).clip(CircleShape).clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(24.dp).background(Color(0x9910181B), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clip_delete), Modifier.size(14.dp), tint = Color.White)
                }
            }
        }
        Text(name, Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 5.dp, bottom = 3.dp), style = MaterialTheme.typography.labelMedium.anyScript(), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Card(title: String, onClick: () -> Unit, onHold: (() -> Unit)? = null, picture: @Composable BoxScope.() -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(14.dp)).combinedClickable(onLongClick = onHold, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(9 / 16f).clip(RoundedCornerShape(14.dp))) { picture() }
        Text(title, Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BoxScope.Liked() {
    Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(24.dp).background(Color(0x9910181B), CircleShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_heart_filled), stringResource(R.string.favorites), Modifier.size(14.dp), tint = Color.White)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TemplateSheet(template: Template, favorite: Boolean, onFavorite: () -> Unit, onClose: () -> Unit, onChoose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) {
        TemplateDetails(template, favorite, onFavorite, onChoose)
    }
}

@Composable
internal fun TemplateDetails(template: Template, favorite: Boolean = false, onFavorite: () -> Unit = {}, onChoose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.verticalScroll(rememberScrollState()).column().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TemplatePicture(template, Modifier.height(320.dp).aspectRatio(9 / 16f).clip(RoundedCornerShape(18.dp)))
        Text(stringResource(template.title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(template.about), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        val best = template.best.run { if (last == 1) stringResource(R.string.editor_best_one) else stringResource(R.string.editor_best, if (first == last) "$first" else stringResource(R.string.editor_best_range, "$first", "$last")) }
        Text(facts(best, if (template.onBeat) stringResource(R.string.editor_with_song) else null), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        if (template.best.first > 1) {
            Text(stringResource(R.string.editor_one_video), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WideButton(R.drawable.ic_image, R.string.editor_choose, strong = true, onClick = onChoose)
            Action(
                if (favorite) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                if (favorite) R.string.favorite_remove else R.string.favorite_add,
                tint = if (favorite) colors.primary else colors.onSurfaceVariant, onClick = onFavorite,
            )
        }
    }
}
