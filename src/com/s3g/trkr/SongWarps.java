package com.s3g.trkr;

import java.io.IOException;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** A shared timing curve assembled from four serial transforms. */
final class SongWarps {
    static final String OFF = "off", GLOBAL = "global", PATTERN = "pattern";
    static final int ONE = 65536, PASSES = 4;
    static final int TYPE = 0, FROM = 1, TO = 2, REPEAT = 3, SHAPE = 4, GRID = 5, PULSES = 6, MIX = 7;
    static final int BYPASS = 0, CURVE = 1, STEPS = 2, EUCLID = 3, DRAWN = 4;
    static final int FIRST_POINT = 8, POINTS = 3;
    static final int DRAW_SEGMENTS = 32, DRAW_ONE = DRAW_SEGMENTS * 100;
    private final int[][] strokes = new int[PASSES][];
    static final int[] CYCLES = {1, 2, 4, 8, 16, 32, -1, -2, -3, -4};
    static final String[] TYPES = {"Off", "Curve", "Steps", "Euclid", "Drawn"};
    static final String[] FIELDS = {"Type", "From", "To", "Divisions", "Shape", "Grid", "Pulses", "Mix", "At 25%", "At 50%", "At 75%"};
    private static final int[] MIN = {0, 0, 1, 1, 33, 2, 1, 0, 0, 0, 0};
    private static final int[] MAX = {DRAWN, 99, 100, 16, 300, 64, 64, 100, 100, 100, 100};

    private final int[][] stages = new int[PASSES][];
    private int cycle = 4;
    private int compiledTicks;
    private int[] offsets;

    private static final int[] INITIAL = {BYPASS, 0, 100, 1, 136, 8, 5, 100, 25, 50, 75};

    static int initialValue(int pass, int field) { return field == TYPE && pass == 0 ? CURVE : INITIAL[field]; }

    SongWarps() {
        for (int pass = 0; pass < PASSES; ++pass) {
            stages[pass] = INITIAL.clone();
            stages[pass][TYPE] = initialValue(pass, TYPE);
        }
    }

    SongWarps(SongWarps source) {
        cycle = source.cycle;
        for (int i = 0; i < PASSES; ++i) {
            stages[i] = source.stages[i].clone();
            if (source.strokes[i] != null) strokes[i] = source.strokes[i].clone();
        }
    }

    boolean sameShape(SongWarps other) {
        return cycle == other.cycle && java.util.Arrays.deepEquals(stages, other.stages) && java.util.Arrays.deepEquals(strokes, other.strokes);
    }

    int cycle() { return cycle; }
    void setCycle(int choice) { cycle = choice; offsets = null; }
    boolean followsHead() { return cycle < 0; }
    String shortCycle() { return followsHead() ? "HEAD " + Pattern.PADS[-cycle - 1] : cycle + "B"; }

    static String cycleLabel(int value) {
        if (value < 0) return "Head " + Pattern.PADS[-value - 1];
        return value + (value == 1 ? " beat" : " beats");
    }

    int cycleTicks(Pattern pattern) {
        return followsHead() ? pattern.loopTicks(0, -cycle - 1) : cycle * Pattern.PPQN;
    }
    int value(int pass, int field) { return stages[pass][field]; }

    int min(int pass, int field) {
        if (field > FIRST_POINT) return value(pass, field - 1);
        return field == TO ? value(pass, FROM) + 1 : MIN[field];
    }

    int max(int pass, int field) {
        if (field >= FIRST_POINT && field < FIRST_POINT + POINTS - 1) return value(pass, field + 1);
        if (field == FROM) return value(pass, TO) - 1;
        if (field == PULSES) return value(pass, GRID);
        return MAX[field];
    }

