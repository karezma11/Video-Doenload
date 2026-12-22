package app.videohook.player

import android.content.ComponentName
import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.videohook.engine.Failure
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the screen shows about the player. */
data class NowPlaying(
    val id: String,
    val title: String,
    val author: String,
    val picture: String? = null,
    /** The page of a streamed video, or null for a saved file. */
    val page: String? = null,
    val playing: Boolean = false,
    val waiting: Boolean = false,
    val positionMs: Long = 0,
    /** Null while unknown, and for live videos. */
    val durationMs: Long? = null,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val speed: Float = 1f,
    /** Width divided by height, or null when there is only sound. */
    val shape: Float? = null,
    val failure: PlayFailure? = null,
)

/** Either the site's reason, or null when the file itself can't be played. */
data class PlayFailure(val site: Failure?)

/** Connects a visible screen to [PlaybackService]. The service keeps playing after [disconnect]. */
@OptIn(UnstableApi::class)
class PlayerLink(private val context: Context, private val scope: CoroutineScope) {
    private val _now = MutableStateFlow<NowPlaying?>(null)
    val now: StateFlow<NowPlaying?> = _now.asStateFlow()

    private val _player = MutableStateFlow<Player?>(null)

    /** For drawing the video. */
    val player: StateFlow<Player?> = _player.asStateFlow()

    private var connecting: ListenableFuture<MediaController>? = null
    private var clock: Job? = null
    private var waitingOrder: ((Player) -> Unit)? = null

    fun connect() {
        if (connecting != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        connecting = future
        future.addListener({
            if (connecting !== future) return@addListener
            val controller = try {
                future.get()
            } catch (_: ExecutionException) {
                return@addListener
            } catch (_: CancellationException) {
                return@addListener
            }
            controller.addListener(listener)
            _player.value = controller
            showPicture(controller, true)
            waitingOrder?.invoke(controller)
            waitingOrder = null
            refresh()
            clock = scope.launch {
                while (true) {
                    delay(500)
                    if (controller.isPlaying) refresh()
                }
            }
        }, context.mainExecutor())
    }

    fun disconnect() {
        clock?.cancel()
        (_player.value as? MediaController)?.let { controller ->
            showPicture(controller, false)
            controller.removeListener(listener)
        }
        _player.value = null
        connecting?.let(MediaController::releaseFuture)
        connecting = null
    }

    fun play(tracks: List<Track>, start: Int = 0) = order { player ->
        player.setMediaItems(tracks.map { it.toMediaItem() }, start, C.TIME_UNSET)
        player.prepare()
        player.play()
    }

    fun toggle() = order { player ->
        when {
            player.playWhenReady && player.playerError == null && player.playbackState != Player.STATE_ENDED -> player.pause()
            else -> {
                if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
            }
        }
    }

    fun seekTo(positionMs: Long) = order { it.seekTo(positionMs) }
    fun back() = order { it.seekBack() }
    fun forward() = order { it.seekForward() }
    fun previous() = order { it.seekToPrevious() }
    fun next() = order { player ->
        player.seekToNextMediaItem()
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
    }

    fun speed(value: Float) = order { it.setPlaybackSpeed(value) }

    fun stop() = order { player ->
        player.stop()
        player.clearMediaItems()
    }

    /** Takes saved files that are about to be deleted out of the queue. */
    fun forget(downloadId: String) = order { player ->
        for (index in player.mediaItemCount - 1 downTo 0) {
            if (player.getMediaItemAt(index).mediaId.substringBefore('/') == downloadId) player.removeMediaItem(index)
        }
    }

    private fun order(action: (Player) -> Unit) {
        val player = _player.value
        if (player != null) action(player) else waitingOrder = action
    }

    /** Someone who only listens doesn't need the picture of a stream, which is most of the data. */
    private fun showPicture(player: Player, show: Boolean) {
        val hide = !show && Track.page(player.currentMediaItem) != null
        val wanted = player.trackSelectionParameters
        if ((C.TRACK_TYPE_VIDEO in wanted.disabledTrackTypes) != hide) {
            player.trackSelectionParameters = wanted.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, hide).build()
        }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()
    }

    private fun refresh() {
        val player = _player.value ?: return
        val item = player.currentMediaItem
        if (item == null) {
            _now.value = null
            return
        }
        val size = player.videoSize
        val error = player.playerError
        _now.value = NowPlaying(
            id = item.mediaId,
            title = item.mediaMetadata.title?.toString().orEmpty(),
            author = item.mediaMetadata.artist?.toString().orEmpty(),
            picture = item.mediaMetadata.artworkUri?.toString(),
            page = Track.page(item),
            playing = player.playWhenReady && error == null && player.playbackState != Player.STATE_ENDED,
            waiting = player.playbackState == Player.STATE_BUFFERING && error == null,
            positionMs = player.currentPosition.coerceAtLeast(0),
            durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 && !player.isCurrentMediaItemLive },
            hasPrevious = player.hasPreviousMediaItem(),
            hasNext = player.hasNextMediaItem(),
            speed = player.playbackParameters.speed,
            shape = if (size.width > 0 && size.height > 0) size.width * size.pixelWidthHeightRatio / size.height else null,
            failure = error?.let(::failure),
        )
    }

    private fun failure(error: PlaybackException): PlayFailure {
        val named = Failure.entries.firstOrNull { it.name == error.cause?.message }
        return PlayFailure(
            named ?: when (error.errorCode) {
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                -> Failure.NETWORK

                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> Failure.BLOCKED
                else -> null
            },
        )
    }

    private fun Context.mainExecutor() = androidx.core.content.ContextCompat.getMainExecutor(this)
}
