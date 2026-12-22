package app.videohook.engine

import java.net.URI

/** Finds the video link inside whatever text another app shared or the clipboard holds. */
object Links {
    private val withScheme = Regex("""https?://[^\s<>"'،؛]+""", RegexOption.IGNORE_CASE)
    private val bareAddress = Regex("""^(?:[a-z0-9-]+\.)+[a-z]{2,}/\S+$""", RegexOption.IGNORE_CASE)

    fun firstUrl(text: String?): String? {
        val trimmed = text?.trim().orEmpty()
        withScheme.find(trimmed)?.let { return it.value.trimEnd('.', ',', '!', '?', ')', ']', '؟') }
        return if (bareAddress.matches(trimmed)) "https://$trimmed" else null
    }

    fun isYouTube(url: String): Boolean =
        site(url).let { it == "youtu.be" || it == "youtube.com" || it.endsWith(".youtube.com") }

    private val video = Regex("""(?:[?&]v=|youtu\.be/|/(?:shorts|live|embed)/)([\w-]{11})(?![\w-])""")

    /** What YouTube calls the video at [url], or null for anything else. */
    fun videoId(url: String): String? = if (isYouTube(url)) video.find(url)?.groupValues?.get(1) else null

    /** Short site name for display, such as "tiktok.com". */
    fun site(url: String): String {
        val host = runCatching { URI(url).host }.getOrNull() ?: url.substringAfter("://").substringBefore('/')
        return host.lowercase().removePrefix("www.").removePrefix("m.")
    }
}
