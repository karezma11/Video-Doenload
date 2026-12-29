package app.videohook.edit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.SpeedParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.GainProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import app.videohook.photo.Eraser
import app.videohook.photo.Kit
import app.videohook.photo.Minds
import app.videohook.photo.PeopleFinder
import app.videohook.photo.Piece
import kotlin.math.roundToInt

/** A [project] as the phone's player and encoder understand it: [composition] is drawn by [stage]. */
@OptIn(UnstableApi::class)
class Film(val composition: Composition, val stage: Stage)

/** Turns a project into a [Film]. */
@OptIn(UnstableApi::class, ExperimentalApi::class)
class Projector(private val context: Context, private val kit: Kit? = null) {
    private val photos = LruCache<String, Bitmap>(12)

    /** The last photo that was taken apart, and what from. That takes a while, and most changes leave the photo as it is. */
    @Volatile private var apart: Pair<List<Any?>, Map<Int, Bitmap>>? = null
    private val weights by lazy { context.assets.open("noise/little.bin").use { it.readBytes() } }

    /**
     * [part] of the full size, such as 0.5 to watch it while it is edited. [cards] come from the function
     * of that name, and [bands] from the song of a [SongPhoto].
     */
    fun film(project: Project, part: Float, smooth: Boolean, cards: Map<Int, Bitmap>, bands: Bands? = null): Film {
        val (width, height) = project.shape.run { even(width * part) to even(height * part) }
        val starts = project.clips.runningFold(0L) { at, clip -> at + shownUs(clip) }.toLongArray()
        val stage = Stage(project, starts, cards, width, height, smooth, bands)
        val clips = project.clips.map { clip ->
            val sound = if (clip.photo || clip.volume == 1f) emptyList() else listOf(GainProcessor(Volume(clip.volume)))
            item(clip).setEffects(Effects(cleaning(clip.clean && !clip.photo && clip.volume > 0) + sound, listOf(stage))).build()
        }
        val sounds = project.clips.any { !it.photo && it.volume > 0 }
        val tracks = if (sounds || project.song == null && project.heard.isEmpty()) setOf(C.TRACK_TYPE_AUDIO, C.TRACK_TYPE_VIDEO) else setOf(C.TRACK_TYPE_VIDEO)
        val sequences = mutableListOf(EditedMediaItemSequence.Builder(tracks).addItems(clips).build())
        project.song?.let { sequences += EditedMediaItemSequence.withAudioFrom(song(it, starts.last())) }
        project.heard.rows().forEach { sequences += row(it, starts.last()) }
        return Film(Composition.Builder(sequences).setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL).build(), stage)
    }

    /** Comes before the volume, since quiet voices are harder to tell from noise. */
    private fun cleaning(clean: Boolean): List<AudioProcessor> = if (clean) listOf(NoiseProcessor { NoiseCleaner(weights) }) else emptyList()

    private fun item(clip: Clip): EditedMediaItem.Builder {
        val media = MediaItem.Builder().setUri(clip.address)
        if (clip.photo) {
            return EditedMediaItem.Builder(media.setImageDurationMs(clip.takeMs).build()).setDurationUs(clip.takeMs * 1000).setFrameRate(FRAMES)
        }
        val part = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(clip.fromMs).setEndPositionMs(clip.fromMs + clip.takeMs).build()
        val item = EditedMediaItem.Builder(media.setClippingConfiguration(part).build()).setDurationUs(clip.lengthMs * 1000).setRemoveAudio(clip.volume <= 0)
        return if (clip.speed == 1f && clip.isEven) item else item.setSpeed(SpeedParameters(speed(clip), true))
    }

    /** The song from where it was set to begin, again and again until the video ends. */
    private fun song(song: Song, lengthUs: Long): List<EditedMediaItem> = buildList {
        var leftUs = lengthUs
        val eachUs = (song.lengthMs - song.fromMs).coerceAtLeast(500) * 1000
        while (leftUs > 0) {
            val us = minOf(eachUs, leftUs)
            leftUs -= us
            val part = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(song.fromMs).setEndPositionMs(song.fromMs + us / 1000).build()
            val usIn = song.fadeInMs.coerceAtLeast(if (song.fromMs > 0) CLICK_MS else 0) * 1000
            val volume = Volume(song.volume, usIn = if (isEmpty()) usIn else 0, usOut = if (leftUs <= 0) song.fadeOutMs.coerceAtLeast(CLICK_MS) * 1000 else 0, lengthUs = us)
            add(
                EditedMediaItem.Builder(MediaItem.Builder().setUri(song.address).setClippingConfiguration(part).build())
                    .setDurationUs(song.lengthMs * 1000).setRemoveVideo(true).setEffects(Effects(listOf(GainProcessor(volume)), emptyList())).build(),
            )
        }
    }

    /** Sounds that follow each other, with silence between them. */
    private fun row(sounds: List<Sound>, lengthUs: Long): EditedMediaItemSequence {
        val sequence = EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO))
        var atUs = 0L
        for (sound in sounds) {
            val gapUs = sound.atMs * 1000 - atUs
            if (gapUs > 0) sequence.addGap(gapUs)
            val part = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(sound.fromMs).setEndPositionMs(sound.fromMs + sound.takeMs).build()
            // Counted as it is heard: Media3 changes the speed of a sound before everything else.
            val heardUs = (sound.takeMs * 1000 / sound.speed.toDouble()).toLong()
            val fades = Volume(sound.volume, usIn = sound.fadeInMs.coerceAtLeast(CLICK_MS) * 1000, usOut = sound.fadeOutMs.coerceAtLeast(CLICK_MS) * 1000, lengthUs = heardUs)
            val item = EditedMediaItem.Builder(MediaItem.Builder().setUri(sound.address).setClippingConfiguration(part).build()).setDurationUs(sound.lengthMs * 1000).setRemoveVideo(true)
                .setEffects(Effects(cleaning(sound.clean) + GainProcessor(fades), emptyList()))
            if (sound.speed != 1f) item.setSpeed(SpeedParameters(evenly(sound.speed), true))
            sequence.addItem(item.build())
            atUs += gapUs.coerceAtLeast(0) + heardUs
        }
        if (atUs < lengthUs) sequence.addGap(lengthUs - atUs)
        return sequence.build()
    }

    /** The photos of a layout that keeps them on the screen. Takes a while, so call it on another thread. */
    suspend fun cards(project: Project, part: Float): Map<Int, Bitmap> {
        project.songPhoto?.let { return cards(project, it, part) }
        if (project.layout == Layout.FULL) return emptyMap()
        val painter = Painter(context)
        val short = minOf(project.shape.width, project.shape.height) * part
        return buildMap {
            project.clips.forEachIndexed { index, clip ->
                val whole = photo(clip, (short * 0.9f).roundToInt()) ?: return@forEachIndexed
                val shape = project.layout.shape(clip.dress.ratio(whole.width.toFloat() / whole.height))
                    ?: project.layout.place(index, project.clips.size, 10_000, project.shape.ratio, 1f).run { width / height * project.shape.ratio }
                val photo = crop(clip.dress.on(whole), shape, project.look.grade, project.strength)
                put(index, if (project.layout.isPrint) painter.card(photo, 0.05f, 0.17f) else painter.rounded(photo, project.layout.round))
            }
        }
    }

    /** Whether the photo of [project] still has to be taken apart, which [cards] needs a while for. */
    fun isSlow(project: Project, part: Float): Boolean {
        val clip = project.clips.firstOrNull() ?: return false
        return project.songPhoto?.isDeep == true && apart?.first != whole(project, clip, part)
    }

    /** All that the layers of the first photo of [project] depend on. */
    private fun whole(project: Project, clip: Clip, part: Float): List<Any?> =
        listOf(clip.address, clip.fromMs, clip.dress, clip.focus, project.shape, project.look.grade, project.strength, part, kit?.has(listOf(Piece.ERASER)))

    /** The photo as its scene needs it, or else the people in it and what is behind them. */
    private suspend fun cards(project: Project, song: SongPhoto, part: Float): Map<Int, Bitmap> {
        val clip = project.clips.firstOrNull() ?: return emptyMap()
        val short = minOf(project.shape.width, project.shape.height) * part
        if (song.scene.photoRatio != null) {
            val whole = photo(clip, (short * 0.9f).roundToInt()) ?: return emptyMap()
            return Painter(context).card(project, clip.dress.on(whole))?.let { mapOf(SongShow.PHOTO to it) }.orEmpty()
        }
        if (!song.isDeep) return emptyMap()
        val key = whole(project, clip, part)
        apart?.let { (from, layers) -> if (from == key) return layers }
        val whole = photo(clip, short.roundToInt()) ?: return emptyMap()
        val shown = crop(clip.dress.on(whole), project.shape.ratio, project.look.grade, project.strength, clip.focus)
        val mask = try {
            Minds(context).withPeople { PeopleFinder.find(shown, it) }
        } catch (e: Minds.Lost) {
            Log.w("Projector", "Nobody can be found on this phone", e)
            null
        }
        val layers = mask?.let { mapOf(SongShow.BACK to behind(shown, it), SongShow.PERSON to Depth.people(shown, it)) }.orEmpty()
        apart = key to layers
        return layers
    }

    /** What could be behind the people, or only colors until the model that erases things was downloaded for something else. */
    private suspend fun behind(shown: Bitmap, mask: Bitmap): Bitmap {
        if (kit?.has(listOf(Piece.ERASER)) == true) try {
            return Minds(context, kit).with(Piece.ERASER) { Depth.behind(shown, Eraser.erase(shown, Depth.hole(mask, shown.width, shown.height), it, atOnce = true)) }
        } catch (e: Minds.Lost) {
            Log.w("Projector", "Nothing can be erased on this phone", e)
        }
        return Depth.behind(shown, mask)
    }

    private fun photo(clip: Clip, size: Int): Bitmap? = photos["${clip.address} ${clip.fromMs} $size"] ?: try {
        val uri = clip.address.toUri()
        if (clip.photo) Photos.read(context, uri, size) else still(uri, clip.fromMs)
    } catch (e: Exception) {
        // The file can be gone, or be one that Android can't read. The video goes on without it.
        Log.w("Projector", "No picture of ${clip.address}", e)
        null
    }?.also { photos.put("${clip.address} ${clip.fromMs} $size", it) }

    private fun still(uri: Uri, ms: Long): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.getFrameAtTime(ms * 1000)
        } finally {
            retriever.release()
        }
    }

    internal companion object {
        private const val FRAMES = 30

        /** Even where nobody asked for it, sound begins and ends this softly. Otherwise it clicks. */
        private const val CLICK_MS = 12L

        /** Encoders refuse sizes that can't be halved. */
        private fun even(size: Float) = (size / 2).roundToInt() * 2

        /** How long [clip] is shown, counted like the player and the encoder do. */
        fun shownUs(clip: Clip): Long {
            val takenUs = clip.takeMs * 1000
            if (clip.photo) return takenUs
            val speeds = clip.speeds
            val eachUs = takenUs / speeds.size
            return speeds.indices.sumOf { part -> ((if (part == speeds.lastIndex) takenUs else (part + 1) * eachUs) - part * eachUs) / (speeds[part] * clip.speed).toDouble() }.toLong()
        }

        private fun evenly(speed: Float) = object : SpeedProvider {
            override fun getSpeed(timeUs: Long) = speed

            override fun getNextSpeedChangeTimeUs(timeUs: Long) = C.TIME_UNSET
        }

        /** The speed of [clip] in each part of it, by the time in the file since its beginning. */
        private fun speed(clip: Clip): SpeedProvider {
            val speeds = clip.speeds
            val eachUs = clip.takeMs * 1000 / speeds.size
            return object : SpeedProvider {
                override fun getSpeed(timeUs: Long) = speeds[(timeUs / eachUs).toInt().coerceIn(speeds.indices)] * clip.speed

                override fun getNextSpeedChangeTimeUs(timeUs: Long): Long {
                    val next = (timeUs / eachUs).toInt() + 1
                    return if (next in speeds.indices) next * eachUs else C.TIME_UNSET
                }
            }
        }
    }
}

