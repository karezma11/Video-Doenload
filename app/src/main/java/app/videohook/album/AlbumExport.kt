package app.videohook.album

import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import app.videohook.data.SavedFile
import app.videohook.edit.Clip
import app.videohook.edit.Cut
import app.videohook.edit.Fill
import app.videohook.edit.Project
import app.videohook.edit.Shape
import app.videohook.engine.MediaSaver
import app.videohook.photo.Exporter
import app.videohook.photo.PhotoFormat
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Makes files out of albums. */
internal class AlbumExport(private val context: Context, private val folder: File) {
    private val painter = AlbumPainter(context)

    /** One page as large as the phone can do it, up to [width] points wide. */
    @Throws(IOException::class)
    fun page(album: Album, index: Int, width: Int): Bitmap {
        var wide = minOf(width, sqrt(Exporter.most(context) * album.paper.ratio).roundToInt())
        while (true) {
            try {
                // Nothing is kept from one page to the next, since each needs all the memory that there is.
                return painter.page(album, index, wide, KeptPrints(folder, 1))
            } catch (e: OutOfMemoryError) {
                wide = wide * 2 / 3
                if (wide < 600) throw IOException(e)
            }
        }
    }

    /** The whole album as a file that a printer understands, with 300 points per inch. */
    @Throws(IOException::class)
    suspend fun pdf(album: Album, output: OutputStream, onPage: (Int) -> Unit = {}) = withContext(Dispatchers.Default) {
        Pdf(output).use { pdf ->
            album.pages.indices.forEach { index ->
                ensureActive()
                onPage(index)
                val picture = page(album, index, points(album.paper))
                val jpeg = ByteArrayOutputStream().also { if (!picture.compress(Bitmap.CompressFormat.JPEG, 93, it)) throw IOException("Page $index could not be written") }.toByteArray()
                val (width, height) = picture.width to picture.height
                picture.recycle()
                withContext(Dispatchers.IO) { pdf.add(jpeg, width, height, album.paper.wide, album.paper.high) }
            }
        }
    }

    @Throws(IOException::class)
    suspend fun savePdf(album: Album, onPage: (Int) -> Unit = {}): SavedFile {
        val file = File(File(context.cacheDir, "albums").apply { mkdirs() }, "${name(album)}.pdf")
        try {
            pdf(album, file.outputStream().buffered(), onPage)
            return withContext(Dispatchers.IO) { MediaSaver(context).save(file) }
        } finally {
            file.delete()
        }
    }

    /** Saves the pages at [indices] as pictures. */
    @Throws(IOException::class)
    suspend fun savePictures(album: Album, indices: List<Int> = album.pages.indices.toList(), onPage: (Int) -> Unit = {}): List<SavedFile> = withContext(Dispatchers.Default) {
        val name = name(album)
        indices.mapIndexed { at, index ->
            ensureActive()
            onPage(at)
            val picture = page(album, index, if (album.paper.isPrinted) points(album.paper) else SCREEN)
            try {
                Exporter.save(context, picture, PhotoFormat.JPG, name = if (indices.size == 1) name else "${name}_${(index + 1).toString().padStart(2, '0')}")
            } finally {
                picture.recycle()
            }
        }
    }

    /** The album as a video in which its pages are turned. Its pictures are put into [into]. */
    @Throws(IOException::class)
    suspend fun video(album: Album, id: String, into: File, onPage: (Int) -> Unit = {}): Project = withContext(Dispatchers.Default) {
        val clips = album.pages.indices.map { index ->
            ensureActive()
            onPage(index)
            val picture = page(album, index, if (album.paper.ratio > 1) 1_920 else 1_440)
            val file = withContext(Dispatchers.IO) { Exporter.keep(picture, into, clear = false) }
            picture.recycle()
            Clip.photo(android.net.Uri.fromFile(File(into, file)).toString(), ms = if (index == 0) 3_000 else 3_500)
                // Paper has other shapes than videos, but nothing of a page may be cut off.
                .copy(cut = if (index == 0) Cut.NONE else Cut.PAGE, fill = Fill.BLUR)
        }
        Project(id, album.title, album.paper.shape, clips = clips)
    }

    /** Lets Android's own printing do it, which can also find printers. */
    fun print(activity: android.app.Activity, album: Album, scope: CoroutineScope) {
        val paper = when (album.paper) {
            Paper.A5 -> PrintAttributes.MediaSize.ISO_A5
            else -> PrintAttributes.MediaSize.ISO_A4
        }
        val attributes = PrintAttributes.Builder().setMediaSize(if (album.paper.ratio > 1) paper.asLandscape() else paper.asPortrait()).setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS).build()
        activity.getSystemService(PrintManager::class.java).print(name(album), Sheets(album, scope), attributes)
    }

    private inner class Sheets(private val album: Album, private val scope: CoroutineScope) : PrintDocumentAdapter() {
        override fun onLayout(old: PrintAttributes?, new: PrintAttributes, signal: CancellationSignal, callback: LayoutResultCallback, extras: Bundle?) {
            if (signal.isCanceled) return callback.onLayoutCancelled()
            callback.onLayoutFinished(PrintDocumentInfo.Builder("${name(album)}.pdf").setContentType(PrintDocumentInfo.CONTENT_TYPE_PHOTO).setPageCount(album.pages.size).build(), old != new)
        }

        override fun onWrite(pages: Array<out PageRange>, destination: ParcelFileDescriptor, signal: CancellationSignal, callback: WriteResultCallback) {
            val work = scope.launch {
                try {
                    pdf(album, ParcelFileDescriptor.AutoCloseOutputStream(destination).buffered())
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: CancellationException) {
                    callback.onWriteCancelled()
                    throw e
                } catch (e: IOException) {
                    callback.onWriteFailed(e.message)
                }
            }
            signal.setOnCancelListener { work.cancel() }
        }
    }

    companion object {
        private const val SCREEN = 2_160

        /** How many points a sheet is wide with 300 of them per inch. */
        fun points(paper: Paper) = (paper.wide / 25.4f * 300).roundToInt()

        /** Below this, a photo no longer looks sharp on paper. */
        const val SHARP = 150f

        private val Paper.shape get() = when (this) {
            Paper.STORY -> Shape.TALL
            Paper.SQUARE -> Shape.SQUARE
            Paper.A4_WIDE -> Shape.WIDE
            Paper.A4, Paper.A5, Paper.POST -> Shape.PORTRAIT
        }

        fun name(album: Album): String = Exporter.name(album.title.replace(Regex("[^\\p{L}\\p{N} ]"), "").trim().replace(' ', '_').take(40).ifEmpty { if (album.isCollage) "collage" else "album" })
    }
}
