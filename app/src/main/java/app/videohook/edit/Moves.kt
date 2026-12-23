package app.videohook.edit

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

/**
 * Where a clip is in its window: [x] and [y] are parts of the window, [turn] is in degrees, and [light] brightens it.
 * With [leanX] and [leanY] one of its sides is farther away than the other.
 */
data class Move(
    val scale: Float = 1f, val x: Float = 0f, val y: Float = 0f, val turn: Float = 0f, val light: Float = 0f, val leanX: Float = 0f, val leanY: Float = 0f,
)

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
        Motion.LEFT -> Move(1.16f, x = -0.06f + 0.12f * done)
        Motion.SINK -> Move(1.16f, y = -0.06f + 0.12f * done)
        // Falls into its place and sways there for a moment. The clip is large enough to never show its edge.
        Motion.DROP -> (exp(-5f * seconds) * cos(seconds * 15f)).let { Move(1.24f - 0.06f * done, y = -0.09f * it) }
        Motion.SPIN_IN -> exp(-7f * seconds).let { Move(1.06f + 0.9f * it, turn = 24f * it) }
        Motion.HEARTBEAT -> Move(1.02f + 0.07f * exp(-9f * sinceBeat) + 0.05f * exp(-9f * abs(sinceBeat - 0.2f)))
        // Three steps, each closer than the one before.
        Motion.STEPS -> (done * 3).coerceAtMost(2.99f).let { at -> Move(1f + 0.13f * (floor(at) + ease((at - floor(at)) * 6)), light = 0.08f * exp(-(at - floor(at)) * 9f)) }
        Motion.SWING -> Move(1.17f, turn = 3.4f * sin(seconds * 2.1f), x = 0.016f * sin(seconds * 2.1f))
        Motion.LEAN -> sin((done - 0.5f) * PI.toFloat()).let { Move(1.26f, x = 0.03f * it, leanX = 0.34f * it) }
        Motion.TIP -> Move(1.34f - 0.18f * done, y = 0.02f * (1 - done), leanY = 0.42f * (1 - ease(done * 1.3f)))
        Motion.JITTER -> floor(seconds * 7).toInt().let { Move(1.07f, x = 0.022f * (chance(it) - 0.5f), y = 0.02f * (chance(it + 50) - 0.5f), turn = 2.4f * (chance(it + 90) - 0.5f)) }
        Motion.HANDHELD -> Move(
            1.09f, x = 0.011f * sin(seconds * 1.9f) + 0.006f * sin(seconds * 4.7f), y = 0.01f * sin(seconds * 2.3f + 1) + 0.005f * sin(seconds * 5.3f), turn = 0.7f * sin(seconds * 1.4f),
        )
        Motion.DOLLY -> Move(1f + 0.26f * (1 - exp(-3.2f * seconds)) + 0.03f * done)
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
        Look.ROSE -> Grade(Triple(1.08f, 0.98f, 1.02f), 0.97f, 0.96f, lift = 0.03f, shadows = Triple(0.03f, 0f, 0.02f), lights = Triple(0.05f, 0.01f, 0.03f), glow = 0.2f)
        Look.PASTEL -> Grade(Triple(1.03f, 1.02f, 1.04f), 0.8f, 0.82f, lift = 0.12f, lights = Triple(0.03f, 0.02f, 0.04f), glow = 0.2f)
        Look.FOREST -> Grade(Triple(0.96f, 1.04f, 0.92f), 1.08f, 0.88f, shadows = Triple(-0.01f, 0.03f, 0.01f), lights = Triple(0.03f, 0.03f, -0.02f), corners = 0.25f)
        Look.OCEAN -> Grade(Triple(0.9f, 1.03f, 1.08f), 1.06f, 1.1f, shadows = Triple(-0.01f, 0.03f, 0.05f), lights = Triple(0f, 0.02f, 0.02f))
        Look.SEPIA -> Grade(Triple(1.12f, 1f, 0.8f), 1.02f, 0.18f, lift = 0.04f, shadows = Triple(0.05f, 0.02f, -0.02f), lights = Triple(0.05f, 0.02f, -0.06f), corners = 0.35f, grain = 0.25f)
        Look.MOODY -> Grade(Triple(0.96f, 0.98f, 1f), 1.2f, 0.7f, shadows = Triple(-0.02f, 0f, 0.02f), lights = Triple(-0.03f, -0.02f, -0.02f), corners = 0.45f)
        Look.CYBER -> Grade(Triple(1.02f, 0.92f, 1.14f), 1.18f, 1.3f, shadows = Triple(0.05f, -0.02f, 0.12f), lights = Triple(0.02f, 0.05f, 0.07f), glow = 0.3f, corners = 0.3f)
        Look.CREAM -> Grade(Triple(1.05f, 1.01f, 0.93f), 0.9f, 0.86f, lift = 0.06f, lights = Triple(0.03f, 0.02f, -0.02f), glow = 0.12f)
        Look.BLEACH -> Grade(contrast = 1.32f, saturation = 0.52f, lights = Triple(0.02f, 0.02f, 0.01f), corners = 0.2f, grain = 0.15f)
        Look.AUTUMN -> Grade(Triple(1.12f, 0.97f, 0.8f), 1.08f, 1.14f, shadows = Triple(0.03f, 0f, -0.01f), lights = Triple(0.05f, 0.01f, -0.04f), corners = 0.2f)
        Look.SILVER -> Grade(Triple(0.98f, 1f, 1.05f), 1.14f, 0.24f, lift = 0.02f, lights = Triple(0.02f, 0.03f, 0.05f), glow = 0.15f)
    }

