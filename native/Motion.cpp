#include "Engine.h"

#include <algorithm>
#include <cmath>

namespace trkr {
namespace {
using Motion = MotionRead;

double wrap(double x) { return x - std::floor(x); }
float smooth(float x) { return x * x * (3 - 2 * x); }
float edge(float x) { return smooth(std::clamp(x, 0.f, 1.f)); }

float seeded(uint32_t seed) {
    return float(s3g_thru_table::Library::hash(seed) >> 8) / 16777215.f;
}

double trajectory(const Motion& m, double phase, uint32_t cycle) {
    const auto& p = m.patch;
    const double triangle = phase < .5 ? 2 * phase : 2 - 2 * phase;
    switch (p[Motion::Path]) {
        case 1: return 1 - phase;
        case 2: return smooth(float(triangle));
        case 3: case 5: {
            // Preserve a near-constant scan rate, with eased direction changes at the ends.
            constexpr double turn = .036;
            const double nearest = std::min(triangle, 1 - triangle);
            if (nearest >= turn) return triangle;
            const double x = nearest / turn, eased = turn * x * x * (2 - x);
            return triangle < .5 ? eased : 1 - eased;
        }
        case 6: {
            const uint32_t seed = uint32_t(p[Motion::Seed]) + cycle * 0x9e3779b9u;
            const double reach = .005 * p[Motion::Travel], jitter = .008 * p[Motion::Jitter];
            const double high = .5 + reach * (1 - jitter * seeded(seed + 0x7f4a7c15u));
            const double low = .5 - reach * (1 - jitter * seeded(seed + 0x94d049bbu));
            const double third = phase * 3;
            if (third < 1) return high * smooth(float(third));
            if (third < 2) return high + (low - high) * smooth(float(third - 1));
            return low + (1 - low) * smooth(float(third - 2));
        }
        case 7: {
            const double step = phase * 8;
            const uint32_t segment = uint32_t(step), seed = uint32_t(p[Motion::Seed]) + cycle * 8 + segment + 0x45d9f3bu;
            const double a = seeded(seed), b = seeded(seed + 1);
            const float jitter = (seeded(seed ^ 0x27d4eb2du) - .5f) * (.0024f * p[Motion::Jitter]);
            return .5 + .01 * p[Motion::Travel] * (a + (b - a) * edge(float(step - segment) + jitter) - .5);
        }
        default: return phase;
    }
}

float motor(const Motion& m) {
    const double phase = double(m.motorFrame) / m.motorLength;
    const double symmetry = .01 * m.patch[Motion::MotorSymmetry];
    float ramp = float(phase < symmetry ? phase / symmetry : (1 - phase) / (1 - symmetry));
    switch (m.patch[Motion::MotorShape]) {
        case 0: return ramp;
        case 2: return edge(ramp * 8);
        case 3: return ramp * ramp;
        case 4: return edge(ramp * 2);
        default: return smooth(ramp);
    }
}
}

void Engine::prepareMotion(Voice& voice, const Group& config, int start, int end) {
    auto& m = voice.fullSynth.emplace<MotionRead>();
    const auto& patch = config.extendedTone;
    std::copy_n(patch.begin(), Motion::words, m.patch.begin());
    for (const auto field : {Motion::Sound, Motion::Path}) m.patch[field] = std::clamp(m.patch[field], 0, 7);
    const int available = std::max(1, end - start);
    m.regionStart = start;
    m.regionEnd = end;
    m.width = std::clamp(.01 * m.patch[Motion::FieldWidth] * available, 1., double(available));
    m.center = std::clamp(start + .01 * m.patch[Motion::Locus] * available, start + m.width / 2, end - m.width / 2);
    m.sourceStep = std::max(.001, std::abs(voice.speed) * .01 * m.patch[Motion::Speed]);
    const bool returnPath = m.patch[Motion::Path] == 2 || m.patch[Motion::Path] == 3 || m.patch[Motion::Path] == 5;
    m.phaseStep = std::min(.45, .01 * m.patch[Motion::PathRate] *
        (m.patch[Motion::RateBasis] ? 1. / rate_ : m.sourceStep / (m.width * (returnPath ? 2 : 1))));
    m.joinFrames = std::max(rate_ / 400, rate_ * m.patch[Motion::Join] / 5000);
    m.packetLength = std::max(1, 100 * rate_ / std::max(1, m.patch[Motion::PacketRate]));
    m.motorLength = std::max(1, 100 * rate_ / std::max(1, m.patch[Motion::MotorRate]));
    m.motorFrame = m.motorLength * std::clamp(m.patch[Motion::MotorSymmetry], 5, 95) / 100 / 2;
    voice.start = start;
    voice.end = end;
    voice.position = m.center - .5 * m.width;
}

std::array<float, 2> Engine::playMotion(Voice& v) {
    auto& m = std::get<MotionRead>(v.fullSynth);
    const auto& p = m.patch;
    const auto& source = *v.sample;
    const bool reverse = v.speed < 0;
    const double phase = reverse ? std::min(1 - 1e-10, 1 - m.phase) : m.phase;
    const double next = wrap(phase + (reverse ? -m.phaseStep : m.phaseStep));
    const double low = m.center - m.width * .5, high = low + m.width;
    const double scan = std::min(high - 1., low + trajectory(m, phase, m.cycle) * m.width);
    const int path = p[Motion::Path];
    const bool crossedSeam = reverse ? next > phase : next < phase;
    const bool backward = path == 0 || path == 1 || path == 4 ? (path == 1) != reverse
        : crossedSeam && m.initialized ? m.backwards : trajectory(m, next, m.cycle) < trajectory(m, phase, m.cycle);
    const bool turned = m.initialized && backward != m.backwards;
    m.backwards = backward;
    const float duty = std::clamp(.01f * p[Motion::Duty], .02f, .98f);
    std::array<float, 2> out {};
    if (p[Motion::Sound] < 3) {
        out = sampleFrame(source, scan, m.regionEnd, m.sourceStep);
        v.position = scan;
        if ((path == 0 || path == 1 || path == 4 || path == 6) && m.phaseStep > 0) {
            const double join = std::clamp(m.phaseStep * m.joinFrames, .001, .22);
            if (m.phase >= 1 - join) {
                const float blend = edge(float((m.phase - 1 + join) / join));
                const double head = trajectory(m, reverse ? 1 - 1e-10 : 0, m.cycle + 1);
                double newCenter = m.center;
                if (path == 4 && m.regionEnd - m.regionStart > m.width) {
                    const double limit = m.regionEnd - m.regionStart - m.width;
                    const double start = m.regionStart + .5 * m.width;
                    newCenter = start + wrap((m.center - start + .01 * p[Motion::Step] * (m.regionEnd - m.regionStart)) / limit) * limit;
                }
                const double joined = newCenter - m.width * .5 + std::min(m.width - 1., head * m.width);
                const auto other = sampleFrame(source, joined, m.regionEnd, m.sourceStep);
                for (int ch = 0; ch < 2; ++ch) out[ch] += blend * (other[ch] - out[ch]);
            }
        }
        float gain = 1;
        if (path == 5) {
            const float distance = float(std::min({phase, std::abs(.5 - phase), 1 - phase}));
            gain = edge(distance / std::max(.005f, .0004f * p[Motion::Join])) * (phase < .5 ? 1 : -1);
        }
        if (p[Motion::Sound]) {
            const float packet = (float(m.packetFrame) / m.packetLength) / duty;
            const float shape = packet >= 1 ? 0 : smooth(std::max(0.f, 1.f - std::abs(2 * packet - 1)));
            gain *= 1 + .01f * p[Motion::Join] * (shape - 1);
            if (p[Motion::Sound] == 2) gain *= motor(m);
        }
        for (auto& ch : out) ch *= gain;
    } else {
        const int trigger = p[Motion::Trigger], sound = p[Motion::Sound];
        const int layers = p[Motion::Overlap] ? std::clamp(p[Motion::Layers], 1, 4) : 1;
        const bool event = !m.initialized || (trigger == 0 && v.age >= m.nextEvent)
            || (trigger == 1 && m.packetFrame == 0) || (trigger == 2 && turned);
        if (event) {
            const int repeats = std::clamp(p[Motion::Repeats], 1, 16);
            const double interval = std::clamp(.01 * p[Motion::EventRate] * std::exp2(
                std::clamp(.01 * p[Motion::Curve] * m.eventIndex, -3., 3.)), .03125, 640.);
            m.nextEvent = v.age + std::max(1, int(rate_ / interval));
            auto& segment = m.segments[m.slot++ % layers];
            if (segment.age < segment.frames && layers == 1) {
                m.tail = m.last;
                m.fade = std::max(1, rate_ / 400);
            }
            if (!m.initialized) m.eventAnchor = scan;
            double center = scan, span = m.width;
            const uint32_t seed = uint32_t(p[Motion::Seed]) + uint32_t(m.slot) * 0x9e3779b9u;
            if (sound == 3 || sound == 4) center = m.center;
            if (sound == 3) span *= 1 - (1 - duty) * m.eventIndex / std::max(1, repeats - 1);
            if (sound == 5 || sound == 7) center = p[Motion::EventStep] ? m.eventAnchor : scan;
            if (sound == 6) {
                center = low + seeded(seed + 10) * m.width;
                span = std::min(span, duty * m.sourceStep * rate_ / interval);
            }
            span = std::clamp(span, 1., m.width);
            segment.start = int(std::clamp(center - span * .5, low, high - span));
            segment.end = std::min(m.regionEnd, std::max(segment.start + 1, int(segment.start + span)));
            const double scatter = std::exp2((2 * seeded(seed + 20) - 1) * p[Motion::PitchScatter] / 120.);
            segment.speed = (backward ? -1 : 1) * m.sourceStep * scatter;
            segment.position = backward ? segment.end - 1 : segment.start;
            segment.age = 0;
            segment.frames = std::max(1, int((segment.end - segment.start) / std::max(.001, std::abs(segment.speed))));
            segment.gain = sound == 3 ? std::pow(1.f - .01f * p[Motion::LevelVariation], m.eventIndex)
                : 1.f - .01f * p[Motion::LevelVariation] * seeded(seed + 15);
            m.eventIndex = (m.eventIndex + 1) % repeats;
            if (sound == 5 || (sound == 7 && m.eventIndex == 0))
                m.eventAnchor = low + m.width * wrap((m.eventAnchor - low
                    + (m.regionEnd - m.regionStart) * .01 * p[Motion::EventStep]) / m.width);
        }
        float sum = 0;
        for (auto& segment : m.segments) {
            if (segment.age >= segment.frames) continue;
            int join = std::max(1, std::min(m.joinFrames, segment.frames / 4));
            float gain = segment.gain * edge(float(std::min(segment.age, segment.frames - segment.age)) / join);
            auto stereo = sampleFrame(source, segment.position, segment.end, segment.speed);
            for (int ch = 0; ch < 2; ++ch) out[ch] += stereo[ch] * gain;
            sum += gain;
            if (&segment == &m.segments[(m.slot - 1) % layers]) v.position = segment.position;
            segment.position += segment.speed;
            ++segment.age;
        }
        if (sum > 1) for (auto& ch : out) ch /= sum;
        if (m.fade > 0) {
            const float amount = edge(float(m.fade--) / std::max(1, rate_ / 400));
            for (int ch = 0; ch < 2; ++ch) out[ch] = out[ch] * (1 - amount) + m.tail[ch] * amount;
        }
        m.last = out;
    }
    m.phase += m.phaseStep;
    if (m.phase >= 1) {
        m.phase -= 1;
        ++m.cycle;
        if (p[Motion::Path] == 4 && m.regionEnd - m.regionStart > m.width) {
            const double start = m.regionStart + .5 * m.width, range = m.regionEnd - m.regionStart - m.width;
            m.center = start + range * wrap((m.center - start + .01 * p[Motion::Step] * (m.regionEnd - m.regionStart)) / range);
        }
    }
    if (++m.packetFrame >= m.packetLength) {
        m.packetFrame = 0;
        const float jitter = (2 * seeded(uint32_t(p[Motion::Seed]) ^ uint32_t(v.age)) - 1) * p[Motion::Jitter] * .005f;
        m.packetLength = std::max(1, int(100 * rate_ / ((1 + jitter) * std::max(1, p[Motion::PacketRate]))));
    }
    if (++m.motorFrame >= m.motorLength) m.motorFrame = 0;
    m.initialized = true;
    return out;
}

}
