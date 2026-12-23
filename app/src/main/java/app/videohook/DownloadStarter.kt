package app.videohook

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import app.videohook.engine.Format
import app.videohook.engine.MediaInfo

/** A video to download, with what is already known about it. */
data class Wanted(val url: String, val title: String? = null, val seconds: Int? = null)

/**
 * Starts downloads from a screen, asking first for the permission this Android version needs.
 * Create it together with the activity. [onStarted] runs once the download is in the list,
 * and says whether it has to wait for others.
 */
class DownloadStarter(private val activity: ComponentActivity, private val onStarted: (queued: Boolean) -> Unit = {}) {
    private var waiting: Order? = null

    private class Order(val wanted: List<Wanted>, val format: Format)

    // The download starts whatever the answer is. Without permission, Android 9 and older
    // report a clear error, and newer versions only lose the notification.
    private val askPermission = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        (waiting ?: restored())?.let(::start)
        waiting = null
    }

    init {
        // Turning the phone while the question is open recreates the activity.
        activity.savedStateRegistry.registerSavedStateProvider(STATE) {
            val wanted = waiting?.wanted.orEmpty()
            bundleOf(
                URLS to wanted.map { it.url }.toTypedArray(), FORMAT to waiting?.format?.name,
                TITLES to wanted.map { it.title }.toTypedArray(), SECONDS to wanted.map { it.seconds ?: 0 }.toIntArray(),
            )
        }
    }

    /** [about] is what the preview found, when there was one. */
    fun download(url: String, format: Format, about: MediaInfo? = null) = download(listOf(Wanted(url, about?.title, about?.seconds)), format)

    fun download(wanted: List<Wanted>, format: Format) {
        val order = Order(wanted, format)
        val permission = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> Manifest.permission.POST_NOTIFICATIONS
            Build.VERSION.SDK_INT <= Build.VERSION_CODES.P -> Manifest.permission.WRITE_EXTERNAL_STORAGE
            else -> null
        }
        if (permission == null || ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED) {
            start(order)
        } else {
            waiting = order
            askPermission.launch(permission)
        }
    }

    private fun start(order: Order) {
        val app = activity.application as HookApp
        val queued = app.store.items.value.count { it.isActive } >= app.settings.choices.value.atOnce
        app.download(order.wanted, order.format)
        onStarted(queued)
    }

    private fun restored(): Order? {
        val state = activity.savedStateRegistry.consumeRestoredStateForKey(STATE) ?: return null
        val urls = state.getStringArray(URLS)?.takeIf { it.isNotEmpty() } ?: return null
        val titles = state.getStringArray(TITLES)
        val seconds = state.getIntArray(SECONDS)
        return Order(urls.mapIndexed { i, url -> Wanted(url, titles?.getOrNull(i), seconds?.getOrNull(i)?.takeIf { it > 0 }) }, Format.parse(state.getString(FORMAT)))
    }

    private companion object {
        const val STATE = "waiting_download"
        const val URLS = "urls"
        const val FORMAT = "format"
        const val TITLES = "titles"
        const val SECONDS = "seconds"
    }
}
