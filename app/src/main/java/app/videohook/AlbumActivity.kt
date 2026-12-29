package app.videohook

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.videohook.album.AlbumModel
import app.videohook.album.Way
import app.videohook.data.Settings
import app.videohook.ui.AlbumActions
import app.videohook.ui.AlbumScreen
import app.videohook.ui.HookTheme
import app.videohook.ui.StickerSheet

/** Makes an album or a collage out of photos, and shows it. */
class AlbumActivity : ComponentActivity() {
    private val model by viewModels<AlbumModel>()
    private var stickers by mutableStateOf(false)

    /** Whether photos that are chosen get pages of their own. */
    private var asPages = false
    private val permission = StoragePermission(this) { Toast.makeText(this, R.string.error_storage_permission, Toast.LENGTH_LONG).show() }
    private val choosePhotos = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MOST)) { model.add(it, asPages) }
    private val chooseOther = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { photo -> model.add(listOf(photo), asPages = false) } }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        asPages = savedInstanceState?.getBoolean(AS_PAGES) == true
        val photos = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        if (!model.open(savedInstanceState?.getString(EXTRA_ALBUM) ?: intent.getStringExtra(EXTRA_ALBUM), photos, intent.getBooleanExtra(EXTRA_COLLAGE, false))) return finish()
        setContent { HookTheme { Content() } }
    }

    @Composable
    private fun Content() {
        val state by model.state.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) {
            model.notices.collect {
                Toast.makeText(this@AlbumActivity, it, Toast.LENGTH_LONG).show()
                // Without any photo there is nothing to do here.
                if (model.state.value.run { album == null && prints.isEmpty() && !bringing }) finish()
            }
        }
        LaunchedEffect(Unit) { model.videos.collect { startActivity(EditorActivity.open(this@AlbumActivity, it, withSong = true)) } }
        AlbumScreen(state, remember { actions() })
        if (stickers) StickerSheet(onPick = { stickers = false; model.addSticker(it) }, onClose = { stickers = false })
    }

    private fun actions() = AlbumActions(
        onBack = ::finish, onMake = model::make, onUndo = model::undo, onRedo = model::redo, onRead = model::read, onTurn = model::turnTo, onChoose = model::choose, onMove = model::move,
        onSettle = { model.settle() }, onChange = model::change,
        onAdd = { pages ->
            asPages = pages
            choosePhotos.launch(PickVisualMediaRequest(ImageOnly))
        },
        onReplace = { chooseOther.launch(PickVisualMediaRequest(ImageOnly)) }, onSwap = { model.swap() }, onRemove = model::remove, onSticker = { stickers = true }, onRemoveSticker = model::removeSticker,
        onSave = { way -> if (way == Way.PRINT || way == Way.VIDEO) model.make(way, this) else permission.whenAllowed { model.make(way, this) } }, onStop = model::stop,
        onShare = {
            model.state.value.saved?.let { startActivity(Files.shareIntent(it)) }
            model.savedSeen()
        },
        onDone = { model.savedSeen() }, draw = model::draw, cover = model::cover, slots = model::slots, blurred = model::blurred,
    )

    override fun onStop() {
        super.onStop()
        if (isFinishing) model.leave() else model.keep()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(EXTRA_ALBUM, model.id)
        outState.putBoolean(AS_PAGES, asPages)
    }

    companion object {
        private const val EXTRA_ALBUM = "album"
        private const val EXTRA_COLLAGE = "collage"
        private const val AS_PAGES = "as pages"

        /** Android's own chooser gives no more than this at once. More can be added later. */
        const val MOST = 100

        fun begin(context: Context, photos: List<Uri>, isCollage: Boolean = false): Intent =
            Intent(context, AlbumActivity::class.java).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(photos)).putExtra(EXTRA_COLLAGE, isCollage).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        fun open(context: Context, album: String): Intent = Intent(context, AlbumActivity::class.java).putExtra(EXTRA_ALBUM, album)
    }
}
