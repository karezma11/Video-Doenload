package app.videohook.edit

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.inspector.MetadataRetriever
import java.io.File
import java.util.UUID
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Turns files that someone chose into clips. */
class Importer(private val context: Context) {
    /** Leaves out what can't be opened. Photos are copied to [folder]. Videos stay where they are, since they can be large. */
    suspend fun clips(files: List<Uri>, folder: File): List<Clip> = withContext(Dispatchers.IO) {
        files.mapNotNull { file ->
            try {
                clip(file, folder)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Files come from many apps, and the retriever fails in many ways.
                Log.w(TAG, "Can't use $file", e)
                null
            }
        }
    }

    /** The same for something that lies over the clips, as a photo or a video. */
    suspend fun layer(file: Uri, folder: File, atMs: Long, untilMs: Long): Layer? {
        val clip = clips(listOf(file), folder).firstOrNull() ?: return null
        val picture = Stills.of(context, clip, dressed = false) ?: return null
        val silent = clip.photo || withContext(Dispatchers.IO) { isSilent(clip.address) }
        val layer = Layer(clip.address, if (clip.photo) Layer.Kind.PHOTO else Layer.Kind.VIDEO, picture.width.toFloat() / picture.height, if (clip.photo) 0 else clip.lengthMs, volume = if (silent) 0f else 1f)
        return layer.lasting(atMs, if (clip.photo) minOf(atMs + 3_000, untilMs) else minOf(atMs + clip.lengthMs, untilMs))
    }

    private fun clip(file: Uri, folder: File): Clip? {
        if (isPhoto(file)) return Clip.photo(Uri.fromFile(Photos.keep(context, file, folder, UUID.randomUUID().toString())).toString())
        keepAccess(file)
        val length = lengthOf(file) ?: return null
        return Clip.video(file.toString(), playedLength(file)?.coerceAtMost(length) ?: length)
    }

    /**
     * How long the video in [file] is played. Android also counts the silence that many files have before their
     * sound begins. With that, the first picture of the clip after it would still seem to belong to this one.
     */
    @OptIn(UnstableApi::class)
    private fun playedLength(file: Uri): Long? = try {
        MetadataRetriever.Builder(context, MediaItem.fromUri(file)).build().use { it.retrieveDurationUs().get(10, TimeUnit.SECONDS) }?.let { it / 1000 }?.takeIf { it >= Clip.SHORTEST_MS }
    } catch (e: ExecutionException) {
        Log.w(TAG, "No exact length of $file", e)
        null
    } catch (e: TimeoutException) {
        Log.w(TAG, "No exact length of $file", e)
        null
    }

    /**
     * [project] with clips that are no longer than their files are played, which those of older projects can be,
     * and without the sound of files that have none, for which the whole video would fail.
     */
    suspend fun exact(project: Project): Project = heard(project).let { heard -> withContext(Dispatchers.IO) { inTime(heard) } }

    private fun inTime(project: Project): Project {
        val lengths = project.clips.filter { !it.photo && it.fromMs + it.takeMs >= it.lengthMs }.map(Clip::address).distinct().associateWith { playedLength(it.toUri()) }
        if (project.clips.none { (lengths[it.address] ?: it.lengthMs) < it.lengthMs }) return project
        return project.copy(clips = project.clips.map { clip -> lengths[clip.address]?.let(clip::within) ?: clip })
    }

    /** [project] without the sound of files that have none. */
    suspend fun heard(project: Project): Project = withContext(Dispatchers.IO) {
        val silent = project.heard.map(Sound::address).distinct().filter(::isSilent).toSet()
        if (silent.isEmpty()) return@withContext project
        project.copy(sounds = project.sounds.filter { it.address !in silent }, layers = project.layers.map { if (it.address in silent) it.copy(volume = 0f) else it })
    }

    /** The length of the video or sound in [file], in milliseconds. Null when that is less than [least]. */
    fun lengthOf(file: Uri, least: Long = Clip.SHORTEST_MS): Long? = about(file) { it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { ms -> ms >= least } }

    /** Whether there is nothing to be heard in the file at [address]. */
    fun isSilent(address: String): Boolean = try {
        about(address.toUri()) { it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) } == null
    } catch (e: RuntimeException) {
        Log.w(TAG, "Nothing is known about $address", e)
        false
    }

    private fun <T> about(file: Uri, ask: (MediaMetadataRetriever) -> T): T {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, file)
            return ask(retriever)
        } finally {
            retriever.release()
        }
    }

    private fun isPhoto(file: Uri): Boolean {
        val type = context.contentResolver.getType(file) ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.toString().substringAfterLast('.', "").lowercase())
        if (type != null) return type.startsWith("image/")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(file)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        return bounds.outWidth > 0
    }

    /** The app may only open a chosen file later when it asks for that now. Files of its own need no such thing. */
    fun keepAccess(file: Uri) {
        if (file.scheme != ContentResolver.SCHEME_CONTENT) return
        try {
            context.contentResolver.takePersistableUriPermission(file, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            Log.i(TAG, "$file can't be kept: ${e.message}")
        }
    }

    /** Without everything whose files are gone. */
    suspend fun present(project: Project): Project = withContext(Dispatchers.IO) {
        val files = project.clips.map(Clip::address) + project.material.map(Clip::address) + project.layers.filter { it.kind != Layer.Kind.STICKER }.map(Layer::address) +
            project.sounds.map(Sound::address) + listOfNotNull(project.song?.address)
        val gone = files.distinct().filterNot(::canOpen).toSet()
        if (gone.isEmpty()) return@withContext project
        val left = project.copy(
            song = project.song?.takeIf { it.address !in gone }, sounds = project.sounds.filter { it.address !in gone },
            layers = project.layers.filter { it.kind == Layer.Kind.STICKER || it.address !in gone },
        )
        project.clips.indices.reversed().fold(left) { all, index -> if (project.clips[index].address in gone) all.remove(index) else all }
    }

    private fun canOpen(address: String): Boolean = try {
        context.contentResolver.openFileDescriptor(address.toUri(), "r")?.use { true } ?: false
    } catch (e: Exception) {
        Log.w(TAG, "$address is gone", e)
        false
    }

    private companion object {
        const val TAG = "Importer"
    }
}
