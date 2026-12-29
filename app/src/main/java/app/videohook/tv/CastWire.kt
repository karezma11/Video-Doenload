package app.videohook.tv

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** One message to or from a Chromecast. [about] says what kind of message it is, and [text] is JSON. */
data class CastMessage(val from: String, val to: String, val about: String, val text: String)

/** How the messages look on their way: a length, and then a few numbered fields. */
object CastWire {
    private const val FROM = 2
    private const val TO = 3
    private const val ABOUT = 4
    private const val KIND = 5
    private const val TEXT = 6

    /** None of them is anywhere near as long. */
    private const val MOST = 1_000_000

    fun write(message: CastMessage, output: OutputStream) {
        val body = ByteArrayOutputStream()
        // The version of the language, which is the first, as 0.
        body.write(1 shl 3)
        body.write(0)
        field(body, FROM, message.from)
        field(body, TO, message.to)
        field(body, ABOUT, message.about)
        // It has text in it, which is 0 too.
        body.write(KIND shl 3)
        body.write(0)
        field(body, TEXT, message.text)
        // In one go, so that two of them can't get mixed up on the way.
        val bytes = ByteArrayOutputStream(body.size() + 4)
        DataOutputStream(bytes).writeInt(body.size())
        body.writeTo(bytes)
        output.write(bytes.toByteArray())
        output.flush()
    }

    private fun field(output: ByteArrayOutputStream, number: Int, text: String) {
        val bytes = text.toByteArray()
        output.write(number shl 3 or 2)
        var length = bytes.size
        while (length >= 0x80) {
            output.write(length and 0x7F or 0x80)
            length = length ushr 7
        }
        output.write(length)
        output.write(bytes)
    }

    /** Waits for the next one. */
    @Throws(IOException::class)
    fun read(input: InputStream): CastMessage {
        val data = DataInputStream(input)
        val length = data.readInt()
        if (length !in 0..MOST) throw IOException("No message has $length bytes")
        val body = ByteArray(length).also(data::readFully)
        val texts = HashMap<Int, String>()
        var at = 0
        fun number(): Int {
            var value = 0
            var shift = 0
            while (true) {
                if (at >= body.size || shift > 28) throw IOException("Broken message")
                val byte = body[at++].toInt()
                value = value or (byte and 0x7F shl shift)
                if (byte >= 0) return value
                shift += 7
            }
        }
        while (at < body.size) {
            val tag = number()
            when (tag and 7) {
                0 -> number()
                2 -> {
                    val size = number()
                    if (size < 0 || size > body.size - at) throw IOException("Broken message")
                    texts[tag ushr 3] = String(body, at, size)
                    at += size
                }

                else -> throw IOException("Broken message")
            }
        }
        return CastMessage(texts[FROM].orEmpty(), texts[TO].orEmpty(), texts[ABOUT].orEmpty(), texts[TEXT].orEmpty())
    }
}