    void set(int pass, int field, int value) {
        int[] stage = stages[pass];
        int next = Math.max(min(pass, field), Math.min(max(pass, field), value));
        if (stage[field] == next) return;
        if (field >= FIRST_POINT && strokes[pass] != null) {
            int[] knots = strokes[pass];
            int span = DRAW_SEGMENTS / 4, center = (field - FIRST_POINT + 1) * span;
            int target = Math.max(knots[center - span], Math.min(knots[center + span], next * DRAW_SEGMENTS));
            // Rescale the two adjacent sections while preserving their finer hand-drawn timing.
            rescale(knots, center - span, center, knots[center - span], target);
            rescale(knots, center, center + span, target, knots[center + span]);
            knots[center] = target;
        }
        stage[field] = next;
        if (field == GRID) stage[PULSES] = Math.min(stage[PULSES], stage[GRID]);
        offsets = null;
    }

    private static void rescale(int[] knots, int a, int b, int low, int high) {
        int oldLow = knots[a], range = knots[b] - oldLow;
        for (int i = a + 1; i < b; ++i) {
            float phase = range == 0 ? (float)(i - a) / (b - a) : (float)(knots[i] - oldLow) / range;
            knots[i] = low + Math.round(phase * (high - low));
        }
    }

    static String format(int field, int value) {
        if (field == TYPE) return TYPES[value];
        if (field == SHAPE) return String.format(java.util.Locale.ROOT, "%.2f", value / 100.0);
        return value + (field == FROM || field == TO || field == MIX || field >= FIRST_POINT ? "%" : "");
    }

    // Offsets are in fixed-point musical ticks so the audio clock does no
    // curve evaluation or allocation. The straight component bounds density.
    int[] offsets(int ticks) {
        if (offsets != null && compiledTicks == ticks) return offsets;
        int[] result = new int[ticks + 1];
        boolean changed = false;
        for (int i = 1; i < ticks; ++i) {
            double phase = (double) i / ticks, mapped = phase;
            for (int pass = 0; pass < PASSES; ++pass) mapped = transform(mapped, pass);
            result[i] = (int) Math.round((.25 * phase + .75 * mapped) * ticks * ONE);
            changed |= result[i] != i * ONE;
        }
        result[ticks] = ticks * ONE;
        compiledTicks = ticks;
        offsets = changed ? result : new int[0];
        return offsets;
    }

    private double transform(double phase, int pass) {
        int[] stage = stages[pass];
        int type = stage[TYPE];
        double from = stage[FROM] / 100.0, to = stage[TO] / 100.0;
        if (type == BYPASS || stage[MIX] == 0 || phase <= from || phase >= to) return phase;
        int divisions = stage[REPEAT];
        double repeated = (phase - from) * divisions / (to - from);
        int part = (int) Math.floor(repeated + 1e-12);
        double local = Math.max(0, repeated - part);
        double shape = localShape(pass, local);
        double target = from + (part + shape) * (to - from) / divisions;
        return phase + (target - phase) * stage[MIX] / 100.0;
    }

    double localShape(int pass, double local) {
        int[] stage = stages[pass];
        if (local <= 0 || local >= 1) return local;
        int type = stage[TYPE];
        int steps = stage[GRID];
        if (type == BYPASS) return local;
        if (type == CURVE) return Math.pow(local, stage[SHAPE] / 100.0);
        if (type == STEPS) return Math.floor(local * steps + 1e-12) / steps;
        if (type == EUCLID) {
            int pulses = stage[PULSES];
            double pulse = Math.floor(local * pulses + 1e-12);
            return Math.ceil(pulse * steps / pulses) / steps;
        }
        if (strokes[pass] != null) {
            double pos = local * DRAW_SEGMENTS;
            int i = (int)pos;
            int[] knots = strokes[pass];
            return (knots[i] + (knots[i + 1] - knots[i]) * (pos - i)) / DRAW_ONE;
        }
        double pos = local * (POINTS + 1);
        int segment = (int)pos;
        int left = segment == 0 ? 0 : stage[FIRST_POINT + segment - 1];
        int right = segment == POINTS ? 100 : stage[FIRST_POINT + segment];
        return (left + (right - left) * (pos - segment)) / 100.;
    }

    void setStroke(int pass, int[] knots) {
        strokes[pass] = knots.clone();
        for (int i = 0; i < POINTS; ++i)
            stages[pass][FIRST_POINT + i] = Math.round(knots[(i + 1) * DRAW_SEGMENTS / 4] / (float)DRAW_SEGMENTS);
        stages[pass][TYPE] = DRAWN;
        offsets = null;
    }

