package app.videohook

import app.videohook.data.Backup
import app.videohook.data.PlayCounts
import app.videohook.data.Played
import app.videohook.data.Playlist
import app.videohook.data.Playlists
import app.videohook.data.Song
import app.videohook.player.Track
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class BackupTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Job() + Dispatchers.Unconfined)
    private val here = listOf(Song(1, "Blue Morning", "The Quiet Hours", "Early", 3, 241, 70), Song(2, "نور القمر", "فرقة النهر", "ليل", 3, 200, 70))
    private val stream = "https://www.youtube.com/watch?v=aaaaaaaaaaa".let { Track(it, it, true, "Sea", "Waves", "https://a/p.jpg", 100) }
    private val saved = Track("7/0", "content://media/external/downloads/9", false, "Rain", "vimeo.com", "file:///thumbs/7.jpg", 60)

    // The same songs have other numbers on the phone they come from.
    private val there = here.map { it.copy(id = it.id + 40) }

    private fun playlists() = Playlists(File(folder.newFolder(), "p.json"), scope)
    private fun counts() = PlayCounts(File(folder.newFolder(), "c.json"), scope)

    @Test
    fun `everything comes back on another phone, and nothing is lost there`() {
        val lost = Song(50, "Gone", "Nobody", "x", 1, 100, 1)
        val old = Backup(
            listOf(Playlist(Playlists.FAVORITES, "", listOf(there[0].track, stream)), Playlist("a", "Road", listOf(there[1].track, saved, lost.track))),
            listOf(Played(there[0].track, 4, 9), Played(lost.track, 2, 8)),
        )
        val text = old.save(5) { if (it == saved) "https://vimeo.com/1" else null }
        val back = Backup.read(text) { track -> if (track.id == saved.id) null else Backup.find(track, here) }!!
        assertEquals(1, back.missing)

        val playlists = playlists()
        val counts = counts()
        playlists.toggleFavorite(here[1].track)
        playlists.create("Road", listOf(stream))
        assertEquals(4, back.restore(playlists, counts))
        assertEquals(setOf(here[1].track.key, here[0].track.key, stream.key), playlists[Playlists.FAVORITES]!!.tracks.map { it.key }.toSet())
        val road = playlists.all.value.single { it.name == "Road" }
        assertEquals(setOf(stream.key, here[1].track.key, "https://vimeo.com/1"), road.tracks.map { it.key }.toSet())
        assertEquals(true, road.tracks.single { it.title == "Rain" }.stream)
        assertEquals(listOf("Blue Morning" to 4), counts.all.value.map { it.track.title to it.times })
        // A second time changes nothing.
        assertEquals(0, back.restore(playlists, counts))
    }

    @Test
    fun `other files are refused`() {
        assertNull(Backup.read("hello") { it })
        assertNull(Backup.read("{\"playlists\":[]}") { it })
        assertNull(Backup.read("[]") { it })
    }

    @Test
    fun `a song is found by its names and length`() {
        assertEquals(here[1].track, Backup.find(there[1].track, here))
        assertNull(Backup.find(there[0].track.copy(seconds = 300), here))
        assertNull(Backup.find(there[0].track.copy(author = "Someone else"), here))
    }
}
