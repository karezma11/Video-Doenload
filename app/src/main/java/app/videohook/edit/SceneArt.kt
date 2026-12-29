package app.videohook.edit

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

/** How wide the photo of a scene is for its height, and how it is cut. */
internal enum class Form { RECT, ROUND, HEART, ARCH }

internal val Scene.form: Form
    get() = when (this) {
        Scene.VINYL, Scene.DISC, Scene.GRAMOPHONE, Scene.NEON, Scene.RING, Scene.HEADPHONES, Scene.MOON, Scene.GLOBE -> Form.ROUND
        Scene.HEART -> Form.HEART
        Scene.ARCH -> Form.ARCH
        else -> Form.RECT
    }

/** The width of the photo as a part of its height. Null for scenes that have the photo as large as the video. */
internal val Scene.photoRatio: Float?
    get() = when (this) {
        Scene.COVER, Scene.FULL -> null
        Scene.PHONE -> 0.49f
        Scene.ARCH -> 0.72f
        Scene.GOLD -> 0.8f
        Scene.TV -> 1.18f
        Scene.CASSETTE -> 1.32f
        Scene.FILM -> 1.12f
        Scene.TICKET -> 1.24f
        Scene.CONCERT -> 1.45f
        else -> 1f
    }

/** [photo], which has the right shape already, cut out as [scene] shows it. */
internal fun Painter.cut(photo: Bitmap, scene: Scene): Bitmap = when (scene.form) {
    Form.ROUND -> rounded(photo, 0.5f)
    Form.HEART -> cut(photo, heart(1f))
    Form.ARCH -> cut(photo, arch(1f, photo.height.toFloat() / photo.width))
    Form.RECT -> rounded(photo, when (scene) {
        Scene.PLAYER, Scene.PAGE -> 0.06f
        Scene.TV -> 0.13f
        Scene.RADIO -> 0.08f
        Scene.PHONE -> 0.1f
        else -> 0f
    })
}

/** [shape] is as wide as 1. */
private fun cut(photo: Bitmap, shape: Path): Bitmap = createBitmap(photo.width, photo.height).also {
    val size = photo.width.toFloat()
    Canvas(it).drawPath(Path(shape).apply { transform(Matrix().apply { setScale(size, size) }) }, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) })
}

/** A window with a point at its top. */
internal fun arch(wide: Float, high: Float) = Path().apply {
    moveTo(0f, high)
    lineTo(0f, wide * 0.62f)
    cubicTo(0f, wide * 0.3f, wide * 0.32f, wide * 0.2f, wide * 0.5f, 0f)
    cubicTo(wide * 0.68f, wide * 0.2f, wide, wide * 0.3f, wide, wide * 0.62f)
    lineTo(wide, high)
    close()
}

/** Draws the [Scene] of [photo] at the moment [now]. [picture] is the photo, cut to its shape. When the video [isDeep], people stand before some of it. */
internal class SceneArt(private val painter: Painter, private val room: Room, private val photo: SongPhoto, private val picture: Bitmap?, private val now: Now, private val isDeep: Boolean = false) {
    private val w = room.w
    private val h = room.h
    private val side = room.side
    private val cx = room.cx
    private val cy = room.cy
    private val r = room.r
    private val scene = photo.scene
    private val tint = photo.color1
    private val pieces = ArrayList<Piece>()

    /** Waves are light, since all scenes are dark where they are. */
    val waveColor = if (Color.luminance(tint) > 0.22f) tint else blend(tint, Color.WHITE, 0.72f)

    /** The words of a page need all of its place. */
    val verse get() = if (scene == Scene.PAGE && photo.verse != Verse.NONE) Verse.PAGE else photo.verse

    private val card = Card()

    /** Where the parts of a player are. They need more room than a thing with a photo. */
    private inner class Card {
        private val tall = h > w * 1.5f
        private val square = h < w * 1.1f
        val half = if (room.isWide) 0.33f * h else w * if (tall) 0.35f else if (square) 0.18f else 0.225f
        val x = if (room.isWide) 0.25f * w else w / 2
        val y = h * if (room.isWide) 0.5f else if (tall) 0.315f else if (square) 0.235f else 0.235f
        val textX = if (room.isWide) 0.7f * w else w / 2
        val textRoom = if (room.isWide) 0.44f * w else if (tall) 0.72f * w else 0.7f * w
        val title = h * if (room.isWide) 0.22f else if (tall) 0.548f else if (square) 0.47f else 0.46f
        val singer = title + side * 0.056f
        val line = singer + side * 0.075f
        val buttons = line + side * 0.115f
        val bottom = buttons + side * 0.095f
        val ripple = if (room.isWide) 0.64f * h else bottom + (h - bottom) * if (tall) 0.2f else 0.26f
        val verse = if (room.isWide) 0.8f * h else bottom + (h - bottom) * if (tall) 0.56f else 0.68f
    }

    val rippleY = when (scene) {
        Scene.PLAYER -> card.ripple
        Scene.PAGE -> h * 0.93f
        Scene.FULL, Scene.COVER -> if (room.isWide) h * 0.66f else room.rippleY + side * 0.02f
        else -> room.rippleY
    }
    val verseY = when (scene) {
        Scene.PLAYER -> card.verse
        Scene.PAGE -> if (room.isWide) h * 0.5f else h * 0.52f
        Scene.FULL, Scene.COVER -> if (room.isWide) h * 0.85f else room.verseY
        else -> room.verseY
    }

    /** The middle of what waves go around, and how far it reaches. */
    val ring: Triple<Float, Float, Float> = when (scene) {
        Scene.RING -> Triple(cx, cy, r * 0.8f)
        Scene.GRAMOPHONE -> Triple(cx, cy - r * 0.26f, r * 0.8f)
        Scene.MOON -> Triple(cx, cy, r * 0.86f)
        Scene.GLOBE -> Triple(cx, cy - r * 0.12f, r * 0.84f)
        else -> Triple(cx, cy, r)
    }

    // Helpers

    /** A picture that is [wide] by [high] with its middle at [x] and [y]. [draw] begins at its top left. */
    private fun thing(name: String, x: Float, y: Float, wide: Float, high: Float, turn: Float = 0f, alpha: Float = 1f, shines: Boolean = false, scale: Float = 1f, draw: Canvas.() -> Unit) {
        pieces += Piece(listOf(scene, name, tint, wide.toInt(), high.toInt(), photo.title, photo.singer), listOf(Place(x / w, y / h, wide * scale / w, high * scale / h, turn, alpha, shines))) {
            createBitmap(wide.toInt().coerceAtLeast(1), high.toInt().coerceAtLeast(1)).also { Canvas(it).draw() }
        }
    }

    /** A picture as large as the video. */
    private fun full(name: String, alpha: Float = 1f, draw: Canvas.() -> Unit) = thing(name, w / 2, h / 2, w, h, alpha = alpha, draw = draw)

    private fun photo(x: Float, y: Float, wide: Float, high: Float, turn: Float = 0f) {
        val shown = picture ?: return
        pieces += Piece(shown, listOf(Place(x / w, y / h, wide / w, high / h, turn))) { shown }
    }

    private fun photos(places: List<RectF>) {
        val shown = picture ?: return
        pieces += Piece(shown, places.map { Place(it.centerX() / w, it.centerY() / h, it.width() / w, it.height() / h) }) { shown }
    }

