package app.videohook.edit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import java.text.Bidi
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Something that is drawn: [paint] makes its picture once for each [key], and it stands at every one of [places]. */
internal class Piece(val key: Any, val places: List<Place>, val paint: () -> Bitmap?)

/** A moment of a video with a song: what is heard then in [bands], and how many seconds ago the drums were hit. */
internal class Now(val ms: Long, val lengthMs: Long, val bands: FloatArray, val sinceHit: Float) {
    val seconds = ms / 1000f

    /** How much of the video is over. */
    val done = (ms.toFloat() / lengthMs.coerceAtLeast(1)).coerceIn(0f, 1f)

    /** How strong the deep sounds are. */
    val bass = bands.take(4).average().toFloat()
    val hit = exp(-6f * sinceHit)
}

/** Where everything goes in a video that is [w] by [h] points large. The photo and what holds it are in a square around [cx] and [cy] that reaches [r] to each side. */
internal class Room(val w: Float, val h: Float, photo: SongPhoto) {
    val side = minOf(w, h)

    // A strip of film goes from one side to the other, so that nothing fits beside it.
    val isWide = w > h * 1.2f && photo.scene != Scene.FILM
    private val isTall = h > w * 1.5f
    private val isSquare = !isWide && h < w * 1.1f
    private val words = photo.verse != Verse.NONE && photo.lines.any { it.text.isNotBlank() }

    val cx = if (isWide) 0.27f * w else w / 2
    val cy = h * if (isWide) 0.5f else if (isTall) (if (words) 0.365f else 0.385f) else if (isSquare) (if (words) 0.325f else 0.36f) else if (words) 0.335f else 0.37f

    // A wave around the photo needs a place too.
    val r = (if (isWide) 0.38f * h else side * if (isTall) 0.42f else if (isSquare) (if (words) 0.285f else 0.31f) else 0.33f) * if (photo.shownRipple.isRound) 0.84f else 1f

    /** The middle of everything that is written, and how wide it can be. */
    val textX = if (isWide) 0.72f * w else w / 2
    val textRoom = (if (isWide) 0.46f else 0.86f) * w
    val titleY = h * if (isWide) (if (words) 0.25f else 0.36f) else if (isTall) (if (words) 0.655f else 0.7f) else if (words) 0.67f else 0.745f
    val singerY = titleY + side * 0.066f
    val rippleY = h * if (isWide) (if (words) 0.47f else 0.63f) else if (isTall) (if (words) 0.76f else 0.81f) else if (words) 0.81f else 0.89f
    val rippleWidth = if (isWide) 0.42f * w else 0.76f * w
    val rippleHeight = side * if (isWide || isTall) 0.12f else 0.09f
    val verseY = h * if (isWide) 0.72f else if (isTall) 0.875f else 0.9f
}

/** Everything that is drawn over the clip of a project that has a [SongPhoto]. It knows nothing about the graphics chip, so that pictures of it can be made without one. */
internal class SongShow(private val painter: Painter, private val width: Int, private val height: Int) {
    private val w = width.toFloat()
    private val h = height.toFloat()
    private val sizes = HashMap<Any, Pair<Int, Int>>()

    /** What is behind the things in the air, and what is before them. */
    class Layers(val behind: List<Piece>, val before: List<Piece>, val written: List<Piece>)

    /** [cards] come from the function of that name, and [bands] are missing until someone has listened to the song. */
    fun at(project: Project, photo: SongPhoto, cards: Map<Int, Bitmap>, bands: Bands?, ms: Long): Layers {
        val hit = bands?.hits?.lastOrNull { it <= ms }?.let { (ms - it) / 1000f } ?: 9f
        val now = Now(ms, project.lengthMs, bands?.at(ms) ?: FloatArray(Bands.COUNT), hit)
        val room = Room(w, h, photo)
        val isDeep = photo.isDeep && BACK in cards
        val scene = SceneArt(painter, room, photo, cards[PHOTO], now, isDeep)
        val behind = ArrayList<Piece>()
        val before = ArrayList<Piece>()
        if (isDeep) {
            // What is farther away moves less.
            val move = project.clips.first().motion.at(now.seconds, now.lengthMs / 1000f, hit)
            behind += card(cards.getValue(BACK), move, 0.55f)
            scene.behindPeople().let(behind::addAll)
            cards[PERSON]?.let { before += card(it, move, 1.5f) }
        }
        (if (photo.isDeep) before else behind) += scene.ground()
        before += scene.things()
        if (project.blooms) before += scene.blooms()
        val written = ArrayList<Piece>()
        written += ripple(photo, scene, room, now)
        written += scene.written()
        written += verse(project, photo, scene, room, ms)
        return Layers(behind, before, written)
    }

