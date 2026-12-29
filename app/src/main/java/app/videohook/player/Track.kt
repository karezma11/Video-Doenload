package app.videohook.player

import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import app.videohook.data.DownloadItem
import app.videohook.data.Thumbs
import app.videohook.data.text
import app.videohook.engine.Links
import app.videohook.engine.MediaInfo
import org.json.JSONObject

/** One thing to play: a saved file at [address], or with [stream] the page of a video on a site. */
data class Track(
    val id: String,
    val address: String,
    val stream: Boolean,
    val title: String,
    val author: String,
    val picture: String? = null,
    val seconds: Int? = null,
) {
    /** The same for every address of a YouTube video, so that a list holds it once. */
    val key: String get() = if (stream) Links.videoId(address) ?: id else id

    /** Whether it is something that was said. Those don't belong with what someone listens to. */
    val isRecording: Boolean get() = id.startsWith(RECORDING)

    /** Whether it lies in the folder that only the person can open. It leaves no traces anywhere else. */
    val isPrivate: Boolean get() = id.startsWith(PRIVATE)

    fun toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        // The service gets items without their address, except for what stands in the request.
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri()).build())
        .setMediaMetadata(metadata())
        .build()

    /** For the player itself. */
    fun toPlayable(): MediaItem = playable(toMediaItem())

    fun metadata(): MediaMetadata =
        MediaMetadata.Builder().setTitle(title).setArtist(author).setArtworkUri(picture?.toUri())
            .setDurationMs(seconds?.let { it * 1000L }).build()

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("address", address).put("stream", stream).put("title", title).put("author", author)
        .putOpt("picture", picture).putOpt("seconds", seconds)

    private fun uri(): Uri =
        if (stream) Uri.Builder().scheme(STREAM).authority("page").appendQueryParameter(PAGE, address).build() else address.toUri()

    companion object {
        /** How the [id] of a recording on the phone begins. */
        const val RECORDING = "recording/"

        /** The same for a video in the private folder. */
        const val PRIVATE = "private/"

        private const val STREAM = "videohook"
        private const val PAGE = "url"

        /** Puts the address where the player looks for it. */
        fun playable(item: MediaItem): MediaItem = item.buildUpon().setUri(item.requestMetadata.mediaUri).build()

        fun of(info: MediaInfo) = Track(
            id = info.url, address = info.url, stream = true, title = info.title,
            author = info.author ?: Links.site(info.url), picture = info.picture, seconds = info.seconds,
        )

        /** For the [address] of a file or a live stream. See [Links.media]. */
        fun ofLink(address: String): Track {
            val file = Uri.decode(address.substringBefore('?').trimEnd('/').substringAfterLast('/')).substringBeforeLast('.')
            return Track(id = address, address = address, stream = false, title = file.ifBlank { Links.site(address) }, author = Links.site(address))
        }

        fun fromJson(json: JSONObject): Track? {
            return Track(
                id = json.text("id") ?: return null, address = json.text("address") ?: return null, stream = json.optBoolean("stream"),
                title = json.optString("title"), author = json.optString("author"),
                picture = json.text("picture"), seconds = json.optInt("seconds").takeIf { it > 0 },
            )
        }

        /** The other way around from [toMediaItem]. Null for an item without an address. */
        fun of(item: MediaItem): Track? {
            val page = page(item)
            val uri = item.localConfiguration?.uri ?: item.requestMetadata.mediaUri ?: return null
            return Track(
                id = item.mediaId, address = page ?: uri.toString(), stream = page != null,
                title = item.mediaMetadata.title?.toString().orEmpty(), author = item.mediaMetadata.artist?.toString().orEmpty(),
                picture = item.mediaMetadata.artworkUri?.toString(), seconds = item.mediaMetadata.durationMs?.let { (it / 1000).toInt() },
            )
        }

        /** A post with several videos gives several tracks. */
        fun of(item: DownloadItem, thumbs: Thumbs): List<Track> = item.files.mapIndexed { index, file ->
            Track(
                id = "${item.id}/$index", address = file.uri, stream = false,
                title = item.title ?: Links.site(item.url), author = Links.site(item.url),
                picture = if (item.id in thumbs.ready.value) thumbs.address(item.id) else null,
                // Only the first file was measured.
                seconds = item.seconds.takeIf { item.files.size == 1 },
            )
        }

        /** Whether watching it needs the internet, which can cost money. */
        fun isStreamed(item: MediaItem?): Boolean =
            page(item) != null || (item?.localConfiguration?.uri ?: item?.requestMetadata?.mediaUri)?.scheme?.lowercase() in listOf("http", "https", "rtsp")

        /** The page a streamed [item] comes from, or null for a saved file. */
        fun page(item: MediaItem?): String? {
            val uri = item?.localConfiguration?.uri ?: item?.requestMetadata?.mediaUri
            return uri?.takeIf { it.scheme == STREAM }?.getQueryParameter(PAGE)
        }
    }
}
