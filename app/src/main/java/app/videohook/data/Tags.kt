package app.videohook.data

import android.content.Context
import android.media.MediaScannerConnection
import android.util.Log
import androidx.core.net.toUri
import com.kyant.taglib.Picture
import com.kyant.taglib.TagLib
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What a song says about itself. */
data class Tags(val title: String = "", val artist: String = "", val album: String = "", val genre: String = "", val year: String = "") {
    /** Puts these into the [old] ones, which can hold much that isn't shown here. */
    fun into(old: Map<String, Array<String>>): HashMap<String, Array<String>> {
        val all = HashMap(old)
        for ((name, value) in listOf(TITLE to title, ARTIST to artist, ALBUM to album, GENRE to genre, DATE to year)) {
            val new = value.trim()
            // Several artists stay apart, unless the person changed them.
            if (new == all[name].orEmpty().text()) continue
            if (new.isEmpty()) all.remove(name) else all[name] = arrayOf(new)
        }
        return all
    }

    companion object {
        private const val TITLE = "TITLE"
        private const val ARTIST = "ARTIST"
        private const val ALBUM = "ALBUM"
        private const val GENRE = "GENRE"
        private const val DATE = "DATE"
        private const val COVER = "Front Cover"

        private fun Array<String>?.orEmpty() = this ?: emptyArray()
        private fun Array<String>.text() = joinToString("، ") { it.trim() }

        fun of(all: Map<String, Array<String>>): Tags {
            fun text(name: String) = all[name].orEmpty().text()
            return Tags(text(TITLE), text(ARTIST), text(ALBUM), text(GENRE), text(DATE))
        }

        /** Null when the file can't be read, or isn't a kind that has them. */
        suspend fun read(context: Context, address: String): Tags? = file(context, address, "r") { open -> TagLib.getMetadata(open(), false)?.let { of(it.propertyMap) } }

        /** The words that are written in the song itself. */
        suspend fun lyrics(context: Context, address: String): String? = file(context, address, "r") { open -> TagLib.getMetadata(open(), false)?.let { lyrics(it.propertyMap) } }

        /** The library could also be asked for one name only, but then it reads wrong memory in every song that doesn't have it, and the app can crash. */
        internal fun lyrics(all: Map<String, Array<String>>): String? = LYRICS.firstNotNullOfOrNull { name -> all[name]?.joinToString("\n")?.takeIf(String::isNotBlank) }

        /**
         * Changes the file itself, so Android has to allow it first. A [cover] of null leaves the one it has. Tells
         * whether everything was saved.
         */
        suspend fun write(context: Context, address: String, tags: Tags, cover: ByteArray?): Boolean = file(context, address, "rw") { open ->
            val old = TagLib.getMetadata(open(), true) ?: return@file false
            val saved = TagLib.savePropertyMap(open(), tags.into(old.propertyMap))
            // The others can be of the artist, or the back.
            val others = old.pictures.filter { it.pictureType != COVER }
            saved && (cover == null || TagLib.savePictures(open(), (listOf(Picture(cover, "", COVER, "image/jpeg")) + others).toTypedArray()))
        }?.also { if (it) rescan(context, address) } ?: false

        /** Gives a file the [picture] that galleries show for it. */
        suspend fun cover(context: Context, address: String, picture: ByteArray): Boolean =
            file(context, address, "rw") { open -> TagLib.savePictures(open(), arrayOf(Picture(picture, "", COVER, "image/jpeg"))) } ?: false

        private val LYRICS = listOf("LYRICS", "UNSYNCEDLYRICS", "SYNCEDLYRICS")

        /** The library closes what it is given, so it gets a new one each time. */
        private suspend fun <T> file(context: Context, address: String, mode: String, action: (open: () -> Int) -> T?): T? = withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openFileDescriptor(address.toUri(), mode)?.use { file -> action { file.dup().detachFd() } }
            } catch (e: IOException) {
                Log.w("Tags", "Can't open $address", e)
                null
            } catch (e: RuntimeException) {
                Log.w("Tags", "Can't read $address", e)
                null
            } catch (e: UnsatisfiedLinkError) {
                Log.w("Tags", "Not on this phone", e)
                null
            }
        }

        /** Android's list still holds the old names. */
        private fun rescan(context: Context, address: String) {
            val column = android.provider.MediaStore.MediaColumns.DATA
            val path = context.contentResolver.query(address.toUri(), arrayOf(column), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: return
            MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
        }
    }
}
