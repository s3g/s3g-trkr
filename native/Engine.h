#pragma once

#include <array>
#include <cstdint>

namespace trkr {

constexpr int laneCount = 4;
constexpr int maxRows = 16;
constexpr int settingsPerLane = 16;
constexpr int settingsSize = laneCount * settingsPerLane;
constexpr int blockFrames = 192;
constexpr int displaySize = 6;

class Engine {
public:
    explicit Engine(int rate);
    void configure(const int* words);
    void render(int16_t* stereo, int frames, bool playing, int pads,
                int chanceOffset, int bridge, int64_t* display);
    void reopen(int rate);

private:
    struct Route {
        int chance = 0;
        int span = 1;
    };
    struct Lane {
        std::array<int, 3> length {16, 16, 16};
        std::array<int, 3> masks {};
        int model = 0;
        int gain = 80;
        std::array<Route, laneCount> routes {};
    };
    struct Arrival {
        int64_t tick = -1;
        int lane = 0;
        int source = 0;
        int depth = 0;
    };
    struct Voice {
        float sine = 0, cosine = 1, stepSine = 0, stepCosine = 1;
        float envelope = 0, pitchEnvelope = 0, lowNoise = 0, phase = 0;
        int model = 0;
        int age = 0;
        uint32_t noise = 1;
    };
    struct Flash {
        int row = 0, source = 0, kind = 0;
        int64_t expires = 0;
    };

    int row(int lane, int column) const;
    void fire(int lane, int source, int depth, int kind, bool travel);
    void step(int pads);
    void schedule(int source, int destination, int span, int depth);
    float renderVoice(Voice& voice);
    void describe(int64_t* display) const;
    static uint32_t random(uint32_t& seed);

    int rate_;
    int64_t frame_ = 0;
    int64_t tick_ = -1;
    int framesToTick_ = 0;
    bool playing_ = false;
    int chanceOffset_ = 0;
    int bridge_ = 0;
    uint32_t probabilitySeed_ = 0xf67c924bu;
    std::array<Lane, laneCount> lanes_ {};
    std::array<std::array<Voice, 2>, laneCount> voices_ {};
    std::array<Flash, laneCount> flashes_ {};
    std::array<Arrival, 32> pending_ {};
    std::array<float, 6> decay_ {};
    std::array<float, 6> pitchStep_ {};
    float pitchFade_ = 0;
};

}
