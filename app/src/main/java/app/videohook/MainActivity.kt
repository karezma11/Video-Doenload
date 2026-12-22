package app.videohook

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.videohook.data.DownloadItem
import app.videohook.engine.Format
import app.videohook.engine.Links
import app.videohook.ui.HomeActions
import app.videohook.ui.HomeScreen
import app.videohook.ui.HookTheme

class MainActivity : ComponentActivity() {
    private val app get() = application as HookApp
    private val prefs by lazy { getSharedPreferences("choices", MODE_PRIVATE) }

    private var link by mutableStateOf("")
    private var format by mutableStateOf(Format.VIDEO_BEST)
    private var waiting: Pair<String, Format>? = null

    // The download starts whatever the answer is. Without permission, Android 9 and older
    // report a clear error, and newer versions only lose the notification.
    private val askPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        waiting?.let { (url, format) -> app.download(url, format) }
        waiting = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        format = Format.parse(prefs.getString(LAST_FORMAT, null))
        link = savedInstanceState?.getString(LINK).orEmpty()
        if (savedInstanceState == null) takeSharedLink(intent)
        app.warmUp()

        val actions = HomeActions(
            onLinkChange = { link = it },
            onFormatChange = {
                format = it
                prefs.edit { putString(LAST_FORMAT, it.name) }
            },
            onDownload = ::download,
            onCancel = app::cancel,
            onRetry = app::retry,
            onRemove = app.store::remove,
            onOpen = ::open,
            onShare = { launch(Files.shareIntent(it.files)) },
            onUpdateEngine = app::updateEngine,
        )
        setContent {
            HookTheme {
                val items by app.store.items.collectAsStateWithLifecycle()
                val engine by app.engine.status.collectAsStateWithLifecycle()
                HomeScreen(link = link, format = format, items = items, engine = engine, actions = actions)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        takeSharedLink(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(LINK, link)
    }

    private fun takeSharedLink(intent: Intent) {
        // Reopening from the recent apps list repeats the old intent.
        val repeated = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (intent.action != Intent.ACTION_SEND || repeated) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        val url = Links.firstUrl(text)
        if (url != null) link = url else Toast.makeText(this, R.string.no_link_shared, Toast.LENGTH_LONG).show()
    }

    private fun download(url: String) {
        link = ""
        val permission = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> Manifest.permission.POST_NOTIFICATIONS
            Build.VERSION.SDK_INT <= Build.VERSION_CODES.P -> Manifest.permission.WRITE_EXTERNAL_STORAGE
            else -> null
        }
        if (permission == null || ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) {
            app.download(url, format)
        } else {
            waiting = url to format
            askPermission.launch(permission)
        }
    }

    private fun open(item: DownloadItem) {
        item.files.firstOrNull()?.let { launch(Files.viewIntent(it)) }
    }

    private fun launch(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_app_to_open, Toast.LENGTH_LONG).show()
        }
    }

    private companion object {
        const val LAST_FORMAT = "format"
        const val LINK = "link"
    }
}
