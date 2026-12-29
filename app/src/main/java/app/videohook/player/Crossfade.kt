package app.videohook.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lets the end of a song and the beginning of the next sound together. The [player] goes on to the next song early,
 * and a second one, made by [another], plays what is left of the last. So the queue is still in one place.
 */
@OptIn(UnstableApi::class)
class Crossfade(
    private val player: ExoPlayer,
    private val volume: Volume,
    private val scope: CoroutineScope,
    private val another: () -> ExoPlayer,
    private val seconds: () -> Int,
    /** The next song began by itself, only not where the player would have done it. */
    private val onNext: () -> Unit,
) : Player.Listener {
    private var tail: ExoPlayer? = null
    private var running: Job? = null

    /** Whether the two sound together now. */
    private var together = false
    private var moving = false

    /** Called often while something plays. */
    fun tick() {
        if (running?.isActive == true) return
        val length = length() ?: return
        // Enough time to open the song once more, but not so much that it lies around.
        if (left() in length + LISTEN_MS + 1_000..length + LISTEN_MS + AHEAD_MS) running = scope.launch { run(length) }
    }

    fun stop() {
        running?.cancel()
        running = null
    }

    private fun left() = player.duration - player.currentPosition

    /** For how long the two songs sound together, or null when the next should wait for the end. */
    private fun length(): Long? {
        val length = seconds() * 1_000L
        val here = player.currentMediaItem?.let(Track::of)
        if (length == 0L || here == null || here.isRecording || !player.hasNextMediaItem()) return null
        if (player.repeatMode == Player.REPEAT_MODE_ONE || player.pauseAtEndOfMediaItems || player.isCurrentMediaItemLive) return null
        // Someone who watches wants to see the end, and short sounds would be nothing but transitions.
        if (player.duration < length * SHORTEST || player.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO)) return null
        return length.takeUnless { Track.of(player.getMediaItemAt(player.nextMediaItemIndex))?.isRecording == true }
    }

    private suspend fun run(length: Long) {
        val tail = another().also { tail = it }
        try {
            val speed = player.playbackParameters.speed
            tail.volume = 0f
            tail.playbackParameters = player.playbackParameters
            tail.trackSelectionParameters = tail.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build()
            tail.setMediaItem(player.currentMediaItem ?: return, player.duration - length - LISTEN_MS)
            tail.prepare()
            while (left() > length + LISTEN_MS) delay(STEP_MS)
            // Not there in time, as with a slow connection. The next song then simply comes at the end.
            if (tail.playbackState != Player.STATE_READY) return
            tail.play()
            // Nobody hears it yet. It catches up with the other, so that the change between them can't be heard either.
            delay(LISTEN_MS / 3)
            val behind = player.currentPosition - tail.currentPosition
            if (abs(behind) in 10..CATCH_UP_MS) {
                tail.setPlaybackSpeed(speed * (1 + behind / CATCH_UP_MS.toFloat()))
                delay((CATCH_UP_MS / speed).toLong())
                tail.setPlaybackSpeed(speed)
            }
            while (left() > length) delay(STEP_MS)
            if (length() == null) return
            val loud = player.volume
            together = true
            tail.volume = loud
            volume.fade = 0f
            moving = true
            player.seekToNextMediaItem()
            moving = false
            onNext()
            val from = tail.currentPosition
            while (tail.playbackState != Player.STATE_ENDED && tail.playbackState != Player.STATE_IDLE) {
                val share = ((tail.currentPosition - from) / length.toFloat()).coerceIn(0f, 1f)
                // Two different sounds stay equally loud together this way.
                tail.volume = loud * cos(share * PI / 2).toFloat()
                volume.fade = sin(share * PI / 2).toFloat()
                if (share == 1f) break
                delay(STEP_MS)
            }
        } finally {
            together = false
            moving = false
            volume.fade = 1f
            tail.release()
            this.tail = null
        }
    }

    override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
        // Someone went somewhere else, or the song was over before the two could meet.
        val elsewhere = reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_REMOVE || reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION
        if (elsewhere && !moving) stop()
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (together) tail?.playWhenReady = playWhenReady else if (!playWhenReady) stop()
    }

    companion object {
        /** What can be chosen, in seconds. */
        val CHOICES = listOf(0, 2, 4, 6, 8, 12)

        private const val LISTEN_MS = 1_500L
        private const val AHEAD_MS = 8_000L
        private const val CATCH_UP_MS = 400L
        private const val STEP_MS = 25L
        private const val SHORTEST = 4
    }
}
