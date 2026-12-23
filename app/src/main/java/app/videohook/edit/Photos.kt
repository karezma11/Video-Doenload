package app.videohook.edit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.IOException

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

    private fun shrunk(context: Context, address: Uri, tooLarge: (BitmapFactory.Options) -> Float): Bitmap? {
        fun open() = context.contentResolver.openInputStream(address) ?: throw IOException("Can't open $address")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return null
        val by = tooLarge(bounds)
        val sample = generateSequence(1) { it * 2 }.takeWhile { it <= by }.lastOrNull() ?: 1
        val photo = open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        val turn = try {
            open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        } catch (_: IOException) {
            ExifInterface.ORIENTATION_NORMAL
        }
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
