package app.videohook.album

import java.io.Closeable
import java.io.OutputStream
import java.util.Locale

/**
 * Writes a PDF file whose pages are pictures. Android's own writer keeps every picture without squeezing it, and all pages
 * in the memory until the end, which is too much for an album that is meant for a printer.
 */
class Pdf(private val output: OutputStream) : Closeable {
    private var at = 0L

    /** Where each object begins, by its number. */
    private val starts = sortedMapOf<Int, Long>()
    private val pages = ArrayList<Int>()
    private var next = 3

    init {
        // The second line tells programs that move files that this is no text.
        write("%PDF-1.4\n%")
        write(byteArrayOf(0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte()))
        write("\n")
    }

    /** Adds a page of [wide] by [high] millimeters that [jpeg], a picture of [width] by [height] points, fills. */
    fun add(jpeg: ByteArray, width: Int, height: Int, wide: Float, high: Float) {
        val (page, content, picture) = listOf(next, next + 1, next + 2)
        next += 3
        val (w, h) = points(wide) to points(high)
        obj(page) { write("<< /Type /Page /Parent $PAGES 0 R /MediaBox [0 0 $w $h] /Resources << /XObject << /P $picture 0 R >> >> /Contents $content 0 R >>") }
        val draw = "q $w 0 0 $h 0 0 cm /P Do Q"
        obj(content) { write("<< /Length ${draw.length} >>\nstream\n$draw\nendstream") }
        obj(picture) {
            write("<< /Type /XObject /Subtype /Image /Width $width /Height $height /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpeg.size} >>\nstream\n")
            write(jpeg)
            write("\nendstream")
        }
        pages += page
    }

    /** Without this it is no PDF yet. [output] is closed as well. */
    override fun close() {
        output.use {
            obj(CATALOG) { write("<< /Type /Catalog /Pages $PAGES 0 R >>") }
            obj(PAGES) { write("<< /Type /Pages /Count ${pages.size} /Kids [${pages.joinToString(" ") { "$it 0 R" }}] >>") }
            val table = at
            write("xref\n0 $next\n0000000000 65535 f \n")
            starts.values.forEach { write(String.format(Locale.US, "%010d 00000 n \n", it)) }
            write("trailer\n<< /Size $next /Root $CATALOG 0 R >>\nstartxref\n$table\n%%EOF\n")
        }
    }

    private fun obj(number: Int, body: () -> Unit) {
        starts[number] = at
        write("$number 0 obj\n")
        body()
        write("\nendobj\n")
    }

    private fun points(millimeters: Float) = String.format(Locale.US, "%.2f", millimeters / 25.4f * 72)

    private fun write(text: String) = write(text.toByteArray(Charsets.ISO_8859_1))

    private fun write(bytes: ByteArray) {
        output.write(bytes)
        at += bytes.size
    }

    private companion object {
        const val CATALOG = 1
        const val PAGES = 2
    }
}
