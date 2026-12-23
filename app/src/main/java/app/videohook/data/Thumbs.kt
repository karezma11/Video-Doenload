package app.videohook.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Small pictures for the library, kept in the app so they also work offline and for sound files. */
class Thumbs(private val folder: File) {
    fun file(id: String) = File(folder, "$id.jpg")

    /** Where [Picture][app.videohook.ui.Picture] and the player find it. */
    fun address(id: String): String = Uri.fromFile(file(id)).toString()

    private val _ready = MutableStateFlow(folder.list().orEmpty().filter { it.endsWith(".jpg") }.map { it.removeSuffix(".jpg") }.toSet())

    /** The downloads that have a picture. */
    val ready: StateFlow<Set<String>> = _ready.asStateFlow()

    fun remove(id: String) {
        file(id).delete()
        _ready.update { it - id }
    }

    /** For a file that was made from another one. */
    fun copy(picture: File, id: String) = attempt(id) { BitmapFactory.decodeFile(picture.path) }

    /** Saves the site's own picture. */
    fun saveFrom(address: String, id: String) = attempt(id) { decode(Web.read(address)) }

    /** For when the site has none, or Android can't read it: a moment from the video, or the song's cover. */
    fun saveFrom(media: File, id: String) = saveFrom(id) { it.setDataSource(media.path) }

    /** For files saved before the app kept pictures. */
    fun saveFrom(context: Context, media: Uri, id: String) = saveFrom(id) { it.setDataSource(context, media) }

    private fun saveFrom(id: String, open: (MediaMetadataRetriever) -> Unit) = attempt(id) {
        val retriever = MediaMetadataRetriever()
        try {
            open(retriever)
            retriever.embeddedPicture?.let(::decode) ?: retriever.getFrameAtTime(1_000_000)?.let(::shrink)
        } finally {
            retriever.release()
        }
    }

    private fun attempt(id: String, picture: () -> Bitmap?) {
        try {
            val bitmap = picture() ?: return
            folder.mkdirs()
            val part = File(folder, "$id.part")
            part.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            if (part.renameTo(file(id))) _ready.update { it + id }
        } catch (e: Exception) {
            // The retriever fails in many ways, and a missing picture never matters enough to stop for.
            Log.w("Thumbs", "No picture for $id", e)
        }
    }

    companion object {
        private const val WIDTH = 640

        /** How long a saved file plays, or null when Android can't tell. */
        fun seconds(context: Context, media: Uri): Int? {
            val retriever = MediaMetadataRetriever()
            return try {
                retriever.setDataSource(context, media)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { (it / 1000).toInt() }
            } catch (e: Exception) {
                Log.w("Thumbs", "No length for $media", e)
                null
            } finally {
                retriever.release()
            }
        }

        fun decode(bytes: ByteArray): Bitmap? {
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
            val sample = generateSequence(1) { it * 2 }.first { size.outWidth / (it * 2) < WIDTH }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        }

        private fun shrink(bitmap: Bitmap): Bitmap =
            if (bitmap.width <= WIDTH) bitmap else Bitmap.createScaledBitmap(bitmap, WIDTH, bitmap.height * WIDTH / bitmap.width, true)
    }
}
