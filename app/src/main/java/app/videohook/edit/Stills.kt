package app.videohook.edit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.LruCache
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.graphics.withClip
import androidx.core.graphics.withRotation
import androidx.core.net.toUri
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext

/** Small pictures of clips, and of what a project makes out of them. */
object Stills {
    private const val WIDTH = 270
    private const val HEIGHT = 480
    private const val LARGE = 1080

    private val cache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Every one of them opens a video, and phones don't like many of those at once. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val worker = Dispatchers.IO.limitedParallelism(2)

    private fun key(clip: Clip) = "${clip.address} ${clip.fromMs / 500}"

    private fun dressedKey(clip: Clip) = if (clip.dress == Dress.NONE) key(clip) else "${key(clip)} ${clip.dress}"

    fun cached(clip: Clip): Bitmap? = cache.get(dressedKey(clip))

    /** [clip] as it is shown, or right from its file when it is not [dressed]. */
    suspend fun of(context: Context, clip: Clip, dressed: Boolean = true): Bitmap? = cache.get(if (dressed) dressedKey(clip) else key(clip)) ?: withContext(worker) {
        try {
            val uri = clip.address.toUri()
            val whole = cache.get(key(clip)) ?: (if (clip.photo) Photos.read(context, uri, WIDTH) else moment(context, uri, clip.fromMs))?.also { cache.put(key(clip), it) }
            if (!dressed || clip.dress == Dress.NONE) whole else whole?.let(clip.dress::on)?.also { cache.put(dressedKey(clip), it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Stills", "No picture of ${clip.address}", e)
            null
        }
    }

    /** Right from the file of [clip] and large enough to fill the screen. */
    suspend fun large(context: Context, clip: Clip): Bitmap? = withContext(worker) {
        try {
            if (clip.photo) Photos.read(context, clip.address.toUri(), LARGE) else moment(context, clip.address.toUri(), clip.fromMs, LARGE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Stills", "No picture of ${clip.address}", e)
            null
        }
    }

    /** No side of it is longer than [side]. */
    private fun moment(context: Context, uri: Uri, ms: Long, side: Int = HEIGHT): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, side, side)
            } else {
                retriever.getFrameAtTime(ms * 1000)?.let { it.scale(side * it.width / max(it.width, it.height), side * it.height / max(it.width, it.height)) }
            }
        } finally {
            retriever.release()
        }
    }

    /**
     * About what [project] looks like, drawn without the graphics chip: [picture] in its frame and colors,
     * with its words and what is in the air.
     */
    suspend fun sketch(context: Context, project: Project, picture: Bitmap?, width: Int = 180, words: Boolean = true): Bitmap = withContext(Dispatchers.Default) {
        val height = (width / project.shape.ratio).toInt()
        val painter = Painter(context)
        val result = createBitmap(width, height)
        val canvas = Canvas(result)
        canvas.drawColor(0xFF1B2528.toInt())
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { colorFilter = project.look.grade.filter(project.strength) }
        fun put(place: RectF, alpha: Int = 255) {
            if (picture == null) return
            val scale = max(place.width() / picture.width, place.height() / picture.height)
            val halfX = picture.width * scale / 2
            val halfY = picture.height * scale / 2
            canvas.withClip(place) { drawBitmap(picture, null, RectF(place.centerX() - halfX, place.centerY() - halfY, place.centerX() + halfX, place.centerY() + halfY), Paint(paint).apply { this.alpha = alpha }) }
        }
        if (project.songPhoto == null) {
            val window = project.frame.window(project.shape.ratio)
            if (project.frame != Frame.NONE) put(RectF(0f, 0f, width.toFloat(), height.toFloat()), 110)
            put(RectF(window.left * width, window.top * height, window.right * width, window.bottom * height))
        }
        fun draw(bitmap: Bitmap, place: Place) {
            val halfX = place.width * width / 2
            val halfY = place.height * height / 2
            canvas.withRotation(place.turn, place.x * width, place.y * height) {
                drawBitmap(bitmap, null, RectF(place.x * width - halfX, place.y * height - halfY, place.x * width + halfX, place.y * height + halfY), Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (place.alpha.coerceIn(0f, 1f) * 255).toInt() })
            }
        }
        fun air() {
            val kind = project.sparks.kind ?: return
            val sheets = kind.colors.map { painter.spark(kind, it, 48) }
            for (i in 0 until kind.count) kind.place(i, 1.4f, project.shape.ratio).let { if (it.alpha > 0) draw(sheets[i % sheets.size], it) }
        }
        if (project.songPhoto != null) {
            painter.sketch(canvas, project, picture, ::air)
        } else {
            air()
            painter.frame(project.frame, width, height, project.tint)?.let { canvas.drawBitmap(it, 0f, 0f, null) }
        }
        if (words) project.words.take(3).forEach { line ->
            painter.words(line.copy(entry = if (line.entry == Entry.LINES) Entry.LINES else Entry.NONE), 1, width, height)
                ?.let { draw(it, Place(line.x, line.y, it.width.toFloat() / width, it.height.toFloat() / height)) }
        }
        result
    }
}
