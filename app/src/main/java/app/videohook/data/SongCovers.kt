package app.videohook.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.core.net.toUri
import java.io.IOException

/** The pictures inside the songs on the phone. */
object SongCovers {
    /** Throws when the song has none, which is common. */
    @Throws(IOException::class)
    fun load(context: Context, song: String, pixels: Int): Bitmap {
        val uri = song.toUri()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.loadThumbnail(uri, Size(pixels, pixels), null)
        } else {
            embedded(context, uri) ?: throw IOException("No picture in $song")
        }
    }

    private fun embedded(context: Context, uri: Uri): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.embeddedPicture?.let(Thumbs::decode)
        } catch (e: RuntimeException) {
            throw IOException(e)
        } finally {
            retriever.release()
        }
    }
}
