#include "Engine.h"
#include "SliceAnalysis.h"

#include <jni.h>
#include <memory>
#include <new>

using trkr::Engine;
using trkr::Sample;
using trkr::Song;

namespace {
bool validWarp(const int* offsets, int length) {
    int ticks = length - 1;
    if (ticks < 1 || ticks > trkr::maxWarpTicks || offsets[0] != 0 || offsets[ticks] != ticks * trkr::clockOne) return false;
    for (int tick = 1; tick < length; ++tick)
        if (int64_t(offsets[tick]) - offsets[tick - 1] < trkr::clockOne / 4 - 1) return false;
    return true;
}
}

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

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_setMixer(
        JNIEnv*, jclass, jlong handle, jint muted, jint soloed) {
    reinterpret_cast<Engine*>(handle)->setMixer(muted, soloed);
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_setPatternWarp(
        JNIEnv* env, jclass, jlong handle, jint group, jintArray settings) {
    if (group < -1 || group >= trkr::groups) return;
    auto& engine = *reinterpret_cast<Engine*>(handle);
    auto set = [&](const int* offsets, int length) {
        if (group == -1) engine.setPatternWarp(offsets, length);
        else engine.setHeadWarp(group, offsets, length);
    };
    int length = env->GetArrayLength(settings);
    if (length == 0) {
        set(nullptr, 0);
        return;
    }
    if (length < 2 || length > trkr::maxWarpTicks + 1) return;
    std::array<jint, trkr::maxWarpTicks + 1> offsets;
    env->GetIntArrayRegion(settings, 0, length, offsets.data());
    if (!env->ExceptionCheck() && validWarp(offsets.data(), length)) set(offsets.data(), length);
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_setWarpBypass(
        JNIEnv*, jclass, jlong handle, jint mask) {
    reinterpret_cast<Engine*>(handle)->setWarpBypass(mask);
}

extern "C" JNIEXPORT jlong JNICALL Java_com_s3g_trkr_TrkrAudio_prepareSample(
        JNIEnv* env, jclass, jint rate, jshortArray pcm, jintArray cuts) {
    auto count = env->GetArrayLength(pcm);
    if (rate < 8000 || rate > 96000 || count < 2 || count % 2 != 0 || count > rate * 30 * 2)
        return 0;
    Sample* sample = nullptr;
    try {
        sample = new Sample {rate, std::vector<int16_t>(count)};
        env->GetShortArrayRegion(pcm, 0, count, sample->stereo.data());
        if (!env->ExceptionCheck()) {
            int markers = cuts ? env->GetArrayLength(cuts) : 0;
            if (markers <= 128) {
                if (markers) {
                    sample->cuts.resize(markers);
                    env->GetIntArrayRegion(cuts, 0, markers, sample->cuts.data());
                }
                bool valid = !markers || sample->cuts[0] == 0;
                for (int i = 0; i < markers; ++i)
                    valid &= sample->cuts[i] < count / 2 && (!i || sample->cuts[i] > sample->cuts[i - 1]);
                if (valid && !env->ExceptionCheck()) return reinterpret_cast<jlong>(sample);
            }
        }
    } catch (const std::bad_alloc&) {}
    delete sample;
    return 0;
}

extern "C" JNIEXPORT jintArray JNICALL Java_com_s3g_trkr_TrkrAudio_detectSlices(
        JNIEnv* env, jclass, jint rate, jshortArray pcm, jint sensitivity) {
    int count = env->GetArrayLength(pcm);
    if (rate < 8000 || rate > 96000 || count < 2 || count % 2 != 0 || count > rate * 30 * 2) return nullptr;
    try {
        std::vector<int16_t> stereo(count);
        env->GetShortArrayRegion(pcm, 0, count, stereo.data());
        if (env->ExceptionCheck()) return nullptr;
        auto cuts = trkr::detectSlices(stereo, rate, sensitivity);
        auto result = env->NewIntArray(cuts.size());
        if (result) env->SetIntArrayRegion(result, 0, cuts.size(), cuts.data());
        return result;
    } catch (const std::bad_alloc&) { return nullptr; }
}

extern "C" JNIEXPORT jboolean JNICALL Java_com_s3g_trkr_TrkrAudio_usesFluCoMa(JNIEnv*, jclass) {
#ifdef TRKR_USE_FLUCOMA
    return true;
#else
    return false;
#endif
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_setSlicePreview(
        JNIEnv*, jclass, jlong handle, jint group, jint start, jint end) {
    reinterpret_cast<Engine*>(handle)->previewSlice(group, start, end);
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_setPresetPreview(
        JNIEnv* env, jclass, jlong handle, jintArray request) {
    auto& engine = *reinterpret_cast<Engine*>(handle);
    if (env->GetArrayLength(request) == 0) {
        engine.previewPreset(-1, 0, 0, 0, 0, 0, nullptr);
        return;
    }
    std::array<jint, 6 + trkr::voiceWords + trkr::synthesisWords> words;
    env->GetIntArrayRegion(request, 0, words.size(), words.data());
    if (!env->ExceptionCheck())
        engine.previewPreset(words[0], words[1], words[2], words[3], words[4], words[5], words.data() + 6);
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

extern "C" JNIEXPORT jlong JNICALL Java_com_s3g_trkr_TrkrAudio_prepareSong(
        JNIEnv* env, jclass, jobjectArray patterns, jintArray rows, jobjectArray warps, jint token, jboolean loop) {
    int count = env->GetArrayLength(patterns), size = env->GetArrayLength(rows);
    int warpCount = env->GetArrayLength(warps);
    constexpr int rowWords = 5 + trkr::groups, maxRows = 64;
    if (count < 1 || count > 32 || size < rowWords || size > rowWords * maxRows || size % rowWords != 0
            || warpCount > maxRows * (trkr::groups + 1) || token <= 0) return 0;
    try {
        auto song = std::make_unique<Song>();
        song->token = token;
        song->loop = loop;
        song->patterns.resize(count);
        for (int i = 0; i < count; ++i) {
            auto pattern = static_cast<jintArray>(env->GetObjectArrayElement(patterns, i));
            if (!pattern || env->GetArrayLength(pattern) != trkr::settingsSize) return 0;
            env->GetIntArrayRegion(pattern, 0, trkr::settingsSize, song->patterns[i].data());
            env->DeleteLocalRef(pattern);
            if (env->ExceptionCheck()) return 0;
        }
        song->warpOffsets.resize(warpCount);
        for (int i = 0; i < warpCount; ++i) {
            auto warp = static_cast<jintArray>(env->GetObjectArrayElement(warps, i));
            if (!warp) return 0;
            int length = env->GetArrayLength(warp);
            if (length < 2 || length > trkr::maxWarpTicks + 1) return 0;
            auto& offsets = song->warpOffsets[i];
            offsets.resize(length);
            env->GetIntArrayRegion(warp, 0, length, offsets.data());
            env->DeleteLocalRef(warp);
            if (env->ExceptionCheck() || !validWarp(offsets.data(), length)) return 0;
        }
        std::array<jint, rowWords * maxRows> packed {};
        env->GetIntArrayRegion(rows, 0, size, packed.data());
        if (env->ExceptionCheck()) return 0;
        for (int i = 0; i < size; i += rowWords) {
            int pattern = packed[i], ticks = packed[i + 1], bpm = packed[i + 2], warp = packed[i + 3];
            if (pattern < 0 || pattern >= count || ticks < 1 || ticks > 4 * trkr::ppqn * 16 * 16
                    || bpm < trkr::minBpm || bpm > trkr::maxBpm || warp < -1 || warp >= warpCount) return 0;
            Song::Row row {pattern, ticks, bpm, warp};
            for (int g = 0; g < trkr::groups; ++g) {
                int headWarp = packed[i + 4 + g];
                if (headWarp < -1 || headWarp >= warpCount) return 0;
                row.headWarps[g] = headWarp;
            }
            row.bypassHeads = packed[i + 4 + trkr::groups];
            if (row.bypassHeads < 0 || row.bypassHeads >= (1 << trkr::groups)) return 0;
            song->rows.push_back(row);
        }
        return reinterpret_cast<jlong>(song.release());
    } catch (const std::bad_alloc&) { return 0; }
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_freeSong(
        JNIEnv*, jclass, jlong song) {
    delete reinterpret_cast<Song*>(song);
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_setSong(
        JNIEnv*, jclass, jlong handle, jlong song) {
    delete reinterpret_cast<Engine*>(handle)->swapSong(reinterpret_cast<Song*>(song));
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_render(
        JNIEnv* env, jclass, jlong handle, jshortArray pcm, jboolean playing,
        jint pads, jint jump, jboolean rewind, jint preview, jint queue, jlongArray snapshot, jintArray events) {
    std::array<jshort, trkr::blockFrames * 2> samples;
    std::array<int64_t, trkr::displaySize> display;
    trkr::MidiBlock midi;
    reinterpret_cast<Engine*>(handle)->render(samples.data(), trkr::blockFrames,
        playing, pads, jump, rewind, display.data(), midi, preview, queue);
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
