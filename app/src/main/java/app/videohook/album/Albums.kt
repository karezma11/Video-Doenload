package app.videohook.album

import android.content.Context
import android.graphics.Bitmap
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import android.util.LruCache
import app.videohook.data.JsonFile
import app.videohook.data.mapObjects
import app.videohook.data.toJsonArray
import app.videohook.edit.Photos
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** The albums that someone made, with copies of their photos, so that they last when the photos are gone. */
class Albums(private val folder: File, private val scope: CoroutineScope) {
    private val file = JsonFile(File(folder, "albums.json"), scope)
    private val _all = MutableStateFlow(file.read { JSONObject(it).optJSONArray("albums").mapObjects(Album::fromJson) }.orEmpty())

    /** The latest one first. */
    val all: StateFlow<List<Album>> = _all.asStateFlow()

    operator fun get(id: String): Album? = _all.value.find { it.id == id }

    fun folderOf(id: String) = File(folder, id)

    /** The first page, small and as it was left. */
    fun thumb(id: String) = File(folderOf(id), "thumb.jpg")

    /** Copies the photos at [addresses] for the album [id]. Those that can't be read are left out. */
    suspend fun bring(context: Context, id: String, addresses: List<Uri>, onEach: (Int) -> Unit = {}): List<Print> = withContext(Dispatchers.IO) {
        val folder = folderOf(id).apply { mkdirs() }
        addresses.mapIndexedNotNull { index, address ->
            ensureActive()
            onEach(index)
            val copy = File(folder, newId())
            try {
                (context.contentResolver.openInputStream(address) ?: throw IOException("Can't open $address")).use { input -> copy.outputStream().use { input.copyTo(it) } }
                val (width, height) = Photos.size(copy) ?: throw IOException("$address is no photo")
                Print(copy.name, width, height, takenAt(copy) ?: changedAt(context, address) ?: 0)
            } catch (e: Exception) {
                // Other apps can answer with anything.
                Log.w("Albums", "Left out $address", e)
                copy.delete()
                if (e is IOException || e is RuntimeException && e !is kotlinx.coroutines.CancellationException) null else throw e
            }
        }
    }

    private fun takenAt(file: File): Long? = try {
        val facts = ExifInterface(file.path)
        (facts.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: facts.getAttribute(ExifInterface.TAG_DATETIME))?.let { SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(it)?.time }?.takeIf { it > 0 }
    } catch (_: IOException) {
        null
    } catch (_: ParseException) {
        null
    }

    /** What the phone knows about photos that don't tell themselves, such as those out of a chat. */
    private fun changedAt(context: Context, address: Uri): Long? = try {
        context.contentResolver.query(address, null, null, null, null)?.use { row ->
            if (!row.moveToFirst()) return@use null
            fun number(name: String) = row.getColumnIndex(name).takeIf { it >= 0 && !row.isNull(it) }?.let(row::getLong)?.takeIf { it > 0 }
            number("datetaken") ?: number("last_modified") ?: number("date_modified")?.let { it * 1000 }
        }
    } catch (_: RuntimeException) {
        null
    }

    fun save(album: Album) {
        val saved = album.copy(changedAt = System.currentTimeMillis())
        _all.update { all -> listOf(saved) + all.filter { it.id != album.id } }
        write()
    }

    /** Keeps a small [picture] of the first page. It comes later than the album, which may be gone or changed again by then. */
    suspend fun saveThumb(id: String, picture: Bitmap) = withContext(Dispatchers.IO) {
        if (get(id) == null) return@withContext
        try {
            thumb(id).outputStream().use { Photos.shrunk(picture, THUMB).compress(Bitmap.CompressFormat.JPEG, 88, it) }
            // Whoever shows it finds out that it changed.
            _all.update { all -> all.map { if (it.id == id) it.copy(changedAt = System.currentTimeMillis()) else it } }
        } catch (e: IOException) {
            Log.w("Albums", "No small picture of $id", e)
        }
    }

    fun remove(id: String) {
        _all.update { all -> all.filter { it.id != id } }
        write()
        scope.launch(Dispatchers.IO) { folderOf(id).deleteRecursively() }
    }

    /** Deletes the copies of photos that [album] no longer has. */
    fun tidy(album: Album) = scope.launch(Dispatchers.IO) {
        val json = album.toJson().toString()
        folderOf(album.id).listFiles()?.forEach { if (it.name != "thumb.jpg" && !json.contains(it.name)) it.delete() }
    }

    private fun write() = file.write { JSONObject().put("albums", _all.value.toJsonArray(Album::toJson)).toString() }

    companion object {
        private const val THUMB = 640

        fun newId(): String = UUID.randomUUID().toString()
    }
}

/** Opens the photos in [folder], and keeps those that were shown last. */
class KeptPrints(private val folder: File, bytes: Int = (Runtime.getRuntime().maxMemory() / 6).coerceAtMost(96_000_000).toInt()) : AlbumPainter.Prints {
    private val kept = object : LruCache<String, Bitmap>(bytes) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    override fun open(print: Print, longest: Int): Bitmap? {
        // In steps, so that a photo that is moved a little isn't read again and again.
        val size = STEPS.firstOrNull { it >= longest } ?: maxOf(print.width, print.height)
        val key = "${print.file} $size"
        kept[key]?.let { return it }
        return try {
            Photos.upright(File(folder, print.file), size.toFloat())?.also { if (it.byteCount < kept.maxSize() / 2) kept.put(key, it) }
        } catch (e: FileNotFoundException) {
            Log.w("Albums", "A photo is gone", e)
            null
        } catch (e: IOException) {
            Log.w("Albums", "A photo can't be read", e)
            null
        }
    }

    private companion object {
        val STEPS = listOf(160, 320, 640, 1_000, 1_600, 2_400, 3_600, 5_000)
    }
}
