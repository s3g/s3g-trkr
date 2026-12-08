#include "Engine.h"

#include <algorithm>
#include <cmath>

namespace trkr {
namespace {
constexpr int crossingScale = 256;

float bipolar(uint32_t value) {
    return (value >> 8) * (2.f / 16777216.f) - 1.f;
}
}

void Engine::prepareNoise(Voice& voice, const Group& config, float ratio) const {
    auto& noise = voice.noiseVoice;
    const auto& tone = config.tone;
    noise.type = std::clamp(tone[0], 0, 5);
    noise.color = .01f * std::clamp(tone[1], -100, 100);
    noise.damping = .12f + .015f * std::clamp(tone[2], 0, 100);
    noise.density = std::clamp(tone[3], 1, 240) * std::clamp(ratio, .25f, 4.f) / rate_;
    noise.edge = .01f * std::clamp(tone[4], 0, 100);
    noise.width = .01f * std::clamp(tone[5], 0, 100);
    float frequency = (1050.f + 800.f * noise.color) * ratio;
    noise.coefficient = std::clamp(6.2831853f * frequency / rate_, .002f, .35f);
    noise.bits = (voice.noise & 0x7ffffu) | 1u;
}

std::array<float, 2> Engine::playNoise(Voice& voice) {
    auto& n = voice.noiseVoice;
    const uint32_t bits = random(voice.noise);
    const float white = bipolar(bits);
    n.low += n.coefficient * n.band;
    const float high = white - n.low - n.damping * n.band;
    n.band += n.coefficient * high;
    const float bright = std::clamp(high, -1.5f, 1.5f);
    const float dark = std::clamp(n.low, -1.5f, 1.5f);
    const float filtered = std::clamp(n.band, -1.5f, 1.5f);
    const float tint = n.color < 0 ? dark : bright;
    const float band = .75f * (filtered + std::abs(n.color) * (tint - filtered));
    n.phase += n.density;
    const bool pulse = n.phase >= 1.f;
    if (pulse) {
        n.phase -= 1.f;
        n.held = white;
        const uint32_t tap = (n.bits ^ (n.bits >> 1) ^ (n.bits >> 5) ^ (n.bits >> 18)) & 1u;
        n.bits = (n.bits >> 1) | (tap << 18);
    }
    float mono = band;
    switch (n.type) {
        case 1: // Dust has sparse impulses and an adjustable decay.
            if (pulse || (bits & 0xffffu) < n.density * 32768.f) n.impulse = white;
            mono = n.impulse * (.6f + .4f * band);
            n.impulse *= .90f + .095f * (1.f - n.edge);
            break;
        case 2:
            if (pulse) n.impulse = .65f + .35f * std::abs(white);
            mono = (.12f + .88f * n.impulse) * (band + n.edge * .35f * bright);
            n.impulse *= .94f + .059f * (1.f - n.edge);
            break;
        case 3:
            mono = band * (.35f + .65f * std::abs(n.held)) + n.edge * .3f * (white >= 0 ? 1.f : -1.f);
            break;
        case 4:
            if (pulse) n.impulse = white >= 0 ? 1.f : -1.f;
            mono = n.impulse * (.55f + .45f * bright);
            n.impulse *= .87f + .126f * (1.f - n.edge);
            break;
        case 5:
            mono = ((n.bits & 1u) ? .65f : -.65f) * (.68f + .32f * band) + n.edge * .25f * n.held;
            break;
        default:
            mono += n.edge * .18f * bright;
            break;
    }
    const float side = n.width * .22f * (bright - band) * std::abs(mono);
    return {mono + side, mono - side};
}

const std::vector<int>& Sample::wavesetMap(int detail) const {
    if (detail > 0 && detail <= int(filteredCrossings.size()) && filteredCrossings[detail - 1].size() > 1)
        return filteredCrossings[detail - 1];
    return crossings;
}

void Sample::analyzeWavesets() {
    const int frames = int(stereo.size() / 2);
    crossings.clear();
    for (auto& map : filteredCrossings) map.clear();
    if (frames < 8 || rate <= 0) return;
    int64_t energy[2] {};
    for (int frame = 0; frame < frames; ++frame) {
        for (int channel = 0; channel < 2; ++channel) {
            int value = stereo[2 * frame + channel];
            energy[channel] += int64_t(value) * value;
        }
    }
    if (!energy[0] && !energy[1]) return;
    const int channel = energy[1] > energy[0] * 4 ? 1 : 0;
    const int minimumCycle = std::max(4, rate / 12000);

    auto analyze = [&](std::vector<int>& map, float alpha, int estimate) {
        map.reserve(std::min(frames / minimumCycle, estimate));
        float previous = stereo[channel], low = previous, filtered = previous;
        for (int frame = 1; frame < frames; ++frame) {
            const float input = stereo[2 * frame + channel];
            float current = input;
            if (alpha < 1.f) {
                low += alpha * (input - low);
                filtered += alpha * (low - filtered);
                current = filtered;
            }
            if (previous <= 0 && current > 0) {
                const int crossing = (frame - 1) * crossingScale - int(previous * crossingScale / (current - previous));
                if (map.empty() || crossing - map.back() >= minimumCycle * crossingScale) map.push_back(crossing);
            }
            previous = current;
        }
    };
    analyze(crossings, 1.f, frames / 32);
    constexpr int detailHz[] {8000, 4000, 1000, 250};
    for (size_t i = 0; i < filteredCrossings.size(); ++i) {
        const float alpha = 1.f - std::exp(-6.2831853f * detailHz[i] / rate);
        analyze(filteredCrossings[i], alpha, int(int64_t(frames) * detailHz[i] / rate));
    }
}

void Engine::prepareWaveset(Voice& voice, const Group& config, float ratio, int region, int count, bool marked) {
    auto& wave = voice.waveset;
    const auto& options = config.sampleEngine;
    wave.detail = std::clamp(options[WaveDetail], 0, 4);
    const auto& map = voice.sample->wavesetMap(wave.detail);
    const auto& tone = config.tone;
    const int position = std::clamp(tone[4], 0, 100);
    std::array<int, 2> bounds {0, int(voice.sample->stereo.size() / 2)};
    if (region >= 0) bounds = sampleRegion(*voice.sample, region, count, marked);
    const int field = std::clamp(options[WaveField], 2, 100);
    if (field < 100) {
        const int width = bounds[1] - bounds[0];
        const int narrowed = std::max(1, int(int64_t(width) * field / 100));
        bounds[0] += std::clamp(int(int64_t(width) * position / 100) - narrowed / 2, 0, width - narrowed);
        bounds[1] = bounds[0] + narrowed;
    }
    const int first = int(std::lower_bound(map.begin(), map.end(), bounds[0] * crossingScale) - map.begin());
    const int last = int(std::lower_bound(map.begin(), map.end(), bounds[1] * crossingScale) - map.begin()) - 1;
    if (first >= last) { voice.level = 0; return; }
    wave.first = first;
    wave.last = last;
    wave.group = std::clamp(tone[0], 1, 32);
    wave.repeats = wave.remaining = std::clamp(tone[1], 1, 16);
    wave.stride = std::clamp(tone[2], 1, 16);
    wave.order = std::clamp(tone[3], 0, 3);
    wave.direction = voice.speed < 0 || wave.order == 1 ? -1 : 1;
    wave.advance = std::clamp(options[WaveAdvance], 0, 2);
    wave.process = std::clamp(options[WaveProcess], 0, 9);
    wave.depth = .01f * std::clamp(options[WaveDepth], 0, 100);
    wave.seed = voice.noise | 1u;
    const int offset = field == 100 ? int(int64_t(position) * (last - first - 1) / 100) : 0;
    wave.cycle = wave.direction > 0 ? first + offset : std::max(first, last - wave.group - offset);
    wave.edge = .0025f * std::clamp(tone[5], 0, 100);
    const float speed = .01f * std::clamp(options[WaveSpeed], 5, 400);
    wave.increment = std::clamp(130.8128f * ratio * speed, 12.f, .22f * rate_) / rate_;
    startWavesetGroup(voice);
}

void Engine::startWavesetGroup(Voice& voice) const {
    auto& wave = voice.waveset;
    wave.member = 0;
    wave.members = std::min(wave.group, wave.last - wave.cycle);
    for (int i = 0; i < wave.members; ++i) wave.orderInGroup[i] = wave.cycle + i;
    if (wave.order == 1 || (wave.order == 2 && wave.alternate)) {
        std::reverse(wave.orderInGroup.begin(), wave.orderInGroup.begin() + wave.members);
    } else if (wave.order == 3) {
        for (int i = wave.members - 1; i > 0; --i)
            std::swap(wave.orderInGroup[i], wave.orderInGroup[random(wave.seed) % (i + 1)]);
    }
    wave.strongest = wave.cycle;
    if (wave.process == 2 && wave.depth > 0) {
        float strongest = -1;
        for (int i = wave.cycle; i < wave.cycle + wave.members; ++i) {
            float energy = 0;
            for (int probe = 0; probe < 8; ++probe) {
                const auto frame = readWaveCycle(voice, i, (probe + .5f) / 8.f);
                energy += frame[0] * frame[0] + frame[1] * frame[1];
            }
            if (energy > strongest) {
                strongest = energy;
                wave.strongest = i;
            }
        }
    }
    startWavesetCycle(voice);
}

void Engine::startWavesetCycle(Voice& voice) const {
    auto& wave = voice.waveset;
    wave.cycleIndex = wave.orderInGroup[wave.member];
    wave.omit = wave.process == 1 && ((random(wave.seed) >> 8) * (1.f / 16777216.f)) < wave.depth
        ? wave.depth : 0.f;
}

std::array<float, 2> Engine::readWaveCycle(const Voice& voice, int index, float phase) const {
    const auto& wave = voice.waveset;
    const auto& map = voice.sample->wavesetMap(wave.detail);
    const double start = map[index] / double(crossingScale), stop = map[index + 1] / double(crossingScale);
    const double position = start + std::clamp(phase, 0.f, 1.f) * (stop - start);
    const int end = int(voice.sample->stereo.size() / 2);
    auto signal = sampleFrame(*voice.sample, position, end, 0.);
    const double speed = wave.increment * (stop - start);
    if (speed > 1.5) {
        const double width = std::min(speed * .35, (stop - start) * .05);
        const auto before = sampleFrame(*voice.sample, std::max(start, position - width), end, 0.);
        const auto after = sampleFrame(*voice.sample, std::min(stop, position + width), end, 0.);
        for (int ch = 0; ch < 2; ++ch) signal[ch] = .5f * signal[ch] + .25f * (before[ch] + after[ch]);
    }
    return signal;
}

std::array<float, 2> Engine::playWaveset(Voice& voice) {
    auto& wave = voice.waveset;
    const float phase = wave.phase;
    auto signal = readWaveCycle(voice, wave.cycleIndex, phase);
    const auto phaseOf = [&](float multiple) {
        const float value = multiple * phase;
        return value - std::floor(value);
    };
    auto blend = [&](const std::array<float, 2>& processed, float mix) {
        for (int ch = 0; ch < 2; ++ch) signal[ch] += (processed[ch] - signal[ch]) * mix;
    };
    if (wave.depth > 0.f) {
        switch (wave.process) {
            case 1:
                for (float& sample : signal) sample *= 1.f - wave.omit;
                break;
            case 2: blend(readWaveCycle(voice, wave.strongest, phase), wave.depth); break;
            case 3:
                for (float& sample : signal) sample *= 1.f - wave.depth * (1.f - grainWindow(2, phase));
                break;
            case 4: {
                const float folds = 1.f + 7.f * wave.depth;
                const int low = int(folds);
                auto folded = readWaveCycle(voice, wave.cycleIndex, phaseOf(low));
                const auto high = readWaveCycle(voice, wave.cycleIndex, phaseOf(low + 1));
                for (int ch = 0; ch < 2; ++ch) folded[ch] += (high[ch] - folded[ch]) * (folds - low);
                blend(folded, wave.depth);
                break;
            }
            case 5:
                blend(readWaveCycle(voice, std::min(wave.cycleIndex + 1, wave.last - 1), phase),
                    wave.depth * (wave.repeats - wave.remaining + 1) / wave.repeats);
                break;
            case 6:
            case 7: {
                float norm = 1.f;
                for (int i = 1; i <= 3; ++i) {
                    const float gain = .5f * std::clamp(3.f * wave.depth - (i - 1), 0.f, 1.f) / i;
                    if (gain == 0) break;
                    const auto copy = readWaveCycle(voice, wave.cycleIndex, phaseOf(wave.process == 6 ? 1 << i : i + 1));
                    for (int ch = 0; ch < 2; ++ch) signal[ch] += gain * copy[ch];
                    norm += gain;
                }
                for (float& sample : signal) sample /= norm;
                break;
            }
            case 8:
                blend(readWaveCycle(voice, wave.orderInGroup[wave.members - 1 - wave.member], 1.f - phase), wave.depth);
                break;
            case 9: blend(readWaveCycle(voice, wave.cycleIndex, 1.f - phase), wave.depth); break;
            default: break;
        }
    }
    const float seam = wave.edge > 0 ? std::min(1.f, std::min(phase, 1.f - phase) / wave.edge) : 1.f;
    wave.phase += wave.increment;
    if (wave.phase >= 1.f) {
        wave.phase -= 1.f;
        if (++wave.member < wave.members) startWavesetCycle(voice);
        else if (--wave.remaining) {
            wave.member = 0;
            startWavesetCycle(voice);
        } else {
            wave.remaining = wave.repeats;
            if (wave.advance != 2) {
                const int range = wave.last - wave.first;
                const int skip = wave.group * wave.stride * (wave.advance == 1 ? wave.repeats : 1);
                const int index = wave.cycle - wave.first + wave.direction * skip;
                wave.cycle = wave.first + (index % range + range) % range;
                wave.alternate = !wave.alternate;
            }
            startWavesetGroup(voice);
        }
    }
    return {signal[0] * seam, signal[1] * seam};
}

void Engine::Glitch::trigger(const std::array<int, glitchWords>& patch, int rate) {
    outgoing = delta;
    edge = std::max(1, rate / 1000);
    transition = outgoing[0] != 0.f || outgoing[1] != 0.f ? edge : 0;
    delta = {};
    wet = .01f * std::clamp(patch[0], 0, 100);
    remaining = wet > 0 ? std::clamp(patch[2], 1, 16) : 0;
    if (!remaining) return;
    length = std::min(int(buffer.size()), rate * std::clamp(patch[1], 2, maxGlitchMs) / 1000);
    mode = std::clamp(patch[3], 0, 2);
    position = 0;
    capture = true;
}

MixFx::Stereo Engine::Glitch::process(MixFx::Stereo dry) {
    delta = {};
    if (remaining && capture) {
        buffer[position++] = dry;
        if (position == length) {
            position = 0;
            capture = false;
        }
    } else if (remaining) {
        const auto loop = buffer[mode == 1 ? length - 1 - position : position];
        const float blend = wet * std::min(1.f, float(std::min(position, length - 1 - position)) / edge);
        for (int channel = 0; channel < 2; ++channel) delta[channel] = blend * (loop[channel] - dry[channel]);
        if (++position == length) {
            position = 0;
            --remaining;
            if (mode == 2) length = std::max(edge * 2, length / 2);
        }
    }
    if (transition) {
        const float tail = float(transition--) / edge;
        for (int channel = 0; channel < 2; ++channel) delta[channel] += outgoing[channel] * tail;
    }
    return {dry[0] + delta[0], dry[1] + delta[1]};
}
}
