#include "Engine.h"

#include <algorithm>
#include <cmath>

namespace trkr {
namespace {
bool hasGlide(int packed) { return packed >= lockGlideEncoding / 2; }
int lockValue(int packed) { return hasGlide(packed) ? packed - lockGlideEncoding : packed; }

float filterValue(int field, int value, int rate) {
    switch (field) {
        case GlideCutoff: return std::log2(float(std::clamp(value, 40, 18000)));
        case GlideResonance: return 2.f - .017f * std::clamp(value, 0, 100);
        case GlideAmount: return .04f * std::clamp(value, -100, 100);
        case GlidePeak:
            return value > 0 ? std::log2(std::clamp(float(value), 40.f, std::min(20000.f, .43f * rate))) : 0.f;
        default: return 0.f;
    }
}
}

void Engine::configureLocks(const int* words) {
    const int options = words[lockBypassOffset];
    const bool bypassed = (options & lockBypassFlag) != 0;
    glideAllLocks_ = (options & lockGlideAllFlag) != 0;
    lockCount_ = bypassed ? 0 : std::clamp(words[lockCountOffset], 0, lockCapacity);
    if (bypassed) {
        clearLockGlides();
        glideHeads_ = 0;
        return;
    }

    int heads = 0;
    std::array<std::array<int, glideFields>, groups> counts {};
    for (int i = 0; i < lockCount_; ++i) {
        auto& lock = locks_[i];
        lock = {words[lockOffset + i * 2], words[lockOffset + i * 2 + 1]};
        if (lock.key < 0 || lock.key >= groups * cells * lockFields) continue;
        const int group = lock.key / (cells * lockFields);
        if (hasGlide(lock.value)) heads |= 1 << group;
        if (!glideAllLocks_) continue;
        const auto field = std::find(glideLockFields.begin(), glideLockFields.end(), lock.key % lockFields);
        if (field == glideLockFields.end()) continue;
        const auto index = field - glideLockFields.begin();
        if (index == GlidePeak && lockValue(lock.value) <= 0) continue;
        if (++counts[group][index] >= 2) heads |= 1 << group;
    }

    // Finish an interrupted sweep at its current value. New strikes use
    // the current lock settings, and explicitly enabled cell glides keep running.
    for (int g = 0; g < groups; ++g) {
        if (!(glideHeads_ & (1 << g))) continue;
        for (int field = 0; field < glideFields; ++field) {
            auto& glide = lockGlides_[g][field];
            if (!glide.active()) continue;
            if ((heads & (1 << g)) && startsLockGlide(findGlideLock(g, glide.startCell, field), field)) continue;
            const float value = glide.value(glideFrame_);
            const LockGlide stopped {glideFrame_, glideFrame_, value, value, glide.startCell};
            for (auto& voice : voices_[g])
                if (voice.level > 0.f) attachLockGlide(voice, field, stopped);
            glide = {};
        }
    }
    glideHeads_ = heads;
}

void Engine::clearLockGlides() {
    lockGlides_ = {};
    for (auto& pair : voices_)
        for (auto& voice : pair) {
            voice.filterDirty |= voice.filterGlideMask != 0;
            voice.filterGlideMask = 0;
        }
}

float Engine::LockGlide::value(int64_t frame) const {
    if (frame >= end) return target;
    const float progress = float(frame - begin) / (end - begin);
    return start + (target - start) * progress;
}

void Engine::attachLockGlide(Voice& voice, int field, const LockGlide& glide) {
    voice.filterGlides[field] = glide;
    voice.filterGlideMask |= 1 << field;
    voice.filtered = voice.filterDirty = true;
}

const Engine::CellLock* Engine::findGlideLock(int group, int cell, int field) const {
    const int key = (group * cells + cell) * lockFields + glideLockFields[field];
    const auto end = locks_.begin() + lockCount_;
    const auto it = std::lower_bound(locks_.begin(), end, key, [](const CellLock& lock, int key) { return lock.key < key; });
    return it != end && it->key == key ? &*it : nullptr;
}

bool Engine::startsLockGlide(const CellLock* lock, int field) const {
    return lock && (glideAllLocks_ || hasGlide(lock->value)) && (field != GlidePeak || lockValue(lock->value) > 0);
}

void Engine::updateLockGlides(int group) {
    const auto& path = heads_[0][group];
    const int cell = path.position();

    for (int field = 0; field < glideFields; ++field) {
        auto& playing = lockGlides_[group][field];
        const auto* from = findGlideLock(group, cell, field);
        const bool repeatedStart = playing.active() && cell == playing.startCell;
        const bool arriving = from && !repeatedStart;
        const bool starts = arriving && startsLockGlide(from, field);
        if (!starts && !playing.active()) continue;

        const float start = arriving ? filterValue(field, lockValue(from->value), rate_) : playing.value(glideFrame_);
        const int origin = starts ? cell : playing.startCell;
        const CellLock* to = nullptr;
        int ticks = 0;
        if (starts || !arriving) {
            int visit = path.index;
            for (int step = 1; step < path.count; ++step) {
                ticks += path.visitDuration(visit);
                visit = (visit + path.direction + path.count) % path.count;
                const int address = path.cell[visit];
                if (address == origin) continue;
                to = findGlideLock(group, address, field);
                if (to) break;
            }
        }
        // An OFF peak has no log frequency. It ends the glide at that visit.
        if (field == GlidePeak && to && lockValue(to->value) == 0) to = nullptr;

        const auto now = glideFrame_;
        LockGlide next {now, now, start, start, origin};
        if (to) {
            next.target = filterValue(field, lockValue(to->value), rate_);
            next.end += std::max<int64_t>(1, framesAfterTicks(group, ticks, 1));
        }
        // A lock needs a distinct destination before it changes a held voice.
        if (to || playing.active())
            for (auto& voice : voices_[group])
                if (voice.level > 0) attachLockGlide(voice, field, next);
        playing = to ? next : LockGlide {};
    }
}

void Engine::applyFilterGlides(const Voice& voice, float& cutoff, float& damping, float& amount) const {
    const int mask = voice.filterGlideMask;
    const auto value = [&](int field) { return voice.filterGlides[field].value(glideFrame_); };
    if (mask & (1 << GlideCutoff)) cutoff = std::exp2(value(GlideCutoff));
    if (mask & (1 << GlideResonance)) damping = value(GlideResonance);
    const float peak = (mask & (1 << GlidePeak)) ? value(GlidePeak) : voice.peakCutoffLog;
    if (peak > 0) amount = peak - std::log2(cutoff);
    else if (mask & (1 << GlideAmount)) amount = value(GlideAmount);
}
}
