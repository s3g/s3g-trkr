#include "Engine.h"

#include <algorithm>
#include <cmath>
#include <cstdlib>
#include <initializer_list>
#include <iostream>
#include <memory>
#include <vector>

namespace {
void check(bool condition, const char* message) {
    if (condition) return;
    std::cerr << message << '\n';
    std::exit(1);
}

// Recover the linear mix in PCM units when testing voice sums and envelope ratios.
double beforeOutput(int pcm) {
    return pcm / (1.0 - std::abs(pcm) / 32767.0);
}

struct Fixture {
    static constexpr int rate = 9600;
    static constexpr int tickFrames = 60;
    trkr::Engine engine;
    std::array<int, trkr::settingsSize> settings {};
    std::array<int64_t, trkr::displaySize> display {};
    trkr::MidiBlock midi;
    std::vector<int16_t> pcm;
    int frame = 0;

    explicit Fixture(int sampleRate = rate) : engine(sampleRate) {
        settings[0] = 100;
        settings[1] = 1;
        for (int g = 0; g < trkr::groups; ++g) {
            path(0, g, 96, {g});
            path(1, g, 96, {g});
            path(2, g, 96, {g});
            path(3, g, 96, {g});
            group(g, 1) = 100;
            group(g, 2) = 1;
            group(g, 3) = g;
            group(g, 5) = 8;
            for (int model = 0; model < trkr::modelCount; ++model) {
                patch(g, model, trkr::DrumNote) = -1;
                patch(g, model, trkr::AmpAttack) = 1;
                patch(g, model, trkr::AmpDecay) = 200;
                patch(g, model, trkr::AmpSustain) = model >= 6 ? 100 : 0;
                patch(g, model, trkr::AmpRelease) = 80;
                patch(g, model, trkr::Gate) = 250;
                patch(g, model, trkr::Cutoff) = 18000;
            }
        }
        for (int c = 0; c < trkr::cells; ++c) {
            settings[trkr::gateOffset + c] = 1;
            cell(0, c) = 48 + c % 12;
            cell(1, c) = 80 + c;
            cell(2, c) = c < 2 ? 100 : 0;
        }
    }
    int& cell(int plane, int cell) { return settings[2 + plane * trkr::cells + cell]; }
    int& group(int g, int field) { return settings[trkr::groupOffset + g * trkr::groupWords + field]; }
    int& pathRate(int p, int g) { return settings[trkr::pathOffset(p, g) + 1]; }
    int& dwell(int p, int g, int i) {
        return settings[trkr::pathOffset(p, g) + 3 + 2 * i];
    }
    int& patch(int g, int engine, int field) {
        int offset = engine >= trkr::cutModel ? trkr::voicePatchOffset(g, engine)
            : trkr::voiceOffset + (g * trkr::engineCount + engine) * trkr::voiceWords;
        return settings[offset + field];
    }
    void path(int p, int g, int ticks, std::initializer_list<int> cells) {
        int index = trkr::pathOffset(p, g);
        settings[index++] = int(cells.size());
        settings[index++] = 1;
        for (int c : cells) {
            settings[index++] = c;
            settings[index++] = ticks;
        }
    }
    void apply() { engine.configure(settings.data()); }
    void render(int frames, bool playing = true, int pads = 0, bool rewind = false, int preview = 0,
                int queue = 0) {
        pcm.resize(frames * 2);
        engine.render(pcm.data(), frames, playing, pads, rewind, display.data(), midi, preview, queue);
        if (playing) frame += frames;
    }
    void tick(int t) { render(t * tickFrames - frame + 1); }
    int position(int p, int g) const {
        return int(display[1 + p * trkr::displayStride] >> (g * 8)) & 255;
    }
    int direction(int p, int g) const {
        return (display[trkr::displayStride * (p + 1)] & (1 << g)) ? -1 : 1;
    }
    bool audible() const {
        return std::any_of(pcm.begin(), pcm.end(), [](int16_t s) { return s != 0; });
    }
};

void visitMicrotimeAndQuantization() {
    using namespace trkr;
    Fixture f;
    f.settings[straightOffset] = 1;
    f.path(0, 0, 24, {0, 0, 1});
    for (int g = 1; g < groups; ++g) f.path(0, g, 24, {});
    f.path(2, 0, 24, {});
    f.group(0, 2) = 3;
    f.settings[headOffset + 2] -= 10 * 256;
    f.settings[headOffset + 4] += 10 * 256;
    f.apply();
    f.render(4600);
    constexpr int quarterOfBeat = Fixture::tickFrames * 24;
    constexpr int lookahead = Fixture::rate / 50, shift = Fixture::rate / 100;
    check(f.midi.count == 4 && f.midi.hits[0].offset == lookahead - shift
        && f.midi.hits[1].offset == quarterOfBeat + lookahead + shift
        && f.midi.hits[2].offset == 2 * quarterOfBeat + lookahead
        && f.midi.hits[3].offset == 3 * quarterOfBeat + lookahead - shift,
        "microtime shifts repeated visits independently and preserves the loop length");
    check(f.midi.hits[0].note == f.midi.hits[1].note && f.midi.hits[1].note != f.midi.hits[2].note,
        "signed microtime leaves cell addresses and MIDI pitch intact");
    f.render(1, false, 1);
    check(f.midi.count == 1 && f.midi.hits[0].offset == 0, "manual audition remains immediate");

    Fixture sheet;
    sheet.settings = f.settings;
    sheet.settings[sliceOffset] = 17 + 8 * 256;
    sheet.settings[sliceOffset + 1] = 31 - 6 * 256;
    sheet.settings[headOffset + 2] = 0;
    sheet.settings[headOffset + 4] = neutralMicrotimeOverride * 256;
    sheet.apply();
    sheet.render(4600);
    check(sheet.midi.count == 4
        && sheet.midi.hits[0].offset == lookahead + Fixture::rate * 8 / 1000
        && sheet.midi.hits[1].offset == quarterOfBeat + lookahead
        && sheet.midi.hits[2].offset == 2 * quarterOfBeat + lookahead - Fixture::rate * 6 / 1000,
        "cell timing reaches the renderer and an explicit zero visit overrides it");
    check(sheet.midi.hits[0].note == f.midi.hits[0].note && sheet.midi.hits[2].note == f.midi.hits[2].note,
        "cell Microtime does not change MIDI pitch");

    Fixture cycle;
    cycle.settings[straightOffset] = 1;
    cycle.path(0, 0, 24, {0, 1, 2, 3});
    for (int g = 1; g < groups; ++g) cycle.path(0, g, 24, {});
    cycle.path(2, 0, 24, {});
    cycle.group(0, 2) = 3;
    cycle.path(timingPlane, 0, 24, {40, 41});
    cycle.pathRate(timingPlane, 0) = 0;
    cycle.settings[sliceOffset + 40] = 8 * 256;
    cycle.settings[sliceOffset + 41] = -6 * 256;
    cycle.settings[pathOffset(0, 0) + 6] |= neutralMicrotimeOverride * 256;
    cycle.apply();
    cycle.render(quarterOfBeat * 4 + lookahead + shift);
    check(cycle.midi.count == 5 && cycle.midi.hits[0].offset == lookahead + Fixture::rate * 8 / 1000
        && cycle.midi.hits[1].offset == quarterOfBeat + lookahead + Fixture::rate * 8 / 1000
        && cycle.midi.hits[2].offset == 2 * quarterOfBeat + lookahead
        && cycle.midi.hits[3].offset == 3 * quarterOfBeat + lookahead - Fixture::rate * 6 / 1000
        && cycle.midi.hits[4].offset == 4 * quarterOfBeat + lookahead + Fixture::rate * 8 / 1000,
        "Microtime runs its own cycle with a separate rate and honors a local visit override");
    check(cycle.display[displayTiming] != 0, "Microtime reports its own playhead");

    Fixture grid;
    grid.settings[straightOffset] = 0;
    grid.path(0, 0, 24, {0, 1, 2});
    for (int g = 1; g < groups; ++g) grid.path(0, g, 24, {});
    grid.path(2, 0, 24, {});
    grid.group(0, 2) = 2;
    grid.pathRate(0, 0) = (2 << 4) | 1;
    grid.apply();
    grid.render(Fixture::tickFrames * 100);
    check(grid.midi.count == 4 && grid.midi.hits[0].offset == 0
        && grid.midi.hits[1].offset == Fixture::tickFrames * 48
        && grid.midi.hits[2].offset > grid.midi.hits[1].offset
        && grid.midi.hits[3].offset == Fixture::tickFrames * 96,
        "1/8 quantization snaps the loop to the selected division without dropping crowded visits");
}

void bankControlsAndMix() {
    using namespace trkr;
    Fixture notes, cc;
    for (auto* fixture : {&notes, &cc}) {
        fixture->settings[straightOffset] = 0xffff;
        fixture->path(0, 0, 24, {0, 1, 2, 3});
        fixture->path(0, 1, 24, {4, 5, 6, 7});
        for (int g = 0; g < groups; ++g) fixture->path(2, g, 24, {});
        for (int g = 2; g < groups; ++g) fixture->path(0, g, 24, {});
    }
    cc.path(1, 0, 24, {});
    cc.cell(0, 0) = 80;
    cc.cell(1, 0) = 31;
    cc.settings[gateOffset + 1] = 0;
    cc.apply();
    notes.apply();
    std::array<int, groups> numbers {12, 13, -1, -1};
    cc.engine.setBankControls(2, numbers.data(), true, false, 1, 100);
    cc.render(1);
    check(cc.midi.count == 2 && cc.midi.hits[0].channel == 18 && cc.midi.hits[0].note == 12
        && cc.midi.hits[0].velocity == 80 && cc.midi.hits[1].note == 44 && cc.midi.hits[1].velocity == 31,
        "the enabled CC lane sends a bank-channel MSB and LSB from the value and fine grids");
    check(!cc.audible(), "a CC bank never launches a voice");
    cc.tick(24);
    check(cc.midi.count == 0 && cc.position(0, 0) == 1 && cc.position(0, 1) == 4,
        "CC rests hold the previous value and a paused lane keeps its position");
    notes.tick(48);
    check(notes.position(0, 0) == 2 && notes.position(0, 1) == 6,
        "the sound bank advances independently of the control bank");

    Fixture glide;
    glide.settings[straightOffset] = 0xffff;
    glide.path(0, 0, 24, {0, 1, 2});
    glide.path(2, 0, 24, {});
    glide.cell(0, 0) = 20;
    glide.cell(0, 1) = 100;
    glide.settings[gateOffset + 2] = 0;
    glide.apply();
    glide.engine.setBankControls(0, numbers.data(), false, true, 1, 100);
    glide.tick(0);
    check(glide.midi.count == 1 && glide.midi.hits[0].velocity == 20, "CC glide starts with the first value");
    glide.tick(36);
    check(glide.midi.count > 0 && glide.midi.hits[glide.midi.count - 1].velocity > 20
        && glide.midi.hits[glide.midi.count - 1].velocity < 100, "CC glide traverses intermediate values");
    glide.tick(48);
    check(glide.midi.count > 0 && glide.midi.hits[glide.midi.count - 1].velocity == 100,
        "CC glide reaches its target at the next rest");

    Fixture reference, first, second;
    for (auto* fixture : {&reference, &first, &second}) {
        fixture->group(0, 0) = 6;
        fixture->engine.swapSample(0, new Sample {Fixture::rate, std::vector<int16_t>(4096, 24000)});
        fixture->apply();
    }
    std::array<float, blockFrames * 2> mix {};
    std::array<int16_t, blockFrames * 2> stereo {};
    reference.render(blockFrames, false, 1);
    auto collect = [&](Fixture& f, int pad) {
        f.engine.render(stereo.data(), blockFrames, false, pad, false, f.display.data(), f.midi,
            0, 0, nullptr, mix.data());
    };
    collect(first, 1);
    for (int channel = 0; channel < 2; ++channel) {
        float peak = 0;
        for (int frame = 0; frame < blockFrames; ++frame)
            peak = std::max(peak, std::abs(mix[2 * frame + channel]));
        int shown = (first.display[displayBankPeak] >> (16 * channel)) & 0xffff;
        check(shown > 0 && shown == int(std::min(1.f, peak) * 32767.f), "bank meter follows post-fader stereo");
    }
    first.engine.finishBankMix(mix.data(), stereo.data(), blockFrames);
    check(std::equal(stereo.begin(), stereo.end(), reference.pcm.begin()),
        "one bank through the shared output matches the unbanked renderer");
    collect(second, 1);
    auto oneBank = mix;
    Fixture third;
    third.group(0, 0) = 6;
    third.engine.swapSample(0, new Sample {Fixture::rate, std::vector<int16_t>(4096, 24000)});
    third.apply();
    collect(third, 1);
    check(std::any_of(oneBank.begin(), oneBank.end(), [](float sample) { return sample != 0; }),
        "bank render produces a signal before shared output");
    for (int i = 0; i < int(mix.size()); ++i)
        check(std::abs(mix[i] - 2 * oneBank[i]) < 1.e-6f, "both banks add to a common mix buffer");
    mix[0] = 1.5f;
    mix[1] = -.25f;
    mix[2] = .5f;
    first.engine.finishBankMix(mix.data(), stereo.data(), blockFrames);
    check(stereo[0] == 19660 && stereo[1] == -6553 && stereo[2] == 10922
        && std::all_of(mix.begin(), mix.end(), [](float sample) { return sample == 0; }),
        "ROUT output shapes each channel independently after summing, with no gain recovery on the following frame");
}

void filterLockGlides() {
    using namespace trkr;
    constexpr int from = 200, to = 3200;
    for (bool glide : {false, true}) {
        Fixture f;
        f.path(0, 0, 24, {0, 1, 2, 3});
        for (int g = 1; g < groups; ++g) f.path(0, g, 24, {});
        f.patch(0, 0, AmpSustain) = 100;
        f.patch(0, 0, Gate) = 500;
        for (int rest : {1, 2, 3}) f.settings[gateOffset + rest] = 0;
        f.settings[lockCountOffset] = 2;
        f.settings[lockOffset] = Cutoff;
        f.settings[lockOffset + 1] = from + (glide ? lockGlideEncoding : 0);
        f.settings[lockOffset + 2] = 2 * lockFields + Cutoff;
        f.settings[lockOffset + 3] = to;
        f.apply();
        auto hz = [&] { return int(f.display[displayFilter] >> 16) & 0xffff; };
        f.tick(0);
        check(std::abs(hz() - from) < 2, "step and glide start at the first lock's cutoff");
        f.tick(12);
        check(std::abs(hz() - (glide ? 400 : from)) < 14, "cutoff glide progresses in octaves");
        int beforePause = hz();
        f.render(160, false);
        check(std::abs(hz() - beforePause) < 14, "the head's pause freezes the sweep");
        f.tick(24);
        check(std::abs(hz() - (glide ? 800 : from)) < 16, "a glide passes through a rest on the pitch path");
        f.tick(36);
        check(std::abs(hz() - (glide ? 1600 : from)) < 25, "the held note continues gliding after the rest");
        f.tick(48);
        check(std::abs(hz() - (glide ? to : from)) < 3, "the glide reaches the second lock even on a rest");
    }
}

void outputHighPass() {
    using namespace trkr;
    constexpr int cutoff = 100;
    constexpr double tau = 6.283185307179586;
    for (int rate : {48000, 96000}) {
        auto measure = [&](int hz) {
            OutputHighPass filter;
            filter.prepare(rate);
            filter.setCutoff(cutoff);
            double dry = 0, wet = 0;
            for (int frame = 0; frame < rate; ++frame) {
                float left = float(.5 * std::sin(tau * hz * frame / rate)), right = 0;
                const float input = left;
                filter.process(left, right);
                check(right == 0.f, "the output high-pass keeps stereo channels independent");
                if (frame >= rate / 2) {
                    dry += input * input;
                    wet += left * left;
                }
            }
            return 10 * std::log10(wet / dry);
        };
        check(std::abs(measure(25) + 24.1) < .2, "the final high-pass removes two octaves of low-end energy");
        check(std::abs(measure(cutoff) + 3.01) < .1, "a Butterworth high-pass is -3 dB at its cutoff");
        check(std::abs(measure(1000)) < .05, "the final high-pass has a flat passband");

        Fixture dry(rate), filtered(rate);
        for (auto* f : {&dry, &filtered}) {
            f->group(0, 0) = 6;
            f->patch(0, 6, Gate) = 2000;
            auto* sample = new Sample {rate, std::vector<int16_t>(2 * rate, 12000)};
            f->engine.swapSample(0, sample);
            f->apply();
        }
        filtered.engine.setOutputHighPass(cutoff);
        for (int elapsed = 0; elapsed < rate / 4; elapsed += blockFrames) {
            dry.render(blockFrames, false, elapsed == 0 ? 1 : 0);
            filtered.render(blockFrames, false, elapsed == 0 ? 1 : 0);
        }
        check(std::abs(dry.pcm.back()) > 100 && std::abs(filtered.pcm.back()) <= 1,
            "the engine applies the high-pass to the final stereo PCM");
        filtered.engine.setOutputHighPass(0);
        for (int elapsed = 0; elapsed < rate / 4; elapsed += blockFrames) {
            dry.render(blockFrames, false);
            filtered.render(blockFrames, false);
        }
        check(dry.pcm == filtered.pcm, "bypassing the master filter returns to bit-identical PCM");
        for (auto* f : {&dry, &filtered}) delete f->engine.swapSample(0, nullptr);
    }
}

void patternWideLockGlides() {
    using namespace trkr;
    for (auto mode : {0, lockGlideAllFlag, lockGlideAllFlag | lockBypassFlag}) {
        Fixture f;
        // Only head A has two matching cutoffs on its pitch path. Head B
        // visits its starting cell twice and has a second cutoff off-path.
        f.path(0, 0, 24, {0, 1, 2, 3});
        f.path(0, 1, 24, {4, 5, 4, 6});
        for (int g = 2; g < groups; ++g) f.path(0, g, 24, {});
        for (int g = 0; g < 2; ++g) {
            f.patch(g, 0, AmpSustain) = 100;
            f.patch(g, 0, Gate) = 1600;
            f.patch(g, 0, Cutoff) = 2000;
            f.cell(2, g) = 100;
        }
        for (int rest : {1, 2, 3, 5, 6}) f.settings[gateOffset + rest] = 0;
        const int locks[][2] = {
            {Cutoff, 200}, {2 * lockFields + Cutoff, 3200},
            {(cells + 4) * lockFields + Cutoff, 350},
            {(cells + 5) * lockFields + Resonance, 80},
            {(cells + 7) * lockFields + Cutoff, 6000}
        };
        f.settings[lockBypassOffset] = mode;
        f.settings[lockCountOffset] = int(sizeof(locks) / sizeof(*locks));
        for (int i = 0; i < f.settings[lockCountOffset]; ++i) {
            f.settings[lockOffset + 2 * i] = locks[i][0];
            f.settings[lockOffset + 2 * i + 1] = locks[i][1];
        }

        f.apply();
        const bool bypassed = (mode & lockBypassFlag) != 0;
        const bool glides = mode == lockGlideAllFlag;
        auto hz = [&](int group) { return int(f.display[displayFilter + group * displayFilterWords] >> 16) & 0xffff; };
        f.tick(24);
        check(std::abs(hz(0) - (glides ? 800 : bypassed ? 2000 : 200)) < 14,
            "pattern-wide mode glides unmarked cutoffs across a rest and bypass overrides it");
        check(std::abs(hz(1) - (bypassed ? 2000 : 350)) < 2,
            "a different parameter or a lock outside the path never supplies a destination");
        f.tick(48);
        check(std::abs(hz(0) - (glides ? 3200 : bypassed ? 2000 : 200)) < 3,
            "pattern-wide mode reaches a destination on a rest");
        f.tick(72);
        check(std::abs(hz(0) - (glides ? 800 : bypassed ? 2000 : 200)) < 15,
            "pattern-wide mode glides back to the first lock through the loop");
        if (glides) {
            const int before = hz(0);
            f.settings[lockBypassOffset] = 0;
            f.apply();
            f.tick(80);
            check(std::abs(hz(0) - before) < 12, "disabling pattern-wide mode holds the current cutoff until the next note");
        }
    }
}

void headMeters() {
    using namespace trkr;
    Fixture reference(48000), meters(48000);
    const int models[] = {0, grainModel, weaveModel, wavesetModel};
    std::array<bool, groups> sawScope {}, sawPosition {};
    for (auto* f : {&reference, &meters}) {
        for (int g = 0; g < groups; ++g) {
            f->group(g, 0) = models[g];
            if (g == 0) continue;
            auto* sample = new Sample {48000, std::vector<int16_t>(96000)};
            for (int i = 0; i < int(sample->stereo.size()) / 2; ++i) {
                int value = i % 96 < 48 ? 8000 : -8000;
                sample->stereo[2 * i] = value;
                sample->stereo[2 * i + 1] = value / 2;
            }
            sample->analyzeWavesets();
            sample->prepareMeterWaveform();
            f->engine.swapSample(g, sample);
        }
        f->apply();
    }
    std::array<int64_t, meterWords> readout {};
    std::array<int16_t, 2 * blockFrames> pcm {};
    for (int block = 0; block < 10; ++block) {
        const int pads = block == 0 ? 15 : 0;
        reference.render(blockFrames, false, pads);
        meters.engine.render(pcm.data(), blockFrames, false, pads, false, meters.display.data(), meters.midi, 0, 0, readout.data());
        check(std::equal(pcm.begin(), pcm.end(), reference.pcm.begin()), "head meters leave playback PCM identical");
        for (int g = 0; g < groups; ++g) {
            const auto* head = readout.data() + g * meterHeadWords;
            sawScope[g] |= std::any_of(head + meterScope, head + meterWave, [](int64_t point) { return point != 0; });
            const auto* fragments = head + meterVoices + 1;
            sawPosition[g] |= std::any_of(fragments, fragments + meterFragments, [](int64_t point) { return point != 0; });
        }
    }
    for (int g = 0; g < groups; ++g) {
        const auto* head = readout.data() + g * meterHeadWords;
        check(head[0] != 0 && head[1] != 0, "active strip has peak and RMS levels");
        check(sawScope[g], "active strip has a stereo scope trace");
        if (g > 0) {
            check(uint32_t(head[2]) == 48000 && head[meterWave] != 0, "sample strip has its source waveform");
            check(sawPosition[g], "sample voice reports native read positions");
        }
    }
    meters.engine.setMixer(1 << 1, 0);
    for (int i = 0; i < 10; ++i)
        meters.engine.render(pcm.data(), blockFrames, false, 0, false, meters.display.data(), meters.midi, 0, 0, readout.data());
    const auto* muted = readout.data() + meterHeadWords;
    check(std::all_of(muted + meterScope, muted + meterWave, [](int64_t point) { return point == 0; }),
        "muting a strip silences its post-fader scope");
    for (auto* f : {&reference, &meters})
        for (int g = 1; g < groups; ++g) delete f->engine.swapSample(g, nullptr);
}

void stolenVoiceFade() {
    using namespace trkr;
    for (int rate : {48000, 96000}) {
        Fixture f(rate);
        constexpr int preview = groups * cells + 1;
        int fade = rate / 250;
        f.group(0, 0) = sliceModel;
        auto* sample = new Sample {rate, std::vector<int16_t>(rate, 12000)};
        f.engine.swapSample(0, sample);
        f.apply();
        f.render(fade, false, 0, false, preview);
        int one = f.pcm[f.pcm.size() - 2];
        f.render(fade, false, 0, false, preview);
        int two = f.pcm[f.pcm.size() - 2];
        check(one > 500 && std::abs(beforeOutput(two) - 2 * beforeOutput(one)) < 4, "two held notes use both regular voices");
        f.render(fade + 1, false, 0, false, preview);
        check(std::abs(f.pcm[0] - two) <= 2, "a steal preserves the outgoing signal at the first sample");
        check(beforeOutput(f.pcm[2 * (fade / 2)]) > beforeOutput(two) + beforeOutput(one) / 3, "the new note starts while the stolen note fades");
        check(std::abs(f.pcm[2 * fade] - two) <= 2, "the stolen note is gone after four milliseconds");

        // Fill the fade pool with closely spaced retriggers and verify there are no abrupt steps.
        for (int trigger = 0; trigger < 8; ++trigger) {
            const int prior = f.pcm[f.pcm.size() - 2];
            f.render(fade / 8, false, 0, false, preview);
            check(std::abs(f.pcm[0] - prior) <= 100, "reusing a fade slot during a burst preserves its boundary");
        }
        delete f.engine.swapSample(0, nullptr);
        f.render(fade * 2, false);
        check(f.pcm[f.pcm.size() - 2] == 0, "unbinding a sample during steals clears its voices safely");
    }
}

void clipboardGapPlayback() {
    Fixture f;
    f.group(0, 2) = 2;
    f.path(0, 0, 24, {3, 7});
    f.path(1, 0, 24, {});
    f.path(2, 0, 24, {});
    f.path(3, 0, 24, {});
    f.cell(1, 0) = 0;
    f.cell(2, 0) = 0;
    f.cell(3, 0) = 2;
    f.apply();
    f.tick(0);
    check(f.midi.count == 1 && f.midi.hits[0].note == f.cell(0, 3) && f.midi.hits[0].velocity == 100,
        "empty modulation lanes use neutral Velocity and Chance");
    f.tick(23);
    check(f.midi.count == 0, "an empty FX lane schedules no repeats");
    f.tick(24);
    check(f.midi.count == 1 && f.midi.hits[0].note == f.cell(0, 7),
        "the next visit plays after the first visit's dwell regardless of the gap");

    f.path(0, 0, 24, {});
    f.apply();
    f.tick(96);
    check(f.midi.count == 0, "an empty Pitch head stops triggering the sequencer");
    f.render(1, false, 1);
    check(f.midi.count == 0, "a pad cannot trigger the stale cell of an empty head");
    f.render(1, false, 0, false, 4);
    check(f.midi.count == 1 && f.midi.hits[0].note == f.cell(0, 3),
        "an explicit cell preview still works on an empty head");
}

void fullNoiseVoices() {
    using namespace trkr;
    using namespace s3g_thru_noise;
    std::array<int, fields> words {};
    for (int i = 0; i < fields; ++i) words[i] = int(std::lround(defaults[i] * fullNoiseScale(i)));
    words[count] = 320;
    words[style] = 2;
    words[motion_rate] = 37;
    words[s3g_thru_noise::rate] = 8700;
    words[size] = 625;
    words[repeat] = 4;
    words[bands + 2] = -62;
    auto reference = Config {};
    reference.v[count] = 32;
    reference.v[style] = 2;
    reference.v[motion_rate] = .37f;
    reference.v[s3g_thru_noise::rate] = 870;
    reference.v[size] = 6.25f;
    reference.v[repeat] = 4;
    reference.v[bands + 2] = -.62f;
    for (int kind = 0; kind < 7; ++kind) {
        words[type] = kind;
        reference.v[type] = float(kind);
        check(fullNoiseConfig(words.data()).v == reference.v, "NOISE FULL stores each parameter with Thru units");
        for (int sr : {48000, 96000}) {
            Instrument upstream;
            upstream.identity = 589;
            upstream.setPatchRange(0, 0);
            std::array<Config, 4> patches {reference};
            FullNoiseVoice voice;
            constexpr float note = 130.81278265f;
            voice.start(words.data(), upstream.identity, note, sr);
            bool audible = false;
            for (int frame = 0; frame < 4096; ++frame) {
                auto rendered = voice.tick(note, sr);
                check(rendered == upstream.tick(patches, 0.f, note, sr),
                    "each NOISE FULL type matches a fixed Thru lane sample for sample");
                audible |= rendered[0] != 0 || rendered[1] != 0;
            }
            check(audible, "each NOISE FULL type produces audio");
        }
    }
    customizeNoiseGrid(words.data());
    check(words[style] == 3 && words[ratios + 31] == 4484 && words[bands + 2] == -62,
        "customizing a band starts from the resolved spacing and preserves signed levels");

    Fixture f;
    words[type] = 0;
    f.group(0, 0) = fullNoiseModel;
    std::copy(words.begin(), words.end(), f.settings.begin() + fullNoisePatchOffset(0) + voiceWords);
    f.apply();
    f.render(800, false, 1);
    check(f.audible(), "a headed NOISE FULL voice plays without a sample");
    Fixture locked;
    locked.settings = f.settings;
    locked.settings[lockCountOffset] = 1;
    locked.settings[lockOffset] = fullNoiseField + level;
    locked.settings[lockOffset + 1] = 0;
    locked.apply();
    locked.render(800, false, 1);
    check(!locked.audible(), "the noise engine reads its cell locks");
    Fixture alternate;
    alternate.engine.setMixer((1 << 2) | (1 << 3), 0);
    alternate.settings[gateOffset] = alternate.settings[gateOffset + 1] = alternate.settings[gateOffset + 9] = 0;
    alternate.path(0, 0, 24, {0, 9});
    alternate.path(0, 1, 24, {1, 9});
    alternate.settings[collisionOffset + 1] = fullNoiseModel;
    alternate.settings[collisionOffset + collisionHeader + AmpAttack] = 1;
    alternate.settings[collisionOffset + collisionHeader + AmpSustain] = 100;
    alternate.settings[collisionOffset + collisionHeader + Gate] = 500;
    alternate.settings[collisionOffset + collisionHeader + Cutoff] = 18000;
    alternate.settings[collisionPairOffset + 1] = 100;
    std::copy(words.begin(), words.end(), alternate.settings.begin() + collisionNoiseOffset);
    alternate.apply();
    alternate.tick(24);
    alternate.render(600);
    check(alternate.audible() && (alternate.display[displayCollision] & 1),
        "a NOISE FULL collision uses its own patch and needs no WAV");
}

void presetAudition() {
    Fixture f;
    f.group(0, 2) = 2;
    f.cell(2, 1) = 0;
    f.engine.setMixer(1, 0);
    f.apply();
    std::array<int, trkr::voiceWords + trkr::synthesisWords> patch {};
    std::copy_n(&f.patch(0, 0, 0), trkr::voiceWords, patch.begin());
    for (int synth = 0; synth < 3; ++synth) {
        f.engine.previewPreset(0, 1, synth, 2, 8, 0, patch.data());
        f.render(96, false);
        check(f.audible() && f.midi.count == 0 && f.position(0, 0) == 0,
            "browser synth auditions use a separate audio voice with no MIDI or path advance");
    }
    f.engine.previewPreset(-1, 0, 0, 0, 0, 0, nullptr);
    f.render(192, false);
    check(f.pcm.back() == 0, "leaving the browser stops audition with a short release");
    f.render(1, true);
    check(!f.audible() && f.midi.count == 1 && f.midi.hits[0].note == 48,
        "preset audition leaves the sequencer routing and patch active");

    std::copy_n(&f.patch(0, trkr::sliceModel, 0), trkr::voiceWords, patch.begin());
    const auto sliceControls = trkr::sampleEngineLayout(trkr::sliceModel);
    std::copy_n(trkr::sampleEngineDefaults.begin() + sliceControls.first, sliceControls.words, patch.begin() + trkr::voiceWords);
    auto* wave = new trkr::Sample {Fixture::rate, std::vector<int16_t>(512, 12000), {0, 12}};
    f.engine.swapSample(0, wave);
    f.engine.previewPreset(0, trkr::sliceModel, 0, trkr::sliceMode, 4, 0, patch.data());
    f.render(32, false);
    check(f.pcm.back() != 0, "equal preset can ignore an existing WAV cue map");
    f.engine.previewPreset(0, trkr::sliceModel, 0, trkr::sliceMode, 4, 12, patch.data());
    f.render(32, false);
    check(f.audible() && f.pcm.back() == 0, "cue audition ends at the next embedded marker");
    delete f.engine.swapSample(0, nullptr);
    f.render(96, false);
    check(!f.audible(), "replacing a WAV clears its preview voice");
}

void fullFmVoices() {
    using namespace trkr;
    using namespace s3g_thru_fm;
    FullFmWords words {
        1, -125, 83, 67, 2, 14142, 415, 28, 72125, 230, 95, 100, 13200, 25, 12,
        900, 130, -70, 35, 30, 45, 140, 67, -30, 5, 130, 25, 0, 20, 180, 48, 2
    };
    Config reference;
    reference.v = {1, -12.5f, 83, 67, 2, 1.4142f, 4.15f, 28, 7.2125f, 2.30f, 9.5f, 100, 13200, 25, 12,
        900, 130, -7, 35, 30, 45, 140, 67, -30, 5, 130, 25, 0, 20, 180, 48, 2};
    check(fullFmConfig(words.data()).v == reference.v, "Full FM preserves Thru parameter order, precision and units");
    for (int rate : {48000, 96000}) {
        Instrument upstream;
        upstream.identity = 52;
        upstream.setPatchRange(0, 0);
        std::array<Config, 4> patches {};
        patches[0] = reference;
        FullFmVoice voice;
        voice.start(words.data(), upstream.identity);
        for (int frame = 0; frame < 4096; ++frame)
            check(voice.tick(261.625565f, rate) == upstream.tick(patches, 0.f, 261.625565f, rate),
                "each TRKR Full FM voice matches a fixed Thru lane sample for sample");
    }

    std::vector<int16_t> percussion;
    for (bool synthBank : {false, true}) {
        auto lane = std::make_unique<Fixture>(), audition = std::make_unique<Fixture>();
        std::array<int, groups> controllers {};
        for (auto* f : {lane.get(), audition.get()}) {
            f->settings[synthesisOffset] = int(Synthesis::FullFm);
            std::copy(words.begin(), words.end(), f->settings.begin() + fullFmPatchOffset(0, 0));
            f->cell(1, 0) = 112;
            f->engine.setBankControls(-1, controllers.data(), false, false, 15, 100, synthBank);
            f->apply();
        }
        std::array<int, voiceWords + fullFmWords> request;
        std::copy_n(lane->settings.data() + voiceOffset, voiceWords, request.begin());
        std::copy(words.begin(), words.end(), request.begin() + voiceWords);
        audition->engine.setMixer(15, 0);
        audition->engine.previewPreset(0, 0, int(Synthesis::FullFm), 0, 8, -1, request.data());
        audition->render(512, false);
        lane->render(512, false, 1);
        check(lane->audible() && audition->pcm == lane->pcm,
            "preset audition matches a centered lane at the same strike while bypassing lane mutes");
        if (synthBank) check(lane->pcm != percussion, "bank role selects the excitation independently of pitch mode");
        else percussion = lane->pcm;
    }

    Fixture active;
    active.settings[synthesisOffset + 1] = int(Synthesis::FullFm);
    std::copy(words.begin(), words.end(), active.settings.begin() + fullFmPatchOffset(1, 0));
    active.group(1, 2) = 3;
    active.settings[lockCountOffset] = 1;
    active.settings[lockOffset] = (cells + 1) * lockFields + fullFmField + level;
    active.settings[lockOffset + 1] = 0;
    active.apply();
    active.render(512, false, 2, true);
    check(!active.audible() && active.midi.count == 1,
        "a Full FM cell level lock reaches the actual synth without changing MIDI");
    active.settings[lockCountOffset] = 0;
    active.apply();
    active.render(512, false, 2, true);
    check(active.audible() && active.midi.count == 1 && active.midi.hits[0].channel == 1,
        "clearing the lock plays the independent Full FM patch through the configured route");
}

void fullResonVoices() {
    using namespace trkr;
    using namespace s3g_thru_reson;
    const std::array<int, fullResonWords> words {
        1, -125, 83, 67, 4, 950, 73, 28, 125, 72, 36, -70, 35, 30, 140, 67,
        21, 80, 23, 52, 24, 30, 95, 748, 12, 35, -23, 37, 120, 10500, 72, -55, 0
    };
    Config reference;
    reference.v = {
        1, -12.5f, 83, 67, 4, 950, 73, 28, 1.25f, 72, 36, -7, 35, 30, 140, 67,
        21, 80, 2.3f, 52, 24, 30, 9.5f, 748, 12, 35, -23, 37, 120, 10500, 72, -5.5f
    };
    check(fullResonConfig(words.data()).v == reference.v, "Full RESON preserves Thru parameter precision and units");
    for (int rate : {48000, 96000}) {
        Instrument upstream;
        upstream.identity = 39;
        upstream.setPatchRange(0, 0);
        std::array<Config, 4> patches {};
        patches[0] = reference;
        FullResonVoice voice;
        voice.start(words.data(), upstream.identity);
        for (int i = 0; i < 4096; ++i)
            check(voice.tick(220.f, rate) == upstream.tick(patches, 0.f, 220.f, rate),
                "a TRKR Full RESON voice matches a fixed Thru lane sample for sample");
    }

    Fixture head;
    head.settings[synthesisOffset + 2] = int(Synthesis::FullReson);
    std::copy(words.begin(), words.end(), head.settings.begin() + fullResonPatchOffset(2, 0));
    head.group(2, 2) = 3;
    head.settings[lockCountOffset] = 1;
    head.settings[lockOffset] = (2 * cells + 2) * lockFields + fullResonField + level;
    head.settings[lockOffset + 1] = 0;
    head.apply();
    head.render(320, false, 4);
    check(!head.audible() && head.midi.count == 1 && head.midi.hits[0].channel == 2,
        "Full RESON cell parameter locks reach the held patch and preserve MIDI");
    head.settings[lockCountOffset] = 0;
    head.apply();
    head.render(320, false, 4);
    check(head.audible(), "clearing a Full RESON lock restores the head's independent patch");

    auto energy = [&](int density) {
        Fixture f;
        f.settings[synthesisOffset] = int(Synthesis::FullReson);
        auto* patch = f.settings.data() + fullResonPatchOffset(0, 0);
        std::copy(words.begin(), words.end(), patch);
        patch[mode] = 0;
        patch[output] = 120;
        patch[level] = 100;
        patch[punch] = 80;
        patch[fields] = density;
        f.patch(0, 0, AmpSustain) = 100;
        f.patch(0, 0, Gate) = 3000;
        f.cell(1, 0) = 127;
        f.apply();
        f.render(200, false, 1);
        f.render(1600, false, 1);
        double total = 0;
        for (int sample : f.pcm) total += double(sample) * sample;
        return total;
    };
    const double open = energy(0), compressed = energy(100);
    check(open > 0 && compressed < open * .95, "Full RESON Density compresses overlapping notes on the head");
}

void fullTableVoices() {
    using namespace trkr;
    using namespace s3g_thru_table;
    std::array<int, fullTableWords> words {
        0, -125, 74, 85, 1, 960, 20, 18, 3, 372, 84, 21, 13240, 33, 127, 751, 66, 237, 74, 49, 2345,
        5, 4, 38, 7, 73, 27, 27125, 55, 117, -84, 366, -40, 711, 30, 45, 802, 3, 75, 21
    };
    Config reference;
    reference.v = {
        0, -12.5f, 74, 85, 1, 960, 20, 18, 3, 37.2f, 8.4f, 21, 13240, 33, 12.7f, 75.1f, 66, 2.37f, 74, 49, 2345,
        5, 4, 38, 7, 73, 27, 2.7125f, 55, 11.7f, -8.4f, 36.6f, -40, 71.1f, 30, 45, 80.2f, 3, 75, 21
    };
    for (int variant : {0, 1, 2}) {
        words[type] = variant;
        reference.v[type] = float(variant);
        check(fullTableConfig(words.data()).v == reference.v, "Full TABLE preserves the Thru parameter order and precision");
        for (int rate : {48000, 96000}) {
            Instrument upstream;
            upstream.prepare();
            upstream.identity = 31;
            upstream.setPatchRange(0, 0);
            std::array<Config, 4> patches {};
            patches[0] = reference;
            FullTableVoice voice;
            voice.start(words.data(), upstream.identity);
            float energy = 0.f;
            for (int i = 0; i < 4096; ++i) {
                const auto actual = voice.tick(220.f, rate);
                energy += std::abs(actual[0]) + std::abs(actual[1]);
                check(actual == upstream.tick(patches, 0.f, 220.f, rate),
                    "each Full TABLE variant matches a fixed Thru lane sample for sample");
            }
            check(energy > .01f, "each tested Full TABLE variant generates audio");
        }
    }
    for (int recipe = 0; recipe < 6; ++recipe) {
        auto patched = words;
        Config expected = fullTableConfig(words.data());
        start(expected, recipe);
        applyTableDrumStart(patched.data(), recipe);
        check(fullTableConfig(patched.data()).v == expected.v, "drum recipe loads and preserves unrelated parameters");
    }

    auto render = [&](bool startLock, bool expandedRecipe) {
        Fixture f;
        auto* patch = f.settings.data() + fullTablePatchOffset(1, 0);
        std::copy(words.begin(), words.end(), patch);
        patch[type] = 0;
        patch[art] = 0;
        f.settings[synthesisOffset + 1] = int(Synthesis::FullTable);
        if (startLock) {
            const int key = (cells + 1) * lockFields + fullTableField;
            f.settings[lockCountOffset] = 2;
            f.settings[lockOffset] = key + model;
            f.settings[lockOffset + 1] = 3;
            f.settings[lockOffset + 2] = key + bank_a;
            f.settings[lockOffset + 3] = 5;
        } else if (expandedRecipe) {
            applyTableDrumStart(patch, 3);
            patch[bank_a] = 5;
        }
        f.apply();
        f.render(1000, false, 2);
        return f.pcm;
    };
    const auto locked = render(true, false);
    check(locked == render(false, true) && locked != render(false, false),
        "a cell's Drum Start loads the recipe before its explicit oscillator override");
}

void samplePhraseEngines() {
    using namespace trkr;
    constexpr int regionFrames = 1024;
    auto markedWave = [&] {
        auto* sample = new Sample {Fixture::rate, std::vector<int16_t>(4 * regionFrames, -8000), {0, regionFrames}};
        std::fill_n(sample->stereo.begin(), 2 * regionFrames, 10000);
        return sample;
    };
    Fixture cuts;
    cuts.group(0, 0) = cutModel;
    cuts.patch(0, cutModel, voiceWords + 1) = 2;
    cuts.engine.swapSample(0, markedWave());
    cuts.apply();
    for (int expected : {1, 1, -1, -1, 1}) {
        cuts.render(64, false, 1);
        check(cuts.pcm.back() * expected > 0, "Cut-Ups follow the WAV marker order and repeat count");
        cuts.render(regionFrames, false);
    }
    cuts.settings[lockCountOffset] = 1;
    cuts.settings[lockOffset] = cutField;
    cuts.settings[lockOffset + 1] = 1;
    cuts.apply();
    cuts.render(64, false, 0, false, 1);
    check(cuts.pcm.back() < 0, "Cut-Ups order lock changes an addressed trig");
    cuts.render(regionFrames, false);
    cuts.group(0, 4) = sliceMode;
    cuts.settings[sliceOffset] = 0;
    cuts.apply();
    cuts.render(64, false, 1);
    check(cuts.pcm.back() > 0, "SLICE mode addresses a specific cut regardless of the running order");

    for (int model : {textureModel, grainModel, weaveModel}) {
        Fixture layers;
        layers.group(0, 0) = model;
        layers.group(0, 2) = 3;
        layers.group(0, 4) = sliceMode;
        layers.settings[sliceOffset] = 1;
        layers.engine.swapSample(0, markedWave());
        layers.apply();
        layers.render(256, false, 1);
        check(layers.audible() && layers.midi.count == 1 && layers.midi.hits[0].note == 49,
            "sample layers start from the cell's cue and preserve the head's MIDI routing");
        check(std::none_of(layers.pcm.begin(), layers.pcm.end(), [](int16_t p) { return p > 0; }),
            "layer readers stay inside the addressed stereo region");
        auto* old = layers.engine.swapSample(0, nullptr);
        delete old;
        layers.render(256, false);
        check(!layers.audible(), "unloading a WAV clears all overlapping readers before releasing the source");
    }
    Fixture overlap;
    overlap.group(0, 0) = weaveModel;
    overlap.engine.swapSample(0, new Sample {Fixture::rate, std::vector<int16_t>(19200, 10000)});
    overlap.apply();
    overlap.render(128, false, 1);
    int first = overlap.pcm.back();
    overlap.render(128, false, 1);
    check(first > 0 && overlap.pcm.back() > first * 3 / 2, "two Weave notes can sound at once on a head");
}

void grainCloudControls() {
    using namespace trkr;
    auto cloud = [](int window, int pitch, int reverse, bool lock, int process = 0, int position = 50) {
        constexpr int rate = 48000;
        auto fixture = std::make_unique<Fixture>(rate);
        auto& f = *fixture;
        f.group(0, 0) = grainModel;
        f.patch(0, grainModel, Gate) = 1000;
        f.patch(0, grainModel, voiceWords) = 1; // Freeze at the middle of the WAV.
        f.patch(0, grainModel, voiceWords + 1) = 50;
        f.patch(0, grainModel, voiceWords + 2) = 1;
        auto options = grainDefaults;
        options[GrainWindow] = window;
        options[GrainPitch] = pitch;
        options[GrainReverse] = lock ? 0 : reverse;
        options[GrainProcess] = process;
        options[GrainAmount] = 100;
        options[GrainRegions] = 4;
        options[GrainPosition] = position;
        options[GrainField] = position == 50 ? 100 : 25;
        std::copy(options.begin(), options.end(), f.settings.begin() + grainControlsOffset);
        if (lock) {
            f.settings[lockCountOffset] = 1;
            f.settings[lockOffset] = grainControlsField + GrainReverse;
            f.settings[lockOffset + 1] = reverse;
        }
        constexpr int frames = 16000;
        auto* sample = new Sample {rate, std::vector<int16_t>(2 * frames)};
        for (int i = 0; i < frames; ++i) {
            const auto value = int16_t(3000 + i / 2);
            sample->stereo[2 * i] = sample->stereo[2 * i + 1] = value;
        }
        f.engine.swapSample(0, sample);
        f.apply();
        f.render(2400, false, 0, false, 1);
        return f.pcm;
    };
    std::array<std::vector<int16_t>, 6> windows;
    for (int window = 0; window < int(windows.size()); ++window) {
        windows[window] = cloud(window, 100, 0, false);
        check(windows[window][0] == 0 && windows[window][2400] > 0 && windows[window].back() == 0,
            "each window opens and closes smoothly");
        for (int other = 0; other < window; ++other)
            check(windows[window] != windows[other], "each grain window has a distinct shape");
    }
    auto reverse = cloud(2, 100, 100, false);
    check(reverse[2400] + 80 < windows[2][2400], "reverse grains read backward from the same position");
    check(reverse == cloud(2, 100, 100, true), "grain reversal locks reach the same DSP as the head controls");
    check(cloud(2, 200, 0, false)[2400] > windows[2][2400] + 40, "pitch ratio changes the source read speed");
    check(cloud(2, 100, 0, false, 4)[2400] + 240 < windows[2][2400],
        "Sorter starts at the least energetic source region");
    check(cloud(2, 100, 0, false, 0, 0)[2400] + 500 < cloud(2, 100, 0, false, 0, 100)[2400],
        "Position moves the active Field from one end of the sample to the other");
}

void weaveLayerControls() {
    using namespace trkr;
    auto weave = [](int shape, int reverse, bool locked, int edge = 120, int position = 50, bool preset = false) {
        constexpr int rate = 48000, frames = 32000;
        auto fixture = std::make_unique<Fixture>(rate);
        auto& f = *fixture;
        f.group(0, 0) = weaveModel;
        f.patch(0, weaveModel, Gate) = 1000;
        f.patch(0, weaveModel, voiceWords) = 1; // Freeze at the center of the field.
        f.patch(0, weaveModel, voiceWords + 1) = 250;
        f.patch(0, weaveModel, voiceWords + 2) = 1;
        f.patch(0, weaveModel, voiceWords + 3) = edge;
        auto options = weaveDefaults;
        options[WeaveShape] = shape;
        options[WeaveReverse] = locked ? 0 : reverse;
        options[WeavePosition] = position;
        options[WeaveField] = position == 50 ? 100 : 25;
        std::copy(options.begin(), options.end(), f.settings.begin() + weaveControlsOffset);
        if (locked) {
            f.settings[lockCountOffset] = 1;
            f.settings[lockOffset] = weaveControlsField + WeaveReverse;
            f.settings[lockOffset + 1] = reverse;
        }
        auto* sample = new Sample {rate, std::vector<int16_t>(2 * frames)};
        for (int i = 0; i < frames; ++i)
            sample->stereo[2 * i] = sample->stereo[2 * i + 1] = int16_t(3000 + i / 2);
        f.engine.swapSample(0, sample);
        f.apply();
        if (preset) {
            std::array<int, voiceWords + weaveBaseWords + weaveControlWords> patch {};
            std::copy_n(&f.patch(0, weaveModel, 0), voiceWords + weaveBaseWords, patch.begin());
            std::copy(options.begin(), options.end(), patch.begin() + voiceWords + weaveBaseWords);
            f.engine.previewPreset(0, weaveModel, 0, 0, 8, 0, patch.data());
        }
        f.render(rate / 4, false, 0, false, preset ? 0 : 1);
        return f.pcm;
    };
    std::array<std::vector<int16_t>, 4> shapes;
    for (int shape = 0; shape < int(shapes.size()); ++shape) {
        shapes[shape] = weave(shape, 0, false);
        check(shapes[shape][0] == 0 && shapes[shape][12000] > 0 && shapes[shape].back() == 0,
            "Weave windows start and end at zero with an audible center");
        for (int other = 0; other < shape; ++other)
            check(shapes[shape] != shapes[other], "Weave windows give each layer a distinct envelope");
    }
    check(shapes[2] == weave(2, 0, false, 2), "Edge does not change a triangle window");
    check(shapes[3] != weave(3, 0, false, 2), "Edge changes the Plateau fades");
    auto reverse = weave(1, 100, false);
    check(reverse[12000] < shapes[1][12000] && reverse == weave(1, 100, true),
        "Weave reverse controls and cell locks alter read direction");
    check(weave(1, 0, false, 120, 0)[10000] < weave(1, 0, false, 120, 100)[10000],
        "Weave Position moves a narrowed Field across the WAV");
    check(weave(1, 100, false, 120, 50, true) != weave(1, 0, false, 120, 50, true),
        "Weave audition applies the extended preset words");
}

void expandedSampleEngines() {
    using namespace trkr;
    auto fixture = std::make_unique<Fixture>();
    auto& direct = *fixture;
    direct.group(0, 0) = 6;
    direct.patch(0, 6, Gate) = 1000;
    std::copy(sampleEngineDefaults.begin(), sampleEngineDefaults.end(), direct.settings.begin() + sampleEngineOffset);
    auto* wave = new Sample {Fixture::rate, std::vector<int16_t>(800)};
    for (int i = 0; i < 400; ++i) wave->stereo[2 * i] = wave->stereo[2 * i + 1] = int16_t(4000 + i * 24);
    direct.engine.swapSample(0, wave);
    direct.apply();
    direct.render(640, false, 0, false, 1);
    int forward = direct.pcm[160];
    check(forward > 0 && direct.pcm.back() == 0, "forward direct playback stops at the source boundary");
    direct.settings[sampleEngineOffset + SamplePlay] = 1;
    direct.apply();
    direct.render(640, false, 0, false, 1);
    check(direct.pcm[160] > forward + 100 && direct.pcm.back() == 0, "reverse starts at the far end of the same source");
    for (int mode : {2, 3}) {
        direct.settings[sampleEngineOffset + SamplePlay] = mode;
        direct.apply();
        direct.render(640, false, 0, false, 1);
        check(direct.pcm.back() > 0, "Loop and Ping Pong continue inside the window");
        delete direct.engine.swapSample(0, nullptr);
        auto* replacement = new Sample {Fixture::rate, std::vector<int16_t>(800, 9000)};
        direct.engine.swapSample(0, replacement);
    }
    direct.settings[sampleEngineOffset + SamplePlay] = 0;
    direct.settings[sampleEngineOffset + SampleStretch] = 1;
    direct.settings[sampleEngineOffset + SampleRatio] = 200;
    direct.apply();
    direct.render(600, false, 0, false, 1);
    check(direct.pcm.back() != 0, "stretch extends the window in time");
    direct.render(1000, false);
    check(direct.pcm.back() == 0, "stretched one-shots stop after the overlap tail");

    auto sliceFixture = std::make_unique<Fixture>();
    auto& slice = *sliceFixture;
    slice.group(0, 0) = sliceModel;
    slice.group(0, 4) = sliceMode;
    slice.settings[sliceOffset] = 2;
    std::copy(sampleEngineDefaults.begin(), sampleEngineDefaults.end(), slice.settings.begin() + sampleEngineOffset);
    slice.settings[sampleEngineOffset + SliceMap] = 3;
    auto* marked = new Sample {Fixture::rate, std::vector<int16_t>(768, 12000)};
    marked->fileCuts = {0, 128, 256};
    std::fill(marked->stereo.begin() + 512, marked->stereo.end(), -12000);
    slice.engine.swapSample(0, marked);
    slice.apply();
    slice.render(100, false, 0, false, 1);
    check(slice.pcm.back() < 0, "Slice can read source WAV markers while the legacy head map uses Equal");

    auto phraseFixture = std::make_unique<Fixture>();
    auto& phrase = *phraseFixture;
    phrase.group(0, 0) = cutModel;
    phrase.patch(0, cutModel, Gate) = 1000;
    std::copy(sampleEngineDefaults.begin(), sampleEngineDefaults.end(), phrase.settings.begin() + sampleEngineOffset);
    phrase.settings[sampleEngineOffset + CutClock] = 1;
    phrase.settings[sampleEngineOffset + CutRate] = 1000;
    phrase.settings[sampleEngineOffset + CutDuty] = 50;
    phrase.settings[sampleEngineOffset + CutMap] = 1;
    phrase.settings[sampleEngineOffset + CutRegions] = 2;
    auto* segments = new Sample {Fixture::rate, std::vector<int16_t>(4096, -13000)};
    std::fill_n(segments->stereo.begin(), 2048, 13000);
    phrase.engine.swapSample(0, segments);
    phrase.apply();
    phrase.render(1250, false, 0, false, 1);
    check(phrase.pcm[2 * 250] > 0 && phrase.pcm[2 * 700] == 0 && phrase.pcm.back() < 0,
        "the Cut-Ups clock visits a new region and Cut Gate leaves a gap");
    phrase.engine.swapSample(0, nullptr);
    delete segments;

    phrase.group(0, 0) = textureModel;
    phrase.patch(0, textureModel, Gate) = 1000;
    phrase.patch(0, textureModel, voiceWords + 1) = 12;
    phrase.patch(0, textureModel, voiceWords + 2) = 20;
    phrase.settings[sampleEngineOffset + TextureSubHz] = 2;
    phrase.engine.swapSample(0, new Sample {Fixture::rate, std::vector<int16_t>(12000, 12000)});
    phrase.apply();
    phrase.render(900, false, 0, false, 1);
    check(phrase.pcm[100] > 0 && phrase.pcm[1700] == 0, "sub-Hertz Texture leaves space after the first event");

    auto waveFixture = std::make_unique<Fixture>();
    auto& waveset = *waveFixture;
    waveset.group(0, 0) = wavesetModel;
    waveset.patch(0, wavesetModel, voiceWords) = 8;
    std::copy(sampleEngineDefaults.begin(), sampleEngineDefaults.end(), waveset.settings.begin() + sampleEngineOffset);
    auto* cyclic = new Sample {Fixture::rate, std::vector<int16_t>(4096)};
    for (int i = 0; i < 2048; ++i) {
        constexpr double tau = 6.283185307179586;
        const auto value = int16_t(7000 * std::sin(tau * i / 64) + 3500 * std::sin(tau * i / 16));
        cyclic->stereo[2 * i] = cyclic->stereo[2 * i + 1] = value;
    }
    cyclic->analyzeWavesets();
    check(!cyclic->wavesetMap(4).empty() && cyclic->wavesetMap(4) != cyclic->wavesetMap(0),
        "Waveset detail uses a prepared filtered analysis map");
    waveset.engine.swapSample(0, cyclic);
    waveset.settings[sampleEngineOffset + WaveProcess] = 1;
    waveset.apply();
    waveset.render(400, false, 0, false, 1);
    check(!waveset.audible(), "Omit at full depth suppresses each Wavesets cycle");
    waveset.settings[sampleEngineOffset + WaveProcess] = 9;
    waveset.apply();
    waveset.render(400, false, 0, false, 1);
    check(waveset.audible(), "reversing cycles keeps the source audible");
}

void masterOutput() {
    auto prepare = [](Fixture& f, int amplitude, float gain) {
        f.group(0, 0) = 6;
        f.group(0, 2) = 3;
        f.cell(1, 0) = 127;
        f.apply();
        auto* sample = new trkr::Sample {Fixture::rate, std::vector<int16_t>(4096)};
        for (size_t i = 0; i < sample->stereo.size(); i += 2) {
            sample->stereo[i] = amplitude;
            sample->stereo[i + 1] = amplitude / 2;
        }
        f.engine.swapSample(0, sample);
        f.engine.setOutputGain(gain);
        f.render(512, false, 1);
    };
    Fixture unity, boosted;
    prepare(unity, 4096, 1.f);
    prepare(boosted, 4096, 4.f);
    auto expected = [](int sample, float gain) {
        const float input = sample / 32768.f * .66f * std::sqrt(.5f) * gain;
        return int(32767.f * input / (1.f + std::abs(input)));
    };
    check(std::abs(unity.pcm[1022] - expected(4096, 1)) <= 1
            && std::abs(boosted.pcm[1022] - expected(4096, 4)) <= 1,
        "a centered sample at full velocity follows ROUT's voice, pan and master curve");
    check(unity.midi.count == 1 && boosted.midi.count == 1
            && unity.midi.hits[0].velocity == boosted.midi.hits[0].velocity,
        "master gain leaves MIDI velocity alone");

    Fixture hot;
    prepare(hot, 32766, 8.f);
    check(std::abs(hot.pcm[1022] - expected(32766, 8)) <= 1
            && std::abs(hot.pcm[1023] - expected(16383, 8)) <= 1
            && hot.display[trkr::displayPeak] == hot.pcm[1022],
        "hot stereo signals follow ROUT soft saturation on each channel");

    auto monitor = std::make_unique<trkr::Engine>(Fixture::rate);
    monitor->setOutputGain(2.f, 4.f);
    std::array<float, 1024> bus;
    std::array<int16_t, 1024> heard, capture;
    bus.fill(.25f);
    const auto levels = monitor->finishBankMix(bus.data(), heard.data(), 512, capture.data());
    check(std::abs(capture.back() - 10922) <= 1 && std::abs(heard.back() - 21844) <= 1
            && int(levels >> 32) == heard.back(),
        "capture includes master gain, while the stereo meters and device output include route trim");
    monitor->checkOutput(1);
    bus.fill(0.f);
    monitor->finishBankMix(bus.data(), heard.data(), 512, capture.data());
    check(std::any_of(heard.begin(), heard.end(), [](auto x) { return x != 0; })
            && std::all_of(capture.begin(), capture.end(), [](auto x) { return x == 0; }),
        "the output check reaches only the listening device");

    Fixture slice;
    slice.engine.reopen(48000);
    auto* source = new trkr::Sample {48000, std::vector<int16_t>(400), {}, 96000, 400};
    std::fill(source->stereo.begin() + 80, source->stereo.begin() + 240, 14000);
    slice.engine.swapSample(0, source);
    slice.engine.previewSlice(0, 80, 240);
    slice.render(100, false);
    check(slice.audible() && slice.pcm.back() == 0,
        "slice audition remaps original-file frame coordinates to the prepared sample");

    Fixture reference;
    reference.engine.reopen(48'000);
    reference.engine.setOutputGain(8.f);
    reference.engine.checkOutput(1);
    reference.render(24'000, false);
    check(reference.display[trkr::displayPeak] >= 4120 && reference.display[trkr::displayPeak] <= 4126,
        "output check sends a fixed -18 dBFS peak regardless of master level");
    check(reference.display[trkr::displayRms] >= 1850 && reference.display[trkr::displayRms] <= 2000
            && reference.pcm[1] == 0 && reference.midi.count == 0,
        "one-channel reference meters stereo RMS with the opposite channel silent");
    reference.engine.checkOutput(3);
    reference.render(48'000, false);
    check(reference.pcm[400] == reference.pcm[401] && reference.pcm[400] != 0
            && reference.display[trkr::displayRms] > 2750,
        "both-channel reference is in phase");
    reference.render(192, false);
    check(!reference.audible(), "the output check ends automatically");
}

void mixerSends() {
    using namespace trkr;
    auto prepare = [](Fixture& fixture, FxBus bus, bool send) {
        fixture.group(0, 0) = 6;
        fixture.group(0, 2) = 3;
        fixture.settings[panOffset] = -100;
        fixture.settings[mixFxOffset + bus] = send ? 100 : 0;
        fixture.settings[fxControlOffset + DelayDivision] = 2;
        fixture.settings[fxControlOffset + DelayReturn] = 100;
        fixture.settings[fxControlOffset + ReverbType] = 1;
        fixture.settings[fxControlOffset + ReverbDecay] = 15;
        fixture.settings[fxControlOffset + ReverbReturn] = 100;
        fixture.settings[fxControlOffset + BusDrive] = 70;
        fixture.settings[fxControlOffset + BusReturn] = 100;
        auto* source = new Sample {Fixture::rate, std::vector<int16_t>(256, 9000)};
        fixture.engine.swapSample(0, source);
        fixture.apply();
    };
    Fixture dry, echo, muted, solo, midi;
    prepare(dry, Delay, false);
    for (auto* f : {&echo, &muted, &solo, &midi}) prepare(*f, Delay, true);
    muted.engine.setMixer(1, 0);
    solo.engine.setMixer(0, 2);
    midi.group(0, 2) = 2;
    midi.apply();
    for (auto* f : {&dry, &echo, &muted, &solo, &midi}) {
        f->render(64, false);
        f->render(2300, false, 1);
    }
    check(dry.pcm == echo.pcm && dry.audible(), "a tempo delay sends dry immediately and repeats later");
    check(!muted.audible() && !solo.audible() && !midi.audible() && midi.midi.count == 1,
        "mute, other solos and MIDI-only routing do not feed the delay");
    echo.engine.setMixer(1, 0);
    for (auto* f : {&dry, &echo, &muted, &solo, &midi}) f->render(1000, false);
    check(echo.audible() && !dry.audible() && !muted.audible() && !solo.audible() && !midi.audible(),
        "a delay tail survives muting its head");
    auto first = std::find_if(echo.pcm.begin(), echo.pcm.end(), [](int16_t v) { return v != 0; });
    check(first != echo.pcm.end() && first - echo.pcm.begin() >= 2 * (2880 - 2300)
        && first - echo.pcm.begin() <= 2 * (2880 - 2300 + 8), "the eighth-note delay follows BPM");

    Fixture room, bus;
    prepare(room, Reverb, true);
    prepare(bus, DrumBus, true);
    for (auto* f : {&room, &bus}) f->render(1200, false, 1);
    dry.render(1200, false, 1);
    check(room.pcm != dry.pcm && bus.pcm != dry.pcm, "reverb and drum bus add parallel returns");
    room.render(4800, false);
    check(room.audible(), "reverb tails continue while the sequencer is stopped");
    bus.settings[fxControlOffset + BusReturn] = 0;
    bus.apply();
    bus.render(2400, false);
    bus.render(1200, false, 1);
    check(bus.pcm == dry.pcm, "a zero drum bus return leaves the dry mix");
}

void workingLoads() {
    using namespace trkr;
    Fixture f;
    f.group(0, 0) = 6;
    f.group(0, 2) = 3;
    f.group(0, 4) = 2;
    f.patch(0, 6, DrumNote) = 36;
    f.path(0, 0, 96, {4, 5, 6});
    f.cell(2, 1) = 0;
    f.settings[straightOffset] = 0;
    f.apply();
    auto wave = [](int16_t value) {
        return std::make_unique<Sample>(Sample {Fixture::rate, std::vector<int16_t>(20'000, value)});
    };
    auto original = wave(8500);
    Sample* originalAddress = original.get();
    f.engine.swapSample(0, original.release());
    f.tick(290);
    check(f.position(0, 0) == 4, "the original three-step path is still running");
    auto kit = std::make_unique<WorkingLoad>();
    kit->settings = f.settings;
    kit->settings[headOffset + 2] = 99;
    kit->settings[0] = 200;
    kit->settings[voiceOffset + 6 * voiceWords + DrumNote] = 41;
    kit->samples[0] = wave(-9000);
    kit->replacements = 1;
    f.engine.queueWorkingLoad(kit.release());
    f.tick(383);
    check(f.engine.takeWorkingLoad() == nullptr && f.position(0, 0) == 4,
        "a requested kit stays pending until the downbeat");
    f.tick(384);
    std::unique_ptr<WorkingLoad> appliedKit(f.engine.takeWorkingLoad());
    check(appliedKit && appliedKit->samples[0].get() == originalAddress,
        "the new sample is installed at the downbeat and the old sample is retired safely");
    check(f.position(0, 0) == 5 && (f.display[0] & 0xffffffff) == 385,
        "a live kit load keeps path positions and the global clock running");
    check(f.midi.count > 0 && f.midi.hits[f.midi.count - 1].note == 41,
        "the first MIDI strike at the switch uses the new kit");
    f.render(64);
    check(f.pcm[60] < 0, "the downbeat uses the newly loaded WAV");

    auto pending = std::make_unique<WorkingLoad>();
    pending->settings = f.settings;
    f.engine.queueWorkingLoad(pending.release());
    auto pattern = std::make_unique<WorkingLoad>();
    pattern->settings = f.settings;
    int h = headOffset;
    pattern->settings[h] = 2;
    pattern->settings[h + 2] = 31;
    pattern->settings[h + 4] = 32;
    pattern->restartPaths = true;
    auto* queued = pattern.get();
    std::unique_ptr<WorkingLoad> canceled(f.engine.queueWorkingLoad(pattern.release()));
    check(bool(canceled), "a second load replaces a queued load before its downbeat");
    f.tick(767);
    check(f.engine.takeWorkingLoad() == nullptr, "the new pattern waits through the preceding bar");
    f.tick(768);
    std::unique_ptr<WorkingLoad> appliedPattern(f.engine.takeWorkingLoad());
    check(appliedPattern.get() == queued && f.position(0, 0) == 31 && (f.display[0] & 0xffffffff) == 769,
        "a pattern starts its saved path at the next downbeat without rewinding the clock");

    auto stopped = std::make_unique<WorkingLoad>();
    stopped->settings = f.settings;
    stopped->restartPaths = true;
    f.engine.queueWorkingLoad(stopped.release());
    f.render(1, false);
    std::unique_ptr<WorkingLoad> appliedPaused(f.engine.takeWorkingLoad());
    check(appliedPaused && (f.display[0] & 0xffffffff) == 0, "paused pattern loads are immediate and rewind");
}

void songLoopSections() {
    using namespace trkr;
    Fixture straight, loop;
    straight.path(0, 0, 24, {0, 1, 2, 3, 4, 5, 6, 7});
    straight.path(0, 1, 40, {2, 5, 4, 6, 0, 3});
    straight.path(1, 1, 31, {4, 1, 2, 3, 0});
    straight.settings[straightOffset] = 1;
    straight.settings[1] = 3;
    loop.settings = straight.settings;
    auto make = [&](bool excerpt) {
        std::vector<int> warp(97);
        for (int i = 0; i < 96; ++i)
            warp[i + 1] = warp[i] + (i < 48 ? clockOne * 3 / 4 : clockOne * 5 / 4);
        Song::Row first {0, 4 * ppqn, 100, 0};
        first.headWarps[0] = 1;
        first.bypassHeads = 2;
        if (excerpt) {
            first.loopIn = 4 * stepTicks;
            first.loopTicks = 3 * stepTicks;
        }
        auto* song = new Song {{straight.settings}, {first, {0, ppqn}}, 71, false, {warp, warp}};
        Engine::prepareSongLoops(*song, Fixture::rate);
        return song;
    };
    straight.engine.swapSong(make(false));
    loop.engine.swapSong(make(true));

    auto observe = [](Fixture& f, int tick) {
        int frames = 0;
        while ((f.display[0] & 0xffffffff) < tick + 1 && frames++ < 50'000) f.render(1);
        check((f.display[0] & 0xffffffff) == tick + 1, "song tick remains reachable");
        std::array<int, planes * groups> cells {};
        for (int p = 0; p < planes; ++p)
            for (int g = 0; g < groups; ++g) cells[p * groups + g] = f.position(p, g);
        return cells;
    };
    for (int local = 0; local < 3 * stepTicks; ++local) {
        auto expected = observe(straight, 4 * stepTicks + local);
        check(observe(loop, local) == expected,
            "loop IN finds the same head positions as the uninterrupted pattern, including warp and bypass");
        check(loop.display[displayWarp] == 4 * stepTicks + local, "UI reports the source position within the loop");
    }
    auto restart = observe(loop, 3 * stepTicks);
    Fixture fresh;
    fresh.settings = loop.settings;
    fresh.engine.swapSong(make(true));
    check(restart == observe(fresh, 0), "all head positions return to IN at OUT inclusive");
    observe(loop, 4 * ppqn - 1);
    check((loop.display[displaySong] & 255) == 1, "the loop leaves row duration intact");
    observe(loop, 4 * ppqn);
    check((loop.display[displaySong] & 255) == 2 && loop.display[displayWarp] == 0,
        "the next row starts at its own pattern origin");
}

void priorityDuck() {
    using namespace trkr;
    PriorityDuck duck;
    duck.prepare(48'000);
    std::array<int, PriorityDuck::controls> controls {1, 12, -30, 1, 40, 100, 20, 6, 1};
    duck.configure(controls.data());
    std::array<PriorityDuck::Stereo, groups> strips {};
    auto signal = [&](int frames) {
        for (int i = 0; i < frames; ++i) {
            strips[0][0] = i & 1 ? .45f : -.45f;
            duck.process(strips);
        }
    };
    signal(4800);
    check(duck.gain(0) == 1.f && std::abs(duck.gain(1) - .2512f) < .001f
        && duck.gain(1) == duck.gain(2) && duck.gain(1) == duck.gain(3)
        && duck.reductionTenths() == 120, "priority leaves its key clean and caps the other three heads at the depth");
    check(std::abs(duck.sendGain(1) - duck.gain(1)) < .001f, "Dry + Sends follows the ducked gain");

    controls[PriorityDuck::Route] = 0;
    duck.configure(controls.data());
    signal(6000);
    check(duck.gain(1) < .26f && duck.sendGain(1) > .999f, "Dry routing leaves future sends at unity");

    controls[PriorityDuck::Threshold] = 0;
    duck.configure(controls.data());
    signal(1440);
    check(duck.reductionTenths() == 120, "Hold keeps reduction after crossing below threshold");
    signal(12'000);
    check(duck.gain(1) > .85f && duck.gain(1) < 1.f, "Release restores gain gradually");

    controls[PriorityDuck::Key] = 2;
    controls[PriorityDuck::Threshold] = -30;
    duck.configure(controls.data());
    signal(96'000);
    check(duck.gain(0) == 1.f && duck.gain(1) == 1.f && duck.reductionTenths() == 0,
        "changing the key discards the previous detector history");
    controls[PriorityDuck::Depth] = 0;
    duck.configure(controls.data());
    check(!duck.running(), "zero depth sleeps after release");

    controls[PriorityDuck::Key] = (1 << 28) | 100 | (35 << 7);
    controls[PriorityDuck::Depth] = 12;
    duck.configure(controls.data());
    strips = {};
    for (int i = 0; i < 9000; ++i) {
        strips[1][0] = i & 1 ? .8f : -.8f;
        duck.process(strips);
    }
    check(duck.gain(0) == 1.f && duck.gain(1) == 1.f && duck.gain(2) < .4f && duck.gain(3) == duck.gain(2),
        "a secondary weighted key alone can drive both targets, while both keys remain protected");
}

void crossBankPriorityDuck() {
    using namespace trkr;
    // Put a pulsing sample on the left in one bank and a steady target on the right in another.
    auto render = [](bool global, int key, bool reversed, bool muteKey) {
        Fixture source, target;
        for (Fixture* f : {&source, &target}) {
            bool isKey = f == &source;
            f->group(0, 0) = 6;
            f->group(0, 2) = 3;
            f->group(0, 4) = 2;
            f->settings[panOffset] = isKey ? -100 : 100;
            auto* sample = new Sample {Fixture::rate, std::vector<int16_t>(16000, 16000)};
            if (isKey) for (int i = 0; i < 8000; ++i)
                sample->stereo[i*2] = sample->stereo[i*2+1] = int16_t(22000 * std::sin(6.2831853 * i / 24));
            f->engine.swapSample(0, sample);
            std::array<int, PriorityDuck::controls> controls {isKey ? key : 0, 18, -33, 1, 0, 50, 20, 0, 1};
            std::copy(controls.begin(), controls.end(), f->settings.begin() + duckOffset);
            f->apply();
        }
        if (muteKey) source.engine.setMixer(1, 0);
        PriorityDuck shared;
        shared.prepare(Fixture::rate);
        shared.configure(source.settings.data() + duckOffset);
        std::array<double,2> energy {};
        for (int block = 0; block < 10; ++block) {
            Engine::RenderBank banks[2];
            std::array<float,blockFrames*2> sum {};
            for (int i = 0; i < 2; ++i) {
                Fixture& f = (i == 0) != reversed ? source : target;
                banks[i].engine = &f.engine;
                banks[i].pads = block == 1 ? 1 : 0;
                banks[i].display = f.display.data();
                banks[i].midi = &f.midi;
                if (!global) f.engine.render(nullptr, blockFrames, false, banks[i].pads, false, f.display.data(),
                    f.midi, 0, 0, nullptr, sum.data());
            }
            if (global) Engine::renderGlobal(banks, 2, blockFrames, sum.data(), false, shared);
            if (block > 2) for (size_t i = 0; i < sum.size(); ++i) energy[i%2] += double(sum[i]) * sum[i];
        }
        return energy;
    };
    auto local = render(false, 1, false, false);
    auto full = render(true, 1, false, false);
    auto swapped = render(true, 1, true, false);
    auto quieterKey = render(true, (1 << 28) | 10, false, false);
    auto muted = render(true, 1, false, true);
    check(local[0] > 0 && local[1] > 0 && full[0] == local[0] && full[1] < .15 * local[1],
        "Global ducks a different bank while protecting the key; Bank keeps its reduction local");
    check(full == swapped, "cross-bank ducking is independent of render order");
    check(quieterKey[1] > full[1] && muted[1] == local[1], "key weights and mute control the shared detector");
}

// Meter capture runs the full per-sample path, providing a reference for
// silent-bank timing, duck followers, sample tails and the first waking hit.
void stoppedBankContinuity(bool global) {
    using namespace trkr;
    auto compare = [&](bool metered, std::vector<float>& audio, std::vector<int64_t>& events) {
        auto source = std::make_unique<Fixture>();
        auto target = std::make_unique<Fixture>();
        Fixture* rack[] = {source.get(), target.get()};
        PriorityDuck detector;
        detector.prepare(Fixture::rate);
        std::array<int, PriorityDuck::controls> dynamics {1, 18, -45, 1, 100, 500, 20, 0, 1};
        detector.configure(dynamics.data());
        int numbers[groups] {11, 12, 13, 14};
        for (auto* bank : rack) {
            bank->group(0, 2) = 3;
            bank->cell(3, 0) = 3;  // A pad can leave retriggers scheduled after its first hit.
            bank->settings[mixFxOffset + Delay] = 80;
            bank->settings[fxControlOffset + DelayReturn] = 80;
            bank->settings[mixFxOffset + Reverb] = 55;
            bank->settings[fxControlOffset + ReverbReturn] = 60;
            std::copy(dynamics.begin(), dynamics.end(), bank->settings.begin() + duckOffset);
            if (bank == target.get()) bank->settings[duckOffset] = 0;
            bank->apply();
            bank->engine.setBankControls(-1, numbers, false, false, 15, 62);
        }
        std::array<int64_t, meterWords> meters[2] {};
        int sleeps = 0, midiHits = 0;
        for (int block = 0; block < 720; ++block) {
            std::array<float, blockFrames * 2> sum {};
            Engine::RenderBank banks[2] {};
            for (int b = 0; b < 2; ++b) {
                Fixture& f = *rack[b];
                auto& bank = banks[b];
                if (block == 40) f.engine.setMixer(4, 0);
                if (block == 42) f.engine.setBankControls(-1, numbers, false, false, 15, 81);
                if (block == 510 && b == 1) {
                    auto* wav = new Sample {Fixture::rate, std::vector<int16_t>(1024, -12000)};
                    delete f.engine.swapWavPreview(wav);
                }
                if (block == 590 && b == 1) {
                    auto load = new WorkingLoad;
                    load->settings = f.settings;
                    load->restartPaths = true;
                    delete f.engine.queueWorkingLoad(load);
                }
                if (block == 591 && b == 1) {
                    auto* loaded = f.engine.takeWorkingLoad();
                    check(loaded != nullptr, "stopped bank acknowledges a pending scene");
                    delete loaded;
                }
                if (block == 690) f.engine.setBankControls(0, numbers, false, true, 15, 81);
                bank.engine = &f.engine;
                bank.pads = (b == 0 && block % 31 == 12) || (b == 1 && (block == 10 || block == 460)) ? 1 : 0;
                bank.preview = b == 1 && block == 565 ? 1 : 0;
                bank.playing = (block >= 650 && block < 680) || block > 690;
                bank.rewind = block == 650;
                bank.display = f.display.data();
                bank.midi = &f.midi;
                bank.meters = metered ? meters[b].data() : nullptr;
                if (!global)
                    f.engine.render(nullptr, blockFrames, bank.playing, bank.pads, bank.rewind, bank.display,
                        f.midi, bank.preview, 0, bank.meters, sum.data());
            }
            if (global) {
                Engine::renderGlobal(banks, 2, blockFrames, sum.data(), false, detector);
                sleeps += banks[1].idle;
            }
            for (auto* f : rack) {
                events.insert(events.end(), f->display.begin(), f->display.end());
                events.push_back(f->midi.count);
                midiHits += f->midi.count;
                for (int j = 0; j < f->midi.count; ++j) {
                    const auto& hit = f->midi.hits[j];
                    events.insert(events.end(), {hit.offset, hit.channel, hit.note, hit.velocity});
                }
            }
            audio.insert(audio.end(), sum.begin(), sum.end());
        }
        check(midiHits > 0, "idle-bank reference exercises MIDI and audio");
        if (global) check(metered ? sleeps == 0 : sleeps > 0, "metered and idle paths both exercised");
        check(std::any_of(audio.begin(), audio.end(), [](float s) { return s != 0.f; }), "idle-bank fixture is audible");
    };
    std::vector<float> full, idle;
    std::vector<int64_t> fullEvents, idleEvents;
    compare(true, full, fullEvents);
    compare(false, idle, idleEvents);
    check(full == idle, "sleep and wake preserve each stereo frame, including duck and effect tails");
    check(fullEvents == idleEvents, "sleep and wake preserve MIDI, clocks, and visible state");
}

void priorityDuckRouting() {
    using namespace trkr;
    auto prepare = [](Fixture& f, int depth, bool sendFollowsDuck, bool muteKey = false) {
        for (int g = 0; g < 2; ++g) {
            f.group(g, 0) = 6;
            f.group(g, 2) = 3;
            f.group(g, 4) = 2;
            f.settings[panOffset + g] = g == 0 ? -100 : 100;
            auto* wav = new Sample {Fixture::rate, std::vector<int16_t>(2600, 18000)};
            if (g == 0)
                for (int i = 0; i < 1300; ++i) {
                    wav->stereo[2 * i] = int16_t(22000.f * std::sin(6.2831853f * i / 16));
                    wav->stereo[2 * i + 1] = 0;
                }
            f.engine.swapSample(g, wav);
        }
        f.settings[mixFxOffset + fxBusses + Delay] = 100;
        f.settings[fxControlOffset + DelayDivision] = 2;
        f.settings[fxControlOffset + DelayReturn] = 100;
        const std::array<int, PriorityDuck::controls> duck {1, depth, -45, 1, 0, 40, 20, 0, sendFollowsDuck};
        std::copy(duck.begin(), duck.end(), f.settings.begin() + duckOffset);
        f.apply();
        if (muteKey) f.engine.setMixer(1, 0);
        f.render(64, false);
        f.render(4000, false, 3);
    };
    Fixture dry, routed, bypass, muted;
    prepare(dry, 18, false);
    prepare(routed, 18, true);
    prepare(bypass, 0, true);
    prepare(muted, 18, true, true);
    check(dry.pcm[1800] == bypass.pcm[1800], "the loud left key remains dry and unchanged");
    check(dry.pcm[1801] > 0 && dry.pcm[1801] < bypass.pcm[1801] / 3
        && muted.pcm[1801] == bypass.pcm[1801], "a left-only key ducks a right-only head and follows mute");
    check(dry.pcm[7561] == bypass.pcm[7561] && routed.pcm[7561] > 0
        && routed.pcm[7561] < dry.pcm[7561] / 3, "Dry + Sends ducks new delay input without applying gain to its tail");
    check(dry.midi.count == bypass.midi.count && dry.midi.hits[1].velocity == bypass.midi.hits[1].velocity,
        "audio ducking leaves the MIDI events and velocities alone");
}

void compactMixerUpdates() {
    using namespace trkr;
    Fixture compact, full;
    for (Fixture* f : {&compact, &full}) {
        f->path(0, 0, 24, {0, 1, 0, 1});
        f->settings[0] = 100;
        f->group(1, 0) = 1;
        f->group(1, 2) = 3;
        f->apply();
        f->tick(80);
    }
    auto snapshot = [](const Fixture& f) {
        std::array<int, mixerWords> words {};
        for (int g = 0; g < groups; ++g) {
            words[2 * g] = f.settings[groupOffset + g * groupWords + 1];
            words[2 * g + 1] = f.settings[panOffset + g];
        }
        std::copy_n(f.settings.begin() + mixFxOffset, phraseOffset - mixFxOffset, words.begin() + 2 * groups);
        return words;
    };
    for (int edit = 0; edit < 12; ++edit) {
        full.group(1, 1) = 50 + edit * 3;
        full.settings[panOffset] = 50 - 9 * edit;
        full.settings[mixFxOffset + fxBusses + Delay] = 20 + edit * 4;
        full.settings[fxControlOffset + DelayReturn] = 62;
        full.settings[fxControlOffset + DelayFeedback] = edit * 5;
        full.settings[duckOffset + PriorityDuck::Key] = 1;
        full.settings[duckOffset + PriorityDuck::Depth] = 12;
        full.settings[duckOffset + PriorityDuck::Threshold] = -40;
        full.settings[duckOffset + PriorityDuck::Attack] = 5;
        full.settings[duckOffset + PriorityDuck::Release] = 90;
        full.settings[duckOffset + PriorityDuck::Hpf] = 30;
        full.settings[duckOffset + PriorityDuck::Route] = edit % 2;
        const auto packed = snapshot(full);
        compact.engine.configureMixer(packed.data());
        full.apply();
        compact.render(173);
        full.render(173);
        check(compact.pcm == full.pcm && compact.display == full.display && compact.midi.count == full.midi.count,
            "compact mixer edits match full configuration without disturbing transport");
    }
}

void drumBusCircuits() {
    using namespace trkr;
    const auto render = [](int circuit, int shape) {
        MixFx fx;
        constexpr int rate = 48000;
        fx.prepare(rate);
        std::array<int, fxControls> controls {};
        controls[BusCircuit] = circuit;
        controls[BusDrive] = 86;
        controls[BusShape] = shape;
        controls[BusReturn] = 100;
        fx.configure(controls.data());
        std::array<double, 3> energy {};
        for (int i = 0; i < 9600; ++i) {
            float phase = float(i) * 6.28318530718f * 600.f / rate;
            MixFx::Sends input {};
            input[DrumBus] = {.20f * std::sin(phase), .16f * std::cos(phase)};
            auto wet = fx.process(input);
            check(std::isfinite(wet[0]) && std::isfinite(wet[1]) && std::abs(wet[0]) < 2.f
                && std::abs(wet[1]) < 2.f, "drum bus distortion stays finite and bounded");
            if (i >= 4800) {
                energy[0] += double(wet[0]) * wet[0];
                energy[1] += wet[0] * std::sin(3.f * phase);
                energy[2] += wet[1] * std::cos(5.f * phase);
            }
        }
        return energy;
    };
    auto soft = render(0, 80), clip = render(1, 80), fold = render(2, 80);
    check(std::abs(clip[1]) > 3 * std::abs(soft[1]), "Clip produces a stronger third harmonic than Soft");
    check(std::abs(fold[2] - clip[2]) > 10 && std::abs(fold[2] - render(2, 0)[2]) > 10,
        "Fold and its Shape control create distinct harmonic content");
}

void songKits() {
    Fixture f;
    f.group(0, 0) = 6;
    f.cell(2, 1) = 0;
    f.apply();
    auto wave = [](int16_t value) { return new trkr::Sample {Fixture::rate, std::vector<int16_t>(4096, value)}; };
    auto* working = wave(6000);
    f.engine.swapSample(0, working);
    auto* song = new trkr::Song {{f.settings, f.settings, f.settings},
                                {{0, 24}, {1, 24}, {2, 24}}, 20, false, {}};
    song->samples.emplace_back(wave(10000));
    song->samples.emplace_back(wave(-10000));
    song->kits = {{0, {0, -1, -1, -1}}, {0, {1, -1, -1, -1}}, {1, {0, -1, -1, -1}}};
    f.engine.swapSong(song);
    f.render(1440);
    check(f.pcm[100] > 0, "first row uses its own kit sample");
    auto* replacement = wave(5000);
    check(f.engine.swapSample(0, replacement) == working, "replacing a working WAV keeps active song samples owned by the song");
    delete working;
    f.render(1440);
    check(f.pcm[100] < 0, "second row switches to its own kit sample");
    f.render(128);
    check(!f.audible(), "third row uses its own saved mute");
    delete f.engine.swapSong(nullptr);
    f.apply();
    f.render(128, false, 1);
    check(f.pcm[100] > 0, "song exit restores the working sample");
}

void songBpmAndWarps() {
    Fixture song;
    song.path(0, 0, 24, {0, 1, 2});
    song.settings[trkr::straightOffset] = 1;
    song.group(0, 2) = 2;
    song.cell(2, 1) = 0;
    std::vector<int> offsets(97);
    for (int i = 0; i < 96; ++i)
        offsets[i + 1] = offsets[i] + trkr::clockOne * (i < 48 ? 1 : 3) / 2;
    auto* arrangement = new trkr::Song {{song.settings},
        {{0, 96, 120, -1}, {0, 96, 60, 0}, {0, 96, 120, -1}}, 11, false, {offsets}};
    song.engine.swapSong(arrangement);
    auto hitAt = [&](int frame, int row, int tick, int cell) {
        if (frame > song.frame) song.render(frame - song.frame);
        song.render(1);
        check((song.display[trkr::displaySong] & 255) == row
                && song.display[trkr::displayWarp] == tick && song.position(0, 0) == cell
                && song.midi.count == 1 && song.midi.hits[0].offset == 0,
            "the row tempo, shared warp, head and MIDI hit agree on the sample boundary");
    };
    hitAt(0, 1, 0, 0);
    hitAt(1200, 1, 24, 1);
    hitAt(4800, 2, 0, 0);
    hitAt(6000, 2, 24, 1);
    // Reopening the same output must preserve the row's tempo and phase.
    song.engine.reopen(Fixture::rate);
    hitAt(7200, 2, 48, 2);
    hitAt(14400, 3, 0, 0);
    hitAt(15600, 3, 24, 1);
    song.render(19201 - song.frame);
    check((song.display[trkr::displaySong] & (1 << 16)) != 0, "a straight row after a warp ends at its own BPM");

    Fixture burst;
    burst.group(0, 2) = 2;
    burst.cell(2, 1) = 0;
    burst.cell(3, 0) = trkr::firstBurst;
    int* child = burst.settings.data() + trkr::burstOffset;
    child[0] = 2;
    child[1] = 0;
    child[2] = 0;
    child[3] = 100;
    child[4] = 500;
    child[5] = 2;
    child[6] = 100;
    burst.path(0, 0, 24, {0, 1});
    burst.engine.swapSong(new trkr::Song {{burst.settings}, {{0, 96, 120, 0}}, 12, false, {offsets}});
    burst.render(300);
    check(burst.midi.count == 1, "the delayed child has not reached its warped half-cell before sample 300");
    burst.render(1);
    check(burst.midi.count == 1 && burst.midi.hits[0].note == 50, "Burst subdivisions follow the song warp");

    Fixture longGap;
    longGap.engine.reopen(48000);
    constexpr int period = 32 * trkr::ppqn;
    std::vector<int> held(period + 1);
    held[1] = period * trkr::clockOne - (period - 1) * (trkr::clockOne / 4);
    for (int i = 2; i <= period; ++i) held[i] = held[i - 1] + trkr::clockOne / 4;
    longGap.engine.swapSong(new trkr::Song {{longGap.settings}, {{0, period, 240, 0}}, 13, true, {held}});
    longGap.render(180000);
    longGap.engine.reopen(48000);
    longGap.render(1);
    check(longGap.display[trkr::displayWarp] == 0, "reopening during a long warped tick preserves its phase without overflow");

    Fixture preview;
    preview.path(0, 0, 24, {0, 1});
    preview.apply();
    preview.engine.setPatternWarp(offsets.data(), int(offsets.size()));
    preview.render(720);
    check(preview.position(0, 0) == 0, "working pattern awaits its first warped visit boundary");
    preview.render(1);
    check(preview.position(0, 0) == 1, "working pattern audition applies the same warp clock as songs");
    preview.engine.swapSong(new trkr::Song {{preview.settings}, {{0, 96}}, 14, true, {}});
    preview.render(721);
    check(preview.position(0, 0) == 0, "the audition cannot override an unwarped song row");
    delete preview.engine.swapSong(nullptr);
    preview.render(721);
    check(preview.position(0, 0) == 1, "exiting the song restores the working pattern audition");
    preview.engine.setPatternWarp(nullptr, 0);
    preview.render(721, true, 0, true);
    check(preview.position(0, 0) == 0, "clearing the audition restores straight clock timing");
}

void layeredHeadWarps() {
    Fixture f;
    f.group(0, 2) = f.group(1, 2) = 2;
    f.path(0, 0, 24, {20, 21, 22});
    f.dwell(0, 0, 1) = 36;
    f.dwell(0, 0, 2) = 12;
    f.path(0, 1, 24, {30, 31, 32});
    f.path(1, 1, 24, {1, 11, 12});
    for (int plane : {0, 1}) {
        f.dwell(plane, 1, 1) = 36;
        f.dwell(plane, 1, 2) = 12;
    }
    f.cell(2, 2) = f.cell(2, 3) = 0;
    f.apply();
    std::vector<int> curve(97);
    for (int i = 0; i < 96; ++i)
        curve[i + 1] = curve[i] + trkr::clockOne * (i < 48 ? 1 : 3) / 2;
    f.engine.setHeadWarp(1, curve.data(), int(curve.size()));
    auto hit = [&](int frame, int head, int a, int b) {
        if (frame > f.frame) f.render(frame - f.frame);
        check(f.position(0, head) == (head == 0 ? 20 : 30), "head holds until its own clock boundary");
        f.render(1);
        check(f.position(0, 0) == a && f.position(0, 1) == b && f.midi.count == 1
                && f.midi.hits[0].channel == head && f.midi.hits[0].offset == 0,
            "local warp advances the addressed head and its MIDI on the same sample");
    };
    hit(720, 1, 20, 31);
    check(f.position(1, 1) == 11, "linked planes share the head's clock");
    hit(1440, 0, 21, 31);

    f.engine.setPatternWarp(curve.data(), int(curve.size()));
    f.frame = 0;
    f.render(1, true, 0, true);
    hit(360, 1, 20, 31);
    hit(720, 0, 21, 31);

    f.engine.setWarpBypass(1 << 1);
    f.frame = 0;
    f.render(1, true, 0, true);
    hit(720, 0, 21, 30);
    hit(1440, 1, 21, 31);
    f.engine.setWarpBypass(0);
    f.frame = 0;
    f.render(1, true, 0, true);
    hit(360, 1, 20, 31);

    f.engine.swapSong(new trkr::Song {{f.settings},
        {{0, 96, 100, -1, {-1, 0, -1, -1}}, {0, 96, 100, 0, {-1, 0, -1, -1}}}, 15, true, {curve}});
    f.frame = 0;
    f.render(1);
    hit(720, 1, 20, 31);
    hit(1440, 0, 21, 31);
    f.render(5761 - f.frame);
    check((f.display[trkr::displaySong] & 255) == 2 && f.position(0, 1) == 30,
        "row transitions restart the selected head warp at its path start");
    hit(6120, 1, 20, 31);
    hit(6480, 0, 21, 31);

    delete f.engine.swapSong(new trkr::Song {{f.settings},
        {{0, 96, 100, 0, {-1, 0, -1, -1}, 1 << 1}}, 17, true, {curve}});
    f.frame = 0;
    f.render(1);
    hit(720, 0, 21, 30);
    hit(1440, 1, 21, 31);

    // The first local tick after the shared origin is at half a tick.
    Fixture fractional;
    fractional.path(0, 1, 1, {30, 31});
    fractional.dwell(0, 1, 1) = 1000;
    fractional.engine.swapSong(new trkr::Song {{fractional.settings},
        {{0, 96, 100, -1, {-1, 0, -1, -1}}}, 16, true, {curve}});
    fractional.render(30);
    check(fractional.position(0, 1) == 30, "fractional head ticks wait for their audio sample");
    fractional.render(1);
    check(fractional.position(0, 1) == 31 && fractional.display[trkr::displayWarp] == 0,
        "fractional head ticks can land between shared clock ticks");
}

void intermediateGridModes() {
    for (int code : {3, 4}) {
        auto fixture = std::make_unique<Fixture>();
        auto& grid = *fixture;
        int size = code == 3 ? 10 : 14;
        int corner = (size - 1) * 16 + size - 1;
        grid.path(0, 0, 24, {0, corner + 1, corner, corner + 16});
        grid.settings[trkr::gridSizeOffset] = code;
        grid.settings[trkr::straightOffset] = 1;
        grid.group(0, 2) = 2;
        grid.apply();
        grid.tick(0);
        grid.tick(24);
        check(grid.position(0, 0) == corner && grid.midi.count == 1, "both new sizes play the last visible cell");
        grid.tick(48);
        check(grid.position(0, 0) == 0, "both new sizes skip visits past the right and bottom edges");
        grid.render(16, false, 0, false, corner + 2);
        check(grid.midi.count == 0, "preview ignores the inactive cell beside the corner");

        grid.settings[trkr::gridSizeOffset] = 0;
        grid.apply();
        grid.render(1, true, 0, true);
        grid.frame = 1;
        grid.tick(24);
        check(grid.position(0, 0) == corner + 1 && grid.midi.count == 1,
            "expanding the grid restores the original outer visits");
    }
}

void cellModes() {
    Fixture grid;
    grid.path(0, 0, 24, {0, 8, 17, 255});
    grid.settings[trkr::gridSizeOffset] = 1;
    grid.settings[trkr::straightOffset] = 1;
    grid.group(0, 2) = 2;
    grid.apply();
    grid.tick(0);
    grid.tick(24);
    check(grid.position(0, 0) == 17 && grid.midi.count == 1, "8x8 skips outer cells at the selected clock rate");
    grid.render(16, false, 0, false, 9);
    check(grid.midi.count == 0, "preview also ignores inactive outer cells");
    grid.settings[trkr::gridSizeOffset] = 2;
    grid.apply();
    grid.frame = 0;
    grid.render(1, true, 0, true);
    grid.tick(24);
    check(grid.position(0, 0) == 8, "12x12 includes columns beyond H");
    grid.tick(72);
    check(grid.position(0, 0) == 0, "12x12 skips the stored visit outside L12");
    grid.settings[trkr::gridSizeOffset] = 0;
    grid.apply();
    grid.frame = 0;
    grid.render(1, true, 0, true);
    grid.tick(24);
    check(grid.position(0, 0) == 8, "16x16 restores the original path");

    Fixture slice;
    for (int g = 0; g < 2; ++g) {
        slice.group(g, 0) = trkr::sliceModel;
        slice.group(g, 4) = trkr::sliceMode;
        slice.path(0, g, 24, {0});
    }
    slice.group(0, 2) = 3;
    slice.group(1, 2) = 2;
    slice.settings[trkr::sliceOffset] = 1;
    slice.cell(0, 0) = 89;
    auto* wave = new trkr::Sample {Fixture::rate, std::vector<int16_t>(512, -12000), {0, 61}};
    std::fill_n(wave->stereo.begin(), 122, 9000);
    slice.engine.swapSample(0, wave);
    slice.apply();
    slice.render(32, false, 3);
    check(slice.pcm.back() < 0 && slice.midi.count == 2 && slice.midi.hits[0].note == 49
        && slice.midi.hits[1].note == 48, "shared cells address different cue regions for different heads");
    slice.render(512, false);
    slice.settings[trkr::sliceOffset] = 2;
    slice.apply();
    slice.render(32, false, 0, true, 1);
    check(!slice.audible() && slice.midi.count == 1 && slice.midi.hits[0].note == 50,
        "missing internal slice stays unmapped without losing MIDI");

    Fixture locked, bypassed;
    for (auto* f : {&locked, &bypassed}) {
        f->group(0, 0) = 6;
        f->cell(2, 1) = 0;
        f->patch(0, 6, trkr::AmpRelease) = 1;
        f->settings[trkr::lockCountOffset] = 1;
        f->settings[trkr::lockOffset] = trkr::Gate;
        f->settings[trkr::lockOffset + 1] = 5;
        f->engine.swapSample(0, new trkr::Sample {Fixture::rate, std::vector<int16_t>(8000, 12000)});
        f->cell(3, 0) = trkr::firstBurst;
        f->path(0, 0, 24, {0, 1});
        f->settings[trkr::straightOffset] = 1;
        auto* burst = f->settings.data() + trkr::burstOffset;
        burst[0] = 2;
        burst[3] = burst[6] = 100;
        burst[4] = 500;
    }
    bypassed.settings[trkr::lockBypassOffset] = 1;
    locked.apply();
    bypassed.apply();
    locked.tick(5);
    bypassed.tick(5);
    check(locked.pcm.back() == 0 && bypassed.pcm.back() > 0, "gate lock changes one hit and bypass reveals the base gate");
    locked.settings[trkr::lockBypassOffset] = 1;
    locked.apply();
    locked.tick(13);
    check(locked.audible() && locked.pcm.back() == 0, "scheduled Burst child keeps the captured gate lock");
}
}

void noiseWavesetsAndGlitch() {
    auto makeNoise = [](int lockedType) {
        Fixture f;
        f.group(0, 0) = trkr::noiseModel;
        f.group(0, 2) = 3;
        f.group(0, 4) = 2;
        f.patch(0, trkr::noiseModel, trkr::voiceWords + 2) = 80;
        f.patch(0, trkr::noiseModel, trkr::voiceWords + 3) = 180;
        if (lockedType >= 0) {
            f.settings[trkr::lockCountOffset] = 1;
            f.settings[trkr::lockOffset] = trkr::noiseField;
            f.settings[trkr::lockOffset + 1] = lockedType;
        }
        f.apply();
        f.render(1500, false, 1);
        check(f.audible() && f.midi.count == 1 && f.midi.hits[0].note == 42,
            "Noise sounds without a WAV and sends its GM note");
        return f.pcm;
    };
    check(makeNoise(-1) != makeNoise(5), "Noise type obeys the cell lock above field 63");

    const auto waveset = [](int note) {
        Fixture f;
        const int frames = 2000;
        auto* sample = new trkr::Sample {f.rate, std::vector<int16_t>(2 * frames)};
        for (int i = 0; i < frames; ++i)
            sample->stereo[i * 2 + 1] = int16_t(i % 80 < 40 ? 9000 : -9000);
        sample->analyzeWavesets();
        check(sample->crossings.size() >= 24, "Wavesets analyzes a stereo file with a silent left channel");
        f.engine.swapSample(0, sample);
        f.group(0, 0) = trkr::wavesetModel;
        f.patch(0, trkr::wavesetModel, trkr::voiceWords) = 5;
        f.patch(0, trkr::wavesetModel, trkr::voiceWords + 1) = 8;
        f.cell(0, 0) = note;
        f.apply();
        f.render(1500, false, 1);
        int crossings = 0;
        for (int i = 2; i < 1400; ++i)
            if (f.pcm[2 * i - 1] <= 0 && f.pcm[2 * i + 1] > 0) ++crossings;
        return crossings;
    };
    const int c3 = waveset(48), c4 = waveset(60);
    check(c3 >= 17 && c3 <= 20 && std::abs(c4 - 2 * c3) <= 2,
        "Wavesets groups preserve keyboard pitch across octaves");

    auto glitch = [](bool cellFx, int wet, int wetLock) {
        Fixture f;
        const int frames = 160;
        auto* sample = new trkr::Sample {f.rate, std::vector<int16_t>(2 * frames)};
        for (int i = 0; i < frames; ++i)
            sample->stereo[2 * i] = sample->stereo[2 * i + 1] = i < 64 ? -12000 : 18000;
        f.engine.swapSample(0, sample);
        f.group(0, 0) = 6;
        f.group(0, 2) = 3;
        if (cellFx) f.cell(3, 0) = trkr::glitchFx;
        int offset = trkr::glitchOffset;
        f.settings[offset] = wet;
        f.settings[offset + 1] = 18;
        f.settings[offset + 2] = 4;
        if (wetLock >= 0) {
            f.settings[trkr::lockCountOffset] = 1;
            f.settings[trkr::lockOffset] = trkr::glitchField;
            f.settings[trkr::lockOffset + 1] = wetLock;
        }
        f.apply();
        f.render(450, false, 1);
        check(f.midi.count == 1, "Glitch repeats audio with a single MIDI note");
        return f.pcm;
    };
    const auto clean = glitch(false, 0, -1);
    const auto repeat = glitch(true, 0, -1);
    check(std::equal(clean.begin(), clean.begin() + 320, repeat.begin()), "Glitch preserves the original hit timing");
    check(std::any_of(repeat.begin() + 348, repeat.end(), [](int16_t sample) { return sample != 0; }),
        "Glitch plays the captured fragment after the source ends");
    check(glitch(true, 0, 0) == clean, "A zero amount lock cancels the Glitch cell effect");
    check(glitch(false, 75, -1) == clean && glitch(false, 75, 85) == clean,
        "Glitch amount and amount locks cannot turn on repeats without GLT on the FX head");
}

void attackCurveResponse() {
    using namespace trkr;
    auto levels = [](int curve, bool lock) {
        Fixture f(48000);
        f.group(0, 0) = noiseModel;
        f.patch(0, noiseModel, AmpAttack) = f.patch(0, noiseModel, FilterAttack) = 100;
        f.patch(0, noiseModel, Gate) = 50;
        f.patch(0, noiseModel, Cutoff) = 250;
        f.patch(0, noiseModel, FilterAmount) = 75;
        f.settings[attackCurveOffset + 2 * noiseModel] = lock ? 0 : curve;
        f.settings[attackCurveOffset + 2 * noiseModel + 1] = lock ? 0 : -curve;
        if (lock) {
            f.settings[lockCountOffset] = 2;
            f.settings[lockOffset] = ampCurveField;
            f.settings[lockOffset + 1] = curve;
            f.settings[lockOffset + 2] = filterCurveField;
            f.settings[lockOffset + 3] = -curve;
        }
        f.apply();
        f.render(2400, false, 0, false, 1);
        int level = (f.display[displayAmp] >> 16) & 65535;
        int cutoff = (f.display[displayFilter] >> 16) & 65535;
        check(int16_t(f.display[displayAmp + 2] >> 32) == curve
            && int16_t(f.display[displayFilter + 3] >> 16) == -curve, "both applied curves are reported");
        f.render(1, false);
        check(std::abs(int((f.display[displayAmp] >> 16) & 65535) - level) < 15, "release joins the curved attack continuously");
        return std::array<int, 2>{level, cutoff};
    };
    auto slow = levels(-100, false), linear = levels(0, false), fast = levels(100, false);
    check(std::abs(slow[0] - 2500) < 15 && std::abs(linear[0] - 5000) < 15 && std::abs(fast[0] - 7500) < 15,
        "slow, linear and fast amplitude at the midpoint");
    check(slow[1] > linear[1] && linear[1] > fast[1] && levels(100, true) == fast,
        "independent filter curvature and per-hit curve locks");
}

void ampLockReadout() {
    using namespace trkr;
    Fixture f;
    constexpr int head = 0, cell = 21, index = displayAmp + head * displayAmpWords;
    f.group(head, 0) = noiseModel;
    f.patch(head, noiseModel, AmpAttack) = 12;
    f.patch(head, noiseModel, AmpSustain) = 72;
    f.patch(head, noiseModel, Gate) = 220;
    f.settings[lockCountOffset] = 2;
    f.settings[lockOffset] = (head * cells + cell) * lockFields + AmpAttack;
    f.settings[lockOffset + 1] = 100;
    f.settings[lockOffset + 2] = (head * cells + cell) * lockFields + Tune;
    f.settings[lockOffset + 3] = -7;
    f.apply();
    f.render(192, false, 0, false, 1 + head * cells + cell);
    const uint64_t state = f.display[index];
    const int initial = (state >> 16) & 0xffff;
    check((state & 0xffff) == 21 && ((state >> 32) & 0xffff) == cell + 1
        && (state >> 48) == ((1 << 0) | (1 << 5)), "Amp ADSR reports the playing cell, age and applied locks");
    check((f.display[index + 1] & 0xffff) == 100 && (f.display[index + 2] & 0xffff) == 220
        && int16_t(f.display[index + 2] >> 16) == -7 && initial > 1800 && initial < 2100,
        "Amp ADSR reports latched values and follows the locked attack");
    f.render(384, false);
    check(((f.display[index] >> 16) & 0xffff) > initial, "the amplitude cursor advances");
    f.settings[lockBypassOffset] = 1;
    f.apply();
    f.render(192, false, 0, false, 1 + head * cells + cell);
    check((f.display[index] >> 48) == 0 && (f.display[index + 1] & 0xffff) == 12,
        "bypass reads back the base amp envelope");
    f.render(6000, false);
    check(f.display[index] == 0, "the amplitude cursor clears when the voice ends");
}

void filterLockReadout() {
    Fixture f;
    constexpr int head = 1, cell = 101;
    constexpr int index = trkr::displayFilter + head * trkr::displayFilterWords;
    f.group(head, 0) = trkr::noiseModel;
    f.patch(head, trkr::noiseModel, trkr::Cutoff) = 1000;
    f.patch(head, trkr::noiseModel, trkr::FilterAmount) = 0;
    f.patch(head, trkr::noiseModel, trkr::FilterSustain) = 100;
    f.patch(head, trkr::noiseModel, trkr::Gate) = 220;
    const auto lock = [&](int n, int field, int value) {
        f.settings[trkr::lockOffset + 2 * n] = (head * trkr::cells + cell) * trkr::lockFields + field;
        f.settings[trkr::lockOffset + 2 * n + 1] = value;
    };
    f.settings[trkr::lockCountOffset] = 4;
    lock(0, trkr::Gate, 160);
    lock(1, trkr::Cutoff, 250);
    lock(2, trkr::FilterAmount, 75);
    lock(3, trkr::FilterAttack, 80);
    f.apply();
    f.render(192, false, 0, false, 1 + head * trkr::cells + cell);
    uint64_t state = f.display[index];
    int firstHz = (state >> 16) & 0xffff;
    check((state & 0xffff) == 21 && ((state >> 32) & 0xffff) == cell + 1
        && (state >> 48) == ((1 << 0) | (1 << 4) | (1 << 5) | (1 << 7)),
        "filter readout reports the preview cell, age and locks applied at the hit");
    check((f.display[index + 1] & 0xffff) == 80 && (f.display[index + 2] & 0xffff) == 160
        && (f.display[index + 2] >> 48) == 75 && firstHz > 250,
        "filter readout reports the active ADSR and cutoff sweep");
    f.render(384, false);
    check(((f.display[index] >> 16) & 0xffff) > firstHz, "cutoff increases as the locked attack plays");
    f.settings[trkr::lockBypassOffset] = 1;
    f.apply();
    f.render(192, false, 0, false, 1 + head * trkr::cells + cell);
    check((f.display[index] >> 48) == 0 && ((f.display[index] >> 16) & 0xffff) == 1000,
        "bypass reports the base cutoff without a lock");
    f.render(6000, false);
    check(f.display[index] == 0, "the filter readout clears after the head falls silent");
}

void filterPeakCutoff() {
    using namespace trkr;
    Fixture f(48000);
    constexpr int head = 1, cell = 101, preview = 1 + head * cells + cell;
    constexpr int index = displayFilter + head * displayFilterWords;
    f.group(head, 0) = noiseModel;
    f.patch(head, noiseModel, Cutoff) = 100;
    f.patch(head, noiseModel, FilterAmount) = 100;
    f.patch(head, noiseModel, FilterAttack) = 20;
    f.patch(head, noiseModel, FilterSustain) = 100;
    f.patch(head, noiseModel, Gate) = 220;
    auto hz = [&] { return (f.display[index] >> 16) & 0xffff; };
    f.apply();
    f.render(1440, false, 0, false, preview);
    check(hz() == 1600 && f.display[index + 3] == 0, "peak off retains the four-octave envelope");
    f.settings[filterPeakOffset + head * legacyModelCount + noiseModel] = 16000;
    f.apply();
    f.render(1440, false, 0, false, preview);
    check(hz() >= 15999 && hz() <= 16001 && f.display[index + 3] == 16000,
        "peak cutoff reaches 16 kHz from a 100 Hz base at full envelope level");
    f.settings[lockCountOffset] = 1;
    f.settings[lockOffset] = (head * cells + cell) * lockFields + filterPeakField;
    f.settings[lockOffset + 1] = 0;
    f.apply();
    f.render(1440, false, 0, false, preview);
    check(hz() == 1600 && f.display[index + 3] == 0 && (f.display[index] >> 48) == (1 << 8),
        "a cell can lock peak cutoff off and use its envelope amount");
    f.settings[lockBypassOffset] = 1;
    f.apply();
    f.render(1440, false, 0, false, preview);
    check(hz() >= 15999 && (f.display[index] >> 48) == 0, "bypass restores the base peak target");
}

void collisionVoices() {
    using namespace trkr;
    auto configure = [](Fixture& f, int a, int b, int x, int y) {
        const std::array<int, groups> weights {a, b, x, y};
        f.settings[1] = 0;
        std::fill_n(f.settings.data() + gateOffset, cells, 0);
        for (int g = 0; g < groups; ++g) {
            auto* collision = f.settings.data() + collisionOffset + g * collisionWords;
            for (int other = 0; other < groups; ++other)
                f.settings[collisionPairOffset + g * groups + other] = g == other ? 0 : weights[g];
            collision[1] = 3;
            collision[3] = 2;
            std::copy_n(&f.patch(g, 3, 0), voiceWords, collision + collisionHeader);
            collision[collisionHeader + voiceWords + 2] = 100;
            collision[collisionHeader + voiceWords + 4] = 10;
        }
        f.path(0, 0, 24, {12, 13, 14, 15});
        f.path(0, 1, 24, {3, 9, 14, 21});
        f.path(0, 2, 24, {8, 10, 16, 17});
        f.path(0, 3, 24, {2, 4, 19, 23});
    };
    Fixture same;
    configure(same, 100, 0, 100, 100);
    same.apply();
    same.tick(47);
    check(!same.audible() && same.display[displayCollision] == 0, "crossings ahead do not play a Collision voice");
    same.tick(48);
    check(same.display[displayCollision] == 1, "a zero-weight head can collide but cannot win");
    same.render(256);
    check(same.audible() && same.midi.count == 0, "Collision makes onboard sound on a rest without adding MIDI");
    same.tick(95);
    check(same.display[displayCollision] == 0, "holding or leaving a crossing does not retrigger Collision");

    Fixture staggered;
    configure(staggered, 100, 100, 100, 100);
    staggered.path(0, 1, 36, {3, 9, 14, 21});
    staggered.dwell(0, 1, 0) = 24;
    staggered.apply();
    staggered.tick(60);
    check(staggered.position(0, 0) == 14 && staggered.position(0, 1) == 14
        && staggered.display[displayCollision] == 0, "a later arrival into an occupied cell stays silent");

    Fixture weighted;
    configure(weighted, 75, 25, 100, 100);
    weighted.apply();
    int winsA = 0, winsB = 0;
    for (int i = 0; i < 160; ++i) {
        weighted.tick(48 + 96 * i);
        int winner = int(weighted.display[displayCollision]);
        winsA += winner == 1;
        winsB += winner == 2;
    }
    check(winsA + winsB == 160 && winsA > 100 && winsA < 140,
        "only arriving weights enter the draw and 75:25 favors A");

    Fixture replace;
    configure(replace, 100, 0, 0, 0);
    for (int g = 0; g < groups; ++g) {
        replace.group(g, 2) = 3;
        replace.cell(2, g) = 100;
    }
    replace.settings[gateOffset + 14] = 1;
    replace.settings[gateOffset + 16] = 1;
    replace.apply();
    replace.tick(48);
    check(replace.display[displayCollision] == 1 && replace.midi.count == 1 && replace.midi.hits[0].channel == 2,
        "the Collision voice replaces both arriving hits, including MIDI, while an unrelated head still plays");
    check(!(replace.display[1 + planes * displayStride]) && !(replace.display[2 + planes * displayStride]),
        "neither of the replaced heads triggers a regular voice");

    Fixture fullReson;
    configure(fullReson, 0, 100, 0, 0);
    fullReson.settings[collisionOffset + collisionWords + 2] = int(Synthesis::FullReson);
    const std::array<int, fullResonWords> reson {1, 0, 100, 80, 4, 1000, 55, 35, 100, 100, 50, 0, 25, 0, 120, 50,
        10, 60, 40, 35, 20, 10, 91, 1, 10, 20, 0, 15, 80, 20000, 100, 0, 0};
    std::copy(reson.begin(), reson.end(), fullReson.settings.begin() + collisionResonOffset + fullResonWords);
    fullReson.apply();
    fullReson.tick(48);
    fullReson.render(256);
    check(fullReson.display[displayCollision] == 2 && fullReson.audible(),
        "the winning head plays its independent Full RESON Collision patch");

    Fixture fullTable;
    configure(fullTable, 100, 0, 0, 0);
    fullTable.settings[collisionOffset + 2] = int(Synthesis::FullTable);
    const std::array<int, fullTableWords> tone {
        2, 0, 80, 75, 1, 900, 20, 0, 0, 500, 0, 0, 18000, 0, 40, 160, 100, 15, 100, 20, 1,
        5, 4, 80, 7, 70, 50, 27100, 45, 85, 50, 400, 60, 4000, 5, 30, 1600, 0, 75, 20
    };
    std::copy(tone.begin(), tone.end(), fullTable.settings.begin() + collisionTableOffset);
    fullTable.apply();
    fullTable.tick(48);
    fullTable.render(256);
    check(fullTable.display[displayCollision] == 1 && fullTable.audible(),
        "the winning head plays its independent WT FULL Collision patch");

    Fixture fullFm;
    configure(fullFm, 100, 0, 0, 0);
    fullFm.settings[collisionOffset + 2] = int(Synthesis::FullFm);
    FullFmWords alternate {0, 0, 100, 75, 2, 10000, 170, 20, 20000, 230, 230, 100, 18000, 0, 0,
        600, 120, 0, 25, 20, 0, 70, 60, 0, 0, 750, 35, 1, 0, 1200, 20, 1};
    std::copy(alternate.begin(), alternate.end(), fullFm.settings.begin() + collisionFmOffset);
    fullFm.apply();
    fullFm.tick(48);
    fullFm.render(256);
    bool stereo = false;
    for (size_t i = 0; i < fullFm.pcm.size(); i += 2) stereo |= fullFm.pcm[i] != fullFm.pcm[i + 1];
    check(fullFm.display[displayCollision] == 1 && fullFm.audible() && stereo && fullFm.midi.count == 0,
        "the selected Collision voice plays its own stereo Full FM patch");

    Fixture pair;
    configure(pair, 0, 0, 0, 0);
    pair.settings[collisionPairOffset + 2] = 90; // A prefers X, and has no weight against B.
    pair.settings[collisionPairOffset + groups] = 100; // B wins against A.
    pair.apply();
    pair.tick(48);
    check(pair.display[displayCollision] == 2, "weights against a different opponent do not enter the draw");
    pair.path(0, 1, 24, {3, 9, 18, 21});
    pair.path(0, 2, 24, {8, 10, 14, 17});
    pair.apply();
    pair.frame = 0;
    pair.render(1, true, 0, true);
    pair.tick(48);
    check(pair.display[displayCollision] == 1, "the same head can win against X and lose against B");

    Fixture zeroPair;
    configure(zeroPair, 0, 0, 0, 0);
    zeroPair.settings[collisionPairOffset + 2] = 100;
    zeroPair.settings[gateOffset + 14] = 1;
    for (int g = 0; g < 2; ++g) {
        zeroPair.group(g, 2) = 3;
        zeroPair.cell(2, g) = 100;
    }
    zeroPair.apply();
    zeroPair.tick(48);
    check(zeroPair.display[displayCollision] == 0 && zeroPair.midi.count == 2,
        "a matchup with both weights at zero leaves both regular hits in place");

    Fixture simultaneous;
    configure(simultaneous, 100, 0, 100, 0);
    simultaneous.path(0, 3, 24, {2, 4, 16, 23});
    simultaneous.apply();
    simultaneous.tick(48);
    check(simultaneous.display[displayCollision] == 5, "two separate cells can each trigger a collision on the same frame");
}

void tempoExtremes() {
    using namespace trkr;
    const auto framesPerStep = [](int bpm) {
        const int numerator = Fixture::rate * 60 * stepTicks;
        const int denominator = bpm * ppqn;
        return (numerator + denominator - 1) / denominator;
    };
    for (int bpm : {1, 999}) {
        Fixture f;
        f.settings[0] = bpm;
        f.settings[straightOffset] = 1;
        f.group(0, 2) = 2;
        f.path(0, 0, stepTicks, {0, 1});
        f.apply();
        f.render(framesPerStep(bpm));
        check(f.position(0, 0) == 0 && f.midi.count == 1, "the second hit waits for its step at either tempo limit");
        f.render(1);
        check(f.position(0, 0) == 1 && f.midi.count == 1 && f.midi.hits[0].offset == 0,
            "the second hit lands on the correct frame at either tempo limit");
    }

    Fixture song;
    auto* arrangement = new Song{{song.settings}, {{0, stepTicks, 1}, {0, stepTicks, 999}}, 41, false};
    song.engine.swapSong(arrangement);
    song.render(framesPerStep(1));
    check((song.display[displaySong] & 255) == 1, "the 1 BPM row holds until its boundary");
    song.render(framesPerStep(999));
    check((song.display[displaySong] & 255) == 2, "the next row plays at 999 BPM");
    song.render(1);
    check((song.display[displaySong] & (1 << 16)) != 0, "the 999 BPM row ends at its own boundary");

    for (int bpm : {1, 999}) {
        MixFx effects;
        effects.prepare(Fixture::rate);
        std::array<int, fxControls> params {};
        params[DelayDivision] = 2;
        params[DelayReturn] = 100;
        effects.configure(params.data());
        effects.setTempo(bpm);
        const int lag = bpm == 1 ? Fixture::rate * 3 + 1 : int(std::round(Fixture::rate * 30.f / bpm));
        MixFx::Sends impulse {};
        impulse[Delay] = {1.f, 1.f};
        check(effects.process(impulse)[0] == 0.f, "the delay starts silent");
        for (int frame = 1; frame < lag; ++frame)
            check(effects.process({})[0] == 0.f, "no delay return before the expected repeat");
        check(effects.process({})[0] > 0.f, "the delay stays synced within its existing buffer limit");
    }
}

static void lowformAndMotion() {
    using namespace trkr;
    Fixture lowform(48000), acid(48000), forward(48000), events(48000);
    for (auto* f : {&lowform, &acid}) {
        f->group(0, 0) = lowformModel;
        f->patch(0, lowformModel, AmpSustain) = 80;
        auto* tone = f->settings.data() + lowformOffset + voiceWords + 1;
        for (int i = 0; i < lowformWords; ++i) {
            using namespace s3g_thru_lowform;
            tone[i] = int(std::round(defaults[i] * (i == tune || i == filter_env || i == punch ? 10 : 1)));
        }
        if (f == &acid) tone[s3g_thru_lowform::body] = 2;
        f->apply();
        f->render(5000, false, 1);
        check(f->audible(), "LOWFORM renders without a sample");
    }
    check(acid.pcm != lowform.pcm, "LOWFORM body selection changes synthesis");
    for (auto* f : {&forward, &events}) {
        f->group(0, 0) = motionModel;
        f->patch(0, motionModel, AmpSustain) = 100;
        std::vector<int16_t> wav(48000);
        for (size_t i = 0; i < wav.size(); ++i)
            wav[i] = int16_t(14000 * std::sin(i * .017 + .15 * std::sin(i * .035)));
        f->engine.swapSample(0, new Sample{48000, std::move(wav)});
        const int patch[MotionRead::words] = {50, 60, 100, 100, 0, f == &events ? 7 : 0, 400,
            0, 100, 5, 1, 100, 0, 65, 100, 50, 1, 0, 0, 2, 400, 2, 5, 0, 15, 0};
        std::copy_n(patch, MotionRead::words, f->settings.data() + motionOffset + voiceWords + 1);
        f->apply();
        f->render(6000, false, 1);
        check(f->audible(), "MOTION renders its assigned stereo sample");
    }
    check(events.pcm != forward.pcm, "MOTION event and continuous paths sound different");

}

static void physicalInstrumentsAndRests() {
    using namespace trkr;
    constexpr int kick[] = {43,310,42,1450,26,76,16,28,0,72,3,18,-8,100,100,-80,0};
    constexpr int medium[] = {124,760,40,65,56,76,28,72,6};
    constexpr int scanned[] = {0,24,79,120,12,75,15,24,1,30,25,15,0,0,4400,16};
    auto render = [&](int model, int changedField, int value, bool lock, bool preview) {
        auto f = std::make_unique<Fixture>(48000);
        int lane=2, cell=18;
        f->group(lane,0)=model;
        f->path(0,lane,24,{cell});
        f->path(2,lane,24,{});
        int* patch = f->settings.data() + physicalBase(model,lane);
        const int* src = model==membraneModel ? kick : model==mediumModel ? medium : scanned;
        const int fields = previewToneWords(model,Synthesis::FM);
        int* tone = patch + voiceWords + 3;
        std::copy_n(src,fields,tone);
        if (changedField >= 0) {
            if (lock) {
                f->settings[lockCountOffset]=1;
                const int base = model==membraneModel ? membraneField : model==mediumModel ? mediumField : scannedField;
                f->settings[lockOffset]=(lane*cells+cell)*lockFields+base+changedField;
                f->settings[lockOffset+1]=value;
            } else tone[changedField]=value;
        }
        f->apply();
        if (preview) {
            std::array<int,voiceWords+membraneWords> request{};
            std::copy_n(patch,voiceWords,request.data());
            std::copy_n(tone,fields,request.data()+voiceWords);
            f->engine.previewPreset(lane,model,0,0,8,0,request.data());
        }
        f->render(9000,false,preview ? 0 : 1<<lane);
        check(f->audible(),"physical voice renders through both playback and browser preview");
        return f->pcm;
    };
    for (int model : {membraneModel,mediumModel,scannedModel}) {
        int field=model==membraneModel ? 16 : model==mediumModel ? 8 : 13;
        int value=model==membraneModel ? 200 : model==mediumModel ? 10 : 1;
        auto normal=render(model,-1,0,false,false);
        auto changed=render(model,field,value,false,false);
        check(changed!=normal,"physical engine control changes PCM");
        check(changed==render(model,field,value,true,false),"trig lock produces the same audio as the engine setting");
        render(model,field,value,false,true);
    }

    Fixture f;
    f.path(0,0,24,{0,1});
    f.path(0,1,24,{0,1});
    for (int g=0;g<2;++g) { f.group(g,2)=2; f.path(2,g,24,{}); }
    f.settings[sliceOffset]=128; // Lane A blank, B plays the same cell.
    f.apply(); f.render(1);
    check(f.midi.count==1 && f.midi.hits[0].channel==1,"only the populated lane triggers at a shared cell");
    f.tick(24);
    check(f.position(0,0)==1 && f.midi.count==2,"both paths advance through the rest and play their next cell");
}

void gridPerformance() {
    using namespace trkr;
    Fixture f;
    for (int g=0;g<groups;++g) {
        f.path(0,g,24,{}); f.path(1,g,24,{}); f.path(2,g,24,{}); f.path(3,g,24,{});
    }
    f.path(0,0,24,{0,1,2,1,3}); f.group(0,2)=3;
    f.settings[1]=0;
    f.cell(1,7)=42; f.cell(2,7)=0; f.cell(3,7)=firstBurst;
    int* burst=f.settings.data()+burstOffset;
    burst[0]=2; burst[1]=0; burst[2]=0; burst[3]=90; burst[4]=250; burst[5]=3; burst[6]=70;
    f.apply();
    f.render(1);
    auto note=[&](int step,int expected) {
        f.tick(24*step);
        check(f.midi.count==1 && f.midi.hits[0].note==expected,"performed note at lane clock");
    };
    f.engine.setGridHold(0,0,3,3,1,0);
    note(1,49); note(2,49);
    f.engine.setGridHold(0,0,3,0,1,0);
    note(3,51); note(4,48); note(5,49);
    f.engine.setGridHold(-1,-1,0,0,1,0);
    note(6,49); // free clock is now on visit 1, regardless of the span length
    f.engine.setGridHold(0,0,4,2,-1,0);
    note(7,51); note(8,49); note(9,50); note(10,51);
    f.engine.setGridHold(0,1,7,7,1,0);
    note(11,49); check(f.midi.hits[0].velocity==42 && f.audible(),"off-path velocity cell drives audible note");
    f.engine.setGridHold(0,2,7,7,1,0);
    f.tick(24*12);
    check(f.midi.count==0 && f.position(0,0)==2,"zero probability skips without stopping lane");
    auto findEvent=[&](int plane,int cell,int velocity,bool sub) {
        for(int i=0;i<gridHistory;i++) {
            uint64_t e=f.display[displayGrid+i];
            if(e && int((e>>(plane*9))&511)==cell+1 && int((e>>45)&127)==velocity && bool((e>>52)&1)==sub) return true;
        }
        return false;
    };
    check(findEvent(2,7,0,false),"skipped visit reported with its held modifier");
    f.engine.setGridHold(0,3,7,7,1,0);
    f.tick(24*13+7);
    check(f.midi.count==2 && findEvent(3,7,f.midi.hits[0].velocity,true) &&
        findEvent(3,7,f.midi.hits[1].velocity,true),"Burst child ticks preserve played cells and velocity");
    f.engine.setGridHold(-1,-1,0,0,1,0);
    note(14,51);

    for(int ms:{-10,0,10}) {
        Fixture m;
        m.settings=f.settings; m.apply();
        m.engine.setGridHold(0,timingPlane,7,7,1,ms);
        m.pcm.resize(800);
        m.engine.render(m.pcm.data(),400,true,0,false,m.display.data(),m.midi,0,0,nullptr,nullptr,true);
        check(m.midi.count==1 && m.midi.hits[0].offset==(20+ms)*Fixture::rate/1000,
            "held microtime uses rack lookahead and preserves signed offsets");
    }
    int cc[groups]={16,17,18,19};
    f.engine.setBankControls(0,cc,true,false,15,100);
    f.engine.setGridHold(0,1,7,7,1,0);
    f.tick(24*15);
    check(f.midi.count==2 && f.midi.hits[0].velocity==48 && f.midi.hits[1].velocity==42,
        "paired MIDI CC uses held Fine value");
}

int main() {
    gridPerformance();
    physicalInstrumentsAndRests();
    visitMicrotimeAndQuantization();
    bankControlsAndMix();
    lowformAndMotion();
    headMeters();
    filterLockGlides();
    patternWideLockGlides();
    outputHighPass();
    tempoExtremes();
    stolenVoiceFade();
    clipboardGapPlayback();
    fullNoiseVoices();
    fullFmVoices();
    fullResonVoices();
    fullTableVoices();
    collisionVoices();
    filterLockReadout();
    filterPeakCutoff();
    attackCurveResponse();
    ampLockReadout();
    noiseWavesetsAndGlitch();
    samplePhraseEngines();
    grainCloudControls();
    weaveLayerControls();
    expandedSampleEngines();
    songBpmAndWarps();
    masterOutput();
    mixerSends();
    songKits();
    songLoopSections();
    drumBusCircuits();
    compactMixerUpdates();
    priorityDuck();
    priorityDuckRouting();
    crossBankPriorityDuck();
    stoppedBankContinuity(false);
    stoppedBankContinuity(true);
    workingLoads();
    layeredHeadWarps();
    presetAudition();
    cellModes();
    intermediateGridModes();
    Fixture dual;
    dual.path(0, 0, 24, {12, 13, 14, 15, 16, 17});
    dual.path(0, 1, 36, {3, 9, 15, 21, 27});
    dual.path(1, 0, 19, {6, 7, 8});
    dual.dwell(0, 1, 3) = dual.dwell(0, 1, 4) = 6;
    dual.dwell(1, 0, 2) = 34;
    dual.group(0, 2) = 3;
    dual.group(1, 2) = 2;
    dual.apply();
    dual.render(64);
    check(dual.audible() && dual.midi.count == 2, "BOTH and MIDI emit one event each");
    check(dual.midi.hits[0].offset == 0 && dual.midi.hits[0].velocity == 86,
        "trigger samples its own linked velocity head");
    dual.tick(24);
    check(dual.position(0, 0) == 13 && dual.position(1, 0) == 7 && dual.position(0, 1) == 3,
        "head clocks advance independently");
    check(dual.midi.count == 1 && dual.midi.hits[0].velocity == 87, "independent velocity read");
    dual.tick(71);
    check(dual.direction(0, 0) == 1 && dual.direction(0, 1) == 1, "future intersections do not bounce");
    dual.tick(72);
    check(dual.position(0, 0) == 15 && dual.position(0, 1) == 15 && (dual.display[2] & (1 << 15)),
        "shared cell flashes at actual contact");
    check(dual.direction(0, 0) == -1 && dual.direction(0, 1) == -1, "both moving heads reverse");
    dual.tick(73);
    check(dual.direction(0, 0) == -1 && dual.direction(0, 1) == -1, "sustained contact does not retrigger bounce");
    dual.render(2048, false);
    check(dual.position(0, 0) == 15, "pause freezes traversal");
    dual.tick(96);
    check(dual.position(0, 0) == 14, "next movement follows the reversed path");
    dual.cell(1, 4) = 125;
    dual.apply();
    dual.tick(108);
    check(dual.position(0, 0) == 14 && dual.position(0, 1) == 9, "value edits preserve live path phase");
    dual.tick(120);
    check(dual.position(0, 0) == 13, "the reversed head advances on its stored path");
    dual.render(1, true, 0, true);
    check(dual.position(0, 0) == 12 && dual.direction(0, 0) == 1, "rewind restores starts and direction");

    Fixture filtered;
    filtered.cell(2, 0) = 0;
    filtered.cell(2, 1) = 0;
    filtered.group(0, 2) = 2;
    filtered.apply();
    filtered.render(512);
    check(filtered.midi.count == 0 && !filtered.audible(), "zero chance suppresses sequenced hits");
    filtered.render(512, false, 1);
    check(filtered.midi.count == 1 && !filtered.audible(), "MIDI audition is independent of chance and audio");

    Fixture rhythm;
    rhythm.path(0, 0, 24, {0, 1, 2});
    rhythm.group(0, 2) = 3;
    rhythm.group(0, 4) = 2;
    rhythm.settings[trkr::gateOffset + 1] = 0;
    rhythm.cell(2, 1) = 0;
    rhythm.cell(0, 0) = 71;
    rhythm.apply();
    rhythm.tick(0);
    check(rhythm.midi.count == 1 && rhythm.midi.hits[0].note == 36,
        "a hit uses the kick's General MIDI note in Drum mode");
    rhythm.tick(24);
    check(rhythm.position(0, 0) == 1 && rhythm.midi.count == 0,
        "a rest suppresses the event without stopping the head");
    rhythm.render(32, false, 1);
    check(rhythm.midi.count == 0, "a rest does not audition the previous or stored note");
    rhythm.group(0, 0) = 5;
    rhythm.apply();
    rhythm.render(32, false, 0, false, 1 + trkr::groups * trkr::cells);
    check(rhythm.midi.count == 1 && rhythm.midi.hits[0].note == 39,
        "engine audition uses the clap's General MIDI note even on a rest");
    rhythm.patch(0, 5, trkr::DrumNote) = 62;
    rhythm.apply();
    rhythm.render(32, false, 0, false, 1 + trkr::groups * trkr::cells);
    check(rhythm.midi.count == 1 && rhythm.midi.hits[0].note == 62,
        "the engine-specific override reaches MIDI");
    rhythm.group(0, 4) = 0;
    rhythm.apply();
    rhythm.tick(48);
    check(rhythm.midi.count == 1 && rhythm.midi.hits[0].note == 50,
        "switching back to Note mode reads the original pitch payload");

    Fixture clock;
    clock.path(0, 0, 100, {10, 11, 12});
    clock.path(0, 1, 2, {20, 21, 22, 23, 24, 25, 26});
    clock.path(0, 2, 24, {40, 41, 42, 43});
    clock.path(0, 3, 24, {60, 61});
    clock.pathRate(0, 2) = 2;
    clock.pathRate(0, 3) = 0;
    clock.settings[trkr::straightOffset] = 15;
    clock.apply();
    clock.tick(12);
    check(clock.position(0, 0) == 10 && clock.position(0, 1) == 20
        && clock.position(0, 2) == 41 && clock.position(0, 3) == 60,
        "only the double-rate head moves on the first half-step");
    clock.tick(24);
    check(clock.position(0, 0) == 11 && clock.position(0, 1) == 21 && clock.position(0, 3) == 60,
        "short and long paths use the same 1x step clock");
    clock.tick(48);
    check(clock.position(0, 0) == 12 && clock.position(0, 1) == 22 && clock.position(0, 3) == 61,
        "half rate takes two clock steps per visit");
    clock.tick(72);
    check(clock.position(0, 0) == 10 && clock.position(0, 1) == 23,
        "a three-cell path wraps after three steps while the longer path continues");
    clock.tick(168);
    check(clock.position(0, 1) == 20, "a seven-cell path wraps after seven steps");

    for (const auto& rate : {std::array<int, 2>{3, 96}, {4, 72}, {5, 16}, {6, 8}, {7, 6}, {8, 3}}) {
        Fixture extended;
        extended.path(0, 0, 24, {10, 11});
        extended.pathRate(0, 0) = rate[0];
        extended.settings[trkr::straightOffset] = 1;
        extended.apply();
        extended.tick(rate[1] - 1);
        check(extended.position(0, 0) == 10, "extended rate holds until its step boundary");
        extended.tick(rate[1]);
        check(extended.position(0, 0) == 11, "extended rate advances on its step boundary");
        extended.tick(2 * rate[1]);
        check(extended.position(0, 0) == 10, "extended rate wraps the path on schedule");
    }

    Fixture timing;
    timing.path(0, 0, 12, {0, 1, 2});
    timing.dwell(0, 0, 1) = 36;
    timing.dwell(0, 0, 2) = 24;
    timing.apply();
    timing.tick(11);
    check(timing.position(0, 0) == 0, "warp holds the first cell for its captured dwell");
    timing.tick(24);
    check(timing.position(0, 0) == 1 && (timing.display[trkr::displayHeads] & 255) == 1,
        "warp advances after 12 ticks and publishes the visit index");
    timing.settings[trkr::straightOffset] = 1;
    timing.apply();
    timing.tick(39);
    check(timing.position(0, 0) == 1, "switching to straight preserves the current visit and its elapsed fraction");
    timing.tick(40);
    check(timing.position(0, 0) == 2, "the next visit starts after the scaled remainder");
    timing.tick(64);
    check(timing.position(0, 0) == 0, "straight mode advances every 24 ticks");
    timing.settings[trkr::straightOffset] = 0;
    timing.apply();
    timing.tick(76);
    check(timing.position(0, 0) == 1, "switching back restores the captured dwell");

    Fixture warped;
    warped.path(0, 0, 1, {70, 71, 72});
    warped.pathRate(0, 0) = 2;
    warped.dwell(0, 0, 1) = 1000;
    warped.dwell(0, 0, 2) = 1000;
    warped.apply();
    warped.tick(1);
    check(warped.position(0, 0) == 71, "a fast warped visit lasts at least one tick");
    warped.tick(35);
    check(warped.position(0, 0) == 72, "the captured timing stays uneven");
    warped.tick(36);
    check(warped.position(0, 0) == 70, "warp keeps the exact three-step loop at double rate");

    Fixture burst;
    burst.path(0, 0, 24, {0, 1});
    burst.cell(3, 0) = trkr::firstBurst;
    burst.group(0, 2) = 3;
    burst.group(0, 4) = 2;
    burst.settings[trkr::straightOffset] = 1;
    burst.settings[trkr::gateOffset + 1] = 0;
    int* child = burst.settings.data() + trkr::burstOffset;
    child[0] = 2;
    child[3] = 100;
    child[4] = 500;
    child[5] = 2;
    child[6] = 50;
    burst.apply();
    burst.tick(0);
    check(burst.midi.count == 1 && burst.midi.hits[0].note == 36, "burst starts from the resolved drum note");
    burst.tick(11);
    check(burst.midi.count == 0, "a later burst event waits for its within-visit position");
    burst.tick(12);
    check(burst.midi.count == 1 && burst.midi.hits[0].note == 38 && burst.midi.hits[0].velocity == 40,
        "burst child applies its pitch and velocity independently");
    burst.tick(35);
    check(burst.position(0, 0) == 1 && burst.midi.count == 0, "a rest suppresses the whole burst without changing dwell");

    Fixture song;
    song.path(0, 0, 24, {0, 1, 2});
    song.settings[trkr::straightOffset] = 1;
    auto* score = new trkr::Song {{song.settings}, {{0, 768}, {0, 384}}, 1, false};
    song.engine.swapSong(score);
    song.tick(384);
    check(song.position(0, 0) == 1 && (song.display[trkr::displaySong] & 255) == 1,
        "song repeats continue head phase");
    song.tick(768);
    check(song.position(0, 0) == 0 && (song.display[trkr::displaySong] & 255) == 2,
        "a separate row relaunches even when it uses the same pattern");
    song.tick(1152);
    check((song.display[trkr::displaySong] & (1 << 16)) != 0 && (song.display[0] & (int64_t(1) << 48)) == 0,
        "a non-looping song ends at the exact final bar");

    Fixture queued;
    queued.path(0, 0, 24, {0, 1, 2});
    auto firstPattern = queued.settings;
    queued.path(0, 0, 24, {70, 71, 72});
    queued.engine.swapSong(new trkr::Song {{firstPattern, queued.settings}, {{0, 768}, {1, 384}}, 2, true});
    queued.tick(1);
    queued.render(1, true, 0, false, 0, 2);
    queued.tick(383);
    check((queued.display[trkr::displaySong] & 255) == 1, "queued rows wait for the bar boundary");
    queued.tick(384);
    check(queued.position(0, 0) == 70 && (queued.display[trkr::displaySong] & 255) == 2,
        "queued pattern and heads switch together at the next bar");
    queued.tick(768);
    check(queued.position(0, 0) == 0 && (queued.display[trkr::displaySong] & 255) == 1, "loop returns to row one");
    queued.render(1, true, 0, false, 0, 2);
    queued.render(1, true, 0, true);
    check(queued.position(0, 0) == 0 && (queued.display[trkr::displaySong] & 65535) == 1,
        "rewinding resets the song immediately and discards a queued row");
    queued.engine.setSongLoop(false);
    queued.render(1152 * Fixture::tickFrames + 1);
    check((queued.display[trkr::displaySong] & (1 << 16)) != 0,
        "switching off Loop while playing stops at the end of the arrangement");

    Fixture cross;
    cross.path(0, 0, 24, {12, 13, 14, 15, 16});
    cross.path(0, 1, 36, {3, 9, 15, 21});
    cross.dwell(0, 1, 2) = cross.dwell(0, 1, 3) = 12;
    cross.settings[1] = 0;
    cross.apply();
    cross.tick(72);
    check(cross.display[2] != 0 && cross.direction(0, 0) == 1, "Cross shows contact and preserves direction");

    Fixture corner;
    corner.path(0, 0, 24, {240, 255});
    corner.path(0, 1, 24, {254, 255});
    corner.group(0, 2) = 3;
    corner.apply();
    corner.tick(24);
    check(corner.position(0, 0) == 255 && corner.position(0, 1) == 255,
        "the bottom-right cell survives the display encoding");
    check(static_cast<uint64_t>(corner.display[5]) == (uint64_t(1) << 63)
            && corner.direction(0, 0) == -1, "the last mask bit records a bottom-right bounce");
    std::array<int16_t, 128> previewAudio {};
    corner.engine.render(previewAudio.data(), 64, false, 0, false, corner.display.data(),
        corner.midi, 1 + 250);
    check(corner.midi.count == 1 && corner.midi.hits[0].note == 58 && corner.position(0, 0) == 255,
        "pitch preview reads the touched cell without moving the head");

    Fixture sample;
    sample.group(0, 0) = 7;
    sample.group(0, 5) = 2;
    sample.cell(0, 0) = 49;
    sample.apply();
    auto* source = new trkr::Sample {Fixture::rate, std::vector<int16_t>(512, -10000)};
    std::fill(source->stereo.begin() + 256, source->stereo.end(), 10000);
    check(sample.engine.swapSample(0, source) == nullptr, "sample ownership transfer");
    sample.render(32, false, 1);
    check(sample.audible() && sample.pcm.back() > 0, "numbered slice reads the selected region");
    delete sample.engine.swapSample(0, nullptr);
    sample.render(32, false, 1);
    check(!sample.audible(), "replaced media cannot leave a dangling voice");

    Fixture marked;
    marked.group(0, 0) = 7;
    marked.settings[trkr::synthesisOffset] = int(trkr::Synthesis::Table);
    marked.cell(0, 0) = 49;
    marked.apply();
    auto* unequal = new trkr::Sample {Fixture::rate, std::vector<int16_t>(512, 9000), {0, 38, 105}};
    std::fill(unequal->stereo.begin() + 76, unequal->stereo.begin() + 210, -12000);
    marked.engine.swapSample(0, unequal);
    marked.render(32, false, 1);
    check(marked.pcm.back() < 0, "slice playback addresses a WAV's unequal cue boundaries");
    delete marked.engine.swapSample(0, nullptr);
    marked.engine.swapSample(0, new trkr::Sample {Fixture::rate, std::vector<int16_t>(512, 12000)});
    marked.engine.setMixer(15, 0);
    marked.engine.previewSlice(0, 110, 170);
    marked.render(32, false);
    check(marked.audible() && marked.midi.count == 0, "draft preview uses the specified PCM region and sends no MIDI");
    marked.engine.previewSlice(-1, 0, 0);
    marked.render(60, false);
    check(marked.pcm.back() == 0, "stop ends draft audition");

    Fixture mixer;
    mixer.group(0, 2) = 3;
    mixer.settings[trkr::panOffset] = -100;
    mixer.apply();
    mixer.render(128, false, 1);
    auto energy = [](const Fixture& f, int channel) {
        int sum = 0;
        for (size_t i = channel; i < f.pcm.size(); i += 2) sum += std::abs(int(f.pcm[i]));
        return sum;
    };
    check(energy(mixer, 0) > 0 && energy(mixer, 1) == 0, "hard left routes the internal voice left");
    mixer.settings[trkr::panOffset] = 100;
    mixer.apply();
    mixer.render(48, false);
    check(energy(mixer, 0) > 0 && energy(mixer, 1) > 0, "live pan ramps an active voice");
    mixer.render(128, false);
    check(energy(mixer, 0) == 0 && energy(mixer, 1) > 0, "pan reaches hard right");
    mixer.group(0, 1) = 0;
    mixer.apply();
    mixer.render(48, false);
    mixer.render(128, false, 1);
    check(!mixer.audible() && mixer.midi.count == 1 && mixer.midi.hits[0].velocity == 80,
        "zero internal level leaves MIDI enabled and preserves its velocity");

    Fixture mixes;
    mixes.group(0, 2) = mixes.group(1, 2) = 3;
    mixes.settings[trkr::panOffset] = -100;
    mixes.settings[trkr::panOffset + 1] = 100;
    mixes.engine.setMixer(1, 0);
    mixes.apply();
    mixes.render(128, false, 3);
    check(energy(mixes, 0) == 0 && energy(mixes, 1) > 0 && mixes.midi.count == 2
        && mixes.midi.hits[0].velocity == 80, "a recalled mute is silent immediately and keeps both MIDI routes");

    mixes.engine.setMixer(1, 3);
    mixes.render(128, false, 3);
    check(energy(mixes, 0) == 0 && energy(mixes, 1) > 0, "mute takes precedence with multiple solos");
    mixes.engine.setMixer(0, 3);
    mixes.render(48, false);
    mixes.render(128, false, 3);
    check(energy(mixes, 0) > 0 && energy(mixes, 1) > 0, "multiple soloed strips can play together");
    mixes.engine.setMixer(0, 1);
    mixes.render(48, false);
    mixes.render(128, false, 3);
    check(energy(mixes, 0) > 0 && energy(mixes, 1) == 0 && mixes.midi.count == 2,
        "solo silences the other onboard strip with its MIDI still present");

    mixes.group(0, 2) = 2;
    mixes.apply();
    mixes.render(48, false);
    mixes.render(128, false, 3);
    check(energy(mixes, 0) == 0 && energy(mixes, 1) > 0 && mixes.midi.count == 2,
        "a solo on a MIDI-only strip cannot silence the onboard mix");

    Fixture held, shaped;
    for (auto* f : {&held, &shaped}) {
        f->group(0, 0) = 6;
        f->patch(0, 6, trkr::AmpAttack) = 10;
        f->patch(0, 6, trkr::AmpDecay) = 20;
        f->patch(0, 6, trkr::AmpSustain) = 50;
        f->patch(0, 6, trkr::AmpRelease) = 60;
        f->patch(0, 6, trkr::Gate) = 40;
        f->engine.swapSample(0, new trkr::Sample {Fixture::rate, std::vector<int16_t>(2400, 12000)});
    }
    shaped.patch(0, 6, trkr::Cutoff) = 100;
    shaped.patch(0, 6, trkr::FilterAmount) = 100;
    shaped.patch(0, 6, trkr::FilterAttack) = 30;
    shaped.patch(0, 6, trkr::FilterRelease) = 40;
    held.apply();
    shaped.apply();
    held.render(1000, false, 1);
    shaped.render(1000, false, 1);
    check(held.pcm[0] == 0 && held.pcm[96 * 2] > held.pcm[48 * 2], "attack ramps up to the peak");
    check(std::abs(beforeOutput(held.pcm[330 * 2]) * 2 - beforeOutput(held.pcm[96 * 2])) < 4, "decay reaches the sustain level");
    check(held.pcm[670 * 2] > 0 && held.pcm[960 * 2] == 0, "release decays after the gate then ends");
    check(energy(shaped, 0) > 0 && held.pcm != shaped.pcm, "filter ADSR shapes the onboard signal");

    for (int model = 0; model < trkr::drumModels; ++model) {
        Fixture clean, hit;
        for (auto* f : {&clean, &hit}) {
            f->group(0, 0) = model;
            f->group(0, 2) = 3;
            f->group(0, 4) = 2;
            f->patch(0, model, trkr::DrumNote) = 38;
        }
        int* tone = hit.settings.data() + trkr::drumOffset + model * trkr::drumWords;
        const int excited[] = {19, 60, 177, 250, 120, 48, 72, 150};
        std::copy_n(excited, trkr::drumWords, tone);
        clean.apply();
        hit.apply();
        clean.render(1024, false, 1);
        hit.render(1024, false, 1);
        check(hit.audible() && clean.pcm != hit.pcm, "all drum engines respond to synthesis edits");
        check(hit.midi.count == 1 && hit.midi.hits[0].note == 38,
            "the MIDI note override is independent of drum tuning and synthesis");
    }

    Fixture referenceFm, reson, table;
    for (auto* f : {&referenceFm, &reson, &table}) {
        f->group(0, 2) = 3;
        f->group(0, 4) = 2;
        f->patch(0, 0, trkr::DrumNote) = 52;
    }
    auto assignSynthesis = [](Fixture& f, trkr::Synthesis engine, const std::array<int, 8>& params) {
        f.settings[trkr::synthesisOffset] = int(engine);
        int offset = trkr::synthesisPatchOffset + (int(engine) - 1) * trkr::synthesisWords;
        std::copy(params.begin(), params.end(), f.settings.begin() + offset);
        f.apply();
        f.render(1024, false, 1);
    };
    referenceFm.apply();
    referenceFm.render(1024, false, 1);
    assignSynthesis(reson, trkr::Synthesis::Reson, {1, 560, 62, 39, 46, 18, 3, 100});
    assignSynthesis(table, trkr::Synthesis::Table, {1, 12, 62, 90, 31, 74, 34, 3});
    check(reson.audible() && table.audible() && reson.pcm != table.pcm
        && reson.pcm != referenceFm.pcm && table.pcm != referenceFm.pcm, "all three synthesis families render distinct hits");
    for (auto* f : {&referenceFm, &reson, &table})
        check(f->midi.count == 1 && f->midi.hits[0].note == 52, "selecting synthesis keeps the drum routing");
    Fixture shortReson, glassTable;
    assignSynthesis(shortReson, trkr::Synthesis::Reson, {1, 60, 62, 39, 46, 18, 3, 100});
    assignSynthesis(glassTable, trkr::Synthesis::Table, {7, 12, 62, 90, 31, 74, 34, 3});
    check(energy(shortReson, 0) < energy(reson, 0), "resonator decay controls the body tail");
    check(glassTable.pcm != table.pcm && glassTable.audible(), "wavetable family selection changes the output");

    Fixture whole, split;
    whole.settings[0] = split.settings[0] = 127;
    whole.path(0, 0, 19, {0, 1, 2});
    split.path(0, 0, 19, {0, 1, 2});
    whole.apply();
    split.apply();
    whole.render(10000);
    for (int offset = 0; offset < 10000; offset += 192) {
        split.render(std::min(192, 10000 - offset));
        check(std::equal(split.pcm.begin(), split.pcm.end(), whole.pcm.begin() + offset * 2),
            "musical clock is independent of block partition");
    }
    std::cout << "TRKR plane engine tests passed\n";
}
