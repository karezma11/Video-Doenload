package app.videohook.ui

import android.content.res.Resources
import app.videohook.R
import app.videohook.data.DownloadItem
import app.videohook.engine.Failure
import app.videohook.engine.Format
import java.util.Locale

fun failureText(resources: Resources, item: DownloadItem): String = resources.getString(
    when (item.failure ?: Failure.UNKNOWN) {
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

fun timeText(seconds: Int): String = String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60)
