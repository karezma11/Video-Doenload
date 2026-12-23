package app.videohook

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.videohook.data.Settings
import app.videohook.engine.Links
import app.videohook.ui.HookTheme
import app.videohook.ui.ShareSheet

/** The small window that opens over the app a link is shared from. One tap downloads and closes it. */
@OptIn(ExperimentalMaterial3Api::class)
class ShareActivity : ComponentActivity() {
    private val app get() = application as HookApp
    private var closing by mutableStateOf(false)
    private val starter = DownloadStarter(this) { queued ->
        Toast.makeText(this, if (queued) R.string.share_queued else R.string.share_started, Toast.LENGTH_SHORT).show()
        closing = true
    }

    private val finder by lazy { Finder(lifecycleScope, look = app.streams::find, search = app.engine::search, list = app.engine::playlist) }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val url = Links.firstUrl(intent.getStringExtra(Intent.EXTRA_TEXT))
        if (url == null) {
            Toast.makeText(this, R.string.no_link_shared, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        // A whole playlist needs more room than this window has.
        if (Links.playlist(url) != null && Links.videoId(url) == null) {
            startActivity(MainActivity.showIntent(this, url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
            return
        }
        app.warmUp()
        finder.type(url)
        finder.go()

        setContent {
            HookTheme {
                val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                LaunchedEffect(closing) {
                    if (closing) {
                        try {
                            state.hide()
                        } finally {
                            finish()
                        }
                    }
                }
                ModalBottomSheet(onDismissRequest = ::finish, sheetState = state, containerColor = MaterialTheme.colorScheme.background) {
                    ShareSheet(
                        url = url,
                        find = finder.find.collectAsStateWithLifecycle().value,
                        usual = app.settings.choices.collectAsStateWithLifecycle().value.format,
                        onPick = { format ->
                            // The window stays touchable for a moment while it slides away.
                            if (!closing) {
                                starter.download(url, format, (finder.find.value as? Find.Found)?.info)
                            }
                        },
                        onPlay = {
                            val info = (finder.find.value as? Find.Found)?.info
                            startActivity(
                                MainActivity.playIntent(this@ShareActivity, url, info?.title, info?.picture)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                            finish()
                        },
                    )
                }
            }
        }
    }
}
