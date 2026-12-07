#include "Engine.h"

#include <algorithm>
#include <cstdlib>
#include <initializer_list>
#include <iostream>
#include <vector>

namespace {
void check(bool condition, const char* message) {
    if (condition) return;
    std::cerr << message << '\n';
    std::exit(1);
}

struct Fixture {
    static constexpr int rate = 9600;
    static constexpr int tickFrames = 60;
    trkr::Engine engine {rate};
    std::array<int, trkr::settingsSize> settings {};
    std::array<int64_t, trkr::displaySize> display {};
    trkr::MidiBlock midi;
    std::vector<int16_t> pcm;
    int frame = 0;

    Fixture() {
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
    int& pathRate(int p, int g) { return settings[trkr::headOffset + (p * trkr::groups + g) * trkr::headWords + 1]; }
    int& dwell(int p, int g, int i) {
        return settings[trkr::headOffset + (p * trkr::groups + g) * trkr::headWords + 3 + 2 * i];
    }
    int& patch(int g, int engine, int field) {
        int offset = engine >= trkr::cutModel ? trkr::voicePatchOffset(g, engine)
            : trkr::voiceOffset + (g * trkr::engineCount + engine) * trkr::voiceWords;
        return settings[offset + field];
    }
    void path(int p, int g, int ticks, std::initializer_list<int> cells) {
        int index = trkr::headOffset + (p * trkr::groups + g) * trkr::headWords;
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
    check(unity.pcm[1022] > 0 && boosted.pcm[1022] >= 4 * unity.pcm[1022] - 3
            && boosted.pcm[1022] <= 4 * unity.pcm[1022] + 4,
        "master gain raises both channels without changing the voice");
    check(unity.midi.count == 1 && boosted.midi.count == 1
            && unity.midi.hits[0].velocity == boosted.midi.hits[0].velocity,
        "master gain leaves MIDI velocity alone");

    Fixture hot;
    prepare(hot, 32766, 8.f);
    check(hot.pcm[1022] >= 29'200 && hot.pcm[1022] <= 29'205
            && std::abs(hot.pcm[1022] - 2 * hot.pcm[1023]) <= 1
            && hot.display[trkr::displayPeak] == hot.pcm[1022],
        "the linked limiter caps peaks near -1 dBFS while preserving stereo balance");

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
        std::copy(f.settings.begin() + mixFxOffset, f.settings.end(), words.begin() + 2 * groups);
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

int main() {
    filterLockReadout();
    noiseWavesetsAndGlitch();
    samplePhraseEngines();
    songBpmAndWarps();
    masterOutput();
    mixerSends();
    songKits();
    songLoopSections();
    drumBusCircuits();
    compactMixerUpdates();
    priorityDuck();
    priorityDuckRouting();
    workingLoads();
    layeredHeadWarps();
    presetAudition();
    cellModes();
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
    check(std::abs(held.pcm[330 * 2] * 2 - held.pcm[96 * 2]) < 3, "decay reaches the sustain level");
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
