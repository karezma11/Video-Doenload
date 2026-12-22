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
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Copies a finished file into the phone's Download/Video Hook folder. */
class MediaSaver(private val context: Context) {

    @Throws(IOException::class)
    fun save(file: File): SavedFile =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) saveToMediaStore(file) else saveToFolder(file)

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun saveToMediaStore(file: File): SavedFile {
        val resolver = context.contentResolver
        val mime = mimeType(file)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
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
    private fun saveToFolder(file: File): SavedFile {
        val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FOLDER)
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
