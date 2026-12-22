package app.videohook

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import app.videohook.data.PhoneSongs
import app.videohook.data.Playlist
import app.videohook.data.SavedFile
import app.videohook.data.Settings
import app.videohook.engine.Links
import app.videohook.engine.MediaInfo
import app.videohook.player.NowPlaying
import app.videohook.player.PlayerLink
import app.videohook.player.Track
import app.videohook.ui.AddToListSheet
import app.videohook.ui.DownloadsActions
import app.videohook.ui.DownloadsPage
import app.videohook.ui.HomeActions
import app.videohook.ui.HomePage
import app.videohook.ui.HomeStart
import app.videohook.ui.HookTheme
import app.videohook.ui.LocalInFront
import app.videohook.ui.Marks
import app.videohook.ui.MusicActions
import app.videohook.ui.MusicPage
import app.videohook.ui.MusicPlace
import app.videohook.ui.Page
import app.videohook.ui.Pages
import app.videohook.ui.PlayerActions
import app.videohook.ui.PlayerScreen
import app.videohook.ui.SettingsActions
import app.videohook.ui.SettingsPage
import app.videohook.ui.TrackActions
import app.videohook.ui.UpdateActions
import app.videohook.ui.UpdateDialog
import java.io.File

class MainActivity : ComponentActivity() {
    private val app get() = application as HookApp
    private val finder get() = app.finder
    private val starter = DownloadStarter(this)
    private val link by lazy { PlayerLink(this, lifecycleScope) }

