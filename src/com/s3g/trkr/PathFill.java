package com.s3g.trkr;

import java.util.Random;

/** Generates table values along a recorded path. The caller owns the undo transaction. */
final class PathFill {
    static final int OFF = -1, FIRST = 0, SECOND = 1, THIRD = 2;
    static final String[] RHYTHM = {"EUCLID", "CLUSTER", "OFFBEATS"};
    static final String[] PITCH = {"CONTOUR", "HEIGHT", "WALK"};
    static final String[] SLICE = {"WALK", "ALTERNATE", "SHUFFLE"};
    static final String[] VALUE = {"ACCENT", "RAMP", "TRIANGLE"};
    static final String[] FX = {"REPEATS", "REVERSE", "BURST"};
    static final String[] MICROTIME = {"SWING", "PUSH / PULL", "SCATTER"};
    int style = OFF, amount = 50, variation, blanks;
    int timingStyle = OFF, timingAmount = 10, timingVariation;

    boolean applyMicrotime(Pattern pattern, int lane) {
        if (timingStyle == OFF) return false;
        int[] path = cells(pattern, timingSheet(pattern, lane), lane);
        if (path.length == 0) return false;
        Random random = new Random(313L * timingVariation + 17L * lane);
        int amount = Math.max(0, Pattern.clampMicrotime(timingAmount));
        boolean varied = (timingVariation & 1) != 0;
        boolean changed = false;
        for (int i = 0; i < path.length; ++i) {
            int cell = path[i];
            if (pattern.locked(0, cell)) continue;
            int offset;
            switch (timingStyle) {
                case FIRST: offset = ((i + timingVariation) & 1) != 0 ? amount : 0; break;
                case SECOND:
                    offset = path.length == 1 ? 0 : Math.round(amount * (2f * i / (path.length - 1) - 1f));
                    if (varied) offset = -offset;
                    break;
                default: offset = random.nextInt(2 * amount + 1) - amount; break;
            }
            if (pattern.setCellMicrotime(cell, offset)) changed = true;
        }
        return changed;
    }

    static int timingSheet(Pattern pattern, int lane) {
        return pattern.length(Pattern.MICROTIME, lane) > 0 ? Pattern.MICROTIME : 0;
    }

    String[] styles(Pattern p, int plane, int lane, boolean midi) {
        if (plane == 3) return FX;
        if (plane != 0 || midi || p.group(lane, 4) == 1) return VALUE;
        if (p.slices(lane)) return SLICE;
        return p.group(lane, 4) == 2 ? RHYTHM : PITCH;
    }

    String amountLabel(String[] kind) {
        if (kind == RHYTHM) return "HITS";
        if (kind == PITCH || kind == SLICE) return "RANGE";
        return kind == VALUE && style != FIRST ? "DEPTH" : "DENSITY";
    }

    static int[] cells(Pattern p, int plane, int lane) {
        boolean[] seen = new boolean[Pattern.CELLS];
        int[] result = new int[Pattern.CELLS];
        int[] visits = new int[Pattern.POINTS];
        int size = p.activeVisits(plane, lane, visits), count = 0;
        for (int i = 0; i < size; ++i) {
            int cell = p.clipCell(p.pathCell(plane, lane, visits[i]));
            if (seen[cell]) continue;
            seen[cell] = true;
            result[count++] = cell;
        }
        return java.util.Arrays.copyOf(result, count);
    }

