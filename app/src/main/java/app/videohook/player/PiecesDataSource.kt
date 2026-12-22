package app.videohook.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener

/**
 * Reads a file in pieces of [size] bytes. YouTube slows down, or refuses, a request for a whole
 * file, so yt-dlp downloads this way too.
 */
@OptIn(UnstableApi::class)
class PiecesDataSource(private val upstream: HttpDataSource, private val size: Long = 10L * 1024 * 1024) : DataSource {
    private var spec: DataSpec? = null
    private var position = 0L

    // Where the last piece ends, or C.LENGTH_UNSET when the server doesn't say how long the file is.
    private var end = 0L

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        position = dataSpec.position
        end = if (dataSpec.length == C.LENGTH_UNSET.toLong()) Long.MAX_VALUE else dataSpec.position + dataSpec.length
        val opened = openPiece()
        if (end == Long.MAX_VALUE) {
            val total = upstream.responseHeaders.entries
                .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
                ?.value?.firstOrNull()?.substringAfterLast('/')?.toLongOrNull()
            // The rest can't be asked for in pieces when it isn't known where it ends.
            if (total == null) {
                end = C.LENGTH_UNSET.toLong()
                if (opened < size) return opened
                upstream.close()
                return upstream.open(dataSpec)
            }
            end = total
        }
        return end - position
    }

    private fun openPiece(): Long = upstream.open(
        spec!!.buildUpon().setPosition(position).setLength(minOf(size, end - position)).build(),
    )

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        while (true) {
            val count = upstream.read(buffer, offset, length)
            if (count != C.RESULT_END_OF_INPUT) {
                position += count
                return count
            }
            if (end == C.LENGTH_UNSET.toLong() || position >= end) return C.RESULT_END_OF_INPUT
            upstream.close()
            openPiece()
        }
    }

    override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() = upstream.close()
}
