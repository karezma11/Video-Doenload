package app.videohook

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import app.videohook.data.Backup
import app.videohook.data.PhoneMusic
import app.videohook.data.PhoneSongs
import app.videohook.data.Recording
import app.videohook.data.SentAt
import app.videohook.data.SentTimes
import app.videohook.data.Song
import app.videohook.data.recordingOf
import app.videohook.data.folders
import app.videohook.data.recordings
import app.videohook.data.songs
import app.videohook.data.songs
import app.videohook.data.withoutRecordings
import app.videohook.player.Similar
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "ar")
class RecordingsTest {
    private val zone = TimeZone.getDefault()

    @Before
    fun inCairo() = TimeZone.setDefault(TimeZone.getTimeZone("Africa/Cairo"))

    @After
    fun back() = TimeZone.setDefault(zone)

    private fun at(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0) =
        Calendar.getInstance().apply { clear(); set(year, month - 1, day, hour, minute) }.timeInMillis / 1000

    @Test
    fun `what comes with WhatsApp is no song, unless it says who sings`() {
        val media = "/storage/emulated/0/Android/media/com.whatsapp"
        fun check(expected: Recording?, folder: String, name: String, artist: String? = null) = assertEquals("$folder/$name", expected, recordingOf(folder, name, artist))
        check(Recording.WHATSAPP, "$media/WhatsApp/Media/WhatsApp Audio", "AUD-20261224-WA0007.opus")
        check(Recording.WHATSAPP, "$media/WhatsApp/Media/WhatsApp Audio/Sent", "AUD-20261224-WA0008.m4a")
        check(Recording.WHATSAPP, "$media/WhatsApp/Media/WhatsApp Voice Notes/202652", "PTT-20261224-WA0001.opus", "WhatsApp")
        check(Recording.WHATSAPP, "$media.w4b/WhatsApp Business/Media/WhatsApp Business Audio", "recorded lesson.mp3")
        check(Recording.WHATSAPP, "/storage/emulated/0/GBWhatsApp/Media/GBWhatsApp Audio", "AUD-20261224-WA0007.mp3")
        // Copied somewhere else.
        check(Recording.WHATSAPP, "/storage/emulated/0/Download", "AUD-20261224-WA0007 (1).m4a")
        check(Recording.WHATSAPP, "", "PTT-20261224-WA0001.opus")
        check(null, "$media/WhatsApp/Media/WhatsApp Audio", "AUD-20261224-WA0009.mp3", "أم كلثوم")
        check(null, "$media/WhatsApp/Media/WhatsApp Audio", "Enta Omri.mp3", "أم كلثوم")
    }

    @Test
    fun `calls and the voice recorder are told apart from songs`() {
        fun check(expected: Recording?, vararg folders: String) = folders.forEach { assertEquals(it, expected, recordingOf(it, "a.mp3", null)) }
        check(Recording.CALL, "/storage/emulated/0/Call_Rec", "/storage/emulated/0/CallRecordings", "/storage/emulated/0/Recordings/Call", "/storage/emulated/0/Recordings/Call Recordings")
        check(Recording.VOICE, "/storage/emulated/0/Recordings", "/storage/emulated/0/Music/Recordings", "/storage/emulated/0/Sound Recorder", "/storage/emulated/0/Recordings/Voice Recorder")
        check(null, "/storage/emulated/0/Music", "/storage/emulated/0/Download/Video Hook", "/storage/emulated/0/Music/Callum Scott", "/storage/emulated/0/Music/Live Recordings 1999", "")
    }

    @Test
    fun `the name of a message tells its day, and Android the hour of the same day`() {
        val day = "AUD-20261224-WA0007.opus"
        val now = at(2026, 12, 29) * 1000
        val times = SentTimes(Locale.US, now)
        assertEquals(SentAt(at(2026, 12, 24, 20, 15), exact = true), times.of(day, at(2026, 12, 24, 20, 15), at(2026, 12, 28)))
        assertEquals(SentAt(at(2026, 12, 24, 20, 15), exact = true), times.of(day, at(2026, 12, 28), at(2026, 12, 24, 20, 15)))
        assertEquals(SentAt(at(2026, 12, 24), exact = false), times.of(day, at(2026, 12, 28), 0))
        assertNull(times.of("AUD-20269924-WA0007.opus", at(2026, 12, 24)))
        assertNull(times.of("Enta Omri.mp3", at(2026, 12, 24)))
        assertEquals("December 24, 8:15 PM", times.text(SentAt(at(2026, 12, 24, 20, 15), true)).replace('\u202F', ' ').replace(" at ", ", "))
        assertEquals("December 24, 2025", times.text(SentAt(at(2025, 12, 24), false)))
        val arabic = SentTimes(Locale.forLanguageTag("ar-EG"), now).text(SentAt(at(2026, 12, 24, 20, 15), true))
        assertTrue(arabic, arabic.startsWith("24 ديسمبر") && "8:15" in arabic)
    }

    @Test
    fun `recordings leave what was played, also those from when they were songs`() {
        val song = Song(1, "Song", "Artist")
        val message = Song(2, "24 December", "WhatsApp", recording = Recording.WHATSAPP)
        val phone = PhoneMusic.Ready(listOf(song), listOf(message))
        val before = message.copy(title = "AUD-20261224-WA0007", recording = null).track
        assertTrue(message.track.isRecording)
        assertFalse(song.track.isRecording)
        assertEquals(message.address, message.track.address)
        assertNull(message.track.picture)
        assertEquals(listOf(song.track), listOf(message.track, song.track, before).withoutRecordings(phone))
        assertEquals(listOf(song.track, before), listOf(message.track, song.track, before).withoutRecordings(PhoneMusic.Loading))
        val similar = Similar(related = { emptyList() }, search = { emptyList() }, source = { null })
        assertTrue(similar.has(song.track))
        assertFalse(similar.has(message.track))
    }

