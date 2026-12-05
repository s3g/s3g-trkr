package com.s3g.trkr;

final class VoicePatch {
    static final int ENGINES = 8, WORDS = 14;
    static final int NOTE = 0, ATTACK = 1, DECAY = 2, SUSTAIN = 3, RELEASE = 4, GATE = 5, TUNE = 6;
    static final int CUTOFF = 7, RESONANCE = 8, AMOUNT = 9, F_ATTACK = 10, F_DECAY = 11,
        F_SUSTAIN = 12, F_RELEASE = 13;
    static final int[] GM = {36, 38, 42, 51, 45, 39, 36, 36};
    static final String[] LABELS = {
        "Drum note", "Attack", "Decay", "Sustain", "Release", "Gate", "Tune", "Cutoff",
        "Resonance", "Envelope amount", "Filter attack", "Filter decay", "Filter sustain", "Filter release"
    };
    static final int[] MIN = {-1, 1, 0, 0, 1, 1, -24, 40, 0, -100, 0, 0, 0, 0};
    static final int[] MAX = {127, 500, 4000, 100, 4000, 30000, 24, 18000, 100, 100, 1000, 4000, 100, 4000};
    private static final String[] UNITS = {"", "ms", "ms", "%", "ms", "ms", "st",
        "Hz", "%", "%", "ms", "ms", "%", "ms"};
    // Note override, amp ADSR and gate, tuning, filter cutoff/resonance/amount and filter ADSR.
    static final int[][] DEFAULTS = {
        {-1, 1, 195,   0,  86,   260, 0,  3900, 12,  29, 0,  28, 0,  52},
        {-1, 1, 120,   0,  76,   180, 0,  4700, 18,  36, 0,  49, 0,  60},
        {-1, 1,  63,   0,  25,    72, 0,  7900, 11,  18, 0,  26, 0,  28},
        {-1, 1, 248,   0, 110,   220, 0,  7200, 27,  20, 0, 105, 0,  72},
        {-1, 2, 178,   0,  88,   200, 0,  3000, 28,  23, 1,  48, 0,  85},
        {-1, 1, 134,   0,  56,   152, 0,  3400, 30,  43, 0,  39, 0,  59},
        {-1, 1,   0, 100, 120, 30000, 0, 18000,  0,   0, 0, 100, 0, 100},
        {-1, 1,   0, 100, 120, 30000, 0, 18000,  0,   0, 0, 100, 0, 100}
    };

    private VoicePatch() {}

    static String display(int field, int value) {
        return value + (UNITS[field].isEmpty() ? "" : " " + UNITS[field]);
    }
}
