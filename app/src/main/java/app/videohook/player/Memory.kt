package app.videohook.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import app.videohook.HookApp
import app.videohook.Notice
import app.videohook.data.Stopped
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Keeps what the person would miss once the app is closed: the queue and the place in it, where
 * long videos were stopped, and what was listened to.
 */
@OptIn(UnstableApi::class)
class Memory(private val app: HookApp, private val player: ExoPlayer, private val scope: CoroutineScope) : Player.Listener {
    private val stopped = CompletableDeferred<Stopped?>()

    // Before that, an empty player only means that nothing was read yet.
    private var ready = false
    private var saving: Job? = null
    private var ticks = 0

    // The player has already moved on when it says where the last song was left.
    private var lengthMs = 0L
    private var hasPicture = false

    // How long the current song was really heard.
    private var heardMs = 0L
    private var counted = false

    /** Puts the last queue back, without starting it. */
    suspend fun restore() {
        val last = withContext(Dispatchers.IO) { app.lastQueue.read() }
        stopped.complete(last)
        // The person may already have chosen something else.
        if (last != null && player.mediaItemCount == 0) {
            player.setMediaItems(last.tracks.map { it.toPlayable() }, last.index, last.positionMs)
            player.repeatMode = last.repeat.mode
            if (last.order.isNotEmpty()) player.shuffleOrder = MixedOrder(last.order)
            player.shuffleModeEnabled = last.shuffle
        }
        ready = true
        if (player.mediaItemCount > 0 && last == null) keepQueue()
    }

    /** For a button on the headphones, which can start the app. */
    suspend fun last(): Stopped? = stopped.await()

    /** Something else is about to be played. What was there can be found again in the list of queues. */
    fun beforeNew(items: List<MediaItem>) {
        val index = player.currentMediaItemIndex
        val tracks = queue(player.currentTimeline)
        if (tracks.any { it.isPrivate }) return
        if (tracks.size != player.mediaItemCount || index !in tracks.indices || tracks.map { it.id } == items.map { it.mediaId }) return
        val shuffle = player.shuffleModeEnabled
        app.queues.keep(
            Stopped(tracks, index, player.currentPosition, shuffle, Repeat.of(player.repeatMode), if (shuffle) order(player.currentTimeline) else emptyList()),
        )
    }

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        // Looking at a page also tells its real title.
        if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED || Track.page(player.currentMediaItem) != null) keepQueue()
    }

    override fun onShuffleModeEnabledChanged(on: Boolean) = keepQueue()
    override fun onRepeatModeChanged(mode: Int) = keepPlace()

    override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
        heardMs = 0
        counted = false
        lengthMs = 0
        keepPlace()
        val track = item?.let(Track::of) ?: return
        val spot = app.spots[track.key] ?: return
        if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT && player.currentPosition < 1_000) {
            player.seekTo(spot)
            app.tell(Notice.Continued(spot))
        }
    }

    override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
        // On to another song. The one before may not be finished.
        if (old.mediaItemIndex != new.mediaItemIndex) old.mediaItem?.let(Track::of)?.let { if (lengthMs > 0) app.spots.stopped(it, old.positionMs, lengthMs, hasPicture) }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (!isPlaying) keepNow()
    }

    /** Called every [everyMs] while something plays. */
    fun tick(everyMs: Long) {
        val track = player.currentMediaItem?.let(Track::of) ?: return
        look()
        heardMs += everyMs
        if (!counted && !track.isRecording && !track.isPrivate && heardMs >= minOf(ENOUGH_MS, player.duration.takeIf { it > 0 }?.div(2) ?: ENOUGH_MS)) {
            counted = true
            app.counts.count(track)
        }
        if (++ticks % KEEP_EVERY == 0) keepNow()
    }

    fun keepNow() {
        val track = player.currentMediaItem?.let(Track::of) ?: return
        look()
        if (lengthMs > 0) app.spots.stopped(track, player.currentPosition, lengthMs, hasPicture)
        keepPlace()
    }

    private fun look() {
        lengthMs = if (player.isCurrentMediaItemLive) 0 else player.duration.coerceAtLeast(0)
        hasPicture = player.currentTracks.containsType(C.TRACK_TYPE_VIDEO)
    }

    private fun keepPlace() {
        if (!ready) return
        val track = player.currentMediaItem?.let(Track::of)?.takeUnless { it.isPrivate } ?: return
        app.lastQueue.keepPlace(track, player.currentMediaItemIndex, player.currentPosition, player.shuffleModeEnabled, Repeat.of(player.repeatMode))
    }

    /** Several changes often come together. */
    private fun keepQueue() {
        if (!ready) return
        saving?.cancel()
        saving = scope.launch {
            delay(500)
            val timeline = player.currentTimeline
            if (player.currentMediaItem?.let(Track::of)?.isPrivate == true) return@launch
            val shuffle = player.shuffleModeEnabled
            app.lastQueue.keep { queue(timeline) to if (shuffle) order(timeline) else emptyList() }
            keepPlace()
        }
    }

    companion object {
        private const val ENOUGH_MS = 30_000L
        private const val KEEP_EVERY = 20

        private fun queue(timeline: Timeline): List<Track> {
            val window = Timeline.Window()
            return (0 until timeline.windowCount).mapNotNull { Track.of(timeline.getWindow(it, window).mediaItem) }
        }

        /** The places in [timeline] as they come while shuffling. */
        fun order(timeline: Timeline): List<Int> = buildList {
            var index = timeline.getFirstWindowIndex(true)
            while (index != C.INDEX_UNSET && size < timeline.windowCount) {
                add(index)
                index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true)
            }
        }
    }
}
