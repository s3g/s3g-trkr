package com.s3g.trkr;

final class Burst {
    static final int FIRST_FX = 5, SLOTS = 8, EVENTS = 8, WORDS = 1 + 3 * EVENTS;
    static final String[] NAMES = {"DOUBLE", "FLAM", "TRIPLE", "ROLL", "B05", "B06", "B07", "B08"};
    private static final int[][] POSITIONS = {
        {0, 500}, {0, 125}, {0, 333, 667}, {0, 250, 500, 750}, {0}, {0}, {0}, {0}
    };

    static void defaults(int[] values, int base) {
        for (int slot = 0; slot < SLOTS; ++slot) {
            int first = base + slot * WORDS;
            values[first] = POSITIONS[slot].length;
            for (int i = 0; i < EVENTS; ++i) {
                int event = first + 1 + i * 3;
                values[event] = i < POSITIONS[slot].length ? POSITIONS[slot][i] : i * 1000 / EVENTS;
                values[event + 2] = i == 0 ? (slot == 1 ? 55 : 100) : 82;
            }
        }
    }

    private Burst() {}
}
