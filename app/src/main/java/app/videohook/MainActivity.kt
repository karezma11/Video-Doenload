package app.videohook

import android.app.PictureInPictureParams
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.util.Rational
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalView
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.children
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.PlayerSurface
import app.videohook.data.Backup
import app.videohook.data.Choices
import app.videohook.data.DownloadItem
import app.videohook.data.Lyrics
import app.videohook.data.PhoneFiles
import app.videohook.data.PhoneGallery
import app.videohook.data.PhoneMusic
import app.videohook.data.PhonePhotos
import app.videohook.data.PhoneSongs
import app.videohook.data.PhoneVideos
import app.videohook.data.Playlist
import app.videohook.data.SavedFile
import app.videohook.data.Settings
import app.videohook.data.SongCovers
import app.videohook.data.Tags
import app.videohook.data.Vault
import app.videohook.data.forgotten
import app.videohook.data.hidden
import app.videohook.data.recordings
import app.videohook.data.songs
import app.videohook.data.unheard
import app.videohook.data.withoutRecordings
import app.videohook.engine.Links
import app.videohook.engine.MediaInfo
import app.videohook.engine.MediaSaver
import app.videohook.lan.Lan
import app.videohook.player.NowPlaying
import app.videohook.player.PlayerLink
import app.videohook.player.Shelves
import app.videohook.player.Track
import app.videohook.speech.Scribe
import app.videohook.ui.AddToListSheet
import app.videohook.ui.AutoLists
import app.videohook.ui.DeleteDialog
import app.videohook.ui.Dial
import app.videohook.ui.DownloadsActions
import app.videohook.ui.DownloadsPage
import app.videohook.ui.AlbumsActions
import app.videohook.ui.AlbumsPage
import app.videohook.album.PageLayout
import app.videohook.ui.EditTab
import app.videohook.ui.EditorActions
import app.videohook.ui.EditorPage
import app.videohook.ui.FilmActions
import app.videohook.ui.FloatingPlayer
import app.videohook.ui.HomeActions
import app.videohook.ui.HomePage
import app.videohook.ui.HomeStart
import app.videohook.ui.HookTheme
import app.videohook.ui.LocalInFront
import app.videohook.ui.LyricsActions
import app.videohook.ui.Marks
import app.videohook.ui.MusicActions
import app.videohook.ui.MusicPage
import app.videohook.ui.MusicPlace
import app.videohook.ui.NetworkActions
import app.videohook.ui.NetworkPage
import app.videohook.ui.Notes
import app.videohook.ui.NotesActions
import app.videohook.ui.Page
import app.videohook.ui.Pages
import app.videohook.ui.PhotosActions
import app.videohook.ui.PhotosPage
import app.videohook.ui.Pictures
import app.videohook.ui.PlayerActions
import app.videohook.ui.PlayerExtras
import app.videohook.ui.PlayerScreen
import app.videohook.ui.PrivateDialog
import app.videohook.ui.SettingsActions
import app.videohook.ui.SettingsPage
import app.videohook.ui.SpeechModelSheet
import app.videohook.ui.Tabs
import app.videohook.ui.TagsEdit
import app.videohook.ui.TagsSheet
import app.videohook.ui.TrackActions
import app.videohook.ui.UpdateActions
import app.videohook.ui.UpdateDialog
import app.videohook.ui.TvActions
import app.videohook.ui.VideoActions
import app.videohook.ui.VideoPlace
import app.videohook.ui.VideoShelf
import app.videohook.ui.VideosPage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private val app get() = application as HookApp
    private val finder get() = app.finder
    private val starter = DownloadStarter(this)
    private val link by lazy { PlayerLink(this, lifecycleScope) }

    private val askForSongs = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        // After two refusals Android answers by itself, at once. Only its settings can change that.
        if (!allowed && SystemClock.elapsedRealtime() - askedAt < 500) openAppSettings()
        app.songs.refresh()
        if (restoring) openBackup.launch(arrayOf("*/*"))
        restoring = false
    }
    private var askedAt = 0L

    private val chooseFiles = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { files ->
        val (template, style) = wanted
        if (files.isNotEmpty()) startActivity(EditorActivity.begin(this, files, template, style))
    }

    /** The template or the person's own style that files are chosen for. */
    private var wanted: Pair<String?, String?> = null to null

    private val unlocker = Unlocker(this)
    private val askForVideos = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        if (answers.values.none { it } && SystemClock.elapsedRealtime() - askedAt < 500) openAppSettings()
        app.videos.refresh()
    }
    private val askForPhotos = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        if (answers.values.none { it } && SystemClock.elapsedRealtime() - askedAt < 500) openAppSettings()
        app.photos.refresh()
    }
    private val choosePhotoToSing = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { photo -> startActivity(EditorActivity.sing(this, photo)) } }
    private val choosePhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { photo -> startActivity(PhotoActivity.begin(this, photo)) } }
    private val chooseForAlbum = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(AlbumActivity.MOST)) { photos ->
        if (photos.isNotEmpty()) startActivity(AlbumActivity.begin(this, photos))
    }
    private val chooseForCollage = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(PageLayout.MOST)) { photos ->
        if (photos.size > 1) startActivity(AlbumActivity.begin(this, photos, isCollage = true)) else if (photos.isNotEmpty()) Toast.makeText(this, R.string.collage_few, Toast.LENGTH_LONG).show()
    }
    private val choosePhotos = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(PhotoBatchActivity.MOST)) { photos ->
        if (photos.isNotEmpty()) startActivity(PhotoBatchActivity.begin(this, photos))
    }
    private val openCaptions = registerForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(::useCaptions) }

    /** Videos that are about to go to the private folder. */
    private var hiding by mutableStateOf<List<Track>>(emptyList())

    private val openLyrics = registerForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(::useLyrics) }

    /** The song or video that a file with words is chosen for. */
    private var singing: Track? = null
    private val chooseCover = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::useCover) }

    /** What to do once Android let the app change files. */
    private var allowed: (() -> Unit)? = null
    private val askForFiles = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { goOn(it.resultCode == RESULT_OK) }
    private val askToWrite = registerForActivityResult(ActivityResultContracts.RequestPermission()) { goOn(it) }

    private var editing by mutableStateOf<TagsEdit?>(null)

    /** Files that the app itself has to ask about, since older versions of Android don't. */
    private var deleting by mutableStateOf<List<Track>>(emptyList())

    private val saveBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(::saveBackup) }
    private val openBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(::restoreBackup) }

    /** The songs of a backup can only be found once the person lets the app see them. */
    private var restoring = false

    private var page by mutableStateOf(Page.HOME)
    private var editTab by mutableStateOf(EditTab.VIDEO)
    private var place by mutableStateOf<MusicPlace?>(null)
    private var videoPlace by mutableStateOf<VideoPlace?>(null)

    /** Waiting for the person to choose a playlist for them. */
    private var adding by mutableStateOf<List<Track>>(emptyList())

    /** Whether recordings wait for the person to agree to a download. */
    private var askingForModel by mutableStateOf(false)
    private var playerOpen by mutableStateOf(false)
    private var fullscreen by mutableStateOf(false)

    /** Whether the app is only a small window over others now. */
    private var floating by mutableStateOf(false)

    /** Whether it was one since the whole app was last seen. */
    private var wasFloating = false

    /** What the small window needs, while leaving the app should open it. */
    private var floatShape: Float? = null
    private val canFloat by lazy { Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState != null) {
            page = Page.entries[savedInstanceState.getInt(PAGE)]
            editTab = EditTab.entries[savedInstanceState.getInt(EDIT_TAB)]
            place = MusicPlace.restore(savedInstanceState.getString(PLACE))
            videoPlace = VideoPlace.restore(savedInstanceState.getString(VIDEO_PLACE))
            savedInstanceState.getStringArray(WANTED)?.let { (template, style) -> wanted = template to style }
            singing = savedInstanceState.getString(SINGING)?.let { Track.fromJson(JSONObject(it)) }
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
        app.videos.refresh()
        app.suggestions.refresh()
        app.checkForAppUpdate(always = false)
    }

    override fun onResume() {
        super.onResume()
        // Android 11 still speaks of a small window when the app is opened again after closing it.
        if (!isInPictureInPictureMode || fillsScreen()) {
            floating = false
            wasFloating = false
        }
    }

    /**
     * Closing the small window ends the video. Some versions of Android only say so much later, and slow phones also
     * stop the app for a moment while the window opens. When the screen goes off, the sound goes on like it does without it.
     */
    private fun endWithWindow() {
        if (!getSystemService(PowerManager::class.java).isInteractive) return
        app.scope.launch {
            delay(1_000)
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) app.player?.pause()
        }
    }

    private fun fillsScreen(): Boolean {
        val screen = Resources.getSystem().displayMetrics
        return resources.configuration.run { screenWidthDp * screen.density > screen.widthPixels * 0.9f && screenHeightDp * screen.density > screen.heightPixels * 0.6f }
    }

    override fun onStop() {
        if (isInPictureInPictureMode || wasFloating) endWithWindow()
        if (!isChangingConfigurations) lock()
        link.disconnect()
        super.onStop()
    }

    /** Whoever picks up the phone next has to unlock the private folder again. */
    private fun lock() {
        app.vault.lock()
        if (videoPlace?.kind == VideoPlace.Kind.PRIVATE) videoPlace = null
        app.player?.run {
            if (currentMediaItem?.let(Track::of)?.isPrivate == true) {
                stop()
                clearMediaItems()
            }
        }
    }

    /** Newer versions of Android do this by themselves. See [offerFloating]. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) floatShape?.let(::float)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        floating = isInPictureInPictureMode
        when {
            isInPictureInPictureMode -> wasFloating = true
            // The whole app was opened from it.
            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) -> wasFloating = false
        }
    }

    private fun floatParams(shape: Float, auto: Boolean): PictureInPictureParams? {
        if (!canFloat || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        return PictureInPictureParams.Builder()
            // Android refuses windows that are any longer.
            .setAspectRatio(Rational((shape.coerceIn(0.42f, 2.38f) * 1000).toInt(), 1000))
            .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setAutoEnterEnabled(auto) }
            .build()
    }

    private fun float(shape: Float) {
        val params = floatParams(shape, auto = floatShape != null) ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            enterPictureInPictureMode(params)
        } catch (e: IllegalStateException) {
            // The person can turn it off for the app in Android's settings.
            Log.w("MainActivity", "No small window", e)
        }
    }

    /** Says whether leaving the app now should leave the video in a small window, and which [shape] it has. */
    private fun offerFloating(shape: Float?) {
        if (floatShape == shape) return
        floatShape = shape
        val params = floatParams(shape ?: 1f, auto = shape != null) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setPictureInPictureParams(params)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(PAGE, page.ordinal)
        outState.putInt(EDIT_TAB, editTab.ordinal)
        outState.putStringArray(WANTED, arrayOf(wanted.first, wanted.second))
        outState.putString(PLACE, place?.save())
        outState.putString(VIDEO_PLACE, videoPlace?.takeUnless { it.kind == VideoPlace.Kind.PRIVATE }?.save())
        outState.putString(SINGING, singing?.toJson()?.toString())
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

            ACTION_TEXT -> {
                playerOpen = false
                openMusic(intent.getStringExtra(EXTRA_URL)?.let { MusicPlace(MusicPlace.Kind.TEXT, it) })
            }

            ACTION_SHOW -> intent.getStringExtra(EXTRA_URL)?.let(::offerDownload)
            MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH -> lifecycleScope.launch {
                Shelves(app).chosen(intent.getStringExtra(SearchManager.QUERY).orEmpty())?.let { (tracks, start) -> play(tracks, start) } ?: say(getString(R.string.results_none))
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
        // Changes twice a second while something plays. What is read from it here only changes with the song.
        val playing = link.now.collectAsStateWithLifecycle()
        val track by remember { derivedStateOf { playing.value?.track } }
        val moving by remember { derivedStateOf { playing.value?.playing == true } }
        val shape by remember { derivedStateOf { playing.value?.shape } }
        val lists by app.playlists.all.collectAsStateWithLifecycle()
        val favorites = remember(lists) { lists.first().tracks.map { it.key }.toSet() }
        val key = track?.key
        val marks = remember(key, favorites) { Marks(key, favorites) }
        val playerActions = remember { playerActions() }

        Box {
            val open = playerOpen && track != null
            CompositionLocalProvider(LocalInFront provides !open) {
                Pages(page, onPage = ::go, now = { playing.value }, player = playerActions) { shown, padding ->
                    Content(shown, padding, items, lists, marks)
                }
            }
            BackHandler(!open && (page != Page.HOME || finder.find.collectAsStateWithLifecycle().value != Find.Nothing)) {
                when {
                    page == Page.MUSIC && place != null -> place = place?.parent()
                    page == Page.VIDEOS && videoPlace != null -> videoPlace = videoPlace?.parent()
                    page != Page.HOME -> page = Page.HOME
                    else -> finder.back()
                }
            }
            BackHandler(open) { if (fullscreen) fullscreen = false else playerOpen = false }
            val choices by app.settings.choices.collectAsStateWithLifecycle()
            val sleep by app.sleep.plan.collectAsStateWithLifecycle()
            val sound by app.sound.collectAsStateWithLifecycle()
            val subtitles by app.subtitles.state.collectAsStateWithLifecycle()
            val queues by app.queues.all.collectAsStateWithLifecycle()
            val film by app.film.collectAsStateWithLifecycle()
            val louder by app.louder.collectAsStateWithLifecycle()
            val tv by app.television.view.collectAsStateWithLifecycle()
            val extras = remember(sleep, sound, choices, subtitles, queues, film, louder, tv) {
                PlayerExtras(sleep, app.sleep::left, sound, choices, queues, subtitles, film, louder, tv, canFloat && track?.isPrivate != true && tv.on == null)
            }
            AnimatedVisibility(open, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                // Keeps showing the last one while it slides away.
                var last by remember { mutableStateOf<NowPlaying?>(null) }
                playing.value?.let { last = it }
                val shown = last ?: return@AnimatedVisibility
                if (floating) {
                    FloatingPlayer(shown, extras, playerActions) { modifier -> Video(modifier) }
                } else {
                    PlayerScreen(shown, shown.track.key in favorites, link.queue, fullscreen, playerActions, extras) { modifier -> Video(modifier) }
                }
            }
            LaunchedEffect(key) { app.subtitles.follow(track, track?.let(app::pageOf)) }
            LaunchedEffect(open, moving, shape, choices.floating, key) { offerFloating(shape?.takeIf { open && moving && choices.floating && track?.isPrivate != true }) }
            val secret = track?.isPrivate == true || page == Page.VIDEOS && videoPlace?.kind == VideoPlace.Kind.PRIVATE
            // Neither a screenshot nor the list of open apps shows it.
            LaunchedEffect(secret) { if (secret) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
            LaunchedEffect(key == null) { if (key == null) fullscreen = false }
            Fullscreen(open && fullscreen, shape)
            KeepScreenOn(open && moving && shape != null)
        }

        if (adding.isNotEmpty()) {
            AddToListSheet(
                lists,
                onPick = { list -> addTo(list.id, adding) },
                onNew = { name -> addTo(app.playlists.create(name), adding) },
                onClose = { adding = emptyList() },
            )
        }
        editing?.let { TagsSheet(it, onCover = { chooseCover.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, onSave = ::saveTags, onClose = { editing = null }) }
        if (deleting.isNotEmpty()) {
            DeleteDialog(deleting.size, onClose = { deleting = emptyList() }) {
                val tracks = deleting
                deleting = emptyList()
                if (tracks.first().isPrivate) deletePrivate(tracks) else withFiles { gone(PhoneFiles.delete(this, tracks.map { it.address })) }
            }
        }
        if (hiding.isNotEmpty()) {
            PrivateDialog(onClose = { hiding = emptyList() }) {
                val tracks = hiding
                hiding = emptyList()
                makePrivate(tracks)
            }
        }
        if (askingForModel) {
            val model by app.scribe.model.collectAsStateWithLifecycle()
            LaunchedEffect(model) { if (model == Scribe.Model.Ready) askingForModel = false }
            SpeechModelSheet(model, onFetch = app::fetchModel, onStop = app.scribe::stopFetching, onDismiss = {
                askingForModel = false
                if (model !is Scribe.Model.Coming) app.writer.stop()
            })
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
                val phone by app.songs.music.collectAsStateWithLifecycle()
                val listened = remember(recent, phone) { recent.withoutRecordings(phone) }
                HomePage(text, find, choices.format, HomeStart(listened, suggestions), marks, padding, remember { homeActions() })
            }

            Page.MUSIC -> {
                val phone by app.songs.music.collectAsStateWithLifecycle()
                val recent by app.history.tracks.collectAsStateWithLifecycle()
                val counts by app.counts.all.collectAsStateWithLifecycle()
                val listened = remember(recent, phone) { recent.withoutRecordings(phone) }
                val auto = remember(counts, phone) {
                    AutoLists(
                        counts.map { it.track }.withoutRecordings(phone).take(MOST_PLAYED), counts.unheard(phone.songs), counts.forgotten(phone.songs, System.currentTimeMillis()),
                    )
                }
                val texts by app.texts.all.collectAsStateWithLifecycle()
                val writing by app.writer.state.collectAsStateWithLifecycle()
                val model by app.scribe.model.collectAsStateWithLifecycle()
                // The download can fail while nobody watches it, and then only the person can go on.
                val stuck = writing.waiting.isNotEmpty() && model !is Scribe.Model.Coming && model != Scribe.Model.Ready
                LaunchedEffect(stuck) { if (stuck) askingForModel = true }
                MusicPage(phone, lists, listened, auto, marks, place, padding, remember { musicActions() }, Notes(texts, writing, model))
            }

            Page.VIDEOS -> {
                val gallery by app.videos.gallery.collectAsStateWithLifecycle()
                val watched by app.spots.watched.collectAsStateWithLifecycle()
                val private by app.vault.videos.collectAsStateWithLifecycle()
                val unlocked by app.vault.open.collectAsStateWithLifecycle()
                val moving by app.vault.moving.collectAsStateWithLifecycle()
                val shelf = remember(gallery, watched, private, unlocked, moving) {
                    val present = (gallery as? PhoneGallery.Ready)?.videos?.map { it.address }?.toSet()
                    VideoShelf(
                        gallery, watched.filter { !PhoneVideos.isVideo(it.track.address) || present == null || it.track.address in present }.take(MOST_WATCHED),
                        if (unlocked) private.map(app.vault::track) else emptyList(), moving,
                    )
                }
                VideosPage(shelf, marks, videoPlace, padding, remember { videoActions() }) { room ->
                    val view by app.network.view.collectAsStateWithLifecycle()
                    val known by app.network.known.collectAsStateWithLifecycle()
                    val address = videoPlace?.key?.ifEmpty { null }
                    LaunchedEffect(address) { app.network.open(address) }
                    LaunchedEffect(Unit) { app.network.look() }
                    // What was open before must not show for a moment under the name of what is open now.
                    val shown = if (view.address == address) view else view.copy(address = address, entries = null, problem = null)
                    NetworkPage(shown, known, address?.toUri()?.host?.let { app.network.computer(it).name }.orEmpty(), room, remember { networkActions() })
                }
            }

            Page.EDITOR -> {
                val projects by app.projects.all.collectAsStateWithLifecycle()
                val styles by app.projects.styles.collectAsStateWithLifecycle()
                val favorites by app.projects.favorites.collectAsStateWithLifecycle()
                val tabs = @Composable { Tabs(EditTab.entries.map { it.title }, editTab.ordinal) { editTab = EditTab.entries[it] } }
                when (editTab) {
                    EditTab.VIDEO -> EditorPage(projects, styles, padding, remember { editorActions() }, favorites, tabs)
                    EditTab.PHOTOS -> {
                        val shots by app.shots.all.collectAsStateWithLifecycle()
                        val gallery by app.photos.gallery.collectAsStateWithLifecycle()
                        LaunchedEffect(Unit) { app.photos.refresh() }
                        PhotosPage(shots, gallery, { app.shots.thumb(it.id).toUri().toString() }, padding, remember { photosActions() }, tabs)
                    }

                    EditTab.ALBUMS -> {
                        val albums by app.albums.all.collectAsStateWithLifecycle()
                        AlbumsPage(albums, { app.albums.thumb(it.id).toUri().toString() }, padding, remember { albumsActions() }, tabs)
                    }
                }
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
                val speechModel by app.scribe.model.collectAsStateWithLifecycle()
                val kit by app.kit.states.collectAsStateWithLifecycle()
                SettingsPage(choices, engine, update, busyDownloading = items.any { it.isActive }, padding, remember { settingsActions() }, speech = speechModel == Scribe.Model.Ready, photoBytes = remember(kit) { app.kit.bytes })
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
    private fun Fullscreen(on: Boolean, shape: Float?) {
        val view = LocalView.current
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
            // Back to what the phone has.
            if (!on) window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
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
        onOpenPlaylist = finder::openPlaylist,
        onDownloadAll = { videos, format ->
            starter.download(videos.map { Wanted(it.url, it.title, it.seconds) }, format)
            finder.type("")
            page = Page.DOWNLOADS
        },
        onKeepPlaylist = { listing ->
            openMusic(MusicPlace(MusicPlace.Kind.LIST, app.playlists.create(listing.title ?: getString(R.string.list_new), listing.videos.map(Track::of))))
        },
        onRefresh = { app.suggestions.refresh(always = true) },
        onFavorites = { openMusic(MusicPlace.FAVORITES) },
        onMusic = { openMusic(null) },
        onSettings = { page = Page.SETTINGS },
        tracks = trackActions(),
    )

    /** The button of the page that is open leads back to its start. */
    private fun go(to: Page) {
        if (to == page) {
            if (to == Page.MUSIC) place = null
            if (to == Page.VIDEOS) videoPlace = null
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
        onShare = { tracks -> launch(Files.shareIntent(tracks.map { SavedFile(it.address, if (PhoneVideos.isVideo(it.address)) "video/*" else "audio/*") })) },
        onCut = ::cut,
        onSound = { cut(it, sound = true) },
        onEdit = { edit(listOf(it.address.toUri()), it.title) },
        onMakePrivate = { if (unlocker.isPossible) hiding = it else say(getString(R.string.private_needs_lock)) },
        onGiveBack = ::giveBack,
        onMove = { tracks ->
            app.songs.move(tracks)
            say(getString(if (tracks.first().isRecording) R.string.moved_to_songs else R.string.moved_to_recordings))
        },
        onEditTags = ::editTags,
        onName = app.songs::rename,
        onRead = ::read,
        onDelete = ::delete,
    )

    /** Shows what is said in a recording. That is written down first, unless it was before. */
    private fun read(track: Track) {
        openMusic(MusicPlace(MusicPlace.Kind.TEXT, track.address))
        lifecycleScope.launch { if (track.address !in app.texts.ready()) writeDown(listOf(track)) }
    }

    private fun writeDown(tracks: List<Track>) {
        app.writer.write(tracks)
        askingForModel = app.scribe.model.value != Scribe.Model.Ready
    }

    private fun notesActions() = NotesActions(
        onWrite = ::writeDown,
        onStop = { track ->
            app.writer.stop(track)
            // Nothing else needs the download that is shown there.
            if (app.writer.state.value.left == 0) app.scribe.stopFetching()
        },
        onKeep = app.texts::keep,
        onCopy = { text ->
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, text))
            // Newer versions of Android show by themselves what was copied.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) say(getString(R.string.notes_copied))
        },
        onShare = { launch(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, it), null)) },
        onPlay = { track, atMs, open ->
            // Or its beginning would lead to where it was left the last time.
            app.spots.forget(track.key)
            link.play(track, atMs)
            if (open) playerOpen = true
        },
        position = link::position,
    )

    private fun videoActions() = VideoActions(
        onAllow = {
            askedAt = SystemClock.elapsedRealtime()
            askForVideos.launch(PhoneVideos.PERMISSIONS)
        },
        onOpen = { videoPlace = it },
        onPrivate = {
            if (!unlocker.isPossible) {
                say(getString(R.string.private_needs_lock))
            } else {
                unlocker.ask(getString(R.string.private_unlock)) {
                    app.vault.unlock()
                    videoPlace = VideoPlace(VideoPlace.Kind.PRIVATE)
                }
            }
        },
        onLink = { text ->
            val file = Links.media(text)?.let(Track::ofLink)
            val page = Links.firstUrl(text)?.let { Track.of(MediaInfo(it, Links.site(it))) }
            (file ?: page)?.let { play(listOf(it)) } ?: say(getString(R.string.link_wrong))
        },
        onForget = { app.spots.forget(it.key) },
        tracks = trackActions(),
    )

    private fun networkActions() = NetworkActions(
        onOpen = { address ->
            // The same one again is another try.
            if (address != null && address == app.network.view.value.address) app.network.open(address) else videoPlace = address?.let { VideoPlace(VideoPlace.Kind.NETWORK, it) }
        },
        onLook = app.network::look,
        onManual = { text -> Lan.host(text)?.let { videoPlace = VideoPlace(VideoPlace.Kind.NETWORK, Lan.address(it).toString()) } },
        onForget = { app.network.forget(it.host) },
        onLogin = app.network::login,
        onPlay = { files, index ->
            app.network.view.value.address?.toUri()?.let { folder ->
                val computer = app.network.computer(folder.host.orEmpty()).name
                play(files.map { Lan.track(folder.buildUpon().appendPath(it.name).build(), computer) }, index)
            }
        },
    )

    /** One after the other, since each of them can fill the phone. */
    private fun makePrivate(tracks: List<Track>) = ask(PhoneFiles.askToChange(this, tracks.map { it.address })) {
        // Goes on when the person looks at something else in the meantime.
        app.scope.launch {
            val moved = mutableListOf<String>()
            var result = Vault.Result.MOVED
            for (track in tracks) {
                link.forget(setOf(track.address))
                result = app.vault.add(track.address) { withContext(Dispatchers.IO) { PhoneFiles.delete(this@MainActivity, listOf(track.address)).isNotEmpty() } }
                if (result != Vault.Result.MOVED) break
                moved += track.address
            }
            app.correct { track -> track.takeUnless { it.address in moved } }
            app.videos.refresh()
            say(
                getString(
                    when (result) {
                        Vault.Result.MOVED -> R.string.private_moved
                        Vault.Result.NO_SPACE -> R.string.private_no_space
                        Vault.Result.FAILED -> R.string.private_failed
                    },
                ),
            )
        }
    }

    private fun giveBack(tracks: List<Track>) = withOldFiles {
        app.scope.launch {
            val all = tracks.all { track ->
                link.forget(setOf(track.address))
                app.vault.giveBack(track.id.removePrefix(Track.PRIVATE))
            }
            app.videos.refresh()
            say(getString(if (all) R.string.private_returned else R.string.private_failed))
        }
    }

    private fun deletePrivate(tracks: List<Track>) {
        link.forget(tracks.map { it.address }.toSet())
        app.scope.launch {
            tracks.forEach { app.vault.delete(it.id.removePrefix(Track.PRIVATE)) }
            say(getString(R.string.phone_deleted))
        }
    }

    /** Android 9 and older don't let an app put anything into the shared folders before the person agreed. */
    private fun withOldFiles(then: () -> Unit) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) then() else withFiles(then)

    /** Android asks by itself where it can, and says what happens to the files. */
    private fun delete(tracks: List<Track>) {
        if (!PhoneFiles.asksEachTime || tracks.first().isPrivate) {
            deleting = tracks
            return
        }
        val some = tracks.take(PhoneFiles.MOST).map { it.address }
        ask(PhoneFiles.askToDelete(this, some)) {
            gone(some)
            tracks.drop(PhoneFiles.MOST).takeIf { it.isNotEmpty() }?.let(::delete)
        }
    }

    private fun gone(addresses: List<String>) {
        if (addresses.isEmpty()) return say(getString(R.string.phone_change_failed))
        val all = addresses.toSet()
        link.forget(all)
        app.correct { track -> track.takeUnless { it.address in all } }
        app.songs.refresh()
        app.videos.refresh()
        say(getString(R.string.phone_deleted))
    }

    private fun ask(question: IntentSender?, then: () -> Unit) {
        if (question == null) return withFiles(then)
        allowed = then
        askForFiles.launch(IntentSenderRequest.Builder(question).build())
    }

    /** For the versions of Android that allow it once for all files. */
    private fun withFiles(then: () -> Unit) {
        if (PhoneFiles.mayChange(this)) return then()
        allowed = then
        askToWrite.launch(PhoneFiles.PERMISSION)
    }

    private fun goOn(yes: Boolean) {
        val next = allowed
        allowed = null
        if (yes) next?.invoke()
    }

    private fun editTags(track: Track) {
        lifecycleScope.launch {
            val tags = Tags.read(this@MainActivity, track.address)
            // Opens only now, since a sheet that grows while it comes up stays where it was meant to stop.
            // What Android shows for a song without a title is its file's name.
            editing = TagsEdit(track, tags?.run { copy(title = title.ifEmpty { track.title }) })
        }
    }

    private fun useCover(picture: Uri) {
        lifecycleScope.launch {
            val cover = withContext(Dispatchers.IO) {
                try {
                    contentResolver.openInputStream(picture)?.use { it.readBytes() }?.let(SongCovers::square)
                } catch (e: Exception) {
                    // It can come from any app, or from a cloud that doesn't answer.
                    Log.w("MainActivity", "No cover", e)
                    null
                }
            } ?: return@launch say(getString(R.string.phone_change_failed))
            editing = editing?.copy(cover = cover, picture = BitmapFactory.decodeByteArray(cover, 0, cover.size)?.asImageBitmap())
        }
    }

    private fun saveTags(tags: Tags) {
        val (track, _, cover) = editing ?: return
        ask(PhoneFiles.askToChange(this, listOf(track.address))) {
            editing = null
            lifecycleScope.launch {
                if (!Tags.write(this@MainActivity, track.address, tags, cover)) return@launch say(getString(R.string.phone_change_failed))
                Pictures.forget(track.address)
                app.correct { if (it.address == track.address) it.copy(title = tags.title.trim(), author = tags.artist.trim()) else it }
                app.songs.refresh()
                say(getString(R.string.tags_saved))
            }
        }
    }

    private fun useLyrics(file: Uri) {
        val track = singing ?: return
        lifecycleScope.launch {
            val lyrics = withContext(Dispatchers.IO) {
                try {
                    // Far more than any song has. Someone may have touched a film.
                    contentResolver.openInputStream(file)?.use { input -> input.readBytesUpTo(500_000) }?.let(Lyrics::of)
                } catch (e: Exception) {
                    Log.w("MainActivity", "No lyrics", e)
                    null
                }
            }
            if (lyrics != null) app.lyrics.use(track, lyrics)
            say(getString(if (lyrics != null) R.string.lyrics_used else R.string.lyrics_wrong))
        }
    }

    private fun useCaptions(file: Uri) {
        val track = singing ?: return
        lifecycleScope.launch {
            val found = withContext(Dispatchers.IO) {
                try {
                    val name = contentResolver.query(file, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
                    // The longest films have less than half of that.
                    contentResolver.openInputStream(file)?.use { input -> input.readBytesUpTo(2_000_000) }?.let { (name ?: getString(R.string.captions)) to it }
                } catch (e: Exception) {
                    Log.w("MainActivity", "No subtitles", e)
                    null
                }
            }
            val used = found != null && app.subtitles.use(track, found.first, found.second)
            if (used) app.desk?.chooseWords(null)
            say(getString(if (used) R.string.captions_used else R.string.captions_file_wrong))
        }
    }

    /** Keeps the picture that is on the screen right now, as large as the video has it. */
    private fun savePicture() = withOldFiles {
        val size = app.player?.videoSize
        val surface = window.decorView.findSurface()
        if (size == null || size.width <= 0 || size.height <= 0 || surface == null || !surface.holder.surface.isValid) {
            say(getString(R.string.frame_failed))
            return@withOldFiles
        }
        val picture = createBitmap((size.width * size.pixelWidthHeightRatio).roundToInt(), size.height)
        PixelCopy.request(surface, picture, { result ->
            lifecycleScope.launch {
                val saved = result == PixelCopy.SUCCESS && withContext(Dispatchers.IO) {
                    val file = File(cacheDir, "video-hook-${SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date())}.jpg")
                    try {
                        file.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 95, it) }
                        MediaSaver(this@MainActivity).savePicture(file)
                        true
                    } catch (e: Exception) {
                        Log.w("MainActivity", "Picture not saved", e)
                        false
                    } finally {
                        file.delete()
                    }
                }
                say(getString(if (saved) R.string.frame_saved else R.string.frame_failed))
            }
        }, Handler(Looper.getMainLooper()))
    }

    private fun View.findSurface(): SurfaceView? = when (this) {
        is SurfaceView -> this
        is ViewGroup -> children.firstNotNullOfOrNull { it.findSurface() }
        else -> null
    }

    private fun filmActions() = FilmActions(
        onSoundLanguage = { app.desk?.chooseSound(it) },
        onWords = { app.desk?.chooseWords(it) },
        onCaptionFile = {
            singing = link.now.value?.track
            pickFile { openCaptions.launch(arrayOf("*/*")) }
        },
        onCaptionDelay = app.subtitles::delay,
        onLouder = { app.louder.value = it },
        onStep = { app.desk?.step(it) },
        onSavePicture = ::savePicture,
        onLoopFrom = { app.desk?.loopFrom() },
        onLoopTo = { app.desk?.loopTo() },
        onLoopOff = { app.desk?.repeat(null) },
    )

    /** Null when there is more. */
    private fun InputStream.readBytesUpTo(most: Int): ByteArray? {
        val bytes = ByteArrayOutputStream()
        val part = ByteArray(16_384)
        while (true) {
            val count = read(part)
            if (count < 0) return bytes.toByteArray()
            bytes.write(part, 0, count)
            if (bytes.size() > most) return null
        }
    }

    private fun edit(files: List<Uri>, name: String?) {
        app.player?.pause()
        startActivity(EditorActivity.begin(this, files, name = name).addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION))
    }

    /** Chooses the files of a new video, which begins with a template, a style of the person's own, or neither. */
    private fun choose(template: String? = null, style: String? = null) {
        wanted = template to style
        chooseFiles.launch(EditorActivity.EVERYTHING)
    }

    private fun albumsActions() = AlbumsActions(
        onNew = { chooseForAlbum.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onCollage = ::beginCollage, onOpen = { startActivity(AlbumActivity.open(this, it)) }, onRemove = app.albums::remove,
    )

    private fun beginCollage() = chooseForCollage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    private fun photosActions() = PhotosActions(
        onNew = { choosePhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onSong = { choosePhotoToSing.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onCollage = ::beginCollage,
        onBatch = { choosePhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onShot = { startActivity(PhotoActivity.open(this, it)) },
        onRemove = app.shots::remove,
        onPhoto = { startActivity(PhotoActivity.begin(this, it.toUri())) },
        onAllow = {
            askedAt = SystemClock.elapsedRealtime()
            askForPhotos.launch(PhonePhotos.PERMISSIONS)
        },
    )

    private fun editorActions() = EditorActions(
        onNew = { choose() },
        onTemplate = { choose(template = it.name) },
        onStyle = { choose(style = it.id) },
        onProject = { startActivity(EditorActivity.open(this, it)) },
        onRemove = { app.projects.remove(it, app.movies.jobOf(it)) },
        onForget = app.projects::forget,
        onFavorite = app.projects::toggleFavorite,
    )

    private fun cut(track: Track) = cut(track, sound = false)

    private fun cut(track: Track, sound: Boolean) {
        app.player?.pause()
        startActivity(CutActivity.intent(this, track, sound).addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION))
    }

    private fun saveBackup(to: Uri) {
        lifecycleScope.launch {
            val backup = Backup(app.playlists.all.value, app.counts.all.value, texts = app.texts.ready().values.toList())
            val saved = withContext(Dispatchers.IO) {
                try {
                    val text = backup.save(System.currentTimeMillis()) { if (it.stream) null else app.pageOf(it) }
                    contentResolver.openOutputStream(to, "wt")?.use { it.write(text.toByteArray()) } != null
                } catch (e: Exception) {
                    // Files can be on services that fail in their own ways.
                    Log.w("MainActivity", "No backup", e)
                    false
                }
            }
            say(getString(if (saved) R.string.backup_saved else R.string.backup_failed))
        }
    }

    private fun restoreBackup(from: Uri) {
        lifecycleScope.launch {
            val songs = withTimeoutOrNull(10_000) { app.songs.music.first { it != PhoneMusic.Loading } }?.let { it.songs + it.hidden + it.recordings }.orEmpty()
            val backup = withContext(Dispatchers.IO) {
                try {
                    contentResolver.openInputStream(from)?.use { it.readBytes().decodeToString() }?.let { text ->
                        Backup.read(text) { track ->
                            if (PhoneSongs.isSong(track.address)) Backup.find(track, songs) else track.takeIf { app.store[it.id.substringBefore('/')] != null }
                        }
                    }
                } catch (e: Exception) {
                    Log.w("MainActivity", "Not a backup", e)
                    null
                }
            }
            if (backup == null) {
                say(getString(R.string.backup_wrong))
                return@launch
            }
            fun count(songs: Int) = resources.getQuantityString(R.plurals.songs_count, songs, songs.toString())
            val added = getString(R.string.backup_restored, count(backup.restore(app.playlists, app.counts, app.texts)))
            say(if (backup.missing == 0) added else "$added ${getString(R.string.backup_missing, count(backup.missing))}")
        }
    }

    private fun say(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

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
        onHide = { folder, hidden ->
            app.songs.hide(folder, hidden)
            place = null
            if (hidden) say(getString(R.string.folder_was_hidden))
        },
        tracks = trackActions(),
        notes = notesActions(),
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
        onCut = { cut(Track.of(it, app.thumbs).first()) },
        onSound = { cut(Track.of(it, app.thumbs).first(), sound = true) },
        onEdit = { item -> edit(item.files.filter { !it.mimeType.startsWith("audio/") }.map { it.uri.toUri() }, item.title) },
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
        onForgetSpeech = app.scribe::forget,
        onForgetPhotos = app.kit::forget,
        onBackup = {
            val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            pickFile { saveBackup.launch("video-hook-$day.json") }
        },
        onRestore = {
            if (app.songs.isAllowed()) {
                pickFile { openBackup.launch(arrayOf("*/*")) }
            } else {
                restoring = true
                askForSongs.launch(PhoneSongs.PERMISSION)
            }
        },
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
        onSleepAfter = app.sleep::after,
        onSleepAfterSongs = app.sleep::afterSongs,
        onSleepAt = app.sleep::at,
        onSleepOff = app.sleep::cancel,
        onSound = app.settings::change,
        onEndless = { change(app.settings.choices.value.copy(endless = it)) },
        onLookForCaptions = app.subtitles::look,
        onCaptions = app.subtitles::choose,
        onFloat = { link.now.value?.shape?.let(::float) },
        onCut = ::cut,
        onEdit = { edit(listOf(it.address.toUri()), it.title) },
        onChoices = ::change,
        onQueue = {
            app.queues.remove(it)
            link.open(it.stopped)
        },
        onForgetQueue = app.queues::remove,
        lyrics = LyricsActions(
            find = app.lyrics::of,
            changes = app.lyrics.changes,
            delay = app.lyrics::delay,
            onDelay = { track, ms -> app.scope.launch { app.lyrics.delay(track, ms) } },
            isOwn = app.lyrics::isOwn,
            onFile = { track ->
                singing = track
                pickFile { openLyrics.launch(arrayOf("*/*")) }
            },
            onForget = { track -> app.scope.launch { app.lyrics.use(track, null) } },
        ),
        film = filmActions(),
        tv = TvActions(app.television::look, app.television::stopLooking, app.television::choose, app.television::leave),
        position = link::position,
        notices = app.notices,
        volume = Dial(
            read = {
                val level = audio.getStreamVolume(AudioManager.STREAM_MUSIC) / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
                if (level < 1f) level else app.louder.value
            },
            write = { level ->
                app.louder.value = level.coerceAtLeast(1f)
                changeVolume(level.coerceAtMost(1f))
            },
            most = 2f,
        ),
        brightness = Dial(
            read = {
                val own = window.attributes.screenBrightness
                if (own >= 0) own else (android.provider.Settings.System.getInt(contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS, 128) / 255f).coerceIn(0f, 1f)
            },
            // At 0 some phones turn the screen off.
            write = { window.attributes = window.attributes.apply { screenBrightness = it.coerceAtLeast(0.01f) } },
        ),
    )

    private val audio by lazy { getSystemService(AudioManager::class.java) }

    private fun changeVolume(level: Float) {
        try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, (level * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).roundToInt(), 0)
        } catch (e: SecurityException) {
            // Some phones don't allow it while they are set not to disturb.
            Log.w("MainActivity", "The volume stays", e)
        }
    }

    private fun pickFile(action: () -> Unit) {
        try {
            action()
        } catch (_: ActivityNotFoundException) {
            say(getString(R.string.no_app_to_open))
        }
    }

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
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_app_to_open, Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        private const val PAGE = "page"
        private const val EDIT_TAB = "edit tab"
        private const val PLACE = "place"
        private const val VIDEO_PLACE = "video_place"
        private const val MOST_WATCHED = 20
        private const val WANTED = "wanted"
        private const val SINGING = "singing"
        private const val PLAYER = "player"
        private const val FULLSCREEN = "fullscreen"
        private const val ACTION_PLAYER = "app.videohook.PLAYER"
        private const val ACTION_DOWNLOADS = "app.videohook.LIBRARY"
        private const val ACTION_TEXT = "app.videohook.TEXT"
        private const val ACTION_PLAY = "app.videohook.PLAY"
        private const val ACTION_SHOW = "app.videohook.SHOW"
        private const val MOST_PLAYED = 50
        private const val EXTRA_URL = "url"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_PICTURE = "picture"

        fun playerIntent(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(ACTION_PLAYER)

        fun downloadsIntent(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(ACTION_DOWNLOADS)

        /** Shows the text of a [recording], or the page where all of them are. */
        fun textIntent(context: Context, recording: Track?): Intent = Intent(context, MainActivity::class.java).setAction(ACTION_TEXT).putExtra(EXTRA_URL, recording?.address)

        /** Shows what is at [url] on the first page. */
        fun showIntent(context: Context, url: String): Intent = Intent(context, MainActivity::class.java).setAction(ACTION_SHOW).putExtra(EXTRA_URL, url)

        /** Plays the video at [url] without downloading it. */
        fun playIntent(context: Context, url: String, title: String?, picture: String?): Intent =
            Intent(context, MainActivity::class.java).setAction(ACTION_PLAY)
                .putExtra(EXTRA_URL, url).putExtra(EXTRA_TITLE, title).putExtra(EXTRA_PICTURE, picture)
    }
}
