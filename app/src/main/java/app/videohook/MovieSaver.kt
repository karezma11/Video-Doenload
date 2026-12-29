package app.videohook

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.graphics.scale
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.EncoderUtil
import app.videohook.data.DownloadItem
import app.videohook.data.SavedFile
import app.videohook.data.Settings
import app.videohook.data.Status
import app.videohook.data.Tags
import app.videohook.edit.Bands
import app.videohook.edit.Gif
import app.videohook.edit.Importer
import app.videohook.edit.Project
import app.videohook.edit.Projector
import app.videohook.edit.Shape
import app.videohook.engine.Cutter
import app.videohook.engine.Format
import app.videohook.engine.MediaSaver
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How large a finished video is, as the number of its rows or columns, whichever are fewer. */
enum class Quality(val short: Int, val label: String) {
    HD(720, "720p"), FULL(1080, "1080p"), QUAD(1440, "2K"), ULTRA(2160, "4K");

    /** Compared to [Shape]. */
    val part: Float get() = short / 1080f

    /** About how many bytes a video of [ms] takes. Android's encoders get about this much for pictures of this size. */
    fun bytes(shape: Shape, ms: Long): Long = ((shape.width * part).toDouble() * (shape.height * part) * 30 * 0.14 + 128_000).toLong() * ms / 8_000
}

/** What comes out: a video, or a moving picture of the part [gif]. */
data class Output(val quality: Quality = Quality.FULL, val gif: LongRange? = null)

/** Writes finished videos, one at a time, whether or not anyone is watching. [SavingService] keeps the phone from stopping it. */
class MovieSaver(private val app: HookApp) {
    data class Work(
        /** The project that is being saved. */
        val project: String,
        val name: String,
        val gif: Boolean = false,
        val done: Float = 0f,
        val saved: SavedFile? = null,
        val failed: Boolean = false,
        private val id: UUID = UUID.randomUUID(),
    ) {
        fun isSameAs(other: Work?) = other?.id == id

        val isOver get() = saved != null || failed
    }

    private val _work = MutableStateFlow<Work?>(null)

    /** What is being saved, or how that ended, until someone has [seen] it. */
    val work: StateFlow<Work?> = _work.asStateFlow()
    private var job: Job? = null

    fun start(project: Project, output: Output) {
        val before = job
        if (before?.isActive == true) return
        val own = Work(project.id, nameOf(project), output.gif != null)
        _work.value = own
        SavingService.start(app)
        job = app.scope.launch {
            // One that was stopped still has its encoder for a moment.
            before?.join()
            val folder = File(app.cacheDir, "cut/${UUID.randomUUID()}").apply { mkdirs() }
            try {
                val exact = Importer(app).exact(project)
                val saved = if (output.gif == null) movie(exact, output.quality, folder) else gif(exact, output.gif, folder)
                _work.update { it?.copy(done = 1f, saved = saved) }
            } catch (e: CancellationException) {
                _work.update { if (own.isSameAs(it)) null else it }
                throw e
            } catch (e: Exception) {
                // Encoders and storage each have their own ways to fail.
                Log.w(TAG, "No video", e)
                _work.update { it?.copy(failed = true) }
            } finally {
                folder.deleteRecursively()
            }
        }
    }

    /** What still needs the files of the project [id], if anything does. */
    fun jobOf(id: String): Job? = job?.takeIf { _work.value?.project == id }

    fun stop() {
        job?.cancel()
        _work.value = null
    }

    fun seen() {
        if (_work.value?.isOver == true) _work.value = null
    }

    private fun progress(done: Float) = _work.update { it?.copy(done = done) }

    fun nameOf(project: Project): String {
        val words = project.name.ifEmpty { project.words.firstOrNull { it.text.isNotBlank() }?.text.orEmpty() }.replace(Regex("\\s+"), " ").trim()
        return words.take(60).ifEmpty { Settings.applied(app).getString(R.string.editor_untitled) }
    }

    @OptIn(UnstableApi::class)
    private suspend fun write(project: Project, part: Float, file: File, onProgress: (Float) -> Unit) {
        val projector = Projector(app, app.kit)
        val cards = withContext(Dispatchers.Default) { projector.cards(project, part) }
        val bands = project.songPhoto?.let { project.song?.let { song -> Bands.of(app, song, project.lengthMs) } }
        Cutter(app).write(projector.film(project, part, smooth = false, cards, bands).composition, file, onProgress)
    }

