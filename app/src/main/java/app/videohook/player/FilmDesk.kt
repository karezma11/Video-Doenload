package app.videohook.player

import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.PlayerMessage
import kotlinx.coroutines.flow.MutableStateFlow

/** Something in a film that people choose one of: a language to hear, or one to read. */
data class Choosable(
    val id: String,
    /** What the file calls it, which often says more than its language. */
    val name: String?,
    /** Its code, such as "ar". */
    val language: String?,
    val channels: Int = 0,
    val chosen: Boolean = false,
)

/** A part that plays over and over. Without [toMs], its end isn't chosen yet. */
data class Loop(val fromMs: Long, val toMs: Long? = null)

/** What there is about the file that plays besides its picture and its sound. */
data class Film(
    val sounds: List<Choosable> = emptyList(),
    /** Subtitles inside of the file itself. */
    val words: List<Choosable> = emptyList(),
    /** What those say right now. */
    val cues: List<Cue> = emptyList(),
    val loop: Loop? = null,
)

/** Does what only the player itself can do, which the app's screens reach in no other way. */
@OptIn(UnstableApi::class)
class FilmDesk(private val player: ExoPlayer, private val film: MutableStateFlow<Film>) : Player.Listener {
    // Set by the thread that draws.
    @Volatile private var frameUs = C.TIME_UNSET
    @Volatile private var frameLengthUs = 0L

    private var stepped = C.TIME_UNSET
    private var end: PlayerMessage? = null

    init {
        player.setVideoFrameMetadataListener { timeUs, _, format, _ ->
            val between = timeUs - frameUs
            frameLengthUs = when {
                format.frameRate > 0 -> (C.MICROS_PER_SECOND / format.frameRate).toLong()
                // Many files don't say it. Jumps and pauses give anything.
                frameUs != C.TIME_UNSET && between in 4_000..210_000 -> between
                else -> frameLengthUs
            }
            frameUs = timeUs
        }
    }

    override fun onTracksChanged(tracks: Tracks) {
        film.value = film.value.copy(sounds = choices(tracks, C.TRACK_TYPE_AUDIO), words = choices(tracks, C.TRACK_TYPE_TEXT))
    }

    override fun onCues(group: CueGroup) {
        film.value = film.value.copy(cues = group.cues)
    }

    override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
        // One song that repeats is still the same.
        if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) repeat(null)
        stepped = C.TIME_UNSET
        frameUs = C.TIME_UNSET
    }

    private fun choices(tracks: Tracks, type: Int): List<Choosable> = tracks.groups.flatMapIndexed { index, group ->
        if (group.type != type) return@flatMapIndexed emptyList()
        (0 until group.length).filter { group.isTrackSupported(it) }.map { place ->
            val format: Format = group.getTrackFormat(place)
            Choosable("$index/$place", format.label?.trim()?.ifEmpty { null }, format.language?.takeIf { it != C.LANGUAGE_UNDETERMINED }, format.channelCount.coerceAtLeast(0), group.isTrackSelected(place))
        }
    }

    /** The next films start in the same language, if they have it. */
    fun chooseSound(id: String) = choose(id) { language -> setPreferredAudioLanguage(language) }

    /** Null hides them. */
    fun chooseWords(id: String?) {
        if (id == null) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        } else {
            choose(id) { language -> setPreferredTextLanguage(language).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false) }
        }
    }

    private fun choose(id: String, prefer: TrackSelectionParameters.Builder.(String?) -> Unit) {
        val (index, place) = id.split('/').map { it.toInt() }
        val group = player.currentTracks.groups.getOrNull(index)?.takeIf { place < it.length } ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, place)).apply { prefer(group.getTrackFormat(place).language) }.build()
    }

    /** Shows the next picture of the film, or the one before with -1. */
    fun step(by: Int) {
        player.pause()
        val length = frameLengthUs.takeIf { it > 0 } ?: DEFAULT_FRAME_US
        // Several quick steps come before the player has shown the first of them.
        val from = stepped.takeIf { it != C.TIME_UNSET && player.playbackState == Player.STATE_BUFFERING } ?: frameUs.takeIf { it != C.TIME_UNSET } ?: (player.currentPosition * 1000)
        val to = (from + by * length).coerceAtLeast(0)
        stepped = to
        // The player shows the first picture that isn't before the time it is sent to.
        player.seekTo((to - length / 2).coerceAtLeast(0) / 1000)
    }

    /** Marks where the part begins, or begins it anew. */
    fun loopFrom() = repeat(Loop(player.currentPosition))

    /** Marks where it ends. It goes on from its beginning at once. */
    fun loopTo() {
        val from = film.value.loop?.fromMs ?: return
        val last = player.duration.takeIf { it > 0 }?.minus(END_MS) ?: Long.MAX_VALUE
        val to = player.currentPosition.coerceAtMost(last)
        // Somebody went back. What they marked first is the end then.
        val part = if (to >= from) Loop(from, to) else Loop(to, from.coerceAtMost(last))
        if (part.toMs!! - part.fromMs >= SHORTEST_MS) repeat(part)
    }

    fun repeat(loop: Loop?) {
        end?.cancel()
        end = null
        if (film.value.loop != loop) film.value = film.value.copy(loop = loop)
        val to = loop?.toMs ?: return
        end = player.createMessage { _, _ -> again() }.setLooper(Looper.getMainLooper()).setPosition(to).setDeleteAfterDelivery(false).send()
        if (player.currentPosition !in loop.fromMs..to) again()
    }

    /** Called while something plays, for whoever jumped past the end. */
    fun tick() {
        val to = film.value.loop?.toMs ?: return
        if (player.currentPosition > to) again()
    }

    private fun again() {
        film.value.loop?.let { player.seekTo(it.fromMs) }
    }

    private companion object {
        /** That of films. */
        const val DEFAULT_FRAME_US = 41_667L
        const val SHORTEST_MS = 300L

        /** The player would already be on to the next song. */
        const val END_MS = 250L
    }
}
