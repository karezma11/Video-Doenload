package app.videohook.edit

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import java.io.File
import java.io.IOException
import kotlin.math.ln

/** Records what someone says about their video. */
class Recorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null

    val isOn get() = recorder != null

    /** How loud it is right now, from 0 to 1. */
    val level: Float
        get() {
            val most = try {
                recorder?.maxAmplitude ?: 0
            } catch (_: IllegalStateException) {
                0
            }
            return if (most <= 0) 0f else (1 + ln(most / 32_767f) / 5f).coerceIn(0f, 1f)
        }

    @Throws(IOException::class)
    fun start(to: File) {
        to.parentFile?.mkdirs()
        @Suppress("DEPRECATION")
        val new = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
        try {
            new.setAudioSource(MediaRecorder.AudioSource.MIC)
            new.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            new.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            new.setAudioChannels(1)
            new.setAudioSamplingRate(44_100)
            new.setAudioEncodingBitRate(128_000)
            new.setOutputFile(to.path)
            new.prepare()
            new.start()
        } catch (e: RuntimeException) {
            new.release()
            // Another app can hold the microphone.
            throw IOException("Can't record", e)
        } catch (e: IOException) {
            new.release()
            throw e
        }
        recorder = new
        file = to
    }

    /** What was recorded, or null when it was too short to be anything. */
    fun stop(): File? {
        val old = recorder ?: return null
        val made = file
        recorder = null
        file = null
        return try {
            old.stop()
            made
        } catch (e: RuntimeException) {
            Log.i("Recorder", "Nothing was recorded", e)
            made?.delete()
            null
        } finally {
            old.release()
        }
    }
}
