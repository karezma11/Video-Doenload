package app.videohook.edit

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.util.Log
import app.videohook.EditorActivity
import app.videohook.engine.Cutter
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Writes the project in each of the files `samples/<name>.json` of the app's own folder to
 * `samples/<name>.mp4`. `adb shell am start -n app.videohook/.edit.SamplesActivity --es names a,b`
 *
 * A project that names a template is put into it first. With `--es edit <address>,<address>`, and maybe
 * `--es template <name>`, those files are opened in the editor instead, as if they had just been chosen.
 */
class SamplesActivity : Activity() {
    private val scope = MainScope()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent.getStringExtra("edit")?.let { files ->
            startActivity(EditorActivity.begin(this, files.split(',').map(Uri::parse), intent.getStringExtra("template")))
            return finish()
        }
        val folder = File(filesDir, "samples")
        val part = intent.getStringExtra("part")?.toFloat() ?: 0.5f
        val projector = Projector(this)
        scope.launch {
            intent.getStringExtra("names").orEmpty().split(',').forEach { name ->
                try {
                    val from = System.currentTimeMillis()
                    val project = checkNotNull(Project.fromJson(JSONObject(File(folder, "$name.json").readText())))
                        .let { sample -> Template.named(sample.template)?.on(sample, ::getString) ?: sample }
                    val cards = withContext(Dispatchers.Default) { projector.cards(project, part) }
                    val film = projector.film(project, part, smooth = false, cards)
                    Cutter(this@SamplesActivity).write(film.composition, File(folder, "$name.mp4")) {}
                    Log.i(TAG, "$name: ${project.lengthMs} ms, made in ${System.currentTimeMillis() - from} ms")
                } catch (e: Exception) {
                    Log.e(TAG, "$name failed", e)
                }
            }
            Log.i(TAG, "done")
            finish()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "Samples"
    }
}
