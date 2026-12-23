package app.videohook.data

import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray

/** The list of downloads, newest first. Kept in a small JSON file. */
class DownloadStore(file: File, scope: CoroutineScope) {
    private val storage = JsonFile(file, scope)
    private val _items = MutableStateFlow(storage.read { JSONArray(it).mapObjects(DownloadItem::fromJson) }.orEmpty())
    val items: StateFlow<List<DownloadItem>> = _items.asStateFlow()

    operator fun get(id: String): DownloadItem? = _items.value.firstOrNull { it.id == id }

    /** Oldest waiting item, so downloads run in the order they were added. */
    fun nextQueued(): DownloadItem? = _items.value.lastOrNull { it.status == Status.QUEUED }

    fun add(item: DownloadItem) {
        _items.update { listOf(item) + it }
        save()
    }

    fun remove(id: String) {
        _items.update { items -> items.filterNot { it.id == id } }
        save()
    }

    fun change(id: String, transform: (DownloadItem) -> DownloadItem) {
        report(id, transform)
        save()
    }

    /** Like [change] but for progress, which is too frequent to write to disk. */
    fun report(id: String, transform: (DownloadItem) -> DownloadItem) {
        _items.update { items -> items.map { if (it.id == id) transform(it) else it } }
    }

    private fun save() = storage.write { _items.value.take(MAX_KEPT).toJsonArray(DownloadItem::toJson).toString() }

    private companion object {
        const val MAX_KEPT = 200
    }
}