    private fun card(picture: Bitmap, move: Move, part: Float): Piece {
        val scale = 1 + (move.scale - 1) * part
        return Piece(picture, listOf(Place(0.5f + move.x * part, 0.5f + move.y * part, scale, scale, move.turn * part))) { picture }
    }

    // The wave

    private fun ripple(photo: SongPhoto, scene: SceneArt, room: Room, now: Now): List<Piece> {
        val kind = photo.shownRipple
        val color = scene.waveColor
        fun value(at: Float): Float = (at.coerceIn(0f, 1f) * (Bands.COUNT - 1)).let { place ->
            val first = place.toInt()
            now.bands[first] + (now.bands[minOf(first + 1, Bands.COUNT - 1)] - now.bands[first]) * (place - first)
        }
        // Deep sounds are in the middle, so that both sides move alike.
        fun mirrored(index: Int, count: Int) = value(kotlin.math.abs(index - (count - 1) / 2f) / ((count - 1) / 2f))
        fun around(index: Int, count: Int) = value(kotlin.math.abs(index - count / 2f) / (count / 2f)) * 0.85f + 0.02f
        fun place(x: Float, y: Float, wide: Float, high: Float, turn: Float = 0f, alpha: Float = 1f) = Place(x / w, y / h, wide / w, high / h, turn, alpha)
        val y = scene.rippleY
        val wide = room.rippleWidth
        val high = room.rippleHeight
        val left = room.textX - wide / 2
        val bar = "ripple bar" to color
        val dot = "ripple dot" to color
        fun paintBar() = createBitmap(20, 80).also { Canvas(it).drawRoundRect(0f, 0f, 20f, 80f, 10f, 10f, filled(color)) }
        fun paintDot() = createBitmap(32, 32).also { Canvas(it).drawCircle(16f, 16f, 14.5f, filled(color)) }
        val (ringX, ringY, ring) = scene.ring
        return when (kind) {
            Ripple.NONE -> emptyList()
            Ripple.BARS -> listOf(Piece(bar, List(41) {
                val tall = high * (0.05f + 0.95f * mirrored(it, 41))
                place(left + wide * (it + 0.5f) / 41, y + high / 2 - tall / 2, wide / 41 * 0.58f, tall)
            }, ::paintBar))

            Ripple.MIRROR -> listOf(Piece(bar, List(49) { place(left + wide * (it + 0.5f) / 49, y, wide / 49 * 0.46f, high * (0.05f + 0.95f * mirrored(it, 49))) }, ::paintBar))
            Ripple.DOTS -> listOf(Piece(dot, buildList {
                val step = wide / 33
                for (column in 0 until 33) {
                    val lit = (mirrored(column, 33) * 6).toInt()
                    for (row in 0..5) if (row <= lit) add(place(left + step * (column + 0.5f), y + high / 2 - row * step * 0.92f, step * 0.62f, step * 0.62f, alpha = 1f - row * 0.09f))
                }
            }, ::paintDot))

            Ripple.LINE -> listOf(Piece(bar, buildList {
                val count = 96
                fun at(i: Int): Float {
                    val part = i / count.toFloat()
                    val edge = sin(part * PI.toFloat())
                    return y + high * 0.62f * edge * (0.12f + value(kotlin.math.abs(part - 0.5f) * 1.4f)) * sin(part * 34f + now.seconds * 7f) * 0.8f
                }
                for (i in 0 until count) {
                    val (from, to) = at(i) to at(i + 1)
                    val across = wide / count
                    val long = kotlin.math.hypot(across, to - from)
                    add(place(left + across * (i + 0.5f), (from + to) / 2, room.side * 0.006f, long * 1.25f, 90f + Math.toDegrees(kotlin.math.atan2(to - from, across).toDouble()).toFloat()))
                }
            }, ::paintBar))

            Ripple.RING -> listOf(Piece(bar, List(84) {
                val long = room.r * (0.035f + 0.24f * around(it, 84))
                val turn = 2 * PI.toFloat() * it / 84
                val far = ring + room.r * 0.03f + long / 2
                place(ringX + far * sin(turn), ringY - far * cos(turn), 2 * PI.toFloat() * ring / 84 * 0.5f, long, turn * 180 / PI.toFloat())
            }, ::paintBar))

            Ripple.HALO -> listOf(Piece(dot, buildList {
                for (it in 0 until 72) for (row in 0..1) {
                    val turn = 2 * PI.toFloat() * it / 72 + row * 0.044f
                    val far = ring + room.r * (0.05f + (0.26f - row * 0.13f) * around(it, 72))
                    val size = room.r * (0.034f - 0.01f * row)
                    add(place(ringX + far * sin(turn), ringY - far * cos(turn), size, size, alpha = 1f - row * 0.45f))
                }
            }, ::paintDot))

            Ripple.CIRCLES -> listOf(Piece("ripple circle" to color, List(3) {
                val part = (now.seconds / 2.4f + it / 3f) % 1f
                val size = 2 * ring * (1f + 0.24f * part)
                place(ringX, ringY, size, size, alpha = (1 - part) * (0.25f + 0.75f * now.bass))
            }) { createBitmap(512, 512).also { Canvas(it).drawCircle(256f, 256f, 250f, stroked(color, 7f)) } })
        }
    }

