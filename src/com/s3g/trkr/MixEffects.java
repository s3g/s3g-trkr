package com.s3g.trkr;

final class MixEffects {
    static final int DELAY = 0, REVERB = 1, DRUM_BUS = 2, BUSSES = 3;
    static final int PRIORITY = 3, HIGH_PASS = 4;
    static final String[] NAMES = {"DELAY", "REVERB", "DRUM BUS", "DUCK", "HIGH PASS"};
    static final int KEY_SEND = 3, DUCK_SCOPE = 26;
    static final String[] SEND_LABELS = {"DLY", "REV", "BUS", "DUCK KEY"};
    static final int[] SEND_ORDER = {DELAY, REVERB, DRUM_BUS, KEY_SEND};
    static final int DELAY_DIVISION = 0, DELAY_FEEDBACK = 1, DELAY_TONE = 2, DELAY_RETURN = 3;
    static final int REVERB_TYPE = 4, REVERB_DECAY = 5, REVERB_PRE = 6, REVERB_TONE = 7, REVERB_RETURN = 8;
    static final int BUS_DRIVE = 9, BUS_GLUE = 10, BUS_ROOM = 11, BUS_WEIGHT = 12, BUS_TONE = 13, BUS_RETURN = 14;
    static final int BUS_CIRCUIT = 15, BUS_SHAPE = 16;
    static final int DUCK_KEY = 17, DUCK_DEPTH = 18, DUCK_THRESHOLD = 19;
    static final int DUCK_ATTACK = 20, DUCK_HOLD = 21, DUCK_RELEASE = 22, DUCK_HPF = 23, DUCK_KNEE = 24, DUCK_ROUTE = 25;
    static final int SOFT = 0, CLIP = 1, FOLD = 2;
    static final String[] CIRCUITS = {"SOFT", "CLIP", "FOLD"};
    static final String[] DIVISIONS = {"1/32", "1/16", "1/8", "1/8 D", "1/4", "1/2"};
    static final String[] SPACES = {"PLATE", "ROOM"};
    static final String[] LABELS = {"DIVISION", "FEEDBACK", "TONE", "RETURN",
        "TYPE", "DECAY", "PRE-DELAY", "TONE", "RETURN",
        "DRIVE", "GLUE", "ROOM", "WEIGHT", "TONE", "RETURN", "CIRCUIT", "SHAPE",
        "KEY", "DEPTH", "THRESHOLD", "ATTACK", "HOLD", "RELEASE", "DETECTOR HPF", "KNEE", "ROUTE", "SCOPE"};
    static final int[][] CONTROLS = {
        {DELAY_DIVISION, DELAY_FEEDBACK, DELAY_TONE, DELAY_RETURN},
        {REVERB_TYPE, REVERB_DECAY, REVERB_PRE, REVERB_TONE, REVERB_RETURN},
        {BUS_CIRCUIT, BUS_DRIVE, BUS_SHAPE, BUS_GLUE, BUS_ROOM, BUS_WEIGHT, BUS_TONE, BUS_RETURN},
        {DUCK_SCOPE, DUCK_DEPTH, DUCK_THRESHOLD, DUCK_ATTACK, DUCK_HOLD, DUCK_RELEASE, DUCK_HPF, DUCK_KNEE, DUCK_ROUTE}
    };
    static final int[] MIN = {0, 0, 0, 0, 0, 2, 0, 0, 0, 0, 0, -100, 0, -100, 0, 0, 0, 0, 0, -60, 1, 0, 10, 20, 0, 0, 0};
    static final int[] MAX = {5, 85, 100, 100, 1, 80, 100, 100, 100, 100, 100, 100, 100, 100, 100, 2, 100, 4, 24, 0, 250, 1000, 3000, 2000, 24, 1, 1};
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
            if (i == DUCK_KEY ? !validKeys(value) : value < MIN[i] || value > MAX[i]) return false;
        }
        return true;
    }

    // This word used to hold Off or a single lane (1..4). Retain those encodings and
    // all subsequent kit offsets. Weighted combinations use four seven-bit percentages.
    private static final int KEY_WEIGHTS = 1 << 28;

    static int keyWeight(int word, int lane) {
        return (word & KEY_WEIGHTS) == 0 ? (word == lane + 1 ? 100 : 0) : (word >>> (7 * lane)) & 127;
    }

    private static boolean validKeys(int word) {
        if (word >= 0 && word <= Pattern.GROUPS) return true;
        if ((word >>> 28) != 1) return false;
        for (int i = 0; i < Pattern.GROUPS; ++i) if (keyWeight(word, i) > 100) return false;
        return true;
    }

    static int withKeyWeight(int word, int lane, int value) {
        int packed = KEY_WEIGHTS, count = 0, full = 0;
        for (int i = 0; i < Pattern.GROUPS; ++i) {
            int weight = i == lane ? Math.max(0, Math.min(100, value)) : keyWeight(word, i);
            packed |= weight << (7 * i);
            if (weight > 0) ++count;
            if (weight == 100) full = i + 1;
        }
        return count == 0 ? 0 : count == 1 && full != 0 ? full : packed;
    }

    static boolean cycles(int field) {
        return field == DELAY_DIVISION || field == REVERB_TYPE || field == BUS_CIRCUIT
            || field == DUCK_SCOPE || field == DUCK_ROUTE;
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
            case DUCK_SCOPE: return value == 0 ? "BANK" : "GLOBAL";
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