/** What the [Stage] does to colors, as far as it can be said this way. */
internal fun Grade.filter(strength: Float): ColorMatrixColorFilter = ColorMatrixColorFilter(matrix(strength))

internal fun Grade.matrix(strength: Float): ColorMatrix {
    fun part(full: Float) = 1 + (full - 1) * strength
    val (red, green, blue) = gain
    val contrast = part(contrast) * (1 - lift * strength)
    val base = 127.5f * (1 - part(this.contrast)) + 255 * lift * strength
    return ColorMatrix().apply {
        setScale(part(red), part(green), part(blue), 1f)
        postConcat(ColorMatrix().apply { setSaturation(part(saturation)) })
        postConcat(ColorMatrix(floatArrayOf(contrast, 0f, 0f, 0f, base, 0f, contrast, 0f, 0f, base, 0f, 0f, contrast, 0f, base, 0f, 0f, 0f, 1f, 0f)))
    }
}

/** How loud a sound is: [volume], which it takes [usIn] to reach, and [usOut] to leave at the end. */
@OptIn(UnstableApi::class)
internal class Volume(private val volume: Float, private val usIn: Long = 0, private val usOut: Long = 0, private val lengthUs: Long = 0) : GainProcessor.GainProvider {
    override fun getGainFactorAtSamplePosition(samplePosition: Long, sampleRate: Int): Float {
        val us = samplePosition * 1_000_000 / sampleRate
        val fade = when {
            us < usIn -> us.toFloat() / usIn
            usOut > 0 && us > lengthUs - usOut -> ((lengthUs - us).toFloat() / minOf(usOut, lengthUs)).coerceIn(0f, 1f)
            else -> 1f
        }
        return volume * fade
    }

    /** How far the sound stays as it is. The processor asks for this wherever the factor is 1. */
    override fun isUnityUntil(samplePosition: Long, sampleRate: Int): Long = when {
        getGainFactorAtSamplePosition(samplePosition, sampleRate) != 1f -> C.TIME_UNSET
        volume != 1f -> samplePosition + 1
        usOut == 0L -> C.TIME_END_OF_SOURCE
        else -> maxOf((lengthUs - usOut) * sampleRate / 1_000_000, samplePosition + 1)
    }
}