    private fun Canvas.veil(alpha: Float, color: Int = 0xFF0C1012.toInt()) {
        drawColor(faint(color, alpha))
        // The corners are darker, so that the middle is looked at.
        drawRect(0f, 0f, w, h, filled(0).apply { shader = RadialGradient(w / 2, cy, max(w, h) * 0.75f, intArrayOf(0, 0, 0x90000000.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP) })
    }

    private fun Canvas.fall(vararg colors: Int) = drawRect(0f, 0f, w, h, filled(Color.BLACK).apply { shader = LinearGradient(0f, 0f, 0f, h, colors, null, Shader.TileMode.CLAMP) })

    private fun shadow(alpha: Int, blur: Float) = filled(Color.BLACK).apply { this.alpha = alpha; maskFilter = BlurMaskFilter(blur.coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL) }

    private fun type(face: Face, size: Float, color: Int, shaded: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = painter.face(face)
        textSize = size
        this.color = color
        if (shaded) setShadowLayer(size * 0.12f, 0f, size * 0.03f, 0x90000000.toInt())
    }

    /** One line of text with its middle at [x] and [y]. */
    private fun write(text: String, x: Float, y: Float, size: Float, color: Int, wide: Float, face: Face = photo.face, alpha: Float = 1f, shaded: Boolean = true, turn: Float = 0f) {
        if (text.isBlank()) return
        val picture = Labels.of(listOf(text, face, size, color, wide, shaded)) { label(text.trim(), type(face, size, color, shaded), wide) }
        pieces += Piece(picture, listOf(Place(x / w, y / h, picture.width / w, picture.height / h, turn, alpha))) { picture }
    }

    /** Draws one line of text into another picture. */
    private fun Canvas.line(text: String, x: Float, y: Float, size: Float, color: Int, wide: Float, face: Face = photo.face) {
        if (text.isBlank()) return
        val picture = label(text.trim(), type(face, size, color), wide)
        drawBitmap(picture, x - picture.width / 2f, y - picture.height / 2f, null)
    }

    private fun Canvas.round(rect: RectF, part: Float, paint: Paint) = drawRoundRect(rect, part, part, paint)

    private fun box(x: Float, y: Float, wide: Float, high: Float) = RectF(x - wide / 2, y - high / 2, x + wide / 2, y + high / 2)

    private fun collected(work: () -> Unit): List<Piece> {
        pieces.clear()
        work()
        return pieces.toList()
    }

    // What every scene is made of

    /** What hides the blurred photo behind everything, or makes it darker. */
    fun ground(): List<Piece> = collected {
        when (scene) {
            Scene.NEON -> full("ground") { bricks() }
            Scene.HEADPHONES -> full("ground") { fall(blend(tint, Color.BLACK, 0.35f), blend(tint, Color.BLACK, 0.78f)) }
            Scene.HEART -> full("ground") { fall(blend(tint, 0xFF3A0D1E.toInt(), 0.45f), blend(tint, 0xFF1E0812.toInt(), 0.86f)) }
            Scene.ARCH -> full("ground") { tiles() }
            Scene.MOON -> full("ground") { night() }
            Scene.GLOBE -> full("ground") { fall(0xFF23395B.toInt(), 0xFF4A6480.toInt(), 0xFF26364C.toInt()) }
            Scene.GOLD -> full("ground") { wall() }
            Scene.CONCERT -> full("ground") { fall(blend(tint, Color.BLACK, 0.82f), 0xFF050509.toInt()) }
            Scene.PAGE -> full("ground") {
                drawColor(faint(blend(tint, Color.BLACK, 0.25f), 0.8f))
                veil(0.12f)
            }

            Scene.FULL, Scene.COVER -> full("ground") {
                drawRect(0f, 0f, w, h, filled(Color.BLACK).apply { shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(if (scene == Scene.COVER) 0x66000000 else 0x26000000, 0, 0, if (room.isWide) 0x80000000.toInt() else 0x70000000, 0xD0000000.toInt()), floatArrayOf(0f, 0.28f, if (room.isWide) 0.32f else 0.5f, if (room.isWide) 0.5f else 0.76f, 1f), Shader.TileMode.CLAMP) })
            }

            Scene.POLAROID, Scene.TICKET -> full("ground") { veil(0.36f) }
            else -> full("ground") { veil(0.5f) }
        }
    }

    /** What stands behind the people when they move before the rest. */
    fun behindPeople(): List<Piece> = if (scene != Scene.COVER) emptyList() else collected(::masthead)

    fun things(): List<Piece> = collected {
        when (scene) {
            Scene.VINYL -> vinyl()
            Scene.SLEEVE -> sleeve()
            Scene.DISC -> disc()
            Scene.PLAYER -> player()
            Scene.PHONE -> phone()
            Scene.CASSETTE -> cassette()
            Scene.RADIO -> radio()
            Scene.TV -> television()
            Scene.GRAMOPHONE -> gramophone()
            Scene.POLAROID -> polaroid()
            Scene.NEON -> neon()
            Scene.RING -> circle()
            Scene.HEADPHONES -> headphones()
            Scene.HEART -> hearts()
            Scene.ARCH -> window()
            Scene.MOON -> moon()
            Scene.GLOBE -> globe()
            Scene.GOLD -> gold()
            Scene.FILM -> film()
            Scene.TICKET -> ticket()
            Scene.CONCERT -> concert()
            Scene.COVER -> if (!isDeep) masthead()
            Scene.FULL -> Unit
            Scene.PAGE -> page()
        }
    }

    /** Flowers on two corners of what holds the photo, since those in the corners of the video would cover the words. */
    fun blooms(): List<Piece> = collected {
        val size = 0.95f * r
        val (far, up) = when (scene) {
            Scene.HEART -> 0.62f * r to 0.6f * r
            Scene.GOLD -> 0.72f * r to 0.86f * r
            else -> 0.74f * r to 0.74f * r
        }
        for ((way, turn) in listOf(-1 to 0f, 1 to 180f)) thing("blooms", cx + way * far, cy + way * up, size, size, turn + 1.5f * sin(now.seconds * 0.8f)) {
            val (green, pale) = 0xFF7A9B76.toInt() to 0xFF9DB58F.toInt()
            for ((x, y, long, lean) in listOf(listOf(0.42f, 0.52f, 0.4f, 172f), listOf(0.52f, 0.42f, 0.4f, 96f), listOf(0.5f, 0.5f, 0.3f, 134f), listOf(0.34f, 0.5f, 0.34f, 205f), listOf(0.5f, 0.34f, 0.34f, 66f))) {
                leaf(x * size, y * size, long * size, lean, if (long > 0.35f) green else pale)
            }
            flower(size * 0.4f, size * 0.4f, size * 0.2f, 0xFFE9A0AE.toInt(), 12f)
            flower(size * 0.62f, size * 0.3f, size * 0.12f, 0xFFFBE3DD.toInt(), 40f, 5)
            flower(size * 0.28f, size * 0.62f, size * 0.13f, 0xFFCF7F93.toInt(), 25f)
        }
    }

    /** The names of the song and of who sings it, where the scene has no place of its own for them. */
    fun written(): List<Piece> = collected {
        when (scene) {
            Scene.PLAYER, Scene.PHONE, Scene.POLAROID, Scene.TICKET, Scene.PAGE, Scene.COVER -> Unit
            Scene.CASSETTE, Scene.GOLD -> write(photo.singer, room.textX, room.titleY + side * 0.02f, side * 0.046f, Color.WHITE, room.textRoom, alpha = 0.85f)
            Scene.FULL -> {
                val y = rippleY - side * 0.2f
                write(photo.title, room.textX, y, side * 0.062f, Color.WHITE, room.textRoom)
                write(photo.singer, room.textX, y + side * 0.07f, side * 0.038f, Color.WHITE, room.textRoom, alpha = 0.8f)
            }

            else -> {
                write(photo.title, room.textX, room.titleY, side * 0.058f, Color.WHITE, room.textRoom)
                write(photo.singer, room.textX, room.singerY, side * 0.038f, Color.WHITE, room.textRoom, alpha = 0.78f)
            }
        }
    }

    // Things that turn

    private fun Canvas.grooves(size: Float, label: Float) {
        val far = size / 2
        drawCircle(far, far, far * 0.995f, filled(0xFF121214.toInt()))
        for (i in 0 until 30) {
            val at = label + 0.03f + (0.95f - label) * i / 30
            drawCircle(far, far, far * at, stroked(faint(Color.WHITE, if (i % 7 == 3) 0.02f else 0.075f), size * 0.0016f))
        }
        drawCircle(far, far, far * 0.985f, stroked(faint(Color.WHITE, 0.16f), size * 0.004f))
        drawCircle(far, far, far * label, filled(tint))
    }

    /** The light on something round that turns stays where it is. */
    private fun Canvas.gleam(size: Float, inner: Float, strength: Float) {
        val far = size / 2
        val ring = Path().apply { addCircle(far, far, far * 0.985f, Path.Direction.CW); addCircle(far, far, far * inner, Path.Direction.CCW) }
        val light = faint(Color.WHITE, strength)
        drawPath(ring, filled(Color.WHITE).apply {
            shader = SweepGradient(far, far, intArrayOf(0, 0, light, 0, 0, 0, light, 0, 0), floatArrayOf(0f, 0.08f, 0.14f, 0.2f, 0.5f, 0.58f, 0.64f, 0.7f, 1f))
        })
    }

    private fun Canvas.hole(size: Float, part: Float) {
        drawCircle(size / 2, size / 2, size * part * 1.7f, filled(0x60000000))
        drawCircle(size / 2, size / 2, size * part, filled(0xFF0D0D0F.toInt()))
        drawCircle(size / 2, size / 2, size * part, stroked(0x70FFFFFF, size * 0.003f))
    }

    private fun under(name: String, x: Float, y: Float, wide: Float, high: Float, draw: Canvas.(Paint) -> Unit) {
        val blur = side * 0.035f
        thing("shadow $name", x, y + side * 0.018f, wide + 4 * blur, high + 4 * blur) { withTranslation(2 * blur, 2 * blur) { draw(shadow(150, blur)) } }
    }

    private fun vinyl() {
        val size = 2 * r
        val turn = now.seconds * 42 % 360
        under("disc", cx, cy, size, size) { drawCircle(r, r, r * 0.98f, it) }
        thing("disc", cx, cy, size, size, turn) { grooves(size, 0.66f) }
        photo(cx, cy, size * 0.615f, size * 0.615f, turn)
        thing("gleam", cx, cy, size, size) { gleam(size, 0.66f, 0.17f); hole(size, 0.016f) }
        // It is laid down at the beginning, follows the song to the middle, and is lifted at the end.
        val laid = ease(now.seconds / 0.9f) * ease((now.lengthMs - now.ms) / 700f)
        val long = r * 1.15f
        thing("arm", cx + r * 0.96f, cy - r * 0.84f, 2 * long * 1.06f, 2 * long * 1.06f, -13f + laid * (19f + 10f * now.done)) { arm(long) }
    }

