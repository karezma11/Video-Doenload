package app.videohook.tv

import java.util.Locale

/**
 * Sites keep the picture and the sound of better qualities apart, and TVs only put them together
 * again when a list tells them what is where. This writes such a list for two files.
 */
object Dash {
    /** Where the index of a file is, and what it says. [start] is the last byte of what has to be read before anything can be played. */
    data class Index(val start: Long, val from: Long, val to: Long, val seconds: Double)

    data class Part(val address: String, val type: String, val codecs: String, val index: Index, val bitsPerSecond: Long)

    /** Looks for the index in the first bytes of an MP4 file. Null when there is none. */
    fun index(head: ByteArray): Index? {
        fun number(at: Int, bytes: Int): Long? = if (at + bytes > head.size) null else (0 until bytes).fold(0L) { sum, i -> sum shl 8 or (head[at + i].toLong() and 0xFF) }
        var at = 0
        var start = -1L
        while (true) {
            val size = number(at, 4) ?: return null
            val name = if (at + 8 > head.size) return null else String(head, at + 4, 4, Charsets.ISO_8859_1)
            if (size < 8) return null
            if (name == "moov") start = at + size - 1
            if (name == "sidx") {
                if (start < 0) return null
                val long = head.getOrNull(at + 8)?.toInt() == 1
                val scale = number(at + 16, 4)?.takeIf { it > 0 } ?: return null
                val list = at + 20 + (if (long) 16 else 8) + 2
                val count = number(list, 2) ?: return null
                val length = (0 until count.toInt()).sumOf { number(list + 2 + it * 12 + 4, 4) ?: return null }
                return Index(start, at.toLong(), at + size - 1, length.toDouble() / scale)
            }
            if (name == "moof" || name == "mdat") return null
            if (at + size > Int.MAX_VALUE) return null
            at += size.toInt()
        }
    }

    fun list(parts: List<Part>): String {
        val seconds = String.format(Locale.US, "%.3f", parts.maxOf { it.index.seconds })
        val sets = parts.withIndex().joinToString("") { (number, part) ->
            """<AdaptationSet id="$number" mimeType="${part.type}" subsegmentAlignment="true"><Representation id="$number" codecs="${part.codecs}" bandwidth="${part.bitsPerSecond}">""" +
                "<BaseURL>${part.address}</BaseURL>" +
                """<SegmentBase indexRange="${part.index.from}-${part.index.to}"><Initialization range="0-${part.index.start}"/></SegmentBase></Representation></AdaptationSet>"""
        }
        return """<?xml version="1.0" encoding="UTF-8"?><MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="static" minBufferTime="PT2S" """ +
            """profiles="urn:mpeg:dash:profile:isoff-on-demand:2011" mediaPresentationDuration="PT${seconds}S"><Period>$sets</Period></MPD>"""
    }

    /** What the picture is made with, read from the start of an MP4 file, such as "avc1.640028". Null for what older TVs can't show. */
    fun videoCodecs(head: ByteArray): String? {
        val at = find(head, "avcC") ?: return null
        if (at + 8 > head.size) return null
        return "avc1." + (5..7).joinToString("") { "%02x".format(head[at + it]) }
    }

    private fun find(head: ByteArray, name: String): Int? {
        val sign = name.toByteArray(Charsets.ISO_8859_1)
        return (0..head.size - sign.size).firstOrNull { at -> sign.indices.all { head[at + it] == sign[it] } }
    }
}
