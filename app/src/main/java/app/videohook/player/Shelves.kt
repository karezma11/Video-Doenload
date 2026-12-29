package app.videohook.player

import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import app.videohook.BuildConfig
import app.videohook.HookApp
import app.videohook.R
import app.videohook.data.PhoneMusic
import app.videohook.data.Playlists
import app.videohook.data.Settings
import app.videohook.data.Song
import app.videohook.data.SongGroup
import app.videohook.data.artists
import app.videohook.data.matching
import app.videohook.data.plain
import app.videohook.data.songs
import app.videohook.data.withoutRecordings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** What can be chosen where the app's own screens aren't, such as in a car. */
class Shelves(private val app: HookApp) {
    fun root(): MediaItem = folder(ROOT, app.getString(R.string.app_name), null, MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)

    /** What lies in the folder called [id]. Null when there is no such folder. */
    suspend fun inside(id: String): List<MediaItem>? {
        val texts = Settings.applied(app).resources
        return when {
            // A car has room for four.
            id == ROOT -> listOf(
                folder(FAVORITES, texts.getString(R.string.favorites), R.drawable.ic_heart_filled, MediaMetadata.MEDIA_TYPE_PLAYLIST),
                folder(LISTS, texts.getString(R.string.tab_lists), R.drawable.ic_queue, MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
                folder(SONGS, texts.getString(R.string.tab_songs), R.drawable.ic_note, MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
                folder(ARTISTS, texts.getString(R.string.tab_artists), R.drawable.ic_person, MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
            )

            id == LISTS -> listOf(folder(RECENT, texts.getString(R.string.recent), R.drawable.ic_newest, MediaMetadata.MEDIA_TYPE_PLAYLIST)) +
                app.playlists.all.value.filter { it.id != Playlists.FAVORITES }.map { folder("$LIST${it.id}", it.name, R.drawable.ic_queue, MediaMetadata.MEDIA_TYPE_PLAYLIST) }

            id == ARTISTS -> songs().artists().map { folder("$ARTIST${it.key}", it.name ?: texts.getString(R.string.unknown_artist), R.drawable.ic_person, MediaMetadata.MEDIA_TYPE_ARTIST) }
            else -> tracks(id)?.map { song(it, id) }
        }
    }

    suspend fun item(id: String): MediaItem? = when (id) {
        ROOT -> root()
        else -> inside(ROOT)?.firstOrNull { it.mediaId == id } ?: split(id)?.let { (folder, key) -> tracks(folder)?.firstOrNull { it.key == key }?.let { song(it, folder) } }
    }

    /** What to play when someone chose [item], and where to begin. The others of the same list come after it. */
    suspend fun chosen(item: MediaItem): Pair<List<Track>, Int>? {
        item.requestMetadata.searchQuery?.let { return chosen(it) }
        val (tracks, key) = split(item.mediaId)?.let { (folder, key) -> tracks(folder).orEmpty() to key } ?: (tracks(item.mediaId).orEmpty() to null)
        return if (tracks.isEmpty()) null else tracks to tracks.indexOfFirst { it.key == key }.coerceAtLeast(0)
    }

    /** The same for something that was said. No [words] mean that it doesn't matter what. */
    suspend fun chosen(words: String): Pair<List<Track>, Int>? {
        val tracks = if (words.isBlank()) tracks(FAVORITES).orEmpty().ifEmpty { tracks(SONGS).orEmpty() } else search(words)
        return if (tracks.isEmpty()) null else tracks to 0
    }

    /** The songs with these [words] in their names, or else a playlist of that name. */
    suspend fun search(words: String): List<Track> = songs().matching(words).map(Song::track).ifEmpty {
        app.playlists.all.value.firstOrNull { plain(words).trim() in plain(it.name) && it.name.isNotEmpty() }?.tracks.orEmpty()
    }

    fun results(tracks: List<Track>): List<MediaItem> = tracks.map { song(it, SONGS) }

    private suspend fun tracks(folder: String): List<Track>? = when {
        folder == FAVORITES -> app.playlists[Playlists.FAVORITES]?.tracks
        folder == RECENT -> app.history.tracks.value.withoutRecordings(app.songs.music.value)
        folder == SONGS -> songs().map(Song::track)
        folder.startsWith(LIST) -> app.playlists[folder.removePrefix(LIST)]?.tracks
        folder.startsWith(ARTIST) -> songs().artists().firstOrNull { it.key == folder.removePrefix(ARTIST) }?.let(SongGroup::songs)?.map(Song::track)
        else -> null
    }

    /** The app may have been started just for this, and hasn't read them yet. */
    private suspend fun songs(): List<Song> {
        if (app.songs.music.value == PhoneMusic.Loading) app.songs.refresh()
        return withTimeoutOrNull(WAIT_MS) { app.songs.music.first { it != PhoneMusic.Loading } }?.songs.orEmpty()
    }

    private fun folder(id: String, name: String, icon: Int?, type: Int): MediaItem = MediaItem.Builder().setMediaId(id).setMediaMetadata(
        MediaMetadata.Builder().setTitle(name).setIsBrowsable(true).setIsPlayable(false).setMediaType(type).setArtworkUri(icon?.let(::picture)).build(),
    ).build()

    private fun song(track: Track, folder: String): MediaItem = MediaItem.Builder().setMediaId("$folder$BETWEEN${track.key}").setMediaMetadata(
        // Another app can't open the pictures, which the notification still shows.
        track.metadata().buildUpon().setArtworkUri(null).setIsBrowsable(false).setIsPlayable(true).setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).build(),
    ).build()

    private fun picture(icon: Int): Uri = "android.resource://${BuildConfig.APPLICATION_ID}/$icon".toUri()

    private fun split(id: String): Pair<String, String>? = if (BETWEEN in id) id.substringBefore(BETWEEN) to id.substringAfter(BETWEEN) else null

    companion object {
        const val ROOT = "shelves"
        const val FAVORITES = "favorites"
        const val LISTS = "lists"
        const val SONGS = "songs"
        const val ARTISTS = "artists"
        private const val RECENT = "recent"
        private const val LIST = "list "
        private const val ARTIST = "artist "

        /** Never part of a name. */
        private const val BETWEEN = "\u001F"
        private const val WAIT_MS = 10_000L
    }
}
