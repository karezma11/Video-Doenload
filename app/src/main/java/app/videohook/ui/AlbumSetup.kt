package app.videohook.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.album.AlbumKind
import app.videohook.album.AlbumState
import app.videohook.album.Paper
import app.videohook.album.Print
import app.videohook.album.Theme
import app.videohook.data.monthText
import java.util.Locale

/** When [prints] were taken, such as "March 2025" or "March 2025 – June 2025". */
internal fun datesOf(prints: List<Print>, locale: Locale): String {
    val known = prints.map(Print::takenAt).filter { it > 0 }.ifEmpty { return "" }
    val (first, last) = monthText(known.min() / 1000, locale) to monthText(known.max() / 1000, locale)
    return if (first == last) first else "$first – $last"
}

/** Asks what a new album is about while its photos are copied. */
@Composable
internal fun AlbumSetup(state: AlbumState, actions: AlbumActions) {
    var kind by rememberSaveable { mutableStateOf(AlbumKind.FAMILY) }
    var paper by rememberSaveable { mutableStateOf(Paper.A4) }
    // Without words of the person's own there are some that suit the kind and the photos.
    var title by rememberSaveable { mutableStateOf<String?>(null) }
    var subtitle by rememberSaveable { mutableStateOf<String?>(null) }
    val locale = LocalConfiguration.current.locales[0]
    val greeting = stringResource(kind.greeting)
    val dates = if (state.bringing) "" else datesOf(state.prints, locale)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Action(R.drawable.ic_close, R.string.back, onClick = actions.onBack)
                Text(stringResource(R.string.album_setup), Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.titleMedium)
            }
            LazyVerticalGrid(
                GridCells.Adaptive(100.dp), Modifier.weight(1f).widthIn(max = 640.dp), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                whole("kind") { SectionTitle(stringResource(R.string.album_kind)) }
                items(AlbumKind.entries, key = { it.name }) { option -> KindCard(option, option == kind, state.prints.firstOrNull(), actions) { kind = option } }
                whole("words") {
                    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Line(R.string.album_title, title ?: greeting, "title", 60) { title = it }
                        Line(R.string.album_subtitle, subtitle ?: dates, "subtitle", 90) { subtitle = it }
                        SectionTitle(stringResource(R.string.album_paper))
                        Chips(Paper.entries, paper, { it.label }, wrapped = true) { paper = it }
                        if (!paper.isPrinted) About(R.string.paper_screen)
                    }
                }
            }
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.bringing) {
                    Text(stringResource(R.string.album_bringing, "\u2066${state.prints.size}\u2069", "\u2066${state.expected}\u2069"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LineProgress(state.prints.size.toFloat() / state.expected.coerceAtLeast(1), Modifier.fillMaxWidth())
                }
                Button(
                    onClick = { actions.onMake(kind, paper, title ?: greeting, subtitle ?: dates) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !state.bringing && state.prints.isNotEmpty(), shape = RoundedCornerShape(14.dp),
                ) { Text(stringResource(R.string.album_make), style = MaterialTheme.typography.titleSmall) }
            }
        }
    }
}

@Composable
private fun KindCard(kind: AlbumKind, chosen: Boolean, first: Print?, actions: AlbumActions, onClick: () -> Unit) {
    val greeting = stringResource(kind.greeting)
    val picture by produceState<ImageBitmap?>(null, kind, first?.file) { value = actions.cover(kind, Paper.A4, greeting, "")?.asImageBitmap() ?: value }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = chosen }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(Paper.A4.ratio).clip(RoundedCornerShape(10.dp)).background(Color(Theme.of(kind).cover))
                .border(if (chosen) 3.dp else 1.dp, if (chosen) colors.tertiary else colors.outlineVariant, RoundedCornerShape(10.dp)),
        ) { picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
        Text(
            stringResource(kind.label), Modifier.fillMaxWidth().padding(vertical = 6.dp), style = MaterialTheme.typography.labelLarge, color = if (chosen) colors.onBackground else colors.onSurfaceVariant,
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
