package app.videohook.photo

/** Something that is edited, with everything that can be taken back. */
class Undo<T>(start: T) {
    private val before = ArrayDeque<T>()
    private val after = ArrayDeque<T>()

    /** What the last change was about. More of the same, such as the steps of a slider, count as one. */
    private var topic: Any? = null

    var now: T = start
        private set

    val canUndo get() = before.isNotEmpty()
    val canRedo get() = after.isNotEmpty()

    /** Returns whether anything changed. */
    fun change(topic: Any? = null, change: (T) -> T): Boolean {
        val changed = change(now)
        if (changed == now) return false
        if (topic == null || topic != this.topic) {
            before.addLast(now)
            if (before.size > KEPT) before.removeFirst()
        }
        this.topic = topic
        after.clear()
        now = changed
        return true
    }

    /** The next change is a new one, even if it is about the same. */
    fun settle() {
        topic = null
    }

    fun undo() {
        val last = before.removeLastOrNull() ?: return
        after.addLast(now)
        now = last
        topic = null
    }

    fun redo() {
        val next = after.removeLastOrNull() ?: return
        before.addLast(now)
        now = next
        topic = null
    }

    private companion object {
        const val KEPT = 80
    }
}
