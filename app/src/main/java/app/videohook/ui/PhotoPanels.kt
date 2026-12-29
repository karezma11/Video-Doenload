package app.videohook.ui

import androidx.compose.foundation.BorderStroke
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.videohook.R
import app.videohook.edit.Cutout
import app.videohook.edit.Frame
import app.videohook.edit.Layer
import app.videohook.edit.Words
import app.videohook.photo.Adjust
import app.videohook.photo.Aim
import app.videohook.photo.Area
import app.videohook.photo.Backdrop
import app.videohook.photo.Band
import app.videohook.photo.Beauty
import app.videohook.photo.Channel
import app.videohook.photo.Dial
import app.videohook.photo.Enlarger
import app.videohook.photo.Erasing
import app.videohook.photo.Filter
import app.videohook.photo.Hue
import app.videohook.photo.PhotoModel
import app.videohook.photo.PhotoState
import app.videohook.photo.PhotoTool
import app.videohook.photo.Pose
import app.videohook.photo.Recipe
import app.videohook.photo.Rim
import app.videohook.photo.Shot
import app.videohook.photo.Table
import app.videohook.photo.Worn
import kotlin.math.roundToInt

/** What the chosen tool offers. */
@Composable
internal fun PhotoPanel(
    state: PhotoState, recipes: List<Recipe>, tables: List<Table>, brush: Brush, onBrush: (Brush) -> Unit, ratio: Ratio, onRatio: (Ratio) -> Unit, actions: PhotoActions,
) {
    when (state.tool) {
        PhotoTool.FILTERS -> Filters(state, recipes, tables, actions)
        PhotoTool.ADJUST -> Adjusting(state, actions)
        PhotoTool.CROP -> ToolPage { Cropping(state, ratio, onRatio, actions) }
        PhotoTool.PARTS -> ToolPage { Parts(state, brush, onBrush, actions) }
        PhotoTool.ERASE -> ToolPage { Erase(state, brush, onBrush, actions) }
        PhotoTool.BACKDROP -> ToolPage { Behind(state, brush, onBrush, actions) }
        PhotoTool.FACE -> ToolPage { Faces(state, actions) }
        PhotoTool.WORDS -> ToolPage { PhotoWords(state, actions) }
        PhotoTool.STICKERS -> ToolPage { Stickers(state, actions) }
        PhotoTool.FRAME -> Frames(state, actions)
        PhotoTool.ENLARGE -> ToolPage { Enlarge(state, actions) }
    }
}

