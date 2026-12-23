package app.videohook.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.videohook.HookApp
import app.videohook.MainActivity
import app.videohook.R
import app.videohook.data.PhoneSongs
import app.videohook.data.Settings
import app.videohook.data.SongCovers
import app.videohook.data.Thumbs
import app.videohook.data.Web
import app.videohook.player.PlaybackService
import app.videohook.player.Track
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What the widget shows. */
private data class Shown(val track: Track?, val playing: Boolean, val favorite: Boolean)

/** The player on the home screen of the phone. */
class PlayerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = later(context) { app -> show(app, shown(app)) }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            FAVORITE -> later(context) { app -> track(app)?.let(app.playlists::toggleFavorite) }
            TOGGLE -> later(context) { app -> withPlayer(app) { if (it.playWhenReady && it.mediaItemCount > 0) it.pause() else it.play() } }
            PREVIOUS -> later(context) { app -> withPlayer(app) { it.move(Player::seekToPrevious) } }
            NEXT -> later(context) { app -> withPlayer(app) { it.move(Player::seekToNext) } }
            else -> super.onReceive(context, intent)
        }
    }

    /** Receivers have to be quick, unless they say that they aren't done. */
    private fun later(context: Context, action: suspend (HookApp) -> Unit) {
        val app = context.applicationContext as HookApp
        val pending = goAsync()
        app.scope.launch {
            try {
                withTimeoutOrNull(8_000) { action(app) }
            } catch (e: Exception) {
                Log.w(TAG, "The widget could not do it", e)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun withPlayer(app: HookApp, action: suspend (Player) -> Unit) {
        val connecting = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()
        try {
            val controller = suspendCancellableCoroutine { waiting ->
                connecting.addListener({
                    try {
                        waiting.resume(connecting.get())
                    } catch (e: Exception) {
                        waiting.resumeWithException(e)
                    }
                }, ContextCompat.getMainExecutor(app))
            }
            action(controller)
            // By then the service stands by itself, if it plays.
            delay(1_500)
        } finally {
            MediaController.releaseFuture(connecting)
        }
    }

    private suspend fun Player.move(action: (Player) -> Unit) {
        // Right after the app was started, the queue is still being read.
        withTimeoutOrNull(3_000) { while (mediaItemCount == 0) delay(50) } ?: return
        action(this)
        play()
    }

    companion object {
        private const val TAG = "PlayerWidget"
        private const val TOGGLE = "app.videohook.widget.TOGGLE"
        private const val PREVIOUS = "app.videohook.widget.PREVIOUS"
        private const val NEXT = "app.videohook.widget.NEXT"
        private const val FAVORITE = "app.videohook.widget.FAVORITE"

        /** Keeps the widget up to date for as long as the app is running. */
        fun follow(app: HookApp) {
            app.scope.launch {
                combine(app.onAir, app.playlists.all, app.settings.choices) { air, _, choices -> Triple(air, air?.track?.let(app.playlists::isFavorite), choices.language) }
                    .distinctUntilChanged()
                    .collectLatest {
                        // Songs often change a few things at once.
                        delay(150)
                        if (ids(app).isNotEmpty()) show(app, shown(app))
                    }
            }
        }

        private fun ids(context: Context) = AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, PlayerWidget::class.java)) ?: IntArray(0)

        private suspend fun track(app: HookApp): Track? =
            app.onAir.value?.track ?: withContext(Dispatchers.IO) { app.lastQueue.read() }?.run { tracks.getOrNull(index) }

        private suspend fun shown(app: HookApp): Shown {
            val track = track(app)
            return Shown(track, app.onAir.value?.playing == true, track != null && app.playlists.isFavorite(track))
        }

        private suspend fun show(app: HookApp, shown: Shown) {
            val ids = ids(app)
            if (ids.isEmpty()) return
            val manager = AppWidgetManager.getInstance(app)
            // The names first. A picture from the internet can take a while.
            manager.updateAppWidget(ids, views(app, shown, null))
            val cover = shown.track?.picture?.let { withContext(Dispatchers.IO) { cover(app, it) } } ?: return
            manager.updateAppWidget(ids, views(app, shown, cover))
        }

        private fun views(app: HookApp, shown: Shown, cover: Bitmap?): RemoteViews {
            val texts = Settings.applied(app)
            val track = shown.track
            fun click(action: String) = PendingIntent.getBroadcast(
                app, action.hashCode(), Intent(app, PlayerWidget::class.java).setAction(action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return RemoteViews(app.packageName, R.layout.widget_player).apply {
                setTextViewText(R.id.title, track?.title ?: texts.getString(R.string.widget_empty))
                setTextViewText(R.id.author, track?.author ?: texts.getString(R.string.app_name))
                if (cover != null) setImageViewBitmap(R.id.cover, cover) else setImageViewResource(R.id.cover, R.drawable.widget_cover)
                setImageViewResource(R.id.play, if (shown.playing) R.drawable.ic_pause else R.drawable.ic_play)
                setImageViewResource(R.id.heart, if (shown.favorite) R.drawable.ic_heart_filled else R.drawable.ic_heart)
                setContentDescription(R.id.play, texts.getString(if (shown.playing) R.string.pause else R.string.play))
                setContentDescription(R.id.heart, texts.getString(if (shown.favorite) R.string.favorite_remove else R.string.favorite_add))
                setContentDescription(R.id.previous, texts.getString(R.string.previous))
                setContentDescription(R.id.next, texts.getString(R.string.next))
                setViewVisibility(R.id.buttons, if (track == null) View.GONE else View.VISIBLE)
                setOnClickPendingIntent(R.id.play, click(TOGGLE))
                setOnClickPendingIntent(R.id.heart, click(FAVORITE))
                setOnClickPendingIntent(R.id.previous, click(PREVIOUS))
                setOnClickPendingIntent(R.id.next, click(NEXT))
                val open = if (track == null) Intent(app, MainActivity::class.java) else MainActivity.playerIntent(app)
                setOnClickPendingIntent(
                    R.id.widget,
                    PendingIntent.getActivity(app, 2, open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
                )
            }
        }

        private fun cover(context: Context, source: String): Bitmap? = try {
            val picture = when {
                PhoneSongs.isSong(source) -> SongCovers.load(context, source, PIXELS)
                source.startsWith("http") -> Thumbs.decode(Web.read(source))
                else -> Thumbs.decode(File(source.toUri().path!!).readBytes())
            }
            picture?.let(::rounded)
        } catch (e: Exception) {
            Log.i(TAG, "No picture from $source: $e")
            null
        }

        /** Small and square, since a widget may only be so large, with the corners that Android's older widgets can't draw. */
        fun rounded(picture: Bitmap): Bitmap {
            val source = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && picture.config == Bitmap.Config.HARDWARE) picture.copy(Bitmap.Config.ARGB_8888, false) else picture
            val scale = PIXELS / minOf(source.width, source.height).toFloat()
            val place = Matrix().apply {
                setScale(scale, scale)
                postTranslate((PIXELS - source.width * scale) / 2, (PIXELS - source.height * scale) / 2)
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            paint.shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(place) }
            return createBitmap(PIXELS, PIXELS).also { Canvas(it).drawRoundRect(0f, 0f, PIXELS.toFloat(), PIXELS.toFloat(), PIXELS / 5f, PIXELS / 5f, paint) }
        }

        private const val PIXELS = 160
    }
}
