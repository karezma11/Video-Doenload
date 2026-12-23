package app.videohook.ui

import android.content.Context
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.videohook.R
import app.videohook.data.plain
import app.videohook.edit.Kind
import app.videohook.edit.Template

/** What can be chosen above the templates: one of the kinds, or one of these. */
internal object Group {
    const val ALL = "all"
    const val FAVORITES = "favorites"

    /** What the person made and kept. */
    const val OWN = "own"

    fun templates(group: String, favorites: List<String>): List<Template> = when (group) {
        FAVORITES -> favorites.mapNotNull(Template::named)
        else -> Template.entries.filter { group == ALL || it.kind.name == group }
    }
}

/** The row of choices above the templates. */
@Composable
internal fun RowScope.Groups(chosen: String, favorites: Boolean, own: Boolean, onGroup: (String) -> Unit) {
    Choice(stringResource(R.string.editor_all), chosen == Group.ALL) { onGroup(Group.ALL) }
    if (favorites) Choice(stringResource(R.string.favorites), chosen == Group.FAVORITES) { onGroup(Group.FAVORITES) }
    if (own) Choice(stringResource(R.string.editor_styles), chosen == Group.OWN) { onGroup(Group.OWN) }
    Kind.entries.forEach { Choice(stringResource(it.title), chosen == it.name) { onGroup(it.name) } }
}

/** Finds templates by words. What they are called is made ready once, and not again with every letter that someone types. */
internal class TemplateSearch(context: Context) {
    private class Known(val template: Template, val title: String, val all: String)

    private val known = Kind.entries.associateWith { plain(context.getString(it.title)) }.let { kinds ->
        Template.entries.map { template ->
            val title = plain(context.getString(template.title))
            Known(template, title, "$title ${plain(context.getString(template.about))} ${kinds[template.kind]}")
        }
    }

    /** The templates that have all of [words], however they are spelled, in their title, what they are about, or their kind. Those with the words in the title come first. */
    fun find(words: String): List<Template> {
        val wanted = plain(words).split(' ', '\n').filter(String::isNotBlank)
        val (named, others) = known.filter { one -> wanted.all { it in one.all } }.partition { one -> wanted.all { it in one.title } }
        return (named + others).map { it.template }
    }
}
