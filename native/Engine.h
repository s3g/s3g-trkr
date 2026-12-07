#pragma once

#include "DrumSynthesis.h"
#include "MixFx.h"
#include "PriorityDuck.h"
#include <array>
#include <bitset>
#include <cstdint>
#include <memory>
#include <vector>

namespace trkr {
constexpr int groups = 4, planes = 4, cells = 256, maxPoints = 256, ppqn = 96;
constexpr int stepTicks = ppqn / 4;
constexpr int minBpm = 40, maxBpm = 240, clockOne = 65536;
constexpr int maxWarpTicks = maxPoints * stepTicks * 2;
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
constexpr int gridSizeOffset = sliceOffset + groups * cells;
constexpr int lockBypassOffset = gridSizeOffset + 1, lockCountOffset = lockBypassOffset + 1, lockOffset = lockCountOffset + 1;
constexpr int lockCapacity = 1024;
constexpr int cutField = 38, textureField = 44, grainField = 52, weaveField = 58;
constexpr int noiseField = 64, wavesetField = 70, glitchField = 76, glitchWords = 4, lockFields = glitchField + glitchWords;
constexpr int mixFxOffset = lockOffset + 2 * lockCapacity, fxControlOffset = mixFxOffset + groups * fxBusses;
constexpr int duckOffset = fxControlOffset + fxControls;
constexpr int phraseOffset = duckOffset + PriorityDuck::controls, phraseWords = voiceWords + synthesisWords;
constexpr int mixerWords = 2 * groups + phraseOffset - mixFxOffset;
static_assert(groups == PriorityDuck::parts);
constexpr int sliceModel = 7, cutModel = 8, textureModel = 9, grainModel = 10, weaveModel = 11;
constexpr int noiseModel = 12, wavesetModel = 13, modelCount = 14, sliceMode = 3;
constexpr int glitchFx = firstBurst + burstSlots, maxGlitchMs = 160;
constexpr int extendedOffset = phraseOffset + groups * (noiseModel - engineCount) * phraseWords;
constexpr int glitchOffset = extendedOffset + groups * (modelCount - noiseModel) * phraseWords;
constexpr int settingsSize = glitchOffset + groups * glitchWords;
constexpr int voicePatchOffset(int group, int model) {
    if (model < cutModel) return voiceOffset + (group * engineCount + model) * voiceWords;
    if (model < noiseModel) return phraseOffset + (group * (noiseModel - engineCount) + model - engineCount) * phraseWords;
    return extendedOffset + (group * (modelCount - noiseModel) + model - noiseModel) * phraseWords;
}
constexpr bool usesSample(int model) { return model >= drumModels && model != noiseModel; }
constexpr bool usesRegions(int model) { return model >= sliceModel && model != noiseModel; }
enum VoiceField {
    DrumNote, AmpAttack, AmpDecay, AmpSustain, AmpRelease, Gate, Tune, Cutoff,
    Resonance, FilterAmount, FilterAttack, FilterDecay, FilterSustain, FilterRelease
};
constexpr int displayStride = 6;
constexpr int displayHeads = 1 + planes * displayStride + groups;
constexpr int displaySong = displayHeads + planes;
constexpr int displayWarp = displaySong + 1, displayPeak = displayWarp + 1;
constexpr int displayRms = displayPeak + 1, displayDuck = displayRms + 1;
constexpr int displayFilter = displayDuck + 1, displayFilterWords = 3;
constexpr int displaySize = displayFilter + groups * displayFilterWords, blockFrames = 192, midiCapacity = 64;

struct Sample {
    int rate;
    std::vector<int16_t> stereo;
    std::vector<int> cuts {};
    int sourceRate = 0, sourceFrames = 0;
    std::vector<int> crossings {};
    int frameAt(int sourceFrame) const;
    void analyzeWavesets();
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
        std::array<std::array<Head, groups>, planes> heads {};
        std::array<Clock, groups> clocks {};
        std::array<std::bitset<cells>, planes> contacts {};
    };
    std::vector<std::array<int, settingsSize>> patterns;
    std::vector<Row> rows;
    int token = 0;
    bool loop = true;
    std::vector<std::vector<int>> warpOffsets;
    std::vector<Kit> kits;
    std::vector<std::unique_ptr<Sample>> samples;
    std::vector<LoopStart> loopStarts;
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
    void configureMixer(const int* words);
    void setMixer(int muted, int soloed);
    void setOutputGain(float gain);
    void checkOutput(int channels);
    void setPatternWarp(const int* offsets, int count);
    void setHeadWarp(int group, const int* offsets, int count);
    void setWarpBypass(int mask);
    void render(int16_t* stereo, int frames, bool playing, int pads, bool rewind,
                int64_t* display, MidiBlock& midi, int preview = 0, int queue = 0);
    void reopen(int rate);
    Sample* swapSample(int group, Sample* sample);
    void previewSlice(int group, int start, int end);
    void previewPreset(int group, int model, int synthesis, int mode, int slices, int cueEnd, const int* patch);
    Song* swapSong(Song* song);
    static void prepareSongLoops(Song& song, int rate);
    WorkingLoad* queueWorkingLoad(WorkingLoad* load);
    WorkingLoad* takeWorkingLoad();

private:
    struct Head {
        std::array<int, maxPoints> cell {}, time {}, warped {};
        int count = 1, rate = 1, index = 0, direction = 1, remaining = 0;
        bool fresh = true, straight = false;
        int position() const { return cell[index]; }
        int duration() const;
        void setWarpDurations(int recordedTicks);
        bool advance();
    };
    struct Envelope {
        int attack = 1, decay = 1, gate = 1, release = 1;
        float sustain = 0, atRelease = 0;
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
        std::array<int, glitchWords> glitch {};
        Envelope amplitude, filter;
        DrumPatch drum;
        ResonPatch reson;
        TablePatch table;
        Synthesis synthesis = Synthesis::FM;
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
    struct Fragment {
        int age = 0, duration = 0, edge = 1, start = 0, end = 0;
        double position = 0, speed = 0;
        float left = 1, right = 1, gain = 1;
    };
    struct Phrase {
        int mode = 0, group = 1, length = 1, spacing = 1, edge = 1, limit = 4;
        int step = 0, countdown = 0, regions = 1, region = -1, pitch = 0;
        bool marked = false;
        float scatter = 0, spread = 0;
        uint32_t seed = 1;
        std::array<Fragment, 8> fragments {};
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
        int repeats = 1, remaining = 1;
        float phase = 0, increment = 0, edge = 0;
        double start = 0, length = 0;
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
    struct Voice {
        Envelope amplitude, filter;
        DrumPatch drum;
        ResonPatch reson;
        TablePatch table;
        Synthesis synthesis = Synthesis::FM;
        std::array<float, ResonPatch::modes> modalPhase {};
        float tableDetail = 0;
        float level = 0, lastAmp = 0, step = 0, phase = 0, modPhase = 0, noiseLow = 0;
        float pitchEnvelope = 1, fmEnvelope = 1, noiseEnvelope = 1;
        float cutoff = 0, filterHz = 0, damping = 2, amount = 0, a1 = 1, a2 = 0, a3 = 0;
        std::array<float, 2> integrator1 {}, integrator2 {};
        bool filtered = false;
        uint32_t noise = 1;
        int age = 0, model = 0;
        const Sample* sample = nullptr;
        int start = 0, end = 0, edgeFade = 8;
        double position = 0, speed = 0;
        Phrase phrase;
        NoiseVoice noiseVoice;
        WavesetVoice waveset;
    };
    struct Strike {
        int note, velocity, fx, transpose = 0, slice = -1, cell = -1;
        std::bitset<lockFields> lockMask {};
        std::array<int, lockFields> locked {};
    };
    struct Repeat { Strike strike {}; int64_t frame = 0; };
    struct FilterReadout {
        int64_t frame = -1;
        uint64_t timing = 0, tone = 0;
        int voice = 0, cell = -1, locks = 0;
    };
    struct HeadClock {
        const std::vector<int>* offsets = nullptr;
        int64_t origin = 0, tick = 0, due = 0;
    };

