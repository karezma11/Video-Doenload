package app.videohook

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import app.videohook.engine.Format

/**
 * Starts downloads from a screen, asking first for the permission this Android version needs.
 * Create it together with the activity. [onStarted] runs once the download is in the list,
 * and says whether it has to wait for others.
 */
class DownloadStarter(private val activity: ComponentActivity, private val onStarted: (queued: Boolean) -> Unit = {}) {
    private var waiting: Pair<String, Format>? = null

    // The download starts whatever the answer is. Without permission, Android 9 and older
    // report a clear error, and newer versions only lose the notification.
    private val askPermission = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        (waiting ?: restored())?.let { (url, format) -> start(url, format) }
        waiting = null
    }

    init {
        // Turning the phone while the question is open recreates the activity.
        activity.savedStateRegistry.registerSavedStateProvider(STATE) {
            bundleOf(URL to waiting?.first, FORMAT to waiting?.second?.name)
        }
    }

    fun download(url: String, format: Format) {
        val permission = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> Manifest.permission.POST_NOTIFICATIONS
            Build.VERSION.SDK_INT <= Build.VERSION_CODES.P -> Manifest.permission.WRITE_EXTERNAL_STORAGE
            else -> null
        }
        if (permission == null || ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED) {
            start(url, format)
        } else {
            waiting = url to format
            askPermission.launch(permission)
        }
    }

    private fun start(url: String, format: Format) {
        val app = activity.application as HookApp
        val queued = app.store.items.value.any { it.isActive }
        app.download(url, format)
        onStarted(queued)
    }

    private fun restored(): Pair<String, Format>? {
        val state = activity.savedStateRegistry.consumeRestoredStateForKey(STATE) ?: return null
        return state.getString(URL)?.let { it to Format.parse(state.getString(FORMAT)) }
    }

    private companion object {
        const val STATE = "waiting_download"
        const val URL = "url"
        const val FORMAT = "format"
    }
}
