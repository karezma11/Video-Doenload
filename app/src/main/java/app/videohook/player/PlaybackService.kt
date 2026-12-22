package app.videohook.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.ExoTimeoutException
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.videohook.HookApp
import app.videohook.MainActivity
import app.videohook.R
import app.videohook.data.Settings
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/** Owns the player, so that it keeps going with the screen off or another app in front. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val app get() = application as HookApp
    private var session: MediaSession? = null

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onCreate() {
        super.onCreate()
        val sound = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
        val player = ExoPlayer.Builder(this, SourceFactory(this, app.streams))
            // Stops for calls and for other apps that play, and when the headphones come out.
            .setAudioAttributes(sound, true)
            .setHandleAudioBecomingNoisy(true)
            // Keeps the processor and the network awake, but only while something plays.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(SEEK_MS)
            .setSeekForwardIncrementMs(SEEK_MS)
            .build()
        player.addListener(Recovery(player))
        session = MediaSession.Builder(this, player).setCallback(Addresses).setSessionActivity(openPlayer()).build()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_hook) },
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private fun openPlayer() = PendingIntent.getActivity(
        this, 1, MainActivity.playerIntent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Items arrive without their address, which waits in the request. See [Track.toMediaItem]. */
    private object Addresses : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
            mediaItems.map { it.buildUpon().setUri(it.requestMetadata.mediaUri).build() }.toMutableList(),
        )
    }

    /**
     * Addresses of streams expire, slow phones upset the player, and one broken video shouldn't end
     * the music of someone who isn't looking.
     */
    private inner class Recovery(private val player: Player) : Player.Listener {
        private var lastRetry = -RETRY_AGAIN_MS
        private var cameByItself = false

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            cameByItself = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.w(TAG, "Playback failed: ${error.errorCodeName}", error)
            val now = SystemClock.elapsedRealtime()
            val cause = error.cause
            when {
                // The phone took too long to let go of the picture when the screen went off. The sound is fine.
                cause is ExoTimeoutException && cause.timeoutOperation == ExoTimeoutException.TIMEOUT_OPERATION_DETACH_SURFACE ->
                    player.prepare()

                cause !is StreamException && now - lastRetry >= RETRY_AGAIN_MS -> {
                    lastRetry = now
                    Track.page(player.currentMediaItem)?.let(app.streams::forget)
                    player.prepare()
                }

                cameByItself && player.hasNextMediaItem() -> {
                    player.seekToNextMediaItem()
                    player.prepare()
                    cameByItself = true
                }
            }
        }
    }

    private companion object {
        const val TAG = "PlaybackService"
        const val SEEK_MS = 10_000L
        const val RETRY_AGAIN_MS = 60_000L
    }
}