/** What the colors make of a photo, small. Only what [key] names can make another picture of it. */
@Composable
private fun Sample(key: Any?, load: suspend () -> Bitmap?) {
    val picture by produceState<ImageBitmap?>(null, key) { value = load()?.asImageBitmap() ?: value }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer)) {
        picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** What wears a filter, and what can be done with it. */
internal class Wearing(
    val adjust: Adjust, val worn: Worn,
    /** Another one needs other small pictures. */
    val key: Any?,
    val sample: suspend (Adjust, Worn) -> Bitmap?,
    val onWear: (topic: Any?, adjust: Adjust, worn: Worn) -> Unit,
    val onSettle: () -> Unit = {},
    val onKeep: ((name: String) -> Unit)? = null,
    val onBring: (() -> Unit)? = null,
    val onForgetRecipe: ((Recipe) -> Unit)? = null,
    val onForgetTable: ((Table) -> Unit)? = null,
)

private const val OWN = "OWN"

@Composable
private fun Filters(state: PhotoState, recipes: List<Recipe>, tables: List<Table>, actions: PhotoActions) {
    val shot = state.shot
    val plain = remember(shot.id, shot.base, shot.pose, shot.patches, shot.backdrop) { shot.copy(adjust = Adjust.PLAIN, touches = emptyList(), worn = Worn.NONE, frame = Frame.NONE, rim = Rim.NONE, stickers = emptyList(), words = emptyList()) }
    FilterChoice(
        Wearing(
            shot.adjust, shot.worn, plain, { adjust, worn -> actions.sample(plain.copy(adjust = adjust, worn = worn)) }, { topic, adjust, worn -> actions.onChange(topic) { it.copy(adjust = adjust, worn = worn) } },
            actions.onSettle, actions.onKeep, actions.onBring, actions.onForgetRecipe, actions.onForgetTable,
        ),
        recipes, tables,
    )
}

/** All filters, those of the person, and how strong the chosen one is. */
@Composable
internal fun FilterChoice(wearing: Wearing, recipes: List<Recipe>, tables: List<Table>) {
    val worn = wearing.worn
    var chosen by rememberSaveable { mutableStateOf(worn.filter?.group?.name ?: if (worn.table != null) OWN else Filter.Group.entries.first().name) }
    var naming by remember { mutableStateOf(false) }
    var forgetting by remember { mutableStateOf<(() -> Unit)?>(null) }
    val own = wearing.onKeep != null || wearing.onBring != null || recipes.isNotEmpty() || tables.isNotEmpty()
    Column(Modifier.fillMaxSize().padding(vertical = 10.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Filter.Group.entries.forEach { group -> Choice(stringResource(group.title), group.name == chosen) { chosen = group.name } }
            if (own) Choice(stringResource(R.string.filters_own), chosen == OWN) { chosen = OWN }
        }
        LazyRow(Modifier.weight(1f).padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (chosen == OWN) {
                if (wearing.onKeep != null) item(key = "keep") { SketchCard(stringResource(R.string.filters_keep), false, CARD, { naming = true }) { IconCard(R.drawable.ic_add) } }
                wearing.onBring?.let { bring -> item(key = "bring") { SketchCard(stringResource(R.string.filters_bring), false, CARD, bring) { IconCard(R.drawable.ic_folder) } } }
                items(recipes, key = { it.id }) { recipe ->
                    val forget = wearing.onForgetRecipe?.let { { forgetting = { it(recipe) } } }
                    SketchCard(recipe.name, wearing.adjust == recipe.adjust && worn == recipe.worn, CARD, { wearing.onWear(null, recipe.adjust, recipe.worn) }, forget) {
                        Sample(wearing.key to recipe.id) { wearing.sample(recipe.adjust, recipe.worn) }
                    }
                }
                items(tables, key = { it.id }) { table ->
                    val forget = wearing.onForgetTable?.let { { forgetting = { it(table) } } }
                    SketchCard(table.name, worn.table == table.id, CARD, { wearing.onWear(null, wearing.adjust, Worn(table = table.id)) }, forget) {
                        Sample(wearing.key to table.id) { wearing.sample(Adjust.PLAIN, Worn(table = table.id)) }
                    }
                }
            } else {
                item(key = "none") { SketchCard(stringResource(R.string.filters_none), worn.isNone, CARD, { wearing.onWear(null, wearing.adjust, Worn.NONE) }) { Sample(wearing.key to null) { wearing.sample(Adjust.PLAIN, Worn.NONE) } } }
                items(Filter.Group.valueOf(chosen).filters, key = { it.name }) { filter ->
                    SketchCard(stringResource(filter.title), worn.filter == filter, CARD, { wearing.onWear(null, wearing.adjust, Worn(filter)) }) {
                        Sample(wearing.key to filter) { wearing.sample(Adjust.PLAIN, Worn(filter)) }
                    }
                }
            }
        }
        if (!worn.isNone) {
            Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp)) {
                Level(R.string.filters_strength, percent(worn.strength), worn.strength, 0f..1f, wearing.onSettle) { strength -> wearing.onWear("strength", wearing.adjust, worn.copy(strength = strength)) }
            }
        }
    }
    if (naming) NameDialog(R.string.filters_keep, "", onDone = { wearing.onKeep?.invoke(it) }, onClose = { naming = false }, label = R.string.filters_keep_name)
    forgetting?.let { forget -> Deciding(R.string.filters_forget, R.string.clip_delete, onClose = { forgetting = null }, onYes = forget) }
}

private const val CARD = 0.86f

