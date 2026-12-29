package app.videohook.photo

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.videohook.HookApp
import app.videohook.data.SavedFile
import app.videohook.data.Settings
import app.videohook.edit.Painter
import app.videohook.edit.Photos
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What all photos get. With [improve], each also gets the light that it needs itself. */
data class BatchLook(val improve: Boolean = false, val adjust: Adjust = Adjust.PLAIN, val worn: Worn = Worn.NONE) {
    val isPlain get() = !improve && adjust.isPlain && worn.isNone
}

data class BatchState(
    val photos: List<Uri> = emptyList(),
    val look: BatchLook = BatchLook(),
    /** How many are finished while they are saved. */
    val done: Int? = null,
    val saved: List<SavedFile>? = null,
    /** How many could not be opened or saved. */
    val failed: Int = 0,
)

/** Gives many photos the same look, and saves each as a new one. */
class BatchModel(application: Application) : AndroidViewModel(application) {
    private val app = application as HookApp
    private val _state = MutableStateFlow(BatchState())
    val state: StateFlow<BatchState> = _state.asStateFlow()
    private val studio by lazy { Studio(File(app.cacheDir, "batch"), Painter(Settings.applied(app)), app.shots::table) }
    private val drawing = Mutex()
    private val small = object : LinkedHashMap<Uri, Bitmap?>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Uri, Bitmap?>) = size > KEPT
    }
    private var working: Job? = null

    fun open(photos: List<Uri>) {
        if (_state.value.photos.isEmpty()) _state.value = BatchState(photos.distinct())
    }

    fun remove(photo: Uri) = _state.update { it.copy(photos = it.photos - photo) }

    fun wear(look: BatchLook) = _state.update { it.copy(look = look) }

    /** What [look] makes of [photo], small. */
    suspend fun sample(photo: Uri, look: BatchLook): Bitmap? = drawing.withLock {
        withContext(Dispatchers.Default) {
            try {
                val picture = small.getOrPut(photo) { Photos.upright(app, photo, SAMPLE) } ?: return@withContext null
                studio.show(shot(picture, look), picture)
            } catch (e: IOException) {
                Log.w("BatchModel", "Can't open $photo", e)
                null
            } catch (e: SecurityException) {
                // The app that shared it took it back.
                Log.w("BatchModel", "Not allowed to open $photo", e)
                null
            }
        }
    }

    private fun shot(picture: Bitmap, look: BatchLook) =
        Shot("batch", "", picture.width, picture.height, adjust = if (look.improve) Auto.improve(Photos.shrunk(picture, 760), look.adjust) else look.adjust, worn = look.worn)

    fun save(output: PhotoOutput) {
        if (working?.isActive == true) return
        val (photos, look) = _state.value
        working = viewModelScope.launch {
            _state.update { it.copy(done = 0, failed = 0) }
            val saved = mutableListOf<SavedFile>()
            var failed = 0
            try {
                photos.forEachIndexed { index, photo ->
                    try {
                        saved += save(photo, look, output, index)
                    } catch (e: IOException) {
                        Log.w("BatchModel", "Can't save $photo", e)
                        failed++
                    } catch (e: SecurityException) {
                        Log.w("BatchModel", "Not allowed to open $photo", e)
                        failed++
                    }
                    _state.update { it.copy(done = index + 1) }
                }
            } finally {
                // Who stops in the middle still wants to know what is there already.
                _state.update { it.copy(done = null, saved = saved.takeIf { it.isNotEmpty() || failed > 0 }, failed = failed) }
            }
        }
    }

    @Throws(IOException::class)
    private suspend fun save(photo: Uri, look: BatchLook, output: PhotoOutput, index: Int): SavedFile = withContext(Dispatchers.Default) {
        fun open() = app.contentResolver.openInputStream(photo) ?: throw FileNotFoundException("$photo")
        var points = Exporter.most(app)
        while (true) {
            try {
                val (wide, high) = Photos.size(::open) ?: throw IOException("$photo is no photo")
                val most = sqrt(points / (wide.toFloat() * high)).coerceAtMost(1f) * maxOf(wide, high)
                val picture = Photos.upright(app, photo, minOf(most, (output.longest ?: Int.MAX_VALUE).toFloat())) ?: throw IOException("$photo is no photo")
                val finished = Studio(File(app.cacheDir, "batch"), Painter(app), app.shots::table).finish(shot(picture, look), picture)
                return@withContext Exporter.save(app, finished, output.format, ::open, Exporter.name() + "_${index + 1}").also { finished.recycle() }
            } catch (e: OutOfMemoryError) {
                points /= 2
                if (points < 1_000_000) throw IOException(e)
            }
        }
        @Suppress("UNREACHABLE_CODE")
        error("Never here")
    }

    fun stop() {
        working?.cancel()
    }

    private companion object {
        const val SAMPLE = 360f
        const val KEPT = 60
    }
}
