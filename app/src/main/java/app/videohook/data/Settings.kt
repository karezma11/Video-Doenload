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
        ),
    )
    val choices: StateFlow<Choices> = _choices.asStateFlow()

    fun change(choices: Choices) {
        _choices.value = choices
        prefs.edit {
            putString(FORMAT, choices.format.name)
            putBoolean(WIFI_ONLY, choices.wifiOnly)
            putString(PLACE, choices.place.name)
            putString(THEME, choices.theme.name)
            putString(LANGUAGE, choices.language.name)
        }
    }

    companion object {
        private const val FORMAT = "format"
        private const val WIFI_ONLY = "wifi_only"
        private const val PLACE = "place"
        private const val THEME = "theme"
        private const val LANGUAGE = "language"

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
