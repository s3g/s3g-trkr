package com.s3g.trkr;

import com.s3g.trkr.TonePages.Parameter;

/** Pattern settings and display weights for the five-point FX field. */
final class FxZones {
    static final int COUNT = 5, FIELD = Pattern.GROUPS, CONTROLS = FIELD + 3 * COUNT;
    static final int SIZE = 1000, MAX_BIAS = 80;
    static final String[] NAMES = {"DRY", "STUTTER", "SPOOL", "RERUN", "OVERRIDE"};
    private static final int[] DEFAULTS = {500, 500, 0, 500, 100, 0, 900, 500, 0, 500, 900, 0, 100, 500, 0};
    static final int[] FIRST_PARAM = {0, 0, 3, 6, 8, 20};
    static final Parameter[] PARAMS = {
        param("WINDOW", 24, 160, 80, "ms"), param("GATE", 10, 100, 83, "%"), param("RECAPTURE", 1, 10, 8, "×"),
        param("BRAKE", 100, 600, 450, "ms"), param("REVERSE", 0, 100, 76, "%"), param("RECOVERY", 100, 600, 450, "ms"),
        param("WINDOW", 120, 500, 420, "ms"), param("REPEATS", 1, 3, 3, "×"),
        param("SIZE", 8, 1200, 160, "ms"), new Parameter("RATE", "RATE", 25, 400, 100, 1, 100, "×", true),
        param("REPEAT", 0, 100, 65, "%"), param("SKIP", 0, 100, 34, "%"),
        param("REVERSE", 0, 100, 28, "%"), param("CROSSFADE", 1, 45, 12, "%"), param("GLIDE", 10, 2000, 140, "ms"),
        param("SPREAD", 0, 100, 25, "%"), param("CRUSH", 0, 100, 0, "%"), param("ERROR", 0, 100, 0, "%"),
        new Parameter("ERROR MODE", "ERR", 0, 4, 0, 1, 1, "", false, "MIXED", "HOLD", "DROP", "SCRAMBLE", "DATA"),
        new Parameter("SKIP GRID", "GRID", 0, 4, 0, 1, 1, "", false, "FREE", "1/8", "1/8T", "1/16", "1/32")
    };
    static final int WORDS = CONTROLS + PARAMS.length;

    static void defaults(int[] words, int offset) {
        java.util.Arrays.fill(words, offset, offset + FIELD, 0);
        System.arraycopy(DEFAULTS, 0, words, offset + FIELD, DEFAULTS.length);
        for (int i = 0; i < PARAMS.length; ++i) words[offset + CONTROLS + i] = PARAMS[i].initial;
    }

    static boolean valid(int[] words, int offset) {
        for (int i = 0; i < FIELD; ++i)
            if (words[offset + i] < 0 || words[offset + i] > 100) return false;
        for (int i = 0; i < COUNT; ++i) {
            int at = offset + FIELD + i * 3, margin = i == 0 ? 180 : 35;
            if (words[at] < margin || words[at] > SIZE - margin || words[at + 1] < margin
                    || words[at + 1] > SIZE - margin || Math.abs((long) words[at + 2]) > MAX_BIAS) return false;
        }
        for (int i = 0; i < PARAMS.length; ++i) {
            int value = words[offset + CONTROLS + i];
            if (value < PARAMS[i].min || value > PARAMS[i].max) return false;
        }
        return true;
    }

    static void weights(int[] words, int offset, float x, float y, float[] weights) {
        float nearest = Float.POSITIVE_INFINITY;
        for (int i = 0; i < COUNT; ++i) {
            int at = offset + 3 * i;
            float dx = .001f * (x - words[at]), dy = .001f * (y - words[at + 1]);
            weights[i] = dx * dx + dy * dy - .001f * words[at + 2];
            nearest = Math.min(nearest, weights[i]);
        }
        float total = 0;
        for (int i = 0; i < COUNT; ++i) {
            float gain = smooth(Math.max(0f, 1f - (weights[i] - nearest) / .105f));
            total += weights[i] = gain * gain;
        }
        float dx = .001f * (x - words[offset]), dy = .001f * (y - words[offset + 1]);
        float away = smooth(Math.max(0f, Math.min(1f, ((float) Math.sqrt(dx * dx + dy * dy) - .045f) / .10f)));
        for (int i = 0; i < COUNT; ++i) weights[i] *= away / total;
        weights[0] += 1 - away;
    }

    private static float smooth(float x) { return x * x * (3 - 2 * x); }
    private static Parameter param(String name, int min, int max, int initial, String unit) {
        return new Parameter(name, name, min, max, initial, 1, 1, unit, false);
    }
    private FxZones() {}
}
