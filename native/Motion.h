#pragma once
#include <array>
#include <cstdint>

namespace trkr {

struct MotionRead {
    enum Field {
        Locus, FieldWidth, Speed, Join, Path, Sound, PacketRate, RateBasis, PathRate,
        Step, Seed, Travel, Jitter, Duty, MotorRate, MotorSymmetry, MotorShape,
        Trigger, Overlap, Layers, EventRate, Repeats, EventStep, PitchScatter, LevelVariation, Curve, words
    };
    struct Segment {
        double position = 0, speed = 0;
        int start = 0, end = 0, age = 0, frames = 0;
        float gain = 0;
    };
    std::array<int, words> patch {};
    std::array<Segment, 4> segments {};
    double phase = 0, center = 0, width = 0;
    double phaseStep = 0, sourceStep = 0, eventAnchor = 0;
    int regionStart = 0, regionEnd = 0, joinFrames = 0, eventIndex = 0, slot = 0;
    int nextEvent = 0, packetFrame = 0, packetLength = 1, motorFrame = 0, motorLength = 1;
    uint32_t cycle = 0;
    bool backwards = false, initialized = false;
    std::array<float, 2> last {}, tail {};
    int fade = 0;
};

}
