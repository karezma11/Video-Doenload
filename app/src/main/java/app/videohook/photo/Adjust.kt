package app.videohook.photo

import app.videohook.edit.float
import java.util.EnumSet
import org.json.JSONArray
import org.json.JSONObject

/** Everything about a photo that is changed with one number. It goes from -1 to 1, or from 0 to 1 when [onlyMore] is true. 0 changes nothing. */
enum class Dial(val onlyMore: Boolean = false) {
    EXPOSURE, CONTRAST, HIGHLIGHTS, SHADOWS, WHITES, BLACKS,
    WARMTH, TINT, SATURATION, VIBRANCE,
    CLARITY, SHARPNESS(true), DEHAZE, SMOOTH(true),
    BLOOM(true), HALATION(true), GRAIN(true), VIGNETTE, FADE(true), LEAK(true), BLUR(true),

    /** How much color dark and light places get. Which one it is goes around the circle of colors from 0 to 1. */
    SHADE(true), SHADE_HUE(true), GLOW(true), GLOW_HUE(true);

    val range: ClosedFloatingPointRange<Float> get() = if (onlyMore) 0f..1f else -1f..1f

    companion object {
        /** What only changes the color of a point, whatever is around it. */
        val COLORS: Set<Dial> = EnumSet.of(EXPOSURE, CONTRAST, HIGHLIGHTS, SHADOWS, WHITES, BLACKS, WARMTH, TINT, SATURATION, VIBRANCE, FADE, SHADE, SHADE_HUE, GLOW, GLOW_HUE)
    }
}

/** Colors that can be changed without the others. [middle] is where they are on the circle, in degrees. */
enum class Hue(val middle: Float) { RED(0f), ORANGE(30f), YELLOW(58f), GREEN(120f), AQUA(178f), BLUE(222f), PURPLE(270f), PINK(318f) }

/** What is done to one [Hue], each from -1 to 1. */
data class Band(val hue: Float = 0f, val saturation: Float = 0f, val light: Float = 0f) {
    companion object {
        val NONE = Band()
    }
}

enum class Channel { ALL, RED, GREEN, BLUE }

/** A point of a curve: what is as light as [from] becomes as light as [to]. */
data class Bend(val from: Float, val to: Float)

/** Everything that can be done to the colors and the feel of a photo. What isn't in here stays as it is. */
data class Adjust(
    val dials: Map<Dial, Float> = emptyMap(),
    val bands: Map<Hue, Band> = emptyMap(),
    /** From dark to light. Without any, everything stays as light as it is. */
    val curves: Map<Channel, List<Bend>> = emptyMap(),
    /** Which light falls in with [Dial.LEAK]. */
    val leak: Int = 0,
) {
    constructor(vararg dials: Pair<Dial, Float>) : this(dials.toMap())

    val isPlain get() = dials.isEmpty() && bands.isEmpty() && curves.isEmpty()

    operator fun get(dial: Dial): Float = dials[dial] ?: 0f

    fun with(dial: Dial, value: Float): Adjust = value.coerceIn(dial.range).let { copy(dials = if (it == 0f) dials - dial else dials + (dial to it)) }

    fun with(hue: Hue, band: Band): Adjust = copy(bands = if (band == Band.NONE) bands - hue else bands + (hue to band))

    fun with(channel: Channel, curve: List<Bend>): Adjust = copy(curves = if (curve.isEmpty() || curve == STRAIGHT) curves - channel else curves + (channel to curve))

    fun toJson(): JSONObject = JSONObject().put("dials", JSONObject().apply { dials.forEach { (dial, value) -> put(dial.name, value.toDouble()) } })
        .put("bands", JSONObject().apply { bands.forEach { (hue, band) -> put(hue.name, JSONArray(listOf(band.hue, band.saturation, band.light).map(Float::toDouble))) } })
        .put("curves", JSONObject().apply { curves.forEach { (channel, curve) -> put(channel.name, JSONArray(curve.flatMap { listOf(it.from.toDouble(), it.to.toDouble()) })) } })
        .put("leak", leak)

    companion object {
        val PLAIN = Adjust()

        /** A curve that changes nothing, to begin with. */
        val STRAIGHT = listOf(Bend(0f, 0f), Bend(1f, 1f))

        fun fromJson(json: JSONObject): Adjust {
            val dials = json.optJSONObject("dials")
            val bands = json.optJSONObject("bands")
            val curves = json.optJSONObject("curves")
            return Adjust(
                Dial.entries.filter { dials?.has(it.name) == true }.associateWith { dials!!.float(it.name, 0f).coerceIn(it.range) }.filterValues { it != 0f },
                Hue.entries.mapNotNull { hue -> bands?.optJSONArray(hue.name)?.takeIf { it.length() == 3 }?.floats()?.let { hue to Band(it[0], it[1], it[2]) } }.toMap(),
                Channel.entries.mapNotNull { channel -> curves?.optJSONArray(channel.name)?.floats()?.chunked(2) { Bend(it[0], it.getOrElse(1) { 0f }) }?.takeIf { it.size > 1 }?.let { channel to it } }.toMap(),
                json.optInt("leak"),
            )
        }
    }
}

internal fun JSONArray.floats(): List<Float> = List(length()) { optDouble(it, 0.0).toFloat() }
