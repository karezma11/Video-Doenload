// The functions of app.videohook.speech.Native. What they do is told there.
#include "speech.h"

extern "C" {
#include "rnnoise.h"
}

#include <android/log.h>
#include <jni.h>

#include <memory>
#include <string>
#include <vector>

#include "ggml.h"
#include "whisper.h"

namespace {

struct Text {
    JNIEnv * env;
    jstring from;
    const char * letters;

    Text(JNIEnv * env, jstring from) : env(env), from(from), letters(env->GetStringUTFChars(from, nullptr)) {}
    ~Text() { env->ReleaseStringUTFChars(from, letters); }
};

struct Cleaner {
    // The network reads its weights from here as long as it lives.
    std::vector<char> weights;
    RNNModel * model = nullptr;
    DenoiseState * state = nullptr;

    ~Cleaner() {
        if (state) rnnoise_destroy(state);
        if (model) rnnoise_model_free(model);
    }
};

void log(ggml_log_level level, const char * text, void *) {
    if (level == GGML_LOG_LEVEL_WARN || level == GGML_LOG_LEVEL_ERROR) __android_log_write(ANDROID_LOG_WARN, "Speech", text);
}

} // namespace

extern "C" {

JNIEXPORT void JNICALL Java_app_videohook_speech_Native_prepare(JNIEnv * env, jobject, jstring folder) {
    whisper_log_set(log, nullptr);
    speech_prepare(Text(env, folder).letters);
}

JNIEXPORT jboolean JNICALL Java_app_videohook_speech_Native_shrink(JNIEnv * env, jobject, jstring from, jstring to) {
    return speech_shrink(Text(env, from).letters, Text(env, to).letters);
}

JNIEXPORT jlong JNICALL Java_app_videohook_speech_Native_open(JNIEnv * env, jobject, jstring model) {
    return reinterpret_cast<jlong>(speech_open(Text(env, model).letters));
}

JNIEXPORT void JNICALL Java_app_videohook_speech_Native_close(JNIEnv *, jobject, jlong listener) {
    delete reinterpret_cast<Listener *>(listener);
}

JNIEXPORT void JNICALL Java_app_videohook_speech_Native_stop(JNIEnv *, jobject, jlong listener) {
    reinterpret_cast<Listener *>(listener)->stopped = true;
}

JNIEXPORT jbyteArray JNICALL Java_app_videohook_speech_Native_listen(JNIEnv * env, jobject, jlong listener, jfloatArray sound, jint count, jstring language, jint threads) {
    std::vector<float> samples(count);
    env->GetFloatArrayRegion(sound, 0, count, samples.data());
    if (env->ExceptionCheck()) return nullptr;
    std::string words;
    if (!speech_listen(*reinterpret_cast<Listener *>(listener), samples.data(), count, Text(env, language).letters, threads, words)) return nullptr;
    // Java's own way to write letters differs from UTF-8 for some of them, so they go over as bytes.
    jbyteArray bytes = env->NewByteArray((jsize) words.size());
    if (bytes) env->SetByteArrayRegion(bytes, 0, (jsize) words.size(), reinterpret_cast<const jbyte *>(words.data()));
    return bytes;
}

JNIEXPORT jlong JNICALL Java_app_videohook_speech_Native_openCleaner(JNIEnv * env, jobject, jbyteArray weights) {
    auto cleaner = std::make_unique<Cleaner>();
    cleaner->weights.resize(env->GetArrayLength(weights));
    env->GetByteArrayRegion(weights, 0, (jsize) cleaner->weights.size(), reinterpret_cast<jbyte *>(cleaner->weights.data()));
    cleaner->model = rnnoise_model_from_buffer(cleaner->weights.data(), (int) cleaner->weights.size());
    if (cleaner->model) cleaner->state = rnnoise_create(cleaner->model);
    return cleaner->state ? reinterpret_cast<jlong>(cleaner.release()) : 0;
}

JNIEXPORT void JNICALL Java_app_videohook_speech_Native_closeCleaner(JNIEnv *, jobject, jlong cleaner) {
    delete reinterpret_cast<Cleaner *>(cleaner);
}

JNIEXPORT jfloat JNICALL Java_app_videohook_speech_Native_clean(JNIEnv * env, jobject, jlong cleaner, jfloatArray sound) {
    float samples[480];
    env->GetFloatArrayRegion(sound, 0, 480, samples);
    if (env->ExceptionCheck()) return 0;
    const float voice = rnnoise_process_frame(reinterpret_cast<Cleaner *>(cleaner)->state, samples, samples);
    env->SetFloatArrayRegion(sound, 0, 480, samples);
    return voice;
}

} // extern "C"
