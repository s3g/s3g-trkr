package com.s3g.trkr;

import java.util.Arrays;
import java.util.HashMap;

public final class SongWarpsTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        SongWarps shape = new SongWarps();
        Pattern pattern = new Pattern(GridMigrationTest.store(new HashMap<>()));
        shape.setCycle(1);
        shape.set(0, SongWarps.SHAPE, 200);
        int[] curve = shape.offsets(shape.cycleTicks(pattern));
        check(curve[48] == 30 * SongWarps.ONE, "exponential curve brings the midpoint ahead");
        check(curve[96] == 96 * SongWarps.ONE, "song BPM determines the full cycle duration");

        SongWarps saved = new SongWarps(shape);
        shape.set(0, SongWarps.TYPE, SongWarps.BYPASS);
        check(shape.offsets(shape.cycleTicks(pattern)).length == 0 && Arrays.equals(saved.offsets(saved.cycleTicks(pattern)), curve),
            "bypass is exact and editing the draft does not change a saved warp");
        for (int i = 0; i < SongWarps.PASSES; ++i) {
            shape.set(i, SongWarps.TYPE, i % 2 == 0 ? SongWarps.STEPS : SongWarps.EUCLID);
            shape.set(i, SongWarps.FROM, 13 + i * 12);
            shape.set(i, SongWarps.TO, 94 - i * 9);
            shape.set(i, SongWarps.GRID, 64);
            shape.set(i, SongWarps.PULSES, 19);
            shape.set(i, SongWarps.REPEAT, 16);
        }
        shape.setCycle(32);
        int[] stack = shape.offsets(shape.cycleTicks(pattern));
        check(stack.length == 32 * 96 + 1 && stack[0] == 0 && stack[stack.length - 1] == 32 * 96 * SongWarps.ONE,
            "a serial stack stays within the selected cycle");
        for (int i = 1; i < stack.length; ++i)
            check(stack[i] - stack[i - 1] >= SongWarps.ONE / 4 - 1, "stages preserve all tick ordering and the minimum duration");
        saved.setCycle(-2);
        pattern.pin(0, 1, 5, 77);
        int before = saved.cycleTicks(pattern);
        int[] headB = saved.offsets(before);
        pattern.setRate(0, 1, 2);
        int after = saved.cycleTicks(pattern);
        check(before != after && before != 96 && headB.length == before + 1
            && saved.offsets(after).length == after + 1 && saved.offsets(before).length == before + 1,
            "head references follow the rhythm duration and rate, including non-beat-aligned cycles");
        int[] cells = new int[Pattern.POINTS];
        long[] visits = new long[Pattern.POINTS];
        for (int i = 0; i < cells.length; ++i) { cells[i] = i; visits[i] = i; }
        pattern.setGridSize(16);
        pattern.record(0, 1, cells, visits, cells.length, visits.length);
        pattern.setRate(0, 1, 3);
        int ticks = saved.cycleTicks(pattern);
        int[] longest = saved.offsets(ticks);
        check(ticks == Pattern.MAX_LOOP_STEPS * Pattern.PPQN / 4
            && longest[ticks] == ticks * SongWarps.ONE && longest[ticks] > 0,
            "the slowest 256-visit head warp stays within the fixed-point range");
        System.out.println("TRKR warp shape, identity, snapshot and serial timing checks passed");
    }
}
