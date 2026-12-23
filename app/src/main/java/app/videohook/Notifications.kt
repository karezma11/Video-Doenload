package app.videohook

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.videohook.data.DownloadItem
import app.videohook.data.Status
import app.videohook.engine.Failure
import app.videohook.engine.Links
import app.videohook.ui.failureText
import app.videohook.ui.percentText

object Notifications {
    const val PROGRESS_ID = 1
    private const val PROGRESS_CHANNEL = "progress"
    private const val RESULT_CHANNEL = "result"

    fun createChannels(context: Context) {
        NotificationManagerCompat.from(context).createNotificationChannelsCompat(
            listOf(
                NotificationChannelCompat.Builder(PROGRESS_CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                    .setName(context.getString(R.string.channel_progress)).build(),
                NotificationChannelCompat.Builder(RESULT_CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                    .setName(context.getString(R.string.channel_result)).build(),
            ),
        )
    }

    /** The ongoing notification. [items] is empty while the service is still picking up work. */
    fun progress(context: Context, items: List<DownloadItem>, waitingForWifi: Boolean = false): Notification {
        val item = items.singleOrNull()
        val title = when {
            items.size > 1 -> context.resources.getQuantityString(R.plurals.downloads_count, items.size, items.size.toString())
            item != null -> item.title ?: Links.site(item.url)
            else -> context.getString(if (waitingForWifi) R.string.state_waiting_wifi else R.string.state_preparing)
        }
        // Several share one line, each with the same part of it.
        val known = items.filter { it.progress != null }
        val fraction = if (known.isEmpty() || item?.processing == true) null else items.sumOf { (it.progress ?: 0f).toDouble() }.toFloat() / items.size
        val builder = NotificationCompat.Builder(context, PROGRESS_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_hook)
            .setContentIntent(openApp(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentTitle(title)
            .setProgress(100, ((fraction ?: 0f) * 100).toInt(), fraction == null)
        if (items.isNotEmpty()) builder.setContentText(fraction?.let { percentText(context.resources, it) } ?: context.getString(R.string.state_preparing))
        if (item != null) {
            builder.addAction(R.drawable.ic_pause, context.getString(R.string.pause), order(context, DownloadService.ACTION_PAUSE, item))
            builder.addAction(R.drawable.ic_close, context.getString(R.string.cancel), order(context, DownloadService.ACTION_CANCEL, item))
        } else if (items.size > 1) {
            builder.addAction(R.drawable.ic_pause, context.getString(R.string.pause_all), order(context, DownloadService.ACTION_PAUSE_ALL, null))
        }
        return builder.build()
    }

    private fun order(context: Context, action: String, item: DownloadItem?) = PendingIntent.getService(
        context, item?.id.hashCode(),
        Intent(context, DownloadService::class.java).setAction(action).putExtra(DownloadService.EXTRA_ID, item?.id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Says that a download finished or failed. */
    fun showResult(context: Context, item: DownloadItem) {
        val done = item.status == Status.DONE
        val notification = NotificationCompat.Builder(context, RESULT_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_hook)
            .setContentTitle(context.getString(if (done) R.string.state_done else R.string.state_failed))
            .setContentText(if (done) item.title ?: Links.site(item.url) else failureText(context.resources, item.failure ?: Failure.UNKNOWN))
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .build()
        notify(context, item.id.hashCode(), notification)
    }

    fun notify(context: Context, id: Int, notification: Notification) {
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (allowed) NotificationManagerCompat.from(context).notify(id, notification)
    }

    private fun openApp(context: Context) = PendingIntent.getActivity(
        context, 0, MainActivity.downloadsIntent(context),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
