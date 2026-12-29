package app.videohook

import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import app.videohook.data.Choices
import app.videohook.data.DownloadItem
import app.videohook.data.LanguageChoice
import app.videohook.data.SavedFile
import app.videohook.data.Status
import app.videohook.engine.EngineStatus
import app.videohook.engine.Failure
import app.videohook.engine.Format
import app.videohook.engine.MediaInfo
import app.videohook.engine.Quality
import app.videohook.engine.StreamLinks
import app.videohook.engine.StreamPart
import app.videohook.player.NowPlaying
import app.videohook.player.PlayFailure
import app.videohook.player.Track
import app.videohook.ui.Day
import app.videohook.ui.DownloadsActions
import app.videohook.ui.DownloadsPage
import app.videohook.ui.HomeActions
import app.videohook.ui.HomePage
import app.videohook.ui.HomeStart
import app.videohook.ui.HookTheme
import app.videohook.ui.Marks
import app.videohook.ui.Page
import app.videohook.ui.PlayerActions
import app.videohook.ui.PlayerScreen
import app.videohook.ui.SettingsActions
import app.videohook.ui.SettingsPage
import app.videohook.ui.TrackActions
import app.videohook.ui.firstChoice
import app.videohook.ui.groups
import app.videohook.update.UpdateState
import java.util.Calendar
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

