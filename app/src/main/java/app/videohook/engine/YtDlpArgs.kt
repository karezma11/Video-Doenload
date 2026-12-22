package app.videohook.engine

import java.io.File

/** Builds the yt-dlp command line for one download. */
object YtDlpArgs {
    const val TITLE = "[hook-title]"
    const val PROGRESS = "[hook-dl]"
    const val PROCESSING = "[hook-pp]"
    const val FILE = "[hook-file]"

    /** A link to a post with several videos, or to a playlist, stops after this many. */
    const val MAX_VIDEOS_PER_LINK = 20

    /**
     * With [quickYouTube], yt-dlp leaves out the YouTube formats that need its player script solved.
     * The solving takes a phone many seconds, and the rest usually include every resolution.
     */
    fun build(format: Format, outputDir: File, quickYouTube: Boolean = false): List<String> = buildList {
        if (quickYouTube) option("--extractor-args", "youtube:player_skip=js")
        add("--no-playlist")
        option("--playlist-items", "1:$MAX_VIDEOS_PER_LINK")
        add("--windows-filenames")
        add("--no-mtime")
        option("--socket-timeout", "20")

        // --print silences yt-dlp and skips the download unless these three are set as well.
        option("--print", "before_dl:$TITLE%(title)s")
        option("--print", "after_move:$FILE%(filepath)s")
        add("--no-simulate")
        add("--progress")
        add("--newline")
        option(
            "--progress-template",
            "download:$PROGRESS%(progress.downloaded_bytes)s|" +
                "%(progress.total_bytes,progress.total_bytes_estimate)s|" +
                "%(progress.speed)s|%(progress.eta)s|%(info.vcodec)s|%(info.acodec)s",
        )
        option("--progress-template", "postprocess:$PROCESSING%(progress.status)s")

        when (format.kind) {
            Kind.VIDEO -> {
                // Resolution first, then the codecs every phone and chat app can play.
                val resolution = format.height?.let { "res:$it" } ?: "res"
                option("-S", "$resolution,vcodec:h264,acodec:aac")
                // Galleries and chat apps often ignore other containers.
                option("--merge-output-format", "mp4")
            }

            Kind.AUDIO -> {
                val extension = if (format == Format.AUDIO_M4A) "m4a" else "mp3"
                option("-f", if (extension == "m4a") "ba[ext=m4a]/ba/b" else "ba/b")
                add("--extract-audio")
                option("--audio-format", extension)
                option("--audio-quality", "0")
                add("--embed-metadata")
            }
        }

        option("-o", File(outputDir, "%(playlist_index&{}. |)s%(title).120B.%(ext)s").path)
    }

    private fun MutableList<String>.option(name: String, value: String) {
        add(name)
        add(value)
    }
}
