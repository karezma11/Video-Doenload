package app.videohook.ui

import android.content.Context
import android.util.Log
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import app.videohook.R
import app.videohook.data.PhonePhotos
import app.videohook.data.PhoneVideos
import app.videohook.data.SongCovers
import app.videohook.data.Thumbs
import app.videohook.data.Web
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Pictures from sites and from the app's own files, kept while there is room. */
internal object Pictures {
    private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.asAndroidBitmap().byteCount
    }

    /** Many songs have no cover, and asking again takes as long as the first time. */
    private val without: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** More at once would hold up the ones that are on the screen by now. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val covers = Dispatchers.IO.limitedParallelism(4)

    // Only the covers of songs come in two sizes.
    private fun name(source: String, large: Boolean) = if (large && isCover(source)) "$source large" else source

    private fun isCover(source: String) = source.startsWith("content:")

    /** The song has another cover now. */
    fun forget(source: String) {
        without -= source
        cache.remove(name(source, large = true))
        cache.remove(name(source, large = false))
    }

    fun cached(source: String?, large: Boolean): ImageBitmap? = source?.let { cache.get(name(it, large)) }

    suspend fun load(context: Context, source: String, large: Boolean): ImageBitmap? = withContext(if (isCover(source)) covers else Dispatchers.IO) {
        if (source in without) return@withContext null
        ensureActive()
        try {
            val image = when {
                isCover(source) -> SongCovers.load(context, source, if (large) 640 else if (PhoneVideos.isVideo(source) || PhonePhotos.isPhoto(source)) 320 else 168)
                source.startsWith("http") -> Thumbs.decode(Web.read(source))
                else -> Thumbs.decode(File(source.toUri().path!!).readBytes())
            }
            image?.asImageBitmap()?.also { cache.put(name(source, large), it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isCover(source)) {
                without += source
                return@withContext null
            }
            Log.w("Pictures", "No picture from $source", e)
            null
        }
    }
}

/** Shows [source], or a quiet [icon] while there is nothing to show. [large] is for the covers of songs. */
@Composable
fun Picture(
    source: String?,
    modifier: Modifier = Modifier,
    icon: Int = R.drawable.ic_library,
    crop: Boolean = true,
    large: Boolean = false,
    iconSize: Dp = 24.dp,
    overlay: @Composable BoxScope.() -> Unit = {},
) = key(source) {
    val context = LocalContext.current
    val image by produceState(Pictures.cached(source, large)) {
        if (value == null && source != null) value = Pictures.load(context, source, large)
    }
    Box(modifier.background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
        val shown = image
        if (shown != null) {
            Image(shown, null, Modifier.fillMaxSize(), contentScale = if (crop) ContentScale.Crop else ContentScale.Fit)
        } else {
            Icon(painterResource(icon), null, Modifier.size(iconSize), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        overlay()
    }
}

/** The length of a video, in the corner of its picture. */
@Composable
fun BoxScope.Badge(text: String) {
    Text(
        text,
        color = Color.White,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(5.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xCC10181B))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
fun Action(icon: Int, label: Int, modifier: Modifier = Modifier, enabled: Boolean = true, tint: Color = LocalContentColor.current, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        Icon(painterResource(icon), stringResource(label), tint = if (enabled) tint else tint.copy(alpha = 0.35f))
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.fillMaxWidth().semantics { heading() },
    )
}

/**
 * For titles, which can be in any language: the words run their own way, but the lines
 * still start on the side where the page starts.
 */
@Composable
fun TextStyle.anyScript(): TextStyle = copy(
    textDirection = TextDirection.Content,
    textAlign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) TextAlign.Right else TextAlign.Left,
)

/**
 * Several facts in one line. The marks around each keep Arabic and Latin ones from trading places. The marks at the start hold nothing:
 * without them, Android puts the number of "4 songs" in Arabic on the wrong side when something Latin comes first.
 */
fun facts(vararg parts: String?): String {
    val shown = parts.filterNotNull().filter { it.isNotBlank() }
    return shown.joinToString(" · ", if (shown.size > 1) "\u2067\u200F\u2069" else "") {
        // One that already has a direction stays as it is. Within another pair of marks, Android turns around what comes next.
        if (it.startsWith('\u2066')) it else "\u2068$it\u2069"
    }
}

/** Keeps lines readable on tablets and in landscape. */
fun Modifier.column() = widthIn(max = 640.dp).fillMaxWidth()

/** Lets a row that runs sideways reach the edges of the screen, past the [margin] of the page. */
fun Modifier.bleed(margin: Dp = 20.dp) = layout { measurable, constraints ->
    val extra = margin.roundToPx() * 2
    // All of the width, or a page would put a row with little in it into its middle.
    val content = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(content.width - extra, content.height) { content.place(-extra / 2, 0) }
}

/** Whether the pages are what the person sees, and not under the player. */
val LocalInFront = compositionLocalOf { true }

/** With [words], the title gives way to a search field. */
@Composable
fun PageTitle(title: String, searchLabel: Int, words: String?, onWords: (String?) -> Unit, more: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.column().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        BackHandler(words != null && LocalInFront.current) { onWords(null) }
        if (words == null) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            more()
            Action(R.drawable.ic_search, searchLabel) { onWords("") }
        } else {
            val label = stringResource(searchLabel)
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
fun Tabs(names: List<Int>, selected: Int, onTab: (Int) -> Unit) {
    BoxWithConstraints(Modifier.column()) {
        // They share the width evenly, and only scroll where the letters are too large for that.
        SecondaryScrollableTabRow(
            selectedTabIndex = selected,
            containerColor = Color.Transparent,
            edgePadding = 0.dp,
            minTabWidth = maxWidth / names.size,
            divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) },
        ) {
            names.forEachIndexed { index, name ->
                Tab(
                    selected = index == selected,
                    onClick = { onTab(index) },
                    selectedContentColor = MaterialTheme.colorScheme.onSurface,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ) {
                    Box(Modifier.height(48.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(name), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Something to turn on and off, with a few words about it. */
@Composable
fun SwitchRow(name: Int, about: Int?, on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, sides: Dp = 16.dp) {
    Row(
        modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 54.dp).padding(horizontal = sides, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(name), style = MaterialTheme.typography.bodyMedium)
            about?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Switch(on, onCheckedChange = null)
    }
}

/** A few quiet words where a list would be. */
@Composable
fun EmptyText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.column().padding(horizontal = 20.dp, vertical = 56.dp),
    )
}

/** Places something from the left edge in every language. [place] gets the size of the space and of the thing itself. */
fun Modifier.physicalOffset(place: (width: Int, height: Int, ownWidth: Int, ownHeight: Int) -> Pair<Int, Int>) = layout { measurable, constraints ->
    val thing = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(constraints.maxWidth, constraints.maxHeight) {
        val (x, y) = place(constraints.maxWidth, constraints.maxHeight, thing.width, thing.height)
        thing.place(x, y)
    }
}
