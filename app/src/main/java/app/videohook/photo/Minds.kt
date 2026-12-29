package app.videohook.photo

import android.util.Log
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.tensorflow.lite.Interpreter

/** A model takes one row of numbers and gives others. */
internal typealias Mind = (FloatArray) -> List<FloatArray>

/** Everything that looks at photos and understands something of them. One at a time, since each needs a lot of memory. */
class Minds internal constructor(private val open: (Piece, String?) -> OpenMind) {
    constructor(kit: Kit) : this({ piece, part -> Model(kit.file(piece), part) })

    /** A [Mind] that has to be closed. */
    internal interface OpenMind : Mind, AutoCloseable

    private val turn = Mutex()

    /** Thrown when a model doesn't work on this phone. */
    class Lost(cause: Throwable) : Exception(cause)

    private suspend fun <T> think(work: suspend () -> T): T = turn.withLock {
        withContext(Dispatchers.Default) {
            try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                throw Lost(e)
            } catch (e: RuntimeException) {
                // The library can't make sense of the model.
                Log.w("Minds", "A model doesn't work", e)
                throw Lost(e)
            } catch (e: UnsatisfiedLinkError) {
                throw Lost(e)
            } catch (e: OutOfMemoryError) {
                throw Lost(e)
            }
        }
    }

    internal suspend fun <T> with(piece: Piece, part: String? = null, work: suspend (Mind) -> T): T = think { open(piece, part).use { work(it) } }

    internal suspend fun <T> withFace(work: suspend (detector: Mind, landmarks: Mind) -> T): T = think {
        open(Piece.FACE, "face_detector.tflite").use { detector -> open(Piece.FACE, "face_landmarks_detector.tflite").use { landmarks -> work(detector, landmarks) } }
    }

    /** [part] is its name when it is in a file together with others. */
    private class Model(file: File, part: String?) : OpenMind {
        private val options = Interpreter.Options().setNumThreads((Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)).setUseXNNPACK(true)
        private val interpreter = if (part == null) Interpreter(file, options) else Interpreter(unpacked(file, part), options)
        private val input = direct(interpreter.getInputTensor(0).numElements())
        private val outputs = List(interpreter.outputTensorCount) { direct(interpreter.getOutputTensor(it).numElements()) }

        override fun invoke(numbers: FloatArray): List<FloatArray> {
            input.clear()
            input.asFloatBuffer().put(numbers)
            outputs.forEach { it.clear() }
            interpreter.runForMultipleInputsOutputs(arrayOf(input), outputs.withIndex().associate { (at, output) -> at to output })
            return outputs.map { output -> FloatArray(output.capacity() / Float.SIZE_BYTES).also { output.rewind(); output.asFloatBuffer().get(it) } }
        }

        override fun close() = interpreter.close()

        private fun direct(count: Int) = ByteBuffer.allocateDirect(count * Float.SIZE_BYTES).order(ByteOrder.nativeOrder())

        private fun unpacked(file: File, part: String): ByteBuffer = ZipFile(file).use { zip ->
            val bytes = zip.getInputStream(zip.getEntry(part) ?: throw IOException("There is no $part")).use { it.readBytes() }
            ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).apply { rewind() }
        }
    }
}
