package app.videohook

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val url = Links.firstUrl(intent.getStringExtra(Intent.EXTRA_TEXT))
        if (url == null) {
            Toast.makeText(this, R.string.no_link_shared, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        app.warmUp()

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
                ModalBottomSheet(onDismissRequest = ::finish, sheetState = state, containerColor = MaterialTheme.colorScheme.surface) {
                    ShareSheet(
                        url = url,
                        last = app.lastFormat,
                        onPick = { format ->
                            // The window stays touchable for a moment while it slides away.
                            if (!closing) {
                                app.lastFormat = format
                                starter.download(url, format)
                            }
                        },
                        onOpenApp = {
                            startActivity(Intent(this@ShareActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            finish()
                        },
                    )
                }
            }
        }
    }
}