private enum class Section(val title: Int, val dials: List<Dial> = emptyList()) {
    LIGHT(R.string.adjust_light, listOf(Dial.EXPOSURE, Dial.CONTRAST, Dial.HIGHLIGHTS, Dial.SHADOWS, Dial.WHITES, Dial.BLACKS)),
    COLOR(R.string.adjust_color, listOf(Dial.WARMTH, Dial.TINT, Dial.SATURATION, Dial.VIBRANCE)),
    DETAIL(R.string.adjust_detail, listOf(Dial.CLARITY, Dial.SHARPNESS, Dial.DEHAZE, Dial.SMOOTH, Dial.BLUR)),
    EFFECTS(R.string.adjust_effects, listOf(Dial.BLOOM, Dial.HALATION, Dial.GRAIN, Dial.VIGNETTE, Dial.FADE, Dial.LEAK)),
    HUES(R.string.adjust_hues), CURVES(R.string.adjust_curves), GRADING(R.string.adjust_grading),
}

@Composable
private fun Adjusting(state: PhotoState, actions: PhotoActions) {
    var section by rememberSaveable { mutableStateOf(Section.LIGHT) }
    val adjust = state.shot.adjust
    fun change(topic: String?, change: (Adjust) -> Adjust) = actions.onChange(topic) { it.copy(adjust = change(it.adjust)) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Section.entries.forEach { entry -> Choice(stringResource(entry.title), entry == section) { section = entry } }
        }
        // A finger on the curve must not scroll it away.
        if (section == Section.CURVES) Curves(adjust, actions.onSettle, ::change) else ToolPage {
            if (section == Section.LIGHT || section == Section.COLOR) {
                Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Add(R.string.adjust_auto, R.drawable.ic_magic, actions.onImprove)
                    Add(R.string.adjust_revive, R.drawable.ic_history, actions.onRevive)
                }
            }
            when (section) {
                Section.HUES -> Hues(adjust, actions.onSettle, ::change)
                Section.GRADING -> Grading(adjust, actions.onSettle, ::change)
                else -> Dials(section.dials, adjust, actions.onSettle, ::change)
            }
            if (!adjust.isPlain) SmallButton(R.string.adjust_reset) { change(null) { Adjust.PLAIN } }
        }
    }
}

@Composable
private fun Dials(dials: List<Dial>, adjust: Adjust, onSettle: () -> Unit, onChange: (topic: String?, change: (Adjust) -> Adjust) -> Unit) {
    dials.forEach { dial ->
        val value = adjust[dial]
        Level(dial.title, if (dial.onlyMore) percent(value) else signed(value), value, dial.range, onSettle) { new -> onChange(dial.name) { it.with(dial, if (dial.onlyMore) new else middle(new)) } }
        if (dial == Dial.LEAK && value > 0) SmallButton(R.string.leak_other) { onChange(null) { it.copy(leak = it.leak + 1) } }
    }
}

@Composable
private fun Hues(adjust: Adjust, onSettle: () -> Unit, onChange: (topic: String?, change: (Adjust) -> Adjust) -> Unit) {
    var hue by rememberSaveable { mutableStateOf(Hue.RED) }
    val band = adjust.bands[hue] ?: Band.NONE
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Hue.entries.forEach { entry -> Dot(Color.hsv(entry.middle, 0.7f, 0.9f), stringResource(entry.title), entry == hue) { hue = entry } }
    }
    fun change(topic: String, change: (Band) -> Band) = onChange("$topic $hue") { it.with(hue, change(it.bands[hue] ?: Band.NONE)) }
    Level(R.string.band_hue, signed(band.hue), band.hue, -1f..1f, onSettle) { value -> change("hue") { it.copy(hue = middle(value)) } }
    Level(R.string.band_saturation, signed(band.saturation), band.saturation, -1f..1f, onSettle) { value -> change("saturation") { it.copy(saturation = middle(value)) } }
    Level(R.string.band_light, signed(band.light), band.light, -1f..1f, onSettle) { value -> change("light") { it.copy(light = middle(value)) } }
}

@Composable
private fun Dot(color: Color, name: String, chosen: Boolean, onClick: () -> Unit) {
    val edge = if (chosen) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.RadioButton, onClick = onClick).padding(if (chosen) 0.dp else 4.dp).border(if (chosen) 3.dp else 1.dp, edge, CircleShape)
            .padding(if (chosen) 5.dp else 1.dp).background(color, CircleShape)
            .semantics {
                contentDescription = name
                selected = chosen
            },
    )
}

