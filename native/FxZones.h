#pragma once

#include "thru/s3g_fx/s3g_buffer_processor.h"

#include <array>
#include <vector>

namespace trkr {

class FxZones {
public:
    static constexpr int lanes = 4, sites = 5, parameterCount = 20;
    static constexpr int fieldWords = lanes + 3 * sites, words = fieldWords + parameterCount;
    using Stereo = std::array<float, 2>;

    void prepare(int rate);
    void configure(const int* words, int returnLevel);
    void position(int x, int y);
    void advance();
    bool active(int lane) const { return lane_[lane].target != 0 || lane_[lane].send != 0; }
    Stereo process(int lane, Stereo input, int bpm);

private:
    struct Repeat {
        int age = 0, cycle = 0, start = 0, outgoing = 0, length = 0;
        int previousLength = 0;
        bool rejoining = false;
    };
    struct Spool {
        int age = 0, brake = 0, recovery = 0;
        double position = 0;
    };
    struct Lane {
        std::vector<Stereo> buffer;
        s3g::BufferProcessor overrideBuffer;
        Repeat stutter, rerun;
        Spool spool;
        int write = 0, filled = 0, bpm = 0;
        float send = 0, target = 0;
        bool overrideActive = false;

        Stereo read(double position) const;
        int wrap(int position) const;
        Stereo repeat(Repeat& state, Stereo input, int desired, int repeats, float gate, int seam);
        Stereo brake(Stereo input, int brakeFrames, int recoveryFrames, float reverse, int lead, int seam);
    };

    void configureOverride();
    std::array<Lane, lanes> lane_;
    std::array<int, 3 * sites> field_ {500, 500, 0, 500, 100, 0, 900, 500, 0, 500, 900, 0, 100, 500, 0};
    std::array<int, parameterCount> params_ {80, 83, 8, 450, 76, 450, 420, 3,
        160, 100, 65, 34, 28, 12, 140, 25, 0, 0, 0, 0};
    std::array<float, sites> weight_ {1.f}, target_ {1.f};
    int x_ = -1, y_ = -1, rate_ = 48000;
    float wetReturn_ = 1.f, returnTarget_ = 1.f;
    float slew_ = .005f;
};

}
