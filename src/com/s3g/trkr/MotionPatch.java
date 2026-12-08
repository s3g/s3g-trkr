package com.s3g.trkr;

import com.s3g.trkr.TonePages.Parameter;
import java.util.function.IntUnaryOperator;

final class MotionPatch {
    static final int MODEL = 16, FIRST = LowformPatch.FIRST + LowformPatch.COUNT, COUNT = 26;
    static final int PATH = FIRST + 4, SOUND = FIRST + 5, OVERLAP = FIRST + 18;
    static final TonePages PAGES = new TonePages(FIRST,
        new String[]{"SCAN", "PATH", "ARTICULATION", "EVENTS", "VARIATION"},
        new int[][]{{FIRST, FIRST + 1, FIRST + 2, FIRST + 3, PATH, SOUND},
            {FIRST + 7, FIRST + 8, FIRST + 9, FIRST + 10, FIRST + 11, FIRST + 12},
            {FIRST + 6, FIRST + 13, FIRST + 14, FIRST + 15, FIRST + 16},
            {FIRST + 17, OVERLAP, FIRST + 19, FIRST + 20, FIRST + 21, FIRST + 22},
            {FIRST + 23, FIRST + 24, FIRST + 25}},
        new Parameter[]{
            percent("LOCUS", "LOC", 0, 100, 50), percent("FIELD", "FLD", 1, 100, 100),
            new Parameter("SPEED", "SPD", 5, 400, 100, 1, 100, "×", true), percent("JOIN", "JOIN", 0, 100, 100),
            choice("PATH", "PATH", 0, "FORWARD", "REVERSE", "HOVER", "ROUND TRIP", "MOVING LOOP", "MIRROR", "ZIGZAG", "DRUNK"),
            choice("SOUND", "SND", 0, "CONTINUOUS", "PACKETS", "MOTOR", "BOUNCE", "FREEZE", "ITERATE", "PULSER", "DOUBLETS"),
            rate("PACKET RATE", "P.RT", 25, 2000, 400, 25, "Hz"), choice("RATE BASIS", "BAS", 0, "NORMAL", "HERTZ"),
            rate("PATH RATE", "RTE", 1, 8000, 100, 1, ""), percent("LOOP STEP", "STEP", 0, 100, 5),
            integer("SEED", "SEED", 1, 9999, 1), percent("TRAVEL", "TRVL", 0, 100, 100), percent("JITTER", "JIT", 0, 100, 0),
            percent("PACKET DUTY", "DUTY", 2, 98, 65), rate("MOTOR RATE", "M.RT", 5, 2000, 100, 5, "Hz"),
            percent("MOTOR SYMMETRY", "SYM", 5, 95, 50),
            choice("MOTOR SHAPE", "SHP", 1, "TRIANGLE", "ROUNDED", "PULSE", "EXPONENTIAL", "PLATEAU"),
            choice("EVENT TRIGGER", "TRG", 0, "CLOCK", "PACKET", "TURN"),
            choice("OVERLAP", "OVR", 0, "CUT", "LAYER"), integer("LAYERS", "LYR", 1, 4, 2),
            rate("EVENT RATE", "E.RT", 25, 8000, 400, 25, "Hz"), integer("EVENT REPEATS", "RPT", 1, 16, 2),
            percent("EVENT STEP", "E.ST", 0, 100, 5),
            new Parameter("PITCH SCATTER", "P.SC", 0, 120, 0, 1, 10, "st", false),
            percent("LEVEL VARIATION", "L.VR", 0, 100, 15), percent("INTERVAL CURVE", "CRV", -100, 100, 0)
        }, MotionPatch::applicable, PATH, SOUND, OVERLAP, FIRST + 17);

    private static boolean applicable(int field, IntUnaryOperator values) {
        int offset = field - FIRST, path = values.applyAsInt(PATH), sound = values.applyAsInt(SOUND);
        if (offset == 9) return path == 4;
        if (offset == 10 || offset == 11 || offset == 12) return path >= 6 || (offset == 12 && sound > 0);
        if (offset == 6) return sound == 1 || sound == 2 || (sound >= 3 && values.applyAsInt(FIRST + 17) == 1);
        if (offset == 13) return sound > 0;
        if (offset >= 14 && offset <= 16) return sound == 2;
        if (offset == 19) return sound >= 3 && values.applyAsInt(OVERLAP) == 1;
        if (offset == 20 || offset == 25) return sound >= 3 && values.applyAsInt(FIRST + 17) == 0;
        if (offset == 22) return sound == 5 || sound == 7;
        return offset < 17 || sound >= 3;
    }

    private static Parameter percent(String name, String key, int min, int max, int initial) {
        return new Parameter(name, key, min, max, initial, 1, 1, "%", false);
    }
    private static Parameter integer(String name, String key, int min, int max, int initial) {
        return new Parameter(name, key, min, max, initial, 1, 1, "", false);
    }
    private static Parameter rate(String name, String key, int min, int max, int initial, int step, String unit) {
        return new Parameter(name, key, min, max, initial, step, 100, unit, true);
    }
    private static Parameter choice(String name, String key, int initial, String... values) {
        return new Parameter(name, key, 0, values.length - 1, initial, 1, 1, "", false, values);
    }

    private MotionPatch() {}
}