@Composable
private fun Curves(adjust: Adjust, onSettle: () -> Unit, onChange: (topic: String?, change: (Adjust) -> Adjust) -> Unit) {
    var channel by rememberSaveable { mutableStateOf(Channel.ALL) }
    val curve = adjust.curves[channel] ?: Adjust.STRAIGHT
    Row(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Channel.entries.forEach { entry -> Dot(entry.color ?: MaterialTheme.colorScheme.onSurface, stringResource(entry.title), entry == channel) { channel = entry } }
        }
        Column(Modifier.weight(1f)) {
            CurveField(curve, channel, stringResource(R.string.adjust_curves), onSettle, Modifier.fillMaxWidth().weight(1f)) { new -> onChange("curve $channel") { it.with(channel, new) } }
            if (curve == Adjust.STRAIGHT) Box(Modifier.padding(top = 6.dp)) { About(R.string.curve_about) } else SmallButton(R.string.adjust_reset) { onChange(null) { it.with(channel, Adjust.STRAIGHT) } }
        }
    }
}

@Composable
private fun Grading(adjust: Adjust, onSettle: () -> Unit, onChange: (topic: String?, change: (Adjust) -> Adjust) -> Unit) {
    listOf(Dial.SHADE to Dial.SHADE_HUE, Dial.GLOW to Dial.GLOW_HUE).forEach { (much, hue) ->
        Heading(much.title)
        Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val name = stringResource(much.title)
            repeat(HUES) { at ->
                val part = at.toFloat() / HUES
                val picked = adjust[much] > 0 && (adjust[hue] * HUES).roundToInt() % HUES == at
                // A color that can't be seen would look as if nothing had happened.
                Dot(Color.hsv(part * 360, 0.75f, 0.9f), "$name ${at + 1}", picked) { onChange(null) { it.with(hue, part).with(much, it[much].takeIf { old -> old > 0 } ?: 0.35f) } }
            }
        }
        Level(R.string.dial_amount, percent(adjust[much]), adjust[much], 0f..1f, onSettle) { value -> onChange(much.name) { it.with(much, value) } }
    }
}

private const val HUES = 12

/** Which shape the frame around a photo keeps. */
enum class Ratio(val title: Int, val value: Float?) {
    FREE(R.string.crop_free, null), ORIGINAL(R.string.crop_original, null), SQUARE(R.string.shape_square, 1f), TALL(R.string.shape_tall, 9 / 16f), PORTRAIT(R.string.shape_portrait, 4 / 5f),
    WIDE(R.string.shape_wide, 16 / 9f), P34(0, 3 / 4f), P43(0, 4 / 3f), P23(0, 2 / 3f), P32(0, 3 / 2f);

    /** Null where the frame is free. */
    fun of(shot: Shot): Float? = if (this == ORIGINAL) shot.pose.own(shot) else value
}

private val PLAIN_RATIOS = mapOf(Ratio.P34 to "3:4", Ratio.P43 to "4:3", Ratio.P23 to "2:3", Ratio.P32 to "3:2")

@Composable
private fun Cropping(state: PhotoState, ratio: Ratio, onRatio: (Ratio) -> Unit, actions: PhotoActions) {
    val pose = state.shot.pose
    fun change(topic: String?, change: (Pose) -> Pose) = actions.onChange(topic) { it.copy(pose = change(it.pose)) }
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Ratio.entries.forEach { entry ->
            Choice(PLAIN_RATIOS[entry]?.let { "\u2066$it\u2069" } ?: stringResource(entry.title), entry == ratio) {
                onRatio(entry)
                entry.of(state.shot)?.let { wanted -> change(null) { it.copy(crop = it.crop.shaped(wanted, it.own(state.shot))) } }
            }
        }
    }
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
        Tap(R.drawable.ic_turn, R.string.crop_turn) {
            // What was tall is wide now.
            onRatio(Ratio.FREE)
            change(null) { it.turned() }
        }
        Tap(R.drawable.ic_mirror, R.string.crop_mirror) { change(null) { it.flipped() } }
        Tap(R.drawable.ic_undo, R.string.crop_reset, pose != Pose.PLAIN) {
            onRatio(Ratio.FREE)
            change(null) { Pose.PLAIN }
        }
    }
    Level(R.string.crop_lean, "${(pose.lean * 10).roundToInt() / 10f}°", pose.lean, -45f..45f, actions.onSettle) { lean -> change("lean") { it.copy(lean = if (lean in -0.7f..0.7f) 0f else lean) } }
    Level(R.string.crop_upright, signed(pose.upright), pose.upright, -1f..1f, actions.onSettle) { value -> change("upright") { it.copy(upright = middle(value)) } }
    Level(R.string.crop_across, signed(pose.across), pose.across, -1f..1f, actions.onSettle) { value -> change("across") { it.copy(across = middle(value)) } }
}

