package app.videohook

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.compose.PlayerSurface
import app.videohook.data.DownloadItem
import app.videohook.data.SavedFile
import app.videohook.data.Settings
import app.videohook.data.Status
import app.videohook.engine.Cutter
import app.videohook.engine.Format
import app.videohook.engine.MediaSaver
import app.videohook.player.Track
import app.videohook.ui.CutActions
import app.videohook.ui.CutScreen
import app.videohook.ui.CutState
import app.videohook.ui.HookTheme
import app.videohook.ui.preciseText
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Cuts a part out of a saved video or song, to keep or to use as a ringtone. */
@OptIn(UnstableApi::class)
class CutActivity : ComponentActivity() {
    private val app get() = application as HookApp
    private lateinit var track: Track
    private lateinit var player: ExoPlayer
    private var state by mutableStateOf<CutState?>(null)

    /** A ringtone that is ready, until the person says whether calls should use it. */
    private var ringtone by mutableStateOf<String?>(null)
    private var saving: Job? = null
    private var afterPermission: (() -> Unit)? = null

    private val askToWrite = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) afterPermission?.invoke() else say(R.string.error_storage_permission)
        afterPermission = null
    }
    private val askForSettings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        ringtone?.let { if (android.provider.Settings.System.canWrite(this)) use(it) }
        ringtone = null
    }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        track = intent.getStringExtra(EXTRA_TRACK)?.let { Track.fromJson(JSONObject(it)) } ?: return finish()
        val first = savedInstanceState?.getLong(FROM) ?: 0
        val last = savedInstanceState?.getLong(TO) ?: 0
        ringtone = savedInstanceState?.getString(RINGTONE)
        state = CutState(track, fromMs = first, toMs = last, soundOnly = savedInstanceState?.getBoolean(EXTRA_SOUND) ?: intent.getBooleanExtra(EXTRA_SOUND, false))
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        player.setSeekParameters(SeekParameters.EXACT)
        player.addListener(Watcher())
        player.setMediaItem(MediaItem.fromUri(track.address), first)
        player.prepare()
        lifecycleScope.launch {
            while (true) {
                delay(50)
                follow()
            }
        }
        setContent {
            HookTheme {
                state?.let { CutScreen(it, actions) { modifier -> PlayerSurface(player, modifier.clipToBounds()) } }
                ringtone?.let { AskToUse(it) }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        state?.let {
            outState.putLong(FROM, it.fromMs)
            outState.putLong(TO, it.toMs)
            outState.putBoolean(EXTRA_SOUND, it.soundOnly)
        }
        outState.putString(RINGTONE, ringtone)
    }

    override fun onStop() {
        super.onStop()
        if (::player.isInitialized) player.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::player.isInitialized) player.release()
    }

    private val actions = CutActions(
        onBack = ::finish,
        onToggle = ::toggle,
        onRange = ::choose,
        onSoundOnly = { on -> change { it.copy(soundOnly = on) } },
        onSave = { whenAllowed { save(forCalls = false) } },
        onRingtone = { whenAllowed { save(forCalls = true) } },
        onStop = { saving?.cancel() },
    )

    private fun change(action: (CutState) -> CutState) {
        state = state?.let(action)
    }

    /** Plays the chosen part, and stops at its end. */
    private fun follow() {
        val shown = state ?: return
        val position = player.currentPosition
        if (player.isPlaying && shown.toMs > 0 && position >= shown.toMs) {
            player.pause()
            player.seekTo(shown.fromMs)
        }
        if (position != shown.positionMs) change { it.copy(positionMs = position) }
    }

    private fun toggle() {
        val shown = state ?: return
        if (player.playWhenReady) return player.pause()
        if (player.currentPosition !in shown.fromMs until shown.toMs - 100) player.seekTo(shown.fromMs)
        player.play()
    }

    private fun choose(from: Long, to: Long) {
        val shown = state ?: return
        val range = Range.of(from, to, shown.lengthMs, movesStart = from != shown.fromMs)
        change { it.copy(fromMs = range.fromMs, toMs = range.toMs) }
        // Shows where the clip begins or ends.
        if (range.fromMs != shown.fromMs) player.seekTo(range.fromMs) else if (range.toMs != shown.toMs && !player.playWhenReady) player.seekTo(range.toMs)
    }

    private inner class Watcher : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            val length = player.duration.coerceAtLeast(0)
            change { shown ->
                shown.copy(
                    playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED, lengthMs = length,
                    fromMs = shown.fromMs.coerceAtMost(length.takeIf { it > 0 } ?: Long.MAX_VALUE),
                    toMs = if (length <= 0 || shown.toMs in 1..length) shown.toMs else if (shown.soundOnly) length else minOf(length, FIRST_MS),
                )
            }
            if (player.playbackState == Player.STATE_ENDED) {
                player.pause()
                player.seekTo(state?.fromMs ?: 0)
            }
        }

        override fun onVideoSizeChanged(size: VideoSize) {
            if (size.width > 0 && size.height > 0) change { it.copy(shape = size.width * size.pixelWidthHeightRatio / size.height) }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.w(TAG, "Can't open ${track.address}", error)
            change { it.copy(broken = true) }
        }
    }

    /** Only Android 9 and older ask before saving. */
    private fun whenAllowed(action: () -> Unit) {
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.P || ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) {
            action()
        } else {
            afterPermission = action
            askToWrite.launch(permission)
        }
    }

    private fun save(forCalls: Boolean) {
        val shown = state ?: return
        if (saving?.isActive == true) return
        player.pause()
        change { it.copy(saving = 0f) }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        saving = lifecycleScope.launch {
            val folder = File(cacheDir, "cut/${UUID.randomUUID()}")
            try {
                val sound = forCalls || shown.soundOnly || shown.shape == null
                val name = if (shown.isWhole) track.title else "${track.title} ${preciseText(shown.fromMs)}-${preciseText(shown.toMs)}"
                val file = File(folder.apply { mkdirs() }, "${fileName(name)}.${if (sound) "m4a" else "mp4"}")
                Cutter(this@CutActivity).cut(track.address.toUri(), shown.fromMs, shown.toMs, sound, file) { done -> change { it.copy(saving = done) } }
                val place = app.settings.choices.value.place
                val saved = withContext(Dispatchers.IO) { MediaSaver(this@CutActivity, place).run { if (forCalls) saveRingtone(file) else save(file) } }
                if (forCalls) {
                    ringtone = saved.uri
                } else {
                    list(saved, name, shown, sound, file)
                    say(R.string.cut_saved)
                    finish()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Encoders and storage each have their own ways to fail.
                Log.w(TAG, "No clip", e)
                say(R.string.cut_failed)
            } finally {
                folder.deleteRecursively()
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                change { it.copy(saving = null) }
            }
        }
    }

    /** A clip of a download stands with the downloads. One of a song on the phone is found with the other songs. */
    private suspend fun list(saved: SavedFile, name: String, shown: CutState, sound: Boolean, file: File) {
        val page = app.store[track.id.substringBefore('/')]?.url ?: return app.songs.refresh()
        val item = DownloadItem(
            UUID.randomUUID().toString(), page, if (sound) Format.AUDIO_M4A else Format.VIDEO_BEST, Status.DONE, title = name,
            files = listOf(saved), addedAt = System.currentTimeMillis(), seconds = ((shown.toMs - shown.fromMs + 500) / 1000).toInt().coerceAtLeast(1),
        )
        withContext(Dispatchers.IO) {
            if (sound) {
                app.store[track.id.substringBefore('/')]?.let { app.thumbs.file(it.id) }?.takeIf(File::exists)?.let { app.thumbs.copy(it, item.id) }
            } else {
                app.thumbs.saveFrom(file, item.id)
            }
        }
        app.store.add(item)
    }

    @androidx.compose.runtime.Composable
    private fun AskToUse(address: String) {
        AlertDialog(
            onDismissRequest = { ringtone = null },
            text = { Text(stringResource(R.string.ringtone_ask), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = {
                    if (android.provider.Settings.System.canWrite(this)) {
                        ringtone = null
                        use(address)
                    } else {
                        askForSettings()
                    }
                }) { Text(stringResource(R.string.ringtone_set)) }
            },
            dismissButton = { TextButton(onClick = { ringtone = null }) { Text(stringResource(R.string.update_later)) } },
        )
    }

    private fun askForSettings() {
        say(R.string.ringtone_permission)
        try {
            askForSettings.launch(Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS, "package:$packageName".toUri()))
        } catch (_: ActivityNotFoundException) {
            ringtone = null
            say(R.string.ringtone_failed)
        }
    }

    private fun use(address: String) {
        try {
            RingtoneManager.setActualDefaultRingtoneUri(this, RingtoneManager.TYPE_RINGTONE, address.toUri())
            say(R.string.ringtone_done)
        } catch (e: Exception) {
            // Some phones have settings of their own for this.
            Log.w(TAG, "The ringtone stays", e)
            say(R.string.ringtone_failed)
        }
    }

    private fun say(text: Int) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    /** A clip that can be made: inside the file, and not too short to be one. */
    data class Range(val fromMs: Long, val toMs: Long) {
        companion object {
            const val SHORTEST_MS = 1_000L

            fun of(from: Long, to: Long, length: Long, movesStart: Boolean): Range {
                val shortest = minOf(SHORTEST_MS, length)
                return if (movesStart) {
                    val end = to.coerceIn(shortest, length)
                    Range(from.coerceIn(0, end - shortest), end)
                } else {
                    val start = from.coerceIn(0, length - shortest)
                    Range(start, to.coerceIn(start + shortest, length))
                }
            }
        }
    }

    companion object {
        private const val TAG = "CutActivity"
        private const val EXTRA_TRACK = "track"
        private const val EXTRA_SOUND = "sound"
        private const val FROM = "from"
        private const val TO = "to"
        private const val RINGTONE = "ringtone"

        /** What is chosen before the person chooses. A ringtone is rarely longer. */
        private const val FIRST_MS = 30_000L

        /** With [sound], all of what is heard is chosen first, without the picture. */
        fun intent(context: Context, track: Track, sound: Boolean = false): Intent =
            Intent(context, CutActivity::class.java).putExtra(EXTRA_TRACK, track.toJson().toString()).putExtra(EXTRA_SOUND, sound)

        /** Without what file systems don't take, and short enough for them. */
        fun fileName(name: String): String =
            name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]+"""), "_").trim(' ', '.', '_').let { if (it.length > 90) it.take(60) + it.takeLast(30) else it }.ifEmpty { "clip" }
    }
}