    private fun Canvas.arm(long: Float) {
        val middle = long * 1.06f
        fun rod(shade: Paint) = drawPath(Path().apply { moveTo(middle, middle - long * 0.16f); lineTo(middle, middle + long * 0.7f); quadTo(middle, middle + long * 0.8f, middle - long * 0.05f, middle + long * 0.88f) }, shade)
        withTranslation(long * 0.02f, long * 0.03f) { rod(stroked(0x70000000, long * 0.05f).apply { maskFilter = BlurMaskFilter(long * 0.03f, BlurMaskFilter.Blur.NORMAL) }) }
        drawCircle(middle, middle, long * 0.15f, filled(0xFF2A2C31.toInt()))
        drawCircle(middle, middle, long * 0.15f, stroked(0x60FFFFFF, long * 0.012f))
        rod(stroked(0xFF9FA5AD.toInt(), long * 0.044f))
        rod(stroked(0xFFF2F4F6.toInt(), long * 0.016f))
        drawCircle(middle, middle, long * 0.075f, filled(0xFFD6D9DE.toInt()))
        drawRoundRect(middle - long * 0.055f, middle - long * 0.27f, middle + long * 0.055f, middle - long * 0.14f, long * 0.02f, long * 0.02f, filled(0xFFC3C7CD.toInt()))
        withRotation(24f, middle - long * 0.05f, middle + long * 0.88f) { round(box(middle - long * 0.05f, middle + long * 0.93f, long * 0.085f, long * 0.17f), long * 0.018f, filled(tint)) }
    }

    private fun sleeve() {
        val out = spring(now.seconds / 1.1f).coerceAtLeast(0f)
        val size = 1.44f * r
        val x = cx - 0.3f * r
        val far = 1.36f * r
        thing("disc", x + out * 0.62f * r, cy, far, far, now.seconds * 42 % 360) {
            grooves(far, 0.36f)
            // Without a mark nobody would see that it turns.
            drawArc(RectF(far * 0.36f, far * 0.36f, far * 0.64f, far * 0.64f), 20f, 70f, false, stroked(faint(Color.WHITE, 0.7f), far * 0.012f))
        }
        thing("gleam", x + out * 0.62f * r, cy, far, far) { gleam(far, 0.36f, 0.16f); hole(far, 0.018f) }
        under("sleeve", x, cy, size, size) { drawRect(0f, 0f, size, size, it) }
        photo(x, cy, size, size)
        thing("edge", x, cy, size, size) {
            drawRect(0f, 0f, size, size, stroked(0x40FFFFFF, size * 0.006f))
            drawRect(size * 0.965f, 0f, size, size, filled(0).apply { shader = LinearGradient(size * 0.965f, 0f, size, 0f, 0, 0x66000000, Shader.TileMode.CLAMP) })
            drawRect(0f, 0f, size * 0.03f, size, filled(faint(tint, 0.85f)))
        }
    }

    private fun disc() {
        val size = 1.96f * r
        under("disc", cx, cy, size, size) { drawCircle(size / 2, size / 2, size * 0.49f, it) }
        photo(cx, cy, size, size, now.seconds * 30 % 360)
        thing("gleam", cx, cy, size, size) {
            val far = size / 2
            val colors = intArrayOf(0x00FFFFFF, 0x50FF9AD5, 0x5096B8FF, 0x5088FFE0, 0x50FFF39A, 0x00FFFFFF, 0x00FFFFFF, 0x50FF9AD5, 0x5096B8FF, 0x5088FFE0, 0x00FFFFFF)
            drawCircle(far, far, far * 0.98f, filled(Color.WHITE).apply { shader = SweepGradient(far, far, colors, floatArrayOf(0f, 0.06f, 0.1f, 0.14f, 0.18f, 0.25f, 0.5f, 0.56f, 0.6f, 0.64f, 0.75f)) })
            drawCircle(far, far, far * 0.975f, stroked(faint(blend(tint, Color.WHITE, 0.5f), 0.75f), size * 0.012f))
            drawCircle(far, far, far * 0.25f, filled(0xB0E9EEF4.toInt()))
            drawCircle(far, far, far * 0.25f, stroked(faint(tint, 0.9f), size * 0.008f))
            drawCircle(far, far, far * 0.16f, stroked(0x80909AA6.toInt(), size * 0.004f))
            drawCircle(far, far, far * 0.09f, filled(0xFF16181C.toInt()))
        }
    }

    private fun circle() {
        val size = 1.6f * r * (1 + 0.025f * now.bass)
        thing("glow", cx, cy, 2.5f * r, 2.5f * r, alpha = 0.35f + 0.5f * now.bass) {
            drawCircle(width / 2f, width / 2f, width / 2f, filled(tint).apply { shader = RadialGradient(width / 2f, width / 2f, width / 2f, intArrayOf(faint(tint, 0.7f), faint(tint, 0.5f), 0), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP) })
        }
        photo(cx, cy, size, size)
        val wide = 1.6f * r
        thing("ring", cx, cy, wide * 1.04f, wide * 1.04f, scale = 1 + 0.025f * now.bass) { drawCircle(width / 2f, width / 2f, wide / 2, stroked(waveColor, wide * 0.018f)) }
    }

    private fun headphones() {
        val jump = -now.hit * r * 0.05f
        val turn = 3f * sin(now.seconds * 1.7f)
        val y = cy + r * 0.1f + jump
        val beat = 1 + 0.03f * now.bass
        for (i in 0..2) thing("sound", cx, y, 2.42f * r, 2.42f * r, alpha = ((now.bass - 0.18f * i) * 1.6f).coerceIn(0f, 0.8f), scale = 0.86f + 0.09f * i) {
            for (way in listOf(-28f, 152f)) drawArc(RectF(width * 0.02f, width * 0.02f, width * 0.98f, width * 0.98f), way, 56f, false, stroked(waveColor, width * 0.012f))
        }
        photo(cx, y, 1.42f * r * beat, 1.42f * r * beat, turn)
        thing("phones", cx, y, 2.1f * r, 2.1f * r, turn, scale = beat) {
            val middle = width / 2f
            val far = r * 0.8f
            val band = Path().apply { addArc(RectF(middle - far, middle - far, middle + far, middle + far), 196f, 148f) }
            drawPath(band, stroked(blend(tint, Color.BLACK, 0.45f), r * 0.15f))
            drawPath(band, stroked(tint, r * 0.1f))
            drawPath(band, stroked(faint(Color.WHITE, 0.35f), r * 0.02f))
            drawCircle(middle, middle, r * 0.71f, stroked(Color.WHITE, r * 0.03f))
            for (way in listOf(-1, 1)) {
                val x = middle + way * r * 0.8f
                round(box(x - way * r * 0.09f, middle + r * 0.04f, r * 0.15f, r * 0.46f), r * 0.07f, filled(0xFF24262C.toInt()))
                val cup = box(x + way * r * 0.04f, middle + r * 0.04f, r * 0.2f, r * 0.56f)
                round(cup, r * 0.09f, filled(tint).apply { shader = LinearGradient(cup.left, 0f, cup.right, 0f, blend(tint, Color.WHITE, 0.28f), blend(tint, Color.BLACK, 0.3f), Shader.TileMode.CLAMP) })
                round(box(cup.centerX(), cup.centerY(), r * 0.05f, r * 0.3f), r * 0.025f, filled(faint(Color.WHITE, 0.5f)))
            }
        }
    }

    // Machines

    private fun Canvas.controls(x: Float, y: Float, size: Float, color: Int, onColor: Int) {
        drawCircle(x, y, size, filled(color))
        for (way in listOf(-1, 1)) {
            round(box(x + way * size * 0.24f, y, size * 0.2f, size * 0.72f), size * 0.06f, filled(onColor))
            val from = x + way * size * 2.2f
            drawPath(Path().apply { moveTo(from - way * size * 0.4f, y - size * 0.42f); lineTo(from + way * size * 0.3f, y); lineTo(from - way * size * 0.4f, y + size * 0.42f); close() }, filled(color))
            round(box(from + way * size * 0.4f, y, size * 0.13f, size * 0.84f), size * 0.05f, filled(color))
        }
        withTranslation(x + size * 3.6f, y - size * 0.36f) { drawPath(heart(size * 0.76f), filled(0xFFE4576B.toInt())) }
        for (i in 0..2) drawLine(x - size * 4.3f, y + (i - 1) * size * 0.27f, x - size * 3.65f, y + (i - 1) * size * 0.27f, stroked(faint(color, 0.8f), size * 0.09f))
    }

    /** How much of the song has been played, between [left] and [right]. */
    private fun played(left: Float, right: Float, y: Float, color: Int, thick: Float = side * 0.009f) {
        val bar = "played bar" to color
        fun paint() = createBitmap(4, 4).also { it.eraseColor(color) }
        pieces += Piece(bar, listOf(Place((left + right) / 2 / w, y / h, (right - left) / w, thick / h, alpha = 0.3f)), ::paint)
        val at = left + (right - left) * now.done
        if (now.done > 0) pieces += Piece(bar, listOf(Place((left + at) / 2 / w, y / h, (at - left) / w, thick / h)), ::paint)
        pieces += Piece("played dot" to color, listOf(Place(at / w, y / h, thick * 2.7f / w, thick * 2.7f / h))) { createBitmap(40, 40).also { Canvas(it).drawCircle(20f, 20f, 18f, filled(color)) } }
    }

