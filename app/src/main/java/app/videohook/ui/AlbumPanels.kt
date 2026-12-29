package app.videohook.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.album.Album
import app.videohook.album.AlbumKind
import app.videohook.album.AlbumState
import app.videohook.album.PageLayout
import app.videohook.album.Paper
import app.videohook.album.Pattern
import app.videohook.album.Theme
import app.videohook.album.Way

enum class AlbumTool(val icon: Int, val title: Int) {
    LAYOUT(R.drawable.ic_collage, R.string.tool_layout),
    PAGES(R.drawable.ic_book, R.string.tool_album_pages),
    WORDS(R.drawable.ic_text, R.string.tool_album_words),
    STICKERS(R.drawable.ic_heart, R.string.tool_album_stickers),
    LOOK(R.drawable.ic_looks, R.string.tool_album_look),
    PAPER(R.drawable.ic_shape, R.string.tool_album_paper);

    companion object {
        fun of(album: Album): List<AlbumTool> = if (album.isCollage) entries - PAGES else entries
    }
}

internal val AlbumKind.label get() = when (this) {
    AlbumKind.WEDDING -> R.string.album_kind_wedding
    AlbumKind.ENGAGEMENT -> R.string.album_kind_engagement
    AlbumKind.NEWBORN -> R.string.album_kind_newborn
    AlbumKind.BIRTHDAY -> R.string.album_kind_birthday
    AlbumKind.FAMILY -> R.string.album_kind_family
    AlbumKind.TRAVEL -> R.string.album_kind_travel
    AlbumKind.GRADUATION -> R.string.album_kind_graduation
    AlbumKind.RAMADAN -> R.string.album_kind_ramadan
    AlbumKind.PILGRIMAGE -> R.string.album_kind_pilgrimage
    AlbumKind.FRIENDS -> R.string.album_kind_friends
    AlbumKind.LOVE -> R.string.album_kind_love
    AlbumKind.YEAR -> R.string.album_kind_year
}

/** What is written on the cover until someone writes something else. */
internal val AlbumKind.greeting get() = when (this) {
    AlbumKind.WEDDING -> R.string.album_title_wedding
    AlbumKind.ENGAGEMENT -> R.string.album_title_engagement
    AlbumKind.NEWBORN -> R.string.album_title_newborn
    AlbumKind.BIRTHDAY -> R.string.album_title_birthday
    AlbumKind.FAMILY -> R.string.album_title_family
    AlbumKind.TRAVEL -> R.string.album_title_travel
    AlbumKind.GRADUATION -> R.string.album_title_graduation
    AlbumKind.RAMADAN -> R.string.album_title_ramadan
    AlbumKind.PILGRIMAGE -> R.string.album_title_pilgrimage
    AlbumKind.FRIENDS -> R.string.album_title_friends
    AlbumKind.LOVE -> R.string.album_title_love
    AlbumKind.YEAR -> R.string.album_title_year
}

internal val Paper.label get() = when (this) {
    Paper.A4 -> R.string.paper_a4
    Paper.A4_WIDE -> R.string.paper_a4_wide
    Paper.A5 -> R.string.paper_a5
    Paper.SQUARE -> R.string.paper_square
    Paper.POST -> R.string.paper_post
    Paper.STORY -> R.string.paper_story
}

private val Pattern.label get() = when (this) {
    Pattern.PLAIN -> R.string.pattern_plain
    Pattern.DOTS -> R.string.pattern_dots
    Pattern.STRIPES -> R.string.pattern_stripes
    Pattern.SQUARES -> R.string.pattern_squares
    Pattern.TILES -> R.string.pattern_tiles
}

