#pragma once

#include <array>
#include <bitset>
#include <cstdint>
#include <vector>

namespace trkr {
constexpr int groups = 4, planes = 4, cells = 256, maxPoints = 256, ppqn = 96;
constexpr int stepTicks = ppqn / 4;
constexpr int groupOffset = 2 + planes * cells, groupWords = 6;
constexpr int headOffset = groupOffset + groups * groupWords, headWords = 2 + 2 * maxPoints;
constexpr int gateOffset = headOffset + planes * groups * headWords;
constexpr int drumNoteOffset = gateOffset + cells, voiceOffset = drumNoteOffset + groups;
constexpr int engineCount = 8, voiceWords = 14;
constexpr int panOffset = voiceOffset + groups * engineCount * voiceWords;
constexpr int straightOffset = panOffset + groups, settingsSize = straightOffset + 1;
enum VoiceField {
    DrumNote, AmpAttack, AmpDecay, AmpSustain, AmpRelease, Gate, Tune, Cutoff,
    Resonance, FilterAmount, FilterAttack, FilterDecay, FilterSustain, FilterRelease
};
constexpr int displayStride = 6;
constexpr int displayHeads = 1 + planes * displayStride + groups;
constexpr int displaySize = displayHeads + planes, blockFrames = 192, midiCapacity = 32;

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
        std::array<int, maxPoints> cell {}, time {}, warped {};
        int count = 1, rate = 1, index = 0, direction = 1, remaining = 0, jump = -1;
        bool fresh = true, straight = false;
        int position() const { return jump < 0 ? cell[index] : jump; }
        int duration() const;
        void setWarpDurations(int recordedTicks);
        bool advance();
    };
    struct Envelope {
        int attack = 1, decay = 1, gate = 1, release = 1;
        float sustain = 0, atRelease = 0;
        float held(int frames) const;
        float at(int frames) const;
        bool finished(int frames) const;
    };
    struct Group {
        int model = 0, output = 1, channel = 9, mode = 0, slices = 8, drumNote = 36;
        Sample* sample = nullptr;
        Envelope amplitude, filter;
        float tune = 1, cutoff = 18000, damping = 2, amount = 0;
        float left = 0, right = 0, targetLeft = 0, targetRight = 0, deltaLeft = 0, deltaRight = 0;
        int mixFrames = 0;
    };
    struct Voice {
        Envelope amplitude, filter;
        float level = 0, lastAmp = 0, sweep = 1, step = 0, sine = 0, cosine = 1, ds = 0, dc = 1;
        float noiseLow = 0, tone = 0, tone2 = 0;
        float cutoff = 0, damping = 2, amount = 0, a1 = 1, a2 = 0, a3 = 0;
        std::array<float, 2> integrator1 {}, integrator2 {};
        bool filtered = false;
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
    float drum(Voice& voice, int age);
    void filter(Voice& voice, std::array<float, 2>& signal, int age) const;
    Envelope envelope(const int* data, int start) const;
    void describe(int64_t* display, bool playing) const;
    static uint32_t random(uint32_t& seed);

    int rate_, bpm_ = 124, bounce_ = 1, phase_ = 0;
    bool mixerReady_ = false;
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
    std::array<float, 6> sweepDecay_ {}, pitchStep_ {};
};
}
