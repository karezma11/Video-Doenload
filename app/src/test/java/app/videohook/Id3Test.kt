package app.videohook

import app.videohook.engine.Id3
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Id3Test {
    @get:Rule
    val folder = TemporaryFolder()

    private val sound = ByteArray(5_000) { (it * 7).toByte() }.also { it[0] = 0xFF.toByte() }
    private val picture = ByteArray(300) { it.toByte() }

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }
    private fun song(vararg parts: ByteArray) = File(folder.root, "a.mp3").apply { writeBytes(parts.fold(ByteArray(0)) { all, part -> all + part }) }

    /** What stands before the picture in its frame. */
    private val about = bytes(0) + "image/jpeg".toByteArray() + bytes(0, 3, 0)

    @Test
    fun `a song without a tag gets one`() {
        val file = song(sound)
        assertTrue(Id3.addCover(file, picture))
        // 14 bytes about the picture and 300 of it, which is 0x13A, in a tag of 324, which is 2 times 128 and 68.
        val expected = "ID3".toByteArray() + bytes(3, 0, 0, 0, 0, 2, 68) + "APIC".toByteArray() + bytes(0, 0, 1, 0x3A, 0, 0) + about + picture + sound
        assertArrayEquals(expected, file.readBytes())
    }

    @Test
    fun `the title stays, and the padding makes room`() {
        val title = "TIT2".toByteArray() + bytes(0, 0, 0, 3, 0, 0, 3, 'H'.code, 'i'.code)
        val file = song("ID3".toByteArray(), bytes(4, 0, 0, 0, 0, 0, 33), title, ByteArray(20), sound)
        assertTrue(Id3.addCover(file, picture))
        // This version of tags also counts the frame's 314 bytes in groups of 128.
        val expected = "ID3".toByteArray() + bytes(4, 0, 0, 0, 0, 2, 81) + title + "APIC".toByteArray() + bytes(0, 0, 2, 58, 0, 0) + about + picture + sound
        assertArrayEquals(expected, file.readBytes())
        assertEquals(listOf("a.mp3"), folder.root.list()!!.toList())
        // Only one cover.
        assertFalse(Id3.addCover(file, picture))
        assertArrayEquals(expected, file.readBytes())
    }

    @Test
    fun `a tag that makes no sense is left alone`() {
        listOf(
            "ID3".toByteArray() + bytes(2, 0, 0, 0, 0, 0, 0) + sound,
            "ID3".toByteArray() + bytes(4, 0, 0x40, 0, 0, 0, 10) + sound,
            "ID3".toByteArray() + bytes(3, 0, 0, 0, 0, 0, 12) + "TIT2".toByteArray() + bytes(0, 9, 9, 9, 0, 0, 0, 0) + sound,
        ).forEach {
            val file = song(it)
            assertFalse(Id3.addCover(file, picture))
            assertArrayEquals(it, file.readBytes())
        }
    }
}
