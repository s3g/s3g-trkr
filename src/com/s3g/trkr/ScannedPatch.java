package com.s3g.trkr;

import com.s3g.trkr.TonePages.Parameter;

/** Controls for the single Scanned string on a SYNTH path. */
final class ScannedPatch {
    static final int ID = 19, COUNT = 16, FIRST = MediumPatch.FIRST + MediumPatch.COUNT;
    static final int EXCITE = FIRST + 0, PICK = FIRST + 1, HIT = FIRST + 2, MOTION = FIRST + 3, DAMP = FIRST + 4, BRIGHT = FIRST + 5,
            DRIVE = FIRST + 6, TOUCH = FIRST + 7, PROFILE = FIRST + 8, MASS = FIRST + 9, TENSION = FIRST + 10, ANCHOR = FIRST + 11, FREEZE = FIRST + 12,
            MODEL = FIRST + 13, DECAY = FIRST + 14, DISPERSION = FIRST + 15;

    static final TonePages PAGES = new TonePages(FIRST, new String[]{"EXCITE", "BODY"},
            new int[][] {
                {MODEL, EXCITE, PICK, HIT, BRIGHT, DRIVE, TOUCH, FREEZE},
                {MOTION, DAMP, PROFILE, MASS, TENSION, ANCHOR, DECAY, DISPERSION}
            }, new Parameter[] {
                choice("NOTE EXCITER", "EXC", 0, "PLUCK", "STRIKE", "NOISE"),
                percent("STRIKE POSITION", "PICK", 1, 99, 24),
                percent("INITIAL EXCITATION", "HIT", 0, 100, 79),
                new Parameter("MOTION RATE", "RATE", 5, 600, 120, 1, 100, "Hz", true),
                percent("DAMPING", "DAMP", 0, 100, 12),
                percent("BRIGHTNESS", "BRIT", 0, 100, 75),
                percent("SUSTAINED DRIVE", "DRIV", 0, 100, 15),
                percent("TOUCH DRIVE", "TCH", 0, 100, 24),
                choice("BODY PROFILE", "BODY", 1, "EVEN", "RAMP", "COSINE", "IRREGULAR"),
                percent("MASS VARIATION", "MASS", 0, 100, 30),
                percent("TENSION VARIATION", "TENS", 0, 100, 25),
                percent("ANCHOR STIFFNESS", "ANCH", 0, 100, 15),
                choice("FREEZE SHAPE", "FRZ", 0, "OFF", "ON"),
                choice("MODEL", "MOD", 0, "SCAN", "STRING"),
                new Parameter("STRING DECAY", "DEC", 180, 12000, 4400, 20, 1, "ms", true),
                percent("STRING DISPERSION", "DISP", 0, 100, 16)
            }, (field, values) -> {
                boolean string = values.applyAsInt(MODEL) == 1;
                boolean frozen = !string && values.applyAsInt(FREEZE) != 0;
                switch (field) {
                    case PICK: return values.applyAsInt(EXCITE) != 2;
                    case FREEZE: return !string;
                    case DECAY: case DISPERSION: return string;
                    case DRIVE: case TOUCH: case DAMP: return !frozen;
                    case MOTION: case PROFILE: case ANCHOR: return !string && !frozen;
                    case MASS: case TENSION: return !string && !frozen && values.applyAsInt(PROFILE) != 0;
                    default: return true;
                }
            }, MODEL, EXCITE, PROFILE, FREEZE);

    private static Parameter choice(String label, String abbreviation, int initial, String... choices) {
        return new Parameter(label, abbreviation, 0, choices.length - 1, initial, 1, 1, "", false, choices);
    }

    private static Parameter percent(String label, String abbreviation, int min, int max, int initial) {
        return new Parameter(label, abbreviation, min, max, initial, 1, 1, "%", false);
    }

    private ScannedPatch() {}
}
