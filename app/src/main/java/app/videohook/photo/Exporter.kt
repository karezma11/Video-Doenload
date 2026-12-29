package app.videohook.photo

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.media.ExifInterface
import android.os.Build
import androidx.core.graphics.createBitmap
import app.videohook.data.SavedFile
import app.videohook.edit.Painter
import app.videohook.edit.Photos
import app.videohook.engine.MediaSaver
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class PhotoFormat(val label: String, val ending: String) { JPG("JPG", "jpg"), PNG("PNG", "png"), WEBP("WebP", "webp") }

/** How a photo is saved. Without [longest] it stays as large as it is. */
data class PhotoOutput(val format: PhotoFormat = PhotoFormat.JPG, val longest: Int? = null)

/** Makes files out of photos and puts them where the gallery finds them. */
internal object Exporter {
    /** How many points a photo can have on this phone. Three copies of it have to fit into the memory at the same time. */
    fun most(context: Context): Float {
        val memory = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }.totalMem
        return if (memory > 5_000_000_000) Shots.MOST_POINTS else if (memory > 3_000_000_000) 16_000_000f else 10_000_000f
    }

    /** How large the photo gets, in points from left to right and from top to bottom. */
    fun size(shot: Shot, output: PhotoOutput, most: Float = Shots.MOST_POINTS): Pair<Int, Int> {
        val (wide, high) = shot.size
        val by = minOf(1f, sqrt(most / (shot.width.toFloat() * shot.height)), (output.longest ?: Int.MAX_VALUE) / maxOf(wide, high).toFloat())
        return (wide * by).roundToInt().coerceAtLeast(1) to (high * by).roundToInt().coerceAtLeast(1)
    }

    /** The finished [shot], in the size that [output] wants. */
    @Throws(IOException::class)
    fun picture(context: Context, shots: Shots, shot: Shot, output: PhotoOutput, most: Float = most(context)): Bitmap {
        var points = most
        while (true) {
            try {
                val (wide, high) = size(shot, output, points)
                val by = maxOf(wide, high).toFloat() / shot.size.let { maxOf(it.first, it.second) }
                val base = shots.base(shot, (maxOf(shot.width, shot.height) * by).roundToInt().coerceAtLeast(1), points)
                return Studio(shots.folderOf(shot.id), Painter(context), shots::table).finish(shot, base)
            } catch (e: OutOfMemoryError) {
                // Smaller is better than not at all.
                points /= 2
                if (points < 1_000_000) throw IOException(e)
            }
        }
    }

    @Throws(IOException::class)
    suspend fun save(context: Context, shots: Shots, shot: Shot, output: PhotoOutput): SavedFile = withContext(Dispatchers.Default) {
        val picture = picture(context, shots, shot, output)
        // The first file still knows everything, also when a larger one has taken its place.
        save(context, picture, output.format, File(shots.folderOf(shot.id), Shots.ORIGINAL)::inputStream)
    }

    /** Saves [picture]. When it was taken, and with what, is known from [original]. Where that was stays out of it. */
    @Throws(IOException::class)
    suspend fun save(context: Context, picture: Bitmap, format: PhotoFormat, original: (() -> InputStream)? = null, name: String = name()): SavedFile = withContext(Dispatchers.IO) {
        val file = File(File(context.cacheDir, "photos").apply { mkdirs() }, "$name.${format.ending}")
        try {
            write(picture, format, file)
            if (original != null) copyFacts(original, file)
            MediaSaver(context).savePicture(file)
        } finally {
            file.delete()
        }
    }

    @Throws(IOException::class)
    fun write(picture: Bitmap, format: PhotoFormat, file: File) {
        val shown = if (format == PhotoFormat.JPG && picture.hasAlpha()) picture.solid() else picture
        file.outputStream().use { output ->
            val written = when (format) {
                PhotoFormat.JPG -> shown.compress(Bitmap.CompressFormat.JPEG, 95, output)
                PhotoFormat.PNG -> shown.compress(Bitmap.CompressFormat.PNG, 100, output)
                PhotoFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) shown.compress(Bitmap.CompressFormat.WEBP_LOSSY, 92, output) else @Suppress("DEPRECATION") shown.compress(Bitmap.CompressFormat.WEBP, 92, output)
            }
            if (!written) throw IOException("${file.name} could not be written")
        }
    }

    /** On white, for files that nobody can see through. */
    private fun Bitmap.solid(): Bitmap = createBitmap(width, height).also { result ->
        Canvas(result).run {
            drawColor(Color.WHITE)
            drawBitmap(this@solid, 0f, 0f, null)
        }
    }

    private fun copyFacts(from: () -> InputStream, to: File) {
        try {
            val old = from().use(::ExifInterface)
            val facts = FACTS.mapNotNull { fact -> old.getAttribute(fact)?.let { fact to it } }.ifEmpty { return }
            ExifInterface(to.path).run {
                facts.forEach { (fact, value) -> setAttribute(fact, value) }
                saveAttributes()
            }
        } catch (_: IOException) {
            // The photo is still as good without.
        } catch (_: UnsupportedOperationException) {
            // Older versions of Android can only do this for JPG.
        }
    }

    fun name(prefix: String = "photo"): String = prefix + SimpleDateFormat("_yyyyMMdd_HHmmss", Locale.US).format(Date())

    /** Keeps [picture] in [folder], and returns the name of its file. */
    @Throws(IOException::class)
    fun keep(picture: Bitmap, folder: File, clear: Boolean = true): String {
        val name = "${Shots.newId()}.${if (clear) "png" else "jpg"}"
        folder.mkdirs()
        File(folder, name).outputStream().use { if (!picture.compress(if (clear) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it)) throw IOException("$name could not be written") }
        return name
    }

    /** The photo at [address] as a new file in [folder], not larger than [longest]. */
    @Throws(IOException::class)
    fun bring(context: Context, address: android.net.Uri, folder: File, longest: Int = 2_400): String {
        val picture = try {
            Photos.upright(context, address, longest.toFloat())
        } catch (e: RuntimeException) {
            // Other apps can answer with anything.
            throw IOException(e)
        } ?: throw IOException("$address is no photo")
        return keep(picture, folder, picture.hasAlpha())
    }

    /** By their names, since Android only got to know some of them later. */
    private val FACTS = listOf(
        "DateTime", "DateTimeOriginal", "DateTimeDigitized", "OffsetTime", "OffsetTimeOriginal", "Make", "Model", "LensModel", "ExposureTime", "FNumber",
        "PhotographicSensitivity", "FocalLength", "FocalLengthIn35mmFilm",
    )
}
