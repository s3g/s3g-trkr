#pragma once

#include "DrumSynthesis.h"
#include "FullFm.h"
#include "FullReson.h"
#include "FullTable.h"
#include "FullNoise.h"
#include "LowformVoice.h"
#include "Motion.h"
#include "MembraneKick.h"
#include "MediumBody.h"
#include "ScannedVoice.h"
#include "thru/thru_reson_density.h"
#include "MixFx.h"
#include "PriorityDuck.h"
#include "Tempo.h"
#include <array>
#include <bitset>
#include <cstdint>
#include <memory>
#include <variant>
#include <vector>

namespace trkr {
constexpr int groups = 4, planes = 4, cells = 256, maxPoints = 256;
constexpr int timingPlane = planes, sheets = planes + 1;
constexpr int stepTicks = ppqn / 4;
constexpr int clockOne = 65536;
constexpr int maxWarpTicks = maxPoints * stepTicks * 4;
constexpr int groupOffset = 2 + planes * cells, groupWords = 6;
constexpr int headOffset = groupOffset + groups * groupWords, headWords = 2 + 2 * maxPoints;
constexpr int gateOffset = headOffset + planes * groups * headWords;
constexpr int drumNoteOffset = gateOffset + cells, voiceOffset = drumNoteOffset + groups;
constexpr int engineCount = 8, voiceWords = 14;
constexpr int panOffset = voiceOffset + groups * engineCount * voiceWords;
constexpr int straightOffset = panOffset + groups, drumOffset = straightOffset + 1;
constexpr int drumModels = 6, drumWords = 8, burstOffset = drumOffset + groups * drumModels * drumWords;
constexpr int firstBurst = 5, burstSlots = 8, burstEvents = 8, burstWords = 1 + 3 * burstEvents;
constexpr int synthesisOffset = burstOffset + burstSlots * burstWords, synthesisPatchOffset = synthesisOffset + groups;
constexpr int synthesisWords = 8, sliceOffset = synthesisPatchOffset + groups * drumModels * 2 * synthesisWords;
// Slice IDs occupy seven bits. Signed cell timing lives in the upper bits of the same word.
inline constexpr int cellMicrotimeBits = 8, neutralMicrotimeOverride = 21;

inline int visitMicrotime(const int* words, int lane, int packedVisit, int cell) {
    int override = packedVisit >> 8;
    return override == neutralMicrotimeOverride ? 0 : override != 0 ? override
        : words[sliceOffset + lane * cells + cell] >> cellMicrotimeBits;
}
constexpr int gridSizeOffset = sliceOffset + groups * cells;
inline int activeGridSize(int code) {
    constexpr std::array<int, 5> sizes {16, 8, 12, 10, 14}; // Pattern.GRID_SIZES_BY_CODE
    return code >= 0 && code < int(sizes.size()) ? sizes[code] : sizes.front();
}
constexpr int lockBypassOffset = gridSizeOffset + 1, lockCountOffset = lockBypassOffset + 1, lockOffset = lockCountOffset + 1;
constexpr int lockCapacity = 1024;
constexpr int lockBypassFlag = 1, lockGlideAllFlag = 2;
constexpr int cutField = 38, textureField = 44, grainField = 52, weaveField = 58;
constexpr int noiseField = 64, wavesetField = 70, glitchField = 76, glitchWords = 4;
constexpr int fullFmField = glitchField + glitchWords, fullFmWords = s3g_thru_fm::fields;
constexpr int fullResonField = fullFmField + fullFmWords, fullResonWords = s3g_thru_reson::fields + 1;
constexpr int fullTableField = fullResonField + fullResonWords, fullTableWords = s3g_thru_table::fields;
constexpr int fullNoiseField = fullTableField + fullTableWords, fullNoiseWords = s3g_thru_noise::fields;
constexpr int filterPeakField = fullNoiseField + fullNoiseWords;
constexpr int grainControlsField = filterPeakField + 1;
enum GrainControl {
    GrainWindow, GrainPitch, GrainBias, GrainReverse, GrainSizeVar, GrainLevelVar, GrainTiming, GrainScatter,
    GrainProcess, GrainAmount, GrainSkew, GrainRegions, GrainAdvance, GrainQuality, GrainPosition,
    GrainField, GrainSpeed, grainControlWords
};
constexpr int grainBaseWords = 6;
constexpr int weaveControlsField = grainControlsField + grainControlWords;
enum WeaveControl {
    WeavePitch, WeaveShape, WeaveReverse, WeaveSpray, WeaveBias, WeaveDurationVar, WeavePitchVar,
    WeaveLevelVar, WeaveAdvance, WeavePosition, WeaveField, WeaveSpeed, weaveControlWords
};
constexpr int weaveBaseWords = 6;
constexpr int sampleEngineField = weaveControlsField + weaveControlWords;
enum SampleEngineControl {
    SamplePlay, SamplePosition, SampleField, SampleSpeed, SampleJoin, SampleStretch, SampleRatio,
    SlicePlay, SlicePosition, SliceField, SliceSpeed, SliceJoin, SliceMap, SliceCount, SlicePreroll,
    CutClock, CutDivision, CutRate, CutTimeVar, CutDuty, CutMap, CutRegions, CutPoly, CutPosition, CutField, CutSpeed,
    TextureSubHz, TextureMap, TextureRegions, TextureScale, TexturePosition, TextureField, TextureSpeed,
    WaveAdvance, WaveProcess, WaveDepth, WaveDetail, WaveField, WaveSpeed, sampleEngineWords
};
constexpr int lowformField = sampleEngineField + sampleEngineWords, lowformWords = s3g_thru_lowform::fields;
constexpr int motionField = lowformField + lowformWords, motionWords = MotionRead::words;
constexpr int ampCurveField = motionField + motionWords, filterCurveField = ampCurveField + 1;
constexpr int membraneField = filterCurveField + 1, membraneWords = rout::MembraneKick::FieldCount;
constexpr int mediumField = membraneField + membraneWords, mediumWords = 9;
constexpr int scannedField = mediumField + mediumWords, scannedWords = rout::ScannedVoice::FieldCount;
constexpr int lockFields = scannedField + scannedWords;
inline constexpr std::array<int, sampleEngineWords> sampleEngineDefaults {
    0, 50, 100, 100, 5, 0, 100,
    0, 50, 100, 100, 5, 0, 8, 0,
    0, 0, 400, 0, 100, 0, 8, 0, 50, 100, 100,
    0, 0, 8, 0, 50, 100, 100,
    0, 0, 100, 0, 100, 100
};
inline constexpr std::array<int, grainControlWords> grainDefaults {
    5, 100, 1, 0, 0, 0, 0, 0, 0, 0, 0, 8, 0, 1, 50, 100, 100
};
inline constexpr std::array<int, weaveControlWords> weaveDefaults {
    100, 3, 0, 0, 1, 0, 0, 0, 0, 50, 100, 100
};
constexpr int maxToneWords = fullNoiseWords;
constexpr int extendedToneWords(Synthesis synthesis) {
    switch (synthesis) {
        case Synthesis::FullFm: return fullFmWords;
        case Synthesis::FullReson: return fullResonWords;
        case Synthesis::FullTable: return fullTableWords;
        default: return synthesisWords;
    }
}
constexpr int extendedToneField(Synthesis synthesis) {
    if (synthesis == Synthesis::FullTable) return fullTableField;
    return synthesis == Synthesis::FullReson ? fullResonField : fullFmField;
}
constexpr int mixFxOffset = lockOffset + 2 * lockCapacity, fxControlOffset = mixFxOffset + groups * fxBusses;
constexpr int duckOffset = fxControlOffset + fxControls;
constexpr int phraseOffset = duckOffset + PriorityDuck::controls, phraseWords = voiceWords + synthesisWords;
constexpr int mixerWords = 2 * groups + phraseOffset - mixFxOffset;
static_assert(groups == PriorityDuck::parts);
constexpr int sliceModel = 7, cutModel = 8, textureModel = 9, grainModel = 10, weaveModel = 11;
constexpr int noiseModel = 12, wavesetModel = 13, fullNoiseModel = 14, legacyModelCount = 15;
constexpr int lowformModel = 15, motionModel = 16, membraneModel = 17, mediumModel = 18, scannedModel = 19, modelCount = 20, sliceMode = 3;
struct SampleEngineLayout {
    int first, words, base;
};
constexpr SampleEngineLayout sampleEngineLayout(int model) {
    switch (model) {
        case 6: return {SamplePlay, SlicePlay - SamplePlay, 0};
        case sliceModel: return {SlicePlay, CutClock - SlicePlay, 0};
        case cutModel: return {CutClock, TextureSubHz - CutClock, 6};
        case textureModel: return {TextureSubHz, WaveAdvance - TextureSubHz, 8};
        case wavesetModel: return {WaveAdvance, sampleEngineWords - WaveAdvance, 6};
        default: return {};
    }
}
constexpr int previewToneWords(int model, Synthesis synthesis) {
    if (model == membraneModel) return membraneWords;
    if (model == mediumModel) return mediumWords;
    if (model == scannedModel) return scannedWords;
    if (model == lowformModel) return lowformWords;
    if (model == motionModel) return motionWords;
    const auto layout = sampleEngineLayout(model);
    if (layout.words) return layout.base + layout.words;
    if (model == grainModel) return grainBaseWords + grainControlWords;
    if (model == weaveModel) return weaveBaseWords + weaveControlWords;
    return model == fullNoiseModel ? fullNoiseWords : extendedToneWords(synthesis);
}
constexpr int glitchFx = firstBurst + burstSlots, maxGlitchMs = 160;
constexpr int extendedOffset = phraseOffset + groups * (noiseModel - engineCount) * phraseWords;
constexpr int glitchOffset = extendedOffset + groups * (fullNoiseModel - noiseModel) * phraseWords;
constexpr int collisionOffset = glitchOffset + groups * glitchWords;
constexpr int collisionHeader = 4, collisionWords = collisionHeader + phraseWords;
constexpr int collisionPairOffset = collisionOffset + groups * collisionWords;
constexpr int fullFmOffset = collisionPairOffset + groups * groups;
constexpr int collisionFmOffset = fullFmOffset + groups * drumModels * fullFmWords;
constexpr int fullResonOffset = collisionFmOffset + groups * fullFmWords;
constexpr int collisionResonOffset = fullResonOffset + groups * drumModels * fullResonWords;
constexpr int fullTableOffset = collisionResonOffset + groups * fullResonWords;
constexpr int collisionTableOffset = fullTableOffset + groups * drumModels * fullTableWords;
constexpr int fullNoiseOffset = collisionTableOffset + groups * fullTableWords;
constexpr int collisionNoiseOffset = fullNoiseOffset + groups * (voiceWords + fullNoiseWords);
constexpr int filterPeakOffset = collisionNoiseOffset + groups * fullNoiseWords;
constexpr int collisionPeakOffset = filterPeakOffset + groups * legacyModelCount;
constexpr int grainControlsOffset = collisionPeakOffset + groups;
constexpr int collisionGrainOffset = grainControlsOffset + groups * grainControlWords;
constexpr int weaveControlsOffset = collisionGrainOffset + groups * grainControlWords;
constexpr int collisionWeaveOffset = weaveControlsOffset + groups * weaveControlWords;
constexpr int sampleEngineOffset = collisionWeaveOffset + groups * weaveControlWords;
constexpr int collisionSampleEngineOffset = sampleEngineOffset + groups * sampleEngineWords;
constexpr int legacyXyOffset = collisionSampleEngineOffset + groups * sampleEngineWords;
constexpr int lowformOffset = legacyXyOffset + 39, lowformPatchWords = voiceWords + 1 + lowformWords;
constexpr int collisionLowformOffset = lowformOffset + groups * lowformPatchWords;
constexpr int motionOffset = collisionLowformOffset + groups * lowformWords, motionPatchWords = voiceWords + 1 + motionWords;
constexpr int collisionMotionOffset = motionOffset + groups * motionPatchWords;
constexpr int legacyXyReturnOffset = collisionMotionOffset + groups * motionWords;
constexpr int timingPathOffset = legacyXyReturnOffset + 1;
constexpr int attackCurveOffset = timingPathOffset + groups * headWords;
constexpr int collisionCurveOffset = attackCurveOffset + 2 * groups * (motionModel + 1);
constexpr int physicalOffset = collisionCurveOffset + 2 * groups;
constexpr int physicalWords = voiceWords + 3 + 2 * membraneWords;
constexpr int physicalBase(int model, int lane) {
    return physicalOffset + ((model - membraneModel) * groups + lane) * physicalWords;
}
constexpr int settingsSize = physicalBase(modelCount, 0);
constexpr int pathOffset(int plane, int lane) {
    return (plane == timingPlane ? timingPathOffset : headOffset + plane * groups * headWords) + lane * headWords;
}
bool hasMicrotime(const int* words);
constexpr int fullNoisePatchOffset(int group) {
    return fullNoiseOffset + group * (voiceWords + fullNoiseWords);
}
constexpr int fullFmPatchOffset(int group, int model) {
    return fullFmOffset + (group * drumModels + model) * fullFmWords;
}
constexpr int fullResonPatchOffset(int group, int model) {
    return fullResonOffset + (group * drumModels + model) * fullResonWords;
}
constexpr int fullTablePatchOffset(int group, int model) {
    return fullTableOffset + (group * drumModels + model) * fullTableWords;
}
constexpr int extendedPatchOffset(Synthesis synthesis, int group, int model) {
    if (synthesis == Synthesis::FullTable)
        return model < 0 ? collisionTableOffset + group * fullTableWords : fullTablePatchOffset(group, model);
    if (synthesis == Synthesis::FullReson)
        return model < 0 ? collisionResonOffset + group * fullResonWords : fullResonPatchOffset(group, model);
    return model < 0 ? collisionFmOffset + group * fullFmWords : fullFmPatchOffset(group, model);
}
constexpr int voicePatchOffset(int group, int model) {
    if (model >= membraneModel) return physicalBase(model, group);
    if (model < cutModel) return voiceOffset + (group * engineCount + model) * voiceWords;
    if (model < noiseModel) return phraseOffset + (group * (noiseModel - engineCount) + model - engineCount) * phraseWords;
    if (model == fullNoiseModel) return fullNoisePatchOffset(group);
    if (model == lowformModel) return lowformOffset + group * lowformPatchWords;
    if (model == motionModel) return motionOffset + group * motionPatchWords;
    return extendedOffset + (group * (fullNoiseModel - noiseModel) + model - noiseModel) * phraseWords;
}
constexpr bool usesSample(int model) { return model >= drumModels && model < membraneModel && model != noiseModel && model != fullNoiseModel && model != lowformModel; }
constexpr bool usesRegions(int model) { return model >= sliceModel && usesSample(model); }
enum VoiceField {
    DrumNote, AmpAttack, AmpDecay, AmpSustain, AmpRelease, Gate, Tune, Cutoff,
    Resonance, FilterAmount, FilterAttack, FilterDecay, FilterSustain, FilterRelease
};
constexpr int lockGlideEncoding = 1 << 24;
enum FilterGlideField { GlideCutoff, GlideResonance, GlideAmount, GlidePeak, glideFields };
inline constexpr std::array<int, glideFields> glideLockFields {Cutoff, Resonance, FilterAmount, filterPeakField};
constexpr int displayStride = 6;
constexpr int displayHeads = 1 + planes * displayStride + groups;
constexpr int displaySong = displayHeads + planes;
constexpr int displayWarp = displaySong + 1, displayPeak = displayWarp + 1;
constexpr int displayRms = displayPeak + 1, displayDuck = displayRms + 1;
constexpr int displayFilter = displayDuck + 1, displayFilterWords = 4;
constexpr int displayCollision = displayFilter + groups * displayFilterWords;
constexpr int displayAmp = displayCollision + 1, displayAmpWords = 3;
constexpr int displayTiming = displayAmp + groups * displayAmpWords;
constexpr int displayBankPeak = displayTiming + displayStride + 1;
constexpr int displayModels = displayBankPeak + 1;
// Each lane retains recent dispatched events so a short Burst survives a UI refresh.
constexpr int gridHistory = 8, displayGrid = displayModels + 1;
constexpr int displaySize = displayGrid + groups * gridHistory, blockFrames = 192, midiCapacity = 64;

// Native meter snapshots are read by HeadMeters on the UI thread.
constexpr int meterPoints = 192, meterWavePoints = 96, meterFragments = 16;
constexpr int meterScope = 3, meterWave = meterScope + meterPoints / 2;
constexpr int meterVoices = meterWave + meterWavePoints / 2, meterVoiceWords = 1 + meterFragments;
constexpr int meterHeadWords = meterVoices + 3 * meterVoiceWords, meterWords = groups * meterHeadWords;

struct Sample {
    int rate;
    std::vector<int16_t> stereo;
    std::vector<int> cuts {};
    int sourceRate = 0, sourceFrames = 0;
    std::vector<int> crossings {};
    std::array<std::vector<int>, 4> filteredCrossings {};
    std::vector<int> fileCuts {}, transientCuts {};
    const std::vector<int>& wavesetMap(int detail) const;
    int frameAt(int sourceFrame) const;
    std::array<uint32_t, meterWavePoints> meterWaveform {};
    void analyzeWavesets();
    void prepareMeterWaveform();
};

struct MidiHit {
    int offset, channel, note, velocity;
};

struct MidiBlock {
    std::array<MidiHit, midiCapacity> hits {};
    int count = 0;
};

struct Song {
    struct Kit {
        int mutes = -1;
        std::array<int, groups> samples {-1, -1, -1, -1};
    };
    struct Row {
        int pattern, ticks, bpm = 0, warp = -1;
        std::array<int, groups> headWarps {-1, -1, -1, -1};
        int bypassHeads = 0;
        int loopIn = 0, loopTicks = 0;
    };
    struct LoopStart {
        struct Head { int index = 0, direction = 1, remaining = 0; bool fresh = true; };
        struct Clock { int64_t tick = 0, origin = 0, due = 0; };
        std::array<std::array<Head, groups>, sheets> heads {};
        std::array<Clock, groups> clocks {};
        std::array<std::bitset<cells>, sheets> contacts {};
    };
    std::vector<std::array<int, settingsSize>> patterns;
    std::vector<Row> rows;
    int token = 0;
    bool loop = true;
    std::vector<std::vector<int>> warpOffsets;
    std::vector<Kit> kits;
    std::vector<std::unique_ptr<Sample>> samples;
    std::vector<LoopStart> loopStarts;
    bool microtime = false;
};

struct WorkingLoad {
    std::array<int, settingsSize> settings {};
    std::array<std::vector<int>, groups + 1> warps;
    std::array<std::unique_ptr<Sample>, groups> samples;
    int replacements = 0, mutes = 0, solos = 0, bypass = 0;
    bool restartPaths = false;
};

class Engine {
public:
    explicit Engine(int rate);
    ~Engine();
    Engine(const Engine&) = delete;
    Engine& operator=(const Engine&) = delete;
    void configure(const int* words);
    void setTempo(int bpm);
    void setGridHold(int lane, int sheet, int first, int last, int direction, int timing);
    void configureMixer(const int* words);
    void setMixer(int muted, int soloed);
    void setOutputGain(float gain, float trim = 1.f);
    void setOutputHighPass(int hz) { outputHighPass_.setCutoff(hz); }
    void checkOutput(int channels);
    void setPatternWarp(const int* offsets, int count);
    void setHeadWarp(int group, const int* offsets, int count);
    void setWarpBypass(int mask);
    void render(int16_t* stereo, int frames, bool playing, int pads, bool rewind,
                int64_t* display, MidiBlock& midi, int preview = 0, int queue = 0, int64_t* meters = nullptr, float* bankMix = nullptr, bool rackMicrotime = false);
    using MeterLevels = std::array<MixFx::Stereo, groups>;
    struct RenderBank {
        Engine* engine = nullptr;
        bool playing = false, rewind = false, idle = false;
        int pads = 0, preview = 0, queue = 0;
        int64_t* display = nullptr;
        MidiBlock* midi = nullptr;
        int64_t* meters = nullptr;
        MeterLevels strips {}, stripPeak {}, stripEnergy {};
        int meterStride = 0;
        float leftPeak = 0, rightPeak = 0, energy = 0;
    };
    static void renderGlobal(RenderBank* banks, int count, int frames, float* sum, bool rackMicrotime, PriorityDuck& shared);
    int sampleRate() const { return rate_; }
    uint64_t finishBankMix(float* mix, int16_t* stereo, int frames, int16_t* capture = nullptr);
    void setBankControls(int channel, const int* numbers, bool highResolution, bool glide, int lanes, int bankLevel, bool synthBank = false);
    void reopen(int rate);
    Sample* swapSample(int group, Sample* sample);
    void previewSlice(int group, int start, int end);
    Sample* swapWavPreview(Sample* sample);
    Sample* takeFinishedWavPreview();
    void previewPreset(int group, int model, int synthesis, int mode, int slices, int cueEnd, const int* patch, int filterPeak = 0, int ampCurve = 0, int filterCurve = 0);
    Song* swapSong(Song* song);
    void setSongLoop(bool loop) { if (song_) song_->loop = loop; }
    static void prepareSongLoops(Song& song, int rate);
    WorkingLoad* queueWorkingLoad(WorkingLoad* load);
    WorkingLoad* takeWorkingLoad();

private:
    struct Head {
        std::array<int, maxPoints> cell {}, time {}, warped {};
        std::array<int8_t, maxPoints> microtime {};
        int count = 1, rate = 1, grid = 0, index = 0, direction = 1, remaining = 0;
        bool fresh = true, straight = false;
        int position() const { return cell[index]; }
        int visitDuration(int visit) const;
        int duration() const { return visitDuration(index); }
        void setWarpDurations(int recordedTicks);
        bool advance();
    };
    struct Envelope {
        int attack = 1, decay = 1, gate = 1, release = 1;
        float sustain = 0, atRelease = 0, curve = 0;
        float held(int frames) const;
        float at(int frames) const;
        bool finished(int frames) const;
    };
    struct DrumPatch {
        float bend = 0, bendFall = 0, ratio = 1, index = 0, indexFall = 0;
        float impact = 0, noise = 0, noiseFall = 0;
    };
    struct Group {
        int model = 0, output = 1, channel = 9, mode = 0, slices = 8, drumNote = 36;
        Sample* sample = nullptr;
        std::array<int, voiceWords> patch {};
        std::array<int, synthesisWords> tone {};
        std::array<int, maxToneWords> extendedTone {};
        std::array<int, sampleEngineWords> sampleEngine = sampleEngineDefaults;
        std::array<int, grainControlWords> grains = grainDefaults;
        std::array<int, weaveControlWords> weave = weaveDefaults;
        std::array<int, glitchWords> glitch {};
        Envelope amplitude, filter;
        DrumPatch drum;
        ResonPatch reson;
        TablePatch table;
        Synthesis synthesis = Synthesis::FM;
        int filterPeak = 0, ampCurve = 0, filterCurve = 0;
        float tune = 1, cutoff = 18000, damping = 2, amount = 0;
        float gain = 0, pan = .5f;
        float left = 0, right = 0, targetLeft = 0, targetRight = 0, deltaLeft = 0, deltaRight = 0;
        int mixFrames = 0;
        std::array<float, fxBusses> sends {}, sendTargets {}, sendDeltas {};
        int sendFrames = 0;
    };
    struct CutPath {
        int order = -1, count = 0, selected = 0, step = 0, repeats = 0;
        uint32_t seed = 0;
        std::array<int, 128> shuffled {};
    };
    struct Regions {
        int start = 0, end = 0, count = 0, first = 0;
        const std::vector<int>* markers = nullptr;
        std::array<int, 2> bounds(int region) const;
    };
    struct DirectRead {
        int mode = 0, join = 0, stretchWindow = 0, nextGrain = 0;
        double ratio = 1;
    };
    struct CutPhrase {
        CutPath path;
        Regions regions;
        std::array<int, synthesisWords> tone {};
        int interval = 1, timeVariation = 0, gate = 100, join = 0;
        int poly = 0, addressed = -1, events = 0;
    };
    struct Fragment {
        int age = 0, duration = 0, edge = 1, start = 0, end = 0;
        double position = 0, speed = 0;
        float left = 1, right = 1, gain = 1;
        int window = -1;
        float skew = .5f;
    };
    struct Phrase {
        int mode = 0, group = 1, length = 1, spacing = 1, edge = 1, limit = 4;
        int step = 0, countdown = 0, regions = 1, region = -1, pitch = 0;
        bool marked = false;
        float scatter = 0, spread = 0;
        uint32_t seed = 1;
        std::array<Fragment, 16> fragments {};
        std::array<int, grainControlWords> grains = grainDefaults;
        std::array<int, weaveControlWords> weave = weaveDefaults;
        std::array<int, 64> regionRank {};
        double sourcePhase = 0, grainAnchor = 0, scanStep = 0;
        int grainRegions = 1, textureScale = 0;
        Regions textureRegions;
    };
    struct NoiseVoice {
        int type = 0;
        float low = 0, band = 0, coefficient = 0, damping = 1;
        float color = 0, density = 0, edge = 0, width = 0, impulse = 0, held = 0;
        float phase = 1;
        uint32_t bits = 0x297c1u;
    };
    struct WavesetVoice {
        int first = 0, last = 0, cycle = 0, group = 1, stride = 1, order = 0, direction = 1;
        int repeats = 1, remaining = 1, advance = 0, process = 0, detail = 0;
        int member = 0, members = 1, strongest = 0, cycleIndex = 0;
        bool alternate = false;
        float phase = 0, increment = 0, edge = 0, depth = 1.f, omit = 0.f;
        std::array<int, 32> orderInGroup {};
        uint32_t seed = 1;
    };
    struct Glitch {
        std::vector<MixFx::Stereo> buffer;
        int length = 0, position = 0, remaining = 0, mode = 0, edge = 1, transition = 0;
        MixFx::Stereo delta {}, outgoing {};
        float wet = 0;
        bool capture = false;
        void trigger(const std::array<int, glitchWords>& patch, int rate);
        MixFx::Stereo process(MixFx::Stereo dry);
        void clear() { remaining = transition = 0; delta = {}; }
    };
    struct LockGlide {
        int64_t begin = 0, end = -1;
        float start = 0, target = 0;
        int startCell = -1;
        bool active() const { return end >= 0; }
        float value(int64_t frame) const;
    };
    using LockGlides = std::array<LockGlide, glideFields>;

