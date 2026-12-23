package app.videohook.player

import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaButtonReceiver
import app.videohook.HookApp

/** Lets the play button of headphones go on with the last song when the app is closed. */
@OptIn(UnstableApi::class)
class HeadsetButton : MediaButtonReceiver() {
    /** Android stops apps that start a service like this one and then have nothing to play. */
    override fun shouldStartForegroundService(context: Context, intent: Intent): Boolean =
        super.shouldStartForegroundService(context, intent) && (context.applicationContext as HookApp).run { player != null || lastQueue.read() != null }
}
