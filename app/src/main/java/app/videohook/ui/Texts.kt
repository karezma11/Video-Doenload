package app.videohook.ui

import android.content.res.Resources
import app.videohook.R
import app.videohook.data.DownloadItem
import app.videohook.data.Status
import app.videohook.engine.Failure
import app.videohook.engine.Format
import app.videohook.engine.Kind
import app.videohook.engine.Quality
import java.util.Locale

fun failureText(resources: Resources, failure: Failure): String = resources.getString(
    when (failure) {
        Failure.LOGIN -> R.string.error_login
        Failure.DRM -> R.string.error_drm
        Failure.UNSUPPORTED -> R.string.error_unsupported
        Failure.NO_VIDEO -> R.string.error_no_video
        Failure.BLOCKED -> R.string.error_blocked
        Failure.BROWSER_ONLY -> R.string.error_browser_only
        Failure.NETWORK -> R.string.error_network
        Failure.UNAVAILABLE -> R.string.error_unavailable
        Failure.NO_SPACE -> R.string.error_no_space
        Failure.STORAGE_PERMISSION -> R.string.error_storage_permission
        Failure.INTERRUPTED -> R.string.error_interrupted
        Failure.UNKNOWN -> R.string.error_unknown
    },
)

/** The same reasons, said about a preview: nothing was being downloaded yet. */
fun lookFailureText(resources: Resources, failure: Failure): String =
    if (failure == Failure.UNKNOWN) resources.getString(R.string.error_look) else failureText(resources, failure)

fun formatText(resources: Resources, format: Format): String = when (format) {
    Format.VIDEO_BEST -> resources.getString(R.string.quality_best)
    Format.AUDIO_MP3 -> "MP3"
    Format.AUDIO_M4A -> "M4A"
    else -> "${format.height}p"
}

// Numbers always use Western digits, to match names like "720p" next to them.

fun percentText(resources: Resources, fraction: Float): String =
    resources.getString(R.string.percent, (fraction * 100).toInt().toString())

fun speedText(resources: Resources, bytesPerSecond: Long): String =
    resources.getString(R.string.speed, String.format(Locale.US, "%.1f", bytesPerSecond / 1_000_000f))

/** Such as 0:42, 12:05 or 1:02:30. */
fun timeText(seconds: Int): String = if (seconds < 3600) {
    String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60)
} else {
    String.format(Locale.US, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
}

fun leftText(resources: Resources, seconds: Int): String {
    val minutes = (seconds + 30) / 60
    return if (seconds < 60) {
        resources.getQuantityString(R.plurals.left_seconds, seconds, seconds.toString())
    } else {
        resources.getQuantityString(R.plurals.left_minutes, minutes, minutes.toString())
    }
}

fun sizeText(resources: Resources, bytes: Long): String {
    val megabytes = bytes / 1_000_000.0
    return when {
        megabytes >= 1000 -> resources.getString(R.string.gigabytes, String.format(Locale.US, "%.1f", megabytes / 1000))
        megabytes >= 10 -> resources.getString(R.string.megabytes, megabytes.toInt().toString())
        else -> resources.getString(R.string.megabytes, String.format(Locale.US, "%.1f", megabytes))
    }
}

/** A quality as the preview lists it: the best one also says how sharp it is. */
fun qualityText(resources: Resources, quality: Quality): String = when {
    quality.format.kind == Kind.AUDIO -> resources.getString(R.string.quality_sound, formatText(resources, quality.format))
    quality.format == Format.VIDEO_BEST && quality.height != null ->
        resources.getString(R.string.quality_best_is, formatText(resources, quality.format), "${quality.height}p")

    else -> formatText(resources, quality.format)
}

/** The state of a download in one line, or null for a finished one. */
fun stateText(resources: Resources, item: DownloadItem, waitingForWifi: Boolean): String? = when (item.status) {
    Status.DONE -> null
    Status.QUEUED -> resources.getString(if (waitingForWifi) R.string.state_waiting_wifi else R.string.state_queued)
    Status.CANCELED -> resources.getString(R.string.state_canceled)
    Status.FAILED -> failureText(resources, item.failure ?: Failure.UNKNOWN)
    Status.PAUSED -> listOfNotNull(item.progress?.let { percentText(resources, it) }, resources.getString(R.string.state_paused)).joinToString(" · ")
    Status.RUNNING -> when {
        item.processing -> resources.getString(R.string.state_processing)
        item.progress == null -> resources.getString(R.string.state_preparing)
        else -> listOfNotNull(
            percentText(resources, item.progress),
            item.etaSeconds?.let { leftText(resources, it) } ?: item.bytesPerSecond?.let { speedText(resources, it) },
        ).joinToString(" · ")
    }
}
