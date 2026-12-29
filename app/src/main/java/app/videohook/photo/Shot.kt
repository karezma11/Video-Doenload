package app.videohook.photo

import app.videohook.data.mapObjects
import app.videohook.data.text
import app.videohook.data.toJsonArray
import app.videohook.edit.Frame
import app.videohook.edit.Layer
import app.videohook.edit.Words
import app.videohook.edit.float
import app.videohook.edit.one
import org.json.JSONObject

/** A part of the photo that is changed on its own. */
data class Touch(val area: Area, val adjust: Adjust = Adjust.PLAIN) {
    fun toJson(): JSONObject = JSONObject().put("area", area.toJson()).put("adjust", adjust.toJson())

    companion object {
        fun fromJson(json: JSONObject) = Touch(Area.fromJson(json.optJSONObject("area") ?: JSONObject()), Adjust.fromJson(json.optJSONObject("adjust") ?: JSONObject()))
    }
}

/** The filter that a photo wears: one of the [Filter]s, or the colors out of a [table] that someone brought along. */
data class Worn(val filter: Filter? = null, val table: String? = null, val strength: Float = 1f) {
    val isNone get() = filter == null && table == null

    fun toJson(): JSONObject = JSONObject().putOpt("filter", filter?.name).putOpt("table", table).put("strength", strength.toDouble())

    companion object {
        val NONE = Worn()

        fun fromJson(json: JSONObject) = Worn(Filter.named(json.text("filter")), json.text("table"), json.float("strength", 1f).coerceIn(0f, 1f))
    }
}

/** A picture that covers a part of the photo, such as what was put in the place of something that was erased. Its edges are parts of the photo. */
data class Patch(val file: String, val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun toJson(): JSONObject = JSONObject().put("file", file).put("left", left.toDouble()).put("top", top.toDouble()).put("right", right.toDouble()).put("bottom", bottom.toDouble())

    companion object {
        fun fromJson(json: JSONObject): Patch? {
            return Patch(json.text("file") ?: return null, json.float("left", 0f), json.float("top", 0f), json.float("right", 1f), json.float("bottom", 1f)).takeIf { it.right > it.left && it.bottom > it.top }
        }
    }
}

/** What is behind [subject], in the place of what was there. */
data class Backdrop(
    val subject: Area,
    val kind: Kind = Kind.CLEAR,
    val color: Int = -1,
    /** What [color] turns into on the way down. */
    val second: Int = color,
    /** The picture for [Kind.PICTURE]. */
    val file: String? = null,
    /** How blurred it is, from 0 to 1. */
    val blur: Float = 0.45f,
) {
    enum class Kind {
        /** The photo as it is. The subject stays known for the others. */
        OWN, CLEAR, COLOR, GRADIENT, PICTURE, BLUR
    }

    fun toJson(): JSONObject = JSONObject().put("subject", subject.toJson()).put("kind", kind.name).put("color", color).put("second", second).putOpt("file", file).put("blur", blur.toDouble())

    companion object {
        fun fromJson(json: JSONObject): Backdrop? {
            val color = json.optInt("color", -1)
            return Backdrop(Area.fromJson(json.optJSONObject("subject") ?: return null), json.one("kind", Kind.OWN), color, json.optInt("second", color), json.text("file"), json.float("blur", 0.45f))
        }
    }
}

/** How much the faces in a photo are cared for, each from 0 to 1. The files show where their skin, their teeth and red eyes are. */
data class Beauty(
    val skin: String? = null, val teeth: String? = null, val eyes: String? = null,
    val smooth: Float = 0f, val glow: Float = 0f, val white: Float = 0f, val calm: Float = 0f,
) {
    /** The same as changes to parts of the photo. */
    fun touches(): List<Touch> = listOfNotNull(
        skin?.takeIf { smooth > 0 || glow > 0 }?.let { found(it, Adjust.PLAIN.with(Dial.SMOOTH, smooth * 0.9f).with(Dial.CLARITY, -0.22f * smooth).with(Dial.EXPOSURE, 0.16f * glow).with(Dial.SHADOWS, 0.18f * glow)) },
        teeth?.takeIf { white > 0 }?.let { found(it, Adjust.PLAIN.with(Dial.SATURATION, -0.75f * white).with(Dial.EXPOSURE, 0.24f * white)) },
        eyes?.takeIf { calm > 0 }?.let { found(it, Adjust.PLAIN.with(Dial.SATURATION, -calm).with(Dial.EXPOSURE, -0.55f * calm)) },
    )

    private fun found(file: String, adjust: Adjust) = Touch(Area(Area.Kind.FOUND, file = file), adjust)

    fun toJson(): JSONObject = JSONObject().putOpt("skin", skin).putOpt("teeth", teeth).putOpt("eyes", eyes)
        .put("smooth", smooth.toDouble()).put("glow", glow.toDouble()).put("white", white.toDouble()).put("calm", calm.toDouble())

    companion object {
        fun fromJson(json: JSONObject) = Beauty(json.text("skin"), json.text("teeth"), json.text("eyes"), json.float("smooth", 0f), json.float("glow", 0f), json.float("white", 0f), json.float("calm", 0f))
    }
}

