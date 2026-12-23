package app.videohook.player

import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import app.videohook.HookApp
import app.videohook.Notice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Jumps over the ads inside videos from YouTube. */
class Skipper(private val app: HookApp, private val player: Player, private val scope: CoroutineScope) : Player.Listener {
    private var search: Job? = null
    private var asked: String? = null
    private var parts = emptyList<Part>()

    override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
        // Each part is only skipped once, so that going back into it on purpose works.
        parts = emptyList()
        asked = null
        search?.cancel()
    }

    /** Called often while something plays. */
    fun tick() {
        if (!app.settings.choices.value.skipAds) return
        val track = player.currentMediaItem?.let(Track::of) ?: return
        if (asked != track.key) look(track)
        val position = player.currentPosition
        val part = parts.firstOrNull { position in it.fromMs until it.toMs - LEAST_MS } ?: return
        parts = parts - part
        // One that lasts until the end is the end.
        val length = player.duration
        player.seekTo(if (length > 0) minOf(part.toMs, length - 1) else part.toMs)
        app.tell(Notice.Skipped)
    }

    private fun look(track: Track) {
        asked = track.key
        val video = app.similar.videoId(track) ?: return
        search = scope.launch {
            try {
                parts = app.sponsors.of(video)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Skipper", "Nothing known about the ads", e)
            }
        }
    }

    private companion object {
        /** Jumping over less is worse than hearing it. */
        const val LEAST_MS = 800L
    }
}