/** What can be done to the photo or the sticker that is chosen, or else what belongs to [tool]. */
@Composable
internal fun AlbumPanel(state: AlbumState, album: Album, tool: AlbumTool, actions: AlbumActions) {
    val photo = state.photo?.takeIf { state.now?.prints?.getOrNull(it) != null }
    when {
        state.swapping != null -> Panel { About(R.string.photo_swap_about); SmallButton(R.string.cancel, actions.onSwap) }
        photo != null -> PhotoTools(state, album, photo, actions)
        state.sticker != null -> Panel {
            Add(R.string.photo_take_out, R.drawable.ic_trash, actions.onRemoveSticker)
            About(R.string.photo_move_about)
        }

        tool == AlbumTool.LAYOUT -> LayoutTools(state, album, actions)
        tool == AlbumTool.PAGES -> PageTools(state, album, actions)
        tool == AlbumTool.WORDS -> WordTools(state, album, actions)
        tool == AlbumTool.STICKERS -> Panel { Add(R.string.layer_sticker, onClick = actions.onSticker) }
        tool == AlbumTool.LOOK -> LookTools(album, actions)
        tool == AlbumTool.PAPER -> Panel {
            Chips(Paper.entries, album.paper, { it.label }, wrapped = true) { paper -> actions.onChange(null) { it.on(paper) } }
            if (!album.paper.isPrinted) About(R.string.paper_screen)
        }
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }

@Composable
private fun PhotoTools(state: AlbumState, album: Album, photo: Int, actions: AlbumActions) = Panel {
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Add(R.string.photo_replace, R.drawable.ic_change, actions.onReplace)
        Add(R.string.photo_swap, R.drawable.ic_shuffle, actions.onSwap)
        Add(R.string.photo_take_out, R.drawable.ic_trash, actions.onRemove)
    }
    About(R.string.photo_move_about)
    if (photo in remember(album) { actions.blurred(album)[state.page].orEmpty() }) Text(stringResource(R.string.photo_too_small), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
}

@Composable
private fun LayoutTools(state: AlbumState, album: Album, actions: AlbumActions) {
    val page = state.now ?: return
    if (state.isCover) return Panel { About(R.string.layout_cover) }
    var count by remember(state.page, page.layout) { mutableStateOf(page.shape.count) }
    Column(Modifier.fillMaxSize().padding(vertical = 10.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Add(R.string.album_add) { actions.onAdd(false) }
            val about = stringResource(R.string.layout_count)
            // A collage has nowhere to put photos that are left over.
            val least = if (album.isCollage) page.prints.count { it != null }.coerceAtLeast(1) else 1
            for (number in least..PageLayout.MOST) Box(Modifier.semantics { contentDescription = about }) { Choice("\u2066$number\u2069", number == count) { count = number } }
        }
        LazyRow(Modifier.weight(1f).padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val layouts = PageLayout.of(count)
            itemsIndexed(layouts, key = { _, layout -> layout.name }) { at, layout ->
                LayoutSketch(layout, album, layout.name == page.layout, stringResource(R.string.layout_name, (at + 1).toString())) { actions.onChange(null) { it.laidOut(state.page, layout) } }
            }
        }
    }
}

@Composable
private fun LayoutSketch(layout: PageLayout, album: Album, chosen: Boolean, name: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Canvas(
        Modifier.fillMaxHeight().aspectRatio(album.paper.ratio, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(8.dp)).background(colors.surface)
            .border(if (chosen) 2.5.dp else 1.dp, if (chosen) colors.tertiary else colors.outlineVariant, RoundedCornerShape(8.dp)).clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name; selected = chosen },
    ) {
        val edge = if (layout.isWhole) 0f else size.minDimension * 0.07f
        val room = android.graphics.RectF(edge, edge, size.width - edge, size.height - edge)
        val gap = size.minDimension * 0.045f
        layout.slots(room, gap).forEach { slot ->
            rotate(slot.turn, Offset(slot.box.centerX(), slot.box.centerY())) {
                val (at, large) = Offset(slot.box.left, slot.box.top) to Size(slot.box.width(), slot.box.height())
                if (layout.isPrints) drawRect(colors.surface, at - Offset(3f, 3f), Size(large.width + 6, large.height + 6))
                drawRect(colors.primary.copy(alpha = 0.55f), at, large)
            }
        }
        layout.rooms(room, gap).forEach { box ->
            for (line in 0..1) drawRect(colors.outline, Offset(box.left + box.width() * 0.12f, box.centerY() + (line - 0.7f) * gap * 1.6f), Size(box.width() * (0.76f - 0.24f * line), gap * 0.6f))
        }
    }
}

