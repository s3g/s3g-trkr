#include "FxZones.h"

#include <algorithm>
#include <cmath>

namespace trkr {
namespace {
float smooth(float x) {
    x = std::clamp(x, 0.f, 1.f);
    return x * x * (3 - 2 * x);
}
float approach(float value, float target, float slew) {
    return std::abs(target - value) < 1e-5f ? target : value + slew * (target - value);
}
FxZones::Stereo blend(FxZones::Stereo from, FxZones::Stereo to, float amount) {
    for (int ch = 0; ch < 2; ++ch) from[ch] += amount * (to[ch] - from[ch]);
    return from;
}
}

void FxZones::prepare(int rate) {
    rate_ = rate;
    slew_ = 1.f - std::exp(-1.f / (.004f * rate));
    weight_ = target_;
    wetReturn_ = returnTarget_;
    for (auto& lane : lane_) {
        lane.buffer.resize(rate * 2 + 2);
        lane.overrideBuffer.prepare(rate, 2, 1.4);
        lane.write = lane.filled = lane.bpm = 0;
        lane.stutter = lane.rerun = {};
        lane.spool = {};
        lane.overrideActive = false;
        lane.send = lane.target;
    }
    configureOverride();
}

void FxZones::configure(const int* words, int returnLevel) {
    returnTarget_ = .01f * std::clamp(returnLevel, 0, 100);
    for (int g = 0; g < lanes; ++g) lane_[g].target = .01f * std::clamp(words[g], 0, 100);
    std::copy_n(words + lanes, field_.size(), field_.begin());
    const int* params = words + fieldWords;
    if (params[0] >= 24 && !std::equal(params_.begin(), params_.end(), params)) {
        std::copy_n(params, params_.size(), params_.begin());
        configureOverride();
    }
    position(x_, y_);
}

void FxZones::configureOverride() {
    s3g::BufferProcessorParams settings;
    settings.sizeMs = params_[8];
    settings.rate = params_[9] * .01f;
    settings.repeat = params_[10] * .01f;
    settings.skip = params_[11] * .01f;
    settings.reverse = params_[12] * .01f;
    settings.crossfade = params_[13] * .01f;
    settings.glideMs = params_[14];
    settings.spread = params_[15] * .01f;
    settings.crush = params_[16] * .01f;
    settings.error = params_[17] * .01f;
    settings.errorMode = params_[18];
    settings.skipGrid = params_[19];
    settings.deviation = settings.skip * .18f;
    settings.skipSync = params_[19] > 0;
    settings.mix = 1;
    settings.outputGainDb = 0;
    for (auto& lane : lane_) lane.overrideBuffer.setParams(settings);
}

void FxZones::position(int x, int y) {
    x_ = x;
    y_ = y;
    if (x < 0 || y < 0) { target_ = {1.f}; return; }
    float nearest = 1e10f;
    for (int i = 0; i < sites; ++i) {
        float dx = .001f * (x - field_[3 * i]), dy = .001f * (y - field_[3 * i + 1]);
        target_[i] = dx * dx + dy * dy - .001f * field_[3 * i + 2];
        nearest = std::min(nearest, target_[i]);
    }
    float total = 0;
    for (auto& weight : target_) {
        const float gain = smooth(1.f - (weight - nearest) / .105f);
        total += weight = gain * gain;
    }
    const float dx = .001f * (x - field_[0]), dy = .001f * (y - field_[1]);
    const float away = smooth((std::sqrt(dx * dx + dy * dy) - .045f) / .10f);
    for (auto& weight : target_) weight *= away / total;
    target_[0] += 1 - away;
}

void FxZones::advance() {
    wetReturn_ = approach(wetReturn_, returnTarget_, slew_);
    for (int i = 1; i < sites; ++i) weight_[i] = approach(weight_[i], target_[i], slew_);
}

int FxZones::Lane::wrap(int position) const {
    int frames = int(buffer.size());
    return position < 0 ? position + frames : position >= frames ? position - frames : position;
}

FxZones::Stereo FxZones::Lane::read(double at) const {
    int frame = int(std::floor(at));
    return blend(buffer[wrap(frame)], buffer[wrap(frame + 1)], float(at - frame));
}

// NOUT's periodic re-capture and overlapping seam, with one stereo reader per zone.
FxZones::Stereo FxZones::Lane::repeat(Repeat& r, Stereo input, int desired, int repeats, float gate, int seam) {
    if (filled <= desired) { r = {}; return input; }
    if (r.length == 0) {
        r.length = desired;
        r.start = wrap(write - desired);
    } else if (r.age == 0 && (r.cycle >= repeats || r.length != desired)) {
        r.outgoing = r.start;
        r.previousLength = r.length;
        r.length = desired;
        r.start = wrap(write - desired);
        r.cycle = 0;
        r.rejoining = true;
    }
    seam = std::max(1, std::min(seam, r.length / 4));
    const int span = r.length - seam;
    const float open = gate * span;
    Stereo out {};
    if (r.age < open) {
        out = buffer[wrap(r.start + seam + r.age)];
        if (r.age >= span - seam)
            out = blend(out, buffer[wrap(r.start + seam + r.age - span)],
                        smooth(float(r.age - span + seam) / seam));
        if (r.cycle == 0 && r.age < seam) {
            Stereo previous = r.rejoining
                ? buffer[wrap(r.outgoing + std::min(r.previousLength - 1, seam + r.age))] : input;
            out = blend(previous, out, smooth(float(r.age) / seam));
        }
        if (gate < 1) {
            const float edge = std::max(1.f, std::min(float(seam), .35f * open));
            float envelope = smooth(r.age / edge) * smooth((open - r.age) / edge);
            for (auto& ch : out) ch *= envelope;
        }
    }
    if (++r.age == span) { r.age = 0; ++r.cycle; r.rejoining = false; }
    return out;
}

// NOUT's tape-style brake and recovery read from live history, including reverse around the turn.
FxZones::Stereo FxZones::Lane::brake(Stereo input, int stop, int recover, float reverse, int lead, int seam) {
    if (filled <= lead) { spool = {}; return input; }
    auto& s = spool;
    if (s.age == 0) {
        s.position = wrap(write - lead);
        s.brake = stop;
        s.recovery = recover;
    }
    const int pass = s.brake + s.recovery;
    const float phase = s.age < s.brake ? float(s.age) / s.brake : float(pass - s.age) / s.recovery;
    const float speed = 1 - (1 + reverse) * smooth(phase);
    const float engaged = smooth(float(std::min(s.age, pass - s.age)) / (3 * seam));
    Stereo tape = read(s.position);
    const float level = smooth(std::abs(speed) * 10);
    for (auto& ch : tape) ch *= level;
    s.position += speed;
    if (s.position < 0) s.position += buffer.size();
    else if (s.position >= buffer.size()) s.position -= buffer.size();
    if (++s.age >= pass) s.age = 0;
    return blend(input, tape, engaged);
}

FxZones::Stereo FxZones::process(int g, Stereo input, int bpm) {
    auto& lane = lane_[g];
    lane.send = approach(lane.send, lane.target, slew_);
    if (lane.send == 0 && lane.target == 0) {
        lane.filled = lane.write = 0;
        lane.stutter = lane.rerun = {};
        lane.spool = {};
        lane.overrideBuffer.reset();
        lane.overrideActive = false;
        return input;
    }
    lane.buffer[lane.write] = input;
    lane.filled = std::min(lane.filled + 1, int(lane.buffer.size()));
    if (lane.bpm != bpm) {
        lane.bpm = bpm;
        lane.overrideBuffer.setTransport(bpm, true);
    }
    const int seam = std::max(1, rate_ * 6 / 1000);
    Stereo output = input;
    const float amount = lane.send * wetReturn_;
    auto wet = [&](Stereo signal, int zone) {
        const float gain = amount * weight_[zone];
        for (int ch = 0; ch < 2; ++ch) output[ch] += gain * (signal[ch] - input[ch]);
    };
    if (weight_[1] != 0) wet(lane.repeat(lane.stutter, input, rate_ * params_[0] / 1000, params_[2], .01f * params_[1], seam), 1);
    else lane.stutter = {};
    if (weight_[2] != 0) wet(lane.brake(input, rate_ * params_[3] / 1000, rate_ * params_[5] / 1000,
                                      .01f * params_[4], rate_ * 120 / 1000, seam), 2);
    else lane.spool = {};
    if (weight_[3] != 0) wet(lane.repeat(lane.rerun, input, rate_ * params_[6] / 1000, params_[7], 1, seam), 3);
    else lane.rerun = {};
    if (weight_[4] != 0) {
        Stereo overridden {};
        if (!lane.overrideActive) lane.overrideBuffer.resetReaders();
        lane.overrideBuffer.processFrame(input.data(), overridden.data());
        wet(overridden, 4);
        lane.overrideActive = true;
    } else {
        lane.overrideBuffer.primeFrame(input.data());
        lane.overrideActive = false;
    }
    lane.write = lane.wrap(lane.write + 1);
    return output;
}

}
