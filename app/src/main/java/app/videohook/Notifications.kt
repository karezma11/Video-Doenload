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
import app.videohook.player.Track
import app.videohook.speech.Scribe
import app.videohook.ui.failureText
import app.videohook.ui.percentText
import app.videohook.ui.sizeText

object Notifications {
    const val PROGRESS_ID = 1
    const val MOVIE_ID = 3
    const val WRITING_ID = 5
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

    /** While an edited video is written, which can take longer than anyone wants to watch. */
    fun movie(context: Context, name: String, done: Float, gif: Boolean): Notification = NotificationCompat.Builder(context, PROGRESS_CHANNEL)
        .setSmallIcon(R.drawable.ic_stat_hook)
        .setContentTitle(context.getString(if (gif) R.string.editor_saving_gif else R.string.editor_saving))
        .setContentText(name)
        .setContentIntent(openApp(context))
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .setProgress(100, (done * 100).toInt(), done <= 0)
        .addAction(
            R.drawable.ic_close, context.getString(R.string.cancel),
            PendingIntent.getService(context, MOVIE_ID, Intent(context, SavingService::class.java).setAction(SavingService.ACTION_STOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
        )
        .build()

    /** Says that an edited video is ready, or that it never will be. */
    fun showMovie(context: Context, name: String, saved: Boolean, gif: Boolean) = notify(
        context, MOVIE_ID + 1,
        NotificationCompat.Builder(context, RESULT_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_hook)
            .setContentTitle(context.getString(if (!saved) R.string.editor_failed else if (gif) R.string.editor_saved_gif else R.string.editor_saved))
            .setContentText(name)
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .build(),
    )

    /** While recordings are written down, or what is needed for that is downloaded. */
    fun writing(context: Context, state: Writing, model: Scribe.Model): Notification {
        val coming = model as? Scribe.Model.Coming
        val done = ((coming?.done ?: state.done) * 100).toInt()
        fun size(part: Float) = sizeText(context.resources, (Scribe.SIZE * part).toLong())
        return NotificationCompat.Builder(context, PROGRESS_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_hook)
            .setContentTitle(context.getString(if (coming != null) R.string.notes_getting_model else R.string.notes_working))
            .setContentText(
                when {
                    coming != null -> context.getString(R.string.notes_got, size(coming.done), size(1f))
                    state.left > 1 -> context.getString(R.string.notes_left, recordings(context, state.left))
                    else -> state.now?.title
                },
            )
            // The download can also be for something other than recordings.
            .setContentIntent(if (state.left == 0) openApp(context) else openTexts(context, state.now))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setProgress(100, done, done == 0)
            .addAction(
                R.drawable.ic_close, context.getString(R.string.notes_stop),
                PendingIntent.getService(context, WRITING_ID, Intent(context, WritingService::class.java).setAction(WritingService.ACTION_STOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            .build()
    }

    fun showWritten(context: Context, count: Int) = showWriting(context, R.string.notes_finished, recordings(context, count))

    /** Says that the time that Android allows for a day is over. */
    fun showWritingPaused(context: Context, left: Int) = showWriting(context, R.string.notes_paused, context.getString(R.string.notes_paused_about, recordings(context, left)))

    private fun showWriting(context: Context, title: Int, text: String) = notify(
        context, WRITING_ID + 1,
        NotificationCompat.Builder(context, RESULT_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_hook)
            .setContentTitle(context.getString(title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openTexts(context, null))
            .setAutoCancel(true)
            .build(),
    )

    private fun recordings(context: Context, count: Int) = context.resources.getQuantityString(R.plurals.recordings_count, count, count.toString())

    private fun openTexts(context: Context, track: Track?) =
        PendingIntent.getActivity(context, 0, MainActivity.textIntent(context, track), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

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

    fun areAllowed(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun openApp(context: Context) = PendingIntent.getActivity(
        context, 0, MainActivity.downloadsIntent(context),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
