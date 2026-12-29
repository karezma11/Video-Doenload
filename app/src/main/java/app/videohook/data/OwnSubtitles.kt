package app.videohook.data

import app.videohook.engine.Captions
import app.videohook.engine.Cue
import app.videohook.player.Track
import java.io.File
import java.io.IOException
import org.json.JSONException
import org.json.JSONObject

/** The subtitles that somebody chose a file for. They stay with the video until something else is chosen. */
class OwnSubtitles(private val folder: File) {
    /** The [cues] come [delayMs] later than the file called [name] says. */
    data class Kept(val name: String, val cues: List<Cue>, val delayMs: Long = 0)

    private fun file(track: Track) = File(folder, "${Web.hash(track.key).take(24)}.json")

    fun of(track: Track): Kept? = read(track)?.let { Kept(it.optString("name"), Captions.read(it.optString("text")), it.optLong("delay")) }?.takeIf { it.cues.isNotEmpty() }

    /** Null when nothing can be read in [text]. Then nothing changes either. */
    fun keep(track: Track, name: String, text: String): Kept? {
        val kept = Kept(name, Captions.read(text)).takeIf { it.cues.isNotEmpty() } ?: return null
        write(track, JSONObject().put("name", name).put("text", text))
        return kept
    }

    fun delay(track: Track, ms: Long) {
        read(track)?.let { write(track, it.put("delay", ms)) }
    }

    fun forget(track: Track) {
        file(track).delete()
    }

    private fun read(track: Track): JSONObject? = try {
        file(track).takeIf { it.exists() }?.let { JSONObject(it.readText()) }
    } catch (_: IOException) {
        null
    } catch (_: JSONException) {
        null
    }

    private fun write(track: Track, json: JSONObject) {
        try {
            folder.mkdirs()
            file(track).writeText(json.toString())
        } catch (_: IOException) {
            // They are there until the app is closed.
        }
    }
}
