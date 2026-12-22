package app.videohook.player

import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import app.videohook.data.DownloadItem
import app.videohook.data.Thumbs
import app.videohook.engine.Links
import app.videohook.engine.MediaInfo

/** One thing to play: a saved file at [address], or with [stream] the page of a video on a site. */
data class Track(
    val id: String,
    val address: String,
    val stream: Boolean,
    val title: String,
    val author: String,
    val picture: String? = null,
) {
    fun toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        // The service gets items without their address, except for what stands in the request.
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri()).build())
        .setMediaMetadata(metadata())
        .build()

    fun metadata(): MediaMetadata =
        MediaMetadata.Builder().setTitle(title).setArtist(author).setArtworkUri(picture?.toUri()).build()

    private fun uri(): Uri =
        if (stream) Uri.Builder().scheme(STREAM).authority("page").appendQueryParameter(PAGE, address).build() else address.toUri()

    companion object {
        private const val STREAM = "videohook"
        private const val PAGE = "url"

        fun of(info: MediaInfo) = Track(
            id = info.url, address = info.url, stream = true, title = info.title,
            author = info.author ?: Links.site(info.url), picture = info.picture,
        )

        /** A post with several videos gives several tracks. */
        fun of(item: DownloadItem, thumbs: Thumbs): List<Track> = item.files.mapIndexed { index, file ->
            Track(
                id = "${item.id}/$index", address = file.uri, stream = false,
                title = item.title ?: Links.site(item.url), author = Links.site(item.url),
                picture = if (item.id in thumbs.ready.value) thumbs.address(item.id) else null,
            )
        }

        /** The page a streamed [item] comes from, or null for a saved file. */
        fun page(item: MediaItem?): String? {
            val uri = item?.localConfiguration?.uri ?: item?.requestMetadata?.mediaUri
            return uri?.takeIf { it.scheme == STREAM }?.getQueryParameter(PAGE)
        }
    }
}
