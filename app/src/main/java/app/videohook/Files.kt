package app.videohook

import android.content.Intent
import android.net.Uri
import app.videohook.data.SavedFile

object Files {
    fun viewIntent(file: SavedFile): Intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(Uri.parse(file.uri), file.mimeType)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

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
