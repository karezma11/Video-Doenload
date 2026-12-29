package app.videohook.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.core.net.toUri
import app.videohook.edit.Photos
import java.io.ByteArrayOutputStream
import java.io.IOException

/** The pictures inside the songs on the phone. */
object SongCovers {
    /** Throws when the song has none, which is common. */
    @Throws(IOException::class)
    fun load(context: Context, song: String, pixels: Int): Bitmap {
        if (PhoneVideos.isVideo(song)) return PhoneVideos.picture(context, song, pixels)
        val uri = song.toUri()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && PhonePhotos.isPhoto(song)) return Photos.upright(context, uri, pixels.toFloat()) ?: throw IOException("No picture in $song")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.loadThumbnail(uri, Size(pixels, pixels), null)
        } else {
            embedded(context, uri) ?: throw IOException("No picture in $song")
        }
    }

    /** The middle of a video's [picture], as a JPEG to put into a song. Players show covers as squares. */
    fun square(picture: ByteArray): ByteArray? {
        val whole = BitmapFactory.decodeByteArray(picture, 0, picture.size) ?: return null
        val side = minOf(whole.width, whole.height)
        val middle = Bitmap.createBitmap(whole, (whole.width - side) / 2, (whole.height - side) / 2, side, side)
        val fitting = if (side <= MOST_PIXELS) middle else Bitmap.createScaledBitmap(middle, MOST_PIXELS, MOST_PIXELS, true)
        return ByteArrayOutputStream().also { fitting.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
    }

    private const val MOST_PIXELS = 720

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
