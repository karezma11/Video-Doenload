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
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.ExoTimeoutException
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import app.videohook.HookApp
import app.videohook.MainActivity
import app.videohook.R
import app.videohook.data.PhoneSongs
import app.videohook.data.PhoneVideos
import app.videohook.data.Settings
import app.videohook.data.SongCovers
import app.videohook.tv.Tv
import app.videohook.tv.TvPlayer
import com.google.common.collect.ImmutableList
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** What the service plays, or would play next. */
data class OnAir(val track: Track, val playing: Boolean)

/** Owns the player, so that it keeps going with the screen off or another app in front. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {
    private val app get() = application as HookApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaLibrarySession? = null
    private val shelves by lazy { Shelves(app) }
    private var effects: SoundEffects? = null
    private lateinit var memory: Memory
    private var onTv: TvPlayer? = null

    /** By how many decibels a quiet song has to be louder than it is. */
    private val raise = MutableStateFlow(0f)

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Settings.applied(base))

    override fun onCreate() {
        super.onCreate()
        val sound = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        // Chosen here, so that the effects know it before anything plays.
        val sounds = Util.generateAudioSessionId(this)
        val player = ExoPlayer.Builder(this, SourceFactory(this, app.streams, app.lan))
            // Stops for calls and for other apps that play, and when the headphones come out.
            .setAudioAttributes(sound, true)
            .setHandleAudioBecomingNoisy(true)
            // Keeps the processor and the network awake, but only while something plays.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(SEEK_MS)
            .setSeekForwardIncrementMs(SEEK_MS)
            .build()
        player.setAudioSessionId(sounds)
        val effects = SoundEffects(sounds).also { effects = it }
        player.shuffleOrder = MixedOrder()
        memory = Memory(app, player, scope)
        val skipper = Skipper(app, player, scope)
        val volume = Volume { player.volume = it }
        val crossfade = Crossfade(
            player, volume, scope,
            another = { ExoPlayer.Builder(this, SourceFactory(this, app.streams, app.lan)).setAudioAttributes(sound, false).build().apply { setAudioSessionId(sounds) } },
            seconds = { app.settings.choices.value.crossfade },
            onNext = app.sleep::songEnded,
        )
        player.addListener(Recovery(player))
        player.addListener(Follower(player))
        player.addListener(Diary())
        player.addListener(memory)
        player.addListener(skipper)
        player.addListener(Endless(app, player, scope))
        player.addListener(crossfade)
        player.addListener(Speeds(player))
        val desk = FilmDesk(player, app.film)
        player.addListener(desk)
        player.addListener(Clock { everyMs ->
            memory.tick(everyMs)
            desk.tick()
            skipper.tick()
            crossfade.tick()
        })
        session = MediaLibrarySession.Builder(this, player, Requests()).setBitmapLoader(CacheBitmapLoader(Covers())).setSessionActivity(openPlayer()).build()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_hook) },
        )
        app.player = player
        app.desk = desk
        scope.launch { memory.restore() }
        scope.launch {
            var before = app.subtitles.state.value
            app.subtitles.state.collect { now ->
                if (now.track?.key == before.track?.key && (now.cues != before.cues || now.delayMs != before.delayMs)) onTv?.again()
                before = now
            }
        }
        scope.launch { app.television.view.map { it.on }.distinctUntilChanged().collect { show(it, player) } }
        scope.launch { app.sound.collect(effects::apply) }
        scope.launch { sleep(player, volume) }
        scope.launch { evenOut(player, volume) }
        scope.launch { combine(raise, app.louder) { even, own -> even + SoundEffects.decibels(own) }.collect(effects::boost) }
        scope.launch { app.settings.choices.collect { skipSilence(player) } }
        scope.launch { app.playlists.all.collect { showButtons() } }
    }

    private suspend fun sleep(player: ExoPlayer, volume: Volume) = app.sleep.plan.collectLatest { plan ->
        val last = plan == SleepPlan.Songs(1)
        player.pauseAtEndOfMediaItems = last
        when {
            plan is SleepPlan.At -> app.sleep.run(plan, volume = { volume.sleep = it }, stop = { session?.player?.pause() })
            last -> app.sleep.fadeWith(left = { player.duration.takeIf { it > 0 }?.minus(player.currentPosition) }, volume = { volume.sleep = it })
        }
    }

    /** Lets a TV play instead of the phone, or the phone again. That then waits, since nobody wants it to be loud all of a sudden. */
    private fun show(tv: Tv?, player: ExoPlayer) {
        val session = session ?: return
        val before = onTv
        if (tv == null && before == null) return
        before?.leave()
        onTv = tv?.let { TvPlayer(player, app.television, scope, onEnded = app.sleep::songEnded) }?.also { it.addListener(Diary()) }
        session.player = onTv ?: player
        app.onAir.value = app.onAir.value?.copy(playing = session.player.isPlaying)
    }

    /** Turns loud songs down and quiet ones up, and already listens to the next one. */
    private suspend fun evenOut(player: ExoPlayer, volume: Volume) =
        combine(app.settings.choices.map { it.evenLoudness }.distinctUntilChanged(), app.onAir.map { it?.track }.distinctUntilChangedBy { it?.key }) { on, track -> track.takeIf { on } }
            .collectLatest { track ->
                val change = Loudness.change(track?.let { app.loudness.of(it) })
                volume.even = Loudness.factor(change.coerceAtMost(0f))
                raise.value = change.coerceAtLeast(0f)
                if (track != null && player.hasNextMediaItem()) Track.of(player.getMediaItemAt(player.nextMediaItemIndex))?.let { app.loudness.of(it) }
            }

    /** The picture of a video would jump. */
    private fun skipSilence(player: ExoPlayer) {
        player.skipSilenceEnabled = app.settings.choices.value.skipSilence && !player.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onDestroy() {
        memory.keepNow()
        scope.cancel()
        effects?.release()
        app.television.leave()
        onTv?.leave()
        onTv = null
        session?.release()
        session = null
        app.player?.release()
        app.player = null
        app.desk = null
        app.film.value = Film()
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
        val heart = button(
            if (favorite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED,
            if (favorite) R.string.favorite_remove else R.string.favorite_add, FAVORITE, CommandButton.SLOT_BACK_SECONDARY,
        )
        val shuffle = button(
            if (player.shuffleModeEnabled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF,
            R.string.shuffle, SHUFFLE, CommandButton.SLOT_FORWARD_SECONDARY,
        )
        session.setMediaButtonPreferences(listOfNotNull(heart.takeUnless { track?.isPrivate == true }, shuffle))
    }

    private inner class Requests : MediaLibrarySession.Callback {
        /** Android and the car may look around and choose. Any other app has no business here. */
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val known = controller.packageName == packageName || controller.isTrusted || session.isMediaNotificationController(controller) ||
                session.isAutoCompanionController(controller) || session.isAutomotiveController(controller)
            if (!known) return MediaSession.ConnectionResult.reject()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                .setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon().add(FAVORITE).add(SHUFFLE).build())
                .build()
        }

        override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(shelves.root(), params))

        override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String): ListenableFuture<LibraryResult<MediaItem>> =
            later { shelves.item(mediaId)?.let { LibraryResult.ofItem(it, null) } ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE) }

        override fun onGetChildren(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, page: Int, pageSize: Int, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = later {
            shelves.inside(parentId)?.let { LibraryResult.ofItemList(it.page(page, pageSize), params) } ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        }

        override fun onSearch(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = later {
            session.notifySearchResultChanged(browser, query, shelves.search(query).size, params)
            LibraryResult.ofVoid()
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, page: Int, pageSize: Int, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = later { LibraryResult.ofItemList(shelves.results(shelves.search(query)).page(page, pageSize), params) }

        private fun List<MediaItem>.page(page: Int, size: Int) = drop((page.toLong() * size).coerceAtMost(this.size.toLong()).toInt()).take(size)

        /** The car only sends the one that was touched, without its address. The app's own screens send whole lists. */
        override fun onSetMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            memory.beforeNew(mediaItems)
            val only = mediaItems.singleOrNull()?.takeIf { it.requestMetadata.mediaUri == null }
                ?: return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
            return later {
                val (tracks, index) = shelves.chosen(only) ?: throw UnsupportedOperationException("There is no such song")
                MediaSession.MediaItemsWithStartPosition(tracks.map { it.toPlayable() }, index, C.TIME_UNSET)
            }
        }

        private fun <T> later(action: suspend () -> T): ListenableFuture<T> {
            val result = SettableFuture.create<T>()
            scope.launch {
                try {
                    result.set(action())
                } catch (e: UnsupportedOperationException) {
                    result.setException(e)
                }
            }
            return result
        }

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
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = later {
            val last = memory.last() ?: throw UnsupportedOperationException("Nothing was played before")
            MediaSession.MediaItemsWithStartPosition(last.tracks.map { it.toPlayable() }, last.index, last.positionMs)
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

    /** Recordings have a speed of their own, which lasts. That of the songs waits until they come back. */
    private inner class Speeds(private val player: ExoPlayer) : Player.Listener {
        private var songs = 1f
        private var recording = false

        override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
            val now = item?.let(Track::of)?.isRecording == true
            if (now == recording) return
            if (now) songs = player.playbackParameters.speed
            recording = now
            player.setPlaybackSpeed(if (now) app.settings.recordingSpeed else songs)
        }

        override fun onPlaybackParametersChanged(parameters: PlaybackParameters) {
            if (recording) app.settings.recordingSpeed = parameters.speed
        }

        override fun onTracksChanged(tracks: Tracks) = skipSilence(player)
    }

    /** Remembers what was played, and starts shuffling from the song that is on. */
    private inner class Follower(private val player: ExoPlayer) : Player.Listener {
        override fun onShuffleModeEnabledChanged(on: Boolean) {
            if (on) player.shuffleOrder = player.shuffleOrder.cloneAndSet(player.mediaItemCount, player.currentMediaItemIndex)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) app.sleep.cancel()
        }

        override fun onPlaybackStateChanged(state: Int) {
            // Whatever it was waiting for, nothing comes anymore.
            if (state == Player.STATE_ENDED && app.sleep.plan.value is SleepPlan.Songs) app.sleep.cancel()
        }

        override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) app.sleep.songEnded()
        }
    }

    /** Writes down what is played, here or on a TV, and tells the rest of the app. */
    private inner class Diary : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            // Then the phone's own player only keeps the queue.
            if (onTv != null && player !== onTv) return
            if (player.isPlaying && events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                player.currentMediaItem?.let(Track::of)?.takeUnless { it.isRecording || it.isPrivate }?.let(app.history::played)
            }
            if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_TIMELINE_CHANGED)) showButtons()
            val track = player.currentMediaItem?.let(Track::of)?.takeUnless { it.isPrivate }
            app.onAir.value = track?.let { OnAir(it, playing = player.playWhenReady && player.playbackState in listOf(Player.STATE_BUFFERING, Player.STATE_READY)) }
        }
    }

    /** For the picture in the notification. The address of a song on the phone also stands for its cover. */
    private inner class Covers(private val others: BitmapLoader = DataSourceBitmapLoader.Builder(this).build()) : BitmapLoader by others {
        override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
            if (!PhoneSongs.isSong(uri.toString()) && !PhoneVideos.isVideo(uri.toString())) return others.loadBitmap(uri)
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
