package com.s3g.trkr;

import android.content.SharedPreferences;
import android.util.Base64;
import java.nio.ByteBuffer;
import java.util.Random;

final class Pattern {
    static final int COLS = 6, ROWS = 5, CELLS = COLS * ROWS, GROUPS = 4, PLANES = 4;
    static final int PPQN = 96, POINTS = 64, GROUP_BASE = 2 + PLANES * CELLS;
    static final int GROUP_WORDS = 6, HEAD_BASE = GROUP_BASE + GROUPS * GROUP_WORDS;
    static final int HEAD_WORDS = 2 + POINTS * 2, WORDS = HEAD_BASE + PLANES * GROUPS * HEAD_WORDS;
    static final int DISPLAY_WORDS = 1 + PLANES * 3 + GROUPS;
    static final String[] PADS = {"A", "B", "X", "Y"};
    static final String[] MODELS = {"KICK", "SNARE", "HAT", "METAL", "TOM", "CLAP", "SAMPLE", "SLICE"};
    static final String[] ROLES = {"PITCH", "VELOCITY", "CHANCE", "FX"};
    static final String[] OUTPUTS = {"INT", "MIDI", "BOTH"};
    static final String[] FX = {"—", "REV", "RPT2", "RPT3", "CUT"};
    static final String[] NOTES = {"C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B"};
    static final String[] SCALES = {"MINOR", "MAJOR", "PENTA"};
    private static final int[][] SCALE = {
        {0, 2, 3, 5, 7, 10}, {0, 2, 4, 5, 7, 9}, {0, 3, 5, 7, 10}
    };
    private static final int[] MAX = {127, 127, 100, 4};
    final int[] values = new int[WORDS];
    final int[] locks = new int[PLANES];
    int bars = 1, pulses = 5, scale = 0, root = 0;
    boolean warp, noteNumbers;

    Pattern(SharedPreferences store) {
        setTempo(124);
        values[1] = 1;
        for (int g = 0; g < GROUPS; g++) {
            setGroup(g, 0, g);
            setGroup(g, 1, g < 2 ? 90 : 65);
            setGroup(g, 2, 1);
            setGroup(g, 3, 9 + g);
            setGroup(g, 5, 8);
            for (int p = 0; p < PLANES; p++) pin(p, g, g, PPQN);
        }
        fill(0, 0, false, null);
        for (int c = 0; c < CELLS; c++) {
            set(1, c, new int[]{116, 76, 88, 57, 103, 64, 96}[c % 7]);
            set(2, c, new int[]{100, 80, 100, 55, 90, 65, 75}[c % 7]);
            set(3, c, 0);
        }
        seedPath(0, 0, 24, 12, 13, 14, 15, 16, 17);
        seedPath(0, 1, 36, 3, 9, 15, 21, 27);
        seedPath(0, 2, 48, 2, 8, 14, 20, 26);
        pin(0, 3, 24, 120);
        seedPath(1, 0, 18, 0, 1, 3, 4, 2, 5, 6);
        seedPath(1, 1, 48, 5, 4, 2);
        seedPath(2, 2, 72, 3, 0, 4, 6);
        decode(store.getString("values", ""));
        for (int p = 0; p < PLANES; p++) locks[p] = store.getInt("lock" + p, 0);
        warp = store.getBoolean("warp", false);
        noteNumbers = store.getBoolean("noteNumbers", false);
        int storedBars = store.getInt("bars", 1);
        bars = storedBars == 2 || storedBars == 4 ? storedBars : 1;
        root = Math.max(0, Math.min(11, store.getInt("root", 0)));
        scale = Math.max(0, Math.min(SCALES.length - 1, store.getInt("scale", 0)));
        pulses = Math.max(0, Math.min(CELLS, store.getInt("pulses", 5)));
    }

    int tempo() { return values[0]; }
    void setTempo(int bpm) { values[0] = Math.max(40, Math.min(240, bpm)); }
    boolean bounce(int p) { return (values[1] & (1 << p)) != 0; }
    void toggleBounce(int p) { values[1] ^= 1 << p; }
    int value(int p, int c) { return values[2 + p * CELLS + c]; }
    void set(int p, int c, int value) { values[2 + p * CELLS + c] = Math.max(0, Math.min(MAX[p], value)); }
    int group(int g, int field) { return values[GROUP_BASE + g * GROUP_WORDS + field]; }
    void setGroup(int g, int field, int value) { values[GROUP_BASE + g * GROUP_WORDS + field] = value; }
    int head(int p, int g) { return HEAD_BASE + (p * GROUPS + g) * HEAD_WORDS; }
    int length(int p, int g) { return values[head(p, g)]; }
    int rate(int p, int g) { return values[head(p, g) + 1]; }
    void cycleRate(int p, int g) { values[head(p, g) + 1] = (rate(p, g) + 1) % 3; }
    int pathCell(int p, int g, int i) { return values[head(p, g) + 2 + i * 2]; }
    boolean locked(int p, int c) { return (locks[p] & (1 << c)) != 0; }
    void toggleLock(int p, int c) { locks[p] ^= 1 << c; }

    private void seedPath(int p, int g, int duration, int... cells) {
        int h = head(p, g);
        values[h] = cells.length;
        values[h + 1] = 1;
        for (int i = 0; i < cells.length; i++) {
            values[h + 2 + i * 2] = cells[i];
            values[h + 3 + i * 2] = duration;
        }
    }

