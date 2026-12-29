package app.videohook.ui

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.videohook.R
import app.videohook.edit.Clip
import app.videohook.edit.Cutout
import app.videohook.edit.Key
import app.videohook.edit.Layer
import app.videohook.edit.Screen
import app.videohook.edit.Spot
import app.videohook.edit.Stills
import app.videohook.edit.near
import app.videohook.edit.with
import kotlin.math.roundToInt

internal val Cutout.title get() = listOf(R.string.cutout_plain, R.string.cutout_rounded, R.string.cutout_circle)[ordinal]

/** Little pictures that people put on videos, all of them drawn by the phone itself. */
private val STICKERS = (
    "❤️ 🔥 😂 😍 🥰 😎 😭 😱 🤩 🥳 😴 🤔 🙈 🙏 👏 👍 👎 👌 ✌️ 🤝 💪 👀 💋 💯 ✨ ⭐ 🌟 💥 💫 🎉 🎊 🎈 🎁 🎂 🍰 👑 🏆 🥇 💎 💍 🌹 🌸 🌻 🌷 🍀 🌴 🌈 ☀️ 🌙 ⚡ ❄️ ☁️ 🌊 🕌 🕋 🕊️ 🐱 🐶 🦁 🦋 🐥 " +
        "👶 🍼 🧸 👣 🍕 🍔 🍟 🍩 🍓 🍉 ☕ 🥤 ⚽ 🏀 🎮 🎧 🎵 🎤 🎬 📸 📍 📌 ✈️ 🚗 🚀 🏖️ 🏝️ 🗺️ 🛍️ 💰 📱 💡 ⏰ 📢 🔔 ✅ ❌ ❗ ❓ 💬 ➡️ ⬅️ ⬆️ ⬇️ 👉 👈 👆 👇 🔴 🟢 🔵 🟡 ⭕ 🇪🇬 🇸🇦 🇦🇪 🇵🇸 🇯🇴 🇱🇧 🇮🇶 🇰🇼 🇶🇦 🇧🇭 🇴🇲 🇾🇪 🇸🇾 🇱🇾 🇹🇳 🇩🇿 🇲🇦 🇸🇩"
    ).split(' ')

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StickerSheet(onPick: (String) -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) { StickerChoice(onPick) }
}

@Composable
internal fun StickerChoice(onPick: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().fillMaxHeight(0.6f).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.layer_sticker), style = MaterialTheme.typography.titleLarge)
        LazyVerticalGrid(GridCells.Adaptive(54.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(STICKERS) { sticker ->
                Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { onPick(sticker) }, contentAlignment = Alignment.Center) { Text(sticker, fontSize = 30.sp) }
            }
        }
    }
}

