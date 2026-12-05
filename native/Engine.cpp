#include "Engine.h"

#include <algorithm>
#include <cmath>

namespace trkr {
namespace {
constexpr float tau = 6.2831853f;
constexpr std::array<float, 6> frequency {49, 180, 3750, 313, 94, 750};
constexpr std::array<float, 6> decayTime {.150f, .098f, .045f, .105f, .128f, .080f};
constexpr std::array<float, groups> pan {.50f, .54f, .63f, .38f};
constexpr std::array<int, planes> limits {127, 127, 100, 4};
}

Engine::Engine(int rate) : rate_(rate) {
    for (int i = 0; i < 128; ++i) ratios_[i] = std::exp2((i - 48) / 12.f);
    reopen(rate);
}

Engine::~Engine() {
    for (auto& g : group_) delete g.sample;
}

void Engine::reopen(int rate) {
    phase_ = int(int64_t(phase_) * rate / rate_);
    rate_ = rate;
    voices_ = {};
    repeat_ = {};
    flashes_ = {};
    sweepDecay_ = std::exp(-1.f / (.024f * rate_));
    for (int m = 0; m < 6; ++m) {
        decay_[m] = std::exp(-1.f / (decayTime[m] * rate_));
        pitchStep_[m] = tau * frequency[m] / rate_;
    }
}

Sample* Engine::swapSample(int group, Sample* next) {
    auto* old = group_[group].sample;
    group_[group].sample = next;
    if (old)
        for (auto& voice : voices_[group])
            if (voice.sample == old) voice = {};
    return old;
}

int Engine::Head::duration() const {
    return std::max(1, time[index] * (rate == 0 ? 2 : 1) / (rate == 2 ? 2 : 1));
}

bool Engine::Head::advance() {
    if (!fresh) {
        if (--remaining > 0) return false;
        jump = -1;
        index = (index + direction + count) % count;
    }
    fresh = false;
    remaining = duration();
    return true;
}

void Engine::configure(const int* words) {
    bpm_ = std::clamp(words[0], 40, 240);
    bounce_ = words[1] & 15;
    for (int c = 0; c < cells; ++c) hitsEnabled_.set(c, words[gateOffset + c] != 0);
    for (int p = 0; p < planes; ++p) {
        for (int c = 0; c < cells; ++c)
            table_[p][c] = std::clamp(words[2 + p * cells + c], 0, limits[p]);
        for (int g = 0; g < groups; ++g) {
            auto& head = heads_[p][g];
            auto* data = words + headOffset + (p * groups + g) * headWords;
            int count = std::clamp(data[0], 1, maxPoints);
            int rate = std::clamp(data[1], 0, 2);
            int previousDuration = head.duration();
            bool changed = count != head.count;
            for (int i = 0; i < count; ++i) {
                int c = std::clamp(data[2 + 2 * i], 0, cells - 1);
                int t = std::clamp(data[3 + 2 * i], 1, ppqn * 16);
                changed |= c != head.cell[i] || t != head.time[i];
                head.cell[i] = c;
                head.time[i] = t;
            }
            if (changed) {
                head.index = 0;
                head.direction = 1;
                head.jump = -1;
                head.fresh = true;
            } else if (rate != head.rate) {
                head.rate = rate;
                head.remaining = std::max(1, head.remaining * head.duration() / previousDuration);
            }
            head.rate = rate;
            head.count = count;
        }
    }
    for (int g = 0; g < groups; ++g) {
        const auto* data = words + groupOffset + g * groupWords;
        group_[g] = {std::clamp(data[0], 0, 7), std::clamp(data[1], 0, 100),
                     std::clamp(data[2], 1, 3), std::clamp(data[3], 0, 15),
                     std::clamp(data[4], 0, 2), std::clamp(data[5], 2, 16),
                     std::clamp(words[drumNoteOffset + g], 0, 127), group_[g].sample};
    }
}

void Engine::reset() {
    tick_ = -1;
    phase_ = 0;
    seed_ = 0xf67c924bu;
    contacts_ = {};
    flashes_ = {};
    repeat_ = {};
    for (auto& plane : heads_)
        for (auto& head : plane) {
            head.index = 0;
            head.direction = 1;
            head.jump = -1;
            head.fresh = true;
        }
}

void Engine::jumpTo(int encoded) {
    int target = (encoded - 1) / cells, cell = (encoded - 1) % cells;
    auto& head = heads_[target / groups][target % groups];
    head.jump = cell;
    for (int i = 0; i < head.count; ++i) {
        int next = (head.index + i * head.direction + head.count) % head.count;
        if (head.cell[next] != cell) continue;
        head.index = next;
        head.jump = -1;
        break;
    }
    head.remaining = head.duration();
    head.fresh = false;
}

uint32_t Engine::random(uint32_t& seed) {
    seed ^= seed << 13;
    seed ^= seed >> 17;
    seed ^= seed << 5;
    return seed;
}

void Engine::step(int pads, int offset, MidiBlock& midi) {
    ++tick_;
    int triggered = pads;
    for (int p = 0; p < planes; ++p) {
        std::bitset<cells> seen, contact;
        for (int g = 0; g < groups; ++g) {
            auto& head = heads_[p][g];
            if (head.advance() && p == 0) triggered |= 1 << g;
            if (head.count > 1) {
                auto position = head.position();
                if (seen.test(position)) contact.set(position);
                seen.set(position);
            }
        }
        auto entered = contact & ~contacts_[p];
        contacts_[p] = contact;
        if (entered.none()) continue;
        for (auto& head : heads_[p]) {
            int cell = head.position();
            if (head.count == 1 || !entered.test(cell)) continue;
            if (bounce_ & (1 << p)) head.direction *= -1;
            flashes_[p][cell] = frame_ + rate_ / 5;
        }
    }
    for (int g = 0; g < groups; ++g)
        if (triggered & (1 << g)) hit(g, offset, midi, pads & (1 << g));
}

void Engine::hit(int g, int offset, MidiBlock& midi, bool manual, int previewCell) {
    int cell = previewCell < 0 ? heads_[0][g].position() : previewCell;
    if (!hitsEnabled_.test(cell)) return;
    auto read = [&](int p) { return table_[p][heads_[p][g].position()]; };
    Strike strike {table_[0][cell], read(1), read(3)};
    if (!manual && (!strike.velocity || int(random(seed_) % 100) >= read(2))) return;
    if (!strike.velocity) strike.velocity = 100;
    repeat_[g] = {};
    if (strike.fx == 4)
        for (auto& voice : voices_[g]) voice.level *= .02f;
    fire(g, strike, offset, midi);
    int count = strike.fx == 2 ? 1 : (strike.fx == 3 ? 2 : 0);
    for (int i = 0; i < count; ++i) {
        strike.velocity = std::max(1, strike.velocity * 3 / 4);
        repeat_[g][i] = {strike, frame_ + (i + 1) * int64_t(rate_) * 60 / (bpm_ * 12)};
    }
}

void Engine::fire(int g, Strike strike, int offset, MidiBlock& midi) {
    auto& config = group_[g];
    hits_[g] = frame_ + rate_ / 9;
    bool drum = config.mode == 2;
    if ((config.output & 2) && midi.count < midiCapacity)
        midi.hits[midi.count++] = {offset, config.channel, drum ? config.drumNote : strike.note, strike.velocity};
    if (!(config.output & 1) || (config.model >= 6 && !config.sample)) return;
    auto& pair = voices_[g];
    auto& voice = pair[pair[0].level <= pair[1].level ? 0 : 1];
    voice = {};
    voice.level = .28f * strike.velocity / 127.f;
    voice.model = config.model;
    voice.noise = (uint32_t(frame_) ^ (0x9e3779b9u + g)) | 1u;
    float ratio = drum ? 1.f : std::clamp(ratios_[strike.note], .0625f, 8.f);
    if (config.model < 6) {
        voice.step = pitchStep_[config.model] * ratio;
        return;
    }
    voice.sample = config.sample;
    int length = int(voice.sample->stereo.size() / 2);
    int count = config.model == 7 ? std::min(config.slices, length) : 1;
    int slice = drum ? 0 : (strike.note - 48 + 64 * count) % count;
    voice.start = length * slice / count;
    voice.end = length * (slice + 1) / count;
    if (config.model == 7 && config.mode == 0) ratio = 1.f;
    bool reverse = strike.fx == 1;
    voice.position = reverse ? voice.end - 1 : voice.start;
    voice.speed = ratio * voice.sample->rate / rate_ * (reverse ? -1 : 1);
}

std::array<float, 2> Engine::sound(Voice& v) {
    if (v.level < .000015f) return {};
    float attack = std::min(1.f, float(v.age++) * 2200.f / rate_);
    if (v.sample) {
        if (v.position < v.start || v.position >= v.end) { v.level = 0; return {}; }
        int i = int(v.position), next = std::min(i + 1, v.end - 1);
        float f = float(v.position - i);
        float end = float(v.speed > 0 ? v.end - v.position : v.position - v.start + 1);
        float fade = std::min(1.f, end / (8.f * float(std::abs(v.speed))));
        float level = v.level * attack * fade / 32768.f;
        const auto& pcm = v.sample->stereo;
        v.position += v.speed;
        return {level * (pcm[2 * i] + f * (pcm[2 * next] - pcm[2 * i])),
                level * (pcm[2 * i + 1] + f * (pcm[2 * next + 1] - pcm[2 * i + 1]))};
    }
    float noise = float(random(v.noise) >> 8) * (2.f / 16777216.f) - 1.f;
    v.noiseLow += .19f * (noise - v.noiseLow);
    float high = noise - v.noiseLow;
    float click = std::max(0.f, 1.f - 300.f * v.age / rate_) * high;
    int model = v.model;
    if ((v.age & 31) == 1) {
        float step = std::min(2.8f, v.step * (1.f + v.sweep * (model == 0 ? 3.4f : .50f)));
        v.ds = std::sin(step);
        v.dc = std::cos(step);
    }
    float sine = v.sine;
    v.sine = sine * v.dc + v.cosine * v.ds;
    v.cosine = v.cosine * v.dc - sine * v.ds;
    v.tone += std::min(2.8f, v.step * .712f);
    if (v.tone >= tau) v.tone -= tau;
    float square = v.tone < tau * .5f ? 1.f : -1.f;
    float signal;
    switch (model) {
        case 1: signal = .32f * sine * v.sweep + .76f * noise; break;
        case 2: signal = .76f * high + .18f * sine * square; break;
        case 3: signal = .71f * sine * square + .21f * high; break;
        case 5: {
            int period = std::max(1, rate_ / 100);
            float spread = v.age < 3 * period ? 1.f - .78f * (v.age % period) / period : .33f;
            signal = spread * (.68f * high + .32f * v.noiseLow);
            break;
        }
        default: signal = .92f * sine + .19f * click; break;
    }
    float sample = signal * attack * v.level;
    v.level *= decay_[model];
    v.sweep *= sweepDecay_;
    return {sample, sample};
}

void Engine::render(int16_t* stereo, int frames, bool playing, int pads, int jump, bool rewind,
                    int64_t* display, MidiBlock& midi, int preview) {
    midi.count = 0;
    if (rewind) reset();
    if (jump > 0 && jump <= planes * groups * cells) jumpTo(jump);
    if (!playing && preview > 0 && preview <= groups * cells)
        hit((preview - 1) / cells, 0, midi, true, (preview - 1) % cells);
    int threshold = rate_ * 60, increment = bpm_ * ppqn;
    for (int i = 0; i < frames; ++i, ++frame_) {
        if (playing && (tick_ < 0 || phase_ >= threshold)) {
            if (tick_ >= 0) phase_ -= threshold;
            step(pads, i, midi);
        } else if (pads) {
            for (int g = 0; g < groups; ++g)
                if (pads & (1 << g)) hit(g, i, midi, true);
        }
        pads = 0;
        if (playing) phase_ += increment;
        float left = 0, right = 0;
        for (int g = 0; g < groups; ++g) {
            for (auto& repeat : repeat_[g]) {
                if (repeat.frame && repeat.frame <= frame_) {
                    fire(g, repeat.strike, i, midi);
                    repeat.frame = 0;
                }
            }
            float gain = (group_[g].output & 1) ? group_[g].gain / 100.f : 0.f;
            for (auto& voice : voices_[g]) {
                auto sample = sound(voice);
                left += sample[0] * gain * (1.f - pan[g]);
                right += sample[1] * gain * pan[g];
            }
        }
        stereo[i * 2] = int16_t(std::clamp(left, -1.f, 1.f) * 32767.f);
        stereo[i * 2 + 1] = int16_t(std::clamp(right, -1.f, 1.f) * 32767.f);
    }
    describe(display, playing);
}

void Engine::describe(int64_t* display, bool playing) const {
    display[0] = (tick_ + 1) | (int64_t(playing) << 48) | (int64_t(1) << 49);
    for (int p = 0; p < planes; ++p) {
        int64_t positions = 0, reverse = 0;
        std::array<uint64_t, cells / 64> flash {};
        for (int g = 0; g < groups; ++g) {
            positions |= int64_t(heads_[p][g].position()) << (8 * g);
            if (heads_[p][g].direction < 0) reverse |= 1 << g;
        }
        for (int c = 0; c < cells; ++c)
            if (flashes_[p][c] > frame_) flash[c / 64] |= uint64_t(1) << (c % 64);
        const auto index = 1 + displayStride * p;
        display[index] = positions;
        for (int bank = 0; bank < int(flash.size()); ++bank)
            display[index + 1 + bank] = static_cast<int64_t>(flash[bank]);
        display[index + displayStride - 1] = reverse;
    }
    for (int g = 0; g < groups; ++g)
        display[1 + displayStride * planes + g] = hits_[g] > frame_;
}
}
