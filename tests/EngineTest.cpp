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
    void render(int frames, bool playing = true, int pads = 0, int jump = 0, bool rewind = false) {
        pcm.resize(frames * 2);
        engine.render(pcm.data(), frames, playing, pads, jump, rewind, display.data(), midi);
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
}

int main() {
    Fixture dual;
    dual.path(0, 0, 24, {12, 13, 14, 15, 16, 17});
    dual.path(0, 1, 36, {3, 9, 15, 21, 27});
    dual.path(1, 0, 19, {6, 7, 8});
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
    dual.render(64, false, 1, 1 + 29);
    check(dual.position(0, 0) == 29 && dual.midi.count == 1 && dual.midi.hits[0].note == 53,
        "an off-path jump reads and auditions the chosen cell");
    dual.tick(132);
    check(dual.position(0, 0) == 13, "off-path jump rejoins the running path");
    dual.render(1, true, 0, 0, true);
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
    rhythm.settings[trkr::drumNoteOffset] = 36;
    rhythm.settings[trkr::gateOffset + 1] = 0;
    rhythm.cell(2, 1) = 0;
    rhythm.cell(0, 0) = 71;
    rhythm.apply();
    rhythm.tick(0);
    check(rhythm.midi.count == 1 && rhythm.midi.hits[0].note == 36,
        "an X uses the group's fixed MIDI note in Drum mode");
    rhythm.tick(24);
    check(rhythm.position(0, 0) == 1 && rhythm.midi.count == 0,
        "a rest suppresses the event without stopping the head");
    rhythm.render(32, false, 1);
    check(rhythm.midi.count == 0, "a rest does not audition the previous or stored note");
    rhythm.group(0, 4) = 0;
    rhythm.apply();
    rhythm.tick(48);
    check(rhythm.midi.count == 1 && rhythm.midi.hits[0].note == 50,
        "switching back to Note mode reads the original pitch payload");

    Fixture cross;
    cross.path(0, 0, 24, {12, 13, 14, 15, 16});
    cross.path(0, 1, 36, {3, 9, 15, 21});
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
    corner.engine.render(previewAudio.data(), 64, false, 0, 0, false, corner.display.data(),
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
