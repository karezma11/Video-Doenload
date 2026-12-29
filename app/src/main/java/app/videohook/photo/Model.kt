package app.videohook.photo

import android.content.Context
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.LiteRtException
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/**
 * A model that runs on the processor and gives rows of numbers for one row of them. Everything stays on the phone.
 * The library's older interface would only ever use one of the processor's cores.
 */
internal class Model private constructor(load: (CompiledModel.Options) -> CompiledModel) : Minds.OpenMind {
    private val model = trying { load(CompiledModel.Options(Accelerator.CPU).apply { cpuOptions = CompiledModel.CpuOptions(numThreads = THREADS) }) }
    private val inputs = trying { model.createInputBuffers() }
    private val outputs = trying { model.createOutputBuffers() }

    @Throws(IOException::class)
    constructor(context: Context, asset: String) : this({ CompiledModel.create(context.assets, asset, it) })

    @Throws(IOException::class)
    constructor(file: File) : this({ CompiledModel.create(file.path, it) })

    @Throws(IOException::class)
    override fun invoke(numbers: FloatArray): List<FloatArray> = trying {
        inputs[0].writeFloat(numbers)
        model.run(inputs, outputs)
        outputs.map { it.readFloat() }
    }

    override fun close() {
        inputs.forEach { it.close() }
        outputs.forEach { it.close() }
        model.close()
    }

    companion object {
        /** Phones mostly have some fast cores and some slow ones, and waiting for the slow ones doesn't help. */
        private val THREADS = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)

        /** The model called [part] in [file], which has several. */
        @Throws(IOException::class)
        fun partOf(file: File, part: String, cache: File): Model {
            // The library only reads files. It has this one open for as long as it needs it, so its name can go at once.
            val alone = File.createTempFile("model", null, cache)
            try {
                ZipFile(file).use { zip ->
                    zip.getInputStream(zip.getEntry(part) ?: throw IOException("There is no $part")).use { from -> alone.outputStream().use(from::copyTo) }
                }
                return Model(alone)
            } finally {
                alone.delete()
            }
        }

        private fun <T> trying(work: () -> T): T = try {
            work()
        } catch (e: LiteRtException) {
            throw IOException(e)
        } catch (e: LinkageError) {
            // The library doesn't run on this phone.
            throw IOException(e)
        }
    }
}
