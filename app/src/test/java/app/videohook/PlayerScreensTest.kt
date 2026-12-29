package app.videohook

import app.videohook.data.Choices
import app.videohook.ui.LyricsActions
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import android.view.LayoutInflater
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.videohook.data.Lyrics
import app.videohook.data.Preset
import app.videohook.data.Sound
import app.videohook.engine.CaptionTrack
import app.videohook.engine.Cue
import app.videohook.engine.Format
import app.videohook.engine.Listing
import app.videohook.engine.MediaInfo
import app.videohook.player.NowPlaying
import app.videohook.player.SleepPlan
import app.videohook.player.Track
import app.videohook.ui.CutActions
import app.videohook.ui.CutScreen
import app.videohook.ui.CutState
import app.videohook.ui.Dial
import app.videohook.ui.FloatingPlayer
import app.videohook.ui.HomeActions
import app.videohook.ui.HomePage
import app.videohook.ui.HomeStart
import app.videohook.ui.HookTheme
import app.videohook.ui.Marks
import app.videohook.ui.More
import app.videohook.ui.Page
import app.videohook.ui.Pages
import app.videohook.ui.PlayerActions
import app.videohook.ui.PlayerExtras
import app.videohook.ui.PlayerScreen
import app.videohook.ui.preciseText
import java.io.IOException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** What came with 1.4.0: the rarely used settings of the player, lyrics, subtitles, touches, clips and playlists. */
class PlayerScreensTest : ScreenTest() {
    private val stream = "https://www.youtube.com/watch?v=aaaaaaaaaa1".let {
        NowPlaying(Track(it, it, true, "أجمل لحظات الشروق على البحر", "قناة الطبيعة"), playing = false, positionMs = 17_000, durationMs = 42_000, hasNext = true, shape = 16f / 9f)
    }
    private val song = NowPlaying(Track("song/1", "content://media/external/audio/media/1", false, "على ضفاف النيل", "فرقة النهر", seconds = 230), playing = false, positionMs = 17_000, durationMs = 230_000)
    private val ar = CaptionTrack("ar", true, "https://a/ar")
    private val en = CaptionTrack("en", false, "https://a/en")
    private val done = mutableListOf<Any>()
    private val lines = "[00:05.00]على ضفاف النيل نمشي\n[00:10.00]والقمر فوق المياه\n[00:16.00]نحكي حكايات الزمان\n[00:20.00]ونغني للحياة\n[00:25.00]يا ليل يا عين\n[00:32.00]والنجوم لنا دليل"

    private val scenery = Brush.verticalGradient(listOf(Color(0xFF6E8FA3), Color(0xFFE3B58F)))

    private fun player(now: NowPlaying, extras: PlayerExtras = PlayerExtras(), actions: PlayerActions = PlayerActions(), fullscreen: Boolean = false, dark: Boolean = false) {
        compose.setContent { HookTheme(dark) { PlayerScreen(now, false, emptyFlow(), fullscreen, actions, extras) { Box(it.background(scenery)) } } }
        compose.waitForIdle()
    }

    private fun more(now: NowPlaying, extras: PlayerExtras, dark: Boolean = false, actions: PlayerActions = PlayerActions()) {
        compose.setContent { HookTheme(dark) { Surface { More(now, extras, actions, onClose = { done += "close" }) } } }
        compose.waitForIdle()
    }

    @Test
    fun `the timer is chosen in two taps, and shows what is left`() {
        more(
            stream, PlayerExtras(sleep = SleepPlan.At(5), sleepLeft = { 754_000 }, subtitles = Subtitles.State(stream.track, "p"), canFloat = true),
            actions = PlayerActions(onSleepAfter = { done += it }, onSleepAfterSongs = { done += "songs $it" }, onSleepOff = { done += "off" }, onFloat = { done += "float" }),
        )
        capture("more")
        compose.onNodeWithText("نافذة عائمة").performClick()
        compose.onNodeWithText("مؤقت النوم").assertTextContains("12:34", substring = true)
        compose.onNodeWithText("مؤقت النوم").performClick()
        capture("more-sleep")
        compose.onNodeWithText("30 دقيقة").performClick()
        compose.onNodeWithText("بعد 3 مقاطع").performClick()
        compose.onNodeWithText("إلغاء المؤقت").performScrollTo().performClick()
        assertEquals(listOf<Any>("close", "float", "close", 30, "close", "songs 3", "close", "off"), done)
    }

    @Test
    fun `a sound preset turns the equalizer on`() {
        more(song, PlayerExtras(sound = Sound(false, Preset.BASS.levels, 30)), actions = PlayerActions(onSound = { done += it }))
        compose.onNodeWithText("معادل الصوت").performClick()
        capture("more-sound")
        compose.onNodeWithText("حماسي").performScrollTo().performClick()
        compose.onNodeWithContentDescription("60 هرتز").performSemanticsAction(SemanticsActions.SetProgress) { it(-3f) }
        assertEquals(listOf<Any>(Sound(true, Preset.DANCE.levels, 30), Sound(true, listOf(-3) + Preset.BASS.levels.drop(1), 30)), done)
    }

