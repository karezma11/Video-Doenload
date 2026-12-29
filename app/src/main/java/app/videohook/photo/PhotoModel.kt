package app.videohook.photo

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import android.util.Log
import androidx.core.graphics.createBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.videohook.HookApp
import app.videohook.R
import app.videohook.data.SavedFile
import app.videohook.data.Settings
import app.videohook.edit.Crop
import app.videohook.edit.Layer
import app.videohook.edit.Painter
import app.videohook.edit.Photos
import app.videohook.edit.Spot
import app.videohook.edit.Words
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class PhotoTool(val icon: Int, val title: Int) {
    FILTERS(R.drawable.ic_looks, R.string.photo_filters),
    ADJUST(R.drawable.ic_sliders, R.string.photo_adjust),
    CROP(R.drawable.ic_crop, R.string.clip_crop),
    ERASE(R.drawable.ic_eraser, R.string.photo_erase),
    BACKDROP(R.drawable.ic_person, R.string.photo_backdrop),
    FACE(R.drawable.ic_face, R.string.photo_face),
    PARTS(R.drawable.ic_brush, R.string.photo_parts),
    WORDS(R.drawable.ic_text, R.string.tool_words),
    STICKERS(R.drawable.ic_layers, R.string.photo_stickers),
    FRAME(R.drawable.ic_frame, R.string.tool_frame),
    ENLARGE(R.drawable.ic_fullscreen, R.string.photo_enlarge),
}

/** How someone says what should go away. */
enum class Erasing { TOUCH, BRUSH, LETTERS, SPOTS }

/** What a finger on the photo does while the background is chosen. */
enum class Aim { LOOK, TOUCH, BRUSH }

/** What is on the screen: [picture], and what of the [shot] it shows. */
class Seen(
    val picture: Bitmap,
    val shot: Shot,
    /** With the frame, the words and everything else that is put on top. */
    val dressed: Boolean,
    /** The part that is being changed, as a picture that is white there. */
    val mask: Bitmap? = null,
)

/** Someone has to wait. [done] goes from 0 to 1 when that is known. */
data class Busy(val text: Int, val done: Float? = null)

data class PhotoState(
    val shot: Shot,
    val seen: Seen? = null,
    /** The photo without any change. */
    val original: Bitmap? = null,
    val tool: PhotoTool = PhotoTool.FILTERS,
    /** The one of the [Shot.touches] that is being changed. */
    val part: Int? = null,
    val words: Int? = null,
    val sticker: Int? = null,
    val erasing: Erasing = Erasing.TOUCH,
    /** What will be erased. */
    val chosen: Area? = null,
    /** What is written in the photo. Null until someone looked for it. */
    val letters: List<Letters>? = null,
    val picked: Set<Int> = emptySet(),
    val aim: Aim = Aim.LOOK,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val busy: Busy? = null,
    /** What has to be downloaded before it can go on. */
    val need: List<Piece> = emptyList(),
    val saved: SavedFile? = null,
) {
    /** The part of the photo that fingers change now. */
    val area: Area? get() = when (tool) {
        PhotoTool.PARTS -> part?.let(shot.touches::getOrNull)?.area
        PhotoTool.ERASE -> chosen
        PhotoTool.BACKDROP -> shot.backdrop?.subject?.takeIf { aim != Aim.LOOK }
        else -> null
    }

    /** Frames and words are in the way of these tools. */
    val dressed get() = when (tool) {
        PhotoTool.CROP, PhotoTool.ERASE -> false
        PhotoTool.PARTS -> part == null
        PhotoTool.BACKDROP -> aim == Aim.LOOK
        else -> true
    }
}

