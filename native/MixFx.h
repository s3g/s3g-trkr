#pragma once

#include "ThruReverb.h"
#include <array>
#include <vector>

namespace trkr {
enum FxBus { Delay, Reverb, DrumBus, fxBusses };
enum FxControl {
    DelayDivision, DelayFeedback, DelayTone, DelayReturn,
    ReverbType, ReverbDecay, ReverbPre, ReverbTone, ReverbReturn,
    BusDrive, BusGlue, BusRoom, BusWeight, BusTone, BusReturn, BusCircuit, BusShape, fxControls
};

class OutputHighPass {
public:
    void prepare(int rate);
    void setCutoff(int hz);
    void process(float& left, float& right);

private:
    void updateCoefficients();
    float channel(float input, int channel);

    int rate_ = 48000;
    float slew_ = 0, coefficient_ = 0, targetCoefficient_ = 0;
    float wet_ = 0, targetWet_ = 0;
    float a1_ = 1, a2_ = 0, a3_ = 0;
    std::array<float, 2> integrator1_ {}, integrator2_ {};
};

class MixFx {
public:
    using Stereo = std::array<float, 2>;
    using Sends = std::array<Stereo, fxBusses>;

    void prepare(int rate);
    void configure(const int* words);
    void setTempo(int bpm);
    void beginBlock();
    bool ringing() const { return delayTail_ > 0 || reverbTail_ > 0 || busTail_ > 0; }
    Stereo process(const Sends& sends);

private:
    Stereo delay(Stereo send);
    Stereo drumBus(Stereo send);
    Stereo readDelay(int lag) const;
    void configureReverb(float wet);

    int rate_ = 48000, bpm_ = 120;
    std::array<int, fxControls> params_ {};
    bool configured_ = false;
    float slew_ = 0, delayFeedback_ = 0, delayTone_ = 0;
    std::vector<Stereo> memory_;
    int delayWrite_ = 0, delayValid_ = 0, delayTail_ = 0, delayDecay_ = 0;
    int delayTime_ = 0, delayNext_ = 0, delayPending_ = 0, delayFade_ = 0, fadeFrames_ = 1;
    float delayWet_ = 0;
    Stereo delayLow_ {};

    s3g_daisy::ThruReverb verb_;
    bool haveReverb_ = false;
    int reverbTail_ = 0, reverbDecay_ = 0;
    float reverbDamp_ = 0;

    float busFast_ = 0, busSlow_ = 0, busRoomGain_ = 1, busWet_ = 0;
    float fastAttack_ = 0, fastRelease_ = 0, slowAttack_ = 0, slowRelease_ = 0;
    float busBass_ = 0, busTilt_ = 0;
    float busDrive_ = 0, busRoom_ = 0, busGlue_ = 0, busWeight_ = 0, busTone_ = 0;
    int circuit_ = 0;
    float shape_ = 0, driveSmooth_ = 1, shapeSmooth_ = 0, dcTame_ = 0;
    Stereo inputLow_ {}, driveLow_ {}, tiltLow_ {}, shaperIn_ {}, shaperDc_ {};
    int busTail_ = 0;
};
}
