#include "Engine.h"

#include <algorithm>
#include <cstdlib>
#include <iostream>
#include <vector>

namespace {
void check(bool condition, const char* message) {
    if (condition) return;
    std::cerr << message << '\n';
    std::exit(1);
}

struct Fixture {
    trkr::Engine engine {48000};
    std::array<int, trkr::settingsSize> pattern {};
    std::array<int64_t, trkr::displaySize> display {};
    std::vector<int16_t> pcm;

    Fixture() {
        for (int lane = 0; lane < trkr::laneCount; ++lane) {
            int* words = pattern.data() + lane * trkr::settingsPerLane;
            words[0] = 16 - lane * 4;
            words[1] = 7;
            words[2] = 5;
            words[5] = 0xffff;
            words[6] = lane;
            words[7] = 80;
            for (int target = 0; target < trkr::laneCount; ++target) words[9 + target * 2] = 1;
        }
    }
    int& word(int lane, int field) { return pattern[lane * trkr::settingsPerLane + field]; }
    void render(int frames, bool playing = true, int pad = 0, int bias = 0, int bridge = 0) {
        pcm.resize(frames * 2);
        engine.render(pcm.data(), frames, playing, pad, bias, bridge, display.data());
    }
    bool audible() const {
        return std::any_of(pcm.begin(), pcm.end(), [](int16_t sample) { return sample != 0; });
    }
    int kind(int lane) const { return int(display[lane + 2] >> 16) & 3; }
    int source(int lane) const { return int(display[lane + 2] >> 18) & 3; }
    int row(int lane, int col) const { return int(display[lane + 2] >> (col * 4)) & 15; }
};
}

int main() {
    Fixture f;
    f.word(0, 3) = 1;
    f.word(0, 12) = 100;
    f.word(0, 13) = 2;
    f.word(2, 14) = 100;
    f.word(3, 8) = 100;
    f.engine.configure(f.pattern.data());
    f.render(192);
    check(f.audible() && f.kind(0) == 1 && f.display[1] == 1, "authored hit and scheduled arrival");
    f.render(96000, false);
    check(f.kind(0) == 0, "paused activity flash clears");
    f.render(192, false);
    check(!f.audible(), "pausing lets voices decay to silence");
    check(f.display[1] == 1 && f.row(0, 0) == 0, "pause preserves pending tick and column phase");
    f.render(11422);
    check(f.kind(2) == 2 && f.source(2) == 0, "arrival fires across lanes at absolute tick");
    check(f.row(2, 0) == 2 && f.display[1] == 1, "arrival can forward on an open route");
    f.render(5806);
    check(f.kind(3) == 2 && f.source(3) == 2 && f.display[1] == 0, "depth stops a third hop");
    f.render(5807);
    check(f.row(3, 0) == 0 && f.row(3, 1) == 4 && f.row(3, 2) == 4, "columns wrap independently");

    Fixture live;
    live.word(0, 5) = 0;
    live.engine.configure(live.pattern.data());
    live.render(192, false, 1);
    check(live.audible() && live.kind(0) == 3 && live.display[1] == 0, "stopped pads audition");
    live.render(192, true, 1, 0, 2);
    check(live.display[1] == 1, "momentary bridge bypasses the saved route gate");
    live.render(5806);
    check(live.kind(1) == 2 && live.source(1) == 0 && live.display[1] == 0,
        "bridge release preserves a committed arrival");

    Fixture quiet;
    quiet.word(0, 12) = 1;
    quiet.engine.configure(quiet.pattern.data());
    quiet.render(192, true, 1, -35);
    check(quiet.display[1] == 0, "Thin offsets enabled route chance");

    Fixture small;
    Fixture large;
    small.word(0, 3) = large.word(0, 3) = 0xffff;
    small.engine.configure(small.pattern.data());
    large.engine.configure(large.pattern.data());
    large.render(20000);
    for (int offset = 0; offset < 20000; offset += 192) {
        small.render(std::min(192, 20000 - offset));
        check(std::equal(small.pcm.begin(), small.pcm.end(), large.pcm.begin() + offset * 2),
            "trigger timing and audio must be independent of render block boundaries");
    }
    std::cout << "TRKR scheduler and drum smoke passed\n";
}
