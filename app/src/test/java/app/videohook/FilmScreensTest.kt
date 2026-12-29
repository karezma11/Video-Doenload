package app.videohook

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import app.videohook.data.PhoneGallery
import app.videohook.data.PhoneVideo
import app.videohook.data.Vault
import app.videohook.data.Watched
import app.videohook.engine.Cue
import app.videohook.lan.Computer
import app.videohook.lan.Lan
import app.videohook.lan.LanView
import app.videohook.lan.Login
import app.videohook.player.Choosable
import app.videohook.player.Film
import app.videohook.player.Loop
import app.videohook.player.NowPlaying
import app.videohook.player.Track
import app.videohook.tv.Tv
import app.videohook.tv.TvView
import app.videohook.ui.Dial
import app.videohook.ui.FilmActions
import app.videohook.ui.HookTheme
import app.videohook.ui.Marks
import app.videohook.ui.More
import app.videohook.ui.NetworkActions
import app.videohook.ui.NetworkPage
import app.videohook.ui.Page
import app.videohook.ui.PlayerActions
import app.videohook.ui.PlayerExtras
import app.videohook.ui.PlayerScreen
import app.videohook.ui.TrackActions
import app.videohook.ui.TvActions
import app.videohook.ui.TvList
import app.videohook.ui.VideoActions
import app.videohook.ui.VideoPlace
import app.videohook.ui.VideoShelf
import app.videohook.ui.VideosPage
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** What came with 1.8.0: the page of videos, the player on the whole screen, computers around, and TVs. */
class FilmScreensTest : ScreenTest() {
    private val done = mutableListOf<Any?>()
    private val camera = "/storage/emulated/0/DCIM/Camera"
    private val movies = "/storage/emulated/0/Movies/Video Hook"
    private val videos = listOf(
        PhoneVideo(5, "عيد ميلاد سارة", camera, 754, 912_000_000, lines = 1080), PhoneVideo(4, "VID-20261220-WA0003", "/storage/emulated/0/WhatsApp/Media/WhatsApp Video", 28, 4_100_000, lines = 480),
        PhoneVideo(3, "أجمل لحظات الشروق على البحر", movies, 42, 21_000_000, lines = 720), PhoneVideo(2, "The Long Way Home (2024)", movies, 6_130, 2_140_000_000, lines = 1080),
        PhoneVideo(1, "رحلة أسوان", camera, 3_725, 3_900_000_000, lines = 2160),
    )
    private val shelf by lazy {
        VideoShelf(
            PhoneGallery.Ready(videos),
            listOf(Watched(videos[3].track.copy(picture = night), 2_400_000, 6_130_000), Watched(videos[4].track.copy(picture = sea), 600_000, 3_725_000)),
        )
    }
    private val film = NowPlaying(Track("f", "file:///f.mkv", false, "رحلة أسوان", "Camera"), playing = false, positionMs = 754_000, durationMs = 3_725_000, hasNext = true, shape = 16f / 9f)
    private val scenery = Brush.verticalGradient(listOf(Color(0xFF6E8FA3), Color(0xFFE3B58F)))

    private fun page(shelf: VideoShelf = this.shelf, place: VideoPlace? = null, dark: Boolean = false) = show(Page.VIDEOS, dark) {
        VideosPage(shelf, Marks(), place, it, VideoActions({ done += "allow" }, { done += it }, { done += "private" }, { done += it }, { done += it.id }, TrackActions(onPlay = { tracks, index, _ -> done += tracks.size to index })))
    }

    private fun player(now: NowPlaying = film, extras: PlayerExtras = PlayerExtras(), actions: PlayerActions = PlayerActions(), fullscreen: Boolean = false) {
        compose.setContent { HookTheme { PlayerScreen(now, false, emptyFlow(), fullscreen, actions, extras) { Box(it.background(scenery)) } } }
        compose.waitForIdle()
    }

    @Test
    fun `all videos of the phone, with those to be continued on top`() {
        page()
        capture("videos")
        compose.onNodeWithText("متابعة المشاهدة").assertIsDisplayed()
        compose.onNodeWithText("عيد ميلاد سارة").performClick()
        assertEquals(5 to 0, done.last())
        compose.onNodeWithText("خاص").performClick()
        assertEquals("private", done.last())
        compose.onNodeWithText("المجلدات").performClick()
        capture("videos-folders")
        compose.onNodeWithText("DCIM", substring = true).performClick()
        assertEquals(VideoPlace(VideoPlace.Kind.FOLDER, camera), done.last())
    }

