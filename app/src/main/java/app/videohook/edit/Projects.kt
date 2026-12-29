package app.videohook.edit

import app.videohook.data.JsonFile
import app.videohook.data.mapObjects
import app.videohook.data.text
import app.videohook.data.toJsonArray
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** A style that someone made and kept: a project without its clips, but with what was done to them. */
data class Style(val id: String, val name: String, val project: Project) {
    /** Puts it on the clips of [other], like [Template.on]. */
    fun on(other: Project): Project {
        val slots = project.clips
        val clips = other.clips.mapIndexed { index, clip ->
            val slot = slots.getOrNull(index % slots.size.coerceAtLeast(1)) ?: return@mapIndexed clip
            clip.copy(
                pace = if (clip.photo) Pace.EVEN else slot.pace, drawn = if (clip.photo) emptyList() else slot.drawn, speed = if (clip.photo) 1f else slot.speed, volume = slot.volume,
                motion = slot.motion, cut = if (index == 0) Cut.NONE else slot.cut, fill = slot.fill, effect = slot.effect,
            ).lasting(slot.shownMs)
        }
        val filled = other.copy(
            clips = clips, shape = project.shape, layout = project.layout, look = project.look, strength = project.strength, frame = project.frame, tint = project.tint,
            sparks = project.sparks, grain = project.grain, onBeat = project.onBeat, words = project.words.filter { it.clip == null || it.clip < clips.size }, template = id,
        )
        return if (filled.onBeat) filled.toBeat() else filled
    }
}

/** The videos that someone works on, and the styles they kept. */
class Projects(folder: File, private val scope: CoroutineScope) {
    private val file = JsonFile(File(folder, "projects.json"), scope)
    private val styleFile = JsonFile(File(folder, "styles.json"), scope)
    private val photos = File(folder, "photos")

    private val _all = MutableStateFlow(file.read { JSONObject(it).optJSONArray("projects").mapObjects(Project::fromJson) }.orEmpty())

    /** The latest one first. */
    val all: StateFlow<List<Project>> = _all.asStateFlow()

    private val _styles = MutableStateFlow(
        styleFile.read { json ->
            JSONObject(json).optJSONArray("styles").mapObjects { entry ->
                entry.optJSONObject("project")?.let(Project::fromJson)?.let { Style(it.id, entry.text("name") ?: return@mapObjects null, it) }
            }
        }.orEmpty(),
    )
    val styles: StateFlow<List<Style>> = _styles.asStateFlow()

    private val _favorites = MutableStateFlow(
        styleFile.read { json -> JSONObject(json).optJSONArray("favorites")?.let { names -> List(names.length()) { names.optString(it) } } }.orEmpty(),
    )

    /** The names of the templates that someone likes best, the latest one first. */
    val favorites: StateFlow<List<String>> = _favorites.asStateFlow()

    fun toggleFavorite(template: Template) {
        _favorites.update { names -> if (template.name in names) names - template.name else listOf(template.name) + names }
        writeStyles()
    }

    operator fun get(id: String): Project? = _all.value.find { it.id == id }

    fun save(project: Project) {
        val saved = project.copy(changedAt = System.currentTimeMillis())
        _all.update { all -> listOf(saved) + all.filter { it.id != project.id } }
        write()
    }

    /** [user] is what may still need the project's own files. */
    fun remove(id: String, user: Job? = null) {
        _all.update { all -> all.filter { it.id != id } }
        write()
        scope.launch(Dispatchers.IO) {
            user?.join()
            photosOf(id).deleteRecursively()
        }
    }

    fun keep(name: String, project: Project) {
        // The words stay as they are, but what was filmed is nobody else's concern.
        val slots = project.clips.map { it.copy(address = "slot:", photo = true, lengthMs = Clip.LONGEST_PHOTO_MS, takeMs = it.shownMs, dress = Dress.NONE) }
            .mapIndexed { index, slot -> slot.copy(pace = project.clips[index].pace, drawn = project.clips[index].drawn, speed = project.clips[index].speed, fromMs = 0) }
        _styles.update { listOf(Style(newId(), name, project).let { style -> style.copy(project = project.copy(id = style.id, name = "", clips = slots, speech = null, layers = emptyList(), song = null, sounds = emptyList(), coverMs = null)) }) + it }
        writeStyles()
    }

    fun forget(id: String) {
        _styles.update { styles -> styles.filter { it.id != id } }
        writeStyles()
    }

    private fun write() = file.write { JSONObject().put("projects", _all.value.toJsonArray(Project::toJson)).toString() }

    private fun writeStyles() =
        styleFile.write {
            JSONObject().put("styles", _styles.value.toJsonArray { JSONObject().put("name", it.name).put("project", it.project.toJson()) })
                .put("favorites", JSONArray(_favorites.value)).toString()
        }

    /** Where the copies of the photos of a project are. */
    fun photosOf(id: String) = File(photos, id)

    companion object {
        fun newId(): String = UUID.randomUUID().toString()
    }
}
