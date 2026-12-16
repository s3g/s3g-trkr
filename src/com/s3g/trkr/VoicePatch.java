package com.s3g.trkr;

final class VoicePatch {
    static final int LEGACY_ENGINES = 8, NOISE_MODEL = 12, WAVESET_MODEL = 13, FULL_NOISE_MODEL = 14, LEGACY_MODEL_COUNT = 15;
    static final int ENGINES = ScannedPatch.ID + 1, WORDS = 14;
    static final int NOTE = 0, ATTACK = 1, DECAY = 2, SUSTAIN = 3, RELEASE = 4, GATE = 5, TUNE = 6;
    static final int CUTOFF = 7, RESONANCE = 8, AMOUNT = 9, F_ATTACK = 10, F_DECAY = 11,
        F_SUSTAIN = 12, F_RELEASE = 13;
    static final int PEAK_CUTOFF = FullNoisePatch.FIRST + FullNoisePatch.COUNT;
    static final int AMP_CURVE = MotionPatch.FIRST + MotionPatch.COUNT, FILTER_CURVE = AMP_CURVE + 1;
    static final int[] PATCH_TAIL = {AMP_CURVE, FILTER_CURVE, PEAK_CUTOFF};
    static boolean isCurve(int field) { return field == AMP_CURVE || field == FILTER_CURVE; }
    private static final int PEAK_MIN = 40, PEAK_MAX = 20000;
    private static final double PEAK_START = .025;
    static final int SYNTHS = 6, DRUM_WORDS = 8;
    static final int BEND = 14, SWEEP = 15, RATIO = 16, INDEX = 17,
        FM_DECAY = 18, IMPACT = 19, NOISE = 20, NOISE_DECAY = 21;
    static final int FM = 0, RESON = 1, TABLE = 2, SYNTH_WORDS = 8;
    static final int FULL_FM = 3, FULL_RESON = 4, FULL_TABLE = 5;
    static final String[] SYNTH_NAMES = {"FM LITE", "RESON LITE", "WT LITE", "FM FULL", "RESON FULL", "WT FULL"};
    static final int BODY = 22, RING = 23, DAMP = 24, BRIGHT = 25, STRIKE = 26,
        POSITION = 27, RES_NOISE = 28, STRETCH = 29;
    static final int BANK = 30, SHAPE = 31, SCAN = 32, SCAN_DECAY = 33, WT_BEND = 34,
        WT_SWEEP = 35, WT_IMPACT = 36, WT_NOISE = 37;
    static final int CUT_ORDER = 38, CUT_REPEAT = 39, CUT_REVERSE = 40, CUT_PITCH = 41, CUT_LEVEL = 42, CUT_JOIN = 43;
    static final int TEX_MODE = 44, TEX_RATE = 45, TEX_LENGTH = 46, TEX_SCATTER = 47, TEX_PITCH = 48,
        TEX_GROUP = 49, TEX_SPREAD = 50, TEX_SEED = 51;
    static final int GRAIN_MODE = 52, GRAIN_SIZE = 53, GRAIN_DENSITY = 54, GRAIN_SPRAY = 55,
        GRAIN_PITCH = 56, GRAIN_SPREAD = 57;
    static final int WEAVE_MODE = 58, WEAVE_LENGTH = 59, WEAVE_LAYERS = 60, WEAVE_EDGE = 61,
        WEAVE_SPREAD = 62, WEAVE_PHASE = 63;
    static final int NOISE_TYPE = 64, NOISE_COLOR = 65, NOISE_BAND = 66, NOISE_RATE = 67, NOISE_EDGE = 68, NOISE_WIDTH = 69;
    static final int CYCLE_GROUP = 70, CYCLE_REPEAT = 71, CYCLE_STRIDE = 72, CYCLE_ORDER = 73, CYCLE_POS = 74, CYCLE_EDGE = 75;
    static final int GLITCH_WET = 76, GLITCH_LENGTH = 77, GLITCH_REPEAT = 78, GLITCH_MODE = 79;
    static final int[] GLITCH_FIELDS = {GLITCH_WET, GLITCH_LENGTH, GLITCH_REPEAT, GLITCH_MODE};
    static final String[] GLITCH_LABELS = {"AMOUNT", "CAPTURE", "REPEATS", "MODE"};
    static final int[][] PHRASE_FIELDS = {
        {CUT_ORDER, CUT_REPEAT, CUT_REVERSE, CUT_PITCH, CUT_LEVEL, CUT_JOIN},
        {TEX_MODE, TEX_RATE, TEX_LENGTH, TEX_SCATTER, TEX_PITCH, TEX_GROUP, TEX_SPREAD, TEX_SEED},
        {GRAIN_MODE, GRAIN_SIZE, GRAIN_DENSITY, GRAIN_SPRAY, GRAIN_PITCH, GRAIN_SPREAD},
        {WEAVE_MODE, WEAVE_LENGTH, WEAVE_LAYERS, WEAVE_EDGE, WEAVE_SPREAD, WEAVE_PHASE},
        {NOISE_TYPE, NOISE_COLOR, NOISE_BAND, NOISE_RATE, NOISE_EDGE, NOISE_WIDTH},
        {CYCLE_GROUP, CYCLE_REPEAT, CYCLE_STRIDE, CYCLE_ORDER, CYCLE_POS, CYCLE_EDGE}
    };
    static final String[][] PHRASE_LABELS = {
        {"ORDER", "REPEAT", "REVERSE", "PITCH VAR", "LEVEL VAR", "JOIN"},
        {"MODE", "RATE", "LENGTH", "SCATTER", "PITCH RANGE", "GROUP", "SPREAD", "SEED"},
        {"MODE", "SIZE", "DENSITY", "POS SPRAY", "PITCH VAR", "SPREAD"},
        {"MODE", "LENGTH", "LAYERS", "EDGE", "SPREAD", "PHASE"},
        {"TYPE", "COLOR", "BANDWIDTH", "DENSITY", "EDGE", "WIDTH"},
        {"GROUP", "REPEATS", "STRIDE", "ORDER", "POSITION", "SEAM"}
    };
    private static final String[] CUT_ORDERS = {"FORWARD", "REVERSE", "PALINDROME", "RANDOM", "WALK", "SHUFFLE"};
    private static final String[] TEX_MODES = {"SPRAY", "GROUPED", "MOTIF", "ORNAMENT"};
    private static final String[] SOURCE_MODES = {"SCAN", "FREEZE", "CLOUD", "SLICE"};
    private static final String[] NOISE_TYPES = {"BAND", "DUST", "CRACKLE", "STATIC", "CLICK", "DATA"};
    private static final String[] CYCLE_ORDERS = {"FORWARD", "REVERSE", "PALINDROME", "SHUFFLE"};
    private static final String[] GLITCH_MODES = {"REPEAT", "REVERSE", "DIVIDE"};
    private static final int[] GLITCH_DEFAULTS = {0, 30, 4, 0};
    private static final int[][] PHRASE_DEFAULTS = {
        {0, 1, 0, 0, 0, 4}, {0, 8, 125, 20, 7, 4, 50, 1}, {2, 48, 24, 40, 3, 55}, {0, 1600, 3, 120, 65, 40},
        {0, 48, 78, 45, 35, 15}, {1, 8, 1, 0, 0, 12}
    };
    static final int[][] ENV_FIELDS = {
        {ATTACK, AMP_CURVE, DECAY, SUSTAIN, RELEASE, GATE, TUNE},
        {F_ATTACK, FILTER_CURVE, F_DECAY, F_SUSTAIN, F_RELEASE, CUTOFF, RESONANCE, PEAK_CUTOFF, AMOUNT},
        {BEND, SWEEP, RATIO, INDEX, FM_DECAY, IMPACT, NOISE, NOISE_DECAY},
        {BODY, RING, DAMP, BRIGHT, STRIKE, POSITION, RES_NOISE, STRETCH},
        {BANK, SHAPE, SCAN, SCAN_DECAY, WT_BEND, WT_SWEEP, WT_IMPACT, WT_NOISE}
    };
    static final String[][] HIT_LABELS = {
        {"BEND", "SWEEP", "FM RATIO", "FM INDEX", "FM DECAY", "IMPACT", "NOISE", "NOISE DECAY"},
        {"BODY", "RING", "DAMP", "BRIGHT", "STRIKE", "POSITION", "NOISE", "STRETCH"},
        {"BANK", "SHAPE", "SCAN", "SCAN DECAY", "BEND", "SWEEP", "IMPACT", "NOISE"}
    };
    static final String[] LOCK_LABELS = {
        "NOTE", "ATK", "DEC", "SUS", "REL", "GATE", "TUN", "CUT", "RES", "AMT", "FAT", "FDC", "FSU", "FRL",
        "BND", "SWP", "RAT", "IDX", "FMD", "IMP", "NOI", "NDC", "BDY", "RNG", "DMP", "BRT", "STR", "POS",
        "NOI", "STC", "BNK", "SHP", "SCN", "SCD", "BND", "SWP", "IMP", "NOI",
        "ORD", "RPT", "REV", "PVR", "LVR", "JON", "MOD", "RTE", "LEN", "SCT", "RNG", "GRP", "SPD", "SED",
        "MOD", "SIZ", "DEN", "SPR", "PVR", "SPD", "MOD", "LEN", "LAY", "EDG", "SPD", "PHS",
        "TYP", "COL", "BND", "DEN", "EDG", "WID", "GRP", "RPT", "STR", "ORD", "POS", "SEM",
        "GLT", "CAP", "RPT", "MOD"
    };
    private static final String[] BODIES = {"OPEN", "KICK", "SNARE", "TOM", "BELL", "HAT", "CRASH", "CBASS"};
    private static final String[] BANKS = {"SINE", "ROUND", "SAW", "ODD", "METAL", "FORM", "HOLLOW", "GLASS"};
    static final int[] GM = {36, 38, 42, 51, 45, 39, 36, 36, 36, 36, 36, 36, 42, 36, 42, 36, 36, 36, 45, 48};
    static final String[] LABELS = {
        "Drum note", "Attack", "Decay", "Sustain", "Release", "Gate", "Tune", "Cutoff",
        "Resonance", "Envelope amount", "Filter attack", "Filter decay", "Filter sustain", "Filter release",
        "Pitch bend", "Sweep time", "FM ratio", "FM index", "FM decay", "Impact", "Noise level", "Noise decay"
    };
    static final int[] MIN = {-1, 1, 0, 0, 1, 1, -24, 40, 0, -100, 0, 0, 0, 0,
        -48, 1, 25, 0, 1, 0, 0, 1,
        0, 10, 0, 0, 0, 0, 0, 50, 0, 0, -100, 1, -48, 1, 0, 0,
        0, 1, 0, 0, 0, 0, 0, 1, 20, 0, 0, 2, 0, 1,
        0, 8, 1, 0, 0, 0, 0, 250, 1, 2, 0, 0,
        0, -100, 0, 1, 0, 0, 1, 1, 1, 0, 0, 0, 0, 2, 1, 0};
    static final int[] MAX = {127, 500, 4000, 100, 4000, 30000, 24, 18000, 100, 100, 1000, 4000, 100, 4000,
        48, 1000, 1600, 600, 1500, 100, 100, 2000,
        7, 2400, 100, 100, 100, 100, 100, 160, 7, 100, 100, 2400, 48, 1500, 100, 100,
        5, 16, 100, 24, 100, 100, 3, 24, 2000, 100, 24, 8, 100, 9999,
        3, 1000, 96, 100, 24, 100, 3, 12000, 4, 2000, 100, 100,
        5, 100, 100, 240, 100, 100, 32, 16, 16, 3, 100, 100, 100, 160, 16, 2};
    private static final String[] UNITS = {"", "ms", "ms", "%", "ms", "ms", "st",
        "Hz", "%", "%", "ms", "ms", "%", "ms", "st", "ms", "×", "", "ms", "%", "%", "ms",
        "", "ms", "%", "%", "%", "%", "%", "%", "", "%", "%", "ms", "st", "ms", "%", "%",
        "", "", "%", "st", "%", "ms", "", "Hz", "ms", "%", "st", "", "%", "",
        "", "ms", "Hz", "%", "st", "%", "", "ms", "", "ms", "%", "%",
        "", "%", "%", "Hz", "%", "%", "", "", "", "", "%", "%", "%", "ms", "", ""};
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
        {-1, 1,   0, 100, 120, 30000, 0, 18000,  0,   0, 0, 100, 0, 100},
        {-1, 1,   0, 100,  30,   480, 0, 18000,  0,   0, 0, 100, 0, 100},
        {-1, 3,   0, 100, 100,   850, 0, 18000,  0,   0, 0, 100, 0, 100},
        {-1, 4,   0, 100,  75,   550, 0, 18000,  0,   0, 0, 100, 0, 100},
        {-1, 8,   0, 100, 330,  2600, 0, 18000,  0,   0, 0, 100, 0, 100},
        {-1, 1,  85,   0,  45,   120, 0, 18000,  0,   0, 0, 100, 0, 100},
        {-1, 2,   0, 100, 150,   360, 0, 18000,  0,   0, 0, 100, 0, 100},
        {-1, 2,   0, 100, 100,   480, 0, 18000,  0,   0, 0, 100, 0, 100},
        {-1, 2, 120,  76, 120,   480, 0, 18000,  0,   0, 0, 100, 0, 100},
        {-1, 3,   0, 100, 100,   960, 0, 18000,  0,   0, 0, 100, 0, 100},
        {-1, 1, 0, 100, 18, 2500, 0, 18000, 0, 0, 0, 100, 0, 100},
        {-1, 1, 0, 100, 80, 2400, 0, 18000, 0, 0, 0, 100, 0, 100},
        {-1, 3, 180, 75, 180, 1200, 0, 18000, 0, 0, 0, 100, 0, 100}
    };
    // BODY, ring, damping, brightness, strike, position, noise, modal stretch.
    private static final int[][] RESON_DEFAULTS = {
        {1, 560, 62, 39, 46, 18,  3, 100},
        {2, 195, 62, 82, 64, 33, 58, 100},
        {5, 115, 57, 98, 51, 43, 72, 102},
        {4, 740, 32, 95, 48, 56, 16, 108},
        {3, 420, 45, 66, 40, 37, 13,  96},
        {0, 180, 76, 88, 63, 55, 88, 128}
    };
    // BANK, shape, scan, scan decay, bend, sweep, impact, noise.
    private static final int[][] TABLE_DEFAULTS = {
        {1, 12, 62,  90, 31,  74, 34,  3},
        {3, 39, 50,  92,  8,  44, 57, 62},
        {4, 71, 25,  73,  0,  60, 36, 78},
        {7, 64, 34, 360,  2,  85, 40, 23},
        {1, 27, 49, 142, 17, 115, 36, 13},
        {6, 40, 43, 100,  0,  53, 57, 88}
    };

    private VoicePatch() {}

    private static final int[] FILTER_WITH_PEAK = java.util.Arrays.copyOf(ENV_FIELDS[1], ENV_FIELDS[1].length - 1);

    static int[] filterFields(int peak) { return peak > 0 ? FILTER_WITH_PEAK : ENV_FIELDS[1]; }

    static TonePages fullTone(int synth) {
        if (synth == FULL_FM) return FullFmPatch.DEFINITION;
        if (synth == FULL_RESON) return FullResonPatch.DEFINITION;
        if (synth == FULL_TABLE) return FullTablePatch.DEFINITION;
        return null;
    }

    static TonePages fullTone(int model, int synth) {
        if (model == MembraneKickPatch.ID) return MembraneKickPatch.PAGES;
        if (model == MediumPatch.ID) return MediumPatch.PAGES;
        if (model == ScannedPatch.ID) return ScannedPatch.PAGES;
        if (model == LowformPatch.MODEL) return LowformPatch.PAGES;
        if (model == MotionPatch.MODEL) return MotionPatch.PAGES;
        return model == FULL_NOISE_MODEL ? FullNoisePatch.DEFINITION : model < SYNTHS ? fullTone(synth) : null;
    }

    static TonePages enginePages(int model, int synth) {
        if (model == GrainPatch.MODEL) return GrainPatch.DEFINITION;
        if (model == WeavePatch.MODEL) return WeavePatch.DEFINITION;
        TonePages sample = SamplePatch.pages(model);
        if (sample != null) return sample;
        return fullTone(model, synth);
    }

    static int[] expandedSampleFields(int model) {
        if (model == GrainPatch.MODEL) return GrainPatch.FIELDS;
        return model == WeavePatch.MODEL ? WeavePatch.FIELDS : SamplePatch.fields(model);
    }

    static String enginePageLabel(TonePages tone, int model, int field) {
        if (field < tone.first)
            return PHRASE_LABELS[model - LEGACY_ENGINES][field - phraseFields(model)[0]];
        return tone.parameter(field).label;
    }

    static TonePages extendedTone(int field) {
        if (field >= ScannedPatch.FIRST) return ScannedPatch.PAGES;
        if (field >= MediumPatch.FIRST) return MediumPatch.PAGES;
        if (field >= MembraneKickPatch.FIRST) return MembraneKickPatch.PAGES;
        if (field >= MotionPatch.FIRST) return MotionPatch.PAGES;
        if (field >= LowformPatch.FIRST) return LowformPatch.PAGES;
        if (field >= SamplePatch.FIRST) return SamplePatch.metadata(field);
        if (field >= WeavePatch.FIRST) return WeavePatch.DEFINITION;
        if (field >= GrainPatch.FIRST) return GrainPatch.DEFINITION;
        if (field >= FullNoisePatch.FIRST) return FullNoisePatch.DEFINITION;
        if (field >= FullTablePatch.FIRST) return FullTablePatch.DEFINITION;
        return field < FullResonPatch.FIRST ? FullFmPatch.DEFINITION : FullResonPatch.DEFINITION;
    }

    static int min(int field) { return isCurve(field) ? -100 : field == PEAK_CUTOFF ? 0 : field < FullFmPatch.FIRST ? MIN[field] : extendedTone(field).parameter(field).min; }
    static int max(int field) { return isCurve(field) ? 100 : field == PEAK_CUTOFF ? PEAK_MAX : field < FullFmPatch.FIRST ? MAX[field] : extendedTone(field).parameter(field).max; }
    static int step(int field) {
        return field < FullFmPatch.FIRST || field == PEAK_CUTOFF || isCurve(field) ? 1 : extendedTone(field).parameter(field).step;
    }
    static String lockLabel(int field) {
        if (isCurve(field)) return field == AMP_CURVE ? "ACRV" : "FCRV";
        if (field == PEAK_CUTOFF) return "PK";
        return field < FullFmPatch.FIRST ? LOCK_LABELS[field] : extendedTone(field).parameter(field).shortLabel;
    }

    private static final String[] NO_CHOICES = {};

    static String[] choices(int field) {
        if (field == PEAK_CUTOFF || isCurve(field)) return NO_CHOICES;
        if (field >= FullFmPatch.FIRST) return extendedTone(field).parameter(field).choices;
        switch (field) {
            case BODY: return BODIES;
            case BANK: return BANKS;
            case CUT_ORDER: return CUT_ORDERS;
            case TEX_MODE: return TEX_MODES;
            case GRAIN_MODE: case WEAVE_MODE: return SOURCE_MODES;
            case NOISE_TYPE: return NOISE_TYPES;
            case CYCLE_ORDER: return CYCLE_ORDERS;
            case GLITCH_MODE: return GLITCH_MODES;
            default: return NO_CHOICES;
        }
    }

    static int defaultFor(int model, int field) {
        if (field == PEAK_CUTOFF || isCurve(field)) return 0;
        if (field >= FullFmPatch.FIRST) return extendedTone(field).parameter(field).initial;
        if (field >= GLITCH_WET) return GLITCH_DEFAULTS[field - GLITCH_WET];
        if (field >= CUT_ORDER) return PHRASE_DEFAULTS[model - LEGACY_ENGINES][field - phraseFields(model)[0]];
        if (field >= BANK) return TABLE_DEFAULTS[model][field - BANK];
        if (field >= BODY) return RESON_DEFAULTS[model][field - BODY];
        return DEFAULTS[model][field];
    }

    private static final int[] NO_PHRASE_FIELDS = {};
    static int[] phraseFields(int model) { return model >= MembraneKickPatch.ID ? NO_PHRASE_FIELDS : PHRASE_FIELDS[model - LEGACY_ENGINES]; }
    static int dragValue(int field, int initial, float travel) {
        return travel == 0f ? initial : sliderValue(field, sliderPosition(field, initial) + travel);
    }

    static int adjust(int field, int value, int direction) {
        if (field == PEAK_CUTOFF) {
            double position = value == 0 && direction > 0 ? PEAK_START : sliderPosition(field, value);
            return sliderValue(field, position + .01 * direction);
        }
        return value + step(field) * direction;
    }

    static int clamp(int field, int value) {
        if (field == PEAK_CUTOFF && value > 0) return Math.max(PEAK_MIN, Math.min(PEAK_MAX, value));
        return Math.max(min(field), Math.min(max(field), value));
    }

    static double sliderPosition(int field, int value) {
        if (isCurve(field)) return unit((value + 100) / 200.0);
        if (field == PEAK_CUTOFF)
            return value <= 0 ? 0 : PEAK_START + (1 - PEAK_START) * unit(Math.log((double) value / PEAK_MIN)
                / Math.log((double) PEAK_MAX / PEAK_MIN));
        if (field >= FullFmPatch.FIRST) return extendedTone(field).parameter(field).sliderPosition(value);
        int min = MIN[field], max = MAX[field];
        if (field == CUTOFF) return unit(Math.log((double) value / min) / Math.log((double) max / min));
        double fraction = unit((value - min) / (double) (max - min));
        return max > 500 ? Math.cbrt(fraction) : fraction;
    }

    static int sliderValue(int field, double position) {
        double t = unit(position);
        if (isCurve(field)) return (int) Math.round(200 * t) - 100;
        if (field == PEAK_CUTOFF) {
            if (t < PEAK_START) return 0;
            return (int) Math.round(PEAK_MIN * Math.pow((double) PEAK_MAX / PEAK_MIN, (t - PEAK_START) / (1 - PEAK_START)));
        }
        if (field >= FullFmPatch.FIRST) return extendedTone(field).parameter(field).sliderValue(t);
        int min = MIN[field], max = MAX[field];
        if (field == CUTOFF) return (int) Math.round(min * Math.exp(Math.log((double) max / min) * t));
        if (max > 500) t = t * t * t;
        return min + (int) Math.round((max - min) * t);
    }

    private static double unit(double t) {
        return Math.max(0, Math.min(1, t));
    }

    static String display(int field, int value) {
        if (isCurve(field)) return value == 0 ? "Linear" : (value > 0 ? "Fast " : "Slow ") + Math.abs(value) + "%";
        if (field == PEAK_CUTOFF) return value <= 0 ? "Off" : value + " Hz";
        if (field >= FullResonPatch.FIRST) return extendedTone(field).parameter(field).display(value);
        if (field >= FullFmPatch.FIRST) return FullFmPatch.display(field, value);
        String[] options = choices(field);
        if (options.length > 0) return options[value - min(field)];
        if (field == RATIO || field == INDEX)
            return String.format(java.util.Locale.ROOT, "%.2f%s", value / 100.0, UNITS[field]);
        return value + (UNITS[field].isEmpty() ? "" : " " + UNITS[field]);
    }

    static String lockValue(int field, int value) {
        if (field >= FullFmPatch.FIRST || choices(field).length > 0 || field == RATIO || field == INDEX)
            return display(field, value);
        return Integer.toString(value);
    }
}