@Composable
private fun LayerPicture(layer: Layer, chosen: Boolean, name: String, onClick: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(colors.secondaryContainer).clickable(role = Role.Tab, onClick = onClick)
            .border(if (chosen) 2.5.dp else 0.dp, if (chosen) colors.tertiary else Color.Transparent, RoundedCornerShape(10.dp))
            .semantics {
                contentDescription = name
                selected = chosen
            },
        contentAlignment = Alignment.Center,
    ) {
        if (layer.kind == Layer.Kind.STICKER) return@Box Text(layer.address, fontSize = 24.sp)
        val clip = layer.asClip()
        val picture by produceState(Stills.cached(clip)?.asImageBitmap(), clip.address, clip.fromMs, clip.dress) { value = Stills.of(context, clip)?.asImageBitmap() }
        picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** For everything that only knows clips. */
internal fun Layer.asClip() = (if (kind == Layer.Kind.VIDEO) Clip.video(address, lengthMs.coerceAtLeast(1)).copy(fromMs = fromMs) else Clip.photo(address)).copy(dress = dress)

@Composable
internal fun LayerTools(state: EditorState, position: Long, actions: EditorScreenActions) {
    val project = state.project
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Add(R.string.layer_file, actions.onAddLayer)
        Add(R.string.layer_sticker, actions.onSticker)
        project.layers.forEachIndexed { index, layer -> LayerPicture(layer, index == state.layer, stringResource(R.string.layer_number, "${index + 1}")) { actions.onLayer(index) } }
    }
    val index = state.layer
    val layer = index?.let(project.layers::getOrNull) ?: return About(R.string.layer_empty)
    fun change(topic: String? = null, change: (Layer) -> Layer) = actions.onChange(topic?.let { "$it layer $index" }) { it.withLayer(index, change) }
    val now = position.coerceIn(layer.atMs, layer.endMs)
    val spot = layer.spotAt(now)

    TimeRange(R.string.layer_time, layer.atMs, minOf(layer.endMs, project.lengthMs), project.lengthMs, actions.onSettle) { from, to ->
        change("time") { if (it.kind == Layer.Kind.VIDEO && from != it.atMs && to == it.endMs) it.lasting(from, to).copy(fromMs = (it.fromMs + ((from - it.atMs) * it.speed).toLong()).coerceIn(0, it.lengthMs)) else it.lasting(from, to) }
    }
    if (layer.kind == Layer.Kind.VIDEO && layer.lengthMs > layer.takeMs * layer.speed + 400) {
        Level(R.string.layer_from, preciseText(layer.fromMs), layer.fromMs / 1000f, 0f..(layer.lengthMs - layer.takeMs * layer.speed) / 1000f, actions.onSettle) { from -> change("from") { it.copy(fromMs = (from * 1000).toLong()) } }
    }
    Level(R.string.words_size, percent(spot.size), spot.size, 0.05f..1.5f, actions.onSettle) { size -> change("size") { it.put(now, spot.copy(size = size)) } }
    Level(R.string.layer_turn, "${spot.turn.roundToInt()}°", spot.turn, -180f..180f, actions.onSettle) { turn -> change("turn") { it.put(now, spot.copy(turn = straight(turn))) } }
    Level(R.string.layer_alpha, percent(spot.alpha), spot.alpha, 0f..1f, actions.onSettle) { alpha -> change("alpha") { it.put(now, spot.copy(alpha = alpha)) } }
    Moves(layer.keys, now - layer.atMs, spot, actions, layer.atMs) { keys -> change { if (keys.isEmpty()) it.copy(keys = keys, spot = spot) else it.copy(keys = keys) } }
    if (layer.kind != Layer.Kind.STICKER) {
        Heading(R.string.cutout_title)
        Chips(Cutout.entries, layer.cutout, { it.title }) { cutout -> change { it.copy(cutout = cutout) } }
        SwitchRow(R.string.person_title, R.string.person_about, layer.person, { on -> change { it.only(on) } }, sides = 0.dp)
        SwitchRow(R.string.screen_title, R.string.screen_about, layer.screen != null, { on -> if (on) actions.onScreen(index) else change { it.copy(screen = null) } }, sides = 0.dp)
        layer.screen?.let { screen ->
            Colors(R.string.screen_title, (listOf(screen.color) + listOf(Screen.GREEN, 0xFF1F5FD0.toInt(), -1, 0xFF000000.toInt())).distinct(), screen.color) { color -> change { it.copy(screen = screen.copy(color = color)) } }
            Level(R.string.screen_reach, percent(screen.reach), screen.reach, 0f..1f, actions.onSettle) { reach -> change("reach") { it.copy(screen = it.screen?.copy(reach = reach)) } }
            Level(R.string.screen_soft, percent(screen.soft), screen.soft, 0f..1f, actions.onSettle) { soft -> change("soft") { it.copy(screen = it.screen?.copy(soft = soft)) } }
        }
    }
    if (layer.kind == Layer.Kind.VIDEO) Level(R.string.layer_volume, percent(layer.volume), layer.volume, 0f..1f, actions.onSettle) { volume -> change("volume") { it.copy(volume = volume) } }
    if (layer.isHeard) CleanRow(layer.clean) { clean -> change { it.copy(clean = clean) } }
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
        if (layer.kind != Layer.Kind.STICKER) Tap(R.drawable.ic_crop, R.string.clip_crop) { actions.onCrop(index) }
        Tap(R.drawable.ic_timer, R.string.layer_whole, layer.kind != Layer.Kind.VIDEO && (layer.atMs > 0 || layer.endMs < project.lengthMs)) { change { it.lasting(0, project.lengthMs) } }
        Tap(R.drawable.ic_copy, R.string.clip_copy) {
            actions.onChange(null) { it.copy(layers = it.layers + layer.copy(spot = layer.spot.copy(y = (layer.spot.y + 0.12f).coerceAtMost(0.95f)))) }
            actions.onLayer(project.layers.size)
        }
        Tap(R.drawable.ic_layers, R.string.layer_front, index < project.layers.lastIndex) {
            actions.onChange(null) { it.copy(layers = it.layers.filterIndexed { at, _ -> at != index } + layer) }
            actions.onLayer(project.layers.lastIndex)
        }
        Tap(R.drawable.ic_trash, R.string.clip_delete) {
            actions.onLayer(null)
            actions.onChange(null) { it.copy(layers = it.layers.filterIndexed { at, _ -> at != index }) }
        }
    }
}

