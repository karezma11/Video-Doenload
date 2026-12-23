package app.videohook.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Small files from the web. */
object Web {
    /** The site answered, but not with what was asked for. */
    class Refused(val code: Int) : IOException("HTTP $code")

    /** How the app calls itself where that is asked for. */
    private const val AGENT = "VideoHook"
    private const val MOST_BYTES = 8_000_000

    suspend fun text(address: String): String = withContext(Dispatchers.IO) { read(address, AGENT).decodeToString() }

    fun hash(text: String): String = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Call it off the main thread. */
    @Throws(IOException::class)
    fun read(address: String, agent: String = "Mozilla/5.0"): ByteArray {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("User-Agent", agent)
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw Refused(connection.responseCode)
            val output = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    if (output.size() > MOST_BYTES) throw IOException("Too large")
                }
            }
            return output.toByteArray()
        } finally {
            connection.disconnect()
        }
    }
}
