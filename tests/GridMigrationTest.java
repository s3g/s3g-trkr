package com.s3g.trkr;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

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
        rhythm.cycleRate(2, 3);
        check(rhythm.loopTicks(2, 3) == 36, "the timeline follows the head rate");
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
            && recalled.loopTicks(2, 3) == 36,
            "per-head timing choice and raw capture persist");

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
            && archived.locked(0, 63) && archived.rate(2, 3) == 2, "pattern snapshot includes Burst data, locks and rates");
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
        int payload = phraseKit.length - (newSize - phraseSize);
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
