package app.videohook.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore.Video.Media
import android.util.Log
import android.util.Size
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import app.videohook.player.Track
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A video that is on the phone. */
data class PhoneVideo(
    val id: Long,
    /** The name of its file without the ending. */
    val name: String,
    /** Where the file lies, such as "/storage/emulated/0/DCIM/Camera". */
    val folder: String = "",
    val seconds: Int = 0,
    val bytes: Long = 0,
    /** In seconds, as Android keeps it. */
    val addedAt: Long = 0,
    /** The shorter side of the picture, which is how people talk about it: 1080 for 1920×1080. 0 while unknown. */
    val lines: Int = 0,
) {
    val address: String get() = ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, id).toString()

    /** Its address also stands for its picture. See [PhoneVideos.picture]. */
    val track: Track get() = Track(
        id = address, address = address, stream = false, title = name, author = folder.substringAfterLast('/'), picture = address, seconds = seconds.takeIf { it > 0 },
    )

    val words: String by lazy { plain("$name ${folder.substringAfterLast('/')}") }
}

enum class VideoOrder { NEWEST, NAME, LONGEST, LARGEST }

/** What Android's list of videos has to offer. */
sealed interface PhoneGallery {
    /** The person hasn't allowed the app to look yet. */
    data object NotAllowed : PhoneGallery
    data object Loading : PhoneGallery

    /** The latest of the [videos] first. With [some], the person only chose a few that the app may see. */
    data class Ready(val videos: List<PhoneVideo>, val some: Boolean = false) : PhoneGallery
}

val PhoneGallery.videos: List<PhoneVideo> get() = (this as? PhoneGallery.Ready)?.videos.orEmpty()

/** For videos that come with the latest first, as [PhoneVideos] gives them. */
fun List<PhoneVideo>.ordered(order: VideoOrder): List<PhoneVideo> = when (order) {
    VideoOrder.NEWEST -> this
    VideoOrder.NAME -> sortedByName { it.name }
    VideoOrder.LONGEST -> sortedByDescending { it.seconds }
    VideoOrder.LARGEST -> sortedByDescending { it.bytes }
}

fun List<PhoneVideo>.matching(words: String): List<PhoneVideo> {
    val parts = plain(words).split(' ').filter { it.isNotEmpty() }
    return if (parts.isEmpty()) this else filter { video -> parts.all { it in video.words } }
}

data class VideoFolder(val path: String, val place: FolderName, val videos: List<PhoneVideo>)

fun List<PhoneVideo>.folders(): List<VideoFolder> = groupBy { it.folder }.map { (path, videos) -> VideoFolder(path, FolderName.of(path), videos) }.sortedByName { it.place.name }

/** Reads the videos on the phone, and again whenever they change. */
class PhoneVideos(private val context: Context, private val scope: CoroutineScope) {
    private val _gallery = MutableStateFlow(if (mayRead()) PhoneGallery.Loading else PhoneGallery.NotAllowed)
    val gallery: StateFlow<PhoneGallery> = _gallery.asStateFlow()

    private var reading: Job? = null
    private var watching = false

    private fun may(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Newer versions of Android let the person show an app only a few videos. */
    private fun maySome() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !may(PERMISSIONS.first()) && may(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

    private fun mayRead() = may(PERMISSIONS.first()) || maySome()

    /** Call it when the page opens and after the person answered. */
    fun refresh() {
        if (!mayRead()) {
            _gallery.value = PhoneGallery.NotAllowed
            return
        }
        if (_gallery.value == PhoneGallery.NotAllowed) _gallery.value = PhoneGallery.Loading
        if (!watching) {
            watching = true
            context.contentResolver.registerContentObserver(
                Media.EXTERNAL_CONTENT_URI, true,
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    // A new video is reported several times until it is complete.
                    override fun onChange(selfChange: Boolean) = read(after = 1_000)
                },
            )
        }
        read()
    }

    private fun read(after: Long = 0) {
        reading?.cancel()
        reading = scope.launch {
            delay(after)
            val some = maySome()
            _gallery.value = PhoneGallery.Ready(withContext(Dispatchers.IO) { query() }, some)
        }
    }

    private fun query(): List<PhoneVideo> {
        val columns = arrayOf(Media._ID, Media.DISPLAY_NAME, Media.DURATION, Media.SIZE, Media.DATE_ADDED, Media.DATA, Media.WIDTH, Media.HEIGHT)
        val found = mutableListOf<PhoneVideo>()
        try {
            context.contentResolver.query(Media.EXTERNAL_CONTENT_URI, columns, null, null, "${Media.DATE_ADDED} DESC, ${Media._ID} DESC")?.use { row ->
                while (row.moveToNext()) {
                    val path = row.getString(5).orEmpty()
                    found += PhoneVideo(
                        id = row.getLong(0), name = row.getString(1).orEmpty().ifEmpty { path.substringAfterLast('/') }.substringBeforeLast('.'),
                        folder = path.substringBeforeLast('/', ""), seconds = (row.getLong(2) / 1000).toInt(), bytes = row.getLong(3), addedAt = row.getLong(4),
                        lines = minOf(row.getInt(6), row.getInt(7)),
                    )
                }
            }
        } catch (e: RuntimeException) {
            // Some phones' lists fail in their own ways, and the rest of the app works without.
            Log.w("PhoneVideos", "Could not read the videos", e)
        }
        return found
    }

    companion object {
        /** The first is what the app needs. With the second, the person can also choose only a few. */
        val PERMISSIONS: Array<String> = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        fun isVideo(address: String) = address.startsWith(Media.EXTERNAL_CONTENT_URI.toString())

        /** A moment from the video at [address]. Android keeps them, so only the first time takes long. */
        @Throws(IOException::class)
        fun picture(context: Context, address: String, width: Int): Bitmap {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return context.contentResolver.loadThumbnail(address.toUri(), Size(width, width), null)
            val retriever = MediaMetadataRetriever()
            return try {
                retriever.setDataSource(context, address.toUri())
                val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, width, width)
                } else {
                    retriever.getFrameAtTime(1_000_000)
                }
                frame ?: throw IOException("No picture in $address")
            } catch (e: RuntimeException) {
                throw IOException(e)
            } finally {
                retriever.release()
            }
        }
    }
}
