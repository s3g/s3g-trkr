package com.s3g.trkr;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

public final class SoundPresetsTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        Pattern source = new Pattern(GridMigrationTest.store(new HashMap<>()));
        source.setGroup(0, 2, 3);
        source.setGroup(0, 3, 7);
        source.setVoice(0, 0, VoicePatch.NOTE, 61);
        source.setVoiceLock(0, 0, VoicePatch.CUTOFF, 2450);
        int[] original = source.values.clone();
        SoundBrowser browser = new SoundBrowser(source, 0, false);
        browser.cycleEngine(1);
        browser.move(1, 1);
        check(browser.engine == VoicePatch.RESON && browser.type() == 1 && browser.selected() != null,
            "engine, type and preset navigation");
        check(Arrays.equals(original, source.values), "browsing leaves the working pattern untouched");

        Set<String> names = new HashSet<>();
        for (int engine = 0; engine < SoundPresets.ENGINES.length; ++engine) {
            for (int type = 0; type < SoundPresets.types(engine).length; ++type) {
                SoundPresets.Preset[] options = SoundPresets.options(engine, type);
                check(options.length >= 3 && options[0].name.equals("Default"), "every filter has Default and choices");
                for (SoundPresets.Preset preset : options) {
                    if (preset != options[0]) check(names.add(preset.name), "unique preset " + preset.name);
                    Pattern copy = new Pattern(source);
                    SoundPresets.apply(copy, 0, engine, type, preset);
                    Pattern restored = Pattern.fromSnapshot(source, copy.snapshot());
                    check(SoundPresets.engine(restored, 0) == engine, "engine recall for " + preset.name);
                    check(SoundPresets.name(restored, 0, engine, type).equals(preset.name), "preset recall for " + preset.name);
                    check(restored.group(0, 2) == 3 && restored.group(0, 3) == 7
                        && restored.voice(0, 0, VoicePatch.NOTE) == 61
                        && restored.voiceLock(0, 0, VoicePatch.CUTOFF) == 2450
                        && restored.pathCell(0, 0, 0) == source.pathCell(0, 0, 0),
                        "a preset leaves routing, note overrides, paths and locks intact");
                    if (engine == SoundPresets.SLICE)
                        check(restored.slices(0), "a new Slice engine exposes direct slice addressing");
                }
            }
        }
        source.setVoice(0, 0, VoicePatch.ATTACK, 129);
        SoundPresets.apply(source, 0, VoicePatch.RESON, 0, null);
        check(source.voice(0, 0, VoicePatch.ATTACK) == 129
            && SoundPresets.name(source, 0, VoicePatch.RESON, 0).equals("Edited"),
            "keeping stored settings preserves custom parameter values");
        System.out.println("TRKR sound browser filters, preset ranges, recall and routing passed");
    }
}