class ScreensTest : ScreenTest() {
    private val noon = Calendar.getInstance().apply { set(2026, 11, 22, 12, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    private val hour = 3_600_000L
    private val video = listOf(SavedFile("content://a", "video/mp4"))

    private val info = MediaInfo(
        url = "https://www.youtube.com/watch?v=1", title = "أجمل لحظات الشروق على البحر", seconds = 42, author = "قناة الطبيعة",
        stream = StreamLinks(StreamPart("https://a")),
        qualities = listOf(
            Quality(Format.VIDEO_BEST, 1080, 38_000_000), Quality(Format.VIDEO_720, 720, 21_000_000),
            Quality(Format.VIDEO_480, 480, 12_000_000), Quality(Format.AUDIO_MP3, null, 1_200_000), Quality(Format.AUDIO_M4A, null, 900_000),
        ),
    )

    private val items = listOf(
        DownloadItem("run", "https://vimeo.com/1", Format.VIDEO_720, Status.RUNNING, title = "جولة ليلية في المدينة", progress = 0.62f, bytesPerSecond = 3_400_000, etaSeconds = 8, addedAt = noon),
        DownloadItem("wait", "https://vimeo.com/2", Format.VIDEO_BEST, Status.PAUSED, title = "فيلم وثائقي عن المحيط", progress = 0.31f, addedAt = noon),
        DownloadItem("sea", "https://www.tiktok.com/@n/video/1", Format.VIDEO_720, Status.DONE, title = "أجمل لحظات الشروق على البحر", files = video, seconds = 42, addedAt = noon - hour),
        DownloadItem("song", "https://www.youtube.com/watch?v=2", Format.AUDIO_MP3, Status.DONE, title = "حلقة عن تنظيم الوقت", files = listOf(SavedFile("content://b", "audio/mpeg")), seconds = 3_750, addedAt = noon - 2 * hour),
        DownloadItem("bad", "https://www.instagram.com/p/1", Format.VIDEO_BEST, Status.FAILED, failure = Failure.LOGIN, failureDetail = "[instagram] rate", addedAt = noon - 3 * hour),
        DownloadItem("hill", "https://www.youtube.com/watch?v=3", Format.VIDEO_1080, Status.DONE, title = "The road to the top of the mountain, filmed over one long summer day", files = video + video, seconds = 500, addedAt = noon - 24 * hour),
        DownloadItem("older", "https://x.com/1", Format.VIDEO_BEST, Status.DONE, title = "مقطع قديم", files = video, addedAt = 0),
    )

    private val playing = NowPlaying(
        Track("https://www.youtube.com/watch?v=1", "https://www.youtube.com/watch?v=1", true, "أجمل لحظات الشروق على البحر", "قناة الطبيعة"),
        playing = true, positionMs = 17_000, durationMs = 42_000, hasNext = true, shape = 16f / 9f,
    )

    private fun downloads(dark: Boolean = false, now: NowPlaying? = null, shown: List<DownloadItem> = items, actions: DownloadsActions = DownloadsActions()) =
        show(Page.DOWNLOADS, dark, now) {
            DownloadsPage(shown, { id -> mapOf("sea" to sea, "run" to night, "hill" to night)[id] }, false, now?.id, it, actions, noon)
        }

    @Test
    fun `the preview offers the usual quality first, and plays or downloads`() {
        val done = mutableListOf<Any>()
        show(Page.HOME) {
            HomePage(info.url, Find.Found(info.copy(picture = sea)), Format.VIDEO_720, HomeStart(), Marks(), it, HomeActions(onDownload = { i, f -> done += i.title to f }, onPlay = { i -> done += i.url }))
        }
        compose.onNodeWithText("720p").assertIsSelected()
        compose.onNodeWithText("21 م.ب").assertIsDisplayed()
        capture("home")
        compose.onNodeWithText("صوت فقط، MP3").performClick()
        compose.onAllNodes(androidx.compose.ui.test.hasText("تنزيل")).onFirst().performClick()
        compose.onNodeWithText("تشغيل").performClick()
        assertEquals(listOf(info.title to Format.AUDIO_MP3, info.url), done)
    }

    @Test
    fun `falls back to the best quality when the video is smaller than usual`() {
        fun choice(usual: Format, vararg offered: Format) = firstChoice(offered.map { Quality(it) }, usual)
        assertEquals(Format.VIDEO_BEST, choice(Format.VIDEO_1080, Format.VIDEO_BEST, Format.VIDEO_480, Format.AUDIO_MP3))
        assertEquals(Format.VIDEO_480, choice(Format.VIDEO_480, Format.VIDEO_BEST, Format.VIDEO_480))
        assertEquals(Format.AUDIO_M4A, choice(Format.AUDIO_M4A, Format.VIDEO_BEST, Format.AUDIO_MP3, Format.AUDIO_M4A))
    }

    @Test
    fun `results play in a row, or open to download`() {
        val list = listOf(info.copy(picture = sea), MediaInfo("https://www.youtube.com/watch?v=2", "Ocean sounds, live", author = "Waves", live = true, picture = night), MediaInfo("https://www.youtube.com/watch?v=3", "صوت المطر", seconds = 36_000, author = "هدوء"))
        val done = mutableListOf<Any>()
        show(Page.HOME, now = playing) {
            HomePage("أصوات البحر", Find.Results(list), Format.VIDEO_720, HomeStart(), Marks(), it, HomeActions(tracks = TrackActions(onPlay = { l, i, _ -> done += l.size to i }), onOpenResult = { i -> done += i.title }))
        }
        compose.onNodeWithText("10:00:00").assertIsDisplayed()
        capture("home-results")
        compose.onNodeWithText("Ocean sounds, live").performClick()
        compose.onAllNodesWithContentDescription("تنزيل").onFirst().performClick()
        assertEquals(listOf<Any>(3 to 1, info.title), done)
    }

    @Test
    fun `typing words and the search key`() {
        var typed = ""
        var went = false
        show(Page.HOME) { HomePage("", Find.Nothing, Format.VIDEO_BEST, HomeStart(), Marks(), it, HomeActions(onType = { typed = it }, onGo = { went = true })) }
        compose.onNodeWithContentDescription("الرابط أو البحث").performTextInput("sea")
        compose.onNodeWithContentDescription("الرابط أو البحث").performImeAction()
        assertEquals("sea" to true, typed to went)
    }

    @Test
    fun `says why a link failed`() {
        show(Page.HOME) { HomePage("https://x.com/1", Find.Failed(Failure.BLOCKED), Format.VIDEO_BEST, HomeStart(), Marks(), it, HomeActions()) }
        compose.onNodeWithText("رفض الموقع الطلب مؤقتًا", substring = true).assertIsDisplayed()
        capture("home-failed")
    }

    @Test
    @Config(qualifiers = "+h1100dp")
    fun `the library shows every state under its day`() {
        downloads(now = playing)
        listOf("قيد التنزيل", "اليوم", "أمس", "سابقًا").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("62% · بقيت 8 ثوانٍ").assertIsDisplayed()
        compose.onNodeWithText("31% · متوقف مؤقتًا").assertIsDisplayed()
        capture("downloads")
    }

    @Test
    fun `the library in dark theme`() {
        downloads(dark = true)
        capture("downloads-dark")
    }

    @Test
    fun `finds by title and by kind`() {
        downloads()
        compose.onNodeWithText("صوت").performClick()
        compose.onNodeWithText("حلقة عن تنظيم الوقت").assertIsDisplayed()
        compose.onNodeWithText("جولة ليلية في المدينة").assertDoesNotExist()
        compose.onNodeWithText("الكل").performClick()
        compose.onNodeWithContentDescription("البحث في التنزيلات").performClick()
        compose.onNodeWithContentDescription("البحث في التنزيلات").performTextInput("ROAD")
        compose.onNodeWithText("The road", substring = true).assertIsDisplayed()
        compose.onNodeWithText("حلقة عن تنظيم الوقت").assertDoesNotExist()
    }

    @Test
    fun `plays only what is finished, starting at the tapped one`() {
        val done = mutableListOf<Any>()
        downloads(actions = DownloadsActions(onPlay = { item, list -> done += item.id to list.map { it.id } }, onPause = { done += "pause $it" }, onResume = { done += "resume $it" }))
        compose.onNodeWithText("حلقة عن تنظيم الوقت").performClick()
        compose.onNodeWithContentDescription("إيقاف مؤقت").performClick()
        compose.onNodeWithContentDescription("متابعة").performClick()
        assertEquals(listOf<Any>("song" to listOf("sea", "song", "hill", "older"), "pause run", "resume wait"), done)
    }

    @Test
    fun `deleting a file asks first`() {
        var deleted: String? = null
        downloads(shown = items.filter { it.id == "sea" }, actions = DownloadsActions(onDelete = { deleted = it }))
        compose.onNodeWithContentDescription("المزيد").performClick()
        compose.onNodeWithText("فتح في تطبيق آخر").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(500)
        capture("downloads-menu")
        compose.onNodeWithText("حذف الملف").performClick()
        assertEquals(null, deleted)
        compose.onNodeWithText("حذف").performClick()
        assertEquals("sea", deleted)
    }

    @Test
    fun `groups by calendar day, not by 24 hours`() {
        val midnight = noon - 12 * hour
        fun item(id: String, at: Long, status: Status = Status.DONE) = DownloadItem(id, "https://a", Format.VIDEO_BEST, status, addedAt = at)
        val days = groups(listOf(item("a", midnight + 1_000), item("b", midnight - 1_000), item("c", midnight - 25 * hour), item("d", 0), item("e", 5, Status.PAUSED)), noon)
        assertEquals(listOf(Day.Active, Day.Today, Day.Yesterday, Day.On(midnight - 48 * hour), Day.Older), days.map { it.day })
    }

    private fun settings(dark: Boolean = false, choices: Choices = Choices(format = Format.VIDEO_720), onChange: (Choices) -> Unit = {}) = show(Page.SETTINGS, dark) {
        SettingsPage(choices, EngineStatus(version = "2026.12.12"), UpdateState(step = UpdateState.Step.CURRENT), false, it, SettingsActions(onChange = onChange))
    }

    @Test
    fun `what writes speech down can be deleted when it is there`() {
        var forgotten = 0
        show(Page.SETTINGS) { SettingsPage(Choices(), EngineStatus(version = "2026.12.12"), UpdateState(), false, it, SettingsActions(onForgetSpeech = { forgotten++ }), speech = true) }
        // Further down, or it would end up behind the bar.
        compose.onNodeWithText("محرك التنزيل").performScrollTo()
        capture("settings-speech")
        compose.onNodeWithText("حذف ملف كتابة الكلام").performClick()
        capture("settings-speech-ask")
        compose.onNodeWithText("إلغاء").performClick()
        assertEquals(0, forgotten)
        compose.onNodeWithText("حذف ملف كتابة الكلام").performClick()
        compose.onNodeWithText("حذف الملف").performClick()
        assertEquals(1, forgotten)
    }

    @Test
    fun `settings change with one or two taps`() {
        val changes = mutableListOf<Choices>()
        settings { changes += it }
        capture("settings")
        compose.onNodeWithText("التنزيل عبر Wi-Fi فقط").performClick()
        compose.onRoot().performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.1f) }
        capture("settings-end")
        compose.onNodeWithText("اللغة").performClick()
        compose.onNode(isDialog()).assertIsDisplayed()
        capture("settings-language")
        compose.onNodeWithText("English").performClick()
        val before = Choices(format = Format.VIDEO_720)
        assertEquals(listOf(before.copy(wifiOnly = true), before.copy(language = LanguageChoice.ENGLISH)), changes)
    }

