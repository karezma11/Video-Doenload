package app.videohook

import app.videohook.engine.Failure
import app.videohook.engine.LoadedYtDlp
import com.yausername.youtubedl_android.YoutubeDLException
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs loaded.py with this computer's Python and a stand-in for yt-dlp. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class LoadedYtDlpTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val processes = mutableListOf<Process>()
    private var expected = "[]"

    private val yt = LoadedYtDlp(
        launch = {
            val script = File("src/main/assets/loaded.py").readText()
            ProcessBuilder("python3", "-c", script, temporary.root.path, expected).redirectErrorStream(true).start().also { processes += it }
        },
        interrupt = { pid -> ProcessBuilder("kill", "-INT", "$pid").start().waitFor() },
    )

    @Before
    fun writeStandIn() {
        File(temporary.root, "yt_dlp/extractor/youtube").mkdirs()
        listOf("extractor", "extractor/youtube").forEach { File(temporary.root, "yt_dlp/$it/__init__.py").writeText("") }
        File(temporary.root, "yt_dlp/__init__.py").writeText(
            """
            import os, sys, time
            from types import SimpleNamespace

            def parse_options(args):
                return SimpleNamespace(ydl_opts={'args': args})

            class YoutubeDL:
                made = 0

                def __init__(self, opts):
                    YoutubeDL.made += 1
                    self.args = opts['args']

                def download(self, urls):
                    url, = urls
                    if url == 'slow': time.sleep(60)
                    if url == 'crash': os._exit(1)
                    if url == 'refused':
                        print('ERROR: Sign in to confirm you’re not a bot', file=sys.stderr)
                        raise Exception('refused')
                    os.system('echo noise')
                    print(url, *self.args, YoutubeDL.made)
                    return 0
            """.trimIndent(),
        )
    }

    @After
    fun stop() = runBlocking { yt.stop() }

    @Test
    fun `answers one request after another without starting again`() = runBlocking {
        yt.start()
        assertEquals("أغاني هادئة --a 1\n", yt.ask("أغاني هادئة", listOf("--a")))
        assertEquals("the same downloader", "two\nlines --a 1\n", yt.ask("two\nlines", listOf("--a")))
        assertEquals("three --b 2\n", yt.ask("three", listOf("--b")))
        assertEquals(1, processes.size)
    }

    @Test
    fun `throws what yt-dlp complains about`() = runBlocking {
        val problem = runCatching { yt.ask("refused", emptyList()) }.exceptionOrNull()
        assertTrue(problem is YoutubeDLException)
        assertEquals(Failure.BLOCKED, Failure.of(problem?.message))
        assertEquals("next 2\n", yt.ask("next", emptyList()))
        assertEquals(1, processes.size)
    }

    @Test
    fun `a stopped request makes way for the next`() = runBlocking {
        val slow = async(Dispatchers.Default) { yt.ask("slow", emptyList()) }
        delay(1_500)
        assertNull("busy", yt.ask("impatient", emptyList()))
        slow.cancelAndJoin()
        assertEquals("next 2\n", yt.ask("next", emptyList()))
        assertEquals(1, processes.size)
    }

    @Test
    fun `gets ready for the requests that usually come`() = runBlocking {
        expected = """[["--a"]]"""
        assertEquals("one --a 2\n", yt.ask("one", listOf("--a")))
        assertEquals("two --b 3\n", yt.ask("two", listOf("--b")))
    }

    @Test
    fun `starts again after it ended`() = runBlocking {
        assertNull(yt.ask("crash", emptyList()))
        assertEquals("next 1\n", yt.ask("next", emptyList()))
        assertEquals(2, processes.size)
    }
}
