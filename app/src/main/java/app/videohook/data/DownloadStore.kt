package app.videohook.data

import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray

/** The list of downloads, newest first. Kept in a small JSON file. */
class DownloadStore(file: File, private val scope: CoroutineScope) {
    private val storage = AtomicFile(file)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val writer = Dispatchers.IO.limitedParallelism(1)

    private val _items = MutableStateFlow(load())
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

    private fun save() {
        scope.launch(writer) {
            val json = JSONArray().also { array -> _items.value.take(MAX_KEPT).forEach { array.put(it.toJson()) } }
            val stream = try {
                storage.startWrite()
            } catch (e: IOException) {
                Log.w(TAG, "Could not save the list", e)
                return@launch
            }
            try {
                stream.write(json.toString().toByteArray())
                storage.finishWrite(stream)
            } catch (e: IOException) {
                Log.w(TAG, "Could not save the list", e)
                storage.failWrite(stream)
            }
        }
    }

    private fun load(): List<DownloadItem> {
        if (!storage.baseFile.exists()) return emptyList()
        return try {
            val array = JSONArray(storage.readFully().decodeToString())
            List(array.length()) { DownloadItem.fromJson(array.getJSONObject(it)) }
        } catch (e: Exception) {
            Log.w(TAG, "Could not read the list", e)
            emptyList()
        }
    }

    private companion object {
        const val TAG = "DownloadStore"
        const val MAX_KEPT = 200
    }
}
