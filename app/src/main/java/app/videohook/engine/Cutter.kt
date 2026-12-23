package app.videohook.engine

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

/** Makes a file out of a part of a video or song, or of an edited video, with the phone's own encoders. */
@OptIn(UnstableApi::class)
class Cutter(private val context: Context) {
    /**
     * Writes what is between [fromMs] and [toMs] to [output]: MP4, or M4A with [soundOnly]. Call it
     * on the main thread. The work is done on others. Canceling the coroutine stops it.
     */
    @Throws(IOException::class)
    suspend fun cut(source: Uri, fromMs: Long, toMs: Long, soundOnly: Boolean, output: File, onProgress: (Float) -> Unit) {
        val part = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(fromMs).setEndPositionMs(toMs).build()
        val item = MediaItem.Builder().setUri(source).setClippingConfiguration(part).build()
        write(onProgress) { it.start(EditedMediaItem.Builder(item).setRemoveVideo(soundOnly).build(), output.path) }
    }

    /** Writes [composition] to [output] as MP4. Like [cut], it belongs on the main thread. */
    @Throws(IOException::class)
    suspend fun write(composition: Composition, output: File, onProgress: (Float) -> Unit) = write(onProgress) { it.start(composition, output.path) }

    private suspend fun write(onProgress: (Float) -> Unit, start: (Transformer) -> Unit) = coroutineScope {
        // What every phone and chat app can open. A slow phone can take long for a single picture with many effects.
        val transformer = Transformer.Builder(context).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setMaxDelayBetweenMuxerSamplesMs(LONGEST_WAIT_MS).build()
        val watch = launch {
            val progress = ProgressHolder()
            while (true) {
                delay(250)
                if (transformer.getProgress(progress) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(progress.progress / 100f)
            }
        }
        try {
            suspendCancellableCoroutine { waiting ->
                transformer.addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) = waiting.resume(Unit)

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) =
                        waiting.resumeWithException(IOException(exportException.errorCodeName, exportException))
                })
                waiting.invokeOnCancellation { transformer.cancel() }
                start(transformer)
            }
        } finally {
            watch.cancel()
        }
    }

    private companion object {
        const val LONGEST_WAIT_MS = 120_000L
    }
}
