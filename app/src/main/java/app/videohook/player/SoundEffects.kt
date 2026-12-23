package app.videohook.player

import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.util.Log
import app.videohook.data.Sound

/** Applies a [Sound] to everything that plays in the audio [session]. */
class SoundEffects(private val session: Int) {
    private var equalizer: Equalizer? = null
    private var bass: BassBoost? = null

    fun apply(sound: Sound) {
        if (!sound.on) {
            release()
            return
        }
        attempt {
            val equalizer = equalizer ?: Equalizer(0, session).also { equalizer = it }
            val (lowest, highest) = equalizer.bandLevelRange
            for (band in 0 until equalizer.numberOfBands) {
                val level = sound.at(equalizer.getCenterFreq(band.toShort()) / 1000) * 100
                equalizer.setBandLevel(band.toShort(), level.toInt().coerceIn(lowest.toInt(), highest.toInt()).toShort())
            }
            equalizer.enabled = true
        }
        attempt {
            val bass = bass ?: BassBoost(0, session).also { bass = it }
            if (bass.strengthSupported) bass.setStrength((sound.bass * 10).toShort())
            bass.enabled = sound.bass > 0
        }
    }

    fun release() {
        listOfNotNull<AudioEffect>(equalizer, bass).forEach { attempt { it.release() } }
        equalizer = null
        bass = null
    }

    /** Phones without these effects, or with their own idea of them, throw all kinds of things. */
    private fun attempt(action: () -> Unit) {
        try {
            action()
        } catch (e: RuntimeException) {
            Log.w("SoundEffects", "This phone doesn't have the effect", e)
        }
    }
}
