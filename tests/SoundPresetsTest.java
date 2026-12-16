package com.s3g.trkr;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

public final class SoundPresetsTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static boolean has(TonePages.Selection pages, int page, int field) {
        for (int current : pages.fields(page)) if (current == field) return true;
        return false;
    }

    private static void contextualPages() {
        Pattern pattern = new Pattern();
        TonePages.Selection pages = new TonePages.Selection();
        java.util.function.IntUnaryOperator voice = field -> pattern.voice(0, 0, field);
        pattern.editVoice(0, 0, FullTablePatch.POINTS, 123);
        pattern.editVoice(0, 0, FullTablePatch.TYPE, 2);
        pages.update(FullTablePatch.DEFINITION, voice);
        int drum = pages.advance(0, 1);
        check(pages.count() == 4 && pages.name(drum).equals("DRUM OSC")
            && pages.name(pages.advance(drum, 1)).equals("DRUM HIT"), "WT Drum skips Wave and Spline pages");
        check(!has(pages, 4, FullTablePatch.NOISE_DECAY), "zero noise hides its decay");
        pattern.editVoice(0, 0, FullTablePatch.NOISE, 40);
        pages.update(FullTablePatch.DEFINITION, voice);
        check(has(pages, 4, FullTablePatch.NOISE_DECAY), "adding noise restores its control");
        pattern.editVoice(0, 0, FullTablePatch.TYPE, 1);
        pages.update(FullTablePatch.DEFINITION, voice);
        check(pages.count() == 2 && pages.name(pages.advance(0, 1)).equals("SPLINE")
            && pages.page(drum) == 0 && pattern.voice(0, 0, FullTablePatch.POINTS) == 123,
            "a type change hides old pages and preserves their values");
        pattern.editVoice(0, 0, FullTablePatch.TYPE, 0);
        pages.update(FullTablePatch.DEFINITION, voice);
        check(pages.name(pages.advance(0, 1)).equals("WAVE") && !has(pages, 1, FullTablePatch.PULSE),
            "pulse width is hidden for sine");
        pattern.editVoice(0, 0, FullTablePatch.SHAPE, 3);
        pages.update(FullTablePatch.DEFINITION, voice);
        check(has(pages, 1, FullTablePatch.PULSE), "pulse width appears for square");

        int cell = 12;
        pattern.setVoiceLock(0, cell, FullTablePatch.MODEL, 1);
        java.util.function.IntUnaryOperator cellValue = field -> {
            int lock = pattern.voiceLock(0, cell, field);
            return lock == Pattern.NO_LOCK ? pattern.tableLockBase(0, 0, cell, field, voice.applyAsInt(field)) : lock;
        };
        pages.update(FullTablePatch.DEFINITION, cellValue);
        check(pages.name(pages.advance(0, 1)).equals("DRUM OSC") && has(pages, 4, FullTablePatch.NOISE_DECAY),
            "a locked Drum Start supplies the mode and recipe values used for visibility");
        pattern.setVoiceLock(0, cell, FullTablePatch.TYPE, 1);
        pages.update(FullTablePatch.DEFINITION, cellValue);
        check(pages.count() == 2 && !has(pages, 0, FullTablePatch.DECAY), "an explicit type lock overrides the recipe");
        pattern.setVoiceLock(0, cell, FullTablePatch.ART, 1);
        pages.update(FullTablePatch.DEFINITION, cellValue);
        check(has(pages, 0, FullTablePatch.DECAY), "an explicit articulation lock overrides the type default");

        java.util.function.IntUnaryOperator noise = field -> pattern.voice(0, VoicePatch.FULL_NOISE_MODEL, field);
        pages.update(FullNoisePatch.DEFINITION, noise);
        check(pages.count() == 10 && pages.name(pages.advance(1, 1)).equals("BANDS 1–4"),
            "the noise bank skips the Events page");
        pattern.setVoice(0, VoicePatch.FULL_NOISE_MODEL, FullNoisePatch.TYPE, 3);
        pages.update(FullNoisePatch.DEFINITION, noise);
        check(pages.count() == 2 && pages.name(pages.advance(0, 1)).equals("EVENTS") && pages.fields(2).length == 4,
            "Static shows only its event controls");
        pages.update(FullFmPatch.DEFINITION, voice);
        check(pages.count() == 3 && !has(pages, 3, FullFmPatch.ATTACK2), "two-operator Tone skips unused hit and operator controls");
        pattern.setVoice(0, 0, FullFmPatch.ALGORITHM, 1);
        pages.update(FullFmPatch.DEFINITION, voice);
        check(has(pages, 3, FullFmPatch.ATTACK2), "a second modulator exposes its envelope");

        pattern.setVoice(0, 0, FullResonPatch.DRIVE, 0);
        pages.update(FullResonPatch.DEFINITION, voice);
        check(pages.fields(3).length == 1 && has(pages, 3, FullResonPatch.DRIVE), "drive-dependent controls stay hidden when drive is zero");
        pattern.setVoice(0, 0, FullResonPatch.DRIVE, 10);
        pages.update(FullResonPatch.DEFINITION, voice);
        check(has(pages, 3, FullResonPatch.BIAS), "adding drive exposes its controls");
    }

    private static void grainRecall() {
        int model = Pattern.GRAIN_MODEL;
        Pattern source = new Pattern();
        source.setGroup(0, 0, model);
        source.setVoice(0, model, VoicePatch.GRAIN_SIZE, 450);
        source.setVoice(0, model, VoicePatch.PEAK_CUTOFF, 14300);
        TonePages.Selection pages = new TonePages.Selection();
        java.util.function.IntUnaryOperator value = field -> source.voice(0, model, field);
        pages.update(VoicePatch.enginePages(model, VoicePatch.FM), value);
        check(pages.count() == 6 && !has(pages, 3, GrainPatch.SCATTER) && !has(pages, 4, GrainPatch.AMOUNT),
            "Grains hides region, scatter and process controls until they apply");
        source.setVoice(0, model, GrainPatch.PROCESS, 4);
        source.setVoice(0, model, GrainPatch.TIMING, 1);
        source.setVoice(0, model, GrainPatch.REVERSE, 80);
        pages.update(GrainPatch.DEFINITION, value);
        check(pages.count() == 7 && has(pages, 3, GrainPatch.SCATTER) && has(pages, 4, GrainPatch.AMOUNT)
            && has(pages, 5, GrainPatch.REGIONS), "Sorter and Scatter expose their subcontrols");
        Pattern draft = new Pattern(source);
        draft.setCollisionEngine(0, model, VoicePatch.FM);
        draft.setCollisionVoice(0, GrainPatch.REVERSE, 40);
        source.copyCollision(0, draft);
        Pattern kit = Pattern.fromKit(new Pattern(), source.kitSnapshot());
        check(kit.voice(0, model, GrainPatch.REVERSE) == 80 && kit.collisionVoice(0, GrainPatch.REVERSE) == 40,
            "kit recall keeps the head and Collision grain settings independent");
        int reverse = VoicePatch.WORDS + GrainPatch.BASE_WORDS + GrainPatch.REVERSE - GrainPatch.FIRST;
        check(kit.collisionPreview(0, 0)[6 + reverse] == 40, "Collision audition packs the draft grain controls");

        int engine = SoundPresets.GRAINS;
        int[] patch = SoundPresets.patchWords(source, 0, engine, model, null);
        int type = 0, count = 8;
        SoundPresets.Preset preset = SoundPresets.userPreset("Grain Cloud", engine, type, count, model, patch);
        SoundPresets.apply(kit, 2, engine, type, preset);
        check(preset != null && kit.voice(2, model, GrainPatch.REVERSE) == 80 && kit.voice(2, model, VoicePatch.GRAIN_SIZE) == 450,
            "a named Grains preset restores the full patch on another head");
        int[] oldPatch = Arrays.copyOf(patch, VoicePatch.WORDS + GrainPatch.BASE_WORDS + 1);
        oldPatch[oldPatch.length - 1] = 14300;
        int[] migrated = SoundPresets.migrateSamplePreset(engine, oldPatch, true);
        check(migrated[reverse] == 0 && migrated[migrated.length - 1] == 14300, "older grain presets keep peak cutoff and gain default grain controls");

        int cell = 12;
        source.setVoiceLock(0, cell, VoicePatch.PEAK_CUTOFF, 11000);
        byte[] snapshot = Base64.getDecoder().decode(source.snapshot());
        int previousBytes = Pattern.GRAIN_PATCH_BASE * Integer.BYTES;
        int currentBytes = Pattern.WORDS * Integer.BYTES;
        ByteBuffer previous = ByteBuffer.allocate(previousBytes + snapshot.length - currentBytes);
        previous.put(snapshot, 0, previousBytes).put(snapshot, currentBytes, snapshot.length - currentBytes);
        previous.putInt(Pattern.LOCK_BASE * Integer.BYTES, cell * GrainPatch.FIRST + VoicePatch.PEAK_CUTOFF);
        Pattern old = Pattern.fromSnapshot(source, Base64.getEncoder().encodeToString(previous.array()));
        check(old.voiceLock(0, cell, VoicePatch.PEAK_CUTOFF) == 11000 && old.voice(0, model, GrainPatch.REVERSE) == 0,
            "older pattern snapshots migrate the lock stride and reset absent grain settings");
        source.setVoiceLock(0, cell, GrainPatch.REVERSE, 95);
        Pattern restored = Pattern.fromSnapshot(kit, source.snapshot());
        check(restored.voiceLock(0, cell, GrainPatch.REVERSE) == 95
            && restored.voiceLock(0, cell, VoicePatch.PEAK_CUTOFF) == 11000, "new snapshots keep both lock types");
    }

    private static void weaveRecall() {
        int model = Pattern.WEAVE_MODEL, engine = SoundPresets.WEAVE, cell = 83, head = 2;
        Pattern source = new Pattern();
        source.setGroup(head, 0, model);
        TonePages.Selection pages = new TonePages.Selection();
        java.util.function.IntUnaryOperator value = field -> source.voice(head, model, field);
        pages.update(VoicePatch.enginePages(model, VoicePatch.FM), value);
        check(pages.count() == 5 && has(pages, 1, VoicePatch.WEAVE_EDGE) && !has(pages, 2, WeavePatch.BIAS),
            "the default Plateau shows Edge while zero spray hides Bias");
        source.setVoice(head, model, WeavePatch.SHAPE, 1);
        source.setVoice(head, model, WeavePatch.SPRAY, 50);
        source.setVoice(head, model, WeavePatch.REVERSE, 75);
        pages.update(WeavePatch.DEFINITION, value);
        check(!has(pages, 1, VoicePatch.WEAVE_EDGE) && has(pages, 2, WeavePatch.BIAS),
            "Hann hides Edge and positive spray exposes Bias");

        Pattern draft = new Pattern(source);
        draft.setCollisionEngine(head, model, VoicePatch.FM);
        draft.setCollisionVoice(head, WeavePatch.REVERSE, 20);
        source.copyCollision(head, draft);
        Pattern kit = Pattern.fromKit(new Pattern(), source.kitSnapshot());
        int baseWords = VoicePatch.phraseFields(model).length;
        int reverse = VoicePatch.WORDS + baseWords + WeavePatch.REVERSE - WeavePatch.FIRST;
        check(kit.voice(head, model, WeavePatch.REVERSE) == 75
            && kit.collisionPreview(head, 0)[6 + reverse] == 20, "kit recall and Collision audition keep separate Weave controls");
        int[] patch = SoundPresets.patchWords(source, head, engine, model, null);
        SoundPresets.Preset saved = SoundPresets.userPreset("Test Weave", engine, 0, 8, model, patch);
        check(saved != null, "a complete Weave patch can be saved as a preset");
        SoundPresets.apply(kit, 0, engine, 0, saved);
        check(kit.voice(0, model, WeavePatch.REVERSE) == 75, "a Weave preset brings its motion to another head");
        int[] old = Arrays.copyOf(patch, VoicePatch.WORDS + VoicePatch.SYNTH_WORDS + 1);
        old[old.length - 1] = 14500;
        int[] migrated = SoundPresets.migrateSamplePreset(engine, old, true);
        check(migrated[reverse] == 0 && migrated[migrated.length - 1] == 14500, "old Weave presets gain their defaults and retain peak cutoff");

        source.setVoice(head, Pattern.GRAIN_MODEL, GrainPatch.REVERSE, 12);
        source.setVoiceLock(head, cell, GrainPatch.REVERSE, 42);
        byte[] raw = Base64.getDecoder().decode(source.snapshot());
        int previousBytes = Pattern.WEAVE_PATCH_BASE * Integer.BYTES, currentBytes = Pattern.WORDS * Integer.BYTES;
        int oldKey = (head * Pattern.CELLS + cell) * WeavePatch.FIRST + GrainPatch.REVERSE;
        ByteBuffer previous = ByteBuffer.allocate(previousBytes + raw.length - currentBytes);
        previous.put(raw, 0, previousBytes).put(raw, currentBytes, raw.length - currentBytes);
        previous.putInt(Pattern.LOCK_BASE * Integer.BYTES, oldKey);
        Pattern restored = Pattern.fromSnapshot(source, Base64.getEncoder().encodeToString(previous.array()));
        check(restored.voiceLock(head, cell, GrainPatch.REVERSE) == 42
            && restored.voice(head, Pattern.GRAIN_MODEL, GrainPatch.REVERSE) == 12
            && restored.voice(head, model, WeavePatch.REVERSE) == 0, "a Grains-era project retains its patch and migrated cell lock");
        HashMap<String, Object> prefs = new HashMap<>();
        prefs.put("values.16.grains", Base64.getEncoder().encodeToString(Arrays.copyOf(previous.array(), previousBytes)));
        Pattern working = new Pattern(GridMigrationTest.store(prefs));
        check(working.voiceLock(head, cell, GrainPatch.REVERSE) == 42, "the working pattern migrates from the previous preferences key");
        source.setVoiceLock(head, cell, WeavePatch.REVERSE, 95);
        check(Pattern.fromSnapshot(kit, source.snapshot()).voiceLock(head, cell, WeavePatch.REVERSE) == 95,
            "new Weave locks survive pattern recall");
    }

    private static void expandedSampleRecall() {
        TonePages.Selection selection = new TonePages.Selection();
        for (int model : new int[]{SamplePatch.SLICE, SamplePatch.CUT, SamplePatch.TEXTURE}) {
            TonePages tone = SamplePatch.pages(model);
            int map = SamplePatch.regionSourceField(model), regions = SamplePatch.regionCountField(model);
            int page = tone.names.length - 1;
            int[] cueFields = selection.update(tone, field -> field == map ? SamplePatch.MAP_WAV_CUES : 0).fields(page);
            check(cueFields[0] == map && Arrays.stream(cueFields).noneMatch(field -> field == regions),
                "WAV cues have no editable region count for model " + model);
            int[] transientFields = selection.update(tone, field -> field == map ? SamplePatch.MAP_TRANSIENTS : 0).fields(page);
            check(Arrays.equals(cueFields, transientFields), "detected and embedded maps both have a read-only count");
            int[] equalFields = selection.update(tone, field -> field == map ? 1 : 0).fields(page);
            check(equalFields.length == cueFields.length + 1 && Arrays.stream(equalFields).anyMatch(field -> field == regions),
                "switching back to Equal restores the region count control for model " + model);
        }

        int[] engines = {SoundPresets.SAMPLE, SoundPresets.SLICE, SoundPresets.CUT_UPS, SoundPresets.TEXTURE, SoundPresets.WAVESETS};
        int[] fields = {SamplePatch.PLAY, SamplePatch.SLICE_PLAY, SamplePatch.CUT_CLOCK, SamplePatch.TEX_SUB_HZ, SamplePatch.WAVE_PROCESS};
        Pattern pattern = new Pattern();
        for (int i = 0; i < engines.length; ++i) {
            int engine = engines[i], field = fields[i], model = SoundPresets.model(engine, 0);
            int[] params = SamplePatch.fields(model);
            check(params != null && SamplePatch.pages(model).fields.length > 0, "the sample engine has editable pages");
            pattern.setGroup(0, 0, model);
            pattern.setVoice(0, model, field, 2);
            pattern.setVoiceLock(0, i, field, 1);
            pattern.setCollisionEngine(0, model, VoicePatch.FM);
            pattern.setCollisionVoice(0, field, 1);
            int offset = 0;
            while (params[offset] != field) ++offset;
            check(pattern.collisionPreview(0, 0)[6 + VoicePatch.WORDS + offset] == 1, "Collision auditions carry the engine patch");
            int[] patch = SoundPresets.patchWords(pattern, 0, engine, model, null);
            SoundPresets.Preset preset = SoundPresets.userPreset("Saved sample engine", engine, 0,
                SoundPresets.usesRegions(engine) ? 8 : 0, model, patch);
            check(preset != null, "each sample engine has a complete preset format");
            SoundPresets.apply(pattern, 1, engine, 0, preset);
            check(pattern.voice(1, model, field) == 2, "preset recall restores the engine-specific control");
        }
        Pattern saved = Pattern.fromSnapshot(new Pattern(), pattern.snapshot());
        Pattern kit = Pattern.fromKit(new Pattern(), pattern.kitSnapshot());
        for (int i = 0; i < fields.length; ++i) {
            check(saved.voiceLock(0, i, fields[i]) == 1, "sample-engine cell locks survive snapshot recall");
            check(kit.voice(1, SoundPresets.model(engines[i], 0), fields[i]) == 2, "sample engine controls survive a kit round-trip");
        }

        Pattern weaveEra = new Pattern();
        int head = 3, cell = 64;
        weaveEra.setVoice(head, Pattern.WEAVE_MODEL, WeavePatch.REVERSE, 53);
        weaveEra.setVoiceLock(head, cell, WeavePatch.REVERSE, 77);
        byte[] working = Base64.getDecoder().decode(weaveEra.snapshot());
        int oldBytes = Pattern.SAMPLE_ENGINE_BASE * Integer.BYTES;
        int newBytes = Pattern.WORDS * Integer.BYTES;
        ByteBuffer old = ByteBuffer.allocate(oldBytes + working.length - newBytes);
        old.put(working, 0, oldBytes).put(working, newBytes, working.length - newBytes);
        int key = (head * Pattern.CELLS + cell) * SamplePatch.FIRST + WeavePatch.REVERSE;
        old.putInt(Pattern.LOCK_BASE * Integer.BYTES, key);
        Pattern recalled = Pattern.fromSnapshot(new Pattern(), Base64.getEncoder().encodeToString(old.array()));
        check(recalled.voice(head, Pattern.WEAVE_MODEL, WeavePatch.REVERSE) == 53
            && recalled.voiceLock(head, cell, WeavePatch.REVERSE) == 77
            && recalled.voice(head, SamplePatch.SAMPLE, SamplePatch.FIELD) == 100,
            "previous projects keep Weave and its locks while new engine fields receive defaults");
    }

    private static void bankEngineFilters() {
        int[][] expected = {
            {SoundPresets.FM_FULL_ENGINE, VoicePatch.FM, SoundPresets.NOISE_FULL_ENGINE, SoundPresets.NOISE_ENGINE,
                SoundPresets.RESON_FULL_ENGINE, VoicePatch.RESON, SoundPresets.TABLE_FULL_ENGINE, VoicePatch.TABLE,
                MembraneKickPatch.ID, MediumPatch.ID},
            {SoundPresets.SAMPLE, SoundPresets.SLICE},
            {SoundPresets.FM_FULL_ENGINE, SoundPresets.RESON_FULL_ENGINE, SoundPresets.TABLE_FULL_ENGINE,
                SoundPresets.NOISE_FULL_ENGINE, SoundPresets.LOWFORM_ENGINE, ScannedPatch.ID}
        };
        Pattern source = new Pattern();
        source.pin(0, 0, 21, Pattern.PPQN);
        source.setGate(21, true);
        for (int i = 0; i < expected.length; ++i) {
            TrkrBanks.Mode mode = TrkrBanks.Mode.values()[i];
            Set<Integer> allowed = new HashSet<>();
            for (int engine : expected[i]) allowed.add(engine);
            Pattern draft = new Pattern(source);
            SoundBrowser browser = new SoundBrowser(draft, 0, false, 0, false, SoundPresets::options, mode);
            Set<Integer> options = new HashSet<>();
            for (int slot = 0; slot < browser.engineCount(); ++slot) options.add(browser.offeredEngine(slot));
            check(options.equals(allowed) && allowed.contains(browser.engine), mode + " exposes only the assigned engine family");
            browser.toggleEnginePicker();
            for (int step = 0; step < browser.engineCount(); ++step) {
                browser.cycleEngine(1);
                check(allowed.contains(browser.engineFocus()), mode + " controller cycling remains in its engine family");
            }
            int before = browser.engine;
            check(!browser.selectEngine(i == 1 ? VoicePatch.FM : SoundPresets.SAMPLE) && browser.engine == before,
                mode + " rejects a direct selection outside the engine family");
            mode.fit(draft);
            check(mode.accepts(draft) && draft.pathCell(0, 0, 0) == 21 && draft.gate(21),
                mode + " defaults leave the lane's sequence intact");
            for (int lane = 0; lane < Pattern.GROUPS; ++lane)
                check(mode.offers(SoundPresets.engine(draft.collisionModel(lane), draft.collisionSynth(lane))),
                    mode + " has a compatible collision default");
        }
        Pattern legacy = new Pattern();
        legacy.setGroup(0, 0, MotionPatch.MODEL);
        SoundBrowser saved = new SoundBrowser(legacy, 0, false, 0, false, SoundPresets::options, TrkrBanks.Mode.SAMPLE);
        check(saved.engine == SoundPresets.MOTION_ENGINE && saved.engineCount() == 3,
            "an assigned older sample engine can still be auditioned and edited");
        check(!TrkrBanks.Mode.MIDI_CC.offers(VoicePatch.FM), "MIDI CC has no audio engine picker");
    }

    private static void restoredBrowserCategories() {
        Pattern pattern = new Pattern();
        int head = 2;
        int model = pattern.group(head, 0);
        int category = SoundPresets.type(pattern, head, SoundPresets.engine(pattern, head), false);
        check(category == 2, "hat patch carries the third percussion category");
        SoundBrowser browser = new SoundBrowser(pattern, head, false, category, true,
            SynthPresets::options, TrkrBanks.Mode.SYNTH);
        check(browser.engine == SoundPresets.FM_FULL_ENGINE && browser.type() == 0 && browser.selected() != null,
            "a percussion lane recalled under SYNTH opens on the first playable Bass preset");
        for (int i = 0; i < browser.engineCount(); ++i) {
            browser.selectEngine(browser.offeredEngine(i));
            check(browser.type() == 0, "each offered synth starts in Bass");
            check(browser.selectType(1) && browser.selected() != null, "Pad selection and audition target exist");
            check(!browser.selectType(2) && !browser.selectType(-1) && browser.type() == 1,
                "out-of-range category inputs preserve the selection");
        }
        check(pattern.group(head, 0) == model && pattern.synth(head) == VoicePatch.FM,
            "browsing preserves the restored lane assignment");
        SoundPresets.apply(pattern, head, ScannedPatch.ID, 1, SynthPresets.options(ScannedPatch.ID, 1)[0]);
        browser = new SoundBrowser(pattern, head, false, 1, true, SynthPresets::options, TrkrBanks.Mode.SYNTH);
        check(browser.type() == 1 && browser.selected() == null && browser.types()[1].equals("Pad"),
            "reopening a supported melodic Pad keeps its category and stored sound");
    }

    private static void melodicLibrary() {
        int[] engines = {SoundPresets.FM_FULL_ENGINE, SoundPresets.LOWFORM_ENGINE, SoundPresets.NOISE_FULL_ENGINE,
            SoundPresets.RESON_FULL_ENGINE, SoundPresets.TABLE_FULL_ENGINE};
        Pattern pattern = new Pattern();
        TrkrBanks.Mode.SYNTH.fit(pattern);
        SoundBrowser browser = new SoundBrowser(pattern, 0, false, 0, false, SynthPresets::options, TrkrBanks.Mode.SYNTH);
        check(java.util.Arrays.equals(browser.types(), new String[]{"Bass", "Pad"}), "SYNTH has melodic categories");
        for (int engine : engines) {
            for (int category = 0; category < 2; ++category) {
                for (SoundPresets.Preset preset : SynthPresets.options(engine, category)) {
                    SoundPresets.apply(pattern, 0, engine, category, preset);
                    int model = pattern.group(0, 0);
                    int attack = pattern.voice(0, model, VoicePatch.ATTACK);
                    check(attack == (category == 0 ? 8 : 440), "melodic preset keeps its ROUT envelope");
                    int[] words = SoundPresets.patchWords(pattern, 0, engine, model, preset);
                    check(SoundPresets.userPreset(preset.name, engine, category, 0, model, words) != null,
                        "melodic factory values validate on the matching TRKR engine: " + preset.name);
                }
            }
        }
        browser.selectEngine(SoundPresets.TABLE_FULL_ENGINE);
        browser.selectType(1);
        check(browser.rows() == 2 && browser.selected().name.equals("Table Spline Drift"), "a new engine lists only Pad patches");
    }

    private static void attackCurves() {
        int lane = 2, cell = 31, model = 0;
        Pattern project = new Pattern();
        project.setGroup(lane, 0, model);
        project.setVoice(lane, model, VoicePatch.AMP_CURVE, 75);
        project.setVoice(lane, model, VoicePatch.FILTER_CURVE, -40);
        project.setCollisionVoice(lane, VoicePatch.AMP_CURVE, -35);
        project.setVoiceLock(lane, cell, VoicePatch.FILTER_CURVE, 25);
        Pattern kit = Pattern.fromKit(new Pattern(), project.kitSnapshot());
        Pattern recalled = Pattern.fromSnapshot(new Pattern(), project.snapshot());
        check(kit.voice(lane, model, VoicePatch.AMP_CURVE) == 75 && kit.collisionVoice(lane, VoicePatch.AMP_CURVE) == -35
            && recalled.voiceLock(lane, cell, VoicePatch.FILTER_CURVE) == 25, "kit, collision patch and cell recall distinct curves");
        Pattern other = new Pattern();
        other.copySound(0, project, lane);
        int[] words = SoundPresets.patchWords(other, 0, VoicePatch.FM, model, null);
        check(words[words.length - 3] == 75 && words[words.length - 2] == -40, "preset capture and sound clipboard preserve both curves");
        Pattern prior = new Pattern();
        prior.setVoiceLock(lane, cell, VoicePatch.CUTOFF, 987);
        byte[] bytes = Base64.getDecoder().decode(prior.snapshot());
        int oldBytes = Pattern.ATTACK_CURVES * Integer.BYTES, newBytes = Pattern.WORDS * Integer.BYTES;
        ByteBuffer older = ByteBuffer.allocate(bytes.length - newBytes + oldBytes);
        older.put(bytes, 0, oldBytes).put(bytes, newBytes, bytes.length - newBytes);
        older.putInt(Pattern.LOCK_BASE * Integer.BYTES, (lane * Pattern.CELLS + cell) * VoicePatch.AMP_CURVE + VoicePatch.CUTOFF);
        Pattern migrated = Pattern.fromSnapshot(project, Base64.getEncoder().encodeToString(older.array()));
        check(migrated.voiceLock(lane, cell, VoicePatch.CUTOFF) == 987
            && migrated.voice(lane, model, VoicePatch.AMP_CURVE) == 0
            && migrated.collisionVoice(lane, VoicePatch.AMP_CURVE) == 0, "0.24.3 uses linear curves and its original lock stride");
    }

    private static void previousPhysicalLayout() {
        Pattern source = new Pattern();
        source.setVoice(3, MotionPatch.MODEL, VoicePatch.AMP_CURVE, -35);
        source.setVoiceLock(3, 87, VoicePatch.FILTER_CURVE, 65);
        byte[] snapshot = Base64.getDecoder().decode(source.snapshot());
        int oldBytes = Pattern.V0248_WORDS * 4, newBytes = Pattern.WORDS * 4;
        ByteBuffer old = ByteBuffer.allocate(snapshot.length - newBytes + oldBytes);
        old.put(snapshot,0,oldBytes).put(snapshot,newBytes,snapshot.length-newBytes);
        old.putInt(Pattern.LOCK_BASE * 4, (3*Pattern.CELLS+87)*MembraneKickPatch.FIRST+VoicePatch.FILTER_CURVE);
        Pattern upgraded = Pattern.fromSnapshot(new Pattern(), Base64.getEncoder().encodeToString(old.array()));
        check(upgraded.voiceLock(3,87,VoicePatch.FILTER_CURVE)==65 &&
                upgraded.voice(3,MotionPatch.MODEL,VoicePatch.AMP_CURVE)==-35, "0.24.8 locks and attack curves migrate");
        byte[] kit = Base64.getDecoder().decode(source.kitSnapshot());
        ByteBuffer priorKit = ByteBuffer.allocate(kit.length-newBytes+oldBytes);
        priorKit.put(kit,0,priorKit.capacity()-4).put(kit,kit.length-4,4);
        Pattern sound=Pattern.fromKit(new Pattern(),Base64.getEncoder().encodeToString(priorKit.array()));
        check(sound.voice(3,MotionPatch.MODEL,VoicePatch.AMP_CURVE)==-35 &&
                sound.voice(3,MembraneKickPatch.ID,MembraneKickPatch.TUNE)==43,"0.24.8 kits keep their curves and initialize new engines");
    }

    public static void main(String[] args) {
        previousPhysicalLayout();
        attackCurves();
        restoredBrowserCategories();
        melodicLibrary();
        bankEngineFilters();
        contextualPages();
        grainRecall();
        weaveRecall();
        expandedSampleRecall();
        Pattern source = new Pattern(GridMigrationTest.store(new HashMap<>()));
        source.setGroup(0, 2, 3);
        source.setGroup(0, 3, 7);
        source.setVoice(0, 0, VoicePatch.NOTE, 61);
        source.setVoiceLock(0, 0, VoicePatch.CUTOFF, 2450);
        int[] original = source.values.clone();
        SoundBrowser browser = new SoundBrowser(source, 0, false, 0, false, SoundPresets::options);
        String[] orderedEngines = {"FM FULL", "FM LITE", "LOWFORM", "NOISE FULL", "NOISE LITE", "RESON FULL", "RESON LITE", "MEMBRANE KICK", "MEDIUM", "SCANNED", "WT FULL", "WT LITE",
            "CUT-UPS", "GRAINS", "MOTION", "ONESHOT", "SLICER", "TEXTURE", "WAVESETS", "WEAVE"};
        check(orderedEngines.length == SoundBrowser.ENGINE_COUNT && SoundBrowser.ENGINE_COUNT == SoundPresets.ENGINES.length,
            "the picker includes every engine");
        for (int i = 0; i < orderedEngines.length; ++i) {
            int id = SoundBrowser.engineAt(i);
            check(SoundPresets.ENGINES[id].equals(orderedEngines[i]) && SoundPresets.usesSample(id) == (i >= SoundBrowser.ENGINE_ROWS),
                "picker order and synth/sample grouping for " + orderedEngines[i]);
        }
        browser.selectEngine(VoicePatch.RESON);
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
            && browser.engine == SoundPresets.WAVESETS && browser.cursor == 0 && browser.scroll() == 0,
            "choosing an engine returns to its presets from the start");
        browser.cycleEngine(1);
        check(browser.engine == SoundPresets.WEAVE, "shoulder buttons follow the sorted picker order");
        browser.cycleEngine(1);
        check(browser.engine == SoundPresets.FM_FULL_ENGINE, "cycling past the last sample engine wraps to the first synth");
        check(Arrays.equals(original, source.values), "browsing leaves the working pattern untouched");

        Set<String> names = new HashSet<>();
        for (int engine = 0; engine < SoundPresets.ENGINES.length; ++engine) {
            for (int type = 0; type < SoundPresets.types(engine).length; ++type) {
                SoundPresets.Preset[] options = SoundPresets.options(engine, type);
                if (engine < MembraneKickPatch.ID)
                    check(options.length >= 5 && options[0].name.equals("Default"), "every original filter has Default and four choices");
                else check(options.length >= 4, "ported engine includes its ROUT factory patches");
                for (SoundPresets.Preset preset : options) {
                    if (preset != options[0] && (!SoundPresets.isFullEngine(engine) || type == 0))
                        check(names.add(preset.name), "unique preset " + preset.name);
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
        source.setVoice(0, 0, VoicePatch.PEAK_CUTOFF, 14300);
        int[] captured = SoundPresets.patchWords(source, 0, VoicePatch.RESON, 0, null);
        int perc = 6, misc = 7;
        SoundPresets.Preset user = SoundPresets.userPreset("Deep Pocket", VoicePatch.RESON, perc, 0, 0, captured);
        check(user != null, "an edited patch can be captured");
        Pattern target = new Pattern(GridMigrationTest.store(new HashMap<>()));
        int[] preview = SoundPresets.preview(target, 2, VoicePatch.RESON, perc, user, 0);
        check(preview[1] == 0 && preview[preview.length - 1] == 14300,
            "a reclassified preset previews with its original kick voicing and peak cutoff");
        SoundPresets.apply(target, 2, VoicePatch.RESON, perc, user);
        check(target.voice(2, 0, VoicePatch.ATTACK) == 129 && target.voice(2, 0, VoicePatch.RING) == 639
            && target.voice(2, 0, VoicePatch.PEAK_CUTOFF) == 14300,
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
        int fullFm = SoundPresets.FM_FULL_ENGINE;
        SoundPresets.apply(source, 0, fullFm, 0, SoundPresets.options(fullFm, 0)[3]);
        source.setVoice(0, 0, FullFmPatch.RATIO2, 14142);
        int[] capturedFm = SoundPresets.patchWords(source, 0, fullFm, 0, null);
        SoundPresets.Preset fm = SoundPresets.userPreset("Custom FM", fullFm, 0, 0, 0, capturedFm);
        check(fm != null && SoundPresets.preview(target, 3, fullFm, 0, fm, 0)[2] == VoicePatch.FULL_FM,
            "named FM patches retain the full synthesis type for audition");
        SoundPresets.apply(target, 3, fullFm, 0, fm);
        check(target.voice(3, 0, FullFmPatch.RATIO2) == 14142 && target.voice(3, 0, FullFmPatch.ALGORITHM) == 2,
            "a user preset restores all Full FM values and ratio precision on a different head");
        int fullNoise = SoundPresets.NOISE_FULL_ENGINE, noiseModel = VoicePatch.FULL_NOISE_MODEL;
        SoundPresets.apply(source, 0, fullNoise, 0, SoundPresets.options(fullNoise, 0)[1]);
        check(!SoundPresets.usesSample(fullNoise) && SoundPresets.engine(source, 0) == fullNoise
            && source.voice(0, noiseModel, FullNoisePatch.STYLE) == 2, "the browser loads NOISE FULL independently");
        source.editVoice(0, noiseModel, FullNoisePatch.LEVELS + 31, -21);
        int[] noiseWords = SoundPresets.patchWords(source, 0, fullNoise, noiseModel, null);
        SoundPresets.Preset noise = SoundPresets.userPreset("Wide bank", fullNoise, 0, 0, noiseModel, noiseWords);
        check(noise != null && SoundPresets.preview(target, 1, fullNoise, 0, noise, 0)[1] == noiseModel,
            "a NOISE FULL user preset auditions with its own model");
        SoundPresets.apply(target, 1, fullNoise, 0, noise);
        check(java.util.Arrays.equals(noiseWords, SoundPresets.patchWords(target, 1, fullNoise, noiseModel, null)),
            "NOISE FULL user presets round-trip all 88 parameters");
        System.out.println("TRKR sound browser filters, preset ranges, recall and routing passed");
    }
}
