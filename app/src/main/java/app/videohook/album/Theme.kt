package app.videohook.album

import app.videohook.edit.Face

/** The colors and letters of an [AlbumKind]. */
class Theme private constructor(
    paper: Long, ink: Long, accent: Long, second: Long, val face: Face, val text: Face = Face.TAJAWAL,
    /** The color of the cover, when it isn't the one of the pages. */
    cover: Long = paper, coverInk: Long = ink,
    val edge: Float = 0.065f, val gap: Float = 0.018f, val round: Float = 0f,
) {
    val paper = paper.toInt()
    val ink = ink.toInt()
    val accent = accent.toInt()
    val second = second.toInt()
    val cover = cover.toInt()
    val coverInk = coverInk.toInt()

    companion object {
        private val all = mapOf(
            AlbumKind.WEDDING to Theme(0xFFFBF7F0, 0xFF6B5437, 0xFFC9A45C, 0xFFE9B8BC, Face.RUQAA, Face.AMIRI),
            AlbumKind.ENGAGEMENT to Theme(0xFFFDF3F1, 0xFF7A4650, 0xFFD5A06A, 0xFFE79AA6, Face.RUQAA, Face.AMIRI, cover = 0xFFF7DEDC),
            AlbumKind.NEWBORN to Theme(0xFFF4F9FD, 0xFF46627C, 0xFF8FC1E3, 0xFFF6D58A, Face.LEMONADA, cover = 0xFFCFE6F5, round = 0.03f),
            AlbumKind.BIRTHDAY to Theme(0xFFFFF9EE, 0xFF4B3A5E, 0xFFE4576B, 0xFFF2B544, Face.LALEZAR, cover = 0xFFFFE9C9, round = 0.02f),
            AlbumKind.FAMILY to Theme(0xFFF8F3EA, 0xFF4E4637, 0xFF7D8F64, 0xFFC98F5E, Face.AMIRI, Face.AMIRI, cover = 0xFFECE3D2),
            AlbumKind.TRAVEL to Theme(0xFFF5F8F8, 0xFF23434D, 0xFF2C7A86, 0xFFE28A45, Face.ALEXANDRIA, cover = 0xFF17343C, coverInk = 0xFFFFFFFF),
            AlbumKind.GRADUATION to Theme(0xFFF7F6F2, 0xFF1C2B4A, 0xFFC9A24B, 0xFF33508C, Face.MESSIRI, cover = 0xFF152340, coverInk = 0xFFF5E3B3),
            AlbumKind.RAMADAN to Theme(0xFFFAF5E8, 0xFF1D4A43, 0xFFCB9F4A, 0xFF2F7466, Face.RUQAA, Face.AMIRI, cover = 0xFF113B36, coverInk = 0xFFF5E2B0),
            AlbumKind.PILGRIMAGE to Theme(0xFFF9F6EF, 0xFF2A2620, 0xFFC59B45, 0xFF5D7B63, Face.AMIRI, Face.AMIRI, cover = 0xFF17150F, coverInk = 0xFFF3DDA2),
            AlbumKind.FRIENDS to Theme(0xFFFDFBF6, 0xFF2F3A45, 0xFFEF7B5A, 0xFF4FA3A5, Face.MARHEY, cover = 0xFFFFE08A, round = 0.012f),
            AlbumKind.LOVE to Theme(0xFFFFF5F5, 0xFF7C2438, 0xFFD9475F, 0xFFF3B0B8, Face.RUQAA, Face.AMIRI, cover = 0xFF8E2640, coverInk = 0xFFFFE9E6),
            AlbumKind.YEAR to Theme(0xFFFFFFFF, 0xFF20272B, 0xFF2E5E6B, 0xFFDB7440, Face.READEX, cover = 0xFFF3F1EC),
        )

        fun of(kind: AlbumKind): Theme = all.getValue(kind)
    }
}
