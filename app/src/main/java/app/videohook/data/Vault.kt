package app.videohook.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.net.toUri
import app.videohook.engine.MediaSaver
import app.videohook.player.Track
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** A video in the private folder. It lies in a folder of its own, called [id], under the name it had. */
data class PrivateVideo(val id: String, val file: String, val seconds: Int, val bytes: Long, val addedAt: Long) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("file", file).put("seconds", seconds).put("bytes", bytes).put("added", addedAt)

    companion object {
        fun fromJson(json: JSONObject): PrivateVideo? {
            return PrivateVideo(json.text("id") ?: return null, json.text("file") ?: return null, json.optInt("seconds"), json.optLong("bytes"), json.optLong("added"))
        }
    }
}

/**
 * Videos that only the person can open. They lie inside of the app, where neither the gallery nor any
 * other app can look, and are gone with it when it is uninstalled.
 */
class Vault(private val context: Context, private val folder: File, scope: CoroutineScope) {
    /** How far a move is, in bytes. */
    data class Moving(val name: String, val done: Long, val total: Long)

    enum class Result { MOVED, NO_SPACE, FAILED }

    private val storage = JsonFile(File(folder, "videos.json"), scope)
    private val _videos = MutableStateFlow(storage.read { JSONArray(it).mapObjects(PrivateVideo::fromJson) }.orEmpty())

    /** The latest first. */
    val videos: StateFlow<List<PrivateVideo>> = _videos.asStateFlow()

    private val _moving = MutableStateFlow<Moving?>(null)
    val moving: StateFlow<Moving?> = _moving.asStateFlow()

    /** Only for as long as the app is in front. */
    private val _open = MutableStateFlow(false)
    val open: StateFlow<Boolean> = _open.asStateFlow()

    private val one = Mutex()

    fun unlock() {
        _open.value = true
    }

    fun lock() {
        _open.value = false
    }

    private fun file(video: PrivateVideo) = File(File(folder, video.id), video.file)

    private fun picture(video: PrivateVideo) = File(File(folder, video.id), PICTURE)

    fun track(video: PrivateVideo): Track = Track(
        id = Track.PRIVATE + video.id, address = Uri.fromFile(file(video)).toString(), stream = false, title = video.file.substringBeforeLast('.'), author = "",
        picture = picture(video).takeIf { it.exists() }?.let { Uri.fromFile(it).toString() }, seconds = video.seconds.takeIf { it > 0 },
    )

    /**
     * Makes a private copy of the video at [address], and only then lets [remove] delete the one that
     * everybody can see. If that doesn't work, the copy goes again: a video in both places would only
     * look private.
     */
    suspend fun add(address: String, remove: suspend () -> Boolean): Result = one.withLock {
        withContext(Dispatchers.IO) {
            val source = address.toUri()
            val (name, bytes) = describe(source) ?: return@withContext Result.FAILED
            folder.mkdirs()
            if (StatFs(folder.path).availableBytes < bytes + SPARE) return@withContext Result.NO_SPACE
            val video = PrivateVideo(UUID.randomUUID().toString(), name, Thumbs.seconds(context, source) ?: 0, bytes, System.currentTimeMillis() / 1000)
            val home = File(folder, video.id)
            try {
                home.mkdirs()
                val part = File(home, PART)
                copy(source, part, Moving(name, 0, bytes))
                if (part.length() != bytes) throw IOException("Only ${part.length()} of $bytes bytes")
                keepPicture(address, picture(video))
                // From here on the copy counts, even if the app is stopped before the next line. See [tidy].
                if (!part.renameTo(file(video))) throw IOException("Can't call it $name")
                if (!remove()) throw IOException("The original stays")
                take(video)
            } catch (e: Exception) {
                // Files can come from anywhere, and fail in all ways.
                Log.w("Vault", "Not moved", e)
                if (file(video).exists() && !exists(source)) return@withContext take(video)
                home.deleteRecursively()
                Result.FAILED
            } finally {
                _moving.value = null
            }
        }
    }

    private fun take(video: PrivateVideo): Result {
        _videos.update { listOf(video) + it }
        save()
        return Result.MOVED
    }

    /** No also when nobody can tell, since the copy is deleted if this says yes. */
    private fun exists(source: Uri): Boolean = try {
        describe(source) != null
    } catch (e: RuntimeException) {
        Log.w("Vault", "Can't tell whether the original is there", e)
        false
    }

    /** Puts a video back where every app can see it. */
    suspend fun giveBack(id: String): Boolean = one.withLock {
        withContext(Dispatchers.IO) {
            val video = _videos.value.firstOrNull { it.id == id } ?: return@withContext false
            try {
                _moving.value = Moving(video.file, 0, video.bytes)
                MediaSaver(context, Place.MEDIA).save(file(video))
                forget(video)
                true
            } catch (e: Exception) {
                Log.w("Vault", "Not given back", e)
                false
            } finally {
                _moving.value = null
            }
        }
    }

    suspend fun delete(id: String) = one.withLock { withContext(Dispatchers.IO) { _videos.value.firstOrNull { it.id == id }?.let(::forget) } }

    /**
     * Looks after what was being moved when the app was stopped. A whole copy may be the only one that
     * is left, so it is never thrown away.
     */
    suspend fun tidy() = one.withLock {
        withContext(Dispatchers.IO) {
            val known = _videos.value.map { it.id }.toSet()
            val (whole, parts) = folder.listFiles().orEmpty().filter { it.isDirectory && it.name !in known }
                .map { home -> home to home.listFiles().orEmpty().firstOrNull { it.name != PART && it.name != PICTURE } }.partition { it.second != null }
            parts.forEach { (home) -> home.deleteRecursively() }
            if (whole.isEmpty()) return@withContext
            val found = whole.map { (home, file) -> PrivateVideo(home.name, file!!.name, Thumbs.seconds(context, Uri.fromFile(file)) ?: 0, file.length(), file.lastModified() / 1000) }
            _videos.update { found + it }
            save()
        }
    }

    private fun forget(video: PrivateVideo) {
        _videos.update { all -> all.filter { it.id != video.id } }
        save()
        File(folder, video.id).deleteRecursively()
    }

    private fun save() = storage.write { _videos.value.toJsonArray(PrivateVideo::toJson).toString() }

    private fun describe(source: Uri): Pair<String, Long>? = context.contentResolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { row ->
        if (!row.moveToFirst() || row.getLong(1) <= 0) null else (row.getString(0)?.substringAfterLast('/')?.ifEmpty { null } ?: "video.mp4") to row.getLong(1)
    }

    private fun copy(source: Uri, to: File, start: Moving) {
        _moving.value = start
        val input = context.contentResolver.openInputStream(source) ?: throw IOException("Can't open $source")
        input.use { from ->
            to.outputStream().use { out ->
                val part = ByteArray(1 shl 18)
                var done = 0L
                var shown = 0L
                while (true) {
                    val count = from.read(part)
                    if (count < 0) break
                    out.write(part, 0, count)
                    done += count
                    if (done - shown > start.total / 100) {
                        shown = done
                        _moving.value = start.copy(done = done)
                    }
                }
                // The original is deleted next, so this has to be on the disk for real.
                out.fd.sync()
            }
        }
    }

    private fun keepPicture(address: String, to: File) {
        try {
            val picture = PhoneVideos.picture(context, address, 640)
            to.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        } catch (e: IOException) {
            Log.w("Vault", "No picture", e)
        }
    }

    private companion object {
        const val PICTURE = ".picture"
        const val PART = ".part"

        /** The phone needs some room for itself. */
        const val SPARE = 100L * 1024 * 1024
    }
}