    void reset();
    void updateMixTargets();
    void resetHeads();
    bool advanceSong();
    void configureSongRow();
    void setRowWarps(const Song& song, const Song::Row& row);
    void restoreLoopStart(int64_t boundary);
    void seekHeads(int end);
    int64_t headPhase(int group) const;
    void configureVoices(const int* words, bool updateSliceMap);
    void configureMix(const int* levelsAndPans, const int* effects);
    void applyWorkingLoad(int64_t nextTick);
    const Song::Kit* songKit() const;
    void bindSample(int group, Sample* sample);
    void refreshTickThreshold();
    int64_t framesAfterTicks(int group, int64_t numerator, int denominator) const;
    void scheduleHeads(bool sharedTick, int pads, int offset, MidiBlock& midi, bool positionOnly = false);
    void step(int groupsToAdvance, int pads, int offset, MidiBlock& midi, bool positionOnly);
    void restartHeadClock(int group, int64_t tick);
    int64_t linearTime(int64_t tick) const;
    void hit(int group, int offset, MidiBlock& midi, bool manual, int previewCell = -1);
    void fire(int group, const Strike& strike, int offset, MidiBlock& midi);
    bool startVoice(Voice& voice, const Group& config, const Strike& strike, int group, int note, int cueEnd = -1);
    void prepareVoice(Group& group) const;
    int chooseCut(Voice& voice, CutPath& path, const Group& group, int count, int addressed);
    void preparePhrase(Voice& voice, const Group& group, int head, int note, int region, int count, bool marked) const;
    void launchFragment(Voice& voice, int age);
    std::array<float, 2> playPhrase(Voice& voice, int age);
    static std::array<int, 2> sampleRegion(const Sample& sample, int region, int count, bool marked);
    static std::array<float, 2> sampleFrame(const Sample& sample, double position, int end, double speed);
    void prepareNoise(Voice& voice, const Group& group, float ratio) const;
    std::array<float, 2> playNoise(Voice& voice);
    void prepareWaveset(Voice& voice, const Group& group, float ratio, int region, int count, bool marked);
    void startWavesetGroup(Voice& voice) const;
    std::array<float, 2> playWaveset(Voice& voice);
    std::array<float, 2> sound(Voice& voice);
    float drum(Voice& voice, int age);
    float reson(Voice& voice, int age);
    float wavetable(Voice& voice, int age);
    float sine(float phase) const;
    void filter(Voice& voice, std::array<float, 2>& signal, int age) const;
    Envelope envelope(const int* data, int start) const;
    void describe(int64_t* display, bool playing) const;
    static uint32_t random(uint32_t& seed);

