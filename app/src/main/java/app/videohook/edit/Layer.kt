package app.videohook.edit

import android.graphics.Bitmap
import android.graphics.Color
import app.videohook.data.mapObjects
import app.videohook.data.text
import app.videohook.data.toJsonArray
import kotlin.math.abs
import kotlin.math.roundToLong
import org.json.JSONObject

/** Where something is over the video, and how large: its middle and [size] as parts of the video, and its [turn] in degrees. */
data class Spot(val x: Float = 0.5f, val y: Float = 0.5f, val size: Float = 0.4f, val turn: Float = 0f, val alpha: Float = 1f) {
    fun to(next: Spot, part: Float) = Spot(
        x + (next.x - x) * part, y + (next.y - y) * part, size + (next.size - size) * part, turn + (next.turn - turn) * part, alpha + (next.alpha - alpha) * part,
    )

    fun toJson(): JSONObject = JSONObject().put("x", x.toDouble()).put("y", y.toDouble()).put("size", size.toDouble()).put("turn", turn.toDouble()).put("alpha", alpha.toDouble())

    companion object {
        fun fromJson(json: JSONObject) = Spot(json.float("x", 0.5f), json.float("y", 0.5f), json.float("size", 0.4f), json.float("turn", 0f), json.float("alpha", 1f))
    }
}

/** Something is at [spot] when [ms] have passed since it came. It moves from one of these to the next. */
data class Key(val ms: Long, val spot: Spot) {
    fun toJson(): JSONObject = spot.toJson().put("ms", ms)

    companion object {
        /** Two of them closer than this are the same one, as far as fingers can tell. */
        const val NEAR_MS = 60L

        fun fromJson(json: JSONObject) = Key(json.optLong("ms"), Spot.fromJson(json))
    }
}

/** Where something is [ms] after it came, that stays at [rest] without any keys. */
internal fun List<Key>.at(ms: Long, rest: Spot): Spot {
    if (isEmpty()) return rest
    val next = indexOfFirst { it.ms > ms }
    if (next == 0) return first().spot
    if (next < 0) return last().spot
    val (from, to) = this[next - 1] to this[next]
    return from.spot.to(to.spot, ease((ms - from.ms).toFloat() / (to.ms - from.ms)))
}

/** With [spot] at [ms], in place of the key that may be there. */
internal fun List<Key>.with(ms: Long, spot: Spot): List<Key> = (near(ms).let { old -> filter { it !== old } } + Key(ms, spot)).sortedBy(Key::ms)

internal fun List<Key>.near(ms: Long): Key? = filter { it.ms in ms - Key.NEAR_MS..ms + Key.NEAR_MS }.minByOrNull { abs(it.ms - ms) }

/** A color that can't be seen, such as the green behind someone. [Screen.of] finds it in a picture. */
data class Screen(
    val color: Int = GREEN,
    /** How far from the color something still belongs to it, and how softly that ends: from 0 to 1. */
    val reach: Float = 0.35f,
    val soft: Float = 0.25f,
) {
    fun toJson(): JSONObject = JSONObject().put("color", color).put("reach", reach.toDouble()).put("soft", soft.toDouble())

    companion object {
        const val GREEN = 0xFF17B34A.toInt()

        /** The color that is found the most along the upper edges of [picture], as far as it is a color at all. */
        fun of(picture: Bitmap): Screen {
            val counts = HashMap<Int, IntArray>()
            fun count(x: Int, y: Int) {
                val color = picture.getPixel(x.coerceIn(0, picture.width - 1), y.coerceIn(0, picture.height - 1))
                val (red, green, blue) = Triple(Color.red(color), Color.green(color), Color.blue(color))
                if (maxOf(red, green, blue) - minOf(red, green, blue) < 48) return
                counts.getOrPut((red / 40) * 64 + (green / 40) * 8 + blue / 40) { IntArray(4) }.let { it[0]++; it[1] += red; it[2] += green; it[3] += blue }
            }
            for (step in 0 until 100) {
                val inside = picture.height * 2 / 100
                count(picture.width * step / 100, inside)
                count(picture.width * 2 / 100, picture.height * step / 140)
                count(picture.width * 98 / 100, picture.height * step / 140)
            }
            val (count, red, green, blue) = counts.values.maxByOrNull { it[0] } ?: return Screen()
            return Screen(Color.rgb(red / count, green / count, blue / count))
        }

        fun fromJson(json: JSONObject) = Screen(json.optInt("color", GREEN), json.float("reach", 0.35f), json.float("soft", 0.25f))
    }
}

/** The outline of a layer. */
enum class Cutout(val round: Float) { PLAIN(0f), ROUNDED(0.09f), CIRCLE(0.5f) }

