package com.s3g.trkr;

import com.s3g.trkr.TonePages.Parameter;

final class CueEffects {
    static final int SLOT = 0, LENGTH = 1, REPEATS = 2, SPEED = 3, REENTRY = 4, PRE_ROLL = 5;
    static final int SLOTS = 2;
    static final Parameter[] FIELDS = {
        choice("CUE", 0, "1 · L1 / L2", "2 · R1 / R2"),
        choice("LENGTH", 2, "1/32", "1/16T", "1/16", "1/8T", "1/8", "1/8 D", "1/4", "1/4 D", "1/2"),
        new Parameter("REPEATS", "RPT", 0, 16, 0, 1, 1, "", false),
        new Parameter("SPEED", "SPD", 25, 400, 100, 1, 100, "×", true),
        choice("RE-ENTRY", 0, "RUNNING", "RESUME"),
        new Parameter("PRE-ROLL", "PRE", 0, 500, 0, 5, 1, "ms", false)
    };
    private static final int[] LENGTH_TICKS = {12, 16, 24, 32, 48, 72, 96, 144, 192};

    private CueEffects() {}

    private static Parameter choice(String name, int initial, String... choices) {
        return new Parameter(name, name, 0, choices.length - 1, initial, 1, 1, "", false, choices);
    }

    static int defaultValue(int slot, int field) {
        if (slot == 1 && field == LENGTH) return 4;
        if (slot == 1 && field == SPEED) return 50;
        return FIELDS[field].initial;
    }

    static int clamp(int field, int value) {
        return Math.max(FIELDS[field].min, Math.min(FIELDS[field].max, value));
    }

    static String display(int field, int value) {
        if (value == 0 && field == REPEATS) return "HOLD";
        return value == 0 && field == PRE_ROLL ? "OFF" : FIELDS[field].display(value);
    }

    static int ticks(int value) { return LENGTH_TICKS[value]; }
}
