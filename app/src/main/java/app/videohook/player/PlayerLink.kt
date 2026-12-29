package app.videohook.player

import android.content.ComponentName
import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.videohook.data.Stopped
import app.videohook.engine.Failure
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the screen shows about the player. */
data class NowPlaying(
    val track: Track,
    /** Where it is in the queue. */
    val index: Int = 0,
    val playing: Boolean = false,
    val waiting: Boolean = false,
    val positionMs: Long = 0,
    /** Null while unknown, and for live videos. */
    val durationMs: Long? = null,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val speed: Float = 1f,
    val shuffle: Boolean = false,
    val repeat: Repeat = Repeat.OFF,
    /** Width divided by height, or null when there is only sound. */
    val shape: Float? = null,
    val failure: PlayFailure? = null,
    /** Whether it is happening right now, so that it has no end. */
    val live: Boolean = false,
) {
    val id get() = track.id

    /** The page of a streamed video, or null for a saved file. */
    val page get() = track.address.takeIf { track.stream }
}

enum class Repeat(val mode: Int) {
    OFF(Player.REPEAT_MODE_OFF), ALL(Player.REPEAT_MODE_ALL), ONE(Player.REPEAT_MODE_ONE);

    /** The one that the button changes to. */
    fun next() = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(mode: Int) = entries.first { it.mode == mode }
    }
}

/** A [track] of the queue. [index] is its place without shuffling. */
data class Queued(val index: Int, val track: Track)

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

    // Goes up with every change of the queue or its order.
    private val changes = MutableStateFlow(0)

    /** What was and will be played, in the order it comes. Only made while someone looks at it. */
    val queue: Flow<List<Queued>> = changes.map {
        val player = _player.value ?: return@map emptyList()
        val timeline = player.currentTimeline
        val shuffle = player.shuffleModeEnabled
        // With thousands of songs this takes long enough to be seen.
        withContext(Dispatchers.Default) { readQueue(timeline, shuffle) }
    }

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
            changes.value++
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

    /** With [shuffle], the others follow in any order. Null leaves that as it was. */
    fun play(tracks: List<Track>, start: Int = 0, shuffle: Boolean? = null) = order { player ->
        shuffle?.let { player.shuffleModeEnabled = it }
        player.setMediaItems(tracks.map { it.toMediaItem() }, start, C.TIME_UNSET)
        player.prepare()
        player.play()
    }

    /** Plays [track] alone from this moment on, or goes there when it is playing already. */
    fun play(track: Track, positionMs: Long) = order { player ->
        if (player.currentMediaItem?.mediaId == track.id) player.seekTo(positionMs) else player.setMediaItem(track.toMediaItem(), positionMs)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
    }

    /** Goes on with a queue from before, exactly where it was. */
    fun open(stopped: Stopped) = order { player ->
        // The order while shuffling is only known to the service, which makes a new one.
        player.shuffleModeEnabled = stopped.shuffle
        player.repeatMode = stopped.repeat.mode
        player.setMediaItems(stopped.tracks.map { it.toMediaItem() }, stopped.index, stopped.positionMs)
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

    /** More exact than [now], which only follows twice a second. */
    fun position(): Long = _player.value?.currentPosition ?: 0

    fun seekTo(positionMs: Long) = order { it.seekTo(positionMs) }
    fun back() = order { it.seekBack() }
    fun forward() = order { it.seekForward() }
    fun previous() = order { it.seekToPrevious() }
    fun next() = order { player ->
        player.seekToNextMediaItem()
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
    }

    fun speed(value: Float) = order { it.setPlaybackSpeed(value) }
    fun shuffle(on: Boolean) = order { it.shuffleModeEnabled = on }
    fun repeat(value: Repeat) = order { it.repeatMode = value.mode }

    /** Plays [tracks] after the current one, or right away when there is none. */
    fun playNext(tracks: List<Track>) = add(tracks) { it.currentMediaItemIndex + 1 }

    /** Plays [tracks] after all others, or right away when there are none. */
    fun playLast(tracks: List<Track>) = add(tracks) { it.mediaItemCount }

    private fun add(tracks: List<Track>, place: (Player) -> Int) = order { player ->
        if (player.mediaItemCount == 0) {
            player.setMediaItems(tracks.map { it.toMediaItem() })
            player.prepare()
            player.play()
        } else {
            player.addMediaItems(place(player), tracks.map { it.toMediaItem() })
        }
    }

    fun jump(index: Int) = order { player ->
        if (index >= player.mediaItemCount) return@order
        player.seekToDefaultPosition(index)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
    }

    fun remove(index: Int) = order { if (index < it.mediaItemCount) it.removeMediaItem(index) }
    fun move(from: Int, to: Int) = order { if (maxOf(from, to) < it.mediaItemCount) it.moveMediaItem(from, to) }

    fun stop() = order { player ->
        player.stop()
        player.clearMediaItems()
    }

    /** Takes saved files that are about to be deleted out of the queue. */
    fun forget(downloadId: String) = forget { it.mediaId.substringBefore('/') == downloadId }

    /** The same for files on the phone. */
    fun forget(addresses: Set<String>) = forget { it.requestMetadata.mediaUri?.toString() in addresses }

    private fun forget(which: (MediaItem) -> Boolean) = order { player ->
        for (index in player.mediaItemCount - 1 downTo 0) if (which(player.getMediaItemAt(index))) player.removeMediaItem(index)
    }

    private fun order(action: (Player) -> Unit) {
        val player = _player.value
        if (player != null) action(player) else waitingOrder = action
    }

    /** Someone who only listens doesn't need the picture of a stream, which is most of the data. */
    private fun showPicture(player: Player, show: Boolean) {
        val hide = !show && Track.isStreamed(player.currentMediaItem)
        val wanted = player.trackSelectionParameters
        if ((C.TRACK_TYPE_VIDEO in wanted.disabledTrackTypes) != hide) {
            player.trackSelectionParameters = wanted.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, hide).build()
        }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) changes.value++
            refresh()
        }
    }

    private fun readQueue(timeline: Timeline, shuffle: Boolean): List<Queued> {
        val window = Timeline.Window()
        return buildList {
            var index = timeline.getFirstWindowIndex(shuffle)
            while (index != C.INDEX_UNSET && size < timeline.windowCount) {
                Track.of(timeline.getWindow(index, window).mediaItem)?.let { add(Queued(index, it)) }
                index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, shuffle)
            }
        }
    }

    private fun refresh() {
        val player = _player.value ?: return
        val track = player.currentMediaItem?.let(Track::of)
        if (track == null) {
            _now.value = null
            return
        }
        val size = player.videoSize
        val error = player.playerError
        _now.value = NowPlaying(
            track = track,
            index = player.currentMediaItemIndex,
            playing = player.playWhenReady && error == null && player.playbackState != Player.STATE_ENDED,
            waiting = player.playbackState == Player.STATE_BUFFERING && error == null,
            positionMs = player.currentPosition.coerceAtLeast(0),
            // Before it is opened, only the list knows how long it is.
            durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 && !player.isCurrentMediaItemLive }
                ?: track.seconds?.takeIf { player.playbackState == Player.STATE_IDLE }?.let { it * 1000L },
            hasPrevious = player.hasPreviousMediaItem(),
            hasNext = player.hasNextMediaItem(),
            speed = player.playbackParameters.speed,
            shuffle = player.shuffleModeEnabled,
            repeat = Repeat.of(player.repeatMode),
            shape = if (size.width > 0 && size.height > 0) size.width * size.pixelWidthHeightRatio / size.height else null,
            failure = error?.let(::failure),
            live = player.isCurrentMediaItemLive,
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