/** A photo, a video or a sticker that lies over the clips. */
data class Layer(
    /** The file, or for a [sticker] what to draw. */
    val address: String,
    val kind: Kind,
    /** How many times as wide as high its picture is. */
    val ratio: Float = 1f,
    /** The whole file, for a video. */
    val lengthMs: Long = 0,
    val fromMs: Long = 0,
    /** When it comes, and how long it stays. */
    val atMs: Long = 0,
    val takeMs: Long = 3_000,
    val speed: Float = 1f,
    val dress: Dress = Dress.NONE,
    val spot: Spot = Spot(),
    val keys: List<Key> = emptyList(),
    val cutout: Cutout = Cutout.PLAIN,
    /** The color that is not drawn. */
    val screen: Screen? = null,
    val volume: Float = 1f,
    /** Only voices are heard, without the noise around them. */
    val clean: Boolean = false,
) {
    enum class Kind { PHOTO, VIDEO, STICKER }

    val endMs: Long get() = atMs + takeMs

    val isHeard: Boolean get() = kind == Kind.VIDEO && volume > 0

    /** What is heard of it. */
    fun sound() = Sound(address, "", Sound.Kind.VIDEO, lengthMs, fromMs, (takeMs * speed).roundToLong().coerceAtMost(lengthMs - fromMs), atMs, volume, speed = speed, clean = clean)

    /** What is done to its picture. A circle takes a square out of the middle. */
    val shown: Dress get() {
        val own = dress.ratio(ratio)
        if (cutout != Cutout.CIRCLE || own == 1f) return dress
        val crop = dress.crop
        val (wide, high) = if (own > 1) crop.width / own to crop.height else crop.width to crop.height * own
        val (x, y) = (crop.left + crop.right) / 2 to (crop.top + crop.bottom) / 2
        return dress.copy(crop = Crop(x - wide / 2, y - high / 2, x + wide / 2, y + high / 2))
    }

    /** How large it is as parts of the width and height of a video of [shape], when it is as large as [spot] says. */
    fun size(spot: Spot, shape: Float): Pair<Float, Float> = spot.size to spot.size * shape / shown.ratio(ratio)

    /** Where it is at [ms] of the project. */
    fun spotAt(ms: Long): Spot = keys.at(ms - atMs, spot)

    /** At [spot] when the project is at [ms]. As soon as it has keys, each place gets its own. */
    fun put(ms: Long, spot: Spot): Layer = if (keys.isEmpty()) copy(spot = spot) else copy(keys = keys.with((ms - atMs).coerceIn(0, takeMs), spot))

    /** Shown from [from] to [to], as far as its file is long enough. */
    fun lasting(from: Long, to: Long): Layer {
        val length = (to - from).coerceAtLeast(Clip.SHORTEST_MS).let { if (kind == Kind.VIDEO) it.coerceAtMost((lengthMs / speed).toLong()) else it }
        return copy(atMs = from.coerceAtLeast(0), takeMs = length, fromMs = if (kind == Kind.VIDEO) fromMs.coerceAtMost((lengthMs - length * speed).toLong().coerceAtLeast(0)) else 0)
    }

    fun toJson(): JSONObject = JSONObject().put("address", address).put("kind", kind.name).put("ratio", ratio.toDouble()).put("length", lengthMs).put("from", fromMs)
        .put("at", atMs).put("take", takeMs).put("speed", speed.toDouble()).put("dress", dress.toJson()).put("spot", spot.toJson()).put("keys", keys.toJsonArray(Key::toJson)).put("cutout", cutout.name)
        .putOpt("screen", screen?.toJson()).put("volume", volume.toDouble()).put("clean", clean)

    companion object {
        fun fromJson(json: JSONObject): Layer? {
            return Layer(
                address = json.text("address") ?: return null, kind = json.one("kind", Kind.PHOTO), ratio = json.float("ratio", 1f).takeIf { it > 0 } ?: 1f,
                lengthMs = json.optLong("length"), fromMs = json.optLong("from"), atMs = json.optLong("at"), takeMs = json.optLong("take", 3_000),
                speed = json.float("speed", 1f).takeIf { it > 0 } ?: 1f, dress = json.optJSONObject("dress")?.let(Dress::fromJson) ?: Dress.NONE,
                spot = json.optJSONObject("spot")?.let(Spot::fromJson) ?: Spot(), keys = json.optJSONArray("keys").mapObjects(Key::fromJson), cutout = json.one("cutout", Cutout.PLAIN),
                screen = json.optJSONObject("screen")?.let(Screen::fromJson), volume = json.float("volume", 1f), clean = json.optBoolean("clean"),
            )
        }
    }
}
