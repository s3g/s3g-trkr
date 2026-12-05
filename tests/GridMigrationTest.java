package com.s3g.trkr;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

public final class GridMigrationTest {
    private static SharedPreferences store(Map<String, Object> data) {
        SharedPreferences.Editor editor = (SharedPreferences.Editor) Proxy.newProxyInstance(
            GridMigrationTest.class.getClassLoader(), new Class<?>[]{SharedPreferences.Editor.class},
            (self, method, args) -> {
                if (method.getName().equals("apply")) return null;
                if (method.getName().startsWith("put")) {
                    data.put((String) args[0], args[1]);
                    return self;
                }
                throw new AssertionError(method.getName());
            });
        return (SharedPreferences) Proxy.newProxyInstance(
            GridMigrationTest.class.getClassLoader(), new Class<?>[]{SharedPreferences.class},
            (self, method, args) -> {
                if (method.getName().equals("edit")) return editor;
                if (method.getName().equals("contains")) return data.containsKey(args[0]);
                if (method.getName().startsWith("get")) return data.getOrDefault(args[0], args[1]);
                throw new AssertionError(method.getName());
            });
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }

    public static void main(String[] args) {
        int legacyGroupBase = 122, legacyHeadBase = 146, legacyHeadWords = 130;
        int[] legacy = new int[legacyHeadBase + 16 * legacyHeadWords];
        legacy[0] = 136;
        legacy[1] = 3;
        legacy[2 + 29] = 71;
        for (int group = 0; group < 4; ++group) {
            int index = legacyGroupBase + 6 * group;
            legacy[index + 1] = 100;
            legacy[index + 2] = 3;
            legacy[index + 3] = 9;
            legacy[index + 5] = 8;
        }
        for (int h = 0; h < 16; ++h) {
            int index = legacyHeadBase + h * legacyHeadWords;
            legacy[index] = 2;
            legacy[index + 1] = 2;
            legacy[index + 2] = 29;
            legacy[index + 3] = 12;
            legacy[index + 4] = 6;
            legacy[index + 5] = 34;
        }
        ByteBuffer bytes = ByteBuffer.allocate(legacy.length * 4);
        for (int value : legacy) bytes.putInt(value);
        String old = Base64.getEncoder().encodeToString(bytes.array());
        Map<String, Object> data = new HashMap<>();
        data.put("values", old);
        data.put("lock0", 1 << 29);
        SharedPreferences store = store(data);
        Pattern migrated = new Pattern(store);
        check(migrated.tempo() == 136 && migrated.group(3, 2) == 3, "migrate tempo and MIDI routing");
        check(migrated.value(0, 69) == 71 && migrated.locked(0, 69), "migrate F5 value and lock");
        check(migrated.pathCell(3, 3, 0) == 69 && migrated.pathCell(3, 3, 1) == 16
            && migrated.values[migrated.head(3, 3) + 5] == 34, "migrate positions, timing and order");
        check(migrated.rate(3, 3) == 2, "migrate individual head rate");
        migrated.set(0, 255, 127);
        migrated.toggleLock(0, 255);
        migrated.fill(0, 0, false, new java.util.Random(18));
        check(migrated.locked(0, 255) && migrated.value(0, 255) == 127, "furthest lock survives fill");
        int[] path = new int[256];
        long[] time = new long[path.length];
        for (int i = 0; i < path.length; ++i) { path[i] = i; time[i] = i * 9L; }
        migrated.record(0, 1, path, time, path.length, 256 * 9L);
        migrated.save(store);
        Pattern reopened = new Pattern(store);
        check(reopened.length(0, 1) == 256 && reopened.pathCell(0, 1, 255) == 255,
            "whole-table path survives reload");
        check(reopened.locked(0, 255) && reopened.value(0, 255) == 127, "bottom-right value and lock survive reload");
        check(data.get("values").equals(old), "original settings stay available");
        check(reopened.gate(255), "legacy cells remain playable");

        Map<String, Object> recent = new HashMap<>();
        ByteBuffer prior = ByteBuffer.allocate(Pattern.GATE_BASE * 4);
        for (int i = 0; i < Pattern.GATE_BASE; ++i) prior.putInt(reopened.values[i]);
        recent.put("values.16", Base64.getEncoder().encodeToString(prior.array()));
        Pattern rhythm = new Pattern(store(recent));
        check(rhythm.value(0, 255) == 127 && rhythm.gate(255) && rhythm.length(0, 1) == 256,
            "0.2.1 cells, paths and pitch recall under the gate mask");
        rhythm.pathScope = true;
        int[] loop = {5, 63, 67, 92, 105, 112, 204, 255, 5};
        rhythm.record(0, 0, loop, time, loop.length, 800);
        rhythm.rhythmPulses = 3;
        rhythm.euclideanRhythm(0);
        check(rhythm.rhythmSize(0) == 8 && rhythm.rhythmHits(0) == 3,
            "Euclidean rhythm targets unique visits");
        for (int i = 0; i < 8; ++i)
            check(rhythm.gate(loop[i]) == (i == 0 || i == 3 || i == 6), "3 hits across 8 cells");
        check(rhythm.gate(0) && rhythm.value(0, 255) == 127, "path fill preserves outside cells and pitch");
        rhythm.setGroup(0, 4, 2);
        check(rhythm.label(0, 5, 0).equals("X") && rhythm.label(0, 63, 0).equals("---"),
            "drum notation distinguishes hits from rests");
        rhythm.setGroup(0, 4, 0);
        check(rhythm.label(0, 63, 0).equals("---") && !rhythm.valueLabel(0, 63, 0).equals("---"),
            "pitch stays editable behind a rest");
        rhythm.toggleLock(0, 5);
        rhythm.toggleLock(0, 63);
        rhythm.pathScope = false;
        rhythm.density = 25;
        int plain = 0, biased = 0;
        for (int round = 0; round < 40; ++round) {
            rhythm.bias = 0;
            rhythm.randomizeRhythm(0, new java.util.Random(round));
            for (int c = 0; c < 256; c += 4) if (rhythm.gate(c)) ++plain;
            rhythm.bias = 100;
            rhythm.randomizeRhythm(0, new java.util.Random(round));
            for (int c = 0; c < 256; c += 4) if (rhythm.gate(c)) ++biased;
            check(rhythm.rhythmHits(0) == 64, "weighted fill keeps count");
            check(rhythm.gate(5) && !rhythm.gate(63), "weighted fill preserves locked hit and rest");
        }
        check(biased > plain * 2, "bias favors the fourth-cell anchors");
        rhythm.save(store(recent));
        Pattern recalled = new Pattern(store(recent));
        check(recalled.gate(5) && !recalled.gate(63) && recalled.density == 25 && recalled.bias == 100,
            "hit mask and fill controls persist");
        System.out.println("TRKR grid migration, recall and rhythm fill checks passed");
    }
}
