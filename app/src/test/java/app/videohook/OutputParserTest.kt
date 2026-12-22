package app.videohook

import app.videohook.engine.EngineEvent
import app.videohook.engine.Kind
import app.videohook.engine.OutputParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OutputParserTest {
    private fun fraction(line: String, kind: Kind = Kind.VIDEO) =
        (OutputParser.parse(line, kind) as EngineEvent.Progress).fraction!!

    @Test
    fun `reads a single file with video and sound`() {
        assertEquals(
            EngineEvent.Progress(0.5f, 2_852_535, 3),
            OutputParser.parse("[hook-dl]500|1000|2852535.286251937|3|h264|aac", Kind.VIDEO),
        )
    }

    @Test
    fun `picture then sound fill one bar without going back`() {
        assertEquals(0.9f, fraction("[hook-dl]1000|1000|NA|NA|avc1.64001f|none"), 0.001f)
        assertEquals(0.9f, fraction("[hook-dl]0|200|NA|NA|none|mp4a.40.2"), 0.001f)
        assertEquals(1f, fraction("[hook-dl]200|200|NA|NA|none|mp4a.40.2"), 0.001f)
    }

    @Test
    fun `sound alone fills the whole bar`() {
        assertEquals(0.25f, fraction("[hook-dl]50|200|NA|NA|none|opus", Kind.AUDIO), 0.001f)
    }

    @Test
    fun `size can be an estimate or unknown`() {
        assertEquals(0.5f, fraction("[hook-dl]500|1000.0|NA|NA|h264|aac"), 0.001f)
        assertEquals(EngineEvent.Progress(null, null, null), OutputParser.parse("[hook-dl]500|NA|NA|NA|h264|aac", Kind.VIDEO))
    }

    @Test
    fun `reads titles, processing and finished files`() {
        assertEquals(EngineEvent.Title("عنوان | فيديو"), OutputParser.parse("[hook-title]عنوان | فيديو", Kind.VIDEO))
        assertNull(OutputParser.parse("[hook-title]NA", Kind.VIDEO))
        assertEquals(EngineEvent.Processing, OutputParser.parse("[hook-pp]started", Kind.VIDEO))
        assertEquals(EngineEvent.Finished("/data/work/a b.mp4"), OutputParser.parse("[hook-file]/data/work/a b.mp4\r", Kind.VIDEO))
    }

    @Test
    fun `reads the picture and the length`() {
        assertEquals(EngineEvent.Picture("https://i/1.jpg"), OutputParser.parse("[hook-picture]https://i/1.jpg", Kind.VIDEO))
        assertNull(OutputParser.parse("[hook-picture]NA", Kind.VIDEO))
        assertEquals(EngineEvent.Length(61), OutputParser.parse("[hook-length]61.9", Kind.VIDEO))
        assertNull(OutputParser.parse("[hook-length]NA", Kind.VIDEO))
    }

    @Test
    fun `ignores everything else`() {
        assertNull(OutputParser.parse("", Kind.VIDEO))
        assertNull(OutputParser.parse("[youtube] Extracting URL", Kind.VIDEO))
        assertNull(OutputParser.parse("[hook-dl]broken", Kind.VIDEO))
    }
}
