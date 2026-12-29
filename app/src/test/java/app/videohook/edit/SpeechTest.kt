package app.videohook.edit

import app.videohook.speech.Heard
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SpeechTest {
    private val video = Clip.video("content://v", 20_000)
    private val lines = listOf(Phrase("content://v", 1_000, 2_000, "أهلا"), Phrase("content://v", 5_000, 7_000, "ازيك"), Phrase("content://v", 7_000, 9_000, "عامل ايه"))

    private fun project(vararg clips: Clip) = Project("p", clips = clips.toList(), speech = Speech(lines))

    private fun heard(vararg words: Triple<String, Long, Long>) = words.map { (text, from, to) -> Heard(text, from, to) }

    @Test
    fun `lines end where the speaker does, and before they get too long`() {
        val words = heard(
            Triple("انا", 0, 300), Triple("كنت", 300, 600), Triple("هناك.", 600, 1_000), Triple("وبعدين", 1_050, 1_500), Triple("مشيت", 2_400, 2_800), Triple("على", 2_800, 3_000), Triple("طول", 3_000, 3_300),
        )
        val made = Speech.lines("a", words, 30)
        assertEquals(listOf("انا كنت هناك.", "وبعدين", "مشيت على طول"), made.map { it.text })
        // Each one stays long enough to be read, but leaves when the next one comes.
        assertEquals(listOf(0L to 1_050L, 1_050L to 1_950L, 2_400L to 3_600L), made.map { it.fromMs to it.toMs })
        val many = List(40) { Heard("كلمة", it * 200L, it * 200L + 200) }
        assertTrue(Speech.lines("a", many, 30).all { it.text.length <= 30 })
        assertEquals(40, Speech.lines("a", many, 30).sumOf { it.text.split(' ').size })
        // Slow speech is cut too, and one long word is a line of its own.
        assertTrue(Speech.lines("a", List(20) { Heard("آه", it * 900L, it * 900L + 800) }, 30).all { it.toMs - it.fromMs <= 5_300 })
        assertEquals(1, Speech.lines("a", heard(Triple("x".repeat(60), 0, 900)), 30).size)
        assertTrue(Speech.lines("a", emptyList(), 30).isEmpty())
    }

    @Test
    fun `lines follow what is heard when clips are cut, moved and run faster`() {
        assertEquals(listOf(Said(0, 1_000, 2_000), Said(1, 5_000, 7_000), Said(2, 7_000, 9_000)), project(video).said)
        // Only the end of the first line is left, which is too little, and the last one is cut.
        assertEquals(listOf(Said(1, 3_100, 5_100), Said(2, 5_100, 6_100)), project(video.copy(fromMs = 1_900, takeMs = 6_100)).said)
        assertEquals(listOf(Said(0, 500, 1_000), Said(1, 2_500, 3_500), Said(2, 3_500, 4_500)), project(video.copy(speed = 2f)).said)
        val turned = project(video.copy(fromMs = 5_000, takeMs = 2_000), Clip.photo("content://p", 1_000), video.copy(takeMs = 3_000))
        assertEquals(listOf(Said(1, 0, 2_000), Said(0, 4_000, 5_000)), turned.said)
        assertEquals("ازيك", turned.saidAt(1_999)?.text)
        assertNull(turned.saidAt(2_000))
        assertEquals(4_000L to 5_000L, turned.saidAt(4_500)?.run { fromMs to toMs })
        // Nothing is written for a clip that can't be heard.
        assertTrue(project(video.copy(volume = 0f)).said.isEmpty())
        assertNull(Project("p", clips = listOf(video)).saidAt(1_500))
    }

    @Test
    fun `lines are where the speech is when the speed changes within a clip`() {
        val clip = video.copy(drawn = listOf(1f, 2f), takeMs = 8_000)
        assertEquals(0L, clip.shownAfter(0))
        assertEquals(4_000L, clip.shownAfter(4_000))
        assertEquals(5_000L, clip.shownAfter(6_000))
        assertEquals(clip.shownMs, clip.shownAfter(8_000))
        assertEquals(listOf(Said(0, 1_000, 2_000), Said(1, 4_500, 5_500), Said(2, 5_500, 6_000)), project(clip).said)
    }

    @Test
    fun `sounds are written down too, one line at a time`() {
        val voice = Sound("content://v", "me", Sound.Kind.VOICE, 20_000, takeMs = 3_000, atMs = 10_000)
        val both = Project("p", clips = listOf(Clip.photo("content://p", 4_000), Clip.video("content://w", 12_000)), sounds = listOf(voice), speech = Speech(lines + Phrase("content://w", 6_500, 9_000, "تاني")))
        assertEquals(listOf(Said(3, 10_500, 11_000), Said(0, 11_000, 12_000)), both.said)
    }

    @Test
    fun `what is listened to are the parts that are used, and songs only when there is nothing else`() {
        val song = Sound("content://s", "song", Sound.Kind.MUSIC, 60_000, takeMs = 5_000)
        val clips = arrayOf(video.copy(takeMs = 3_000), video.copy(fromMs = 4_000, takeMs = 2_000), video.copy(fromMs = 12_000, takeMs = 3_000), Clip.photo("content://p"))
        assertEquals(listOf("content://v" to 0L..6_000L, "content://v" to 12_000L..15_000L), project(*clips).copy(sounds = listOf(song)).spoken())
        assertEquals(listOf("content://s" to 0L..5_000L), project(video.copy(volume = 0f)).copy(sounds = listOf(song)).spoken())
        assertTrue(project(Clip.photo("content://p")).spoken().isEmpty())
    }

    @Test
    fun `it stays when the template is taken off`() = assertEquals(Speech(lines), project(video).plain().speech)

    @Test
    fun `it is kept with the project`() {
        val project = project(video).copy(speech = Speech(lines, Speech.STYLE.copy(y = 0.3f, ink = Ink.OUTLINE, color = 123)))
        assertEquals(project, Project.fromJson(JSONObject(project.toJson().toString())))
        assertNull(Project.fromJson(project.copy(speech = null).toJson())?.speech)
    }
}