    boolean apply(Pattern p, int plane, int lane, boolean midi, int slices) {
        if (style == OFF) return false;
        String[] kind = styles(p, plane, lane, midi);
        int[] path = cells(p, plane, lane);
        int n = path.length;
        if (n == 0) return false;
        boolean shared = kind != SLICE;
        boolean[] protectedCells = new boolean[Pattern.CELLS];
        if (shared) for (int other = 0; other < Pattern.GROUPS; ++other) {
            if (other == lane) continue;
            for (int cell : cells(p, plane, other)) protectedCells[cell] = true;
        }
        Random random = new Random(313L * variation + 17L * lane + 73L * plane);
        int hits = (n * amount + 50) / 100;
        int span = Math.max(1, Math.round(amount * 14 / 100f));
        int root = 48 + p.root;
        int eligible = 0, index = 0;
        for (int cell : path) if (!protectedCells[cell] && !p.locked(plane, cell)) ++eligible;
        int rests = Math.min(blanks, eligible);
        boolean changed = false;
        for (int at = 0; at < n; ++at) {
            int cell = path[at];
            if (protectedCells[cell] || p.locked(plane, cell)) continue;
            int position = Math.floorMod(index++ - variation, eligible);
            boolean rest = (position + 1) * rests / eligible != position * rests / eligible;
            if (plane == 0) {
                boolean blank = kind != RHYTHM && rest;
                if (p.blank(lane, cell) != blank) { p.setBlank(lane, cell, blank); changed = true; }
                if (blank) continue;
            }
            int phase = Math.floorMod(at - variation, n);
            boolean pulse = (phase * hits) % n < hits;
            if (kind == RHYTHM) {
                int offbeatRank = phase % 2 == 1 ? phase / 2 : n / 2 + phase / 2;
                boolean hit = style == SECOND ? phase < hits : style == THIRD ? offbeatRank < hits : pulse;
                if (hit != p.gate(cell)) { p.setGate(cell, hit); changed = true; }
                continue;
            }
            if (kind == SLICE) {
                int range = Math.max(1, (slices * amount + 50) / 100);
                int start = variation % (slices - range + 1);
                int next = start + (style == SECOND ? (phase / 2 + (phase % 2) * (range / 2)) % range
                    : style == THIRD ? random.nextInt(range) : phase % range);
                if (next != p.slice(lane, cell)) { p.setSlice(lane, cell, next); changed = true; }
                continue;
            }
            int next;
            if (kind == PITCH) {
                int degree = style == SECOND ? (p.gridSize() - 1 - cell / Pattern.COLS) * span / Math.max(1, p.gridSize() - 1)
                    : style == THIRD ? random.nextInt(span + 1) : 2 * Math.min(phase, n - 1 - phase) * span / Math.max(1, n - 1);
                next = p.stepPitch(root, degree + variation % 5);
            } else if (kind == FX) {
                next = pulse ? style == FIRST ? 2 : style == SECOND ? 1 : Burst.FIRST_FX + variation % Burst.SLOTS : 0;
            } else {
                int max = plane == 2 ? 100 : 127;
                int floor = max * (100 - amount) / 100, depth = max - floor;
                next = style == FIRST ? (pulse ? max : max / 2)
                    : style == SECOND ? floor + depth * phase / Math.max(1, n - 1)
                    : floor + 2 * depth * Math.min(phase, n - 1 - phase) / Math.max(1, n - 1);
            }
            if (kind == VALUE && rest) next = 0;
            if (next != p.value(plane, cell)) { p.set(plane, cell, next); changed = true; }
        }
        return changed;
    }

    boolean rotateHits(Pattern p, int lane) {
        int[] path = cells(p, 0, lane);
        if (path.length < 2) return false;
        boolean[] held = new boolean[Pattern.CELLS];
        for (int other = 0; other < Pattern.GROUPS; ++other)
            if (other != lane) for (int cell : cells(p, 0, other)) held[cell] = true;
        int count = 0;
        for (int cell : path) if (!held[cell] && !p.locked(0, cell)) path[count++] = cell;
        if (count < 2) return false;
        boolean lastGate = p.gate(path[count - 1]), lastBlank = p.blank(lane, path[count - 1]);
        boolean changed = false;
        for (int i = count - 1; i >= 0; --i) {
            int cell = path[i];
            boolean gate = i == 0 ? lastGate : p.gate(path[i - 1]);
            boolean blank = i == 0 ? lastBlank : p.blank(lane, path[i - 1]);
            changed |= gate != p.gate(cell) || blank != p.blank(lane, cell);
            p.setGate(cell, gate);
            p.setBlank(lane, cell, blank);
        }
        return changed;
    }
}
