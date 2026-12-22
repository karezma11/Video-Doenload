package app.videohook

import androidx.media3.common.C
import androidx.media3.exoplayer.source.ShuffleOrder
import app.videohook.data.History
import app.videohook.data.PhoneSongs
import app.videohook.data.Playlists
import app.videohook.data.Song
import app.videohook.data.SongOrder
import app.videohook.data.albums
import app.videohook.data.artists
import app.videohook.data.matching
import app.videohook.data.ordered
import app.videohook.data.sortedByName
import app.videohook.player.MixedOrder
import app.videohook.player.Track
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "ar")
class MusicTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val songs = listOf(
        Song(1, "نسيم", "Zed", "B", 2, 100, 3), Song(2, "أمل", null, null, 9, 300, 1), Song(3, "إيمان", "Émile", "A", 1, 200, 2), Song(4, "بحر", "emma", "A", 1, 50, 4),
    ).sortedByName { it.title }

    private fun song(n: Int) = Song(n.toLong(), "Song $n", "Artist").track

    private fun video(id: String) = "https://www.youtube.com/watch?v=$id".let { Track(it, it, true, "Video $id", "Channel") }

    /** Runs [action] on a store in [file], and waits until everything is written. */
    private fun <T> kept(action: (CoroutineScope) -> T): T = runBlocking {
        val scope = CoroutineScope(Job() + Dispatchers.Unconfined)
        action(scope).also { scope.coroutineContext.job.children.forEach { it.join() } }
    }

    @Test
    fun `names sort as in a dictionary, with the nameless last`() {
        assertEquals(listOf("أمل", "إيمان", "بحر", "نسيم"), songs.map { it.title })
        assertEquals(listOf("Émile", "emma", "Zed", null), songs.artists().map { it.name })
        assertEquals(listOf("A" to 2, "B" to 1, null to 1), songs.albums().map { it.name to it.songs.size })
        assertEquals(listOf<Long>(4, 1, 3, 2), songs.ordered(SongOrder.NEWEST).map { it.id })
        assertEquals(listOf<Long>(2, 3, 1, 4), songs.ordered(SongOrder.LONGEST).map { it.id })
        assertEquals(listOf("إيمان", "بحر", "نسيم", "أمل"), songs.ordered(SongOrder.ARTIST).map { it.title })
    }

    @Test
    fun `a search forgives marks, capitals and the kinds of alef`() {
        assertEquals(listOf("إيمان"), songs.matching("ايمان").map { it.title })
        assertEquals(listOf("إيمان"), songs.matching(" emile  a").map { it.title })
        assertEquals(listOf("قُدْرَة"), listOf(Song(9, "قُدْرَة")).matching("قدره").map { it.title })
        assertEquals(emptyList<Song>(), songs.matching("zed بحر"))
        assertEquals(4, songs.matching("  ").size)
    }

    @Test
    fun `voice messages and calls aren't songs`() {
        listOf("Recordings/", "Music/Recordings/", "WhatsApp/Media/WhatsApp Voice Notes/202612/", "/storage/emulated/0/Call_Rec/a.mp3", "Sound Recorder/", "CallRecordings/").forEach { assertTrue(it, PhoneSongs.isSpeech(it)) }
        listOf("Music/", "Download/Video Hook/", "Music/Callum Scott/", "Music/Live Recordings 1999/", "").forEach { assertFalse(it, PhoneSongs.isSpeech(it)) }
    }

    @Test
    fun `playlists stay, with each song once`() {
        val file = File(folder.root, "lists.json")
        val id = kept { scope ->
            val lists = Playlists(file, scope)
            val id = lists.create(" Road ", listOf(song(1), video("aaaaaaaaaaa"), song(1)))
            lists.add(id, listOf(song(2), song(1), video("aaaaaaaaaaa").copy(address = "https://youtu.be/aaaaaaaaaaa?si=1", id = "x")))
            lists.reorder(id, listOf(song(2).key, song(1).key, "aaaaaaaaaaa"))
            lists.toggleFavorite(song(3))
            lists.toggleFavorite(song(4))
            lists.toggleFavorite(song(3))
            lists.toggleFavorite(song(5))
            lists.delete(Playlists.FAVORITES)
            lists.delete(lists.create("Gone"))
            id
        }
        kept { scope ->
            val lists = Playlists(file, scope)
            assertEquals(listOf(Playlists.FAVORITES, id), lists.all.value.map { it.id })
            assertEquals(listOf(song(5), song(4)), lists[Playlists.FAVORITES]!!.tracks)
            assertEquals("Road" to listOf(song(2), song(1), video("aaaaaaaaaaa")), lists[id]!!.run { name to tracks })
            lists.rename(id, "Trip")
            lists.remove(id, song(1).key)
            assertEquals("Trip" to 2, lists[id]!!.run { name to tracks.size })
        }
    }

    @Test
    fun `a broken entry doesn't take the others with it`() {
        val file = File(folder.root, "lists.json")
        file.writeText("""[{"id":"a","name":"A","tracks":[{"title":"no address"},{"id":"1","address":"content://1","title":"T","author":""}]},{"name":"no id"},7]""")
        kept { assertEquals(listOf(0, 1), Playlists(file, it).all.value.map { list -> list.tracks.size }) }
        file.writeText("[{")
        kept { assertEquals(1, Playlists(file, it).all.value.size) }
    }

    @Test
    fun `deleting a download takes its files out of the lists`() {
        val file = Track("7/0", "content://downloads/1", false, "T", "A")
        kept { scope ->
            val lists = Playlists(File(folder.root, "l.json"), scope)
            val history = History(File(folder.root, "h.json"), scope)
            val id = lists.create("A", listOf(file, song(1)))
            listOf(file, song(1)).forEach(history::played)
            lists.forget("7")
            history.forget("7")
            assertEquals(listOf(song(1)), lists[id]!!.tracks)
            assertEquals(listOf(song(1)), history.tracks.value)
        }
    }

    @Test
    fun `the history has the latest first, and each once`() {
        val file = File(folder.root, "h.json")
        kept { scope -> History(file, scope).run { listOf(1, 2, 3, 1).map(::song).forEach(::played) } }
        kept { scope ->
            val history = History(file, scope)
            assertEquals(listOf(1, 3, 2).map(::song), history.tracks.value)
            (1..80).map(::song).forEach(history::played)
            assertEquals(50, history.tracks.value.size)
        }
    }

    private fun ShuffleOrder.all() = generateSequence(firstIndex) { getNextIndex(it) }.takeWhile { it != C.INDEX_UNSET }.toList()

    @Test
    fun `shuffling starts at the chosen song and reaches all`() {
        val order = MixedOrder(random = Random(1)).cloneAndSet(50, 31)
        assertEquals(31, order.firstIndex)
        assertEquals((0 until 50).toList(), order.all().sorted())
        assertFalse(order.all().drop(1) == (0 until 50) - 31)
        assertEquals(order.all().reversed(), generateSequence(order.lastIndex) { order.getPreviousIndex(it) }.takeWhile { it != C.INDEX_UNSET }.toList())
    }

    @Test
    fun `while shuffling, what is added comes next or last`() {
        val order = MixedOrder(listOf(2, 0, 3, 1))
        assertEquals(listOf(2, 3, 0, 4, 1), order.cloneAndInsert(3, 1).all())
        assertEquals(listOf(2, 0, 3, 1, 4, 5), order.cloneAndInsert(4, 2).all())
        assertEquals(listOf(1, 0, 2), order.cloneAndRemove(1, 2).all())
        assertEquals(listOf(1, 3, 2, 0), order.cloneAndMove(0, 1, 3).all())
        assertEquals(0, order.cloneAndClear().length)
        assertEquals(C.INDEX_UNSET, order.cloneAndClear().firstIndex)
        assertEquals(3, order.cloneAndClear().cloneAndInsert(0, 3).length)
    }

    @Test
    fun `a track survives the player and the file`() {
        listOf(song(1), video("aaaaaaaaaaa").copy(picture = "https://i.ytimg.com/1.jpg", seconds = 5)).forEach {
            assertEquals(it, Track.of(it.toMediaItem()))
            assertEquals(it, Track.fromJson(it.toJson()))
        }
    }
}
