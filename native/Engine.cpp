#include "Engine.h"

#include <algorithm>
#include <cmath>

namespace trkr {
namespace {
constexpr float tau = 6.28318530718f;
constexpr int tempo = 124;
constexpr int maxDepth = 2;
constexpr std::array<float, 6> frequencies {49, 180, 3750, 313, 94, 750};
constexpr std::array<float, 6> decays {.150f, .098f, .045f, .105f, .128f, .080f};
constexpr std::array<float, 4> pan {.50f, .54f, .63f, .38f};
}

Engine::Engine(int rate) : rate_(rate) {
    reopen(rate);
}

void Engine::reopen(int rate) {
    framesToTick_ = int(int64_t(framesToTick_) * rate / rate_);
    rate_ = rate;
    voices_ = {};
    flashes_ = {};
    pitchFade_ = std::exp(-1.f / (.024f * rate_));
    for (int i = 0; i < int(decays.size()); ++i) {
        decay_[i] = std::exp(-1.f / (decays[i] * rate_));
        pitchStep_[i] = tau * frequencies[i] / rate_;
    }
}

void Engine::configure(const int* words) {
    for (int lane = 0; lane < laneCount; ++lane) {
        auto& config = lanes_[lane];
        auto* values = words + lane * settingsPerLane;
        for (int column = 0; column < 3; ++column) {
            config.length[column] = std::clamp(values[column], 1, maxRows);
            config.masks[column] = values[column + 3] & 0xffff;
        }
        config.model = std::clamp(values[6], 0, 5);
        config.gain = std::clamp(values[7], 0, 100);
        for (int target = 0; target < laneCount; ++target) {
            config.routes[target].chance = std::clamp(values[8 + target * 2], 0, 100);
            config.routes[target].span = std::clamp(values[9 + target * 2], 1, 16);
        }
    }
}

int Engine::row(int lane, int column) const {
    return int(std::max<int64_t>(tick_, 0) % lanes_[lane].length[column]);
}

uint32_t Engine::random(uint32_t& seed) {
    seed ^= seed << 13;
    seed ^= seed >> 17;
    seed ^= seed << 5;
    return seed;
}

void Engine::schedule(int source, int destination, int span, int depth) {
    const auto targetTick = tick_ + span;
    Arrival* empty = nullptr;
    for (auto& arrival : pending_) {
        if (arrival.tick < 0 && empty == nullptr) empty = &arrival;
        if (arrival.tick == targetTick && arrival.lane == destination) {
            if (arrival.depth > depth) arrival = {targetTick, destination, source, depth};
            return;
        }
    }
    if (empty) *empty = {targetTick, destination, source, depth};
}

void Engine::fire(int lane, int source, int depth, int kind, bool travel) {
    const auto& config = lanes_[lane];
    const bool accent = config.masks[1] & (1 << row(lane, 1));
    auto& pair = voices_[lane];
    auto& voice = pair[pair[0].envelope <= pair[1].envelope ? 0 : 1];
    voice = {};
    voice.model = config.model;
    voice.envelope = (accent ? .24f : .17f) * (kind == 2 ? .76f : 1.f);
    voice.pitchEnvelope = 1.f;
    voice.noise = uint32_t(frame_) ^ (0x9e3779b9u + lane);
    if (voice.noise == 0) voice.noise = 1;
    flashes_[lane] = {row(lane, 0), source, kind, frame_ + rate_ / 7};

    if (!travel || depth >= maxDepth) return;
    for (int target = 0; target < laneCount; ++target) {
        const auto route = config.routes[target];
        const bool enabled = config.masks[2] & (1 << row(lane, 2));
        const bool bridged = bridge_ == 1 + lane * laneCount + target;
        if (bridged || (enabled && route.chance > 0 &&
            int(random(probabilitySeed_) % 100u) < route.chance + chanceOffset_)) {
            schedule(lane, target, bridged ? 1 : route.span, depth + 1);
        }
    }
}

void Engine::step(int pads) {
    ++tick_;
    for (int lane = 0; lane < laneCount; ++lane) {
        const bool planted = pads & (1 << lane);
        const bool authored = lanes_[lane].masks[0] & (1 << row(lane, 0));
        Arrival due;
        for (auto& arrival : pending_) {
            if (arrival.tick == tick_ && arrival.lane == lane) {
                due = arrival;
                arrival.tick = -1;
                break;
            }
        }
        if (planted || authored) fire(lane, lane, 0, planted ? 3 : 1, true);
        else if (due.tick >= 0) fire(lane, due.source, due.depth, 2, true);
    }
}

float Engine::renderVoice(Voice& voice) {
    if (voice.envelope < .000015f) return 0;
    const uint32_t bits = random(voice.noise);
    const float noise = float(bits >> 8) * (2.f / 16777216.f) - 1.f;
    voice.lowNoise += .19f * (noise - voice.lowNoise);
    const float high = noise - voice.lowNoise;
    const float click = voice.age < rate_ / 300
        ? (1.f - 300.f * voice.age / rate_) * high : 0;
    const int model = voice.model;
    if ((voice.age & 31) == 0) {
        const float step = pitchStep_[model] *
            (1.f + voice.pitchEnvelope * (model == 0 ? 3.4f : .50f));
        voice.stepSine = std::sin(step);
        voice.stepCosine = std::cos(step);
    }
    const float sine = voice.sine;
    voice.sine = sine * voice.stepCosine + voice.cosine * voice.stepSine;
    voice.cosine = voice.cosine * voice.stepCosine - sine * voice.stepSine;
    voice.phase += pitchStep_[model] * .712f;
    if (voice.phase >= tau) voice.phase -= tau;
    const float square = voice.phase < tau * .5f ? 1.f : -1.f;
    float sound;
    switch (model) {
        case 0: sound = .92f * sine + .19f * click; break;
        case 1: sound = .32f * sine * voice.pitchEnvelope + .76f * noise; break;
        case 2: sound = .76f * high + .18f * sine * square; break;
        case 3: sound = .71f * sine * square + .21f * high; break;
        case 4: sound = .92f * sine + .16f * click; break;
        default: {
            const int period = std::max(1, rate_ / 100);
            const float spread = voice.age < 3 * period
                ? .22f + .78f * (1.f - float(voice.age % period) / period) : .33f;
            sound = spread * (.68f * high + .32f * voice.lowNoise);
        }
    }
    const float ramp = std::min(1.f, float(voice.age) / std::max(1, rate_ / 2200));
    const float sample = sound * ramp * voice.envelope;
    voice.envelope *= decay_[model];
    voice.pitchEnvelope *= pitchFade_;
    ++voice.age;
    return sample;
}

void Engine::render(int16_t* stereo, int frames, bool playing, int pads,
                    int chanceOffset, int bridge, int64_t* display) {
    playing_ = playing;
    chanceOffset_ = chanceOffset;
    bridge_ = bridge;
    for (int i = 0; i < frames; ++i, ++frame_) {
        if (playing && framesToTick_ == 0) {
            step(pads);
            // Round absolute boundaries so fractional step lengths cannot accumulate drift.
            const int64_t unit = int64_t(rate_) * 60;
            constexpr int divisor = tempo * 4;
            framesToTick_ = int(((tick_ + 1) * unit + divisor / 2) / divisor -
                (tick_ * unit + divisor / 2) / divisor);
        } else if (pads != 0) {
            for (int lane = 0; lane < laneCount; ++lane)
                if (pads & (1 << lane)) fire(lane, lane, 0, 3, playing);
        }
        pads = 0;
        if (playing) --framesToTick_;

        float left = 0, right = 0;
        for (int lane = 0; lane < laneCount; ++lane) {
            const float mono = (renderVoice(voices_[lane][0]) + renderVoice(voices_[lane][1]))
                * (lanes_[lane].gain / 100.f);
            left += mono * (1.f - pan[lane]);
            right += mono * pan[lane];
        }
        stereo[i * 2] = int16_t(std::clamp(left, -1.f, 1.f) * 32767.f);
        stereo[i * 2 + 1] = int16_t(std::clamp(right, -1.f, 1.f) * 32767.f);
    }
    describe(display);
}

void Engine::describe(int64_t* display) const {
    display[0] = (tick_ + 1) | (int64_t(playing_) << 48);
    int count = 0;
    for (const auto& item : pending_) count += item.tick >= 0;
    display[1] = count;
    for (int lane = 0; lane < laneCount; ++lane) {
        int64_t value = row(lane, 0) | (row(lane, 1) << 4) | (row(lane, 2) << 8);
        const auto& flash = flashes_[lane];
        if (flash.expires > frame_)
            value |= (flash.row << 12) | (flash.kind << 16) | (flash.source << 18);
        int64_t next = 17;
        int source = 0;
        for (const auto& arrival : pending_) {
            if (arrival.tick >= 0 && arrival.lane == lane && arrival.tick - tick_ < next) {
                next = arrival.tick - tick_;
                source = arrival.source;
            }
        }
        if (next <= 16) {
            const int future = int((tick_ + next) % lanes_[lane].length[0]);
            value |= (future << 20) | (1 << 24) | (source << 25);
        }
        display[lane + 2] = value;
    }
}

}
