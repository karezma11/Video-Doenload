package app.videohook.tv

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.DeviceInfo
import androidx.media3.common.C
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ForwardingTimeline
import app.videohook.player.Track
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Stands in for the phone's own [player] while a TV plays. That one still keeps the queue, with
 * everything that can be done to it, but stays silent.
 */
@OptIn(UnstableApi::class)
class TvPlayer(
    private val player: ExoPlayer, private val tv: Television, scope: CoroutineScope,
    /** Something was played to its end. */
    private val onEnded: () -> Unit,
) : ForwardingSimpleBasePlayer(player) {
    private var want = player.playWhenReady && player.playbackState != STATE_ENDED
    private var state = tv.state.value
    private var stateAt = SystemClock.elapsedRealtime()

    /** Until the TV began, what it does isn't what somebody wants. */
    private var settling = true
    private val jobs = mutableListOf<Job>()

    private val changes = object : Player.Listener {
        override fun onMediaItemTransition(item: MediaItem?, reason: Int) = load()
    }

    init {
        // Keeps the queue and its place, but no picture and no connection.
        val position = player.currentPosition
        player.pause()
        player.stop()
        player.addListener(changes)
        jobs += scope.launch { tv.state.collect(::hear) }
        jobs += scope.launch {
            while (true) {
                delay(ASK_MS)
                if (state.state == CastState.Playing.PLAYING) tv.askAgain()
            }
        }
        load(position)
    }

    private fun load(position: Long = player.currentPosition) {
        settling = true
        val track = player.currentMediaItem?.let(Track::of) ?: return invalidateState()
        tv.play(track, position.coerceAtLeast(0), ready = { want })
        invalidateState()
    }

    /** Starts it anew at the same place, since a TV takes new subtitles in no other way. */
    fun again() = load(position())

    private fun hear(new: CastState) {
        val ended = new.state == CastState.Playing.ENDED && state.state != CastState.Playing.ENDED
        state = new
        stateAt = SystemClock.elapsedRealtime()
        val playing = new.state == CastState.Playing.PLAYING
        if (playing || new.state == CastState.Playing.PAUSED) {
            if (!settling) {
                // Somebody can also use the remote control of the TV.
                want = playing
            } else {
                settling = false
                if (want != playing) if (want) tv.resume() else tv.pause()
            }
        }
        if (ended) next()
        invalidateState()
    }

    private fun next() {
        val last = player.pauseAtEndOfMediaItems
        onEnded()
        when {
            last -> want = false
            player.repeatMode == REPEAT_MODE_ONE -> load(0)
            player.hasNextMediaItem() -> player.seekToNextMediaItem()
            else -> want = false
        }
    }

    private fun position() = state.positionMs + if (state.state == CastState.Playing.PLAYING) SystemClock.elapsedRealtime() - stateAt else 0

    /** Where the phone can go on. */
    fun leave() {
        jobs.forEach { it.cancel() }
        player.removeListener(changes)
        if (player.mediaItemCount == 0) return
        // What ended there would only end once more.
        player.seekTo(if (state.state == CastState.Playing.ENDED) 0 else state.durationMs?.let { position().coerceAtMost(it) } ?: position())
        player.prepare()
    }

    override fun getState(): State {
        val local = super.getState()
        val empty = local.timeline.isEmpty
        val failed = state.state == CastState.Playing.FAILED
        val volume = state.volume
        val commands = local.availableCommands.buildUpon()
            .addAll(
                COMMAND_PLAY_PAUSE, COMMAND_PREPARE, COMMAND_STOP, COMMAND_GET_DEVICE_VOLUME, COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS, COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS,
            )
            .addIf(COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, !empty).addIf(COMMAND_SEEK_BACK, !empty).addIf(COMMAND_SEEK_FORWARD, !empty)
            .remove(COMMAND_SET_SPEED_AND_PITCH)
        val now = position()
        return local.buildUpon()
            .setAvailableCommands(commands.build())
            .setPlayWhenReady(want, if (settling) PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST else PLAY_WHEN_READY_CHANGE_REASON_REMOTE)
            .setPlaybackSuppressionReason(PLAYBACK_SUPPRESSION_REASON_NONE)
            .setPlaybackState(
                when {
                    empty || failed -> STATE_IDLE
                    state.state == CastState.Playing.ENDED -> STATE_ENDED
                    state.state == CastState.Playing.PLAYING || state.state == CastState.Playing.PAUSED -> STATE_READY
                    else -> STATE_BUFFERING
                },
            )
            .setPlayerError(if (failed && !empty) PlaybackException("The TV can't play it", null, PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED) else null)
            .setPlaybackParameters(PlaybackParameters.DEFAULT)
            .setPlaylist(Lasting(local.timeline, local.currentMediaItemIndex, state.durationMs), local.currentTracks, local.currentMetadata)
            .setContentPositionMs(if (state.state == CastState.Playing.PLAYING) PositionSupplier.getExtrapolating(now, 1f) else PositionSupplier.getConstant(now))
            .setContentBufferedPositionMs(PositionSupplier.getConstant(now))
            .setTotalBufferedDurationMs(PositionSupplier.getConstant(0))
            .setDeviceInfo(DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_REMOTE).setMaxVolume(STEPS).build())
            .setDeviceVolume(((volume ?: 0f) * STEPS).roundToInt())
            .build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> = done {
        want = playWhenReady
        when {
            !want -> tv.pause()
            state.state == CastState.Playing.ENDED || state.state == CastState.Playing.FAILED -> load(0)
            else -> tv.resume()
        }
    }

    // Nothing has to be made ready here. The TV does that by itself.
    override fun handlePrepare(): ListenableFuture<*> = done { if (state.state == CastState.Playing.FAILED) load() }

    override fun handleStop(): ListenableFuture<*> = done {
        want = false
        tv.pause()
    }

    override fun handleRelease(): ListenableFuture<*> = done { tv.leave() }
    override fun handleSetVideoOutput(videoOutput: Any): ListenableFuture<*> = done { }
    override fun handleClearVideoOutput(videoOutput: Any?): ListenableFuture<*> = done { }
    override fun handleSetPlaybackParameters(playbackParameters: PlaybackParameters): ListenableFuture<*> = done { }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> = done {
        val before = player.currentMediaItemIndex
        when (seekCommand) {
            // The own player knows what comes next while the order is mixed.
            COMMAND_SEEK_TO_NEXT, COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> player.seekToNextMediaItem()
            COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> player.seekToPreviousMediaItem()
            COMMAND_SEEK_TO_PREVIOUS -> if (position() > player.maxSeekToPreviousPosition || !player.hasPreviousMediaItem()) seek(0) else player.seekToPreviousMediaItem()
            else -> if (mediaItemIndex == before || mediaItemIndex == C.INDEX_UNSET) seek(positionMs.coerceAtLeast(0)) else player.seekTo(mediaItemIndex, positionMs)
        }
    }

    private fun seek(positionMs: Long) = if (state.state == CastState.Playing.ENDED) load(positionMs) else tv.seek(positionMs)

    override fun handleSetDeviceVolume(deviceVolume: Int, flags: Int): ListenableFuture<*> = done { tv.volume(deviceVolume / STEPS.toFloat()) }
    override fun handleIncreaseDeviceVolume(flags: Int): ListenableFuture<*> = done { tv.volume((state.volume ?: 0.5f) + 1f / STEPS) }
    override fun handleDecreaseDeviceVolume(flags: Int): ListenableFuture<*> = done { tv.volume((state.volume ?: 0.5f) - 1f / STEPS) }

    private fun done(action: () -> Unit): ListenableFuture<*> {
        action()
        return Futures.immediateVoidFuture()
    }

    /** Knows from the TV how long the current one is, since nothing here looked into it. */
    private class Lasting(timeline: Timeline, private val current: Int, private val durationMs: Long?) : ForwardingTimeline(timeline) {
        override fun getWindow(index: Int, window: Window, projectionUs: Long): Window = super.getWindow(index, window, projectionUs).also {
            if (index != current) return@also
            it.isPlaceholder = false
            it.isSeekable = durationMs != null
            it.durationUs = durationMs?.times(1000) ?: C.TIME_UNSET
        }

        override fun getPeriod(index: Int, period: Period, setIds: Boolean): Period = super.getPeriod(index, period, setIds).also {
            if (it.windowIndex == current) it.durationUs = durationMs?.times(1000) ?: C.TIME_UNSET
        }
    }

    private companion object {
        const val STEPS = 20
        const val ASK_MS = 10_000L
    }
}
