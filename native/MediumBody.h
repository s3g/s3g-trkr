// Native adaptation of ROUT's shared waveguide prism and modal surface.
#pragma once
#include "MediumMaterials.h"
#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>

namespace trkr {
class MediumBody {
    static constexpr int size = 1024, mask = size - 1, count = 6, modes = 8;
    static constexpr float tau = 6.28318530718f;
    static constexpr int ends[9][2] = {{0, 1}, {1, 2}, {2, 0}, {3, 4}, {4, 5}, {5, 3}, {0, 3}, {1, 4}, {2, 5}};
    static constexpr float lengths[] = {.83f, 1.05f, 1.31f, .91f, 1.13f, 1.41f, 1.04f, 1.26f, .93f};
    static constexpr float ratio[] = {1, 1.23f, 1.47f, 1.72f, 2.08f, 2.41f};
    static constexpr float x[] = {.18f, .49f, .82f, .20f, .55f, .79f}, y[] = {.26f, .32f, .24f, .75f, .70f, .74f};
    static constexpr int left[] = {3, 0, 1, 4, 5, 2}, right[] = {1, 2, 5, 0, 3, 4};
    static constexpr int vertex[] = {0, 2, 3, 5};
    using Stereo = std::array<float, 2>;
    // Four playable junctions and two passive junctions share the same bidirectional prism.
    struct Point {
        std::array<int, 9> bankTone{};
        std::array<int, 9> tone{124, 760, 40, 65, 56, 76, 28, 42, 6};
        float phase = 1, step = 0, force = 0, grain = 0, impact = 0, previous = 0;
        float incoming = 0, outgoing = 0, pressure = 0, low = 0, radiation = 0, modal = 0;
        float contacts[modes]{}, pickup[2][modes]{};
        uint32_t noise = 1;
        Stereo dc{}, signal{};
        void excite() {
            if (phase >= 1) {
                impact = previous = 0;
                return;
            }
            noise ^= noise << 13;
            noise ^= noise >> 17;
            noise ^= noise << 5;
            const float white = (noise >> 8) * (2.f / 0xffffff) - 1.f;
            impact = force * (4 * phase * (1 - phase)) * ((1 - 2 * phase) * .69f + grain * white) +
                     previous * (1 - std::min(1.f, phase * 12));
            phase += step;
        }
    };
    struct Tap {
        int whole = 0;
        float length = 0, coefficient = 0, input = 0, output = 0;
        void set(float delay, float initial) {
            whole = int(delay);
            length = delay;
            const float rest = delay - whole;
            coefficient = (1 - rest) / (1 + rest);
            input = output = initial;
        }
        float read(const std::array<float, size> &line, int write) {
            const float v = line[(write - whole) & mask];
            if (length - whole < .0005f)
                return v;
            output = coefficient * (v - output) + input;
            input = v;
            return output;
        }
    };
    struct Path {
        std::array<float, size> line{};
        Tap current{}, next{};
        float goal = 0, blend = 1, low = 0, cutoff = 0, gain = 0, targetCutoff = 0, targetGain = 0, incoming = 0;
        void tune(float delay, float length, const Point &source, int rate, bool reset) {
            goal = delay;
            float hz = 20000 * std::pow(.04f, source.tone[2] * length * .0085f);
            targetCutoff = -std::expm1(-tau * std::min(hz, rate * .45f) / rate);
            targetGain = std::exp(-6907.755f * delay / (rate * std::max(1, source.tone[1])));
            if (reset) {
                current.set(delay, 0);
                line.fill(0);
                low = 0;
                gain = targetGain;
                cutoff = targetCutoff;
                blend = 1;
            }
        }
        float read(int write, float slew, float fade) {
            if (blend == 1 && current.length != goal) {
                next.set(goal, line[(write - int(goal)) & mask]);
                blend = 0;
            }
            float v = current.read(line, write);
            if (blend < 1) {
                v += blend * blend * (3 - 2 * blend) * (next.read(line, write) - v);
                blend = std::min(1.f, blend + fade);
                if (blend == 1)
                    current = next;
            }
            cutoff += slew * (targetCutoff - cutoff);
            gain += slew * (targetGain - gain);
            low += cutoff * (v - low);
            return incoming = low * gain;
        }
    };
    struct Mode {
        float real = 0, imag = 0, cosine = 0, sine = 0, efficiency = 0, weight = 0;
        float targetCos = 0, targetSin = 0, targetEfficiency = 0, targetWeight = 0;
    };
    std::array<Point, count> points{};
    Path paths[9][2]{};
    Mode modal[modes]{};
    int rate = 48000, write = 0, material = 6;
    int64_t last = -2;
    float waveEnergy = 0, slew = 0, fade = 0, dcSlew = 0, radiationSlew = 0, energySlew = 0;
    uint32_t ticket[4]{};
    static float shape(int k, float px, float py) {
        const float phase = (k & 1) * .25f, order = k / 2 + 2;
        return .70710678f * (std::cos(tau * (order * px + phase)) + std::cos(tau * (order * py + phase + .25f)));
    }
    void tune(bool reset) {
        float root = 0, decay = 0, damping = 0;
        for (auto &p : points) {
            root += p.tone[0];
            decay += p.tone[1];
            damping += p.tone[2];
        }
        root /= count;
        decay *= .001f / count;
        damping *= .01f / count;
        for (int e = 0; e < 9; ++e) {
            const int a = ends[e][0], b = ends[e][1];
            const float delay =
                std::clamp(rate * lengths[e] * .125f *
                               (1 / (ratio[a] * points[a].tone[0]) + 1 / (ratio[b] * points[b].tone[0])),
                           3.f, float(mask));
            paths[e][0].tune(delay, lengths[e], points[a], rate, reset);
            paths[e][1].tune(delay, lengths[e], points[b], rate, reset);
        }
        const auto &m = mediumMaterials[material];
        for (int k = 0; k < modes; ++k) {
            auto &v = modal[k];
            const int pair = k / 2;
            float hz = m.ratios[k] * root, angle = tau * hz / rate;
            float duration = decay * std::sqrt(m.decay / 8) * m.decayWeight[pair] /
                             std::pow(1 + pair * (.6f + damping * 2.1f), m.falloff + damping * .52f);
            float radius = std::exp(-6.907755f / (std::max(.015f, duration) * rate));
            v.targetCos = std::cos(angle) * radius;
            v.targetSin = std::sin(angle) * radius;
            v.targetEfficiency = std::pow(hz / (hz + m.corner), m.radiation);
            v.targetWeight = m.spectralWeight[pair];
            if (reset) {
                v.real = v.imag = 0;
                v.cosine = v.targetCos;
                v.sine = v.targetSin;
                v.efficiency = v.targetEfficiency;
                v.weight = v.targetWeight;
            }
        }
    }
    static float guard(float v) {
        const float over = std::abs(v) - 1;
        return over <= 0 ? v : std::copysign(1 + over / (1 + over), v);
    }
    void tick() {
        for (auto &p : points)
            p.incoming = 0;
        float power = 0;
        for (int e = 0; e < 9; ++e)
            for (int d = 0; d < 2; ++d) {
                float v = paths[e][d].read(write, slew, fade);
                points[ends[e][1 - d]].incoming += v;
                power += v * v;
            }
        if ((write & 7) == 0)
            waveEnergy += energySlew * (power - waveEnergy);
        for (auto &p : points) {
            p.excite();
            p.pressure = p.incoming * (2.f / 3);
            p.outgoing = p.pressure * (p.tone[3] * .01f) + p.impact * .57735027f;
            p.pressure += p.impact * .48f;
            p.low += radiationSlew * (p.pressure - p.low);
        }
        for (int e = 0; e < 9; ++e)
            for (int d = 0; d < 2; ++d)
                paths[e][d].line[write] = guard(points[ends[e][d]].outgoing - paths[e][1 - d].incoming);
        float radiated[modes];
        for (int k = 0; k < modes; ++k) {
            auto &m = modal[k];
            float force = 0;
            for (auto &p : points)
                force += p.impact * p.contacts[k];
            m.cosine += slew * (m.targetCos - m.cosine);
            m.sine += slew * (m.targetSin - m.sine);
            m.efficiency += slew * (m.targetEfficiency - m.efficiency);
            m.weight += slew * (m.targetWeight - m.weight);
            float r = m.real;
            m.real = m.cosine * r - m.sine * m.imag;
            m.imag = m.cosine * m.imag + m.sine * r + force * .11f;
            if (std::abs(m.real) + std::abs(m.imag) > 1.5f) {
                m.real *= .985f;
                m.imag *= .985f;
            }
            radiated[k] = -m.imag * m.efficiency - m.real;
        }
        for (int i : vertex) {
            auto &p = points[i];
            p.modal += slew * (p.tone[7] * .01f - p.modal);
            p.radiation += slew * (p.tone[6] * .01f - p.radiation);
            float surfaces[2] {};
            for (int k = 0; k < modes; ++k) {
                const auto &m = modal[k];
                const float mode = m.real + p.radiation * radiated[k];
                for (int ch = 0; ch < 2; ++ch)
                    surfaces[ch] += p.pickup[ch][k] * m.weight * mode;
            }
            for (int ch = 0; ch < 2; ++ch) {
                const auto &neighbour = points[ch ? right[i] : left[i]];
                float wave =
                    (p.pressure - p.radiation * p.low + .62f * (neighbour.pressure - p.radiation * neighbour.low)) *
                    (.79f + (ch ? 1 : -1) * (x[i] - .5f));
                float sample = wave + p.modal * (surfaces[ch] - wave);
                p.dc[ch] += dcSlew * (sample - p.dc[ch]);
                p.signal[ch] = sample - p.dc[ch];
            }
        }
        write = (write + 1) & mask;
    }

public:
    void prepare(int sampleRate) {
        rate = sampleRate;
        slew = 200.f / rate;
        fade = 125.f / rate;
        dcSlew = 75.f / rate;
        radiationSlew = -std::expm1(-tau * 1200 / rate);
        energySlew = -std::expm1(-8.f / (.008f * rate));
        last = -2;
    }
    void clear() { last = -2; }
    uint32_t strike(int lane, const int *tone, const std::array<const int *, 4> &bank, float velocity, float px,
                    float py, uint32_t seed, int64_t frame) {
        const bool reset = last < frame - 1 || last > frame;
        if (reset) {
            write = 0;
            waveEnergy = 0;
            points = {};
            last = frame - 1;
            for (int i = 0; i < count; ++i) {
                auto &p = points[i];
                for (int ch = 0; ch < 2; ++ch)
                    for (int k = 0; k < modes; ++k)
                        p.pickup[ch][k] = (k < 2 ? .14f : 0.f) +
                                          .46f * shape(k, x[i] + (ch ? .09f : -.09f), y[i]) / (1 + .24f * k);
            }
        }
        bool changed = reset;
        const int i = vertex[lane];
        for (int l = 0; l < 4; ++l) {
            auto &p = points[vertex[l]];
            // A new hit on a neighbouring lane preserves the prior strike's locks.
            const int *settings = bank[l];
            const bool edited = settings && !std::equal(settings, settings + 9, p.bankTone.begin());
            if (edited)
                std::copy_n(settings, 9, p.bankTone.begin());
            if (l == lane)
                settings = tone;
            else if (!edited)
                continue;
            if (!std::equal(settings, settings + 9, p.tone.begin())) {
                std::copy_n(settings, 9, p.tone.begin());
                changed = true;
            }
        }
        auto &p = points[i];
        if (p.tone[7] && material != p.tone[8]) {
            material = std::clamp(p.tone[8], 0, 15);
            changed = true;
        }
        if (changed)
            tune(reset);
        if (reset)
            for (auto &q : points) {
                q.radiation = q.tone[6] * .01f;
                q.modal = q.tone[7] * .01f;
            }
        float pending = 0, modalPower = 0, blend = p.tone[7] * .01f;
        for (auto &q : points)
            if (&q != &p && q.phase < 1) {
                float f = q.force * (1 - q.phase);
                pending += f * f;
                blend = std::max(blend, q.tone[7] * .01f);
            }
        for (auto &m : modal)
            modalPower += m.real * m.real + m.imag * m.imag;
        const float excess =
            std::max(0.f, std::max(waveEnergy / .16f, modalPower * blend / .65f) + .65f * pending - 1);
        const float hard = p.tone[4] * .01f;
        p.step = 1 / std::max(1.f, rate * (.0058f - .0051f * hard));
        p.grain = .14f + .76f * hard;
        p.force = p.tone[5] * .009f * velocity / std::sqrt(1 + excess * excess);
        p.previous = p.impact;
        p.phase = 0;
        p.noise = seed | 1;
        for (int k = 0; k < modes; ++k)
            p.contacts[k] =
                (k < 2 ? .21f : 0.f) + (.20f / (1 + k * .16f)) * shape(k, std::clamp(x[i] + px * .12f, 0.f, 1.f),
                                                                       std::clamp(y[i] + py * .12f, 0.f, 1.f));
        return ++ticket[lane];
    }
    Stereo read(int lane, uint32_t voice, int64_t frame, Stereo &lastSample) {
        if (voice != ticket[lane]) {
            for (auto &s : lastSample)
                s *= 1 - fade;
        } else {
            if (last != frame) {
                tick();
                last = frame;
            }
            lastSample = points[vertex[lane]].signal;
        }
        return lastSample;
    }
};
} // namespace trkr