    @Test
    fun `subtitles are looked for when somebody wants them`() {
        more(
            stream, PlayerExtras(subtitles = Subtitles.State(stream.track, "p", tracks = listOf(ar, en), chosen = en)), dark = true,
            actions = PlayerActions(onLookForCaptions = { done += "look" }, onCaptions = { done += it ?: "none" }),
        )
        compose.onNodeWithText("الترجمة المكتوبة").performClick()
        capture("more-captions-dark")
        compose.onNodeWithText("الإنجليزية").assertIsSelected()
        compose.onNodeWithText("العربية", substring = true).performClick()
        compose.onNodeWithText("دون ترجمة").performClick()
        assertEquals(listOf<Any>("look", ar, "none", "close"), done)
    }

    @Test
    fun `lyrics take the place of the picture, and a touch goes to the line`() {
        player(song, actions = PlayerActions(lyrics = LyricsActions({ Lyrics.timed(lines) }), position = { 17_000 }, onSeek = { done += it }))
        compose.onNodeWithContentDescription("كلمات الأغنية").performClick()
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithText("نحكي حكايات الزمان").assertIsDisplayed()
        capture("lyrics")
        compose.onNodeWithText("ونغني للحياة").performClick()
        assertEquals(listOf<Any>(20_000L), done)
    }

    @Test
    fun `lyrics can be missing, or fail and be asked for again`() {
        var answer: () -> Lyrics? = { throw IOException("offline") }
        player(song, actions = PlayerActions(lyrics = LyricsActions({ done += "ask"; answer() })))
        compose.onNodeWithContentDescription("كلمات الأغنية").performClick()
        compose.waitForIdle()
        answer = { null }
        compose.onNodeWithText("إعادة المحاولة").performClick()
        compose.waitForIdle()
        assertEquals(listOf<Any>("ask", "ask"), done)
        capture("lyrics-none")
    }

    @Test
    fun `two taps on the video jump, and subtitles stand over it`() {
        val notices = MutableSharedFlow<Notice>(replay = 1).apply { tryEmit(Notice.Continued(754_000)) }
        player(
            stream, PlayerExtras(subtitles = Subtitles.State(stream.track, "p", chosen = ar, cues = listOf(Cue(16_000, 20_000, "تشرق الشمس على البحر\nويبدأ يوم جديد")))),
            PlayerActions(position = { 17_000 }, onForward = { done += "forward" }, onBack = { done += "back" }, notices = notices),
        )
        capture("player-captions")
        val words = compose.onNodeWithText("تشرق الشمس على البحر", substring = true)
        words.assertIsDisplayed()
        words.performTouchInput { doubleClick(Offset(width * 0.95f, centerY)) }
        words.performTouchInput { doubleClick(Offset(width * 0.05f, centerY)) }
        assertEquals(listOf<Any>("forward", "back"), done)
    }

    @Test
    @Config(qualifiers = "+w860dp-h400dp-land")
    fun `a finger that slides over the full screen changes volume and brightness`() {
        var volume = 0.2f
        var brightness = 0.9f
        player(
            stream, PlayerExtras(subtitles = Subtitles.State(stream.track, "p", chosen = ar, cues = listOf(Cue(16_000, 20_000, "ويبدأ يوم جديد")))), fullscreen = true,
            actions = PlayerActions(position = { 17_000 }, volume = Dial({ volume }, { volume = it }), brightness = Dial({ brightness }, { brightness = it })),
        )
        compose.onRoot().performTouchInput { swipe(Offset(width * 0.62f, height * 0.7f), Offset(width * 0.62f, height * 0.3f), 200) }
        assertTrue("$volume", volume in 0.55f..0.75f)
        compose.onRoot().performTouchInput { swipe(Offset(width * 0.35f, height * 0.3f), Offset(width * 0.35f, height * 0.7f), 200) }
        assertTrue("$brightness", brightness in 0.35f..0.55f)
        // From the edge comes the system's own bar.
        compose.onRoot().performTouchInput { swipe(Offset(width * 0.62f, 5f), Offset(width * 0.62f, height * 0.7f), 200) }
        assertTrue("$volume", volume in 0.55f..0.75f)
        capture("player-fullscreen-slide")
    }

