package app.videohook.ui

import android.util.Log
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import app.videohook.R
import app.videohook.data.Thumbs
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pictures from sites and from the app's own files, kept while there is room. */
private object Pictures {
    private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.asAndroidBitmap().byteCount
    }

    fun cached(source: String?): ImageBitmap? = source?.let(cache::get)

    suspend fun load(source: String): ImageBitmap? = withContext(Dispatchers.IO) {
        try {
            val bytes = if (source.startsWith("http")) Thumbs.download(source) else File(source.toUri().path!!).readBytes()
            Thumbs.decode(bytes)?.asImageBitmap()?.also { cache.put(source, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Pictures", "No picture from $source", e)
            null
        }
    }
}

/** Shows [source], or a quiet [icon] while there is nothing to show. */
@Composable
fun Picture(
    source: String?,
    modifier: Modifier = Modifier,
    icon: Int = R.drawable.ic_library,
    crop: Boolean = true,
    overlay: @Composable BoxScope.() -> Unit = {},
) = key(source) {
    val image by produceState(Pictures.cached(source)) {
        if (value == null && source != null) value = Pictures.load(source)
    }
    Box(modifier.background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
        val shown = image
        if (shown != null) {
            Image(shown, null, Modifier.fillMaxSize(), contentScale = if (crop) ContentScale.Crop else ContentScale.Fit)
        } else {
            Icon(painterResource(icon), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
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

/** Several facts in one line. The marks around each keep Arabic and Latin ones from trading places. */
fun facts(vararg parts: String?): String = parts.filterNotNull().joinToString(" · ") { "\u2068$it\u2069" }

/** Keeps lines readable on tablets and in landscape. */
fun Modifier.column() = widthIn(max = 640.dp).fillMaxWidth()