@Composable
private fun Brushes(brush: Brush, onBrush: (Brush) -> Unit, both: Boolean = true) {
    if (both) Chips(listOf(false, true), brush.erase, { if (it) R.string.brush_erase else R.string.brush_add }) { onBrush(brush.copy(erase = it)) }
    Level(R.string.brush_size, percent(brush.size), brush.size, 0.01f..0.3f, {}) { onBrush(brush.copy(size = it)) }
}

private val PART_DIALS = listOf(
    Dial.EXPOSURE, Dial.CONTRAST, Dial.HIGHLIGHTS, Dial.SHADOWS, Dial.WARMTH, Dial.TINT, Dial.SATURATION, Dial.CLARITY, Dial.SHARPNESS, Dial.DEHAZE, Dial.SMOOTH, Dial.BLUR,
)

@Composable
private fun Parts(state: PhotoState, brush: Brush, onBrush: (Brush) -> Unit, actions: PhotoActions) {
    val touches = state.shot.touches
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        touches.forEachIndexed { index, touch -> Choice("${stringResource(touch.area.kind.title)} \u2066${index + 1}\u2069", index == state.part) { actions.onPart(if (index == state.part) null else index) } }
        Area.Kind.entries.forEach { kind ->
            Add(kind.title) {
                when (kind) {
                    Area.Kind.FOUND -> actions.onAddPeople()
                    Area.Kind.SLOPE -> actions.onAddPart(Area(kind, y = 0.35f, high = 0.25f))
                    else -> actions.onAddPart(Area(kind))
                }
            }
        }
    }
    val index = state.part
    val touch = index?.let(touches::getOrNull) ?: return About(R.string.part_about)
    fun change(topic: String?, change: (Area) -> Area) = actions.onChange(topic?.let { "$it $index" }) { shot -> shot.copy(touches = shot.touches.mapIndexed { at, old -> if (at == index) old.copy(area = change(old.area)) else old }) }
    val painted = touch.area.kind == Area.Kind.BRUSH || touch.area.kind == Area.Kind.FOUND
    About(if (painted) R.string.part_paint_about else R.string.part_move_about)
    if (painted) Brushes(brush, onBrush)
    if (touch.area.kind == Area.Kind.CIRCLE || touch.area.kind == Area.Kind.BAND) {
        Level(R.string.part_soft, percent(touch.area.soft), touch.area.soft, 0f..1f, actions.onSettle) { soft -> change("soft") { it.copy(soft = soft) } }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Choice(stringResource(R.string.part_invert), touch.area.inverted) { change(null) { it.copy(inverted = !it.inverted) } }
        SmallButton(R.string.clip_delete) {
            actions.onPart(null)
            actions.onChange(null) { shot -> shot.copy(touches = shot.touches.filterIndexed { at, _ -> at != index }) }
        }
    }
    Dials(PART_DIALS, touch.adjust, actions.onSettle) { topic, new -> actions.onChange(topic?.let { "$it $index" }) { shot -> shot.copy(touches = shot.touches.mapIndexed { at, old -> if (at == index) old.copy(adjust = new(old.adjust)) else old }) } }
}

