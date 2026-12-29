package app.videohook.album

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.videohook.HookApp
import app.videohook.R
import app.videohook.data.SavedFile
import app.videohook.data.Settings
import app.videohook.edit.Layer
import app.videohook.edit.Projects
import app.videohook.edit.Spot
import app.videohook.photo.Undo
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What an album becomes. */
enum class Way { PDF, PRINT, PICTURES, PAGE, VIDEO }

data class AlbumState(
    val album: Album? = null,
    /** The photos of an album that isn't laid out yet, and how many there will be. */
    val prints: List<Print> = emptyList(),
    val expected: Int = 0,
    /** Whether its photos are still being copied. */
    val bringing: Boolean = false,
    /** The page that is seen, and what is chosen on it: a photo or a sticker. */
    val page: Int = 0,
    val photo: Int? = null,
    val sticker: Int? = null,
    /** A photo that the next one that is tapped changes places with, as its page and its place there. */
    val swapping: Pair<Int, Int>? = null,
    /** It is only looked at. */
    val reading: Boolean = false,
    /** Which file is being made, and how many of its pages are finished. */
    val making: Way? = null,
    val done: Int = 0,
    val saved: List<SavedFile>? = null,
    val savedAs: Way = Way.PDF,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
) {
    val now: Page? get() = album?.pages?.getOrNull(page)
    val isCover get() = page == 0 && album?.isCollage == false
}

/** Works on an album or a collage. */
class AlbumModel(application: Application) : AndroidViewModel(application) {
    private val app = application as HookApp
    private val albums get() = app.albums
    private val _state = MutableStateFlow(AlbumState())
    val state: StateFlow<AlbumState> = _state.asStateFlow()

    /** Something to tell. */
    private val _notices = Channel<Int>(Channel.BUFFERED)
    val notices = _notices.receiveAsFlow()

    /** The project of the video that was made. */
    private val _videos = Channel<String>(Channel.BUFFERED)
    val videos = _videos.receiveAsFlow()

    var id: String = Albums.newId()
        private set
    private var undo: Undo<Album>? = null
    private var working: Job? = null

    /** The language of the app decides which letters numbers are drawn with. */
    private val painter by lazy { AlbumPainter(Settings.applied(app), showsEmpty = true) }
    private val prints by lazy { KeptPrints(albums.folderOf(id)) }
    private val drawing = Mutex()
    private val export by lazy { AlbumExport(app, albums.folderOf(id)) }

    /** Goes on with the album [known], or begins one with [photos]. Returns false when there is neither. */
    fun open(known: String?, photos: List<Uri>, isCollage: Boolean): Boolean {
        if (_state.value.album != null || _state.value.bringing) return true
        val album = known?.let(albums::get)
        if (album != null) {
            id = album.id
            start(album)
            _state.update { it.copy(reading = !album.isCollage) }
            return true
        }
        if (photos.isEmpty()) return false
        _state.update { it.copy(bringing = true, expected = photos.size) }
        viewModelScope.launch {
            val found = bring(photos) { print -> _state.update { it.copy(prints = it.prints + print) } }
            if (found.isEmpty()) {
                _notices.send(R.string.album_no_photos)
            } else if (isCollage) {
                start(Album.collage(id, found))
                keep()
            }
            _state.update { it.copy(bringing = false, prints = found) }
        }
        return true
    }

    private suspend fun bring(photos: List<Uri>, onEach: (Print) -> Unit = {}): List<Print> {
        val found = photos.flatMap { photo -> albums.bring(app, id, listOf(photo)).onEach(onEach) }
        if (found.size < photos.size && found.isNotEmpty()) _notices.send(R.string.editor_missing)
        return found
    }

    /** Lays the photos out. */
    fun make(kind: AlbumKind, paper: Paper, title: String, subtitle: String) {
        val found = _state.value.prints
        if (found.isEmpty() || _state.value.bringing) return
        start(Album.made(id, kind, paper, title.trim(), subtitle.trim(), found))
        keep()
    }

    private fun start(album: Album) {
        undo = Undo(album)
        _state.update { it.copy(album = album) }
    }

