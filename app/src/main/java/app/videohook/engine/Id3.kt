package app.videohook.engine

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/** Puts a cover into an MP3 file, where every player looks for it. */
object Id3 {
    private const val HEADER = 10
    private const val MOST_TAG_BYTES = 8 * 1024 * 1024

    /** A finished download is worth more than its cover, so [file] only changes once the new one is complete. */
    @Throws(IOException::class)
    fun addCover(file: File, jpeg: ByteArray): Boolean {
        val part = File(file.parentFile, "${file.name}.cover")
        try {
            file.inputStream().buffered().use { input ->
                input.mark(HEADER)
                val header = ByteArray(HEADER).also { input.readFully(it) }
                val hasTag = header.decodeToString(0, 3) == "ID3"
                val version = if (hasTag) header[3].toInt() else 3
                val frames = if (hasTag) {
                    // Forms that ffmpeg doesn't write, and that would need more than another frame.
                    if (version !in 3..4 || header[5].toInt() != 0) return false
                    val size = syncSafe(header, 6)
                    if (size > MOST_TAG_BYTES) return false
                    withoutPadding(ByteArray(size).also { input.readFully(it) }, version) ?: return false
                } else {
                    input.reset()
                    ByteArray(0)
                }
                val all = frames + cover(jpeg, version)
                part.outputStream().buffered().use { output ->
                    output.write("ID3".toByteArray() + byteArrayOf(version.toByte(), 0, 0) + syncSafe(all.size))
                    output.write(all)
                    input.copyTo(output)
                }
            }
            return part.renameTo(file)
        } finally {
            part.delete()
        }
    }

    /** Null when there is a picture already, or something else than frames. */
    private fun withoutPadding(tag: ByteArray, version: Int): ByteArray? {
        var at = 0
        while (at + HEADER <= tag.size && tag[at].toInt() != 0) {
            if (tag.decodeToString(at, at + 4) == "APIC") return null
            at += HEADER + if (version == 4) syncSafe(tag, at + 4) else number(tag, at + 4)
            if (at < 0 || at > tag.size) return null
        }
        return tag.copyOf(at)
    }

    private fun cover(jpeg: ByteArray, version: Int): ByteArray {
        val body = ByteArrayOutputStream(jpeg.size + 16)
        body.write(0)
        body.write("image/jpeg".toByteArray())
        // The end of the type, then 3 for the front cover, and a description without words.
        body.write(byteArrayOf(0, 3, 0))
        body.write(jpeg)
        val size = if (version == 4) syncSafe(body.size()) else ByteArray(4) { (body.size() ushr (24 - 8 * it)).toByte() }
        return "APIC".toByteArray() + size + byteArrayOf(0, 0) + body.toByteArray()
    }

    /** Sizes here leave out the highest bit of each byte. */
    private fun syncSafe(size: Int) = ByteArray(4) { (size ushr (21 - 7 * it) and 0x7F).toByte() }

    private fun syncSafe(from: ByteArray, at: Int) = (0..3).fold(0) { sum, i -> (sum shl 7) or (from[at + i].toInt() and 0x7F) }
    private fun number(from: ByteArray, at: Int) = (0..3).fold(0) { sum, i -> (sum shl 8) or (from[at + i].toInt() and 0xFF) }

    private fun java.io.InputStream.readFully(into: ByteArray) {
        var at = 0
        while (at < into.size) {
            val count = read(into, at, into.size - at)
            if (count < 0) throw IOException("The file ends early")
            at += count
        }
    }
}