/** Where something is drawn over the video: its middle and size as parts of the video's width and height, from the top left. */
data class Place(
    val x: Float, val y: Float, val width: Float, val height: Float, val turn: Float = 0f, val alpha: Float = 1f,
    /** Adds light instead of covering what is below. */
    val shines: Boolean = false,
    /** How much of it can be seen, beginning where people begin to read. */
    val shown: Float = 1f,
    val fromRight: Boolean = false,
)

internal fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** Goes a little too far, and comes back. */
internal fun spring(t: Float): Float = t.coerceIn(0f, 1f).let { 1 + 2.2f * (it - 1).pow(3) + 1.2f * (it - 1).pow(2) }

/** The same number between 0 and 1 for the same [seed], so that a video looks the same every time. */
internal fun chance(seed: Int): Float = (sin(seed * 127.1 + 311.7) * 43758.5453).let { it - floor(it) }.toFloat()

/** How words that are [size] stand [sinceMs] after they came, and [leftMs] before they go. */
fun Entry.place(rest: Place, sinceMs: Long, leftMs: Long, sinceBeat: Float = 1f): Place {
    val came = sinceMs / ENTRY_MS
    val alpha = if (this == Entry.NONE) 1f else ease(came * 1.4f) * ease((leftMs / LEAVE_MS))
    return when (this) {
        Entry.NONE -> rest
        Entry.FADE, Entry.WORDS, Entry.LINES, Entry.TYPE -> rest.copy(alpha = alpha)
        Entry.RISE -> rest.copy(y = rest.y + 0.045f * (1 - ease(came)), alpha = alpha)
        Entry.SLIDE -> rest.copy(x = rest.x + 0.22f * (1 - ease(came)), alpha = alpha)
        Entry.POP -> rest.sized(0.55f + 0.45f * spring(came)).copy(alpha = alpha)
        Entry.DROP -> (sinceMs / 1000f).let { rest.copy(y = rest.y - 0.32f * exp(-6f * it) * abs(cos(it * 9f)), alpha = alpha) }
        Entry.STAMP -> rest.sized(1f + 1.6f * (1 - ease(came * 1.8f))).copy(turn = rest.turn - 5f * ease(came * 1.8f), alpha = alpha)
        Entry.WIPE -> rest.copy(shown = ease(came * 0.65f), alpha = ease(leftMs / LEAVE_MS))
        Entry.SPIN -> rest.sized(0.3f + 0.7f * ease(came)).copy(turn = rest.turn - 200f * (1 - ease(came)), alpha = alpha)
        Entry.SWING -> (sinceMs / 1000f).let { rest.copy(turn = rest.turn + 14f * exp(-1.6f * it) * cos(it * 6.5f), alpha = alpha) }
        // Goes on like an old neon sign, and is never quite still.
        Entry.FLICKER -> {
            val lit = if (sinceMs > 900) (if (chance((sinceMs / 60).toInt()) > 0.94f) 0.75f else 1f) else if (chance((sinceMs / 70).toInt()) < sinceMs / 800f) 1f else 0.12f
            rest.copy(alpha = lit * ease(leftMs / LEAVE_MS))
        }
        Entry.BEAT -> rest.sized((0.7f + 0.3f * ease(came)) * (1f + 0.13f * exp(-7f * sinceBeat))).copy(alpha = alpha)
    }
}