    // The words of the song

    private fun verse(project: Project, photo: SongPhoto, scene: SceneArt, room: Room, ms: Long): List<Piece> {
        val lines = project.sung
        val kind = scene.verse
        if (kind == Verse.NONE || lines.isEmpty()) return emptyList()
        val y = (scene.verseY + (h * 0.14f - scene.verseY) * photo.up) / h
        val at = lines.indexOfLast { it.fromMs <= ms }
        val line = lines.getOrNull(at)?.takeIf { ms < it.toMs }
        fun words(text: String, size: Float, entry: Entry = Entry.NONE) = Words(text, photo.face, photo.ink, photo.color, (size * photo.size).coerceIn(Words.SIZES), room.textX / w, y, entry = entry)
        return when (kind) {
            Verse.NONE -> emptyList()
            Verse.LINE -> listOfNotNull(line?.let { said(words(it.text, 0.062f, Entry.RISE), it, ms, room) })
            Verse.LARGE -> listOfNotNull(line?.let { said(words(it.text, 0.1f, Entry.POP), it, ms, room) })
            Verse.WORDS -> listOfNotNull(line?.let { sung ->
                val written = words(sung.text, 0.07f, Entry.WORDS)
                // All of it can be read for a moment before the next line comes.
                val steps = painter.steps(written)
                val step = ((ms - sung.fromMs) * steps / ((sung.toMs - sung.fromMs) * 0.8f).coerceAtMost(steps * 520f)).toInt() + 1
                text(written, room, step.coerceIn(1, steps))
            })

            Verse.FILL -> line?.let { fill(words(it.text, 0.062f), it, ms, room) }.orEmpty()
            Verse.THREE, Verse.PAGE -> page(lines, at, ms, room, if (kind == Verse.PAGE) 3 else 1, y) { words(it, if (kind == Verse.PAGE) 0.058f else 0.054f) }
        }
    }

    private fun size(words: Words, room: Room): Pair<Int, Int> = sizes.getOrPut(words) { painter.size(words, width, height, room.textRoom / w) }

    private fun text(words: Words, room: Room, step: Int = 1): Piece {
        val still = words.copy(x = 0f, y = 0f)
        val (wide, high) = size(still, room)
        return Piece(Triple(still, step, "sung"), listOf(Place(words.x, words.y, wide / w, high / h, fromRight = isFromRight(words.text)))) { painter.words(still, step, width, height, room.textRoom / w) }
    }

    /** One line that comes and goes as its [Words.entry] says. */
    private fun said(words: Words, line: SungLine, ms: Long, room: Room): Piece {
        val still = text(words, room)
        return Piece(still.key, still.places.map { words.entry.place(it, ms - line.fromMs, line.toMs - ms) }, still.paint)
    }

    /** The line fills with color while it is sung. */
    private fun fill(words: Words, line: SungLine, ms: Long, room: Room): List<Piece> {
        val rows = rows(words, room)
        val letters = rows.sumOf { it.length }.coerceAtLeast(1)
        val sung = ((ms - line.fromMs) / ((line.toMs - line.fromMs) * 0.92f)).coerceIn(0f, 1f) * letters
        val alpha = ease((ms - line.fromMs) / 220f) * ease((line.toMs - ms) / 200f)
        val pieces = rows.map { text(words.copy(text = it), room) }
        val step = pieces.maxOf { it.places.first().height } * 0.72f
        var before = 0
        return pieces.flatMapIndexed { index, piece ->
            val place = piece.places.first().let { it.copy(y = it.y + (index - (pieces.size - 1) / 2f) * step) }
            val part = ((sung - before) / rows[index].length.coerceAtLeast(1)).coerceIn(0f, 1f)
            before += rows[index].length
            // Each has a soft edge beside its letters, and nothing is sung there.
            listOf(Piece(piece.key, listOf(place.copy(alpha = 0.38f * alpha)), piece.paint), Piece(piece.key, listOf(place.copy(alpha = alpha, shown = part)), piece.paint)).filter { it.places.first().shown > 0 }
        }
    }

