package app.videohook.player

import android.util.Log
import androidx.media3.common.Player
import app.videohook.HookApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

/** Adds similar songs once the last one of the queue plays. */
class Endless(private val app: HookApp, private val player: Player, private val scope: CoroutineScope) : Player.Listener {
    private var search: Job? = null
    private var asked: String? = null

    init {
        scope.launch { app.settings.choices.distinctUntilChangedBy { it.endless }.collect { check() } }
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.containsAny(
                Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED, Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_REPEAT_MODE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
            )
        ) check()
    }

    private fun check() {
        val track = player.currentMediaItem?.let(Track::of)
        if (track == null || track.key != asked) {
            search?.cancel()
            asked = null
        }
        if (track == null || asked != null || !player.isPlaying || !isWanted(track)) return
        asked = track.key
        search = scope.launch {
            val known = (0 until player.mediaItemCount).mapNotNull { Track.of(player.getMediaItemAt(it))?.key }.toSet()
            val more = try {
                app.similar.to(track, known)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Endless", "Nothing to go on with", e)
                return@launch
            }
            if (more.isEmpty() || !isWanted(track)) return@launch
            val ended = player.playbackState == Player.STATE_ENDED
            player.addMediaItems(more.map { it.toPlayable() })
            // It took longer than the rest of the song.
            if (ended && player.playWhenReady) player.seekToNextMediaItem()
        }
    }

    /** Someone who plays songs from the phone on the way doesn't expect them to use mobile data. */
    private fun isWanted(track: Track) = app.settings.choices.value.endless && player.repeatMode == Player.REPEAT_MODE_OFF &&
        !player.hasNextMediaItem() && !player.isCurrentMediaItemLive && app.similar.has(track) && (track.stream || app.wifi.connected.value)
}
