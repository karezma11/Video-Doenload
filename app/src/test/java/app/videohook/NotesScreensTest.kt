package app.videohook

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso
import app.videohook.data.PhoneMusic
import app.videohook.data.Recording
import app.videohook.data.Song
import app.videohook.data.Transcript
import app.videohook.data.paragraphs
import app.videohook.player.NowPlaying
import app.videohook.speech.Heard
import app.videohook.speech.Scribe
import app.videohook.ui.AutoLists
import app.videohook.ui.Marks
import app.videohook.ui.MusicActions
import app.videohook.ui.MusicPage
import app.videohook.ui.MusicPlace
import app.videohook.ui.Notes
import app.videohook.ui.NotesActions
import app.videohook.ui.Page
import app.videohook.ui.TrackActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

class NotesScreensTest : ScreenTest() {
    private val december = 1_798_000_000L
    private val recordings = listOf(
        Song(11, "24 ديسمبر، 8:15 م", "تسجيل من واتساب", seconds = 34, recording = Recording.WHATSAPP, addedAt = december, bytes = 80_000),
        Song(12, "Call with Mona", "مكالمة مسجّلة", seconds = 412, recording = Recording.CALL, addedAt = december - 90_000),
        Song(13, "23 ديسمبر، 11:02 ص", "تسجيل من واتساب", seconds = 128, recording = Recording.WHATSAPP, addedAt = december - 90_000, bytes = 300_000),
        Song(14, "محاضرة الأحد", "تسجيل صوتي", seconds = 3_720, recording = Recording.VOICE, addedAt = december - 3_000_000),
        Song(15, "19 نوفمبر، 9:40 م", "تسجيل من واتساب", seconds = 9, recording = Recording.WHATSAPP, addedAt = december - 3_100_000, bytes = 20_000),
    )
    private val song = Song(1, "أغنية المطر", "فرقة النهر", "مواسم", 1, 214, 50)
    private val done = mutableListOf<Any>()

    /** A little less than three words in a second, and a pause for each line. */
    private fun said(recording: Song, text: String): Transcript {
        var at = 400L
        return Transcript(
            recording.track,
            text.trimIndent().lines().flatMap { line ->
                at += 1_200
                line.split(' ').map { word ->
                    at += 370
                    Heard(word, at - 370, at)
                }
            },
        )
    }

    private val message = said(
        recordings[2],
        """
        السلام عليكم يا أحمد، كيف حالك وكيف الأولاد؟ أردت أن أخبرك أن موعد الطبيب صار يوم الأحد القادم في الساعة الخامسة مساءً.
        لو سمحت أحضر معك صور الأشعة والتحاليل القديمة، لأن الطبيب يريد أن يقارنها بالجديدة، ولا تنسَ البطاقة.
        وبعد الموعد نمر على والدتي، فهي تسأل عنكم كل يوم.
        إن شاء الله خير، مع السلامة.
        """,
    )
    private val texts = listOf(message, said(recordings[4], "تمام شكرًا")).associateBy { it.track.address }

    private val actions = MusicActions(
        onOpen = { done += "open $it" },
        tracks = TrackActions(onPlay = { list, _, _ -> done += "play ${list.single().title}" }, onRead = { done += "read ${it.title}" }),
        notes = NotesActions(
            onWrite = { list -> done += "write ${list.map { it.title }}" }, onStop = { done += "stop ${it?.title}" }, onKeep = { done += it },
            onCopy = { done += "copy $it" }, onShare = { done += "share $it" }, onPlay = { track, at, open -> done += Triple(track.title, at, open) }, position = { 21_000 },
        ),
    )

    private fun music(notes: Notes, place: MusicPlace? = null, dark: Boolean = false, now: NowPlaying? = null) = show(Page.MUSIC, dark, now) {
        MusicPage(PhoneMusic.Ready(listOf(song), recordings), emptyList(), emptyList(), AutoLists(), Marks(now?.track?.key), place, it, actions, notes)
    }

    private fun text(recording: Song, notes: Notes, dark: Boolean = false, now: NowPlaying? = null) = music(notes, MusicPlace(MusicPlace.Kind.TEXT, recording.address), dark, now)

