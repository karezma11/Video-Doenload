package app.videohook.edit

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.opengl.GLES20
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.GlTextureInfo
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.DefaultGlObjectsProvider
import androidx.media3.effect.GlShaderProgram
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

/**
 * Draws templates picture by picture, without a video encoder, for the moving pictures that the app shows
 * of them. `samples/previews.json` says which: `[{"template":"TRIP","scenes":["sea","road"],"clips":4,"stills":false}]`.
 *
 * Each scene is a folder of pictures `samples/<scene>/<number>.jpg`, [SCENE_FRAMES] a second. The result is
 * `samples/<template>.strip.jpg`: [FRAMES] pictures below each other, each [WIDTH] by the height of the template's shape.
 */
@OptIn(UnstableApi::class)
class PreviewsActivity : Activity() {
    private val folder by lazy { File(filesDir, "samples") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val wanted = JSONArray(File(folder, "previews.json").readText())
        val next = AtomicInteger()
        // Each one draws with a context of its own.
        val workers = List(WORKERS) {
            thread {
                val display = GlUtil.getDefaultEglDisplay()
                GlUtil.createFocusedPlaceholderEglSurface(GlUtil.createEglContext(display), display)
                while (true) {
                    val entry = wanted.optJSONObject(next.getAndIncrement()) ?: break
                    try {
                        draw(entry)
                    } catch (e: Exception) {
                        Log.e(TAG, "$entry failed", e)
                    }
                }
            }
        }
        thread {
            workers.forEach(Thread::join)
            Log.i(TAG, "done")
            runOnUiThread(::finish)
        }
    }

    private fun draw(entry: JSONObject) {
        val from = System.currentTimeMillis()
        val template = checkNotNull(Template.named(entry.getString("template")))
        val scenes = entry.getJSONArray("scenes").let { list -> List(list.length(), list::getString) }
        val stills = entry.optBoolean("stills")
        val clips = List(entry.getInt("clips")) { i ->
            val scene = scenes[i % scenes.size]
            if (stills) Clip.photo(File(folder, "$scene/${STILL}.jpg").toURI().toString()) else Clip.video("scene:$scene", SCENE_MS).copy(fromMs = i / scenes.size * 700L)
        }
        // A song with 120 beats a minute, for the templates that follow one.
        val song = Song("none:", "", 60_000, beats = List(100) { it * 500L })
        val project = template.on(Project("preview", clips = clips, song = song), ::getString).let { made ->
            entry.optString("text").ifEmpty { null }?.let { text -> made.copy(words = made.words.map { it.copy(text = text) }) } ?: made
        }
        val width = WIDTH
        val height = (WIDTH / project.shape.ratio / 2).toInt() * 2
        val cards = kotlinx.coroutines.runBlocking { Projector(this@PreviewsActivity).cards(project, WIDTH * 2f / project.shape.width) }
        val stage = Stage(project, project.starts.map { it * 1000 }.toLongArray(), cards, width, height, smooth = true)
        val program = stage.toGlShaderProgram(this, false)
        var drawn: GlTextureInfo? = null
        program.setInputListener(object : GlShaderProgram.InputListener {})
        program.setOutputListener(object : GlShaderProgram.OutputListener {
            override fun onOutputFrameAvailable(outputTexture: GlTextureInfo, presentationTimeUs: Long) {
                drawn = outputTexture
            }
        })
        program.setErrorListener(Runnable::run) { throw it }
        val pixels = ByteBuffer.allocateDirect(width * height * 4)
        // All of them below each other in one picture, which is much faster to fetch than what it is made of.
        val strip = Bitmap.createBitmap(width, height * FRAMES, Bitmap.Config.ARGB_8888)
        val all = ByteBuffer.allocateDirect(width * height * 4 * FRAMES)
        run {
            // Drawn more often than kept, so that the end of each clip is there for the change to the next one.
            val steps = maxOf(FRAMES, (project.lengthMs / 80).toInt())
            var kept = 0
            for (step in 0 until steps) {
                val ms = project.lengthMs * step / steps
                val keep = step * FRAMES / steps >= kept
                val index = project.clipAt(ms)
                if (!keep && project.starts[index + 1] - ms > 200) continue
                val input = texture(project.clips[index], ms - project.starts[index])
                program.queueInputFrame(DefaultGlObjectsProvider(), input, ms * 1000)
                val output = checkNotNull(drawn)
                if (keep) {
                    kept++
                    GlUtil.focusFramebufferUsingCurrentContext(output.fboId, width, height)
                    pixels.clear()
                    GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
                    pixels.rewind()
                    all.put(pixels)
                }
                program.releaseOutputFrame(output)
                GlUtil.deleteTexture(input.texId)
            }
        }
        program.release()
        all.rewind()
        strip.copyPixelsFromBuffer(all)
        FileOutputStream(File(folder, "$template.strip.jpg")).use { strip.compress(Bitmap.CompressFormat.JPEG, 94, it) }
        strip.recycle()
        Log.i(TAG, "$template: ${project.clips.size} clips, ${project.lengthMs} ms, $width x $height, made in ${System.currentTimeMillis() - from} ms")
    }

    private fun texture(clip: Clip, shownMs: Long): GlTextureInfo {
        val file = if (clip.photo) File(java.net.URI(clip.address)) else File(folder, "${clip.address.substringAfter(':')}/${(clip.moment(shownMs) * SCENE_FRAMES / 1000).toInt().coerceIn(0, SCENE_MS.toInt() * SCENE_FRAMES / 1000 - 1)}.jpg")
        val picture = BitmapFactory.decodeFile(file.path)
        // Textures of videos begin at the bottom.
        val turned = Bitmap.createBitmap(picture, 0, 0, picture.width, picture.height, Matrix().apply { setScale(1f, -1f) }, false)
        val id = GlUtil.createTexture(turned)
        return GlTextureInfo(id, -1, -1, picture.width, picture.height)
    }

    /** Which moment of the file is shown [ms] after the clip began. */
    private fun Clip.moment(ms: Long): Float {
        var left = ms.toFloat()
        var at = fromMs.toFloat()
        val each = takeMs / pace.speeds.size.toFloat()
        for (part in pace.speeds) {
            val shown = each / (part * speed)
            if (left <= shown) return at + left * part * speed
            left -= shown
            at += each
        }
        return at
    }

    private companion object {
        const val TAG = "Previews"
        const val WORKERS = 3
        const val WIDTH = 240
        const val FRAMES = 32
        const val SCENE_FRAMES = 12
        const val SCENE_MS = 4_000L
        const val STILL = 14
    }
}
