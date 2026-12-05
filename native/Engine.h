#pragma once

#include <array>
#include <bitset>
#include <cstdint>
#include <vector>

namespace trkr {
constexpr int groups = 4, planes = 4, cells = 256, maxPoints = 256, ppqn = 96;
constexpr int groupOffset = 2 + planes * cells, groupWords = 6;
constexpr int headOffset = groupOffset + groups * groupWords, headWords = 2 + 2 * maxPoints;
constexpr int gateOffset = headOffset + planes * groups * headWords;
constexpr int drumNoteOffset = gateOffset + cells, settingsSize = drumNoteOffset + groups;
constexpr int displayStride = 6;
constexpr int displaySize = 1 + planes * displayStride + groups, blockFrames = 192, midiCapacity = 32;

struct Sample {
    int rate;
    std::vector<int16_t> stereo;
};

struct MidiHit {
    int offset, channel, note, velocity;
};

struct MidiBlock {
    std::array<MidiHit, midiCapacity> hits {};
    int count = 0;
};

class Engine {
public:
    explicit Engine(int rate);
    ~Engine();
    Engine(const Engine&) = delete;
    Engine& operator=(const Engine&) = delete;
    void configure(const int* words);
    void render(int16_t* stereo, int frames, bool playing, int pads, int jump, bool rewind,
                int64_t* display, MidiBlock& midi, int preview = 0);
    void reopen(int rate);
    Sample* swapSample(int group, Sample* sample);

private:
    struct Head {
        std::array<int, maxPoints> cell {}, time {};
        int count = 1, rate = 1, index = 0, direction = 1, remaining = 0, jump = -1;
        bool fresh = true;
        int position() const { return jump < 0 ? cell[index] : jump; }
        int duration() const;
        bool advance();
    };
    struct Group {
        int model = 0, gain = 80, output = 1, channel = 9, mode = 0, slices = 8, drumNote = 36;
        Sample* sample = nullptr;
    };
    struct Voice {
        float level = 0, sweep = 1, step = 0, sine = 0, cosine = 1, ds = 0, dc = 1;
        float noiseLow = 0, tone = 0;
        uint32_t noise = 1;
        int age = 0, model = 0;
        const Sample* sample = nullptr;
        int start = 0, end = 0;
        double position = 0, speed = 0;
    };
    struct Strike { int note, velocity, fx; };
    struct Repeat { Strike strike {}; int64_t frame = 0; };

    void reset();
    void jumpTo(int encoded);
    void step(int pads, int offset, MidiBlock& midi);
    void hit(int group, int offset, MidiBlock& midi, bool manual, int previewCell = -1);
    void fire(int group, Strike strike, int offset, MidiBlock& midi);
    std::array<float, 2> sound(Voice& voice);
    void describe(int64_t* display, bool playing) const;
    static uint32_t random(uint32_t& seed);

    int rate_, bpm_ = 124, bounce_ = 1, phase_ = 0;
    int64_t tick_ = -1, frame_ = 0;
    uint32_t seed_ = 0xf67c924bu;
    std::array<std::array<int, cells>, planes> table_ {};
    std::bitset<cells> hitsEnabled_;
    std::array<std::array<Head, groups>, planes> heads_ {};
    std::array<Group, groups> group_ {};
    std::array<std::array<Voice, 2>, groups> voices_ {};
    std::array<std::array<Repeat, 2>, groups> repeat_ {};
    std::array<std::bitset<cells>, planes> contacts_ {};
    std::array<std::array<int64_t, cells>, planes> flashes_ {};
    std::array<int64_t, groups> hits_ {};
    std::array<float, 128> ratios_ {};
    std::array<float, 6> decay_ {}, pitchStep_ {};
    float sweepDecay_ = 1;
};
}
