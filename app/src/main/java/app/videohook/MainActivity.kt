package app.videohook

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.PlayerSurface
import app.videohook.data.Choices
import app.videohook.data.DownloadItem
import app.videohook.data.Settings
import app.videohook.engine.Links
import app.videohook.engine.MediaInfo
import app.videohook.player.NowPlaying
import app.videohook.player.PlayerLink
import app.videohook.player.Track
import app.videohook.ui.HomeActions
import app.videohook.ui.HomePage
import app.videohook.ui.HookTheme
import app.videohook.ui.LibraryActions
import app.videohook.ui.LibraryPage
import app.videohook.ui.Page
import app.videohook.ui.Pages
import app.videohook.ui.PlayerActions
import app.videohook.ui.PlayerScreen
import app.videohook.ui.SettingsActions
import app.videohook.ui.SettingsPage
import app.videohook.ui.UpdateActions
import app.videohook.ui.UpdateDialog
import java.io.File

class MainActivity : ComponentActivity() {
    private val app get() = application as HookApp
    private val finder get() = app.finder
    private val starter = DownloadStarter(this)
    private val link by lazy { PlayerLink(this, lifecycleScope) }

    private var page by mutableStateOf(Page.HOME)
    private var playerOpen by mutableStateOf(false)
    private var fullscreen by mutableStateOf(false)

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState != null) {
            page = Page.entries[savedInstanceState.getInt(PAGE)]
            playerOpen = savedInstanceState.getBoolean(PLAYER)
            fullscreen = savedInstanceState.getBoolean(FULLSCREEN)
        } else {
            follow(intent)
        }
        app.warmUp()
        app.fillLibrary()
        setContent { HookTheme { Screen() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    override fun onStart() {
        super.onStart()
        link.connect()
        app.checkForAppUpdate(always = false)
    }

    override fun onStop() {
        link.disconnect()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(PAGE, page.ordinal)
        outState.putBoolean(PLAYER, playerOpen)
        outState.putBoolean(FULLSCREEN, fullscreen)
    }

    /** What the notification, the player's notification and the share window ask for. */
    private fun follow(intent: Intent) {
        when (intent.action) {
            ACTION_PLAYER -> playerOpen = true
            ACTION_LIBRARY -> {
                playerOpen = false
                page = Page.LIBRARY
            }

            ACTION_PLAY -> intent.getStringExtra(EXTRA_URL)?.let { url ->
                play(listOf(Track.of(MediaInfo(url, intent.getStringExtra(EXTRA_TITLE) ?: Links.site(url), picture = intent.getStringExtra(EXTRA_PICTURE)))))
            }
        }
    }

    @Composable
    private fun Screen() {
        val items by app.store.items.collectAsStateWithLifecycle()
        val update by app.updater.state.collectAsStateWithLifecycle()
        val now by link.now.collectAsStateWithLifecycle()
        val playerActions = remember { playerActions() }

        Box {
            Pages(page, onPage = { page = it }, now = now, player = playerActions) { shown, padding ->
                Content(shown, padding, items, now)
            }
            // Keeps showing the last one while it slides away.
            var last by remember { mutableStateOf<NowPlaying?>(null) }
            now?.let { last = it }
            val open = playerOpen && now != null
            BackHandler(!open && (page != Page.HOME || finder.find.collectAsStateWithLifecycle().value != Find.Nothing)) {
                if (page != Page.HOME) page = Page.HOME else finder.back()
            }
            BackHandler(open) { if (fullscreen) fullscreen = false else playerOpen = false }
            AnimatedVisibility(open, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                last?.let { shown -> PlayerScreen(shown, fullscreen, playerActions) { modifier -> Video(modifier) } }
            }
            LaunchedEffect(now?.id == null) { if (now == null) fullscreen = false }
            Fullscreen(open && fullscreen)
            KeepScreenOn(open && now?.playing == true && now?.shape != null)
        }

        if (update.prompt) {
            UpdateDialog(
                update, BuildConfig.VERSION_NAME, busyDownloading = items.any { it.isActive },
                UpdateActions(
                    onDownload = app::downloadAppUpdate,
                    onStop = app::stopAppUpdate,
                    onInstall = { app.updater.state.value.file?.let(::install) },
                    onHide = { app.updater.setPrompt(false) },
                ),
            )
        }
        LaunchedEffect(update.installNow) {
            if (update.installNow) {
                app.updater.installShown()
                update.file?.let(::install)
            }
        }
    }

    @Composable
    private fun Content(page: Page, padding: PaddingValues, items: List<DownloadItem>, now: NowPlaying?) {
        val choices by app.settings.choices.collectAsStateWithLifecycle()
        when (page) {
            Page.HOME -> {
                val text by finder.text.collectAsStateWithLifecycle()
                val find by finder.find.collectAsStateWithLifecycle()
                HomePage(text, find, choices.format, padding, remember { homeActions() })
            }

            Page.LIBRARY -> {
                val pictures by app.thumbs.ready.collectAsStateWithLifecycle()
                val mayDownload by app.mayDownload.collectAsStateWithLifecycle()
                LibraryPage(
                    items, pictures = { if (it in pictures) app.thumbs.address(it) else null },
                    waitingForWifi = !mayDownload, playingId = now?.id, padding, remember { libraryActions() },
                )
            }

            Page.SETTINGS -> {
                val engine by app.engine.status.collectAsStateWithLifecycle()
                val update by app.updater.state.collectAsStateWithLifecycle()
                SettingsPage(choices, engine, update, busyDownloading = items.any { it.isActive }, padding, remember { settingsActions() })
            }
        }
    }

    @OptIn(UnstableApi::class)
    @Composable
    private fun Video(modifier: androidx.compose.ui.Modifier) {
        val player by link.player.collectAsStateWithLifecycle()
        // Without the clip, the hole for the video also wipes out what is drawn around it.
        PlayerSurface(player, modifier.clipToBounds())
    }

    /** Lies the phone on its side for wide videos and hides everything around them. */
    @Composable
    private fun Fullscreen(on: Boolean) {
        val view = LocalView.current
        val shape = link.now.collectAsStateWithLifecycle().value?.shape
        LaunchedEffect(on, shape) {
            requestedOrientation = when {
                !on -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                shape != null && shape < 1f -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                else -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            WindowCompat.getInsetsController(window, view).run {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (on) hide(WindowInsetsCompat.Type.systemBars()) else show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    @Composable
    private fun KeepScreenOn(on: Boolean) {
        val view = LocalView.current
        LaunchedEffect(on) { view.keepScreenOn = on }
    }

    private fun homeActions() = HomeActions(
        onType = finder::type,
        onGo = finder::go,
        onOpenResult = finder::open,
        onDownload = { info, format ->
            starter.download(info.url, format, info)
            finder.type("")
            page = Page.LIBRARY
        },
        onPlay = { play(listOf(Track.of(it))) },
        onPlayResults = { list, start -> play(list.map(Track::of), start) },
    )

    private fun libraryActions() = LibraryActions(
        onPlay = { item, list ->
            val tracks = list.flatMap { Track.of(it, app.thumbs) }
            play(tracks, tracks.indexOfFirst { it.id.substringBefore('/') == item.id }.coerceAtLeast(0))
        },
        onOpen = { item -> item.files.firstOrNull()?.let { launch(Files.viewIntent(it)) } },
        onShare = { launch(Files.shareIntent(it.files)) },
        onPause = app::pause,
        onResume = app::resume,
        onCancel = app::cancel,
        onRemove = { app.remove(it) },
        onDelete = {
            link.forget(it)
            app.remove(it, withFiles = true)
        },
    )

    private fun settingsActions() = SettingsActions(
        onChange = ::change,
        onUpdateApp = ::updateApp,
        onUpdateEngine = app::updateEngine,
    )

    private fun playerActions() = PlayerActions(
        onToggle = link::toggle,
        onSeek = link::seekTo,
        onBack = link::back,
        onForward = link::forward,
        onPrevious = link::previous,
        onNext = link::next,
        onSpeed = link::speed,
        onFullscreen = { fullscreen = it },
        onDownload = { url ->
            playerOpen = false
            page = Page.HOME
            finder.type(url)
            finder.go()
        },
        onOpen = { playerOpen = true },
        onHide = { playerOpen = false },
        onStop = {
            playerOpen = false
            link.stop()
        },
    )

    private fun play(tracks: List<Track>, start: Int = 0) {
        if (tracks.isEmpty()) return
        link.play(tracks, start)
        playerOpen = true
    }

    private fun change(choices: Choices) {
        val before = app.settings.choices.value
        app.settings.change(choices)
        if (choices.theme != before.theme || choices.language != before.language) {
            app.refreshTexts()
            recreate()
        }
    }

    private fun updateApp() {
        if (app.updater.state.value.release != null) app.updater.setPrompt(true) else app.checkForAppUpdate(always = true)
    }

    private fun install(update: File) = launch(Files.installIntent(this, update))

    private fun launch(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_app_to_open, Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        private const val PAGE = "page"
        private const val PLAYER = "player"
        private const val FULLSCREEN = "fullscreen"
        private const val ACTION_PLAYER = "app.videohook.PLAYER"
        private const val ACTION_LIBRARY = "app.videohook.LIBRARY"
        private const val ACTION_PLAY = "app.videohook.PLAY"
        private const val EXTRA_URL = "url"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_PICTURE = "picture"

        fun playerIntent(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(ACTION_PLAYER)

        fun libraryIntent(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(ACTION_LIBRARY)

        /** Plays the video at [url] without downloading it. */
        fun playIntent(context: Context, url: String, title: String?, picture: String?): Intent =
            Intent(context, MainActivity::class.java).setAction(ACTION_PLAY)
                .putExtra(EXTRA_URL, url).putExtra(EXTRA_TITLE, title).putExtra(EXTRA_PICTURE, picture)
    }
}
