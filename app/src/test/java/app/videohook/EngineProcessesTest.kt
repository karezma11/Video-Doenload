package app.videohook

import app.videohook.engine.EngineProcesses
import org.junit.Assert.assertFalse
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
}
