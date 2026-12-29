#include "speech.h"

#include <chrono>
#include <cstdio>
#include <fstream>
#include <iterator>
#include <memory>
#include <string>
#include <vector>

int main(int count, char ** words) {
    speech_prepare(".");
    if (count > 4) return speech_shrink(words[1], words[4]) ? 0 : 1;
    std::unique_ptr<Listener> listener(speech_open(words[1]));
    if (!listener) return 1;
    std::ifstream file(words[2], std::ios::binary);
    const std::vector<char> bytes((std::istreambuf_iterator<char>(file)), {});
    const auto began = std::chrono::steady_clock::now();
    std::string text;
    const bool done = speech_listen(*listener, reinterpret_cast<const float *>(bytes.data()), (int) (bytes.size() / 4), words[3], 3, text);
    printf("%s", text.c_str());
    fprintf(stderr, "%s, %.1f s\n", done ? "done" : "failed", std::chrono::duration<double>(std::chrono::steady_clock::now() - began).count());
}
