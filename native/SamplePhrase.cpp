#include "Engine.h"

#include <algorithm>
#include <cmath>
#include <numeric>

namespace trkr {
namespace {
float unitRandom(uint32_t& seed) {
    seed ^= seed << 13;
    seed ^= seed >> 17;
    seed ^= seed << 5;
    return (seed >> 8) * (1.f / 16777216.f);
}

double wrap(double phase) { return phase - std::floor(phase); }

std::array<int, 2> fieldBounds(int start, int end, int position, int field) {
    const int sourceWidth = end - start;
    const int width = std::max(1, int(int64_t(sourceWidth) * std::clamp(field, 2, 100) / 100));
    const int center = int(int64_t(sourceWidth) * std::clamp(position, 0, 100) / 100);
    start += std::clamp(center - width / 2, 0, sourceWidth - width);
    return {start, start + width};
}

float sprayOffset(float random, int bias) {
    return bias == 0 ? -random : bias == 2 ? random : 2.f * random - 1.f;
}
}

std::array<int, 2> Engine::sampleRegion(const Sample& sample, int region, int count, bool marked) {
    int length = int(sample.stereo.size() / 2);
    if (!marked) return {length * region / count, length * (region + 1) / count};
    return {sample.cuts[region], region + 1 < count ? sample.cuts[region + 1] : length};
}

std::array<float, 2> Engine::sampleFrame(const Sample& sample, double position, int end, double speed) {
    const auto& pcm = sample.stereo;
    int i = int(position);
    constexpr float normalize = 1.f / 32768.f;
    if (speed == 1.0 || speed == -1.0) return {pcm[2 * i] * normalize, pcm[2 * i + 1] * normalize};
    int next = std::min(i + 1, end - 1);
    float fraction = float(position - i);
    return {(pcm[2 * i] + fraction * (pcm[2 * next] - pcm[2 * i])) * normalize,
            (pcm[2 * i + 1] + fraction * (pcm[2 * next + 1] - pcm[2 * i + 1])) * normalize};
}

int Engine::nextCut(CutPath& path, const std::array<int, synthesisWords>& tone, int count, int addressed) {
    int order = std::clamp(tone[0], 0, 5);
    int repeats = std::clamp(tone[1], 1, 16);
    if (path.order != order || path.count != count) {
        path.order = order;
        path.count = count;
        path.step = path.repeats = path.selected = 0;
    }
    int region = addressed;
    if (region < 0) {
        if (!path.repeats || path.repeats >= repeats) {
            int period = count;
            switch (order) {
                case 1: path.selected = count - 1 - path.step; break;
                case 2:
                    period = std::max(1, 2 * (count - 1));
                    path.selected = std::min(path.step, period - path.step);
                    break;
                case 3: path.selected = int(random(path.seed) % count); break;
                case 4:
                    if (path.repeats) path.selected = (path.selected + count + (random(path.seed) & 1 ? 1 : -1)) % count;
                    break;
                case 5:
                    if (!path.step) {
                        std::iota(path.shuffled.begin(), path.shuffled.begin() + count, 0);
                        for (int i = count - 1; i > 0; --i)
                            std::swap(path.shuffled[i], path.shuffled[random(path.seed) % (i + 1)]);
                    }
                    path.selected = path.shuffled[path.step];
                    break;
                default: path.selected = path.step; break;
            }
            path.step = (path.step + 1) % period;
            path.repeats = 0;
        }
        region = path.selected;
        ++path.repeats;
    }
    return region;
}

double Engine::varyCut(double speed, float& level, const std::array<int, synthesisWords>& tone, uint32_t& seed) const {
    if (unitRandom(seed) * 100.f < std::clamp(tone[2], 0, 100)) speed = -std::abs(speed);
    const int range = std::clamp(tone[3], 0, 24);
    const int pitch = int(std::lround((2.f * unitRandom(seed) - 1.f) * range));
    level *= 1.f - unitRandom(seed) * .01f * std::clamp(tone[4], 0, 100);
    return speed * ratios_[48 + pitch];
}

std::array<int, 2> Engine::Regions::bounds(int region) const {
    if (!markers) {
        const int width = end - start;
        return {start + width * region / count, start + width * (region + 1) / count};
    }
    return {region == 0 ? start : (*markers)[first + region - 1],
        region + 1 == count ? end : (*markers)[first + region]};
}

Engine::Regions Engine::engineRegions(const Sample& sample, int source, int divisions, bool marked, int position, int field) {
    const auto bounds = fieldBounds(0, int(sample.stereo.size() / 2), position, field);
    Regions regions {bounds[0], bounds[1]};
    const auto& file = sample.fileCuts.empty() ? sample.cuts : sample.fileCuts;
    const std::vector<int>* markers = nullptr;
    if (source == 0 && marked) markers = &sample.cuts;
    else if ((source == 3 || source == 4) && file.size() > 1) markers = &file;
    else if ((source == 2 || source == 4) && sample.transientCuts.size() > 1) markers = &sample.transientCuts;
    if (markers) {
        auto first = std::upper_bound(markers->begin(), markers->end(), regions.start);
        auto end = std::lower_bound(first, markers->end(), regions.end);
        regions.markers = markers;
        regions.first = int(first - markers->begin());
        regions.count = int(end - first) + 1;
    } else {
        regions.count = std::clamp(divisions, 1, std::min(128, regions.end - regions.start));
    }
    return regions;
}

void Engine::prepareCutPhrase(Voice& voice, const Group& config, Regions regions, int addressed, int head) {
    auto& cut = voice.cutPhrase;
    const auto& options = config.sampleEngine;
    cut.regions = regions;
    cut.addressed = addressed;
    cut.tone = config.tone;
    cut.path.seed = (voice.noise + uint32_t(head) * 997u) | 1u;
    cut.poly = std::clamp(options[CutPoly], 0, 3);
    if (cut.poly == 1 || cut.poly == 2) cut.events = int((cut.path.seed >> 12) % regions.count);
    constexpr float divisions[] {1.f, .5f, 1.f / 3.f, .25f, 1.f / 6.f, .125f};
    cut.interval = options[CutClock] == 2
        ? std::max(1, int(rate_ * (60.f / bpm_) * divisions[std::clamp(options[CutDivision], 0, 5)]))
        : std::max(1, int(100.f * rate_ / std::clamp(options[CutRate], 25, 6400)));
    cut.timeVariation = std::clamp(options[CutTimeVar], 0, 100);
    cut.gate = std::clamp(options[CutDuty], 5, 100);
    cut.join = int(int64_t(std::clamp(config.tone[5], 0, 100)) * rate_ / 1000);
    voice.speed *= .01 * std::clamp(options[CutSpeed], 5, 400);
    voice.phrase.limit = 2;
}

void Engine::launchCut(Voice& voice) {
    auto& cut = voice.cutPhrase;
    auto& phrase = voice.phrase;
    const float jitter = (2.f * unitRandom(cut.path.seed) - 1.f) * .009f * cut.timeVariation;
    const int interval = std::max(1, int(cut.interval * (1.f + jitter)));
    phrase.countdown = interval;
    int region = nextCut(cut.path, cut.tone, cut.regions.count, cut.addressed);
    if (cut.addressed < 0) {
        int offset = cut.events;
        if (cut.poly == 2) ++cut.events;
        if (cut.poly == 3) offset = int(random(cut.path.seed) % cut.regions.count);
        region = (region + offset) % cut.regions.count;
    }
    auto bounds = cut.regions.bounds(region);
    if (bounds[0] >= bounds[1]) return;
    const int audible = std::max(2, interval * cut.gate / 100);
    const int edge = std::max(1, std::min(std::max(8, cut.join), audible / 2));
    const int duration = audible + (cut.gate == 100 ? edge : 0);
    float gain = 1.f;
    const double speed = varyCut(voice.speed, gain, cut.tone, cut.path.seed);
    const double position = speed < 0 ? bounds[1] - 1 : bounds[0];
    for (int i = 0; i < phrase.limit; ++i) {
        auto& fragment = phrase.fragments[i];
        if (fragment.age < fragment.duration) continue;
        fragment = {0, duration, edge, bounds[0], bounds[1], position, speed, 1.f, 1.f, gain, -2};
        break;
    }
}

void Engine::prepareDirect(Voice& voice, const Group& config, Regions regions, int slice, bool preview) {
    const auto& options = config.sampleEngine;
    const bool sliced = config.model == sliceModel;
    const int length = int(voice.sample->stereo.size() / 2);
    auto bounds = sliced ? regions.bounds(slice) : fieldBounds(0, length, options[SamplePosition], options[SampleField]);
    const int preRoll = sliced ? int(int64_t(std::clamp(options[SlicePreroll], 0, 30)) * voice.sample->rate / 1000) : 0;
    voice.start = sliced && !preview ? std::max(regions.start, bounds[0] - preRoll) : bounds[0];
    voice.end = bounds[1];
    if (voice.start >= voice.end) { voice.level = 0; return; }
    auto& direct = voice.direct;
    direct.mode = std::clamp(options[sliced ? SlicePlay : SamplePlay], 0, 3);
    if (direct.mode == 1) voice.speed = -voice.speed;
    voice.speed *= .01 * std::clamp(options[sliced ? SliceSpeed : SampleSpeed], 5, 400);
    direct.join = std::min((voice.end - voice.start - 1) / 2,
        int(int64_t(std::clamp(options[sliced ? SliceJoin : SampleJoin], 0, 100)) * voice.sample->rate / 1000));
    direct.ratio = !sliced && options[SampleStretch] ? .01 * std::clamp(options[SampleRatio], 25, 400) : 1.;
    if (direct.ratio != 1.) direct.stretchWindow = std::max(8, rate_ * 32 / 1000);
    voice.position = voice.speed < 0 ? voice.end - 1 : voice.start;
}

void Engine::advanceDirect(const Voice& voice, double& position, double& speed) {
    position += speed;
    const int start = voice.start, end = voice.end, width = end - start;
    if (voice.direct.mode == 2 && (position < start || position >= end)) {
        const int join = voice.direct.join, span = width - join;
        const double base = speed >= 0 ? start + join : start;
        position = base + wrap((position - base) / span) * span;
    } else if (voice.direct.mode == 3 && (position < start || position > end - 1)) {
        if (width == 1) { position = start; return; }
        const double span = width - 1;
        const double offset = position - start;
        const double phase = wrap((speed >= 0 ? offset : 2 * span - offset) / (2 * span)) * 2 * span;
        position = start + std::min(phase, 2 * span - phase);
        speed = phase < span ? std::abs(speed) : -std::abs(speed);
    }
}

std::array<float, 2> Engine::playDirect(Voice& voice) {
    auto signal = sampleFrame(*voice.sample, voice.position, voice.end, voice.speed);
    const double distance = voice.speed > 0 ? voice.end - voice.position : voice.position - voice.start + 1;
    if (voice.direct.mode == 2 && voice.direct.join > 0 && distance <= voice.direct.join) {
        const float mix = float(1. - distance / voice.direct.join);
        const double next = voice.speed > 0 ? voice.start + mix * voice.direct.join
            : voice.end - 1 - mix * voice.direct.join;
        const auto incoming = sampleFrame(*voice.sample, next, voice.end, voice.speed);
        for (int ch = 0; ch < 2; ++ch) signal[ch] += (incoming[ch] - signal[ch]) * mix;
    } else if (voice.direct.mode < 2) {
        const float fade = std::min(1.f, float(distance / (voice.edgeFade * std::abs(voice.speed))));
        for (float& value : signal) value *= fade;
    }
    advanceDirect(voice, voice.position, voice.speed);
    return signal;
}

std::array<float, 2> Engine::playStretched(Voice& voice) {
    auto& direct = voice.direct;
    auto& grains = voice.phrase.fragments;
    const bool running = voice.position >= voice.start && voice.position < voice.end;
    if (running && direct.nextGrain-- <= 0) {
        for (int i = 0; i < 2; ++i) {
            auto& grain = grains[i];
            if (grain.age < grain.duration) continue;
            grain = {0, direct.stretchWindow, 1, voice.start, voice.end, voice.position, voice.speed};
            break;
        }
        direct.nextGrain = (direct.stretchWindow + 1) / 2 - 1;
    }
    std::array<float, 2> signal {};
    bool active = false;
    for (int i = 0; i < 2; ++i) {
        auto& grain = grains[i];
        if (grain.age >= grain.duration) continue;
        active = true;
        if (grain.position >= grain.start && grain.position < grain.end) {
            const auto value = sampleFrame(*voice.sample, grain.position, grain.end, grain.speed);
            const float gain = grainWindow(2, float(grain.age) / (grain.duration - 1));
            for (int ch = 0; ch < 2; ++ch) signal[ch] += gain * value[ch];
            advanceDirect(voice, grain.position, grain.speed);
        }
        ++grain.age;
    }
    if (running) {
        double transportSpeed = voice.speed / direct.ratio;
        advanceDirect(voice, voice.position, transportSpeed);
        voice.speed = transportSpeed * direct.ratio;
    } else if (!active) {
        voice.level = 0;
    }
    return signal;
}

void Engine::preparePhrase(Voice& voice, const Group& config, int head, int note, int region, int count, bool marked, Regions textureRegions) const {
    auto& phrase = voice.phrase;
    const auto& controls = config.tone;
    auto frames = [&](int ms) { return std::max(1, int(int64_t(rate_) * ms / 1000)); };
    auto percent = [&](int index) { return std::clamp(controls[index], 0, 100) * .01f; };
    phrase.mode = std::clamp(controls[0], 0, 3);
    phrase.marked = marked;
    phrase.region = region;
    phrase.regions = count;
    voice.start = 0;
    voice.end = int(voice.sample->stereo.size() / 2);
    if (textureRegions.count > 0) {
        phrase.textureRegions = textureRegions;
        phrase.regions = textureRegions.count;
        voice.start = textureRegions.start;
        voice.end = textureRegions.end;
    }
    if (region >= 0) {
        auto bounds = textureRegions.count > 0 ? textureRegions.bounds(region) : sampleRegion(*voice.sample, region, count, marked);
        voice.start = bounds[0];
        voice.end = bounds[1];
    }
    if (voice.start >= voice.end) { voice.level = 0; return; }
    int seed = voice.model == textureModel ? std::clamp(controls[7], 1, 9999) : 1;
    phrase.seed = (uint32_t(seed) * 2654435761u + uint32_t(head) * 977u + uint32_t(note) * 31u) | 1u;
    if (voice.model == textureModel) {
        const auto& options = config.sampleEngine;
        int slow = std::clamp(options[TextureSubHz], 0, 3);
        phrase.spacing = slow > 0 ? 4 * rate_ / slow : rate_ / std::clamp(controls[1], 1, 24);
        phrase.textureScale = std::clamp(options[TextureScale], 0, 3);
        voice.speed *= .01 * std::clamp(options[TextureSpeed], 5, 400);
        phrase.length = frames(std::clamp(controls[2], 20, 2000));
        phrase.edge = frames(5);
        phrase.scatter = percent(3);
        phrase.pitch = std::clamp(controls[4], 0, 24);
        phrase.group = std::clamp(controls[5], 2, 8);
        phrase.spread = percent(6);
    } else if (voice.model == grainModel) {
        phrase.length = frames(std::clamp(controls[1], 8, 1000));
        phrase.spacing = rate_ / std::clamp(controls[2], 1, 96);
        phrase.scatter = percent(3);
        phrase.pitch = std::clamp(controls[4], 0, 24);
        phrase.spread = percent(5);
        prepareGrains(voice, config);
    } else {
        prepareWeave(voice, config);
    }
}

float Engine::grainWindow(int window, float phase) {
    constexpr int samples = 1024;
    static const auto tables = [] {
        std::array<std::array<float, samples + 1>, 6> result {};
        constexpr float pi = 3.14159265358979323846f;
        for (int i = 1; i < samples; ++i) {
            const float t = float(i) / samples;
            const float distance = std::abs(2.f * t - 1.f), triangle = 1.f - distance;
            result[0][i] = distance <= .5f ? 1.f - 6.f * distance * distance * triangle
                : 2.f * triangle * triangle * triangle;
            result[1][i] = std::sin(pi * t);
            result[2][i] = .5f - .5f * std::cos(2.f * pi * t);
            result[3][i] = triangle;
            const float gaussian = (t - .5f) / .18f;
            const float edge = std::min(1.f, std::min(t, 1.f - t) / .05f);
            result[4][i] = std::exp(-.5f * gaussian * gaussian) * edge * edge * (3.f - 2.f * edge);
            result[5][i] = triangle * triangle * (3.f - 2.f * triangle);
        }
        return result;
    }();
    float position = std::clamp(phase, 0.f, 1.f) * samples;
    const int i = std::min(samples - 1, int(position));
    const auto& shape = tables[window];
    return shape[i] + (shape[i + 1] - shape[i]) * (position - i);
}

void Engine::prepareGrains(Voice& voice, const Group& config) const {
    auto& phrase = voice.phrase;
    phrase.grains = config.grains[GrainPitch] == 0 ? grainDefaults : config.grains;
    const auto& options = phrase.grains;
    const auto bounds = fieldBounds(voice.start, voice.end, options[GrainPosition], options[GrainField]);
    voice.start = bounds[0];
    voice.end = bounds[1];
    const int width = voice.end - voice.start;
    phrase.scanStep = .01 * options[GrainSpeed] * voice.sample->rate / (double(rate_) * width);
    phrase.limit = 4 << std::clamp(options[GrainQuality], 0, 2);
    phrase.grainRegions = std::clamp(options[GrainRegions], 1, std::min(64, width));

    if (options[GrainProcess] != 4 || options[GrainAmount] == 0) return;
    std::array<float, 64> energies {};
    std::iota(phrase.regionRank.begin(), phrase.regionRank.begin() + phrase.grainRegions, 0);
    for (int region = 0; region < phrase.grainRegions; ++region) {
        for (int probe = 0; probe < 8; ++probe) {
            const int offset = int((region + (probe + .5) / 8) * width / phrase.grainRegions);
            const auto frame = sampleFrame(*voice.sample, voice.start + offset, voice.end, 1.0);
            energies[region] += frame[0] * frame[0] + frame[1] * frame[1];
        }
    }
    std::sort(phrase.regionRank.begin(), phrase.regionRank.begin() + phrase.grainRegions, [&](int a, int b) {
        return energies[a] == energies[b] ? a < b : energies[a] < energies[b];
    });
}

void Engine::launchGrain(Voice& voice) {
    auto& phrase = voice.phrase;
    const auto& options = phrase.grains;
    auto random = [&] { return unitRandom(phrase.seed); };
    auto percent = [&](GrainControl field) { return std::clamp(options[field], 0, 100) * .01f; };
    const int step = phrase.step++, process = options[GrainProcess];
    const float amount = percent(GrainAmount);
    const bool paired = process == 3 && (step & 1);
    const int spacing = phrase.spacing;
    int interval = spacing;
    if (options[GrainTiming] == 1) interval = int(interval * (1.f + (2.f * random() - 1.f) * .9f * percent(GrainScatter)));
    if (process == 3)
        interval = int(interval * (1.f + (paired ? .9f : -.9f) * amount));
    phrase.countdown = std::max(1, interval);

    double origin = phrase.sourcePhase;
    if (phrase.mode == 1) origin = .5;
    else if (phrase.mode == 2) origin = random();
    else if (phrase.mode == 3)
        origin = phrase.region >= 0 ? .5 : (int(origin * phrase.grainRegions) + .5) / phrase.grainRegions;
    if (process == 1) {
        int hold = 1 + int(std::lround(15.f * amount));
        if (step % hold == 0) phrase.grainAnchor = origin;
        else origin = phrase.grainAnchor;
    } else if (process == 3) {
        if (paired) origin = phrase.grainAnchor;
        else phrase.grainAnchor = origin;
    } else if (process == 4 && amount > 0.f) {
        const double ranked = (phrase.regionRank[step % phrase.grainRegions] + .5) / phrase.grainRegions;
        origin += (ranked - origin) * amount;
    }
    auto end = phrase.fragments.begin() + phrase.limit;
    auto slot = std::find_if(phrase.fragments.begin(), end, [](const Fragment& fragment) {
        return fragment.age >= fragment.duration;
    });
    if (slot == end) return;
    if (options[GrainAdvance] == 1 && !paired)
        phrase.sourcePhase = wrap(phrase.sourcePhase + phrase.scanStep * spacing * (process == 3 ? 2 : 1));

    origin = wrap(origin + .5 * sprayOffset(random(), options[GrainBias]) * phrase.scatter);
    float size = 1.f + (2.f * random() - 1.f) * .9f * percent(GrainSizeVar);
    if (process == 2) size *= 1.f - .85f * amount * float(step % 8) / 7.f;
    const int duration = std::max(8, int(phrase.length * size));
    int detune = int(std::lround((2.f * random() - 1.f) * phrase.pitch));
    double speed = voice.speed * .01 * std::clamp(options[GrainPitch], 25, 400) * ratios_[48 + detune];
    if (random() < percent(GrainReverse)) speed = -speed;
    const double position = voice.start + std::min(double(voice.end - voice.start - 1), origin * (voice.end - voice.start));
    const float pan = (2.f * random() - 1.f) * phrase.spread;
    const float gain = 1.f - random() * percent(GrainLevelVar);
    const float skew = .5f + .0045f * std::clamp(options[GrainSkew], -100, 100);
    *slot = {0, duration, 1, voice.start, voice.end, position, speed,
        std::sqrt(1.f - pan), std::sqrt(1.f + pan), gain, std::clamp(options[GrainWindow], 0, 5), skew};
}

void Engine::launchTexture(Voice& voice) {
    auto& phrase = voice.phrase;
    int step = phrase.step++;
    int member = step % phrase.group;
    int start = voice.start, end = voice.end, pitch = 0, duration = phrase.length;
    float gain = 1.f;
    auto random = [&] { return unitRandom(phrase.seed); };
    constexpr int contour[] {0, 2, 4, 1, 5, 3, 6, 2};
    int region = 0;
    phrase.countdown = std::max(1, int(phrase.spacing * (1 + (random() * 2 - 1) * .9f * phrase.scatter)));
    switch (phrase.mode) {
        case 1:
            region = int((step / phrase.group + std::lround((random() * 2 - 1) * phrase.scatter * 2.f)) % phrase.regions);
            if (region < 0) region += phrase.regions;
            if (member + 1 == phrase.group) phrase.countdown += phrase.spacing * phrase.group;
            break;
        case 2:
            region = member * phrase.regions / phrase.group;
            pitch = int(std::lround(contour[member] * phrase.pitch / 6.f));
            break;
        case 3:
            region = (step / phrase.group) % phrase.regions;
            if (member) {
                gain = .6f;
                duration = std::max(1, duration * 2 / 5);
                pitch = phrase.pitch / 2 * (member % 2 ? 1 : -1);
            }
            if (member + 1 != phrase.group) phrase.countdown = std::max(1, phrase.countdown * 35 / 100);
            break;
        default: region = int(random() * phrase.regions); break;
    }
    if (phrase.mode < 2) pitch = int(std::lround((random() * 2 - 1) * phrase.pitch));
    if (phrase.textureScale) {
        constexpr int scales[] {0xfff, 0x4ad, 0x2b5, 0x4a9};
        const int sign = pitch < 0 ? -1 : 1;
        int interval = std::abs(pitch);
        while ((scales[phrase.textureScale] & (1 << (interval % 12))) == 0) --interval;
        pitch = sign * interval;
    }
    if (phrase.region < 0) {
        auto bounds = phrase.textureRegions.bounds(region);
        start = bounds[0];
        end = bounds[1];
    }
    if (end <= start) return;
    for (int i = 0; i < phrase.limit; ++i) {
        auto& fragment = phrase.fragments[i];
        if (fragment.age < fragment.duration) continue;
        double speed = voice.speed * ratios_[48 + pitch];
        double position = speed < 0 ? end - 1 : start;
        float pan = (random() * 2.f - 1.f) * phrase.spread;
        int edge = std::min(phrase.edge, std::max(1, duration / 2));
        fragment = {0, duration, edge, start, end, position, speed, std::sqrt(1.f - pan), std::sqrt(1.f + pan), gain};
        break;
    }
}

void Engine::prepareWeave(Voice& voice, const Group& config) const {
    auto& phrase = voice.phrase;
    phrase.weave = config.weave;
    const auto& options = phrase.weave;
    const auto bounds = fieldBounds(voice.start, voice.end, options[WeavePosition], options[WeaveField]);
    voice.start = bounds[0];
    voice.end = bounds[1];
    phrase.scanStep = .01 * std::clamp(options[WeaveSpeed], -400, 400) * voice.sample->rate
        / (double(rate_) * (voice.end - voice.start));
    phrase.length = std::max(2, int(int64_t(std::clamp(config.tone[1], 250, 12000)) * rate_ / 1000));
    phrase.limit = std::clamp(config.tone[2], 1, 4);
    const int longest = int(std::ceil(phrase.length * (1.0 + .0075 * std::clamp(options[WeaveDurationVar], 0, 100))));
    phrase.spacing = (longest + phrase.limit - 1) / phrase.limit;
    phrase.edge = std::max(1, int(int64_t(std::clamp(config.tone[3], 2, 2000)) * rate_ / 1000));
    phrase.spread = .01f * std::clamp(config.tone[4], 0, 100);
    phrase.scatter = .01f * std::clamp(config.tone[5], 0, 100);
}

void Engine::launchWeave(Voice& voice) {
    auto& phrase = voice.phrase;
    const auto& options = phrase.weave;
    auto percent = [&](WeaveControl field) { return .01f * std::clamp(options[field], 0, 100); };
    auto random = [&] { return unitRandom(phrase.seed); };
    phrase.countdown = phrase.spacing;
    const int layer = phrase.step++ % phrase.limit;
    double origin = phrase.sourcePhase;
    if (phrase.mode == 1) origin = .5;
    else if (phrase.mode == 2) origin = random();
    else if (phrase.mode == 3) origin = (layer + .5) / phrase.limit;
    if (options[WeaveAdvance] == 1) phrase.sourcePhase = wrap(phrase.sourcePhase + phrase.scanStep * phrase.spacing);
    origin = wrap(origin + double(layer) / phrase.limit * phrase.scatter
        + .5 * sprayOffset(random(), options[WeaveBias]) * percent(WeaveSpray));

    auto end = phrase.fragments.begin() + phrase.limit;
    auto slot = std::find_if(phrase.fragments.begin(), end, [](const Fragment& fragment) {
        return fragment.age >= fragment.duration;
    });
    if (slot == end) return;
    const int duration = std::max(2, int(phrase.length * (1.f + .75f * (2.f * random() - 1.f) * percent(WeaveDurationVar))));
    const int pitchVar = std::clamp(options[WeavePitchVar], 0, 24);
    const float detune = (2.f * random() - 1.f) * pitchVar;
    double speed = voice.speed * (.01 * std::clamp(options[WeavePitch], 25, 400)) * std::exp2(detune / 12.f);
    if (random() < percent(WeaveReverse)) speed = -speed;
    const double position = voice.start + std::min(double(voice.end - voice.start - 1), origin * (voice.end - voice.start));
    const float pan = (2.f * random() - 1.f) * phrase.spread;
    const float gain = 1.f - random() * percent(WeaveLevelVar);
    constexpr int windows[] {5, 2, 3, -2}; // Bell, Hann, Triangle, Plateau
    const int window = windows[std::clamp(options[WeaveShape], 0, 3)];
    *slot = {0, duration, std::min(phrase.edge, std::max(1, (duration - 1) / 2)),
        voice.start, voice.end, position, speed, std::sqrt(1.f - pan), std::sqrt(1.f + pan), gain, window};
}

std::array<float, 2> Engine::playPhrase(Voice& voice, int age) {
    auto& phrase = voice.phrase;
    if (age < voice.amplitude.gate && phrase.countdown-- <= 0) {
        if (voice.model == cutModel) launchCut(voice);
        else if (voice.model == grainModel) launchGrain(voice);
        else if (voice.model == weaveModel) launchWeave(voice);
        else launchTexture(voice);
    }
    if ((voice.model == grainModel && phrase.grains[GrainAdvance] == 0)
            || (voice.model == weaveModel && phrase.weave[WeaveAdvance] == 0))
        phrase.sourcePhase = wrap(phrase.sourcePhase + phrase.scanStep);
    std::array<float, 2> signal {};
    float total = 0;
    for (int i = 0; i < phrase.limit; ++i) {
        auto& f = phrase.fragments[i];
        if (f.age >= f.duration) continue;
        float edge;
        if (f.window == -2) {
            const float ramp = std::min(1.f, float(std::min(f.age, f.duration - 1 - f.age)) / f.edge);
            edge = ramp * ramp * (3.f - 2.f * ramp);
        } else if (f.window < 0) {
            edge = std::min(1.f, float(std::min(f.age + 1, f.duration - f.age)) / f.edge);
        } else {
            const float t = float(f.age) / (f.duration - 1);
            const float shaped = t < f.skew ? .5f * t / f.skew : .5f + .5f * (t - f.skew) / (1.f - f.skew);
            edge = grainWindow(f.window, shaped);
        }
        float seam = std::min(1.f, float(std::min(f.position - f.start + 1, f.end - f.position))
            / std::min(8.f * float(std::abs(f.speed)), float(f.end - f.start)));
        auto source = sampleFrame(*voice.sample, f.position, f.end, f.speed);
        float gain = f.gain * edge * seam;
        signal[0] += gain * f.left * source[0];
        signal[1] += gain * f.right * source[1];
        total += gain;
        f.position += f.speed;
        if (f.position < f.start || f.position >= f.end) {
            int width = f.end - f.start;
            f.position = f.start + wrap((f.position - f.start) / width) * width;
            if (f.position >= f.end) f.position = f.start;
        }
        ++f.age;
    }
    float normalization = std::max(1.f, total);
    return {signal[0] / normalization, signal[1] / normalization};
}
}