    /** What the cover of an album of this [kind] would be like. */
    suspend fun cover(kind: AlbumKind, paper: Paper, title: String, subtitle: String): Bitmap? {
        val print = _state.value.prints.firstOrNull()
        return draw(Album(id, kind, paper, title, subtitle, listOf(Page("*", listOf(print)))), 0, SKETCH)
    }

    /** The page at [index] of [album], [width] points wide. */
    suspend fun draw(album: Album, index: Int, width: Int): Bitmap? = drawing.withLock {
        withContext(Dispatchers.Default) {
            try {
                painter.page(album, index, width.coerceIn(1, MOST_WIDE), prints)
            } catch (e: OutOfMemoryError) {
                Log.w("AlbumModel", "A page is too large", e)
                null
            }
        }
    }

    fun slots(album: Album, index: Int, w: Float, h: Float): List<Slot> = painter.slots(album, index, w, h)

    /** The photos, by their pages, that are too small to look sharp on paper. */
    fun blurred(album: Album): Map<Int, List<Int>> = if (!album.paper.isPrinted) emptyMap() else album.pages.indices.associateWith { page ->
        album.pages[page].prints.indices.filter { place -> (painter.sharpness(album, page, place) ?: Float.MAX_VALUE) < AlbumExport.SHARP }
    }.filterValues(List<Int>::isNotEmpty)

    fun change(topic: Any? = null, change: (Album) -> Album) {
        if (undo?.change(topic, change) != true) return
        show()
    }

    fun settle() = undo?.settle()

    fun undo() {
        undo?.undo()
        show()
    }

    fun redo() {
        undo?.redo()
        show()
    }

    private fun show() {
        val undo = undo ?: return
        val album = undo.now
        _state.update { old ->
            val page = old.page.coerceIn(0, album.pages.lastIndex)
            val now = album.pages[page]
            old.copy(
                album = album, page = page, photo = old.photo?.takeIf { it in now.prints.indices && page == old.page }, sticker = old.sticker?.takeIf { it in now.stickers.indices && page == old.page },
                canUndo = undo.canUndo, canRedo = undo.canRedo,
            )
        }
    }

    fun read(reading: Boolean) {
        _state.update { it.copy(reading = reading, photo = null, sticker = null, swapping = null) }
        if (reading) keep()
    }

    fun turnTo(page: Int) = _state.update { if (it.page == page || it.album == null || page !in it.album.pages.indices) it else it.copy(page = page, photo = null, sticker = null) }

    /** Chooses what was tapped, or what is there already is left alone again. */
    fun choose(photo: Int?, sticker: Int? = null) {
        val now = _state.value
        val waiting = now.swapping
        if (waiting != null && photo != null) {
            _state.update { it.copy(swapping = null) }
            if (waiting != now.page to photo) change { it.swapped(waiting.first, waiting.second, now.page, photo) }
        }
        _state.update { it.copy(photo = photo, sticker = sticker) }
    }

    fun swap() = _state.update { state -> state.copy(swapping = if (state.swapping == null) state.photo?.let { state.page to it } else null) }

    /** Moves the chosen photo in its place, by parts of it that is [ratio] wide for its height, or the chosen sticker on the page. */
    fun move(byX: Float, byY: Float, closer: Float, turned: Float, ratio: Float) {
        val state = _state.value
        val page = state.page
        val photo = state.photo
        val sticker = state.sticker
        if (photo != null) change("photo $page $photo") { album -> album.withPrint(page, photo) { it?.moved(byX, byY, closer, ratio) } }
        if (sticker != null) change("sticker $page $sticker") { album ->
            album.withPage(page) { old ->
                old.copy(stickers = old.stickers.mapIndexed { at, layer ->
                    if (at != sticker) layer else layer.spot.let { layer.copy(spot = Spot((it.x + byX).coerceIn(0f, 1f), (it.y + byY).coerceIn(0f, 1f), (it.size * closer).coerceIn(0.05f, 1f), it.turn + turned)) }
                })
            }
        }
    }

