package app.videohook.edit

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.core.net.toUri
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Turns files that someone chose into clips. */
class Importer(private val context: Context) {
    /** Leaves out what can't be opened. Photos are copied to [folder]. Videos stay where they are, since they can be large. */
    suspend fun clips(files: List<Uri>, folder: File): List<Clip> = withContext(Dispatchers.IO) {
        files.mapNotNull { file ->
            try {
                clip(file, folder)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Files come from many apps, and the retriever fails in many ways.
                Log.w(TAG, "Can't use $file", e)
                null
            }
        }
    }

    private fun clip(file: Uri, folder: File): Clip? {
        if (isPhoto(file)) return Clip.photo(Uri.fromFile(Photos.keep(context, file, folder, UUID.randomUUID().toString())).toString())
        keepAccess(file)
        val length = lengthOf(file) ?: return null
        return Clip.video(file.toString(), length)
    }

    /** The length of the video or sound in [file], in milliseconds. */
    fun lengthOf(file: Uri): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, file)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it >= Clip.SHORTEST_MS }
        } finally {
            retriever.release()
        }
    }

    private fun isPhoto(file: Uri): Boolean {
        val type = context.contentResolver.getType(file) ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.toString().substringAfterLast('.', "").lowercase())
        if (type != null) return type.startsWith("image/")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(file)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        return bounds.outWidth > 0
    }

    /** The app may only open a chosen file later when it asks for that now. Files of its own need no such thing. */
    fun keepAccess(file: Uri) {
        if (file.scheme != ContentResolver.SCHEME_CONTENT) return
        try {
            context.contentResolver.takePersistableUriPermission(file, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            Log.i(TAG, "$file can't be kept: ${e.message}")
        }
    }

    /** Without the clips and the song whose files are gone. */
    suspend fun present(project: Project): Project = withContext(Dispatchers.IO) {
        val gone = (project.clips + project.material).map { it.address }.distinct().filterNot(::canOpen).toSet()
        val song = project.song?.takeIf { canOpen(it.address) }
        if (gone.isEmpty()) return@withContext if (song == project.song) project else project.copy(song = song)
        project.clips.indices.reversed().fold(project.copy(song = song)) { left, index -> if (project.clips[index].address in gone) left.remove(index) else left }
    }

    private fun canOpen(address: String): Boolean = try {
        context.contentResolver.openFileDescriptor(address.toUri(), "r")?.use { true } ?: false
    } catch (e: Exception) {
        Log.w(TAG, "$address is gone", e)
        false
    }

    private companion object {
        const val TAG = "Importer"
    }
}