    @Test
    @Config(qualifiers = "+w320dp-h180dp-land")
    fun `the small window holds the video and nothing to press`() {
        compose.setContent {
            HookTheme {
                FloatingPlayer(stream, PlayerExtras(subtitles = Subtitles.State(stream.track, "p", chosen = ar, cues = listOf(Cue(16_000, 20_000, "ويبدأ يوم جديد")))), PlayerActions(position = { 17_000 })) { Box(it.background(scenery)) }
            }
        }
        compose.onNodeWithText("ويبدأ يوم جديد").assertIsDisplayed()
        capture("player-floating")
    }

    @Test
    fun `some videos of a playlist are left out`() {
        val videos = (1..6).map { MediaInfo("https://www.youtube.com/watch?v=aaaaaaaaaa$it", "الدرس $it: أساسيات الرسم", 300 + it, if (it % 2 == 0) sea else night, "قناة الفن") }
        show(Page.HOME) {
            HomePage(
                "https://www.youtube.com/playlist?list=PLa", Find.Listed(Listing("تعلّم الرسم من البداية", videos, 230)), Format.VIDEO_720, HomeStart(), Marks(), it,
                HomeActions(onDownloadAll = { list, format -> done += list.map { info -> info.url.last() } to format }, onKeepPlaylist = { list -> done += list.title!! }),
            )
        }
        compose.onNodeWithText("تنزيل (6)").assertIsDisplayed()
        compose.onNodeWithText("الدرس 2: أساسيات الرسم").performClick()
        capture("listing")
        compose.onNodeWithText("تنزيل (5)").performClick()
        compose.onNodeWithText("حفظ").performClick()
        compose.onNodeWithText("720p").performClick()
        compose.onNodeWithText("MP3").performClick()
        compose.onNodeWithText("تحديد الكل").performClick()
        compose.onNodeWithText("إلغاء تحديد الكل").performClick()
        compose.onNodeWithText("الدرس 1: أساسيات الرسم").performClick()
        compose.onNodeWithText("تنزيل (1)").performClick()
        assertEquals(listOf<Any>(listOf('1', '3', '4', '5', '6') to Format.VIDEO_720, "تعلّم الرسم من البداية", listOf('1') to Format.AUDIO_MP3), done)
    }

    private fun cut(state: CutState, dark: Boolean = false) {
        compose.setContent {
            HookTheme(dark) { CutScreen(state, CutActions(onRange = { from, to -> done += from to to }, onSoundOnly = { done += it }, onSave = { done += "save" }, onRingtone = { done += "ringtone" }, onStop = { done += "stop" })) { Box(it.background(scenery)) } }
        }
        compose.waitForIdle()
    }

    @Test
    fun `both ends of a clip move in small steps`() {
        cut(CutState(song.track, lengthMs = 230_000, fromMs = 12_500, toMs = 42_500, positionMs = 20_300))
        capture("cut")
        compose.onNodeWithContentDescription("البداية: تقديم نصف ثانية").performClick()
        compose.onNodeWithContentDescription("النهاية: تأخير نصف ثانية").performClick()
        compose.onAllNodesWithText("الموضع الحالي")[0].performClick()
        compose.onNodeWithText("نغمة رنين").performClick()
        assertEquals(listOf<Any>(12_000L to 42_500L, 12_500L to 43_000L, 20_300L to 42_500L, "ringtone"), done)
    }

    @Test
    fun `the sound of a whole video becomes a song`() {
        cut(CutState(stream.track, lengthMs = 42_000, toMs = 30_000, shape = 16f / 9f, soundOnly = true))
        capture("cut-sound")
        compose.onNodeWithText("الصوت فقط").performScrollTo().assertIsOn().performClick()
        compose.onNodeWithText("الملف كاملًا").performClick()
        assertEquals(listOf<Any>(false, 0L to 42_000L), done)
    }

    @Test
    fun `a clip of a video while it is saved`() {
        cut(CutState(stream.track, lengthMs = 42_000, toMs = 30_000, shape = 16f / 9f, saving = 0.4f), dark = true)
        capture("cut-saving-dark")
        compose.onNodeWithText("إلغاء").performClick()
        assertEquals(listOf<Any>("stop"), done)
    }

    @Test
    fun `a clip stays inside the file and is never too short`() {
        fun range(from: Long, to: Long, start: Boolean) = CutActivity.Range.of(from, to, 60_000, start)
        assertEquals(CutActivity.Range(0, 5_000), range(-500, 5_000, true))
        assertEquals(CutActivity.Range(4_000, 5_000), range(9_000, 5_000, true))
        assertEquals(CutActivity.Range(59_000, 60_000), range(59_500, 60_500, false))
        assertEquals(CutActivity.Range(5_000, 6_000), range(5_000, 1_000, false))
        assertEquals(CutActivity.Range(0, 700), CutActivity.Range.of(300, 900, 700, true))
        assertEquals("1:05.3", preciseText(65_340))
        assertEquals("a_b c 0_10.0-0_20.0", CutActivity.fileName("a/b c 0:10.0-0:20.0"))
        assertTrue(CutActivity.fileName("ط".repeat(300)).length <= 90)
        assertEquals("clip", CutActivity.fileName("..."))
    }

