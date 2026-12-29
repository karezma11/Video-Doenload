package app.videohook.album

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import app.videohook.edit.arch
import app.videohook.edit.blend
import app.videohook.edit.chance
import app.videohook.edit.crescent
import app.videohook.edit.faint
import app.videohook.edit.filled
import app.videohook.edit.heart
import app.videohook.edit.star
import app.videohook.edit.stroked

/** The first page of an album. Each kind has one of its own. */
internal class Cover private constructor(
    /** Where the photo is on a page of this size. */
    val slot: (w: Float, h: Float) -> Slot,
    private val paint: Canvas.(sheet: AlbumPainter.CoverSheet, photo: Canvas.(Slot) -> Unit) -> Unit,
) {
    fun Canvas.draw(sheet: AlbumPainter.CoverSheet, photo: Canvas.(Slot) -> Unit) = paint(sheet, photo)

    companion object {
        fun of(kind: AlbumKind): Cover = all.getValue(kind)

        /** A box with its middle at [x] and [y], as parts of the page, that is [wide] of the shorter side wide and [high] of it high. */
        private fun box(w: Float, h: Float, x: Float, y: Float, wide: Float, high: Float): RectF {
            // On pages that are wide or square there is less room between the photo and the words.
            val side = minOf(w, h * 0.76f)
            return RectF(w * x - side * wide / 2, h * y - side * high / 2, w * x + side * wide / 2, h * y + side * high / 2)
        }

        private fun round(box: RectF, turn: Float = 0f) = FormedSlot(box, Path().apply { addOval(box, Path.Direction.CW) }, turn)

        /** With a half circle on top. */
        private fun gate(box: RectF) = FormedSlot(box, Path().apply { val far = box.width() / 2; addRoundRect(box, floatArrayOf(far, far, far, far, 0f, 0f, 0f, 0f), Path.Direction.CW) })

        private fun pointed(box: RectF) = FormedSlot(box, arch(box.width(), box.height()).apply { transform(Matrix().apply { setTranslate(box.left, box.top) }) })

        private fun around(slot: FormedSlot, by: Float): Path = Path(slot.path).apply {
            val box = RectF(slot.box)
            transform(Matrix().apply { setRectToRect(box, RectF(box).apply { inset(-by, -by) }, Matrix.ScaleToFit.FILL) })
        }

        private val all: Map<AlbumKind, Cover> = mapOf(
            AlbumKind.WEDDING to Cover({ w, h -> gate(box(w, h, 0.5f, 0.39f, 0.6f, 0.76f)) }) { sheet, photo ->
                with(sheet) {
                    fall(w, h, blend(theme.cover, Color.WHITE, 0.5f), theme.cover)
                    val slot = slot(AlbumKind.WEDDING, w, h) as FormedSlot
                    photo(slot)
                    drawPath(around(slot, side * 0.02f), gold(slot.box, theme.accent, side * 0.005f))
                    val line = RectF(side * 0.035f, side * 0.035f, w - side * 0.035f, h - side * 0.035f)
                    drawRect(line, gold(line, theme.accent, side * 0.004f))
                    drawRect(RectF(line).apply { inset(side * 0.012f, side * 0.012f) }, gold(line, theme.accent, side * 0.0018f))
                    title(RectF(w * 0.12f, h * 0.71f, w * 0.88f, h * 0.835f))
                    subtitle(RectF(w * 0.2f, h * 0.84f, w * 0.8f, h * 0.89f))
                    with(Decor) {
                        corner(AlbumKind.WEDDING, theme, side * 0.34f)
                        withRotation(180f, w / 2, h / 2) { corner(AlbumKind.WEDDING, theme, side * 0.34f) }
                    }
                }
            },
            AlbumKind.ENGAGEMENT to Cover({ w, h -> round(box(w, h, 0.5f, 0.375f, 0.66f, 0.66f)) }) { sheet, photo ->
                with(sheet) {
                    fall(w, h, blend(theme.cover, Color.WHITE, 0.45f), blend(theme.cover, theme.second, 0.22f))
                    val slot = slot(AlbumKind.ENGAGEMENT, w, h) as FormedSlot
                    glow(slot.box.centerX(), slot.box.centerY(), slot.box.width() * 0.75f, 0xB0FFFFFF.toInt())
                    photo(slot)
                    drawPath(around(slot, side * 0.02f), gold(slot.box, theme.accent, side * 0.008f))
                    with(Decor) {
                        val size = slot.box.width() * 0.36f
                        withTranslation(slot.box.right - size * 0.55f, slot.box.bottom - size * 0.4f) { withRotation(180f) { bouquet(theme, size) } }
                        withTranslation(slot.box.left + size * 0.1f, slot.box.top + size * 0.1f) { bouquet(theme, size * 0.8f) }
                        rings(w / 2, h * 0.705f, side * 0.045f, theme.accent)
                    }
                    title(RectF(w * 0.1f, h * 0.755f, w * 0.9f, h * 0.875f))
                    subtitle(RectF(w * 0.2f, h * 0.88f, w * 0.8f, h * 0.93f))
                }
            },
            AlbumKind.NEWBORN to Cover({ w, h -> round(box(w, h, 0.5f, 0.39f, 0.64f, 0.64f)) }) { sheet, photo ->
                with(sheet) {
                    fall(w, h, theme.cover, blend(theme.cover, Color.WHITE, 0.72f))
                    for (i in 0 until 26) drawPath(star(w * chance(i * 3), h * 0.62f * chance(i * 3 + 1), side * (0.007f + 0.016f * chance(i * 3 + 2)), 5, 0.48f), filled(if (i % 3 == 0) Color.WHITE else theme.second))
                    val slot = slot(AlbumKind.NEWBORN, w, h) as FormedSlot
                    // The moon that the photo leans against.
                    val far = slot.box.width() * 0.6f
                    drawCircle(slot.box.centerX(), slot.box.centerY(), far, filled(theme.second))
                    drawCircle(slot.box.centerX() + far * 0.12f, slot.box.centerY() - far * 0.05f, far * 0.93f, filled(Color.WHITE))
                    photo(slot)
                    with(Decor) {
                        cloud(slot.box.left + far * 0.1f, slot.box.bottom - far * 0.12f, far * 0.75f, Color.WHITE, theme.accent)
                        cloud(slot.box.right - far * 0.05f, slot.box.bottom + far * 0.02f, far * 0.58f, Color.WHITE, theme.accent)
                    }
                    title(RectF(w * 0.08f, h * 0.71f, w * 0.92f, h * 0.835f))
                    subtitle(RectF(w * 0.15f, h * 0.845f, w * 0.85f, h * 0.9f))
                }
            },
            AlbumKind.BIRTHDAY to Cover({ w, h -> Slot(box(w, h, 0.5f, 0.42f, 0.56f, 0.62f), -3f) }) { sheet, photo ->
                with(sheet) {
                    fall(w, h, blend(theme.cover, Color.WHITE, 0.3f), theme.cover)
                    for (i in 0 until 16) withRotation(i * 22.5f, w / 2, h * 0.42f) { drawPath(Path().apply { moveTo(w / 2, h * 0.42f); lineTo(w / 2 - side * 0.19f, -h); lineTo(w / 2 + side * 0.19f, -h); close() }, filled(if (i % 2 == 0) 0x40FFFFFF else 0)) }
                    val slot = slot(AlbumKind.BIRTHDAY, w, h)
                    with(Decor) {
                        confetti(side, theme, 46, w)
                        balloons(w * 0.13f, h * 0.15f, side * 0.085f, theme.accent, 0xFF4FA3C8.toInt(), theme.second)
                        balloons(w * 0.85f, h * 0.13f, side * 0.08f, 0xFF8E72C9.toInt(), theme.second, 0xFF5FB59A.toInt())
                    }
                    withRotation(slot.turn, slot.box.centerX(), slot.box.centerY()) {
                        val card = RectF(slot.box).apply { inset(-side * 0.025f, -side * 0.025f); bottom += side * 0.03f }
                        drawRect(RectF(card).apply { offset(side * 0.008f, side * 0.012f) }, filled(0x30000000))
                        drawRect(card, filled(Color.WHITE))
                    }
                    photo(slot)
                    title(RectF(w * 0.06f, h * 0.72f, w * 0.94f, h * 0.865f), theme.accent, side * 0.15f)
                    subtitle(RectF(w * 0.12f, h * 0.87f, w * 0.88f, h * 0.925f))
                }
            },
            AlbumKind.FAMILY to Cover({ w, h -> Slot(RectF(w * 0.1f, h * 0.09f, w * 0.9f, h * 0.63f)) }) { sheet, photo ->
                with(sheet) {
                    drawColor(theme.cover)
                    // Like the cloth of an old book.
                    pattern(Pattern.SQUARES, blend(theme.cover, Color.BLACK, 0.08f), w * 3, h * 3)
                    val slot = slot(AlbumKind.FAMILY, w, h)
                    val edge = side * 0.022f
                    drawRect(RectF(slot.box).apply { inset(-edge, -edge) }, filled(0xFFFFFDF8.toInt()))
                    photo(slot)
                    with(Decor) {
                        withTranslation(w * 0.045f, h * 0.045f) { corner(AlbumKind.FAMILY, theme, side * 0.26f) }
                        withTranslation(w * 0.955f, h * 0.675f) { withRotation(180f) { corner(AlbumKind.FAMILY, theme, side * 0.26f) } }
                    }
                    title(RectF(w * 0.08f, h * 0.7f, w * 0.92f, h * 0.835f))
                    drawLine(w * 0.42f, h * 0.853f, w * 0.58f, h * 0.853f, stroked(theme.second, side * 0.004f))
                    subtitle(RectF(w * 0.12f, h * 0.868f, w * 0.88f, h * 0.925f))
                }
            },
            AlbumKind.TRAVEL to Cover({ w, h -> Slot(RectF(0f, 0f, w, h * 0.7f)) }) { sheet, photo ->
                with(sheet) {
                    drawColor(theme.cover)
                    val slot = slot(AlbumKind.TRAVEL, w, h)
                    photo(slot)
                    // The hills in front of it.
                    drawPath(Path().apply { moveTo(0f, h * 0.655f); cubicTo(w * 0.25f, h * 0.6f, w * 0.4f, h * 0.71f, w * 0.62f, h * 0.665f); cubicTo(w * 0.8f, h * 0.63f, w * 0.9f, h * 0.65f, w, h * 0.63f); lineTo(w, h * 0.72f); lineTo(0f, h * 0.72f); close() }, filled(theme.accent))
                    drawPath(Path().apply { moveTo(0f, h * 0.7f); cubicTo(w * 0.3f, h * 0.665f, w * 0.55f, h * 0.73f, w, h * 0.67f); lineTo(w, h * 0.75f); lineTo(0f, h * 0.75f); close() }, filled(theme.cover))
                    with(Decor) {
                        route(w * 0.1f, h * 0.665f, w * 0.8f, h * 0.075f, Color.WHITE, side * 0.006f)
                        plane(w * 0.82f, h * 0.06f, side * 0.05f, 45f, Color.WHITE)
                    }
                    drawCircle(w * 0.1f, h * 0.665f, side * 0.014f, filled(theme.second))
                    title(RectF(w * 0.07f, h * 0.745f, w * 0.93f, h * 0.88f))
                    subtitle(RectF(w * 0.12f, h * 0.885f, w * 0.88f, h * 0.94f), theme.second)
                }
            },
            AlbumKind.GRADUATION to Cover({ w, h -> Slot(box(w, h, 0.5f, 0.43f, 0.58f, 0.68f)) }) { sheet, photo ->
                with(sheet) {
                    fall(w, h, blend(theme.cover, Color.WHITE, 0.08f), blend(theme.cover, Color.BLACK, 0.3f))
                    glow(w / 2, h * 0.4f, side * 0.7f, faint(theme.accent, 0.22f))
                    for (i in 0 until 60) {
                        val (x, y) = w * chance(i * 4) to h * 0.68f * chance(i * 4 + 1)
                        withRotation(360 * chance(i * 4 + 2), x, y) { drawRect(x, y, x + side * 0.016f, y + side * 0.006f, filled(faint(if (i % 3 == 0) Color.WHITE else theme.accent, 0.4f + 0.5f * chance(i * 4 + 3)))) }
                    }
                    val slot = slot(AlbumKind.GRADUATION, w, h)
                    photo(slot)
                    drawRect(RectF(slot.box).apply { inset(-side * 0.012f, -side * 0.012f) }, gold(slot.box, theme.accent, side * 0.012f))
                    drawRect(RectF(slot.box).apply { inset(-side * 0.03f, -side * 0.03f) }, gold(slot.box, theme.accent, side * 0.003f))
                    with(Decor) { withRotation(-9f, slot.box.left, slot.box.top) { cap(slot.box.left + side * 0.02f, slot.box.top - side * 0.01f, side * 0.13f, 0xFF223766.toInt(), theme.accent) } }
                    title(RectF(w * 0.07f, h * 0.735f, w * 0.93f, h * 0.87f))
                    subtitle(RectF(w * 0.12f, h * 0.875f, w * 0.88f, h * 0.93f))
                }
            },
            AlbumKind.RAMADAN to Cover({ w, h -> pointed(box(w, h, 0.5f, 0.42f, 0.56f, 0.78f)) }) { sheet, photo ->
                with(sheet) {
                    fall(w, h, blend(theme.cover, Color.WHITE, 0.06f), blend(theme.cover, Color.BLACK, 0.4f))
                    pattern(Pattern.TILES, faint(theme.accent, 1f), w, h)
                    drawRect(0f, 0f, w, h, filled(faint(theme.cover, 0.72f)))
                    val slot = slot(AlbumKind.RAMADAN, w, h) as FormedSlot
                    glow(w / 2, slot.box.centerY(), slot.box.height() * 0.72f, faint(theme.accent, 0.35f))
                    photo(slot)
                    drawPath(around(slot, side * 0.012f), gold(slot.box, theme.accent, side * 0.014f))
                    drawPath(around(slot, side * 0.042f), gold(slot.box, theme.accent, side * 0.004f))
                    with(Decor) {
                        for ((x, top, size) in listOf(Triple(0.08f, 0.2f, 0.05f), Triple(0.17f, 0.07f, 0.038f), Triple(0.92f, 0.2f, 0.05f), Triple(0.83f, 0.07f, 0.038f))) lantern(w * x, h * top, side * size, theme.accent)
                    }
                    drawPath(crescent(w / 2, slot.box.top - side * 0.085f, side * 0.032f), filled(theme.accent))
                    title(RectF(w * 0.08f, h * 0.755f, w * 0.92f, h * 0.89f))
                    subtitle(RectF(w * 0.12f, h * 0.89f, w * 0.88f, h * 0.94f))
                }
            },
            AlbumKind.PILGRIMAGE to Cover({ w, h -> gate(box(w, h, 0.5f, 0.46f, 0.6f, 0.66f)) }) { sheet, photo ->
                with(sheet) {
                    drawColor(theme.cover)
                    // Black cloth that is woven, with a band of gold.
                    pattern(Pattern.TILES, 0xFF3B3525.toInt(), w, h)
                    val band = RectF(0f, h * 0.055f, w, h * 0.055f + side * 0.12f)
                    drawRect(band, filled(blend(theme.accent, Color.BLACK, 0.55f)))
                    for (y in listOf(band.top, band.bottom)) drawRect(0f, y - side * 0.006f, w, y + side * 0.006f, filled(theme.accent))
                    val step = side * 0.1f
                    for (i in 0..(w / step).toInt() + 1) {
                        val x = w / 2 + (i - ((w / step).toInt() + 1) / 2) * step
                        drawPath(star(x, band.centerY(), side * 0.04f, 8, 0.66f), filled(theme.accent))
                        drawPath(star(x, band.centerY(), side * 0.02f, 8, 0.66f), filled(blend(theme.accent, Color.BLACK, 0.55f)))
                        drawPath(star(x + step / 2, band.centerY(), side * 0.012f, 4, 0.4f), filled(theme.accent))
                    }
                    val slot = slot(AlbumKind.PILGRIMAGE, w, h) as FormedSlot
                    photo(slot)
                    drawPath(around(slot, side * 0.012f), gold(slot.box, theme.accent, side * 0.012f))
                    drawPath(around(slot, side * 0.036f), gold(slot.box, theme.accent, side * 0.003f))
                    title(RectF(w * 0.08f, h * 0.755f, w * 0.92f, h * 0.88f))
                    subtitle(RectF(w * 0.12f, h * 0.885f, w * 0.88f, h * 0.94f))
                }
            },
            AlbumKind.FRIENDS to Cover({ w, h -> Slot(box(w, h, 0.5f, 0.4f, 0.68f, 0.62f), 3f) }) { sheet, photo ->
                with(sheet) {
                    drawColor(theme.cover)
                    pattern(Pattern.DOTS, 0xFFFFFFFF.toInt(), w, h)
                    drawCircle(w * 0.03f, h * 0.68f, side * 0.2f, filled(theme.second))
                    drawCircle(w * 0.98f, h * 0.09f, side * 0.24f, filled(theme.accent))
                    val slot = slot(AlbumKind.FRIENDS, w, h)
                    withRotation(slot.turn - 7f, slot.box.centerX(), slot.box.centerY()) { drawRect(RectF(slot.box).apply { inset(-side * 0.03f, -side * 0.03f) }, filled(theme.second)) }
                    withRotation(slot.turn, slot.box.centerX(), slot.box.centerY()) { drawRect(RectF(slot.box).apply { inset(-side * 0.025f, -side * 0.025f) }, filled(Color.WHITE)) }
                    photo(slot)
                    with(Decor) {
                        withRotation(-38f, slot.box.left, slot.box.top) { tape(slot.box.left, slot.box.top, side * 0.24f, side * 0.05f, theme.accent) }
                        withRotation(-34f, slot.box.right, slot.box.bottom) { tape(slot.box.right, slot.box.bottom, side * 0.24f, side * 0.05f, theme.accent) }
                        smile(w * 0.88f, h * 0.1f, side * 0.07f, 0xFFFFD34D.toInt())
                    }
                    drawPath(star(w * 0.1f, h * 0.075f, side * 0.05f, 5, 0.5f), filled(theme.accent))
                    drawPath(star(w * 0.2f, h * 0.045f, side * 0.024f, 5, 0.5f), filled(theme.second))
                    title(RectF(w * 0.06f, h * 0.715f, w * 0.94f, h * 0.865f), most = side * 0.14f)
                    subtitle(RectF(w * 0.12f, h * 0.87f, w * 0.88f, h * 0.925f))
                }
            },
            AlbumKind.LOVE to Cover({ w, h -> box(w, h, 0.5f, 0.4f, 0.86f, 0.8f).let { FormedSlot(it, heart(it)) } }) { sheet, photo ->
                with(sheet) {
                    fall(w, h, blend(theme.cover, Color.WHITE, 0.1f), blend(theme.cover, Color.BLACK, 0.35f))
                    for (i in 0 until 34) {
                        val size = side * (0.015f + 0.045f * chance(i * 4 + 2))
                        withTranslation(w * chance(i * 4) - size / 2, h * chance(i * 4 + 1)) { withRotation(40 * (chance(i * 4 + 3) - 0.5f)) { drawPath(heart(size), filled(faint(theme.second, 0.12f + 0.3f * chance(i * 4 + 3)))) } }
                    }
                    val slot = slot(AlbumKind.LOVE, w, h) as FormedSlot
                    glow(slot.box.centerX(), slot.box.centerY(), slot.box.width() * 0.66f, faint(theme.second, 0.4f))
                    photo(slot)
                    drawPath(slot.path, stroked(theme.coverInk, side * 0.014f))
                    title(RectF(w * 0.08f, h * 0.745f, w * 0.92f, h * 0.875f))
                    subtitle(RectF(w * 0.12f, h * 0.88f, w * 0.88f, h * 0.935f))
                }
            },
            AlbumKind.YEAR to Cover({ w, h -> Slot(RectF(w * 0.1f, h * 0.3f, w * 0.9f, h * 0.84f)) }) { sheet, photo ->
                with(sheet) {
                    drawColor(theme.cover)
                    title(RectF(w * 0.08f, h * 0.06f, w * 0.92f, h * 0.215f), theme.accent, side * 0.2f)
                    subtitle(RectF(w * 0.1f, h * 0.22f, w * 0.9f, h * 0.275f))
                    photo(slot(AlbumKind.YEAR, w, h))
                    // One for each month.
                    for (i in 0 until 12) drawRoundRect(w * (0.1f + 0.0672f * i), h * 0.885f, w * (0.1f + 0.0672f * i + 0.0608f), h * 0.885f + side * 0.018f, side * 0.004f, side * 0.004f, filled(if (i % 3 == 0) theme.second else blend(theme.accent, Color.WHITE, 0.12f * (i % 4))))
                }
            },
        )

        private fun slot(kind: AlbumKind, w: Float, h: Float) = of(kind).slot(w, h)
    }
}
