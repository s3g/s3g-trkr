#include "DrumSynthesis.h"

#include <algorithm>
#include <cmath>

namespace trkr {
namespace {
constexpr double tau = 6.283185307179586;

struct Profile {
    std::array<float, ResonPatch::modes> ratios, weights;
    float noise;
};

// The body spectra are shared with Thru RESON. Each head here strikes a mono body.
constexpr Profile bodies[] = {
    {{1, 1.593f, 2.136f, 2.653f, 3.155f, 3.598f, 4.12f, 4.72f}, {1, .8f, .65f, .5f, .38f, .3f, .22f, .16f}, .35f},
    {{1, 2, 3.01f, 4.05f, 5.1f, 6.2f, 7.35f, 8.5f}, {1, .18f, .1f, .06f, .04f, .02f, .01f, .005f}, .15f},
    {{1, 1.58f, 2.12f, 2.62f, 3.25f, 3.97f, 4.7f, 5.6f}, {1, .8f, .6f, .45f, .3f, .22f, .15f, .1f}, .95f},
    {{1, 1.55f, 2.26f, 3.07f, 4.1f, 5.17f, 6.4f, 7.7f}, {1, .6f, .4f, .28f, .17f, .12f, .08f, .04f}, .35f},
    {{1, 1.4142f, 2.01f, 2.75f, 3.76f, 5.04f, 6.4f, 8.27f}, {.8f, 1, .7f, .5f, .4f, .28f, .19f, .12f}, .25f},
    {{1, 1.46f, 1.91f, 2.43f, 3.02f, 3.72f, 4.54f, 5.48f}, {.18f, .35f, .6f, .8f, 1, .9f, .7f, .5f}, .7f},
    {{1, 1.34f, 1.71f, 2.1f, 3.03f, 4.16f, 6.31f, 9.08f}, {.25f, .4f, .6f, .85f, 1, .8f, .6f, .35f}, .7f},
    {{1, 1.593f, 2.136f, 2.653f, 3.155f, 3.598f, 6.2f, 8.7f}, {1, .8f, .6f, .42f, .3f, .22f, .1f, .05f}, .65f}
};

float pole(int rate, float ms) {
    return std::exp(-4605.17f / (rate * ms));
}

float percent(int word) { return .01f * std::clamp(word, 0, 100); }
float signedPercent(int word) { return .01f * std::clamp(word, -100, 100); }
float mix(float a, float b, float t) { return a + (b - a) * t; }

struct Harmonic { double amp, phase; };

// The eight WT Drum families use the spectral shapes from Thru TABLE.
Harmonic harmonic(int bank, int h, double morph) {
    double aperture = std::exp(-double(h - 1) / (1.5 + morph * 26));
    switch (bank) {
        case 0: return {h == 1 ? 1 : morph * morph * aperture / (h * h), 0};
        case 1: return {h == 1 ? 1 : aperture * (.22 + .6 * morph) / std::pow(h, 1.2), 0};
        case 2: return {aperture / std::pow(h, .65 + (1 - morph) * .65), 0};
        case 3: return {(h & 1) ? aperture / std::pow(h, .6 + 1.4 * (1 - morph)) : .12 * morph * aperture / h,
            h % 4 == 3 ? tau / 2 : 0};
        case 4: return {h == 1 ? .7 : aperture * (.15 + .85 * std::abs(std::sin(h * 2.39996))) / std::sqrt(double(h)),
            h * .61 * morph};
        case 5: return {h == 1 ? 1 : aperture * std::abs(std::sin(h * (1.2 + morph * 1.8))) / h, 0};
        case 6: return {(h & 1) ? aperture / std::pow(h, .9) : .04 * aperture / h, 0};
        default: return {h == 1 ? .8 : aperture * std::pow(std::abs(std::cos(h * (1.618 + morph))), 3) / std::sqrt(double(h)),
            h * .33};
    }
}
}

ResonPatch ResonPatch::prepare(const int* words, int rate) {
    const auto& body = bodies[std::clamp(words[0], 0, 7)];
    float ring = float(std::clamp(words[1], 10, 2400));
    float damp = percent(words[2]), brightness = percent(words[3]);
    float position = percent(words[5]), stretch = .01f * std::clamp(words[7], 50, 160);
    ResonPatch patch;
    float total = 0;
    for (int i = 0; i < modes; ++i) {
        float order = float(i) / (modes - 1);
        float spot = .3f + .7f * std::abs(std::cos((i + 1) * position * float(tau / 4)));
        float level = body.weights[i] * spot * std::pow(.15f + .85f * brightness, order * 2.5f);
        float fall = pole(rate, ring * (1.f - .88f * damp * order));
        patch.mode[i] = {std::pow(body.ratios[i], stretch), level, fall};
        total += level;
    }
    float scale = 1.f / std::max(1.f, total);
    for (auto& mode : patch.mode) mode.level *= scale;
    patch.strike = percent(words[4]);
    patch.noise = percent(words[6]) * (.45f + .55f * body.noise);
    patch.noiseFall = pole(rate, std::clamp(ring * .7f, 28.f, 420.f));
    return patch;
}

TablePatch TablePatch::prepare(const int* words, int rate) {
    return {std::clamp(words[0], 0, 7), percent(words[1]), signedPercent(words[2]),
        pole(rate, float(std::clamp(words[3], 1, 2400))),
        std::exp2(float(std::clamp(words[4], -48, 48)) / 12.f) - 1.f,
        pole(rate, float(std::clamp(words[5], 1, 1500))), percent(words[6]), percent(words[7]),
        pole(rate, 180.f)};
}

TableWaves::TableWaves() {
    constexpr int harmonics = 1 << (levels - 1);
    for (int bank = 0; bank < banks; ++bank) {
        for (int frame = 0; frame < frames; ++frame) {
            double morph = double(frame) / (frames - 1), total = 0;
            std::array<Harmonic, harmonics> spectrum;
            for (int h = 1; h <= harmonics; ++h) {
                spectrum[h - 1] = harmonic(bank, h, morph);
                total += spectrum[h - 1].amp;
            }
            double scale = 1.0 / std::max(1.0, total * .72);
            auto& shape = waves_[bank][frame];
            for (int i = 0; i < size; ++i) {
                double sum = 0;
                int level = levels - 1, boundary = 1;
                for (int h = 1; h <= harmonics; ++h) {
                    const auto& tone = spectrum[h - 1];
                    sum += tone.amp * std::sin(tau * h * i / size + tone.phase);
                    if (h == boundary) {
                        shape[level--][i] = float(sum * scale);
                        boundary *= 2;
                    }
                }
            }
            for (auto& cycle : shape) cycle[size] = cycle[0];
        }
    }
}

const TableWaves& TableWaves::get() {
    static const TableWaves waves;
    return waves;
}

float TableWaves::detail(float step) {
    return std::clamp(std::log2(std::max(1.f, step * (1 << (levels - 1)) / .21f)), 0.f, float(levels - 1));
}

float TableWaves::read(int bank, float phase, float shape, float detail) const {
    float at = phase * size, morph = std::clamp(shape, 0.f, 1.f) * (frames - 1);
    int i = std::min(int(at), size - 1), frame = std::min(int(morph), frames - 2);
    int level = std::min(int(detail), levels - 2);
    const auto readFrame = [&](int f, int l) {
        const auto& cycle = waves_[bank][f][l];
        return mix(cycle[i], cycle[i + 1], at - i);
    };
    float a = mix(readFrame(frame, level), readFrame(frame + 1, level), morph - frame);
    float b = mix(readFrame(frame, level + 1), readFrame(frame + 1, level + 1), morph - frame);
    return mix(a, b, detail - level);
}
}
