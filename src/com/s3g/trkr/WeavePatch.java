package com.s3g.trkr;

import static com.s3g.trkr.VoicePatch.WEAVE_EDGE;
import static com.s3g.trkr.VoicePatch.WEAVE_LAYERS;
import static com.s3g.trkr.VoicePatch.WEAVE_LENGTH;
import static com.s3g.trkr.VoicePatch.WEAVE_MODE;
import static com.s3g.trkr.VoicePatch.WEAVE_PHASE;
import static com.s3g.trkr.VoicePatch.WEAVE_SPREAD;

final class WeavePatch {
    static final int MODEL = 11;
    static final int FIRST = GrainPatch.FIRST + GrainPatch.COUNT;
    static final int PITCH = FIRST, SHAPE = FIRST + 1, REVERSE = FIRST + 2, SPRAY = FIRST + 3,
        BIAS = FIRST + 4, DURATION_VAR = FIRST + 5, PITCH_VAR = FIRST + 6, LEVEL_VAR = FIRST + 7,
        ADVANCE = FIRST + 8, POSITION = FIRST + 9, FIELD = FIRST + 10, SPEED = FIRST + 11, COUNT = 12;
    private static final int PLATEAU = 3;
    static final TonePages DEFINITION = new TonePages(FIRST,
        new String[]{"LAYERS", "SHAPE", "MOTION", "VARIATION", "SOURCE"},
        new int[][]{
            {WEAVE_MODE, WEAVE_LENGTH, WEAVE_LAYERS, PITCH},
            {SHAPE, WEAVE_EDGE, WEAVE_SPREAD, REVERSE},
            {SPRAY, BIAS, WEAVE_PHASE, ADVANCE},
            {DURATION_VAR, PITCH_VAR, LEVEL_VAR},
            {POSITION, FIELD, SPEED}
        },
        new TonePages.Parameter[]{
            value("Pitch ratio", "WPR", 25, 400, 100, 100, "×"),
            choices("Shape", "WSH", PLATEAU, "BELL", "HANN", "TRIANGLE", "PLATEAU"),
            percent("Reverse", "WRV", 0),
            percent("Position spray", "WSP", 0),
            choices("Spray bias", "WBI", 1, "BEHIND", "AROUND", "AHEAD"),
            percent("Duration var", "WDV", 0),
            value("Pitch var", "WPV", 0, 24, 0, 1, "st"),
            percent("Level var", "WLV", 0),
            choices("Advance", "WAD", 0, "SCAN", "PER LAYER"),
            percent("Position", "WPS", 50),
            value("Field", "WFD", 2, 100, 100, 1, "%"),
            value("Scan rate", "WRT", -400, 400, 100, 100, "×")
        },
        (field, values) -> (field != WEAVE_EDGE || values.applyAsInt(SHAPE) == PLATEAU)
            && (field != BIAS || values.applyAsInt(SPRAY) > 0), SHAPE, SPRAY);

    static final int[] FIELDS = new int[VoicePatch.phraseFields(MODEL).length + COUNT];
    static {
        int[] base = VoicePatch.phraseFields(MODEL);
        System.arraycopy(base, 0, FIELDS, 0, base.length);
        System.arraycopy(DEFINITION.fields, 0, FIELDS, base.length, COUNT);
    }

    private static TonePages.Parameter value(String label, String lock, int min, int max, int initial, int scale, String unit) {
        return new TonePages.Parameter(label, lock, min, max, initial, 1, scale, unit, false);
    }

    private static TonePages.Parameter percent(String label, String lock, int initial) {
        return value(label, lock, 0, 100, initial, 1, "%");
    }

    private static TonePages.Parameter choices(String label, String lock, int initial, String... choices) {
        return new TonePages.Parameter(label, lock, 0, choices.length - 1, initial, 1, 1, "", false, choices);
    }

    private WeavePatch() {}
}
