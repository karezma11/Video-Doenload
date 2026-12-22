package app.videohook.engine

sealed interface EngineEvent {
    data class Title(val text: String) : EngineEvent

    data class Picture(val url: String) : EngineEvent

    data class Length(val seconds: Int) : EngineEvent

    /** [fraction] is null while the size is unknown. */
    data class Progress(val fraction: Float?, val bytesPerSecond: Long?, val etaSeconds: Int?) : EngineEvent

    data object Processing : EngineEvent

    /** One file is complete: downloaded, merged and converted. */
    data class Finished(val path: String) : EngineEvent
}

/** Turns the lines that [YtDlpArgs] asks yt-dlp to print into events. */
object OutputParser {
    // Video and sound often arrive as two files. The picture is most of the size,
    // so it fills this share of the bar and the sound fills the rest.
    private const val VIDEO_SHARE = 0.9f

    fun parse(line: String, kind: Kind): EngineEvent? {
        val text = line.trim()
        return when {
            text.startsWith(YtDlpArgs.TITLE) ->
                text.removePrefix(YtDlpArgs.TITLE).trim().takeIf { it.isNotEmpty() && it != "NA" }
                    ?.let(EngineEvent::Title)

            text.startsWith(YtDlpArgs.PICTURE) ->
                text.removePrefix(YtDlpArgs.PICTURE).takeIf { it.startsWith("http") }?.let(EngineEvent::Picture)

            text.startsWith(YtDlpArgs.LENGTH) ->
                text.removePrefix(YtDlpArgs.LENGTH).toDoubleOrNull()?.let { EngineEvent.Length(it.toInt()) }

            text.startsWith(YtDlpArgs.FILE) -> EngineEvent.Finished(text.removePrefix(YtDlpArgs.FILE))
            text.startsWith(YtDlpArgs.PROCESSING) -> EngineEvent.Processing
            text.startsWith(YtDlpArgs.PROGRESS) -> progress(text.removePrefix(YtDlpArgs.PROGRESS), kind)
            else -> null
        }
    }

    private fun progress(text: String, kind: Kind): EngineEvent.Progress? {
        val parts = text.split('|')
        if (parts.size < 6) return null
        val done = parts[0].toDoubleOrNull()
        val total = parts[1].toDoubleOrNull()
        val part = if (done != null && total != null && total > 0) (done / total).toFloat().coerceIn(0f, 1f) else null
        val hasVideo = parts[4] != "none"
        val hasAudio = parts[5] != "none"
        val fraction = when {
            part == null || kind == Kind.AUDIO -> part
            hasVideo && !hasAudio -> part * VIDEO_SHARE
            hasAudio && !hasVideo -> VIDEO_SHARE + part * (1 - VIDEO_SHARE)
            else -> part
        }
        return EngineEvent.Progress(fraction, parts[2].toDoubleOrNull()?.toLong(), parts[3].toDoubleOrNull()?.toInt())
    }
}
