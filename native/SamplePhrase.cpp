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

int Engine::chooseCut(Voice& voice, CutPath& path, const Group& config, int count, int addressed) {
    int order = std::clamp(config.tone[0], 0, 5);
    int repeats = std::clamp(config.tone[1], 1, 16);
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
    float direction = unitRandom(path.seed);
    float tune = unitRandom(path.seed);
    float level = unitRandom(path.seed);
    if (direction * 100.f < std::clamp(config.tone[2], 0, 100)) voice.speed = -std::abs(voice.speed);
    int range = std::clamp(config.tone[3], 0, 24);
    int pitch = int(std::lround((2.f * tune - 1.f) * range));
    voice.speed *= ratios_[48 + pitch];
    voice.level *= 1.f - level * .01f * std::clamp(config.tone[4], 0, 100);
    return region;
}

void Engine::preparePhrase(Voice& voice, const Group& config, int head, int note, int region, int count, bool marked) const {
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
    if (region >= 0) {
        auto bounds = sampleRegion(*voice.sample, region, count, marked);
        voice.start = bounds[0];
        voice.end = bounds[1];
        if (voice.start >= voice.end) { voice.level = 0; return; }
    }
    int seed = voice.model == textureModel ? std::clamp(controls[7], 1, 9999) : 1;
    phrase.seed = (uint32_t(seed) * 2654435761u + uint32_t(head) * 977u + uint32_t(note) * 31u) | 1u;
    if (voice.model == textureModel) {
        phrase.spacing = rate_ / std::clamp(controls[1], 1, 24);
        phrase.length = frames(std::clamp(controls[2], 20, 2000));
        phrase.edge = frames(5);
        phrase.scatter = percent(3);
        phrase.pitch = std::clamp(controls[4], 0, 24);
        phrase.group = std::clamp(controls[5], 2, 8);
        phrase.spread = percent(6);
    } else if (voice.model == grainModel) {
        phrase.length = frames(std::clamp(controls[1], 8, 250));
        phrase.spacing = rate_ / std::clamp(controls[2], 2, 80);
        phrase.edge = std::max(1, phrase.length / 2);
        phrase.scatter = percent(3);
        phrase.pitch = std::clamp(controls[4], 0, 24);
        phrase.spread = percent(5);
        phrase.limit = int(phrase.fragments.size());
    } else {
        phrase.length = frames(std::clamp(controls[1], 250, 12000));
        phrase.limit = phrase.group = std::clamp(controls[2], 1, 4);
        phrase.spacing = phrase.length / phrase.limit;
        phrase.edge = frames(std::clamp(controls[3], 2, 500));
        phrase.spread = percent(4);
        phrase.scatter = percent(5);
    }
}

void Engine::launchFragment(Voice& voice, int age) {
    auto& phrase = voice.phrase;
    int step = phrase.step++;
    int member = step % phrase.group;
    int start = voice.start, end = voice.end, pitch = 0, duration = phrase.length;
    float gain = 1.f;
    double origin = 0;
    auto random = [&] { return unitRandom(phrase.seed); };
    phrase.countdown = phrase.spacing;
    if (voice.model == textureModel) {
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
        if (phrase.region < 0) {
            auto bounds = sampleRegion(*voice.sample, region, phrase.regions, phrase.marked);
            start = bounds[0];
            end = bounds[1];
        }
    } else {
        if (phrase.mode == 3) {
            if (phrase.region < 0) {
                auto bounds = sampleRegion(*voice.sample, step % phrase.regions, phrase.regions, phrase.marked);
                start = bounds[0];
                end = bounds[1];
            }
        } else if (phrase.mode == 1) origin = .5;
        else if (phrase.mode == 2) origin = random();
        else if (end > start) origin = wrap(double(age) * voice.sample->rate / (double(rate_) * (end - start)));
        if (voice.model == grainModel) {
            origin = wrap(origin + (random() - .5) * phrase.scatter);
            pitch = int(std::lround((random() * 2 - 1) * phrase.pitch));
        } else {
            origin = wrap(origin + double(member) / phrase.group * phrase.scatter);
        }
    }
    if (end <= start) return;
    for (int i = 0; i < phrase.limit; ++i) {
        auto& fragment = phrase.fragments[i];
        if (fragment.age < fragment.duration) continue;
        double speed = voice.speed * ratios_[48 + pitch];
        double offset = std::min(double(end - start - 1), origin * (end - start));
        double position = speed < 0 ? end - 1 - offset : start + offset;
        float pan = (random() * 2.f - 1.f) * phrase.spread;
        int edge = std::min(phrase.edge, std::max(1, duration / 2));
        fragment = {0, duration, edge, start, end, position, speed, std::sqrt(1.f - pan), std::sqrt(1.f + pan), gain};
        break;
    }
}

std::array<float, 2> Engine::playPhrase(Voice& voice, int age) {
    auto& phrase = voice.phrase;
    if (age < voice.amplitude.gate && phrase.countdown-- <= 0) launchFragment(voice, age);
    std::array<float, 2> signal {};
    float total = 0;
    for (int i = 0; i < phrase.limit; ++i) {
        auto& f = phrase.fragments[i];
        if (f.age >= f.duration) continue;
        float edge = std::min(1.f, float(std::min(f.age + 1, f.duration - f.age)) / f.edge);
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