    struct MembraneVoice {
        rout::MembraneKick kick;
        OutputHighPass highPass;
        bool filtered = false;
    };
    struct MediumPickup {
        MediumBody* body = nullptr;
        uint32_t ticket = 0;
        int lane = 0;
        MixFx::Stereo last {};
    };
    using StringVoice = std::shared_ptr<rout::ScannedVoice>;
    struct Voice {
        Envelope amplitude, filter;
        std::variant<std::monostate, FullFmVoice, FullResonVoice, FullTableVoice, FullNoiseVoice, LowformVoice, MotionRead, MembraneVoice, MediumPickup, StringVoice> fullSynth;
        DrumPatch drum;
        ResonPatch reson;
        TablePatch table;
        Synthesis synthesis = Synthesis::FM;
        std::array<float, ResonPatch::modes> modalPhase {};
        float tableDetail = 0;
        float level = 0, lastAmp = 0, step = 0, phase = 0, modPhase = 0, noiseLow = 0;
        float pitchEnvelope = 1, fmEnvelope = 1, noiseEnvelope = 1;
        float cutoff = 0, filterHz = 0, damping = 2, amount = 0, a1 = 1, a2 = 0, a3 = 0;
        std::array<float, 2> integrator1 {}, integrator2 {}, dc {};
        bool percussion = false, synthPatch = false, singlePole = false;
        bool filtered = false, filterDirty = false;
        float peakCutoffLog = 0;
        int filterGlideMask = 0;
        LockGlides filterGlides;
        uint32_t noise = 1;
        int age = 0, model = 0;
        const Sample* sample = nullptr;
        int start = 0, end = 0, edgeFade = 8;
        double position = 0, speed = 0;
        Phrase phrase;
        DirectRead direct;
        CutPhrase cutPhrase;
        NoiseVoice noiseVoice;
        WavesetVoice waveset;
    };
    struct VoiceTail {
        Voice voice;
        MixFx::Stereo last {};
        int remaining = 0;
        float gain = 1;
    };
    struct VoiceTails {
        // Each head can retire two audible voices in a Burst on the same sample.
        std::array<VoiceTail, 2> voices;
        MixFx::Stereo residual {};
        int residualFrames = 0;
    };
    struct Strike {
        int note, velocity, fx, transpose = 0, slice = -1, cell = -1;
        std::bitset<lockFields> lockMask {};
        std::array<int, lockFields> locked {};
        uint64_t gridCells = 0;
        bool subdivision = false;
    };
    struct Repeat { Strike strike {}; int64_t frame = 0; };
    static constexpr int microtimeMs = 20, scheduledCapacity = 48;
    struct TimedHit {
        Strike strike {};
        std::array<int, burstEvents> shifts {};
        int64_t due = 0;
        int count = 0, cc = -1, glideFrames = 0;
        bool collision = false;
    };
    struct TimedLane {
        std::array<TimedHit, scheduledCapacity> hits;
        int start = 0, size = 0;
        int64_t previous = -1;
    };
    struct EnvelopeReadout {
        uint64_t timing = 0, other = 0;
        int locks = 0;
    };
    struct HitReadout {
        int64_t frame = -1;
        int voice = 0, cell = -1, filterPeak = 0, filterCurve = 0;
        EnvelopeReadout filter, amp;
    };
    struct HeadClock {
        const std::vector<int>* offsets = nullptr;
        int64_t origin = 0, tick = 0, due = 0;
    };

