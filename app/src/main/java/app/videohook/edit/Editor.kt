package app.videohook.edit

import kotlin.math.abs

/**
 * A project while it is being edited, with everything that can be taken back. It has nothing to do with the
 * screen, so that what an edit does can be tried without one.
 */
class Editor(project: Project) {
    private val before = ArrayDeque<Project>()
    private val after = ArrayDeque<Project>()

    /** What the last change was about. More of the same, such as the steps of a slider, count as one. */
    private var topic: Any? = null

    var project: Project = project
        private set

    val canUndo get() = before.isNotEmpty()
    val canRedo get() = after.isNotEmpty()

    /** Returns whether anything changed. */
    fun change(topic: Any? = null, change: (Project) -> Project): Boolean {
        val changed = change(project)
        if (changed == project) return false
        if (topic == null || topic != this.topic) {
            before.addLast(project)
            if (before.size > KEPT) before.removeFirst()
        }
        this.topic = topic
        after.clear()
        project = changed
        return true
    }

    /** The next change is a new one, even if it is about the same. */
    fun settle() {
        topic = null
    }

    fun undo() {
        after.addLast(project)
        project = before.removeLastOrNull() ?: return after.clear()
        topic = null
    }

    fun redo() {
        val next = after.removeLastOrNull() ?: return
        before.addLast(project)
        project = next
        topic = null
    }

    private companion object {
        const val KEPT = 60
    }
}

/** What has to be prepared again when it changes. Everything else is only drawn differently. */
data class Reel(val clips: List<Clip>, val song: Song?, val sounds: List<Sound>, val shape: Shape, val layout: Layout, val scene: Scene?, val deep: Boolean) {
    companion object {
        fun of(project: Project) = Reel(
            project.clips.map { it.copy(fill = Fill.CROP, focus = 0f, motion = Motion.NONE, cut = Cut.NONE, dress = Dress.NONE) },
            project.song?.copy(title = "", beats = emptyList()), project.heard.map { it.copy(title = "") }, project.shape, project.layout,
            project.songPhoto?.scene, project.songPhoto?.isDeep == true,
        )
    }
}

/** How [text] can be laid out in a video: words near the middle or an edge jump there, so that they stand straight. */
fun snapped(part: Float): Float = listOf(0.5f).firstOrNull { abs(part - it) < 0.018f } ?: part.coerceIn(0.03f, 0.97f)