    @Test
    fun `the widget in both themes`() {
        listOf(false, true).forEach { dark ->
            val base = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            val night = android.content.res.Configuration(base.resources.configuration).apply {
                uiMode = uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv() or
                    if (dark) android.content.res.Configuration.UI_MODE_NIGHT_YES else android.content.res.Configuration.UI_MODE_NIGHT_NO
            }
            val context = base.createConfigurationContext(night).apply { setTheme(R.style.Theme_VideoHook) }
            val view = LayoutInflater.from(context).inflate(R.layout.widget_player, FrameLayout(context), false)
            view.findViewById<TextView>(R.id.title).text = "على ضفاف النيل"
            view.findViewById<TextView>(R.id.author).text = "فرقة النهر"
            views += view
        }
        compose.setContent {
            androidx.compose.foundation.layout.Column(Modifier.background(Color(0xFF7D8F95)).padding(16.dp)) {
                views.forEach { view -> AndroidView({ view }, Modifier.fillMaxWidth().padding(vertical = 10.dp).height(64.dp)) }
            }
        }
        capture("widget")
        assertEquals("على ضفاف النيل", views[0].findViewById<TextView>(R.id.title).text)
    }

    @Test
    fun `the pages stay as they are while the position moves`() {
        val now = mutableStateOf(song.copy(hasNext = false))
        val drawn = mutableListOf<String>()
        compose.setContent { HookTheme { Pages(Page.HOME, {}, { now.value }, PlayerActions()) { _, _ -> drawn += "page" } } }
        compose.waitForIdle()
        assertTrue(drawn.isNotEmpty())
        drawn.clear()
        now.value = song.copy(positionMs = 95_000, hasNext = true)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("التالي").assertIsEnabled()
        assertEquals(emptyList<String>(), drawn)
    }

    @Test
    fun `the line of time follows the position`() {
        val now = mutableStateOf(song.copy(positionMs = 1_000))
        compose.setContent { HookTheme { PlayerScreen(now.value, false, emptyFlow(), false, PlayerActions()) { } } }
        compose.onNodeWithContentDescription("السابق").assertIsNotEnabled()
        now.value = song.copy(positionMs = 95_000)
        compose.waitForIdle()
        compose.onNodeWithText("1:35").assertIsDisplayed()
        compose.onNodeWithContentDescription("السابق").assertIsEnabled()
    }

    private val views = mutableListOf<android.view.View>()

    @Test
    fun `the options of the sound are one touch away`() {
        more(song, PlayerExtras(choices = Choices(evenLoudness = true)), actions = PlayerActions(onChoices = { done += it }))
        compose.onNodeWithText("خيارات الصوت").assertTextContains("توحيد مستوى الصوت")
        compose.onNodeWithText("خيارات الصوت").performClick()
        capture("more-audio")
        compose.onNodeWithText("6 ث").performClick()
        compose.onNodeWithText("تخطي الصمت").performClick()
        assertEquals(listOf<Any>(Choices(evenLoudness = true, crossfade = 6), Choices(evenLoudness = true, skipSilence = true)), done)
    }

    @Test
    fun `lyrics can come earlier or later, and from a file`() {
        val actions = LyricsActions({ Lyrics.timed(lines) }, delay = { 250 }, onDelay = { _, ms -> done += ms }, isOwn = { true }, onFile = { done += "file" }, onForget = { done += "forget" })
        player(song, PlayerExtras(), PlayerActions(lyrics = actions, position = { 17_000 }, onSeek = { done += it }, onChoices = { done += it.lyricsLine }))
        compose.onNodeWithContentDescription("كلمات الأغنية").performClick()
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithText("+0.25", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("تأخير الكلمات").performClick()
        compose.onNodeWithText("ونغني للحياة").performClick()
        compose.onAllNodesWithContentDescription("المزيد").onFirst().performClick()
        capture("lyrics-menu")
        compose.onNodeWithText("إزالة الكلمات المختارة").performClick()
        compose.onAllNodesWithContentDescription("المزيد").onFirst().performClick()
        compose.onNodeWithText("إظهار السطر الحالي تحت الأزرار").performClick()
        assertEquals(listOf<Any>(500L, 20_500L, "forget", true), done)
    }

    @Test
    fun `the line of now stands under the buttons`() {
        player(song, PlayerExtras(choices = Choices(lyricsLine = true)), PlayerActions(lyrics = LyricsActions({ Lyrics.timed(lines) }), position = { 17_000 }))
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("نحكي حكايات الزمان").assertIsDisplayed()
        compose.onNodeWithText("ونغني للحياة").assertIsDisplayed()
        capture("player-lyrics-line")
    }
}
