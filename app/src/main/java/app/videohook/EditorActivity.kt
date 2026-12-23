package app.videohook

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clipToBounds
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.CompositionPlayer
import androidx.media3.ui.compose.PlayerSurface
import app.videohook.data.DownloadItem
import app.videohook.data.PhoneMusic
import app.videohook.data.PhoneSongs
import app.videohook.data.SavedFile
import app.videohook.data.Settings
import app.videohook.data.Status
import app.videohook.edit.Beats
import app.videohook.edit.Clip
import app.videohook.edit.Cut
import app.videohook.edit.Editor
import app.videohook.edit.Film
import app.videohook.edit.Importer
import app.videohook.edit.Layout
import app.videohook.edit.Project
import app.videohook.edit.Projector
import app.videohook.edit.Projects
import app.videohook.edit.Reel
import app.videohook.edit.Shape
import app.videohook.edit.Song
import app.videohook.edit.Stills
import app.videohook.edit.Style
import app.videohook.edit.Template
import app.videohook.engine.Cutter
import app.videohook.engine.Format
import app.videohook.engine.MediaSaver
import app.videohook.player.Track
import app.videohook.ui.EditorScreen
import app.videohook.ui.EditorScreenActions
import app.videohook.ui.EditorState
import app.videohook.ui.HookTheme
import app.videohook.ui.SongSheet
import app.videohook.ui.Tool
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.ln
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Makes a video out of photos and other videos. Projects are kept as they are changed. */
@OptIn(UnstableApi::class, ExperimentalApi::class)
class EditorActivity : ComponentActivity() {
    private val app get() = application as HookApp
    private val importer by lazy { Importer(this) }
    private val projector by lazy { Projector(applicationContext) }
    private lateinit var id: String
    private var editor: Editor? = null
    private var state by mutableStateOf<EditorState?>(null)
    private var position by mutableLongStateOf(0L)
    private var choosingSong by mutableStateOf(false)

    /** How large the preview is drawn: no larger than it's shown, since phones also have to decode at the same time. */
    private val part by lazy { (resources.displayMetrics.run { minOf(widthPixels, heightPixels) } / 2f / Shape.TALL.width).coerceIn(0.2f, 0.5f) }

    private var player by mutableStateOf<CompositionPlayer?>(null)
    private var film: Film? = null
    private var reel: Reel? = null
    private var mounting: Job? = null
    private var redrawing: Job? = null
    private var redrawWanted = false
    private var failures = 0

    /** Where to stop, while only a part is played to show what a change does. */
    private var showUntil: Long? = null

    /** The beginning of the song was moved, so the clips have to find its beats again. */
    private var songMoved = false
    private var unsaved = false
    private var keeping: Job? = null
    private var listening: Job? = null
    private var saving: Job? = null
    private var saved: SavedFile? = null
    private var afterPermission: (() -> Unit)? = null

