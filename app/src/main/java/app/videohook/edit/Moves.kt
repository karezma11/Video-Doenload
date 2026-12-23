package app.videohook.edit

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

/** Where a clip is in its window: [x] and [y] are parts of the window, [turn] is in degrees, and [light] brightens it. */
data class Move(val scale: Float = 1f, val x: Float = 0f, val y: Float = 0f, val turn: Float = 0f, val light: Float = 0f)

/** Where the clip is after [seconds] of [length], with the last beat [sinceBeat] seconds ago. */
fun Motion.at(seconds: Float, length: Float, sinceBeat: Float): Move {
    val done = if (length > 0) (seconds / length).coerceIn(0f, 1f) else 0f
    return when (this) {
        Motion.NONE -> Move()
        Motion.ZOOM_IN -> Move(1f + 0.14f * done)
        Motion.ZOOM_OUT -> Move(1.14f - 0.14f * done)
        Motion.PAN -> Move(1.16f, x = 0.06f - 0.12f * done)
        Motion.RISE -> Move(1.16f, y = 0.06f - 0.12f * done)
        Motion.PUNCH -> Move(1f + 0.24f * exp(-6f * seconds) + 0.03f * done)
        Motion.PULSE -> Move(1.02f + 0.08f * exp(-7f * sinceBeat), light = 0.1f * exp(-9f * sinceBeat))
        Motion.SHAKE -> {
            val force = exp(-5f * sinceBeat)
            Move(1.1f + 0.05f * force, x = 0.022f * force * sin(seconds * 61f), y = 0.016f * force * sin(seconds * 47f + 1f), turn = 1.4f * force * sin(seconds * 53f))
        }
        Motion.FLOAT -> Move(1.1f + 0.02f * sin(seconds * 0.9f), x = 0.014f * sin(seconds * 0.7f), y = 0.012f * cos(seconds * 0.6f), turn = 0.9f * sin(seconds * 0.8f))
    }
}

/** What a [Look] does to colors. */
class Grade(
    val gain: Triple<Float, Float, Float> = Triple(1f, 1f, 1f),
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    /** Turns black into grey, like old prints. */
    val lift: Float = 0f,
    /** Added where it is dark, and where it is light. */
    val shadows: Triple<Float, Float, Float> = Triple(0f, 0f, 0f),
    val lights: Triple<Float, Float, Float> = Triple(0f, 0f, 0f),
    /** Lets light places shine over their edges. */
    val glow: Float = 0f,
    /** Darkens the corners. */
    val corners: Float = 0f,
    val grain: Float = 0f,
    /** The stripes and loose colors of a video tape. */
    val tape: Float = 0f,
)

val Look.grade: Grade
    get() = when (this) {
        Look.NONE -> Grade()
        Look.WARM -> Grade(Triple(1.06f, 1f, 0.9f), 1.04f, 1.08f, lights = Triple(0.03f, 0.015f, -0.01f))
        Look.COOL -> Grade(Triple(0.94f, 1f, 1.08f), 1.05f, shadows = Triple(0f, 0.01f, 0.03f))
        Look.CINEMA -> Grade(Triple(1.03f, 1f, 0.97f), 1.14f, 0.92f, shadows = Triple(-0.03f, 0.01f, 0.045f), lights = Triple(0.045f, 0.015f, -0.035f), corners = 0.35f)
        Look.VIVID -> Grade(contrast = 1.1f, saturation = 1.32f)
        Look.SOFT -> Grade(contrast = 0.92f, saturation = 0.95f, lift = 0.05f, lights = Triple(0.02f, 0.01f, 0.015f), glow = 0.35f)
        Look.GOLD -> Grade(Triple(1.1f, 1f, 0.82f), 1.06f, 1.05f, lights = Triple(0.05f, 0.03f, -0.02f), glow = 0.15f, corners = 0.2f)
        Look.NIGHT -> Grade(Triple(0.9f, 0.96f, 1.12f), 1.15f, 1.15f, shadows = Triple(0.02f, -0.01f, 0.06f), lights = Triple(0.05f, -0.01f, 0.05f), glow = 0.25f, corners = 0.3f)
        Look.FADED -> Grade(contrast = 0.86f, saturation = 0.78f, lift = 0.09f, shadows = Triple(0f, 0.01f, 0.02f))
        Look.VINTAGE -> Grade(Triple(1.08f, 1f, 0.84f), 0.95f, 0.72f, lift = 0.07f, corners = 0.35f, grain = 0.35f)
        Look.MONO -> Grade(contrast = 1.08f, saturation = 0f)
        Look.NOIR -> Grade(contrast = 1.4f, saturation = 0f, corners = 0.5f, grain = 0.3f)
        Look.TAPE -> Grade(contrast = 0.95f, saturation = 1.1f, lift = 0.04f, grain = 0.25f, tape = 1f)
    }

/** Where something is drawn over the video: its middle and size as parts of the video's width and height, from the top left. */
data class Place(
    val x: Float, val y: Float, val width: Float, val height: Float, val turn: Float = 0f, val alpha: Float = 1f,
    /** Adds light instead of covering what is below. */
    val shines: Boolean = false,
)

