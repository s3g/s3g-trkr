#pragma once

#include <array>

namespace trkr {
class PriorityDuck {
public:
    enum Control { Key, Depth, Threshold, Attack, Hold, Release, Hpf, Knee, Route, controls };
    static constexpr int parts = 4;
    using Stereo = std::array<float, 2>;

    void prepare(int rate);
    void resetDetector();
    void configure(const int* words);
    void process(const std::array<Stereo, parts>& strips);

    Stereo keySignal(const std::array<Stereo, parts>& strips) const;
    float detect(const Stereo& input);
    void follow(float target, const PriorityDuck& dynamics);
    bool running() const { return running_; }
    float gain(int part) const { return float(gain_[part]); }
    float sendGain(int part) const { return 1.f + sendMix_ * (gain(part) - 1.f); }
    int reductionTenths() const;

private:
    std::array<int, controls> params_ {};
    std::array<float, parts> weights_ {};
    std::array<double, parts> gain_ {1, 1, 1, 1};
    std::array<int, parts> hold_ {};
    Stereo hpfInput_ {}, hpfOutput_ {};
    int rate_ = 48000, key_ = 0, holdFrames_ = 0;
    bool configured_ = false, running_ = false;
    float depth_ = 0, threshold_ = -24, knee_ = 0, lowerLevel_ = 0;
    float envelope_ = 0, attack_ = 0, release_ = 0, fast_ = 0, slow_ = 0, hpf_ = 0;
    float sendMix_ = 0, sendTarget_ = 0, sendSlew_ = 0;
};
}
