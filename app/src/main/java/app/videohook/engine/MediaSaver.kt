package app.videohook.engine

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import app.videohook.data.SavedFile
import app.videohook.data.Place
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Copies a finished file where other apps can see it: Download/Video Hook, or with [Place.MEDIA]
 * the Video Hook folder inside Movies or Music.
 */
class MediaSaver(private val context: Context, private val place: Place = Place.DOWNLOADS) {

    @Throws(IOException::class)
    fun save(file: File): SavedFile =
        directory(mimeType(file)).let { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) saveToMediaStore(file, it) else saveToFolder(file, it) }

    /** Puts a sound where the phone's settings look for ringtones. */
    @Throws(IOException::class)
    fun saveRingtone(file: File): SavedFile {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return saveToMediaStore(file, Environment.DIRECTORY_RINGTONES)
        val saved = saveToFolder(file, Environment.DIRECTORY_RINGTONES)
        context.contentResolver.update(Uri.parse(saved.uri), ContentValues().apply { put(MediaStore.Audio.Media.IS_RINGTONE, true) }, null, null)
        return saved
    }

    /** Puts a picture where the gallery finds it. */
    @Throws(IOException::class)
    fun savePicture(file: File): SavedFile = Environment.DIRECTORY_PICTURES.let {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) saveToMediaStore(file, it) else saveToFolder(file, it)
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun saveToMediaStore(file: File, directory: String): SavedFile {
        val resolver = context.contentResolver
        val mime = mimeType(file)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$directory/$FOLDER")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            if (directory == Environment.DIRECTORY_RINGTONES) put(MediaStore.Audio.Media.IS_RINGTONE, true)
        }
        val collection = when (directory) {
            Environment.DIRECTORY_MOVIES -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            Environment.DIRECTORY_PICTURES -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            Environment.DIRECTORY_MUSIC, Environment.DIRECTORY_RINGTONES -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
        }
        val uri = resolver.insert(collection, values)
            ?: throw IOException("Could not create ${file.name}")
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("Could not write ${file.name}")
            output.use { out -> file.inputStream().use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return SavedFile(uri.toString(), mime)
    }

    /** Android 9 and older. */
    @Suppress("DEPRECATION")
    private fun saveToFolder(file: File, directory: String): SavedFile {
        val folder = File(Environment.getExternalStoragePublicDirectory(directory), FOLDER)
        if (!folder.isDirectory && !folder.mkdirs()) throw SecurityException("Cannot write to $folder")
        val target = generateSequence(0) { it + 1 }
            .map { n -> if (n == 0) file.name else "${file.nameWithoutExtension} ($n).${file.extension}" }
            .map { File(folder, it) }
            .first { !it.exists() }
        try {
            file.copyTo(target)
        } catch (e: IOException) {
            target.delete()
            throw e
        }

        // The scanner adds the file to the gallery and gives back the address other apps can open.
        val mime = mimeType(file)
        val scanned = CountDownLatch(1)
        var uri: Uri? = null
        MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf(mime)) { _, result ->
            uri = result
            scanned.countDown()
        }
        scanned.await(15, TimeUnit.SECONDS)
        return SavedFile((uri ?: Uri.fromFile(target)).toString(), mime)
    }

    /** Android only takes videos in Movies and sound in Music, so anything else goes to Download. */
    private fun directory(mime: String): String = when {
        place == Place.DOWNLOADS -> Environment.DIRECTORY_DOWNLOADS
        mime.startsWith("video/") -> Environment.DIRECTORY_MOVIES
        mime.startsWith("audio/") -> Environment.DIRECTORY_MUSIC
        else -> Environment.DIRECTORY_DOWNLOADS
    }

    companion object {
        const val FOLDER = "Video Hook"

        fun mimeType(file: File): String = when (val extension = file.extension.lowercase()) {
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "application/octet-stream"
        }
    }
}
