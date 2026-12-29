package app.videohook.edit

import android.content.Context
import android.opengl.GLES20
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.math.abs
import kotlin.math.roundToInt
import org.tensorflow.lite.Interpreter

/** Finds people in small pictures, on a thread of its own. Everything stays on the phone. */
internal class PersonFinder(private val context: Context) {
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "videohook:person") }
    private val colors = FloatArray(POINTS * 3)
    private val found = FloatArray(POINTS)
    private val input = ByteBuffer.allocateDirect(colors.size * Float.SIZE_BYTES).order(ByteOrder.nativeOrder())
    private val output = ByteBuffer.allocateDirect(found.size * Float.SIZE_BYTES).order(ByteOrder.nativeOrder())
    private var model: Interpreter? = null

    /** Nobody can be found, because the model doesn't work on this phone. */
    @Volatile var isBroken = false
        private set

    /** How long it took the last time. */
    @Volatile var tookMs = 0L
        private set

    /**
     * Looks at [picture], whose rows run from the top down, and writes there how sure it is that each point belongs to
     * someone, in place of how solid it is. [last] is what was found in the picture before, and gets what is found now.
     * The result is false when nothing could be found out.
     */
    fun find(picture: ByteBuffer, last: FloatArray, follows: Boolean): Future<Boolean> = worker.submit<Boolean> {
        if (isBroken) return@submit false
        try {
            look(picture, last, follows)
        } catch (e: IOException) {
            giveUp(e)
        } catch (e: RuntimeException) {
            // The library can't make sense of the model.
            giveUp(e)
        } catch (e: UnsatisfiedLinkError) {
            giveUp(e)
        }
        !isBroken
    }

    private fun look(picture: ByteBuffer, last: FloatArray, follows: Boolean) {
        val model = model ?: open().also { model = it }
        val began = SystemClock.elapsedRealtime()
        for (at in 0 until POINTS) for (color in 0 until 3) colors[at * 3 + color] = (picture.get(at * 4 + color).toInt() and 255) / 255f
        input.asFloatBuffer().put(colors)
        input.rewind()
        output.rewind()
        model.run(input, output)
        output.rewind()
        output.asFloatBuffer().get(found)
        if (follows) steady(found, last)
        found.copyInto(last)
        for (at in 0 until POINTS) picture.put(at * 4 + 3, (found[at] * 255).roundToInt().toByte())
        tookMs = SystemClock.elapsedRealtime() - began
    }

    private fun open(): Interpreter {
        val file = context.assets.open("person/selfie_segmenter.tflite").use { it.readBytes() }
        val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
        // One of the model's steps is only known to XNNPACK.
        return Interpreter(ByteBuffer.allocateDirect(file.size).order(ByteOrder.nativeOrder()).put(file), Interpreter.Options().setNumThreads(threads).setUseXNNPACK(true))
    }

    private fun giveUp(cause: Throwable) {
        Log.w("Person", "People can't be found, so their background stays", cause)
        isBroken = true
    }

    fun release() {
        worker.execute { model?.close() }
        worker.shutdown()
    }

    companion object {
        /** How wide and high the pictures are that the model knows. */
        const val SIDE = 256
        private const val POINTS = SIDE * SIDE
        private const val KEPT = 0.7f

        /** Where the model is not sure [now], what it saw [before] counts too. Without that, edges flicker. */
        fun steady(now: FloatArray, before: FloatArray) {
            for (at in now.indices) now[at] += (before[at] - now[at]) * (1 - abs(now[at] * 2 - 1)) * KEPT
        }
    }
}

/**
 * Where people are in the pictures of one layer. [texture] has the picture as small as the model sees it, and in place
 * of how solid it is, how much of a person is there. Like everything that is laid over the video, it begins at the top.
 */
@OptIn(UnstableApi::class)
internal class PersonMask(private val finder: PersonFinder) {
    private val shrinking = GlProgram(Shaders.POINTS, Shaders.SHRINK).apply { setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE) }
    private val small = GlUtil.createTexture(SIDE, SIDE, false)
    private val target = GlUtil.createFboForTexture(small)
    private val mask = GlUtil.createTexture(SIDE, SIDE, false)
    private val pixels = ByteBuffer.allocateDirect(SIDE * SIDE * 4).order(ByteOrder.nativeOrder())
    private val last = FloatArray(SIDE * SIDE)
    private var work: Future<Boolean>? = null

    /** The last picture that was looked at: when it is shown in its file, and what is done to it. */
    private var seen: Pair<Long, Dress>? = null

    /** Null as long as nothing has been found out. */
    var texture: Int? = null
        private set

    /** The frame that used it last. */
    var used = 0L

    /**
     * Looks for people in [picture], which is the one of [us] in its file. The model sees it as it is after [dress],
     * because it doesn't recognize people who lie on their side. [upsideDown] is true when the texture begins at the top.
     * The [texture] always belongs to this very picture if [exact] is true, and else it may be a little late.
     */
    fun follow(picture: Int, us: Long, dress: Dress, upsideDown: Boolean, exact: Boolean) {
        if (finder.isBroken) return
        take(0)
        val sight = us to dress.copy(tune = Tune.NONE)
        val before = seen
        if (sight == before) return
        val follows = before != null && before.second == sight.second && us - before.first in 0..NEXT_US
        // While someone only watches, waiting would hold up the video, but a mask from somewhere else would look wrong.
        val patience = if (exact) SAVING_PATIENCE_MS else if (!follows) FIRST_PATIENCE_MS else if (finder.tookMs <= QUICK_MS) QUICK_MS else 0
        take(patience)
        if (work != null) return
        shrink(picture, sight.second, upsideDown)
        seen = sight
        work = finder.find(pixels, last, follows)
        take(patience)
    }

    /** Waits up to [patienceMs] for what the model finds. */
    private fun take(patienceMs: Long) {
        val found = try {
            (work ?: return).get(patienceMs, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            return
        }
        work = null
        texture = if (found) mask else null
        if (!found) return
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, mask)
        GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, SIDE, SIDE, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
        GlUtil.checkGlError()
    }

    private fun shrink(picture: Int, dress: Dress, upsideDown: Boolean) {
        val from = dress.source()
        GlUtil.focusFramebufferUsingCurrentContext(target, SIDE, SIDE)
        shrinking.use()
        shrinking.setSamplerTexIdUniform("uPicture", picture, 0)
        shrinking.setFloatUniform("uFlipped", if (upsideDown) 1f else 0f)
        shrinking.setFloatsUniform("uFrom", floatArrayOf(from[0], from[1]))
        shrinking.setFloatsUniform("uAcross", floatArrayOf(from[2], from[3], from[4], from[5]))
        shrinking.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glReadPixels(0, 0, SIDE, SIDE, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
        GlUtil.checkGlError()
    }

    fun release() {
        shrinking.delete()
        GlUtil.deleteFbo(target)
        GlUtil.deleteTexture(small)
        GlUtil.deleteTexture(mask)
    }

    private companion object {
        const val SIDE = PersonFinder.SIDE
        const val SAVING_PATIENCE_MS = 8_000L
        const val FIRST_PATIENCE_MS = 3_000L
        const val QUICK_MS = 15L

        /** Two pictures that are further apart have little to do with each other. */
        const val NEXT_US = 250_000L
    }
}
