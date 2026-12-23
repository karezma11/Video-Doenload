package app.videohook.engine

import java.io.File

/** How much to ask of YouTube. Other sites don't notice the difference. */
enum class Effort(val args: List<String>) {
    /** One request. It usually finds every resolution, but not the name of the channel. */
    LEAST(listOf("--no-js-runtimes", "--extractor-args", "youtube:player_skip=js,webpage,configs,initial_data;skip=hls,dash")),

    /** Opens the page of the video first, like a browser, and finds live streams too. */
    LESS(listOf("--no-js-runtimes", "--extractor-args", "youtube:player_skip=js")),

    /** Solves the player script for the formats that need it, which takes a phone many seconds. */
    FULL(emptyList()),
}

/** Builds the yt-dlp command lines. */
object YtDlpArgs {
    const val TITLE = "[hook-title]"
    const val PROGRESS = "[hook-dl]"
    const val PROCESSING = "[hook-pp]"
    const val FILE = "[hook-file]"
    const val PICTURE = "[hook-picture]"
    const val LENGTH = "[hook-length]"
    const val INFO = "[hook-info]"
    const val PARTS = "[hook-parts]"
    const val FORMATS = "[hook-formats]"
    const val CAPTIONS = "[hook-captions]"
    const val MACHINE_CAPTIONS = "[hook-machine-captions]"

    /** A link to a post with several videos, or to a playlist, stops after this many. */
    const val MAX_VIDEOS_PER_LINK = 20

    fun build(format: Format, outputDir: File, effort: Effort = Effort.FULL): List<String> = buildList {
        addAll(effort.args)
        add("--no-playlist")
        option("--playlist-items", "1:$MAX_VIDEOS_PER_LINK")
        add("--windows-filenames")
        add("--no-mtime")
        option("--socket-timeout", "20")

        // --print silences yt-dlp and skips the download unless these three are set as well.
        option("--print", "before_dl:$TITLE%(title)s")
        option("--print", "before_dl:$PICTURE%(thumbnail)s")
        option("--print", "before_dl:$LENGTH%(duration)s")
        option("--print", "after_move:$FILE%(filepath)s")
        add("--no-simulate")
        add("--progress")
        add("--newline")
        // For sites that cut their videos into pieces.
        option("--concurrent-fragments", "4")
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

    /**
     * Asks what is at a link, without downloading. Also picks what the player should stream:
     * files or HLS up to [STREAM_HEIGHT], since those are what it can open by address.
     */
    fun info(effort: Effort = Effort.FULL): List<String> = buildList {
        addAll(effort.args)
        add("--no-playlist")
        option("--playlist-items", "1")
        option("--socket-timeout", "20")
        val playable = "[protocol~='^(https?|m3u8(_native)?)$']"
        option("-f", "bv*$playable+ba$playable/b$playable/b/bv*+ba")
        option("-S", "res:$STREAM_HEIGHT,vcodec:h264,acodec:aac")
        val part = "url,http_headers,cookies,protocol"
        option("--print", "$INFO%(.{title,duration,thumbnail,uploader,channel,live_status,$part})j")
        option("--print", "$PARTS%(requested_formats.:.{$part})j")
        option("--print", "$FORMATS%(formats.:.{width,height,filesize,filesize_approx,vcodec,acodec,ext})j")
    }

    /**
     * Asks which subtitles there are. Everything people wrote is listed, but of what computers made
     * only the languages in [machine]: YouTube offers more than a hundred.
     */
    fun captions(machine: List<String>, effort: Effort = Effort.FULL): List<String> = buildList {
        addAll(effort.args)
        add("--no-playlist")
        option("--playlist-items", "1")
        option("--socket-timeout", "20")
        // Many sites only look for them when they are to be saved. Printing keeps that from happening.
        add("--write-subs")
        add("--write-auto-subs")
        add("--ignore-no-formats-error")
        option("--print", "$CAPTIONS%(subtitles)j")
        machine.forEach { option("--print", "$MACHINE_CAPTIONS$it %(automatic_captions.$it)j") }
    }

    /** For a list of videos. Goes with an address from [searchAddress] or [relatedAddress], or with that of a playlist. */
    fun list(most: Int = MOST_RESULTS): List<String> = buildList {
        add("--flat-playlist")
        add("--yes-playlist")
        option("--playlist-items", "1:$most")
        // Saves loading a whole page before asking for the list.
        option("--extractor-args", "youtubetab:skip=webpage")
        option("--socket-timeout", "20")
        option("--print", "$INFO%(.{url,title,duration,channel,live_status,thumbnails,playlist_title,playlist_count})j")
    }

    fun searchAddress(words: String) = "ytsearch$SEARCH_RESULTS:$words"

    /** The list YouTube itself makes to go on from a video: more of its kind, starting with the video. */
    fun relatedAddress(videoId: String) = "https://www.youtube.com/watch?v=$videoId&list=RD$videoId"

    /** As much of a playlist as is worth choosing from by hand. */
    const val MOST_LISTED = 200
    private const val MOST_RESULTS = 25
    private const val STREAM_HEIGHT = 720
    private const val SEARCH_RESULTS = 20

    private fun MutableList<String>.option(name: String, value: String) {
        add(name)
        add(value)
    }
}