    private val askForSongs = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        // After two refusals Android answers by itself, at once. Only its settings can change that.
        if (!allowed && SystemClock.elapsedRealtime() - askedAt < 500) openAppSettings()
        app.songs.refresh()
    }
    private var askedAt = 0L

    private var page by mutableStateOf(Page.HOME)
    private var place by mutableStateOf<MusicPlace?>(null)

    /** Waiting for the person to choose a playlist for them. */
    private var adding by mutableStateOf<List<Track>>(emptyList())
    private var playerOpen by mutableStateOf(false)
    private var fullscreen by mutableStateOf(false)

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState != null) {
            page = Page.entries[savedInstanceState.getInt(PAGE)]
            place = MusicPlace.restore(savedInstanceState.getString(PLACE))
            playerOpen = savedInstanceState.getBoolean(PLAYER)
            fullscreen = savedInstanceState.getBoolean(FULLSCREEN)
        } else {
            follow(intent)
        }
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
        app.warmUp()
        app.songs.refresh()
        app.suggestions.refresh()
        app.checkForAppUpdate(always = false)
    }

    override fun onStop() {
        link.disconnect()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(PAGE, page.ordinal)
        outState.putString(PLACE, place?.save())
        outState.putBoolean(PLAYER, playerOpen)
        outState.putBoolean(FULLSCREEN, fullscreen)
    }

    /** What the notification, the player's notification and the share window ask for. */
    private fun follow(intent: Intent) {
        when (intent.action) {
            ACTION_PLAYER -> playerOpen = true
            ACTION_DOWNLOADS -> {
                playerOpen = false
                page = Page.DOWNLOADS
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
        val lists by app.playlists.all.collectAsStateWithLifecycle()
        val favorites = remember(lists) { lists.first().tracks.map { it.key }.toSet() }
        val marks = Marks(now?.track?.key, favorites)
        val playerActions = remember { playerActions() }

        Box {
            val open = playerOpen && now != null
            CompositionLocalProvider(LocalInFront provides !open) {
                Pages(page, onPage = ::go, now = now, player = playerActions) { shown, padding ->
                    Content(shown, padding, items, lists, marks)
                }
            }
            // Keeps showing the last one while it slides away.
            var last by remember { mutableStateOf<NowPlaying?>(null) }
            now?.let { last = it }
            BackHandler(!open && (page != Page.HOME || finder.find.collectAsStateWithLifecycle().value != Find.Nothing)) {
                when {
                    page == Page.MUSIC && place != null -> place = place?.parent()
                    page != Page.HOME -> page = Page.HOME
                    else -> finder.back()
                }
            }
            BackHandler(open) { if (fullscreen) fullscreen = false else playerOpen = false }
            AnimatedVisibility(open, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                last?.let { shown ->
                    PlayerScreen(shown, shown.track.key in favorites, link.queue, fullscreen, playerActions) { modifier -> Video(modifier) }
                }
            }
            LaunchedEffect(now?.id == null) { if (now == null) fullscreen = false }
            Fullscreen(open && fullscreen)
            KeepScreenOn(open && now?.playing == true && now?.shape != null)
        }

        if (adding.isNotEmpty()) {
            AddToListSheet(
                lists,
                onPick = { list -> addTo(list.id, adding) },
                onNew = { name -> addTo(app.playlists.create(name), adding) },
                onClose = { adding = emptyList() },
            )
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
    private fun Content(page: Page, padding: PaddingValues, items: List<DownloadItem>, lists: List<Playlist>, marks: Marks) {
        val choices by app.settings.choices.collectAsStateWithLifecycle()
        when (page) {
            Page.HOME -> {
                val text by finder.text.collectAsStateWithLifecycle()
                val find by finder.find.collectAsStateWithLifecycle()
                val recent by app.history.tracks.collectAsStateWithLifecycle()
                val suggestions by app.suggestions.state.collectAsStateWithLifecycle()
                // The first song that was played makes better ones possible.
                LaunchedEffect(Unit) { app.suggestions.refresh() }
                HomePage(text, find, choices.format, HomeStart(recent, suggestions), marks, padding, remember { homeActions() })
            }

            Page.MUSIC -> {
                val phone by app.songs.music.collectAsStateWithLifecycle()
                val recent by app.history.tracks.collectAsStateWithLifecycle()
                MusicPage(phone, lists, recent, marks, place, padding, remember { musicActions() })
            }

            Page.DOWNLOADS -> {
                val pictures by app.thumbs.ready.collectAsStateWithLifecycle()
                val mayDownload by app.mayDownload.collectAsStateWithLifecycle()
                DownloadsPage(
                    items, pictures = { if (it in pictures) app.thumbs.address(it) else null },
                    waitingForWifi = !mayDownload, playingId = marks.playing, padding, remember { downloadsActions() },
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
            page = Page.DOWNLOADS
        },
        onPlay = { play(listOf(Track.of(it))) },
        onRefresh = { app.suggestions.refresh(always = true) },
        onFavorites = { openMusic(MusicPlace.FAVORITES) },
        onMusic = { openMusic(null) },
        tracks = trackActions(),
    )

    /** The button of the page that is open leads back to its start. */
    private fun go(to: Page) {
        if (to == page) {
            if (to == Page.MUSIC) place = null
            if (to == Page.HOME) finder.type("")
        }
        page = to
    }

    private fun openMusic(at: MusicPlace?) {
        place = at
        page = Page.MUSIC
    }

    private fun trackActions() = TrackActions(
        onPlay = ::play,
        onNext = link::playNext,
        onLast = link::playLast,
        onAdd = { adding = it },
        onFavorite = app.playlists::toggleFavorite,
        onDownload = ::offerDownload,
        onShare = { launch(Files.shareIntent(listOf(SavedFile(it.address, "audio/*")))) },
    )

    private fun musicActions() = MusicActions(
        onAllow = {
            askedAt = SystemClock.elapsedRealtime()
            askForSongs.launch(PhoneSongs.PERMISSION)
        },
        onOpen = { place = it },
        onCreate = { name -> place = MusicPlace(MusicPlace.Kind.LIST, app.playlists.create(name)) },
        onRename = app.playlists::rename,
        onDelete = { id ->
            place = null
            app.playlists.delete(id)
        },
        onReorder = app.playlists::reorder,
        onRemove = app.playlists::remove,
        onAddTo = { id, tracks ->
            addTo(id, tracks)
            place = MusicPlace(MusicPlace.Kind.LIST, id)
        },
        tracks = trackActions(),
    )

    private fun addTo(listId: String, tracks: List<Track>) {
        adding = emptyList()
        app.playlists.add(listId, tracks)
        val name = app.playlists[listId]?.name?.ifEmpty { null } ?: getString(R.string.favorites)
        Toast.makeText(this, getString(R.string.list_added, name), Toast.LENGTH_SHORT).show()
    }

    private fun openAppSettings() =
        launch(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

    private fun downloadsActions() = DownloadsActions(
        onPlay = { item, list ->
            val tracks = list.flatMap { Track.of(it, app.thumbs) }
            play(tracks, tracks.indexOfFirst { it.id.substringBefore('/') == item.id }.coerceAtLeast(0))
        },
        onAdd = { adding = Track.of(it, app.thumbs) },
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
        onDownload = ::offerDownload,
        onShuffle = link::shuffle,
        onRepeat = link::repeat,
        onFavorite = app.playlists::toggleFavorite,
        onAdd = { adding = it },
        onJump = link::jump,
        onRemove = link::remove,
        onMove = link::move,
        onOpen = { playerOpen = true },
        onHide = { playerOpen = false },
        onStop = {
            playerOpen = false
            link.stop()
        },
    )

    /** Shows the qualities of the video at [url]. */
    private fun offerDownload(url: String) {
        playerOpen = false
        page = Page.HOME
        finder.type(url)
        finder.go()
    }

    private fun play(tracks: List<Track>, start: Int = 0, shuffle: Boolean? = null) {
        if (tracks.isEmpty()) return
        link.play(tracks, start, shuffle)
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
        private const val PLACE = "place"
        private const val PLAYER = "player"
        private const val FULLSCREEN = "fullscreen"
        private const val ACTION_PLAYER = "app.videohook.PLAYER"
        private const val ACTION_DOWNLOADS = "app.videohook.LIBRARY"
        private const val ACTION_PLAY = "app.videohook.PLAY"
        private const val EXTRA_URL = "url"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_PICTURE = "picture"

        fun playerIntent(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(ACTION_PLAYER)

        fun downloadsIntent(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(ACTION_DOWNLOADS)

        /** Plays the video at [url] without downloading it. */
        fun playIntent(context: Context, url: String, title: String?, picture: String?): Intent =
            Intent(context, MainActivity::class.java).setAction(ACTION_PLAY)
                .putExtra(EXTRA_URL, url).putExtra(EXTRA_TITLE, title).putExtra(EXTRA_PICTURE, picture)
    }
}
