#include "Engine.h"

#include <algorithm>
#include <cmath>

namespace trkr {
namespace {
uint32_t pair16(int32_t a, int32_t b) {
    return uint32_t(uint16_t(a)) | (uint32_t(uint16_t(b)) << 16);
}

int64_t pair32(uint32_t a, uint32_t b) {
    return static_cast<int64_t>(uint64_t(a) | (uint64_t(b) << 32));
}

int scopeValue(float sample) {
    return int(std::clamp(sample, -1.f, 1.f) * 32767);
}

uint32_t meterValue(float level) {
    return uint32_t(std::min(level, 8.f) * 32767);
}
}

void Sample::prepareMeterWaveform() {
    const int64_t frames = stereo.size() / 2;
    for (int point = 0; frames > 0 && point < meterWavePoints; ++point) {
        const int64_t start = frames * point / meterWavePoints;
        const int64_t end = std::max(start + 1, frames * (point + 1) / meterWavePoints);
        int low = 0, high = 0;
        for (int64_t i = 2 * start; i < 2 * end; ++i) {
            low = std::min(low, int(stereo[i]));
            high = std::max(high, int(stereo[i]));
        }
        meterWaveform[point] = pair16(low, high);
    }
}

void Engine::traceMeters(const MeterLevels& strips, bool ducking, int stride,
                         MeterLevels& peak, MeterLevels& energy) {
    const bool takePoint = meterPhase_ == 0;
    for (int g = 0; g < groups; ++g) {
        const float gain = ducking ? priorityDuck_.gain(g) : 1.f;
        const float left = strips[g][0] * gain, right = strips[g][1] * gain;
        peak[g][0] = std::max(peak[g][0], std::abs(left));
        peak[g][1] = std::max(peak[g][1], std::abs(right));
        energy[g][0] += left * left;
        energy[g][1] += right * right;
        if (takePoint) meterScope_[g][meterCursor_] = pair16(scopeValue(left), scopeValue(right));
    }
    if (takePoint) {
        meterCursor_ = (meterCursor_ + 1) % meterPoints;
        meterCount_ = std::min(meterCount_ + 1, meterPoints);
    }
    if (++meterPhase_ == stride) meterPhase_ = 0;
}

void Engine::describeMeters(int64_t* snapshot, const MeterLevels& peak, const MeterLevels& energy, int frames) {
    const float decay = std::exp(-8.f * frames / rate_);
    for (int g = 0; g < groups; ++g) {
        auto* head = snapshot + g * meterHeadWords;
        for (int channel = 0; channel < 2; ++channel) {
            auto& held = meterPeak_[g][channel];
            auto& power = meterPower_[g][channel];
            held = std::max(peak[g][channel], held * decay);
            if (frames > 0) power += (energy[g][channel] / frames - power) * (1.f - decay);
        }
        head[0] = pair32(meterValue(meterPeak_[g][0]), meterValue(meterPeak_[g][1]));
        head[1] = pair32(meterValue(std::sqrt(meterPower_[g][0])), meterValue(std::sqrt(meterPower_[g][1])));
        const auto& config = group_[g];
        const auto* sample = config.sample;
        const bool hasSample = sample && !sample->stereo.empty();
        head[2] = pair32(hasSample ? uint32_t(sample->stereo.size() / 2) : 0, (1u + config.model) | ((1u + unsigned(config.synthesis)) << 8));
        auto pointAt = [&](int point) {
            return point < meterPoints - meterCount_ ? 0u : meterScope_[g][(meterCursor_ + point) % meterPoints];
        };
        for (int i = 0; i < meterPoints; i += 2)
            head[meterScope + i / 2] = pair32(pointAt(i), pointAt(i + 1));
        for (int i = 0; i < meterWavePoints; i += 2)
            head[meterWave + i / 2] = hasSample ? pair32(sample->meterWaveform[i], sample->meterWaveform[i + 1]) : 0;
        std::fill_n(head + meterVoices, 3 * meterVoiceWords, 0);
        if (hasSample) {
            describeMeterVoice(head + meterVoices, voices_[g][0], *sample);
            describeMeterVoice(head + meterVoices + meterVoiceWords, voices_[g][1], *sample);
            describeMeterVoice(head + meterVoices + 2 * meterVoiceWords, collisionVoices_[g], *sample);
        }
    }
}

void Engine::describeMeterVoice(int64_t* snapshot, const Voice& voice, const Sample& sample) const {
    if (voice.level <= 0 || voice.sample != &sample) return;
    const double scale = 65535. / (sample.stereo.size() / 2);
    auto frame = [&](double position) { return int(std::clamp(position * scale, 0., 65535.)); };
    double start = voice.start, end = voice.end, position = voice.position;
    if (voice.model == wavesetModel) {
        const auto& wave = voice.waveset;
        const auto& map = sample.wavesetMap(wave.detail);
        start = map[wave.first] / 256.;
        end = map[wave.last] / 256.;
        const int cycle = wave.cycleIndex;
        const float phase = std::clamp(wave.phase, 0.f, 1.f);
        position = (map[cycle] + (map[cycle + 1] - map[cycle]) * phase) / 256.;
    }
    if (end <= start) return;
    const auto bounds = pair16(frame(start), frame(end));
    snapshot[0] = pair32(bounds, 1 + voice.model);
    bool fragmented = voice.model == grainModel || voice.model == weaveModel || voice.model == textureModel
        || voice.cutPhrase.regions.count > 0 || voice.direct.stretchWindow > 0;
    if (fragmented) {
        for (int i = 0; i < meterFragments; ++i) {
            const auto& grain = voice.phrase.fragments[i];
            if (grain.age >= grain.duration) continue;
            snapshot[i + 1] = pair32(pair16(frame(grain.position), int(65535LL * grain.age / grain.duration)),
                                     pair16(frame(grain.start), frame(grain.end)));
        }
    } else {
        snapshot[1] = pair32(pair16(frame(position), 32768), bounds);
    }
}
}
