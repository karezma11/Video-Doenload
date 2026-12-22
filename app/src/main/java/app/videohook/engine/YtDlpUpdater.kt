package app.videohook.engine

import android.content.Context
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Keeps yt-dlp current. Sites change often and an old yt-dlp stops working, so this matters more
 * than updating the app itself.
 *
 * The library has its own updater, but it uses GitHub's API, which allows few requests per address,
 * and many phones on a mobile network share one address. This one downloads the release file
 * directly and checks it against the release's published SHA-256.
 */
class YtDlpUpdater(private val context: Context) {
    private val installed get() = File(context.noBackupFilesDir, "youtubedl-android/yt-dlp/yt-dlp")

    fun version(): String? = runCatching { installed.inputStream().use(::readVersion) }.getOrNull()

    /** Returns true if a newer version was installed. */
    @Throws(IOException::class)
    fun update(): Boolean {
        val expected = open("$RELEASE/SHA2-256SUMS").use { checksum(it.reader().readText(), FILE) }
            ?: throw IOException("No checksum published for $FILE")
        if (installed.exists() && installed.inputStream().use(::sha256) == expected) return false

        // Same folder as the installed file, so the final rename is atomic.
        val fresh = File(installed.parentFile, "$FILE.new")
        try {
            fresh.parentFile?.mkdirs()
            open("$RELEASE/$FILE").use { input -> fresh.outputStream().use { input.copyTo(it) } }
            if (fresh.inputStream().use(::sha256) != expected) throw IOException("Downloaded $FILE does not match its checksum")
            if (!fresh.renameTo(installed)) throw IOException("Could not install $FILE")
        } finally {
            fresh.delete()
        }
        return true
    }

    private fun open(url: String): InputStream {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 20_000
        val code = connection.responseCode
        if (code != HttpURLConnection.HTTP_OK) {
            connection.disconnect()
            throw IOException("HTTP $code for $url")
        }
        return connection.inputStream
    }

    companion object {
        private const val FILE = "yt-dlp"
        private const val RELEASE = "https://github.com/yt-dlp/yt-dlp/releases/latest/download"

        fun checksum(sums: String, file: String): String? = sums.lineSequence()
            .map { it.trim().split(Regex("""\s+""")) }
            .firstOrNull { it.size == 2 && it[1].removePrefix("*") == file }
            ?.first()?.lowercase()

        fun sha256(input: InputStream): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        /** The yt-dlp file is a "#!" line followed by a zip that holds yt_dlp/version.py. */
        fun readVersion(raw: InputStream): String? {
            val input = BufferedInputStream(raw)
            input.mark(2)
            val hasShebang = input.read() == '#'.code
            input.reset()
            if (hasShebang) {
                while (true) {
                    val byte = input.read()
                    if (byte < 0 || byte == '\n'.code) break
                }
            }
            val zip = ZipInputStream(input)
            while (true) {
                val entry = zip.nextEntry ?: return null
                if (entry.name == "yt_dlp/version.py") {
                    return Regex("""__version__\s*=\s*['"]([^'"]+)['"]""")
                        .find(zip.readBytes().decodeToString())?.groupValues?.get(1)
                }
            }
        }
    }
}
