package app.videohook.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.videohook.R
import app.videohook.album.Album
import app.videohook.album.AlbumKind
import app.videohook.album.AlbumState
import app.videohook.album.Paper
import app.videohook.album.Slot
import app.videohook.album.Way
import kotlin.math.abs
import kotlinx.coroutines.flow.conflate

class AlbumActions(
    val onBack: () -> Unit = {},
    val onMake: (AlbumKind, Paper, title: String, subtitle: String) -> Unit = { _, _, _, _ -> },
    val onUndo: () -> Unit = {},
    val onRedo: () -> Unit = {},
    val onRead: (Boolean) -> Unit = {},
    val onTurn: (page: Int) -> Unit = {},
    val onChoose: (photo: Int?, sticker: Int?) -> Unit = { _, _ -> },
    val onMove: (byX: Float, byY: Float, closer: Float, turned: Float, ratio: Float) -> Unit = { _, _, _, _, _ -> },
    val onSettle: () -> Unit = {},
    val onChange: (topic: Any?, change: (Album) -> Album) -> Unit = { _, _ -> },
    /** Adds photos to the page, or as new pages behind it. */
    val onAdd: (asPages: Boolean) -> Unit = {},
    /** Chooses another photo for the place that is chosen. */
    val onReplace: () -> Unit = {},
    val onSwap: () -> Unit = {},
    val onRemove: () -> Unit = {},
    val onSticker: () -> Unit = {},
    val onRemoveSticker: () -> Unit = {},
    val onSave: (Way) -> Unit = {},
    val onStop: () -> Unit = {},
    val onShare: () -> Unit = {},
    val onDone: () -> Unit = {},
    val draw: suspend (Album, page: Int, width: Int) -> Bitmap? = { _, _, _ -> null },
    val cover: suspend (AlbumKind, Paper, title: String, subtitle: String) -> Bitmap? = { _, _, _, _ -> null },
    val slots: (Album, page: Int, w: Float, h: Float) -> List<Slot> = { _, _, _, _ -> emptyList() },
    /** The places of photos that are too small for paper, by their pages. */
    val blurred: (Album) -> Map<Int, List<Int>> = { emptyMap() },
)

