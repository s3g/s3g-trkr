#include "Engine.h"
#include "SliceAnalysis.h"

#include <jni.h>
#include <algorithm>
#include <memory>
#include <new>

using trkr::Engine;
using trkr::Sample;
using trkr::Song;
using trkr::WorkingLoad;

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

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_configureMixer(
        JNIEnv* env, jclass, jlong handle, jintArray settings) {
    std::array<jint, trkr::mixerWords> words;
    env->GetIntArrayRegion(settings, 0, words.size(), words.data());
    if (!env->ExceptionCheck()) reinterpret_cast<Engine*>(handle)->configureMixer(words.data());
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_setMixer(
        JNIEnv*, jclass, jlong handle, jint muted, jint soloed) {
    reinterpret_cast<Engine*>(handle)->setMixer(muted, soloed);
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_setOutputGain(
        JNIEnv*, jclass, jlong handle, jfloat gain, jfloat trim) {
    reinterpret_cast<Engine*>(handle)->setOutputGain(gain, trim);
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_setOutputHighPass(
        JNIEnv*, jclass, jlong handle, jint hz) {
    reinterpret_cast<Engine*>(handle)->setOutputHighPass(hz);
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_checkOutput(
        JNIEnv*, jclass, jlong handle, jint channels) {
    reinterpret_cast<Engine*>(handle)->checkOutput(channels);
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
        JNIEnv* env, jclass, jint rate, jshortArray pcm, jint sourceRate, jint sourceFrames, jintArray cuts, jintArray fileCuts,
        jint transientSensitivity) {
    auto count = env->GetArrayLength(pcm);
    if (rate < 8000 || rate > 96000 || count < 2 || count % 2 != 0 || count > rate * 30 * 2
            || sourceRate < 8000 || sourceRate > 96000 || sourceFrames < 1 || sourceFrames > sourceRate * 30)
        return 0;
    Sample* sample = nullptr;
    try {
        sample = new Sample {rate, std::vector<int16_t>(count)};
        sample->sourceRate = sourceRate;
        sample->sourceFrames = sourceFrames;
        env->GetShortArrayRegion(pcm, 0, count, sample->stereo.data());
        auto readMarkers = [&](jintArray input, std::vector<int>& output) {
            if (!input) return true;
            const int markers = env->GetArrayLength(input);
            if (markers < 1 || markers > 128) return false;
            output.resize(markers);
            env->GetIntArrayRegion(input, 0, markers, output.data());
            if (env->ExceptionCheck() || output.front() != 0) return false;
            for (int i = 0; i < markers; ++i)
                if (output[i] >= sourceFrames || (i && output[i] <= output[i - 1])) return false;
            for (auto& cut : output) cut = sample->frameAt(cut);
            return true;
        };
        if (!env->ExceptionCheck() && readMarkers(cuts, sample->cuts)
                && (env->IsSameObject(cuts, fileCuts) || readMarkers(fileCuts, sample->fileCuts))) {
            if (transientSensitivity >= 0) {
                sample->analyzeWavesets();
                sample->prepareMeterWaveform();
                sample->transientCuts = trkr::detectSlices(sample->stereo, rate, transientSensitivity);
            }
            return reinterpret_cast<jlong>(sample);
        }
    } catch (const std::bad_alloc&) {}
    delete sample;
    return 0;
}

extern "C" JNIEXPORT jintArray JNICALL Java_com_s3g_trkr_TrkrAudio_preparedTransientCuts(
        JNIEnv* env, jclass, jlong handle) {
    const auto* sample = reinterpret_cast<const Sample*>(handle);
    const int count = int(sample->transientCuts.size());
    auto result = env->NewIntArray(count);
    if (!result) return nullptr;
    std::array<int, 128> frames {};
    for (int i = 0; i < count; ++i)
        frames[i] = int((int64_t(sample->transientCuts[i]) * sample->sourceRate + sample->rate / 2) / sample->rate);
    env->SetIntArrayRegion(result, 0, count, frames.data());
    return result;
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

extern "C" JNIEXPORT jlong JNICALL Java_com_s3g_trkr_TrkrAudio_swapWavPreview(
        JNIEnv*, jclass, jlong handle, jlong sample) {
    return reinterpret_cast<jlong>(reinterpret_cast<Engine*>(handle)->swapWavPreview(reinterpret_cast<Sample*>(sample)));
}

extern "C" JNIEXPORT jlong JNICALL Java_com_s3g_trkr_TrkrAudio_takeFinishedWavPreview(
        JNIEnv*, jclass, jlong handle) {
    return reinterpret_cast<jlong>(reinterpret_cast<Engine*>(handle)->takeFinishedWavPreview());
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_setPresetPreview(
        JNIEnv* env, jclass, jlong handle, jintArray request) {
    auto& engine = *reinterpret_cast<Engine*>(handle);
    const int size = env->GetArrayLength(request);
    if (size == 0) {
        engine.previewPreset(-1, 0, 0, 0, 0, 0, nullptr);
        return;
    }
    constexpr int header = 6;
    std::array<jint, header + trkr::voiceWords + trkr::maxToneWords + 3> words;
    if (size < header + trkr::voiceWords + 1 || size > int(words.size())) return;
    env->GetIntArrayRegion(request, 0, size, words.data());
    if (env->ExceptionCheck() || words[2] < 0 || words[2] > int(trkr::Synthesis::FullTable)) return;
    if (words[1] < 0 || words[1] >= trkr::modelCount) return;
    int end = header + trkr::voiceWords + trkr::previewToneWords(words[1], static_cast<trkr::Synthesis>(words[2]));
    if (size != end + 3) return;
    engine.previewPreset(words[0], words[1], words[2], words[3], words[4], words[5], words.data() + header, words[end + 2], words[end], words[end + 1]);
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

extern "C" JNIEXPORT jlong JNICALL Java_com_s3g_trkr_TrkrAudio_prepareWorkingLoad(
        JNIEnv* env, jclass, jintArray settings, jobjectArray warps, jlongArray samples,
        jint replacements, jint mixer, jint bypass, jboolean restartPaths) {
    constexpr int groups = trkr::groups, mask = (1 << groups) - 1;
    if (env->GetArrayLength(settings) != trkr::settingsSize || env->GetArrayLength(warps) != groups + 1
            || env->GetArrayLength(samples) != groups || replacements < 0 || replacements > mask) return 0;
    try {
        auto load = std::make_unique<WorkingLoad>();
        load->restartPaths = restartPaths;
        load->replacements = replacements;
        load->mutes = mixer & mask;
        load->solos = (mixer >> groups) & mask;
        load->bypass = bypass & mask;
        env->GetIntArrayRegion(settings, 0, load->settings.size(), load->settings.data());
        if (env->ExceptionCheck()) return 0;
        if (restartPaths) {
            for (int i = 0; i <= groups; ++i) {
                auto warp = static_cast<jintArray>(env->GetObjectArrayElement(warps, i));
                if (!warp) return 0;
                int size = env->GetArrayLength(warp);
                bool valid = size == 0;
                if (size >= 2 && size <= trkr::maxWarpTicks + 1) {
                    load->warps[i].resize(size);
                    env->GetIntArrayRegion(warp, 0, size, load->warps[i].data());
                    valid = !env->ExceptionCheck() && validWarp(load->warps[i].data(), size);
                }
                env->DeleteLocalRef(warp);
                if (!valid) return 0;
            }
        }
        std::array<jlong, groups> handles {};
        env->GetLongArrayRegion(samples, 0, groups, handles.data());
        if (env->ExceptionCheck()) return 0;
        for (int g = 0; g < groups; ++g) {
            if (handles[g] && (!(replacements & (1 << g))
                || std::find(handles.begin(), handles.begin() + g, handles[g]) != handles.begin() + g)) return 0;
        }
        for (int g = 0; g < groups; ++g)
            load->samples[g].reset(reinterpret_cast<Sample*>(handles[g]));
        return reinterpret_cast<jlong>(load.release());
    } catch (const std::bad_alloc&) { return 0; }
}

extern "C" JNIEXPORT jlong JNICALL Java_com_s3g_trkr_TrkrAudio_queueWorkingLoad(
        JNIEnv*, jclass, jlong handle, jlong load) {
    return reinterpret_cast<jlong>(reinterpret_cast<Engine*>(handle)->queueWorkingLoad(reinterpret_cast<WorkingLoad*>(load)));
}

extern "C" JNIEXPORT jlong JNICALL Java_com_s3g_trkr_TrkrAudio_takeWorkingLoad(
        JNIEnv*, jclass, jlong handle) {
    return reinterpret_cast<jlong>(reinterpret_cast<Engine*>(handle)->takeWorkingLoad());
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_freeWorkingLoad(JNIEnv*, jclass, jlong load) {
    delete reinterpret_cast<WorkingLoad*>(load);
}

extern "C" JNIEXPORT jlong JNICALL Java_com_s3g_trkr_TrkrAudio_prepareSong(
        JNIEnv* env, jclass, jobjectArray patterns, jintArray rows, jobjectArray warps,
        jintArray kits, jlongArray samples, jint token, jboolean loop, jint rate) {
    int count = env->GetArrayLength(patterns), size = env->GetArrayLength(rows);
    int warpCount = env->GetArrayLength(warps);
    constexpr int rowWords = 7 + trkr::groups, maxRows = 64;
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
            song->microtime |= trkr::hasMicrotime(song->patterns[i].data());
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
            row.loopIn = packed[i + 5 + trkr::groups];
            row.loopTicks = packed[i + 6 + trkr::groups];
            constexpr int range = trkr::maxWarpTicks;
            if (row.loopIn < 0 || row.loopTicks < 0 || row.loopIn > range
                    || row.loopTicks > range - row.loopIn
                    || (row.loopTicks == 0 && row.loopIn != 0)
                    || row.loopIn % trkr::stepTicks != 0 || row.loopTicks % trkr::stepTicks != 0) return 0;
            song->rows.push_back(row);
        }
        constexpr int kitWords = 1 + trkr::groups;
        int sampleCount = env->GetArrayLength(samples);
        if (env->GetArrayLength(kits) != count * kitWords || sampleCount > count * trkr::groups) return 0;
        std::array<jint, 32 * kitWords> packedKits {};
        env->GetIntArrayRegion(kits, 0, count * kitWords, packedKits.data());
        if (env->ExceptionCheck()) return 0;
        song->kits.resize(count);
        for (int p = 0; p < count; ++p) {
            auto& kit = song->kits[p];
            kit.mutes = packedKits[p * kitWords];
            if (kit.mutes < -1 || kit.mutes >= (1 << trkr::groups)) return 0;
            for (int g = 0; g < trkr::groups; ++g) {
                kit.samples[g] = packedKits[p * kitWords + g + 1];
                if (kit.samples[g] < -1 || kit.samples[g] >= sampleCount) return 0;
            }
        }
        std::array<jlong, 32 * trkr::groups> handles {};
        env->GetLongArrayRegion(samples, 0, sampleCount, handles.data());
        if (env->ExceptionCheck()) return 0;
        for (int i = 0; i < sampleCount; ++i)
            if (!handles[i] || std::find(handles.begin(), handles.begin() + i, handles[i]) != handles.begin() + i)
                return 0;
        Engine::prepareSongLoops(*song, rate);
        song->samples.reserve(sampleCount);
        for (int i = 0; i < sampleCount; ++i)
            song->samples.emplace_back(reinterpret_cast<Sample*>(handles[i]));
        return reinterpret_cast<jlong>(song.release());
    } catch (const std::bad_alloc&) { return 0; }
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_freeSong(
        JNIEnv*, jclass, jlong song) {
    delete reinterpret_cast<Song*>(song);
}

extern "C" JNIEXPORT jlong JNICALL Java_com_s3g_trkr_TrkrAudio_setSong(
        JNIEnv*, jclass, jlong handle, jlong song) {
    return reinterpret_cast<jlong>(reinterpret_cast<Engine*>(handle)->swapSong(reinterpret_cast<Song*>(song)));
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_configureSongLoop(
        JNIEnv*, jclass, jlong handle, jboolean loop) {
    reinterpret_cast<Engine*>(handle)->setSongLoop(loop);
}

namespace {
constexpr int rackBanks = 8;
using Display = std::array<int64_t, trkr::displaySize>;
using MeterSnapshot = std::array<int64_t, trkr::meterWords>;
struct BankMix {
    std::array<float, trkr::blockFrames * 2> sum {};
    trkr::PriorityDuck detector;
    int detectorRate = 0;
    std::array<Display, rackBanks> display;
    std::array<trkr::MidiBlock, rackBanks> midi;
    MeterSnapshot meter;
};
}

extern "C" JNIEXPORT jlong JNICALL Java_com_s3g_trkr_TrkrAudio_createBankMix(JNIEnv*, jclass) {
    return reinterpret_cast<jlong>(new BankMix {});
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_freeBankMix(JNIEnv*, jclass, jlong mix) {
    delete reinterpret_cast<BankMix*>(mix);
}

extern "C" JNIEXPORT jlong JNICALL Java_com_s3g_trkr_TrkrAudio_finishBankMix(
        JNIEnv* env, jclass, jlong engine, jlong mix, jshortArray pcm, jshortArray capture) {
    std::array<jshort, trkr::blockFrames * 2> samples, recorded;
    const auto levels = reinterpret_cast<Engine*>(engine)->finishBankMix(reinterpret_cast<BankMix*>(mix)->sum.data(),
        samples.data(), trkr::blockFrames, capture ? recorded.data() : nullptr);
    env->SetShortArrayRegion(pcm, 0, samples.size(), samples.data());
    if (capture) env->SetShortArrayRegion(capture, 0, recorded.size(), recorded.data());
    return levels;
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_setBankControls(
        JNIEnv* env, jclass, jlong engine, jint channel, jintArray numbers, jboolean highResolution, jboolean glide, jint lanes, jint bankLevel, jboolean synthBank) {
    std::array<jint, trkr::groups> controls;
    env->GetIntArrayRegion(numbers, 0, controls.size(), controls.data());
    reinterpret_cast<Engine*>(engine)->setBankControls(channel, controls.data(), highResolution, glide, lanes, bankLevel, synthBank);
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_setGridHold(
        JNIEnv*, jclass, jlong engine, jint lane, jint sheet, jint first, jint last, jint direction, jint timing) {
    reinterpret_cast<Engine*>(engine)->setGridHold(lane, sheet, first, last, direction, timing);
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_setBankTempo(
        JNIEnv*, jclass, jlong engine, jint bpm) {
    reinterpret_cast<Engine*>(engine)->setTempo(bpm);
}

static void publishBank(JNIEnv* env, jlongArray snapshot, jintArray events, jlongArray meters,
                        const Display& display, const trkr::MidiBlock& midi, const MeterSnapshot& meter) {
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
    env->SetLongArrayRegion(snapshot, 0, encoded.size(), encoded.data());
    env->SetIntArrayRegion(events, 0, 1 + 4 * midi.count, packed.data());
    if (meters) {
        std::array<jlong, trkr::meterWords> encodedMeters;
        std::copy(meter.begin(), meter.end(), encodedMeters.begin());
        env->SetLongArrayRegion(meters, 0, encodedMeters.size(), encodedMeters.data());
    }
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_render(
        JNIEnv* env, jclass, jlong handle, jshortArray pcm, jboolean playing,
        jint pads, jboolean rewind, jint preview, jint queue, jlongArray snapshot, jintArray events, jlongArray meters, jlong sum, jboolean rackMicrotime) {
    std::array<jshort, trkr::blockFrames * 2> samples;
    std::array<int64_t, trkr::displaySize> display;
    trkr::MidiBlock midi;
    std::array<int64_t, trkr::meterWords> meter;
    if (sum) reinterpret_cast<BankMix*>(sum)->detectorRate = 0;
    reinterpret_cast<Engine*>(handle)->render(samples.data(), trkr::blockFrames,
        playing, pads, rewind, display.data(), midi, preview, queue, meters ? meter.data() : nullptr,
        sum ? reinterpret_cast<BankMix*>(sum)->sum.data() : nullptr, rackMicrotime);
    if (!sum) env->SetShortArrayRegion(pcm, 0, samples.size(), samples.data());
    publishBank(env, snapshot, events, meters, display, midi, meter);
}

extern "C" JNIEXPORT void JNICALL Java_com_s3g_trkr_TrkrAudio_renderGlobal(
        JNIEnv* env, jclass, jlong mix, jlongArray handles, jintArray commands, jint count,
        jobjectArray displays, jobjectArray events, jlongArray meters, jint metered,
        jintArray settings, jboolean rackMicrotime) {
    if (count < 1 || count > rackBanks) return;
    auto& rack = *reinterpret_cast<BankMix*>(mix);
    std::array<jlong, rackBanks> engines;
    std::array<jint, rackBanks * 5> inputs;
    std::array<jint, trkr::PriorityDuck::controls> words;
    env->GetLongArrayRegion(handles, 0, count, engines.data());
    env->GetIntArrayRegion(commands, 0, count * 5, inputs.data());
    env->GetIntArrayRegion(settings, 0, words.size(), words.data());
    std::array<Engine::RenderBank, rackBanks> banks {};
    for (int i = 0; i < count; ++i) {
        auto& bank = banks[i];
        bank.engine = reinterpret_cast<Engine*>(engines[i]);
        const int* cmd = inputs.data() + i * 5;
        bank.playing = cmd[0];
        bank.rewind = cmd[1];
        bank.pads = cmd[2];
        bank.preview = cmd[3];
        bank.queue = cmd[4];
        bank.display = rack.display[i].data();
        bank.midi = &rack.midi[i];
        if (i == metered) bank.meters = rack.meter.data();
    }
    const int rate = banks[0].engine->sampleRate();
    if (rate != rack.detectorRate) {
        rack.detector.prepare(rate);
        rack.detectorRate = rate;
    }
    rack.detector.configure(words.data());
    Engine::renderGlobal(banks.data(), count, trkr::blockFrames, rack.sum.data(), rackMicrotime, rack.detector);
    for (int i = 0; i < count; ++i) {
        auto display = static_cast<jlongArray>(env->GetObjectArrayElement(displays, i));
        auto midi = static_cast<jintArray>(env->GetObjectArrayElement(events, i));
        publishBank(env, display, midi, i == metered ? meters : nullptr, rack.display[i], rack.midi[i], rack.meter);
        env->DeleteLocalRef(display);
        env->DeleteLocalRef(midi);
    }
}
