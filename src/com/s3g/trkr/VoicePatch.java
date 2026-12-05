package com.s3g.trkr;

final class VoicePatch {
    static final int ENGINES = 8, WORDS = 14;
    static final int NOTE = 0, ATTACK = 1, DECAY = 2, SUSTAIN = 3, RELEASE = 4, GATE = 5, TUNE = 6;
    static final int CUTOFF = 7, RESONANCE = 8, AMOUNT = 9, F_ATTACK = 10, F_DECAY = 11,
        F_SUSTAIN = 12, F_RELEASE = 13;
    static final int SYNTHS = 6, DRUM_WORDS = 8;
    static final int BEND = 14, SWEEP = 15, RATIO = 16, INDEX = 17,
        FM_DECAY = 18, IMPACT = 19, NOISE = 20, NOISE_DECAY = 21;
    static final int[][] ENV_FIELDS = {
        {ATTACK, DECAY, SUSTAIN, RELEASE, GATE, TUNE},
        {F_ATTACK, F_DECAY, F_SUSTAIN, F_RELEASE, CUTOFF, RESONANCE, AMOUNT},
        {BEND, SWEEP, RATIO, INDEX, FM_DECAY, IMPACT, NOISE, NOISE_DECAY}
    };
    static final int[] GM = {36, 38, 42, 51, 45, 39, 36, 36};
    static final String[] LABELS = {
        "Drum note", "Attack", "Decay", "Sustain", "Release", "Gate", "Tune", "Cutoff",
        "Resonance", "Envelope amount", "Filter attack", "Filter decay", "Filter sustain", "Filter release",
        "Pitch bend", "Sweep time", "FM ratio", "FM index", "FM decay", "Impact", "Noise level", "Noise decay"
    };
    static final int[] MIN = {-1, 1, 0, 0, 1, 1, -24, 40, 0, -100, 0, 0, 0, 0,
        -48, 1, 25, 0, 1, 0, 0, 1};
    static final int[] MAX = {127, 500, 4000, 100, 4000, 30000, 24, 18000, 100, 100, 1000, 4000, 100, 4000,
        48, 1000, 1600, 600, 1500, 100, 100, 2000};
    private static final String[] UNITS = {"", "ms", "ms", "%", "ms", "ms", "st",
        "Hz", "%", "%", "ms", "ms", "%", "ms", "st", "ms", "×", "", "ms", "%", "%", "ms"};
    // Note override, amp ADSR and gate, tuning, filter cutoff/resonance/amount and filter ADSR.
    // Synths also store bend, sweep time, FM ratio/index/decay, impact and noise level/decay.
    static final int[][] DEFAULTS = {
        {-1, 1, 195,   0,  86,   260, 0,  3900, 12,  29, 0,  28, 0,  52, 30,  78, 150,  45,  44, 20,  2,  65},
        {-1, 1, 120,   0,  76,   180, 0,  4700, 18,  36, 0,  49, 0,  60, 11,  42, 167, 135, 100, 36, 79, 230},
        {-1, 1,  63,   0,  25,    72, 0,  7900, 11,  18, 0,  26, 0,  28,  0,  32, 183,  85,  65, 13, 73, 126},
        {-1, 1, 248,   0, 110,   220, 0,  7200, 27,  20, 0, 105, 0,  72,  2,  60, 359, 290, 380, 31, 29, 320},
        {-1, 2, 178,   0,  88,   200, 0,  3000, 28,  23, 1,  48, 0,  85, 17, 106, 159,  95, 140, 20, 10,  95},
        {-1, 1, 134,   0,  56,   152, 0,  3400, 30,  43, 0,  39, 0,  59,  0,  45, 183,  85,  78, 48, 88, 186},
        {-1, 1,   0, 100, 120, 30000, 0, 18000,  0,   0, 0, 100, 0, 100},
        {-1, 1,   0, 100, 120, 30000, 0, 18000,  0,   0, 0, 100, 0, 100}
    };

    private VoicePatch() {}

    static int dragValue(int field, int initial, float travel) {
        int min = MIN[field], max = MAX[field];
        if (travel == 0f) return initial;
        double t = (initial - min) / (double) (max - min);
        if (field == CUTOFF) {
            double span = Math.log((double) max / min);
            return (int) Math.round(min * Math.exp(span * unit(Math.log((double) initial / min) / span + travel)));
        }
        if (max > 500) {
            t = unit(Math.cbrt(t) + travel);
            return min + (int) Math.round((max - min) * t * t * t);
        }
        return min + (int) Math.round((max - min) * unit(t + travel));
    }

    private static double unit(double t) {
        return Math.max(0, Math.min(1, t));
    }

    static String display(int field, int value) {
        if (field == RATIO || field == INDEX)
            return String.format(java.util.Locale.ROOT, "%.2f%s", value / 100.0, UNITS[field]);
        return value + (UNITS[field].isEmpty() ? "" : " " + UNITS[field]);
    }
}
