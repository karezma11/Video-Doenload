package app.videohook

import app.videohook.engine.YtDlpUpdater
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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

    @Test
    fun `reads the version out of the program file`() {
        val files = arrayOf("__main__.py" to "import yt_dlp", "yt_dlp/version.py" to "# auto\n__version__ = '2026.12.12'\n")
        assertEquals("2026.12.12", YtDlpUpdater.readVersion(program(*files).inputStream()))
        assertEquals("2026.12.12", YtDlpUpdater.readVersion(program(*files, shebang = false).inputStream()))
    }

    @Test
    fun `a damaged file has no version`() {
        assertNull(YtDlpUpdater.readVersion("not a program".byteInputStream()))
        assertNull(YtDlpUpdater.readVersion(ByteArray(0).inputStream()))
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