    /** The text of [words] in rows that each fit beside each other in one line. */
    private fun rows(words: Words, room: Room): List<String> {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = painter.face(words.face); textSize = words.size * room.side }
        val most = room.textRoom - words.size * room.side
        val rows = ArrayList<String>()
        val wide = paint.measureText(words.text)
        val each = wide / ceil(wide / most).coerceAtLeast(1f)
        var row = ""
        for (word in words.text.split(' ').filter(String::isNotEmpty)) {
            val longer = if (row.isEmpty()) word else "$row $word"
            if (row.isNotEmpty() && (paint.measureText(longer) > most || paint.measureText(row) >= each * 0.94f)) {
                rows += row
                row = word
            } else {
                row = longer
            }
        }
        if (row.isNotEmpty()) rows += row
        return rows
    }

    /** The line that is sung between [reach] lines before and after it, which move up one by one. */
    private fun page(lines: List<SungLine>, at: Int, ms: Long, room: Room, reach: Int, middle: Float, words: (String) -> Words): List<Piece> {
        val moved = if (at < 0) 0f else ease((ms - lines[at].fromMs) / 420f)
        val pieces = (at - reach - 1..at + reach + 1).filter { it in lines.indices }.map { it to text(words(lines[it].text), room) }
        if (pieces.isEmpty()) return emptyList()
        val gap = 0.006f * room.side / h
        // Where each of them would be if the line that is sung now was in the middle.
        val high = pieces.associate { (index, piece) -> index to piece.places.first().height }
        fun distance(from: Int, to: Int): Float {
            var sum = 0f
            for (i in minOf(from, to) until maxOf(from, to)) sum += ((high[i] ?: 0f) + (high[i + 1] ?: 0f)) / 2 * 0.86f + gap
            return if (to > from) sum else -sum
        }
        val shift = if (at < 0) distance(0, 0) else distance(at - 1, at) * (1 - moved)
        return pieces.mapNotNull { (index, piece) ->
            val away = kotlin.math.abs(index - at + (1 - moved))
            val y = middle + distance(at.coerceAtLeast(0), index) + if (at in 1..lines.lastIndex) shift else 0f
            val near = (1 - away).coerceIn(0f, 1f)
            val alpha = (0.4f + 0.6f * near) * (reach + 1 - away).coerceIn(0f, 1f)
            if (alpha <= 0) null else Piece(piece.key, piece.places.map { it.copy(y = y, width = it.width * (0.84f + 0.16f * near), height = it.height * (0.84f + 0.16f * near), alpha = alpha) }, piece.paint)
        }
    }

    companion object {
        /** The photo as the scene needs it, and with depth what is behind the people in it and they themselves. */
        const val PHOTO = 0
        const val BACK = -1
        const val PERSON = -2

        fun isFromRight(text: String): Boolean = Bidi(text, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).baseIsLeftToRight().not()
    }
}

/** One line of text that ends with dots where it is wider than [room]. */
internal fun label(text: String, paint: TextPaint, room: Float): Bitmap {
    val edge = paint.textSize * 0.3f
    val shown = TextUtils.ellipsize(text, paint, (room - 2 * edge).coerceAtLeast(1f), TextUtils.TruncateAt.END)
    val wide = ceil(paint.measureText(shown, 0, shown.length)).toInt().coerceAtLeast(1)
    val layout = StaticLayout.Builder.obtain(shown, 0, shown.length, paint, wide + 2).setMaxLines(1).setIncludePad(false).build()
    return createBitmap((wide + 2 * edge).toInt() + 2, (layout.height + 2 * edge).toInt()).also { bitmap -> Canvas(bitmap).withTranslation(edge, edge) { layout.draw(this) } }
}

/** Draws [piece] the way that the graphics chip does. */
internal fun Canvas.draw(piece: Piece, width: Int, height: Int, picture: Bitmap) {
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    for (place in piece.places) {
        if (place.alpha <= 0.004f) continue
        val (halfX, halfY) = place.width * width / 2 to place.height * height / 2
        val (x, y) = place.x * width to place.y * height
        paint.alpha = (place.alpha.coerceIn(0f, 1f) * 255).toInt()
        paint.xfermode = if (place.shines) PorterDuffXfermode(PorterDuff.Mode.ADD) else null
        withRotation(place.turn, x, y) {
            val room = android.graphics.RectF(x - halfX, y - halfY, x + halfX, y + halfY)
            save()
            if (place.shown < 1) if (place.fromRight) clipRect(room.right - place.shown * room.width(), room.top, room.right, room.bottom) else clipRect(room.left, room.top, room.left + place.shown * room.width(), room.bottom)
            drawBitmap(picture, null, room, paint)
            restore()
        }
    }
}
