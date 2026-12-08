#pragma once

#include <array>

namespace trkr {
enum class Synthesis { FM, Reson, Table, FullFm, FullReson, FullTable };
constexpr bool fullSynthesis(Synthesis synthesis) {
    return synthesis >= Synthesis::FullFm && synthesis <= Synthesis::FullTable;
}

struct ResonPatch {
    static constexpr int modes = 8;
    struct Mode { float ratio, level, fall; };
    std::array<Mode, modes> mode {};
    float strike = 0, noise = 0, noiseFall = 0;
    static ResonPatch prepare(const int* words, int rate);
};

struct TablePatch {
    int bank = 0;
    float shape = 0, scan = 0, scanFall = 0, bend = 0, pitchFall = 0;
    float impact = 0, noise = 0, noiseFall = 0;
    static TablePatch prepare(const int* words, int rate);
};

class TableWaves {
public:
    static const TableWaves& get();
    static float detail(float step);
    float read(int bank, float phase, float shape, float detail) const;

private:
    static constexpr int banks = 8, frames = 8, size = 256, levels = 5;
    using Cycle = std::array<float, size + 1>;
    using Shape = std::array<Cycle, levels>;
    std::array<std::array<Shape, frames>, banks> waves_ {};
    TableWaves();
};
}