@Composable
private fun Erase(state: PhotoState, brush: Brush, onBrush: (Brush) -> Unit, actions: PhotoActions) {
    Chips(Erasing.entries, state.erasing, { it.title }) { mode ->
        if (mode == Erasing.SPOTS) onBrush(brush.copy(size = 0.025f, erase = false)) else if (state.erasing == Erasing.SPOTS) onBrush(Brush())
        actions.onErasing(mode)
    }
    About(state.erasing.about)
    val letters = state.letters.orEmpty()
    when (state.erasing) {
        Erasing.BRUSH -> {
            // Before the brush, or it would be below the end of the panel.
            Gone(state, actions)
            return Brushes(brush, onBrush, both = state.chosen != null)
        }

        Erasing.SPOTS -> Brushes(brush, onBrush, both = false)
        Erasing.LETTERS -> if (state.letters == null) {
            Add(R.string.erase_letters, R.drawable.ic_search, actions.onLetters)
        } else if (letters.isNotEmpty()) {
            Choice(stringResource(R.string.erase_all_letters), state.picked.size == letters.size) { actions.onPickAll() }
        }

        Erasing.TOUCH -> Unit
    }
    if (state.erasing != Erasing.SPOTS) Gone(state, actions)
}

/** Lets what was chosen go away, or stay after all. */
@Composable
private fun Gone(state: PhotoState, actions: PhotoActions) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    val any = state.chosen != null || state.picked.isNotEmpty()
    Strong(R.string.erase_do, any, actions.onErase)
    if (any) SmallButton(R.string.erase_clear, actions.onClearChosen)
}

/** What the tool is there for. */
@Composable
internal fun Strong(text: Int, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, enabled = enabled, shape = RoundedCornerShape(14.dp)) { Text(stringResource(text), style = MaterialTheme.typography.titleSmall) }
}

@Composable
private fun Behind(state: PhotoState, brush: Brush, onBrush: (Brush) -> Unit, actions: PhotoActions) {
    val backdrop = state.shot.backdrop
    if (state.aim != Aim.LOOK) {
        Chips(listOf(Aim.TOUCH, Aim.BRUSH), state.aim, { if (it == Aim.TOUCH) R.string.erase_touch else R.string.erase_brush }, onPick = actions.onAim)
        About(if (state.aim == Aim.TOUCH) R.string.back_touch_about else R.string.back_brush_about)
        if (state.aim == Aim.BRUSH) Brushes(brush, onBrush)
        return Strong(R.string.back_done) {
            actions.onChange(null) { shot -> if (shot.backdrop?.kind == Backdrop.Kind.OWN) shot.copy(backdrop = shot.backdrop.copy(kind = Backdrop.Kind.BLUR)) else shot }
            actions.onAim(Aim.LOOK)
        }
    }
    if (backdrop == null) {
        About(R.string.back_about)
        return Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Add(R.string.back_people, R.drawable.ic_person, actions.onPeople)
            Add(R.string.back_touch, R.drawable.ic_select_all) { actions.onAim(Aim.TOUCH) }
        }
    }
    fun change(topic: String?, change: (Backdrop) -> Backdrop) = actions.onChange(topic) { it.copy(backdrop = it.backdrop?.let(change)) }
    Chips(listOf(Backdrop.Kind.BLUR, Backdrop.Kind.CLEAR, Backdrop.Kind.COLOR, Backdrop.Kind.GRADIENT, Backdrop.Kind.PICTURE, Backdrop.Kind.OWN), backdrop.kind, { it.title }) { kind ->
        if (kind == Backdrop.Kind.PICTURE && backdrop.file == null) actions.onBackdropPicture() else change(null) {
            // White turning into white is no gradient.
            if (kind == Backdrop.Kind.GRADIENT && it.second == it.color) it.copy(kind = kind, color = 0xFF7FD6F0.toInt(), second = 0xFFF3B9C9.toInt()) else it.copy(kind = kind)
        }
    }
    when (backdrop.kind) {
        Backdrop.Kind.BLUR -> Level(R.string.back_blur_value, percent(backdrop.blur), backdrop.blur, 0.03f..1f, actions.onSettle) { blur -> change("blur") { it.copy(blur = blur) } }
        Backdrop.Kind.COLOR -> Colors(R.string.back_color, INKS + TINTS, backdrop.color) { color -> change(null) { it.copy(color = color) } }
        Backdrop.Kind.GRADIENT -> {
            Colors(R.string.back_color, INKS + TINTS, backdrop.color) { color -> change(null) { it.copy(color = color) } }
            Colors(R.string.back_second, INKS + TINTS, backdrop.second) { color -> change(null) { it.copy(second = color) } }
        }

        Backdrop.Kind.PICTURE -> SmallButton(R.string.back_other, actions.onBackdropPicture)
        Backdrop.Kind.OWN, Backdrop.Kind.CLEAR -> Unit
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallButton(R.string.back_edges) { actions.onAim(Aim.BRUSH) }
        SmallButton(R.string.back_again) { actions.onChange(null) { it.copy(backdrop = null) } }
    }
}