internal fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** Goes a little too far, and comes back. */
internal fun spring(t: Float): Float = t.coerceIn(0f, 1f).let { 1 + 2.2f * (it - 1).pow(3) + 1.2f * (it - 1).pow(2) }

/** The same number between 0 and 1 for the same [seed], so that a video looks the same every time. */
internal fun chance(seed: Int): Float = (sin(seed * 127.1 + 311.7) * 43758.5453).let { it - floor(it) }.toFloat()

/** How words that are [size] stand [sinceMs] after they came, and [leftMs] before they go. */
fun Entry.place(rest: Place, sinceMs: Long, leftMs: Long): Place {
    val came = sinceMs / ENTRY_MS
    val alpha = if (this == Entry.NONE) 1f else ease(came * 1.4f) * ease((leftMs / LEAVE_MS))
    return when (this) {
        Entry.NONE -> rest
        Entry.FADE, Entry.WORDS, Entry.LINES -> rest.copy(alpha = alpha)
        Entry.RISE -> rest.copy(y = rest.y + 0.045f * (1 - ease(came)), alpha = alpha)
        Entry.SLIDE -> rest.copy(x = rest.x + 0.22f * (1 - ease(came)), alpha = alpha)
        Entry.POP -> (0.55f + 0.45f * spring(came)).let { rest.copy(width = rest.width * it, height = rest.height * it, alpha = alpha) }
    }
}

/** How many of [count] words or lines can be seen [sinceMs] after the first, when they are shown for [lengthMs]. */
fun Entry.step(count: Int, sinceMs: Long, lengthMs: Long): Int = when (this) {
    Entry.WORDS -> (sinceMs / (lengthMs * 0.6f / count).coerceIn(90f, 260f)).toInt() + 1
    Entry.LINES -> (sinceMs * count / lengthMs.coerceAtLeast(1)).toInt() + 1
    else -> count
}.coerceIn(1, count.coerceAtLeast(1))

const val ENTRY_MS = 420f
const val LEAVE_MS = 260f

/** One kind of thing in the air. [count] of them are drawn, in [colors] by turns. */
enum class Spark(val count: Int, vararg val colors: Int) {
    STAR(34, 0xFFFFE9B0.toInt(), 0xFFFFFFFF.toInt(), 0xFFF3C766.toInt()),
    PIECE(56, 0xFFE9B44C.toInt(), 0xFFDB7440.toInt(), 0xFF4FA3A5.toInt(), 0xFFF3EBDD.toInt(), 0xFFC8506A.toInt()),
    HEART(18, 0xFFE4576B.toInt(), 0xFFF29BA6.toInt(), 0xFFFFD9DE.toInt()),
    PETAL(26, 0xFFF6C4CC.toInt(), 0xFFEFA3B3.toInt(), 0xFFFBE3E6.toInt()),
    FLAKE(54, 0xFFFFFFFF.toInt()),
    CIRCLE(16, 0xFFFFD9A0.toInt(), 0xFFA8D8E0.toInt(), 0xFFF3B9C9.toInt()),
    LEAK(3, 0xFFFF9A3D.toInt(), 0xFFFF5E3A.toInt(), 0xFFFFC46B.toInt());

    /** Where number [index] is after [seconds], in a video that is [ratio] times as wide as it is high. */
    fun place(index: Int, seconds: Float, ratio: Float): Place {
        fun part(n: Int) = chance(index * 13 + n * 7 + ordinal * 101)
        // Sizes are parts of the shorter side, so that things look the same in every shape.
        fun at(x: Float, y: Float, size: Float, high: Float = 1f, turn: Float = 0f, alpha: Float = 1f, shines: Boolean = false): Place {
            val side = minOf(ratio, 1f)
            return Place(x, y, size * side / ratio, size * high * side, turn, alpha, shines)
        }
        fun fall(speed: Float) = (part(1) + seconds * speed).mod(1f) * 1.2f - 0.1f
        fun sway(wide: Float, speed: Float) = part(2) * 1.1f - 0.05f + wide * sin(seconds * speed + part(3) * 6.28f)
        return when (this) {
            STAR -> {
                val shine = sin(seconds * (1.6f + part(4) * 2.4f) + part(5) * 6.28f).coerceAtLeast(0f)
                at(part(1), part(2), 0.02f + 0.045f * part(3), turn = 12f * part(6), alpha = shine * 0.95f)
            }
            PIECE -> at(
                sway(0.03f, 2.2f), fall(0.16f + 0.16f * part(4)), 0.018f + 0.012f * part(5), high = 0.35f + 0.65f * kotlin.math.abs(cos(seconds * (3 + 4 * part(6)) + index)),
                turn = seconds * (90 + 160 * part(7)) + index * 40,
            )
            HEART -> (1 - (part(1) + seconds * (0.09f + 0.07f * part(4))).mod(1f)).let { y ->
                at(sway(0.04f, 1.4f), y * 1.2f - 0.1f, 0.035f + 0.05f * part(5), turn = 14 * sin(seconds * 1.7f + index), alpha = 0.9f * ease(y * 3))
            }
            PETAL -> at(sway(0.07f, 1.1f), fall(0.07f + 0.06f * part(4)), 0.028f + 0.03f * part(5), high = 0.75f, turn = seconds * (40 + 70 * part(6)) + index * 50, alpha = 0.92f)
            FLAKE -> at(sway(0.03f, 0.9f), fall(0.06f + 0.09f * part(4)), 0.01f + 0.024f * part(4), alpha = 0.55f + 0.4f * part(5))
            CIRCLE -> at(
                sway(0.05f, 0.35f), part(1) + 0.05f * cos(seconds * 0.3f + index), 0.09f + 0.2f * part(5),
                alpha = 0.1f + 0.16f * (0.5f + 0.5f * sin(seconds * 0.8f + part(6) * 6.28f)), shines = true,
            )
            LEAK -> at(
                0.5f + 0.75f * sin(seconds * (0.25f + 0.1f * index) + index * 2.1f), 0.2f + 0.6f * part(2), 1.5f, high = 1.3f,
                alpha = 0.2f + 0.2f * sin(seconds * 0.9f + index * PI.toFloat() * 0.6f), shines = true,
            )
        }
    }
}