/** A border around the photo. [width] is a part of its shorter side, and [round] is how round its corners are. */
data class Rim(val width: Float = 0f, val color: Int = -1, val round: Float = 0f) {
    val isNone get() = width <= 0 && round <= 0

    fun toJson(): JSONObject = JSONObject().put("width", width.toDouble()).put("color", color).put("round", round.toDouble())

    companion object {
        val NONE = Rim()

        fun fromJson(json: JSONObject) = Rim(json.float("width", 0f).coerceIn(0f, 0.3f), json.optInt("color", -1), json.float("round", 0f).coerceIn(0f, 0.5f))
    }
}

/** A photo that is being edited, as everything that is done to it. The photo itself never changes. */
data class Shot(
    val id: String,
    /** The photo, in the folder of this shot. */
    val base: String,
    val width: Int,
    val height: Int,
    val name: String = "",
    val patches: List<Patch> = emptyList(),
    val beauty: Beauty = Beauty(),
    val backdrop: Backdrop? = null,
    val pose: Pose = Pose.PLAIN,
    val adjust: Adjust = Adjust.PLAIN,
    val touches: List<Touch> = emptyList(),
    val worn: Worn = Worn.NONE,
    val frame: Frame = Frame.NONE,
    /** The color of the frame. 0 is its own. */
    val tint: Int = 0,
    val rim: Rim = Rim.NONE,
    val stickers: List<Layer> = emptyList(),
    val words: List<Words> = emptyList(),
    val changedAt: Long = 0,
) {
    /** Whether it looks the way it was brought here. */
    val isPlain get() = this == Shot(id, base, width, height, name, changedAt = changedAt, beauty = beauty.copy(smooth = 0f, glow = 0f, white = 0f, calm = 0f), backdrop = backdrop?.takeIf { it.kind == Backdrop.Kind.OWN })

    /** Whether some of the finished picture can be seen through. */
    val isClear get() = backdrop?.kind == Backdrop.Kind.CLEAR || rim.round > 0

    /** How large the finished photo is, with its border. */
    val size: Pair<Int, Int> get() = pose.size(width, height).let { (wide, high) -> (minOf(wide, high) * rim.width * 2).toInt().let { wide + it to high + it } }

    /** The looks of [other] on this photo, as far as they aren't about what can be seen in it. */
    fun like(other: Shot): Shot = copy(adjust = other.adjust, worn = other.worn, frame = other.frame, tint = other.tint, rim = other.rim)

    fun toJson(): JSONObject = JSONObject().put("id", id).put("base", base).put("width", width).put("height", height).put("name", name)
        .put("patches", patches.toJsonArray(Patch::toJson)).put("beauty", beauty.toJson()).putOpt("backdrop", backdrop?.toJson()).put("pose", pose.toJson()).put("adjust", adjust.toJson())
        .put("touches", touches.toJsonArray(Touch::toJson)).put("worn", worn.toJson()).put("frame", frame.name).put("tint", tint).put("rim", rim.toJson())
        .put("stickers", stickers.toJsonArray(Layer::toJson)).put("words", words.toJsonArray(Words::toJson)).put("changedAt", changedAt)

    companion object {
        fun fromJson(json: JSONObject): Shot? {
            return Shot(
                json.text("id") ?: return null, json.text("base") ?: return null, json.optInt("width").takeIf { it > 0 } ?: return null, json.optInt("height").takeIf { it > 0 } ?: return null, json.optString("name"),
                json.optJSONArray("patches").mapObjects(Patch::fromJson), json.optJSONObject("beauty")?.let(Beauty::fromJson) ?: Beauty(), json.optJSONObject("backdrop")?.let(Backdrop::fromJson),
                json.optJSONObject("pose")?.let(Pose::fromJson) ?: Pose.PLAIN, json.optJSONObject("adjust")?.let(Adjust::fromJson) ?: Adjust.PLAIN, json.optJSONArray("touches").mapObjects(Touch::fromJson),
                json.optJSONObject("worn")?.let(Worn::fromJson) ?: Worn.NONE, json.one("frame", Frame.NONE), json.optInt("tint"), json.optJSONObject("rim")?.let(Rim::fromJson) ?: Rim.NONE,
                json.optJSONArray("stickers").mapObjects(Layer::fromJson), json.optJSONArray("words").mapObjects(Words::fromJson), json.optLong("changedAt"),
            )
        }
    }
}

/** The colors and effects of a photo that someone made and kept. */
data class Recipe(val id: String, val name: String, val adjust: Adjust, val worn: Worn) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("adjust", adjust.toJson()).put("worn", worn.toJson())

    companion object {
        fun fromJson(json: JSONObject): Recipe? {
            return Recipe(json.text("id") ?: return null, json.optString("name"), json.optJSONObject("adjust")?.let(Adjust::fromJson) ?: Adjust.PLAIN, json.optJSONObject("worn")?.let(Worn::fromJson) ?: Worn.NONE)
        }
    }
}