    private fun player() {
        val c = card
        val area = if (room.isWide) RectF(w * 0.04f, h * 0.08f, w * 0.96f, h * 0.92f) else RectF(w * 0.07f, c.y - c.half - w * 0.075f, w * 0.93f, c.bottom)
        val glass = if (tint == Color.WHITE) 0x2EFFFFFF else faint(tint, 0.42f)
        full("card") {
            round(area, side * 0.05f, filled(glass))
            round(area, side * 0.05f, stroked(0x40FFFFFF, side * 0.003f))
            round(RectF(c.x - c.half, c.y - c.half + side * 0.015f, c.x + c.half, c.y + c.half + side * 0.015f), side * 0.045f, shadow(120, side * 0.03f))
            controls(c.textX, c.buttons, side * 0.052f, Color.WHITE, 0xFF20272B.toInt())
        }
        val beat = 1 + 0.012f * now.bass
        photo(c.x, c.y, 2 * c.half * beat, 2 * c.half * beat)
        write(photo.title, c.textX, c.title, side * 0.052f, Color.WHITE, c.textRoom)
        write(photo.singer, c.textX, c.singer, side * 0.036f, Color.WHITE, c.textRoom, alpha = 0.75f)
        played(c.textX - c.textRoom / 2, c.textX + c.textRoom / 2, c.line, Color.WHITE)
        write(clock(now.ms), c.textX - c.textRoom / 2 + side * 0.035f, c.line + side * 0.034f, side * 0.026f, Color.WHITE, w, Face.READEX, 0.75f, shaded = false)
        write(clock(now.lengthMs), c.textX + c.textRoom / 2 - side * 0.035f, c.line + side * 0.034f, side * 0.026f, Color.WHITE, w, Face.READEX, 0.75f, shaded = false)
    }

    private fun phone() {
        val high = if (room.isWide) h * 0.9f else 2.45f * r
        val wide = high * 0.49f
        val edge = wide * 0.035f
        // It is higher than other things, so it begins higher too.
        val y = if (room.isWide) cy else cy + r * 0.04f
        under("phone", cx, y, wide + 2 * edge, high + 2 * edge) { round(RectF(0f, 0f, wide + 2 * edge, high + 2 * edge), wide * 0.15f, it) }
        thing("body", cx, y, wide + 2 * edge, high + 2 * edge) {
            val body = RectF(0f, 0f, width.toFloat(), height.toFloat())
            round(body, wide * 0.15f, filled(tint).apply { shader = LinearGradient(0f, 0f, body.right, body.bottom, blend(tint, Color.WHITE, 0.4f), blend(tint, Color.BLACK, 0.3f), Shader.TileMode.CLAMP) })
            body.inset(edge * 0.3f, edge * 0.3f)
            round(body, wide * 0.14f, filled(0xFF08090B.toInt()))
        }
        photo(cx, y, wide, high)
        thing("glass", cx, y, wide, high) {
            val glass = RectF(0f, 0f, wide, high)
            round(glass, wide * 0.1f, filled(Color.BLACK).apply { shader = LinearGradient(0f, 0f, 0f, high, intArrayOf(0x50000000, 0, 0, 0xE0000000.toInt()), floatArrayOf(0f, 0.16f, 0.5f, 0.9f), Shader.TileMode.CLAMP) })
            round(box(wide / 2, wide * 0.075f, wide * 0.3f, wide * 0.075f), wide * 0.04f, filled(0xFF08090B.toInt()))
            controls(wide / 2, high * 0.885f, wide * 0.075f, Color.WHITE, 0xFF15181B.toInt())
            line(photo.title, wide / 2, high * 0.715f, wide * 0.082f, Color.WHITE, wide * 0.9f)
            line(photo.singer, wide / 2, high * 0.765f, wide * 0.055f, 0xC8FFFFFF.toInt(), wide * 0.86f)
        }
        played(cx - wide * 0.41f, cx + wide * 0.41f, y + high * 0.312f, Color.WHITE, wide * 0.014f)
    }

    private fun cassette() {
        val (wide, high) = 1.56f * r to 1.18f * r
        val edge = 0.05f * r
        val y = cy - 0.36f * r
        under("print", cx, y, wide + 2 * edge, high + 2 * edge) { drawRect(0f, 0f, wide + 2 * edge, high + 2 * edge, it) }
        thing("print", cx, y, wide + 2 * edge, high + 2 * edge) { drawColor(0xFFFBF9F4.toInt()) }
        photo(cx, y, wide, high)
        val (long, tall) = 1.62f * r to 1.02f * r
        val below = cy + 0.56f * r
        under("tape", cx, below, long, tall) { round(RectF(0f, 0f, long, tall), r * 0.07f, it) }
        thing("tape", cx, below, long, tall) {
            val body = RectF(0f, 0f, long, tall)
            round(body, r * 0.07f, filled(0xFF23262B.toInt()).apply { shader = LinearGradient(0f, 0f, 0f, tall, 0xFF3A3E45.toInt(), 0xFF1C1E22.toInt(), Shader.TileMode.CLAMP) })
            round(body.apply { inset(r * 0.012f, r * 0.012f) }, r * 0.06f, stroked(0x40FFFFFF, r * 0.008f))
            for (x in listOf(0.045f, 0.955f)) for (at in listOf(0.075f, 0.925f)) drawCircle(long * x, tall * at, r * 0.024f, filled(0xFF7D838C.toInt()))
            val label = RectF(long * 0.08f, tall * 0.08f, long * 0.92f, tall * 0.74f)
            round(label, r * 0.04f, filled(0xFFF8F1DF.toInt()))
            for (i in 0..2) drawRect(label.left, label.bottom - tall * (0.2f - 0.055f * i), label.right, label.bottom - tall * (0.165f - 0.055f * i), filled(blend(tint, 0xFFC8506A.toInt(), i * 0.4f)))
            line(photo.title, long / 2, tall * 0.19f, r * 0.13f, 0xFF2A2E33.toInt(), label.width() * 0.96f, if (photo.face == Face.READEX) Face.RUQAA else photo.face)
            round(box(long / 2, tall * 0.44f, long * 0.56f, tall * 0.26f), tall * 0.13f, filled(0xFF17191D.toInt()))
            // How much tape is on each side.
            for ((x, size) in listOf(0.33f to 0.115f, 0.67f to 0.09f)) drawCircle(long * x, tall * 0.44f, tall * size, filled(0xFF5A4033.toInt()))
            drawPath(Path().apply { moveTo(long * 0.24f, tall); lineTo(long * 0.28f, tall * 0.82f); lineTo(long * 0.72f, tall * 0.82f); lineTo(long * 0.76f, tall); close() }, filled(0xFF15171A.toInt()))
            for (x in listOf(0.34f, 0.43f, 0.57f, 0.66f)) drawCircle(long * x, tall * 0.92f, r * 0.02f, filled(0xFF565B63.toInt()))
        }
        for (x in listOf(0.33f, 0.67f)) thing("reel", cx + long * (x - 0.5f), below - tall * 0.06f, tall * 0.17f, tall * 0.17f, now.seconds * 95 % 360) {
            val middle = width / 2f
            drawCircle(middle, middle, middle * 0.98f, filled(0xFFF4F4F2.toInt()))
            drawCircle(middle, middle, middle * 0.58f, filled(0xFF17191D.toInt()))
            for (i in 0 until 6) withRotation(i * 60f, middle, middle) { round(box(middle, middle * 0.5f, middle * 0.17f, middle * 0.36f), middle * 0.04f, filled(0xFFF4F4F2.toInt())) }
        }
    }

