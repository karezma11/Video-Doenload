package app.videohook.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import app.videohook.data.JsonFile
import app.videohook.data.mapObjects
import app.videohook.data.text
import app.videohook.data.toJsonArray
import app.videohook.edit.Photos
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Colors out of a file of another program. */
data class Table(val id: String, val name: String)

/** The photos that someone works on, and the recipes and tables they kept. */
class Shots(private val folder: File, private val scope: CoroutineScope) {
    private val file = JsonFile(File(folder, "shots.json"), scope)
    private val recipeFile = JsonFile(File(folder, "recipes.json"), scope)
    private val tableFolder = File(folder, "tables")

    private val _all = MutableStateFlow(file.read { JSONObject(it).optJSONArray("shots").mapObjects(Shot::fromJson) }.orEmpty())

    /** The latest one first. */
    val all: StateFlow<List<Shot>> = _all.asStateFlow()

    private val _recipes = MutableStateFlow(recipeFile.read { JSONObject(it).optJSONArray("recipes").mapObjects(Recipe::fromJson) }.orEmpty())
    val recipes: StateFlow<List<Recipe>> = _recipes.asStateFlow()

    private val _tables = MutableStateFlow(
        recipeFile.read { json -> JSONObject(json).optJSONArray("tables").mapObjects { Table(it.text("id") ?: return@mapObjects null, it.optString("name")) } }.orEmpty().filter { File(tableFolder, it.id).exists() },
    )
    val tables: StateFlow<List<Table>> = _tables.asStateFlow()
    private val read = HashMap<String, Cube?>()

    operator fun get(id: String): Shot? = _all.value.find { it.id == id }

    /** Where the photo and everything that was made for it are. */
    fun folderOf(id: String) = File(folder, "shots/$id")

    /** What it looks like, small and as it was left. */
    fun thumb(id: String) = File(folderOf(id), "thumb.jpg")

    /** Begins to work on the photo at [address]. All of it is copied, so that it can still be edited when it is gone. */
    @Throws(IOException::class)
    suspend fun begin(context: Context, address: Uri): Shot = withContext(Dispatchers.IO) {
        val id = newId()
        val folder = folderOf(id).apply { mkdirs() }
        val base = File(folder, ORIGINAL)
        try {
            (context.contentResolver.openInputStream(address) ?: throw IOException("Can't open $address")).use { input -> base.outputStream().use { input.copyTo(it) } }
            val (width, height) = Photos.size(base) ?: throw IOException("$address is not a photo")
            Shot(id, base.name, width, height)
        } catch (e: Exception) {
            folder.deleteRecursively()
            // Other apps can answer with anything.
            throw e as? IOException ?: IOException(e)
        }
    }

    /** The photo of [shot] as large as it was, or with no side longer than [longest], and never with more points than a phone can keep. */
    @Throws(IOException::class)
    fun base(shot: Shot, longest: Int = Int.MAX_VALUE, points: Float = MOST_POINTS): Bitmap {
        val most = sqrt(points / (shot.width.toFloat() * shot.height)).coerceAtMost(1f) * maxOf(shot.width, shot.height)
        return Photos.upright(File(folderOf(shot.id), shot.base), minOf(longest.toFloat(), most)) ?: throw IOException("The photo of ${shot.id} is gone")
    }

    fun save(shot: Shot, picture: Bitmap? = null) {
        val saved = shot.copy(changedAt = System.currentTimeMillis())
        _all.update { all -> listOf(saved) + all.filter { it.id != shot.id } }
        write()
        if (picture != null) scope.launch(Dispatchers.IO) { keepThumb(shot.id, picture) }
    }

    /** Keeps a small [picture] of what became of a photo. It comes later than the photo, which may be gone by then. */
    fun keepThumb(id: String, picture: Bitmap) {
        if (get(id) == null) return
        try {
            val small = Photos.shrunk(picture, THUMB)
            thumb(id).outputStream().use { small.compress(if (small.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 88, it) }
            // Whoever shows it finds out that it changed.
            _all.update { all -> all.map { if (it.id == id) it.copy(changedAt = System.currentTimeMillis()) else it } }
        } catch (e: IOException) {
            Log.w("Shots", "No small picture of $id", e)
        }
    }

    fun remove(id: String) {
        _all.update { all -> all.filter { it.id != id } }
        write()
        scope.launch(Dispatchers.IO) { folderOf(id).deleteRecursively() }
    }

    /** Deletes the files of [shot] that it doesn't need any longer. The photo itself stays. */
    fun tidy(shot: Shot) = scope.launch(Dispatchers.IO) {
        val json = shot.toJson().toString()
        folderOf(shot.id).listFiles()?.forEach { if (it.name != ORIGINAL && it.name != "thumb.jpg" && !json.contains(it.name)) it.delete() }
    }

    fun keep(name: String, shot: Shot) {
        _recipes.update { listOf(Recipe(newId(), name, shot.adjust, shot.worn)) + it }
        writeRecipes()
    }

    fun forget(recipe: Recipe) {
        _recipes.update { it - recipe }
        writeRecipes()
    }

    /** Reads the colors in the file at [address] and keeps them. */
    @Throws(IOException::class)
    suspend fun bring(context: Context, address: Uri, name: String): Table = withContext(Dispatchers.IO) {
        val cube = try {
            (context.contentResolver.openInputStream(address) ?: throw IOException("Can't open $address")).bufferedReader().use { Cube.read(it.lineSequence()) }
        } catch (e: RuntimeException) {
            // Other apps can answer with anything.
            throw IOException(e)
        }
        val table = Table(newId(), name)
        tableFolder.mkdirs()
        File(tableFolder, table.id).outputStream().buffered().writer().use { output ->
            output.write("LUT_3D_SIZE ${cube.size}\n")
            for (i in cube.values.indices step 3) output.write("${cube.values[i]} ${cube.values[i + 1]} ${cube.values[i + 2]}\n")
        }
        synchronized(read) { read[table.id] = cube }
        _tables.update { listOf(table) + it }
        writeRecipes()
        table
    }

    fun forget(table: Table) {
        _tables.update { it - table }
        writeRecipes()
        scope.launch(Dispatchers.IO) { File(tableFolder, table.id).delete() }
    }

    fun table(id: String): Cube? = synchronized(read) {
        read.getOrPut(id) {
            try {
                File(tableFolder, id).bufferedReader().use { Cube.read(it.lineSequence()) }
            } catch (e: IOException) {
                Log.w("Shots", "The colors of $id are gone", e)
                null
            }
        }
    }

    private fun write() = file.write { JSONObject().put("shots", _all.value.toJsonArray(Shot::toJson)).toString() }

    private fun writeRecipes() = recipeFile.write {
        JSONObject().put("recipes", _recipes.value.toJsonArray(Recipe::toJson)).put("tables", _tables.value.toJsonArray { JSONObject().put("id", it.id).put("name", it.name) }).toString()
    }

    companion object {
        /** Photos with more than this are made a little smaller. Three copies of one have to fit into the memory. */
        const val MOST_POINTS = 24_000_000f
        private const val THUMB = 480
        internal const val ORIGINAL = "photo"

        fun newId(): String = UUID.randomUUID().toString()

        /** The picture in [file], which is known to be small. */
        fun open(file: File): Bitmap? = BitmapFactory.decodeFile(file.path)
    }
}
