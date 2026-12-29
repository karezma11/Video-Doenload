package app.videohook.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.player.NowPlaying

enum class Page(val icon: Int, val title: Int) {
    HOME(R.drawable.ic_home, R.string.page_home),
    MUSIC(R.drawable.ic_note, R.string.page_music),
    VIDEOS(R.drawable.ic_video, R.string.page_videos),
    EDITOR(R.drawable.ic_editor, R.string.page_editor),
    DOWNLOADS(R.drawable.ic_download, R.string.page_downloads),

    /** Opened from the first page, since nobody needs it every day. */
    SETTINGS(R.drawable.ic_settings, R.string.page_settings);

    /** The one whose button shows where the person is. */
    val home: Page get() = if (this == SETTINGS) HOME else this
}

/** The pages, with what is playing and the page buttons under them. */
@Composable
fun Pages(
    page: Page,
    onPage: (Page) -> Unit,
    now: () -> NowPlaying?,
    player: PlayerActions,
    content: @Composable (Page, PaddingValues) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            Column {
                Playing(now, player)
                NavigationBar(containerColor = colors.background, tonalElevation = 0.dp) {
                    Page.entries.filter { it.home == it }.forEach { entry ->
                        NavigationBarItem(
                            selected = entry == page.home,
                            onClick = { onPage(entry) },
                            icon = { Icon(painterResource(entry.icon), contentDescription = null) },
                            label = { Text(stringResource(entry.title), style = MaterialTheme.typography.labelMedium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.primary,
                                selectedTextColor = colors.primary,
                                indicatorColor = colors.secondaryContainer,
                                unselectedIconColor = colors.onSurfaceVariant,
                                unselectedTextColor = colors.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        },
    ) { insets ->
        val direction = LocalLayoutDirection.current
        val padding = PaddingValues(
            start = insets.calculateStartPadding(direction) + 20.dp,
            end = insets.calculateEndPadding(direction) + 20.dp,
            top = insets.calculateTopPadding() + 12.dp,
            bottom = insets.calculateBottomPadding() + 20.dp,
        )
        val kept = rememberSaveableStateHolder()
        Column(Modifier.consumeWindowInsets(insets).imePadding()) {
            kept.SaveableStateProvider(page) { content(page, padding) }
        }
    }
}

/** Reads [now] by itself: its position changes all the time, and nothing else here has to follow that. */
@Composable
private fun Playing(now: () -> NowPlaying?, player: PlayerActions) {
    val shown = now()
    if (shown != null) MiniPlayer(shown, player) else HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