    void updateOutputMeter(float peak, float energy, int frames);
    void finishOutput(float& left, float& right, int16_t* capture = nullptr);
    bool synthBank_ = false;
    int controlChannel_ = -1, playingLanes_ = (1 << groups) - 1;
    struct ControlRamp {
        int last = -1, from = 0, target = 0;
        int64_t start = 0, end = 0, next = 0;
    };
    bool highResolutionCc_ = false, ccGlide_ = false;
    float bankGain_ = 1.f, bankTarget_ = 1.f;
    std::array<ControlRamp, groups> ccRamps_ {};
    void sendControl(int group, int value, int offset, MidiBlock& midi);
    void advanceControls(int offset, MidiBlock& midi);
    std::array<int, groups> controllers_ {-1, -1, -1, -1};
    void reset();
    void updateMixTargets();
    void resetHeads();
    bool advanceSong();
    void configureSongRow();
    void setRowWarps(const Song& song, const Song::Row& row);
    void restoreLoopStart(int64_t boundary);
    Song::LoopStart capturePositions() const;
    void restorePositions(const Song::LoopStart& start, int64_t shift);
    void seekHeads(int end);
    int64_t headPhase(int group) const;
    void configureVoices(const int* words, bool updateSliceMap);
    void configureMix(const int* levelsAndPans, const int* effects);
    void applyWorkingLoad(int64_t nextTick);
    const Song::Kit* songKit() const;
    void bindSample(int group, Sample* sample);
    void startSamplePreview(const Sample* sample, int start, int end);
    void refreshTickThreshold();
    int64_t framesAfterTicks(int group, int64_t numerator, int denominator) const;
    int triggerMicrotime(int lane) const;
    int playedVisit(int lane) const;
    int nextPlayedVisit(int lane, int visit) const;
    int playedCell(int plane, int lane) const;
    uint64_t gridAddresses(int lane, int trigger) const;
    void gridEvent(int lane, uint64_t addresses, int velocity, bool subdivision = false);
    void scheduleHeads(bool sharedTick, int pads, int offset, MidiBlock& midi, bool positionOnly = false);
    bool queueTimedHit(int group, TimedHit& hit, int ms, int nextFrames);
    void playTimedHit(int group, const TimedHit& hit, int offset, MidiBlock& midi);
    void dispatchTimedHits(int offset, MidiBlock& midi);
    void clearTimedHits(int group);
    bool fireCollisionVoice(int group, const Strike& strike);
    void step(int groupsToAdvance, int pads, int offset, MidiBlock& midi, bool positionOnly);
    void restartHeadClock(int group, int64_t tick);
    int64_t linearTime(int64_t tick) const;
    void hit(int group, int offset, MidiBlock& midi, bool manual, int previewCell = -1);
    void fire(int group, const Strike& strike, int offset, MidiBlock& midi);
    int fireCollisions();
    bool startVoice(Voice& voice, const Group& config, const Strike& strike, int group, int note,
                    int cueEnd = -1, CutPath* collisionCut = nullptr, VoiceTails* tails = nullptr);
    void retireVoice(VoiceTails& tails, Voice& voice, int group);
    float tailGain(int remaining) const;
    MixFx::Stereo soundTail(VoiceTail& tail);
    MixFx::Stereo soundTails(VoiceTails& tails);
    void prepareVoice(Group& group) const;
    static int nextCut(CutPath& path, const std::array<int, synthesisWords>& tone, int count, int addressed);
    double varyCut(double speed, float& level, const std::array<int, synthesisWords>& tone, uint32_t& seed) const;
    static Regions engineRegions(const Sample& sample, int source, int divisions, bool marked, int position, int field);
    void prepareCutPhrase(Voice& voice, const Group& config, Regions regions, int addressed, int head);
    void launchCut(Voice& voice);
    void prepareDirect(Voice& voice, const Group& config, Regions regions, int slice, bool preview);
    std::array<float, 2> playDirect(Voice& voice);
    void prepareMotion(Voice& voice, const Group& config, int start, int end);
    std::array<float, 2> playMotion(Voice& voice);
    std::array<float, 2> playStretched(Voice& voice);
    static void advanceDirect(const Voice& voice, double& position, double& speed);
    void preparePhrase(Voice& voice, const Group& group, int head, int note, int region, int count, bool marked,
                       Regions textureRegions) const;
    void launchTexture(Voice& voice);
    void prepareWeave(Voice& voice, const Group& config) const;
    void launchWeave(Voice& voice);
    void prepareGrains(Voice& voice, const Group& config) const;
    void launchGrain(Voice& voice);
    static float grainWindow(int window, float phase);
    std::array<float, 2> playPhrase(Voice& voice, int age);
    static std::array<int, 2> sampleRegion(const Sample& sample, int region, int count, bool marked);
    static std::array<float, 2> sampleFrame(const Sample& sample, double position, int end, double speed);
    void prepareNoise(Voice& voice, const Group& group, float ratio) const;
    std::array<float, 2> playNoise(Voice& voice);
    void prepareWaveset(Voice& voice, const Group& group, float ratio, int region, int count, bool marked);
    void startWavesetGroup(Voice& voice) const;
    void startWavesetCycle(Voice& voice) const;
    std::array<float, 2> readWaveCycle(const Voice& voice, int index, float phase) const;
    std::array<float, 2> playWaveset(Voice& voice);
    std::array<float, 2> sound(Voice& voice);
    float drum(Voice& voice, int age);
    float reson(Voice& voice, int age);
    float wavetable(Voice& voice, int age);
    float sine(float phase) const;
    void applyResonDensity(int group, const Voice& a, const Voice& b, const Voice& collision,
                           MixFx::Stereo& signalA, MixFx::Stereo& signalB, MixFx::Stereo& collisionSignal);
    struct CellLock { int key, value; };
    void configureLocks(const int* words);
    void clearLockGlides();
    void updateLockGlides(int group);
    const CellLock* findGlideLock(int group, int cell, int field) const;
    bool startsLockGlide(const CellLock* lock, int field) const;
    void attachLockGlide(Voice& voice, int field, const LockGlide& glide);
    void applyFilterGlides(const Voice& voice, float& cutoff, float& damping, float& amount) const;
    void filter(Voice& voice, std::array<float, 2>& signal, int age) const;
    Envelope envelope(const int* data, int start, int curve) const;
    void describe(int64_t* display, bool playing) const;
    void beginRender(RenderBank& bank, bool rackMicrotime, bool global);
    bool canSleep(const RenderBank& bank) const;
    void advanceIdle(int frames);
    void renderStrips(RenderBank& bank, int i);
    void mixFrame(RenderBank& bank, int i, int16_t* stereo, float* sum, const PriorityDuck* shared, float target);
    void endRender(RenderBank& bank, int frames, bool summed);
    void traceMeters(const MeterLevels& strips, bool ducking, int stride, MeterLevels& peak, MeterLevels& energy);
    void describeMeters(int64_t* snapshot, const MeterLevels& peak, const MeterLevels& energy, int frames);
    void describeMeterVoice(int64_t* snapshot, const Voice& voice, const Sample& sample) const;
    std::array<std::array<uint32_t, meterPoints>, groups> meterScope_ {};
    MeterLevels meterPeak_ {}, meterPower_ {};
    int meterCursor_ = 0, meterCount_ = 0, meterPhase_ = 0;
    static uint32_t random(uint32_t& seed);

