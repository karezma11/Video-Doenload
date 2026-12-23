package app.videohook

import android.util.Log
import app.videohook.engine.Failure
import app.videohook.engine.Links
import app.videohook.engine.Listing
import app.videohook.engine.MediaInfo
import com.yausername.youtubedl_android.YoutubeDLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What came of the text in the field. */
sealed interface Find {
    data object Nothing : Find
    data object Looking : Find

    data class Found(val info: MediaInfo) : Find
    data class Results(val list: List<MediaInfo>) : Find
    data class Listed(val listing: Listing) : Find
    data class Failed(val failure: Failure, val detail: String? = null) : Find
}

/** Looks at links and searches for words, always only for the latest text. */
class Finder(
    private val scope: CoroutineScope,
    private val look: suspend (url: String) -> MediaInfo,
    private val search: suspend (words: String) -> List<MediaInfo>,
    private val list: suspend (url: String) -> Listing,
) {
    private val _text = MutableStateFlow("")
    val text: StateFlow<String> = _text.asStateFlow()

    private val _find = MutableStateFlow<Find>(Find.Nothing)
    val find: StateFlow<Find> = _find.asStateFlow()

    private var job: Job? = null

    // The search or playlist to go back to from one of its videos.
    private var results: Find? = null

    /** A link is looked at by itself once typing pauses. Words wait for [go]. */
    fun type(text: String) {
        val before = Links.firstUrl(_text.value)
        _text.value = text
        val url = Links.firstUrl(text)
        if (url != null && url == before) return
        job?.cancel()
        results = null
        _find.value = Find.Nothing
        if (url != null) {
            job = scope.launch {
                delay(TYPING_MS)
                run { find(url) }
            }
        }
    }

    fun go() {
        val text = _text.value.trim()
        if (text.isEmpty()) return
        val url = Links.firstUrl(text)
        start { if (url != null) find(url) else Find.Results(search(text)).also { results = it } }
    }

    /** The link to a video in a playlist is about the video. Only the link to the playlist itself is about all of it. */
    private suspend fun find(url: String): Find {
        val playlist = Links.playlist(url)
        return if (playlist != null && Links.videoId(url) == null) Find.Listed(list(playlist)).also { results = it } else Find.Found(look(url))
    }

    /** Shows the whole playlist at [url]. */
    fun openPlaylist(url: String) = start { Find.Listed(list(url)).also { results = it } }

    /** Shows one of the results with its qualities. */
    fun open(result: MediaInfo) = start { Find.Found(look(result.url)) }

    /** Returns to the results, or empties the field. False when there was nothing to leave. */
    fun back(): Boolean {
        if (_find.value == Find.Nothing && _text.value.isEmpty()) return false
        val list = results
        if (list == null || _find.value == list) {
            type("")
        } else {
            job?.cancel()
            _find.value = list
        }
        return true
    }

    private fun start(action: suspend () -> Find) {
        job?.cancel()
        job = scope.launch { run(action) }
    }

    private suspend fun run(action: suspend () -> Find) {
        _find.value = Find.Looking
        _find.value = try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: YoutubeDLException) {
            Find.Failed(Failure.of(e.message), Failure.detail(e.message))
        } catch (e: Exception) {
            Log.w("Finder", "Could not look", e)
            Find.Failed(Failure.UNKNOWN, e.message)
        }
    }

    private companion object {
        const val TYPING_MS = 500L
    }
}
