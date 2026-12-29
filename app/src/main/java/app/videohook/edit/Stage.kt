package app.videohook.edit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.opengl.GLES20
import android.os.SystemClock
import android.util.Log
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
import java.io.IOException
import java.text.Bidi
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Draws a whole [project]. It is one effect for all clips, so it lives as long as the video plays, and
 * can keep the last picture of a clip to change from it to the next one.
 *
 * Whatever does not change the clips themselves can be set while the video plays.
 *
 * @param startsUs when each clip begins, as exactly as the player counts it, and when the last one ends
 * @param cards photos that stay on the screen, by the index of their clip
 * @param bands what is heard of the song of a [SongPhoto]
 * @param smooth false leaves out pictures that come faster than anyone needs
 */
@OptIn(UnstableApi::class)
class Stage(
    @Volatile var project: Project, val startsUs: LongArray, @Volatile var cards: Map<Int, Bitmap>, val width: Int, val height: Int, val smooth: Boolean,
    @Volatile var bands: Bands? = null,
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = StageProgram(context, this)
}

/** Runs on the thread that owns the graphics context. */
@OptIn(UnstableApi::class)
private class StageProgram(private val context: Context, private val stage: Stage) : BaseGlShaderProgram(false, 1) {
    private val width = stage.width
    private val height = stage.height
    private val ratio = width.toFloat() / height
    private val painter = Painter(context)
    private val show by lazy { SongShow(painter, width, height) }
    private val soften = GlProgram(Shaders.POINTS, Shaders.SOFTEN)
    private val lay = GlProgram(Shaders.LAY_POINTS, Shaders.LAY)
    private val swarm = GlProgram(Shaders.SWARM_POINTS, Shaders.SWARM)
    private val dressing by lazy { GlProgram(Shaders.POINTS, Shaders.DRESS).also(::prepare) }

    /** For what lies over the clips: pictures and videos. */
    private val over by lazy { GlProgram(Shaders.LAY_POINTS, Shaders.LAYER).also(::prepare) }
    private val overPerson by lazy { GlProgram(Shaders.LAY_POINTS, Shaders.PERSON).also(::prepare) }
    private val readers = HashMap<String, Reading>()
    private val finder = lazy { PersonFinder(context) }
    private val masks = HashMap<String, PersonMask>()

    /** The clip after [Dress] was put on it, in the size that takes. */
    private var dressed: Canvas? = null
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
    private var input = Size.UNKNOWN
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

    /** [reader] is null while the file can't be read. */
    private class Reading {
        var reader: Reader? = null
        var used = 0L

        /** When that was tried last. */
        var triedAt = 0L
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
        input = Size(inputWidth, inputHeight)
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

    private fun draw(inputTexture: Int, us: Long) {
        val project = stage.project
        val starts = stage.startsUs
        // A clip's first picture can come a little early.
        val index = starts.indexOfLast { it <= us + 500 }.coerceIn(0, (project.clips.size - 1).coerceAtLeast(0))
        val ms = us / 1000
        val clip = project.clips.getOrNull(index) ?: return
        val output = IntArray(1).also { GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, it, 0) }[0]
        GLES20.glDisable(GLES20.GL_BLEND)
        project.layers.forEachIndexed { at, layer ->
            if (ms !in layer.atMs until layer.endMs) return@forEachIndexed
            if (layer.kind == Layer.Kind.VIDEO) read(at, layer, ms)
            if (layer.person) find(at, layer)
        }
        val texture = dress(clip.dress, inputTexture)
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

    /** Puts [dress] on the picture of a clip, and returns where it is. */
    private fun dress(dress: Dress, texture: Int): Int {
        picture = input
        if (dress == Dress.NONE) return texture
        val (wide, high) = if (dress.turns % 2 == 0) input.width to input.height else input.height to input.width
        val (width, height) = (wide * dress.crop.width).roundToInt().coerceAtLeast(2) to (high * dress.crop.height).roundToInt().coerceAtLeast(2)
        val canvas = dressed?.takeIf { it.width == width && it.height == height } ?: Canvas(width, height).also {
            dressed?.delete()
            dressed = it
        }
        GlUtil.focusFramebufferUsingCurrentContext(canvas.target, width, height)
        dressing.use()
        dressing.setSamplerTexIdUniform("uFrame", texture, 0)
        dressing.wear(dress)
        dressing.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        picture = Size(width, height)
        return canvas.texture
    }

