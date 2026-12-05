#include "Engine.h"

#include <jni.h>
#include <new>

using trkr::Engine;
using trkr::Sample;

extern "C" JNIEXPORT jlong JNICALL Java_com_s3g_trkr_TrkrAudio_create(
        JNIEnv*, jclass, jint rate) {
    return reinterpret_cast<jlong>(new Engine(rate));
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_destroy(
        JNIEnv*, jclass, jlong handle) {
    delete reinterpret_cast<Engine*>(handle);
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_reopen(
        JNIEnv*, jclass, jlong handle, jint rate) {
    reinterpret_cast<Engine*>(handle)->reopen(rate);
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_configure(
        JNIEnv* env, jclass, jlong handle, jintArray settings) {
    std::array<jint, trkr::settingsSize> words;
    env->GetIntArrayRegion(settings, 0, words.size(), words.data());
    if (!env->ExceptionCheck()) reinterpret_cast<Engine*>(handle)->configure(words.data());
}

extern "C" JNIEXPORT jlong JNICALL Java_com_s3g_trkr_TrkrAudio_prepareSample(
        JNIEnv* env, jclass, jint rate, jshortArray pcm) {
    auto count = env->GetArrayLength(pcm);
    if (rate < 8000 || rate > 96000 || count < 2 || count % 2 != 0 || count > rate * 30 * 2)
        return 0;
    Sample* sample = nullptr;
    try {
        sample = new Sample {rate, std::vector<int16_t>(count)};
        env->GetShortArrayRegion(pcm, 0, count, sample->stereo.data());
        if (!env->ExceptionCheck()) return reinterpret_cast<jlong>(sample);
    } catch (const std::bad_alloc&) {}
    delete sample;
    return 0;
}

extern "C" JNIEXPORT jlong JNICALL Java_com_s3g_trkr_TrkrAudio_swapSample(
        JNIEnv*, jclass, jlong handle, jint group, jlong sample) {
    return reinterpret_cast<jlong>(reinterpret_cast<Engine*>(handle)->swapSample(
        group, reinterpret_cast<Sample*>(sample)));
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_freeSample(
        JNIEnv*, jclass, jlong sample) {
    delete reinterpret_cast<Sample*>(sample);
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_render(
        JNIEnv* env, jclass, jlong handle, jshortArray pcm, jboolean playing,
        jint pads, jint jump, jboolean rewind, jint preview, jlongArray snapshot, jintArray events) {
    std::array<jshort, trkr::blockFrames * 2> samples;
    std::array<int64_t, trkr::displaySize> display;
    trkr::MidiBlock midi;
    reinterpret_cast<Engine*>(handle)->render(samples.data(), trkr::blockFrames,
        playing, pads, jump, rewind, display.data(), midi, preview);
    std::array<jlong, trkr::displaySize> encoded;
    for (size_t i = 0; i < display.size(); ++i) encoded[i] = display[i];
    std::array<jint, 1 + 4 * trkr::midiCapacity> packed;
    packed[0] = midi.count;
    for (int i = 0; i < midi.count; ++i) {
        packed[1 + 4 * i] = midi.hits[i].offset;
        packed[2 + 4 * i] = midi.hits[i].channel;
        packed[3 + 4 * i] = midi.hits[i].note;
        packed[4 + 4 * i] = midi.hits[i].velocity;
    }
    env->SetShortArrayRegion(pcm, 0, samples.size(), samples.data());
    env->SetLongArrayRegion(snapshot, 0, encoded.size(), encoded.data());
    env->SetIntArrayRegion(events, 0, 1 + 4 * midi.count, packed.data());
}