    private val askToWrite = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) afterPermission?.invoke() else say(R.string.error_storage_permission)
        afterPermission = null
    }
    private val askForSongs = registerForActivityResult(ActivityResultContracts.RequestPermission()) { app.songs.refresh() }
    private val chooseMore = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { files -> if (files.isNotEmpty()) add(files) }
    private val chooseOther = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::replace) }
    private val chooseSong = registerForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) {
            importer.keepAccess(file)
            use(Track(file.toString(), file.toString(), stream = false, title = nameOf(file), author = ""))
        }
    }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        id = savedInstanceState?.getString(EXTRA_PROJECT) ?: intent.getStringExtra(EXTRA_PROJECT) ?: Projects.newId()
        app.player?.pause()
        val known = app.projects[id]
        val files = IntentCompat.getParcelableArrayListExtra(intent, EXTRA_FILES, Uri::class.java).orEmpty()
        state = EditorState(Project(id), busy = R.string.editor_opening)
        lifecycleScope.launch { if (known != null) open(known, savedInstanceState?.getLong(POSITION) ?: 0) else begin(files) }
        lifecycleScope.launch {
            while (true) {
                delay(33)
                follow()
            }
        }
        setContent { HookTheme { Screen() } }
    }

    @Composable
    private fun Screen() {
        val shown = state ?: return
        val styles by app.projects.styles.collectAsStateWithLifecycle()
        val favorites by app.projects.favorites.collectAsStateWithLifecycle()
        val actions = remember { actions() }
        BackHandler(saving?.isActive == true && shown.saving != null) {}
        EditorScreen(shown, styles, { position }, actions, favorites) { modifier -> player?.let { PlayerSurface(it, modifier.clipToBounds()) } }
        if (choosingSong) {
            val music by app.songs.music.collectAsStateWithLifecycle()
            val items by app.store.items.collectAsStateWithLifecycle()
            val songs = remember(music, items) {
                val downloaded = items.filter { it.status == Status.DONE && it.files.firstOrNull()?.mimeType?.startsWith("audio/") == true }.flatMap { Track.of(it, app.thumbs) }
                (downloaded + (music as? PhoneMusic.Ready)?.songs.orEmpty().map { it.track }).distinctBy { it.address }
            }
            SongSheet(
                songs, onPick = ::use, onFile = { chooseSong.launch(arrayOf("audio/*", "video/*")) },
                onAllow = if (music is PhoneMusic.NotAllowed) ({ askForSongs.launch(PhoneSongs.PERMISSION) }) else null, onClose = { choosingSong = false },
            )
        }
    }

    override fun onStart() {
        super.onStart()
        mount(0)
    }

    override fun onStop() {
        super.onStop()
        letGo()
        keep()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(EXTRA_PROJECT, id)
        outState.putLong(POSITION, position)
    }

    // Opening

    private suspend fun begin(files: List<Uri>) {
        val clips = importer.clips(files, app.projects.photosOf(id))
        if (clips.isEmpty()) {
            say(R.string.editor_nothing)
            return finish()
        }
        if (clips.size < files.size) say(R.string.editor_missing)
        val plain = Project(id, intent.getStringExtra(EXTRA_NAME).orEmpty(), clips = clips)
        val template = Template.named(intent.getStringExtra(EXTRA_TEMPLATE))
        val style = app.projects.styles.value.find { it.id == intent.getStringExtra(EXTRA_STYLE) }
        unsaved = true
        start(
            when {
                template != null -> template.on(plain, ::getString)
                style != null -> style.on(plain)
                else -> plain.copy(shape = shapeOf(clips.first()))
            },
        )
        toggle()
    }

    private suspend fun open(known: Project, at: Long) {
        val present = importer.present(known)
        if (present.clips.isEmpty()) {
            say(R.string.editor_nothing)
            return finish()
        }
        if (present != known) say(R.string.editor_missing)
        position = at.coerceIn(0, present.lengthMs)
        start(present)
    }

    private fun start(project: Project) {
        editor = Editor(project)
        state = EditorState(project, clip = project.clipAt(position))
        mount(0)
    }

    /** The one that is most like [clip], for a video that has no template yet. */
    private suspend fun shapeOf(clip: Clip): Shape {
        val picture = Stills.of(this, clip) ?: return Shape.TALL
        return Shape.entries.minBy { abs(ln(it.ratio * picture.height / picture.width)) }
    }

    // Watching

    /** Prepares what is shown, a moment after the last change that needs it. */
    private fun mount(afterMs: Long) {
        mounting?.cancel()
        mounting = lifecycleScope.launch {
            delay(afterMs)
            val project = editor?.project ?: return@launch
            if (project.clips.isEmpty() || state?.saving != null || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@launch
            val cards = withContext(Dispatchers.Default) { projector.cards(project, part) }
            val next = projector.film(project, part, smooth = true, cards)
            val shown = player ?: newPlayer()
            film = next
            reel = Reel.of(project)
            position = position.coerceIn(0, project.lengthMs)
            shown.setComposition(next.composition, position.coerceAtMost(project.lengthMs - 1).coerceAtLeast(0))
            // It may have failed right there, and is prepared again by then.
            if (player !== shown) return@launch
            shown.prepare()
            // Something may have changed while the cards were cut.
            redraw()
        }
    }

    private fun newPlayer(): CompositionPlayer {
        val sound = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
        return CompositionPlayer.Builder(this).setAudioAttributes(sound, true).build().also {
            it.addListener(Watcher(it))
            it.playWhenReady = state?.playing == true
            player = it
        }
    }

    private fun letGo() {
        mounting?.cancel()
        redrawing?.cancel()
        redrawing = null
        val old = player ?: return
        player = null
        film = null
        reel = null
        old.release()
        update { it.copy(playing = false) }
    }

    private inner class Watcher(private val watched: CompositionPlayer) : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (watched !== this@EditorActivity.player) return
            if (watched.playbackState == Player.STATE_ENDED) {
                watched.pause()
                position = editor?.project?.lengthMs ?: 0
            }
            val playing = watched.playWhenReady
            if (state?.playing != playing) update { it.copy(playing = playing) }
            if (saving?.isActive != true) keepScreenOn(playing)
        }

        override fun onPlayerError(error: PlaybackException) {
            if (watched !== this@EditorActivity.player) return
            Log.w(TAG, "The preview stopped", error)
            val playing = watched.playWhenReady
            letGo()
            // Phones lend their video decoders to one app at a time, and it can be a matter of a moment.
            if (++failures <= 3) {
                update { it.copy(playing = playing) }
                mount(400L * failures)
            } else {
                update { it.copy(broken = true) }
            }
        }
    }

    private fun follow() {
        val shown = player ?: return
        val project = editor?.project ?: return
        if (!shown.isPlaying) return
        val at = shown.currentPosition.coerceIn(0, project.lengthMs)
        position = at
        if (at > 1_500) failures = 0
        val until = showUntil
        if (until == null) {
            val clip = project.clipAt(at)
            if (clip != state?.clip) update { it.copy(clip = clip) }
        } else if (at >= until) {
            shown.pause()
            state?.let { seek(stillOf(project, it.clip)) }
        }
    }

    /** Draws the picture that is shown again. Players only do that when they go somewhere else. */
    private fun redraw() {
        redrawWanted = true
        if (redrawing?.isActive == true) return
        redrawing = lifecycleScope.launch {
            while (redrawWanted) {
                redrawWanted = false
                val shown = player ?: break
                if (!shown.playWhenReady) shown.seekTo(position.coerceIn(0, last()).let { if (it == shown.currentPosition) (if (it > 0) it - 1 else 1) else it })
                delay(90)
            }
        }
    }

    private fun last() = ((editor?.project?.lengthMs ?: 0) - 1).coerceAtLeast(0)

    private fun seek(ms: Long) {
        showUntil = null
        position = ms.coerceIn(0, last())
        if (state?.playing == true) player?.seekTo(position) else redraw()
    }

    private fun toggle() {
        val shown = state ?: return
        showUntil = null
        if (shown.playing) {
            player?.pause()
            update { it.copy(playing = false) }
            return
        }
        app.player?.pause()
        if (position >= last() - 60) {
            position = 0
            player?.seekTo(0)
        }
        update { it.copy(playing = true) }
        player?.play()
    }

    /** Plays what is around the beginning of the chosen clip. */
    private fun show() {
        val project = editor?.project ?: return
        val clip = state?.clip ?: return
        if (clip !in project.clips.indices) return
        position = (project.starts[clip] - 700).coerceAtLeast(0)
        showUntil = minOf(project.starts[clip + 1] - 40, project.starts[clip] + 2_500)
        update { it.copy(playing = true) }
        player?.run {
            seekTo(position)
            play()
        }
    }

    /** A moment of the clip at [index] when it can be seen well. */
    private fun stillOf(project: Project, index: Int): Long {
        val clip = project.clips.getOrNull(index) ?: return 0
        return project.starts[index] + if (index == 0 || clip.cut == Cut.NONE) minOf(clip.shownMs / 3, 200) else minOf(clip.cut.ms + 60L, clip.shownMs / 2)
    }

    // Changing

    private fun update(change: (EditorState) -> EditorState) {
        state = state?.let(change)
    }

    private fun change(topic: Any? = null, change: (Project) -> Project) {
        if (editor?.change(topic, change) == true) changed()
    }

    private fun changed() {
        val now = editor ?: return
        val project = now.project
        update {
            it.copy(
                project = project, canUndo = now.canUndo, canRedo = now.canRedo, broken = false,
                clip = it.clip.coerceIn(0, (project.clips.size - 1).coerceAtLeast(0)), words = it.words?.takeIf { at -> at in project.words.indices },
            )
        }
        position = position.coerceIn(0, project.lengthMs)
        val stage = film?.stage
        when {
            stage == null || Reel.of(project) != reel -> mount(250)
            // The colors are part of the cards.
            project.layout != Layout.FULL && (project.look != stage.project.look || project.strength != stage.project.strength) -> mount(250)
            else -> {
                stage.project = project
                redraw()
            }
        }
        unsaved = true
        keeping?.cancel()
        keeping = lifecycleScope.launch {
            delay(1_500)
            keep()
        }
    }

    private fun keep() {
        val project = editor?.project ?: return
        if (!unsaved) return
        unsaved = false
        app.projects.save(project)
    }

    private fun settle() {
        if (songMoved) {
            songMoved = false
            // Belongs to the same change, so that it's taken back with it.
            if (editor?.project?.onBeat == true) change(SONG_FROM) { it.toBeat() }
        }
        editor?.settle()
    }

    /** Starts a new look from its beginning. */
    private fun apply(change: (Project) -> Project) {
        failures = 0
        editor?.settle()
        change(null, change)
        position = 0
        showUntil = null
        update { it.copy(clip = 0, words = null, playing = true) }
        player?.playWhenReady = true
        mount(0)
        val project = editor?.project ?: return
        if (project.onBeat) project.song?.let { if (it.beats.isEmpty()) listen(it) }
    }

    private fun add(files: List<Uri>) = import(files) { clips ->
        val at = state?.clip ?: 0
        change { it.insert(at, clips) }
        update { it.copy(clip = at + 1) }
        editor?.project?.let { seek(stillOf(it, at + 1)) }
    }

    private fun replace(file: Uri) = import(listOf(file)) { clips ->
        val at = state?.clip ?: 0
        change { project ->
            project.change(at) { old ->
                val new = clips.first()
                val styled = new.copy(motion = old.motion, cut = old.cut, fill = old.fill)
                (if (new.photo) styled else styled.copy(speed = old.speed, pace = old.pace, volume = if (old.photo) 1f else old.volume)).lasting(old.shownMs)
            }
        }
    }

    private fun import(files: List<Uri>, use: (List<Clip>) -> Unit) {
        update { it.copy(busy = R.string.editor_opening) }
        lifecycleScope.launch {
            try {
                val clips = importer.clips(files, app.projects.photosOf(id))
                if (clips.isEmpty()) say(R.string.editor_nothing) else use(clips)
                if (clips.isNotEmpty() && clips.size < files.size) say(R.string.editor_missing)
            } finally {
                update { it.copy(busy = null) }
            }
        }
    }

    private fun split() {
        val before = editor?.project ?: return
        change { it.split(position) }
        if (editor?.project === before) say(R.string.clip_split_failed) else update { it.copy(clip = before.clipAt(position) + 1) }
    }

    // Sound

    private fun nameOf(file: Uri): String =
        contentResolver.query(file, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }?.substringBeforeLast('.').orEmpty()

    private fun use(track: Track) {
        choosingSong = false
        lifecycleScope.launch {
            val length = try {
                withContext(Dispatchers.IO) { importer.lengthOf(track.address.toUri()) }
            } catch (e: Exception) {
                Log.w(TAG, "Can't play ${track.address}", e)
                null
            } ?: return@launch say(R.string.editor_nothing)
            val song = Song(track.address, track.title, length)
            val first = editor?.project?.song == null
            val quiet = first && Template.named(editor?.project?.template)?.sound == false
            change { project -> project.copy(song = song, clips = if (quiet) project.clips.map { it.copy(volume = if (it.photo) it.volume else 0f) } else project.clips) }
            if (editor?.project?.onBeat == true) listen(song)
        }
    }

    /** Finds the beats of [song], and lets the clips follow them. */
    private fun listen(song: Song) {
        listening?.cancel()
        listening = lifecycleScope.launch {
            update { it.copy(busy = R.string.editor_listening) }
            try {
                val beats = Beats.of(this@EditorActivity, song.address)
                if (beats.isEmpty()) {
                    say(R.string.editor_no_beat)
                    change { it.copy(onBeat = false) }
                } else {
                    change { project -> if (project.song?.address == song.address) project.copy(song = project.song.copy(beats = beats), onBeat = true).toBeat() else project }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Can't listen to ${song.address}", e)
                say(R.string.editor_no_beat)
                change { it.copy(onBeat = false) }
            } finally {
                update { it.copy(busy = null) }
            }
        }
    }

    private fun onBeat(on: Boolean) {
        val song = editor?.project?.song ?: return
        when {
            !on -> change { it.copy(onBeat = false) }
            song.beats.isEmpty() -> listen(song)
            else -> change { it.copy(onBeat = true).toBeat() }
        }
    }

    // Saving

    /** Only Android 9 and older ask before saving. */
    private fun whenAllowed(action: () -> Unit) {
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.P || ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) {
            action()
        } else {
            afterPermission = action
            askToWrite.launch(permission)
        }
    }

    private fun save() {
        val project = editor?.project ?: return
        if (saving?.isActive == true) return
        keep()
        // The preview holds on to decoders that are needed now.
        letGo()
        update { it.copy(saving = 0f) }
        keepScreenOn(true)
        saving = lifecycleScope.launch {
            val folder = File(cacheDir, "cut/${UUID.randomUUID()}")
            try {
                val name = title(project)
                val file = File(folder.apply { mkdirs() }, "${CutActivity.fileName(name)}.mp4")
                val cards = withContext(Dispatchers.Default) { projector.cards(project, 1f) }
                val whole = projector.film(project, 1f, smooth = false, cards)
                Cutter(this@EditorActivity).write(whole.composition, file) { done -> update { it.copy(saving = done) } }
                val done = withContext(Dispatchers.IO) { MediaSaver(this@EditorActivity, app.settings.choices.value.place).save(file) }
                list(done, name, project, file)
                saved = done
                update { it.copy(saved = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Encoders and storage each have their own ways to fail.
                Log.w(TAG, "No video", e)
                say(R.string.editor_failed)
            } finally {
                folder.deleteRecursively()
                keepScreenOn(false)
                update { it.copy(saving = null) }
                mount(100)
            }
        }
    }

    private fun title(project: Project): String {
        val words = project.name.ifEmpty { project.words.firstOrNull { it.text.isNotBlank() }?.text.orEmpty() }.replace(Regex("\\s+"), " ").trim()
        return words.take(60).ifEmpty { getString(R.string.editor_untitled) }
    }

    private suspend fun list(done: SavedFile, name: String, project: Project, file: File) {
        val item = DownloadItem(
            UUID.randomUUID().toString(), url = "", Format.VIDEO_BEST, Status.DONE, title = name, files = listOf(done), addedAt = System.currentTimeMillis(),
            seconds = ((project.lengthMs + 500) / 1000).toInt().coerceAtLeast(1),
        )
        withContext(Dispatchers.IO) { app.thumbs.saveFrom(file, item.id) }
        app.store.add(item)
    }

    private fun keepScreenOn(on: Boolean) =
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

    private fun say(text: Int) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private fun actions() = EditorScreenActions(
        onBack = ::finish,
        onUndo = { editor?.undo(); changed() },
        onRedo = { editor?.redo(); changed() },
        onSave = { whenAllowed(::save) },
        onStop = { saving?.cancel() },
        onShare = { saved?.let { startActivity(Files.shareIntent(listOf(it))) } },
        onDone = { update { it.copy(saved = false) } },
        onRetry = {
            failures = 0
            update { it.copy(broken = false) }
            mount(0)
        },
        onToggle = ::toggle,
        onSeek = { ms ->
            seek(ms)
            editor?.project?.let { project -> update { it.copy(clip = project.clipAt(position)) } }
        },
        onTool = { tool -> update { it.copy(tool = tool) } },
        onClip = { index ->
            if (state?.playing == true) toggle()
            update { it.copy(clip = index) }
            editor?.project?.let { seek(stillOf(it, index)) }
        },
        onWords = { index ->
            update { it.copy(words = index, tool = Tool.WORDS) }
            val project = editor?.project
            val time = index?.let { project?.words?.getOrNull(it) }?.let { project!!.time(it) }
            if (time != null && !time.isEmpty() && position !in time) seek(time.first + minOf(900, (time.last - time.first) / 2))
        },
        onChange = { topic, change ->
            if (topic == SONG_FROM) songMoved = true
            change(topic, change)
        },
        onShow = ::show,
        onSettle = ::settle,
        onSplit = ::split,
        onAdd = { chooseMore.launch(EVERYTHING) },
        onReplace = { chooseOther.launch(EVERYTHING) },
        onTemplate = { template -> apply { if (template == null) it.plain() else template.on(it, ::getString) } },
        onStyle = { style -> apply { style.on(it) } },
        onKeep = { name ->
            editor?.project?.let { app.projects.keep(name, it) }
            say(R.string.template_kept)
        },
        onSong = {
            app.songs.refresh()
            choosingSong = true
        },
        onBeat = ::onBeat,
    )

    companion object {
        private const val TAG = "EditorActivity"
        private const val EXTRA_PROJECT = "project"
        private const val EXTRA_FILES = "files"
        private const val EXTRA_TEMPLATE = "template"
        private const val EXTRA_STYLE = "style"
        private const val EXTRA_NAME = "name"
        private const val POSITION = "position"
        private const val SONG_FROM = "song from"

        /** Photos and videos, in the order they are tapped where Android can do that. */
        val EVERYTHING: PickVisualMediaRequest = PickVisualMediaRequest.Builder().setMediaType(ActivityResultContracts.PickVisualMedia.ImageAndVideo).setOrderedSelection(true).build()

        fun open(context: Context, project: String): Intent = Intent(context, EditorActivity::class.java).putExtra(EXTRA_PROJECT, project)

        /** Begins with [files], and with a [Template] or a [Style] of the person's own when there is one. */
        fun begin(context: Context, files: List<Uri>, template: String? = null, style: String? = null, name: String? = null): Intent =
            Intent(context, EditorActivity::class.java).putParcelableArrayListExtra(EXTRA_FILES, ArrayList(files))
                .putExtra(EXTRA_TEMPLATE, template).putExtra(EXTRA_STYLE, style).putExtra(EXTRA_NAME, name)
    }
}
