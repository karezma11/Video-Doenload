package app.videohook

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.videohook.data.DownloadItem
import app.videohook.engine.Format
import app.videohook.ui.HomeActions
import app.videohook.ui.HomeScreen
import app.videohook.ui.HookTheme

class MainActivity : ComponentActivity() {
    private val app get() = application as HookApp
    private val starter = DownloadStarter(this)

    private var link by mutableStateOf("")
    private var format by mutableStateOf(Format.VIDEO_BEST)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        link = savedInstanceState?.getString(LINK).orEmpty()
        app.warmUp()

        val actions = HomeActions(
            onLinkChange = { link = it },
            onFormatChange = {
                format = it
                app.lastFormat = it
            },
            onDownload = { url ->
                link = ""
                starter.download(url, format)
            },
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

    override fun onStart() {
        super.onStart()
        // The small share window may have changed it in the meantime.
        format = app.lastFormat
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(LINK, link)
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
        const val LINK = "link"
    }
}