    private fun GlProgram.wear(dress: Dress) {
        val from = dress.source()
        val colors = dress.tune.matrix().array
        setFloatsUniform("uFrom", floatArrayOf(from[0], from[1]))
        setFloatsUniform("uAcross", floatArrayOf(from[2], from[3], from[4], from[5]))
        // These run down the columns there.
        setFloatsUniform("uColors", FloatArray(16) { at -> if (at % 4 == 3 || at / 4 == 3) (if (at == 15) 1f else 0f) else colors[at % 4 * 5 + at / 4] })
        setFloatsUniform("uBase", floatArrayOf(colors[4] / 255, colors[9] / 255, colors[14] / 255))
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
        val window = if (project.layout == Layout.FULL && project.songPhoto?.scene?.isWhole != false) project.frame.window(ratio) else Window.WHOLE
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
        set("uOnlySoft", if (project.layout == Layout.FULL && project.songPhoto?.scene?.isWhole != false) 0f else 1f)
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
    private fun beat(project: Project, ms: Long, since: Long): Float = (if (project.songPhoto == null) project.beats else stage.bands?.hits ?: project.beats).lastOrNull { it <= ms }?.let { (ms - it) / 1000f } ?: (since % NO_SONG_BEAT_MS / 1000f)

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
        val song = project.songPhoto?.let { show.at(project, it, stage.cards, stage.bands, ms) }
        // What is drawn can stay see-through, but the video can't.
        GLES20.glColorMask(true, true, true, false)
        if (project.layout != Layout.FULL) cards(project, index, ms)
        song?.behind?.forEach(::draw)
        // People stand before what is in the air, and things behind it.
        if (project.songPhoto?.isDeep == false) song?.before?.forEach(::draw)
        // Bars belong to the sound and not to the picture, so no frame may hide them.
        if (project.sparks != Sparks.BARS) sparks(project, ms, beat)
        if (project.songPhoto?.isDeep == true) song?.before?.forEach(::draw)
        // Pictures that share the screen have no window, so only what lies along the edges goes with them.
        if (!project.blooms && (project.layout == Layout.FULL && project.songPhoto?.scene?.isWhole != false || project.frame.window(ratio) === Window.WHOLE)) {
            draw(sheet(project.frame to project.tint) { painter.frame(project.frame, width, height, project.tint) }, Place(0.5f, 0.5f, 1f, 1f))
            if (project.frame == Frame.FINDER && ms % 1200 < 700) {
                val side = minOf(width, height) * 0.032f
                draw(sheet("light") { painter.light(48) }, Place(minOf(width, height) * 0.115f / width, minOf(width, height) * 0.133f / height, side / width, side / height))
            }
            if (project.frame == Frame.STORY) story(project, index, ms)
            if (project.frame == Frame.PLAYER) played(project, ms)
        }
        if (project.sparks == Sparks.BARS) sparks(project, ms, beat)
        song?.written?.forEach(::draw)
        project.layers.forEachIndexed { at, layer -> if (ms in layer.atMs until layer.endMs) layer(at, layer, ms) }
        (project.words + listOfNotNull(project.saidAt(ms))).forEach { words ->
            val time = project.time(words)
            if (ms !in time) return@forEach
            val since = ms - time.first
            val length = time.last + 1 - time.first
            val step = words.entry.step(painter.steps(words), since, length)
            // The place does not matter for how the words look.
            val sheet = sheet(words.copy(x = 0f, y = 0f, turn = 0f, clip = null, fromMs = 0, toMs = 0, keys = emptyList()) to step) { painter.words(words, step, width, height) }
            val spot = words.keys.at(since, words.rest)
            val rest = Place(spot.x, spot.y, spot.size * sheet.width / width, spot.size * sheet.height / height, fromRight = isRightToLeft(words.text))
            val (came, left) = if (words.entry == Entry.LINES) {
                val each = length / painter.steps(words).coerceAtLeast(1)
                since - (step - 1) * each to step * each - since
            } else {
                // Words stay to the end of the video.
                since to if (time.last + 1 >= project.lengthMs) LEAVE_MS.toLong() else length - since
            }
            draw(sheet, words.entry.place(rest, came, left, beat).run { copy(turn = turn + spot.turn, alpha = alpha * spot.alpha) })
        }
        GLES20.glColorMask(true, true, true, true)
    }

    private fun nameOf(at: Int, layer: Layer) = "$at ${layer.address}"

    /** Gets the picture of a [layer] that is a video ready. */
    private fun read(at: Int, layer: Layer, ms: Long) {
        val reading = readers.getOrPut(nameOf(at, layer), ::Reading)
        reading.used = frames
        if (reading.reader == null && (!stage.smooth || SystemClock.elapsedRealtime() - reading.triedAt >= RETRY_MS)) {
            reading.reader = open(layer)
            reading.triedAt = SystemClock.elapsedRealtime()
        }
        val reader = reading.reader ?: return
        val us = layer.fromMs * 1000 + ((ms - layer.atMs) * 1000 * layer.speed).toLong()
        // Waiting holds up the clip below. While it is only watched, a picture that comes late is better.
        reader.show(us, if (!stage.smooth) SAVING_PATIENCE_MS else if (reader.hasPicture) WATCHING_PATIENCE_MS else FIRST_PATIENCE_MS)
    }

