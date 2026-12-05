#pragma once

#include <cstdint>
#include <vector>

namespace trkr {
std::vector<int> detectSlices(const std::vector<int16_t>& stereo, int rate, int sensitivity);
}
