package app.videohook.edit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.graphics.scale
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.math.roundToInt

/** Reads photos, upright and no larger than needed. */
object Photos {
    /** Enough to zoom in on a photo in a video of full quality. */
    private const val KEPT_SIZE = 2_400

    /** The photo at [address] with its shorter side near to [size]. */
    @Throws(IOException::class)
    fun read(context: Context, address: Uri, size: Int): Bitmap? = shrunk(context, address) { minOf(it.outWidth, it.outHeight).toFloat() / size }

    /** Keeps a copy in [folder], so that a video can still be edited after the photo is gone. */
    @Throws(IOException::class)
    fun keep(context: Context, address: Uri, folder: File, name: String): File {
        val photo = shrunk(context, address) { maxOf(it.outWidth, it.outHeight).toFloat() / KEPT_SIZE } ?: throw IOException("$address is not a photo")
        folder.mkdirs()
        // What can be seen through stays that way.
        val file = File(folder, if (photo.hasAlpha()) "$name.png" else "$name.jpg")
        file.outputStream().use { photo.compress(if (photo.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 92, it) }
        return file
    }

    /** The photo in [file], with no side longer than [longest]. */
    @Throws(IOException::class)
    fun upright(file: File, longest: Float): Bitmap? = shrunk(file::inputStream) { maxOf(it.outWidth, it.outHeight) / longest }

    /** The photo at [address], with no side longer than [longest]. */
    @Throws(IOException::class)
    fun upright(context: Context, address: Uri, longest: Float): Bitmap? = shrunk(context, address) { maxOf(it.outWidth, it.outHeight) / longest }

    /** How wide and high the photo in [file] is when it stands upright. Null when it is no photo. */
    @Throws(IOException::class)
    fun size(file: File): Pair<Int, Int>? = size(file::inputStream)

    @Throws(IOException::class)
    fun size(open: () -> InputStream): Pair<Int, Int>? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return null
        val lies = turn(open) in listOf(ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSPOSE, ExifInterface.ORIENTATION_TRANSVERSE)
        return if (lies) bounds.outHeight to bounds.outWidth else bounds.outWidth to bounds.outHeight
    }

    /** [picture] with no side longer than [longest]. */
    fun shrunk(picture: Bitmap, longest: Int): Bitmap {
        val by = longest.toFloat() / maxOf(picture.width, picture.height)
        return if (by >= 1) picture else picture.scale((picture.width * by).roundToInt().coerceAtLeast(1), (picture.height * by).roundToInt().coerceAtLeast(1))
    }

    private fun turn(open: () -> InputStream): Int = try {
        open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
    } catch (_: IOException) {
        ExifInterface.ORIENTATION_NORMAL
    }

    private fun shrunk(context: Context, address: Uri, tooLarge: (BitmapFactory.Options) -> Float): Bitmap? =
        shrunk({ context.contentResolver.openInputStream(address) ?: throw IOException("Can't open $address") }, tooLarge)

    private fun shrunk(open: () -> InputStream, tooLarge: (BitmapFactory.Options) -> Float): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return null
        val by = tooLarge(bounds)
        val sample = generateSequence(1) { it * 2 }.takeWhile { it <= by }.lastOrNull() ?: 1
        val photo = open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        val turn = turn(open)
        val rest = (by / sample).coerceAtLeast(1f)
        val upright = Matrix().apply {
            setScale(1 / rest, 1 / rest)
            when (turn) {
                ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_TRANSPOSE -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180, ExifInterface.ORIENTATION_FLIP_VERTICAL -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSVERSE -> postRotate(270f)
            }
            if (turn == ExifInterface.ORIENTATION_FLIP_HORIZONTAL || turn == ExifInterface.ORIENTATION_FLIP_VERTICAL ||
                turn == ExifInterface.ORIENTATION_TRANSPOSE || turn == ExifInterface.ORIENTATION_TRANSVERSE
            ) postScale(-1f, 1f)
        }
        return if (upright.isIdentity) photo else Bitmap.createBitmap(photo, 0, 0, photo.width, photo.height, upright, true)
    }
}
