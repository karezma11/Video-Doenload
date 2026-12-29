package app.videohook

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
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
import androidx.compose.runtime.LaunchedEffect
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
import app.videohook.data.PhoneMusic
import app.videohook.data.PhoneSongs
import app.videohook.data.Settings
import app.videohook.data.SongNames
import app.videohook.data.Status
import app.videohook.edit.Bands
import app.videohook.edit.Beats
import app.videohook.edit.Clip
import app.videohook.edit.Cut
import app.videohook.edit.Dress
import app.videohook.edit.Editor
import app.videohook.edit.Film
import app.videohook.edit.Importer
import app.videohook.edit.Layer
import app.videohook.edit.Layout
import app.videohook.edit.Noise
import app.videohook.edit.Project
import app.videohook.edit.Projector
import app.videohook.edit.Projects
import app.videohook.edit.Recorder
import app.videohook.edit.Reel
import app.videohook.edit.Screen
import app.videohook.edit.Shape
import app.videohook.edit.Silences
import app.videohook.edit.Song
import app.videohook.edit.SongPhoto
import app.videohook.edit.SongTemplate
import app.videohook.edit.Sound
import app.videohook.edit.Speech
import app.videohook.edit.Spot
import app.videohook.edit.Stage
import app.videohook.edit.Stills
import app.videohook.edit.Style
import app.videohook.edit.Template
import app.videohook.edit.letters
import app.videohook.edit.sings
import app.videohook.edit.spoken
import app.videohook.edit.sung
import app.videohook.edit.without
import app.videohook.player.Track
import app.videohook.speech.Scribe
import app.videohook.ui.CropScreen
import app.videohook.ui.EditorScreen
import app.videohook.ui.EditorScreenActions
import app.videohook.ui.EditorState
import app.videohook.ui.HookTheme
import app.videohook.ui.NoiseSheet
import app.videohook.ui.SaveSheet
import app.videohook.ui.SilenceDialog
import app.videohook.ui.SongSheet
import app.videohook.ui.SpeechModelSheet
import app.videohook.ui.StickerSheet
import app.videohook.ui.Tool
import app.videohook.ui.asClip
import app.videohook.ui.withLayer
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.abs
import kotlin.math.ln
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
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
    private val projector by lazy { Projector(applicationContext, app.kit) }
    private lateinit var id: String
    private var editor: Editor? = null

    /** Done as soon as there is an [editor]. What was picked can arrive before that when Android had closed the app meanwhile. */
    private val opened = CompletableDeferred<Unit>()
    private var state by mutableStateOf<EditorState?>(null)
    private var position by mutableLongStateOf(0L)
    private var sheet by mutableStateOf<Sheet?>(null)

    /** What the person chooses from, over the editor. */
    private sealed interface Sheet {
        /** A song that plays under all of it, or one more sound. */
        data class Music(val alone: Boolean) : Sheet
        data object Stickers : Sheet
        data object Noises : Sheet
        data class Save(val possible: List<Quality>) : Sheet

        /** Before speech can be written down for the first time. */
        data object Model : Sheet

        /** The [picture] of the layer at this place, or of the clip without one. */
        class Crop(val layer: Int?, val picture: Bitmap, val dress: Dress) : Sheet

        /** The [clip] at [index], and how loud it is. */
        class Silence(val index: Int, val clip: Clip, val loudness: FloatArray) : Sheet
    }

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
    private var afterPermission: (() -> Unit)? = null

    private val askToWrite = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) afterPermission?.invoke() else say(R.string.error_storage_permission)
        afterPermission = null
    }
    private val askToNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private val askToHear = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) record() else say(R.string.sound_record_allow) }
    private val askForSongs = registerForActivityResult(ActivityResultContracts.RequestPermission()) { app.songs.refresh() }
    private val chooseMore = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { files -> if (files.isNotEmpty()) add(files) }
    private val chooseOther = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::replace) }
    private val chooseSongFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        file?.let { use(trackOf(it), alone = true) }
    }
    private val chooseSound = registerForActivityResult(ActivityResultContracts.OpenDocument()) { file -> file?.let { use(trackOf(it), alone = false) } }
    private val chooseVideoSound = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { file ->
        file?.let { video -> addSound(Sound.Kind.VIDEO, "") { importer.keepAccess(video); video } }
    }
    private val chooseLayer = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::addLayer) }
    private val chooseBehind = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::putBehind) }

    private val recorder by lazy { Recorder(this) }

    /** Where the recording begins in the video, and when that was. */
    private var recordedAt = 0L
    private var recordedSince = 0L

    /** How long it was recorded before the video began to move. Null until it does. */
    private var recordedLead: Long? = null
    private var sample: MediaPlayer? = null

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        id = savedInstanceState?.getString(EXTRA_PROJECT) ?: intent.getStringExtra(EXTRA_PROJECT) ?: Projects.newId()
        app.player?.pause()
        val known = app.projects[id]
        val files = IntentCompat.getParcelableArrayListExtra(intent, EXTRA_FILES, Uri::class.java).orEmpty()
        state = EditorState(Project(id), busy = R.string.editor_opening)
        lifecycleScope.launch { if (known != null) open(known, savedInstanceState?.getLong(POSITION) ?: 0, savedInstanceState?.getInt(CLIP, -1) ?: -1) else begin(files) }
        lifecycleScope.launch {
            while (true) {
                delay(33)
                follow()
            }
        }
        lifecycleScope.launch { app.movies.work.collect(::show) }
        setContent { HookTheme { Content() } }
    }

    @Composable
    private fun Content() {
        val shown = state ?: return
        val styles by app.projects.styles.collectAsStateWithLifecycle()
        val favorites by app.projects.favorites.collectAsStateWithLifecycle()
        val actions = remember { actions() }
        BackHandler(shown.recording != null) { endRecording() }
        EditorScreen(shown, styles, { position }, actions, favorites) { modifier -> player?.let { PlayerSurface(it, modifier.clipToBounds()) } }
        when (val open = sheet) {
            null -> {}
            is Sheet.Music -> Music(open.alone)
            Sheet.Stickers -> StickerSheet(onPick = ::addSticker, onClose = { sheet = null })
            Sheet.Noises -> NoiseSheet(::hear, ::addNoise, onClose = { sheet = null; silence() })
            is Sheet.Save -> SaveSheet(
                shown.project, position.coerceIn(0, last()), Quality.entries.find { it.name == app.settings.movieQuality } ?: Quality.FULL, open.possible,
                onCover = { cover -> change("cover") { it.copy(coverMs = cover) } }, onSave = { whenAllowed { save(it) } }, onClose = { sheet = null },
            )

            Sheet.Model -> {
                val model by app.scribe.model.collectAsStateWithLifecycle()
                SpeechModelSheet(model, onFetch = app::fetchModel, onStop = app.scribe::stopFetching, onDismiss = { sheet = null })
                LaunchedEffect(model) { if (model == Scribe.Model.Ready) writeSpeech() }
            }

            is Sheet.Crop -> {
                BackHandler { sheet = null }
                CropScreen(open.picture, open.dress, onDone = { crop(open.layer, it) }, onClose = { sheet = null })
            }

            is Sheet.Silence -> SilenceDialog(open.clip.speed, { Silences.of(open.clip, open.loudness, it) }, onCut = { cutSilences(open, it) }, onClose = { sheet = null })
        }
    }

    @Composable
    private fun Music(alone: Boolean) {
        val music by app.songs.music.collectAsStateWithLifecycle()
        val items by app.store.items.collectAsStateWithLifecycle()
        val songs = remember(music, items) {
            val downloaded = items.filter { it.status == Status.DONE && it.files.firstOrNull()?.mimeType?.startsWith("audio/") == true }.flatMap { Track.of(it, app.thumbs) }
            (downloaded + (music as? PhoneMusic.Ready)?.songs.orEmpty().map { it.track }).distinctBy { it.address }
        }
        SongSheet(
            songs, onPick = { use(it, alone) }, onFile = { (if (alone) chooseSongFile else chooseSound).launch(arrayOf("audio/*", "video/*")) },
            onAllow = if (music is PhoneMusic.NotAllowed) ({ askForSongs.launch(PhoneSongs.PERMISSION) }) else null, onClose = { sheet = null },
        )
    }

    override fun onStart() {
        super.onStart()
        watched = id
        // It may have ended while nobody was looking.
        show(app.movies.work.value)
        mount(0)
    }

    override fun onStop() {
        super.onStop()
        if (watched == id) watched = null
        endRecording()
        silence()
        letGo()
        keep()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(EXTRA_PROJECT, id)
        outState.putLong(POSITION, position)
        outState.putInt(CLIP, state?.clip ?: -1)
    }

    // Opening

    private suspend fun begin(files: List<Uri>) {
        if (intent.getBooleanExtra(EXTRA_SONG, false)) return beginSong(files)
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

    /** Only one photo, that a song will be chosen for. */
    private suspend fun beginSong(files: List<Uri>) {
        val photo = importer.clips(files.take(1), app.projects.photosOf(id)).firstOrNull()?.takeIf(Clip::photo)
        if (photo == null) {
            say(R.string.editor_nothing)
            return finish()
        }
        unsaved = true
        start(SongTemplate.entries.first().on(Project(id, clips = listOf(photo.lasting(SongPhoto.USUAL_MS)), shape = Shape.TALL, songPhoto = SongPhoto()), ::getString))
        chooseSong()
    }

    private suspend fun open(known: Project, at: Long, clip: Int) {
        val present = importer.present(known)
        if (present.clips.isEmpty()) {
            say(R.string.editor_nothing)
            return finish()
        }
        if (present != known) say(R.string.editor_missing)
        position = at.coerceIn(0, present.lengthMs)
        start(present, clip)
        if (present.song == null && intent.getBooleanExtra(EXTRA_SONG, false)) chooseSong()
    }

    private fun start(project: Project, clip: Int = -1) {
        editor = Editor(project)
        state = EditorState(project, clip = if (clip in project.clips.indices) clip else project.clipAt(position))
        show(app.movies.work.value)
        mount(0)
        opened.complete(Unit)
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
            if (project.clips.isEmpty() || state?.saving != null || state?.held == true || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@launch
            // The photo is there at once, and the people in it step out of it when they were found.
            val slow = projector.isSlow(project, part)
            val cards = if (slow) emptyMap() else withContext(Dispatchers.Default) { projector.cards(project, part) }
            val bands = project.song?.takeIf { project.songPhoto != null }?.let { Bands.cached(it, project.lengthMs) }
            val next = projector.film(project, part, smooth = true, cards, bands)
            update { it.copy(nobody = project.songPhoto?.isDeep == true && cards.isEmpty() && !slow) }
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
            if (slow) launch {
                val layers = withContext(Dispatchers.Default) { projector.cards(project, part) }
                next.stage.cards = layers
                update { it.copy(nobody = layers.isEmpty()) }
                redraw()
            }
            if (bands == null) follow(next.stage, project)
        }
    }

    /** Lets what is drawn on [stage] move with the song of [project], as soon as someone has listened to it. */
    private suspend fun follow(stage: Stage, project: Project) {
        val song = project.song?.takeIf { project.songPhoto != null } ?: return
        stage.bands = Bands.of(this, song, project.lengthMs) ?: return
        redraw()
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
            keepScreenOn(playing)
            if (!playing) endRecording()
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
        if (recorder.isOn) {
            if (recordedLead == null) recordedLead = SystemClock.elapsedRealtime() - recordedSince - (at - recordedAt)
            update { it.copy(recording = recorder.level) }
        }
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
        // What is said belongs to the moments that are seen.
        if (recorder.isOn) return
        showUntil = null
        position = ms.coerceIn(0, last())
        if (state?.playing == true) player?.seekTo(position) else redraw()
    }

    private fun toggle() {
        val shown = state ?: return
        if (shown.recording != null) return endRecording()
        if (shown.held) return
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
                clip = it.clip.coerceIn(0, (project.clips.size - 1).coerceAtLeast(0)), words = it.words?.takeIf { at -> at in project.words.indices || at == Project.SPEECH && project.speech != null },
                layer = it.layer?.takeIf { at -> at in project.layers.indices }, sound = it.sound?.takeIf { at -> at in project.sounds.indices },
                // What it says about a search is over once the person wrote the words.
                verseNews = it.verseNews.takeIf { _ -> project.songPhoto?.lines == it.project.songPhoto?.lines },
            )
        }
        position = position.coerceIn(0, project.lengthMs)
        val stage = film?.stage
        when {
            stage == null || Reel.of(project) != reel -> mount(250)
            // The colors are part of the cards.
            project.hasCards && (project.look != stage.project.look || project.strength != stage.project.strength || project.clips.map { it.dress to it.focus } != stage.project.clips.map { it.dress to it.focus }) -> mount(250)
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
        update { it.copy(clip = 0, words = null, layer = null, sound = null, playing = true) }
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
                val styled = new.copy(motion = old.motion, cut = old.cut, fill = old.fill, effect = old.effect, dress = Dress(tune = old.dress.tune))
                (if (new.photo) styled else styled.copy(speed = old.speed, pace = old.pace, drawn = old.drawn, volume = if (old.photo) 1f else old.volume)).lasting(old.shownMs)
            }
        }
    }

    private fun import(files: List<Uri>, use: (List<Clip>) -> Unit) = waiting {
        val clips = importer.clips(files, app.projects.photosOf(id))
        if (clips.isEmpty()) say(R.string.editor_nothing) else use(clips)
        if (clips.isNotEmpty() && clips.size < files.size) say(R.string.editor_missing)
    }

    /** Does something with files, which can take a moment. */
    private fun waiting(text: Int = R.string.editor_opening, action: suspend () -> Unit) {
        lifecycleScope.launch {
            opened.await()
            update { it.copy(busy = text) }
            try {
                action()
            } catch (e: IOException) {
                Log.w(TAG, "Not enough space for it", e)
                say(R.string.error_no_space)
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

    /** Looks for the silences of the chosen clip, and shows them before anything changes. */
    private fun findSilences() {
        val index = state?.takeIf { it.busy == null }?.clip ?: return
        val clip = editor?.project?.clips?.getOrNull(index) ?: return
        if (!clip.isEven) return say(R.string.silence_even)
        if (clip.volume <= 0) return say(R.string.silence_muted)
        if (state?.playing == true) toggle()
        waiting(R.string.silence_looking) {
            sheet = try {
                Sheet.Silence(index, clip, Silences.loudness(this, clip))
            } catch (e: IOException) {
                Log.w(TAG, "Can't listen to ${clip.address}", e)
                return@waiting say(R.string.silence_unheard)
            }
        }
    }

    private fun cutSilences(open: Sheet.Silence, silences: List<LongRange>) {
        sheet = null
        change { if (it.clips.getOrNull(open.index) == open.clip) it.without(open.index, silences) else it }
        update { it.copy(clip = open.index) }
        editor?.project?.let { seek(stillOf(it, open.index)) }
    }

    // Over the clips

    /** Where something new begins: at the moment that is shown, unless that is the very end. */
    private fun here(project: Project): Long = if (position <= project.lengthMs - 800) position else (project.lengthMs - 3_000).coerceAtLeast(0)

    private fun addLayer(layer: Layer) {
        change { it.copy(layers = it.layers + layer) }
        chooseLayer((editor?.project?.layers?.size ?: 0) - 1)
    }

    private fun addLayer(file: Uri) = waiting {
        val project = editor?.project ?: return@waiting
        val layer = importer.layer(file, app.projects.photosOf(id), here(project), project.lengthMs) ?: return@waiting say(R.string.editor_nothing)
        addLayer(layer.copy(spot = Spot(0.72f, 0.24f, 0.42f)))
    }

    private fun addSticker(sticker: String) {
        sheet = null
        val project = editor?.project ?: return
        val from = here(project)
        addLayer(Layer(sticker, Layer.Kind.STICKER, spot = Spot(size = 0.28f)).lasting(from, minOf(from + 3_000, project.lengthMs)))
    }

    private fun chooseLayer(index: Int?) {
        update { it.copy(layer = index, tool = Tool.LAYERS) }
        val layer = index?.let { editor?.project?.layers?.getOrNull(it) } ?: return
        if (state?.playing != true && position !in layer.atMs until layer.endMs) seek(layer.atMs + minOf(300, layer.takeMs / 2))
    }

    private fun clipOf(layer: Int?): Clip? {
        val project = editor?.project ?: return null
        return if (layer == null) project.clips.getOrNull(state?.clip ?: 0) else project.layers.getOrNull(layer)?.asClip()
    }

    /** The picture of the layer at [layer], or of the chosen clip, as it was filmed. */
    private suspend fun pictureOf(layer: Int?): Bitmap? = clipOf(layer)?.let { Stills.of(this, it, dressed = false) }

    private fun lift() = waiting {
        val index = state?.clip ?: return@waiting
        val picture = pictureOf(null) ?: return@waiting say(R.string.editor_nothing)
        val project = importer.heard(editor?.project?.lifted(index, picture.width.toFloat() / picture.height) ?: return@waiting)
        change { project }
        chooseLayer(editor?.project?.layers?.lastIndex)
    }

    /** Lays the chosen clip over [file], without what is behind the person in it. */
    private fun putBehind(file: Uri) = import(listOf(file)) { clips ->
        lifecycleScope.launch {
            val index = state?.clip ?: return@launch
            val picture = pictureOf(null) ?: return@launch say(R.string.editor_nothing)
            val screen = withContext(Dispatchers.Default) { Screen.behind(picture) }
            val project = importer.heard(editor?.project?.backed(index, clips.first(), picture.width.toFloat() / picture.height, screen) ?: return@launch)
            change { project }
            chooseLayer(editor?.project?.layers?.lastIndex)
        }
    }

    private fun hideColor(index: Int) {
        lifecycleScope.launch {
            val picture = pictureOf(index) ?: return@launch
            val screen = withContext(Dispatchers.Default) { Screen.of(picture) }
            change { it.withLayer(index) { layer -> layer.without(screen) } }
        }
    }

    private fun beginCrop(layer: Int?) {
        if (state?.playing == true) toggle()
        val clip = clipOf(layer) ?: return
        lifecycleScope.launch { sheet = Stills.large(this@EditorActivity, clip)?.let { Sheet.Crop(layer, it, clip.dress) } ?: return@launch say(R.string.editor_nothing) }
    }

    private fun crop(layer: Int?, dress: Dress) {
        sheet = null
        val index = state?.clip ?: 0
        change { project -> if (layer == null) project.change(index) { it.copy(dress = dress) } else project.withLayer(layer) { it.copy(dress = dress) } }
    }

    // What is said

    private var writing: Job? = null

    private fun writeSpeech() {
        sheet = null
        val project = editor?.project ?: return
        if (state?.playing == true) toggle()
        if (app.scribe.model.value != Scribe.Model.Ready) {
            sheet = Sheet.Model
            return
        }
        if (writing?.isActive == true) return
        update { it.copy(writing = 0f) }
        keepScreenOn(true)
        writing = lifecycleScope.launch {
            try {
                val parts = project.spoken().filter { withContext(Dispatchers.IO) { !importer.isSilent(it.first) } }
                val whole = parts.sumOf { it.second.last - it.second.first }.coerceAtLeast(1).toFloat()
                var before = 0L
                val lines = parts.flatMap { (address, part) ->
                    val words = app.scribe.write(address, part.first, part.last) { done -> runOnUiThread { update { it.copy(writing = it.writing?.let { _ -> (before + done * (part.last - part.first)) / whole }) } } }
                    before += part.last - part.first
                    Speech.lines(address, words, project.shape.letters)
                }
                if (lines.isEmpty()) return@launch say(R.string.speech_nothing)
                change { it.copy(speech = Speech(lines, it.speech?.style ?: Speech.STYLE)) }
                update { it.copy(words = Project.SPEECH, tool = Tool.WORDS) }
                editor?.project?.said?.firstOrNull()?.let { if (position !in it.fromMs until it.toMs) seek(it.fromMs + 100) }
            } catch (e: IOException) {
                Log.w(TAG, "Nothing was written down", e)
                say(R.string.speech_failed)
            } finally {
                update { it.copy(writing = null) }
                keepScreenOn(false)
            }
        }
    }

    // Sound

    private fun trackOf(file: Uri): Track {
        importer.keepAccess(file)
        return Track(file.toString(), file.toString(), stream = false, title = nameOf(file), author = "")
    }

    private suspend fun lengthOf(file: Uri): Long? = try {
        withContext(Dispatchers.IO) { importer.lengthOf(file, Sound.LEAST_MS) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Can't play $file", e)
        null
    }

    /** Lets [file] be heard from the moment that is shown. */
    private fun addSound(kind: Sound.Kind, title: String, file: () -> Uri) = waiting {
        val address = withContext(Dispatchers.IO) { file() }
        val length = lengthOf(address) ?: return@waiting say(R.string.editor_nothing)
        if (withContext(Dispatchers.IO) { importer.isSilent(address.toString()) }) return@waiting say(R.string.sound_none)
        add(Sound(address.toString(), title, kind, length, atMs = editor?.project?.let(::here) ?: 0))
    }

    private fun add(sound: Sound) {
        change { it.copy(sounds = it.sounds + sound) }
        update { it.copy(sound = editor?.project?.sounds?.lastIndex, tool = Tool.SOUND) }
    }

    private val noises by lazy { File(filesDir, "noises") }

    private fun addNoise(noise: Noise) {
        sheet = null
        silence()
        addSound(Sound.Kind.EFFECT, getString(noise.title)) { Uri.fromFile(noise.file(noises)) }
    }

    private fun hear(noise: Noise) {
        if (state?.playing == true) toggle()
        silence()
        lifecycleScope.launch {
            try {
                val file = withContext(Dispatchers.IO) { noise.file(noises) }
                silence()
                sample = MediaPlayer().apply {
                    setDataSource(file.path)
                    prepare()
                    start()
                }
            } catch (e: IOException) {
                Log.w(TAG, "Can't play $noise", e)
            }
        }
    }

    private fun silence() {
        sample?.release()
        sample = null
    }

    /** Begins to record what the person says while the video plays without its own sound, or ends that. */
    private fun record() {
        if (recorder.isOn) return endRecording()
        val shown = player ?: return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return askToHear.launch(Manifest.permission.RECORD_AUDIO)
        app.player?.pause()
        if (position >= last() - 500) position = 0
        try {
            recorder.start(File(app.projects.photosOf(id), "voice-${UUID.randomUUID()}.m4a"))
        } catch (e: IOException) {
            Log.w(TAG, "No microphone", e)
            return say(R.string.sound_record_failed)
        }
        recordedAt = position
        recordedSince = SystemClock.elapsedRealtime()
        recordedLead = null
        showUntil = null
        update { it.copy(playing = true, recording = 0f) }
        shown.volume = 0f
        shown.seekTo(position)
        shown.play()
    }

    private fun endRecording() {
        if (!recorder.isOn) return
        val file = recorder.stop()
        update { it.copy(recording = null, playing = false) }
        player?.pause()
        player?.volume = 1f
        if (file == null) return
        val address = Uri.fromFile(file)
        // Right here, since the editor may be closed next. The file is small.
        val length = try {
            importer.lengthOf(address)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Nothing was recorded", e)
            null
        } ?: return
        val from = (recordedLead ?: 0).coerceIn(0, length - Clip.SHORTEST_MS)
        add(Sound(address.toString(), "", Sound.Kind.VOICE, length, fromMs = from, takeMs = length - from, atMs = recordedAt))
    }

    private fun unmix() = waiting {
        val index = state?.clip ?: return@waiting
        val address = editor?.project?.clips?.getOrNull(index)?.address ?: return@waiting
        if (withContext(Dispatchers.IO) { importer.isSilent(address) }) return@waiting say(R.string.sound_none)
        change { it.unmixed(index, "") }
        update { it.copy(sound = editor?.project?.sounds?.lastIndex) }
    }

    private fun chooseSong() {
        app.songs.refresh()
        sheet = Sheet.Music(alone = true)
    }

    private var finding: Job? = null

    /** What the song of a photo was chosen as, which its words are kept with. */
    private var heard: Track? = null

    /** Lets [song] play with the photo from its beginning, and looks for its words. */
    private fun sing(track: Track, song: Song) {
        val (title, singer) = SongNames.shown(track.title, track.author)
        heard = track
        failures = 0
        change { it.sings(song, title, singer) }
        position = 0
        showUntil = null
        update { it.copy(playing = true) }
        player?.playWhenReady = true
        findVerse()
    }

    private fun findVerse() {
        val project = editor?.project ?: return
        val song = project.song ?: return
        val track = heard?.takeIf { it.address == song.address } ?: Track(song.address, song.address, stream = false, title = song.title, author = project.songPhoto?.singer.orEmpty())
        finding?.cancel()
        finding = lifecycleScope.launch {
            update { it.copy(looking = true, verseNews = null) }
            val news = try {
                val found = app.lyrics.of(track)
                val late = app.lyrics.delay(track)
                if (found != null) change { if (it.song?.address == song.address) it.sung(found.lines, late) else it }
                if (found == null) R.string.verse_missing else if (found.isTimed) null else R.string.verse_untimed
            } catch (e: IOException) {
                Log.i(TAG, "No words", e)
                R.string.verse_offline
            }
            update { it.copy(looking = false, verseNews = news) }
        }
    }

    private fun nameOf(file: Uri): String =
        contentResolver.query(file, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }?.substringBeforeLast('.').orEmpty()

    /** Lets [track] play under all of the video when it is [alone], or else from the moment that is shown. */
    private fun use(track: Track, alone: Boolean) {
        sheet = null
        if (!alone) return addSound(Sound.Kind.MUSIC, track.title) { track.address.toUri() }
        lifecycleScope.launch {
            opened.await()
            val length = lengthOf(track.address.toUri()) ?: return@launch say(R.string.editor_nothing)
            if (withContext(Dispatchers.IO) { importer.isSilent(track.address) }) return@launch say(R.string.sound_none)
            val song = Song(track.address, track.title, length)
            if (editor?.project?.songPhoto != null) return@launch sing(track, song)
            val first = editor?.project?.song == null
            val quiet = first && Template.named(editor?.project?.template)?.sound == false
            change { project -> project.copy(song = song, clips = if (quiet) project.clips.map { it.copy(volume = if (it.photo) it.volume else 0f) } else project.clips) }
            update { it.copy(sound = null) }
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

    private fun beginSaving() {
        if (state?.playing == true) toggle()
        val shape = editor?.project?.shape ?: return
        lifecycleScope.launch { sheet = Sheet.Save(withContext(Dispatchers.Default) { MovieSaver.possible(shape) }) }
    }

    private fun save(output: Output) {
        sheet = null
        val project = editor?.project ?: return
        if (app.movies.work.value?.isOver == false) return say(R.string.editor_still_saving)
        app.settings.movieQuality = output.quality.name
        keep()
        // The preview holds on to decoders that are needed now.
        letGo()
        app.movies.start(project, output)
        // It tells when it is done, if someone wants to do something else meanwhile.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Notifications.areAllowed(this)) askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** Shows how far the video of this project is, no matter where that began. */
    private fun show(work: MovieSaver.Work?) {
        val mine = work?.takeIf { it.project == id }
        val waited = state?.run { saving != null || held } == true
        update { it.copy(saving = mine?.takeUnless(MovieSaver.Work::isOver)?.done, held = work != null && mine == null && !work.isOver, saved = mine?.saved != null, gif = mine?.gif == true) }
        // Otherwise a notification says so.
        if (mine?.failed == true && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            say(R.string.editor_failed)
            app.movies.seen()
        }
        if (state?.held == true) letGo()
        if (waited && state?.run { saving == null && !held } == true) mount(100)
    }

    private fun keepScreenOn(on: Boolean) =
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

    private fun say(text: Int) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private fun actions() = EditorScreenActions(
        onBack = ::finish,
        onUndo = { editor?.undo(); changed() },
        onRedo = { editor?.redo(); changed() },
        onSave = ::beginSaving,
        onStop = { app.movies.stop() },
        onLeave = ::finish,
        onShare = { app.movies.work.value?.saved?.let { startActivity(Files.shareIntent(listOf(it))) } },
        onDone = { app.movies.seen() },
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
        onSpeech = ::writeSpeech,
        onStopSpeech = { writing?.cancel() },
        onLayer = ::chooseLayer,
        onAddLayer = { chooseLayer.launch(EVERYTHING) },
        onSticker = { sheet = Sheet.Stickers },
        onScreen = ::hideColor,
        onLift = ::lift,
        onBehind = {
            say(R.string.layer_behind_about)
            chooseBehind.launch(EVERYTHING)
        },
        onCrop = ::beginCrop,
        onSound = { index -> update { it.copy(sound = index) } },
        onNoise = { sheet = Sheet.Noises },
        onRecord = ::record,
        onSoundOfVideo = { chooseVideoSound.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
        onOtherSound = {
            app.songs.refresh()
            sheet = Sheet.Music(alone = false)
        },
        onUnmix = ::unmix,
        onChange = { topic, change ->
            if (topic == SONG_FROM) songMoved = true
            change(topic, change)
        },
        onShow = ::show,
        onSettle = ::settle,
        onSplit = ::split,
        onSilences = ::findSilences,
        onAdd = { chooseMore.launch(EVERYTHING) },
        onReplace = { chooseOther.launch(if (editor?.project?.songPhoto == null) EVERYTHING else PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onTemplate = { template -> apply { if (template == null) it.plain() else template.on(it, ::getString) } },
        onStyle = { style -> apply { style.on(it) } },
        onKeep = { name ->
            editor?.project?.let { app.projects.keep(name, it) }
            say(R.string.template_kept)
        },
        onSong = ::chooseSong,
        onSongTemplate = { template -> apply { template.on(it, ::getString) } },
        onVerse = ::findVerse,
        onBeat = ::onBeat,
    )

    companion object {
        private const val TAG = "EditorActivity"

        /** The project that someone is looking at right now. */
        var watched: String? = null
            private set
        private const val EXTRA_PROJECT = "project"
        private const val EXTRA_FILES = "files"
        private const val EXTRA_TEMPLATE = "template"
        private const val EXTRA_STYLE = "style"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_SONG = "song"
        private const val POSITION = "position"
        private const val CLIP = "clip"
        private const val SONG_FROM = "song from"

        /** Photos and videos, in the order they are tapped where Android can do that. */
        val EVERYTHING: PickVisualMediaRequest = PickVisualMediaRequest.Builder().setMediaType(ActivityResultContracts.PickVisualMedia.ImageAndVideo).setOrderedSelection(true).build()

        /** Goes on with a project, or [withSong] asks for the song of it first. */
        fun open(context: Context, project: String, withSong: Boolean = false): Intent = Intent(context, EditorActivity::class.java).putExtra(EXTRA_PROJECT, project).putExtra(EXTRA_SONG, withSong)

        /** Begins with a [photo] that a song will play with. */
        fun sing(context: Context, photo: Uri): Intent = Intent(context, EditorActivity::class.java).putParcelableArrayListExtra(EXTRA_FILES, arrayListOf(photo)).putExtra(EXTRA_SONG, true)

        /** Begins with [files], and with a [Template] or a [Style] of the person's own when there is one. */
        fun begin(context: Context, files: List<Uri>, template: String? = null, style: String? = null, name: String? = null): Intent =
            Intent(context, EditorActivity::class.java).putParcelableArrayListExtra(EXTRA_FILES, ArrayList(files))
                .putExtra(EXTRA_TEMPLATE, template).putExtra(EXTRA_STYLE, style).putExtra(EXTRA_NAME, name)
    }
}