    /** The people in the picture of a [layer]. */
    private fun find(at: Int, layer: Layer) {
        val picture = pictureOf(at, layer) ?: return
        val mask = masks.getOrPut(nameOf(at, layer)) { PersonMask(finder.value) }
        mask.used = frames
        mask.follow(picture, readers[nameOf(at, layer)]?.reader?.pictureUs ?: 0, layer.shown, upsideDown = layer.kind != Layer.Kind.VIDEO, exact = !stage.smooth)
    }

    /** Null when there is none yet, or when its file is gone. */
    private fun pictureOf(at: Int, layer: Layer): Int? = if (layer.kind == Layer.Kind.VIDEO) {
        readers[nameOf(at, layer)]?.reader?.takeIf { it.hasPicture }?.picture
    } else {
        sheet(layer.kind to layer.address) { painter.layer(layer, minOf(width, height)) }.texture
    }

    private fun layer(at: Int, layer: Layer, ms: Long) {
        val spot = layer.spotAt(ms)
        if (spot.alpha <= 0.004f) return
        val video = layer.kind == Layer.Kind.VIDEO
        val texture = pictureOf(at, layer) ?: return
        val mask = if (layer.person) masks[nameOf(at, layer)]?.texture else null
        val over = if (mask == null) over else overPerson
        val dress = layer.shown
        val own = dress.ratio(layer.ratio)
        val (wide, high) = layer.size(spot, ratio)
        val turn = spot.turn * PI.toFloat() / 180
        val screen = layer.screen
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        over.use()
        over.setSamplerTexIdUniform("uPicture", texture, 0)
        mask?.let { over.setSamplerTexIdUniform("uMask", it, 1) }
        over.setFloatUniform("uFlipped", if (video) 0f else 1f)
        over.wear(dress)
        over.setFloatUniform("uAlpha", spot.alpha.coerceIn(0f, 1f))
        over.setFloatsUniform("uCut", floatArrayOf(own, 1f, layer.cutout.round * minOf(own, 1f)))
        over.setFloatsUniform("uScreen", if (screen == null) FloatArray(4) else floatArrayOf(Color.red(screen.color) / 255f, Color.green(screen.color) / 255f, Color.blue(screen.color) / 255f, 0.02f + screen.reach * 0.36f))
        over.setFloatUniform("uSoft", 0.01f + (screen?.soft ?: 0f) * 0.36f)
        over.setFloatsUniform("uPlace", floatArrayOf(spot.x * 2 - 1, 1 - spot.y * 2, wide, high))
        over.setFloatsUniform("uTurn", floatArrayOf(cos(turn), sin(turn)))
        over.setFloatUniform("uRatio", ratio)
        over.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GlUtil.checkGlError()
    }

    /** Phones lend out only a few video decoders at a time. Null when none is left, unless the layer is being saved, where it must not be missing. */
    private fun open(layer: Layer): Reader? {
        var tries = if (stage.smooth) 1 else 10
        while (true) {
            try {
                return Reader(context, layer.address, 2 * maxOf(width, height))
            } catch (e: IOException) {
                Log.w("Stage", "A layer can't be read", e)
                if (--tries == 0) return if (stage.smooth) null else throw VideoFrameProcessingException(e)
                Thread.sleep(300)
            }
        }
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

    private fun draw(piece: Piece) {
        val sheet = sheet(piece.key, piece.paint)
        if (piece.places.size == 1) draw(sheet, piece.places.first()) else draw(sheet, piece.places)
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
        // Phones have few decoders, so one goes back as soon as its layer is gone.
        readers.entries.removeAll { (_, reading) -> (frames - reading.used > 20).also { if (it) reading.reader?.release() } }
        masks.values.removeAll { mask -> (frames - mask.used > 20).also { if (it) mask.release() } }
        if (sheets.size <= KEPT_SHEETS) return
        sheets.entries.removeAll { (_, sheet) -> (frames - sheet.used > 90).also { if (it) sheet.texture?.let(GlUtil::deleteTexture) } }
    }

    override fun release() {
        super.release()
        try {
            readers.values.forEach { it.reader?.release() }
            readers.clear()
            masks.values.forEach(PersonMask::release)
            masks.clear()
            if (finder.isInitialized()) finder.value.release()
            (scenes.values + soften + lay + swarm).forEach(GlProgram::delete)
            (soft + kept + listOfNotNull(dressed)).forEach(Canvas::delete)
            sheets.values.forEach { sheet -> sheet.texture?.let(GlUtil::deleteTexture) }
            sheets.clear()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private companion object {
        val WHOLE = floatArrayOf(1f, 1f)

        /** Pictures begin at their top, and textures at their bottom. */

        const val FIRST_PATIENCE_MS = 700L
        const val WATCHING_PATIENCE_MS = 45L
        const val SAVING_PATIENCE_MS = 8_000L
        const val RETRY_MS = 1_000L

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