/** Edits one photo. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhotoModel(application: Application) : AndroidViewModel(application) {
    private val app = application as HookApp
    private val shots get() = app.shots
    private val kit get() = app.kit
    private val minds by lazy { Minds(app, kit) }
    private lateinit var undo: Undo<Shot>
    private lateinit var fine: Studio
    private lateinit var quick: Studio
    private lateinit var base: Bitmap
    private var small: Bitmap? = null

    private val _state = MutableStateFlow<PhotoState?>(null)

    /** Null until the photo was opened. */
    val state: StateFlow<PhotoState?> = _state.asStateFlow()
    private val _notices = MutableSharedFlow<Int>(extraBufferCapacity = 4)

    /** Texts that are shown for a moment. */
    val notices: SharedFlow<Int> = _notices.asSharedFlow()

    private val orders = Channel<Unit>(Channel.CONFLATED)

    /** A finger moves something, so being quick is more important than being exact. */
    @Volatile private var sliding = false
    private var working: Job? = null
    private var afterNeed: (() -> Unit)? = null
    private var began = false
    private var unsaved = false

    /** The photo can't be opened, so there is nothing to edit. */
    private val _gone = MutableStateFlow(false)
    val gone: StateFlow<Boolean> = _gone.asStateFlow()

    val id: String? get() = _state.value?.shot?.id

    /** Goes on with the photo that is known as [id], or begins with the one at [address]. */
    fun open(id: String?, address: Uri?) {
        if (began) return
        began = true
        viewModelScope.launch {
            try {
                val shot = id?.let(shots::get) ?: shots.begin(app, address ?: throw IOException("There is no photo"))
                load(shot)
                if (shots[shot.id] == null) shots.save(shot, base)
                launch(Dispatchers.Default) { draw() }
            } catch (e: IOException) {
                Log.w("PhotoModel", "Can't open $address", e)
                _gone.value = true
            }
        }
        viewModelScope.launch {
            kit.states.collect {
                val need = _state.value?.need.orEmpty()
                if (need.isEmpty() || !kit.has(need)) return@collect
                _state.update { it?.copy(need = emptyList()) }
                afterNeed?.invoke()
                afterNeed = null
            }
        }
    }

    private suspend fun load(shot: Shot) {
        base = withContext(Dispatchers.IO) { shots.base(shot, FINE) }
        small = withContext(Dispatchers.Default) { Photos.shrunk(base, QUICK) }
        fine = studio(shot)
        quick = studio(shot)
        undo = Undo(shot)
        _state.value = PhotoState(shot, original = base)
        orders.trySend(Unit)
    }

    private fun studio(shot: Shot) = Studio(shots.folderOf(shot.id), Painter(Settings.applied(app)), shots::table)

    // Drawing

    private suspend fun draw() {
        for (order in orders) {
            val state = _state.value ?: continue
            try {
                if (sliding) {
                    show(state, quick, small!!)
                    if (withTimeoutOrNull(REST_MS) { orders.receive() } != null) {
                        orders.trySend(Unit)
                        continue
                    }
                }
                show(_state.value ?: continue, fine, base)
            } catch (_: CancellationException) {
                // Something else is wanted by now, unless the editor was closed.
                currentCoroutineContext().ensureActive()
            } catch (e: OutOfMemoryError) {
                Log.w("PhotoModel", "Not enough memory for the preview", e)
                fine.forget()
                quick.forget()
            }
        }
    }

    private fun show(state: PhotoState, studio: Studio, base: Bitmap) {
        val shot = if (state.tool == PhotoTool.CROP) state.shot.copy(pose = state.shot.pose.copy(crop = Crop.WHOLE)) else state.shot
        // While someone chooses what stays, all of the photo has to be seen.
        val shown = if (state.tool == PhotoTool.BACKDROP && state.aim != Aim.LOOK) shot.copy(backdrop = null) else shot
        val stop = { !orders.isEmpty && studio === fine }
        val picture = studio.show(shown, base, stop, state.dressed)
        val mask = state.area?.let { studio.mask(shot, it, picture.width, picture.height) }
        _state.update { it?.copy(seen = Seen(picture, shot, state.dressed, mask)) }
    }

    private val sampling = Mutex()
    private var sampler: Pair<String, Studio>? = null
    private var tiny: Pair<Bitmap, Bitmap>? = null

    /** What [shot] looks like when it is small. */
    suspend fun sample(shot: Shot): Bitmap? = sampling.withLock {
        withContext(Dispatchers.Default) {
            val from = base
            val picture = tiny?.takeIf { it.first === from }?.second ?: Photos.shrunk(from, SAMPLE).also { tiny = from to it }
            val studio = sampler?.takeIf { it.first == shot.id }?.second ?: studio(shot).also { sampler = shot.id to it }
            studio.show(shot, picture)
        }
    }

    // Changing

    private fun publish(change: (PhotoState) -> PhotoState = { it }) {
        _state.update { old -> old?.let { change(it).copy(shot = undo.now, canUndo = undo.canUndo, canRedo = undo.canRedo) } }
        orders.trySend(Unit)
    }

    fun change(topic: Any?, change: (Shot) -> Shot) {
        if (_state.value == null || !undo.change(topic, change)) return
        sliding = topic != null
        unsaved = true
        publish()
    }

    /** The finger is up again. */
    fun settle() {
        if (_state.value == null) return
        undo.settle()
        sliding = false
        orders.trySend(Unit)
    }

    fun undo() = step { undo.undo() }

    fun redo() = step { undo.redo() }

    private fun step(go: () -> Unit) {
        if (_state.value == null || _state.value?.busy != null) return
        val before = undo.now.base
        go()
        sliding = false
        unsaved = true
        val shot = undo.now
        publish { state ->
            state.copy(
                part = state.part?.takeIf { it in shot.touches.indices }, words = state.words?.takeIf { it in shot.words.indices }, sticker = state.sticker?.takeIf { it in shot.stickers.indices },
                aim = if (shot.backdrop == null && state.aim == Aim.BRUSH) Aim.LOOK else state.aim,
            )
        }
        if (shot.base != before) reload(shot)
    }

    /** Another file stands for the photo now, such as a larger one. */
    private fun reload(shot: Shot) {
        viewModelScope.launch {
            try {
                val new = withContext(Dispatchers.IO) { shots.base(shot, FINE) }
                small = withContext(Dispatchers.Default) { Photos.shrunk(new, QUICK) }
                base = new
                publish { it.copy(original = new) }
            } catch (e: IOException) {
                Log.w("PhotoModel", "The photo is gone", e)
            }
        }
    }

    fun use(tool: PhotoTool) = publish { it.copy(tool = tool, chosen = null, picked = emptySet(), aim = Aim.LOOK) }

    fun part(index: Int?) = publish { it.copy(part = index) }

    fun words(index: Int?) = publish { it.copy(words = index) }

    fun sticker(index: Int?) = publish { it.copy(sticker = index) }

    fun erasing(erasing: Erasing) {
        // What a touch chose is corrected with the brush.
        val same = listOf(_state.value?.erasing, erasing).all { it == Erasing.TOUCH || it == Erasing.BRUSH }
        publish { it.copy(erasing = erasing, chosen = it.chosen.takeIf { same }, picked = emptySet()) }
        if (erasing == Erasing.LETTERS && _state.value?.letters == null) findLetters()
    }

    fun aim(aim: Aim) = publish { it.copy(aim = aim) }

    fun addWords(words: Words) {
        change(null) { it.copy(words = it.words + words) }
        words(undo.now.words.lastIndex)
    }

    fun addSticker(sticker: String) {
        change(null) { it.copy(stickers = it.stickers + Layer(sticker, Layer.Kind.STICKER, spot = Spot(size = 0.25f))) }
        sticker(undo.now.stickers.lastIndex)
    }

    /** Lays another picture over the photo. */
    fun addPicture(address: Uri) = work(R.string.photo_wait) {
        val (file, ratio) = withContext(Dispatchers.IO) {
            val name = Exporter.bring(app, address, folder(), 1_200)
            val file = File(folder(), name)
            file to (Photos.size(file)?.let { it.first.toFloat() / it.second } ?: 1f)
        }
        change(null) { it.copy(stickers = it.stickers + Layer(Uri.fromFile(file).toString(), Layer.Kind.PHOTO, ratio, spot = Spot(size = 0.45f))) }
        sticker(undo.now.stickers.lastIndex)
    }

    // Working on the whole photo

    private fun folder() = shots.folderOf(undo.now.id)

    /** Does something that takes a while. What it needs is asked for first. */
    private fun work(text: Int, need: List<Piece> = emptyList(), work: suspend () -> Unit) {
        if (_state.value == null || working?.isActive == true) return
        if (!kit.has(need)) {
            afterNeed = { work(text, need, work) }
            _state.update { it?.copy(need = need.filter { piece -> kit.states.value[piece] != Kit.State.Ready }) }
            return
        }
        working = viewModelScope.launch {
            _state.update { it?.copy(busy = Busy(text)) }
            try {
                work()
            } catch (e: Minds.Lost) {
                _notices.tryEmit(R.string.photo_lost)
            } catch (e: IOException) {
                Log.w("PhotoModel", "It didn't work", e)
                _notices.tryEmit(R.string.photo_failed)
            } finally {
                _state.update { it?.copy(busy = null) }
            }
        }
    }

    fun stopWorking() {
        working?.cancel()
    }

    fun fetch() = kit.fetch(_state.value?.need.orEmpty())

    /** Whoever closes the sheet doesn't want it any longer, but what is on its way may arrive. */
    fun dropNeed() {
        afterNeed = null
        _state.update { it?.copy(need = emptyList()) }
    }

    /** The photo without what was taken out of it before, with no side longer than [longest]. */
    private suspend fun clean(longest: Int): Bitmap = withContext(Dispatchers.Default) {
        val shot = undo.now
        val own = if (longest <= FINE) Photos.shrunk(base, longest) else shots.base(shot, longest)
        studio(shot).mended(shot, own)
    }

    fun improve() = work(R.string.photo_wait) {
        val better = withContext(Dispatchers.Default) { Auto.improve(clean(QUICK), undo.now.adjust) }
        change(null) { it.copy(adjust = better) }
    }

    /** For old photos whose colors are fading. */
    fun revive() = work(R.string.photo_wait) {
        val better = withContext(Dispatchers.Default) { Auto.revive(clean(QUICK), undo.now.adjust) }
        change(null) { it.copy(adjust = better) }
    }

    // Erasing

    /** A finger painted over the photo, or erases what was chosen before. */
    fun stroke(stroke: Stroke) {
        val state = _state.value ?: return
        when (state.tool) {
            PhotoTool.PARTS -> {
                change(null) { shot -> shot.copy(touches = shot.touches.mapIndexed { index, touch -> if (index == state.part) touch.copy(area = touch.area.copy(strokes = touch.area.strokes + stroke)) else touch }) }
                settle()
            }

            PhotoTool.ERASE -> {
                val area = (state.chosen ?: Area(Area.Kind.BRUSH)).let { it.copy(strokes = it.strokes + stroke) }
                if (state.erasing != Erasing.SPOTS) return publish { it.copy(chosen = area) }
                publish { it.copy(chosen = area) }
                erase()
            }

            PhotoTool.BACKDROP -> {
                change(null) { shot ->
                    val backdrop = shot.backdrop ?: Backdrop(Area(Area.Kind.BRUSH), Backdrop.Kind.OWN)
                    shot.copy(backdrop = backdrop.copy(subject = backdrop.subject.let { it.copy(strokes = it.strokes + stroke) }))
                }
                settle()
            }

            else -> Unit
        }
    }

    /** Someone touched the photo at this place, which is counted in parts of it. */
    fun tap(x: Float, y: Float) {
        val state = _state.value ?: return
        when {
            state.tool == PhotoTool.ERASE && state.erasing == Erasing.LETTERS -> {
                val index = state.letters?.indexOfLast { it.has(x, y) }?.takeIf { it >= 0 } ?: return
                publish { it.copy(picked = if (index in it.picked) it.picked - index else it.picked + index) }
            }

            state.tool == PhotoTool.ERASE -> pick(x, y, state.chosen) { area -> publish { it.copy(chosen = area) } }
            state.tool == PhotoTool.BACKDROP -> pick(x, y, state.shot.backdrop?.subject, exact = true) { area ->
                change(null) { it.copy(backdrop = it.backdrop?.copy(subject = area) ?: Backdrop(area, Backdrop.Kind.OWN)) }
                settle()
            }
        }
    }

    /** Adds what is at this place to [before]. */
    private fun pick(x: Float, y: Float, before: Area?, exact: Boolean = false, onArea: (Area) -> Unit) = work(R.string.photo_looking, listOf(Piece.TOUCH)) {
        val photo = clean(LOOKED)
        val name = minds.with(Piece.TOUCH) { mind ->
            val found = Picker.pick(photo, x, y, mind).let { if (exact) it else grown(it) }
            val all = before?.paint(photo.width, photo.height, ::open) ?: createBitmap(photo.width, photo.height)
            Canvas(all).drawBitmap(found, null, RectF(0f, 0f, all.width.toFloat(), all.height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
            Exporter.keep(all, folder())
        }
        onArea(Area(Area.Kind.FOUND, file = name))
    }

    private fun open(name: String): Bitmap? = Shots.open(File(folder(), name))

    /** A little larger than what was found, or its edge would stay behind. */
    private fun grown(mask: Bitmap): Bitmap {
        val alpha = Darkroom.alpha(mask)
        val radius = (maxOf(mask.width, mask.height) / 200).coerceAtLeast(2)
        val wide = alpha.map { -it }.least(radius).map { -it }
        val points = IntArray(wide.values.size) { Color.argb((wide.values[it] * 255).roundToInt().coerceIn(0, 255), 255, 255, 255) }
        return Bitmap.createBitmap(points, mask.width, mask.height, Bitmap.Config.ARGB_8888)
    }

    fun findLetters() = work(R.string.photo_reading, listOf(Piece.LETTERS)) {
        val photo = clean(LARGE)
        val found = minds.with(Piece.LETTERS) { LetterFinder.find(photo, it) }
        if (found.isEmpty()) _notices.tryEmit(R.string.photo_no_letters)
        publish { it.copy(letters = found, picked = emptySet()) }
    }

    fun pickAll() = publish { state -> state.copy(picked = state.letters.orEmpty().indices.toSet().let { if (state.picked == it) emptySet() else it }) }

    fun clearChosen() = publish { it.copy(chosen = null, picked = emptySet()) }

    fun erase() {
        val state = _state.value ?: return
        val picked = state.picked.mapNotNull { state.letters?.getOrNull(it) }
        if (state.chosen == null && picked.isEmpty()) return
        work(R.string.photo_erasing, listOf(Piece.ERASER)) {
            val photo = clean(LARGE)
            val patches = minds.with(Piece.ERASER) { mind ->
                val by = minOf(1f, 1_600f / maxOf(photo.width, photo.height))
                val (wide, high) = (photo.width * by).roundToInt().coerceAtLeast(1) to (photo.height * by).roundToInt().coerceAtLeast(1)
                val hole = state.chosen?.paint(wide, high, ::open) ?: createBitmap(wide, high)
                Canvas(hole).run {
                    picked.forEach { letters ->
                        val outline = Path().apply { letters.corners.chunked(2).forEachIndexed { at, (x, y) -> if (at == 0) moveTo(x * wide, y * high) else lineTo(x * wide, y * high) }; close() }
                        drawPath(outline, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
                    }
                }
                val context = currentCoroutineContext()
                Eraser.erase(photo, hole, mind) { context.ensureActive() }.map { Patch(Exporter.keep(it.picture, folder()), it.left, it.top, it.right, it.bottom) }
            }
            change(null) { it.copy(patches = it.patches + patches) }
            settle()
            publish { now -> now.copy(chosen = null, letters = now.letters?.filterIndexed { index, _ -> index !in now.picked }, picked = emptySet()) }
        }
    }

    // The background

    /** Finds the people, who then stay when the background changes. */
    fun findPeople(kind: Backdrop.Kind? = null) = work(R.string.photo_looking) {
        val photo = clean(LOOKED)
        val name = minds.withPeople { mind -> PeopleFinder.find(photo, mind)?.let { Exporter.keep(it, folder()) } }
        if (name == null) {
            _notices.tryEmit(R.string.photo_nobody)
            return@work publish { it.copy(aim = Aim.TOUCH) }
        }
        val area = Area(Area.Kind.FOUND, file = name)
        change(null) { it.copy(backdrop = (it.backdrop ?: Backdrop(area, Backdrop.Kind.BLUR)).copy(subject = area).let { new -> if (kind == null) new else new.copy(kind = kind) }) }
        settle()
    }

    /** The people in the photo, as a part of it that can be changed on its own. */
    fun addPeople() = work(R.string.photo_looking) {
        val photo = clean(LOOKED)
        val name = minds.withPeople { mind -> PeopleFinder.find(photo, mind)?.let { Exporter.keep(it, folder()) } } ?: return@work _notices.tryEmit(R.string.photo_nobody).let {}
        addPart(Area(Area.Kind.FOUND, file = name))
    }

    fun addPart(area: Area) {
        change(null) { it.copy(touches = it.touches + Touch(area)) }
        part(undo.now.touches.lastIndex)
    }

    fun putBehind(address: Uri) = work(R.string.photo_wait) {
        val name = withContext(Dispatchers.IO) { Exporter.bring(app, address, folder()) }
        change(null) { it.copy(backdrop = it.backdrop?.copy(kind = Backdrop.Kind.PICTURE, file = name)) }
        settle()
    }

    // Faces and size

    fun findFaces() = work(R.string.photo_looking, listOf(Piece.FACE)) {
        val photo = clean(LARGE)
        val beauty = minds.withFace { detector, landmarks ->
            val faces = FaceFinder.find(photo, detector, landmarks).ifEmpty { return@withFace null }
            val maps = FaceMaps.of(photo, faces)
            fun keep(map: Bitmap?) = map?.let { Exporter.keep(it, folder()) }
            Beauty(keep(maps.skin), keep(maps.teeth), keep(maps.eyes), smooth = 0.4f, glow = 0.15f, white = if (maps.teeth != null) 0.35f else 0f, calm = if (maps.eyes != null) 1f else 0f)
        } ?: return@work _notices.tryEmit(R.string.photo_no_face).let {}
        change(null) { it.copy(beauty = beauty) }
        settle()
    }

    fun enlarge() {
        if (!canEnlarge(undo.now)) return
        work(R.string.photo_enlarging, listOf(Piece.LARGER)) {
            val shot = undo.now
            val photo = withContext(Dispatchers.IO) { shots.base(shot) }
            val context = currentCoroutineContext()
            val name = minds.with(Piece.LARGER) { mind ->
                val large = Enlarger.enlarge(photo, mind) { done ->
                    context.ensureActive()
                    _state.update { it?.copy(busy = Busy(R.string.photo_enlarging, done)) }
                }
                Exporter.keep(large, folder(), clear = false).also { large.recycle() }
            }
            change(null) { it.copy(base = name, width = photo.width * Enlarger.TIMES, height = photo.height * Enlarger.TIMES) }
            settle()
            reload(undo.now)
        }
    }

    // Keeping

    fun keepRecipe(name: String) = shots.keep(name, undo.now)

    fun bring(address: Uri, name: String) = work(R.string.photo_wait) {
        val table = try {
            shots.bring(app, address, name)
        } catch (e: IOException) {
            Log.w("PhotoModel", "No colors in $address", e)
            return@work _notices.tryEmit(R.string.photo_no_table).let {}
        }
        change(null) { it.copy(worn = Worn(table = table.id)) }
        settle()
    }

    fun save(output: PhotoOutput) = work(R.string.photo_saving) {
        // The preview's own pictures are easy to make again.
        fine.forget()
        val saved = Exporter.save(app, shots, undo.now, output)
        _state.update { it?.copy(saved = saved) }
        keep()
    }

    fun savedSeen() {
        _state.update { it?.copy(saved = null) }
    }

    /** The finished photo as a file that other parts of the app can go on with. */
    suspend fun finished(context: Context): File? = try {
        withContext(Dispatchers.Default) {
            val picture = Exporter.picture(context, shots, undo.now, PhotoOutput(longest = 2_400))
            File(folder(), Exporter.keep(picture, folder(), picture.hasAlpha()))
        }
    } catch (e: IOException) {
        Log.w("PhotoModel", "No picture", e)
        null
    }

    /** Remembers everything for the next time. */
    fun keep() {
        val state = _state.value ?: return
        if (!unsaved) return
        unsaved = false
        val picture = state.seen?.picture?.takeIf { state.dressed && state.tool != PhotoTool.CROP }
        shots.save(undo.now, picture)
        if (picture == null) app.scope.launch(Dispatchers.Default) {
            val shot = undo.now
            try {
                shots.keepThumb(shot.id, studio(shot).show(shot, Photos.shrunk(base, QUICK)))
            } catch (e: OutOfMemoryError) {
                Log.w("PhotoModel", "No small picture", e)
            }
        }
    }

    /** Nobody wants to see a photo again to which nothing was done. */
    fun leave() {
        if (_state.value == null) return
        if (undo.now.isPlain && undo.now.base == Shots.ORIGINAL) shots.remove(undo.now.id) else {
            keep()
            shots.tidy(undo.now)
        }
    }

    companion object {
        /** The longer side of the preview, and of the one that is shown while a finger moves. */
        private const val FINE = 1_440
        private const val QUICK = 760
        private const val SAMPLE = 200

        /** How large photos are when something is looked for in them, and when parts of them are made anew. */
        private const val LOOKED = 1_280
        private const val LARGE = 2_560
        private const val REST_MS = 160L

        /** Larger ones are large enough, and would take minutes. */
        fun canEnlarge(shot: Shot) = shot.width.toLong() * shot.height <= 1_300_000
    }
}
