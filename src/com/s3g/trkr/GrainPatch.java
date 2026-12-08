package com.s3g.trkr;

import static com.s3g.trkr.VoicePatch.GRAIN_DENSITY;
import static com.s3g.trkr.VoicePatch.GRAIN_MODE;
import static com.s3g.trkr.VoicePatch.GRAIN_PITCH;
import static com.s3g.trkr.VoicePatch.GRAIN_SIZE;
import static com.s3g.trkr.VoicePatch.GRAIN_SPRAY;
import static com.s3g.trkr.VoicePatch.GRAIN_SPREAD;

final class GrainPatch {
    static final int MODEL = 10, BASE_WORDS = 6;
    static final int FIRST = VoicePatch.PEAK_CUTOFF + 1;
    static final int WINDOW = FIRST, PITCH = FIRST + 1, BIAS = FIRST + 2, REVERSE = FIRST + 3,
        SIZE_VAR = FIRST + 4, LEVEL_VAR = FIRST + 5, TIMING = FIRST + 6, SCATTER = FIRST + 7,
        PROCESS = FIRST + 8, AMOUNT = FIRST + 9, SKEW = FIRST + 10, REGIONS = FIRST + 11,
        ADVANCE = FIRST + 12, QUALITY = FIRST + 13, POSITION = FIRST + 14, FIELD = FIRST + 15,
        SPEED = FIRST + 16, COUNT = 17;
    static final TonePages DEFINITION = new TonePages(FIRST,
        new String[]{"GRAIN", "SHAPE", "CLOUD", "VARIATION", "PROCESS", "REGIONS", "SOURCE"},
        new int[][]{
            {GRAIN_MODE, GRAIN_SIZE, GRAIN_DENSITY, PITCH},
            {WINDOW, GRAIN_SPREAD, SKEW, QUALITY},
            {GRAIN_SPRAY, BIAS, GRAIN_PITCH, REVERSE},
            {SIZE_VAR, LEVEL_VAR, TIMING, SCATTER},
            {PROCESS, AMOUNT, ADVANCE, SPEED},
            {REGIONS},
            {POSITION, FIELD}
        },
        new TonePages.Parameter[]{
            choices("Window", "WIN", 5, "PARZEN", "SINE", "HANN", "TRIANGLE", "GAUSSIAN", "BELL"),
            value("Pitch ratio", "GPR", 25, 400, 100, 100, "×"),
            choices("Spray bias", "GBI", 1, "BEHIND", "AROUND", "AHEAD"),
            percent("Reverse", "GRV", 0),
            percent("Size variation", "GSV", 0),
            percent("Level variation", "GLV", 0),
            choices("Timing", "GTM", 0, "REGULAR", "SCATTER"),
            percent("Time scatter", "GSC", 0),
            choices("Process", "GPC", 0, "ORDINARY", "STUTTER", "SHRINK", "DOUBLETS", "SORTER"),
            percent("Process amount", "GAM", 0),
            value("Envelope skew", "GSK", -100, 100, 0, 1, "%"),
            value("Regions", "GRG", 1, 64, 8, 1, ""),
            choices("Advance", "GAD", 0, "SCAN", "PER GRAIN"),
            choices("Grain limit", "GQL", 1, "4", "8", "16"),
            percent("Position", "GPS", 50),
            value("Field", "GFD", 2, 100, 100, 1, "%"),
            value("Scan rate", "GSP", -400, 400, 100, 100, "×")
        },
        (field, values) -> {
            if (field == BIAS) return values.applyAsInt(GRAIN_SPRAY) > 0;
            if (field == SCATTER) return values.applyAsInt(TIMING) == 1;
            if (field == AMOUNT) return values.applyAsInt(PROCESS) != 0;
            if (field == REGIONS) return values.applyAsInt(GRAIN_MODE) == 3 || values.applyAsInt(PROCESS) == 4;
            return true;
        }, GRAIN_MODE, GRAIN_SPRAY, TIMING, PROCESS);

    static final int[] FIELDS = new int[BASE_WORDS + COUNT];
    static {
        for (int i = 0; i < BASE_WORDS; ++i) FIELDS[i] = GRAIN_MODE + i;
        System.arraycopy(DEFINITION.fields, 0, FIELDS, BASE_WORDS, COUNT);
    }

    private static TonePages.Parameter value(String label, String lock, int min, int max,
                                             int initial, int scale, String unit) {
        return new TonePages.Parameter(label, lock, min, max, initial, 1, scale, unit, false);
    }

    private static TonePages.Parameter percent(String label, String lock, int defaultValue) {
        return value(label, lock, 0, 100, defaultValue, 1, "%");
    }

    private static TonePages.Parameter choices(String label, String lock, int initial, String... choices) {
        return new TonePages.Parameter(label, lock, 0, choices.length - 1, initial, 1, 1, "", false, choices);
    }

    private GrainPatch() {}
}
