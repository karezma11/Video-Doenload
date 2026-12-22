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

    /** The ongoing notification. [item] is null while the service is still picking up work. */
    fun progress(context: Context, item: DownloadItem?): Notification {
        val builder = NotificationCompat.Builder(context, PROGRESS_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_hook)
            .setContentIntent(openApp(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentTitle(item?.let { it.title ?: Links.site(it.url) } ?: context.getString(R.string.state_preparing))
        val fraction = item?.progress?.takeUnless { item.processing }
        builder.setProgress(100, ((fraction ?: 0f) * 100).toInt(), fraction == null)
        if (item != null) {
            builder.setContentText(fraction?.let { percentText(context.resources, it) } ?: context.getString(R.string.state_preparing))
            val cancel = Intent(context, DownloadService::class.java)
                .setAction(DownloadService.ACTION_CANCEL)
                .putExtra(DownloadService.EXTRA_ID, item.id)
            builder.addAction(
                R.drawable.ic_close,
                context.getString(R.string.cancel),
                PendingIntent.getService(
                    context, item.id.hashCode(), cancel,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        }
        return builder.build()
    }

    /** Says that a download finished or failed. */
    fun showResult(context: Context, item: DownloadItem) {
        val done = item.status == Status.DONE
        val intent = if (done) item.files.firstOrNull()?.let { file ->
            PendingIntent.getActivity(
                context, item.id.hashCode(), Files.viewIntent(file),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        } else null
        val notification = NotificationCompat.Builder(context, RESULT_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_hook)
            .setContentTitle(context.getString(if (done) R.string.state_done else R.string.state_failed))
            .setContentText(if (done) item.title ?: Links.site(item.url) else failureText(context.resources, item))
            .setContentIntent(intent ?: openApp(context))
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
        context, 0, Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
