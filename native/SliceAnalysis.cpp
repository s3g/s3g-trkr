#include "SliceAnalysis.h"

#include <algorithm>
#include <array>
#include <cmath>
#include <complex>
#ifdef TRKR_USE_FLUCOMA
#include <flucoma/data/TensorTypes.hpp>
#include <flucoma/algorithms/public/MelBands.hpp>
#endif

namespace trkr {
namespace {
constexpr int size = 512, bins = size / 2 + 1, hop = 128;
constexpr float tau = 6.283185307f;

struct Spectrum {
    std::array<float, size> window {};
    std::array<int, size> reverse {};
    std::array<std::complex<float>, size / 2> twiddle {};

    Spectrum() {
        for (int i = 0; i < size; ++i) {
            window[i] = .5f - .5f * std::cos(tau * i / size);
            for (int j = i, b = 0; b < 9; ++b, j >>= 1) reverse[i] = 2 * reverse[i] + (j & 1);
            if (i < size / 2) twiddle[i] = std::polar(1.f, -tau * i / size);
        }
    }

    void magnitude(const std::vector<int16_t>& stereo, int center, int channel, std::array<float, bins>& out) const {
        std::array<std::complex<float>, size> fft {};
        int frames = int(stereo.size() / 2);
        for (int i = 0; i < size; ++i) {
            int frame = center + i - size / 2;
            if (frame >= 0 && frame < frames)
                fft[reverse[i]] = window[i] * stereo[2 * frame + channel] / 32768.f;
        }
        for (int width = 2; width <= size; width *= 2) {
            for (int base = 0; base < size; base += width) {
                for (int i = 0; i < width / 2; ++i) {
                    auto a = fft[base + i], b = fft[base + i + width / 2] * twiddle[i * size / width];
                    fft[base + i] = a + b;
                    fft[base + i + width / 2] = a - b;
                }
            }
        }
        for (int i = 0; i < bins; ++i) out[i] += std::abs(fft[i]) * .5f;
    }
};
}

std::vector<int> detectSlices(const std::vector<int16_t>& stereo, int rate, int sensitivity) {
    int frames = int(stereo.size() / 2), count = (frames + hop - 1) / hop;
    if (frames <= hop || rate < 8000 || rate > 96000) return {0};
    Spectrum spectrum;
    std::vector<float> flux(count), energy(count);
    float peak = 0;
#ifdef TRKR_USE_FLUCOMA
    constexpr int features = 26;
    fluid::Allocator allocator;
    fluid::algorithm::MelBands mel(features, size, allocator);
    mel.init(30, std::min(16000., rate * .48), features, bins, rate, size, allocator);
    fluid::RealVector magnitude(bins, allocator), bands(features, allocator);
#else
    constexpr int features = bins;
#endif
    std::array<float, features> previous {};
    for (int h = 0; h < count; ++h) {
        int frame = h * hop;
        std::array<float, bins> raw {};
        spectrum.magnitude(stereo, frame, 0, raw);
        spectrum.magnitude(stereo, frame, 1, raw);
#ifdef TRKR_USE_FLUCOMA
        for (int i = 0; i < bins; ++i) magnitude(i) = raw[i];
        mel.processFrame(magnitude, bands, false, false, false, allocator);
#endif
        float rise = 0, total = 0;
        for (int i = 0; i < features; ++i) {
#ifdef TRKR_USE_FLUCOMA
            float current = std::log1p(float(bands(i)));
#else
            float current = std::log1p(raw[i]);
#endif
            rise += std::max(0.f, current - previous[i]);
            total += current;
            previous[i] = current;
        }
        flux[h] = rise / std::max(.01f, total);
        float sum = 0;
        for (int i = std::max(0, frame - 2 * hop); i < std::min(frames, frame + 2 * hop); ++i)
            sum += std::max(std::abs(int(stereo[2 * i])), std::abs(int(stereo[2 * i + 1]))) / 32768.f;
        energy[h] = sum / (4 * hop);
        peak = std::max(peak, energy[h]);
    }
    float threshold = .73f - .60f * std::clamp(sensitivity, 0, 100) / 100.f;
    int minimum = rate / 22;
    std::vector<int> cuts {0};
    for (int h = 1; h + 1 < count && cuts.size() < 128; ++h) {
        int start = std::max(0, h * hop - hop);
        if (start < cuts.back() + minimum || start + hop > frames || energy[h] < std::max(.0002f, .015f * peak))
            continue;
        if (flux[h] >= threshold && flux[h] >= flux[h - 1] && flux[h] > flux[h + 1])
            cuts.push_back(start);
    }
    return cuts;
}
}