    private suspend fun movie(project: Project, quality: Quality, folder: File): SavedFile {
        val name = nameOf(project)
        val file = File(folder, "${CutActivity.fileName(name)}.mp4")
        write(project, quality.part, file, ::progress)
        return withContext(Dispatchers.IO) {
            project.coverMs?.let { cover(file, it.coerceIn(0, (project.lengthMs - 1).coerceAtLeast(0))) }
            val saved = MediaSaver(app, app.settings.choices.value.place).save(file)
            if (!isActive) Files.delete(app, saved)
            ensureActive()
            val item = DownloadItem(
                UUID.randomUUID().toString(), url = "", Format.VIDEO_BEST, Status.DONE, title = name, files = listOf(saved), addedAt = System.currentTimeMillis(),
                seconds = ((project.lengthMs + 500) / 1000).toInt().coerceAtLeast(1),
            )
            app.thumbs.saveFrom(file, item.id)
            withContext(Dispatchers.Main) { app.store.add(item) }
            saved
        }
    }

    /** The video is fine without it, so nothing here stops it. */
    private suspend fun cover(file: File, ms: Long) {
        val picture = frames(file) { it(ms, COVER_SIDE) } ?: return
        val bytes = ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        if (!Tags.cover(app, Uri.fromFile(file).toString(), bytes)) Log.w(TAG, "The cover was not written")
    }

    private suspend fun gif(project: Project, part: LongRange, folder: File): SavedFile {
        val file = File(folder, "gif.mp4")
        write(project, GIF_SIDE / 1080f, file) { progress(it * 0.5f) }
        return withContext(Dispatchers.Default) {
            val made = File(folder, "${CutActivity.fileName(nameOf(project))}.gif")
            val times = (part.first until part.last step GIF_EACH_MS).toList()
            made.outputStream().buffered().use { out ->
                var gif: Gif? = null
                frames(file) { frame ->
                    times.forEachIndexed { index, ms ->
                        ensureActive()
                        // The last pictures can be missing when the end was rounded.
                        val picture = frame(ms, 0) ?: return@forEachIndexed
                        val writer = gif ?: Gif(out, picture.width, picture.height).also { gif = it }
                        val pixels = IntArray(picture.width * picture.height)
                        picture.getPixels(pixels, 0, picture.width, 0, 0, picture.width, picture.height)
                        writer.add(pixels, GIF_EACH_MS.toInt())
                        progress(0.5f + 0.5f * (index + 1) / times.size)
                    }
                }
                gif?.end() ?: throw IOException("No pictures in the video")
            }
            withContext(Dispatchers.IO) {
                val saved = MediaSaver(app).savePicture(made)
                if (!isActive) Files.delete(app, saved)
                saved
            }
        }
    }

    /** Lets [use] ask for the pictures of a video: the one at a time, whose longer side is not more than it says. 0 leaves it as it is. */
    private suspend fun <T> frames(file: File, use: suspend ((ms: Long, side: Int) -> Bitmap?) -> T): T {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.path)
            return use { ms, side ->
                val whole = retriever.getFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST)
                val long = whole?.let { maxOf(it.width, it.height) } ?: 0
                if (whole == null || side == 0 || long <= side) whole else whole.scale(whole.width * side / long, whole.height * side / long)
            }
        } finally {
            retriever.release()
        }
    }

    companion object {
        private const val TAG = "MovieSaver"
        private const val COVER_SIDE = 1280
        private const val GIF_SIDE = 360
        private const val GIF_EACH_MS = 100L

        /** Longer ones are too large to be sent. */
        const val LONGEST_GIF_MS = 10_000L

        /** What this phone can write in this [shape]. It takes a moment to find out the first time. */
        @OptIn(UnstableApi::class)
        fun possible(shape: Shape): List<Quality> = Quality.entries.filter { quality ->
            val (width, height) = (shape.width * quality.part).toInt() to (shape.height * quality.part).toInt()
            quality <= Quality.FULL || EncoderUtil.getSupportedEncoders(MimeTypes.VIDEO_H264).any { EncoderUtil.isHardwareAccelerated(it, MimeTypes.VIDEO_H264) && EncoderUtil.isSizeSupported(it, MimeTypes.VIDEO_H264, width, height) }
        }
    }
}
