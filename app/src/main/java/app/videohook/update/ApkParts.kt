package app.videohook.update

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The packed bytes of one file inside an APK, from [start] until [end]. */
data class ApkEntry(val crc: Int, val start: Long, val end: Long) {
    val length get() = end - start
}

/** A run of bytes of the new APK. [from] is where the installed APK has the same bytes, or null if it doesn't. */
data class Piece(val start: Long, val end: Long, val from: Long?)

/**
 * Finds what a new version of the app shares with the installed one. Most of the APK is FFmpeg and
 * Python, which rarely change, so an update only has to download the rest.
 */
object ApkParts {
    /** Smaller files cost less to download with their neighbours than in a request of their own. */
    private const val WORTH_KEEPING = 32 * 1024

    private const val END_MARK = 0x06054b50
    private const val END_LENGTH = 22
    private const val ENTRY_MARK = 0x02014b50
    private const val ENTRY_LENGTH = 46
    private const val HEADER_LENGTH = 30
    private const val LENGTHS_FOLLOW = 1 shl 3

    /**
     * Reads the list of files that ends an APK of [size] bytes. [tail] is the APK's last part. The
     * result is empty if the list isn't all in there.
     */
    fun entries(tail: ByteArray, size: Long): List<ApkEntry> {
        val bytes = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN)
        fun short(at: Int) = bytes.getShort(at).toInt() and 0xffff
        fun int(at: Int) = bytes.getInt(at).toLong() and 0xffffffffL

        val end = (tail.size - END_LENGTH downTo 0).firstOrNull { bytes.getInt(it) == END_MARK } ?: return emptyList()
        var at = int(end + 16) - (size - tail.size)
        if (at < 0) return emptyList()

        class Listed(val header: Long, val headerLength: Int, val crc: Int, val packed: Long, val plain: Boolean)
        val listed = mutableListOf<Listed>()
        repeat(short(end + 10)) {
            if (at + ENTRY_LENGTH > end) return emptyList()
            val entry = at.toInt()
            if (bytes.getInt(entry) != ENTRY_MARK) return emptyList()
            val nameLength = short(entry + 28)
            listed += Listed(
                header = int(entry + 42), headerLength = HEADER_LENGTH + nameLength, crc = bytes.getInt(entry + 16),
                packed = int(entry + 20), plain = short(entry + 8) and LENGTHS_FOLLOW == 0,
            )
            at += ENTRY_LENGTH + nameLength + short(entry + 30) + short(entry + 32)
        }
        // Padding goes before a file's bytes, so they end where the next file begins. The signature
        // follows the last file, so nothing says where that one ends.
        return listed.sortedBy { it.header }.zipWithNext().mapNotNull { (file, next) ->
            ApkEntry(file.crc, next.header - file.packed, next.header)
                .takeIf { file.plain && it.start >= file.header + file.headerLength }
        }
    }

    /** Covers the new APK's bytes from 0 until [until], in order. */
    fun plan(new: List<ApkEntry>, installed: List<ApkEntry>, until: Long): List<Piece> {
        // Not by name, because the build shortens names differently every time.
        val same = installed.associateBy { it.crc to it.length }
        val pieces = mutableListOf<Piece>()
        var at = 0L
        for (entry in new) {
            val end = minOf(entry.end, until)
            if (entry.start < at || end - entry.start < WORTH_KEEPING) continue
            val from = same[entry.crc to entry.length]?.start ?: continue
            if (entry.start > at) pieces += Piece(at, entry.start, from = null)
            pieces += Piece(entry.start, end, from)
            at = end
        }
        if (at < until) pieces += Piece(at, until, from = null)
        return pieces
    }
}
