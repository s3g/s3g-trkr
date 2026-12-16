package com.s3g.trkr;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

public final class GridMigrationTest {
    static SharedPreferences store(Map<String, Object> data) {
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

    private static void pathNavigation() {
        Pattern pattern = new Pattern();
        pattern.setGridSize(8);
        int[] notes = {34, 4, 34, 9, 2};
        long[] times = {0, 100, 200, 300, 400};
        pattern.record(0, 0, notes, times, notes.length, 500);
        pattern.setGate(34, true);
        pattern.setGate(4, false);
        pattern.setGate(2, true);
        int[] visits = new int[Pattern.POINTS];
        check(pattern.stepPathVisit(0, 0, 0, 34, 1, false, visits) == 1, "visit stepping includes rests");
        check(pattern.stepPathVisit(0, 0, 2, 34, 1, false, visits) == 4, "out-of-grid visits are skipped");
        check(pattern.stepPathVisit(0, 0, 0, 34, -1, false, visits) == 4, "visit stepping wraps backwards");
        check(pattern.stepPathVisit(0, 0, 4, 2, 1, false, visits) == 0, "visit stepping wraps forwards");
        check(pattern.stepPathVisit(0, 0, -1, 34, 1, false, visits) == 1, "the grid cursor anchors a first step");
        check(pattern.stepPathVisit(0, 0, -1, 8, 1, false, visits) == 0, "off-path selections enter at the start");
        check(pattern.stepPathVisit(0, 0, 0, 34, 1, true, visits) == 2, "hit stepping keeps repeated visits");
        check(pattern.stepPathVisit(0, 0, 2, 34, 1, true, visits) == 4, "hit stepping resumes from the exact visit");
        check(pattern.stepPathVisit(0, 0, 2, 34, -1, true, visits) == 0, "backwards hit stepping skips a rest");

        pattern.record(1, 0, new int[]{34, 4}, times, 2, 200);
        check(pattern.stepPathVisit(1, 0, 0, 34, 1, true, visits) == 1, "velocity visits are independent of rhythm gates");
        pattern.setGate(34, false);
        pattern.setGate(2, false);
        check(pattern.stepPathVisit(0, 0, 0, 34, 1, true, visits) == -1, "a path with no hits has no hit destination");
        pattern.values[pattern.head(1, 0)] = 0;
        check(pattern.stepPathVisit(1, 0, -1, 34, 1, false, visits) == -1, "an empty path has no destination");
        pattern.record(0, 0, new int[]{9, 13}, times, 2, 200);
        pattern.setGate(7, true);
        check(pattern.stepPathVisit(0, 0, -1, 34, 1, true, visits) == 0, "a clipped path uses the pinned cell's gate");
    }

    private static void pitchScaleAndFill() {
        Pattern pattern = new Pattern();
        check(pattern.stepPitch(67, 1) == 68, "C minor includes Ab");
        pattern.scale = 1;
        check(pattern.stepPitch(69, 1) == 71 && pattern.stepPitch(71, 1) == 72,
            "C major steps through B to C");
        check(pattern.stepPitch(61, 1) == 62 && pattern.stepPitch(61, -1) == 60
            && pattern.stepPitch(61, 5) == 69, "off-scale notes enter in the editing direction");
        pattern.scale = 3;
        check(pattern.stepPitch(0, -1) == 0 && pattern.stepPitch(126, 5) == 127
            && pattern.stepPitch(67, 1) == 68, "chromatic keeps semitone editing and MIDI limits");

        pattern.scale = 5;
        pattern.root = 2;
        check(pattern.stepPitch(70, 1) == 71 && pattern.stepPitch(70, -1) == 69,
            "D Dorian includes B natural");
        Pattern recalled = Pattern.fromSnapshot(new Pattern(), pattern.snapshot());
        check(recalled.scale == 5 && recalled.root == 2, "new scale and root survive recall");

        int[] path = {6, 4, 6, 2, 1};
        pattern.record(0, 0, path, new long[]{0, 100, 200, 300, 400}, path.length, 500);
        pattern.pathScope = true;
        pattern.setGate(6, false);
        pattern.set(0, 4, 97);
        pattern.toggleLock(0, 4);
        int other = pattern.value(0, 3);
        pattern.fillPitches(0, 4, 1, Pattern.PitchOrder.ASCENDING, new Random(3));
        check(pattern.value(0, 6) == 62 && pattern.value(0, 2) == 64 && pattern.value(0, 1) == 65,
            "ascending fill follows unique editable path visits");
        check(!pattern.gate(6) && pattern.value(0, 4) == 97 && pattern.value(0, 3) == other,
            "pitch fill preserves rests, locks and other cells");
        pattern.fillPitches(0, 4, 2, Pattern.PitchOrder.DESCENDING, new Random(3));
        check(pattern.value(0, 6) == 84 && pattern.value(0, 2) == 83, "descending fill starts at the top of the span");
        pattern.pathScope = false;
        pattern.toggleLock(0, 4);
        pattern.fillPitches(0, 4, 1, Pattern.PitchOrder.SHUFFLE, new Random(3));
        int found = 0;
        for (int cell = 0; cell < 7; ++cell) found |= 1 << (pattern.value(0, cell) - 62);
        int dorian = 0;
        for (int interval : new int[]{0, 2, 3, 5, 7, 9, 10}) dorian |= 1 << interval;
        check(found == dorian, "shuffle covers each pitch in the octave before repeating");
    }

    private static void collisionRecall() {
        Pattern pattern = new Pattern();
        check(pattern.collisionWeight(0, 1) == 0, "Collision starts disabled");
        pattern.setCollisionWeight(0, 1, 88);
        pattern.setCollisionWeight(0, 2, 11);
        pattern.setCollisionEngine(0, 3, VoicePatch.TABLE);
        pattern.setCollisionVoice(0, VoicePatch.SHAPE, 91);
        Pattern saved = Pattern.fromSnapshot(new Pattern(), pattern.snapshot());
        check(saved.collisionWeight(0, 1) == 88 && saved.collisionWeight(0, 2) == 11 && saved.collisionSynth(0) == VoicePatch.TABLE
            && saved.collisionVoice(0, VoicePatch.SHAPE) == 91, "Collision weight and patch survive a pattern save");
        Pattern kit = Pattern.fromKit(new Pattern(), pattern.kitSnapshot());
        check(kit.collisionWeight(0, 1) == 88 && kit.collisionWeight(0, 2) == 11 && kit.collisionVoice(0, VoicePatch.SHAPE) == 91,
            "Collision patches travel in kits");
        byte[] data = Base64.getDecoder().decode(pattern.snapshot());
        int start = Pattern.COLLISION_BASE * Integer.BYTES;
        int next = Pattern.WORDS * Integer.BYTES;
        byte[] old = new byte[start + data.length - next];
        System.arraycopy(data, 0, old, 0, start);
        System.arraycopy(data, next, old, start, data.length - next);
        Pattern restored = Pattern.fromSnapshot(pattern, Base64.getEncoder().encodeToString(old));
        check(restored.collisionWeight(0, 1) == 0, "Older patterns load silently even into an active Collision bank");
        int legacyBytes = Pattern.COLLISION_PAIR_BASE * Integer.BYTES;
        byte[] oldScalar = new byte[legacyBytes + data.length - next];
        System.arraycopy(data, 0, oldScalar, 0, legacyBytes);
        System.arraycopy(data, next, oldScalar, legacyBytes, data.length - next);
        ByteBuffer.wrap(oldScalar).putInt(start, 73);
        Pattern legacy = Pattern.fromSnapshot(pattern, Base64.getEncoder().encodeToString(oldScalar));
        check(legacy.collisionWeight(0, 0) == 0 && legacy.collisionWeight(0, 1) == 73
            && legacy.collisionWeight(0, 2) == 73 && legacy.collisionWeight(0, 3) == 73,
            "The previous Collision weight applies to all three opponents on migration");
        Map<String, Object> preferences = new HashMap<>();
        preferences.put("values.16.glitch", Base64.getEncoder().encodeToString(java.util.Arrays.copyOf(data, start)));
        check(new Pattern(store(preferences)).collisionWeight(0, 1) == 0, "Older workspace saves load with zero weights");
        pattern.save(store(preferences));
        check(new Pattern(store(preferences)).collisionVoice(0, VoicePatch.SHAPE) == 91, "Workspace retains collision tone");
    }

    private static void fullFmRecall() {
        Pattern pattern = new Pattern();
        int head = 2, model = pattern.group(head, 0), cell = 101;
        pattern.setSynth(head, VoicePatch.FULL_FM);
        pattern.setVoice(head, model, FullFmPatch.RATIO1, 14142);
        pattern.setVoiceLock(head, cell, FullFmPatch.RATIO1, 29713);
        pattern.setCollisionEngine(head, 3, VoicePatch.FULL_FM);
        pattern.setCollisionVoice(head, FullFmPatch.RATIO1, 4125);
        Pattern restored = Pattern.fromSnapshot(new Pattern(), pattern.snapshot());
        Pattern kit = Pattern.fromKit(new Pattern(), pattern.kitSnapshot());
        check(restored.synth(head) == VoicePatch.FULL_FM && restored.voice(head, model, FullFmPatch.RATIO1) == 14142
            && restored.voiceLock(head, cell, FullFmPatch.RATIO1) == 29713, "Full FM parameters and locks survive pattern recall");
        check(kit.synth(head) == VoicePatch.FULL_FM && kit.voice(head, model, FullFmPatch.RATIO1) == 14142
            && kit.collisionSynth(head) == VoicePatch.FULL_FM && kit.collisionVoice(head, FullFmPatch.RATIO1) == 4125,
            "a kit carries independent normal and Collision Full FM patches");
        Map<String, Object> prefs = new HashMap<>();
        pattern.save(store(prefs));
        check(new Pattern(store(prefs)).voiceLock(head, cell, FullFmPatch.RATIO1) == 29713, "workspace preserves Full FM locks");

        Pattern legacy = new Pattern();
        legacy.setCollisionWeight(head, 1, 75);
        legacy.values[Pattern.LOCK_COUNT] = 1;
        legacy.values[Pattern.LOCK_BASE] = (head * Pattern.CELLS + cell) * FullFmPatch.FIRST + VoicePatch.GLITCH_MODE;
        legacy.values[Pattern.LOCK_BASE + 1] = 2;
        byte[] snapshot = Base64.getDecoder().decode(legacy.snapshot());
        int oldWords = Pattern.FULL_FM_BASE * Integer.BYTES, newWords = Pattern.WORDS * Integer.BYTES;
        byte[] oldSnapshot = java.util.Arrays.copyOf(snapshot, oldWords + snapshot.length - newWords);
        System.arraycopy(snapshot, newWords, oldSnapshot, oldWords, snapshot.length - newWords);
        Pattern migrated = Pattern.fromSnapshot(pattern, Base64.getEncoder().encodeToString(oldSnapshot));
        check(migrated.collisionWeight(head, 1) == 75 && migrated.voiceLock(head, cell, VoicePatch.GLITCH_MODE) == 2
            && migrated.synth(head) == VoicePatch.FM && migrated.voice(head, model, FullFmPatch.RATIO1) == 10000,
            "the previous pair-weight format retains its locks and Classic FM while initializing the new patch");
    }

    private static void fullResonRecall() {
        Pattern pattern = new Pattern();
        int head = 1, model = pattern.group(head, 0), cell = 67;
        pattern.setSynth(head, VoicePatch.FULL_RESON);
        pattern.setVoice(head, model, FullResonPatch.HIT_DECAY, 27);
        pattern.setVoice(head, model, FullResonPatch.DENSITY, 72);
        pattern.setVoiceLock(head, cell, FullResonPatch.SEED, 63491);
        pattern.setCollisionEngine(head, 2, VoicePatch.FULL_RESON);
        pattern.setCollisionVoice(head, FullResonPatch.MODEL, 7);
        Pattern recalled = Pattern.fromSnapshot(new Pattern(), pattern.snapshot());
        Pattern recalledKit = Pattern.fromKit(new Pattern(), pattern.kitSnapshot());
        check(recalled.synth(head) == VoicePatch.FULL_RESON && recalled.voice(head, model, FullResonPatch.HIT_DECAY) == 27
            && recalled.voiceLock(head, cell, FullResonPatch.SEED) == 63491, "preserve RESON FULL decimals and high lock values");
        check(recalledKit.voice(head, model, FullResonPatch.DENSITY) == 72
            && recalledKit.collisionVoice(head, FullResonPatch.MODEL) == 7, "kit round-trips independent regular and Collision RESON tones");

        Pattern oldFm = new Pattern();
        oldFm.setSynth(head, VoicePatch.FULL_FM);
        oldFm.setVoice(head, model, FullFmPatch.RATIO1, 14142);
        oldFm.setCollisionEngine(head, 2, VoicePatch.FULL_FM);
        oldFm.setCollisionVoice(head, FullFmPatch.ALGORITHM, 2);
        oldFm.values[Pattern.LOCK_COUNT] = 1;
        oldFm.values[Pattern.LOCK_BASE] = (head * Pattern.CELLS + cell) * FullResonPatch.FIRST + FullFmPatch.RATIO2;
        oldFm.values[Pattern.LOCK_BASE + 1] = 31415;
        byte[] current = Base64.getDecoder().decode(oldFm.snapshot());
        int oldEnd = Pattern.FULL_RESON_BASE * Integer.BYTES, newEnd = Pattern.WORDS * Integer.BYTES;
        byte[] fmSnapshot = java.util.Arrays.copyOf(current, oldEnd + current.length - newEnd);
        System.arraycopy(current, newEnd, fmSnapshot, oldEnd, current.length - newEnd);
        Pattern migrated = Pattern.fromSnapshot(pattern, Base64.getEncoder().encodeToString(fmSnapshot));
        Map<String, Object> prefs = new HashMap<>();
        prefs.put("values.16.fullFm", Base64.getEncoder().encodeToString(java.util.Arrays.copyOf(current, oldEnd)));
        Pattern migratedPrefs = new Pattern(store(prefs));
        check(migrated.synth(head) == VoicePatch.FULL_FM && migrated.voice(head, model, FullFmPatch.RATIO1) == 14142
            && migrated.collisionVoice(head, FullFmPatch.ALGORITHM) == 2 && migratedPrefs.voiceLock(head, cell, FullFmPatch.RATIO2) == 31415
            && migrated.voiceLock(head, cell, FullFmPatch.RATIO2) == 31415 && migrated.voice(head, model, FullResonPatch.DENSITY) == 0,
            "the FM FULL format retains its presets, Collision tones and lock locations while RESON defaults are initialized");
    }

    private static void fullTableRecall() {
        Pattern pattern = new Pattern();
        int head = 1, model = pattern.group(head, 0), cell = 67;
        pattern.setSynth(head, VoicePatch.FULL_TABLE);
        pattern.editVoice(head, model, FullTablePatch.WIDTH, 81);
        pattern.editVoice(head, model, FullTablePatch.MODEL, 5);
        check(pattern.voice(head, model, FullTablePatch.TYPE) == 2 && pattern.voice(head, model, FullTablePatch.ART) == 1
            && pattern.voice(head, model, FullTablePatch.RATIO) == 27100
            && pattern.voice(head, model, FullTablePatch.WIDTH) == 81, "Drum Start applies Thru's Metal recipe and keeps stereo width");
        pattern.editVoice(head, model, FullTablePatch.TYPE, 1);
        check(pattern.voice(head, model, FullTablePatch.ART) == 0, "changing back to Spline selects Tone articulation");
        pattern.editVoice(head, model, FullTablePatch.POINTS, 127);
        pattern.setVoiceLock(head, cell, FullTablePatch.RATIO, 14142);
        pattern.setCollisionEngine(head, 2, VoicePatch.FULL_TABLE);
        Pattern draft = new Pattern(pattern);
        draft.setCollisionVoice(head, FullTablePatch.MODEL, 3);
        pattern.copyCollision(head, draft);
        Pattern recall = Pattern.fromSnapshot(new Pattern(), pattern.snapshot());
        Pattern kit = Pattern.fromKit(new Pattern(), pattern.kitSnapshot());
        check(recall.voice(head, model, FullTablePatch.POINTS) == 127
            && recall.voiceLock(head, cell, FullTablePatch.RATIO) == 14142, "WT FULL decimal controls and locks survive recall");
        check(kit.synth(head) == VoicePatch.FULL_TABLE && kit.collisionSynth(head) == VoicePatch.FULL_TABLE
            && kit.collisionVoice(head, FullTablePatch.COLOR) == 3
            && kit.voice(head, model, FullTablePatch.RATIO) == 27100, "a kit saves independent regular and collision Table patches");

        Pattern oldReson = new Pattern();
        oldReson.setSynth(head, VoicePatch.FULL_RESON);
        oldReson.setVoice(head, model, FullResonPatch.DENSITY, 81);
        oldReson.values[Pattern.LOCK_COUNT] = 1;
        oldReson.values[Pattern.LOCK_BASE] = (head * Pattern.CELLS + cell) * FullTablePatch.FIRST + FullResonPatch.SEED;
        oldReson.values[Pattern.LOCK_BASE + 1] = 54031;
        byte[] current = Base64.getDecoder().decode(oldReson.snapshot());
        int oldEnd = Pattern.FULL_TABLE_BASE * Integer.BYTES, newEnd = Pattern.WORDS * Integer.BYTES;
        byte[] resonSnapshot = java.util.Arrays.copyOf(current, oldEnd + current.length - newEnd);
        System.arraycopy(current, newEnd, resonSnapshot, oldEnd, current.length - newEnd);
        Pattern migrated = Pattern.fromSnapshot(pattern, Base64.getEncoder().encodeToString(resonSnapshot));
        check(migrated.synth(head) == VoicePatch.FULL_RESON && migrated.voice(head, model, FullResonPatch.DENSITY) == 81
            && migrated.voiceLock(head, cell, FullResonPatch.SEED) == 54031 && migrated.voice(head, model, FullTablePatch.TYPE) == 0,
            "the RESON FULL snapshot keeps its lock addresses and loads TABLE defaults");
    }

    private static void fullNoiseRecall() {
        int head = 2, cell = 79, model = VoicePatch.FULL_NOISE_MODEL;
        Pattern pattern = new Pattern();
        int oldModel = pattern.group(head, 0);
        pattern.setSynth(head, VoicePatch.FULL_TABLE);
        pattern.setVoiceLock(head, cell, FullTablePatch.DRIFT, 237);
        byte[] current = Base64.getDecoder().decode(pattern.snapshot());
        int oldEnd = Pattern.FULL_NOISE_BASE * Integer.BYTES, newEnd = Pattern.WORDS * Integer.BYTES;
        byte[] oldTable = java.util.Arrays.copyOf(current, oldEnd + current.length - newEnd);
        System.arraycopy(current, newEnd, oldTable, oldEnd, current.length - newEnd);
        int key = (head * Pattern.CELLS + cell) * FullNoisePatch.FIRST + FullTablePatch.DRIFT;
        ByteBuffer.wrap(oldTable).putInt(Pattern.LOCK_BASE * Integer.BYTES, key);
        Pattern migrated = Pattern.fromSnapshot(new Pattern(), Base64.getEncoder().encodeToString(oldTable));
        check(migrated.group(head, 0) == oldModel && migrated.synth(head) == VoicePatch.FULL_TABLE
            && migrated.voiceLock(head, cell, FullTablePatch.DRIFT) == 237,
            "WT FULL saves retain their model, synthesis and lock addresses");

        pattern.setGroup(head, 0, model);
        pattern.editVoice(head, model, VoicePatch.PEAK_CUTOFF, 16000);
        pattern.editVoice(head, model, FullNoisePatch.STYLE, 1);
        pattern.editVoice(head, model, FullNoisePatch.LEVELS, -72);
        pattern.setVoiceLock(head, cell, FullNoisePatch.RATIOS + 31, 6017);
        Pattern draft = new Pattern(pattern);
        draft.setCollisionEngine(head, model, VoicePatch.FM);
        draft.setCollisionVoice(head, VoicePatch.PEAK_CUTOFF, 8000);
        draft.setCollisionVoice(head, FullNoisePatch.TYPE, 6);
        draft.setCollisionVoice(head, FullNoisePatch.LEVELS + 1, -55);
        pattern.copyCollision(head, draft);
        Pattern recalled = Pattern.fromSnapshot(new Pattern(), pattern.snapshot());
        Pattern kit = Pattern.fromKit(new Pattern(), pattern.kitSnapshot());
        check(recalled.voice(head, model, FullNoisePatch.STYLE) == 3
            && recalled.voice(head, model, FullNoisePatch.RATIOS + 31) == 6300
            && recalled.voiceLock(head, cell, FullNoisePatch.RATIOS + 31) == 6017,
            "editing a band level retains the current spacing and keeps distant band locks");
        check(kit.group(head, 0) == model && kit.voice(head, model, FullNoisePatch.LEVELS) == -72
            && kit.collisionVoice(head, FullNoisePatch.TYPE) == 6 && kit.collisionVoice(head, FullNoisePatch.LEVELS + 1) == -55,
            "kits preserve independent regular and collision noise patches");
        int[] preview = kit.collisionPreview(head, 0);
        check(preview.length == 6 + VoicePatch.WORDS + FullNoisePatch.COUNT + VoicePatch.PATCH_TAIL.length && preview[6 + VoicePatch.WORDS] == 6
            && preview[preview.length - 1] == 8000 && kit.voice(head, model, VoicePatch.PEAK_CUTOFF) == 16000
            && recalled.voice(head, model, VoicePatch.PEAK_CUTOFF) == 16000,
            "the pattern, kit and collision audition carry their own peak cutoff values");

        current = Base64.getDecoder().decode(pattern.snapshot());
        oldEnd = Pattern.FILTER_PEAK_BASE * Integer.BYTES;
        byte[] oldNoise = java.util.Arrays.copyOf(current, oldEnd + current.length - newEnd);
        System.arraycopy(current, newEnd, oldNoise, oldEnd, current.length - newEnd);
        int route = head * Pattern.CELLS + cell;
        ByteBuffer.wrap(oldNoise)
            .putInt(Pattern.LOCK_BASE * Integer.BYTES, route * VoicePatch.PEAK_CUTOFF + FullTablePatch.DRIFT)
            .putInt((Pattern.LOCK_BASE + 2) * Integer.BYTES, route * VoicePatch.PEAK_CUTOFF + FullNoisePatch.RATIOS + 31);
        Pattern legacyNoise = Pattern.fromSnapshot(pattern, Base64.getEncoder().encodeToString(oldNoise));
        check(legacyNoise.voiceLock(head, cell, FullNoisePatch.RATIOS + 31) == 6017
            && legacyNoise.voice(head, model, VoicePatch.PEAK_CUTOFF) == 0
            && legacyNoise.collisionVoice(head, VoicePatch.PEAK_CUTOFF) == 0,
            "older full noise snapshots keep their locks and load with peak cutoff off");
    }

    private static void voiceLockGlides() {
        Pattern pattern = new Pattern();
        pattern.setVoiceLock(0, 0, VoicePatch.AMOUNT, -30);
        pattern.toggleVoiceLockGlide(0, 0, VoicePatch.AMOUNT);
        pattern.setVoiceLock(0, 0, VoicePatch.AMOUNT, -38);
        Pattern restored = Pattern.fromSnapshot(new Pattern(), pattern.snapshot());
        check(restored.voiceLock(0, 0, VoicePatch.AMOUNT) == -38 && restored.voiceLockGlides(0, 0, VoicePatch.AMOUNT),
            "signed glide locks survive editing and snapshot recall");

        GridClipboard copy = new GridClipboard(restored, new GridClipboard.Area(0, 0), GridClipboard.ALL_PLANES, false, 0);
        check(copy.paste(restored, 1, 0) == null && restored.voiceLockGlides(0, 1, VoicePatch.AMOUNT),
            "clipboard carries the glide with its lock");
        restored.clearVoiceLocks(0, 1);
        restored.setVoiceLock(0, 1, VoicePatch.AMOUNT, -22);
        check(!restored.voiceLockGlides(0, 1, VoicePatch.AMOUNT), "a new lock defaults to a step");
        restored.setVoiceLock(0, 1, VoicePatch.PEAK_CUTOFF, 0);
        restored.toggleVoiceLockGlide(0, 1, VoicePatch.PEAK_CUTOFF);
        check(!restored.voiceLockGlides(0, 1, VoicePatch.PEAK_CUTOFF), "an off peak has no frequency to glide from");
    }

    private static void patternWideLockGlides() {
        Pattern pattern = new Pattern();
        check(!pattern.glidesAllLocks(), "new patterns default to individual lock glides");
        pattern.setVoiceLock(0, 0, VoicePatch.CUTOFF, 225);
        pattern.toggleVoiceLockGlide(0, 0, VoicePatch.CUTOFF);
        pattern.setVoiceLock(0, 1, VoicePatch.CUTOFF, 6300);
        pattern.toggleGlideAllLocks();
        check(pattern.glidesAllLocks() && !pattern.locksBypassed(), "pattern glide is independent of bypass");
        pattern.toggleLocksBypass();
        Pattern recalled = Pattern.fromSnapshot(new Pattern(), pattern.snapshot());
        check(recalled.glidesAllLocks() && recalled.locksBypassed(), "both lock options round-trip with the pattern");
        android.content.SharedPreferences saved = store(new HashMap<>());
        recalled.save(saved);
        recalled = new Pattern(saved);
        recalled.toggleLocksBypass();
        check(recalled.glidesAllLocks() && !recalled.locksBypassed(), "restoring locks preserves the saved glide mode");
        Pattern kit = new Pattern();
        recalled.copyKit(kit);
        kit.copyKit(recalled);
        check(recalled.glidesAllLocks() && !kit.glidesAllLocks(), "kit changes respect each pattern's glide setting");
        recalled.toggleGlideAllLocks();
        check(recalled.voiceLockGlides(0, 0, VoicePatch.CUTOFF) && !recalled.voiceLockGlides(0, 1, VoicePatch.CUTOFF),
            "pattern-wide glide preserves explicit cell glides and ordinary step locks");
    }

    private static void clearCellVoiceLocks() {
        Pattern pattern = new Pattern();
        int cell = 17;
        writePath(pattern, 0, 0, 0, cell, 35);
        pattern.setGate(cell, true);
        pattern.setSlice(0, cell, 7);
        pattern.toggleLock(0, cell);
        pattern.setVoiceLock(0, cell, VoicePatch.CUTOFF, 1250);
        pattern.setVoiceLock(0, cell, VoicePatch.AMOUNT, -18);
        pattern.setVoiceLock(0, cell, FullTablePatch.SCAN_DECAY, 260);
        pattern.setVoiceLock(0, 18, VoicePatch.ATTACK, 16);
        pattern.setVoiceLock(1, cell, VoicePatch.GATE, 44);
        int[] previous = pattern.copyVoiceLocks(0, cell);

        pattern.clearVoiceLocks(0, cell);
        check(!pattern.hasVoiceLocks(0, cell) && previous.length == 6, "clearing a cell removes all its parameter locks");
        check(pattern.gate(cell) && pattern.slice(0, cell) == 7 && pattern.locked(0, cell),
            "clearing parameter locks preserves the hit, slice selection, and cell protection");
        checkPath(pattern, 0, 0, 0, cell, 35);
        check(pattern.voiceLock(0, 18, VoicePatch.ATTACK) == 16 && pattern.voiceLock(1, cell, VoicePatch.GATE) == 44,
            "locks on other cells and heads survive a clear");
        check(pattern.replaceVoiceLocks(0, cell, previous)
            && java.util.Arrays.equals(pattern.copyVoiceLocks(0, cell), previous),
            "one restore brings back every original parameter lock");
        Pattern restored = Pattern.fromSnapshot(new Pattern(), pattern.snapshot());
        check(java.util.Arrays.equals(restored.copyVoiceLocks(0, cell), previous), "restored locks persist with the pattern");

        pattern.clearVoiceLocks(0, cell);
        for (int head = 0; head < Pattern.GROUPS; ++head) {
            for (int address = 0; address < Pattern.CELLS; ++address) {
                if (head == 0 && address == cell) continue;
                pattern.setVoiceLock(head, address, VoicePatch.RELEASE, 33);
            }
        }
        check(!pattern.replaceVoiceLocks(0, cell, previous) && !pattern.hasVoiceLocks(0, cell),
            "restoring at capacity leaves the lock table intact");
    }

    private static void tableHistory() {
        Pattern pattern = new Pattern();
        writePath(pattern, 0, 0, 0, 17, 35);
        pattern.setGate(17, true);
        pattern.setVoiceLock(0, 17, VoicePatch.CUTOFF, 4000);
        Pattern saved = new Pattern(pattern);
        TableHistory history = new TableHistory();
        history.reset(pattern);
        GridClipboard.delete(pattern, new GridClipboard.Area(17, 17), 1);
        history.record(pattern, false);
        pattern.setTempo(141);
        pattern.setVoice(0, 0, VoicePatch.ATTACK, 31);
        history.record(pattern, false);
        check(history.undo(pattern) && !history.canUndo() && history.canRedo(), "one undo is available for deleting cells");
        checkPath(pattern, 0, 0, 0, 17, 35);
        check(pattern.gate(17) && pattern.voiceLock(0, 17, VoicePatch.CUTOFF) == 4000
            && pattern.tempo() == 141 && pattern.voice(0, 0, VoicePatch.ATTACK) == 31,
            "undo restores visits, gates and locks while keeping tempo and patch edits");
        check(history.redo(pattern) && !history.canRedo(), "redo reapplies the deletion");
        checkPath(pattern, 0, 0, 0, 35);
        pattern.copyTables(saved);
        history.record(pattern, false);
        check(history.undo(pattern), "recalling the saved tables is an undoable edit");
        checkPath(pattern, 0, 0, 0, 35);
        pattern.set(1, 35, 65);
        history.record(pattern, false);
        pattern.set(1, 35, 95);
        history.record(pattern, true);
        check(!history.canRedo() && history.undo(pattern) && pattern.value(1, 35) == saved.value(1, 35),
            "a new edit replaces redo and a held stick gesture undoes as one action");
    }

    private static void writePath(Pattern pattern, int plane, int group, int... cells) {
        int base = pattern.head(plane, group);
        pattern.values[base] = cells.length;
        for (int i = 0; i < cells.length; ++i) {
            pattern.values[base + 2 + i * 2] = cells[i];
            pattern.values[base + 3 + i * 2] = 12 + i * 3;
        }
    }

    private static void checkPath(Pattern pattern, int plane, int group, int... cells) {
        check(pattern.length(plane, group) == cells.length, "path length after clipboard edit");
        for (int i = 0; i < cells.length; ++i)
            check(pattern.pathCell(plane, group, i) == cells[i], "visit order after clipboard edit at index " + i);
    }

    private static void clipboardVisits() {
        Pattern pattern = new Pattern();
        writePath(pattern, 0, 0, 0, 1, 18, 36, 2, 1);
        writePath(pattern, 0, 1, 17, 50, 18);
        writePath(pattern, 0, 2, 1, 18);
        writePath(pattern, 1, 0, 17, 20, 18);
        pattern.setStraight(0, 0, false);
        pattern.setRate(0, 0, 2);
        pattern.set(0, 1, 81);
        pattern.set(0, 2, 49);
        pattern.set(1, 17, 55);
        pattern.setGate(1, false);
        pattern.setGate(2, true);
        pattern.toggleLock(0, 1);
        pattern.setSlice(1, 1, 31);
        pattern.setVoiceLock(1, 1, FullTablePatch.SCAN_DECAY, 274);
        GridClipboard.Area selection = new GridClipboard.Area(18, 1);

        Pattern copied = new Pattern(pattern);
        GridClipboard copy = new GridClipboard(copied, selection, 1, false, 18);
        copied.setVoiceLock(1, 37, VoicePatch.ATTACK, 50);
        check(copy.paste(copied, 36, 18) == null, "pitch selection pastes into an empty region");
        checkPath(copied, 0, 0, 0, 1, 18, 36, 2, 1, 36, 53, 37, 36);
        checkPath(copied, 0, 1, 17, 50, 18, 52, 53);
        checkPath(copied, 1, 0, 17, 20, 18);
        check(copied.dwell(0, 0, 6) == 15 && copied.dwell(0, 0, 7) == 18 && copied.dwell(0, 0, 8) == 24
            && copied.dwell(0, 0, 9) == 27 && !copied.straight(0, 0) && copied.rate(0, 0) == pattern.rate(0, 0),
            "copy preserves repeated visits, timing, and head settings");
        check(copied.value(0, 36) == 81 && !copied.gate(36) && copied.locked(0, 36)
            && copied.slice(1, 36) == 31 && copied.voiceLock(1, 36, FullTablePatch.SCAN_DECAY) == 274
            && copied.voiceLock(1, 37, VoicePatch.ATTACK) == Pattern.NO_LOCK,
            "pitch paste copies cell data and replaces destination trigger locks");

        Pattern moved = new Pattern(pattern);
        GridClipboard cut = new GridClipboard(moved, selection, GridClipboard.ALL_PLANES, true, 22);
        String original = moved.snapshot();
        check(cut.paste(moved, 2, 23) != null && moved.snapshot().equals(original), "a stale cut leaves its source and destination intact");
        check(cut.paste(moved, 2, 22) == null, "cut pastes through an overlapping source region");
        checkPath(moved, 0, 0, 0, 36, 2, 19, 3, 2);
        checkPath(moved, 0, 1, 50, 18, 19);
        checkPath(moved, 0, 2, 2, 19);
        checkPath(moved, 1, 0, 20, 18, 19);
        check(moved.value(0, 1) == 0 && !moved.gate(1) && !moved.locked(0, 1)
            && moved.value(0, 2) == 81 && moved.value(0, 3) == 49 && moved.value(1, 18) == 55
            && moved.voiceLock(1, 1, FullTablePatch.SCAN_DECAY) == Pattern.NO_LOCK
            && moved.voiceLock(1, 2, FullTablePatch.SCAN_DECAY) == 274,
            "overlapping cut reads original values and moves Pitch and Velocity together");
        Pattern roundTrip = Pattern.fromSnapshot(new Pattern(), moved.snapshot());
        checkPath(roundTrip, 0, 0, 0, 36, 2, 19, 3, 2);

        Pattern full = new Pattern();
        writePath(full, 0, 0, new int[Pattern.POINTS]);
        GridClipboard tooLong = new GridClipboard(full, new GridClipboard.Area(0, 0), 1, false, 0);
        original = full.snapshot();
        check(tooLong.paste(full, 18, 0) != null && full.snapshot().equals(original), "path overflow rejects the entire paste");

        Pattern locked = new Pattern();
        for (int group = 0; group < Pattern.GROUPS; ++group) {
            for (int cell = 0; cell < Pattern.CELLS / 2; ++cell) {
                locked.setVoiceLock(group, cell, VoicePatch.CUTOFF, 900);
                locked.setVoiceLock(group, cell, VoicePatch.GATE, 100);
            }
        }
        GridClipboard tooManyLocks = new GridClipboard(locked, new GridClipboard.Area(0, 0), 1, false, 0);
        original = locked.snapshot();
        check(tooManyLocks.paste(locked, 255, 0) != null && locked.snapshot().equals(original),
            "lock overflow rejects both the cell and path edit");
        locked.setGridSize(8);
        check(!copy.fits(locked, 7) && copy.fits(locked, 6), "paste bounds use the active grid size");
    }

    private static void clipboardDelete() {
        Pattern pattern = new Pattern();
        writePath(pattern, 0, 0, 0, 1, 2, 35, 18, 1, 36);
        writePath(pattern, 0, 1, 1, 18);
        writePath(pattern, 1, 0, 1, 18);
        pattern.setStraight(0, 0, false);
        pattern.setRate(0, 0, 2);
        int rate = pattern.rate(0, 0);
        pattern.set(0, 35, 71);
        pattern.set(0, 1, 81);
        pattern.setGate(35, true);
        pattern.setGate(1, true);
        pattern.toggleLock(0, 1);
        pattern.setSlice(1, 1, 31);
        pattern.setVoiceLock(1, 1, FullTablePatch.SCAN_DECAY, 274);
        pattern.setVoiceLock(1, 35, FullTablePatch.SCAN_DECAY, 150);
        pattern.set(1, 1, 85);
        pattern.set(3, 1, 2);
        GridClipboard.Area selection = new GridClipboard.Area(18, 1);
        GridClipboard copy = new GridClipboard(pattern, selection, 1, false, 0);

        GridClipboard.delete(pattern, selection, 1);
        checkPath(pattern, 0, 0, 0, 35, 36);
        checkPath(pattern, 0, 1);
        checkPath(pattern, 1, 0, 1, 18);
        check(pattern.dwell(0, 0, 0) == 12 && pattern.dwell(0, 0, 1) == 21 && pattern.dwell(0, 0, 2) == 30
            && !pattern.straight(0, 0) && pattern.rate(0, 0) == rate,
            "the surviving visits preserve order, dwell, and head timing settings");
        check(pattern.value(0, 1) == 0 && !pattern.gate(1) && !pattern.locked(0, 1)
            && pattern.slice(1, 1) == 0 && pattern.voiceLock(1, 1, FullTablePatch.SCAN_DECAY) == Pattern.NO_LOCK
            && pattern.value(0, 35) == 71 && pattern.gate(35) && pattern.voiceLock(1, 35, FullTablePatch.SCAN_DECAY) == 150
            && pattern.value(1, 1) == 85 && pattern.value(3, 1) == 2,
            "deleting Pitch clears the selected cell data and leaves other cells and planes intact");

        pattern.pathScope = true;
        Pattern restored = Pattern.fromSnapshot(new Pattern(), pattern.snapshot());
        checkPath(restored, 0, 1);
        check(restored.activeVisits(0, 1, null) == 0 && restored.firstPlayableCell(0, 1) == -1
            && restored.rhythmSize(1) == 0, "an empty head recalls without a pinned visit");
        GridClipboard.delete(restored, selection, GridClipboard.ALL_PLANES);
        checkPath(restored, 1, 0);
        check(restored.value(1, 1) == 0 && restored.value(3, 1) == 0, "All Planes also clears modulation");
        check(copy.paste(restored, 52, 1) == null, "deleting preserves an earlier copy");
        checkPath(restored, 0, 1, 52, 69);
        check(restored.value(0, 52) == 81 && restored.gate(52), "the earlier copy pastes its original data");
    }

    private static void intermediateGridRecall() {
        for (int size : new int[]{10, 14}) {
            Pattern pattern = new Pattern();
            pattern.setGridSize(size);
            int corner = (size - 1) * Pattern.COLS + size - 1;
            writePath(pattern, 0, 0, corner, corner + 1, corner + Pattern.COLS);
            pattern.setVoiceLock(0, corner + 1, VoicePatch.CUTOFF, 2000);

            Map<String, Object> prefs = new HashMap<>();
            pattern.save(store(prefs));
            Pattern reopened = new Pattern(store(prefs));
            Pattern saved = Pattern.fromSnapshot(new Pattern(), reopened.snapshot());
            check(saved.gridSize() == size && saved.activeVisits(0, 0, null) == 1
                && saved.clipCell(corner + Pattern.COLS + 1) == corner, "new grid sizes survive preferences and snapshot recall");
            check(saved.voiceLock(0, corner + 1, VoicePatch.CUTOFF) == 2000,
                "hidden locks remain stored outside a smaller grid");
            saved.setGridSize(Pattern.COLS);
            check(saved.activeVisits(0, 0, null) == 3, "returning to 16x16 restores both outer visits");
        }
    }

    private static void randomizeSliceHits() {
        Pattern pattern = new Pattern();
        int[] path = {0, 1, 2, 3, 16, 17, 18, 19};
        writePath(pattern, 0, 0, path);
        pattern.pathScope = true;
        pattern.density = 62;
        pattern.toggleLock(0, 0);
        pattern.toggleLock(0, 1);
        pattern.setGate(0, true);
        pattern.setGate(1, false);
        for (int cell : path) {
            pattern.setSlice(0, cell, 99);
            pattern.setSlice(1, cell, 42);
        }
        pattern.setSlice(0, 4, 77);

        Pattern rhythmOnly = new Pattern(pattern);
        rhythmOnly.randomizeRhythm(0, new java.util.Random(27));
        pattern.randomizeRhythm(0, 5, new java.util.Random(27));
        check(pattern.rhythmHits(0) == 5, "slice randomize keeps the requested density");
        boolean choseLaterSlice = false;
        for (int cell : path) {
            check(pattern.gate(cell) == rhythmOnly.gate(cell), "slices preserve the weighted rhythm draw");
            check(pattern.slice(1, cell) == 42, "slice assignments on other heads stay independent");
            if (pattern.gate(cell) && !pattern.locked(0, cell)) {
                int slice = pattern.slice(0, cell);
                check(slice >= 0 && slice < 5, "randomized slice is in the active map");
                choseLaterSlice |= slice > 0;
            } else {
                check(pattern.slice(0, cell) == 99, "locked cells and rests retain their slice");
            }
        }
        check(choseLaterSlice && pattern.gate(4) && pattern.slice(0, 4) == 77,
            "path randomize can choose later slices and preserves cells outside the path");
    }

    private static void motionAndLowform() {
        Pattern p = new Pattern();
        p.setGroup(0, 0, LowformPatch.MODEL);
        p.setGroup(1, 0, MotionPatch.MODEL);
        p.setVoice(0, LowformPatch.MODEL, LowformPatch.BODY, 4);
        p.setVoiceLock(1, 92, MotionPatch.SOUND, 7);
        p.setCollisionEngine(2, MotionPatch.MODEL, VoicePatch.FM);
        p.setCollisionVoice(2, MotionPatch.SOUND, 3);
        p.setSend(1, MixEffects.DELAY, 80);
        p.values[Pattern.LEGACY_XY + 1] = 100;
        p.values[Pattern.LEGACY_XY_RETURN] = 100;
        Pattern restored = Pattern.fromSnapshot(new Pattern(), p.snapshot());
        Pattern kit = Pattern.fromKit(new Pattern(), p.kitSnapshot());
        check(restored.voice(0, LowformPatch.MODEL, LowformPatch.BODY) == 4
                && restored.voiceLock(1, 92, MotionPatch.SOUND) == 7, "engine settings and locks round-trip");
        check(kit.collisionVoice(2, MotionPatch.SOUND) == 3 && kit.send(1, MixEffects.DELAY) == 80,
            "kit recall preserves the supported send and collision voice");
        // Pre-curve formats used the complete Motion stride, even before the extra timing sheet.
        byte[] currentSnapshot = Base64.getDecoder().decode(p.snapshot());
        int tableEnd = Pattern.WORDS * Integer.BYTES;
        for (int words : new int[]{Pattern.LEGACY_XY_RETURN, Pattern.TIMING_PATHS, Pattern.ATTACK_CURVES}) {
            int end = words * Integer.BYTES;
            byte[] bytes = java.util.Arrays.copyOf(currentSnapshot, end + currentSnapshot.length - tableEnd);
            System.arraycopy(currentSnapshot, tableEnd, bytes, end, currentSnapshot.length - tableEnd);
            ByteBuffer.wrap(bytes).putInt(Pattern.LOCK_BASE * Integer.BYTES,
                (Pattern.CELLS + 92) * VoicePatch.AMP_CURVE + MotionPatch.SOUND);
            Pattern migrated = Pattern.fromSnapshot(new Pattern(), Base64.getEncoder().encodeToString(bytes));
            check(migrated.voiceLock(1, 92, MotionPatch.SOUND) == 7, "old scene retains lane B Motion lock");
        }
        int[] mixer = restored.mixerSnapshot();
        check(mixer.length == 2 * Pattern.GROUPS + MixEffects.WORDS, "mixer updates only carry active effects");

        Pattern old = new Pattern();
        old.setSend(1, MixEffects.REVERB, 73);
        old.values[Pattern.LOCK_COUNT] = 1;
        old.values[Pattern.LOCK_BASE] = (Pattern.CELLS + 92) * LowformPatch.FIRST + VoicePatch.CUTOFF;
        old.values[Pattern.LOCK_BASE + 1] = 2000;
        byte[] data = Base64.getDecoder().decode(old.snapshot());
        int before = Pattern.LEGACY_XY * 4, after = Pattern.WORDS * 4;
        byte[] legacy = java.util.Arrays.copyOf(data, before + data.length - after);
        System.arraycopy(data, after, legacy, before, data.length - after);
        Pattern migrated = Pattern.fromSnapshot(p, Base64.getEncoder().encodeToString(legacy));
        check(migrated.voiceLock(1, 92, VoicePatch.CUTOFF) == 2000 && migrated.send(1, MixEffects.REVERB) == 73,
            "prior saved locks and sends still use the grid and shared effects");
    }

    private static void visitEditing() {
        Pattern p = new Pattern();
        p.record(0, 0, new int[]{40, 41, 40, 42}, new long[]{0, 10, 21, 30}, 4, 40);
        p.setMicrotime(0, 0, -13);
        p.setMicrotime(0, 2, 8);
        p.setQuantize(0, 0, 2);
        p.setRate(0, 0, 6);
        Pattern recall = Pattern.fromSnapshot(new Pattern(), p.snapshot());
        check(recall.pathCell(0, 0, 0) == 40 && recall.pathCell(0, 0, 2) == 40
            && recall.microtime(0, 0) == -13 && recall.microtime(0, 2) == 8
            && recall.rate(0, 0) == 6 && recall.quantize(0, 0) == 2, "timing round-trips with duplicate cells");
        TableHistory history = new TableHistory();
        history.reset(p);
        p.setMicrotime(0, 2, 0);
        history.record(p, false);
        check(history.undo(p) && p.microtime(0, 2) == 8, "undo restores a visit offset");
        GridClipboard clipboard = new GridClipboard(p, new GridClipboard.Area(40, 40), 1, false, 0);
        check(clipboard.paste(p, 56, 0) == null && p.pathCell(0, 0, 4) == 56 && p.microtime(0, 4) == -13
            && p.microtime(0, 5) == 8, "clipboard remaps cells and carries individual visit offsets");
        GridClipboard.delete(p, new GridClipboard.Area(41, 41), 1);
        check(p.pathCell(0, 0, 1) == 40 && p.microtime(0, 1) == 8, "deletion compacts visit offsets");

        int[] timings = new int[Pattern.CELLS];
        p.microtimeSheet(0, timings);
        check(timings[40] == Pattern.MIXED_MICROTIME, "legacy repeated visits retain distinct values on the sheet");
        Pattern sheet = new Pattern();
        for (int lane = 0; lane < Pattern.GROUPS; ++lane)
            sheet.pin(0, lane, 0, Pattern.PPQN);
        sheet.setSlice(1, 40, 99);
        sheet.setCellMicrotime(40, -12);
        check(!Pattern.hasMicrotime(sheet.values), "unvisited timing cells add no scheduling latency");
        sheet.record(0, 1, new int[]{40, 41, 40}, new long[]{0, 10, 21}, 3, 32);
        check(Pattern.hasMicrotime(sheet.values) && sheet.microtime(1, 0) == -12 && sheet.microtime(1, 2) == -12,
            "a new path inherits timing from every visited cell");
        sheet.setMicrotime(1, 0, 0);
        Pattern restored = Pattern.fromSnapshot(new Pattern(), sheet.snapshot());
        check(restored.slice(1, 40) == 99 && restored.cellMicrotime(1, 40) == -12
            && restored.microtime(1, 0) == 0 && restored.microtime(1, 2) == -12,
            "slice ID, cell timing and zero overrides all survive recall");
        restored.clearMicrotime(1, 0);
        check(restored.microtime(1, 0) == -12, "resetting a visit restores the cell offset");
        restored.setMicrotime(1, 2, 4);
        restored.setCellMicrotime(40, 6);
        check(restored.microtime(1, 0) == 6 && restored.microtime(1, 2) == 6,
            "editing a cell unifies all its visits");
        GridClipboard timing = new GridClipboard(restored, new GridClipboard.Area(40, 41),
            GridClipboard.MICROTIME, false, 0, 1);
        restored.setSlice(2, 56, 7);
        restored.pin(0, 2, 56, Pattern.PPQN);
        check(timing.paste(restored, 56, 0) == null && restored.microtime(2, 0) == 6
            && restored.slice(2, 56) == 7 && restored.length(0, 2) == 1,
            "copying Microtime between lanes leaves the destination sample slices and path in place");
        GridClipboard.clearMicrotime(restored, new GridClipboard.Area(56, 57));
        check(restored.microtime(2, 0) == 0 && restored.microtime(1, 0) == 6 && restored.length(0, 2) == 1,
            "clearing a timing region preserves offsets outside it and keeps the destination path");
        GridClipboard notes = new GridClipboard(restored, new GridClipboard.Area(40, 40), 1, false, 0);
        check(notes.paste(restored, 58, 0) == null && restored.cellMicrotime(1, 58) == 6 && restored.slice(1, 58) == 99,
            "copying a trigger region carries its cell timing and slice ID");

        Pattern rhythm = new Pattern();
        rhythm.setGroup(0, 4, 2);
        rhythm.record(0, 0, new int[]{40, 41, 40, 42, 43, 44}, new long[]{0, 1, 2, 3, 4, 5}, 6, 6);
        rhythm.pin(0, 1, 43, Pattern.PPQN);
        rhythm.setGate(42, true);
        rhythm.setGate(43, true);
        rhythm.toggleLock(0, 42);
        PathFill fill = new PathFill();
        fill.style = PathFill.FIRST;
        fill.amount = 0;
        fill.apply(rhythm, 0, 0, false, 1);
        check(PathFill.cells(rhythm, 0, 0).length == 5 && rhythm.gate(42) && rhythm.gate(43)
            && !rhythm.gate(41), "fill writes one action per unique cell and protects locks and other lanes");
    }

    private static void timingCycleRecall() {
        Pattern p = new Pattern();
        int timing = Pattern.MICROTIME;
        p.record(timing, 1, new int[]{40, 41}, new long[]{0, 10}, 2, 20);
        p.setRate(timing, 1, 6);
        p.setQuantize(timing, 1, 2);
        p.setCellMicrotimeDefault(1, 40, -8);
        p.setCellMicrotimeDefault(1, 41, 7);
        p.pin(0, 1, 43, Pattern.PPQN);
        Pattern recalled = Pattern.fromSnapshot(new Pattern(), p.snapshot());
        check(recalled != null && p.sameTables(recalled) && recalled.length(timing, 1) == 2
            && recalled.pathCell(timing, 1, 0) == 40 && recalled.rate(timing, 1) == 6 && recalled.quantize(timing, 1) == 2,
            "patterns persist Microtime independently of the trigger path");
        byte[] saved = Base64.getDecoder().decode(p.snapshot());
        int prefix = p.head(timing, 0) * Integer.BYTES, metadata = Pattern.WORDS * Integer.BYTES;
        byte[] old = java.util.Arrays.copyOf(saved, prefix + saved.length - metadata);
        System.arraycopy(saved, metadata, old, prefix, saved.length - metadata);
        Pattern prior = Pattern.fromSnapshot(p, Base64.getEncoder().encodeToString(old));
        check(prior != null && prior.length(timing, 1) == 0 && prior.pathCell(0, 1, 0) == 43
            && prior.cellMicrotime(1, 40) == -8, "older patterns keep their trigger path and timing values");
        Pattern kit = Pattern.fromKit(new Pattern(), p.kitSnapshot());
        check(kit != null && kit.length(timing, 1) == 0, "a kit does not carry the new timing cycle");
    }

    private static void randomizeVisibleSoundFields() {
        Pattern p = new Pattern();
        int model = Pattern.SLICE_MODEL;
        int attack = p.voice(0, model, VoicePatch.ATTACK);
        int decay = p.voice(0, model, VoicePatch.DECAY);
        int otherLane = p.voice(1, model, VoicePatch.ATTACK);
        int[] fields = {VoicePatch.ATTACK, VoicePatch.DECAY};
        check(p.randomizeVoicePage(0, model, fields, new java.util.Random(19))
            && (p.voice(0, model, VoicePatch.ATTACK) != attack || p.voice(0, model, VoicePatch.DECAY) != decay)
            && p.voice(1, model, VoicePatch.ATTACK) == otherLane, "Random edits only the chosen lane and page");
        int table = 0, art = p.voice(0, table, FullTablePatch.ART);
        p.randomizeVoicePage(0, table, new int[]{FullTablePatch.TYPE}, new java.util.Random(19));
        check(p.voice(0, table, FullTablePatch.ART) == art, "Random preserves coupled parameters on other pages");
    }

    private static void microtimeFills() {
        Pattern p = new Pattern();
        p.record(0, 1, new int[]{40, 41, 40, 42, 43}, new long[]{0, 10, 20, 30, 40}, 5, 50);
        p.pin(0, 2, 41, Pattern.PPQN);
        p.setCellMicrotimeDefault(2, 41, -4); // A pre-shared-sheet offset.
        p.setCellMicrotime(57, -9);
        p.setCellMicrotime(43, 3);
        p.setMicrotime(1, 2, -6);
        p.toggleLock(0, 43);
        PathFill fill = new PathFill();
        fill.timingStyle = PathFill.FIRST;
        fill.timingAmount = 12;
        check(fill.applyMicrotime(p, 1) && p.cellMicrotime(1, 40) == 0 && p.cellMicrotime(1, 41) == 12,
            "Swing delays alternate cells using the trigger path");
        check(p.microtime(1, 2) == 0 && p.cellMicrotime(1, 43) == 3 && p.microtime(2, 0) == 12,
            "Fill overwrites a crossing and its old rhythm offsets, skipping protected cells");
        ++fill.timingVariation;
        check(fill.applyMicrotime(p, 1) && p.cellMicrotime(1, 40) == 12 && p.cellMicrotime(1, 41) == 0
            && p.pathCell(0, 1, 2) == 40 && p.length(0, 1) == 5, "Swing variation reverses which cells are delayed");
        fill.timingStyle = PathFill.SECOND;
        check(fill.applyMicrotime(p, 1) && p.cellMicrotime(1, 40) == 12 && p.cellMicrotime(1, 42) == -4,
            "Push/Pull variation inverts the ramp");
        p.record(Pattern.MICROTIME, 2, new int[]{41, 55}, new long[]{0, 10}, 2, 20);
        fill.timingStyle = PathFill.FIRST;
        fill.timingAmount = 8;
        fill.timingVariation = 0;
        check(fill.applyMicrotime(p, 2), "a second lane can fill over the first one");
        Pattern saved = Pattern.fromSnapshot(new Pattern(), p.snapshot());
        for (int lane = 0; lane < Pattern.GROUPS; ++lane)
            check(saved.cellMicrotime(lane, 41) == 0 && saved.cellMicrotime(lane, 55) == 8
                && saved.cellMicrotime(lane, 40) == 12 && saved.cellMicrotime(lane, 57) == -9,
                "shared crossing accepts zero and both paths retain their other offsets after recall");
        check(saved.microtime(1, 1) == 0 && !fill.applyMicrotime(saved, 2), "fallback playback uses the new zero and repeating Fill is a no-op");
        saved.setMicrotime(1, 1, -3);
        check(fill.applyMicrotime(saved, 2) && saved.microtime(1, 1) == 0, "an old visit alone can require an overwrite");
        fill.timingStyle = PathFill.THIRD;
        fill.applyMicrotime(p, 1);
        check(!fill.applyMicrotime(p, 1), "Scatter is repeatable until Variation advances");
        Pattern cropped = new Pattern();
        cropped.setGridSize(8);
        cropped.pin(0, 0, 255, Pattern.PPQN);
        cropped.setMicrotime(0, 0, -7);
        int edge = cropped.clipCell(255);
        int[] cells = new int[Pattern.CELLS];
        cropped.microtimeSheet(0, cells);
        check(cells[edge] == -7 && cropped.editableCellMicrotime(0, edge) == -7, "clipped fallback shows its effective offset");
        cropped.setCellMicrotime(edge, 3);
        check(cropped.effectiveMicrotime(0, 0, edge) == 3, "editing the clipped fallback clears its visit override");
        SceneChains.Step rest = new SceneChains.Step("", "Rest", 3, 7);
        SceneChains.Step phrase = new SceneChains.Step("tone.scene", "Tone", 16, 3);
        check(rest.repeats == 0 && rest.duration(1) == 750_000_000L
            && phrase.duration(Pattern.PPQN * 5) == 15_000_000_000L, "Chains measure fractional beats and phrase repeats");
    }

    private static void euclideanBlanks() {
        Pattern p = new Pattern();
        int[] path = {16,17,18,19,20,21,22,23};
        p.setGroup(0, 0, Pattern.SLICE_MODEL);
        p.setGroup(0, 4, Pattern.SLICE_MODE);
        p.record(0, 0, path, new long[]{0,1,2,3,4,5,6,7}, 8, 8);
        p.pin(0, 1, 19, Pattern.PPQN);
        PathFill fill = new PathFill();
        fill.style = PathFill.FIRST;
        fill.blanks = 2;
        fill.apply(p, 0, 0, false, 8);
        for (int i = 0; i < 8; ++i)
            check(p.blank(0,path[i]) == (i % 4 == 3), "two Euclidean blanks on an eight-cell slice path");
        check(!p.blank(1,19) && p.gate(19), "blank at crossing is local to the selected lane");
        p.setCellMicrotimeDefault(0,19,-11);
        Pattern loaded = Pattern.fromSnapshot(new Pattern(), p.snapshot());
        check(loaded.blank(0,19) && loaded.cellMicrotime(0,19)==-11 && loaded.label(0,19,0).equals("---"),
            "slice rests and signed timing recall together");
        p.toggleLock(0,19);
        fill.blanks = 0;
        fill.apply(p,0,0,false,8);
        check(p.blank(0,19) && !p.blank(0,23), "zero blanks restores editable steps and protects locked ones");
        p.setSlice(0,19,0);
        check(!p.blank(0,19) && p.slice(0,19)==0 && p.cellMicrotime(0,19)==-11, "S01 restores a playable cell");
        fill.blanks = 20;
        fill.apply(p,0,0,false,8);
        check(!p.blank(0,19) && p.blank(0,16) && p.blank(0,23) && p.length(0,0)==8, "all editable cells can rest without shortening the path");
    }

    public static void main(String[] args) {
        Pattern duck = new Pattern();
        duck.setEffect(MixEffects.DUCK_KEY, 3);
        check(duck.send(2, MixEffects.KEY_SEND) == 100 && duck.send(0, MixEffects.KEY_SEND) == 0, "old X key becomes full weight");
        duck.setSend(0, MixEffects.KEY_SEND, 37);
        duck.setSend(3, MixEffects.KEY_SEND, 81);
        Pattern keys = Pattern.fromKit(new Pattern(), duck.kitSnapshot());
        check(keys.send(0, MixEffects.KEY_SEND) == 37 && keys.send(2, MixEffects.KEY_SEND) == 100
                && keys.send(3, MixEffects.KEY_SEND) == 81, "all independent key weights survive a kit round trip");
        euclideanBlanks();
        visitEditing();
        timingCycleRecall();
        randomizeVisibleSoundFields();
        microtimeFills();
        pathNavigation();
        pitchScaleAndFill();
        motionAndLowform();
        Pattern extremes = new Pattern();
        for (int bpm : new int[]{1, 999}) {
            extremes.setTempo(bpm);
            android.content.SharedPreferences saved = store(new HashMap<>());
            extremes.save(saved);
            check(new Pattern(saved).tempo() == bpm && Pattern.fromSnapshot(new Pattern(), extremes.snapshot()).tempo() == bpm,
                "the full tempo range survives workspace and pattern recall");
        }
        randomizeSliceHits();
        intermediateGridRecall();
        collisionRecall();
        fullFmRecall();
        fullResonRecall();
        fullTableRecall();
        fullNoiseRecall();
        clearCellVoiceLocks();
        voiceLockGlides();
        patternWideLockGlides();
        tableHistory();
        clipboardVisits();
        clipboardDelete();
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
        check(!migrated.straight(3, 3) && migrated.dwell(3, 3, 0) == 12,
            "legacy uneven paths keep their original dwell and timing mode");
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
        check(rhythm.label(0, 5, 0).equals("X") && rhythm.label(0, 63, 0).equals("---")
            && rhythm.drumNote(0) == 36, "drum notation shows hit and rest while the editor resolves the note");
        rhythm.setVoice(0, 0, VoicePatch.NOTE, 58);
        rhythm.setVoice(0, 0, VoicePatch.RELEASE, 200);
        rhythm.setGroup(0, 0, 4);
        check(rhythm.drumNote(0) == 45, "changing engine uses its General MIDI default");
        rhythm.setGroup(0, 0, 0);
        check(rhythm.label(0, 5, 0).equals("X") && rhythm.drumNote(0) == 58,
            "returning to an engine recalls its override without changing its hit symbol");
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
        int[] three = {21, 24, 25};
        long[] uneven = {100, 150, 450};
        rhythm.setStraight(2, 3, true);
        rhythm.values[rhythm.head(2, 3) + 1] = 1;
        rhythm.record(2, 3, three, uneven, three.length, 500);
        check(rhythm.dwell(2, 3, 0) == 192 && rhythm.dwell(2, 3, 1) == 1152
            && rhythm.recordedTicks(2, 3) == 1536 && rhythm.straight(2, 3),
            "straight-mode drag still captures relative dwell and release");
        check(rhythm.loopTicks(2, 3) == 72 && rhythm.loopTicks(0, 1) == 3072,
            "each loop takes 24 ticks per visit regardless of capture duration");
        rhythm.setRate(2, 3, 8);
        check(rhythm.loopTicks(2, 3) == 9, "the fastest rate takes three ticks per visit");
        rhythm.setRate(2, 3, 3);
        check(rhythm.loopTicks(2, 3) == 288, "the slowest rate takes one beat per visit");
        rhythm.setStraight(2, 3, false);
        rhythm.setPan(0, -81);
        rhythm.setVoice(0, 0, VoicePatch.SWEEP, 139);
        rhythm.setGroup(0, 1, 23);
        rhythm.save(store(recent));
        Pattern recalled = new Pattern(store(recent));
        check(recalled.gate(5) && !recalled.gate(63) && recalled.density == 25 && recalled.bias == 100,
            "hit mask and fill controls persist");
        check(recalled.pan(0) == -81 && recalled.level(0) == 23, "mixer settings persist");
        check(recalled.drumNote(0) == 58 && recalled.voice(0, 0, VoicePatch.RELEASE) == 200,
            "engine edits persist");
        check(recalled.voice(0, 0, VoicePatch.SWEEP) == 139, "drum synthesis edits persist");
        check(!recalled.straight(2, 3) && recalled.dwell(2, 3, 1) == 1152
            && recalled.rate(2, 3) == 3 && recalled.loopTicks(2, 3) == 288,
            "per-head timing choice and raw capture persist");

        Pattern freshMix = new Pattern();
        for (int g = 0; g < Pattern.GROUPS; ++g)
            check(freshMix.pan(g) == 0 && freshMix.level(g) == 100, "new strips start centered at unity");

        Map<String, Object> oldRhythm = new HashMap<>();
        ByteBuffer oldDrums = ByteBuffer.allocate(Pattern.VOICE_BASE * 4);
        rhythm.setGroup(1, 0, 5);
        rhythm.values[Pattern.DRUM_NOTE_BASE + 1] = 56;
        rhythm.values[Pattern.DRUM_NOTE_BASE + 3] = 46;
        for (int i = 0; i < Pattern.VOICE_BASE; ++i) oldDrums.putInt(rhythm.values[i]);
        oldRhythm.put("values.16.rhythm", Base64.getEncoder().encodeToString(oldDrums.array()));
        Pattern upgraded = new Pattern(store(oldRhythm));
        check(upgraded.drumNote(1) == 56 && upgraded.drumNote(3) == 36,
            "0.2.2 explicit note remaps follow the active engine and legacy defaults use the new GM map");
        check(upgraded.pan(0) == 0 && upgraded.pan(2) == 26 && upgraded.level(0) == 23,
            "older patterns retain their level and original stereo balance");
        Map<String, Object> oldMix = new HashMap<>();
        ByteBuffer mix = ByteBuffer.allocate(Pattern.DRUM_BASE * 4);
        for (int i = 0; i < Pattern.DRUM_BASE; ++i) mix.putInt(rhythm.values[i]);
        oldMix.put("values.16.mix", Base64.getEncoder().encodeToString(mix.array()));
        Pattern from031 = new Pattern(store(oldMix));
        check(from031.drumNote(0) == 58 && from031.pan(0) == -81 && !from031.straight(2, 3)
            && from031.voice(0, 0, VoicePatch.SWEEP) == VoicePatch.DEFAULTS[0][VoicePatch.SWEEP],
            "0.3.1 patches and per-head modes survive new synthesis defaults");
        rhythm.set(3, 31, Burst.FIRST_FX + 1);
        rhythm.values[rhythm.burst(1) + 4] = 327;
        Pattern archived = Pattern.fromSnapshot(reopened, rhythm.snapshot());
        check(archived.value(3, 31) == Burst.FIRST_FX + 1 && archived.values[archived.burst(1) + 4] == 327
            && archived.locked(0, 63) && archived.rate(2, 3) == 3, "pattern snapshot includes Burst data, locks and rates");
        check(upgraded.mutedGroups() == 0 && upgraded.soloedGroups() == 0, "old patterns start with an open mixer");
        rhythm.toggleMute(0);
        rhythm.toggleSolo(0);
        rhythm.toggleSolo(1);
        check(!rhythm.heardInMix(0) && rhythm.soloed(1) && !rhythm.heardInMix(2),
            "a solo group set still honors individual mutes");
        archived.useKit(rhythm);
        check(archived.muted(0) && archived.soloedGroups() == 3, "loading a pattern carries the active kit mix");
        rhythm.save(store(recent));
        Pattern savedMix = new Pattern(store(recent));
        check(savedMix.muted(0) && savedMix.soloedGroups() == 0, "mutes persist and solos are cleared on reopen");
        rhythm.setSynth(0, VoicePatch.RESON);
        rhythm.setVoice(0, 0, VoicePatch.RING, 678);
        rhythm.setVoice(0, 0, VoicePatch.BANK, 7);
        rhythm.save(store(recent));
        Pattern synth = new Pattern(store(recent));
        check(synth.synth(0) == VoicePatch.RESON && synth.voice(0, 0, VoicePatch.RING) == 678
            && synth.voice(0, 0, VoicePatch.BANK) == 7 && synth.drumNote(0) == 58,
            "synthesis selection and separate edits persist alongside MIDI assignment");
        Pattern archivedSynth = Pattern.fromSnapshot(reopened, synth.snapshot());
        archived.useKit(archivedSynth);
        check(archived.synth(0) == VoicePatch.RESON && archived.voice(0, 0, VoicePatch.RING) == 678
            && archived.value(3, 31) == Burst.FIRST_FX + 1, "a recalled kit applies its synthesis to a saved pattern");

        byte[] newest = Base64.getDecoder().decode(synth.snapshot());
        int prefix = Pattern.SYNTH_BASE * 4, suffix = Pattern.WORDS * 4;
        ByteBuffer v050 = ByteBuffer.allocate(prefix + newest.length - suffix);
        v050.put(newest, 0, prefix).put(newest, suffix, newest.length - suffix);
        Pattern oldPack = Pattern.fromSnapshot(synth, Base64.getEncoder().encodeToString(v050.array()));
        check(oldPack.synth(0) == VoicePatch.FM && oldPack.voice(0, 0, VoicePatch.RING) == VoicePatch.defaultFor(0, VoicePatch.RING)
            && oldPack.drumNote(0) == 58 && oldPack.locked(0, 63), "an older pack recalls FM and the original state");
        Map<String, Object> prevState = new HashMap<>();
        prevState.put("values.16.synth", Base64.getEncoder().encodeToString(java.util.Arrays.copyOf(newest, prefix)));
        Pattern oldWorkspace = new Pattern(store(prevState));
        check(oldWorkspace.synth(0) == VoicePatch.FM && oldWorkspace.drumNote(0) == 58
            && oldWorkspace.value(3, 31) == Burst.FIRST_FX + 1, "0.5.0 working state retains hits and MIDI routing");

        Pattern cells = new Pattern(reopened);
        cells.setGroup(0, 0, Pattern.SLICE_MODEL);
        cells.setGroup(1, 0, Pattern.SLICE_MODEL);
        cells.setGroup(0, 4, Pattern.SLICE_MODE);
        cells.setGroup(1, 4, Pattern.SLICE_MODE);
        cells.setGate(0, true);
        cells.setSlice(0, 0, 127);
        cells.setSlice(1, 0, 1);
        cells.setVoiceLock(0, 0, VoicePatch.CUTOFF, 1200);
        cells.setVoiceLock(0, 0, VoicePatch.AMOUNT, -25);
        cells.setVoiceLock(1, 0, VoicePatch.CUTOFF, 2000);
        cells.setVoiceLock(0, 255, VoicePatch.CUTOFF, 680);
        cells.setVoiceLock(0, 0, VoicePatch.AMOUNT, Pattern.NO_LOCK);
        cells.toggleLocksBypass();
        cells.setGridSize(8);
        cells.record(0, 0, new int[]{0, 255, 17}, time, 3, 27);
        Pattern decoded = Pattern.fromSnapshot(reopened, cells.snapshot());
        check(decoded.gridSize() == 8 && decoded.activeVisits(0, 0, null) == 2
            && decoded.pathCell(0, 0, 1) == 255, "8x8 restricts playback without dropping the outer path");
        check(decoded.label(0, 0, 0).equals("S128") && decoded.label(0, 0, 1).equals("S02"),
            "direct slices display an independent value for each head");
        check(decoded.locksBypassed() && decoded.voiceLock(0, 0, VoicePatch.CUTOFF) == 1200
            && decoded.voiceLock(0, 0, VoicePatch.AMOUNT) == Pattern.NO_LOCK
            && decoded.voiceLock(1, 0, VoicePatch.CUTOFF) == 2000, "scoped locks, clear and bypass survive recall");
        decoded.useKit(reopened);
        check(decoded.slice(0, 0) == 127 && decoded.voiceLock(0, 255, VoicePatch.CUTOFF) == 680,
            "sharing a kit retains a pattern's slice assignments and outer locks");
        decoded.setGridSize(16);
        check(decoded.activeVisits(0, 0, null) == 3, "16x16 restores the outer visit");
        byte[] previous = new byte[Pattern.SLICE_BASE * 4 + newest.length - suffix];
        System.arraycopy(newest, 0, previous, 0, Pattern.SLICE_BASE * 4);
        System.arraycopy(newest, suffix, previous, Pattern.SLICE_BASE * 4, newest.length - suffix);
        Pattern priorPack = Pattern.fromSnapshot(cells, Base64.getEncoder().encodeToString(previous));
        check(priorPack.gridSize() == 16 && priorPack.slice(0, 0) == 0
            && priorPack.voiceLock(0, 0, VoicePatch.CUTOFF) == Pattern.NO_LOCK,
            "previous packs open at 16x16 with no extra assignments");
        Pattern phrase = new Pattern(cells);
        phrase.setVoiceLock(2, 101, VoicePatch.WEAVE_PHASE, 78);
        phrase.setGroup(2, 0, Pattern.WEAVE_MODEL);
        phrase.setVoice(2, Pattern.WEAVE_MODEL, VoicePatch.WEAVE_LENGTH, 2700);
        Pattern restoredPhrase = Pattern.fromSnapshot(new Pattern(), phrase.snapshot());
        Pattern restoredKit = Pattern.fromKit(new Pattern(), phrase.kitSnapshot());
        check(restoredPhrase.voiceLock(2, 101, VoicePatch.WEAVE_PHASE) == 78
            && restoredKit.group(2, 0) == Pattern.WEAVE_MODEL
            && restoredKit.voice(2, Pattern.WEAVE_MODEL, VoicePatch.WEAVE_LENGTH) == 2700,
            "sample engines retain their highest lock field and their kit parameters");

        int legacyCell = 2 * Pattern.CELLS + 101;
        Pattern prePhrase = new Pattern();
        prePhrase.values[Pattern.LOCK_COUNT] = 1;
        prePhrase.values[Pattern.LOCK_BASE] = legacyCell * VoicePatch.CUT_ORDER + VoicePatch.CUTOFF;
        prePhrase.values[Pattern.LOCK_BASE + 1] = 2345;
        byte[] encoded = Base64.getDecoder().decode(prePhrase.snapshot());
        int oldSize = Pattern.PHRASE_BASE * Integer.BYTES, newSize = Pattern.WORDS * Integer.BYTES;
        byte[] oldSnapshot = new byte[oldSize + encoded.length - newSize];
        System.arraycopy(encoded, 0, oldSnapshot, 0, oldSize);
        System.arraycopy(encoded, newSize, oldSnapshot, oldSize, encoded.length - newSize);
        Map<String, Object> prefs = new HashMap<>();
        prefs.put("values.16.duckfx", Base64.getEncoder().encodeToString(java.util.Arrays.copyOf(encoded, oldSize)));
        check(Pattern.fromSnapshot(phrase, Base64.getEncoder().encodeToString(oldSnapshot))
            .voiceLock(2, 101, VoicePatch.CUTOFF) == 2345
            && new Pattern(store(prefs)).voiceLock(2, 101, VoicePatch.CUTOFF) == 2345,
            "older saved patterns and workspaces migrate lock keys on nonzero cells and heads");
        int phraseSize = Pattern.V021_WORDS * Integer.BYTES;
        byte[] phraseBytes = Base64.getDecoder().decode(phrase.snapshot());
        ByteBuffer.wrap(phraseBytes).putInt(Pattern.LOCK_BASE * Integer.BYTES,
            legacyCell * VoicePatch.NOISE_TYPE + VoicePatch.WEAVE_PHASE).putInt(Pattern.LOCK_COUNT * Integer.BYTES, 1)
            .putInt((Pattern.LOCK_BASE + 1) * Integer.BYTES, 78);
        byte[] priorPhrase = new byte[phraseSize + phraseBytes.length - newSize];
        System.arraycopy(phraseBytes, 0, priorPhrase, 0, phraseSize);
        System.arraycopy(phraseBytes, newSize, priorPhrase, phraseSize, phraseBytes.length - newSize);
        byte[] phraseKit = Base64.getDecoder().decode(phrase.kitSnapshot());
        int laterKitWords = Pattern.TIMING_PATHS - Pattern.V021_WORDS + Pattern.WORDS - Pattern.ATTACK_CURVES;
        int payload = phraseKit.length - laterKitWords * Integer.BYTES;
        byte[] priorKit = java.util.Arrays.copyOf(phraseKit, payload);
        System.arraycopy(phraseKit, phraseKit.length - 4, priorKit, payload - 4, 4);
        prefs.clear();
        prefs.put("values.16.samplefx", Base64.getEncoder().encodeToString(java.util.Arrays.copyOf(phraseBytes, phraseSize)));
        check(Pattern.fromSnapshot(new Pattern(), Base64.getEncoder().encodeToString(priorPhrase))
            .voiceLock(2, 101, VoicePatch.WEAVE_PHASE) == 78
            && new Pattern(store(prefs)).voiceLock(2, 101, VoicePatch.WEAVE_PHASE) == 78
            && Pattern.fromKit(new Pattern(), Base64.getEncoder().encodeToString(priorKit))
                .voice(2, Pattern.WEAVE_MODEL, VoicePatch.WEAVE_LENGTH) == 2700,
            "0.21.0 workspaces, patterns and kits retain fields on later heads");

        phrase.setGroup(2, 0, VoicePatch.NOISE_MODEL);
        phrase.setVoice(2, VoicePatch.NOISE_MODEL, VoicePatch.NOISE_TYPE, 5);
        phrase.setVoice(2, 0, VoicePatch.GLITCH_LENGTH, 47);
        phrase.setVoiceLock(2, 101, VoicePatch.GLITCH_MODE, 2);
        phrase.set(3, 101, Pattern.GLITCH_FX);
        restoredPhrase = Pattern.fromSnapshot(new Pattern(), phrase.snapshot());
        restoredKit = Pattern.fromKit(new Pattern(), phrase.kitSnapshot());
        check(restoredPhrase.voiceLock(2, 101, VoicePatch.GLITCH_MODE) == 2
            && restoredPhrase.value(3, 101) == Pattern.GLITCH_FX
            && restoredKit.group(2, 0) == VoicePatch.NOISE_MODEL
            && restoredKit.voice(2, VoicePatch.NOISE_MODEL, VoicePatch.NOISE_TYPE) == 5
            && restoredKit.voice(2, 0, VoicePatch.GLITCH_LENGTH) == 47,
            "Glitch rows, high lock fields and new engine patches round-trip");
        System.out.println("TRKR grid migration, recall and rhythm fill checks passed");
    }
}
