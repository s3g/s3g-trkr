package com.s3g.trkr;

final class MixEffects {
    static final int DELAY = 0, REVERB = 1, DRUM_BUS = 2, BUSSES = 3;
    static final int XY = BUSSES;
    static final int PRIORITY = 3, HIGH_PASS = 4, CUES = 5;
    static final String[] NAMES = {"DELAY", "REVERB", "DRUM BUS", "DUCK", "HIGH PASS", "CUES"};
    static final String[] SEND_LABELS = {"XY", "DLY", "REV", "BUS"};
    static final int[] SEND_ORDER = {XY, DELAY, REVERB, DRUM_BUS};
    static final int DELAY_DIVISION = 0, DELAY_FEEDBACK = 1, DELAY_TONE = 2, DELAY_RETURN = 3;
    static final int REVERB_TYPE = 4, REVERB_DECAY = 5, REVERB_PRE = 6, REVERB_TONE = 7, REVERB_RETURN = 8;
    static final int BUS_DRIVE = 9, BUS_GLUE = 10, BUS_ROOM = 11, BUS_WEIGHT = 12, BUS_TONE = 13, BUS_RETURN = 14;
    static final int BUS_CIRCUIT = 15, BUS_SHAPE = 16;
    static final int DUCK_KEY = 17, DUCK_DEPTH = 18, DUCK_THRESHOLD = 19;
    static final int DUCK_ATTACK = 20, DUCK_HOLD = 21, DUCK_RELEASE = 22, DUCK_HPF = 23, DUCK_KNEE = 24, DUCK_ROUTE = 25;
    static final int XY_RETURN = 26, DEFAULT_XY_RETURN = 100;
    static final int SOFT = 0, CLIP = 1, FOLD = 2;
    static final String[] CIRCUITS = {"SOFT", "CLIP", "FOLD"};
    static final String[] DIVISIONS = {"1/32", "1/16", "1/8", "1/8 D", "1/4", "1/2"};
    static final String[] SPACES = {"PLATE", "ROOM"};
    static final String[] LABELS = {"DIVISION", "FEEDBACK", "TONE", "RETURN",
        "TYPE", "DECAY", "PRE-DELAY", "TONE", "RETURN",
        "DRIVE", "GLUE", "ROOM", "WEIGHT", "TONE", "RETURN", "CIRCUIT", "SHAPE",
        "KEY", "DEPTH", "THRESHOLD", "ATTACK", "HOLD", "RELEASE", "DETECTOR HPF", "KNEE", "ROUTE", "RETURN"};
    static final int[][] CONTROLS = {
        {DELAY_DIVISION, DELAY_FEEDBACK, DELAY_TONE, DELAY_RETURN},
        {REVERB_TYPE, REVERB_DECAY, REVERB_PRE, REVERB_TONE, REVERB_RETURN},
        {BUS_CIRCUIT, BUS_DRIVE, BUS_SHAPE, BUS_GLUE, BUS_ROOM, BUS_WEIGHT, BUS_TONE, BUS_RETURN},
        {DUCK_KEY, DUCK_DEPTH, DUCK_THRESHOLD, DUCK_ATTACK, DUCK_HOLD, DUCK_RELEASE, DUCK_HPF, DUCK_KNEE, DUCK_ROUTE}
    };
    static final int[] MIN = {0, 0, 0, 0, 0, 2, 0, 0, 0, 0, 0, -100, 0, -100, 0, 0, 0, 0, 0, -60, 1, 0, 10, 20, 0, 0, 0};
    static final int[] MAX = {5, 85, 100, 100, 1, 80, 100, 100, 100, 100, 100, 100, 100, 100, 100, 2, 100, 4, 24, 0, 250, 1000, 3000, 2000, 24, 1, 100};
    // The XY return is appended to Pattern, outside the original contiguous mixer words.
    static final int[] DEFAULTS = {2, 32, 58, 55, 1, 13, 12, 55, 46, 33, 30, 0, 45, 0, 35, SOFT, 45, 0, 6, -24, 12, 40, 220, 100, 6, 1};
    static final int SEND_WORDS = BUSSES * Pattern.GROUPS;
    static final int LEGACY_WORDS = SEND_WORDS + BUS_CIRCUIT;
    static final int BUS_WORDS = SEND_WORDS + DUCK_KEY;
    static final int WORDS = SEND_WORDS + DEFAULTS.length;

    static void defaults(int[] values, int offset) {
        java.util.Arrays.fill(values, offset, offset + SEND_WORDS, 0);
        System.arraycopy(DEFAULTS, 0, values, offset + SEND_WORDS, DEFAULTS.length);
    }

    static boolean valid(int[] values, int offset) {
        for (int i = 0; i < SEND_WORDS; ++i)
            if (values[offset + i] < 0 || values[offset + i] > 100) return false;
        for (int i = 0; i < DEFAULTS.length; ++i) {
            int value = values[offset + SEND_WORDS + i];
            if (value < MIN[i] || value > MAX[i]) return false;
        }
        return true;
    }

    static boolean cycles(int field) {
        return field == DELAY_DIVISION || field == REVERB_TYPE || field == BUS_CIRCUIT
            || field == DUCK_KEY || field == DUCK_ROUTE;
    }

    private static boolean logarithmic(int field) { return field == DUCK_HPF || field == DUCK_RELEASE || field == DUCK_ATTACK; }

    static float sliderPosition(int field, int value) {
        if (logarithmic(field))
            return (float) (Math.log((double) value / MIN[field]) / Math.log((double) MAX[field] / MIN[field]));
        return (float) (value - MIN[field]) / (MAX[field] - MIN[field]);
    }

    static int sliderValue(int field, float position) {
        float t = Math.max(0f, Math.min(1f, position));
        if (logarithmic(field)) return (int) Math.round(MIN[field] * Math.pow((double) MAX[field] / MIN[field], t));
        return MIN[field] + Math.round(t * (MAX[field] - MIN[field]));
    }

    static String label(int field, int value) {
        switch (field) {
            case DELAY_DIVISION: return DIVISIONS[value];
            case REVERB_TYPE: return SPACES[value];
            case BUS_CIRCUIT: return CIRCUITS[value];
            case REVERB_DECAY: return (value / 10) + "." + (value % 10) + " s";
            case REVERB_PRE: return value + " ms";
            case BUS_ROOM: case BUS_TONE: return value > 0 ? "+" + value : String.valueOf(value);
            case DUCK_KEY: return value == 0 ? "OFF" : Pattern.PADS[value - 1];
            case DUCK_DEPTH: case DUCK_KNEE: return value + " dB";
            case DUCK_THRESHOLD: return value + " dBFS";
            case DUCK_ATTACK: case DUCK_HOLD: case DUCK_RELEASE: return value + " ms";
            case DUCK_HPF: return value + " Hz";
            case DUCK_ROUTE: return value == 0 ? "DRY" : "DRY + SENDS";
            default: return value + "%";
        }
    }

    private MixEffects() {}
}
