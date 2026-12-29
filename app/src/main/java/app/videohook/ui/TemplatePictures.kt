package app.videohook.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.util.LruCache
import android.widget.ImageView
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import app.videohook.edit.Clip
import app.videohook.edit.Project
import app.videohook.edit.Stills
import app.videohook.edit.Template
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The pictures of templates that come with the app. They were drawn by the same code that draws videos. */
private object TemplatePictures {
    private val stills = LruCache<Template, ImageBitmap>(48)

    private fun name(template: Template, end: String) = "templates/${template.name.lowercase()}$end.webp"

    fun cached(template: Template): ImageBitmap? = stills.get(template)

    suspend fun still(context: Context, template: Template): ImageBitmap? = withContext(Dispatchers.IO) {
        try {
            context.assets.open(name(template, "_still")).use(BitmapFactory::decodeStream)?.asImageBitmap()?.also { stills.put(template, it) }
        } catch (e: IOException) {
            Log.w("TemplatePictures", "No picture of $template", e)
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    suspend fun moving(context: Context, template: Template): AnimatedImageDrawable? = withContext(Dispatchers.IO) {
        try {
            ImageDecoder.decodeDrawable(ImageDecoder.createSource(context.assets, name(template, ""))) as? AnimatedImageDrawable
        } catch (e: IOException) {
            Log.w("TemplatePictures", "$template stands still", e)
            null
        }
    }

    /** People who turn off movement in Android's settings don't want it here either. */
    fun mayMove(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0
}

/** Shows how a template looks, and with [moving] also how it moves. */
@Composable
fun TemplatePicture(template: Template, modifier: Modifier = Modifier, moving: Boolean = true) {
    val context = LocalContext.current
    val still by produceState(TemplatePictures.cached(template), template) { if (value == null) value = TemplatePictures.still(context, template) }
    Box(modifier.background(MaterialTheme.colorScheme.secondaryContainer)) {
        still?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (moving && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val film by produceState<AnimatedImageDrawable?>(null, template) { if (TemplatePictures.mayMove(context)) value = TemplatePictures.moving(context, template) }
            film?.let { drawable ->
                AndroidView(
                    factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.CENTER_CROP } }, modifier = Modifier.fillMaxSize(),
                    onRelease = { (it.drawable as? AnimatedImageDrawable)?.stop() },
                ) { view ->
                    if (view.drawable !== drawable) {
                        view.setImageDrawable(drawable)
                        drawable.start()
                    }
                }
            }
        }
    }
}

/** A clip as it is in its file. */
@Composable
fun ClipPicture(clip: Clip, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val picture by produceState(Stills.cached(clip)?.asImageBitmap(), clip.address, clip.fromMs / 500, clip.dress) { value = Stills.of(context, clip)?.asImageBitmap() }
    Box(modifier.background(MaterialTheme.colorScheme.secondaryContainer)) {
        picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** About what [project] looks like, with the picture of [clip]. */
@Composable
fun ProjectPicture(project: Project, clip: Clip?, modifier: Modifier = Modifier, words: Boolean = true) {
    val context = LocalContext.current
    val picture by produceState<ImageBitmap?>(null, project.shape, project.look, project.strength, project.frame, project.sparks, project.words, project.songPhoto, clip?.address, clip?.fromMs, clip?.dress) {
        value = Stills.sketch(context, project, clip?.let { Stills.of(context, it) }, words = words).asImageBitmap()
    }
    Box(modifier.background(MaterialTheme.colorScheme.secondaryContainer)) {
        picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}
