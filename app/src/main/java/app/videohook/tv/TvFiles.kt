package app.videohook.tv

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceInputStream
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import app.videohook.data.PhoneSongs
import app.videohook.data.PhoneVideos
import app.videohook.data.SongCovers
import app.videohook.engine.Cue
import app.videohook.engine.StreamPart
import app.videohook.engine.Streams
import app.videohook.lan.Lan
import app.videohook.lan.LanDataSource
import app.videohook.player.PiecesDataSource
import app.videohook.player.Track
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Makes something that a TV can play out of everything that this phone can. */
@OptIn(UnstableApi::class)
class TvFiles(private val context: Context, private val streams: Streams, private val lan: Lan, private val server: TvServer) {
    private var offered = emptyList<String>()

    /** [base] is how the TV reaches this phone, such as "http://192.168.1.7:4000". */
    @Throws(IOException::class)
    suspend fun item(track: Track, base: String, words: List<Cue>): CastItem = withContext(Dispatchers.IO) {
        val before = offered
        val now = mutableListOf<String>()
        fun offer(source: TvServer.Source, ending: String) = base + server.offer(source, ending).also(now::add)
        try {
            val text = words.takeIf { it.isNotEmpty() }?.let { offer(TvServer.Text("text/vtt", vtt(it)), "vtt") }
            val picture = cover(track)?.let { offer(it, "jpg") } ?: track.picture?.takeIf { it.startsWith("http") }
            if (track.stream) {
                val info = streams.find(track.address)
                val links = info.stream ?: throw IOException("Nothing to stream")
                val sound = links.sound
                val (address, type) = when {
                    links.main.hls -> links.main.url to HLS
                    sound == null -> offer(remote(links.main, "video/mp4"), "mp4") to "video/mp4"
                    else -> offer(TvServer.Text(DASH, both(links.main, sound) { part, type -> offer(remote(part, type), "mp4") }), "mpd") to DASH
                }
                CastItem(address, type, info.title, info.author.orEmpty(), info.picture ?: picture, info.live, text)
            } else {
                val address = track.address.toUri()
                if (address.scheme == "http" || address.scheme == "https") {
                    // The TV gets those by itself, without a way through the phone.
                    CastItem(track.address, type(track.address), track.title, track.author, picture, type(track.address) in setOf(HLS, DASH) && track.seconds == null, text)
                } else {
                    val type = (if (address.scheme == "content") context.contentResolver.getType(address) else null) ?: type(track.address)
                    CastItem(offer(local(address, type), track.address.substringAfterLast('.').takeIf { it.length in 2..4 } ?: "mp4"), type, track.title, track.author, picture, false, text)
                }
            }
        } finally {
            // The TV may still be busy with the last bytes of the one before, but not of the one before that.
            server.withdraw(before - now.toSet())
            offered = now
        }
    }

    private fun cover(track: Track): TvServer.Source? {
        if (!PhoneSongs.isSong(track.address) && !PhoneVideos.isVideo(track.address)) return null
        val picture = try {
            SongCovers.load(context, track.address, 640)
        } catch (_: IOException) {
            return null
        }
        val bytes = ByteArrayOutputStream().also { picture.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
        return object : TvServer.Source {
            override val type = "image/jpeg"
            override val length = bytes.size.toLong()
            override fun open(position: Long, length: Long?) = bytes.inputStream(position.toInt(), (length ?: (bytes.size - position)).toInt())
        }
    }

    private fun local(address: Uri, type: String): TvServer.Source {
        val open: () -> DataSource = if (address.scheme == Lan.SCHEME) ({ LanDataSource(lan) }) else ({ DefaultDataSource.Factory(context).createDataSource() })
        return Data(address, type, size(address), open)
    }

    private fun size(address: Uri): Long? = when (address.scheme) {
        Lan.SCHEME -> lan.file(address).length()
        "content" -> context.contentResolver.query(address, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }
        else -> address.path?.let { java.io.File(it).length() }
    }?.takeIf { it > 0 }

    private fun source(part: StreamPart): DataSource {
        val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setDefaultRequestProperties(part.headers).createDataSource()
        return if (part.url.toUri().host.orEmpty().endsWith(".googlevideo.com")) PiecesDataSource(http) else http
    }

    private fun remote(part: StreamPart, type: String): TvServer.Source {
        val address = part.url.toUri()
        // Asked for once, since the TV wants to know it with each piece.
        val length = source(part).run {
            try {
                open(DataSpec(address)).takeIf { it > 0 }
            } finally {
                close()
            }
        }
        return Data(address, type, length) { source(part) }
    }

    private class Data(private val address: Uri, override val type: String, override val length: Long?, private val source: () -> DataSource) : TvServer.Source {
        override fun open(position: Long, length: Long?): InputStream {
            val spec = DataSpec.Builder().setUri(address).setPosition(position)
            if (length != null) spec.setLength(length)
            return DataSourceInputStream(source(), spec.build()).apply { open() }
        }
    }

    private fun both(picture: StreamPart, sound: StreamPart, offer: (StreamPart, String) -> String): String {
        fun part(part: StreamPart, video: Boolean): Dash.Part {
            val head = Data(part.url.toUri(), "", null) { source(part) }.open(0, HEAD_BYTES).use { it.readBytes() }
            val index = Dash.index(head) ?: throw IOException("No index")
            val codecs = if (video) Dash.videoCodecs(head) ?: throw IOException("Not for TVs") else "mp4a.40.2"
            // Only one quality is offered, so the TV has nothing to compare this with.
            return Dash.Part(offer(part, if (video) "video/mp4" else "audio/mp4"), if (video) "video/mp4" else "audio/mp4", codecs, index, if (video) 3_000_000 else 130_000)
        }
        return Dash.list(listOf(part(picture, true), part(sound, false)))
    }

    companion object {
        const val HLS = "application/x-mpegURL"
        const val DASH = "application/dash+xml"
        private const val HEAD_BYTES = 200_000L

        fun type(address: String): String = when (address.substringBefore('?').substringAfterLast('.').lowercase()) {
            "m3u8" -> HLS
            "mpd" -> DASH
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "mp3" -> "audio/mpeg"
            "m4a", "aac" -> "audio/mp4"
            "ogg", "opus" -> "audio/ogg"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            else -> "video/mp4"
        }

        fun vtt(cues: List<Cue>): String = cues.joinToString("\n\n", "WEBVTT\n\n", "\n") { "${time(it.fromMs)} --> ${time(it.toMs)}\n${it.text}" }

        private fun time(ms: Long) = String.format(Locale.US, "%02d:%02d:%02d.%03d", ms / 3_600_000, ms / 60_000 % 60, ms / 1_000 % 60, ms % 1_000)
    }
}
