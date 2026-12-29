package app.videohook.edit

import androidx.annotation.StringRes
import app.videohook.R
import app.videohook.edit.templates.baby
import app.videohook.edit.templates.beat
import app.videohook.edit.templates.cinema
import app.videohook.edit.templates.days
import app.videohook.edit.templates.effects
import app.videohook.edit.templates.faith
import app.videohook.edit.templates.family
import app.videohook.edit.templates.food
import app.videohook.edit.templates.intros
import app.videohook.edit.templates.love
import app.videohook.edit.templates.occasions
import app.videohook.edit.templates.photos
import app.videohook.edit.templates.retro
import app.videohook.edit.templates.shop
import app.videohook.edit.templates.sport
import app.videohook.edit.templates.style
import app.videohook.edit.templates.travel
import app.videohook.edit.templates.words
import java.util.Calendar

/** One place in a template that a clip goes into. */
class Slot(
    val ms: Long, val cut: Cut = Cut.NONE, val motion: Motion = Motion.NONE, val pace: Pace = Pace.EVEN, val speed: Float = 1f, val effect: Effect = Effect.NONE,
)

/** When words of a template are shown. */
sealed interface During {
    /** The first [ms]. */
    class Start(val ms: Long) : During

    /** The last [ms]. */
    class End(val ms: Long) : During

    class At(val fromMs: Long, val toMs: Long) : During

    data object Whole : During

    /**
     * With every clip whose place among [every] is [nth]. Its number takes the place of `%d`, counted down with [down].
     * With [lines], every clip gets another line of the text.
     */
    class Each(val every: Int = 1, val nth: Int = 0, val down: Boolean = false, val lines: Boolean = false) : During
}

/** Words that a template brings with it. What they say can be changed. */
class Line(@param:StringRes val text: Int, val during: During, val style: Words)

enum class Kind(@param:StringRes val title: Int) {
    BEAT(R.string.kind_beat), CINEMA(R.string.kind_cinema), EFFECTS(R.string.kind_effects), PHOTOS(R.string.kind_photos), OCCASIONS(R.string.kind_occasions),
    FAITH(R.string.kind_faith), LOVE(R.string.kind_love), BABY(R.string.kind_baby), FAMILY(R.string.kind_family), TRAVEL(R.string.kind_travel), DAYS(R.string.kind_days), FOOD(R.string.kind_food),
    SPORT(R.string.kind_sport), STYLE(R.string.kind_style), RETRO(R.string.kind_retro), WORDS(R.string.kind_words), SHOP(R.string.kind_shop), INTROS(R.string.kind_intros),
}

/**
 * A finished style that someone's own clips go into. It takes any number of them: after the last slot
 * the first one comes again.
 */
class Template(
    /** Projects remember it by this. */
    val name: String,
    @param:StringRes val title: Int,
    @param:StringRes val about: Int,
    val kind: Kind,
    val slots: List<Slot>,
    /** How many clips it looks best with. */
    val best: IntRange,
    val look: Look = Look.NONE,
    val strength: Float = 1f,
    val frame: Frame = Frame.NONE,
    val tint: Int = 0,
    val sparks: Sparks = Sparks.NONE,
    val layout: Layout = Layout.FULL,
    val shape: Shape = Shape.TALL,
    val lines: List<Line> = emptyList(),
    /** Its clips change with the beats of a song. */
    val onBeat: Boolean = false,
    /** Whether the sound of the clips is meant to be heard. */
    val sound: Boolean = false,
) {
    override fun toString() = name

    /**
     * Puts this style on the clips of [project], and takes more moments out of its videos when they are too few.
     * Its song stays. [text] looks up what words say.
     */
    fun on(project: Project, text: (Int) -> String): Project {
        val spread = project.spread(best.first)
        val clips = spread.clips.mapIndexed { index, clip ->
            val slot = slots[index % slots.size]
            clip.copy(
                pace = if (clip.photo) Pace.EVEN else slot.pace, drawn = emptyList(), speed = if (clip.photo) 1f else slot.speed, motion = slot.motion,
                cut = if (index == 0) Cut.NONE else slot.cut, effect = slot.effect, volume = if (sound || project.song == null && slot.pace == Pace.EVEN && slot.speed == 1f) 1f else 0f,
            ).lasting(slot.ms)
        }
        val filled = spread.copy(
            clips = clips, shape = shape, layout = layout, look = look, strength = strength, frame = frame, tint = tint, sparks = sparks, grain = 0f, onBeat = onBeat, template = name,
            words = lines.flatMap { it.words(clips.size, text) },
        )
        val made = if (onBeat) filled.toBeat() else filled
        // Words that come late have no place in a video that is short.
        return made.copy(words = made.words.filterNot { made.time(it).isEmpty() })
    }

    private fun Line.words(clips: Int, text: (Int) -> String): List<Words> {
        val words = style.copy(text = text(this.text).replace("%y", comingYear().toString()))
        return when (during) {
            is During.Start -> listOf(words.copy(toMs = during.ms))
            is During.End -> listOf(words.copy(fromMs = -during.ms))
            is During.At -> listOf(words.copy(fromMs = during.fromMs, toMs = during.toMs))
            During.Whole -> listOf(words)
            is During.Each -> (0 until clips).filter { it % during.every == during.nth }.map { clip ->
                val said = if (during.lines) words.text.lines().let { it[clip / during.every % it.size] } else words.text
                words.copy(clip = clip, text = said.replace("%d", (if (during.down) clips - clip else clip / during.every + 1).toString()))
            }
        }
    }

    companion object {
        /** All of them, kind by kind. */
        val entries: List<Template> by lazy {
            beat() + cinema() + effects() + photos() + occasions() + faith() + love() + baby() + family() + travel() + days() + food() + sport() + style() + retro() + words() + shop() + intros()
        }

        private val byName by lazy { entries.associateBy(Template::name) }

        fun named(name: String?): Template? = byName[name]

        /** The year that a new year's video is about. Many are made before it begins. */
        private fun comingYear(): Int = Calendar.getInstance().run { get(Calendar.YEAR) + if (get(Calendar.MONTH) >= Calendar.OCTOBER) 1 else 0 }
    }
}
