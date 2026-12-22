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

/**
 * Starts downloads from a screen, asking first for the permission this Android version needs.
 * Create it together with the activity. [onStarted] runs once the download is in the list,
 * and says whether it has to wait for others.
 */
class DownloadStarter(private val activity: ComponentActivity, private val onStarted: (queued: Boolean) -> Unit = {}) {
    private var waiting: Order? = null

    private class Order(val url: String, val format: Format, val title: String?, val seconds: Int?)

    // The download starts whatever the answer is. Without permission, Android 9 and older
    // report a clear error, and newer versions only lose the notification.
    private val askPermission = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        (waiting ?: restored())?.let(::start)
        waiting = null
    }

    init {
        // Turning the phone while the question is open recreates the activity.
        activity.savedStateRegistry.registerSavedStateProvider(STATE) {
            bundleOf(
                URL to waiting?.url, FORMAT to waiting?.format?.name,
                TITLE to waiting?.title, SECONDS to (waiting?.seconds ?: 0),
            )
        }
    }

    /** [about] is what the preview found, when there was one. */
    fun download(url: String, format: Format, about: MediaInfo? = null) {
        val order = Order(url, format, about?.title, about?.seconds)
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
        val queued = app.store.items.value.any { it.isActive }
        app.download(order.url, order.format, order.title, order.seconds)
        onStarted(queued)
    }

    private fun restored(): Order? {
        val state = activity.savedStateRegistry.consumeRestoredStateForKey(STATE) ?: return null
        return state.getString(URL)?.let { url ->
            Order(url, Format.parse(state.getString(FORMAT)), state.getString(TITLE), state.getInt(SECONDS).takeIf { it > 0 })
        }
    }

    private companion object {
        const val STATE = "waiting_download"
        const val URL = "url"
        const val FORMAT = "format"
        const val TITLE = "title"
        const val SECONDS = "seconds"
    }
}