/**
 * Lets something move by itself: it is at one place at one moment and at another place later. [now] is counted from
 * when it came, at [startMs] of the project.
 */
@Composable
internal fun Moves(keys: List<Key>, now: Long, spot: Spot, actions: EditorScreenActions, startMs: Long, onChange: (List<Key>) -> Unit) {
    val here = keys.near(now)
    Heading(R.string.key_title)
    if (keys.isEmpty()) About(R.string.key_about)
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
        Tap(R.drawable.ic_key, if (here == null) R.string.key_add else R.string.key_remove) { onChange(if (here == null) keys.with(now, spot) else keys - here) }
        val before = keys.lastOrNull { it.ms < now - Key.NEAR_MS }
        val after = keys.firstOrNull { it.ms > now + Key.NEAR_MS }
        if (keys.isNotEmpty()) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Tap(R.drawable.ic_previous, R.string.key_before, before != null) { before?.let { actions.onSeek(startMs + it.ms) } }
                Tap(R.drawable.ic_next, R.string.key_after, after != null) { after?.let { actions.onSeek(startMs + it.ms) } }
            }
            Tap(R.drawable.ic_trash, R.string.key_clear) { onChange(emptyList()) }
        }
    }
}

/** From when to when something is there. Time runs from left to right in every language. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeRange(name: Int, fromMs: Long, toMs: Long, lengthMs: Long, onSettle: () -> Unit, least: Long = Clip.SHORTEST_MS, onChange: (Long, Long) -> Unit) {
    Column {
        Row {
            Text(stringResource(name), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text("\u2066${preciseText(fromMs)} – ${preciseText(toMs)}\u2069", style = MaterialTheme.typography.titleSmall)
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            RangeSlider(
                fromMs.toFloat().coerceIn(0f, lengthMs.toFloat())..toMs.toFloat().coerceIn(0f, lengthMs.toFloat()),
                { range ->
                    // The end that wasn't touched stays exactly where it is.
                    val moved = kotlin.math.abs(range.start - fromMs) > kotlin.math.abs(range.endInclusive - toMs)
                    if (moved) onChange(range.start.toLong().coerceIn(0, (toMs - least).coerceAtLeast(0)), toMs) else onChange(fromMs, range.endInclusive.toLong().coerceIn(minOf(fromMs + least, lengthMs), lengthMs))
                },
                Modifier.height(36.dp), valueRange = 0f..lengthMs.coerceAtLeast(1).toFloat(), onValueChangeFinished = onSettle,
            )
        }
    }
}
