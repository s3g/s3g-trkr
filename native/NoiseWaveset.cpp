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

void Sample::analyzeWavesets() {
    const int frames = int(stereo.size() / 2);
    crossings.clear();
    if (frames < 8 || rate <= 0) return;
    int64_t energy[2] {};
    for (int frame = 0; frame < frames; ++frame) {
        for (int channel = 0; channel < 2; ++channel) {
            int value = stereo[2 * frame + channel];
            energy[channel] += int64_t(value) * value;
        }
    }
    if (!energy[0] && !energy[1]) return;
    int channel = energy[1] > energy[0] * 4 ? 1 : 0;
    int minimumCycle = std::max(4, rate / 12000);
    crossings.reserve(frames / 32);
    int previous = stereo[channel];
    for (int frame = 1; frame < frames; ++frame) {
        int current = stereo[2 * frame + channel];
        if (previous <= 0 && current > 0) {
            int crossing = (frame - 1) * crossingScale - previous * crossingScale / (current - previous);
            if (crossings.empty() || crossing - crossings.back() >= minimumCycle * crossingScale)
                crossings.push_back(crossing);
        }
        previous = current;
    }
}

void Engine::prepareWaveset(Voice& voice, const Group& config, float ratio, int region, int count, bool marked) {
    const auto& map = voice.sample->crossings;
    auto& wave = voice.waveset;
    int first = 0, last = int(map.size()) - 1;
    if (region >= 0) {
        const auto bounds = sampleRegion(*voice.sample, region, count, marked);
        first = int(std::lower_bound(map.begin(), map.end(), bounds[0] * crossingScale) - map.begin());
        last = int(std::lower_bound(map.begin(), map.end(), bounds[1] * crossingScale) - map.begin()) - 1;
    }
    if (first >= last) {
        voice.level = 0;
        return;
    }
    const auto& tone = config.tone;
    wave.first = first;
    wave.last = last;
    wave.group = std::clamp(tone[0], 1, 8);
    wave.repeats = wave.remaining = std::clamp(tone[1], 1, 16);
    wave.stride = std::clamp(tone[2], 1, 16);
    wave.order = std::clamp(tone[3], 0, 2);
    wave.direction = wave.order == 1 || voice.speed < 0 ? -1 : 1;
    int position = int(int64_t(std::clamp(tone[4], 0, 100)) * (last - first - 1) / 100);
    wave.cycle = wave.direction > 0 ? first + position : last - 1 - position;
    wave.edge = .0025f * std::clamp(tone[5], 0, 100);
    voice.step = std::clamp(130.8128f * ratio, 12.f, .22f * rate_) / rate_;
    startWavesetGroup(voice);
}

void Engine::startWavesetGroup(Voice& voice) const {
    auto& wave = voice.waveset;
    const auto& map = voice.sample->crossings;
    const int end = std::min(wave.cycle + wave.group, wave.last);
    wave.start = map[wave.cycle] / double(crossingScale);
    wave.length = map[end] / double(crossingScale) - wave.start;
    wave.increment = voice.step / (end - wave.cycle);
}

std::array<float, 2> Engine::playWaveset(Voice& voice) {
    auto& wave = voice.waveset;
    const float phase = wave.phase;
    const float seam = wave.edge > 0 ? std::min(1.f, std::min(phase, 1.f - phase) / wave.edge) : 1.f;
    const double position = wave.start + phase * wave.length;
    const double speed = wave.increment * wave.length;
    const int end = int(voice.sample->stereo.size() / 2);
    auto signal = sampleFrame(*voice.sample, position, end, 0.);
    if (speed > 1.5) {
        // A short average attenuates the discontinuities from large rate changes.
        const double width = std::min(speed * .35, wave.length * .05);
        const auto before = sampleFrame(*voice.sample, std::max(wave.start, position - width), end, 0.);
        const auto after = sampleFrame(*voice.sample, std::min(wave.start + wave.length, position + width), end, 0.);
        for (int channel = 0; channel < 2; ++channel) signal[channel] = .5f * signal[channel] + .25f * (before[channel] + after[channel]);
    }
    wave.phase += wave.increment;
    if (wave.phase >= 1.f) {
        wave.phase -= 1.f;
        if (!--wave.remaining) {
            wave.remaining = wave.repeats;
            int range = wave.last - wave.first;
            int index = wave.cycle - wave.first + wave.direction * wave.stride;
            if (wave.order == 2 && range > 1) {
                int limit = range - 1, period = 2 * limit;
                int travel = (wave.direction > 0 ? wave.cycle - wave.first : period - (wave.cycle - wave.first))
                    + wave.stride;
                travel %= period;
                index = std::min(travel, period - travel);
                wave.direction = travel < limit ? 1 : -1;
            } else {
                index = (index % range + range) % range;
            }
            wave.cycle = wave.first + index;
            startWavesetGroup(voice);
        }
    }
    // Reversing the source changes group order while retaining the cycle shape.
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
