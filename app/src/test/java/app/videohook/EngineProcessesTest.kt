package app.videohook

import app.videohook.engine.EngineProcesses
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineProcessesTest {
    @Test
    fun `matches only the programs yt-dlp runs`() {
        assertTrue(EngineProcesses.isEngine("/data/app/x/lib/arm64/libqjs.so\u0000--script\u0000-"))
        assertTrue(EngineProcesses.isEngine("/data/app/x/lib/arm64/libpython.so\u0000/data/yt-dlp\u0000"))
        assertFalse(EngineProcesses.isEngine("app.videohook\u0000"))
        assertFalse(EngineProcesses.isEngine("/system/bin/sh\u0000-c\u0000libqjs.so"))
        assertFalse(EngineProcesses.isEngine(""))
    }

    @Test
    fun `finds the parent also after a name with brackets and spaces`() {
        assertEquals(41, EngineProcesses.parent("42 (libffmpeg.so) S 41 41 0 0 -1"))
        assertEquals(41, EngineProcesses.parent("42 (a) b) c) R 41 41 0 0 -1"))
        assertNull(EngineProcesses.parent(""))
    }
}
