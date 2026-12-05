package com.s3g.trkr;

import android.content.SharedPreferences;

final class Pattern {
    static final int LANES = 4;
    static final int ROWS = 16;
    static final int WORDS = 16;
    static final String[] PADS = {"A", "B", "X", "Y"};
    static final String[] MODELS = {"KICK", "SNARE", "HAT", "METAL", "TOM", "CLAP"};
    static final String[] COLUMNS = {"HIT", "LEVEL", "ROUTE"};
    final int[] values = new int[LANES * WORDS];

    Pattern(SharedPreferences store) {
        int[] hits = {0x1111, 0x0101, 0x002a, 0x0401};
        int[][] lengths = {{16, 7, 5}, {12, 9, 7}, {7, 5, 11}, {13, 8, 9}};
        for (int lane = 0; lane < LANES; ++lane) {
            for (int column = 0; column < 3; ++column)
                set(lane, column, lengths[lane][column]);
            set(lane, 3, hits[lane]);
            set(lane, 4, 0x0011);
            set(lane, 5, 0xffff);
            set(lane, 6, lane);
            set(lane, 7, lane < 2 ? 90 : 65);
            for (int target = 0; target < LANES; ++target) set(lane, span(target), 1);
        }
        set(0, chance(2), 75);
        set(1, chance(3), 50);
        set(1, span(3), 3);
        set(2, chance(3), 25);
        set(2, span(3), 2);
        set(3, chance(2), 30);
        for (int lane = 0; lane < LANES; ++lane) {
            for (int i = 0; i < WORDS; ++i) {
                int value = store.getInt("lane." + lane + "." + i, get(lane, i));
                set(lane, i, Math.max(minimum(i), Math.min(maximum(i), value)));
            }
        }
    }

    private static int minimum(int field) { return field < 3 || (field >= 9 && field % 2 != 0) ? 1 : 0; }
    private static int maximum(int field) {
        if (field < 3 || (field >= 9 && field % 2 != 0)) return ROWS;
        if (field < 6) return 0xffff;
        return field == 6 ? MODELS.length - 1 : 100;
    }

    static int chance(int target) { return 8 + 2 * target; }
    static int span(int target) { return chance(target) + 1; }
    int get(int lane, int field) { return values[lane * WORDS + field]; }
    private void set(int lane, int field, int value) { values[lane * WORDS + field] = value; }
    void adjust(int lane, int field, int amount) {
        set(lane, field, Math.max(minimum(field), Math.min(maximum(field), get(lane, field) + amount)));
    }
    void toggle(int lane, int column, int row) {
        if (row < get(lane, column)) set(lane, 3 + column, get(lane, 3 + column) ^ (1 << row));
    }
    boolean active(int lane, int column, int row) { return (get(lane, column + 3) & (1 << row)) != 0; }
    void setModel(int lane, int model) { set(lane, 6, model); }
    void save(SharedPreferences store) {
        SharedPreferences.Editor editor = store.edit();
        for (int lane = 0; lane < LANES; ++lane)
            for (int i = 0; i < WORDS; ++i)
                editor.putInt("lane." + lane + "." + i, get(lane, i));
        editor.apply();
    }
}