/** Shows an album whose pages can be turned, and changes it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlbumScreen(state: AlbumState, actions: AlbumActions) {
    val album = state.album ?: return AlbumSetup(state, actions)
    var tool by rememberSaveable { mutableStateOf(AlbumTool.LAYOUT) }
    var saving by rememberSaveable { mutableStateOf(false) }
    val pager = rememberPagerState(state.page) { album.pages.size }
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect(actions.onTurn) }
    LaunchedEffect(state.page) { if (pager.currentPage != state.page) pager.animateScrollToPage(state.page) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val panel = (maxHeight * 0.3f).coerceIn(150.dp, 280.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (state.reading) ReadingRow(album, { saving = true }, actions) else EditingRow(state, { saving = true }, actions)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Pages(state, album, pager, actions)
                    if (state.bringing) Waiting(R.string.photo_wait)
                }
                if (!album.isCollage) Turning(state.page, album.pages.size, actions.onTurn)
                if (!state.reading) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Box(Modifier.height(panel).widthIn(max = 640.dp).fillMaxWidth()) { AlbumPanel(state, album, tool, actions) }
                    if (!WindowInsets.isImeVisible) ToolRow(AlbumTool.of(album), tool, { it.icon }, { it.title }) { picked ->
                        tool = picked
                        actions.onChoose(null, null)
                    }
                }
            }
        }
    }
    if (saving) AlbumSave(state, album, onSave = { saving = false; actions.onSave(it) }, onShow = { saving = false; actions.onRead(false); actions.onTurn(it) }, onClose = { saving = false }, blurred = actions.blurred)
    if (state.making != null) {
        // A phone that goes to sleep would stop in the middle.
        val view = LocalView.current
        DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
        val count = if (state.making == Way.PAGE) 1 else album.pages.size
        Progress(R.string.album_writing, state.done.toFloat() / count, actions.onStop, "\u2066${(state.done + 1).coerceAtMost(count)} / $count\u2069")
    }
    if (state.saved != null) AlbumSaved(state.savedAs, actions.onShare, actions.onDone)
}

@Composable
private fun EditingRow(state: AlbumState, onSave: () -> Unit, actions: AlbumActions) {
    Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().height(56.dp).padding(start = 6.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Action(R.drawable.ic_close, R.string.back, onClick = actions.onBack)
        Spacer(Modifier.weight(1f))
        // Arrows that point back stay that way in every language, like on a keyboard.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Action(R.drawable.ic_undo, R.string.undo, enabled = state.canUndo, onClick = actions.onUndo)
            Action(R.drawable.ic_redo, R.string.redo, enabled = state.canRedo, onClick = actions.onRedo)
        }
        if (state.album?.isCollage == false) Action(R.drawable.ic_book, R.string.album_read) { actions.onRead(true) }
        Spacer(Modifier.width(6.dp))
        Button(onClick = onSave, enabled = !state.bringing && state.making == null, shape = RoundedCornerShape(14.dp)) { Text(stringResource(R.string.save), style = MaterialTheme.typography.titleSmall) }
    }
}

@Composable
private fun ReadingRow(album: Album, onSave: () -> Unit, actions: AlbumActions) {
    Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().height(56.dp).padding(start = 6.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Action(R.drawable.ic_close, R.string.back, onClick = actions.onBack)
        Text(album.title.ifBlank { stringResource(R.string.album_unnamed) }, Modifier.weight(1f).padding(horizontal = 6.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        TextButton(onClick = { actions.onRead(false) }) { Text(stringResource(R.string.album_edit), style = MaterialTheme.typography.titleSmall) }
        Spacer(Modifier.width(6.dp))
        Button(onClick = onSave, shape = RoundedCornerShape(14.dp)) { Text(stringResource(R.string.save), style = MaterialTheme.typography.titleSmall) }
    }
}

/** Which page it is, with buttons for those who don't want to swipe. */
@Composable
private fun Turning(page: Int, count: Int, onTurn: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Action(R.drawable.ic_chevron_back, R.string.album_previous, enabled = page > 0) { onTurn(page - 1) }
        Text(
            if (page == 0) stringResource(R.string.album_cover) else stringResource(R.string.album_page_of, "\u2066$page\u2069", "\u2066${count - 1}\u2069"),
            Modifier.widthIn(min = 72.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Action(R.drawable.ic_chevron, R.string.album_next, enabled = page < count - 1) { onTurn(page + 1) }
    }
}

@Composable
private fun Pages(state: AlbumState, album: Album, pager: PagerState, actions: AlbumActions) {
    val toRight = LocalLayoutDirection.current == LayoutDirection.Ltr
    HorizontalPager(
        pager, Modifier.fillMaxSize().testTag("pages"), beyondViewportPageCount = 1,
        // Fingers move what is chosen then.
        userScrollEnabled = !album.isCollage && state.photo == null && state.sticker == null,
    ) { index ->
        if (index !in album.pages.indices) return@HorizontalPager
        BoxWithConstraints(Modifier.fillMaxSize().zIndex(-index.toFloat()).padding(horizontal = 20.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            val whole = maxWidth + 40.dp
            val ratio = album.paper.ratio
            val wide = minOf(maxWidth, maxHeight * ratio)
            // Books are bound where their language begins to read.
            Box(
                Modifier.size(wide, wide / ratio).graphicsLayer {
                    val turned = (pager.currentPage - index) + pager.currentPageOffsetFraction
                    if (abs(turned) >= 1) return@graphicsLayer
                    translationX = turned * whole.toPx() * if (toRight) 1 else -1
                    if (turned <= 0) return@graphicsLayer
                    transformOrigin = TransformOrigin(if (toRight) 0f else 1f, 0.5f)
                    cameraDistance = 36f
                    rotationY = turned * if (toRight) -112f else 112f
                    alpha = ((1 - turned) / 0.18f).coerceIn(0f, 1f)
                }.shadow(3.dp).drawWithContent {
                    drawContent()
                    val turned = abs((pager.currentPage - index) + pager.currentPageOffsetFraction)
                    if (turned > 0 && turned < 1) drawRect(Color.Black, alpha = if (index < pager.currentPage + pager.currentPageOffsetFraction) turned * 0.35f else turned * 0.2f)
                },
            ) {
                val picture = drawn(album, index, wide, actions)
                if (picture == null) Box(Modifier.fillMaxSize().drawWithContent { drawRect(Color.White) }) else Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                if (!state.reading && index == state.page) Hands(state, album, index, wide, wide / ratio, actions)
            }
        }
    }
}

/** The page at [index] as a picture. The one before stays until the next one is there. */
@Composable
internal fun drawn(album: Album, index: Int, wide: Dp, actions: AlbumActions): ImageBitmap? {
    val now by rememberUpdatedState(album)
    val points = with(LocalDensity.current) { wide.roundToPx() }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(index, points) {
        // Only what can be seen on this page counts. Fingers are faster than drawing, so what comes in between is left out.
        snapshotFlow { now.pages.getOrNull(index)?.let { now.copy(pages = listOf(it), title = if (index == 0) now.title else "", subtitle = if (index == 0) now.subtitle else "", changedAt = 0) } }
            .conflate().collect { seen -> if (seen != null && points > 0) actions.draw(now, index, points)?.let { picture = it.asImageBitmap() } }
    }
    return picture
}

/** Everything on a page that can be touched. */
@Composable
private fun Hands(state: AlbumState, album: Album, index: Int, wide: Dp, high: Dp, actions: AlbumActions) {
    val density = LocalDensity.current
    val (w, h) = with(density) { wide.toPx() to high.toPx() }
    val page = album.pages[index]
    val slots = remember(album, index, w, h) { actions.slots(album, index, w, h) }
    val colors = MaterialTheme.colorScheme
    val blurred = remember(album) { actions.blurred(album)[index].orEmpty() }
    val chosen = state.photo?.let(slots::getOrNull)
    val box by rememberUpdatedState(chosen?.box)
    val move by rememberUpdatedState(actions.onMove)
    val isHeld = state.photo != null && page.prints.getOrNull(state.photo) != null || state.sticker != null
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { actions.onChoose(null, null) } }.then(
            if (!isHeld) Modifier else Modifier.pointerInput(state.photo, state.sticker, index) {
                detectTransformGestures { _, pan, zoom, turn ->
                    val (overX, overY) = box?.let { it.width() to it.height() } ?: (size.width.toFloat() to size.height.toFloat())
                    move(pan.x / overX, pan.y / overY, zoom, turn, overX / overY)
                }
            },
        ),
        contentAlignment = AbsoluteAlignment.TopLeft,
    ) {
        slots.forEachIndexed { place, slot ->
            val print = page.prints.getOrNull(place)
            val name = if (print == null) stringResource(R.string.place_empty) else stringResource(R.string.place_photo, (place + 1).toString())
            val isChosen = place == state.photo
            val isWaiting = state.swapping == index to place
            Box(
                with(density) { Modifier.absoluteOffset(slot.box.left.toDp(), slot.box.top.toDp()).size(slot.box.width().toDp(), slot.box.height().toDp()) }.rotate(slot.turn)
                    .clickable(role = Role.Button) {
                        actions.onChoose(if (isChosen) null else place, null)
                        if (print == null && state.swapping == null) actions.onReplace()
                    }
                    .then(if (isChosen || isWaiting) Modifier.border(3.dp, colors.tertiary) else Modifier)
                    .semantics { contentDescription = name; selected = isChosen },
                contentAlignment = Alignment.Center,
            ) {
                if (print == null) Icon(painterResource(R.drawable.ic_add), null, Modifier.size(28.dp), tint = Color(0xFF3A4A50))
                if (place in blurred) Surface(Modifier.align(Alignment.BottomCenter).padding(4.dp), shape = RoundedCornerShape(50), color = Color(0xD910181B), contentColor = Color(0xFFFFD27A)) {
                    Icon(painterResource(R.drawable.ic_print), stringResource(R.string.photo_too_small), Modifier.padding(5.dp).size(14.dp))
                }
            }
        }
        page.stickers.forEachIndexed { at, sticker ->
            val (partX, partY) = sticker.size(sticker.spot, w / h)
            val (sizeX, sizeY) = partX * w to partY * h
            val isChosen = at == state.sticker
            Box(
                with(density) { Modifier.absoluteOffset((sticker.spot.x * w - sizeX / 2).toDp(), (sticker.spot.y * h - sizeY / 2).toDp()).size(sizeX.toDp(), sizeY.toDp()) }.rotate(sticker.spot.turn)
                    .clickable(role = Role.Button) { actions.onChoose(null, if (isChosen) null else at) }.then(if (isChosen) Modifier.border(2.dp, colors.tertiary, RoundedCornerShape(8.dp)) else Modifier)
                    .semantics { contentDescription = sticker.address; selected = isChosen },
            )
        }
    }
}
