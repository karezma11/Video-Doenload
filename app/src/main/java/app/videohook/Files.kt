package app.videohook

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import app.videohook.data.SavedFile
import java.io.File

object Files {
    /** Opens Android's installer for a downloaded [update] of this app. */
    fun installIntent(context: Context, update: File): Intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(
            FileProvider.getUriForFile(context, "${context.packageName}.updates", update),
            "application/vnd.android.package-archive",
        )
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    fun viewIntent(file: SavedFile): Intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(Uri.parse(file.uri), file.mimeType)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

    /** What [file] of another app is called, without its ending. */
    fun nameOf(context: Context, file: Uri): String? = try {
        context.contentResolver.query(file, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }?.substringBeforeLast('.')
    } catch (_: RuntimeException) {
        // Other apps answer in their own ways.
        null
    }

    /** Only works for files this installation saved, which are the only ones in the list. */
    fun delete(context: Context, file: SavedFile) {
        try {
            context.contentResolver.delete(file.uri.toUri(), null, null)
        } catch (e: Exception) {
            Log.w("Files", "Could not delete ${file.uri}", e)
        }
    }

    fun shareIntent(files: List<SavedFile>): Intent {
        val uris = files.map { Uri.parse(it.uri) }
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
        send.type = files.map { it.mimeType }.distinct().singleOrNull() ?: "*/*"
        return Intent.createChooser(send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)
    }
}
