package app.videohook.engine

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONException
import org.json.JSONObject

/** The name of a video's channel, from the address YouTube has for pages that embed its videos. */
object YouTubeChannel {
    private const val TIMEOUT_MS = 5_000

    /** Null when YouTube doesn't tell, as for videos that may not be embedded. */
    fun of(video: String): String? = try {
        val address = "https://www.youtube.com/oembed?format=json&url=" + URLEncoder.encode(video, "UTF-8")
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        name(connection.inputStream.use { it.reader().readText() })
    } catch (_: IOException) {
        null
    }

    fun name(answer: String): String? = try {
        JSONObject(answer).optString("author_name").ifBlank { null }
    } catch (_: JSONException) {
        null
    }
}
