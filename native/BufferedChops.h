#pragma once

#include <array>
#include <cstdint>
#include <vector>

namespace trkr {

class BufferedChops {
public:
    using Stereo = std::array<float, 2>;
    static constexpr int lanes = 4;
    using Frame = std::array<Stereo, lanes>;
    enum class Action { Mark, Trigger };

    struct Settings {
        int ticks, repeats, speed;
        bool resume;
        int preRollMs = 0;
    };

    void prepare(int rate);
    bool cue(int slot, Action action, int bpm, Settings settings);
    bool freezesTransport() const { return playing_ && resume_; }
    Frame process(const Frame& live);

private:
    struct Mark {
        std::vector<Frame> expired;
        int64_t start = 0;
        int length = 0, bpm = 120, anchor = -1;
    };

    struct Playback {
        int mark = -1, start = 0, samples = 0, seam = 0, speed = 100;
        int period = 0, frame = 0, passes = 0;

        bool active() const { return mark >= 0; }
    };

    struct Trigger {
        Playback clip;
        int slot = 0, repeats = 0;
        bool resume = false;
        int64_t readyAt = 0;
    };

    void start(const Trigger& trigger);
    const Frame& readMark(const Mark& mark, int offset) const;
    Frame read(const Playback& playback, int phase) const;
    Frame next(Playback& playback, const Frame& live) const;

    std::vector<Frame> history_;
    // The two saved cues and the two sides of a crossfade can refer to different marks.
    std::array<Mark, 4> marks_;
    std::array<int, 2> cueMarks_ {};
    Playback current_, outgoing_;
    Trigger pending_;
    int64_t written_ = 0;
    int rate_ = 0, write_ = 0, currentSlot_ = 0, repeatLimit_ = 0;
    int fadeFrames_ = 2, crossfadeFrame_ = 0, wetFrame_ = 0;
    bool playing_ = false, rendered_ = false, resume_ = false;
};

} // namespace trkr
