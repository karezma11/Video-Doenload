#include "speech.h"

#include "common-ggml.h"
#include "ggml-backend.h"
#include "whisper.h"

#include <algorithm>
#include <cstdint>
#include <cstdio>
#include <fstream>
#include <vector>

Listener::~Listener() {
    if (context) whisper_free(context);
}

void speech_prepare(const char * folder) {
    if (ggml_backend_dev_count() == 0) ggml_backend_load_all_from_path(folder);
}

Listener * speech_open(const char * model) {
    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    // Models that were taught a dialect tend to forget when things were said. Where they look in the sound still tells.
    params.flash_attn = false;
    params.dtw_token_timestamps = true;
    params.dtw_aheads_preset = WHISPER_AHEADS_N_TOP_MOST;
    params.dtw_n_top = 2;
    whisper_context * context = whisper_init_from_file_with_params(model, params);
    if (!context) return nullptr;
    auto * listener = new Listener();
    listener->context = context;
    return listener;
}

bool speech_listen(Listener & listener, const float * samples, int count, const char * language, int threads, std::string & words) {
    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = threads;
    params.language = language;
    params.translate = false;
    params.no_context = true;
    params.no_timestamps = true;
    params.single_segment = true;
    params.token_timestamps = true;
    params.suppress_nst = true;
    params.greedy.best_of = 2;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.abort_callback = [](void * data) { return static_cast<Listener *>(data)->stopped.load(); };
    params.abort_callback_user_data = &listener;

    // It wants to hear at least a second.
    std::vector<float> sound(samples, samples + count);
    if (sound.size() < WHISPER_SAMPLE_RATE * 11 / 10) sound.resize(WHISPER_SAMPLE_RATE * 11 / 10);
    if (whisper_full(listener.context, params, sound.data(), (int) sound.size()) != 0 || listener.stopped) return false;

    const whisper_token end = whisper_token_eot(listener.context);
    std::string word;
    int64_t at = 0;
    float sure = 0;
    int parts = 0;
    auto finish = [&] {
        if (!word.empty()) {
            char head[48];
            snprintf(head, sizeof(head), "%lld\t%.2f\t", (long long) at, sure / parts);
            words.append(head).append(word).push_back('\n');
        }
        word.clear();
        sure = 0;
        parts = 0;
    };
    for (int segment = 0; segment < whisper_full_n_segments(listener.context); segment++) {
        for (int token = 0; token < whisper_full_n_tokens(listener.context, segment); token++) {
            const whisper_token_data data = whisper_full_get_token_data(listener.context, segment, token);
            if (data.id >= end) continue;
            // A letter can be spread over two of them, so they are only put together as bytes.
            std::string text = whisper_full_get_token_text(listener.context, segment, token);
            std::replace_if(text.begin(), text.end(), [](char letter) { return letter == '\n' || letter == '\t'; }, ' ');
            if (!text.empty() && text[0] == ' ') {
                finish();
                text.erase(0, text.find_first_not_of(' '));
            }
            if (word.empty()) at = data.t_dtw >= 0 ? data.t_dtw : data.t0;
            word += text;
            sure += data.p;
            parts++;
        }
        finish();
    }
    return true;
}

namespace {

template <typename T>
T pass(std::ifstream & from, std::ofstream & to) {
    T value{};
    from.read(reinterpret_cast<char *>(&value), sizeof(value));
    to.write(reinterpret_cast<const char *>(&value), sizeof(value));
    return value;
}

void pass(std::ifstream & from, std::ofstream & to, size_t size) {
    std::vector<char> bytes(size);
    from.read(bytes.data(), (std::streamsize) size);
    to.write(bytes.data(), (std::streamsize) size);
}

} // namespace

// The same as the "quantize" example of whisper.cpp.
bool speech_shrink(const char * from, const char * to) {
    // This fills the tables that the numbers are read with.
    ggml_free(ggml_init({0, nullptr, true}));
    std::ifstream in(from, std::ios::binary);
    std::ofstream out(to, std::ios::binary);
    if (!in || !out) return false;
    if (pass<uint32_t>(in, out) != GGML_FILE_MAGIC) return false;
    // How large each part of it is, and at last what kind of numbers it holds.
    for (int i = 0; i < 10; i++) pass<int32_t>(in, out);
    int32_t kind;
    in.read(reinterpret_cast<char *>(&kind), sizeof(kind));
    kind = GGML_QNT_VERSION * GGML_QNT_VERSION_FACTOR + GGML_FTYPE_MOSTLY_Q5_1;
    out.write(reinterpret_cast<const char *>(&kind), sizeof(kind));
    const auto mels = pass<int32_t>(in, out);
    const auto steps = pass<int32_t>(in, out);
    if (!in || mels <= 0 || steps <= 0 || mels > 1024 || steps > 4096) return false;
    pass(in, out, sizeof(float) * mels * steps);
    const auto count = pass<int32_t>(in, out);
    for (int i = 0; i < count && in; i++) {
        const auto length = pass<uint32_t>(in, out);
        if (length > 1024) return false;
        pass(in, out, length);
    }
    const std::vector<std::string> left = {"encoder.conv1.bias", "encoder.conv2.bias", "encoder.positional_embedding", "decoder.positional_embedding"};
    if (!ggml_common_quantize_0(in, out, GGML_FTYPE_MOSTLY_Q5_1, {".*"}, left)) return false;
    out.close();
    return !out.fail();
}
