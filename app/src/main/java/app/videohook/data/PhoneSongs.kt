package app.videohook.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore.Audio.Media
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.os.ConfigurationCompat
import app.videohook.R
import app.videohook.player.Track
import java.text.CollationKey
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A song that is on the phone, or a recording. */
data class Song(
    val id: Long,
    val title: String,
    /** Null when the file doesn't say. */
    val artist: String? = null,
    val album: String? = null,
    val albumId: Long = 0,
    val seconds: Int = 0,
    /** In seconds, as Android keeps it. */
    val addedAt: Long = 0,
    /** Null for a song. */
    val recording: Recording? = null,
) {
    val address: String get() = ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, id).toString()

    // The address of the song also stands for its cover. See SongCovers.
    val track: Track get() = Track(
        id = if (recording == null) address else "${Track.RECORDING}$id", address = address, stream = false,
        title = title, author = artist.orEmpty(), picture = address.takeIf { recording == null }, seconds = seconds.takeIf { it > 0 },
    )

    /** What a search looks through. */
    val words: String by lazy { plain("$title ${artist.orEmpty()} ${album.orEmpty()}") }
}

enum class SongOrder { NAME, ARTIST, NEWEST, LONGEST }

/** The songs of an artist or an album. */
data class SongGroup(val key: String, val name: String?, val about: String?, val songs: List<Song>)

/** What Android's list of media has to offer. */
sealed interface PhoneMusic {
    /** The person hasn't allowed the app to look yet. */
    data object NotAllowed : PhoneMusic
    data object Loading : PhoneMusic

    /** The [songs] come in the order of their names, and the latest of the [recordings] first. */
    data class Ready(val songs: List<Song>, val recordings: List<Song> = emptyList()) : PhoneMusic {
        private val spoken by lazy { recordings.map { it.address }.toSet() }

        /** Also knows the ones that were played or kept when they still counted as songs. */
        fun isRecording(track: Track) = track.isRecording || track.address in spoken
    }
}

val PhoneMusic.songs: List<Song> get() = (this as? PhoneMusic.Ready)?.songs.orEmpty()
val PhoneMusic.recordings: List<Song> get() = (this as? PhoneMusic.Ready)?.recordings.orEmpty()

/** Leaves the songs and videos of what was played. */
fun List<Track>.withoutRecordings(phone: PhoneMusic): List<Track> = filterNot { it.isRecording || phone is PhoneMusic.Ready && phone.isRecording(it) }

/** The order for names in the language of the app, where أ comes near ا and É near E. */
fun <T> List<T>.sortedByName(name: (T) -> String?): List<T> {
    val collator = Collator.getInstance(Locale.getDefault())
    // Nameless ones last.
    return map { it to name(it)?.let(collator::getCollationKey) }.sortedWith(compareBy(nullsLast<CollationKey>()) { it.second }).map { it.first }
}

/** For songs that are in the order of their names, as they come from [PhoneSongs]. */
fun List<Song>.ordered(order: SongOrder): List<Song> = when (order) {
    SongOrder.NAME -> this
    SongOrder.ARTIST -> sortedByName { it.artist }
    SongOrder.NEWEST -> sortedByDescending { it.addedAt }
    SongOrder.LONGEST -> sortedByDescending { it.seconds }
}

fun List<Song>.artists(): List<SongGroup> = groupBy { it.artist?.lowercase() }
    .map { (key, songs) -> SongGroup(key.orEmpty(), songs.first().artist, null, songs) }.sortedByName { it.name }

fun List<Song>.albums(): List<SongGroup> = groupBy { it.albumId }
    .map { (id, songs) -> SongGroup(id.toString(), songs.first().album, songs.mapNotNull { it.artist }.distinct().singleOrNull(), songs) }
    .sortedByName { it.name }

/** Songs that have all the [words] somewhere in their names, wherever the marks on the letters differ. */
fun List<Song>.matching(words: String): List<Song> {
    val parts = plain(words).split(' ').filter { it.isNotEmpty() }
    if (parts.isEmpty()) return this
    return filter { song -> parts.all { it in song.words } }
}

/** Drops the differences people don't type: capitals, accents, Arabic vowels, and the kinds of alef, ya and ta. */
fun plain(text: String): String = buildString(text.length) {
    for (letter in java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD)) when (letter) {
        'أ', 'إ', 'آ', 'ٱ' -> append('ا')
        'ى' -> append('ي')
        'ة' -> append('ه')
        STRETCH -> Unit
        else -> if (letter.category != CharCategory.NON_SPACING_MARK) append(letter)
    }
}

/** Makes an Arabic word longer, and means nothing. */
private const val STRETCH = '\u0640'

