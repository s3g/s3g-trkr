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
        SoundBrowser browser = new SoundBrowser(source, 0, false, 0, false, SoundPresets::options);
        browser.cycleEngine(1);
        browser.move(1, 0);
        browser.move(0, 1);
        check(browser.engine == VoicePatch.RESON && browser.type() == 1 && browser.selected() != null,
            "engine, type and preset navigation");
        for (int i = 0; i < 10; ++i) browser.move(0, 1);
        check(browser.cursor == browser.rows() - 1 && browser.scroll() == browser.lastScroll(),
            "controller follows selection past the visible rows");
        browser.scrollTo(0);
        check(browser.cursor == browser.rows() - 1 && browser.scroll() == 0, "touch scrolling leaves selection alone");
        browser.selectType(0);
        check(browser.cursor == 0 && browser.scroll() == 0, "a new category starts at the top");
        SoundPresets.preview(source, 0, browser.engine, browser.type(), SoundPresets.options(browser.engine, browser.type())[2], 0);
        browser.toggleEnginePicker();
        check(browser.choosingEngine() && browser.engineFocus() == VoicePatch.RESON, "picker opens at the current engine");
        check(!browser.move(1, 0) && !browser.move(0, 1) && browser.engineFocus() == SoundPresets.WEAVE
            && browser.engine == VoicePatch.RESON, "picker navigation moves focus without changing or auditioning the engine");
        browser.toggleEnginePicker();
        check(!browser.choosingEngine() && browser.engine == VoicePatch.RESON, "closing the picker keeps the engine");
        browser.toggleEnginePicker();
        browser.move(1, 0);
        check(browser.selectEngine(browser.engineFocus()) && !browser.choosingEngine()
            && browser.engine == SoundPresets.GRAINS && browser.cursor == 0 && browser.scroll() == 0,
            "choosing an engine returns to its presets from the start");
        browser.cycleEngine(1);
        check(browser.engine == SoundPresets.WEAVE, "shoulder buttons still cycle engines in the browser");
        check(Arrays.equals(original, source.values), "browsing leaves the working pattern untouched");

        Set<String> names = new HashSet<>();
        for (int engine = 0; engine < SoundPresets.ENGINES.length; ++engine) {
            for (int type = 0; type < SoundPresets.types(engine).length; ++type) {
                SoundPresets.Preset[] options = SoundPresets.options(engine, type);
                check(options.length >= 5 && options[0].name.equals("Default"), "every filter has Default and four choices");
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
        source.setVoice(0, 0, VoicePatch.RING, 639);
        int[] captured = SoundPresets.patchWords(source, 0, VoicePatch.RESON, 0, null);
        int perc = 6, misc = 7;
        SoundPresets.Preset user = SoundPresets.userPreset("Deep Pocket", VoicePatch.RESON, perc, 0, 0, captured);
        check(user != null, "an edited patch can be captured");
        Pattern target = new Pattern(GridMigrationTest.store(new HashMap<>()));
        int[] preview = SoundPresets.preview(target, 2, VoicePatch.RESON, perc, user, 0);
        check(preview[1] == 0, "a reclassified preset previews with its original kick voicing");
        SoundPresets.apply(target, 2, VoicePatch.RESON, perc, user);
        check(target.voice(2, 0, VoicePatch.ATTACK) == 129 && target.voice(2, 0, VoicePatch.RING) == 639,
            "a named patch restores both envelope and HIT values on a different head");
        check(target.group(2, 0) == 0 && target.drumNote(2) == 36, "the destination category does not change the sound or GM default");
        check(target.voice(2, 0, VoicePatch.NOTE) == -1, "a user preset leaves the other head's MIDI note alone");
        SoundBrowser reclassified = new SoundBrowser(target, 2, false, 1, false, SoundPresets::options);
        check(reclassified.type() == 1 && reclassified.soundType() == 0,
            "Keep settings in the active Snare category retains the reclassified kick voicing");
        SoundPresets.apply(target, 2, VoicePatch.RESON, misc, null);
        check(target.group(2, 0) == 0 && target.voice(2, 0, VoicePatch.RING) == 639, "Keep settings in Misc keeps the current voicing");
        int[] slice = SoundPresets.patchWords(source, 0, SoundPresets.SLICE, Pattern.SLICE_MODEL, null);
        SoundPresets.Preset cuts = SoundPresets.userPreset("Eleven", SoundPresets.SLICE, 0, 11, Pattern.SLICE_MODEL, slice);
        check(cuts != null && SoundPresets.preview(source, 0, SoundPresets.SLICE, 0, cuts, 0)[4] == 11,
            "equal slicing uses a saved count even before applying the preset");
        System.out.println("TRKR sound browser filters, preset ranges, recall and routing passed");
    }
}