    private fun radio() {
        val (wide, high) = 1.94f * r to 1.5f * r
        val y = cy + 0.14f * r
        val shown = 0.98f * r
        val photoX = cx - 0.39f * r
        val photoY = y - 0.12f * r
        thing("antenna", cx + 0.42f * r, y - high / 2 - 0.12f * r, 1.1f * r, 0.42f * r) {
            drawLine(width * 0.92f, height * 0.96f, width * 0.06f, height * 0.12f, stroked(0xFFB9BEC5.toInt(), r * 0.022f))
            drawCircle(width * 0.06f, height * 0.12f, r * 0.028f, filled(0xFFE6E9ED.toInt()))
        }
        under("radio", cx, y, wide, high) { round(RectF(0f, 0f, wide, high), r * 0.16f, it) }
        thing("radio", cx, y, wide, high) {
            val body = RectF(0f, 0f, wide, high)
            round(body, r * 0.16f, filled(tint).apply { shader = LinearGradient(0f, 0f, 0f, high, blend(tint, Color.WHITE, 0.16f), blend(tint, Color.BLACK, 0.34f), Shader.TileMode.CLAMP) })
            withClip(Path().apply { addRoundRect(body, r * 0.16f, r * 0.16f, Path.Direction.CW) }) {
                // The grain of the wood.
                for (i in 0 until 17) {
                    val at = high * i / 16
                    drawPath(Path().apply { moveTo(0f, at); cubicTo(wide * 0.3f, at + r * 0.05f * chance(i), wide * 0.6f, at - r * 0.06f * chance(i + 20), wide, at + r * 0.03f) }, stroked(faint(Color.BLACK, 0.05f + 0.09f * chance(i + 40)), r * 0.008f))
                }
            }
            round(RectF(r * 0.05f, r * 0.05f, wide - r * 0.05f, high - r * 0.05f), r * 0.12f, stroked(faint(0xFFF0DDB0.toInt(), 0.7f), r * 0.012f))
            val x = wide / 2 - 0.39f * r
            round(box(x, high / 2 - 0.12f * r, shown + r * 0.09f, shown + r * 0.09f), r * 0.1f, filled(0xFFEBDDB8.toInt()))
            val grille = wide / 2 + 0.55f * r
            drawCircle(grille, high / 2 - 0.2f * r, r * 0.35f, filled(0xFF2A211B.toInt()))
            drawCircle(grille, high / 2 - 0.2f * r, r * 0.35f, stroked(0xFFEBDDB8.toInt(), r * 0.025f))
            // The numbers that the needle passes.
            val dial = box(x, high - r * 0.2f, shown + r * 0.09f, r * 0.17f)
            round(dial, r * 0.03f, filled(0xFFFFF3D0.toInt()))
            for (i in 0..20) drawLine(dial.left + dial.width() * (0.05f + 0.045f * i), dial.top + r * 0.03f, dial.left + dial.width() * (0.05f + 0.045f * i), dial.top + r * if (i % 5 == 0) 0.11f else 0.075f, stroked(0xFF5A4636.toInt(), r * 0.008f))
            for (i in listOf(-1, 1)) {
                val knob = grille + i * r * 0.2f
                drawCircle(knob, high - r * 0.32f, r * 0.13f, filled(0xFF3A2C22.toInt()))
                drawCircle(knob, high - r * 0.32f, r * 0.1f, filled(0xFFE3D2A4.toInt()).apply { shader = LinearGradient(0f, high - r * 0.45f, 0f, high - r * 0.2f, 0xFFF7ECCB.toInt(), 0xFFB79C66.toInt(), Shader.TileMode.CLAMP) })
                withRotation(if (i < 0) -40f else 25f, knob, high - r * 0.32f) { drawLine(knob, high - r * 0.4f, knob, high - r * 0.35f, stroked(0xFF3A2C22.toInt(), r * 0.02f)) }
            }
        }
        photo(photoX, photoY, shown, shown)
        thing("speaker", cx + 0.55f * r, y - 0.2f * r, 0.6f * r, 0.6f * r, scale = 0.94f + 0.12f * now.bass) {
            val middle = width / 2f
            drawCircle(middle, middle, middle * 0.98f, filled(0).apply { shader = RadialGradient(middle, middle, middle, 0xFF6A5747.toInt(), 0xFF30261E.toInt(), Shader.TileMode.CLAMP) })
            for (row in -5..5) for (column in -5..5) if (row * row + column * column < 27) drawCircle(middle + column * middle * 0.17f, middle + row * middle * 0.17f, middle * 0.05f, filled(0xFF17110D.toInt()))
        }
        val from = photoX - (shown + r * 0.09f) * 0.45f
        thing("needle", from + (shown + r * 0.09f) * 0.9f * now.done, y + high / 2 - r * 0.2f, r * 0.02f, r * 0.15f) { drawColor(0xFFD8322A.toInt()) }
    }