    void pin(int p, int g, int c, int period) {
        int h = head(p, g);
        values[h] = 1;
        values[h + 2] = c;
        values[h + 3] = period;
    }

    void record(int p, int g, int[] path, long[] time, int count, long release) {
        if (count <= 1) {
            if (count == 1) pin(p, g, path[0], PPQN);
            return;
        }
        int h = head(p, g);
        values[h] = count;
        int duration = bars * 4 * PPQN;
        long elapsed = Math.max(1L, release - time[0]);
        int preceding = 0;
        for (int i = 0; i < count; ++i) {
            int end = duration;
            if (i + 1 < count) {
                int requested = warp ? (int) Math.round((double) (time[i + 1] - time[0]) / elapsed * duration)
                    : (i + 1) * duration / count;
                end = Math.max(preceding + 1, Math.min(duration - count + i + 1, requested));
            }
            values[h + 2 + i * 2] = path[i];
            values[h + 3 + i * 2] = end - preceding;
            preceding = end;
        }
    }

    void fill(int p, int group, boolean euclid, Random random) {
        int[] order = new int[CELLS];
        int count = 0, seen = 0;
        if (euclid && length(p, group) > 1) {
            for (int i = 0; i < length(p, group); ++i) {
                int c = pathCell(p, group, i);
                if ((seen & (1 << c)) == 0) order[count++] = c;
                seen |= 1 << c;
            }
        } else {
            for (int i = 0; i < CELLS; ++i) order[count++] = i;
        }
        int n = Math.min(pulses, count);
        for (int i = 0; i < count; i++) {
            int c = order[i];
            if (locked(p, c)) continue;
            int degree = random == null ? i : random.nextInt(18);
            boolean accent = euclid ? (i * n) % count < n : degree % 3 == 0;
            switch (p) {
                case 0:
                    int[] notes = SCALE[scale];
                    set(p, c, 36 + root + notes[(degree % notes.length)]
                        + 12 * ((degree / notes.length) % 3) + (euclid && accent ? 12 : 0));
                    break;
                case 1: set(p, c, accent ? 116 : 66); break;
                case 2: set(p, c, accent ? 100 : euclid ? 0 : 60); break;
                default: set(p, c, accent ? 2 : random != null && degree % 5 == 0 ? 1 : 0);
            }
        }
    }

    String label(int p, int c, int g) {
        int v = value(p, c);
        switch (p) {
            case 0:
                if (group(g, 4) == 1) {
                    double ratio = Math.pow(2, (v - 48) / 12.0);
                    return String.format(java.util.Locale.ROOT, ratio < 10 ? "%.2f×" : "%.0f×", ratio);
                }
                return noteNumbers ? Integer.toString(v) : NOTES[v % 12] + (v / 12 - 1);
            case 1: return Integer.toString(v);
            case 2: return v + "%";
            default: return FX[v];
        }
    }

    void save(SharedPreferences store) {
        ByteBuffer raw = ByteBuffer.allocate(WORDS * 4);
        for (int value : values) raw.putInt(value);
        SharedPreferences.Editor e = store.edit().putString("values", Base64.encodeToString(raw.array(), Base64.NO_WRAP))
            .putInt("bars", bars).putInt("pulses", pulses).putInt("root", root).putInt("scale", scale)
            .putBoolean("warp", warp).putBoolean("noteNumbers", noteNumbers);
        for (int p = 0; p < PLANES; p++) e.putInt("lock" + p, locks[p]);
        e.apply();
    }

    private void decode(String encoded) {
        if (encoded.isEmpty()) return;
        try {
            ByteBuffer raw = ByteBuffer.wrap(Base64.decode(encoded, Base64.DEFAULT));
            if (raw.remaining() != WORDS * 4) return;
            int[] saved = new int[WORDS];
            for (int i = 0; i < WORDS; i++) saved[i] = raw.getInt();
            if (!valid(saved)) return;
            System.arraycopy(saved, 0, values, 0, WORDS);
        } catch (IllegalArgumentException ignored) {}
    }

    private boolean valid(int[] saved) {
        if (!in(saved[0], 40, 240) || !in(saved[1], 0, 15)) return false;
        for (int p = 0; p < PLANES; ++p) {
            for (int c = 0; c < CELLS; ++c)
                if (!in(saved[2 + p * CELLS + c], 0, MAX[p])) return false;
            for (int g = 0; g < GROUPS; ++g) {
                int h = head(p, g);
                if (!in(saved[h], 1, POINTS) || !in(saved[h + 1], 0, 2)) return false;
                for (int i = 0; i < saved[h]; i++)
                    if (!in(saved[h + 2 + i * 2], 0, CELLS - 1)
                        || !in(saved[h + 3 + i * 2], 1, PPQN * 16)) return false;
            }
        }
        for (int g = 0; g < GROUPS; ++g) {
            int base = GROUP_BASE + g * GROUP_WORDS;
            if (!in(saved[base], 0, 7) || !in(saved[base + 1], 0, 100)
                || !in(saved[base + 2], 1, 3) || !in(saved[base + 3], 0, 15)
                || !in(saved[base + 4], 0, 1) || !in(saved[base + 5], 2, 16)) return false;
        }
        return true;
    }

    private static boolean in(int value, int min, int max) { return value >= min && value <= max; }
}