    @Test
    fun `a backup finds a recording again under another title`() {
        val message = Song(2, "24 December", "WhatsApp", seconds = 34, recording = Recording.WHATSAPP)
        val later = message.copy(title = "24 December 2026")
        assertEquals(later.track, Backup.find(message.track, listOf(Song(1, "Song", "Artist", seconds = 34), later)))
        assertNull(Backup.find(message.track, listOf(later.copy(seconds = 90))))
    }

    /** Stands for Android's list of all sounds. */
    class Sounds : ContentProvider() {
        val rows = mutableListOf<Map<String, Any?>>()
        var wanted = ""

        override fun query(uri: Uri, columns: Array<String>?, selection: String?, arguments: Array<String>?, order: String?): Cursor {
            wanted = selection.orEmpty()
            return MatrixCursor(columns!!).apply { rows.forEach { row -> addRow(columns.map(row::get)) } }
        }

        override fun onCreate() = true
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, arguments: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, arguments: Array<String>?) = 0
    }

    @Test
    fun `the phone's sounds come in two lists, and can be moved between them`() = runBlocking<Unit> {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.READ_MEDIA_AUDIO)
        val sounds = Robolectric.buildContentProvider(Sounds::class.java).create(MediaStore.AUTHORITY).get()
        fun add(id: Long, path: String, title: String, artist: String?, at: Long) {
            sounds.rows += mapOf(
                MediaStore.Audio.Media._ID to id, MediaStore.Audio.Media.TITLE to title, MediaStore.Audio.Media.ARTIST to (artist ?: "<unknown>"),
                MediaStore.Audio.Media.ALBUM to "x", MediaStore.Audio.Media.ALBUM_ID to 1L, MediaStore.Audio.Media.DURATION to 34_000L,
                MediaStore.Audio.Media.DATE_ADDED to at, MediaStore.Audio.Media.DATE_MODIFIED to at, MediaStore.Audio.Media.DATA to "/storage/emulated/0/$path",
            )
        }
        add(1, "Music/b.mp3", "بحر", "فرقة النهر", at(2026, 1, 1))
        add(2, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio/AUD-20261224-WA0007.opus", "AUD-20261224-WA0007", null, at(2026, 12, 24, 20, 15))
        add(3, "Recordings/Voice Recorder/Lecture.m4a", "Lecture", null, at(2026, 12, 27))
        add(4, "Music/a.mp3", "أمل", null, at(2026, 2, 1))
        add(5, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio/Enta Omri.mp3", "Enta Omri", "Umm Kulthum", at(2026, 12, 20))
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val phone = PhoneSongs(app, scope)
            suspend fun until(done: (PhoneMusic.Ready) -> Boolean) = withTimeout(10_000) { phone.music.first { it is PhoneMusic.Ready && done(it) } }
            phone.refresh()
            var music = until { true }
            assertEquals(listOf("Enta Omri", "أمل", "بحر"), music.songs.map { it.title })
            assertEquals(listOf(Recording.VOICE, Recording.WHATSAPP), music.recordings.map { it.recording })
            assertTrue(music.recordings[1].title, music.recordings[1].title.startsWith("24 ديسمبر"))
            assertEquals("تسجيل من واتساب", music.recordings[1].track.author)
            assertTrue(sounds.wanted, "is_recording" in sounds.wanted)

            val message = music.recordings[1].track
            phone.move(listOf(message))
            music = until { it.recordings.size == 1 }
            assertEquals(4, music.songs.size)
            assertTrue(music.songs.any { it.title == "AUD-20261224-WA0007" && it.track.address == message.address })

            phone.move(listOf(music.songs.first { it.id == 4L }.track))
            music = until { it.recordings.size == 2 }
            assertEquals("تسجيل صوتي", music.recordings.first { it.id == 4L }.artist)
            // From a playlist that still holds it as a song.
            phone.move(listOf(Song(4, "أمل").track))
            assertEquals(2, phone.music.value.recordings.size)

            phone.move(listOf(music.songs.first { it.id == 5L }.track))
            music = until { it.recordings.size == 3 }
            assertEquals(Recording.WHATSAPP, music.recordings.first { it.id == 5L }.recording)
            phone.move(listOf(music.recordings.first { it.id == 5L }.track))
            music = until { it.recordings.size == 2 }

            // Everything back, also after a new start.
            phone.move(listOf(music.recordings.first { it.id == 4L }.track))
            music = until { it.recordings.size == 1 }
            phone.move(listOf(music.songs.first { it.id == 2L }.track))
            until { it.recordings.size == 2 && it.songs.size == 3 }
            assertEquals(emptySet<String>(), app.getSharedPreferences("recordings", 0).getStringSet("moved", null))

            // A name of the person's own, with the date below it.
            phone.rename(message, " موعد الطبيب ")
            music = until { ready -> ready.recordings.any { it.isNamed } }
            assertEquals("موعد الطبيب", music.recordings[1].title)
            assertTrue(music.recordings[1].track.author.startsWith("24 ديسمبر"))
            phone.rename(message, "")
            until { ready -> ready.recordings.none { it.isNamed } }

            val folders = phone.music.value.songs.folders()
            assertEquals(listOf("Music" to null, "WhatsApp Audio" to "Android/media/com.whatsapp/WhatsApp/Media"), folders.map { it.name to it.about })
            phone.hide(folders[0].key, true)
            music = until { it.hidden.size == 2 }
            assertEquals(listOf("Enta Omri"), music.songs.map { it.title })
            phone.hide(folders[0].key, false)
            until { it.hidden.isEmpty() && it.songs.size == 3 }
        } finally {
            scope.cancel()
        }
    }
}
