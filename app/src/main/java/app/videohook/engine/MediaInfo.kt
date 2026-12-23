package app.videohook.engine

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** One address the player can open, with the request headers the site expects. */
data class StreamPart(val url: String, val headers: Map<String, String> = emptyMap(), val hls: Boolean = false)

/** Better qualities often come with the picture and the [sound] apart. */
data class StreamLinks(val main: StreamPart, val sound: StreamPart? = null)

/** One choice to download. [height] and [bytes] are null when the site doesn't tell. */
data class Quality(val format: Format, val height: Int? = null, val bytes: Long? = null)

/** What is at a link, known before downloading it. */
data class MediaInfo(
    val url: String,
    val title: String,
    val seconds: Int? = null,
    val picture: String? = null,
    val author: String? = null,
    val live: Boolean = false,
    val stream: StreamLinks? = null,
    val qualities: List<Quality> = Format.entries.map { Quality(it) },
)

/** The videos of a playlist. [count] can be more than were asked for. */
data class Listing(val title: String?, val videos: List<MediaInfo>, val count: Int = videos.size)

/** Reads the lines that [YtDlpArgs.info] and [YtDlpArgs.list] ask yt-dlp to print. */
object InfoParser {
    // A guess for yt-dlp's best MP3 setting, which adapts to the sound.
    private const val MP3_BITS_PER_SECOND = 230_000L
    private const val LIST_WIDTH = 320
    private val COOKIE_RULES = setOf("domain", "path", "expires", "version")

    fun info(url: String, output: String): MediaInfo? {
        val about = line(output, YtDlpArgs.INFO)?.let(::JSONObject) ?: return null
        val parts = line(output, YtDlpArgs.PARTS)?.let(::JSONArray)?.objects().orEmpty()
        val formats = line(output, YtDlpArgs.FORMATS)?.let(::JSONArray)?.objects().orEmpty()
        val seconds = about.optDouble("duration").takeIf { it > 0 }?.toInt()
        val stream = when {
            parts.size >= 2 -> part(parts[0])?.let { StreamLinks(it, part(parts[1])) }
            else -> part(about)?.let { StreamLinks(it) }
        }
        if (stream == null && formats.isEmpty()) return null
        return MediaInfo(
            url = url,
            title = about.text("title") ?: Links.site(url),
            seconds = seconds,
            picture = about.text("thumbnail"),
            author = about.text("uploader") ?: about.text("channel"),
            live = about.text("live_status") == "is_live",
            stream = stream,
            qualities = qualities(formats, seconds),
        )
    }

    /** Null when there is nothing in it. */
    fun listing(output: String): Listing? {
        val about = entries(output).firstOrNull() ?: return null
        // Private and deleted videos have no length and nothing to play.
        val videos = results(output).filter { it.seconds != null || it.live }.distinctBy { it.url }
        return if (videos.isEmpty()) null else Listing(about.text("playlist_title"), videos, maxOf(about.optInt("playlist_count"), videos.size))
    }

    private fun entries(output: String): Sequence<JSONObject> = output.lineSequence().mapNotNull { line ->
        val text = line.trim().takeIf { it.startsWith(YtDlpArgs.INFO) }?.removePrefix(YtDlpArgs.INFO) ?: return@mapNotNull null
        try {
            JSONObject(text)
        } catch (_: JSONException) {
            null
        }
    }

    fun results(output: String): List<MediaInfo> = entries(output).mapNotNull { entry ->
        MediaInfo(
            url = entry.text("url") ?: return@mapNotNull null,
            title = entry.text("title") ?: return@mapNotNull null,
            seconds = entry.optDouble("duration").takeIf { it > 0 }?.toInt(),
            picture = entry.optJSONArray("thumbnails")?.objects()?.let(::enough)?.text("url"),
            author = entry.text("channel"),
            live = entry.text("live_status") == "is_live",
        )
    }.toList()

    /** The smallest picture that still looks sharp in a list. */
    private fun enough(pictures: List<JSONObject>): JSONObject? =
        pictures.filter { it.optInt("width") >= LIST_WIDTH }.minByOrNull { it.optInt("width") } ?: pictures.maxByOrNull { it.optInt("width") }

    private fun line(output: String, prefix: String): String? =
        output.lineSequence().map { it.trim() }.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)?.takeIf { it != "NA" }

    private fun part(json: JSONObject): StreamPart? {
        val url = json.text("url") ?: return null
        val protocol = json.text("protocol").orEmpty()
        if (!protocol.startsWith("http") && !protocol.startsWith("m3u8") || "dash" in protocol) return null
        val listed = json.optJSONObject("http_headers")
        val headers = listed?.keys()?.asSequence()?.associateWith(listed::getString).orEmpty()
        val cookies = json.text("cookies")?.let(::cookies)?.let { mapOf("Cookie" to it) }.orEmpty()
        return StreamPart(url, headers + cookies, hls = protocol.startsWith("m3u8"))
    }

    /** yt-dlp lists each cookie with its rules, such as "a=1; Domain=.site.com; Path=/". Sites want only "a=1". */
    private fun cookies(text: String): String? = text.split("; ")
        .filter { '=' in it && it.substringBefore('=').lowercase() !in COOKIE_RULES }
        .joinToString("; ").ifEmpty { null }

    /** Leaves out resolutions the video doesn't have. Sizes follow the choice yt-dlp makes with [YtDlpArgs.build]. */
    private fun qualities(formats: List<JSONObject>, seconds: Int?): List<Quality> {
        val videos = formats.filter { it.optInt("height") > 0 && it.text("vcodec") != "none" }
        val sounds = formats.filter { it.text("acodec").let { codec -> codec != null && codec != "none" } && it.text("vcodec") == "none" }
        val sound = sounds.filter { it.text("ext") == "m4a" }.ifEmpty { sounds }.maxByOrNull { bytes(it) ?: 0 }?.let(::bytes)
        val highest = videos.maxOfOrNull(::resolution)

        fun video(format: Format): Quality? {
            if (highest == null) return Quality(format)
            val limit = format.height
            if (limit != null && limit >= highest) return null
            val fitting = videos.filter { limit == null || resolution(it) <= limit }
            val height = fitting.maxOfOrNull(::resolution) ?: return null
            val same = fitting.filter { resolution(it) == height }
            val chosen = same.filter { it.text("vcodec").orEmpty().startsWith("avc") }.ifEmpty { same }.maxBy { bytes(it) ?: 0 }
            val size = bytes(chosen)?.let { picture ->
                if (chosen.text("acodec") == "none") sound?.let { picture + it } else picture
            }
            return Quality(format, height, size)
        }

        return Format.entries.mapNotNull { format ->
            when (format) {
                Format.AUDIO_MP3 -> Quality(format, bytes = seconds?.let { it * MP3_BITS_PER_SECOND / 8 })
                Format.AUDIO_M4A -> Quality(format, bytes = sound)
                else -> video(format)
            }
        }
    }

    /** Like yt-dlp, counts the short side, so an upright 1080x1920 video is 1080p. */
    private fun resolution(format: JSONObject): Int {
        val height = format.optInt("height")
        return minOf(height, format.optInt("width").takeIf { it > 0 } ?: height)
    }

    private fun bytes(format: JSONObject): Long? =
        (format.optLong("filesize").takeIf { it > 0 } ?: format.optLong("filesize_approx")).takeIf { it > 0 }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull(::optJSONObject)
    private fun JSONObject.text(name: String): String? = if (isNull(name)) null else optString(name).ifBlank { null }
}