@Composable
private fun PageTools(state: AlbumState, album: Album, actions: AlbumActions) {
    var arranging by remember { mutableStateOf(false) }
    val row = rememberLazyListState(state.page)
    LaunchedEffect(state.page) { row.animateScrollToItem((state.page - 1).coerceAtLeast(0)) }
    Column(Modifier.fillMaxSize().padding(vertical = 10.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Add(R.string.page_add) { actions.onAdd(true) }
            val isInside = state.page > 0
            Action(R.drawable.ic_chevron_back, R.string.page_back, enabled = state.page > 1) {
                actions.onChange(null) { it.moved(state.page, -1) }
                actions.onTurn(state.page - 1)
            }
            Action(R.drawable.ic_chevron, R.string.page_forward, enabled = isInside && state.page < album.pages.lastIndex) {
                actions.onChange(null) { it.moved(state.page, 1) }
                actions.onTurn(state.page + 1)
            }
            Action(R.drawable.ic_trash, R.string.page_remove, enabled = isInside && album.pages.size > 2) { actions.onChange(null) { it.without(state.page) } }
            Add(R.string.pages_arrange, R.drawable.ic_sort) { arranging = true }
        }
        LazyRow(Modifier.weight(1f).padding(top = 10.dp), row, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(album.pages.size) { index ->
                SketchCard(if (index == 0) stringResource(R.string.album_cover) else "\u2066$index\u2069", index == state.page, album.paper.ratio, { actions.onTurn(index) }) {
                    drawn(album, index, 110.dp, actions)?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) } ?: Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer))
                }
            }
        }
    }
    if (arranging) Deciding(R.string.pages_arrange_ask, R.string.pages_arrange, R.string.pages_arrange_about, { arranging = false }) { actions.onChange(null) { it.arranged() } }
}

@Composable
private fun WordTools(state: AlbumState, album: Album, actions: AlbumActions) = Panel {
    val page = state.now ?: return@Panel
    if (state.isCover) {
        Line(R.string.album_title, album.title, "cover", 60) { text -> actions.onChange("title") { it.copy(title = text) } }
        Line(R.string.album_subtitle, album.subtitle, "cover", 90) { text -> actions.onChange("subtitle") { it.copy(subtitle = text) } }
    } else {
        Line(R.string.page_title, page.title, state.page, 60) { text -> actions.onChange("page title ${state.page}") { album -> album.withPage(state.page) { it.copy(title = text) } } }
        Line(R.string.page_note, page.note, state.page, 200) { text -> actions.onChange("page note ${state.page}") { album -> album.withPage(state.page) { it.copy(note = text) } } }
    }
}

/** A line of text that belongs to [of]. The field knows best what is in it, until something else than typing changes that. */
@Composable
internal fun Line(label: Int, text: String, of: Any, most: Int, onChange: (String) -> Unit) {
    var typed by remember(of) { mutableStateOf(text) }
    LaunchedEffect(text) { if (text != typed) typed = text }
    OutlinedTextField(
        typed, { typed = it.take(most).replace('\n', ' '); onChange(typed) }, Modifier.fillMaxWidth(), label = { Text(stringResource(label)) }, singleLine = true,
        shape = RoundedCornerShape(12.dp), textStyle = MaterialTheme.typography.bodyMedium.anyScript(),
    )
}

