package app.videohook.edit

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.GlObjectsProvider
import androidx.media3.common.GlTextureInfo
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws a whole [project]. It is one effect for all clips, so it lives as long as the video plays, and
 * can keep the last picture of a clip to change from it to the next one.
 *
 * Whatever does not change the clips themselves can be set while the video plays.
 *
 * @param startsUs when each clip begins, as exactly as the player counts it, and when the last one ends
 * @param cards photos that stay on the screen, by the index of their clip
 * @param smooth false leaves out pictures that come faster than anyone needs
 */
@OptIn(UnstableApi::class)
class Stage(
    @Volatile var project: Project, val startsUs: LongArray, @Volatile var cards: Map<Int, Bitmap>, val width: Int, val height: Int, val smooth: Boolean,
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = StageProgram(context, this)
}

/** Runs on the thread that owns the graphics context. */
@OptIn(UnstableApi::class)
private class StageProgram(context: Context, private val stage: Stage) : BaseGlShaderProgram(false, 1) {
    private val width = stage.width
    private val height = stage.height
    private val ratio = width.toFloat() / height
    private val painter = Painter(context)
    private val scene = GlProgram(Shaders.POINTS, Shaders.SCENE)
    private val soften = GlProgram(Shaders.POINTS, Shaders.SOFTEN)
    private val lay = GlProgram(Shaders.LAY_POINTS, Shaders.LAY)
    private var picture = Size.UNKNOWN

    /** Two small pictures, to blur one into the other. */
    private val small = if (width < height) Size(72, 72 * height / width) else Size(72 * width / height, 72)
    private val soft = List(2) { Canvas(small.width, small.height) }

    /** The last picture of the clip at [keptFrom]. */
    private val kept = Canvas(width, height)
    private var keptFrom = -1

    /** What was drawn lately, by what it shows. */
    private val sheets = LinkedHashMap<Any, Sheet>()
    private var frames = 0L
    private var lastUs = Long.MIN_VALUE / 2

    private class Canvas(val width: Int, val height: Int) {
        val texture = GlUtil.createTexture(width, height, false)
        val target = GlUtil.createFboForTexture(texture)

        fun delete() {
            GlUtil.deleteFbo(target)
            GlUtil.deleteTexture(texture)
        }
    }

    /** A picture on the graphics chip. [texture] is null when there is nothing to see. */
    private class Sheet(val texture: Int?, val width: Int, val height: Int) {
        var used = 0L
    }

