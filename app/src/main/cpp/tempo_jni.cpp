// JNI bridge to the Rubber Band Library (R3 engine, real-time mode) for tempo changes with unchanged pitch.
// Rubber Band is GPL-2.0-or-later; see rubberband/COPYING.

#include <jni.h>
#include <algorithm>
#include <memory>
#include <vector>

#include "rubberband/RubberBandStretcher.h"

using RubberBand::RubberBandStretcher;

namespace {

constexpr size_t kBlock = 1024;

struct Tempo {
    std::unique_ptr<RubberBandStretcher> rb;
    int channels = 0;
    std::vector<std::vector<float>> in, out;
    std::vector<float *> inPtr, outPtr;
    // Output frames still to drop at the start: the stretcher's latency.
    size_t skip = 0;

    Tempo(int rate, int ch) : channels(ch), in(ch, std::vector<float>(kBlock)), out(ch, std::vector<float>(kBlock)),
                              inPtr(ch), outPtr(ch) {
        RubberBandStretcher::Options options = RubberBandStretcher::OptionProcessRealTime |
                                               RubberBandStretcher::OptionEngineFiner |
                                               RubberBandStretcher::OptionChannelsTogether;
        rb = std::make_unique<RubberBandStretcher>(rate, ch, options, 1.0, 1.0);
        rb->setMaxProcessSize(kBlock);
        for (int c = 0; c < ch; ++c) {
            inPtr[c] = in[c].data();
            outPtr[c] = out[c].data();
        }
        start();
    }

    // Feeds the preferred silence at the start and notes how much output to drop, so the result lines up with the input.
    void start() {
        size_t pad = rb->getPreferredStartPad();
        for (int c = 0; c < channels; ++c) std::fill(in[c].begin(), in[c].end(), 0.f);
        while (pad > 0) {
            size_t n = std::min(pad, kBlock);
            rb->process(inPtr.data(), n, false);
            pad -= n;
        }
        skip = rb->getStartDelay();
    }
};

Tempo *get(jlong handle) { return reinterpret_cast<Tempo *>(handle); }

}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_de_dancepilot_media_RubberBand_create(JNIEnv *, jobject, jint rate, jint channels) {
    return reinterpret_cast<jlong>(new Tempo(rate, channels));
}

JNIEXPORT void JNICALL
Java_de_dancepilot_media_RubberBand_destroy(JNIEnv *, jobject, jlong handle) {
    delete get(handle);
}

JNIEXPORT void JNICALL
Java_de_dancepilot_media_RubberBand_reset(JNIEnv *, jobject, jlong handle) {
    Tempo *t = get(handle);
    t->rb->reset();
    t->start();
}

JNIEXPORT void JNICALL
Java_de_dancepilot_media_RubberBand_setTempo(JNIEnv *, jobject, jlong handle, jdouble tempo) {
    // Rubber Band's time ratio is the factor on the duration.
    get(handle)->rb->setTimeRatio(1.0 / tempo);
}

// Takes [frames] interleaved 16-bit frames from [samples]; [last] marks the end of the stream.
JNIEXPORT void JNICALL
Java_de_dancepilot_media_RubberBand_process(JNIEnv *env, jobject, jlong handle, jshortArray samples, jint frames,
                                            jboolean last) {
    Tempo *t = get(handle);
    const int ch = t->channels;
    jshort *data = frames > 0 ? env->GetShortArrayElements(samples, nullptr) : nullptr;
    size_t done = 0;
    do {
        size_t n = std::min(kBlock, static_cast<size_t>(frames) - done);
        for (size_t f = 0; f < n; ++f) {
            for (int c = 0; c < ch; ++c) t->in[c][f] = data[(done + f) * ch + c] / 32768.f;
        }
        done += n;
        t->rb->process(t->inPtr.data(), n, last && done >= static_cast<size_t>(frames));
    } while (done < static_cast<size_t>(frames));
    if (data) env->ReleaseShortArrayElements(samples, data, JNI_ABORT);
}

// Writes up to [maxFrames] interleaved frames into [out]; returns the number written, or -1 once everything is out
// after the last input.
JNIEXPORT jint JNICALL
Java_de_dancepilot_media_RubberBand_retrieve(JNIEnv *env, jobject, jlong handle, jshortArray out, jint maxFrames) {
    Tempo *t = get(handle);
    const int ch = t->channels;
    int avail = t->rb->available();
    if (avail < 0) return -1;
    size_t written = 0;
    jshort *data = nullptr;
    while (avail > 0 && written < static_cast<size_t>(maxFrames)) {
        // Never fetch more than fits, so no retrieved frame is lost.
        size_t want = std::min({static_cast<size_t>(avail), kBlock, static_cast<size_t>(maxFrames) - written + t->skip});
        size_t n = t->rb->retrieve(t->outPtr.data(), want);
        if (n == 0) break;
        size_t from = 0;
        if (t->skip > 0) {
            from = std::min(t->skip, n);
            t->skip -= from;
        }
        size_t take = std::min(n - from, static_cast<size_t>(maxFrames) - written);
        if (take > 0 && !data) data = env->GetShortArrayElements(out, nullptr);
        for (size_t f = 0; f < take; ++f) {
            for (int c = 0; c < ch; ++c) {
                float v = t->out[c][from + f] * 32768.f;
                v = std::max(-32768.f, std::min(32767.f, v));
                data[(written + f) * ch + c] = static_cast<jshort>(v);
            }
        }
        written += take;
        avail = t->rb->available();
    }
    if (data) env->ReleaseShortArrayElements(out, data, 0);
    return static_cast<jint>(written);
}

}  // extern "C"
