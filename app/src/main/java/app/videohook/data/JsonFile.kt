package app.videohook.data

import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** A small JSON file, written in the background and in order. A write that is cut short changes nothing. */
class JsonFile(file: File, private val scope: CoroutineScope) {
    private val storage = AtomicFile(file)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val writer = Dispatchers.IO.limitedParallelism(1)

    /** Null when there is no file yet, or none that [parse] can read. */
    fun <T> read(parse: (String) -> T): T? {
        if (!storage.baseFile.exists()) return null
        return try {
            // Android throws away what is being written when the file is read at the same time.
            parse(synchronized(storage) { storage.readFully() }.decodeToString())
        } catch (e: Exception) {
            Log.w(TAG, "Could not read ${storage.baseFile.name}", e)
            null
        }
    }

    /** [text] is asked for just before writing, so it holds the latest. */
    fun write(text: () -> String) {
        scope.launch(writer) {
            val bytes = text().toByteArray()
            synchronized(storage) {
                var stream: FileOutputStream? = null
                try {
                    stream = storage.startWrite()
                    stream.write(bytes)
                    storage.finishWrite(stream)
                } catch (e: IOException) {
                    Log.w(TAG, "Could not save ${storage.baseFile.name}", e)
                    storage.failWrite(stream)
                }
            }
        }
    }

    fun delete() {
        scope.launch(writer) { synchronized(storage) { storage.delete() } }
    }

    private companion object {
        const val TAG = "JsonFile"
    }
}

fun <T> Iterable<T>.toJsonArray(item: (T) -> Any): JSONArray = JSONArray().also { array -> forEach { array.put(item(it)) } }

/** Leaves out what [item] gives null for, so that one bad entry doesn't take the others with it. */
fun <T : Any> JSONArray?.mapObjects(item: (JSONObject) -> T?): List<T> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { index -> optJSONObject(index)?.let(item) }

fun JSONObject.text(name: String): String? = if (isNull(name)) null else optString(name).ifEmpty { null }