    init {
        listOf(scene, soften, lay).forEach { it.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE) }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        picture = Size(inputWidth, inputHeight)
        return Size(width, height)
    }

    override fun queueInputFrame(glObjectsProvider: GlObjectsProvider, inputTexture: GlTextureInfo, presentationTimeUs: Long) {
        if (stage.smooth || presentationTimeUs - lastUs !in 0 until SHORTEST_FRAME_US) {
            lastUs = presentationTimeUs
            return super.queueInputFrame(glObjectsProvider, inputTexture, presentationTimeUs)
        }
        inputListener.onInputFrameProcessed(inputTexture)
        inputListener.onReadyToAcceptInputFrame()
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            draw(inputTexId, presentationTimeUs)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    private fun draw(texture: Int, us: Long) {
        val project = stage.project
        val starts = stage.startsUs
        // A clip's first picture can come a little early.
        val index = starts.indexOfLast { it <= us + 500 }.coerceIn(0, (project.clips.size - 1).coerceAtLeast(0))
        val ms = us / 1000
        val clip = project.clips.getOrNull(index) ?: return
        val output = IntArray(1).also { GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, it, 0) }[0]
        GLES20.glDisable(GLES20.GL_BLEND)
        blur(texture)
        GlUtil.focusFramebufferUsingCurrentContext(output, width, height)
        scene(project, clip, index, texture, ms, ((us - starts[index]) / 1000).coerceAtLeast(0))

        val next = project.clips.getOrNull(index + 1)
        if (next != null && next.cut != Cut.NONE && starts[index + 1] - us < KEEP_US) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, kept.texture)
            GLES20.glCopyTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height)
            GlUtil.checkGlError()
            keptFrom = index
        }

        GLES20.glEnable(GLES20.GL_BLEND)
        overlays(project, index, ms)
        GLES20.glDisable(GLES20.GL_BLEND)
        GlUtil.checkGlError()
        frames++
        forget()
    }

    private fun blur(texture: Int) {
        val own = picture.width.toFloat() / picture.height
        val part = if (own > ratio) floatArrayOf(ratio / own, 1f) else floatArrayOf(1f, own / ratio)
        // The first round also takes in many points of the large picture, so that nothing in it flickers.
        val rounds = listOf(
            Triple(texture, part, floatArrayOf(part[0] / small.width * 1.6f, 0f)), Triple(soft[0].texture, WHOLE, floatArrayOf(0f, 1.6f / small.height)),
            Triple(soft[1].texture, WHOLE, floatArrayOf(2.6f / small.width, 0f)), Triple(soft[0].texture, WHOLE, floatArrayOf(0f, 2.6f / small.height)),
        )
        soften.use()
        rounds.forEachIndexed { round, (from, shown, step) ->
            GlUtil.focusFramebufferUsingCurrentContext(soft[round % 2].target, small.width, small.height)
            soften.setSamplerTexIdUniform("uFrame", from, 0)
            soften.setFloatsUniform("uPart", shown)
            soften.setFloatsUniform("uStep", step)
            soften.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }
    }

    private fun scene(project: Project, clip: Clip, index: Int, texture: Int, ms: Long, since: Long) {
        val cut = if (index > 0 && since < clip.cut.ms) clip.cut else Cut.NONE
        val beat = project.beats.lastOrNull { it <= ms }?.let { (ms - it) / 1000f }
        val move = clip.motion.at(since / 1000f, clip.shownMs / 1000f, beat ?: (since % NO_SONG_BEAT_MS / 1000f))
        val window = if (project.layout == Layout.FULL) project.frame.window(ratio) else Window.WHOLE
        val grade = project.look.grade
        scene.use()
        scene.setSamplerTexIdUniform("uFrame", texture, 0)
        scene.setSamplerTexIdUniform("uSoft", soft[1].texture, 1)
        scene.setSamplerTexIdUniform("uKept", kept.texture, 2)
        scene.setFloatUniform("uHasKept", if (keptFrom == index - 1) 1f else 0f)
        scene.setFloatUniform("uRatio", ratio)
        scene.setFloatUniform("uPictureRatio", picture.width.toFloat() / picture.height)
        scene.setFloatsUniform("uWindow", floatArrayOf(window.left, 1 - window.bottom, window.right, 1 - window.top))
        scene.setFloatUniform("uRound", window.round)
        scene.setFloatUniform("uWhole", if (clip.fill == Fill.BLUR) 1f else 0f)
        scene.setFloatUniform("uFocus", clip.focus)
        scene.setFloatUniform("uOnlySoft", if (project.layout == Layout.FULL) 0f else 1f)
        scene.setFloatsUniform("uMove", floatArrayOf(move.scale, move.x, -move.y, move.turn * PI.toFloat() / 180))
        scene.setFloatUniform("uLight", move.light)
        scene.setFloatUniform("uCut", cut.ordinal.toFloat())
        scene.setFloatUniform("uDone", if (cut == Cut.NONE) 1f else since / cut.ms.toFloat())
        scene.setFloatUniform("uTime", ms % 60_000 / 1000f)
        scene.setFloatsUniform("uGain", grade.gain.toArray())
        scene.setFloatsUniform("uShadows", grade.shadows.toArray())
        scene.setFloatsUniform("uLights", grade.lights.toArray())
        scene.setFloatsUniform("uTone", floatArrayOf(grade.contrast, grade.saturation, grade.lift, grade.glow))
        scene.setFloatsUniform("uDust", floatArrayOf(grade.corners, maxOf(project.grain, grade.grain * project.strength), grade.tape, 0f))
        scene.setFloatUniform("uStrength", project.strength)
        scene.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun Triple<Float, Float, Float>.toArray() = floatArrayOf(first, second, third)

    private fun overlays(project: Project, index: Int, ms: Long) {
        // What is drawn can stay see-through, but the video can't.
        GLES20.glColorMask(true, true, true, false)
        if (project.layout != Layout.FULL) cards(project, index, ms)
        project.sparks.kind?.let { kind ->
            for (i in 0 until kind.count) {
                val tint = kind.colors[i % kind.colors.size]
                val sheet = sheet(kind to tint) { painter.spark(kind, tint, if (kind == Spark.LEAK || kind == Spark.CIRCLE) 192 else 72) }
                draw(sheet, kind.place(i, ms / 1000f, ratio))
            }
        }
        if (project.layout == Layout.FULL) {
            draw(sheet(project.frame) { painter.frame(project.frame, width, height) }, Place(0.5f, 0.5f, 1f, 1f))
            if (project.frame == Frame.FINDER && ms % 1200 < 700) {
                val side = minOf(width, height) * 0.032f
                draw(sheet("light") { painter.light(48) }, Place(minOf(width, height) * 0.115f / width, minOf(width, height) * 0.133f / height, side / width, side / height))
            }
        }
        project.words.forEach { words ->
            val time = project.time(words)
            if (ms !in time) return@forEach
            val since = ms - time.first
            val length = time.last + 1 - time.first
            val step = words.entry.step(painter.steps(words), since, length)
            // The place does not matter for how the words look.
            val sheet = sheet(words.copy(x = 0f, y = 0f, clip = null, fromMs = 0, toMs = 0) to step) { painter.words(words, step, width, height) }
            val rest = Place(words.x, words.y, sheet.width.toFloat() / width, sheet.height.toFloat() / height)
            val (came, left) = if (words.entry == Entry.LINES) {
                val each = length / painter.steps(words).coerceAtLeast(1)
                since - (step - 1) * each to step * each - since
            } else {
                // Words stay to the end of the video.
                since to if (time.last + 1 >= project.lengthMs) LEAVE_MS.toLong() else length - since
            }
            draw(sheet, words.entry.place(rest, came, left))
        }
        GLES20.glColorMask(true, true, true, true)
    }

    private fun cards(project: Project, index: Int, ms: Long) {
        val cards = stage.cards
        for (i in 0..index) {
            val card = cards[i] ?: continue
            draw(sheet(card) { card }, project.layout.place(i, project.clips.size, ms - project.starts[i], ratio, card.width.toFloat() / card.height))
        }
    }

    private fun draw(sheet: Sheet, place: Place) {
        if (sheet.texture == null || place.alpha <= 0.004f) return
        GLES20.glBlendFunc(GLES20.GL_ONE, if (place.shines) GLES20.GL_ONE else GLES20.GL_ONE_MINUS_SRC_ALPHA)
        val turn = place.turn * PI.toFloat() / 180
        lay.use()
        lay.setSamplerTexIdUniform("uPicture", sheet.texture, 0)
        lay.setFloatUniform("uAlpha", place.alpha.coerceAtMost(1f))
        lay.setFloatsUniform("uPlace", floatArrayOf(place.x * 2 - 1, 1 - place.y * 2, place.width, place.height))
        lay.setFloatsUniform("uTurn", floatArrayOf(cos(turn), sin(turn)))
        lay.setFloatUniform("uRatio", ratio)
        lay.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun sheet(key: Any, paint: () -> Bitmap?): Sheet = sheets.getOrPut(key) {
        val bitmap = paint()
        Sheet(bitmap?.let(GlUtil::createTexture), bitmap?.width ?: 0, bitmap?.height ?: 0)
    }.also { it.used = frames }

    /** Lets go of what has not been seen for a while. */
    private fun forget() {
        if (sheets.size <= KEPT_SHEETS) return
        sheets.entries.removeAll { (_, sheet) -> (frames - sheet.used > 90).also { if (it) sheet.texture?.let(GlUtil::deleteTexture) } }
    }

    override fun release() {
        super.release()
        try {
            listOf(scene, soften, lay).forEach(GlProgram::delete)
            (soft + kept).forEach(Canvas::delete)
            sheets.values.forEach { sheet -> sheet.texture?.let(GlUtil::deleteTexture) }
            sheets.clear()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private companion object {
        val WHOLE = floatArrayOf(1f, 1f)

        /** Long enough for videos with few pictures a second. */
        const val KEEP_US = 260_000L
        const val SHORTEST_FRAME_US = 27_000L
        const val NO_SONG_BEAT_MS = 500L
        const val KEPT_SHEETS = 40
    }
}
