#include "Engine.h"

#include <algorithm>
#include <cmath>

namespace trkr {
namespace {
constexpr float tau = 6.2831853f;
constexpr std::array<float, drumModels> frequency {51, 176, 3011, 813, 98, 637};
constexpr std::array<int, engineCount> gmNotes {36, 38, 42, 51, 45, 39, 36, 36};
constexpr std::array<int, planes> limits {127, 127, 100, firstBurst + burstSlots - 1};

int scaledTicks(int ticks, int rate) {
    return std::max(1, ticks * (rate == 0 ? 2 : 1) / (rate == 2 ? 2 : 1));
}

int64_t warpTime(const std::vector<int>* offsets, int64_t time) {
    if (!offsets || time <= 0) return time;
    int period = int(offsets->size()) - 1;
    int64_t tick = time / clockOne;
    int slot = int(tick % period);
    int width = (*offsets)[slot + 1] - (*offsets)[slot];
    return tick / period * offsets->back() + (*offsets)[slot] + width * (time % clockOne) / clockOne;
}
}

Engine::Engine(int rate) : rate_(rate), waves_(TableWaves::get()) {
    patternWarp_.reserve(maxWarpTicks + 1);
    for (auto& warp : patternHeadWarps_) warp.reserve(maxWarpTicks + 1);
    for (int i = 0; i < 128; ++i) ratios_[i] = std::exp2((i - 48) / 12.f);
    for (int i = 0; i < sineSize; ++i) sine_[i] = std::sin(tau * i / sineSize);
    reopen(rate);
}

Engine::~Engine() {
    for (auto& g : group_) delete g.sample;
    delete song_;
}

void Engine::reopen(int rate) {
    phase_ = (phase_ / rate_) * rate + (phase_ % rate_) * rate / rate_;
    rate_ = rate;
    mixerReady_ = false;
    voices_ = {};
    slicePreview_ = {};
    presetPreview_ = {};
    repeat_ = {};
    flashes_ = {};
    for (int m = 0; m < drumModels; ++m) pitchStep_[m] = frequency[m] / rate_;
    noiseSmoothing_ = 1.f - std::exp(-tau * 1900.f / rate_);
    if (song_ && songRow_ >= 0) configureSongRow();
    refreshTickThreshold();
}

Song* Engine::swapSong(Song* next) {
    Song* old = song_;
    song_ = next;
    reset();
    return old;
}

void Engine::setPatternWarp(const int* offsets, int count) {
    if (count == int(patternWarp_.size()) && (count == 0 || std::equal(offsets, offsets + count, patternWarp_.begin())))
        return;
    if (count == 0) patternWarp_.clear();
    else patternWarp_.assign(offsets, offsets + count);
    if (song_) return;
    // Keep the current visit's fraction when comparing timing live.
    double fraction = double(phase_) / tickThreshold_;
    const int64_t previousLinearTime = linearTickStart_ + phase_ / (int64_t(rate_) * 60);
    warp_ = patternWarp_.empty() ? nullptr : &patternWarp_;
    warpStart_ = std::max<int64_t>(tick_, 0);
    refreshTickThreshold();
    phase_ = int64_t(fraction * tickThreshold_);
    const int64_t drift = linearTickStart_ + phase_ / (int64_t(rate_) * 60) - previousLinearTime;
    for (int g = 0; g < groups; ++g) {
        if (!(bypassHeads_ & (1 << g))) continue;
        headClocks_[g].origin += drift;
        headClocks_[g].due += drift;
    }
}

void Engine::setHeadWarp(int group, const int* offsets, int count) {
    auto& working = patternHeadWarps_[group];
    if (count == int(working.size()) && (count == 0 || std::equal(offsets, offsets + count, working.begin()))) return;
    if (count == 0) working.clear();
    else working.assign(offsets, offsets + count);
    if (song_) return;
    auto& clock = headClocks_[group];
    clock.offsets = working.empty() ? nullptr : &working;
    if (clock.offsets) localHeadMask_ |= 1 << group;
    else localHeadMask_ &= ~(1 << group);
    // Start the new head layer on the next shared tick without restarting its path.
    if (!(bypassHeads_ & (1 << group))) restartHeadClock(group, tick_ + 1);
}

void Engine::setWarpBypass(int mask) {
    patternBypassHeads_ = mask & ((1 << groups) - 1);
    if (song_) return;
    int changed = bypassHeads_ ^ patternBypassHeads_;
    bypassHeads_ = patternBypassHeads_;
    for (int g = 0; g < groups; ++g)
        if (changed & (1 << g)) restartHeadClock(g, tick_ + 1);
}

int64_t Engine::linearTime(int64_t tick) const {
    return warpStart_ * clockOne + warpTime(warp_, (tick - warpStart_) * clockOne);
}

void Engine::restartHeadClock(int group, int64_t tick) {
    auto& clock = headClocks_[group];
    clock.tick = 0;
    clock.origin = clock.due = (bypassHeads_ & (1 << group)) ? linearTime(tick) : tick * clockOne;
}

float Engine::Envelope::held(int frames) const {
    if (frames < attack) return float(frames) / attack;
    if (frames >= attack + decay) return sustain;
    float t = 1.f - float(frames - attack) / decay;
    return sustain + (1.f - sustain) * t * t;
}

float Engine::Envelope::at(int frames) const {
    if (frames < gate) return held(frames);
    if (frames >= gate + release) return 0;
    float t = 1.f - float(frames - gate) / release;
    return atRelease * t * t;
}

bool Engine::Envelope::finished(int frames) const {
    return frames >= gate + release
        || (sustain == 0.f && gate >= attack + decay && frames >= attack + decay);
}

Engine::Envelope Engine::envelope(const int* data, int start) const {
    auto frames = [&](int ms) { return int(int64_t(ms) * rate_ / 1000); };
    Envelope result;
    result.attack = frames(std::clamp(data[start], start == AmpAttack ? 1 : 0, 1000));
    result.decay = frames(std::clamp(data[start + 1], 0, 4000));
    result.sustain = std::clamp(data[start + 2], 0, 100) / 100.f;
    result.release = frames(std::clamp(data[start + 3], start == AmpAttack ? 1 : 0, 4000));
    result.gate = frames(std::clamp(data[Gate], 1, 30000));
    result.atRelease = result.held(result.gate);
    return result;
}

Sample* Engine::swapSample(int group, Sample* next) {
    auto* old = group_[group].sample;
    group_[group].sample = next;
    if (old)
        for (auto& voice : voices_[group])
            if (voice.sample == old) voice = {};
    if (old && slicePreview_.sample == old) slicePreview_ = {};
    if (old && presetPreview_.sample == old) presetPreview_ = {};
    return old;
}

void Engine::previewSlice(int group, int start, int end) {
    if (group < 0 || group >= groups || !group_[group].sample) {
        auto& envelope = slicePreview_.amplitude;
        envelope.atRelease = envelope.at(slicePreview_.age);
        envelope.gate = slicePreview_.age;
        envelope.release = std::max(1, rate_ / 200);
        return;
    }
    auto* sample = group_[group].sample;
    int frames = int(sample->stereo.size() / 2);
    if (start < 0 || start >= end || end > frames) return;
    auto& v = slicePreview_;
    v = {};
    v.sample = sample;
    v.start = start;
    v.end = end;
    v.position = start;
    v.speed = double(sample->rate) / rate_;
    v.edgeFade = std::max(8, rate_ / 400);
    v.level = .42f;
    v.amplitude.attack = std::max(1, rate_ / 400);
    v.amplitude.decay = 0;
    v.amplitude.sustain = 1;
    v.amplitude.gate = 30 * rate_ + 1;
}

int Engine::Head::duration() const {
    if (count == 1) return scaledTicks(time[0], rate);
    return straight ? scaledTicks(stepTicks, rate) : warped[index];
}

void Engine::Head::setWarpDurations(int recordedTicks) {
    int loopTicks = count * scaledTicks(stepTicks, rate);
    int captured = 0, start = 0;
    for (int i = 0; i < count; ++i) {
        captured += time[i];
        // Quantize positions cumulatively so the last visit ends on the loop boundary.
        int boundary = int((int64_t(captured) * loopTicks + recordedTicks / 2) / recordedTicks);
        int end = std::clamp(boundary, start + 1, loopTicks - (count - i - 1));
        warped[i] = end - start;
        start = end;
    }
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
    bpm_ = std::clamp(words[0], minBpm, maxBpm);
    bounce_ = words[1] & 15;
    int gridCode = words[gridSizeOffset];
    int gridSize = gridCode == 1 ? 8 : gridCode == 2 ? 12 : 16;
    bool resized = gridSize != gridSize_;
    gridSize_ = gridSize;
    if (resized) {
        contacts_ = {};
        flashes_ = {};
    }
    lockCount_ = words[lockBypassOffset] ? 0 : std::clamp(words[lockCountOffset], 0, lockCapacity);
    for (int i = 0; i < lockCount_; ++i)
        locks_[i] = {words[lockOffset + i * 2], words[lockOffset + i * 2 + 1]};
    for (int c = 0; c < cells; ++c) hitsEnabled_.set(c, words[gateOffset + c] != 0);
    for (int slot = 0; slot < burstSlots; ++slot)
        std::copy_n(words + burstOffset + slot * burstWords, burstWords, bursts_[slot].begin());
    for (int p = 0; p < planes; ++p) {
        for (int c = 0; c < cells; ++c)
            table_[p][c] = std::clamp(words[2 + p * cells + c], 0, limits[p]);
        for (int g = 0; g < groups; ++g) {
            auto& head = heads_[p][g];
            auto* data = words + headOffset + (p * groups + g) * headWords;
            int stored = std::clamp(data[0], 1, maxPoints), count = 0;
            int rate = std::clamp(data[1], 0, 2);
            int previousDuration = head.duration();
            bool changed = resized;
            int recordedTicks = 0;
            for (int i = 0; i < stored; ++i) {
                int c = std::clamp(data[2 + 2 * i], 0, cells - 1);
                if (c % 16 >= gridSize || c / 16 >= gridSize) continue;
                int t = std::clamp(data[3 + 2 * i], 1, ppqn * 16);
                changed |= c != head.cell[count] || t != head.time[count];
                head.cell[count] = c;
                head.time[count++] = t;
                recordedTicks += t;
            }
            if (!count) {
                int first = std::clamp(data[2], 0, cells - 1), edge = gridSize - 1;
                int cell = std::min(first / 16, edge) * 16 + std::min(first % 16, edge);
                int time = std::clamp(data[3], 1, ppqn * 16);
                changed |= cell != head.cell[0] || time != head.time[0];
                head.cell[0] = cell;
                head.time[0] = time;
                count = 1;
            }
            changed |= count != head.count;
            bool straight = (words[straightOffset] & (1 << (p * groups + g))) != 0;
            bool speedChanged = rate != head.rate || straight != head.straight;
            head.rate = rate;
            head.count = count;
            head.straight = straight;
            if (!straight && count > 1 && (changed || speedChanged))
                head.setWarpDurations(recordedTicks);
            if (changed) {
                head.index = 0;
                head.direction = 1;
                head.jump = -1;
                head.fresh = true;
            } else if (speedChanged) {
                head.remaining = std::max(1, head.remaining * head.duration() / previousDuration);
            }
        }
    }
    for (int g = 0; g < groups; ++g) {
        const auto* data = words + groupOffset + g * groupWords;
        auto& group = group_[g];
        group.model = std::clamp(data[0], 0, engineCount - 1);
        group.output = std::clamp(data[2], 1, 3);
        group.channel = std::clamp(data[3], 0, 15);
        group.mode = std::clamp(data[4], 0, group.model == sliceModel ? sliceMode : 2);
        group.slices = std::clamp(data[5], 2, 16);
        for (int cell = 0; cell < cells; ++cell)
            slices_[g][cell] = std::clamp(words[sliceOffset + g * cells + cell], 0, 127);
        const auto* patch = words + voiceOffset + (g * engineCount + group.model) * voiceWords;
        std::copy_n(patch, voiceWords, group.patch.begin());
        group.synthesis = static_cast<Synthesis>(std::clamp(words[synthesisOffset + g], 0, 2));
        if (group.model < drumModels) {
            int address = g * drumModels + group.model;
            const int* tone = group.synthesis == Synthesis::FM ? words + drumOffset + address * drumWords
                : words + synthesisPatchOffset + (address * 2 + int(group.synthesis) - 1) * synthesisWords;
            std::copy_n(tone, synthesisWords, group.tone.begin());
        }
        prepareVoice(group);
        group.gain = std::clamp(data[1], 0, 100) / 100.f;
        group.pan = (std::clamp(words[panOffset + g], -100, 100) + 100) / 200.f;
    }
    updateMixTargets();
    mixerReady_ = true;
}

void Engine::prepareVoice(Group& group) const {
    const auto* patch = group.patch.data();
    group.drumNote = patch[DrumNote] < 0 ? gmNotes[group.model] : std::clamp(patch[DrumNote], 0, 127);
    group.amplitude = envelope(patch, AmpAttack);
    group.filter = envelope(patch, FilterAttack);
    group.tune = ratios_[48 + std::clamp(patch[Tune], -24, 24)];
    group.cutoff = float(std::clamp(patch[Cutoff], 40, 18000));
    group.damping = 2.f - .017f * std::clamp(patch[Resonance], 0, 100);
    group.amount = .04f * std::clamp(patch[FilterAmount], -100, 100);
    if (group.model >= drumModels) return;
    const auto* tone = group.tone.data();
    if (group.synthesis == Synthesis::FM) {
        auto decay = [&](int ms, int max) { return std::exp(-4605.17f / (rate_ * std::clamp(ms, 1, max))); };
        group.drum = {ratios_[48 + std::clamp(tone[0], -48, 48)] - 1.f,
            decay(tone[1], 1000), .01f * std::clamp(tone[2], 25, 1600),
            .01f * std::clamp(tone[3], 0, 600) / tau, decay(tone[4], 1500),
            .01f * std::clamp(tone[5], 0, 100), .01f * std::clamp(tone[6], 0, 100), decay(tone[7], 2000)};
    } else if (group.synthesis == Synthesis::Reson) group.reson = ResonPatch::prepare(tone, rate_);
    else group.table = TablePatch::prepare(tone, rate_);
}

void Engine::setMixer(int muted, int soloed) {
    mutedGroups_ = muted & ((1 << groups) - 1);
    soloedGroups_ = soloed & ((1 << groups) - 1);
    if (mixerReady_) updateMixTargets();
}

void Engine::updateMixTargets() {
    int internal = 0;
    for (int g = 0; g < groups; ++g)
        if (group_[g].output & 1) internal |= 1 << g;
    int solos = soloedGroups_ & internal;
    int audible = (solos ? solos : internal) & ~mutedGroups_;
    for (int g = 0; g < groups; ++g) {
        auto& group = group_[g];
        float gain = audible & (1 << g) ? group.gain : 0.f;
        float left = gain * (1.f - group.pan), right = gain * group.pan;
        if (!mixerReady_) {
            group.left = left;
            group.right = right;
            group.mixFrames = 0;
        } else if (left != group.targetLeft || right != group.targetRight) {
            group.mixFrames = std::max(1, rate_ / 200);
            group.deltaLeft = (left - group.left) / group.mixFrames;
            group.deltaRight = (right - group.right) / group.mixFrames;
        }
        group.targetLeft = left;
        group.targetRight = right;
    }
}

void Engine::reset() {
    tick_ = -1;
    phase_ = 0;
    seed_ = 0xf67c924bu;
    songRow_ = queuedRow_ = -1;
    songFinished_ = false;
    rowStart_ = rowEnd_ = warpStart_ = 0;
    warp_ = !song_ && !patternWarp_.empty() ? &patternWarp_ : nullptr;
    bypassHeads_ = song_ ? 0 : patternBypassHeads_;
    localHeadMask_ = 0;
    for (int g = 0; g < groups; ++g) {
        auto& working = patternHeadWarps_[g];
        headClocks_[g].offsets = !song_ && !working.empty() ? &working : nullptr;
        if (headClocks_[g].offsets) localHeadMask_ |= 1 << g;
    }
    refreshTickThreshold();
    resetHeads();
}

void Engine::resetHeads() {
    contacts_ = {};
    flashes_ = {};
    repeat_ = {};
    for (int g = 0; g < groups; ++g) restartHeadClock(g, rowStart_);
    for (auto& plane : heads_)
        for (auto& head : plane) {
            head.index = 0;
            head.direction = 1;
            head.jump = -1;
            head.fresh = true;
        }
}

bool Engine::advanceSong() {
    if (songFinished_) return false;
    auto nextTick = tick_ + 1;
    int next = songRow_ + 1;
    if (queuedRow_ >= 0 && nextTick >= queueAt_) {
        next = queuedRow_;
        queuedRow_ = -1;
    } else if (nextTick < rowEnd_) {
        return true;
    }
    if (next >= int(song_->rows.size())) {
        if (!song_->loop) {
            repeat_ = {};
            songFinished_ = true;
            return false;
        }
        next = 0;
    }
    songRow_ = next;
    const auto& row = song_->rows[next];
    rowStart_ = nextTick;
    rowEnd_ = nextTick + row.ticks;
    int previousBpm = bpm_;
    configureSongRow();
    // Carry the fraction of an audio frame that crossed the boundary.
    if (bpm_ != previousBpm) phase_ = phase_ * bpm_ / previousBpm;
    resetHeads();
    return true;
}

void Engine::configureSongRow() {
    const auto& row = song_->rows[songRow_];
    configure(song_->patterns[row.pattern].data());
    if (row.bpm) bpm_ = std::clamp(row.bpm, minBpm, maxBpm);
    warp_ = row.warp < 0 ? nullptr : &song_->warpOffsets[row.warp];
    warpStart_ = rowStart_;
    bypassHeads_ = row.bypassHeads;
    localHeadMask_ = 0;
    for (int g = 0; g < groups; ++g) {
        int index = row.headWarps[g];
        headClocks_[g].offsets = index < 0 ? nullptr : &song_->warpOffsets[index];
        if (headClocks_[g].offsets) localHeadMask_ |= 1 << g;
    }
}

void Engine::refreshTickThreshold() {
    int duration = clockOne;
    if (warp_) {
        int tick = int(std::max<int64_t>(0, tick_ - warpStart_) % int(warp_->size() - 1));
        duration = (*warp_)[tick + 1] - (*warp_)[tick];
    }
    tickThreshold_ = int64_t(rate_) * 60 * duration;
    linearTickStart_ = linearTime(std::max<int64_t>(0, tick_));
}

int64_t Engine::framesAfterTicks(int group, int64_t numerator, int denominator) const {
    if (bypassHeads_ & (1 << group)) return numerator * rate_ * 60 / (int64_t(denominator) * bpm_ * ppqn);
    const auto& clock = headClocks_[group];
    if (clock.offsets && clock.tick > 0) {
        int64_t authored = (clock.tick - 1) * clockOne;
        int64_t base = clock.origin - warpStart_ * clockOne;
        int64_t begin = base + warpTime(clock.offsets, authored);
        int64_t end = base + warpTime(clock.offsets, authored + numerator * clockOne / denominator);
        int64_t duration = warpTime(warp_, end) - warpTime(warp_, begin);
        return int64_t(double(duration) * rate_ * 60 / (int64_t(clockOne) * bpm_ * ppqn));
    }
    if (!warp_) return numerator * rate_ * 60 / (int64_t(denominator) * bpm_ * ppqn);
    int period = int(warp_->size()) - 1;
    int start = int(std::max<int64_t>(0, tick_ - warpStart_) % period);
    int64_t end = start + numerator / denominator;
    int slot = int(end % period);
    int width = (*warp_)[slot + 1] - (*warp_)[slot];
    int64_t delta = (end / period) * warp_->back() + (*warp_)[slot] - (*warp_)[start];
    int64_t units = delta * denominator + width * (numerator % denominator);
    return units * rate_ * 60 / (int64_t(clockOne) * denominator * bpm_ * ppqn);
}

void Engine::jumpTo(int encoded) {
    int target = (encoded - 1) / cells, cell = (encoded - 1) % cells;
    if (cell % 16 >= gridSize_ || cell / 16 >= gridSize_) return;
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

void Engine::scheduleHeads(bool sharedTick, int pads, int offset, MidiBlock& midi) {
    const int timedHeads = localHeadMask_ | bypassHeads_;
    int advance = sharedTick ? ((1 << groups) - 1) & ~timedHeads : 0;
    if (!timedHeads) {
        if (advance || pads) step(advance, pads, offset, midi);
        return;
    }
    const int64_t current = tick_ * clockOne;
    const int64_t linearNow = bypassHeads_ ? linearTickStart_ + phase_ / (int64_t(rate_) * 60) : 0;
    for (;;) {
        for (int g = 0; g < groups; ++g) {
            if (!(timedHeads & (1 << g))) continue;
            auto& clock = headClocks_[g];
            bool bypass = (bypassHeads_ & (1 << g)) != 0;
            if (bypass) {
                if (clock.due > linearNow) continue;
            } else {
                if (clock.due >= current + clockOne) continue;
                int64_t fraction = std::max<int64_t>(0, clock.due - current);
                int64_t threshold = tickThreshold_ / clockOne * fraction
                    + (tickThreshold_ % clockOne) * fraction / clockOne;
                if (phase_ < threshold) continue;
            }
            advance |= 1 << g;
            clock.due = clock.origin + warpTime(bypass ? nullptr : clock.offsets, ++clock.tick * clockOne);
        }
        if (!advance && !pads) break;
        step(advance, pads, offset, midi);
        advance = pads = 0;
    }
}

void Engine::step(int groupsToAdvance, int pads, int offset, MidiBlock& midi) {
    int triggered = pads;
    for (int p = 0; p < planes; ++p) {
        std::bitset<cells> seen, contact;
        for (int g = 0; g < groups; ++g) {
            auto& head = heads_[p][g];
            if ((groupsToAdvance & (1 << g)) && head.advance() && p == 0) triggered |= 1 << g;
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
    if (cell % 16 >= gridSize_ || cell / 16 >= gridSize_) return;
    if (!hitsEnabled_.test(cell)) return;
    auto read = [&](int p) { return table_[p][heads_[p][g].position()]; };
    Strike strike {table_[0][cell], read(1), read(3)};
    if (!manual && (!strike.velocity || int(random(seed_) % 100) >= read(2))) return;
    if (!strike.velocity) strike.velocity = 100;
    if (group_[g].mode == sliceMode) strike.slice = slices_[g][cell];
    int route = (g * cells + cell) * lockFields;
    auto end = locks_.begin() + lockCount_;
    auto first = std::lower_bound(locks_.begin(), end, route, [](const CellLock& lock, int key) { return lock.key < key; });
    for (auto lock = first; lock != end && lock->key < route + lockFields; ++lock) {
        int field = lock->key - route;
        if (field == DrumNote) continue;
        strike.lockMask |= uint64_t(1) << field;
        strike.locked[field] = lock->value;
    }
    repeat_[g] = {};
    if (strike.fx >= firstBurst) {
        const auto& burst = bursts_[strike.fx - firstBurst];
        int count = std::clamp(burst[0], 1, burstEvents);
        int64_t dwell = manual && previewCell >= 0 ? stepTicks : heads_[0][g].duration();
        for (int i = 0; i < count; ++i) {
            const auto* event = burst.data() + 1 + i * 3;
            Strike child = strike;
            child.velocity = std::clamp(strike.velocity * event[2] / 100, 1, 127);
            child.fx = 0;
            child.transpose = std::clamp(event[1], -48, 48);
            int64_t shift = framesAfterTicks(g, dwell * std::clamp(event[0], 0, 999), 1000);
            if (shift == 0) fire(g, child, offset, midi);
            else repeat_[g][i] = {child, frame_ + shift};
        }
        return;
    }
    if (strike.fx == 4)
        for (auto& voice : voices_[g]) voice.level *= .02f;
    fire(g, strike, offset, midi);
    int count = strike.fx == 2 ? 1 : (strike.fx == 3 ? 2 : 0);
    for (int i = 0; i < count; ++i) {
        strike.velocity = std::max(1, strike.velocity * 3 / 4);
        repeat_[g][i] = {strike, frame_ + framesAfterTicks(g, (i + 1) * ppqn, 12)};
    }
}

void Engine::fire(int g, const Strike& strike, int offset, MidiBlock& midi) {
    auto config = group_[g];
    hits_[g] = frame_ + rate_ / 9;
    bool drum = config.mode == 2;
    bool addressed = config.model == sliceModel && strike.slice >= 0;
    int note = addressed ? (48 + strike.slice) % 128
        : std::clamp((drum ? config.drumNote : strike.note) + strike.transpose, 0, 127);
    if ((config.output & 2) && midi.count < midiCapacity)
        midi.hits[midi.count++] = {offset, config.channel, note, strike.velocity};
    if (!(config.output & 1) || (config.model >= drumModels && !config.sample)) return;
    if (strike.lockMask) {
        int toneOffset = voiceWords + int(config.synthesis) * synthesisWords;
        bool changed = false;
        for (int field = 1; field < voiceWords; ++field) {
            if (!(strike.lockMask & (uint64_t(1) << field))) continue;
            config.patch[field] = strike.locked[field];
            changed = true;
        }
        if (config.model < drumModels) {
            for (int i = 0; i < synthesisWords; ++i) {
                if (!(strike.lockMask & (uint64_t(1) << (toneOffset + i)))) continue;
                config.tone[i] = strike.locked[toneOffset + i];
                changed = true;
            }
        }
        if (changed) prepareVoice(config);
    }
    auto& pair = voices_[g];
    auto& voice = pair[pair[0].lastAmp <= pair[1].lastAmp ? 0 : 1];
    startVoice(voice, config, strike, g, note);
}

void Engine::previewPreset(int g, int model, int synthesis, int mode, int slices, int cueEnd, const int* patch) {
    if (g < 0) {
        auto& envelope = presetPreview_.amplitude;
        envelope.atRelease = envelope.at(presetPreview_.age);
        envelope.gate = presetPreview_.age;
        envelope.release = std::min(envelope.release, std::max(1, rate_ / 100));
        return;
    }
    if (g >= groups || model < 0 || model >= engineCount) return;
    Group config;
    config.model = model;
    config.mode = mode;
    config.slices = std::clamp(slices, 2, 16);
    config.synthesis = static_cast<Synthesis>(std::clamp(synthesis, 0, 2));
    config.sample = model >= drumModels ? group_[g].sample : nullptr;
    if (model >= drumModels && !config.sample) return;
    std::copy_n(patch, voiceWords, config.patch.begin());
    std::copy_n(patch + voiceWords, synthesisWords, config.tone.begin());
    prepareVoice(config);
    Strike strike {48, 112, 0};
    if (model == sliceModel) strike.slice = 0;
    startVoice(presetPreview_, config, strike, g, 48, cueEnd);
}

void Engine::startVoice(Voice& voice, const Group& config, const Strike& strike, int g, int note, int cueEnd) {
    bool drum = config.mode == 2;
    bool addressed = config.model == sliceModel && strike.slice >= 0;
    int length = config.sample ? int(config.sample->stereo.size() / 2) : 0;
    bool marked = config.model == sliceModel && cueEnd < 0 && !config.sample->cuts.empty();
    int count = marked ? int(config.sample->cuts.size()) : config.model == sliceModel ? std::min(config.slices, length) : 1;
    if (addressed && strike.slice >= count) return;
    voice = {};
    voice.level = .34f * strike.velocity / 127.f;
    voice.model = config.model;
    voice.amplitude = config.amplitude;
    voice.filter = config.filter;
    voice.cutoff = config.cutoff;
    voice.damping = config.damping;
    voice.amount = config.amount;
    voice.filtered = config.cutoff < 18000.f || config.damping < 2.f || config.amount != 0.f;
    voice.noise = (uint32_t(frame_) ^ (0x9e3779b9u + g)) | 1u;
    voice.modPhase = float((voice.noise >> 12) & 255u) / 256.f;
    float ratio = std::clamp(ratios_[drum || addressed ? 48 + strike.transpose : note], .0625f, 8.f);
    if (config.model < drumModels) {
        voice.synthesis = config.synthesis;
        if (config.synthesis == Synthesis::FM) voice.drum = config.drum;
        else if (config.synthesis == Synthesis::Reson) voice.reson = config.reson;
        else voice.table = config.table;
        voice.step = pitchStep_[config.model] * ratio * config.tune;
        return;
    }
    voice.sample = config.sample;
    const auto& cuts = voice.sample->cuts;
    int slice = addressed ? strike.slice : drum ? 0 : (note - 48 + 64 * count) % count;
    voice.start = marked ? cuts[slice] : length * slice / count;
    voice.end = marked ? (slice + 1 < count ? cuts[slice + 1] : length) : length * (slice + 1) / count;
    if (config.model == sliceModel && cueEnd > 0) voice.end = std::min(cueEnd, length);
    if (config.model == sliceModel && config.mode == 0) ratio = 1.f;
    bool reverse = strike.fx == 1;
    voice.position = reverse ? voice.end - 1 : voice.start;
    voice.speed = ratio * config.tune * voice.sample->rate / rate_ * (reverse ? -1 : 1);
}

std::array<float, 2> Engine::sound(Voice& v) {
    if (v.level < .000015f || v.amplitude.finished(v.age)) {
        v.lastAmp = v.level = 0;
        return {};
    }
    int age = v.age++;
    float amplitude = v.level * v.amplitude.at(age);
    std::array<float, 2> signal;
    if (v.sample) {
        if (v.position < v.start || v.position >= v.end) { v.lastAmp = v.level = 0; return {}; }
        int i = int(v.position), next = std::min(i + 1, v.end - 1);
        float f = float(v.position - i);
        float end = float(v.speed > 0 ? v.end - v.position : v.position - v.start + 1);
        float fade = std::min(1.f, end / (v.edgeFade * float(std::abs(v.speed))));
        const auto& pcm = v.sample->stereo;
        v.position += v.speed;
        signal = {float(pcm[2 * i] + f * (pcm[2 * next] - pcm[2 * i])) / 32768.f,
                  float(pcm[2 * i + 1] + f * (pcm[2 * next + 1] - pcm[2 * i + 1])) / 32768.f};
        amplitude *= fade;
    } else {
        float mono;
        switch (v.synthesis) {
            case Synthesis::Reson: mono = reson(v, age); break;
            case Synthesis::Table: mono = wavetable(v, age); break;
            default: mono = drum(v, age); break;
        }
        signal = {mono, mono};
    }
    if (v.filtered) filter(v, signal, age);
    v.lastAmp = amplitude;
    return {signal[0] * amplitude, signal[1] * amplitude};
}

void Engine::filter(Voice& v, std::array<float, 2>& signal, int age) const {
    if (age == 0 || (v.amount != 0.f && (age & 15) == 0)) {
        float cutoff = std::clamp(v.cutoff * std::exp2(v.amount * v.filter.at(age)), 20.f, .43f * rate_);
        float g = std::tan(.5f * tau * cutoff / rate_);
        v.a1 = 1.f / (1.f + g * (g + v.damping));
        v.a2 = g * v.a1;
        v.a3 = g * v.a2;
    }
    for (int channel = 0; channel < 2; ++channel) {
        float difference = signal[channel] - v.integrator2[channel];
        float band = v.a1 * v.integrator1[channel] + v.a2 * difference;
        float low = v.integrator2[channel] + v.a2 * v.integrator1[channel] + v.a3 * difference;
        v.integrator1[channel] = 2.f * band - v.integrator1[channel];
        v.integrator2[channel] = 2.f * low - v.integrator2[channel];
        signal[channel] = low;
    }
}

float Engine::sine(float phase) const {
    // A one-cycle offset also covers the negative phase excursion from FM.
    float position = (phase + 1.f) * sineSize;
    int index = int(position);
    float first = sine_[index & (sineSize - 1)];
    return first + (position - index) * (sine_[(index + 1) & (sineSize - 1)] - first);
}

float Engine::drum(Voice& v, int age) {
    const auto& drum = v.drum;
    float carrierStep = std::min(.44f, v.step * (1.f + drum.bend * v.pitchEnvelope));
    float modStep = std::min(.44f, carrierStep * drum.ratio);
    float nearLimit = std::clamp((.47f - carrierStep - modStep) / (.01f + modStep), 0.f, 1.f);
    float mod = sine(v.modPhase);
    float tone = sine(v.phase + mod * drum.index * v.fmEnvelope * nearLimit);
    v.phase += carrierStep;
    v.modPhase += modStep;
    if (v.phase >= 1.f) v.phase -= 1.f;
    if (v.modPhase >= 1.f) v.modPhase -= 1.f;

    float white = float(random(v.noise) >> 8) * (2.f / 16777216.f) - 1.f;
    v.noiseLow += noiseSmoothing_ * (white - v.noiseLow);
    float bright = white - v.noiseLow;
    float impact = drum.impact * std::max(0.f, 1.f - 150.f * age / rate_);
    float noise = drum.noise * v.noiseEnvelope;
    v.pitchEnvelope = std::max(1.e-9f, v.pitchEnvelope * drum.bendFall);
    v.fmEnvelope = std::max(1.e-9f, v.fmEnvelope * drum.indexFall);
    v.noiseEnvelope = std::max(1.e-9f, v.noiseEnvelope * drum.noiseFall);

    switch (v.model) {
        case 0: return .86f * tone * (1.23f - .23f * tone * tone) + impact * bright + noise * v.noiseLow;
        case 1: return .45f * tone * (.45f + .55f * v.fmEnvelope)
            + noise * (bright + .44f * v.noiseLow) + impact * bright;
        case 2: return .25f * tone * (.66f + .34f * mod * nearLimit) + (impact + noise) * bright;
        case 3: return .62f * tone * (.55f + .45f * mod * nearLimit) + (impact + noise) * bright;
        case 4: return .78f * tone + .12f * mod * v.fmEnvelope * nearLimit + impact * bright + noise * v.noiseLow;
        default: {
            int period = std::max(1, rate_ / 126);
            float cluster = .33f;
            if (age < 3 * period) {
                float rise = std::max(0.f, 1.f - 1.4f * (age % period) / period);
                cluster += .67f * rise * rise;
            }
            return noise * cluster * (bright + .6f * v.noiseLow) + impact * bright + .15f * tone * v.fmEnvelope;
        }
    }
}

float Engine::reson(Voice& v, int age) {
    float body = 0;
    for (int i = 0; i < ResonPatch::modes; ++i) {
        auto& mode = v.reson.mode[i];
        float step = v.step * mode.ratio;
        float guard = std::clamp((.43f - step) / .065f, 0.f, 1.f);
        if (guard > 0.f) {
            auto& phase = v.modalPhase[i];
            body += sine(phase) * mode.level * guard;
            phase += step;
            if (phase >= 1.f) phase -= 1.f;
        }
        mode.level = std::max(1.e-9f, mode.level * mode.fall);
    }
    float white = float(random(v.noise) >> 8) * (2.f / 16777216.f) - 1.f;
    v.noiseLow += noiseSmoothing_ * (white - v.noiseLow);
    float impact = v.reson.strike * std::max(0.f, 1.f - 120.f * age / rate_);
    float noise = v.reson.noise * v.noiseEnvelope;
    v.noiseEnvelope = std::max(1.e-9f, v.noiseEnvelope * v.reson.noiseFall);
    return .90f * body + (white - v.noiseLow) * impact + (white - .48f * v.noiseLow) * noise;
}

float Engine::wavetable(Voice& v, int age) {
    const auto& table = v.table;
    float step = std::min(.44f, v.step * (1.f + table.bend * v.pitchEnvelope));
    if ((age & 7) == 0) v.tableDetail = TableWaves::detail(step);
    float tone = waves_.read(table.bank, v.phase, table.shape + table.scan * v.fmEnvelope, v.tableDetail);
    v.phase += step;
    if (v.phase >= 1.f) v.phase -= 1.f;
    float white = float(random(v.noise) >> 8) * (2.f / 16777216.f) - 1.f;
    v.noiseLow += noiseSmoothing_ * (white - v.noiseLow);
    float impact = table.impact * std::max(0.f, 1.f - 150.f * age / rate_);
    float noise = table.noise * v.noiseEnvelope;
    v.pitchEnvelope = std::max(1.e-9f, v.pitchEnvelope * table.pitchFall);
    v.fmEnvelope = std::max(1.e-9f, v.fmEnvelope * table.scanFall);
    v.noiseEnvelope = std::max(1.e-9f, v.noiseEnvelope * table.noiseFall);
    return .78f * tone + (white - v.noiseLow) * impact + (white - .55f * v.noiseLow) * noise;
}

void Engine::render(int16_t* stereo, int frames, bool playing, int pads, int jump, bool rewind,
                    int64_t* display, MidiBlock& midi, int preview, int queue) {
    midi.count = 0;
    if (rewind) reset();
    if (song_ && queue > 0 && queue <= int(song_->rows.size())) {
        queuedRow_ = queue - 1;
        queueAt_ = tick_ < 0 ? 0 : (tick_ / (4 * ppqn) + 1) * (4 * ppqn);
    }
    playing = playing && !songFinished_;
    if (jump > 0 && jump <= planes * groups * cells) jumpTo(jump);
    if (!playing && preview > 0 && preview <= groups * cells)
        hit((preview - 1) / cells, 0, midi, true, (preview - 1) % cells);
    if (preview > groups * cells && preview <= groups * (cells + 1))
        fire(preview - groups * cells - 1, {48, 112, 0}, 0, midi);
    for (int i = 0; i < frames; ++i, ++frame_) {
        if (playing && (tick_ < 0 || phase_ >= tickThreshold_)) {
            do {
                if (tick_ >= 0) phase_ -= tickThreshold_;
                if (song_ && !advanceSong()) { playing = false; break; }
                ++tick_;
                refreshTickThreshold();
                scheduleHeads(true, pads, i, midi);
                pads = 0;
            } while (phase_ >= tickThreshold_);
        } else if (playing && (localHeadMask_ || bypassHeads_)) scheduleHeads(false, pads, i, midi);
        else if (pads) {
            for (int g = 0; g < groups; ++g)
                if (pads & (1 << g)) hit(g, i, midi, true);
        }
        pads = 0;
        if (playing) phase_ += int64_t(bpm_) * ppqn * clockOne;
        float left = 0, right = 0;
        for (int g = 0; g < groups; ++g) {
            for (auto& repeat : repeat_[g]) {
                if (repeat.frame && repeat.frame <= frame_) {
                    fire(g, repeat.strike, i, midi);
                    repeat.frame = 0;
                }
            }
            auto& mix = group_[g];
            if (mix.mixFrames > 0) {
                --mix.mixFrames;
                mix.left = mix.mixFrames ? mix.left + mix.deltaLeft : mix.targetLeft;
                mix.right = mix.mixFrames ? mix.right + mix.deltaRight : mix.targetRight;
            }
            for (auto& voice : voices_[g]) {
                auto sample = sound(voice);
                left += sample[0] * mix.left;
                right += sample[1] * mix.right;
            }
        }
        auto audition = sound(slicePreview_);
        auto preset = sound(presetPreview_);
        left += audition[0] + preset[0];
        right += audition[1] + preset[1];
        stereo[i * 2] = int16_t(std::clamp(left, -1.f, 1.f) * 32767.f);
        stereo[i * 2 + 1] = int16_t(std::clamp(right, -1.f, 1.f) * 32767.f);
    }
    describe(display, playing);
}

void Engine::describe(int64_t* display, bool playing) const {
    display[0] = (tick_ + 1) | (int64_t(playing) << 48) | (int64_t(1) << 49);
    for (int p = 0; p < planes; ++p) {
        int64_t positions = 0, reverse = 0, visits = 0;
        std::array<uint64_t, cells / 64> flash {};
        for (int g = 0; g < groups; ++g) {
            positions |= int64_t(heads_[p][g].position()) << (8 * g);
            visits |= int64_t(heads_[p][g].index) << (8 * g);
            if (heads_[p][g].direction < 0) reverse |= 1 << g;
        }
        for (int c = 0; c < cells; ++c)
            if (flashes_[p][c] > frame_) flash[c / 64] |= uint64_t(1) << (c % 64);
        const auto index = 1 + displayStride * p;
        display[index] = positions;
        for (int bank = 0; bank < int(flash.size()); ++bank)
            display[index + 1 + bank] = static_cast<int64_t>(flash[bank]);
        display[index + displayStride - 1] = reverse;
        display[displayHeads + p] = visits;
    }
    for (int g = 0; g < groups; ++g)
        display[1 + displayStride * planes + g] = hits_[g] > frame_;
    display[displaySong] = song_ ? (int64_t(song_->token) << 24) | (int(songFinished_) << 16)
        | ((queuedRow_ + 1) << 8) | (songRow_ + 1) : 0;
    display[displayWarp] = songRow_ >= 0 ? tick_ - rowStart_ : -1;
}
}
