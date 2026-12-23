package app.videohook.edit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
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
import java.text.Bidi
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
    private val soften = GlProgram(Shaders.POINTS, Shaders.SOFTEN)
    private val lay = GlProgram(Shaders.LAY_POINTS, Shaders.LAY)
    private val swarm = GlProgram(Shaders.SWARM_POINTS, Shaders.SWARM)
    private val swarmCorner = swarm.getAttributeArrayLocationAndEnable("aCorner")
    private val swarmPicture = swarm.getUniformLocation("uPicture")
    private val swarmAlpha = swarm.getAttributeArrayLocationAndEnable("aAlpha")

    init {
        // Asking where they are turns them on, and some phones fail when another program draws while they are on and empty.
        GLES20.glDisableVertexAttribArray(swarmCorner)
        GLES20.glDisableVertexAttribArray(swarmAlpha)
    }

    /** The corners of a swarm, while it is drawn. */
    private var corners = GlUtil.createBuffer(FloatArray(0))

    /** One program for every change and effect that has been seen. */
    private val scenes = HashMap<Pair<Cut, Effect>, GlProgram>()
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
        listOf(soften, lay).forEach(::prepare)
        // Making them now is better than in the middle of the video.
        stage.project.clips.forEach { clip ->
            scene(Cut.NONE, clip.effect)
            scene(clip.cut, clip.effect)
        }
    }

    private fun prepare(program: GlProgram) = program.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)

    private fun scene(cut: Cut, effect: Effect) = scenes.getOrPut(cut to effect) { GlProgram(Shaders.POINTS, Shaders.scene(cut, effect)).also(::prepare) }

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
        val beat = beat(project, ms, since)
        val move = clip.motion.at(since / 1000f, clip.shownMs / 1000f, beat)
        val window = if (project.layout == Layout.FULL) project.frame.window(ratio) else Window.WHOLE
        val grade = project.look.grade
        val tint = project.tint.takeIf { it != 0 } ?: project.frame.tint.takeIf { it != 0 } ?: EFFECT_TINT
        val scene = scene(cut, clip.effect)
        // A program only has the values that its change and its effect use.
        fun set(name: String, vararg values: Float) = scene.setFloatsUniformIfPresent(name, values)
        fun set(name: String, values: Triple<Float, Float, Float>) = set(name, values.first, values.second, values.third)
        scene.use()
        listOf("uFrame" to texture, "uSoft" to soft[1].texture, "uKept" to kept.texture).forEachIndexed { unit, (name, picture) ->
            if (scene.getUniformLocation(name) >= 0) scene.setSamplerTexIdUniform(name, picture, unit)
        }
        set("uHasKept", if (keptFrom == index - 1) 1f else 0f)
        set("uRatio", ratio)
        set("uPictureRatio", picture.width.toFloat() / picture.height)
        set("uWindow", window.left, 1 - window.bottom, window.right, 1 - window.top)
        set("uRound", window.round)
        set("uWhole", if (clip.fill == Fill.BLUR) 1f else 0f)
        set("uFocus", clip.focus)
        set("uOnlySoft", if (project.layout == Layout.FULL) 0f else 1f)
        set("uBack", Color.red(tint) / 255f, Color.green(tint) / 255f, Color.blue(tint) / 255f, if (project.layout != Layout.FULL && project.tint != 0) 1f else 0f)
        set("uTint", Color.red(tint) / 255f, Color.green(tint) / 255f, Color.blue(tint) / 255f)
        set("uMove", move.scale, move.x, -move.y, move.turn * PI.toFloat() / 180)
        set("uLean", move.leanX, move.leanY)
        set("uLight", move.light)
        set("uDone", if (cut == Cut.NONE) 1f else since / cut.ms.toFloat())
        set("uTime", ms % 60_000 / 1000f)
        set("uSince", since / 1000f)
        set("uGone", (since / clip.shownMs.coerceAtLeast(1).toFloat()).coerceAtMost(1f))
        set("uBeat", beat)
        set("uGain", grade.gain)
        set("uShadows", grade.shadows)
        set("uLights", grade.lights)
        set("uTone", grade.contrast, grade.saturation, grade.lift, grade.glow)
        set("uDust", grade.corners, maxOf(project.grain, grade.grain * project.strength), grade.tape, 0f)
        set("uStrength", project.strength)
        scene.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    /** How many seconds ago the last beat was. Without a song, one comes every half a second. */
    private fun beat(project: Project, ms: Long, since: Long): Float = project.beats.lastOrNull { it <= ms }?.let { (ms - it) / 1000f } ?: (since % NO_SONG_BEAT_MS / 1000f)

    private fun sparks(project: Project, ms: Long, beat: Float) {
        val kind = project.sparks.kind ?: return
        kind.colors.forEachIndexed { at, color ->
            val tint = if (kind == Spark.BAR && project.tint != 0 && project.frame.tint == 0) project.tint else color
            val sheet = sheet(kind to tint) { painter.spark(kind, tint, if (kind in LARGE) 192 else 72) }
            draw(sheet, (at until kind.count step kind.colors.size).map { kind.place(it, ms / 1000f, ratio, beat) })
        }
    }

    private fun overlays(project: Project, index: Int, ms: Long) {
        val beat = beat(project, ms, ms)
        // What is drawn can stay see-through, but the video can't.
        GLES20.glColorMask(true, true, true, false)
        if (project.layout != Layout.FULL) cards(project, index, ms)
        // Bars belong to the sound and not to the picture, so no frame may hide them.
        if (project.sparks != Sparks.BARS) sparks(project, ms, beat)
        // Pictures that share the screen have no window, so only what lies along the edges goes with them.
        if (project.layout == Layout.FULL || project.frame.window(ratio) === Window.WHOLE) {
            draw(sheet(project.frame to project.tint) { painter.frame(project.frame, width, height, project.tint) }, Place(0.5f, 0.5f, 1f, 1f))
            if (project.frame == Frame.FINDER && ms % 1200 < 700) {
                val side = minOf(width, height) * 0.032f
                draw(sheet("light") { painter.light(48) }, Place(minOf(width, height) * 0.115f / width, minOf(width, height) * 0.133f / height, side / width, side / height))
            }
            if (project.frame == Frame.STORY) story(project, index, ms)
            if (project.frame == Frame.PLAYER) played(project, ms)
        }
        if (project.sparks == Sparks.BARS) sparks(project, ms, beat)
        project.words.forEach { words ->
            val time = project.time(words)
            if (ms !in time) return@forEach
            val since = ms - time.first
            val length = time.last + 1 - time.first
            val step = words.entry.step(painter.steps(words), since, length)
            // The place does not matter for how the words look.
            val sheet = sheet(words.copy(x = 0f, y = 0f, clip = null, fromMs = 0, toMs = 0) to step) { painter.words(words, step, width, height) }
            val rest = Place(words.x, words.y, sheet.width.toFloat() / width, sheet.height.toFloat() / height, fromRight = isRightToLeft(words.text))
            val (came, left) = if (words.entry == Entry.LINES) {
                val each = length / painter.steps(words).coerceAtLeast(1)
                since - (step - 1) * each to step * each - since
            } else {
                // Words stay to the end of the video.
                since to if (time.last + 1 >= project.lengthMs) LEAVE_MS.toLong() else length - since
            }
            draw(sheet, words.entry.place(rest, came, left, beat))
        }
        GLES20.glColorMask(true, true, true, true)
    }

    /** One line for every clip along the top, that fills while its clip is shown. */
    private fun story(project: Project, index: Int, ms: Long) {
        val count = project.clips.size
        val tint = if (project.tint == 0) Frame.STORY.tint else project.tint
        val bar = sheet("bar" to tint) { painter.bar(tint) }
        val gap = 0.012f
        val wide = (0.92f - gap * (count - 1)) / count
        val high = 0.0045f * minOf(ratio, 1f)
        for (i in 0 until count) {
            val left = 0.04f + i * (wide + gap)
            draw(bar, Place(left + wide / 2, 0.026f, wide, high, alpha = 0.38f))
            val part = if (i < index) 1f else if (i > index) 0f else ((ms - project.starts[i]) / project.clips[i].shownMs.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            if (part > 0) draw(bar, Place(left + wide * part / 2, 0.026f, wide * part, high))
        }
    }

    /** How much of the video has been played, on the line of [Frame.PLAYER]. */
    private fun played(project: Project, ms: Long) {
        val window = project.frame.window(ratio)
        val done = (window.right - window.left) * (ms.toFloat() / project.lengthMs.coerceAtLeast(1)).coerceIn(0f, 1f)
        val y = Frames.playerLine(ratio)
        val side = minOf(width, height).toFloat()
        val bar = sheet("bar" to -1) { painter.bar(-1) }
        if (done > 0) draw(bar, Place(window.left + done / 2, y, done, side * 0.01f / height))
        draw(sheet("dot") { painter.dot(48) }, Place(window.left + done, y, side * 0.03f / width, side * 0.03f / height))
    }

    private fun cards(project: Project, index: Int, ms: Long) {
        val cards = stage.cards
        val layout = project.layout
        val at = (index - 1 + ease((ms - project.starts[index]) / 550f)).coerceAtLeast(if (layout.passes) 0f else -1f)
        for (i in (if (layout.passes) index - 3..index + 3 else 0..index)) {
            val card = cards[i] ?: continue
            draw(sheet(card) { card }, layout.place(i, project.clips.size, ms - project.starts[i], ratio, card.width.toFloat() / card.height, at))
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
        lay.setFloatsUniform("uShown", floatArrayOf(place.shown * 1.1f, if (place.fromRight) 1f else 0f))
        lay.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    /** Draws one picture in many [places] at once. One after the other would take most of the time of a frame. */
    private fun draw(sheet: Sheet, places: List<Place>) {
        val seen = places.filter { it.alpha > 0.004f }
        if (sheet.texture == null || seen.isEmpty()) return
        if (corners.capacity() < seen.size * CORNERS.size * CORNER_FLOATS) corners = GlUtil.createBuffer(FloatArray(seen.size * CORNERS.size * CORNER_FLOATS))
        corners.clear()
        seen.forEach { place ->
            val turn = place.turn * PI.toFloat() / 180
            CORNERS.forEach { (x, y) ->
                val wide = x * place.width * ratio
                val high = y * place.height
                corners.put(place.x * 2 - 1 + (wide * cos(turn) + high * sin(turn)) / ratio).put(1 - place.y * 2 + high * cos(turn) - wide * sin(turn))
                    .put(x * 0.5f + 0.5f).put(0.5f - y * 0.5f).put(place.alpha.coerceAtMost(1f))
            }
        }
        GLES20.glBlendFunc(GLES20.GL_ONE, if (seen.first().shines) GLES20.GL_ONE else GLES20.GL_ONE_MINUS_SRC_ALPHA)
        swarm.use()
        GLES20.glUniform1i(swarmPicture, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sheet.texture)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        listOf(Triple(swarmCorner, 4, 0), Triple(swarmAlpha, 1, 4)).forEach { (attribute, size, from) ->
            corners.position(from)
            GLES20.glEnableVertexAttribArray(attribute)
            GLES20.glVertexAttribPointer(attribute, size, GLES20.GL_FLOAT, false, CORNER_FLOATS * Float.SIZE_BYTES, corners)
        }
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, seen.size * CORNERS.size)
        GLES20.glDisableVertexAttribArray(swarmCorner)
        GLES20.glDisableVertexAttribArray(swarmAlpha)
        GlUtil.checkGlError()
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
            (scenes.values + soften + lay + swarm).forEach(GlProgram::delete)
            (soft + kept).forEach(Canvas::delete)
            sheets.values.forEach { sheet -> sheet.texture?.let(GlUtil::deleteTexture) }
            sheets.clear()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private companion object {
        val WHOLE = floatArrayOf(1f, 1f)

        /** The two triangles that a picture is made of. */
        val CORNERS = listOf(-1f to -1f, 1f to -1f, -1f to 1f, -1f to 1f, 1f to -1f, 1f to 1f)

        /** Where a corner is, what part of the picture belongs there, and how much of it can be seen. */
        const val CORNER_FLOATS = 5

        /** Long enough for videos with few pictures a second. */
        const val KEEP_US = 260_000L
        const val SHORTEST_FRAME_US = 27_000L
        const val NO_SONG_BEAT_MS = 500L
        const val KEPT_SHEETS = 40

        /** What is so large on the screen that it needs a finer picture. */
        val LARGE = setOf(Spark.LEAK, Spark.CIRCLE, Spark.BALLOON, Spark.GLINT, Spark.BUTTERFLY, Spark.SMOKE)

        fun isRightToLeft(text: String): Boolean = Bidi(text, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).baseIsLeftToRight().not()
    }
}
