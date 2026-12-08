#include "BufferedChops.h"
#include "Tempo.h"

#include <algorithm>

namespace trkr {
namespace {
constexpr int maxCaptureSeconds = 2;
constexpr int unitySpeed = 100;

void blend(BufferedChops::Frame& from, const BufferedChops::Frame& to, float amount) {
    for (int g = 0; g < BufferedChops::lanes; ++g)
        for (int ch = 0; ch < 2; ++ch)
            from[g][ch] += amount * (to[g][ch] - from[g][ch]);
}
}

void BufferedChops::prepare(int rate) {
    rate_ = rate;
    fadeFrames_ = std::max(2, rate / 250);
    crossfadeFrame_ = fadeFrames_;
    history_.resize(rate * maxCaptureSeconds);
    for (auto& mark : marks_) {
        mark.expired.resize(history_.size());
        mark.length = 0;
    }
    cueMarks_.fill(-1);
    current_ = outgoing_ = {};
    written_ = write_ = wetFrame_ = 0;
    playing_ = rendered_ = false;
}

bool BufferedChops::cue(int slot, Action action, int bpm, Settings settings) {
    if (slot < 0 || slot >= int(cueMarks_.size())) return false;
    if (action == Action::Mark) {
        if (written_ == 0) return false;
        // The slot being re-marked only needs its old capture if a reader still uses it.
        int index = 0;
        while (index == cueMarks_[1 - slot] || index == current_.mark || index == outgoing_.mark) ++index;
        auto& mark = marks_[index];
        mark.length = int(std::min<int64_t>(written_, history_.size()));
        mark.start = written_ - mark.length;
        mark.bpm = std::clamp(bpm, minBpm, maxBpm);
        cueMarks_[slot] = index;
        return true;
    }
    if (action != Action::Trigger) return false;
    if (playing_ && repeatLimit_ == 0 && currentSlot_ == slot) {
        playing_ = false;
        return true;
    }
    const int index = cueMarks_[slot];
    if (index < 0) return false;
    if (current_.active() && rendered_) {
        outgoing_ = current_;
        crossfadeFrame_ = 0;
    }

    const auto& mark = marks_[index];
    const int divisor = mark.bpm * ppqn;
    const int ticks = std::clamp(settings.ticks, ppqn / 8, 2 * ppqn);
    const int wanted = int((int64_t(rate_) * 60 * ticks + divisor / 2) / divisor);
    const int length = std::clamp(wanted, 1, mark.length);
    const int speed = std::clamp(settings.speed, 25, 400);
    const int preRoll = std::min({(fadeFrames_ * speed + unitySpeed - 1) / unitySpeed,
        length / 4, mark.length - length});
    current_ = {};
    current_.mark = index;
    current_.start = mark.length - length - preRoll;
    current_.speed = speed;
    current_.preRoll = preRoll;
    current_.samples = length + preRoll;
    current_.period = std::max(1, (length * unitySpeed + speed / 2) / speed);
    currentSlot_ = slot;
    repeatLimit_ = std::clamp(settings.repeats, 0, 16);
    resume_ = settings.resume;
    playing_ = true;
    rendered_ = false;
    return true;
}

const BufferedChops::Frame& BufferedChops::readMark(const Mark& mark, int offset) const {
    const int64_t frame = mark.start + offset;
    const int capacity = int(history_.size());
    if (frame < written_ - capacity) return mark.expired[offset];
    return history_[frame % capacity];
}

BufferedChops::Frame BufferedChops::read(const Playback& playback, int phase) const {
    const auto& mark = marks_[playback.mark];
    const int source = std::min(phase / unitySpeed, playback.samples - 1);
    Frame wet = readMark(mark, playback.start + source);
    const int fraction = phase % unitySpeed;
    if (fraction != 0 && source + 1 < playback.samples)
        blend(wet, readMark(mark, playback.start + source + 1), float(fraction) / unitySpeed);
    return wet;
}

BufferedChops::Frame BufferedChops::next(Playback& playback, const Frame& live) const {
    if (!playback.active()) return live;
    const int fade = playback.preRoll * unitySpeed / playback.speed;
    const int age = playback.frame++;
    if (playback.frame == playback.period) {
        playback.frame = 0;
        if (playback.passes < 16) ++playback.passes;
    }
    Frame wet = read(playback, age * playback.speed + playback.preRoll * unitySpeed);
    if (fade > 0 && age >= playback.period - fade) {
        const int offset = age - (playback.period - fade);
        const auto head = read(playback, playback.preRoll * unitySpeed + (offset - fade) * playback.speed);
        blend(wet, head, float(offset + 1) / fade);
    }
    return wet;
}

BufferedChops::Frame BufferedChops::process(const Frame& live) {
    const int capacity = int(history_.size());
    // Preserve marked frames as they leave the ring. Mark and trigger never copy an entire take.
    const int64_t expired = written_ - capacity;
    if (expired >= 0) {
        for (auto& mark : marks_) {
            const int64_t offset = expired - mark.start;
            if (offset >= 0 && offset < mark.length) mark.expired[offset] = history_[write_];
        }
    }
    history_[write_] = live;
    ++written_;
    if (++write_ == capacity) write_ = 0;

    if (!current_.active()) return live;
    if (!playing_ && wetFrame_ == 0) {
        current_ = outgoing_ = {};
        crossfadeFrame_ = fadeFrames_;
        return live;
    }
    rendered_ = true;
    Frame wet = next(current_, live);
    if (crossfadeFrame_ < fadeFrames_) {
        auto previous = next(outgoing_, live);
        blend(previous, wet, float(crossfadeFrame_++) / (fadeFrames_ - 1));
        wet = previous;
        if (crossfadeFrame_ == fadeFrames_) outgoing_ = {};
    }
    Frame mixed = live;
    blend(mixed, wet, float(wetFrame_) / (fadeFrames_ - 1));
    wetFrame_ = std::clamp(wetFrame_ + (playing_ ? 1 : -1), 0, fadeFrames_ - 1);
    if (repeatLimit_ > 0 && current_.passes >= repeatLimit_) playing_ = false;
    return mixed;
}

} // namespace trkr