    @Test
    @Config(qualifiers = "+en")
    fun `settings in English and dark`() {
        settings(dark = true, choices = Choices(wifiOnly = true))
        compose.onNodeWithText("Usual quality").assertIsDisplayed()
        capture("settings-dark-en")
    }

    private fun player(now: NowPlaying, dark: Boolean = false, fullscreen: Boolean = false, actions: PlayerActions = PlayerActions()) {
        compose.mainClock.autoAdvance = true
        compose.setContent {
            HookTheme(dark) {
                PlayerScreen(now, false, emptyFlow(), fullscreen, actions) { Box(it.background(Brush.verticalGradient(listOf(Color(0xFF6E8FA3), Color(0xFFE3B58F))))) }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `the player shows the video with its controls`() {
        val done = mutableListOf<String>()
        player(playing, actions = PlayerActions(onToggle = { done += "toggle" }, onNext = { done += "next" }, onForward = { done += "forward" }, onDownload = { done += it }))
        compose.onNodeWithText("0:17").assertIsDisplayed()
        compose.onNodeWithText("0:42").assertIsDisplayed()
        capture("player")
        listOf("إيقاف مؤقت", "التالي", "التقدم 10 ثوانٍ", "تنزيل").forEach { compose.onNodeWithContentDescription(it).performClick() }
        assertEquals(listOf("toggle", "next", "forward", "https://www.youtube.com/watch?v=1"), done)
    }

    @Test
    fun `the player for sound, in dark theme`() {
        player(playing.copy(Track("song/0", "content://b", false, "حلقة عن تنظيم الوقت", "youtube.com"), shape = null, playing = false, hasNext = false, positionMs = 0, speed = 1.5f), dark = true)
        compose.onNodeWithContentDescription("التالي").assertIsNotEnabled()
        capture("player-sound-dark")
    }

    @Test
    fun `the player says what went wrong`() {
        player(playing.copy(playing = false, failure = PlayFailure(null)))
        compose.onNodeWithText("تعذّر تشغيل هذا الملف. ربما حُذف من الهاتف.").assertIsDisplayed()
        compose.onNodeWithText("إعادة المحاولة").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "+w860dp-h400dp-land")
    fun `the player in full screen`() {
        player(playing.copy(playing = false), fullscreen = true)
        compose.onNodeWithContentDescription("إنهاء ملء الشاشة").assertIsDisplayed()
        capture("player-fullscreen")
    }
}
