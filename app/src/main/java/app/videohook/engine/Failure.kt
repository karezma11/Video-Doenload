package app.videohook.engine

/** Why a download stopped, in terms the person can act on. */
enum class Failure {
    LOGIN, DRM, UNSUPPORTED, NO_VIDEO, BLOCKED, BROWSER_ONLY, NETWORK, UNAVAILABLE, NO_SPACE, STORAGE_PERMISSION, INTERRUPTED, UNKNOWN;

    companion object {
        fun parse(name: String?) = entries.firstOrNull { it.name == name } ?: UNKNOWN

        /** yt-dlp's own last error line, without its prefix. */
        fun detail(output: String?): String? = output.orEmpty().lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .let { lines -> lines.lastOrNull { it.startsWith("ERROR:") } ?: lines.lastOrNull() }
            ?.removePrefix("ERROR:")?.trim()?.take(300)

        private val WORTH_MORE = setOf(BLOCKED, NO_VIDEO, UNAVAILABLE, UNKNOWN)

        /** Whether asking YouTube with more than [effort] can help after it answered with [output]. */
        fun isWorthMore(effort: Effort, output: String?): Boolean {
            // It distrusts the connection. Opening the page like a browser may help, more formats don't.
            if ("not a bot" in plain(output)) return effort == Effort.LEAST
            return of(output) in WORTH_MORE
        }

        private fun plain(output: String?) = detail(output).orEmpty().lowercase().replace('’', '\'')

        fun of(output: String?): Failure {
            val text = plain(output)
            fun has(vararg parts: String) = parts.any { it in text }
            return when {
                has("no space left", "enospc") -> NO_SPACE
                has("drm") -> DRM
                has("unsupported url", "is not a valid url") -> UNSUPPORTED
                has("no video could be found", "there is no video", "no video formats found", "no media found") -> NO_VIDEO
                has("impersonat") -> BROWSER_ONLY
                has("not a bot", "http error 429", "http error 403", "rate-limit", "rate limit", "too many requests") -> BLOCKED
                has("log in", "logged-in", "logged in", "login", "sign in", "authentication", "--cookies", "private") -> LOGIN
                has("http error 404", "http error 410", "unavailable", "not available", "removed", "deleted") -> UNAVAILABLE
                has(
                    "timed out", "timeout", "name resolution", "getaddrinfo", "no address associated", "unreachable",
                    "connection", "failed to resolve", "unable to download webpage", "transporterror",
                ) -> NETWORK

                else -> UNKNOWN
            }
        }
    }
}
