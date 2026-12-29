// Writes down speech with whisper.cpp.
#pragma once

#include <atomic>
#include <string>

struct whisper_context;

struct Listener {
    whisper_context * context = nullptr;
    std::atomic<bool> stopped{false};

    ~Listener();
};

/** Looks in [folder] for the code that suits this processor best. Has to be called once, before anything else. */
void speech_prepare(const char * folder);

/** Null when the model can't be read. */
Listener * speech_open(const char * model);

/**
 * What is said in [count] samples, 16000 of which are a second, with no more than 30 seconds of them. One line for each
 * word: when it begins in hundredths of a second, how sure the model is from 0 to 1, and the word, with tabs between them.
 * Returns false when it was stopped or failed.
 */
bool speech_listen(Listener & listener, const float * samples, int count, const char * language, int threads, std::string & words);

/** Writes the model in [from] to [to] with smaller numbers, so that it takes less than half the space. */
bool speech_shrink(const char * from, const char * to);