@Composable
private fun Faces(state: PhotoState, actions: PhotoActions) {
    val beauty = state.shot.beauty
    if (beauty.skin == null) {
        About(R.string.face_about)
        return Row { Add(R.string.face_find, R.drawable.ic_search, actions.onFaces) }
    }
    fun change(topic: String, change: (Beauty) -> Beauty) = actions.onChange(topic) { it.copy(beauty = change(it.beauty)) }
    Level(R.string.face_smooth, percent(beauty.smooth), beauty.smooth, 0f..1f, actions.onSettle) { value -> change("smooth") { it.copy(smooth = value) } }
    Level(R.string.face_glow, percent(beauty.glow), beauty.glow, 0f..1f, actions.onSettle) { value -> change("glow") { it.copy(glow = value) } }
    if (beauty.teeth != null) Level(R.string.face_white, percent(beauty.white), beauty.white, 0f..1f, actions.onSettle) { value -> change("white") { it.copy(white = value) } }
    if (beauty.eyes != null) Level(R.string.face_calm, percent(beauty.calm), beauty.calm, 0f..1f, actions.onSettle) { value -> change("calm") { it.copy(calm = value) } }
}

@Composable
private fun PhotoWords(state: PhotoState, actions: PhotoActions) {
    val all = state.shot.words
    val sample = stringResource(R.string.words_new)
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Add(R.string.words_add) { actions.onAddWords(Words(sample, y = 0.78f)) }
        all.forEachIndexed { index, words -> Choice(words.text.replace('\n', ' ').trim().take(22).ifEmpty { "…" }, index == state.words) { actions.onWords(index) } }
    }
    val index = state.words
    val words = index?.let(all::getOrNull) ?: return About(R.string.words_empty)
    fun change(topic: String? = null, change: (Words) -> Words) = actions.onChange(topic?.let { "$it $index" }) { shot -> shot.copy(words = shot.words.mapIndexed { at, old -> if (at == index) change(old) else old }) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        // Kept here while it is written, since what comes back is a moment late.
        var text by remember(index, state.canRedo) { mutableStateOf(words.text) }
        LaunchedEffect(words.text) { if (words.text != text) text = words.text }
        OutlinedTextField(
            text, { text = it.take(400); change("text") { words -> words.copy(text = text) } }, Modifier.weight(1f), label = { Text(stringResource(R.string.words_text)) },
            maxLines = 4, shape = RoundedCornerShape(12.dp), textStyle = MaterialTheme.typography.bodyMedium.anyScript(), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Action(R.drawable.ic_trash, R.string.clip_delete) {
            actions.onWords(null)
            actions.onChange(null) { shot -> shot.copy(words = shot.words.filterIndexed { at, _ -> at != index }) }
        }
    }
    Lettering(words, actions.onSettle, ::change)
    Level(R.string.layer_turn, "${words.turn.roundToInt()}°", words.turn, -180f..180f, actions.onSettle) { turn -> change("turn") { it.copy(turn = straight(turn)) } }
}

