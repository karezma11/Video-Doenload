package app.videohook.edit

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.opengl.GLES20
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import java.io.IOException
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The pictures of a video that lies over the clips, as [picture], with no side longer than [most]. It is asked for
 * the picture of a moment, and reads as far as that. Everything happens on the thread that owns the graphics context.
 */
@OptIn(UnstableApi::class)
internal class Reader(context: Context, address: String, most: Int) {
    /**
     * The last picture. It is a copy, because the [texture] that the decoder writes into can show the picture of
     * another video as soon as that one gets a new one, on some devices.
     */
    val picture: Int
    private val target: Int
    private val width: Int
    private val height: Int

    private val texture: Int = GlUtil.createExternalTexture()
    private val copying = GlProgram(Shaders.POINTS, Shaders.COPY).apply { setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE) }

    /** Where the picture is within the [texture]. */
    private val placed = FloatArray(16)

    private val surfaceTexture = SurfaceTexture(texture)
    private val surface = Surface(surfaceTexture)
    private val arrivals = HandlerThread("videohook:layer").apply { start() }
    private val arrived = Semaphore(0)
    private val extractor = MediaExtractor()
    private val codec: MediaCodec
    private val info = MediaCodec.BufferInfo()

    /** What the decoder has ready, but is still too early to be shown: the number of its buffer and its time. */
    private var waiting: Pair<Int, Long>? = null
    private var shownUs = NOWHERE

    /** What was asked for last, how far has been read, and where the last jump went to. */
    private var askedUs = NOWHERE
    private var readUs = NOWHERE
    private var goalUs = NOWHERE
    private var fedAll = false
    private var done = false

    /** Whether there is any picture yet. */
    var hasPicture = false
        private set

    /** When the [picture] is shown in its file. */
    var pictureUs = 0L
        private set

    init {
        surfaceTexture.setOnFrameAvailableListener({ arrived.release() }, Handler(arrivals.looper))
        try {
            extractor.setDataSource(context, address.toUri(), null)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true } ?: throw IOException("No video in $address")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val lies = format.containsKey(MediaFormat.KEY_ROTATION) && format.getInteger(MediaFormat.KEY_ROTATION) % 180 != 0
            val size = format.getInteger(MediaFormat.KEY_WIDTH) to format.getInteger(MediaFormat.KEY_HEIGHT)
            val (wide, high) = if (lies) size.second to size.first else size
            val scale = minOf(1f, most.toFloat() / maxOf(wide, high))
            width = (wide * scale).roundToInt().coerceAtLeast(1)
            height = (high * scale).roundToInt().coerceAtLeast(1)
            // The brighter colors of some phones' videos would look pale among the others.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) format.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            codec = MediaCodec.createDecoderByType(checkNotNull(format.getString(MediaFormat.KEY_MIME)))
            try {
                codec.configure(format, surface, null, 0)
                codec.start()
            } catch (e: Exception) {
                codec.release()
                throw e
            }
            picture = GlUtil.createTexture(width, height, false)
            target = GlUtil.createFboForTexture(picture)
        } catch (e: Exception) {
            letGo()
            throw if (e is IOException) e else IOException("Can't read $address", e)
        }
    }

    /** Makes [picture] the one of [us], or the last one that is ready after [patienceMs]. There is more time while it stands still. */
    fun show(us: Long, patienceMs: Long) {
        val until = SystemClock.elapsedRealtime() + if (abs(us - askedUs) <= STILL_US) maxOf(patienceMs, STILL_MS) else patienceMs
        // The first picture of a file can be later than its beginning, so moving on towards it is no reason to go back.
        if (us < askedUs && us < shownUs || !done && us > maxOf(readUs, goalUs) + JUMP_US) jump(us)
        askedUs = us
        // The latest picture that is not later than the wanted one.
        var best: Int? = null
        var bestUs = 0L
        while (true) {
            val next = waiting ?: read(until)?.also { waiting = it }
            // The first one there is does for what comes before it.
            if (next == null || next.second > us + SLACK_US && (best != null || shownUs != NOWHERE)) break
            best?.let { codec.releaseOutputBuffer(it, false) }
            best = next.first
            bestUs = next.second
            waiting = null
            if (bestUs > us) break
        }
        if (best == null) return
        arrived.drainPermits()
        codec.releaseOutputBuffer(best, true)
        shownUs = bestUs
        if (arrived.tryAcquire(ARRIVAL_MS, TimeUnit.MILLISECONDS)) {
            surfaceTexture.updateTexImage()
            surfaceTexture.getTransformMatrix(placed)
            copy()
            hasPicture = true
            pictureUs = bestUs
        } else {
            Log.w("Reader", "A picture never arrived")
        }
    }

    private fun copy() {
        GlUtil.focusFramebufferUsingCurrentContext(target, width, height)
        copying.use()
        copying.setSamplerTexIdUniform("uPicture", texture, 0)
        copying.setFloatsUniform("uPlaced", placed)
        copying.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GlUtil.checkGlError()
    }

    private fun jump(us: Long) {
        waiting?.let { codec.releaseOutputBuffer(it.first, false) }
        waiting = null
        extractor.seekTo(us.coerceAtLeast(0), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        if (goalUs != NOWHERE) codec.flush()
        shownUs = NOWHERE
        readUs = NOWHERE
        goalUs = us
        fedAll = false
        done = false
    }

    /** The next picture that the decoder has. Null at the end, or when there is none [until] then. */
    private fun read(until: Long): Pair<Int, Long>? {
        while (!done) {
            if (!fedAll) {
                val input = codec.dequeueInputBuffer(0)
                if (input >= 0) {
                    val size = extractor.readSampleData(checkNotNull(codec.getInputBuffer(input)), 0)
                    fedAll = size < 0
                    codec.queueInputBuffer(input, 0, size.coerceAtLeast(0), if (fedAll) 0 else extractor.sampleTime, if (fedAll) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    extractor.advance()
                }
            }
            val output = codec.dequeueOutputBuffer(info, WAIT_US)
            if (output >= 0) {
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                    done = true
                    if (info.size == 0) {
                        codec.releaseOutputBuffer(output, false)
                        return null
                    }
                }
                readUs = info.presentationTimeUs
                return output to readUs
            }
            if (SystemClock.elapsedRealtime() > until) return null
        }
        return null
    }

    fun release() {
        codec.release()
        letGo()
        GlUtil.deleteFbo(target)
        GlUtil.deleteTexture(picture)
    }

    private fun letGo() {
        extractor.release()
        surface.release()
        surfaceTexture.release()
        arrivals.quit()
        copying.delete()
        GlUtil.deleteTexture(texture)
    }

    companion object {
        private const val NOWHERE = Long.MIN_VALUE / 2

        /** Reading on is faster than going there up to about here. */
        private const val JUMP_US = 1_500_000L

        /** Two moments that are this close are the same picture, asked for again. */
        private const val STILL_US = 2_000L
        private const val STILL_MS = 1_500L

        /** Times are rounded on their way. */
        private const val SLACK_US = 1_000L
        private const val WAIT_US = 4_000L
        private const val ARRIVAL_MS = 500L
    }
}
