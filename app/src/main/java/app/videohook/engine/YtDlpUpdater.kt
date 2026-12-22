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
class YtDlpUpdater(context: Context, private val open: (file: String) -> InputStream = ::openReleased) {
    // The library starts Python with this path. It comes as one packed file, and Python would have to
    // compile that anew for every run, which takes a phone seconds. In a folder it compiles once.
    private val installed = File(context.noBackupFilesDir, "youtubedl-android/yt-dlp/$FILE")
    private val fresh = File(installed.parentFile, "$FILE.new")
    private val old = File(installed.parentFile, "$FILE.old")

    fun version(): String? = try {
        VERSION.find(File(installed, "yt_dlp/version.py").readText())?.groupValues?.get(1)
    } catch (_: IOException) {
        null
    }

    /** False until a run has left the compiled files behind. */
    fun isCompiled(): Boolean = File(installed, "yt_dlp/extractor/youtube/__pycache__").exists()

    /** Unpacks the file that came with the app. */
    @Throws(IOException::class)
    fun unpack() {
        if (!installed.isFile) return
        // An update that was cut short can leave a newer one waiting.
        if (checksumOf(fresh) == null) unpack(installed)
        install()
    }

    /** Downloads a newer version, if there is one, for [install]. Nothing that runs notices. */
    @Throws(IOException::class)
    fun fetch() {
        if (checksumOf(fresh) != null) return // The last one still waits for its turn.
        val expected = open("SHA2-256SUMS").use { checksum(it.reader().readText(), FILE) }
            ?: throw IOException("No checksum published for $FILE")
        if (expected == checksumOf(installed)) return

        val file = File(installed.parentFile, "$FILE.part")
        try {
            open(FILE).use { input -> file.outputStream().use { input.copyTo(it) } }
            if (file.inputStream().use(::sha256) != expected) throw IOException("Downloaded $FILE does not match its checksum")
            unpack(file)
        } finally {
            file.delete()
        }
    }

    /** Puts what was unpacked last in place, and returns false if there is nothing. Only for when yt-dlp isn't running. */
    @Throws(IOException::class)
    fun install(): Boolean {
        if (checksumOf(fresh) == null) return false
        old.deleteRecursively()
        if (installed.exists() && !installed.renameTo(old)) throw IOException("Could not replace $FILE")
        if (!fresh.renameTo(installed)) {
            old.renameTo(installed)
            throw IOException("Could not install $FILE")
        }
        old.deleteRecursively()
        return true
    }

    private fun unpack(file: File) {
        fresh.deleteRecursively()
        fresh.mkdirs()
        file.inputStream().use { unzip(it, fresh) }
        // Written last, so that a folder with it is complete.
        File(fresh, CHECKSUM).writeText(file.inputStream().use(::sha256))
    }

    private fun checksumOf(folder: File): String? = File(folder, CHECKSUM).takeIf { it.isFile }?.readText()

    companion object {
        private const val FILE = "yt-dlp"
        private const val CHECKSUM = "release.sha256"
        private val VERSION = Regex("""__version__\s*=\s*['"]([^'"]+)['"]""")
        private const val RELEASE = "https://github.com/yt-dlp/yt-dlp/releases/latest/download"

        /** Downloads a file of the latest release. */
        private fun openReleased(file: String): InputStream {
            val connection = URL("$RELEASE/$file").openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                connection.disconnect()
                throw IOException("HTTP $code for $file")
            }
            return connection.inputStream
        }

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

        /** The yt-dlp file is a "#!" line followed by a zip. */
        fun unzip(raw: InputStream, folder: File) {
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
            var files = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                val file = File(folder, entry.name)
                if (!file.canonicalPath.startsWith(folder.canonicalPath + File.separator)) throw IOException("Bad path ${entry.name}")
                if (entry.isDirectory) continue
                file.parentFile?.mkdirs()
                file.outputStream().use { zip.copyTo(it) }
                files++
            }
            if (files == 0) throw IOException("Not a yt-dlp file")
        }
    }
}
