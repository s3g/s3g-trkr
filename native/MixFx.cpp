#include "MixFx.h"
#include "Tempo.h"

#include <algorithm>
#include <cmath>

namespace trkr {
namespace {
constexpr float tau = 6.28318530718f;
constexpr float butterworthDamping = 1.41421356f;
constexpr float divisions[] = {.125f, .25f, .5f, .75f, 1.f, 2.f};

float coefficient(float seconds, int rate) { return 1.f - std::exp(-1.f / (seconds * rate)); }
float frequency(float hz, int rate) { return 1.f - std::exp(-tau * hz / rate); }
float unit(int value) { return .01f * std::clamp(value, 0, 100); }
float bipolar(int value) { return .01f * std::clamp(value, -100, 100); }
float softClip(float x) { return x / (1.f + std::abs(x)); }

float fold(float x) {
    const float phase = x - 4.f * std::floor((x + 2.f) * .25f);
    return std::abs(phase) <= 1.f ? phase : std::copysign(2.f - std::abs(phase), phase);
}

float shapeSample(float input, int circuit, float shape) {
    if (circuit == 1) {
        const float bias = .4f * shape;
        const float ceiling = .78f - .22f * shape;
        const float bent = input + bias;
        return std::clamp(bent, -ceiling, .91f) - bias;
    }
    const float folded = fold(input * (1.f + 2.f * shape));
    return folded * (.88f - .23f * shape) + .18f * shape * fold(folded * 3.1f);
}
float magnitude(const MixFx::Stereo& signal) { return std::max(std::abs(signal[0]), std::abs(signal[1])); }
}

void OutputHighPass::prepare(int rate) {
    *this = {};
    rate_ = rate;
    slew_ = 1.f - std::exp(-1.f / (.006f * rate_));
}

void OutputHighPass::setCutoff(int hz) {
    targetWet_ = hz > 0 ? 1.f : 0.f;
    if (hz <= 0) return;
    targetCoefficient_ = std::tan(.5f * tau * std::clamp(hz, 20, 250) / rate_);
    if (wet_ == 0.f) {
        coefficient_ = targetCoefficient_;
        updateCoefficients();
    }
}

void OutputHighPass::updateCoefficients() {
    const float g = coefficient_;
    a1_ = 1.f / (1.f + g * (g + butterworthDamping));
    a2_ = g * a1_;
    a3_ = g * a2_;
}

void OutputHighPass::process(float& left, float& right) {
    if (wet_ == 0.f && targetWet_ == 0.f) return;
    if (wet_ != targetWet_) {
        wet_ += (targetWet_ - wet_) * slew_;
        if (std::abs(wet_ - targetWet_) < .0001f) wet_ = targetWet_;
        if (wet_ == 0.f) {
            integrator1_ = integrator2_ = {};
            return;
        }
    }
    if (coefficient_ != targetCoefficient_) {
        coefficient_ += (targetCoefficient_ - coefficient_) * slew_;
        if (std::abs(coefficient_ - targetCoefficient_) < 1.e-7f) coefficient_ = targetCoefficient_;
        updateCoefficients();
    }
    left = channel(left, 0);
    right = channel(right, 1);
}

float OutputHighPass::channel(float input, int channel) {
    const float difference = input - integrator2_[channel];
    const float band = a1_ * integrator1_[channel] + a2_ * difference;
    const float low = integrator2_[channel] + a2_ * integrator1_[channel] + a3_ * difference;
    const float state1 = 2.f * band - integrator1_[channel];
    const float state2 = 2.f * low - integrator2_[channel];
    integrator1_[channel] = std::abs(state1) > 1.e-20f ? state1 : 0.f;
    integrator2_[channel] = std::abs(state2) > 1.e-20f ? state2 : 0.f;
    return input - wet_ * (butterworthDamping * band + low);
}

void MixFx::prepare(int rate) {
    rate_ = std::clamp(rate, 8000, 192000);
    memory_.resize(rate_ * 3 + 2);
    delayWrite_ = delayValid_ = delayTail_ = delayFade_ = 0;
    delayTime_ = delayNext_ = 0;
    delayLow_ = {};
    delayWet_ = 0;
    fadeFrames_ = std::max(1, rate_ / 50);
    slew_ = coefficient(.008f, rate_);
    haveReverb_ = verb_.prepare(float(rate_));
    reverbTail_ = 0;
    busTail_ = 0;
    busFast_ = busSlow_ = busWet_ = 0;
    busRoomGain_ = 1;
    inputLow_ = driveLow_ = tiltLow_ = shaperIn_ = shaperDc_ = {};
    driveSmooth_ = 1.f;
    shapeSmooth_ = 0.f;
    dcTame_ = frequency(33.f, rate_);
    fastAttack_ = coefficient(.002f, rate_);
    fastRelease_ = coefficient(.035f, rate_);
    slowAttack_ = coefficient(.034f, rate_);
    slowRelease_ = coefficient(.17f, rate_);
    busBass_ = frequency(155.f, rate_);
    busTilt_ = frequency(1500.f, rate_);
    configured_ = false;
}

void MixFx::configure(const int* words) {
    if (configured_ && std::equal(params_.begin(), params_.end(), words)) return;
    std::copy_n(words, params_.size(), params_.begin());
    configured_ = true;
    delayFeedback_ = .01f * std::clamp(params_[DelayFeedback], 0, 85);
    delayTone_ = frequency(550.f + 12500.f * unit(params_[DelayTone]), rate_);
    reverbDamp_ = 600.f + 13500.f * unit(params_[ReverbTone]);
    reverbDecay_ = rate_ * (std::clamp(params_[ReverbDecay], 2, 80) * .17f + .3f);
    circuit_ = std::clamp(params_[BusCircuit], 0, 2);
    const float drive = unit(params_[BusDrive]);
    busDrive_ = circuit_ == 0 ? 1.f + 4.f * drive : 1.f + 23.f * drive * drive;
    shape_ = unit(params_[BusShape]);
    busGlue_ = unit(params_[BusGlue]);
    busRoom_ = bipolar(params_[BusRoom]);
    busWeight_ = unit(params_[BusWeight]);
    busTone_ = bipolar(params_[BusTone]);
    setTempo(bpm_);
    beginBlock();
}

void MixFx::setTempo(int bpm) {
    bpm_ = std::clamp(bpm, minBpm, maxBpm);
    int division = std::clamp(params_[DelayDivision], 0, 5);
    delayPending_ = std::clamp(int(std::round(rate_ * 60.f * divisions[division] / bpm_)),
        1, int(memory_.size()) - 1);
    const float repeats = delayFeedback_ > .001f ? std::log(.0001f) / std::log(delayFeedback_) : 0.f;
    delayDecay_ = std::min(rate_ * 24, int(delayPending_ * (2.f + repeats)));
    if (!delayTail_) delayTime_ = delayNext_ = delayPending_;
}

void MixFx::beginBlock() {
    if (haveReverb_ && reverbTail_) configureReverb(unit(params_[ReverbReturn]));
}

void MixFx::configureReverb(float wet) {
    verb_.beginBlock(std::clamp(params_[ReverbType], 0, 1),
        .1f * std::clamp(params_[ReverbDecay], 2, 80), float(std::clamp(params_[ReverbPre], 0, 100)),
        reverbDamp_, .72f, .12f, .95f, wet);
}

MixFx::Stereo MixFx::readDelay(int lag) const {
    if (lag > delayValid_) return {};
    int index = delayWrite_ - lag;
    if (index < 0) index += int(memory_.size());
    return memory_[index];
}

MixFx::Stereo MixFx::delay(Stereo send) {
    const float target = unit(params_[DelayReturn]);
    if (magnitude(send) > 1.e-8f && target > 0) {
        if (!delayTail_) delayTime_ = delayNext_ = delayPending_;
        delayTail_ = delayDecay_;
    }
    if (!delayTail_) return {};
    if (!delayFade_ && delayTime_ != delayPending_) {
        delayNext_ = delayPending_;
        delayFade_ = fadeFrames_;
    }
    Stereo wet = readDelay(delayTime_);
    if (delayFade_) {
        Stereo next = readDelay(delayNext_);
        float fade = float(fadeFrames_ - delayFade_) / fadeFrames_;
        for (int c = 0; c < 2; ++c) wet[c] += (next[c] - wet[c]) * fade;
        if (!--delayFade_) delayTime_ = delayNext_;
    }
    for (int c = 0; c < 2; ++c) delayLow_[c] += delayTone_ * (wet[c] - delayLow_[c]);
    for (int c = 0; c < 2; ++c)
        memory_[delayWrite_][c] = send[c] + delayFeedback_ * (.25f * delayLow_[c] + .75f * delayLow_[1 - c]);
    if (++delayWrite_ == int(memory_.size())) delayWrite_ = 0;
    delayValid_ = std::min(delayValid_ + 1, int(memory_.size()) - 1);
    delayWet_ += (target - delayWet_) * slew_;
    if (!--delayTail_ || (target == 0 && delayWet_ < 1.e-6f)) {
        delayTail_ = delayValid_ = delayFade_ = 0;
        delayLow_ = {};
        delayWet_ = 0;
    }
    return {wet[0] * delayWet_, wet[1] * delayWet_};
}

MixFx::Stereo MixFx::drumBus(Stereo send) {
    const float target = unit(params_[BusReturn]);
    const float level = magnitude(send);
    if (level > 1.e-8f && target > 0) busTail_ = rate_ / 5;
    if (!busTail_) return {};
    --busTail_;
    busWet_ += (target - busWet_) * slew_;
    // Linked envelopes separate attack and body for the parallel return.
    busFast_ += (level - busFast_) * (level > busFast_ ? fastAttack_ : fastRelease_);
    busSlow_ += (level - busSlow_) * (level > busSlow_ ? slowAttack_ : slowRelease_);
    const float body = 1.f - std::clamp((busFast_ - busSlow_) / (busSlow_ + .025f), 0.f, 1.f);
    busRoomGain_ += (1.f + busRoom_ * body * .88f - busRoomGain_) * fastRelease_;
    const float glue = 1.f / (1.f + busGlue_ * 5.f * busFast_);
    driveSmooth_ += (busDrive_ - driveSmooth_) * slew_;
    shapeSmooth_ += (shape_ - shapeSmooth_) * slew_;
    Stereo wet {};
    for (int c = 0; c < 2; ++c) {
        const float driven = send[c] * busRoomGain_;
        float harmonics = softClip(driven * busDrive_);
        if (circuit_) {
            const float cross = 1.f + 1.8f * shapeSmooth_ * std::abs(send[1 - c]);
            const float x = driven * driveSmooth_ * cross;
            // Shape twice per frame with a linearly interpolated midpoint.
            const float previous = shaperIn_[c];
            shaperIn_[c] = x;
            harmonics = .5f * (shapeSample(x, circuit_, shapeSmooth_)
                + shapeSample(.5f * (x + previous), circuit_, shapeSmooth_));
            shaperDc_[c] += dcTame_ * (harmonics - shaperDc_[c]);
            harmonics -= shaperDc_[c];
        }
        const float shaped = harmonics * glue;
        inputLow_[c] += busBass_ * (driven - inputLow_[c]);
        driveLow_[c] += busBass_ * (shaped - driveLow_[c]);
        const float weighted = shaped + busWeight_ * (inputLow_[c] - driveLow_[c]);
        tiltLow_[c] += busTilt_ * (weighted - tiltLow_[c]);
        wet[c] = (weighted + .6f * busTone_ * (weighted - 2.f * tiltLow_[c])) * busWet_;
    }
    if (!busTail_ || (target == 0 && busWet_ < 1.e-6f)) {
        busTail_ = 0;
        busFast_ = busSlow_ = busWet_ = 0;
        busRoomGain_ = 1;
        inputLow_ = driveLow_ = tiltLow_ = shaperIn_ = shaperDc_ = {};
    }
    return wet;
}

MixFx::Stereo MixFx::process(const Sends& sends) {
    auto wet = delay(sends[Delay]);
    if (haveReverb_) {
        if (magnitude(sends[Reverb]) > 1.e-8f && params_[ReverbReturn] > 0) {
            bool start = !reverbTail_;
            reverbTail_ = reverbDecay_;
            if (start) {
                // Select the algorithm while the reverb is silent so the first
                // transient does not fall inside an algorithm crossfade.
                configureReverb(0.f);
                verb_.process({}, true);
                beginBlock();
            }
        }
        if (reverbTail_) {
            auto room = verb_.process(sends[Reverb], true);
            wet[0] += room[0];
            wet[1] += room[1];
            if (!--reverbTail_) verb_.reset();
        }
    }
    const auto bus = drumBus(sends[DrumBus]);
    return {wet[0] + bus[0], wet[1] + bus[1]};
}
}