    @Test
    fun `recordings with a text carry a sign, and the others can be written down at once`() {
        music(Notes(texts))
        compose.onNodeWithContentDescription("خيارات التسجيلات").assertDoesNotExist()
        compose.onNodeWithText("التسجيلات").performClick()
        compose.onAllNodesWithContentDescription("له نص مكتوب").assertCountEquals(2)
        capture("notes-list")
        compose.onNodeWithContentDescription("خيارات التسجيلات").performClick()
        capture("notes-menu")
        compose.onNodeWithText("المتبقي: 3 تسجيلات", substring = true).assertIsDisplayed()
        compose.onNodeWithText("كتابة الكل").performClick()
        // Only the ones of the chosen kind.
        compose.onNodeWithText("المكالمات").performClick()
        compose.onNodeWithContentDescription("خيارات التسجيلات").performClick()
        compose.onNodeWithText("كتابة الكل").performClick()
        assertEquals(listOf<Any>("write [24 ديسمبر، 8:15 م, Call with Mona, محاضرة الأحد]", "write [Call with Mona]"), done)
    }

    @Test
    fun `the menu of a recording opens its text`() {
        music(Notes(texts))
        compose.onNodeWithText("التسجيلات").performClick()
        compose.onAllNodesWithContentDescription("المزيد").onFirst().performClick()
        capture("notes-recording-menu")
        compose.onNodeWithText("قراءة كنص").performClick()
        assertEquals(listOf<Any>("read 24 ديسمبر، 8:15 م"), done)
    }