@Composable
private fun Stickers(state: PhotoState, actions: PhotoActions) {
    val all = state.shot.stickers
    Row(Modifier.bleed(16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Add(R.string.stickers_add, onClick = actions.onAddSticker)
        Add(R.string.stickers_picture, onClick = actions.onAddPicture)
        all.forEachIndexed { index, layer -> Choice(if (layer.kind == Layer.Kind.STICKER) layer.address else "${stringResource(R.string.stickers_picture)} \u2066${index + 1}\u2069", index == state.sticker) { actions.onSticker(index) } }
    }
    val index = state.sticker
    val layer = index?.let(all::getOrNull) ?: return About(R.string.stickers_empty)
    fun change(topic: String? = null, change: (Layer) -> Layer) = actions.onChange(topic?.let { "$it $index" }) { shot -> shot.copy(stickers = shot.stickers.mapIndexed { at, old -> if (at == index) change(old) else old }) }
    val spot = layer.spot
    if (layer.kind == Layer.Kind.PHOTO) Chips(Cutout.entries, layer.cutout, { it.title }) { cutout -> change { it.copy(cutout = cutout) } }
    Level(R.string.words_size, percent(spot.size), spot.size.coerceAtMost(1.5f), 0.04f..1.5f, actions.onSettle) { size -> change("size") { it.copy(spot = it.spot.copy(size = size)) } }
    Level(R.string.layer_turn, "${spot.turn.roundToInt()}°", spot.turn, -180f..180f, actions.onSettle) { turn -> change("turn") { it.copy(spot = it.spot.copy(turn = straight(turn))) } }
    Level(R.string.sticker_alpha, percent(spot.alpha), spot.alpha, 0.1f..1f, actions.onSettle) { alpha -> change("alpha") { it.copy(spot = it.spot.copy(alpha = alpha)) } }
    SmallButton(R.string.clip_delete) {
        actions.onSticker(null)
        actions.onChange(null) { shot -> shot.copy(stickers = shot.stickers.filterIndexed { at, _ -> at != index }) }
    }
}

/** They need the shape of a video on a phone, and would hide most of a photo. */
private val FRAMES = Frame.entries - Frame.STORY

@Composable
private fun Frames(state: PhotoState, actions: PhotoActions) {
    val shot = state.shot
    var rim by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp)) { Chips(listOf(false, true), rim, { if (it) R.string.frame_rim else R.string.frame_frames }) { rim = it } }
        if (rim) {
            fun change(topic: String?, change: (Rim) -> Rim) = actions.onChange(topic) { it.copy(rim = change(it.rim)) }
            return@Column ToolPage {
                Level(R.string.rim_width, percent(shot.rim.width), shot.rim.width, 0f..0.25f, actions.onSettle) { width -> change("rim") { it.copy(width = if (width < 0.004f) 0f else width) } }
                Level(R.string.rim_round, percent(shot.rim.round * 2), shot.rim.round, 0f..0.5f, actions.onSettle) { round -> change("round") { it.copy(round = if (round < 0.008f) 0f else round) } }
                Colors(R.string.rim_color, INKS + TINTS, shot.rim.color) { color -> change(null) { it.copy(color = color, width = it.width.takeIf { width -> width > 0 } ?: 0.05f) } }
            }
        }
        LazyRow(Modifier.weight(1f).padding(vertical = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(FRAMES, key = { it.name }) { frame ->
                SketchCard(stringResource(frame.title), frame == shot.frame, CARD, { actions.onChange(null) { it.copy(frame = frame) } }) {
                    val framed = shot.copy(touches = emptyList(), rim = Rim.NONE, stickers = emptyList(), words = emptyList(), frame = frame)
                    Sample(framed) { actions.sample(framed) }
                }
            }
        }
        if (shot.frame.tint != 0) Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) { Colors(R.string.tint_title, listOf(0) + INKS + TINTS, shot.tint, shot.frame.tint) { tint -> actions.onChange(null) { it.copy(tint = tint) } } }
    }
}

@Composable
private fun Enlarge(state: PhotoState, actions: PhotoActions) {
    val shot = state.shot
    About(R.string.enlarge_about)
    fun text(times: Int) = "\u2066${shot.width * times} × ${shot.height * times}\u2069"
    if (!PhotoModel.canEnlarge(shot)) {
        Text(facts(stringResource(R.string.enlarge_no), text(1)), style = MaterialTheme.typography.bodyMedium)
        return
    }
    Text(stringResource(R.string.enlarge_from, text(1), text(Enlarger.TIMES)), style = MaterialTheme.typography.titleSmall)
    About(R.string.enlarge_time)
    Row { Strong(R.string.enlarge_do, onClick = actions.onEnlarge) }
}
