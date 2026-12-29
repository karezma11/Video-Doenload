package app.videohook.player

/** Several things turn the sound down at the same time, and none of them should undo another. */
class Volume(private val set: (Float) -> Unit) {
    /** While the sleep timer runs out. */
    var sleep = 1f
        set(value) = change { field = value }

    /** While a song comes in over the end of the last. */
    var fade = 1f
        set(value) = change { field = value }

    /** What makes a loud song as loud as the others. */
    var even = 1f
        set(value) = change { field = value }

    private inline fun change(action: () -> Unit) {
        action()
        set((sleep * fade * even).coerceIn(0f, 1f))
    }
}