    @Test
    fun `the page of the recordings shows how far the writing is`() {
        music(Notes(texts, Writing(active = true, now = recordings[0].track, done = 0.4f, waiting = listOf(recordings[1].track, recordings[3].track))))
        compose.onNodeWithText("تحويل الكلام إلى نص").assertDoesNotExist()
        compose.onNodeWithText("التسجيلات").performClick()
        capture("notes-list-writing")
        // Nothing is left to ask for.
        compose.onNodeWithContentDescription("خيارات التسجيلات").assertDoesNotExist()
        compose.onNodeWithText("المتبقي: 3 تسجيلات", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("إيقاف").performClick()
        assertEquals(listOf<Any>("stop null"), done)
    }

    @Test
    fun `a search finds what was said, and plays from there`() {
        music(Notes(texts))
        compose.onNodeWithContentDescription("البحث في الموسيقى").performClick()
        compose.onNodeWithContentDescription("البحث في الموسيقى").performTextInput("الاشعه والتحاليل")
        capture("notes-search")
        compose.onNodeWithText("صور الأشعة والتحاليل القديمة", substring = true).performClick()
        val at = message.words.first { it.text == "الأشعة" }.fromMs - 500
        assertEquals(listOf<Any>(Triple(recordings[2].title, at, true)), done)
        // Its name is enough, so it begins at the start.
        compose.onNodeWithContentDescription("البحث في الموسيقى").performTextReplacement("11:02")
        compose.onNodeWithText(recordings[2].title).performClick()
        assertEquals("play ${recordings[2].title}", done.last())
    }

    @Test
    fun `a text shows its paragraphs, and plays from the touched one`() {
        text(recordings[2], Notes(texts), now = NowPlaying(recordings[2].track, playing = true, positionMs = 21_000, durationMs = 128_000))
        capture("notes-text")
        val whole = message.words.paragraphs().joinToString("\n") { it.text }
        compose.onNodeWithText("لو سمحت أحضر معك", substring = true).performClick()
        compose.onNodeWithContentDescription("نسخ النص").performClick()
        compose.onNodeWithContentDescription("مشاركة النص").performClick()
        compose.onNodeWithContentDescription("كتابة النص من جديد").performClick()
        compose.onNodeWithContentDescription("رجوع").performClick()
        assertEquals(
            listOf<Any>(Triple(recordings[2].title, message.words.paragraphs()[1].fromMs, false), "copy $whole", "share $whole", "write [${recordings[2].title}]", "open null"), done,
        )
    }

    @Test
    fun `mistakes can be corrected`() {
        text(recordings[2], Notes(texts))
        compose.onNodeWithContentDescription("تعديل النص").performClick()
        capture("notes-edit")
        val last = message.words.paragraphs()[2]
        compose.onNodeWithContentDescription("الفقرة عند \u20660:${last.fromMs / 1000}\u2069").performTextReplacement(last.text.replace("والدتي،", "عمتي،"))
        compose.onNodeWithText("حفظ").performClick()
        val kept = done.single() as Transcript
        assertTrue(kept.edited)
        assertEquals(message.words.map { if (it.text == "والدتي،") it.copy(text = "عمتي،") else it }, kept.words)
    }

    @Test
    fun `saving ends the correction, also when nothing is different in the end`() {
        text(recordings[4], Notes(texts))
        compose.onNodeWithContentDescription("تعديل النص").performClick()
        compose.onNodeWithText("تمام شكرًا").performTextReplacement("تمام شكرًا ")
        compose.onNodeWithText("حفظ").performClick()
        compose.onNodeWithContentDescription("تعديل النص").assertIsDisplayed()
    }

    @Test
    fun `going back keeps the changes, and the cross forgets them`() {
        text(recordings[4], Notes(texts))
        compose.onNodeWithContentDescription("تعديل النص").performClick()
        compose.onNodeWithText("تمام شكرًا").performTextReplacement("تمام")
        compose.onNodeWithContentDescription("إلغاء").performClick()
        compose.onNodeWithText("تمام شكرًا").assertIsDisplayed()
        assertEquals(emptyList<Any>(), done)
        compose.onNodeWithContentDescription("تعديل النص").performClick()
        compose.onNodeWithText("تمام شكرًا").performTextReplacement("تمام شكرا")
        Espresso.pressBack()
        assertEquals(listOf("تمام", "شكرا"), (done.single() as Transcript).words.map { it.text })
    }

    @Test
    fun `writing down again asks when something was changed`() {
        text(recordings[2], Notes(texts + (message.track.address to message.copy(edited = true))), dark = true)
        compose.onNodeWithText("كُتب هذا النص آليًا", substring = true).assertDoesNotExist()
        capture("notes-text-dark")
        compose.onNodeWithContentDescription("كتابة النص من جديد").performClick()
        capture("notes-again")
        assertEquals(emptyList<Any>(), done)
        compose.onAllNodesWithText("كتابة النص من جديد").onLast().performClick()
        assertEquals(listOf<Any>("write [${recordings[2].title}]"), done)
        compose.onNodeWithText("سيحل نص جديد", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a recording without a text offers to write it down`() {
        text(recordings[1], Notes(texts))
        capture("notes-none")
        compose.onNodeWithText("تحويل إلى نص").performClick()
        assertEquals(listOf<Any>("write [Call with Mona]"), done)
    }

    @Test
    fun `a recording that is being written down shows how far it is`() {
        text(recordings[1], Notes(texts, Writing(active = true, now = recordings[1].track, done = 0.37f)))
        capture("notes-writing")
        compose.onNodeWithText("37%", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("إيقاف").performClick()
        assertEquals(listOf<Any>("stop Call with Mona"), done)
    }

    @Test
    fun `a recording that waits says for how many`() {
        text(recordings[2], Notes(texts, Writing(active = true, now = recordings[1].track, done = 0.37f, waiting = listOf(recordings[0].track, recordings[2].track))))
        capture("notes-waiting")
        compose.onNodeWithText("قبله: تسجيلان", substring = true).assertIsDisplayed()
        // The text from before stays until then, but can't be changed.
        compose.onNodeWithText("لو سمحت أحضر معك", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("تعديل النص").assertDoesNotExist()
    }

    @Test
    fun `the download of the model shows on the page too`() {
        text(recordings[1], Notes(texts, Writing(active = true, waiting = listOf(recordings[1].track)), Scribe.Model.Coming(0.62f)))
        capture("notes-model")
        compose.onNodeWithText("62%", substring = true).assertIsDisplayed()
    }

    @Test
    fun `silence and mistakes are told apart`() {
        text(recordings[0], Notes(mapOf(recordings[0].address to Transcript(recordings[0].track, emptyList()))))
        capture("notes-silent")
        compose.onNodeWithText("لم يُسمع كلام في هذا التسجيل.").assertIsDisplayed()
        compose.onNodeWithContentDescription("نسخ النص").assertDoesNotExist()
    }

    @Test
    fun `one that failed can be tried again`() {
        text(recordings[0], Notes(texts, Writing(failed = setOf(recordings[0].address))))
        capture("notes-failed")
        compose.onNodeWithText("إعادة المحاولة").performClick()
        assertEquals(listOf<Any>("write [${recordings[0].title}]"), done)
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xhdpi")
    fun `a text on a small phone in English`() {
        text(recordings[2], Notes(texts), now = NowPlaying(recordings[2].track, playing = true, positionMs = 3_000, durationMs = 128_000))
        capture("notes-text-small")
        compose.onNodeWithText("Written automatically", substring = true).assertIsDisplayed()
    }
}
