package app.videohook

import androidx.test.core.app.ApplicationProvider
import app.videohook.engine.YtDlpUpdater
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class YtDlpUpdaterTest {
    private fun program(vararg files: Pair<String, String>, shebang: Boolean = true): ByteArray {
        val bytes = ByteArrayOutputStream()
        if (shebang) bytes.write("#!/usr/bin/env python3\n".toByteArray())
        ZipOutputStream(bytes).use { zip ->
            files.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
            }
        }
        return bytes.toByteArray()
    }

    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val folder = File(context.noBackupFilesDir, "youtubedl-android/yt-dlp").apply { mkdirs() }
    private val installed = File(folder, "yt-dlp")
    private val published = File(context.filesDir, "release").apply { mkdirs() }
    private val updater = YtDlpUpdater(context) { File(published, it).inputStream() }

    private fun version(name: String) = program("__main__.py" to "import yt_dlp", "yt_dlp/version.py" to "# auto\n__version__ = '$name'\n")

    private fun publish(file: ByteArray) {
        File(published, "yt-dlp").writeBytes(file)
        File(published, "SHA2-256SUMS").writeText("${YtDlpUpdater.sha256(file.inputStream())}  yt-dlp\n")
    }

    @Test
    fun `the file that comes with the app becomes a folder`() {
        for (shebang in listOf(true, false)) {
            installed.deleteRecursively()
            installed.writeBytes(program("__main__.py" to "import yt_dlp", "yt_dlp/version.py" to "__version__ = '2026.12.12'", shebang = shebang))
            updater.unpack()
            assertEquals("import yt_dlp", File(installed, "__main__.py").readText())
            assertEquals("2026.12.12", updater.version())
            assertEquals("nothing is left over", listOf("yt-dlp"), folder.list()!!.toList())
        }
    }

    @Test
    fun `a newer one waits until it is installed`() {
        installed.writeBytes(version("2026.12.12"))
        updater.unpack()
        publish(version("2026.12.20"))
        updater.fetch()
        assertEquals("2026.12.12", updater.version())
        assertTrue(updater.isWaiting())
        updater.install()
        assertEquals("2026.12.20", updater.version())
        assertFalse(updater.isWaiting())
        assertEquals("nothing is left over", listOf("yt-dlp"), folder.list()!!.toList())
    }

    @Test
    fun `a file that doesn't match its checksum is not installed`() {
        installed.writeBytes(version("2026.12.12"))
        updater.unpack()
        publish(version("2026.12.20"))
        File(published, "yt-dlp").appendText("x")
        assertThrows(IOException::class.java) { updater.fetch() }
        updater.install()
        assertEquals("2026.12.12", updater.version())
        assertEquals("nothing is left over", listOf("yt-dlp"), folder.list()!!.toList())
    }

    @Test
    fun `an update that was cut short is finished`() {
        installed.writeBytes(version("2026.12.12"))
        updater.unpack()
        // The app ended between moving the old folder away and moving the new one in.
        installed.renameTo(File(folder, "yt-dlp.new"))
        installed.writeBytes(version("2025.01.01"))
        updater.unpack()
        assertEquals("2026.12.12", updater.version())
    }

    @Test
    fun `a damaged file is refused`() {
        assertThrows(IOException::class.java) { YtDlpUpdater.unzip("not a program".byteInputStream(), folder) }
        assertThrows(IOException::class.java) { YtDlpUpdater.unzip(ByteArray(0).inputStream(), folder) }
        assertThrows(IOException::class.java) { YtDlpUpdater.unzip(program("../outside.py" to "").inputStream(), folder) }
        assertNull(updater.version())
    }

    @Test
    fun `picks the checksum of the exact file`() {
        val sums = "aaa  yt-dlp.exe\nBBB  yt-dlp\nccc *yt-dlp_linux\n"
        assertEquals("bbb", YtDlpUpdater.checksum(sums, "yt-dlp"))
        assertNull(YtDlpUpdater.checksum(sums, "missing"))
    }

    @Test
    fun `hashes with sha-256`() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            YtDlpUpdater.sha256("abc".byteInputStream()),
        )
    }
}
