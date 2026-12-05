#include "Engine.h"

#include <jni.h>

using trkr::Engine;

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
    std::array<jint, trkr::settingsSize> words {};
    env->GetIntArrayRegion(settings, 0, words.size(), words.data());
    reinterpret_cast<Engine*>(handle)->configure(words.data());
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_render(
        JNIEnv* env, jclass, jlong handle, jshortArray pcm, jboolean playing,
        jint pads, jint chance, jint bridge, jlongArray snapshot) {
    std::array<jshort, trkr::blockFrames * 2> samples;
    std::array<int64_t, trkr::displaySize> display;
    reinterpret_cast<Engine*>(handle)->render(samples.data(), trkr::blockFrames,
        playing, pads, chance, bridge, display.data());
    std::array<jlong, trkr::displaySize> encoded;
    for (size_t i = 0; i < display.size(); ++i) encoded[i] = display[i];
    env->SetShortArrayRegion(pcm, 0, samples.size(), samples.data());
    env->SetLongArrayRegion(snapshot, 0, encoded.size(), encoded.data());
}
