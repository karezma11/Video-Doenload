package app.videohook.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore.Images.Media
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A photo that is on the phone. */
data class PhonePhoto(
    val id: Long,
    /** Where the file lies, such as "/storage/emulated/0/DCIM/Camera". */
    val folder: String = "",
    /** When it was taken, or arrived where nobody knows that. In seconds. */
    val takenAt: Long = 0,
) {
    val address: String get() = ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, id).toString()
}

/** What Android's list of photos has to offer. */
sealed interface PhotoGallery {
    /** The person hasn't allowed the app to look yet. */
    data object NotAllowed : PhotoGallery
    data object Loading : PhotoGallery

    /** The latest of the [photos] first. With [some], the person only chose a few that the app may see. */
    data class Ready(val photos: List<PhonePhoto>, val some: Boolean = false) : PhotoGallery
}

/** Reads the photos on the phone, and again whenever they change. */
class PhonePhotos(private val context: Context, private val scope: CoroutineScope) {
    private val _gallery = MutableStateFlow(if (mayRead()) PhotoGallery.Loading else PhotoGallery.NotAllowed)
    val gallery: StateFlow<PhotoGallery> = _gallery.asStateFlow()
    private var reading: Job? = null
    private var watching = false

    private fun may(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Newer versions of Android let the person show an app only a few photos. */
    private fun maySome() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !may(PERMISSIONS.first()) && may(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

    private fun mayRead() = may(PERMISSIONS.first()) || maySome()

    /** Call it when the page opens and after the person answered. */
    fun refresh() {
        if (!mayRead()) {
            _gallery.value = PhotoGallery.NotAllowed
            return
        }
        if (_gallery.value == PhotoGallery.NotAllowed) _gallery.value = PhotoGallery.Loading
        if (!watching) {
            watching = true
            context.contentResolver.registerContentObserver(
                Media.EXTERNAL_CONTENT_URI, true,
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    // A new photo is reported several times until it is complete.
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
            _gallery.value = PhotoGallery.Ready(withContext(Dispatchers.IO) { query() }, some)
        }
    }

    private fun query(): List<PhonePhoto> {
        val found = mutableListOf<PhonePhoto>()
        try {
            context.contentResolver.query(Media.EXTERNAL_CONTENT_URI, arrayOf(Media._ID, Media.DATA, Media.DATE_TAKEN, Media.DATE_ADDED), null, null, null)?.use { row ->
                while (row.moveToNext()) {
                    val taken = row.getLong(2).let { if (it > 0) it / 1_000 else row.getLong(3) }
                    found += PhonePhoto(row.getLong(0), row.getString(1).orEmpty().substringBeforeLast('/', ""), taken)
                }
            }
        } catch (e: RuntimeException) {
            // Some phones' lists fail in their own ways, and the rest of the app works without.
            Log.w("PhonePhotos", "Could not read the photos", e)
        }
        return found.sortedWith(compareByDescending<PhonePhoto> { it.takenAt }.thenByDescending { it.id })
    }

    companion object {
        /** The first is what the app needs. With the second, the person can also choose only a few. */
        val PERMISSIONS: Array<String> = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        fun isPhoto(address: String) = address.startsWith(Media.EXTERNAL_CONTENT_URI.toString())
    }
}
