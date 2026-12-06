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
    static final int BYPASS = 0, CURVE = 1, STEPS = 2, EUCLID = 3;
    static final int[] CYCLES = {1, 2, 4, 8, 16, 32, -1, -2, -3, -4};
    static final String[] TYPES = {"Off", "Curve", "Steps", "Euclid"};
    static final String[] FIELDS = {"Type", "From", "To", "Divisions", "Shape", "Grid", "Pulses", "Mix"};
    private static final int[] MIN = {0, 0, 1, 1, 33, 2, 1, 0};
    private static final int[] MAX = {3, 99, 100, 16, 300, 64, 64, 100};

    private final int[][] stages = new int[PASSES][];
    private int cycle = 4;
    private int compiledTicks;
    private int[] offsets;

    SongWarps() {
        for (int i = 0; i < PASSES; ++i)
            stages[i] = new int[]{i == 0 ? CURVE : BYPASS, 0, 100, 1, 136, 8, 5, 100};
    }

    SongWarps(SongWarps source) {
        cycle = source.cycle;
        for (int i = 0; i < PASSES; ++i) stages[i] = source.stages[i].clone();
    }

    boolean sameShape(SongWarps other) {
        return cycle == other.cycle && java.util.Arrays.deepEquals(stages, other.stages);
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

    int min(int pass, int field) { return field == TO ? value(pass, FROM) + 1 : MIN[field]; }

    int max(int pass, int field) {
        if (field == FROM) return value(pass, TO) - 1;
        if (field == PULSES) return value(pass, GRID);
        return MAX[field];
    }

    void set(int pass, int field, int value) {
        int[] stage = stages[pass];
        stage[field] = Math.max(min(pass, field), Math.min(max(pass, field), value));
        if (field == GRID) stage[PULSES] = Math.min(stage[PULSES], stage[GRID]);
        offsets = null;
    }

    static String format(int field, int value) {
        if (field == TYPE) return TYPES[value];
        if (field == SHAPE) return String.format(java.util.Locale.ROOT, "%.2f", value / 100.0);
        return value + (field == FROM || field == TO || field == MIX ? "%" : "");
    }

    // Offsets are in fixed-point musical ticks so the audio clock does no
    // curve evaluation or allocation. The straight component bounds density.
    int[] offsets(int ticks) {
        if (offsets != null && compiledTicks == ticks) return offsets;
        int[] result = new int[ticks + 1];
        boolean changed = false;
        for (int i = 1; i < ticks; ++i) {
            double phase = (double) i / ticks, mapped = phase;
            for (int[] stage : stages) mapped = transform(mapped, stage);
            result[i] = (int) Math.round((.25 * phase + .75 * mapped) * ticks * ONE);
            changed |= result[i] != i * ONE;
        }
        result[ticks] = ticks * ONE;
        compiledTicks = ticks;
        offsets = changed ? result : new int[0];
        return offsets;
    }

    private static double transform(double phase, int[] stage) {
        int type = stage[TYPE];
        double from = stage[FROM] / 100.0, to = stage[TO] / 100.0;
        if (type == BYPASS || stage[MIX] == 0 || phase <= from || phase >= to) return phase;
        int divisions = stage[REPEAT];
        double repeated = (phase - from) * divisions / (to - from);
        int part = (int) Math.floor(repeated + 1e-12);
        double local = Math.max(0, repeated - part), shape;
        int steps = stage[GRID];
        if (type == CURVE) shape = Math.pow(local, stage[SHAPE] / 100.0);
        else if (type == STEPS) shape = Math.floor(local * steps + 1e-12) / steps;
        else {
            int pulses = stage[PULSES];
            double pulse = Math.floor(local * pulses + 1e-12);
            shape = Math.ceil(pulse * steps / pulses) / steps;
        }
        double target = from + (part + shape) * (to - from) / divisions;
        return phase + (target - phase) * stage[MIX] / 100.0;
    }

    JSONObject encode() throws JSONException {
        JSONArray passes = new JSONArray();
        for (int[] stage : stages) {
            JSONArray row = new JSONArray();
            for (int value : stage) row.put(value);
            passes.put(row);
        }
        return new JSONObject().put("cycle", cycle).put("passes", passes);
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
            if (row.length() != FIELDS.length) throw new IOException("Invalid warp pass");
            int[] pass = draft.stages[i];
            for (int field = 0; field < pass.length; ++field) {
                pass[field] = row.getInt(field);
                if (pass[field] < MIN[field] || pass[field] > MAX[field]) throw new IOException("Invalid warp value");
            }
            if (pass[FROM] >= pass[TO] || pass[PULSES] > pass[GRID]) throw new IOException("Invalid warp range");
        }
        return draft;
    }
}