val Sparks.kind: Spark?
    get() = when (this) {
        Sparks.NONE -> null
        Sparks.GLITTER -> Spark.STAR
        Sparks.CONFETTI -> Spark.PIECE
        Sparks.HEARTS -> Spark.HEART
        Sparks.PETALS -> Spark.PETAL
        Sparks.SNOW -> Spark.FLAKE
        Sparks.BOKEH -> Spark.CIRCLE
        Sparks.LIGHT -> Spark.LEAK
    }

/** The part of the video that clips are drawn into: left, top, right, bottom. */
class Window(val left: Float, val top: Float, val right: Float, val bottom: Float, val round: Float = 0f) {
    companion object {
        val WHOLE = Window(0f, 0f, 1f, 1f)
    }
}

/** [ratio] is the width of the video divided by its height. */
fun Frame.window(ratio: Float): Window {
    /** As large as fits, [sides] from the left and right, with the middle at [y]. */
    fun inset(sides: Float, shape: Float, y: Float, most: Float, round: Float): Window {
        val high = minOf((1 - 2 * sides) * ratio / shape, most)
        val wide = high * shape / ratio
        return Window((1 - wide) / 2, y - high / 2, (1 + wide) / 2, y + high / 2, round)
    }
    return when (this) {
        Frame.CARD -> if (ratio < 1) inset(0.07f, 0.8f, 0.5f, 0.86f, 0.045f) else inset(0.06f, ratio, 0.5f, 0.84f, 0.045f)
        Frame.POLAROID -> inset(0.13f, if (ratio > 1.2f) 1.25f else 0.92f, 0.45f, 0.66f, 0f)
        Frame.PAPER -> inset(0.1f, if (ratio > 1.2f) 1.4f else 0.8f, 0.47f, 0.76f, 0f)
        Frame.FILM -> if (ratio <= 1) Window(0.115f, 0.02f, 0.885f, 0.98f, 0.02f) else Window(0.02f, 0.115f, 0.98f, 0.885f, 0.02f)
        Frame.ARCH -> if (ratio < 1) Window(0.09f, 0.16f, 0.91f, 0.86f) else Window(0.22f, 0.07f, 0.78f, 0.93f)
        else -> Window.WHOLE
    }
}

/** Where picture [index] of [count] stays on the screen, [sinceMs] after it came. [shape] is the picture's own. */
fun Layout.place(index: Int, count: Int, sinceMs: Long, ratio: Float, shape: Float): Place = when (this) {
    Layout.FULL -> Place(0.5f, 0.5f, 1f, 1f)
    Layout.PILE -> {
        val came = sinceMs / 480f
        val wide = if (ratio < 1) 0.72f else 0.42f / ratio * 1.2f
        val drop = 1 - ease(came)
        val turn = (chance(index * 31 + 5) - 0.5f) * 22
        Place(
            0.5f + (chance(index * 17 + 3) - 0.5f) * 0.16f, 0.46f + (chance(index * 23 + 9) - 0.5f) * 0.14f - drop * 0.75f,
            wide * (1 + 0.25f * drop), wide * ratio / shape * (1 + 0.25f * drop), turn * (1 + drop), ease(came * 3),
        )
    }
    Layout.GRID -> {
        val columns = if (ratio < 1) (if (count <= 3) 1 else if (count <= 8) 2 else 3) else (if (count <= 4) 2 else if (count <= 9) 3 else 4)
        val rows = (count + columns - 1) / columns
        val row = index / columns
        // The last row fills its line when pictures are missing.
        val inRow = if (row == rows - 1) count - row * columns else columns
        val gap = 0.012f
        val size = 0.6f + 0.4f * spring(sinceMs / 380f)
        Place(
            (index % columns + 0.5f) / inRow, (row + 0.5f) / rows, (1f / inRow - gap) * size, (1f / rows - gap * ratio) * size, alpha = ease(sinceMs / 160f),
        )
    }
}