    private fun television() {
        val (wide, high) = 1.92f * r to 1.46f * r
        val y = cy + 0.1f * r
        val (shownWide, shownHigh) = 1.34f * r to 1.34f * r / 1.18f
        val x = cx - 0.2f * r
        thing("antenna", cx, y - high / 2 - r * 0.16f, 1.1f * r, 0.4f * r) {
            for (way in listOf(-1, 1)) {
                drawLine(width / 2f, height.toFloat(), width / 2f + way * width * 0.44f, height * 0.12f, stroked(0xFFC5CAD1.toInt(), r * 0.02f))
                drawCircle(width / 2f + way * width * 0.44f, height * 0.12f, r * 0.03f, filled(0xFFE9ECEF.toInt()))
            }
        }
        for (way in listOf(-1, 1)) thing("leg", cx + way * r * 0.62f, y + high / 2 + r * 0.07f, r * 0.1f, r * 0.2f, way * -14f) { round(RectF(0f, 0f, width.toFloat(), height.toFloat()), r * 0.03f, filled(0xFF3B2A20.toInt())) }
        under("tv", cx, y, wide, high) { round(RectF(0f, 0f, wide, high), r * 0.2f, it) }
        thing("tv", cx, y, wide, high) {
            val body = RectF(0f, 0f, wide, high)
            round(body, r * 0.2f, filled(tint).apply { shader = LinearGradient(0f, 0f, 0f, high, blend(tint, Color.WHITE, 0.2f), blend(tint, Color.BLACK, 0.3f), Shader.TileMode.CLAMP) })
            round(RectF(body).apply { inset(r * 0.03f, r * 0.03f) }, r * 0.18f, stroked(0x40FFFFFF, r * 0.012f))
            round(box(wide / 2 - r * 0.2f, high / 2, shownWide + r * 0.12f, shownHigh + r * 0.12f), r * 0.21f, filled(0xFF17191C.toInt()))
            val side = wide - r * 0.21f
            for (i in 0..1) {
                drawCircle(side, r * (0.3f + 0.3f * i), r * 0.115f, filled(0xFF2B2320.toInt()))
                drawCircle(side, r * (0.3f + 0.3f * i), r * 0.085f, filled(0xFFF0E3C4.toInt()))
                withRotation(if (i == 0) 35f else -50f, side, r * (0.3f + 0.3f * i)) { round(box(side, r * (0.3f + 0.3f * i), r * 0.03f, r * 0.15f), r * 0.01f, filled(0xFF2B2320.toInt())) }
            }
            for (i in 0..6) round(box(side, r * (0.86f + 0.06f * i), r * 0.22f, r * 0.022f), r * 0.01f, filled(0xFF2B2320.toInt()))
        }
        photo(x, y, shownWide, shownHigh)
        thing("glass", x, y, shownWide, shownHigh, alpha = 0.9f + 0.1f * sin(now.seconds * 19)) {
            withClip(Path().apply { addRoundRect(RectF(0f, 0f, shownWide, shownHigh), shownWide * 0.13f, shownWide * 0.13f, Path.Direction.CW) }) {
                val step = max(3f, side * 0.0065f)
                var at = 0f
                while (at < shownHigh) {
                    drawRect(0f, at, shownWide, at + step * 0.4f, filled(0x30000000))
                    at += step
                }
                drawRect(0f, 0f, shownWide, shownHigh, filled(0).apply { shader = RadialGradient(shownWide / 2, shownHigh / 2, shownWide * 0.72f, intArrayOf(0, 0, 0x90000000.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP) })
                drawPath(Path().apply { moveTo(shownWide * 0.08f, 0f); lineTo(shownWide * 0.42f, 0f); lineTo(shownWide * 0.16f, shownHigh); lineTo(-shownWide * 0.18f, shownHigh); close() }, filled(0x14FFFFFF))
            }
        }
        // A band of noise goes over the picture again and again.
        val part = now.seconds / 3.4f % 1f
        thing("noise", x, y + shownHigh * (part - 0.5f) * 0.9f, shownWide * 0.97f, shownHigh * 0.05f, alpha = 0.16f) { drawColor(Color.WHITE) }
    }

    private fun gramophone() {
        val beat = 1 + 0.03f * now.bass
        val hornX = cx
        val hornY = cy - 0.26f * r
        val foot = cy + 0.74f * r
        thing("box", cx, foot, 1.5f * r, 0.62f * r) {
            val wood = 0xFF6B3F26.toInt()
            drawOval(RectF(width * 0.12f, 0f, width * 0.88f, height * 0.42f), filled(0xFF141416.toInt()))
            drawOval(RectF(width * 0.2f, height * 0.05f, width * 0.8f, height * 0.35f), stroked(0x40FFFFFF, r * 0.008f))
            drawOval(RectF(width * 0.42f, height * 0.14f, width * 0.58f, height * 0.26f), filled(tint))
            val body = RectF(width * 0.1f, height * 0.3f, width * 0.9f, height * 0.88f)
            round(body, r * 0.03f, filled(wood).apply { shader = LinearGradient(0f, body.top, 0f, body.bottom, 0xFF8A5434.toInt(), 0xFF43261A.toInt(), Shader.TileMode.CLAMP) })
            round(RectF(width * 0.04f, height * 0.84f, width * 0.96f, height * 0.99f), r * 0.03f, filled(0xFF3A2015.toInt()))
            round(RectF(body).apply { inset(r * 0.06f, r * 0.05f) }, r * 0.02f, stroked(tint, r * 0.014f))
        }
        thing("neck", cx + r * 0.1f, cy + 0.38f * r, 1.1f * r, 0.7f * r) {
            val neck = Path().apply { moveTo(width * 0.2f, 0f); cubicTo(width * 0.3f, height * 0.7f, width * 0.55f, height * 0.75f, width * 0.86f, height * 0.7f); lineTo(width * 0.86f, height * 0.88f); cubicTo(width * 0.4f, height * 1.05f, width * 0.02f, height * 0.7f, width * 0.02f, 0f); close() }
            drawPath(neck, filled(tint).apply { shader = LinearGradient(0f, 0f, width.toFloat(), 0f, blend(tint, Color.WHITE, 0.4f), blend(tint, Color.BLACK, 0.45f), Shader.TileMode.CLAMP) })
        }
        thing("horn", hornX, hornY, 1.72f * r, 1.72f * r, scale = beat) {
            val middle = width / 2f
            for (i in 0 until 12) withRotation(i * 30f, middle, middle) {
                val petal = Path().apply { moveTo(middle, middle); cubicTo(middle - r * 0.34f, middle - r * 0.5f, middle - r * 0.3f, middle - r * 0.84f, middle, middle - r * 0.84f); cubicTo(middle + r * 0.3f, middle - r * 0.84f, middle + r * 0.34f, middle - r * 0.5f, middle, middle); close() }
                drawPath(petal, filled(tint).apply { shader = RadialGradient(middle, middle, r * 0.86f, intArrayOf(blend(tint, Color.BLACK, 0.6f), blend(tint, Color.BLACK, 0.3f), blend(tint, Color.WHITE, 0.45f), tint), floatArrayOf(0f, 0.62f, 0.86f, 1f), Shader.TileMode.CLAMP) })
                drawPath(petal, stroked(faint(blend(tint, Color.BLACK, 0.6f), 0.5f), r * 0.01f))
            }
            drawCircle(middle, middle, r * 0.6f, filled(blend(tint, Color.BLACK, 0.55f)))
        }
        photo(hornX, hornY, 1.12f * r * beat, 1.12f * r * beat)
        thing("rim", hornX, hornY, 1.2f * r, 1.2f * r, scale = beat) {
            drawCircle(width / 2f, width / 2f, r * 0.56f, stroked(blend(tint, Color.WHITE, 0.5f), r * 0.028f))
            drawCircle(width / 2f, width / 2f, r * 0.56f, filled(0).apply { shader = RadialGradient(width / 2f, width / 2f, r * 0.56f, intArrayOf(0, 0, 0x80000000.toInt()), floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP) })
        }
    }

    // Prints and frames

    private fun polaroid() {
        val (wide, high) = 1.56f * r to 1.92f * r
        val shown = 1.38f * r
        val turn = -2.5f + 1.3f * sin(now.seconds * 0.9f)
        under("back", cx, cy, wide, high) { withRotation(5f, wide / 2, high / 2) { drawRect(0f, 0f, wide, high, it) } }
        thing("back", cx + r * 0.05f, cy + r * 0.02f, wide, high, 6.5f - 0.8f * sin(now.seconds * 0.7f)) { drawColor(blend(tint, 0xFF8A8175.toInt(), 0.35f)) }
        thing("print", cx, cy, wide, high, turn) {
            drawColor(tint)
            drawRect(0f, 0f, wide, high, stroked(0x28000000, r * 0.01f))
            line(photo.title, wide / 2, high - r * 0.28f, r * 0.16f, 0xFF2B2B2E.toInt(), wide * 0.92f, if (photo.face == Face.READEX) Face.RUQAA else photo.face)
            line(photo.singer, wide / 2, high - r * 0.105f, r * 0.08f, 0xFF77716A.toInt(), wide * 0.9f)
        }
        // The photo turns with the print around the same middle.
        val up = high / 2 - (wide - shown) / 2 - shown / 2
        val angle = turn * PI.toFloat() / 180
        photo(cx + up * sin(angle), cy - up * cos(angle), shown, shown, turn)
        val top = high / 2
        thing("tape", cx + top * sin(angle), cy - top * cos(angle), r * 0.5f, r * 0.15f, turn - 3f) { drawColor(0xB8F1E3B4.toInt()) }
    }

    private fun gold() {
        val high = 1.56f * r
        val wide = high * 0.8f
        val edge = 0.2f * r
        val y = cy - 0.08f * r
        under("frame", cx, y, wide + 2 * edge, high + 2 * edge) { drawRect(0f, 0f, wide + 2 * edge, high + 2 * edge, it) }
        photo(cx, y, wide, high)
        thing("frame", cx, y, wide + 2 * edge, high + 2 * edge) {
            for (i in 0 until 5) {
                val inset = edge * (0.1f + 0.2f * i)
                val light = i % 2 == 0
                drawRect(inset, inset, width - inset, height - inset, stroked(tint, edge * 0.21f).apply {
                    strokeJoin = Paint.Join.MITER
                    shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), intArrayOf(blend(tint, Color.WHITE, if (light) 0.6f else 0.15f), blend(tint, Color.BLACK, if (light) 0.25f else 0.5f), blend(tint, Color.WHITE, if (light) 0.4f else 0f)), null, Shader.TileMode.CLAMP)
                })
            }
            for (x in listOf(0f, 1f)) for (at in listOf(0f, 1f)) flower(edge * 0.55f + x * (width - edge * 1.1f), edge * 0.55f + at * (height - edge * 1.1f), edge * 0.62f, blend(tint, Color.WHITE, 0.25f), petals = 8)
        }
        if (photo.title.isNotBlank()) thing("plate", cx, y + high / 2 + edge + r * 0.17f, 0.96f * r, 0.21f * r) {
            round(RectF(0f, 0f, width.toFloat(), height.toFloat()), r * 0.02f, filled(tint).apply { shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), blend(tint, Color.WHITE, 0.45f), blend(tint, Color.BLACK, 0.2f), Shader.TileMode.CLAMP) })
            line(photo.title, width / 2f, height / 2f, r * 0.1f, 0xFF33240E.toInt(), width * 0.94f)
        }
    }

    private fun film() {
        val high = 1.2f * r
        val wide = high * 1.12f
        val pitch = wide + 0.09f * r
        val strip = high + 0.44f * r
        val shift = now.seconds * r * 0.13f % pitch
        val reach = (w / pitch / 2).toInt() + 2
        val places = (-reach..reach).map { cx + it * pitch - shift }
        full("back") { drawRect(0f, cy - strip / 2, w, cy + strip / 2, filled(0xFF0B0C0E.toInt())) }
        // The holes go by with the photos, so that all of it is one strip.
        pieces += Piece(listOf(scene, "holes", tint, w.toInt()), places.map { Place(it / w, cy / h, pitch / w, strip / h) }) {
            createBitmap(pitch.toInt() + 1, strip.toInt()).also { sheet ->
                Canvas(sheet).run {
                    drawColor(tint)
                    val step = pitch / 7
                    for (i in 0 until 7) for (y in listOf(0.11f * r, strip - 0.11f * r)) round(box(step * (i + 0.5f), y, step * 0.5f, r * 0.12f), r * 0.02f, filled(0xFFD9DDE0.toInt()))
                }
            }
        }
        photos(places.map { box(it, cy, wide, high) })
        full("shade") {
            drawRect(0f, cy - strip / 2, w, cy + strip / 2, filled(0).apply { shader = LinearGradient(0f, 0f, w, 0f, intArrayOf(0xA0000000.toInt(), 0, 0, 0xA0000000.toInt()), floatArrayOf(0f, 0.2f, 0.8f, 1f), Shader.TileMode.CLAMP) })
        }
    }

    private fun ticket() {
        val (wide, high) = 1.46f * r to 2.1f * r
        val shown = 1.26f * r
        val turn = 1.6f * sin(now.seconds * 0.8f)
        val tear = high * 0.74f
        fun outline() = Path().apply {
            addRoundRect(RectF(0f, 0f, wide, high), r * 0.07f, r * 0.07f, Path.Direction.CW)
            for (x in listOf(0f, wide)) op(Path().apply { addCircle(x, tear, r * 0.085f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
        }
        under("ticket", cx, cy, wide, high) { drawPath(outline(), it) }
        thing("ticket", cx, cy, wide, high, turn) {
            val dark = if (isLight(tint)) 0xFF2A2522.toInt() else Color.WHITE
            drawPath(outline(), filled(tint))
            var x = r * 0.14f
            while (x < wide - r * 0.12f) {
                drawCircle(x, tear, r * 0.011f, filled(faint(dark, 0.55f)))
                x += r * 0.05f
            }
            line(photo.title, wide / 2, r * 1.27f, r * 0.15f, dark, wide * 0.9f)
            line(photo.singer, wide / 2, r * 1.43f, r * 0.09f, faint(dark, 0.7f), wide * 0.9f)
            bars(wide * 0.12f, tear + r * 0.13f, wide * 0.76f, r * 0.28f, dark)
        }
        val up = high / 2 - r * 0.1f - shown / 1.24f / 2
        val angle = turn * PI.toFloat() / 180
        photo(cx + up * sin(angle), cy - up * cos(angle), shown, shown / 1.24f, turn)
    }

    /** The lines that shops read. */
    private fun Canvas.bars(left: Float, top: Float, wide: Float, high: Float, color: Int) {
        var x = left
        var i = 0
        while (x < left + wide) {
            val thick = wide * (0.006f + 0.016f * chance(i * 3 + 1))
            drawRect(x, top, minOf(x + thick, left + wide), top + high, filled(color))
            x += thick + wide * (0.006f + 0.012f * chance(i * 3 + 2))
            i++
        }
    }

    private fun page() {
        val size = side * if (room.isWide) 0.24f else 0.2f
        val edge = side * 0.07f
        val y = if (room.isWide) h * 0.2f else edge + size / 2 + if (h > w * 1.5f) h * 0.05f else 0f
        // Names begin beside the photo where people begin to read.
        val fromRight = SongShow.isFromRight(photo.title.ifBlank { photo.singer })
        val x = if (room.isWide) cx else if (fromRight) w - edge - size / 2 else edge + size / 2
        photo(x, if (room.isWide) h * 0.4f else y, if (room.isWide) r * 1.3f else size, if (room.isWide) r * 1.3f else size)
        if (room.isWide) {
            write(photo.title, cx, h * 0.78f, side * 0.055f, Color.WHITE, w * 0.4f)
            return write(photo.singer, cx, h * 0.85f, side * 0.036f, Color.WHITE, w * 0.4f, alpha = 0.75f)
        }
        val wide = w - size - 2.6f * edge
        for ((text, at, high) in listOf(Triple(photo.title, y - side * 0.032f, side * 0.052f), Triple(photo.singer, y + side * 0.04f, side * 0.036f))) {
            if (text.isBlank()) continue
            val color = if (at < y) Color.WHITE else 0xC0FFFFFF.toInt()
            val sheet = Labels.of(listOf(text, photo.face, high, color, wide, true)) { label(text.trim(), type(photo.face, high, color, true), wide) }
            val begin = if (fromRight) w - 1.4f * edge - size - sheet.width / 2f else 1.4f * edge + size + sheet.width / 2f
            pieces += Piece(sheet, listOf(Place(begin / w, at / h, sheet.width / w, sheet.height / h))) { sheet }
        }
    }

    /** The name of a magazine and what stands on its first page. */
    private fun masthead() {
        val title = photo.title.trim()
        if (title.isNotEmpty()) {
            // As large as the page is wide.
            val sample = type(photo.face, 100f, tint).measureText(title).coerceAtLeast(1f)
            val size = (100f * w * 0.86f / sample).coerceIn(side * 0.07f, side * 0.24f)
            // Only a title that is too long even in the smallest letters ends with dots.
            write(title, w / 2, h * 0.075f + size * 0.62f, size, tint, if (sample * size / 100f > w * 0.9f) w * 0.98f else w * 1.3f)
        }
        full("lines") {
            val edge = side * 0.06f
            drawLine(edge, h * 0.055f, w - edge, h * 0.055f, stroked(faint(Color.WHITE, 0.8f), side * 0.003f))
            line(photo.singer, w / 2, h * 0.033f, side * 0.032f, Color.WHITE, w * 0.8f)
            val code = RectF(edge, h * 0.6f, edge + side * 0.19f, h * 0.6f + side * 0.105f)
            drawRect(code, filled(Color.WHITE))
            bars(code.left + side * 0.012f, code.top + side * 0.012f, code.width() - side * 0.024f, code.height() - side * 0.03f, 0xFF15181B.toInt())
        }
    }

    // Light and night

    private fun Canvas.bricks() {
        fall(0xFF241C2B.toInt(), 0xFF141019.toInt())
        val high = side * 0.06f
        val wide = high * 2.5f
        for (row in 0..(h / high).toInt()) for (column in -1..(w / wide).toInt() + 1) {
            val x = (column + if (row % 2 == 0) 0f else 0.5f) * wide
            val shade = blend(0xFF33283D.toInt(), 0xFF211A29.toInt(), chance(row * 31 + column))
            drawRoundRect(x + high * 0.05f, (row + 0.05f) * high, x + wide - high * 0.05f, (row + 0.95f) * high, high * 0.06f, high * 0.06f, filled(shade))
        }
        drawRect(0f, 0f, w, h, filled(0).apply { shader = RadialGradient(cx, cy, max(w, h) * 0.6f, intArrayOf(faint(tint, 0.3f), 0x30000000, 0xD0000000.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP) })
    }

    private fun neon() {
        // It flickers when it is turned on, and then burns with the music.
        val on = if (now.seconds < 0.9f) (if (floor(now.seconds * 14) % 3 == 1f) 0.25f else 0.85f) else 0.72f + 0.28f * now.bass
        val size = 1.5f * r
        photo(cx, cy, size, size)
        val other = blend(tint, 0xFF38C8FF.toInt(), 0.8f)
        fun tube(name: String, far: Float, color: Int, turn: Float, alpha: Float, vararg parts: Pair<Float, Float>) = thing(name, cx, cy, 2.3f * r, 2.3f * r, turn, alpha) {
            val middle = width / 2f
            val oval = RectF(middle - far, middle - far, middle + far, middle + far)
            for ((from, sweep) in parts) {
                drawArc(oval, from, sweep, false, stroked(faint(color, 0.75f), r * 0.1f).apply { maskFilter = BlurMaskFilter(r * 0.07f, BlurMaskFilter.Blur.NORMAL) })
                drawArc(oval, from, sweep, false, stroked(color, r * 0.036f))
                drawArc(oval, from, sweep, false, stroked(blend(color, Color.WHITE, 0.8f), r * 0.015f))
            }
        }
        tube("inner", r * 0.8f, tint, 0f, on, 0f to 360f)
        tube("outer", r * 0.92f, other, now.seconds * 14 % 360, on, 10f to 95f, 130f to 95f, 250f to 95f)
    }

    private fun hearts() {
        val beat = 1 + 0.05f * now.hit + 0.02f * now.bass
        val size = 1.8f * r
        thing("glow", cx, cy, 2.6f * r, 2.6f * r, alpha = 0.45f + 0.5f * now.bass) {
            withTranslation(r * 0.4f, r * 0.4f) { drawPath(heart(size), filled(tint).apply { maskFilter = BlurMaskFilter(r * 0.2f, BlurMaskFilter.Blur.NORMAL) }) }
        }
        photo(cx, cy, size * beat, size * beat)
        thing("edge", cx, cy, size * 1.08f, size * 1.08f, scale = beat) {
            withTranslation(size * 0.04f, size * 0.04f) {
                drawPath(heart(size), stroked(Color.WHITE, size * 0.022f))
                drawPath(heart(size), stroked(faint(tint, 0.5f), size * 0.007f))
            }
        }
    }

    private fun Canvas.tiles() {
        fall(blend(tint, Color.WHITE, 0.06f), blend(tint, Color.BLACK, 0.5f))
        val gold = 0xFFE3C074.toInt()
        val tile = side / 5
        for (row in -1..(h / tile).toInt() + 1) for (column in -1..(w / tile).toInt() + 1) {
            val x = (column + 0.5f) * tile
            val y = (row + 0.5f) * tile
            for (turn in listOf(0f, 45f)) withRotation(turn, x, y) { drawRect(x - tile * 0.34f, y - tile * 0.34f, x + tile * 0.34f, y + tile * 0.34f, stroked(faint(gold, 0.16f), side * 0.0028f)) }
            drawPath(star(x, y, tile * 0.2f, 8, 0.62f), stroked(faint(gold, 0.13f), side * 0.0022f))
        }
        drawRect(0f, 0f, w, h, filled(0).apply { shader = RadialGradient(cx, cy, r * 1.7f, faint(0xFFF7D58A.toInt(), 0.26f), 0, Shader.TileMode.CLAMP) })
    }

    private fun window() {
        val high = 1.86f * r
        val wide = high * 0.72f
        photo(cx, cy, wide, high)
        val edge = r * 0.15f
        thing("arch", cx, cy, wide + 2 * edge, high + 2 * edge) {
            val gold = 0xFFE3C074.toInt()
            fun metal(width: Float) = stroked(gold, width).apply { shader = LinearGradient(0f, 0f, wide, high, intArrayOf(0xFFF8E7B4.toInt(), 0xFFB98A35.toInt(), 0xFFF3DB98.toInt(), 0xFFA87A2B.toInt()), null, Shader.TileMode.CLAMP) }
            withTranslation(edge, edge) {
                drawPath(arch(wide, high), stroked(0x90000000.toInt(), r * 0.09f).apply { maskFilter = BlurMaskFilter(r * 0.05f, BlurMaskFilter.Blur.NORMAL) })
                drawPath(arch(wide, high), metal(r * 0.06f))
                drawPath(arch(wide, high), stroked(faint(blend(tint, Color.BLACK, 0.4f), 0.8f), r * 0.012f))
            }
            withTranslation(edge * 0.35f, edge * 0.3f) { drawPath(arch(wide + 1.3f * edge, high + 1.35f * edge), metal(r * 0.018f)) }
        }
    }

    private fun Canvas.night() {
        fall(0xFF0B1330.toInt(), 0xFF2A2452.toInt(), 0xFF4A3466.toInt())
        for (i in 0 until 130) {
            val size = side * (0.0012f + 0.0026f * chance(i * 5))
            drawCircle(w * chance(i * 5 + 1), h * chance(i * 5 + 2) * 0.95f, size, filled(faint(Color.WHITE, 0.3f + 0.65f * chance(i * 5 + 3))))
        }
    }

    private fun moon() {
        val size = 1.64f * r
        thing("glow", cx, cy, 2.7f * r, 2.7f * r, alpha = 0.75f + 0.25f * now.bass) {
            val middle = width / 2f
            drawCircle(middle, middle, middle, filled(tint).apply { shader = RadialGradient(middle, middle, middle, intArrayOf(faint(tint, 0.85f), faint(tint, 0.42f), 0), floatArrayOf(0.55f, 0.66f, 1f), Shader.TileMode.CLAMP) })
        }
        photo(cx, cy, size, size)
        thing("shade", cx, cy, size, size) {
            val middle = size / 2
            withClip(Path().apply { addCircle(middle, middle, middle, Path.Direction.CW) }) {
                drawPaint(filled(0).apply { shader = RadialGradient(middle * 1.36f, middle * 0.72f, size * 0.86f, intArrayOf(0, 0, 0xB00B1330.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP) })
            }
            drawCircle(middle, middle, middle * 0.985f, stroked(faint(tint, 0.9f), size * 0.012f))
        }
        for (i in 0..1) {
            val way = if (i == 0) 1 else -1
            thing("cloud $i", cx + way * r * (0.5f + 0.05f * sin(now.seconds * 0.5f + i * 2)), cy + r * (0.72f + 0.16f * i), 1.3f * r, 0.5f * r, alpha = 0.92f) {
                val white = filled(0xFFE9E6F5.toInt()).apply { shader = LinearGradient(0f, 0f, 0f, height.toFloat(), 0xFFFDFCFF.toInt(), 0xFFA9A2CF.toInt(), Shader.TileMode.CLAMP) }
                for ((x, y, far) in listOf(Triple(0.2f, 0.66f, 0.28f), Triple(0.4f, 0.46f, 0.42f), Triple(0.62f, 0.54f, 0.36f), Triple(0.82f, 0.7f, 0.25f))) drawCircle(width * x, height * y, height * far, white)
                round(RectF(width * 0.1f, height * 0.62f, width * 0.92f, height * 0.94f), height * 0.16f, white)
            }
        }
    }

    private fun globe() {
        val size = 1.68f * r
        val y = cy - 0.12f * r
        thing("base", cx, cy + 0.79f * r, 1.36f * r, 0.4f * r) {
            val body = Path().apply { moveTo(width * 0.14f, 0f); lineTo(width * 0.86f, 0f); lineTo(width * 0.98f, height * 0.9f); quadTo(width * 0.5f, height * 1.08f, width * 0.02f, height * 0.9f); close() }
            drawPath(body, filled(tint).apply { shader = LinearGradient(0f, 0f, width.toFloat(), 0f, intArrayOf(blend(tint, Color.BLACK, 0.4f), blend(tint, Color.WHITE, 0.2f), blend(tint, Color.BLACK, 0.45f)), null, Shader.TileMode.CLAMP) })
            for (at in listOf(0.16f, 0.72f)) drawLine(width * (0.12f - at * 0.1f), height * at, width * (0.88f + at * 0.1f), height * at, stroked(0xFFE3C074.toInt(), r * 0.02f))
        }
        photo(cx, y, size * 0.97f, size * 0.97f)
        val flake = createFlakes(y, size * 0.47f)
        pieces += Piece("flake", flake) { createBitmap(24, 24).also { Canvas(it).drawCircle(12f, 12f, 11f, filled(Color.WHITE)) } }
        thing("glass", cx, y, size, size) {
            val middle = size / 2
            drawCircle(middle, middle, middle * 0.985f, filled(0).apply { shader = RadialGradient(middle, middle, middle, intArrayOf(0, 0x10FFFFFF, 0x6EDCEBFA), floatArrayOf(0f, 0.8f, 1f), Shader.TileMode.CLAMP) })
            drawCircle(middle, middle, middle * 0.98f, stroked(0xB0FFFFFF.toInt(), size * 0.008f))
            withClip(Path().apply { addCircle(middle, middle, middle * 0.95f, Path.Direction.CW) }) {
                drawOval(RectF(middle * 0.1f, size * 0.82f, middle * 1.9f, size * 1.2f), filled(0xD8FFFFFF.toInt()))
            }
            withRotation(-35f, middle, middle) { drawArc(RectF(middle * 0.17f, middle * 0.17f, middle * 1.83f, middle * 1.83f), 235f, 60f, false, stroked(0x90FFFFFF.toInt(), size * 0.028f)) }
        }
    }

    /** Snow that never leaves the glass, and flies up when the drums are hit. */
    private fun createFlakes(y: Float, far: Float): List<Place> = List(46) { i ->
        val speed = 0.1f + 0.1f * chance(i * 4)
        val down = ((chance(i * 4 + 1) + now.seconds * speed) % 1f) * 2 - 1
        val across = (chance(i * 4 + 2) * 2 - 1) * 0.92f + 0.05f * sin(now.seconds * 1.3f + i)
        val inside = 1 - (across * across + down * down)
        val size = side * (0.006f + 0.008f * chance(i * 4 + 3))
        Place((cx + across * far) / w, (y + down * far - now.hit * far * 0.05f) / h, size / w, size / h, alpha = (inside * 6).coerceIn(0f, 0.95f))
    }

    private fun Canvas.wall() {
        val paper = 0xFF22352F.toInt()
        fall(blend(paper, Color.WHITE, 0.05f), blend(paper, Color.BLACK, 0.45f))
        val step = side * 0.09f
        for (i in 0..(w / step).toInt()) drawRect(i * step, 0f, i * step + step / 2, h, filled(0x0AFFFFFF))
        // The lamp above the painting.
        drawPath(Path().apply { moveTo(cx - r * 0.2f, cy - r * 1.35f); lineTo(cx + r * 0.2f, cy - r * 1.35f); lineTo(cx + r * 1.3f, cy + r * 1.25f); lineTo(cx - r * 1.3f, cy + r * 1.25f); close() }, filled(0).apply {
            shader = LinearGradient(0f, cy - r * 1.35f, 0f, cy + r * 1.25f, 0x70FFE7B0, 0, Shader.TileMode.CLAMP)
            maskFilter = BlurMaskFilter(r * 0.14f, BlurMaskFilter.Blur.NORMAL)
        })
    }

    private fun concert() {
        val colors = listOf(tint, blend(tint, 0xFF38C8FF.toInt(), 0.75f), blend(tint, 0xFFFF5EA8.toInt(), 0.75f))
        val long = h * 1.15f
        for (i in 0 until 6) {
            val strength = now.bands[2 + i * 3]
            val x = w * (0.08f + 0.168f * i)
            val lean = (i - 2.5f) * 7 + 13f * sin(now.seconds * (0.7f + 0.11f * i) + i * 1.9f)
            val color = colors[i % 3]
            // Its picture turns around its own middle, so the lamp is there.
            pieces += Piece(listOf("beam", color, long.toInt()), listOf(Place(x / w, 0f, long * 0.6f / w, 2 * long / h, lean, 0.18f + 0.6f * strength, shines = true))) {
                createBitmap(160, 512).also { sheet ->
                    Canvas(sheet).drawPath(Path().apply { moveTo(76f, 256f); lineTo(84f, 256f); lineTo(140f, 512f); lineTo(20f, 512f); close() }, filled(color).apply {
                        shader = LinearGradient(0f, 256f, 0f, 512f, faint(color, 0.75f), 0, Shader.TileMode.CLAMP)
                        maskFilter = BlurMaskFilter(5f, BlurMaskFilter.Blur.NORMAL)
                    })
                }
            }
        }
        val wide = 1.9f * r
        val high = wide / 1.45f
        thing("glow", cx, cy, wide * 1.4f, high * 1.5f, alpha = 0.4f + 0.6f * now.bass) { round(box(width / 2f, height / 2f, wide, high), r * 0.05f, filled(tint).apply { maskFilter = BlurMaskFilter(r * 0.16f, BlurMaskFilter.Blur.NORMAL) }) }
        thing("screen", cx, cy, wide + r * 0.08f, high + r * 0.08f) { round(RectF(0f, 0f, width.toFloat(), height.toFloat()), r * 0.03f, filled(0xFF1B1D24.toInt())) }
        photo(cx, cy, wide, high)
        thing("crowd", w / 2, h - side * 0.13f - now.hit * side * 0.012f, w * 1.04f, side * 0.36f) {
            val dark = filled(0xFF040406.toInt())
            val step = side * 0.085f
            for (i in 0..(width / step).toInt() + 1) {
                val x = i * step + step * 0.4f * chance(i)
                val y = height * (0.52f + 0.14f * chance(i + 60))
                drawCircle(x, y, step * 0.36f, dark)
                round(box(x, y + step * 1.2f, step * 1.15f, step * 1.7f), step * 0.4f, dark)
                if (chance(i + 120) > 0.45f) for (way in if (chance(i + 180) > 0.5f) listOf(-1, 1) else listOf(1)) {
                    drawLine(x + way * step * 0.4f, y + step * 0.6f, x + way * step * (0.5f + 0.2f * chance(i + 7)), y - step * (0.7f + 0.8f * chance(i + 240)), stroked(0xFF040406.toInt(), step * 0.2f))
                }
            }
            drawRect(0f, height * 0.8f, width.toFloat(), height.toFloat(), dark)
        }
    }

    private fun clock(ms: Long): String = "%d:%02d".format(java.util.Locale.ROOT, ms / 60_000, ms / 1000 % 60)
}

/** Lines of text that were painted lately. They stay the same picture, so that the graphics chip keeps them. */
internal object Labels {
    private val cache = object : android.util.LruCache<Any, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: Any, value: Bitmap) = value.byteCount
    }

    @Synchronized
    fun of(key: Any, paint: () -> Bitmap): Bitmap = cache.get(key) ?: paint().also { cache.put(key, it) }
}