private fun Place.sized(by: Float) = copy(width = width * by, height = height * by)

/** How many of [count] letters, words or lines can be seen [sinceMs] after the first, when they are shown for [lengthMs]. */
fun Entry.step(count: Int, sinceMs: Long, lengthMs: Long): Int = when (this) {
    Entry.WORDS -> (sinceMs / (lengthMs * 0.6f / count).coerceIn(90f, 260f)).toInt() + 1
    Entry.TYPE -> (sinceMs / (lengthMs * 0.6f / count).coerceIn(28f, 95f)).toInt() + 1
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
    LEAK(3, 0xFFFF9A3D.toInt(), 0xFFFF5E3A.toInt(), 0xFFFFC46B.toInt()),
    DRIP(70, 0xFFDDEBF5.toInt()),
    BUBBLE(20, 0xFFFFFFFF.toInt(), 0xFFCFEFFF.toInt(), 0xFFFFDDF0.toInt()),
    LEAF(24, 0xFFC8692B.toInt(), 0xFFE0A03A.toInt(), 0xFFA8442A.toInt(), 0xFF8C6A2C.toInt()),
    ROCKET(96, 0xFFFFD27A.toInt(), 0xFFFF7A8C.toInt(), 0xFF8FD8FF.toInt(), 0xFFC9A2FF.toInt()),
    EMBER(44, 0xFFFFA23A.toInt(), 0xFFFF6A2B.toInt(), 0xFFFFD27A.toInt()),
    TWINKLE(60, 0xFFFFFFFF.toInt(), 0xFFDCE8FF.toInt(), 0xFFFFF2CF.toInt()),
    NOTE(16, 0xFFFFFFFF.toInt(), 0xFFFFD98A.toInt(), 0xFFF3B9C9.toInt()),
    BALLOON(12, 0xFFE4576B.toInt(), 0xFFF2B544.toInt(), 0xFF4FA3C8.toInt(), 0xFF8E72C9.toInt(), 0xFF5FB59A.toInt()),
    BUTTERFLY(10, 0xFFF4A64C.toInt(), 0xFF7FB6E8.toInt(), 0xFFF29BB6.toInt()),
    FIREFLY(30, 0xFFE8FF9A.toInt(), 0xFFFFE58A.toInt()),
    SPECK(26, 0xFF1A1714.toInt(), 0xFFEFE8DA.toInt()),
    CRESCENT(18, 0xFFF1D590.toInt(), 0xFFFFF1CC.toInt()),
    DAISY(20, 0xFFFFFFFF.toInt(), 0xFFFFE3EA.toInt(), 0xFFFFF0C4.toInt()),
    SMOKE(9, 0xFFDDE3E8.toInt(), 0xFFB9C2CC.toInt()),
    STREAMER(26, 0xFFE4576B.toInt(), 0xFFF7C548.toInt(), 0xFF4FA3A5.toInt(), 0xFF8E72C9.toInt()),
    STREAK(30, 0xFFFFFFFF.toInt()),
    BAR(28, 0xFFFFFFFF.toInt()),
    CRYSTAL(30, 0xFFFFFFFF.toInt(), 0xFFDDF1FF.toInt()),
    GLINT(12, 0xFFFFFFFF.toInt(), 0xFFFFE9F6.toInt(), 0xFFE2F3FF.toInt()),
    FEATHER(16, 0xFFFFFFFF.toInt(), 0xFFF7EDE2.toInt());

    /** Where number [index] is after [seconds], in a video that is [ratio] times as wide as it is high. */
    fun place(index: Int, seconds: Float, ratio: Float, sinceBeat: Float = 0.2f): Place {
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
                sway(0.03f, 2.2f), fall(0.16f + 0.16f * part(4)), 0.018f + 0.012f * part(5), high = 0.35f + 0.65f * abs(cos(seconds * (3 + 4 * part(6)) + index)),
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
            DRIP -> at(part(2) * 1.2f - 0.1f - 0.1f * fall(1.1f + 0.5f * part(4)), fall(1.1f + 0.5f * part(4)), 0.0055f, high = 14f + 12f * part(5), turn = 8f, alpha = 0.35f + 0.45f * part(6))
            BUBBLE -> (1 - (part(1) + seconds * (0.07f + 0.08f * part(4))).mod(1f)).let { y -> at(sway(0.03f, 1.6f), y * 1.2f - 0.1f, 0.03f + 0.09f * part(5), alpha = 0.75f * ease(y * 4)) }
            LEAF -> at(sway(0.09f, 1.3f), fall(0.08f + 0.07f * part(4)), 0.04f + 0.045f * part(5), high = 0.45f + 0.55f * abs(sin(seconds * 1.6f + index)), turn = seconds * (30 + 60 * part(6)) + index * 47, alpha = 0.95f)
            // Every sixteen of them are one rocket that bursts, one rocket after the other.
            ROCKET -> {
                val rocket = index / 16
                val time = seconds * 0.55f + rocket * 0.37f
                val round = floor(time).toInt()
                val since = time - round
                fun of(n: Int) = chance(rocket * 31 + round * 57 + n * 7)
                val far = 0.36f * (1 - exp(-4.2f * since))
                val turn = (index % 16) / 16f * 6.2832f + of(3)
                val side = minOf(ratio, 1f)
                at(0.15f + 0.7f * of(1) + far * cos(turn) * side / ratio, 0.12f + 0.38f * of(2) + (far * sin(turn) + 0.12f * since * since) * side, 0.019f, high = 3.4f * (1 - since * 0.8f), turn = turn * 57.3f + 90, alpha = ease((1 - since) * 1.6f), shines = true)
            }
            EMBER -> (1 - (part(1) + seconds * (0.16f + 0.18f * part(4))).mod(1f)).let { y ->
                at(sway(0.05f, 2.3f), y * 1.15f - 0.08f, 0.02f + 0.028f * part(5), alpha = ease(y * 2.2f) * (0.6f + 0.4f * sin(seconds * 9 + index)), shines = true)
            }
            TWINKLE -> at(part(1), part(2), 0.009f + 0.024f * part(3) * part(3), alpha = 0.35f + 0.65f * abs(sin(seconds * (0.7f + part(4)) + part(5) * 6.28f)))
            NOTE -> (1 - (part(1) + seconds * (0.1f + 0.08f * part(4))).mod(1f)).let { y -> at(sway(0.05f, 1.8f), y * 1.2f - 0.1f, 0.05f + 0.04f * part(5), turn = 16 * sin(seconds * 2.2f + index), alpha = 0.92f * ease(y * 3)) }
            BALLOON -> (1 - (part(1) + seconds * (0.07f + 0.05f * part(4))).mod(1f)).let { y -> at(sway(0.03f, 0.9f), y * 1.5f - 0.25f, 0.13f + 0.07f * part(5), high = 1.6f, turn = 5 * sin(seconds + index)) }
            BUTTERFLY -> at(
                (part(1) + seconds * (0.04f + 0.04f * part(4))).mod(1f) * 1.2f - 0.1f, 0.12f + 0.76f * part(2) + 0.05f * sin(seconds * 1.7f + index), (0.06f + 0.04f * part(5)) * (0.35f + 0.65f * abs(sin(seconds * 8 + index * 2))),
                high = 1f / (0.35f + 0.65f * abs(sin(seconds * 8 + index * 2))), turn = 14f + 10 * sin(seconds * 1.3f + index),
            )
            FIREFLY -> at(
                part(1) + 0.06f * sin(seconds * 0.5f + index), 0.3f + 0.7f * part(2) + 0.04f * cos(seconds * 0.7f + index * 2), 0.045f + 0.04f * part(3),
                alpha = sin(seconds * (0.8f + part(4)) + part(5) * 6.28f).coerceAtLeast(0f), shines = true,
            )
            // Another place twelve times a second, like dirt on film.
            SPECK -> floor(seconds * 12).toInt().let { frame ->
                fun of(n: Int) = chance(index * 13 + n * 7 + frame * 29)
                at(of(1), of(2), 0.004f + 0.012f * of(3) * of(3), high = 0.6f + 2.4f * of(4), turn = of(5) * 180, alpha = if (of(6) > 0.6f) 0.8f else 0f)
            }
            CRESCENT -> at(sway(0.02f, 0.7f), fall(0.035f + 0.03f * part(4)), 0.03f + 0.04f * part(5), turn = 12 * sin(seconds + index), alpha = 0.55f + 0.4f * sin(seconds * 1.4f + index * 2))
            DAISY -> at(sway(0.05f, 0.9f), fall(0.06f + 0.05f * part(4)), 0.045f + 0.05f * part(5), high = 0.85f, turn = seconds * (20 + 50 * part(6)) + index * 50)
            SMOKE -> at(sway(0.16f, 0.22f), 0.78f + 0.24f * part(1) + 0.04f * sin(seconds * 0.4f + index), 0.9f + 0.5f * part(5), high = 0.55f, alpha = 0.24f + 0.1f * sin(seconds * 0.5f + index))
            STREAMER -> at(sway(0.04f, 1.6f), fall(0.13f + 0.1f * part(4)), 0.03f, high = 2.6f + part(5), turn = 24 * sin(seconds * 2 + index) + 50 * (part(6) - 0.5f))
            STREAK -> (part(6) * 360f).let { turn ->
                val out = 0.4f + 0.28f * (part(1) + seconds * (1.6f + part(4))).mod(1f)
                val side = minOf(ratio, 1f)
                at(0.5f + out * sin(turn / 57.3f) * 1.05f, 0.5f - out * cos(turn / 57.3f) * 1.05f, 0.008f + 0.009f * part(5), high = 36f * side, turn = turn, alpha = 0.5f + 0.45f * part(3))
            }
            BAR -> {
                val middle = 1 - abs(index - count / 2 + 0.5f) / (count / 2)
                val high = 0.018f + (0.05f + 0.11f * middle) * (0.25f + 0.75f * abs(sin(seconds * (4.1f + 3 * part(1)) + part(2) * 6.28f))) * (0.55f + 0.7f * exp(-4f * sinceBeat))
                Place((index + 0.5f) / count * 0.84f + 0.08f, 0.9f - high / 2 * minOf(ratio, 1f), 0.84f / count * 0.55f, high * minOf(ratio, 1f), alpha = 0.95f)
            }
            CRYSTAL -> at(sway(0.04f, 0.8f), fall(0.05f + 0.06f * part(4)), 0.03f + 0.05f * part(5), turn = seconds * (12 + 30 * part(6)) + index * 30, alpha = 0.6f + 0.4f * part(3))
            GLINT -> sin(seconds * (1.1f + part(4)) + part(5) * 6.28f).coerceAtLeast(0f).let { at(part(1), part(2), (0.07f + 0.13f * part(3)) * (0.5f + 0.5f * it), alpha = it) }
            FEATHER -> at(sway(0.12f, 0.8f), fall(0.04f + 0.04f * part(4)), 0.05f + 0.04f * part(5), high = 2.2f, turn = 50 * sin(seconds * 0.8f + index) + 90 * part(6), alpha = 0.9f)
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
        Sparks.RAIN -> Spark.DRIP
        Sparks.BUBBLES -> Spark.BUBBLE
        Sparks.LEAVES -> Spark.LEAF
        Sparks.FIREWORKS -> Spark.ROCKET
        Sparks.EMBERS -> Spark.EMBER
        Sparks.STARS -> Spark.TWINKLE
        Sparks.NOTES -> Spark.NOTE
        Sparks.BALLOONS -> Spark.BALLOON
        Sparks.BUTTERFLIES -> Spark.BUTTERFLY
        Sparks.FIREFLIES -> Spark.FIREFLY
        Sparks.DUST -> Spark.SPECK
        Sparks.CRESCENTS -> Spark.CRESCENT
        Sparks.DAISIES -> Spark.DAISY
        Sparks.SMOKE -> Spark.SMOKE
        Sparks.STREAMERS -> Spark.STREAMER
        Sparks.SPEED -> Spark.STREAK
        Sparks.BARS -> Spark.BAR
        Sparks.CRYSTALS -> Spark.CRYSTAL
        Sparks.GLINTS -> Spark.GLINT
        Sparks.FEATHERS -> Spark.FEATHER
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
    fun inset(sides: Float, shape: Float, y: Float, most: Float, round: Float = 0f): Window {
        val high = minOf((1 - 2 * sides) * ratio / shape, most)
        val wide = high * shape / ratio
        return Window((1 - wide) / 2, y - high / 2, (1 + wide) / 2, y + high / 2, round)
    }
    val tall = ratio < 1
    return when (this) {
        Frame.CARD -> if (tall) inset(0.07f, 0.8f, 0.5f, 0.86f, 0.045f) else inset(0.06f, ratio, 0.5f, 0.84f, 0.045f)
        Frame.POLAROID -> inset(0.13f, if (ratio > 1.2f) 1.25f else 0.92f, 0.45f, 0.66f)
        Frame.PAPER -> inset(0.1f, if (ratio > 1.2f) 1.4f else 0.8f, 0.47f, 0.76f)
        Frame.FILM -> if (ratio <= 1) Window(0.115f, 0.02f, 0.885f, 0.98f, 0.02f) else Window(0.02f, 0.115f, 0.98f, 0.885f, 0.02f)
        Frame.ARCH -> if (tall) Window(0.09f, 0.16f, 0.91f, 0.86f) else Window(0.22f, 0.07f, 0.78f, 0.93f)
        Frame.HALF -> if (ratio <= 1.2f) Window(0f, 0f, 1f, 0.66f) else Window(0f, 0f, 0.62f, 1f)
        Frame.BAND -> if (tall) inset(0f, 0.95f, 0.5f, 0.7f) else Window(0f, 0.16f, 1f, 0.84f)
        Frame.SIDE -> Window(0f, 0f, 0.8f, 1f)
        Frame.PHONE -> inset(0.17f, 0.485f, 0.5f, 0.84f, 0.05f)
        Frame.PLAYER -> inset(0.12f, 1f, if (tall) 0.37f else 0.36f, 0.54f, 0.035f)
        Frame.POST -> inset(0.07f, if (tall) 0.9f else 1.3f, 0.48f, 0.66f)
        Frame.TICKET -> inset(0.12f, if (tall) 0.95f else 1.5f, 0.4f, 0.56f, 0.02f)
        Frame.STAMP -> inset(0.17f, if (tall) 0.84f else 1.2f, 0.47f, 0.68f)
        Frame.HEART, Frame.ROUND, Frame.CLOUD -> inset(0.07f, 1f, 0.45f, 0.78f)
        Frame.TV -> inset(0.15f, 1.22f, 0.47f, 0.6f, 0.06f)
        Frame.NOTEBOOK -> inset(0.17f, if (tall) 0.88f else 1.3f, 0.44f, 0.6f)
        Frame.NEWSPAPER -> inset(0.09f, if (tall) 1.05f else 1.6f, 0.5f, 0.5f)
        Frame.COMIC -> inset(0.07f, if (tall) 0.72f else 1.4f, 0.48f, 0.8f)
        Frame.WINDOW -> inset(0.08f, if (tall) 0.82f else 1.4f, 0.5f, 0.7f)
        Frame.CALENDAR -> inset(0.12f, if (tall) 0.98f else 1.5f, 0.41f, 0.54f)
        Frame.CHALK -> inset(0.14f, if (tall) 0.9f else 1.3f, 0.45f, 0.62f)
        Frame.BRUSH -> inset(0.03f, if (tall) 0.78f else 1.5f, 0.46f, 0.78f)
        Frame.GEOMETRY -> if (tall) Window(0f, 0.13f, 1f, 0.87f) else Window(0.12f, 0f, 0.88f, 1f)
        Frame.DIPLOMA -> inset(0.17f, if (tall) 0.95f else 1.3f, 0.4f, 0.54f)
        else -> Window.WHOLE
    }
}

/** Whether pictures have the white edge of a print. */
val Layout.isPrint: Boolean get() = this == Layout.PILE || this == Layout.FAN || this == Layout.SCRAPBOOK

/** How round the corners of pictures are, as a part of their width. */
val Layout.round: Float get() = if (this == Layout.DECK || this == Layout.CAROUSEL || this == Layout.REEL || this == Layout.RING) 0.055f else 0f

/** Whether pictures can be seen before their turn. */
val Layout.passes: Boolean get() = this == Layout.CAROUSEL || this == Layout.REEL

/** The width of a picture divided by its height, when it should not depend on its place. [own] is that of the photo. */
fun Layout.shape(own: Float): Float? = when (this) {
    Layout.PILE, Layout.SCRAPBOOK -> own.coerceIn(0.8f, 1.25f)
    Layout.FAN -> 0.78f
    Layout.DECK, Layout.CAROUSEL -> 0.74f
    Layout.REEL -> 1.12f
    Layout.RING -> 1f
    else -> null
}

/** Left, top, width and height of the places on a [Layout.WALL]. */
private val WALL = listOf(
    listOf(0f, 0f, 1f, 0.42f), listOf(0f, 0.42f, 0.5f, 0.29f), listOf(0.5f, 0.42f, 0.5f, 0.29f), listOf(0f, 0.71f, 0.36f, 0.29f), listOf(0.36f, 0.71f, 0.64f, 0.29f),
)

/** The middle, width and turn of the places in a [Layout.SCRAPBOOK]. */
private val PAGES = listOf(
    listOf(0.34f, 0.2f, 0.52f, -6f), listOf(0.67f, 0.4f, 0.5f, 5f), listOf(0.32f, 0.59f, 0.48f, 4f), listOf(0.68f, 0.75f, 0.5f, -4f), listOf(0.33f, 0.87f, 0.4f, -8f),
)

/**
 * Where picture [index] of [count] is on the screen, [sinceMs] after it came. [shape] is the picture's own, and
 * [at] is the picture that passes the middle, with parts of one while it changes to the next.
 */
fun Layout.place(index: Int, count: Int, sinceMs: Long, ratio: Float, shape: Float, at: Float = index.toFloat()): Place {
    val tall = ratio < 1
    val came = ease(sinceMs / 480f)
    val swung = spring(sinceMs / 420f)
    /** [wide] is a part of the width of a tall video. */
    fun sized(x: Float, y: Float, wide: Float, turn: Float = 0f, alpha: Float = 1f) = (if (tall) wide else wide * 0.62f / ratio).let { Place(x, y, it, it * ratio / shape, turn, alpha) }
    /** One of [of] parts beside each other, coming from two sides by turns. */
    fun part(of: Int, stacked: Boolean): Place {
        val slot = index % of
        val from = (if (slot % 2 == 0) -1 else 1) * (1 - came)
        val gap = 0.006f
        return if (stacked) Place(0.5f + from, (slot + 0.5f) / of, 1f, 1f / of - gap * ratio) else Place((slot + 0.5f) / of, 0.5f + from, 1f / of - gap, 1f)
    }
    return when (this) {
        Layout.FULL -> Place(0.5f, 0.5f, 1f, 1f)
        Layout.PILE -> {
            val drop = 1 - came
            val turn = (chance(index * 31 + 5) - 0.5f) * 22
            sized(
                0.5f + (chance(index * 17 + 3) - 0.5f) * 0.16f, 0.46f + (chance(index * 23 + 9) - 0.5f) * 0.14f - drop * 0.75f,
                0.72f * (1 + 0.25f * drop), turn * (1 + drop), ease(sinceMs / 160f),
            )
        }
        Layout.GRID -> {
            val columns = if (tall) (if (count <= 3) 1 else if (count <= 8) 2 else 3) else (if (count <= 4) 2 else if (count <= 9) 3 else 4)
            val rows = (count + columns - 1) / columns
            val row = index / columns
            // The last row fills its line when pictures are missing.
            val inRow = if (row == rows - 1) count - row * columns else columns
            val gap = 0.012f
            val size = 0.6f + 0.4f * spring(sinceMs / 380f)
            Place((index % columns + 0.5f) / inRow, (row + 0.5f) / rows, (1f / inRow - gap) * size, (1f / rows - gap * ratio) * size, alpha = ease(sinceMs / 160f))
        }
        Layout.HALVES -> part(2, tall)
        Layout.BANDS -> part(3, stacked = true)
        Layout.COLUMNS -> part(if (tall) 3 else 5, stacked = false)
        Layout.FAN -> {
            val turn = (index % 5 - 2) * 13f * swung
            sized(0.5f + sin(turn / 57.3f) * 0.62f, 0.9f - cos(turn / 57.3f) * 0.42f + 0.5f * (1 - came), 0.5f, turn, ease(sinceMs / 160f))
        }
        Layout.DECK -> (at - index).let { behind ->
            val back = behind.coerceAtLeast(0f)
            sized(0.5f, 0.5f - 0.045f * back + 0.9f * (-behind).coerceAtLeast(0f), 0.78f * (1 - 0.08f * back), 7f * (-behind).coerceAtLeast(0f), ease(4 - back))
        }
        Layout.CAROUSEL -> (index - at).let { away -> sized(0.5f + away * 0.7f, 0.5f, 0.74f * (1 - 0.16f * abs(away).coerceAtMost(2f)), 4f * away, 1f - 0.35f * abs(away).coerceAtMost(1f)) }
        Layout.REEL -> (index - at).let { away -> sized(0.5f, 0.5f + away * (if (tall) 0.455f else 0.95f), 0.88f, alpha = 1f - 0.4f * abs(away).coerceAtMost(1f)) }
        Layout.WALL -> WALL[index % WALL.size].let { (left, top, wide, high) ->
            val size = 0.7f + 0.3f * swung
            Place(left + wide / 2, top + high / 2, (wide - 0.012f) * size, (high - 0.012f * ratio) * size, alpha = ease(sinceMs / 160f))
        }
        Layout.SCRAPBOOK -> PAGES[index % PAGES.size].let { (x, y, wide, turn) ->
            sized(x + 0.06f * (chance(index * 7) - 0.5f), y, wide * (1 + 0.5f * (1 - came)), turn + 10 * (1 - came), ease(sinceMs / 200f))
        }
        // The newest is in the middle, and the others go around it.
        Layout.RING -> {
            val gone = ease(at - index)
            // The last one stays in the middle, and the others share the ring evenly. It turns a little with each that comes.
            val places = (count - 1).coerceIn(1, 8)
            val turn = index % places * 2 * PI.toFloat() / places + at * 0.12f
            val place = sized(0.5f + 0.35f * gone * sin(turn), 0.5f - 0.35f * gone * cos(turn) * (if (tall) ratio * 1.65f else 1f), 0.54f - 0.26f * gone, alpha = ease(sinceMs / 200f))
            place.copy(turn = 8 * (1 - came))
        }
    }
}