    void setDrawn(int pass, int[] points) {
        strokes[pass] = null;
        int[] stage = stages[pass];
        int last = 0;
        for (int i = 0; i < POINTS; i++) {
            last = Math.max(last, Math.min(100, points[i]));
            stage[FIRST_POINT + i] = last;
        }
        stage[TYPE] = DRAWN;
        offsets = null;
    }

    JSONObject encode() throws JSONException {
        JSONArray passes = new JSONArray();
        for (int[] stage : stages) {
            JSONArray row = new JSONArray();
            int count = stage[TYPE] == DRAWN || stage[FIRST_POINT] != 25 || stage[FIRST_POINT+1] != 50
                    || stage[FIRST_POINT+2] != 75 ? stage.length : FIRST_POINT;
            for (int field = 0; field < count; ++field) row.put(stage[field]);
            passes.put(row);
        }
        JSONObject saved = new JSONObject().put("cycle", cycle).put("passes", passes);
        JSONObject curves = new JSONObject();
        for (int i = 0; i < PASSES; ++i) {
            if (strokes[i] == null) continue;
            JSONArray knots = new JSONArray();
            for (int point : strokes[i]) knots.put(point);
            curves.put(Integer.toString(i), knots);
        }
        if (curves.length() != 0) saved.put("strokes", curves);
        return saved;
    }

    static SongWarps decode(JSONObject data) throws JSONException, IOException {
        SongWarps draft = new SongWarps();
        int cycle = data.getInt("cycle");
        boolean validCycle = false;
        for (int choice : CYCLES) validCycle |= choice == cycle;
        if (!validCycle) throw new IOException("Invalid warp cycle");
        draft.setCycle(cycle);
        JSONArray passes = data.getJSONArray("passes");
        if (passes.length() != PASSES) throw new IOException("Invalid warp passes");
        for (int i = 0; i < PASSES; ++i) {
            JSONArray row = passes.getJSONArray(i);
            if (row.length() != FIELDS.length && row.length() != FIRST_POINT) throw new IOException("Invalid warp pass");
            int[] pass = draft.stages[i];
            for (int field = 0; field < row.length(); ++field) {
                pass[field] = row.getInt(field);
                if (pass[field] < MIN[field] || pass[field] > MAX[field]) throw new IOException("Invalid warp value");
            }
            if (pass[TYPE] == DRAWN && row.length() != FIELDS.length
                    || pass[FIRST_POINT] > pass[FIRST_POINT+1] || pass[FIRST_POINT+1] > pass[FIRST_POINT+2])
                throw new IOException("Invalid drawn warp");
            if (pass[FROM] >= pass[TO] || pass[PULSES] > pass[GRID]) throw new IOException("Invalid warp range");
        }
        if (data.has("strokes")) {
            JSONObject curves = data.getJSONObject("strokes");
            for (int i = 0; i < PASSES; ++i) {
                String key = Integer.toString(i);
                if (!curves.has(key)) continue;
                JSONArray row = curves.getJSONArray(key);
                if (row.length() != DRAW_SEGMENTS + 1) throw new IOException("Invalid stroke length");
                int[] knots = new int[row.length()];
                for (int k = 0; k < knots.length; ++k) {
                    knots[k] = row.getInt(k);
                    if (knots[k] < 0 || knots[k] > DRAW_ONE || (k > 0 && knots[k] < knots[k-1]))
                        throw new IOException("Invalid stroke timing");
                }
                if (knots[0] != 0 || knots[DRAW_SEGMENTS] != DRAW_ONE) throw new IOException("Invalid stroke endpoints");
                for (int k = 0; k < POINTS; ++k)
                    if (Math.round(knots[(k + 1) * DRAW_SEGMENTS / 4] / (float)DRAW_SEGMENTS) != draft.value(i, FIRST_POINT + k))
                        throw new IOException("Invalid stroke landmark");
                draft.strokes[i] = knots;
            }
        }
        return draft;
    }
}