    int rate_, bpm_ = 124, bounce_ = 1, gridSize_ = 16;
    int64_t phase_ = 0, tickThreshold_ = 0;
    bool mixerReady_ = false;
    int mutedGroups_ = 0, soloedGroups_ = 0;
    int64_t tick_ = -1, frame_ = 0, repeatFrame_ = 0;
    uint32_t seed_ = 0xf67c924bu;
    std::array<std::array<int, cells>, planes> table_ {};
    std::array<std::array<int, cells>, groups> slices_ {};
    std::array<LockGlides, groups> lockGlides_ {};
    int glideHeads_ = 0;
    bool glidesPlaying_ = false, glideAllLocks_ = false;
    int64_t glideFrame_ = 0;
    std::array<CellLock, lockCapacity> locks_ {};
    int lockCount_ = 0;
    std::bitset<cells> hitsEnabled_;
    std::array<std::array<Head, groups>, sheets> heads_ {};
    std::array<Group, groups> group_ {};
    std::array<CutPath, groups> cutPaths_ {};
    std::array<Glitch, groups> glitches_ {};
    std::array<Sample*, groups> workingSamples_ {};
    std::array<std::array<Voice, 2>, groups> voices_ {};
    struct GridHold {
        int lane = -1, sheet = -1, first = 0, last = 0, direction = 1, visit = 0, timing = 0;
        bool fresh = true;
    } hold_;
    struct GridEvent { uint64_t bits = 0; int64_t frame = 0; };
    std::array<std::array<GridEvent, gridHistory>, groups> gridEvents_ {};
    std::array<int, groups> gridWrite_ {};
    std::array<HitReadout, groups> hitReadouts_ {};
    std::array<Group, groups> collisionGroups_ {};
    std::array<Voice, groups> collisionVoices_ {};
    std::array<VoiceTails, groups> voiceTails_ {}, collisionTails_ {};
    int stealFadeFrames_ = 2;
    std::array<s3g_thru_reson::Density, groups> resonDensity_ {};
    std::array<CutPath, groups> collisionCuts_ {};
    std::array<std::array<int, groups>, groups> collisionWeights_ {};
    std::array<int, groups> collisionCells_ {};
    std::array<int64_t, groups> collisionFlashes_ {};
    int collisionArrivals_ = 0, scheduledHits_ = 0, manualHits_ = 0;
    bool collisionsEnabled_ = false;
    uint32_t collisionSeed_ = 0x54a36c1bu;
    Voice slicePreview_ {};
    Sample* wavPreviewSample_ = nullptr;
    // At most seven playing or retiring voices per lane, plus the independent browser preview.
    std::array<StringVoice, groups * 7 + 1> strings_;
    std::unique_ptr<MediumBody> medium_, mediumPreview_;
    std::array<std::bitset<cells>, groups> blankCells_{};
    Voice presetPreview_ {};
    std::array<std::array<Repeat, burstEvents>, groups> repeat_ {};
    std::array<TimedLane, groups> timedLanes_;
    int timedHits_ = 0;
    bool microtimeActive_ = false, rackMicrotime_ = false, songMicrotime_ = false;
    std::array<std::array<int, burstWords>, burstSlots> bursts_ {};
    std::array<std::bitset<cells>, sheets> contacts_ {};
    std::array<std::array<int64_t, cells>, sheets> flashes_ {};
    std::array<int64_t, groups> hits_ {};
    std::array<float, 128> ratios_ {};
    static constexpr int sineSize = 2048;
    std::array<float, sineSize> sine_ {};
    const TableWaves& waves_;
    std::array<float, drumModels> pitchStep_ {};
    float noiseSmoothing_ = 0, drumDcSlew_ = 0;
    MixFx mixFx_;
    PriorityDuck priorityDuck_;
    bool globalDuck_ = false;
    bool mixSends_ = false;
    OutputHighPass outputHighPass_;
    float outputGain_ = 1, outputTarget_ = 1, outputSlew_ = 0;
    float outputPeak_ = 0, outputPower_ = 0;
    float trimGain_ = 1, trimTarget_ = 1;
    int checkChannels_ = 0, checkFrames_ = 0;
    std::unique_ptr<WorkingLoad> pendingLoad_, appliedLoad_;
    int64_t loadAt_ = 0;
    std::array<MixFx::Stereo, 384> loadFade_ {};
    int loadFadeFrame_ = 0, loadFadeLength_ = 0;
    Song* song_ = nullptr;
    int songRow_ = -1, queuedRow_ = -1;
    int64_t rowStart_ = 0, rowEnd_ = 0, queueAt_ = 0, warpStart_ = 0, loopAt_ = 0;
    std::vector<int> patternWarp_;
    const std::vector<int>* warp_ = nullptr;
    std::array<std::vector<int>, groups> patternHeadWarps_;
    std::array<HeadClock, groups> headClocks_;
    int localHeadMask_ = 0, bypassHeads_ = 0, patternBypassHeads_ = 0;
    int64_t linearTickStart_ = 0;
    bool songFinished_ = false;
};
}
