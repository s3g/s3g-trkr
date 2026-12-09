#include "BufferedChops.h"
#include "Tempo.h"

#include <algorithm>

namespace trkr {
namespace {
constexpr int maxCaptureSeconds = 2;
constexpr int unitySpeed = 100;
constexpr int maxSpeed = 400;
constexpr int maxPreRollMs = 500;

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
    history_.resize(rate * maxCaptureSeconds + fadeFrames_ * maxSpeed / unitySpeed);
    for (auto& mark : marks_) {
        mark.expired.resize(history_.size());
        mark.length = 0;
    }
    cueMarks_.fill(-1);
    current_ = outgoing_ = {};
    pending_ = {};
    written_ = write_ = wetFrame_ = 0;
    playing_ = rendered_ = false;
}

bool BufferedChops::cue(int slot, Action action, int bpm, Settings settings) {
    if (slot < 0 || slot >= int(cueMarks_.size())) return false;
    if (action == Action::Mark) {
        if (written_ == 0) return false;
        if (pending_.clip.active() && pending_.slot == slot) pending_ = {};
        // The slot being re-marked only needs its old capture if a reader still uses it.
        int index = 0;
        while (index == cueMarks_[1 - slot] || index == current_.mark || index == outgoing_.mark) ++index;
        auto& mark = marks_[index];
        const int preRollMs = std::clamp(settings.preRollMs, 0, maxPreRollMs);
        mark.anchor = -1;
        if (preRollMs == 0) {
            mark.length = int(std::min<int64_t>(written_, rate_ * maxCaptureSeconds));
            mark.start = written_ - mark.length;
        } else {
            const int preRoll = int((int64_t(rate_) * preRollMs + 500) / 1000);
            const int64_t anchor = std::max<int64_t>(0, written_ - preRoll);
            // Keep extra history for the loop seam, then reserve the entire forward capture.
            mark.start = std::max<int64_t>(0, anchor - fadeFrames_ * maxSpeed / unitySpeed);
            mark.anchor = int(anchor - mark.start);
            mark.length = int(history_.size());
        }
        mark.bpm = std::clamp(bpm, minBpm, maxBpm);
        cueMarks_[slot] = index;
        return true;
    }
    if (action != Action::Trigger) return false;
    if (pending_.clip.active() && pending_.slot == slot && pending_.repeats == 0) {
        pending_ = {};
        return true;
    }
    if (playing_ && repeatLimit_ == 0 && currentSlot_ == slot) {
        playing_ = false;
        return true;
    }
    const int index = cueMarks_[slot];
    if (index < 0) return false;
    const auto& mark = marks_[index];
    const int divisor = mark.bpm * ppqn;
    const int ticks = std::clamp(settings.ticks, ppqn / 8, 2 * ppqn);
    const int wanted = int((int64_t(rate_) * 60 * ticks + divisor / 2) / divisor);
    const int length = std::clamp(wanted, 1, mark.anchor < 0 ? mark.length : rate_ * maxCaptureSeconds);
    const int loopStart = mark.anchor < 0 ? mark.length - length : mark.anchor;
    const int speed = std::clamp(settings.speed, 25, maxSpeed);
    const int seam = std::min({(fadeFrames_ * speed + unitySpeed - 1) / unitySpeed, length / 4, loopStart});
    Playback clip;
    clip.mark = index;
    clip.start = loopStart - seam;
    clip.speed = speed;
    clip.seam = seam;
    clip.samples = length + seam;
    clip.period = std::max(1, (length * unitySpeed + speed / 2) / speed);
    const Trigger trigger {
        clip, slot, std::clamp(settings.repeats, 0, 16), settings.resume, mark.start + loopStart + length
    };
    pending_ = {};
    if (trigger.readyAt <= written_) start(trigger);
    else pending_ = trigger;
    return true;
}

void BufferedChops::start(const Trigger& trigger) {
    if (current_.active() && rendered_) {
        outgoing_ = current_;
        crossfadeFrame_ = 0;
    }
    current_ = trigger.clip;
    currentSlot_ = trigger.slot;
    repeatLimit_ = trigger.repeats;
    resume_ = trigger.resume;
    playing_ = true;
    rendered_ = false;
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
    const int fade = playback.seam * unitySpeed / playback.speed;
    const int age = playback.frame++;
    if (playback.frame == playback.period) {
        playback.frame = 0;
        if (playback.passes < 16) ++playback.passes;
    }
    Frame wet = read(playback, age * playback.speed + playback.seam * unitySpeed);
    if (fade > 0 && age >= playback.period - fade) {
        const int offset = age - (playback.period - fade);
        const auto head = read(playback, playback.seam * unitySpeed + (offset - fade) * playback.speed);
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
    if (pending_.clip.active() && written_ >= pending_.readyAt) {
        start(pending_);
        pending_ = {};
    }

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
