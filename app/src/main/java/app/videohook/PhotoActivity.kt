package app.videohook

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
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
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.videohook.data.Settings
import app.videohook.photo.PhotoModel
import app.videohook.ui.HookTheme
import app.videohook.ui.KitSheet
import app.videohook.ui.PhotoActions
import app.videohook.ui.PhotoScreen
import app.videohook.ui.StickerSheet

/** Edits a photo from the phone, or one that another app shares. The photo itself never changes. */
class PhotoActivity : ComponentActivity() {
    private val app get() = application as HookApp
    private val model by viewModels<PhotoModel>()
    private var stickers by mutableStateOf(false)
    private val permission = StoragePermission(this) { Toast.makeText(this, R.string.error_storage_permission, Toast.LENGTH_LONG).show() }
    private val chooseBackdrop = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(model::putBehind) }
    private val choosePicture = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(model::addPicture) }
    private val chooseTable = registerForActivityResult(ActivityResultContracts.OpenDocument()) { file -> file?.let { model.bring(it, nameOf(it)) } }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val shared = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: intent.data
        model.open(savedInstanceState?.getString(EXTRA_SHOT) ?: intent.getStringExtra(EXTRA_SHOT), shared)
        setContent { HookTheme { Content() } }
    }

    @Composable
    private fun Content() {
        val state by model.state.collectAsStateWithLifecycle()
        val recipes by app.shots.recipes.collectAsStateWithLifecycle()
        val tables by app.shots.tables.collectAsStateWithLifecycle()
        val states by app.kit.states.collectAsStateWithLifecycle()
        val gone by model.gone.collectAsStateWithLifecycle()
        LaunchedEffect(gone) {
            if (!gone) return@LaunchedEffect
            Toast.makeText(this@PhotoActivity, R.string.photo_gone, Toast.LENGTH_LONG).show()
            finish()
        }
        LaunchedEffect(Unit) { model.notices.collect { Toast.makeText(this@PhotoActivity, it, Toast.LENGTH_LONG).show() } }
        PhotoScreen(state, recipes, tables, remember { actions() })
        val need = state?.need.orEmpty()
        if (need.isNotEmpty()) KitSheet(need, states, onFetch = model::fetch, onStop = app.kit::stop, onDismiss = model::dropNeed)
        if (stickers) StickerSheet(onPick = { stickers = false; model.addSticker(it) }, onClose = { stickers = false })
    }

    private fun actions() = PhotoActions(
        onBack = ::finish, onUndo = model::undo, onRedo = model::redo, onSave = { output -> permission.whenAllowed { model.save(output) } },
        onShare = {
            model.state.value?.saved?.let { startActivity(Files.shareIntent(listOf(it))) }
            model.savedSeen()
        },
        onSong = {
            model.state.value?.saved?.let { startActivity(EditorActivity.sing(this, it.uri.toUri())) }
            model.savedSeen()
        },
        onDone = model::savedSeen, onStop = model::stopWorking, onTool = model::use, onChange = model::change, onSettle = model::settle, onStroke = model::stroke, onTap = model::tap,
        onArea = { area ->
            val index = model.state.value?.part
            model.change("area $index") { shot -> shot.copy(touches = shot.touches.mapIndexed { at, touch -> if (at == index) touch.copy(area = area) else touch }) }
        },
        onPart = model::part, onAddPart = model::addPart, onAddPeople = model::addPeople, onWords = model::words, onAddWords = model::addWords, onSticker = model::sticker,
        onAddSticker = { stickers = true }, onAddPicture = { choosePicture.launch(PickVisualMediaRequest(ImageOnly)) }, onErasing = model::erasing, onLetters = model::findLetters,
        onPickAll = model::pickAll, onErase = model::erase, onClearChosen = model::clearChosen, onAim = model::aim, onPeople = { model.findPeople() },
        onBackdropPicture = { chooseBackdrop.launch(PickVisualMediaRequest(ImageOnly)) }, onFaces = model::findFaces, onEnlarge = model::enlarge, onImprove = model::improve, onRevive = model::revive,
        onKeep = { name ->
            model.keepRecipe(name)
            Toast.makeText(this, R.string.filters_kept, Toast.LENGTH_LONG).show()
        },
        onBring = { chooseTable.launch(arrayOf("*/*")) }, onForgetRecipe = app.shots::forget, onForgetTable = app.shots::forget, sample = model::sample,
    )

    private fun nameOf(file: Uri): String {
        val name = try {
            contentResolver.query(file, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (_: RuntimeException) {
            // Other apps answer in their own ways.
            null
        }
        return name?.substringBeforeLast('.')?.ifBlank { null } ?: getString(R.string.page_photos)
    }

    override fun onStop() {
        super.onStop()
        if (isFinishing) model.leave() else model.keep()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        model.id?.let { outState.putString(EXTRA_SHOT, it) }
    }

    companion object {
        private const val EXTRA_SHOT = "shot"

        /** Edits the photo at [address]. */
        fun begin(context: Context, address: Uri): Intent = Intent(context, PhotoActivity::class.java).setData(address).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        /** Goes on with a photo that was edited before. */
        fun open(context: Context, id: String): Intent = Intent(context, PhotoActivity::class.java).putExtra(EXTRA_SHOT, id)
    }
}

/** Older versions of Android want to be asked before something is saved where other apps find it. */
class StoragePermission(private val activity: ComponentActivity, private val onRefused: () -> Unit) {
    private var after: (() -> Unit)? = null
    private val ask = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) after?.invoke() else onRefused()
        after = null
    }

    fun whenAllowed(work: () -> Unit) {
        val permission = android.Manifest.permission.WRITE_EXTERNAL_STORAGE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q || activity.checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED) return work()
        after = work
        ask.launch(permission)
    }
}
