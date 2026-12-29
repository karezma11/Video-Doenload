package app.videohook.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.ExoTimeoutException
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import app.videohook.HookApp
import app.videohook.MainActivity
import app.videohook.R
import app.videohook.data.PhoneSongs
import app.videohook.data.Settings
import app.videohook.data.SongCovers
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import java.util.concurrent.Callable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** What the service plays, or would play next. */
data class OnAir(val track: Track, val playing: Boolean)

/** Owns the player, so that it keeps going with the screen off or another app in front. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val app get() = application as HookApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaSession? = null
    private var effects: SoundEffects? = null
    private lateinit var memory: Memory

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onCreate() {
        super.onCreate()
        val sound = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        val player = ExoPlayer.Builder(this, SourceFactory(this, app.streams))
            // Stops for calls and for other apps that play, and when the headphones come out.
            .setAudioAttributes(sound, true)
            .setHandleAudioBecomingNoisy(true)
            // Keeps the processor and the network awake, but only while something plays.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(SEEK_MS)
            .setSeekForwardIncrementMs(SEEK_MS)
            .build()
        // Chosen here, so that the effects know it before anything plays.
        val sounds = Util.generateAudioSessionId(this)
        player.setAudioSessionId(sounds)
        val effects = SoundEffects(sounds).also { effects = it }
        player.shuffleOrder = MixedOrder()
        memory = Memory(app, player, scope)
        val skipper = Skipper(app, player, scope)
        player.addListener(Recovery(player))
        player.addListener(Follower(player))
        player.addListener(memory)
        player.addListener(skipper)
        player.addListener(Endless(app, player, scope))
        player.addListener(Clock { everyMs ->
            memory.tick(everyMs)
            skipper.tick()
        })
        session = MediaSession.Builder(this, player).setCallback(Requests()).setBitmapLoader(CacheBitmapLoader(Covers())).setSessionActivity(openPlayer()).build()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_hook) },
        )
        app.player = player
        scope.launch { memory.restore() }
        scope.launch { app.sound.collect(effects::apply) }
        scope.launch { sleep(player) }
        scope.launch { app.playlists.all.collect { showButtons() } }
    }

    private suspend fun sleep(player: ExoPlayer) = app.sleep.plan.collectLatest { plan ->
        player.pauseAtEndOfMediaItems = plan == SleepPlan.EndOfSong
        if (plan is SleepPlan.At) app.sleep.run(plan, volume = { player.volume = it }, stop = player::pause)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        memory.keepNow()
        scope.cancel()
        effects?.release()
        session?.run {
            player.release()
            release()
        }
        session = null
        app.player = null
        app.onAir.value = app.onAir.value?.copy(playing = false)
        super.onDestroy()
    }

    private fun openPlayer() = PendingIntent.getActivity(
        this, 1, MainActivity.playerIntent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** The heart and the shuffle button of the notification, next to the ones that every player has. */
    private fun showButtons() {
        val session = session ?: return
        val player = session.player
        val track = player.currentMediaItem?.let(Track::of)
        val favorite = track != null && app.playlists.isFavorite(track)
        val texts = Settings.applied(app)
        fun button(icon: Int, name: Int, command: SessionCommand, slot: Int) = CommandButton.Builder(icon)
            .setDisplayName(texts.getString(name)).setSessionCommand(command).setSlots(slot, CommandButton.SLOT_OVERFLOW).build()
        session.setMediaButtonPreferences(
            listOf(
                button(
                    if (favorite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED,
                    if (favorite) R.string.favorite_remove else R.string.favorite_add, FAVORITE, CommandButton.SLOT_BACK_SECONDARY,
                ),
                button(
                    if (player.shuffleModeEnabled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF,
                    R.string.shuffle, SHUFFLE, CommandButton.SLOT_FORWARD_SECONDARY,
                ),
            ),
        )
    }

    private inner class Requests : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
            MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                .setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon().add(FAVORITE).add(SHUFFLE).build())
                .build()

        override fun onCustomCommand(
            session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand) {
                FAVORITE -> session.player.currentMediaItem?.let(Track::of)?.let(app.playlists::toggleFavorite)
                SHUFFLE -> session.player.run { shuffleModeEnabled = !shuffleModeEnabled }
                else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        /** Items arrive without their address, which waits in the request. See [Track.toMediaItem]. */
        override fun onAddMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(mediaItems.map(Track::playable).toMutableList())

        /** Someone pressed play on the headphones or the widget, and nothing was open yet. */
        override fun onPlaybackResumption(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val result = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
            scope.launch {
                val last = memory.last()
                if (last == null) {
                    result.setException(UnsupportedOperationException("Nothing was played before"))
                } else {
                    result.set(MediaSession.MediaItemsWithStartPosition(last.tracks.map { it.toPlayable() }, last.index, last.positionMs))
                }
            }
            return result
        }
    }

    /** Calls [tick] over and over while something plays, and never else. */
    private inner class Clock(private val tick: (everyMs: Long) -> Unit) : Player.Listener {
        private var running: Job? = null

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            running?.cancel()
            running = if (isPlaying) {
                scope.launch {
                    while (true) {
                        delay(TICK_MS)
                        tick(TICK_MS)
                    }
                }
            } else {
                null
            }
        }
    }

    /** Remembers what was played, and starts shuffling from the song that is on. */
    private inner class Follower(private val player: ExoPlayer) : Player.Listener {
        override fun onShuffleModeEnabledChanged(on: Boolean) {
            if (on) player.shuffleOrder = player.shuffleOrder.cloneAndSet(player.mediaItemCount, player.currentMediaItemIndex)
        }

        override fun onEvents(player: Player, events: Player.Events) {
            if (player.isPlaying && events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                player.currentMediaItem?.let(Track::of)?.takeUnless { it.isRecording }?.let(app.history::played)
            }
            if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_TIMELINE_CHANGED)) showButtons()
            val track = player.currentMediaItem?.let(Track::of)
            app.onAir.value = track?.let { OnAir(it, playing = player.playWhenReady && player.playbackState in listOf(Player.STATE_BUFFERING, Player.STATE_READY)) }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) app.sleep.cancel()
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_ENDED && app.sleep.plan.value == SleepPlan.EndOfSong) app.sleep.cancel()
        }
    }

    /** For the picture in the notification. The address of a song on the phone also stands for its cover. */
    private inner class Covers(private val others: BitmapLoader = DataSourceBitmapLoader.Builder(this).build()) : BitmapLoader by others {
        override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
            if (!PhoneSongs.isSong(uri.toString())) return others.loadBitmap(uri)
            return DataSourceBitmapLoader.DEFAULT_EXECUTOR_SERVICE.get().submit(Callable { SongCovers.load(this@PlaybackService, uri.toString(), COVER_PIXELS) })
        }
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
        const val COVER_PIXELS = 512
        const val SEEK_MS = 10_000L
        const val RETRY_AGAIN_MS = 60_000L
        const val TICK_MS = 500L
        val FAVORITE = SessionCommand("app.videohook.FAVORITE", Bundle.EMPTY)
        val SHUFFLE = SessionCommand("app.videohook.SHUFFLE", Bundle.EMPTY)
    }
}
