package app.videohook.lan

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import java.io.IOException
import jcifs.smb.SmbRandomAccessFile

/** Lets the player read a file that is on another computer. */
@OptIn(UnstableApi::class)
class LanDataSource(private val lan: Lan) : BaseDataSource(true) {
    private var file: SmbRandomAccessFile? = null
    private var address: Uri? = null
    private var left = 0L

    // The player asks for a few bytes at a time while it finds its way through a file, and each question takes a trip to the computer and back.
    private val piece = ByteArray(PIECE)
    private var from = 0
    private var to = 0

    override fun open(spec: DataSpec): Long {
        transferInitializing(spec)
        address = spec.uri
        from = 0
        to = 0
        left = network {
            val place = lan.file(spec.uri)
            val length = place.length()
            if (spec.position > length) throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            file = SmbRandomAccessFile(place, "r").apply { seek(spec.position) }
            if (spec.length == C.LENGTH_UNSET.toLong()) length - spec.position else minOf(spec.length, length - spec.position)
        }
        transferStarted(spec)
        return left
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (left == 0L) return C.RESULT_END_OF_INPUT
        if (from == to) {
            from = 0
            to = network { file?.read(piece, 0, minOf(PIECE.toLong(), left).toInt()) ?: -1 }.coerceAtLeast(0)
            if (to == 0) return C.RESULT_END_OF_INPUT
        }
        val count = minOf(length, to - from)
        piece.copyInto(buffer, offset, from, from + count)
        from += count
        left -= count
        bytesTransferred(count)
        return count
    }

    override fun getUri(): Uri? = address

    override fun close() {
        address = null
        val open = file ?: return
        file = null
        try {
            network { open.close() }
        } finally {
            transferEnded()
        }
    }

    private fun <T> network(action: () -> T): T = try {
        action()
    } catch (e: DataSourceException) {
        throw e
    } catch (e: IOException) {
        throw DataSourceException(e, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
    } catch (e: RuntimeException) {
        throw DataSourceException(e, PlaybackException.ERROR_CODE_IO_UNSPECIFIED)
    }

    private companion object {
        const val PIECE = 256 * 1024
    }
}
