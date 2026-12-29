package app.videohook.data

import android.content.Context
import android.content.res.Configuration
import androidx.core.content.edit
import app.videohook.engine.Format
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where finished files go. */
enum class Place { DOWNLOADS, MEDIA }

enum class ThemeChoice { AUTO, LIGHT, DARK }

enum class LanguageChoice(val tag: String?) { AUTO(null), ARABIC("ar"), ENGLISH("en") }

data class Choices(
    val format: Format = Format.VIDEO_BEST,
    val wifiOnly: Boolean = false,
    val place: Place = Place.DOWNLOADS,
    val theme: ThemeChoice = ThemeChoice.AUTO,
    val language: LanguageChoice = LanguageChoice.AUTO,
    /** How many downloads run together. */
    val atOnce: Int = 2,
    /** Goes on with similar songs after the last one. */
    val endless: Boolean = true,
    /** Jumps over the ads inside videos. */
    val skipAds: Boolean = true,
    /** Leaving the app keeps a video on the screen, in a small window. */
    val floating: Boolean = true,
    /** For how many seconds the end of a song and the beginning of the next sound together. */
    val crossfade: Int = 0,
    /** Plays quiet and loud songs equally loud. */
    val evenLoudness: Boolean = false,
    /** Jumps over the silent parts of songs and recordings. */
    val skipSilence: Boolean = false,
    /** Shows the words that are sung right now under the buttons of the player. */
    val lyricsLine: Boolean = false,
    /** How large subtitles are, next to their usual size. */
    val captionSize: Float = 1f,
)

/** What the person chose on the settings page. */
class Settings(context: Context) {
    private val prefs = prefs(context)
    private val _choices = MutableStateFlow(
        Choices(
            format = Format.parse(prefs.getString(FORMAT, null)),
            wifiOnly = prefs.getBoolean(WIFI_ONLY, false),
            place = choice(prefs.getString(PLACE, null), Place.DOWNLOADS),
            theme = choice(prefs.getString(THEME, null), ThemeChoice.AUTO),
            language = choice(prefs.getString(LANGUAGE, null), LanguageChoice.AUTO),
            atOnce = prefs.getInt(AT_ONCE, 2),
            endless = prefs.getBoolean(ENDLESS, true),
            skipAds = prefs.getBoolean(SKIP_ADS, true),
            floating = prefs.getBoolean(FLOATING, true),
            crossfade = prefs.getInt(CROSSFADE, 0),
            evenLoudness = prefs.getBoolean(EVEN_LOUDNESS, false),
            skipSilence = prefs.getBoolean(SKIP_SILENCE, false),
            lyricsLine = prefs.getBoolean(LYRICS_LINE, false),
            captionSize = prefs.getFloat(CAPTION_SIZE, 1f),
        ),
    )
    val choices: StateFlow<Choices> = _choices.asStateFlow()

    private val _sound = MutableStateFlow(Sound.restore(prefs.getString(SOUND, null)))
    val sound: StateFlow<Sound> = _sound.asStateFlow()

    /** People listen to messages faster than to songs, and want that the next time too. */
    var recordingSpeed: Float
        get() = prefs.getFloat(RECORDING_SPEED, 1f)
        set(value) = prefs.edit { putFloat(RECORDING_SPEED, value) }

    /** How large edited videos were saved the last time. */
    var movieQuality: String?
        get() = prefs.getString(MOVIE_QUALITY, null)
        set(value) = prefs.edit { putString(MOVIE_QUALITY, value) }

    fun change(sound: Sound) {
        _sound.value = sound
        prefs.edit { putString(SOUND, sound.save()) }
    }

    fun change(choices: Choices) {
        _choices.value = choices
        prefs.edit {
            putString(FORMAT, choices.format.name)
            putBoolean(WIFI_ONLY, choices.wifiOnly)
            putString(PLACE, choices.place.name)
            putString(THEME, choices.theme.name)
            putString(LANGUAGE, choices.language.name)
            putInt(AT_ONCE, choices.atOnce)
            putBoolean(ENDLESS, choices.endless)
            putBoolean(SKIP_ADS, choices.skipAds)
            putBoolean(FLOATING, choices.floating)
            putInt(CROSSFADE, choices.crossfade)
            putBoolean(EVEN_LOUDNESS, choices.evenLoudness)
            putBoolean(SKIP_SILENCE, choices.skipSilence)
            putBoolean(LYRICS_LINE, choices.lyricsLine)
            putFloat(CAPTION_SIZE, choices.captionSize)
        }
    }

    companion object {
        private const val FORMAT = "format"
        private const val WIFI_ONLY = "wifi_only"
        private const val PLACE = "place"
        private const val THEME = "theme"
        private const val LANGUAGE = "language"
        private const val AT_ONCE = "at_once"
        private const val ENDLESS = "endless"
        private const val SKIP_ADS = "skip_ads"
        private const val FLOATING = "floating"
        private const val CROSSFADE = "crossfade"
        private const val EVEN_LOUDNESS = "even_loudness"
        private const val SKIP_SILENCE = "skip_silence"
        private const val LYRICS_LINE = "lyrics_line"
        private const val CAPTION_SIZE = "caption_size"
        private const val RECORDING_SPEED = "recording_speed"
        private const val MOVIE_QUALITY = "movie_quality"
        private const val SOUND = "sound"

        private fun prefs(context: Context) = context.getSharedPreferences("choices", Context.MODE_PRIVATE)

        private inline fun <reified T : Enum<T>> choice(name: String?, default: T): T =
            enumValues<T>().firstOrNull { it.name == name } ?: default

        /**
         * [base] in the chosen language and theme, for everything with texts or colors.
         * Read straight from the file, since this runs before anything else exists.
         */
        fun applied(base: Context): Context {
            val prefs = prefs(base)
            val language = choice(prefs.getString(LANGUAGE, null), LanguageChoice.AUTO)
            val theme = choice(prefs.getString(THEME, null), ThemeChoice.AUTO)
            if (language == LanguageChoice.AUTO && theme == ThemeChoice.AUTO) return base
            // Holds only the differences, so that turning the phone still works.
            val changes = Configuration()
            changes.fontScale = 0f
            language.tag?.let { changes.setLocale(Locale.forLanguageTag(it)) }
            if (theme != ThemeChoice.AUTO) {
                changes.uiMode = if (theme == ThemeChoice.DARK) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
            return base.createConfigurationContext(changes)
        }
    }
}