    @Test
    fun `videos in the dark, in a folder`() {
        page(place = VideoPlace(VideoPlace.Kind.FOLDER, movies), dark = true)
        capture("videos-folder-dark")
        compose.onNodeWithText("The Long Way Home (2024)").performClick()
        assertEquals(2 to 1, done.last())
    }

    @Test
    fun `videos are only shown when the person allows it`() {
        page(VideoShelf(PhoneGallery.NotAllowed))
        capture("videos-not-allowed")
        compose.onNodeWithText("السماح بالوصول").performClick()
        assertEquals(listOf<Any?>("allow"), done)
    }

    @Test
    fun `the private folder, while one more moves in`() {
        val inside = listOf(Track(Track.PRIVATE + "1", "file:///1.mp4", false, "فيديو العائلة", "", picture = sea, seconds = 95))
        page(shelf.copy(private = inside, moving = Vault.Moving("رحلة أسوان.mp4", 40, 100)), VideoPlace(VideoPlace.Kind.PRIVATE))
        capture("videos-private")
        compose.onNodeWithText("جارٍ نقل الفيديو…").assertIsDisplayed()
        compose.onNodeWithText("فيديو العائلة").performClick()
        assertEquals(1 to 0, done.last())
    }

    private fun network(view: LanView, known: List<Computer> = emptyList(), name: String = "") = show(Page.VIDEOS) {
        NetworkPage(view, known, name, it, NetworkActions({ done += it }, { done += "look" }, { done += it }, { done += it.host }, { done += it }, { entries, index -> done += entries.map { it.name } to index }))
    }

    @Test
    fun `computers around, and those from before`() {
        network(LanView(found = listOf(Computer("192.168.1.10", "OFFICE-PC"), Computer("192.168.1.20", "NAS"))), listOf(Computer("192.168.1.10", "OFFICE-PC")))
        capture("network")
        compose.onNodeWithText("NAS").performClick()
        assertEquals("smb://192.168.1.20", done.last())
    }

    @Test
    fun `a folder of a computer plays from the file that was touched`() {
        val entries = listOf(Lan.Entry("أفلام قديمة", true), Lan.Entry("The Long Way Home.mkv", false, 2_140_000_000), Lan.Entry("نشيد.mp3", false, 4_000_000))
        network(LanView(address = "smb://192.168.1.20/films", entries = entries), name = "NAS")
        capture("network-folder")
        compose.onNodeWithText("نشيد", substring = true).performClick()
        val (names, index) = done.last() as Pair<*, *>
        assertEquals("نشيد.mp3", (names as List<*>)[index as Int])
        compose.onNodeWithText("أفلام قديمة").performClick()
        assertEquals("smb://192.168.1.20/films/%D8%A3%D9%81%D9%84%D8%A7%D9%85%20%D9%82%D8%AF%D9%8A%D9%85%D8%A9", done.last())
    }

    @Test
    fun `a computer that wants to know who asks`() {
        network(LanView(address = "smb://192.168.1.20", problem = LanView.Problem.LOGIN), name = "NAS")
        capture("network-login")
        compose.onNode(hasSetTextAction() and hasText("اسم المستخدم")).performTextInput("me")
        compose.onNode(hasSetTextAction() and hasText("كلمة المرور")).performTextInput("open sesame")
        compose.onAllNodesWithText("تسجيل الدخول").onFirst().performClick()
        assertEquals(Login("me", "open sesame"), done.last())
    }

    @Test
    @Config(qualifiers = "+w800dp-h380dp-land")
    fun `a still picture can be left step by step, and saved`() {
        player(
            extras = PlayerExtras(film = Film(loop = Loop(600_000, 1_200_000))), fullscreen = true,
            actions = PlayerActions(film = FilmActions(onStep = { done += it }, onSavePicture = { done += "save" }, onLoopOff = { done += "off" })),
        )
        capture("film-fullscreen")
        compose.onNodeWithContentDescription("الصورة التالية").performClick()
        compose.onNodeWithContentDescription("الصورة السابقة").performClick()
        compose.onNodeWithContentDescription("حفظ هذه الصورة").performClick()
        assertEquals(listOf<Any?>(1, -1, "save"), done)
    }