    /** Puts [photos] where they fit: into the chosen place, or onto the page, or with [asPages] onto new ones behind it. */
    fun add(photos: List<Uri>, asPages: Boolean) {
        if (photos.isEmpty() || working?.isActive == true) return
        working = viewModelScope.launch {
            _state.update { it.copy(bringing = true, expected = photos.size) }
            val found = try {
                bring(photos)
            } finally {
                _state.update { it.copy(bringing = false) }
            }
            if (found.isEmpty()) return@launch _notices.send(R.string.album_no_photos)
            val (page, place) = _state.value.let { it.page to it.photo }
            if (asPages) {
                change { it.inserted(page, found) }
                turnTo(page + 1)
            } else {
                change { album -> if (place != null) album.withPrint(page, place) { found.first() } else album.filled(page, found) }
            }
            keep()
        }
    }

    fun remove() {
        val (page, place) = _state.value.let { it.page to (it.photo ?: return) }
        change { it.without(page, place) }
        _state.update { it.copy(photo = null) }
    }

    fun addSticker(text: String) {
        val page = _state.value.page
        val layer = Layer(text, Layer.Kind.STICKER, spot = Spot(size = 0.2f))
        change { album -> album.withPage(page) { it.copy(stickers = it.stickers + layer) } }
        _state.update { it.copy(photo = null, sticker = (it.now?.stickers?.size ?: 1) - 1) }
    }

    fun removeSticker() {
        val (page, sticker) = _state.value.let { it.page to (it.sticker ?: return) }
        change { album -> album.withPage(page) { it.copy(stickers = it.stickers.filterIndexed { at, _ -> at != sticker }) } }
        _state.update { it.copy(sticker = null) }
    }

    /** Keeps what was done, also when the app is thrown out of the memory. */
    fun keep() {
        val album = undo?.now ?: return
        if (albums[id]?.copy(changedAt = 0) == album.copy(changedAt = 0) && albums.thumb(id).exists()) return
        albums.save(album)
        app.scope.launch { drawFinal(album)?.let { albums.saveThumb(id, it) } }
    }

    private suspend fun drawFinal(album: Album): Bitmap? = withContext(Dispatchers.Default) {
        try {
            AlbumPainter(Settings.applied(app)).page(album, 0, THUMB, prints)
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    /** Photos that nobody can bring back any longer are deleted. An album that was never made leaves nothing. */
    fun leave() {
        val album = undo?.now
        if (album == null) app.scope.launch(Dispatchers.IO) { if (albums[id] == null) albums.folderOf(id).deleteRecursively() } else {
            keep()
            albums.tidy(album)
        }
    }

    fun make(way: Way, activity: Activity) {
        val album = undo?.now ?: return
        if (working?.isActive == true) return
        if (way == Way.PRINT) return export.print(activity, album, app.scope)
        working = viewModelScope.launch {
            _state.update { it.copy(making = way, done = 0) }
            val onPage = { page: Int -> _state.update { it.copy(done = page) } }
            try {
                val saved = when (way) {
                    Way.PDF -> listOf(export.savePdf(album, onPage))
                    Way.PICTURES -> export.savePictures(album, onPage = onPage)
                    Way.PAGE -> export.savePictures(album, listOf(_state.value.page), onPage)
                    Way.VIDEO, Way.PRINT -> {
                        val project = Projects.newId()
                        app.projects.save(export.video(album, project, app.projects.photosOf(project), onPage))
                        _videos.send(project)
                        emptyList()
                    }
                }
                if (saved.isNotEmpty()) _state.update { it.copy(saved = saved, savedAs = way) }
            } catch (e: IOException) {
                Log.w("AlbumModel", "Can't make $way", e)
                _notices.send(R.string.photo_failed)
            } finally {
                _state.update { it.copy(making = null) }
            }
        }
    }

    fun stop() {
        working?.cancel()
    }

    fun savedSeen() = _state.update { it.copy(saved = null) }

    private companion object {
        const val SKETCH = 330
        const val THUMB = 720
        const val MOST_WIDE = 1_600
    }
}
