package app.videohook

/** Something the player did by itself, to say in a few words over the picture. */
sealed interface Notice {
    /** An ad inside the video. */
    data object Skipped : Notice

    /** It goes on from where it was stopped the last time. */
    data class Continued(val positionMs: Long) : Notice
}
