package app.videohook.photo

import android.content.Context
import android.util.Log
import app.videohook.edit.PersonFinder
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A model takes one row of numbers and gives others. */
internal typealias Mind = (FloatArray) -> List<FloatArray>

/** Everything that looks at photos and understands something of them. One at a time, since each needs a lot of memory. */
class Minds internal constructor(private val open: (Piece?, String?) -> OpenMind) {
    /** What finds people comes with the app, so there is no [Piece] for it. */
    constructor(context: Context, kit: Kit) : this({ piece, part ->
        if (piece == null) Model(context, PersonFinder.MODEL) else if (part == null) Model(kit.file(piece)) else Model.partOf(kit.file(piece), part, context.cacheDir)
    })

    /** Only finds people. */
    constructor(context: Context) : this({ _, _ -> Model(context, PersonFinder.MODEL) })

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
            } catch (e: OutOfMemoryError) {
                throw Lost(e)
            }
        }
    }

    internal suspend fun <T> with(piece: Piece, part: String? = null, work: suspend (Mind) -> T): T = think { open(piece, part).use { work(it) } }

    internal suspend fun <T> withPeople(work: suspend (Mind) -> T): T = think { open(null, null).use { work(it) } }

    internal suspend fun <T> withFace(work: suspend (detector: Mind, landmarks: Mind) -> T): T = think {
        open(Piece.FACE, "face_detector.tflite").use { detector -> open(Piece.FACE, "face_landmarks_detector.tflite").use { landmarks -> work(detector, landmarks) } }
    }
}