/** Reads the songs on the phone, and again whenever they change. */
class PhoneSongs(private val context: Context, private val scope: CoroutineScope) {
    private val _music = MutableStateFlow<PhoneMusic>(if (isAllowed()) PhoneMusic.Loading else PhoneMusic.NotAllowed)
    val music: StateFlow<PhoneMusic> = _music.asStateFlow()

    private var reading: Job? = null
    private var watching = false

    /** What the person moved from the songs to the recordings, or the other way around. */
    private val moved = context.getSharedPreferences("recordings", Context.MODE_PRIVATE)

    fun isAllowed() = ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Call it when the app opens and after the person answered. */
    fun refresh() {
        if (!isAllowed()) {
            _music.value = PhoneMusic.NotAllowed
            return
        }
        if (_music.value == PhoneMusic.NotAllowed) _music.value = PhoneMusic.Loading
        if (!watching) {
            watching = true
            context.contentResolver.registerContentObserver(
                Media.EXTERNAL_CONTENT_URI, true,
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    // Copying an album over reports every file.
                    override fun onChange(selfChange: Boolean) = read(after = 1_000)
                },
            )
        }
        read()
    }

    /** Takes a song for a recording from now on, or a recording for a song. The file stays where it is. */
    fun move(track: Track) {
        // A playlist can still hold one as a song that has long been a recording.
        if (!track.isRecording && (music.value as? PhoneMusic.Ready)?.isRecording(track) == true) return
        val id = track.address.substringAfterLast('/')
        val ids = moved.getStringSet(MOVED, null).orEmpty()
        moved.edit { putStringSet(MOVED, if (id in ids) ids - id else ids + id) }
        read()
    }

    private fun read(after: Long = 0) {
        reading?.cancel()
        reading = scope.launch {
            delay(after)
            _music.value = withContext(Dispatchers.IO) {
                val (songs, recordings) = query().partition { it.recording == null }
                PhoneMusic.Ready(songs.sortedByName { it.title }, recordings.sortedByDescending { it.addedAt })
            }
        }
    }

    private fun query(): List<Song> {
        val columns = arrayOf(
            Media._ID, Media.TITLE, Media.ARTIST, Media.ALBUM, Media.ALBUM_ID, Media.DURATION, Media.DATE_ADDED, Media.DATE_MODIFIED, Media.DATA,
        )
        // Newer versions of Android tell some recordings apart by themselves.
        val wanted = "${Media.IS_MUSIC} != 0" + if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) " OR ${Media.IS_RECORDING} != 0" else ""
        val texts = Settings.applied(context).resources
        val times = SentTimes(ConfigurationCompat.getLocales(texts.configuration)[0] ?: Locale.getDefault())
        val movedIds = moved.getStringSet(MOVED, null).orEmpty()
        val found = mutableListOf<Song>()
        try {
            context.contentResolver.query(Media.EXTERNAL_CONTENT_URI, columns, wanted, null, null)?.use { row ->
                while (row.moveToNext()) {
                    val path = row.getString(8).orEmpty()
                    val name = path.substringAfterLast('/')
                    val song = Song(
                        id = row.getLong(0), title = row.getString(1).orEmpty(), artist = known(row.getString(2)), album = known(row.getString(3)),
                        albumId = row.getLong(4), seconds = (row.getLong(5) / 1000).toInt(), addedAt = row.getLong(6),
                    )
                    val folder = path.substringBeforeLast('/', "")
                    val place = recordingOf(folder, name, song.artist)
                    val recording = when {
                        song.id.toString() !in movedIds -> place
                        place == null -> recordingOf(folder, name, artist = null) ?: Recording.VOICE
                        else -> null
                    }
                    if (recording == null) {
                        found += song
                        continue
                    }
                    val sent = times.of(name, row.getLong(7), song.addedAt)
                    found += song.copy(
                        title = sent?.let(times::text) ?: song.title, artist = texts.getString(recording.text),
                        addedAt = sent?.seconds ?: song.addedAt, recording = recording,
                    )
                }
            }
        } catch (e: RuntimeException) {
            // Some phones' lists fail in their own ways, and the rest of the app works without.
            Log.w("PhoneSongs", "Could not read the songs", e)
        }
        return found
    }

    companion object {
        val PERMISSION: String =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

        /** Android calls a missing name this. */
        private fun known(name: String?) = name?.trim()?.takeUnless { it.isEmpty() || it == "<unknown>" }

        private const val MOVED = "moved"

        private val Recording.text: Int
            get() = when (this) {
                Recording.WHATSAPP -> R.string.recording_whatsapp
                Recording.CALL -> R.string.recording_call
                Recording.VOICE -> R.string.recording_voice
            }

        fun isSong(address: String) = address.startsWith(Media.EXTERNAL_CONTENT_URI.toString())
    }
}