@Composable
private fun LookTools(album: Album, actions: AlbumActions) = Panel {
    if (!album.isCollage) {
        Chips(AlbumKind.entries, album.kind, { it.label }) { kind -> actions.onChange(null) { it.of(kind) } }
    }
    Heading(R.string.look_back)
    val own = Theme.of(album.kind).paper
    Colors(R.string.look_back, listOf(0) + INKS + TINTS, album.back, own) { color -> actions.onChange(null) { it.copy(back = color) } }
    Heading(R.string.look_pattern)
    Chips(Pattern.entries, album.pattern, { it.label }) { pattern -> actions.onChange(null) { it.copy(pattern = pattern) } }
    if (!album.isCollage) Row { Choice(stringResource(R.string.look_decor), album.isDecorated) { actions.onChange(null) { it.copy(isDecorated = !it.isDecorated) } } }
    Level(R.string.look_edge, percent(album.edge / MOST_EDGE), album.edge, 0f..MOST_EDGE, actions.onSettle) { edge -> actions.onChange("edge") { it.copy(edge = edge) } }
    Level(R.string.look_gap, percent(album.gap / MOST_GAP), album.gap, 0f..MOST_GAP, actions.onSettle) { gap -> actions.onChange("gap") { it.copy(gap = gap) } }
    Level(R.string.look_round, percent(album.round / MOST_ROUND), album.round, 0f..MOST_ROUND, actions.onSettle) { round -> actions.onChange("round") { it.copy(round = round) } }
}

private const val MOST_EDGE = 0.14f
private const val MOST_GAP = 0.08f
private const val MOST_ROUND = 0.12f

/** What an album can become. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlbumSave(state: AlbumState, album: Album, onSave: (Way) -> Unit, onShow: (page: Int) -> Unit, onClose: () -> Unit, blurred: (Album) -> Map<Int, List<Int>>) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) { AlbumWays(state, album, onSave, onShow, blurred) }
}

@Composable
internal fun AlbumWays(state: AlbumState, album: Album, onSave: (Way) -> Unit, onShow: (page: Int) -> Unit, blurred: (Album) -> Map<Int, List<Int>>) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(if (album.isCollage) R.string.collage_save else R.string.album_save), Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.titleLarge)
        val small = remember(album) { blurred(album) }
        if (small.isNotEmpty()) Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                // The photo on the cover is mostly on a page as well.
                val count = small.flatMap { (page, places) -> places.mapNotNull { album.pages[page].prints.getOrNull(it)?.file } }.distinct().size
                Text(pluralStringResource(R.plurals.album_blurred, count, count.toString()), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                if (!album.isCollage) TextButton(onClick = { onShow(small.keys.first()) }) { Text(stringResource(R.string.album_blurred_look)) }
            }
        }
        if (album.isCollage) WayRow(R.drawable.ic_image, R.string.way_picture, R.string.way_page_about) { onSave(Way.PAGE) }
        if (album.paper.isPrinted) {
            WayRow(R.drawable.ic_book, R.string.way_pdf, R.string.way_pdf_about) { onSave(Way.PDF) }
            WayRow(R.drawable.ic_print, R.string.way_print, R.string.way_print_about) { onSave(Way.PRINT) }
        }
        if (album.isCollage) return@Column
        WayRow(R.drawable.ic_vinyl, R.string.way_video, R.string.way_video_about) { onSave(Way.VIDEO) }
        WayRow(R.drawable.ic_collage, R.string.way_pictures, R.string.way_pictures_about) { onSave(Way.PICTURES) }
        WayRow(R.drawable.ic_image, R.string.way_page, R.string.way_page_about) { onSave(Way.PAGE) }
        if (!album.paper.isPrinted) About(R.string.paper_screen)
    }
}

@Composable
private fun WayRow(icon: Int, title: Int, about: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = colors.background) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(painterResource(icon), null, tint = colors.primary)
            Column {
                Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(about), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun AlbumSaved(way: Way, onShare: () -> Unit, onDone: () -> Unit) = AlertDialog(
    onDismissRequest = onDone,
    title = { Text(stringResource(if (way == Way.PDF) R.string.album_saved_pdf else if (way == Way.PAGE) R.string.photo_saved else R.string.album_saved_pictures), style = MaterialTheme.typography.titleMedium) },
    text = { Text(stringResource(if (way == Way.PDF) R.string.album_saved_pdf_about else R.string.album_saved_pictures_about), style = MaterialTheme.typography.bodyMedium) },
    confirmButton = { TextButton(onClick = onShare) { Text(stringResource(R.string.share)) } },
    dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.editor_done)) } },
)
