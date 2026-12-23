#include "Engine.h"

#include <algorithm>
#include <cmath>

namespace trkr {
namespace {
constexpr float tau = 6.2831853f;
constexpr float c3Frequency = 130.81278265f;
// ROUT's struck drum, pitched patch and sample use distinct velocity responses.
constexpr float drumGain = .46f, synthGain = .23f, sampleGain = .66f;
constexpr float centerGain = .70710678f;
constexpr int auditionVelocity = 112;
// A grid hit has velocity but no contact area. Use ROUT's preset audition contact.
constexpr float contact = .55f;
constexpr float drumBrightness = .58f + .42f * contact;

float outputSample(float input) {
    return input / (1.f + std::abs(input));
}
constexpr float referencePeak = .12589254f;
constexpr std::array<float, drumModels> frequency {51, 176, 3011, 813, 98, 637};
constexpr std::array<int, modelCount> gmNotes {36, 38, 42, 51, 45, 39, 36, 36, 36, 36, 36, 36, 42, 36, 42, 36, 36, 36, 45, 48};
constexpr std::array<int, planes> limits {127, 127, 100, glitchFx};
constexpr int defaultVelocity = 100, defaultChance = 100;

// Match the saved rate IDs in Pattern.
constexpr std::array<int, 9> rateStepTicks {48, 24, 12, 96, 72, 16, 8, 6, 3};
constexpr std::array<int, 5> quantizeTicks {0, ppqn, ppqn / 2, ppqn / 4, ppqn / 8};

int scaledTicks(int ticks, int rate) {
    return std::max(1, ticks * rateStepTicks[rate] / stepTicks);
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
    rout::ScannedVoice::initialize();
    rout::MembraneKick::initialize();
    for (auto& string : strings_) string = std::make_shared<rout::ScannedVoice>();
    medium_ = std::make_unique<MediumBody>();
    mediumPreview_ = std::make_unique<MediumBody>();
    s3g_thru_fm::Instrument{}.prepare();
    grainWindow(0, 0.f);
    patternWarp_.reserve(maxWarpTicks + 1);
    for (auto& warp : patternHeadWarps_) warp.reserve(maxWarpTicks + 1);
    for (int i = 0; i < 128; ++i) ratios_[i] = std::exp2((i - 48) / 12.f);
    for (int i = 0; i < sineSize; ++i) sine_[i] = std::sin(tau * i / sineSize);
    reopen(rate);
}

Engine::~Engine() {
    for (auto* sample : workingSamples_) delete sample;
    delete wavPreviewSample_;
    delete song_;
}

int Sample::frameAt(int sourceFrame) const {
    int frames = int(stereo.size() / 2);
    if (!sourceRate) return std::clamp(sourceFrame, 0, frames);
    if (sourceFrame >= sourceFrames) return frames;
    int mapped = int((int64_t(std::max(0, sourceFrame)) * rate + sourceRate / 2) / sourceRate);
    return std::min(mapped, frames);
}

void Engine::setOutputGain(float gain, float trim) {
    trimTarget_ = std::clamp(trim, .125f, 8.f);
    outputTarget_ = std::clamp(gain, .125f, 8.f);
}

void Engine::checkOutput(int channels) {
    checkChannels_ = channels & 3;
    checkFrames_ = checkChannels_ ? rate_ : 0;
}

void Engine::reopen(int rate) {
    clearLockGlides();
    meterCursor_ = meterCount_ = meterPhase_ = 0;
    meterPeak_ = meterPower_ = {};
    phase_ = (phase_ / rate_) * rate + (phase_ % rate_) * rate / rate_;
    rate_ = rate;
    medium_->prepare(rate_);
    mediumPreview_->prepare(rate_);
    mixFx_.prepare(rate_);
    outputHighPass_.prepare(rate_);
    priorityDuck_.prepare(rate_);
    for (auto& density : resonDensity_) density.prepare(rate_);
    for (auto& effect : glitches_) {
        effect.clear();
        effect.buffer.resize(rate_ * maxGlitchMs / 1000);
    }
    loadFadeFrame_ = loadFadeLength_ = 0;
    mixerReady_ = false;
    voices_ = {};
    collisionVoices_ = {};
    voiceTails_ = {};
    collisionTails_ = {};
    stealFadeFrames_ = std::max(2, rate_ / 250);
    collisionFlashes_ = {};
    hitReadouts_ = {};
    slicePreview_ = {};
    presetPreview_ = {};
    repeat_ = {};
    for (int g = 0; g < groups; ++g) clearTimedHits(g);
    flashes_ = {};
    for (int m = 0; m < drumModels; ++m) pitchStep_[m] = frequency[m] / rate_;
    noiseSmoothing_ = 1.f - std::exp(-tau * 1900.f / rate_);
    drumDcSlew_ = -std::expm1(-tau * 18.f / rate_);
    outputGain_ = trimGain_ = 1.f;
    outputPeak_ = outputPower_ = 0;
    checkFrames_ = 0;
    outputSlew_ = std::min(1.f, 250.f / rate_);
    if (song_ && songRow_ >= 0) configureSongRow();
    refreshTickThreshold();
}

Song* Engine::swapSong(Song* next) {
    Song* old = song_;
    if (old) for (int g = 0; g < groups; ++g) bindSample(g, workingSamples_[g]);
    song_ = next;
    songMicrotime_ = song_ && song_->microtime;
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
    if (frames < attack) {
        float t = float(frames) / attack;
        return t + curve * t * (1.f - t);
    }
    if (frames >= attack + decay) return sustain;
    float t = 1.f - float(frames - attack) / decay;
    return sustain + (1.f - sustain) * t;
}

float Engine::Envelope::at(int frames) const {
    if (frames < gate) return held(frames);
    if (frames >= gate + release) return 0;
    float t = 1.f - float(frames - gate) / release;
    return atRelease * t;
}

bool Engine::Envelope::finished(int frames) const {
    return frames >= gate + release
        || (sustain == 0.f && gate >= attack + decay && frames >= attack + decay);
}

Engine::Envelope Engine::envelope(const int* data, int start, int curve) const {
    auto frames = [&](int ms) { return int(int64_t(ms) * rate_ / 1000); };
    Envelope result;
    result.attack = frames(std::clamp(data[start], start == AmpAttack ? 1 : 0, 1000));
    result.decay = frames(std::clamp(data[start + 1], 0, 4000));
    result.sustain = std::clamp(data[start + 2], 0, 100) / 100.f;
    result.release = frames(std::clamp(data[start + 3], start == AmpAttack ? 1 : 0, 4000));
    result.gate = frames(std::clamp(data[Gate], 1, 30000));
    result.curve = .01f * std::clamp(curve, -100, 100);
    result.atRelease = result.held(result.gate);
    return result;
}

WorkingLoad* Engine::queueWorkingLoad(WorkingLoad* load) {
    auto* previous = pendingLoad_.release();
    pendingLoad_.reset(load);
    constexpr int bar = 4 * ppqn;
    loadAt_ = tick_ < 0 ? 0 : (tick_ / bar + 1) * bar;
    return previous;
}

WorkingLoad* Engine::takeWorkingLoad() { return appliedLoad_.release(); }

void Engine::applyWorkingLoad(int64_t nextTick) {
    if (!pendingLoad_ || appliedLoad_ || song_) return;
    hold_ = {};
    gridEvents_ = {};
    auto& load = *pendingLoad_;
    for (int g = 0; g < groups; ++g) clearTimedHits(g);
    if (load.replacements) {
        const int fade = std::clamp(rate_ / 500, 1, int(loadFade_.size()));
        loadFadeFrame_ = loadFadeLength_ = 0;
        std::fill_n(loadFade_.begin(), fade, MixFx::Stereo{});
        for (int g = 0; g < groups; ++g) {
            if (!(load.replacements & (1 << g))) continue;
            auto* old = workingSamples_[g];
            if (old) {
                // Render a short ramp from outgoing WAV voices before releasing their memory.
                const auto addSample = [&](int i, const MixFx::Stereo& sample, float gain) {
                    loadFade_[i][0] += sample[0] * group_[g].left * gain;
                    loadFade_[i][1] += sample[1] * group_[g].right * gain;
                };
                for (Voice* active : {&voices_[g][0], &voices_[g][1], &collisionVoices_[g]}) {
                    auto& voice = *active;
                    if (voice.sample != old || voice.level <= 0) continue;
                    loadFadeLength_ = fade;
                    for (int i = 0; i < fade; ++i) {
                        auto sample = sound(voice);
                        float gain = 1.f - float(i) / fade;
                        addSample(i, sample, gain);
                    }
                }
                for (auto* tails : {&voiceTails_[g], &collisionTails_[g]}) {
                    for (auto& tail : tails->voices) {
                        if (!tail.remaining || tail.voice.sample != old) continue;
                        loadFadeLength_ = fade;
                        for (int i = 0; i < fade && tail.remaining; ++i)
                            addSample(i, soundTail(tail), 1.f - float(i) / fade);
                    }
                }
            }
            load.samples[g].reset(swapSample(g, load.samples[g].release()));
        }
    }
    if (load.restartPaths) {
        // The working tempo belongs to the project. Exchange the sequencer
        // data at the downbeat and preserve the running transport counter.
        load.settings[0] = bpm_;
        configure(load.settings.data());
        patternWarp_.assign(load.warps[0].begin(), load.warps[0].end());
        warp_ = patternWarp_.empty() ? nullptr : &patternWarp_;
        warpStart_ = rowStart_ = nextTick;
        bypassHeads_ = patternBypassHeads_ = load.bypass;
        localHeadMask_ = 0;
        for (int g = 0; g < groups; ++g) {
            auto& warp = patternHeadWarps_[g];
            warp.assign(load.warps[g + 1].begin(), load.warps[g + 1].end());
            headClocks_[g].offsets = warp.empty() ? nullptr : &warp;
            if (!warp.empty()) localHeadMask_ |= 1 << g;
        }
        resetHeads();
    } else {
        // Room and delay tails stay in the engine. Upcoming hits use the
        // new voices, without moving any rhythmic heads or warp clocks.
        repeat_ = {};
        configureVoices(load.settings.data(), false);
    }
    setMixer(load.mutes, load.solos);
    appliedLoad_ = std::move(pendingLoad_);
}

Sample* Engine::swapSample(int group, Sample* next) {
    auto* old = workingSamples_[group];
    workingSamples_[group] = next;
    if (!songKit()) bindSample(group, next);
    return old;
}

void Engine::bindSample(int group, Sample* next) {
    auto* old = group_[group].sample;
    if (old == next) return;
    group_[group].sample = next;
    cutPaths_[group] = {};
    collisionCuts_[group] = {};
    glitches_[group].clear();
    if (old) {
        if (voices_[group][hitReadouts_[group].voice].sample == old) hitReadouts_[group] = {};
        for (auto& voice : voices_[group])
            if (voice.sample == old) voice = {};
        if (collisionVoices_[group].sample == old) collisionVoices_[group] = {};
        for (auto* tails : {&voiceTails_[group], &collisionTails_[group]})
            for (auto& tail : tails->voices)
                if (tail.voice.sample == old) tail = {};
    }
    if (old && slicePreview_.sample == old) slicePreview_ = {};
    if (old && presetPreview_.sample == old) presetPreview_ = {};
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
    startSamplePreview(sample, sample->frameAt(start), sample->frameAt(end));
}

Sample* Engine::swapWavPreview(Sample* sample) {
    auto* old = wavPreviewSample_;
    wavPreviewSample_ = sample;
    startSamplePreview(sample, 0, int(sample->stereo.size() / 2));
    return old;
}

Sample* Engine::takeFinishedWavPreview() {
    if (slicePreview_.sample == wavPreviewSample_) {
        if (slicePreview_.level > 0.f) return nullptr;
        slicePreview_ = {};
    }
    auto* finished = wavPreviewSample_;
    wavPreviewSample_ = nullptr;
    return finished;
}

void Engine::startSamplePreview(const Sample* sample, int start, int end) {
    if (start >= end) return;
    auto& v = slicePreview_;
    v = {};
    v.sample = sample;
    v.start = start;
    v.end = end;
    v.position = start;
    v.speed = double(sample->rate) / rate_;
    v.edgeFade = std::max(8, rate_ / 400);
    v.level = sampleGain * (auditionVelocity / 127.f);
    v.amplitude.attack = std::max(1, rate_ / 400);
    v.amplitude.decay = 0;
    v.amplitude.sustain = 1;
    v.amplitude.gate = 30 * rate_ + 1;
}

int Engine::Head::visitDuration(int visit) const {
    if (grid) return warped[visit];
    if (count <= 1) return scaledTicks(time[0], rate);
    return straight ? scaledTicks(stepTicks, rate) : warped[visit];
}

void Engine::Head::setWarpDurations(int recordedTicks) {
    int authored = count > 1 ? count * stepTicks : time[0];
    int division = quantizeTicks[grid];
    if (division) authored = std::max(division, (authored + division / 2) / division * division);
    int loopTicks = std::max(count, scaledTicks(authored, rate));
    int step = division ? scaledTicks(division, rate) : 0;
    int captured = 0, start = 0;
    for (int i = 0; i < count; ++i) {
        captured += time[i];
        // Quantize positions cumulatively so the last visit ends on the loop boundary.
        int boundary = int((int64_t(captured) * loopTicks + recordedTicks / 2) / recordedTicks);
        if (step && i + 1 < count) boundary = (boundary + step / 2) / step * step;
        int end = std::clamp(boundary, start + 1, loopTicks - (count - i - 1));
        warped[i] = end - start;
        start = end;
    }
}

bool Engine::Head::advance() {
    if (count == 0) return false;
    if (!fresh) {
        if (--remaining > 0) return false;
        index = (index + direction + count) % count;
    }
    fresh = false;
    remaining = duration();
    return true;
}

void Engine::setGridHold(int lane, int sheet, int first, int last, int direction, int timing) {
    if (lane < 0 || lane >= groups || sheet < 0 || sheet >= sheets || first < 0 || first >= cells
            || (sheet == 0 && (first >= heads_[0][lane].count || last < 0 || last >= heads_[0][lane].count))) {
        hold_ = {};
        return;
    }
    direction = direction < 0 ? -1 : 1;
    // Extending or contracting the same span keeps its place if the visit is still inside.
    bool same = hold_.lane == lane && hold_.sheet == sheet && hold_.first == first && hold_.direction == direction;
    int count = std::max(1, heads_[0][lane].count);
    auto distance = [&](int visit) { return ((visit - first) * direction + count) % count; };
    if (!same || (sheet == 0 && distance(hold_.visit) > distance(last))) {
        hold_.visit = first;
        hold_.fresh = true;
    }
    hold_.lane = lane; hold_.sheet = sheet; hold_.first = first; hold_.last = last;
    hold_.direction = direction; hold_.timing = std::clamp(timing, -microtimeMs, microtimeMs);
}

int Engine::playedVisit(int g) const {
    return hold_.lane == g && hold_.sheet == 0 ? hold_.visit : heads_[0][g].index;
}

int Engine::nextPlayedVisit(int g, int visit) const {
    const auto& head = heads_[0][g];
    if (hold_.lane == g && hold_.sheet == 0)
        return visit == hold_.last ? hold_.first : (visit + hold_.direction + head.count) % head.count;
    return (visit + head.direction + head.count) % head.count;
}

int Engine::playedCell(int p, int g) const {
    if (hold_.lane == g && hold_.sheet == p && p != 0) return hold_.first;
    const auto& head = heads_[p][g];
    return head.count ? head.cell[p == 0 ? playedVisit(g) : head.index] : -1;
}

uint64_t Engine::gridAddresses(int g, int trigger) const {
    // Nine bits per sheet: zero is no source, cells 0–255 are encoded as 1–256.
    uint64_t addresses = trigger + 1;
    for (int p = 1; p < sheets; ++p) {
        int cell = playedCell(p, g);
        if (p == timingPlane && cell < 0) cell = trigger;
        addresses |= uint64_t(cell + 1) << (9 * p);
    }
    return addresses;
}

void Engine::gridEvent(int g, uint64_t addresses, int velocity, bool subdivision) {
    if (!addresses) return;
    auto& slot = gridEvents_[g][gridWrite_[g]];
    slot = {addresses | (uint64_t(velocity) << 45) | (uint64_t(subdivision) << 52), frame_};
    gridWrite_[g] = (gridWrite_[g] + 1) % gridHistory;
}

void Engine::setTempo(int bpm) {
    bpm_ = std::clamp(bpm, minBpm, maxBpm);
    mixFx_.setTempo(bpm_);
}

bool hasMicrotime(const int* words) {
    int size = activeGridSize(words[gridSizeOffset]);
    auto hasOffsets = [&](int plane, int lane, bool onlyOverride) {
        auto* path = words + pathOffset(plane, lane);
        int count = std::clamp(path[0], 0, maxPoints);
        bool visible = false;
        auto offset = [&](int packed, int cell) {
            if (!onlyOverride) return visitMicrotime(words, lane, packed, cell);
            int override = packed >> 8;
            return override == neutralMicrotimeOverride ? 0 : override;
        };
        for (int i = 0; i < count; ++i) {
            int packed = path[2 + i * 2], cell = packed & 255;
            if (cell / 16 >= size || cell % 16 >= size) continue;
            visible = true;
            if (offset(packed, cell) != 0) return true;
        }
        if (visible || count == 0) return false;
        int packed = path[2], cell = packed & 255;
        int edge = size - 1;
        return offset(packed, std::min(cell / 16, edge) * 16 + std::min(cell % 16, edge)) != 0;
    };
    for (int g = 0; g < groups; ++g) {
        if (words[pathOffset(0, g)] <= 0) continue;
        bool cyclic = words[pathOffset(timingPlane, g)] > 0;
        if (hasOffsets(0, g, cyclic) || (cyclic && hasOffsets(timingPlane, g, false))) return true;
    }
    return false;
}

void Engine::configure(const int* words) {
    setTempo(words[0]);
    bounce_ = words[1] & ((1 << sheets) - 1);
    int gridCode = words[gridSizeOffset];
    int gridSize = activeGridSize(gridCode);
    bool resized = gridSize != gridSize_;
    gridSize_ = gridSize;
    if (resized) {
        contacts_ = {};
        flashes_ = {};
    }
    configureLocks(words);
    for (int c = 0; c < cells; ++c) hitsEnabled_.set(c, words[gateOffset + c] != 0);
    for (int slot = 0; slot < burstSlots; ++slot)
        std::copy_n(words + burstOffset + slot * burstWords, burstWords, bursts_[slot].begin());
    microtimeActive_ = hasMicrotime(words);
    for (int p = 0; p < sheets; ++p) {
        if (p < planes)
            for (int c = 0; c < cells; ++c)
                table_[p][c] = std::clamp(words[2 + p * cells + c], 0, limits[p]);
        for (int g = 0; g < groups; ++g) {
            auto& head = heads_[p][g];
            auto* data = words + pathOffset(p, g);
            const bool cyclic = words[pathOffset(timingPlane, g)] > 0;
            auto timing = [&](int visit, int cell) {
                if (p == timingPlane) return words[sliceOffset + g * cells + cell] >> cellMicrotimeBits;
                if (p == 0) return cyclic ? visit >> 8 : visitMicrotime(words, g, visit, cell);
                return 0;
            };
            int stored = std::clamp(data[0], 0, maxPoints), count = 0;
            int rate = std::clamp(data[1] & 15, 0, int(rateStepTicks.size()) - 1);
            int grid = std::clamp(data[1] >> 4, 0, int(quantizeTicks.size()) - 1);
            int previousDuration = head.duration();
            bool changed = resized;
            int recordedTicks = 0;
            for (int i = 0; i < stored; ++i) {
                int visit = data[2 + 2 * i];
                int c = visit & 255;
                if (c % 16 >= gridSize || c / 16 >= gridSize) continue;
                int t = std::clamp(data[3 + 2 * i], 1, ppqn * 16);
                changed |= c != head.cell[count] || t != head.time[count];
                head.cell[count] = c;
                if (p == 0 || p == timingPlane) head.microtime[count] = timing(visit, c);
                head.time[count++] = t;
                recordedTicks += t;
            }
            if (!count) {
                int first = data[2] & 255, edge = gridSize - 1;
                int cell = std::min(first / 16, edge) * 16 + std::min(first % 16, edge);
                int time = std::clamp(data[3], 1, ppqn * 16);
                changed |= cell != head.cell[0] || time != head.time[0];
                head.cell[0] = cell;
                head.time[0] = time;
                // Stored visits outside the active grid retain their temporary pin.
                count = stored == 0 ? 0 : 1;
                recordedTicks = time;
                head.microtime[0] = stored > 0 ? timing(data[2], cell) : 0;
            }
            if (p == 0 && changed) clearTimedHits(g);
            if (p == 0 && count == 0 && head.count > 0) repeat_[g] = {};
            changed |= count != head.count;
            bool straight = (words[straightOffset] & (1 << (p * groups + g))) != 0;
            bool speedChanged = rate != head.rate || straight != head.straight || grid != head.grid;
            head.rate = rate;
            head.grid = grid;
            head.count = count;
            head.straight = straight;
            if ((grid || (!straight && count > 1)) && (changed || speedChanged))
                head.setWarpDurations(recordedTicks);
            if (changed) {
                if (hold_.lane == g && hold_.sheet == p) hold_ = {};
                head.index = 0;
                head.direction = 1;
                head.fresh = true;
            } else if (speedChanged) {
                head.remaining = std::max(1, head.remaining * head.duration() / previousDuration);
            }
        }
    }
    configureVoices(words, true);
}

void Engine::configureVoices(const int* words, bool updateSliceMap) {
    std::array<int, 2 * groups> levelsAndPans {};
    for (int g = 0; g < groups; ++g) {
        const auto* data = words + groupOffset + g * groupWords;
        auto& group = group_[g];
        int model = std::clamp(data[0], 0, modelCount - 1);
        if (group.model != model) cutPaths_[g] = {};
        group.model = model;
        group.output = std::clamp(data[2], 1, 3);
        group.channel = std::clamp(data[3], 0, 15);
        group.mode = std::clamp(data[4], 0, usesRegions(model) ? sliceMode : 2);
        group.slices = std::clamp(data[5], 2, 16);
        if (updateSliceMap) {
            for (int cell = 0; cell < cells; ++cell) {
                const int value = words[sliceOffset + g * cells + cell];
                slices_[g][cell] = value & 127;
                blankCells_[g].set(cell, (value & 128) != 0);
            }
        }
        const auto* patch = words + voicePatchOffset(g, model);
        std::copy_n(words + glitchOffset + g * glitchWords, glitchWords, group.glitch.begin());
        std::copy_n(patch, voiceWords, group.patch.begin());
        group.synthesis = static_cast<Synthesis>(std::clamp(words[synthesisOffset + g], 0, int(Synthesis::FullTable)));
        if (model == fullNoiseModel) {
            std::copy_n(patch + voiceWords, fullNoiseWords, group.extendedTone.begin());
        } else if (model >= membraneModel) {
            std::copy_n(patch + voiceWords + 3, previewToneWords(model, group.synthesis), group.extendedTone.begin());
        } else if (model == lowformModel || model == motionModel) {
            std::copy_n(patch + voiceWords + 1, previewToneWords(model, group.synthesis), group.extendedTone.begin());
        } else if (model < drumModels && fullSynthesis(group.synthesis)) {
            const int offset = extendedPatchOffset(group.synthesis, g, model);
            std::copy_n(words + offset, extendedToneWords(group.synthesis), group.extendedTone.begin());
        } else if (model < drumModels) {
            int address = g * drumModels + group.model;
            const int* tone = group.synthesis == Synthesis::FM ? words + drumOffset + address * drumWords
                : words + synthesisPatchOffset + (address * 2 + int(group.synthesis) - 1) * synthesisWords;
            std::copy_n(tone, synthesisWords, group.tone.begin());
        } else if (model >= cutModel) {
            std::copy_n(patch + voiceWords, synthesisWords, group.tone.begin());
        }
        if (model == grainModel)
            std::copy_n(words + grainControlsOffset + g * grainControlWords, grainControlWords, group.grains.begin());
        if (model == weaveModel) {
            const int* controls = words + weaveControlsOffset + g * weaveControlWords;
            if (controls[WeavePitch] > 0) std::copy_n(controls, weaveControlWords, group.weave.begin());
            else group.weave = weaveDefaults;
        }
        if (sampleEngineLayout(model).words) {
            const int* controls = words + sampleEngineOffset + g * sampleEngineWords;
            if (controls[SampleField] > 0) std::copy_n(controls, sampleEngineWords, group.sampleEngine.begin());
            else group.sampleEngine = sampleEngineDefaults;
        }
        group.filterPeak = model < legacyModelCount ? words[filterPeakOffset + g * legacyModelCount + model] : patch[voiceWords];
        const int curveIndex = model >= membraneModel ? physicalBase(model, g) + voiceWords + 1
            : attackCurveOffset + 2 * (g * (motionModel + 1) + model);
        group.ampCurve = words[curveIndex];
        group.filterCurve = words[curveIndex + 1];
        prepareVoice(group);
        const int* alternate = words + collisionOffset + g * collisionWords;
        for (int other = 0; other < groups; ++other)
            collisionWeights_[g][other] = g == other ? 0 :
                std::clamp(words[collisionPairOffset + g * groups + other], 0, 100);
        auto& collision = collisionGroups_[g];
        int collisionModel = std::clamp(alternate[1], 0, modelCount - 1);
        if (collision.model != collisionModel) collisionCuts_[g] = {};
        collision.model = collisionModel;
        collision.synthesis = static_cast<Synthesis>(std::clamp(alternate[2], 0, int(Synthesis::FullTable)));
        if (collisionModel == fullNoiseModel) {
            std::copy_n(words + collisionNoiseOffset + g * fullNoiseWords, fullNoiseWords, collision.extendedTone.begin());
        } else if (collisionModel >= membraneModel) {
            const int offset = physicalBase(collisionModel, g) + voiceWords + 3 + membraneWords;
            std::copy_n(words + offset, previewToneWords(collisionModel, collision.synthesis), collision.extendedTone.begin());
        } else if (collisionModel == lowformModel || collisionModel == motionModel) {
            int offset = collisionModel == lowformModel ? collisionLowformOffset + g * lowformWords : collisionMotionOffset + g * motionWords;
            std::copy_n(words + offset, previewToneWords(collisionModel, collision.synthesis), collision.extendedTone.begin());
        } else if (collisionModel < drumModels && fullSynthesis(collision.synthesis)) {
            const int offset = extendedPatchOffset(collision.synthesis, g, -1);
            std::copy_n(words + offset, extendedToneWords(collision.synthesis), collision.extendedTone.begin());
        }
        collision.mode = std::clamp(alternate[3], 0, 2);
        collision.slices = group.slices;
        if (collisionModel == grainModel)
            std::copy_n(words + collisionGrainOffset + g * grainControlWords, grainControlWords, collision.grains.begin());
        if (collision.model == weaveModel) {
            const int* controls = words + collisionWeaveOffset + g * weaveControlWords;
            if (controls[WeavePitch] > 0) std::copy_n(controls, weaveControlWords, collision.weave.begin());
            else collision.weave = weaveDefaults;
        }
        if (sampleEngineLayout(collision.model).words) {
            const int* controls = words + collisionSampleEngineOffset + g * sampleEngineWords;
            if (controls[SampleField] > 0) std::copy_n(controls, sampleEngineWords, collision.sampleEngine.begin());
            else collision.sampleEngine = sampleEngineDefaults;
        }
        collision.filterPeak = words[collisionPeakOffset + g];
        collision.ampCurve = words[collisionCurveOffset + 2 * g];
        collision.filterCurve = words[collisionCurveOffset + 2 * g + 1];
        std::copy_n(alternate + collisionHeader, voiceWords, collision.patch.begin());
        std::copy_n(alternate + collisionHeader + voiceWords, synthesisWords, collision.tone.begin());
        if (std::any_of(collisionWeights_[g].begin(), collisionWeights_[g].end(), [](int weight) { return weight > 0; }))
            prepareVoice(collision);
        levelsAndPans[2 * g] = data[1];
        levelsAndPans[2 * g + 1] = words[panOffset + g];
    }
    collisionsEnabled_ = std::any_of(collisionWeights_.begin(), collisionWeights_.end(), [](const auto& row) {
        return std::any_of(row.begin(), row.end(), [](int weight) { return weight > 0; });
    });
    configureMix(levelsAndPans.data(), words + mixFxOffset);
}

void Engine::configureMixer(const int* words) {
    configureMix(words, words + 2 * groups);
}

void Engine::configureMix(const int* levelsAndPans, const int* effects) {
    mixSends_ = false;
    for (int g = 0; g < groups; ++g) {
        auto& group = group_[g];
        group.gain = std::clamp(levelsAndPans[2 * g], 0, 100) / 100.f;
        group.pan = (std::clamp(levelsAndPans[2 * g + 1], -100, 100) + 100) / 200.f;
        std::array<float, fxBusses> targets {};
        for (int bus = 0; bus < fxBusses; ++bus) {
            float amount = .01f * std::clamp(effects[g * fxBusses + bus], 0, 100);
            targets[bus] = amount;
            mixSends_ |= targets[bus] > 0 || group.sends[bus] > 0;
        }
        if (!mixerReady_) {
            group.sends = targets;
            group.sendFrames = 0;
        } else if (group.sendTargets != targets) {
            group.sendFrames = std::max(1, rate_ / 200);
            for (int bus = 0; bus < fxBusses; ++bus)
                group.sendDeltas[bus] = (targets[bus] - group.sends[bus]) / group.sendFrames;
        }
        group.sendTargets = targets;
    }
    mixFx_.configure(effects + groups * fxBusses);
    priorityDuck_.configure(effects + groups * fxBusses + fxControls);
    updateMixTargets();
    mixerReady_ = true;
}

void Engine::prepareVoice(Group& group) const {
    const auto* patch = group.patch.data();
    group.drumNote = patch[DrumNote] < 0 ? gmNotes[group.model] : std::clamp(patch[DrumNote], 0, 127);
    group.amplitude = envelope(patch, AmpAttack, group.ampCurve);
    group.filter = envelope(patch, FilterAttack, group.filterCurve);
    group.tune = ratios_[48 + std::clamp(patch[Tune], -24, 24)];
    group.cutoff = float(std::clamp(patch[Cutoff], 40, 18000));
    group.damping = 2.f - .017f * std::clamp(patch[Resonance], 0, 100);
    if (group.filterPeak > 0) {
        const float peak = std::clamp(float(group.filterPeak), 40.f, std::min(20000.f, .43f * rate_));
        group.amount = std::log2(peak / group.cutoff);
    } else {
        group.amount = .04f * std::clamp(patch[FilterAmount], -100, 100);
    }
    if (group.model >= drumModels) return;
    const auto* tone = group.tone.data();
    if (group.synthesis == Synthesis::FM) {
        auto decay = [&](int ms, int max) { return std::exp(-4605.17f / (rate_ * std::clamp(ms, 1, max))); };
        group.drum = {ratios_[48 + std::clamp(tone[0], -48, 48)] - 1.f,
            decay(tone[1], 1000), .01f * std::clamp(tone[2], 25, 1600),
            .01f * std::clamp(tone[3], 0, 600) / tau, decay(tone[4], 1500),
            .01f * std::clamp(tone[5], 0, 100), .01f * std::clamp(tone[6], 0, 100), decay(tone[7], 2000)};
    } else if (group.synthesis == Synthesis::Reson) group.reson = ResonPatch::prepare(tone, rate_);
    else if (group.synthesis == Synthesis::Table) group.table = TablePatch::prepare(tone, rate_);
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
    auto* kit = songKit();
    int audible = (solos ? solos : internal) & ~(kit ? kit->mutes : mutedGroups_);
    for (int g = 0; g < groups; ++g) {
        auto& group = group_[g];
        float gain = audible & (1 << g) ? group.gain : 0.f;
        float left = gain * std::sqrt(1.f - group.pan), right = gain * std::sqrt(group.pan);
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

void Engine::setBankControls(int channel, const int* numbers, bool highResolution, bool glide, int lanes, int bankLevel, bool synthBank) {
    synthBank_ = synthBank;
    const int nextChannel = std::clamp(channel, -1, 15);
    if (controlChannel_ != nextChannel) {
        repeat_ = {};
        for (int g = 0; g < groups; ++g) clearTimedHits(g);
    }
    if (controlChannel_ != nextChannel || highResolutionCc_ != highResolution || ccGlide_ != glide
            || !std::equal(controllers_.begin(), controllers_.end(), numbers)) ccRamps_ = {};
    controlChannel_ = nextChannel;
    std::copy_n(numbers, groups, controllers_.begin());
    highResolutionCc_ = highResolution;
    ccGlide_ = glide;
    bankTarget_ = std::clamp(bankLevel, 0, 100) / 100.f;
    const int nextLanes = lanes & ((1 << groups) - 1);
    for (int g = 0; g < groups; ++g)
        if ((playingLanes_ & ~nextLanes) & (1 << g)) {
            repeat_[g] = {};
            ccRamps_[g].next = 0;
            clearTimedHits(g);
        }
    playingLanes_ = nextLanes;
}

void Engine::reset() {
    ccRamps_ = {};
    tick_ = -1;
    phase_ = 0;
    loadAt_ = 0;
    seed_ = 0xf67c924bu;
    collisionSeed_ = 0x54a36c1bu;
    songRow_ = queuedRow_ = -1;
    songFinished_ = false;
    rowStart_ = rowEnd_ = warpStart_ = loopAt_ = 0;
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
    clearLockGlides();
    cutPaths_ = {};
    collisionCuts_ = {};
    collisionArrivals_ = scheduledHits_ = manualHits_ = 0;
    collisionFlashes_ = {};
    hitReadouts_ = {};
    hold_ = {};
    gridEvents_ = {};
    for (auto& effect : glitches_) effect.clear();
    contacts_ = {};
    flashes_ = {};
    repeat_ = {};
    for (int g = 0; g < groups; ++g) {
        restartHeadClock(g, rowStart_);
        clearTimedHits(g);
    }
    for (auto& plane : heads_)
        for (auto& head : plane) {
            head.index = 0;
            head.direction = 1;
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
        if (loopAt_ && nextTick >= loopAt_) restoreLoopStart(nextTick);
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
    rowStart_ = warpStart_ = nextTick;
    rowEnd_ = nextTick + row.ticks;
    loopAt_ = 0;
    int previousBpm = bpm_;
    configureSongRow();
    // Carry the fraction of an audio frame that crossed the boundary.
    if (bpm_ != previousBpm) phase_ = phase_ * bpm_ / previousBpm;
    if (row.loopTicks && !song_->loopStarts.empty()) restoreLoopStart(nextTick);
    else resetHeads();
    return true;
}

void Engine::configureSongRow() {
    const auto& row = song_->rows[songRow_];
    auto* kit = songKit();
    if (kit) mixerReady_ = false;
    for (int g = 0; g < groups; ++g) {
        int slot = kit ? kit->samples[g] : -1;
        bindSample(g, kit ? (slot < 0 ? nullptr : song_->samples[slot].get()) : workingSamples_[g]);
    }
    configure(song_->patterns[row.pattern].data());
    if (row.bpm) bpm_ = std::clamp(row.bpm, minBpm, maxBpm);
    mixFx_.setTempo(bpm_);
    setRowWarps(*song_, row);
}

void Engine::setRowWarps(const Song& song, const Song::Row& row) {
    warp_ = row.warp < 0 ? nullptr : &song.warpOffsets[row.warp];
    bypassHeads_ = row.bypassHeads;
    localHeadMask_ = 0;
    for (int g = 0; g < groups; ++g) {
        int index = row.headWarps[g];
        headClocks_[g].offsets = index < 0 ? nullptr : &song.warpOffsets[index];
        if (headClocks_[g].offsets) localHeadMask_ |= 1 << g;
    }
}

void Engine::restoreLoopStart(int64_t boundary) {
    const auto& row = song_->rows[songRow_];
    const auto& start = song_->loopStarts[songRow_];
    loopAt_ = boundary + row.loopTicks;
    warpStart_ = boundary - row.loopIn;
    restorePositions(start, warpStart_ * clockOne);
}

Song::LoopStart Engine::capturePositions() const {
    Song::LoopStart start;
    start.contacts = contacts_;
    for (int g = 0; g < groups; ++g) {
        const auto& clock = headClocks_[g];
        start.clocks[g] = {clock.tick, clock.origin, clock.due};
        for (int p = 0; p < sheets; ++p) {
            const auto& head = heads_[p][g];
            start.heads[p][g] = {head.index, head.direction, head.remaining, head.fresh};
        }
    }
    return start;
}

void Engine::restorePositions(const Song::LoopStart& start, int64_t shift) {
    for (int g = 0; g < groups; ++g) {
        clearTimedHits(g);
        auto& clock = headClocks_[g];
        clock.tick = start.clocks[g].tick;
        clock.origin = start.clocks[g].origin + shift;
        clock.due = start.clocks[g].due + shift;
        for (int p = 0; p < sheets; ++p) {
            auto& head = heads_[p][g];
            const auto& cursor = start.heads[p][g];
            head.index = cursor.index;
            head.direction = cursor.direction;
            head.remaining = cursor.remaining;
            head.fresh = cursor.fresh;
        }
    }
    contacts_ = start.contacts;
    flashes_ = {};
    repeat_ = {};
}

void Engine::prepareSongLoops(Song& song, int rate) {
    if (std::none_of(song.rows.begin(), song.rows.end(), [](const auto& row) { return row.loopTicks > 0; })) return;
    Engine seeker(std::clamp(rate, 8000, 192000));
    song.loopStarts.resize(song.rows.size());
    for (size_t i = 0; i < song.rows.size(); ++i) {
        const auto& row = song.rows[i];
        if (!row.loopTicks) continue;
        seeker.reset();
        seeker.configure(song.patterns[row.pattern].data());
        if (row.bpm) seeker.bpm_ = row.bpm;
        seeker.setRowWarps(song, row);
        seeker.resetHeads();
        seeker.seekHeads(row.loopIn);
        song.loopStarts[i] = seeker.capturePositions();
    }
}

void Engine::seekHeads(int end) {
    // Walk just the timing events before IN using the playhead scheduler.
    // No voices, repeats or MIDI are created for the skipped section.
    MidiBlock unused;
    const int timed = localHeadMask_ | bypassHeads_;
    const int64_t increment = int64_t(bpm_) * ppqn * clockOne;
    while (tick_ < end) {
        bool shared = tick_ < 0 || phase_ >= tickThreshold_;
        if (shared) {
            if (tick_ >= 0) phase_ -= tickThreshold_;
            if (++tick_ == end) return;
            refreshTickThreshold();
        }
        scheduleHeads(shared, 0, 0, unused, true);
        int64_t next = tickThreshold_;
        for (int g = 0; g < groups; ++g)
            if (timed & (1 << g)) next = std::min(next, headPhase(g));
        phase_ += std::max<int64_t>(1, (next - phase_ + increment - 1) / increment) * increment;
    }
}

const Song::Kit* Engine::songKit() const {
    if (!song_ || songRow_ < 0 || song_->kits.empty()) return nullptr;
    const auto& kit = song_->kits[song_->rows[songRow_].pattern];
    return kit.mutes < 0 ? nullptr : &kit;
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

uint32_t Engine::random(uint32_t& seed) {
    seed ^= seed << 13;
    seed ^= seed >> 17;
    seed ^= seed << 5;
    return seed;
}

int64_t Engine::headPhase(int group) const {
    const int64_t due = headClocks_[group].due;
    if (bypassHeads_ & (1 << group))
        return std::max<int64_t>(0, due - linearTickStart_) * rate_ * 60;
    const int64_t fraction = due - tick_ * clockOne;
    if (fraction >= clockOne) return tickThreshold_;
    const int64_t phase = std::max<int64_t>(0, fraction);
    return tickThreshold_ / clockOne * phase + (tickThreshold_ % clockOne) * phase / clockOne;
}

void Engine::scheduleHeads(bool sharedTick, int pads, int offset, MidiBlock& midi, bool positionOnly) {
    const int timedHeads = localHeadMask_ | bypassHeads_;
    int advance = sharedTick ? ((1 << groups) - 1) & ~timedHeads : 0;
    if (!timedHeads) {
        if (advance || pads) step(advance, pads, offset, midi, positionOnly);
        return;
    }
    const int64_t current = tick_ * clockOne;
    for (;;) {
        for (int g = 0; g < groups; ++g) {
            if (!(timedHeads & (1 << g))) continue;
            auto& clock = headClocks_[g];
            bool bypass = (bypassHeads_ & (1 << g)) != 0;
            if (!bypass && clock.due >= current + clockOne) continue;
            if (phase_ < headPhase(g)) continue;
            advance |= 1 << g;
            clock.due = clock.origin + warpTime(bypass ? nullptr : clock.offsets, ++clock.tick * clockOne);
        }
        if (!advance && !pads) break;
        step(advance, pads, offset, midi, positionOnly);
        advance = pads = 0;
    }
}

void Engine::step(int groupsToAdvance, int pads, int offset, MidiBlock& midi, bool positionOnly) {
    groupsToAdvance &= playingLanes_;
    int triggered = pads, arrived = 0;
    for (int p = 0; p < sheets; ++p) {
        std::bitset<cells> seen, contact;
        for (int g = 0; g < groups; ++g) {
            auto& head = heads_[p][g];
            if (groupsToAdvance & (1 << g)) {
                const int previous = p == 0 ? playedCell(0, g) : head.position();
                const bool fresh = head.fresh;
                if (head.advance() && p == 0) {
                    if (hold_.lane == g && hold_.sheet == 0) {
                        if (!hold_.fresh) hold_.visit = nextPlayedVisit(g, hold_.visit);
                        hold_.fresh = false;
                    }
                    int cell = playedCell(0, g);
                    triggered |= 1 << g;
                    arrived |= 1 << g;
                    if (controlChannel_ < 0 && collisionsEnabled_ && !positionOnly && head.count > 1
                            && !blankCells_[g].test(cell) && (fresh || cell != previous)) {
                        collisionCells_[g] = cell;
                        collisionArrivals_ |= 1 << g;
                    }
                }
            }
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
            if (head.count <= 1 || !entered.test(cell)) continue;
            if (bounce_ & (1 << p)) head.direction *= -1;
            flashes_[p][cell] = frame_ + rate_ / 5;
        }
    }
    if (positionOnly) return;
    if (arrived & glideHeads_)
        for (int g = 0; g < groups; ++g)
            if ((arrived & glideHeads_) & (1 << g)) updateLockGlides(g);
    if (controlChannel_ < 0 && collisionsEnabled_) {
        scheduledHits_ |= triggered;
        manualHits_ |= pads;
    } else {
        for (int g = 0; g < groups; ++g)
            if (triggered & (1 << g)) hit(g, offset, midi, pads & (1 << g));
    }
}

int Engine::fireCollisions() {
    int arrivals = collisionArrivals_, replaced = 0;
    collisionArrivals_ = 0;
    for (int first = 0; first < groups; ++first) {
        if (!(arrivals & (1 << first))) continue;
        int cell = collisionCells_[first], contact = 0;
        for (int g = first; g < groups; ++g)
            if ((arrivals & (1 << g)) && collisionCells_[g] == cell) contact |= 1 << g;
        arrivals &= ~contact;
        if ((contact & (contact - 1)) == 0) continue;
        std::array<int, groups> weights {};
        int total = 0;
        for (int g = first; g < groups; ++g) {
            const auto& mix = group_[g];
            if (!(contact & (1 << g)) || (mix.targetLeft == 0.f && mix.targetRight == 0.f)
                    || (usesSample(collisionGroups_[g].model) && !mix.sample)) continue;
            for (int other = first; other < groups; ++other)
                if (contact & (1 << other)) weights[g] += collisionWeights_[g][other];
            total += weights[g];
        }
        while (total > 0) {
            int draw = int(random(collisionSeed_) % uint32_t(total));
            int winner = first;
            while ((draw -= weights[winner]) >= 0) ++winner;
            auto& config = collisionGroups_[winner];
            config.sample = group_[winner].sample;
            Strike strike {table_[0][cell], 112, 0};
            strike.cell = cell;
            strike.gridCells = gridAddresses(winner, cell);
            if (config.model == sliceModel) strike.slice = slices_[winner][cell];
            TimedHit event;
            event.strike = strike;
            event.collision = true;
            const auto& path = heads_[0][winner];
            if (((rackMicrotime_ || microtimeActive_ || songMicrotime_) &&
                    queueTimedHit(winner, event, triggerMicrotime(winner), int(framesAfterTicks(winner, path.duration(), 1))))
                    || fireCollisionVoice(winner, strike)) {
                replaced |= contact;
                break;
            }
            total -= weights[winner];
            weights[winner] = 0;
        }
    }
    return replaced;
}

bool Engine::fireCollisionVoice(int group, const Strike& strike) {
    auto& config = collisionGroups_[group];
    config.sample = group_[group].sample;
    int note = config.mode == 2 ? config.drumNote : strike.note;
    if (!startVoice(collisionVoices_[group], config, strike, group, note, -1,
                   &collisionCuts_[group], &collisionTails_[group])) return false;
    collisionFlashes_[group] = frame_ + rate_ / 5;
    gridEvent(group, strike.gridCells, strike.velocity);
    return true;
}

void Engine::clearTimedHits(int g) {
    auto& lane = timedLanes_[g];
    timedHits_ -= lane.size;
    lane.start = lane.size = 0;
    lane.previous = -1;
}

bool Engine::queueTimedHit(int g, TimedHit& hit, int ms, int nextFrames) {
    auto& lane = timedLanes_[g];
    if (lane.size == scheduledCapacity) return false;
    const int before = lane.previous < 0 ? rate_ : int(std::min<int64_t>(rate_, frame_ - lane.previous));
    int delta = std::clamp(ms * rate_ / 1000, -std::max(0, (before - 1) / 2), std::max(0, (nextFrames - 1) / 2));
    hit.due = frame_ + rate_ * microtimeMs / 1000 + delta;
    if (lane.size > 0) hit.due = std::max(hit.due, lane.hits[(lane.start + lane.size - 1) % scheduledCapacity].due + 1);
    lane.hits[(lane.start + lane.size) % scheduledCapacity] = hit;
    ++lane.size;
    ++timedHits_;
    lane.previous = frame_;
    return true;
}

void Engine::dispatchTimedHits(int offset, MidiBlock& midi) {
    for (int g = 0; g < groups; ++g) {
        auto& lane = timedLanes_[g];
        while (lane.size && lane.hits[lane.start].due <= frame_) {
            const auto& hit = lane.hits[lane.start];
            if (hit.collision) fireCollisionVoice(g, hit.strike);
            else playTimedHit(g, hit, offset, midi);
            lane.start = (lane.start + 1) % scheduledCapacity;
            --lane.size;
            --timedHits_;
        }
    }
}

void Engine::sendControl(int g, int value, int offset, MidiBlock& midi) {
    const int number = controllers_[g], messages = highResolutionCc_ ? 2 : 1;
    if (number < 0 || midi.count + messages > midiCapacity) return;
    const int channel = controlChannel_ + 16;
    midi.hits[midi.count++] = {offset, channel, number, highResolutionCc_ ? value >> 7 : value};
    if (highResolutionCc_) midi.hits[midi.count++] = {offset, channel, number + 32, value & 127};
    ccRamps_[g].last = value;
}

void Engine::advanceControls(int offset, MidiBlock& midi) {
    for (int g = 0; g < groups; ++g) {
        auto& ramp = ccRamps_[g];
        if (!ramp.next || glideFrame_ < ramp.next) continue;
        const bool complete = glideFrame_ >= ramp.end;
        const int value = complete ? ramp.target
            : ramp.from + int((ramp.target - ramp.from) * (glideFrame_ - ramp.start) / (ramp.end - ramp.start));
        if (value != ramp.last) sendControl(g, value, offset, midi);
        ramp.next = complete ? 0 : std::min(ramp.end, glideFrame_ + std::max(1, rate_ / 40));
    }
}

int Engine::triggerMicrotime(int lane) const {
    const auto& trigger = heads_[0][lane];
    if (hold_.lane == lane && hold_.sheet == timingPlane) return hold_.timing;
    int value = trigger.microtime[playedVisit(lane)];
    if (value == neutralMicrotimeOverride) return 0;
    const auto& timing = heads_[timingPlane][lane];
    if (value == 0 && timing.count > 0) value = timing.microtime[timing.index];
    return std::clamp(value, -microtimeMs, microtimeMs);
}

void Engine::hit(int g, int offset, MidiBlock& midi, bool manual, int previewCell) {
    const auto& path = heads_[0][g];
    if (previewCell < 0 && path.count == 0) return;
    int cell = previewCell < 0 ? playedCell(0, g) : previewCell;
    if (cell % 16 >= gridSize_ || cell / 16 >= gridSize_) return;
    uint64_t addresses = gridAddresses(g, cell);
    if (!hitsEnabled_.test(cell) || blankCells_[g].test(cell)) {
        gridEvent(g, addresses, 0);
        return;
    }
    auto read = [&](int p, int fallback) {
        int source = playedCell(p, g);
        return source >= 0 ? table_[p][source] : fallback;
    };
    const bool delayed = !manual && (rackMicrotime_ || microtimeActive_ || songMicrotime_);
    if (controlChannel_ >= 0) {
        if (controllers_[g] < 0 || (!manual && int(random(seed_) % 100) >= read(2, defaultChance))) {
            gridEvent(g, addresses, 0);
            return;
        }
        TimedHit event;
        event.strike.gridCells = addresses;
        event.cc = table_[0][cell];
        if (highResolutionCc_) event.cc = (event.cc << 7) + read(1, table_[1][cell]);
        int dwell = int(framesAfterTicks(g, path.duration(), 1));
        if (ccGlide_ && !manual) event.glideFrames = std::max(1, dwell);
        if (!delayed || !queueTimedHit(g, event, triggerMicrotime(g), dwell))
            playTimedHit(g, event, offset, midi);
        return;
    }
    Strike strike {table_[0][cell], read(1, defaultVelocity), read(3, 0)};
    strike.cell = cell;
    strike.gridCells = addresses;
    if (!manual && (!strike.velocity || int(random(seed_) % 100) >= read(2, defaultChance))) {
        gridEvent(g, addresses, 0);
        return;
    }
    if (!strike.velocity) strike.velocity = defaultVelocity;
    if (group_[g].mode == sliceMode) strike.slice = slices_[g][cell];
    int route = (g * cells + cell) * lockFields;
    auto end = locks_.begin() + lockCount_;
    auto first = std::lower_bound(locks_.begin(), end, route, [](const CellLock& lock, int key) { return lock.key < key; });
    for (auto lock = first; lock != end && lock->key < route + lockFields; ++lock) {
        int field = lock->key - route;
        if (field == DrumNote) continue;
        strike.lockMask.set(field);
        strike.locked[field] = lock->value >= lockGlideEncoding / 2 ? lock->value - lockGlideEncoding : lock->value;
    }
    TimedHit event;
    event.strike = strike;
    if (strike.fx >= firstBurst && strike.fx < glitchFx) {
        const auto& burst = bursts_[strike.fx - firstBurst];
        event.count = std::clamp(burst[0], 1, burstEvents);
        int64_t dwell = manual && previewCell >= 0 ? stepTicks : path.duration();
        for (int i = 0; i < event.count; ++i)
            event.shifts[i] = int(framesAfterTicks(g, dwell * std::clamp(burst[1 + i * 3], 0, 999), 1000));
    } else {
        event.count = strike.fx == 2 ? 1 : (strike.fx == 3 ? 2 : 0);
        for (int i = 0; i < event.count; ++i)
            event.shifts[i] = int(framesAfterTicks(g, (i + 1) * ppqn, 12));
    }
    if (!delayed || !queueTimedHit(g, event, triggerMicrotime(g), int(framesAfterTicks(g, path.duration(), 1))))
        playTimedHit(g, event, offset, midi);
}

void Engine::playTimedHit(int g, const TimedHit& event, int offset, MidiBlock& midi) {
    if (event.cc >= 0) {
        if (controlChannel_ < 0 || controllers_[g] < 0) return;
        gridEvent(g, event.strike.gridCells, 96);
        auto& ramp = ccRamps_[g];
        ramp.next = 0;
        if (!event.glideFrames || ramp.last < 0) sendControl(g, event.cc, offset, midi);
        else if (event.cc != ramp.last) {
            ramp.from = ramp.last;
            ramp.target = event.cc;
            ramp.start = glideFrame_;
            ramp.end = glideFrame_ + event.glideFrames;
            ramp.next = std::min(ramp.end, glideFrame_ + std::max(1, rate_ / 40));
        }
        hits_[g] = frame_ + rate_ / 9;
        return;
    }
    Strike strike = event.strike;
    repeat_[g] = {};
    if (strike.fx >= firstBurst && strike.fx < glitchFx) {
        const auto& burst = bursts_[strike.fx - firstBurst];
        for (int i = 0; i < event.count; ++i) {
            const auto* childValues = burst.data() + 1 + i * 3;
            Strike child = strike;
            child.velocity = std::clamp(strike.velocity * childValues[2] / 100, 1, 127);
            child.fx = 0;
            child.subdivision = true;
            child.transpose = std::clamp(childValues[1], -48, 48);
            if (event.shifts[i] == 0) fire(g, child, offset, midi);
            else repeat_[g][i] = {child, repeatFrame_ + event.shifts[i]};
        }
        return;
    }
    if (strike.fx == 4)
        for (auto& voice : voices_[g]) voice.level *= .02f;
    fire(g, strike, offset, midi);
    strike.subdivision = true;
    for (int i = 0; i < event.count; ++i) {
        strike.velocity = std::max(1, strike.velocity * 3 / 4);
        repeat_[g][i] = {strike, repeatFrame_ + event.shifts[i]};
    }
}

void Engine::fire(int g, const Strike& strike, int offset, MidiBlock& midi) {
    if (controlChannel_ >= 0) return;
    auto config = group_[g];
    hits_[g] = frame_ + rate_ / 9;
    bool drum = config.mode == 2;
    bool addressed = usesRegions(config.model) && strike.slice >= 0;
    int note = addressed ? (48 + strike.slice) % 128
        : std::clamp((drum ? config.drumNote : strike.note) + strike.transpose, 0, 127);
    bool sent = (config.output & 2) && midi.count < midiCapacity;
    if (sent) gridEvent(g, strike.gridCells, strike.velocity, strike.subdivision);
    if (sent)
        midi.hits[midi.count++] = {offset, config.channel, note, strike.velocity};
    if (!(config.output & 1) || (usesSample(config.model) && !config.sample)) return;
    if (strike.lockMask.any()) {
        bool changed = strike.lockMask[filterPeakField];
        if (changed) config.filterPeak = strike.locked[filterPeakField];
        if (strike.lockMask[ampCurveField]) { config.ampCurve = strike.locked[ampCurveField]; changed = true; }
        if (strike.lockMask[filterCurveField]) { config.filterCurve = strike.locked[filterCurveField]; changed = true; }
        for (int field = 1; field < voiceWords; ++field) {
            if (!strike.lockMask[field]) continue;
            config.patch[field] = strike.locked[field];
            changed = true;
        }
        constexpr int starts[] {cutField, textureField, grainField, weaveField, noiseField, wavesetField, glitchField};
        int toneOffset = voiceWords + int(config.synthesis) * synthesisWords;
        int toneFields = config.model < drumModels ? synthesisWords : 0;
        if (config.model >= cutModel && config.model < fullNoiseModel) {
            int index = config.model - cutModel;
            toneOffset = starts[index];
            toneFields = starts[index + 1] - toneOffset;
        }
        if (config.model == fullNoiseModel) {
            auto* tone = config.extendedTone.data();
            for (int i = 0; i < fullNoiseWords; ++i) {
                if (!strike.lockMask[fullNoiseField + i]) continue;
                if (i >= s3g_thru_noise::ratios) customizeNoiseGrid(tone);
                tone[i] = strike.locked[fullNoiseField + i];
            }
        } else if (config.model == lowformModel || config.model == motionModel || config.model >= membraneModel) {
            const int first = config.model == lowformModel ? lowformField : config.model == motionModel ? motionField
                : config.model == membraneModel ? membraneField : config.model == mediumModel ? mediumField : scannedField;
            for (int i = 0; i < previewToneWords(config.model, config.synthesis); ++i)
                if (strike.lockMask[first + i]) config.extendedTone[i] = strike.locked[first + i];
        } else if (config.model < drumModels && fullSynthesis(config.synthesis)) {
            const int first = extendedToneField(config.synthesis);
            if (config.synthesis == Synthesis::FullTable) {
                using namespace s3g_thru_table;
                if (strike.lockMask[first + model])
                    applyTableDrumStart(config.extendedTone.data(), strike.locked[first + model]);
                if (strike.lockMask[first + type] && strike.locked[first + type] != config.extendedTone[type])
                    config.extendedTone[art] = strike.locked[first + type] == 2;
            }
            for (int i = 0; i < extendedToneWords(config.synthesis); ++i)
                if (strike.lockMask[first + i]) config.extendedTone[i] = strike.locked[first + i];
        } else {
            for (int i = 0; i < toneFields; ++i) {
                if (strike.lockMask[toneOffset + i]) {
                    config.tone[i] = strike.locked[toneOffset + i];
                    changed = true;
                }
            }
        }
        if (config.model == grainModel)
            for (int i = 0; i < grainControlWords; ++i)
                if (strike.lockMask[grainControlsField + i]) config.grains[i] = strike.locked[grainControlsField + i];
        if (config.model == weaveModel)
            for (int i = 0; i < weaveControlWords; ++i)
                if (strike.lockMask[weaveControlsField + i]) config.weave[i] = strike.locked[weaveControlsField + i];
        const auto layout = sampleEngineLayout(config.model);
        for (int i = layout.first; i < layout.first + layout.words; ++i)
            if (strike.lockMask[sampleEngineField + i]) config.sampleEngine[i] = strike.locked[sampleEngineField + i];
        if (changed) prepareVoice(config);
    }
    if (strike.fx == glitchFx) {
        if (config.glitch[0] == 0) config.glitch[0] = 100;
        for (int i = 0; i < glitchWords; ++i)
            if (strike.lockMask[glitchField + i]) config.glitch[i] = strike.locked[glitchField + i];
    } else {
        config.glitch[0] = 0;
    }
    glitches_[g].trigger(config.glitch, rate_);
    auto& pair = voices_[g];
    int slot = 0;
    if (pair[0].level > 0.f && (pair[1].level <= 0.f || pair[1].lastAmp < pair[0].lastAmp)) slot = 1;
    if (!startVoice(pair[slot], config, strike, g, note, -1, nullptr, &voiceTails_[g])) {
        if (pair[slot].level == 0 && hitReadouts_[g].voice == slot) hitReadouts_[g] = {};
        return;
    }
    if (!sent && (config.targetLeft || config.targetRight)) gridEvent(g, strike.gridCells, strike.velocity, strike.subdivision);
    if (glidesPlaying_ && (glideHeads_ & (1 << g))) {
        for (int field = 0; field < glideFields; ++field)
            if (lockGlides_[g][field].active()) attachLockGlide(pair[slot], field, lockGlides_[g][field]);
    }
    auto& readout = hitReadouts_[g];
    readout = {};
    readout.frame = frame_;
    readout.voice = slot;
    readout.cell = strike.cell;
    constexpr std::array<VoiceField, 8> filterFields {
        FilterAttack, FilterDecay, FilterSustain, FilterRelease, Gate, Cutoff, Resonance, FilterAmount
    };
    constexpr std::array<VoiceField, 6> ampFields {AmpAttack, AmpDecay, AmpSustain, AmpRelease, Gate, Tune};
    auto recordEnvelope = [&](EnvelopeReadout& envelope, const auto& fields) {
        for (int i = 0; i < int(fields.size()); ++i) {
            int field = fields[i];
            uint64_t value = uint16_t(config.patch[field]);
            if (i < 4) envelope.timing |= value << (16 * i);
            else envelope.other |= value << (16 * (i - 4));
            if (strike.lockMask[field]) envelope.locks |= 1 << i;
        }
    };
    recordEnvelope(readout.filter, filterFields);
    readout.filterPeak = config.filterPeak;
    if (strike.lockMask[filterPeakField]) readout.filter.locks |= 1 << filterFields.size();
    recordEnvelope(readout.amp, ampFields);
    readout.amp.other |= uint64_t(uint16_t(config.ampCurve)) << 32;
    readout.filterCurve = config.filterCurve;
    if (strike.lockMask[ampCurveField]) readout.amp.locks |= 1 << 6;
    if (strike.lockMask[filterCurveField]) readout.filter.locks |= 1 << 9;
}

void Engine::previewPreset(int g, int model, int synthesis, int mode, int slices, int cueEnd, const int* patch, int filterPeak, int ampCurve, int filterCurve) {
    if (g < 0) {
        auto& envelope = presetPreview_.amplitude;
        envelope.atRelease = envelope.at(presetPreview_.age);
        envelope.gate = presetPreview_.age;
        envelope.release = std::min(envelope.release, std::max(1, rate_ / 100));
        return;
    }
    if (g >= groups || model < 0 || model >= modelCount) return;
    Group config;
    config.model = model;
    config.mode = mode;
    config.filterPeak = filterPeak;
    config.ampCurve = ampCurve;
    config.filterCurve = filterCurve;
    config.slices = std::clamp(slices, 2, 16);
    config.synthesis = static_cast<Synthesis>(std::clamp(synthesis, 0, int(Synthesis::FullTable)));
    config.sample = usesSample(model) ? group_[g].sample : nullptr;
    if (usesSample(model) && !config.sample) return;
    std::copy_n(patch, voiceWords, config.patch.begin());
    const auto sampleLayout = sampleEngineLayout(model);
    if (sampleLayout.words) {
        std::copy_n(patch + voiceWords, sampleLayout.base, config.tone.begin());
        std::copy_n(patch + voiceWords + sampleLayout.base, sampleLayout.words, config.sampleEngine.begin() + sampleLayout.first);
    } else if (model == grainModel) {
        std::copy_n(patch + voiceWords, grainBaseWords, config.tone.begin());
        std::copy_n(patch + voiceWords + grainBaseWords, grainControlWords, config.grains.begin());
    } else if (model == weaveModel) {
        std::copy_n(patch + voiceWords, weaveBaseWords, config.tone.begin());
        std::copy_n(patch + voiceWords + weaveBaseWords, weaveControlWords, config.weave.begin());
    } else if (model == fullNoiseModel || model == lowformModel || model == motionModel || model >= membraneModel || fullSynthesis(config.synthesis))
        std::copy_n(patch + voiceWords, previewToneWords(model, config.synthesis), config.extendedTone.begin());
    else std::copy_n(patch + voiceWords, synthesisWords, config.tone.begin());
    prepareVoice(config);
    Strike strike {48, auditionVelocity, 0};
    if (model == sliceModel || ((model == wavesetModel || model == motionModel) && cueEnd > 0)) strike.slice = 0;
    const bool pitched = model == fullNoiseModel || model == lowformModel || fullSynthesis(config.synthesis);
    const int note = pitched && config.mode == 2 ? config.drumNote : strike.note;
    startVoice(presetPreview_, config, strike, g, note, cueEnd);
}

bool Engine::startVoice(Voice& voice, const Group& config, const Strike& strike, int g, int note,
                        int cueEnd, CutPath* collisionCut, VoiceTails* tails) {
    bool drum = config.mode == 2;
    bool addressed = usesRegions(config.model) && strike.slice >= 0;
    int length = config.sample ? int(config.sample->stereo.size() / 2) : 0;
    bool marked = usesRegions(config.model) && (cueEnd < 0 || (config.model >= cutModel && cueEnd > 0))
        && config.sample && !config.sample->cuts.empty();
    int count = marked ? int(config.sample->cuts.size()) : usesRegions(config.model) ? std::min(config.slices, length) : 1;
    Regions regions;
    if (length > 0) {
        const auto& options = config.sampleEngine;
        if (config.model == sliceModel)
            regions = engineRegions(*config.sample, options[SliceMap], options[SliceMap] ? options[SliceCount] : config.slices,
                marked, options[SlicePosition], options[SliceField]);
        else if (config.model == cutModel)
            regions = engineRegions(*config.sample, options[CutMap], options[CutMap] ? options[CutRegions] : config.slices,
                marked, options[CutPosition], options[CutField]);
        else if (config.model == textureModel)
            regions = engineRegions(*config.sample, options[TextureMap], options[TextureMap] ? options[TextureRegions] : config.slices,
                marked, options[TexturePosition], options[TextureField]);
        else if (config.model == motionModel && addressed)
            regions = engineRegions(*config.sample, 0, config.slices, marked, 50, 100);
    }
    if (addressed && strike.slice >= (regions.count > 0 ? regions.count : count)) return false;
    if (tails && voice.level > 0.f && voice.lastAmp > 0.f) retireVoice(*tails, voice, g);
    voice = {};
    const float velocity = strike.velocity / 127.f;
    voice.percussion = !usesSample(config.model) && !synthBank_;
    voice.synthPatch = !usesSample(config.model) && synthBank_;
    if (voice.percussion) voice.level = drumGain * velocity * (.64f + .36f * velocity);
    else voice.level = (usesSample(config.model) ? sampleGain : synthGain) * velocity;
    const float contactPitch = voice.percussion ? .94f + .09f * velocity + .07f * contact : 1.f;
    voice.model = config.model;
    voice.amplitude = config.amplitude;
    if (voice.synthPatch) {
        const float speed = .76f + .48f * velocity;
        voice.amplitude.attack = std::max(1, int(std::lround(voice.amplitude.attack / speed)));
        voice.amplitude.decay = int(std::lround(voice.amplitude.decay / speed));
        voice.amplitude.release = std::max(rate_ / 200, voice.amplitude.release);
        voice.amplitude.atRelease = voice.amplitude.held(voice.amplitude.gate);
    }
    voice.filter = config.filter;
    voice.cutoff = config.cutoff;
    voice.filterHz = std::min(voice.cutoff, .43f * rate_);
    voice.damping = config.damping;
    voice.amount = config.amount;
    if (config.filterPeak > 0) voice.peakCutoffLog = std::log2(config.cutoff) + config.amount;
    voice.filtered = voice.percussion || voice.synthPatch || config.cutoff < 18000.f || config.damping < 2.f || config.amount != 0.f;
    voice.noise = (uint32_t(frame_) ^ (0x9e3779b9u + g)) | 1u;
    voice.modPhase = float((voice.noise >> 12) & 255u) / 256.f;
    float ratio = std::clamp(ratios_[drum || addressed ? 48 + strike.transpose : note], .0625f, 8.f);
    if (config.model < drumModels) {
        voice.synthesis = config.synthesis;
        if (config.synthesis == Synthesis::FM) {
            voice.drum = config.drum;
            voice.drum.index *= .72f + .55f * contact + .24f * velocity;
        }
        else if (config.synthesis == Synthesis::Reson) {
            voice.reson = config.reson;
            for (int i = 0; i < ResonPatch::modes; ++i)
                voice.reson.mode[i].level *= 1.f - (1.f - contact) * i / 16.f;
        }
        else if (config.synthesis == Synthesis::Table) {
            voice.table = config.table;
            voice.table.scan *= .75f + .5f * contact;
        }
        if (fullSynthesis(config.synthesis)) {
            const auto* tone = config.extendedTone.data();
            switch (config.synthesis) {
                case Synthesis::FullFm: voice.fullSynth.emplace<FullFmVoice>().start(tone, voice.noise); break;
                case Synthesis::FullReson: voice.fullSynth.emplace<FullResonVoice>().start(tone, voice.noise); break;
                case Synthesis::FullTable: voice.fullSynth.emplace<FullTableVoice>().start(tone, voice.noise); break;
                default: break;
            }
            voice.step = c3Frequency * ratios_[note] * config.tune * contactPitch;
        } else {
            voice.step = pitchStep_[config.model] * ratio * config.tune * contactPitch;
        }
        return voice.level > 0;
    }
    if (config.model == membraneModel || config.model == mediumModel) {
        const int* tone = config.extendedTone.data();
        const float span = float(std::max(1, gridSize_ - 1));
        const float x = strike.cell < 0 ? 0.f : 2.f * (strike.cell % 16) / span - 1.f;
        const float y = strike.cell < 0 ? 0.f : 2.f * (strike.cell / 16) / span - 1.f;
        if (config.model == membraneModel) {
            auto& membrane = voice.fullSynth.emplace<MembraneVoice>();
            membrane.kick.start(tone, voice.noise, tone[0] * ratio * config.tune, velocity, rate_, x, y);
            const int cutoff = tone[rout::MembraneKick::HighPass];
            membrane.filtered = cutoff > 0;
            if (cutoff) { membrane.highPass.prepare(rate_); membrane.highPass.setCutoff(cutoff + 19); }
        } else {
            auto& pickup = voice.fullSynth.emplace<MediumPickup>();
            pickup.body = &voice == &presetPreview_ ? mediumPreview_.get() : medium_.get();
            pickup.lane = g;
            if (pickup.body == mediumPreview_.get()) pickup.body->clear();
            std::array<const int*,groups> bank {};
            if (pickup.body == medium_.get())
                for (int i=0; i<groups; ++i)
                    if (group_[i].model == mediumModel) bank[i] = group_[i].extendedTone.data();
            std::array<int,mediumWords> settings;
            std::copy_n(tone, mediumWords, settings.begin());
            settings[0] = std::clamp(int(std::lround(settings[0] * ratio * config.tune)), 20, 2000);
            pickup.ticket = pickup.body->strike(g, settings.data(), bank, velocity, x, y, voice.noise, frame_);
        }
        return voice.level > 0;
    }
    if (config.model == scannedModel) {
        voice.step = c3Frequency * ratios_[note] * config.tune;
        for (const auto& string : strings_) if (string.use_count() == 1) {
            voice.fullSynth.emplace<StringVoice>(string);
            string->start(config.extendedTone.data(), voice.noise, voice.step, rate_);
            string->contact(velocity);
            return voice.level > 0;
        }
        voice.level = 0;
        return false;
    }
    if (config.model == fullNoiseModel) {
        voice.step = c3Frequency * ratios_[note] * config.tune * contactPitch;
        voice.fullSynth.emplace<FullNoiseVoice>().start(config.extendedTone.data(), voice.noise, voice.step, rate_);
        return voice.level > 0;
    }
    if (config.model == lowformModel) {
        voice.step = c3Frequency * ratios_[note] * config.tune * contactPitch;
        voice.fullSynth.emplace<LowformVoice>().start(config.extendedTone.data(), voice.noise, voice.step, rate_);
        return voice.level > 0;
    }
    if (config.model == noiseModel) {
        prepareNoise(voice, config, ratio * config.tune * contactPitch);
        return voice.level > 0;
    }
    voice.sample = config.sample;
    if (length == 0) { voice.level = 0; return false; }
    if (config.model == sliceModel && config.mode == 0) ratio = 1.f;
    voice.speed = ratio * config.tune * voice.sample->rate / rate_ * (strike.fx == 1 ? -1 : 1);
    if (config.model == motionModel) {
        const auto bounds = addressed ? regions.bounds(strike.slice) : std::array<int, 2>{0, length};
        if (bounds[1] <= bounds[0]) { voice.level = 0; return false; }
        prepareMotion(voice, config, bounds[0], bounds[1]);
        return voice.level > 0;
    }
    if (config.model == wavesetModel) {
        prepareWaveset(voice, config, ratio * config.tune, addressed ? strike.slice : -1, count, marked);
        return voice.level > 0;
    }
    if (config.model >= textureModel) {
        preparePhrase(voice, config, g, note, addressed ? strike.slice : -1, count, marked, regions);
        return voice.level > 0;
    }
    if (config.model == sliceModel && cueEnd > 0 && config.sampleEngine[SliceMap] == 0) {
        regions.start = 0;
        regions.end = voice.sample->frameAt(cueEnd);
        regions.count = 1;
        regions.markers = nullptr;
    }
    if (config.model == cutModel && config.sampleEngine[CutClock] != 0) {
        prepareCutPhrase(voice, config, regions, addressed ? strike.slice : -1, g);
        return voice.level > 0;
    }
    int slice = addressed ? strike.slice : drum ? 0 : (note - 48 + 64 * count) % count;
    if (config.model == cutModel) {
        CutPath previewPath;
        auto& path = collisionCut ? *collisionCut : cueEnd < 0 ? cutPaths_[g] : previewPath;
        if (!path.seed) path.seed = 0x9e3779b9u + g * 977u;
        slice = nextCut(path, config.tone, regions.count, addressed ? strike.slice : -1);
        voice.speed *= .01 * std::clamp(config.sampleEngine[CutSpeed], 5, 400);
        voice.speed = varyCut(voice.speed, voice.level, config.tone, path.seed);
        const auto bounds = regions.bounds(slice);
        voice.start = bounds[0];
        voice.end = bounds[1];
        if (voice.end <= voice.start) { voice.level = 0; return false; }
        int join = int(int64_t(std::clamp(config.tone[5], 0, 100)) * rate_ / 1000);
        int half = int(.5 * (voice.end - voice.start) / std::abs(voice.speed));
        voice.edgeFade = std::max(1, std::min(std::max(8, join), half));
        voice.position = voice.speed < 0 ? voice.end - 1 : voice.start;
        return true;
    }
    if (config.model == sliceModel && !addressed && !drum) slice = (note - 48 + 64 * regions.count) % regions.count;
    prepareDirect(voice, config, regions, slice, cueEnd > 0);
    return voice.level > 0;
}

float Engine::tailGain(int remaining) const {
    const float t = float(remaining - 1) / (stealFadeFrames_ - 1);
    return t * t * (3.f - 2.f * t);
}

void Engine::retireVoice(VoiceTails& tails, Voice& voice, int group) {
    auto& tail = tails.voices[tails.voices[0].remaining <= tails.voices[1].remaining ? 0 : 1];
    if (tail.remaining) {
        // A dense burst can fill both fade slots. Carry the displaced tail's last
        // sample forward with a ramp so reusing the slot cannot create a step.
        const float gain = tails.residualFrames ? tailGain(tails.residualFrames) : 0.f;
        for (int ch = 0; ch < 2; ++ch) tails.residual[ch] = tails.residual[ch] * gain + tail.last[ch];
        tails.residualFrames = stealFadeFrames_;
    }
    tail.gain = std::holds_alternative<FullResonVoice>(voice.fullSynth) ? resonDensity_[group].gain : 1.f;
    tail.voice = std::move(voice);
    tail.remaining = stealFadeFrames_;
    tail.last = {};
}

MixFx::Stereo Engine::soundTail(VoiceTail& tail) {
    auto signal = sound(tail.voice);
    const float gain = tail.gain * tailGain(tail.remaining);
    for (auto& channel : signal) channel *= gain;
    tail.last = signal;
    if (--tail.remaining == 0 || tail.voice.level <= 0.f) {
        tail.remaining = 0;
        tail.voice.sample = nullptr;
    }
    return signal;
}

MixFx::Stereo Engine::soundTails(VoiceTails& tails) {
    MixFx::Stereo sum {};
    for (auto& tail : tails.voices) {
        if (!tail.remaining) continue;
        const auto signal = soundTail(tail);
        for (int ch = 0; ch < 2; ++ch) sum[ch] += signal[ch];
    }
    if (tails.residualFrames) {
        const float gain = tailGain(tails.residualFrames--);
        for (int ch = 0; ch < 2; ++ch) sum[ch] += tails.residual[ch] * gain;
    }
    return sum;
}

std::array<float, 2> Engine::sound(Voice& v) {
    if (v.level < .000015f || v.amplitude.finished(v.age)) {
        v.lastAmp = v.level = 0;
        return {};
    }
    int age = v.age++;
    float amplitude = v.level * v.amplitude.at(age);
    std::array<float, 2> signal;
    if (v.model == membraneModel) {
        auto& membrane = std::get<MembraneVoice>(v.fullSynth);
        signal = membrane.kick.tick(0, rate_);
        if (membrane.filtered) membrane.highPass.process(signal[0],signal[1]);
    } else if (v.model == mediumModel) {
        auto& pickup = std::get<MediumPickup>(v.fullSynth);
        signal = pickup.body->read(pickup.lane, pickup.ticket, frame_, pickup.last);
    } else if (v.model == scannedModel) {
        auto& string = *std::get<StringVoice>(v.fullSynth);
        if (age >= v.amplitude.gate) string.contact(-1.f);
        signal = string.tick(v.step, rate_);
    } else if (v.model == fullNoiseModel) {
        signal = std::get<FullNoiseVoice>(v.fullSynth).tick(v.step, rate_);
    } else if (v.model == lowformModel) {
        signal = std::get<LowformVoice>(v.fullSynth).tick(v.step, rate_);
    } else if (v.model == motionModel) {
        signal = playMotion(v);
    } else if (v.model == noiseModel) {
        signal = playNoise(v);
    } else if (v.model == wavesetModel) {
        signal = playWaveset(v);
    } else if (v.synthesis == Synthesis::FullFm) {
        signal = std::get<FullFmVoice>(v.fullSynth).tick(v.step, rate_);
    } else if (v.synthesis == Synthesis::FullReson) {
        auto& reson = std::get<FullResonVoice>(v.fullSynth);
        signal = reson.tick(v.step, rate_);
        if (reson.instrument.finished) v.level = 0;
    } else if (v.synthesis == Synthesis::FullTable) {
        signal = std::get<FullTableVoice>(v.fullSynth).tick(v.step, rate_);
    } else if (v.sample && (v.model >= textureModel || v.cutPhrase.regions.count > 0)) {
        signal = playPhrase(v, age);
    } else if (v.sample && v.model != cutModel) {
        if (!v.direct.stretchWindow && (v.position < v.start || v.position >= v.end)) {
            v.lastAmp = v.level = 0;
            return {};
        }
        signal = v.direct.stretchWindow ? playStretched(v) : playDirect(v);
    } else if (v.sample) {
        if (v.position < v.start || v.position >= v.end) { v.lastAmp = v.level = 0; return {}; }
        float end = float(v.speed > 0 ? v.end - v.position : v.position - v.start + 1);
        float fade = std::min(1.f, end / (v.edgeFade * float(std::abs(v.speed))));
        if (v.model == cutModel) fade *= std::min(1.f, float(age + 1) / v.edgeFade);
        signal = sampleFrame(*v.sample, v.position, v.end, v.speed);
        v.position += v.speed;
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
    v.lastAmp = v.level > 0 ? amplitude : 0;
    return {signal[0] * amplitude, signal[1] * amplitude};
}

void Engine::applyResonDensity(int group, const Voice& a, const Voice& b, const Voice& collision,
                               MixFx::Stereo& signalA, MixFx::Stereo& signalB, MixFx::Stereo& collisionSignal) {
    const auto* resonA = a.level > 0 ? std::get_if<FullResonVoice>(&a.fullSynth) : nullptr;
    const auto* resonB = b.level > 0 ? std::get_if<FullResonVoice>(&b.fullSynth) : nullptr;
    const auto* resonCollision = collision.level > 0 ? std::get_if<FullResonVoice>(&collision.fullSynth) : nullptr;
    auto& detector = resonDensity_[group];
    const float amount = std::max({resonA ? resonA->density : 0, resonB ? resonB->density : 0,
                                   resonCollision ? resonCollision->density : 0});
    if (amount == 0 && detector.amount == 0 && detector.gain == 1.f) return;
    MixFx::Stereo sum {};
    // Detect before each voice's bank-specific headroom, including a retiring bank role.
    auto add = [&](const Voice& voice, const MixFx::Stereo& signal) {
        const float scale = voice.percussion ? 1.f / drumGain : 1.f / synthGain;
        for (int ch = 0; ch < 2; ++ch) sum[ch] += signal[ch] * scale;
    };
    if (resonA) add(a, signalA);
    if (resonB) add(b, signalB);
    if (resonCollision) add(collision, collisionSignal);
    const float gain = detector.process(sum[0], sum[1], amount);
    if (resonA) for (auto& sample : signalA) sample *= gain;
    if (resonB) for (auto& sample : signalB) sample *= gain;
    if (resonCollision) for (auto& sample : collisionSignal) sample *= gain;
}

void Engine::filter(Voice& v, std::array<float, 2>& signal, int age) const {
    if (age == 0 || v.filterDirty || ((v.amount != 0.f || v.filterGlideMask) && (age & 15) == 0)) {
        float cutoff = v.cutoff, damping = v.damping, amount = v.amount;
        if (v.filterGlideMask) applyFilterGlides(v, cutoff, damping, amount);
        if (v.synthPatch) {
            const float resonance = (2.f - damping) / .017f;
            damping = 1.42f - resonance * .0122f;
        }
        v.filterHz = std::clamp(cutoff * std::exp2(amount * v.filter.at(age)), v.synthPatch ? 40.f : 20.f, .43f * rate_);
        // Grid cutoff and glides are authored in Hz; there is no contact-axis modulation.
        const bool singlePole = v.percussion && damping >= 2.f;
        if (singlePole != v.singlePole) v.integrator1 = {};
        v.singlePole = singlePole;
        if (singlePole) {
            v.a1 = -std::expm1(-tau * v.filterHz / rate_);
        } else {
            float g = std::tan(.5f * tau * v.filterHz / rate_);
            v.a1 = 1.f / (1.f + g * (g + damping));
            v.a2 = g * v.a1;
            v.a3 = g * v.a2;
        }
        v.filterDirty = false;
    }
    for (int channel = 0; channel < 2; ++channel) {
        if (v.percussion) {
            v.dc[channel] += drumDcSlew_ * (signal[channel] - v.dc[channel]);
            signal[channel] -= v.dc[channel];
        }
        float difference = signal[channel] - v.integrator2[channel];
        if (v.singlePole) {
            v.integrator2[channel] += v.a1 * difference;
            signal[channel] = v.integrator2[channel];
            continue;
        }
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
    float bright = (white - v.noiseLow) * drumBrightness;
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
    float impact = v.reson.strike * std::max(0.f, 1.f - 150.f * age / rate_);
    float noise = v.reson.noise * v.noiseEnvelope;
    v.noiseEnvelope = std::max(1.e-9f, v.noiseEnvelope * v.reson.noiseFall);
    const float bright = (white - v.noiseLow) * drumBrightness;
    return .90f * body + bright * impact + (bright + .52f * v.noiseLow) * noise;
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
    return .78f * tone + (white - v.noiseLow) * drumBrightness * impact + (white - .55f * v.noiseLow) * noise;
}

void Engine::finishOutput(float& left, float& right, int16_t* capture) {
    outputHighPass_.process(left, right);
    outputGain_ += (outputTarget_ - outputGain_) * outputSlew_;
    left *= outputGain_;
    right *= outputGain_;
    if (capture) {
        capture[0] = int16_t(outputSample(left) * 32767.f);
        capture[1] = int16_t(outputSample(right) * 32767.f);
    }
    trimGain_ += (trimTarget_ - trimGain_) * outputSlew_;
    left = outputSample(left * trimGain_);
    right = outputSample(right * trimGain_);
    if (checkFrames_ > 0) {
        int age = rate_ - checkFrames_;
        int fadeFrames = std::max(1, rate_ / 100);
        float fade = std::min(1.f, float(std::min(age, checkFrames_)) / fadeFrames);
        float tone = referencePeak * fade * sine(age * 1000.f / rate_);
        left = checkChannels_ & 1 ? tone : 0;
        right = checkChannels_ & 2 ? tone : 0;
        --checkFrames_;
    }
}

uint64_t Engine::finishBankMix(float* mix, int16_t* stereo, int frames, int16_t* capture) {
    float peak = 0, energy = 0;
    for (int i = 0; i < frames * 2; i += 2) {
        auto& left = mix[i];
        auto& right = mix[i + 1];
        finishOutput(left, right, capture ? capture + i : nullptr);
        stereo[i] = int16_t(left * 32767.f);
        stereo[i + 1] = int16_t(right * 32767.f);
        peak = std::max({peak, std::abs(left), std::abs(right)});
        energy += left * left + right * right;
        left = right = 0.f;
    }
    updateOutputMeter(peak, energy, frames);
    return (uint64_t(outputPeak_ * 32767.f) << 32) | uint32_t(std::sqrt(outputPower_) * 32767.f);
}

void Engine::render(int16_t* stereo, int frames, bool playing, int pads, bool rewind,
                    int64_t* display, MidiBlock& midi, int preview, int queue, int64_t* meters, float* bankMix, bool rackMicrotime) {
    RenderBank bank;
    bank.engine = this;
    bank.playing = playing;
    bank.pads = pads;
    bank.rewind = rewind;
    bank.preview = preview;
    bank.queue = queue;
    bank.display = display;
    bank.midi = &midi;
    bank.meters = meters;
    beginRender(bank, rackMicrotime, false);
    // Direct rendering also owns the output filters and test tone. Only rack
    // banks can skip a silent contribution before the master output stage.
    if (bankMix && canSleep(bank)) {
        advanceIdle(frames);
        for (int i = 0; i < frames && priorityDuck_.running(); ++i)
            priorityDuck_.process({});
    } else {
        for (int i = 0; i < frames; ++i) {
            renderStrips(bank, i);
            mixFrame(bank, i, stereo, bankMix, nullptr, 1.f);
        }
    }
    endRender(bank, frames, bankMix != nullptr);
}

// All banks produce this frame's post-fader strips before any bank consumes its
// duck signal. A late-indexed key therefore has the same attack as an early one.
void Engine::renderGlobal(RenderBank* banks, int count, int frames, float* sum, bool rackMicrotime, PriorityDuck& shared) {
    for (int b = 0; b < count; ++b) {
        auto& bank = banks[b];
        bank.engine->beginRender(bank, rackMicrotime, true);
        bank.idle = bank.engine->canSleep(bank);
        if (bank.idle) bank.engine->advanceIdle(frames);
    }
    for (int i = 0; i < frames; ++i) {
        MixFx::Stereo key {};
        for (int b = 0; b < count; ++b) {
            auto& bank = banks[b];
            auto& engine = *bank.engine;
            if (bank.idle) continue;
            engine.renderStrips(bank, i);
            auto contribution = engine.priorityDuck_.keySignal(bank.strips);
            for (int ch = 0; ch < 2; ++ch) key[ch] += contribution[ch] * engine.bankGain_;
        }
        float target = shared.detect(key);
        for (int b = 0; b < count; ++b) {
            auto& bank = banks[b];
            if (bank.idle) bank.engine->priorityDuck_.follow(target, shared);
            else bank.engine->mixFrame(bank, i, nullptr, sum, &shared, target);
        }
    }
    int reduction = 0;
    for (int b = 0; b < count; ++b) {
        banks[b].engine->endRender(banks[b], frames, true);
        reduction = std::max(reduction, int(banks[b].display[displayDuck]));
    }
    for (int b = 0; b < count; ++b) banks[b].display[displayDuck] = reduction;
}

void Engine::beginRender(RenderBank& bank, bool rackMicrotime, bool global) {
    if (globalDuck_ != global) {
        globalDuck_ = global;
        priorityDuck_.resetDetector();
    }
    auto& midi = *bank.midi;
    auto& playing = bank.playing;
    int preview = bank.preview, queue = bank.queue;
    midi.count = 0;
    if ((rackMicrotime_ && !rackMicrotime) || (!playing && timedHits_))
        for (int g = 0; g < groups; ++g) clearTimedHits(g);
    rackMicrotime_ = rackMicrotime;
    if (bank.rewind) reset();
    if (!playing && pendingLoad_ && !song_) {
        if (pendingLoad_->restartPaths) reset();
        applyWorkingLoad(tick_ + 1);
    }
    if (song_ && queue > 0 && queue <= int(song_->rows.size())) {
        queuedRow_ = queue - 1;
        queueAt_ = tick_ < 0 ? 0 : (tick_ / (4 * ppqn) + 1) * (4 * ppqn);
    }
    playing = playing && !songFinished_;
    glidesPlaying_ = playing;
    if (!playing && preview > 0 && preview <= groups * cells)
        hit((preview - 1) / cells, 0, midi, true, (preview - 1) % cells);
    if (preview > groups * cells && preview <= groups * (cells + 1))
        fire(preview - groups * cells - 1, {48, 112, 0}, 0, midi);
    bank.meterStride = bank.meters ? std::max(1, (rate_ + 6000) / 12000) : 0;
    if (!bank.meters && meterCount_ > 0) {
        meterCursor_ = meterCount_ = meterPhase_ = 0;
        meterPeak_ = meterPower_ = {};
    }
    mixFx_.beginBlock();
    if (playing) checkFrames_ = 0;
}

bool Engine::canSleep(const RenderBank& bank) const {
    if (bank.playing || bank.pads || bank.meters || scheduledHits_ || timedHits_
            || slicePreview_.level || presetPreview_.level || mixFx_.ringing()
            || loadFadeFrame_ < loadFadeLength_) return false;
    auto hasTails = [](const VoiceTails& tails) {
        return tails.residualFrames || std::any_of(tails.voices.begin(), tails.voices.end(),
            [](const VoiceTail& tail) { return tail.remaining != 0; });
    };
    for (int g = 0; g < groups; ++g) {
        if (voices_[g][0].level || voices_[g][1].level || collisionVoices_[g].level
                || hasTails(voiceTails_[g]) || hasTails(collisionTails_[g])
                || glitches_[g].remaining || glitches_[g].transition
                || group_[g].mixFrames || (mixSends_ && group_[g].sendFrames)
                || resonDensity_[g].amount != 0 || resonDensity_[g].gain != 1.f) return false;
        for (const auto& repeat : repeat_[g]) if (repeat.frame) return false;
    }
    return true;
}

void Engine::advanceIdle(int frames) {
    frame_ += frames;
    repeatFrame_ += frames;
    // Match the normal slew exactly, including where float rounding settles.
    for (int i = 0; i < frames; ++i) {
        const float next = bankGain_ + (bankTarget_ - bankGain_) * outputSlew_;
        if (next == bankGain_) break;
        bankGain_ = next;
    }
}

void Engine::renderStrips(RenderBank& bank, int i) {
    auto& playing = bank.playing;
    auto& midi = *bank.midi;
    auto& pads = bank.pads;
    auto& strips = bank.strips;
    if (controlChannel_ >= 0 && glidesPlaying_) advanceControls(i, midi);
    if (glidesPlaying_ && (tick_ < 0 || phase_ >= tickThreshold_)) {
        do {
            if (tick_ >= 0) phase_ -= tickThreshold_;
            if (song_ && !advanceSong()) { glidesPlaying_ = playing = false; break; }
            if (pendingLoad_ && tick_ + 1 >= loadAt_) applyWorkingLoad(tick_ + 1);
            ++tick_;
            refreshTickThreshold();
            scheduleHeads(true, pads, i, midi);
            pads = 0;
        } while (phase_ >= tickThreshold_);
    } else if (glidesPlaying_ && (localHeadMask_ || bypassHeads_)) scheduleHeads(false, pads, i, midi);
    else if (pads) {
        for (int g = 0; g < groups; ++g)
            if (pads & (1 << g)) hit(g, i, midi, true);
    }
    pads = 0;
    // All clocks that landed in this audio frame can contribute to a collision.
    if (scheduledHits_) {
        int replaced = collisionArrivals_ ? fireCollisions() : 0;
        int remainingHits = (scheduledHits_ & ~replaced) | manualHits_;
        for (int g = 0; g < groups; ++g)
            if (remainingHits & (1 << g)) hit(g, i, midi, (manualHits_ & (1 << g)) != 0);
        scheduledHits_ = manualHits_ = 0;
    }
    if (glidesPlaying_) {
        if (timedHits_) dispatchTimedHits(i, midi);
        phase_ += int64_t(bpm_) * ppqn * clockOne;
    }
    for (int g = 0; g < groups; ++g) {
        for (auto& repeat : repeat_[g]) {
            if (repeat.frame && repeat.frame <= repeatFrame_) {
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
        auto& a = voices_[g][0];
        auto& b = voices_[g][1];
        auto& collision = collisionVoices_[g];
        auto voiceA = sound(a), voiceB = sound(b);
        const bool collisionActive = collision.level > 0;
        auto collisionSound = collisionActive ? sound(collision) : MixFx::Stereo {};
        applyResonDensity(g, a, b, collision, voiceA, voiceB, collisionSound);
        const auto retiring = soundTails(voiceTails_[g]);
        const auto retiringCollision = soundTails(collisionTails_[g]);
        for (int ch = 0; ch < 2; ++ch) {
            voiceA[ch] += retiring[ch];
            collisionSound[ch] += retiringCollision[ch];
        }
        MixFx::Stereo input {voiceA[0] + voiceB[0], voiceA[1] + voiceB[1]};
        if (glitches_[g].remaining || glitches_[g].transition) input = glitches_[g].process(input);
        strips[g] = {input[0] + collisionSound[0], input[1] + collisionSound[1]};
        if (mixSends_) {
            if (mix.sendFrames > 0) {
                --mix.sendFrames;
                for (int bus = 0; bus < fxBusses; ++bus)
                    mix.sends[bus] = mix.sendFrames ? mix.sends[bus] + mix.sendDeltas[bus] : mix.sendTargets[bus];
            }
        }
    }
    for (int g = 0; g < groups; ++g) {
        auto& lane = strips[g];
        lane[0] *= group_[g].left;
        lane[1] *= group_[g].right;
    }
}

void Engine::mixFrame(RenderBank& bank, int i, int16_t* stereo, float* bankMix, const PriorityDuck* shared, float target) {
    auto& strips = bank.strips;
    float left = 0, right = 0;
    for (const auto& lane : strips) { left += lane[0]; right += lane[1]; }
    MixFx::Sends sends {};
    const bool ducking = shared || priorityDuck_.running();
    if (ducking) {
        if (shared) priorityDuck_.follow(target, *shared);
        else priorityDuck_.process(strips);
        for (int g = 0; g < groups; ++g) {
            const float change = priorityDuck_.gain(g) - 1.f;
            left += strips[g][0] * change;
            right += strips[g][1] * change;
        }
    }
    if (bank.meters) traceMeters(strips, ducking, bank.meterStride, bank.stripPeak, bank.stripEnergy);
    if (mixSends_) {
        for (int g = 0; g < groups; ++g) {
            const float gain = ducking ? priorityDuck_.sendGain(g) : 1.f;
            for (int bus = 0; bus < fxBusses; ++bus) {
                sends[bus][0] += strips[g][0] * group_[g].sends[bus] * gain;
                sends[bus][1] += strips[g][1] * group_[g].sends[bus] * gain;
            }
        }
    }
    if (mixSends_ || mixFx_.ringing()) {
        const auto wet = mixFx_.process(sends);
        left += wet[0];
        right += wet[1];
    }
    if (loadFadeFrame_ < loadFadeLength_) {
        const auto& tail = loadFade_[loadFadeFrame_++];
        left += tail[0];
        right += tail[1];
    }
    auto audition = sound(slicePreview_);
    auto preset = sound(presetPreview_);
    left += centerGain * (audition[0] + preset[0]);
    right += centerGain * (audition[1] + preset[1]);
    if (bankMix) {
        bankGain_ += (bankTarget_ - bankGain_) * outputSlew_;
        left *= bankGain_;
        right *= bankGain_;
        bankMix[i * 2] += left;
        bankMix[i * 2 + 1] += right;
    } else {
        finishOutput(left, right);
        stereo[i * 2] = int16_t(left * 32767.f);
        stereo[i * 2 + 1] = int16_t(right * 32767.f);
    }
    bank.leftPeak = std::max(bank.leftPeak, std::abs(left));
    bank.rightPeak = std::max(bank.rightPeak, std::abs(right));
    if (!bankMix) {
        bank.energy += left * left + right * right;
    }
    glideFrame_ += glidesPlaying_;
    ++repeatFrame_;
    ++frame_;
}

void Engine::endRender(RenderBank& bank, int frames, bool summed) {
    if (!summed) updateOutputMeter(std::max(bank.leftPeak, bank.rightPeak), bank.energy, frames);
    describe(bank.display, bank.playing);
    const auto left = int64_t(std::min(1.f, bank.leftPeak) * 32767.f);
    const auto right = int64_t(std::min(1.f, bank.rightPeak) * 32767.f);
    bank.display[displayBankPeak] = left | (right << 16);
    uint64_t models = 0;
    for (int g = 0; g < groups; ++g)
        models |= uint64_t(group_[g].model | (int(group_[g].synthesis) << 8)) << (16 * g);
    bank.display[displayModels] = static_cast<int64_t>(models);
    if (bank.meters) describeMeters(bank.meters, bank.stripPeak, bank.stripEnergy, frames);
}

void Engine::updateOutputMeter(float peak, float energy, int frames) {
    float decay = std::exp(-4.f * frames / rate_);
    outputPeak_ = std::max(peak, outputPeak_ * decay);
    if (frames > 0) outputPower_ += (energy / (2 * frames) - outputPower_) * (1.f - decay);
}

void Engine::describe(int64_t* display, bool playing) const {
    display[0] = (tick_ + 1) | (int64_t(playing) << 48) | (int64_t(1) << 49);
    for (int p = 0; p < sheets; ++p) {
        int64_t positions = 0, reverse = 0, visits = 0;
        std::array<uint64_t, cells / 64> flash {};
        for (int g = 0; g < groups; ++g) {
            positions |= int64_t(heads_[p][g].position()) << (8 * g);
            visits |= int64_t(heads_[p][g].index) << (8 * g);
            if (heads_[p][g].direction < 0) reverse |= 1 << g;
        }
        for (int c = 0; c < cells; ++c)
            if (flashes_[p][c] > frame_) flash[c / 64] |= uint64_t(1) << (c % 64);
        const auto index = p == timingPlane ? displayTiming : 1 + displayStride * p;
        display[index] = positions;
        for (int bank = 0; bank < int(flash.size()); ++bank)
            display[index + 1 + bank] = static_cast<int64_t>(flash[bank]);
        display[index + displayStride - 1] = reverse;
        display[p == timingPlane ? displayTiming + displayStride : displayHeads + p] = visits;
    }
    for (int g = 0; g < groups; ++g)
        display[1 + displayStride * planes + g] = hits_[g] > frame_;
    display[displaySong] = song_ ? (int64_t(song_->token) << 24) | (int(songFinished_) << 16)
        | ((queuedRow_ + 1) << 8) | (songRow_ + 1) : 0;
    display[displayWarp] = songRow_ >= 0 ? tick_ - warpStart_ : -1;
    display[displayPeak] = int(outputPeak_ * 32767.f);
    display[displayRms] = int(std::sqrt(outputPower_) * 32767.f);
    display[displayDuck] = priorityDuck_.reductionTenths();
    for (int g = 0; g < groups; ++g) for (int i = 0; i < gridHistory; ++i) {
        const auto& event = gridEvents_[g][i];
        int64_t age = frame_ - event.frame;
        display[displayGrid + g * gridHistory + i] = event.bits && age >= 0 && age < rate_ / 7
            ? static_cast<int64_t>(event.bits | (uint64_t(age * 1000 / rate_) << 53)) : 0;
    }
    display[displayCollision] = 0;
    for (int g = 0; g < groups; ++g)
        if (collisionFlashes_[g] > frame_) display[displayCollision] |= 1 << g;
    for (int g = 0; g < groups; ++g) {
        const auto& readout = hitReadouts_[g];
        const auto& voice = voices_[g][readout.voice];
        const bool show = readout.frame >= 0 && (voice.level > 0 || frame_ - readout.frame < rate_ / 8);
        // Age + 1, cutoff in Hz or amp envelope in hundredths of a percent,
        // cell + 1, and the applied lock bits.
        int64_t stamp = (1 + int64_t(voice.age) * 1000 / rate_) | (int64_t(readout.cell + 1) << 32);
        auto describeEnvelope = [&](int64_t* words, const EnvelopeReadout& envelope, int value) {
            words[0] = show ? stamp | (int64_t(value) << 16) | (int64_t(envelope.locks) << 48) : 0;
            words[1] = static_cast<int64_t>(envelope.timing);
            words[2] = static_cast<int64_t>(envelope.other);
        };
        auto* filter = display + displayFilter + g * displayFilterWords;
        describeEnvelope(filter, readout.filter, int(voice.filterHz));
        filter[3] = readout.filterPeak | (int64_t(uint16_t(readout.filterCurve)) << 16);
        float level = show ? voice.amplitude.at(std::max(0, voice.age - 1)) : 0.f;
        describeEnvelope(display + displayAmp + g * displayAmpWords, readout.amp,
            int(std::clamp(level, 0.f, 1.f) * 10000.f));
    }
}
}
