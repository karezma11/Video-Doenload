package app.videohook

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import androidx.media3.common.Player
import app.videohook.album.Albums
import app.videohook.data.DownloadItem
import app.videohook.data.DownloadStore
import app.videohook.data.History
import app.videohook.data.LastQueue
import app.videohook.data.LyricsFinder
import app.videohook.data.OwnSubtitles
import app.videohook.data.PhonePhotos
import app.videohook.data.PhoneSongs
import app.videohook.data.PhoneVideos
import app.videohook.data.PlayCounts
import app.videohook.data.Playlists
import app.videohook.data.Queues
import app.videohook.data.Settings
import app.videohook.data.Spots
import app.videohook.data.Status
import app.videohook.data.Tags
import app.videohook.data.Thumbs
import app.videohook.data.Transcripts
import app.videohook.data.Vault
import app.videohook.data.Web
import app.videohook.data.withoutRecordings
import app.videohook.edit.Projects
import app.videohook.engine.DownloadEngine
import app.videohook.engine.Format
import app.videohook.engine.Streams
import app.videohook.lan.Computers
import app.videohook.lan.Lan
import app.videohook.lan.LanBrowser
import app.videohook.photo.Kit
import app.videohook.photo.Shots
import app.videohook.player.Film
import app.videohook.player.FilmDesk
import app.videohook.player.Loudness
import app.videohook.player.OnAir
import app.videohook.player.Similar
import app.videohook.player.SleepTimer
import app.videohook.player.Sponsors
import app.videohook.player.Track
import app.videohook.update.AppUpdater
import app.videohook.widget.PlayerWidget
import java.io.File
import java.util.UUID
import app.videohook.speech.Scribe
import app.videohook.tv.Television
import app.videohook.tv.TvFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HookApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    lateinit var store: DownloadStore
        private set
    lateinit var engine: DownloadEngine
        private set
    lateinit var streams: Streams
        private set
    lateinit var finder: Finder
        private set
    lateinit var updater: AppUpdater
        private set
    private var updateDownload: Job? = null
    private var filled = false

    lateinit var songs: PhoneSongs
        private set
    lateinit var videos: PhoneVideos
        private set
    lateinit var photos: PhonePhotos
        private set
    lateinit var lan: Lan
        private set
    lateinit var network: LanBrowser
        private set
    lateinit var television: Television
        private set
    lateinit var vault: Vault
        private set
    lateinit var playlists: Playlists
        private set
    lateinit var history: History
        private set
    lateinit var counts: PlayCounts
        private set
    lateinit var spots: Spots
        private set
    lateinit var lastQueue: LastQueue
        private set
    lateinit var queues: Queues
        private set
    lateinit var loudness: Loudness
        private set
    lateinit var projects: Projects
        private set
    lateinit var movies: MovieSaver
        private set
    lateinit var shots: Shots
        private set
    lateinit var albums: Albums
        private set

    /** What the smarter tools for photos need. */
    val kit by lazy { Kit(this, scope) }
    lateinit var similar: Similar
        private set
    lateinit var lyrics: LyricsFinder
        private set
    lateinit var subtitles: Subtitles
        private set
    val scribe by lazy { Scribe(this, scope) }

    /** Downloads what [scribe] needs. Unlike its own function, this one lets it go on when the app is left. */
    fun fetchModel() {
        scribe.fetch()
        if (scribe.model.value is Scribe.Model.Coming) WritingService.start(this)
    }

    /** What was said in recordings. */
    val texts by lazy { Transcripts(File(filesDir, "texts"), scope) }
    val writer by lazy { NoteWriter(texts, scribe.model, scope, write = { address, onProgress -> scribe.write(address, onProgress = onProgress) }, onStart = { WritingService.start(this) }) }
    val sponsors = Sponsors()
    val sleep = SleepTimer()
    val sound get() = settings.sound

    /** The player itself, only while its service runs. */
    var player: Player? = null

    /** For what only the player itself can do, and what it says about the file that plays. */
    var desk: FilmDesk? = null
    val film = MutableStateFlow(Film())

    /** How many times as loud as the file says. Nobody wants that to stay for the next day. */
    val louder = MutableStateFlow(1f)

    /** Set by the player's service, for everything outside of the app's own screens. */
    val onAir = MutableStateFlow<OnAir?>(null)

    private val _notices = MutableSharedFlow<Notice>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val notices: SharedFlow<Notice> = _notices.asSharedFlow()
    private var forgetting: Job? = null

    lateinit var suggestions: Suggestions
        private set
    lateinit var settings: Settings
        private set
    lateinit var thumbs: Thumbs
        private set
    lateinit var wifi: WifiWatch
        private set

    /** False while the person wants to wait for Wi-Fi and there is none. */
    lateinit var mayDownload: StateFlow<Boolean>
        private set

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        thumbs = Thumbs(File(filesDir, "thumbs"))
        wifi = WifiWatch(this)
        mayDownload = combine(settings.choices, wifi.connected) { choices, onWifi -> onWifi || !choices.wifiOnly }
            .stateIn(scope, SharingStarted.Eagerly, wifi.connected.value || !settings.choices.value.wifiOnly)
        store = DownloadStore(File(filesDir, "downloads.json"), scope)
        engine = DownloadEngine(this)
        streams = Streams(scope, look = engine::look)
        finder = Finder(scope, look = streams::find, search = engine::search, list = engine::playlist)
        songs = PhoneSongs(this, scope)
        videos = PhoneVideos(this, scope)
        photos = PhonePhotos(this, scope)
        val computers = Computers(File(filesDir, "computers.json"), scope)
        lan = Lan(computers)
        network = LanBrowser(lan, computers, scope)
        vault = Vault(this, File(filesDir, "private"), scope)
        scope.launch { vault.tidy() }
        playlists = Playlists(File(filesDir, "playlists.json"), scope)
        history = History(File(filesDir, "history.json"), scope)
        counts = PlayCounts(File(filesDir, "counts.json"), scope)
        spots = Spots(File(filesDir, "spots.json"), scope)
        lastQueue = LastQueue(filesDir, scope)
        queues = Queues(File(filesDir, "queues.json"), scope)
        loudness = Loudness(File(filesDir, "loudness.json"), scope) { Loudness.measure(this, it) }
        projects = Projects(File(filesDir, "edit"), scope)
        movies = MovieSaver(this)
        shots = Shots(File(filesDir, "photos"), scope)
        albums = Albums(File(filesDir, "albums"), scope)
        lyrics = LyricsFinder(File(filesDir, "lyrics"), inside = { if (it.stream) null else Tags.lyrics(this, it.address) })
        subtitles = Subtitles(scope, ask = { engine.captions(it, CAPTION_LANGUAGES) }, read = Web::text, own = OwnSubtitles(File(filesDir, "subtitles")), beside = ::wordsBeside)
        television = Television(this, scope, files = { TvFiles(this, streams, lan, it) }, words = { track -> subtitles.state.value.takeIf { it.track?.key == track.key }?.run { cues.map { it.copy(fromMs = (it.fromMs + delayMs).coerceAtLeast(0), toMs = (it.toMs + delayMs).coerceAtLeast(0)) } }.orEmpty() })
        similar = Similar(related = engine::relatedQuietly, search = engine::searchQuietly, source = ::pageOf)
        suggestions = Suggestions(
            File(filesDir, "suggestions.json"), scope,
            related = engine::relatedQuietly, search = engine::searchQuietly, words = ::suggestionWords,
            played = { history.tracks.value.withoutRecordings(songs.music.value) },
            liked = { playlists[Playlists.FAVORITES]!!.tracks.withoutRecordings(songs.music.value) },
        )
        updater = AppUpdater(this)
        Notifications.createChannels(this)
        PlayerWidget.follow(this)
    }

    /** The player's screen can still be on its way when this comes, but it shouldn't come up much later. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun tell(notice: Notice) {
        _notices.tryEmit(notice)
        forgetting?.cancel()
        forgetting = scope.launch {
            delay(3_000)
            _notices.resetReplayCache()
        }
    }

    /** Only the network can be asked for a file that lies next to another one. Android doesn't show those on the phone. */
    private suspend fun wordsBeside(track: Track): Pair<String, ByteArray>? =
        track.address.toUri().takeIf { it.scheme == Lan.SCHEME }?.let { withContext(Dispatchers.IO) { lan.beside(it) } }

    /** The page that a saved file was downloaded from. Videos that were made here have none. */
    fun pageOf(track: Track): String? = if (track.stream) track.address else store[track.id.substringBefore('/')]?.url?.ifEmpty { null }

    /** For songs on the phone that are gone, or say something else about themselves now. [change] gives null for the ones that are gone. */
    fun correct(change: (Track) -> Track?) {
        playlists.correct(change)
        history.correct(change)
        counts.correct(change)
        spots.correct(change)
        writer.correct(change)
        texts.correct(change)
    }

    /** Read again each time, since the language can change while the app runs. */
    private fun suggestionWords(reason: Reason, about: String?): String = Settings.applied(this).run {
        when (reason) {
            Reason.ARTIST -> getString(R.string.suggest_artist_words, about)
            Reason.CALM -> getString(R.string.suggest_calm_words)
            Reason.CLASSIC -> getString(R.string.suggest_classic_words)
            else -> getString(R.string.suggest_new_words)
        }
    }

    /** Gives the names in Android's own settings the language that was just chosen. */
    fun refreshTexts() = Notifications.createChannels(Settings.applied(this))

    /** Adds pictures and lengths to what was saved before the app kept them, and drops pictures nobody uses. */
    fun fillLibrary() {
        if (filled) return
        filled = true
        scope.launch(Dispatchers.IO) {
            val items = store.items.value
            (thumbs.ready.value - items.map { it.id }.toSet()).forEach(thumbs::remove)
            items.filter { it.status == Status.DONE && it.files.isNotEmpty() }.forEach { item ->
                val file = item.files.first().uri.toUri()
                if (item.id !in thumbs.ready.value) thumbs.saveFrom(this@HookApp, file, item.id)
                if (item.seconds == null) {
                    Thumbs.seconds(this@HookApp, file)?.let { found -> store.change(item.id) { it.copy(seconds = found) } }
                }
            }
        }
    }

    /** Gets the engine ready ahead of the first download. Failures show up again when downloading. */
    fun warmUp() {
        scope.launch {
            try {
                engine.prepare()
            } catch (e: Exception) {
                Log.e("HookApp", "Could not prepare the engine", e)
            }
        }
    }

    fun updateEngine() {
        scope.launch {
            try {
                engine.updateNow()
            } catch (e: Exception) {
                Log.e("HookApp", "Could not update the engine", e)
            }
        }
    }

    fun checkForAppUpdate(always: Boolean) {
        scope.launch { if (always) updater.check() else updater.checkOnOpen() }
    }

    fun downloadAppUpdate() {
        if (updateDownload?.isActive != true) updateDownload = scope.launch { updater.download() }
    }

    fun stopAppUpdate() {
        updateDownload?.cancel()
    }

    /** They are downloaded in the order of [wanted]. */
    fun download(wanted: List<Wanted>, format: Format) {
        val now = System.currentTimeMillis()
        store.add(wanted.map { DownloadItem(UUID.randomUUID().toString(), it.url, format, title = it.title, seconds = it.seconds, addedAt = now) })
        DownloadService.start(this)
    }

    /** Continues a paused download from where it stopped, or tries a failed one again. */
    fun resume(id: String) {
        store.change(id) { if (it.isActive) it else it.copy(status = Status.QUEUED, failure = null, failureDetail = null) }
        DownloadService.start(this)
    }

    fun pause(id: String) = stop(id, Status.PAUSED)

    fun cancel(id: String) = stop(id, Status.CANCELED)

    private fun stop(id: String, status: Status) {
        store.change(id) { if (it.isActive || it.status == Status.PAUSED) it.copy(status = status, processing = false) else it }
        scope.launch(Dispatchers.IO) {
            engine.cancel(id)
            if (status == Status.CANCELED) workFolder(id).deleteRecursively()
        }
    }

    /** Takes the item off the list. The saved files stay on the phone unless [withFiles]. */
    fun remove(id: String, withFiles: Boolean = false) {
        val item = store[id] ?: return
        store.remove(id)
        if (withFiles) {
            playlists.forget(id)
            history.forget(id)
            counts.forget(id)
            spots.correct { track -> track.takeUnless { it.id.substringBefore('/') == id } }
        }
        scope.launch(Dispatchers.IO) {
            thumbs.remove(id)
            workFolder(id).deleteRecursively()
            if (withFiles) item.files.forEach { Files.delete(this@HookApp, it) }
        }
    }

    /** Where the parts of a download wait until they make a whole file. */
    fun workFolder(id: String) = File(filesDir, "work/$id")

    private companion object {
        val CAPTION_LANGUAGES = listOf("ar", "en")
    }
}