    @Test
    @Config(qualifiers = "+w800dp-h380dp-land")
    fun `a locked screen answers nothing but its lock`() {
        var volume = 0.5f
        player(fullscreen = true, actions = PlayerActions(onToggle = { done += "toggle" }, volume = Dial({ volume }, { volume = it })))
        compose.onNodeWithContentDescription("قفل اللمس").performClick()
        compose.waitForIdle()
        capture("film-locked")
        compose.onRoot().performTouchInput { swipe(Offset(width * 0.62f, height * 0.7f), Offset(width * 0.62f, height * 0.3f), 200) }
        assertEquals(0.5f, volume)
        assertEquals(0, compose.onAllNodesWithContentDescription("إيقاف مؤقت").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithContentDescription("تشغيل").fetchSemanticsNodes().size)
        // It hides after a while, and comes back with a touch.
        compose.onRoot().performTouchInput { click(Offset(width * 0.3f, height * 0.4f)) }
        compose.onNodeWithText("فتح قفل اللمس").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("قفل اللمس").assertIsDisplayed()
        assertTrue(done.isEmpty())
    }

    @Test
    @Config(qualifiers = "+w800dp-h380dp-land")
    fun `two fingers make the video larger`() {
        player(fullscreen = true)
        compose.onRoot().performTouchInput {
            pinch(Offset(width * 0.45f, height * 0.5f), Offset(width * 0.3f, height * 0.5f), Offset(width * 0.55f, height * 0.5f), Offset(width * 0.7f, height * 0.5f), 300)
        }
        capture("film-zoomed")
    }

    @Test
    fun `sound, words and a louder voice are chosen in the player`() {
        val extras = PlayerExtras(
            film = Film(
                sounds = listOf(Choosable("a", null, "ar", 2, chosen = true), Choosable("b", "Original", "en", 6)),
                words = listOf(Choosable("w", null, "ar"), Choosable("x", "Commentary", "en")),
            ),
            subtitles = Subtitles.State(film.track, "p", file = "film.ar.srt", cues = listOf(Cue(0, 1, "x")), delayMs = 500), louder = 1.4f,
        )
        val actions = PlayerActions(film = FilmActions(onSoundLanguage = { done += it }, onWords = { done += it }, onCaptionFile = { done += "file" }))
        compose.setContent { HookTheme { Surface { More(film, extras, actions) { } } } }
        capture("film-more")
        compose.onNodeWithText("لغة الصوت").performScrollTo().performClick()
        capture("film-sound-language")
        compose.onNodeWithText("Original", substring = true).performClick()
        assertEquals("b", done.last())
    }

    @Test
    fun `words come from a file, and can be larger or later`() {
        val extras = PlayerExtras(
            film = Film(words = listOf(Choosable("w", null, "ar"), Choosable("x", "Commentary", "en"))),
            subtitles = Subtitles.State(film.track, "p", file = "film.ar.srt", cues = listOf(Cue(0, 1, "x")), delayMs = 500),
        )
        val actions = PlayerActions(film = FilmActions(onWords = { done += it }, onCaptionFile = { done += "file" }, onCaptionDelay = { done += it }))
        compose.setContent { HookTheme { Surface { More(film, extras, actions) { } } } }
        compose.onNodeWithText("الترجمة المكتوبة").performScrollTo().performClick()
        capture("film-captions")
        compose.onNodeWithContentDescription("تأخير الترجمة").performScrollTo().performClick()
        compose.onNodeWithText("ملف من الهاتف").performScrollTo().performClick()
        assertEquals(listOf<Any?>(750L, "file"), done)
    }

    @Test
    fun `a TV takes the place of the picture`() {
        player(extras = PlayerExtras(tv = TvView(on = Tv("تلفزيون الصالة", "192.168.1.30"))))
        capture("film-on-tv")
        compose.onNodeWithText("العرض الآن على «تلفزيون الصالة»").assertIsDisplayed()
        compose.onNodeWithContentDescription("عرض على التلفزيون").assertIsDisplayed()
    }

    @Test
    fun `TVs are found and chosen`() {
        val on = Tv("تلفزيون الصالة", "192.168.1.30")
        val other = Tv("Bedroom TV", "192.168.1.31")
        compose.setContent { HookTheme { Surface { TvList(TvView(true, listOf(other, on), on), TvActions(onChoose = { done += it }, onLeave = { done += "leave" })) { done += "close" } } } }
        capture("tv-list")
        compose.onNodeWithText("Bedroom TV").performClick()
        compose.onNodeWithText("العودة إلى الهاتف").performClick()
        assertEquals(listOf(other, "close", "leave", "close"), done)
    }
}
