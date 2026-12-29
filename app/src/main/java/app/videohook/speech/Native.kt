package app.videohook.speech

/** What is done in C++: writing down speech with whisper.cpp, and cleaning sound with RNNoise. It is in src/main/cpp. */
internal object Native {
    init {
        System.loadLibrary("videohook")
    }

    /** Looks in [folder], where the app's libraries are, for the code that suits this processor best. */
    external fun prepare(folder: String)

    /** Writes the model [from] to the file [to] with smaller numbers, so that it takes less than half the space. */
    external fun shrink(from: String, to: String): Boolean

    /** Reads a model, which takes as much memory as its file is large. 0 when that is not possible. */
    external fun open(model: String): Long

    external fun close(listener: Long)

    /** Makes a [listen] that is going on in another thread return. */
    external fun stop(listener: Long)

    /**
     * What is said in the first [count] numbers of [sound], 16000 of which are a second, no more than 30 seconds. One line for
     * each word in UTF-8: when it begins and ends in hundredths of a second, how sure the model is, and the word, with tabs
     * between them. Null when it was stopped or failed.
     */
    external fun listen(listener: Long, sound: FloatArray, count: Int, language: String, threads: Int): ByteArray?

    /** Something that removes noise from one channel of sound, with the weights in assets/noise/little.bin. 0 when they are no good. */
    external fun openCleaner(weights: ByteArray): Long

    external fun closeCleaner(cleaner: Long)

    /**
     * Leaves only the voices in [sound], which goes on where the last one ended: [CLEANED] numbers, 48000 of which are a
     * second, as large as those of 16-bit sound. What comes back is 20 ms later than what went in. Returns how likely someone speaks, from 0 to 1.
     */
    external fun clean(cleaner: Long, sound: FloatArray): Float

    const val CLEANED = 480
}
