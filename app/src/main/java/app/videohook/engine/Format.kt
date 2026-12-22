package app.videohook.engine

enum class Kind { VIDEO, AUDIO }

/** What the person asked to save. [height] is the largest video height to pick, or null for the best. */
enum class Format(val kind: Kind, val height: Int? = null) {
    VIDEO_BEST(Kind.VIDEO),
    VIDEO_1080(Kind.VIDEO, 1080),
    VIDEO_720(Kind.VIDEO, 720),
    VIDEO_480(Kind.VIDEO, 480),
    AUDIO_MP3(Kind.AUDIO),
    AUDIO_M4A(Kind.AUDIO);

    companion object {
        fun of(kind: Kind) = entries.filter { it.kind == kind }
        fun parse(name: String?) = entries.firstOrNull { it.name == name } ?: VIDEO_BEST
    }
}
