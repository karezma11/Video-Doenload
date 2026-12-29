package app.videohook

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.videohook.data.Settings
import app.videohook.photo.BatchModel
import app.videohook.ui.BatchActions
import app.videohook.ui.BatchScreen
import app.videohook.ui.HookTheme

/** Edits many photos at once, which are chosen in the app or shared by another one. */
class PhotoBatchActivity : ComponentActivity() {
    private val app get() = application as HookApp
    private val model by viewModels<BatchModel>()
    private val permission = StoragePermission(this) { Toast.makeText(this, R.string.error_storage_permission, Toast.LENGTH_LONG).show() }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val photos = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty().take(MOST)
        if (photos.isEmpty()) return finish()
        model.open(photos)
        setContent {
            HookTheme {
                val state by model.state.collectAsStateWithLifecycle()
                val recipes by app.shots.recipes.collectAsStateWithLifecycle()
                val tables by app.shots.tables.collectAsStateWithLifecycle()
                BatchScreen(state, recipes, tables, remember { actions() })
            }
        }
    }

    private fun actions() = BatchActions(
        onBack = ::finish,
        onRemove = { photo ->
            model.remove(photo)
            if (model.state.value.photos.isEmpty()) finish()
        },
        onLook = model::wear, onSave = { output -> permission.whenAllowed { model.save(output) } }, onStop = model::stop,
        onShare = {
            model.state.value.saved?.ifEmpty { null }?.let { startActivity(Files.shareIntent(it)) }
            finish()
        },
        sample = model::sample,
    )

    companion object {
        /** More would take very long, and Android can't pass on any number of addresses. */
        const val MOST = 100

        fun begin(context: Context, photos: List<Uri>): Intent =
            Intent(context, PhotoBatchActivity::class.java).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(photos)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