    int rate_, bpm_ = 124, bounce_ = 1, gridSize_ = 16;
    int64_t phase_ = 0, tickThreshold_ = 0;
    bool mixerReady_ = false;
    int mutedGroups_ = 0, soloedGroups_ = 0;
    int64_t tick_ = -1, frame_ = 0;
    uint32_t seed_ = 0xf67c924bu;
    std::array<std::array<int, cells>, planes> table_ {};
    std::array<std::array<int, cells>, groups> slices_ {};
    struct CellLock { int key, value; };
    std::array<CellLock, lockCapacity> locks_ {};
    int lockCount_ = 0;
    std::bitset<cells> hitsEnabled_;
    std::array<std::array<Head, groups>, planes> heads_ {};
    std::array<Group, groups> group_ {};
    std::array<CutPath, groups> cutPaths_ {};
    std::array<Glitch, groups> glitches_ {};
    std::array<Sample*, groups> workingSamples_ {};
    std::array<std::array<Voice, 2>, groups> voices_ {};
    std::array<FilterReadout, groups> filterReadouts_ {};
    Voice slicePreview_ {};
    Voice presetPreview_ {};
    std::array<std::array<Repeat, burstEvents>, groups> repeat_ {};
    std::array<std::array<int, burstWords>, burstSlots> bursts_ {};
    std::array<std::bitset<cells>, planes> contacts_ {};
    std::array<std::array<int64_t, cells>, planes> flashes_ {};
    std::array<int64_t, groups> hits_ {};
    std::array<float, 128> ratios_ {};
    static constexpr int sineSize = 2048;
    std::array<float, sineSize> sine_ {};
    const TableWaves& waves_;
    std::array<float, drumModels> pitchStep_ {};
    float noiseSmoothing_ = 0;
    MixFx mixFx_;
    PriorityDuck priorityDuck_;
    bool mixSends_ = false;
    float outputGain_ = 1, outputTarget_ = 1, outputSlew_ = 0;
    float limiter_ = 1, limiterRelease_ = 0, outputPeak_ = 0, outputPower_ = 0;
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
