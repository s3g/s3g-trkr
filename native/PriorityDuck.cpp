#include "PriorityDuck.h"

#include <algorithm>
#include <cmath>

namespace trkr {
namespace {
constexpr float tau = 6.28318530718f;
float dbGain(float db) { return std::pow(10.f, db * .05f); }
float coefficient(float milliseconds, int rate) {
    return 1.f - std::exp(-1000.f / (rate * milliseconds));
}
}

void PriorityDuck::prepare(int rate) {
    rate_ = rate;
    key_ = -1;
    gain_.fill(1.f);
    hold_ = {};
    hpfInput_ = hpfOutput_ = {};
    envelope_ = 0;
    fast_ = coefficient(2.f, rate_);
    slow_ = coefficient(80.f, rate_);
    sendSlew_ = coefficient(8.f, rate_);
    running_ = configured_ = false;
}

void PriorityDuck::configure(const int* words) {
    if (configured_ && std::equal(params_.begin(), params_.end(), words)) return;
    std::copy_n(words, params_.size(), params_.begin());
    configured_ = true;
    depth_ = float(std::clamp(params_[Depth], 0, 24));
    const int key = depth_ > 0.f ? std::clamp(params_[Key], 0, parts) - 1 : -1;
    if (key != key_) {
        key_ = key;
        envelope_ = 0;
        hpfInput_ = hpfOutput_ = {};
        hold_ = {};
    }
    threshold_ = float(std::clamp(params_[Threshold], -60, 0));
    knee_ = float(std::clamp(params_[Knee], 0, 24));
    lowerLevel_ = dbGain(threshold_ - .5f * knee_);
    hpf_ = std::exp(-tau * std::clamp(params_[Hpf], 20, 2000) / rate_);
    attack_ = coefficient(float(std::clamp(params_[Attack], 1, 250)), rate_);
    release_ = coefficient(float(std::clamp(params_[Release], 10, 3000)), rate_);
    holdFrames_ = rate_ * std::clamp(params_[Hold], 0, 1000) / 1000;
    sendTarget_ = params_[Route] != 0 ? 1.f : 0.f;
    if (!running_) sendMix_ = sendTarget_;
    running_ = key_ >= 0 || std::any_of(gain_.begin(), gain_.end(), [](double gain) { return gain < 1.; });
}

void PriorityDuck::process(const std::array<Stereo, parts>& strips) {
    float target = 1.f;
    if (key_ >= 0) {
        float peak = 0;
        for (int ch = 0; ch < 2; ++ch) {
            const float input = strips[key_][ch];
            const float filtered = hpf_ * (hpfOutput_[ch] + input - hpfInput_[ch]);
            hpfInput_[ch] = input;
            hpfOutput_[ch] = std::abs(filtered) < 1e-18f ? 0.f : filtered;
            peak = std::max(peak, std::abs(filtered));
        }
        envelope_ += (peak - envelope_) * (peak > envelope_ ? fast_ : slow_);
        if (envelope_ < 1e-18f) envelope_ = 0;
        if (envelope_ > lowerLevel_) {
            const float over = 20.f * std::log10(envelope_) - threshold_;
            const float inside = over + .5f * knee_;
            const float excess = knee_ == 0.f || over >= .5f * knee_ ? std::max(0.f, over)
                : inside * inside / (2.f * knee_);
            // Thru uses a 4:1 response capped by the selected depth.
            target = dbGain(-std::min(depth_, .75f * excess));
        }
    }
    running_ = key_ >= 0;
    for (int part = 0; part < parts; ++part) {
        double& gain = gain_[part];
        const float wanted = part == key_ ? 1.f : target;
        if (wanted < gain) {
            gain += (wanted - gain) * attack_;
            hold_[part] = holdFrames_;
        } else if (hold_[part]) --hold_[part];
        else {
            gain += (wanted - gain) * (part == key_ ? sendSlew_ : release_);
            if (wanted == 1.f && gain > .999999f) gain = 1.f;
        }
        running_ |= gain < 1.f;
    }
    sendMix_ += (sendTarget_ - sendMix_) * sendSlew_;
}

int PriorityDuck::reductionTenths() const {
    const double minGain = *std::min_element(gain_.begin(), gain_.end());
    return minGain >= .999f ? 0 : int(std::round(-200.f * std::log10(minGain)));
}
}
