package com.s3g.trkr;

import android.content.SharedPreferences;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Base64;
import java.util.Random;

final class Pattern {
    static final int COLS = 16, ROWS = 16, CELLS = COLS * ROWS, GROUPS = 4, PLANES = 4;
    static final int PPQN = 96, POINTS = 256, GROUP_BASE = 2 + PLANES * CELLS;
    private static final int STEP_TICKS = PPQN / 4, CAPTURE_TICKS = PPQN * 16;
    static final int GROUP_WORDS = 6, HEAD_BASE = GROUP_BASE + GROUPS * GROUP_WORDS;
    static final int HEAD_WORDS = 2 + POINTS * 2, GATE_BASE = HEAD_BASE + PLANES * GROUPS * HEAD_WORDS;
    static final int DRUM_NOTE_BASE = GATE_BASE + CELLS, VOICE_BASE = DRUM_NOTE_BASE + GROUPS;
    static final int PAN_BASE = VOICE_BASE + GROUPS * VoicePatch.LEGACY_ENGINES * VoicePatch.WORDS;
    static final int STRAIGHT = PAN_BASE + GROUPS, DRUM_BASE = STRAIGHT + 1;
    static final int BURST_BASE = DRUM_BASE + GROUPS * VoicePatch.SYNTHS * VoicePatch.DRUM_WORDS;
    static final int SYNTH_BASE = BURST_BASE + Burst.SLOTS * Burst.WORDS;
    static final int SYNTH_PATCH_BASE = SYNTH_BASE + GROUPS;
    static final int SLICE_BASE = SYNTH_PATCH_BASE + GROUPS * VoicePatch.SYNTHS * 2 * VoicePatch.SYNTH_WORDS;
    static final int GRID_SIZE = SLICE_BASE + GROUPS * CELLS;
    // Array indices are saved grid codes and must match gridSizesByCode in Engine.cpp.
    private static final int[] GRID_SIZES_BY_CODE = {COLS, 8, 12, 10, 14};
    static final int LOCK_BYPASS = GRID_SIZE + 1, LOCK_COUNT = LOCK_BYPASS + 1, LOCK_BASE = LOCK_COUNT + 1;
    private static final int LOCK_BYPASS_FLAG = 1, LOCK_GLIDE_ALL_FLAG = 2;
    static final int LOCK_CAPACITY = 1024, MIX_FX = LOCK_BASE + LOCK_CAPACITY * 2;
    static final int OLD_MIX_WORDS = MIX_FX + MixEffects.LEGACY_WORDS;
    static final int OLD_BUS_WORDS = MIX_FX + MixEffects.BUS_WORDS;
    static final int PHRASE_BASE = MIX_FX + MixEffects.WORDS;
    static final int PHRASE_PATCH_WORDS = VoicePatch.WORDS + VoicePatch.SYNTH_WORDS;
    static final int V021_WORDS = PHRASE_BASE + GROUPS * (VoicePatch.NOISE_MODEL - VoicePatch.LEGACY_ENGINES) * PHRASE_PATCH_WORDS;
    static final int GLITCH_BASE = V021_WORDS + GROUPS * (VoicePatch.FULL_NOISE_MODEL - VoicePatch.NOISE_MODEL) * PHRASE_PATCH_WORDS;
    static final int COLLISION_BASE = GLITCH_BASE + GROUPS * VoicePatch.GLITCH_FIELDS.length;
    static final int COLLISION_HEADER = 4, COLLISION_WORDS = COLLISION_HEADER + PHRASE_PATCH_WORDS;
    static final int COLLISION_PAIR_BASE = COLLISION_BASE + GROUPS * COLLISION_WORDS;
    static final int FULL_FM_BASE = COLLISION_PAIR_BASE + GROUPS * GROUPS;
    static final int COLLISION_FM_BASE = FULL_FM_BASE + GROUPS * VoicePatch.SYNTHS * FullFmPatch.COUNT;
    static final int FULL_RESON_BASE = COLLISION_FM_BASE + GROUPS * FullFmPatch.COUNT;
    static final int COLLISION_RESON_BASE = FULL_RESON_BASE + GROUPS * VoicePatch.SYNTHS * FullResonPatch.COUNT;
    static final int FULL_TABLE_BASE = COLLISION_RESON_BASE + GROUPS * FullResonPatch.COUNT;
    static final int COLLISION_TABLE_BASE = FULL_TABLE_BASE + GROUPS * VoicePatch.SYNTHS * FullTablePatch.COUNT;
    static final int FULL_NOISE_BASE = COLLISION_TABLE_BASE + GROUPS * FullTablePatch.COUNT;
    static final int COLLISION_NOISE_BASE = FULL_NOISE_BASE + GROUPS * (VoicePatch.WORDS + FullNoisePatch.COUNT);
    static final int FILTER_PEAK_BASE = COLLISION_NOISE_BASE + GROUPS * FullNoisePatch.COUNT;
    static final int COLLISION_PEAK_BASE = FILTER_PEAK_BASE + GROUPS * VoicePatch.LEGACY_MODEL_COUNT;
    static final int GRAIN_PATCH_BASE = COLLISION_PEAK_BASE + GROUPS;
    private static final int COLLISION_GRAIN_BASE = GRAIN_PATCH_BASE + GROUPS * GrainPatch.COUNT;
    static final int WEAVE_PATCH_BASE = COLLISION_GRAIN_BASE + GROUPS * GrainPatch.COUNT;
    private static final int COLLISION_WEAVE_BASE = WEAVE_PATCH_BASE + GROUPS * WeavePatch.COUNT;
    static final int SAMPLE_ENGINE_BASE = COLLISION_WEAVE_BASE + GROUPS * WeavePatch.COUNT;
    private static final int COLLISION_SAMPLE_ENGINE_BASE = SAMPLE_ENGINE_BASE + GROUPS * SamplePatch.COUNT;
    static final int LEGACY_XY = COLLISION_SAMPLE_ENGINE_BASE + GROUPS * SamplePatch.COUNT;
    // Keep the packed offsets for the engines after the retired pad.
    static final int LOWFORM = LEGACY_XY + 39;
    static final int LOWFORM_WORDS = VoicePatch.WORDS + 1 + LowformPatch.COUNT;
    private static final int COLLISION_LOWFORM = LOWFORM + GROUPS * LOWFORM_WORDS;
    private static final int MOTION = COLLISION_LOWFORM + GROUPS * LowformPatch.COUNT;
    static final int MOTION_WORDS = VoicePatch.WORDS + 1 + MotionPatch.COUNT;
    private static final int COLLISION_MOTION = MOTION + GROUPS * MOTION_WORDS;
    static final int LEGACY_XY_RETURN = COLLISION_MOTION + GROUPS * MotionPatch.COUNT;
    static final int MICROTIME = PLANES, SHEETS = PLANES + 1;
    static final int TIMING_PATHS = LEGACY_XY_RETURN + 1;
    static final int ATTACK_CURVES = TIMING_PATHS + GROUPS * HEAD_WORDS;
    private static final int COLLISION_CURVES = ATTACK_CURVES + 2 * GROUPS * (MotionPatch.MODEL + 1);
    static final int V0248_WORDS = COLLISION_CURVES + 2 * GROUPS;
    // Each new instrument keeps its envelope, peak, two curves, lane tone and collision tone together.
    private static final int PHYSICAL_STRIDE = VoicePatch.WORDS + 3 + 2 * MembraneKickPatch.COUNT;
    static final int WORDS = V0248_WORDS + 3 * GROUPS * PHYSICAL_STRIDE;
    private static int physicalBase(int model, int lane) {
        return V0248_WORDS + ((model - MembraneKickPatch.ID) * GROUPS + lane) * PHYSICAL_STRIDE;
    }
    static final int SLICE_MODEL = 7, CUT_MODEL = 8, TEXTURE_MODEL = 9, GRAIN_MODEL = GrainPatch.MODEL, WEAVE_MODEL = WeavePatch.MODEL, SLICE_MODE = 3;
    static boolean usesSample(int model) { return model >= VoicePatch.SYNTHS && model < MembraneKickPatch.ID && model != VoicePatch.NOISE_MODEL && model != VoicePatch.FULL_NOISE_MODEL && model != LowformPatch.MODEL; }
    static boolean usesRegions(int model) { return model >= SLICE_MODEL && usesSample(model); }
    static boolean hasEngineControls(int model) { return model >= 0 && model < VoicePatch.ENGINES; }
    static final int MASK_WORDS = CELLS / Long.SIZE, DISPLAY_STRIDE = MASK_WORDS + 2;
    static final int DISPLAY_HEADS = 1 + PLANES * DISPLAY_STRIDE + GROUPS;
    static final int DISPLAY_SONG = DISPLAY_HEADS + PLANES;
    static final int DISPLAY_WARP = DISPLAY_SONG + 1, DISPLAY_PEAK = DISPLAY_WARP + 1;
    static final int DISPLAY_RMS = DISPLAY_PEAK + 1, DISPLAY_DUCK = DISPLAY_RMS + 1;
    static final int DISPLAY_FILTER = DISPLAY_DUCK + 1, DISPLAY_FILTER_WORDS = 4;
    static final int DISPLAY_COLLISION = DISPLAY_FILTER + GROUPS * DISPLAY_FILTER_WORDS;
    static final int DISPLAY_AMP = DISPLAY_COLLISION + 1, DISPLAY_AMP_WORDS = 3;
    private static final int DISPLAY_TIMING = DISPLAY_AMP + GROUPS * DISPLAY_AMP_WORDS;
    static final int DISPLAY_BANK_PEAK = DISPLAY_TIMING + DISPLAY_STRIDE + 1;
    static final int DISPLAY_MODELS = DISPLAY_BANK_PEAK + 1, DISPLAY_GRID = DISPLAY_MODELS + 1;
    static final int GRID_HISTORY = 8, DISPLAY_WORDS = DISPLAY_GRID + GROUPS * GRID_HISTORY;

    static int displaySheet(int plane) { return plane == MICROTIME ? DISPLAY_TIMING : 1 + DISPLAY_STRIDE * plane; }
    static int displayVisits(int plane) { return plane == MICROTIME ? DISPLAY_TIMING + DISPLAY_STRIDE : DISPLAY_HEADS + plane; }

    static int envelopeDisplay(int group, boolean filter) {
        return filter ? DISPLAY_FILTER + group * DISPLAY_FILTER_WORDS : DISPLAY_AMP + group * DISPLAY_AMP_WORDS;
    }
    private static final int OLD_COLS = 6, OLD_CELLS = 30, OLD_HEAD_WORDS = 130;
    private static final int OLD_GROUP_BASE = 2 + PLANES * OLD_CELLS;
    private static final int OLD_HEAD_BASE = OLD_GROUP_BASE + GROUPS * GROUP_WORDS;
    private static final int OLD_WORDS = OLD_HEAD_BASE + PLANES * GROUPS * OLD_HEAD_WORDS;
    static final String[] PADS = {"A", "B", "X", "Y"};
    static final String[] MODELS = {"KICK", "SNARE", "HAT", "METAL", "TOM", "CLAP", "SAMPLE", "SLICE", "CUT-UPS", "TEXTURE", "GRAINS", "WEAVE", "NOISE LITE", "WAVESETS", "NOISE FULL", "LOWFORM", "MOTION", "MEMBRANE KICK", "MEDIUM", "SCANNED"};
    static final String[] ROLES = {"PITCH", "VELOCITY", "PROBABILITY", "REPEATS", "MICROTIME"};
    static final String[] OUTPUTS = {"INT", "MIDI", "BOTH"};
    static final String[] MODES = {"NOTE", "SPEED", "DRUM", "SLICE"};
    static final String[] FX = {"—", "REV", "RPT2", "RPT3", "CUT", "B01", "B02", "B03", "B04",
        "B05", "B06", "B07", "B08", "GLT"};
    static final int GLITCH_FX = Burst.FIRST_FX + Burst.SLOTS;
    static final String[] NOTES = {"C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B"};
    static final String[] SCALES = {
        "MINOR", "MAJOR", "MINOR PENTATONIC", "CHROMATIC", "MAJOR PENTATONIC",
        "DORIAN", "PHRYGIAN", "LYDIAN", "MIXOLYDIAN", "LOCRIAN",
        "HARMONIC MINOR", "MELODIC MINOR", "WHOLE TONE", "BLUES"
    };
    private static final int[][] SCALE_INTERVALS = {
        {0, 2, 3, 5, 7, 8, 10}, {0, 2, 4, 5, 7, 9, 11}, {0, 3, 5, 7, 10},
        {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11}, {0, 2, 4, 7, 9},
        {0, 2, 3, 5, 7, 9, 10}, {0, 1, 3, 5, 7, 8, 10}, {0, 2, 4, 6, 7, 9, 11},
        {0, 2, 4, 5, 7, 9, 10}, {0, 1, 3, 5, 6, 8, 10},
        {0, 2, 3, 5, 7, 8, 11}, {0, 2, 3, 5, 7, 9, 11}, {0, 2, 4, 6, 8, 10},
        {0, 3, 5, 6, 7, 10}
    };
    private static final int[][][] SCALE_PITCHES = scalePitches();
    enum PitchOrder { ASCENDING, DESCENDING, SHUFFLE }
    private static final int[] MAX = {127, 127, 100, FX.length - 1};
    private static final int[] KIT_RANGES = {GROUP_BASE, HEAD_BASE, VOICE_BASE, STRAIGHT,
        DRUM_BASE, BURST_BASE, SYNTH_BASE, SLICE_BASE, MIX_FX, TIMING_PATHS, ATTACK_CURVES, WORDS};
    private static final int LEGACY_KIT_WORDS = 1 + HEAD_BASE - GROUP_BASE + STRAIGHT - VOICE_BASE
        + BURST_BASE - DRUM_BASE + SLICE_BASE - SYNTH_BASE;
    private static final int KIT_WORDS = LEGACY_KIT_WORDS + TIMING_PATHS - MIX_FX + WORDS - ATTACK_CURVES;
    final int[] values = new int[WORDS];
    final long[][] locks = new long[PLANES][MASK_WORDS];
    final String[] warpRefs = new String[GROUPS + 1];
    int warpBypass;
    int pulses = 5, scale = 0, root = 0;
    int density = 50, bias = 0, rhythmPulses = 64;
    boolean noteNumbers, pathScope;
    private int mutes, solos;

    Pattern() {
        Arrays.fill(warpRefs, SongWarps.OFF);
        MixEffects.defaults(values, MIX_FX);
        setTempo(DEFAULT_BPM);
        values[1] = 1;
        values[STRAIGHT] = 0xffff;
        Burst.defaults(values, BURST_BASE);
        resetSynths();
        resetSamplePhrases();
        resetCollisions();
        resetExtendedTones();
        Arrays.fill(values, GATE_BASE, DRUM_NOTE_BASE, 1);
        for (int g = 0; g < GROUPS; g++) {
            setGroup(g, 0, g);
            setGroup(g, 1, 100);
            setGroup(g, 2, 1);
            setGroup(g, 3, 9);
            setGroup(g, 4, 2);
            setGroup(g, 5, 8);
            setPan(g, 0);
            values[DRUM_NOTE_BASE + g] = VoicePatch.GM[g];
            for (int engine = 0; engine < VoicePatch.LEGACY_ENGINES; ++engine)
                for (int field = 0; field < VoicePatch.DEFAULTS[engine].length; ++field)
                    setVoice(g, engine, field, VoicePatch.DEFAULTS[engine][field]);
            for (int p = 0; p < PLANES; p++) pin(p, g, g, PPQN);
            setRate(MICROTIME, g, 1);
        }
        fill(0, 0, false, null);
        for (int c = 0; c < CELLS; c++) {
            set(1, c, new int[]{116, 76, 88, 57, 103, 64, 96}[c % 7]);
            set(2, c, new int[]{100, 80, 100, 55, 90, 65, 75}[c % 7]);
            set(3, c, 0);
        }
        seedPath(0, 0, 24, index(0, 2), index(1, 2), index(2, 2), index(3, 2),
            index(4, 2), index(5, 2), index(8, 2), index(10, 3));
        seedPath(0, 1, 36, index(3, 0), index(3, 1), index(3, 2), index(3, 3), index(3, 4));
        seedPath(0, 2, 48, index(2, 0), index(2, 1), index(2, 2), index(2, 3), index(2, 4));
        pin(0, 3, index(0, 4), 120);
        seedPath(1, 0, 18, 0, 1, 3, 4, 2, 5, 6);
        seedPath(1, 1, 48, 5, 4, 2);
        seedPath(2, 2, 72, 3, 0, 4, 6);
    }

    Pattern(SharedPreferences store) {
        this();
        for (int i = 0; i < warpRefs.length; ++i) warpRefs[i] = store.getString("pattern.warp." + i, SongWarps.OFF);
        warpBypass = store.getInt("pattern.warp.bypass", 0) & ((1 << GROUPS) - 1);
        for (String key : new String[]{"values.16.sampleEngines", "values.16.weave", "values.16.grains", "values.16.filterPeak", "values.16.fullNoise", "values.16.fullTable", "values.16.fullReson", "values.16.fullFm", "values.16.collisionPairs", "values.16.collision", "values.16.glitch", "values.16.samplefx", "values.16.duckfx", "values.16.busfx", "values.16.mixfx", "values.16.cells", "values.16.voices",
                "values.16.synth", "values.16.mix", "values.16.rhythm", "values.16", "values"}) {
            if (!store.contains(key)) continue;
            decode(store.getString(key, ""));
            break;
        }
        for (int p = 0; p < PLANES; p++) {
            for (int i = 0; i < MASK_WORDS; ++i) locks[p][i] = store.getLong("locks." + p + "." + i, 0L);
            if (!store.contains("locks." + p + ".0")) {
                int old = store.getInt("lock" + p, 0);
                for (int c = 0; c < OLD_CELLS; ++c)
                    if ((old & (1 << c)) != 0) toggleLock(p, oldCell(c));
            }
        }
        noteNumbers = store.getBoolean("noteNumbers", false);
        setMutes(store.getInt("mix.mutes", 0));
        root = Math.max(0, Math.min(11, store.getInt("root", 0)));
        scale = Math.max(0, Math.min(SCALES.length - 1, store.getInt("scale", 0)));
        pulses = Math.max(0, Math.min(CELLS, store.getInt("pulses", 5)));
        density = Math.max(0, Math.min(100, store.getInt("density", 50)));
        bias = Math.max(0, Math.min(100, store.getInt("beatBias", 0)));
        rhythmPulses = Math.max(0, Math.min(CELLS, store.getInt("rhythmPulses", 64)));
        pathScope = store.getBoolean("pathScope", false);
    }

    static final int DEFAULT_BPM = 124, MIN_BPM = 1, MAX_BPM = 999;
    int tempo() { return values[0]; }
    void setTempo(int bpm) { values[0] = Math.max(MIN_BPM, Math.min(MAX_BPM, bpm)); }
    boolean bounce(int p) { return (values[1] & (1 << p)) != 0; }
    void toggleBounce(int p) { values[1] ^= 1 << p; }
    int value(int p, int c) { return values[2 + p * CELLS + c]; }
    void set(int p, int c, int value) { values[2 + p * CELLS + c] = Math.max(0, Math.min(MAX[p], value)); }
    int group(int g, int field) { return values[GROUP_BASE + g * GROUP_WORDS + field]; }
    void setGroup(int g, int field, int value) {
        values[GROUP_BASE + g * GROUP_WORDS + field] = value;
        if (field == 2 && !internal(g)) solos &= ~(1 << g);
        if ((field == 0 || field == 4) && !usesRegions(group(g, 0)) && group(g, 4) == SLICE_MODE)
            values[GROUP_BASE + g * GROUP_WORDS + 4] = 0;
    }
    boolean slices(int g) { return group(g, 4) == SLICE_MODE; }
    void cycleMode(int g) { setGroup(g, 4, (group(g, 4) + 1) % (usesRegions(group(g, 0)) ? 4 : 3)); }
    private static int sliceWord(int g, int cell) { return SLICE_BASE + g * CELLS + cell; }

    int slice(int g, int cell) { return values[sliceWord(g, cell)] & 127; }
    boolean blank(int lane, int cell) { return (values[sliceWord(lane, cell)] & 128) != 0; }
    void setBlank(int lane, int cell, boolean rest) {
        int word = sliceWord(lane, cell);
        values[word] = rest ? values[word] | 128 : values[word] & ~128;
    }
    void setSlice(int g, int cell, int slice) {
        int word = sliceWord(g, cell);
        values[word] = (values[word] & ~255) | Math.max(0, Math.min(127, slice));
    }

    int cellMicrotime(int lane, int cell) { return values[sliceWord(lane, cell)] >> 8; }

    boolean setCellMicrotime(int cell, int ms) {
        int offset = clampMicrotime(ms);
        boolean changed = false;
        // Keep the packed lane words compatible with existing patterns and the audio renderer.
        for (int lane = 0; lane < GROUPS; ++lane) {
            if (cellMicrotime(lane, cell) != offset) {
                setCellMicrotimeDefault(lane, cell, offset);
                changed = true;
            }
            if (length(MICROTIME, lane) > 0) continue;
            // On the rhythm fallback, old visit offsets can hide a replacement, even a zero.
            for (int visit = 0; visit < length(0, lane); ++visit) {
                if (pathCell(0, lane, visit) == cell && hasVisitMicrotimeOverride(lane, visit)) {
                    clearMicrotime(lane, visit);
                    changed = true;
                }
            }
            if (hasVisitMicrotimeOverride(lane, 0) && rhythmFallsBackTo(lane, cell)) {
                clearMicrotime(lane, 0);
                changed = true;
            }
        }
        return changed;
    }

    void setCellMicrotimeDefault(int lane, int cell, int ms) {
        int word = sliceWord(lane, cell);
        values[word] = (values[word] & 255) | (clampMicrotime(ms) << 8);
    }

    private boolean rhythmFallsBackTo(int lane, int cell) {
        if (length(0, lane) == 0 || containsCell(pathCell(0, lane, 0)) || clipCell(pathCell(0, lane, 0)) != cell)
            return false;
        for (int i = 1; i < length(0, lane); ++i) if (containsCell(pathCell(0, lane, i))) return false;
        return true;
    }

    int editableCellMicrotime(int lane, int cell) {
        if (length(MICROTIME, lane) > 0) return cellMicrotime(lane, cell);
        if (rhythmFallsBackTo(lane, cell)) return effectiveMicrotime(lane, 0, cell);
        int result = MIXED_MICROTIME;
        for (int i = 0; i < length(0, lane); ++i) {
            if (pathCell(0, lane, i) != cell) continue;
            int ms = effectiveMicrotime(lane, i, cell);
            if (result == MIXED_MICROTIME) result = ms;
            else if (result != ms) return cellMicrotime(lane, cell);
        }
        return result == MIXED_MICROTIME ? cellMicrotime(lane, cell) : result;
    }

    void microtimeSheet(int lane, int[] result) {
        for (int cell = 0; cell < CELLS; ++cell) result[cell] = cellMicrotime(lane, cell);
        if (length(MICROTIME, lane) > 0) return;
        boolean[] seen = new boolean[CELLS];
        for (int i = 0; i < length(0, lane); ++i) {
            int cell = pathCell(0, lane, i), ms = effectiveMicrotime(lane, i, cell);
            if (!seen[cell]) result[cell] = ms;
            else if (result[cell] != ms) result[cell] = MIXED_MICROTIME;
            seen[cell] = true;
        }
        if (length(0, lane) > 0) {
            int first = clipCell(pathCell(0, lane, 0));
            if (rhythmFallsBackTo(lane, first)) result[first] = effectiveMicrotime(lane, 0, first);
        }
    }
    static String sliceLabel(int slice) { return (slice < 9 ? "S0" : "S") + (slice + 1); }

    private static int collision(int g) { return COLLISION_BASE + g * COLLISION_WORDS; }
    int collisionWeight(int g, int opponent) { return values[COLLISION_PAIR_BASE + g * GROUPS + opponent]; }
    void setCollisionWeight(int g, int opponent, int weight) {
        values[COLLISION_PAIR_BASE + g * GROUPS + opponent] = g == opponent ? 0 : Math.max(0, Math.min(100, weight));
    }
    boolean collisionEnabled(int g) {
        for (int other = 0; other < GROUPS; ++other)
            if (collisionWeight(g, other) > 0) return true;
        return false;
    }
    int collisionModel(int g) { return values[collision(g) + 1]; }
    int collisionSynth(int g) { return values[collision(g) + 2]; }
    int collisionMode(int g) { return values[collision(g) + 3]; }
    void setCollisionMode(int g, int mode) { values[collision(g) + 3] = Math.max(0, Math.min(2, mode)); }

    static int[] collisionToneFields(int model, int synthesis) {
        TonePages tone = VoicePatch.fullTone(model, synthesis);
        if (tone != null) return tone.fields;
        if (model < VoicePatch.SYNTHS) return VoicePatch.ENV_FIELDS[2 + synthesis];
        return model >= CUT_MODEL ? VoicePatch.phraseFields(model) : EMPTY_FIELDS;
    }
    private static final int[] EMPTY_FIELDS = {};

    private int collisionVoiceIndex(int g, int field) {
        if (VoicePatch.isCurve(field)) return COLLISION_CURVES + 2 * g + field - VoicePatch.AMP_CURVE;
        if (field == VoicePatch.PEAK_CUTOFF) return COLLISION_PEAK_BASE + g;
        if (field >= FullFmPatch.FIRST) return extendedVoiceIndex(g, -1, field);
        int base = collision(g) + COLLISION_HEADER;
        if (field < VoicePatch.WORDS) return base + field;
        int[] tone = collisionToneFields(collisionModel(g), collisionSynth(g));
        return base + VoicePatch.WORDS + field - tone[0];
    }
    int collisionVoice(int g, int field) { return values[collisionVoiceIndex(g, field)]; }
    void setCollisionVoice(int g, int field, int value) {
        if (FullTablePatch.contains(field)) {
            FullTablePatch.edit(values, extendedVoiceIndex(g, -1, FullTablePatch.FIRST), field, value);
        } else if (field >= FullNoisePatch.FIRST && field < VoicePatch.PEAK_CUTOFF) {
            FullNoisePatch.edit(values, extendedVoiceIndex(g, -1, FullNoisePatch.FIRST), field, value);
        } else {
            values[collisionVoiceIndex(g, field)] = VoicePatch.clamp(field, value);
        }
    }

    void setCollisionEngine(int g, int model, int synthesis) {
        int base = collision(g);
        values[base + 1] = model;
        values[base + 2] = synthesis;
        values[base + 3] = model < VoicePatch.SYNTHS || model == VoicePatch.NOISE_MODEL
            || model == MembraneKickPatch.ID || model == MediumPatch.ID ? 2 : 0;
        Arrays.fill(values, base + COLLISION_HEADER, base + COLLISION_WORDS, 0);
        for (int field : VoicePatch.PATCH_TAIL) setCollisionVoice(g, field, 0);
        for (int field = 0; field < VoicePatch.WORDS; ++field)
            setCollisionVoice(g, field, VoicePatch.defaultFor(model, field));
        if (VoicePatch.fullTone(model, synthesis) != null) return;
        for (int field : collisionToneFields(model, synthesis))
            setCollisionVoice(g, field, VoicePatch.defaultFor(model, field));
    }

    private void resetCollisions() {
        int[] models = {3, 4, VoicePatch.NOISE_MODEL, 5};
        int[] synths = {VoicePatch.RESON, VoicePatch.TABLE, VoicePatch.FM, VoicePatch.FM};
        Arrays.fill(values, COLLISION_PAIR_BASE, FULL_FM_BASE, 0);
        for (int g = 0; g < GROUPS; ++g) {
            values[collision(g)] = 0;
            setCollisionEngine(g, models[g], synths[g]);
        }
    }

    private static int extraVoice(int g, int model) {
        if (model >= MembraneKickPatch.ID) return physicalBase(model, g);
        return model == LowformPatch.MODEL ? LOWFORM + g * LOWFORM_WORDS : MOTION + g * MOTION_WORDS;
    }

    private static int extendedVoiceIndex(int g, int model, int field) {
        if (field >= MembraneKickPatch.FIRST) {
            int instrument = field >= ScannedPatch.FIRST ? ScannedPatch.ID : field >= MediumPatch.FIRST ? MediumPatch.ID : MembraneKickPatch.ID;
            return physicalBase(instrument, g) + VoicePatch.WORDS + 3 + (model < 0 ? MembraneKickPatch.COUNT : 0)
                + field - VoicePatch.fullTone(instrument, 0).first;
        }
        if (field >= MotionPatch.FIRST) {
            int base = model < 0 ? COLLISION_MOTION + g * MotionPatch.COUNT : extraVoice(g, MotionPatch.MODEL) + VoicePatch.WORDS + 1;
            return base + field - MotionPatch.FIRST;
        }
        if (field >= LowformPatch.FIRST) {
            int base = model < 0 ? COLLISION_LOWFORM + g * LowformPatch.COUNT : extraVoice(g, LowformPatch.MODEL) + VoicePatch.WORDS + 1;
            return base + field - LowformPatch.FIRST;
        }
        if (field >= SamplePatch.FIRST) {
            int base = model < 0 ? COLLISION_SAMPLE_ENGINE_BASE : SAMPLE_ENGINE_BASE;
            return base + g * SamplePatch.COUNT + field - SamplePatch.FIRST;
        }
        if (field >= WeavePatch.FIRST) {
            int base = model < 0 ? COLLISION_WEAVE_BASE : WEAVE_PATCH_BASE;
            return base + g * WeavePatch.COUNT + field - WeavePatch.FIRST;
        }
        if (field >= GrainPatch.FIRST) {
            int base = model < 0 ? COLLISION_GRAIN_BASE : GRAIN_PATCH_BASE;
            return base + g * GrainPatch.COUNT + field - GrainPatch.FIRST;
        }
        if (field >= FullNoisePatch.FIRST) {
            int base = model < 0 ? COLLISION_NOISE_BASE + g * FullNoisePatch.COUNT
                : fullNoiseVoice(g) + VoicePatch.WORDS;
            return base + field - FullNoisePatch.FIRST;
        }
        TonePages tone = VoicePatch.extendedTone(field);
        int base = tone.first == FullFmPatch.FIRST ? FULL_FM_BASE
            : tone.first == FullResonPatch.FIRST ? FULL_RESON_BASE : FULL_TABLE_BASE;
        int index = model < 0 ? GROUPS * VoicePatch.SYNTHS + g : g * VoicePatch.SYNTHS + model;
        return base + index * tone.fields.length + field - tone.first;
    }

    private static int fullNoiseVoice(int g) { return FULL_NOISE_BASE + g * (VoicePatch.WORDS + FullNoisePatch.COUNT); }

    private static void resetSampleTone(int[] settings, int model, TonePages tone) {
        for (int g = 0; g < GROUPS; ++g)
            for (int field : tone.fields) {
                int initial = VoicePatch.defaultFor(model, field);
                settings[extendedVoiceIndex(g, model, field)] = initial;
                settings[extendedVoiceIndex(g, -1, field)] = initial;
            }
    }

    private static void migrateSampleTones(int[] settings, int words) {
        if (words <= GRAIN_PATCH_BASE) resetSampleTone(settings, GRAIN_MODEL, GrainPatch.DEFINITION);
        if (words <= WEAVE_PATCH_BASE) resetSampleTone(settings, WEAVE_MODEL, WeavePatch.DEFINITION);
        if (words <= SAMPLE_ENGINE_BASE) {
            resetSampleTone(settings, SamplePatch.SAMPLE, SamplePatch.SAMPLE_PAGES);
            resetSampleTone(settings, SamplePatch.SLICE, SamplePatch.SLICE_PAGES);
            resetSampleTone(settings, SamplePatch.CUT, SamplePatch.CUT_PAGES);
            resetSampleTone(settings, SamplePatch.TEXTURE, SamplePatch.TEX_PAGES);
            resetSampleTone(settings, SamplePatch.WAVESET, SamplePatch.WAVE_PAGES);
        }
    }

    private static void resetNewEngine(int[] words, int model, TonePages tone) {
        for (int g = 0; g < GROUPS; ++g) {
            int base = extraVoice(g, model);
            for (int field = 0; field < VoicePatch.WORDS; ++field)
                words[base + field] = VoicePatch.defaultFor(model, field);
            words[base + VoicePatch.WORDS] = 0;
        }
        resetSampleTone(words, model, tone);
    }

    private static void resetPhysicalEngines(int[] words) {
        Arrays.fill(words, V0248_WORDS, WORDS, 0);
        for (int model = MembraneKickPatch.ID; model <= ScannedPatch.ID; ++model)
            resetNewEngine(words, model, VoicePatch.fullTone(model, 0));
    }

    private static void resetNewEngines(int[] words) {
        resetPhysicalEngines(words);
        resetNewEngine(words, LowformPatch.MODEL, LowformPatch.PAGES);
        resetNewEngine(words, MotionPatch.MODEL, MotionPatch.PAGES);
    }

    private void resetExtendedTones() {
        resetNewEngines(values);
        migrateSampleTones(values, 0);
        for (int g = 0; g < GROUPS; ++g) {
            for (int model = -1; model < VoicePatch.SYNTHS; ++model) {
                for (int field = FullFmPatch.FIRST; field < FullNoisePatch.FIRST; ++field)
                    values[extendedVoiceIndex(g, model, field)] = VoicePatch.defaultFor(model, field);
            }
            for (int field : FullNoisePatch.DEFINITION.fields) {
                int initial = VoicePatch.defaultFor(VoicePatch.FULL_NOISE_MODEL, field);
                setVoice(g, VoicePatch.FULL_NOISE_MODEL, field, initial);
                values[extendedVoiceIndex(g, -1, field)] = initial;
            }
        }
    }

    void copyCollision(int g, Pattern draft) {
        for (int field : VoicePatch.PATCH_TAIL) setCollisionVoice(g, field, draft.collisionVoice(g, field));
        for (int synth = VoicePatch.FULL_FM; synth <= VoicePatch.FULL_TABLE; ++synth) {
            TonePages tone = VoicePatch.fullTone(synth);
            int offset = extendedVoiceIndex(g, -1, tone.first);
            System.arraycopy(draft.values, offset, values, offset, tone.fields.length);
        }
        for (int model = MembraneKickPatch.ID; model <= ScannedPatch.ID; ++model) {
            TonePages pages = VoicePatch.fullTone(model, 0);
            int base = extendedVoiceIndex(g, -1, pages.first);
            System.arraycopy(draft.values, base, values, base, pages.fields.length);
        }
        int noise = extendedVoiceIndex(g, -1, FullNoisePatch.FIRST);
        System.arraycopy(draft.values, noise, values, noise, FullNoisePatch.COUNT);
        System.arraycopy(draft.values, collision(g), values, collision(g), COLLISION_WORDS);
        int grain = extendedVoiceIndex(g, -1, GrainPatch.FIRST);
        System.arraycopy(draft.values, grain, values, grain, GrainPatch.COUNT);
        int weave = extendedVoiceIndex(g, -1, WeavePatch.FIRST);
        System.arraycopy(draft.values, weave, values, weave, WeavePatch.COUNT);
        int sampleEngine = extendedVoiceIndex(g, -1, SamplePatch.FIRST);
        System.arraycopy(draft.values, sampleEngine, values, sampleEngine, SamplePatch.COUNT);
        int lowform = extendedVoiceIndex(g, -1, LowformPatch.FIRST);
        System.arraycopy(draft.values, lowform, values, lowform, LowformPatch.COUNT);
        int motion = extendedVoiceIndex(g, -1, MotionPatch.FIRST);
        System.arraycopy(draft.values, motion, values, motion, MotionPatch.COUNT);
        int weights = COLLISION_PAIR_BASE + g * GROUPS;
        System.arraycopy(draft.values, weights, values, weights, GROUPS);
    }

    private static void migrateCollisionWeights(int[] words, int savedWords) {
        if (savedWords != COLLISION_PAIR_BASE) return;
        for (int g = 0; g < GROUPS; ++g)
            for (int other = 0; other < GROUPS; ++other)
                if (other != g) words[COLLISION_PAIR_BASE + g * GROUPS + other] = words[collision(g)];
    }

    int[] collisionPreview(int g, int cueEnd) {
        TonePages full = VoicePatch.fullTone(collisionModel(g), collisionSynth(g));
        int[] sampleFields = VoicePatch.expandedSampleFields(collisionModel(g));
        int toneWords = sampleFields != null ? sampleFields.length
            : full == null ? VoicePatch.SYNTH_WORDS : full.fields.length;
        int[] request = new int[6 + VoicePatch.WORDS + toneWords + VoicePatch.PATCH_TAIL.length];
        request[0] = g;
        request[1] = collisionModel(g);
        request[2] = collisionModel(g) < VoicePatch.SYNTHS ? collisionSynth(g) : VoicePatch.FM;
        request[3] = collisionMode(g);
        request[4] = group(g, 5);
        request[5] = cueEnd;
        int base = collision(g) + COLLISION_HEADER;
        System.arraycopy(values, base, request, 6, VoicePatch.WORDS);
        if (sampleFields != null) {
            for (int i = 0; i < sampleFields.length; ++i)
                request[6 + VoicePatch.WORDS + i] = collisionVoice(g, sampleFields[i]);
        } else {
            System.arraycopy(values, full == null ? base + VoicePatch.WORDS : extendedVoiceIndex(g, -1, full.first),
                request, 6 + VoicePatch.WORDS, toneWords);
        }
        for (int i = 0; i < VoicePatch.PATCH_TAIL.length; ++i)
            request[6 + VoicePatch.WORDS + toneWords + i] = collisionVoice(g, VoicePatch.PATCH_TAIL[i]);
        return request;
    }

    private static int gridSizeCode(int size) {
        for (int code = 0; code < GRID_SIZES_BY_CODE.length; ++code)
            if (GRID_SIZES_BY_CODE[code] == size) return code;
        return -1;
    }

    static boolean supportsGridSize(int size) { return gridSizeCode(size) >= 0; }

    int gridSize() {
        int code = values[GRID_SIZE];
        return in(code, 0, GRID_SIZES_BY_CODE.length - 1) ? GRID_SIZES_BY_CODE[code] : COLS;
    }

    void setGridSize(int size) { values[GRID_SIZE] = Math.max(0, gridSizeCode(size)); }
    boolean containsCell(int cell) { return cell % COLS < gridSize() && cell / COLS < gridSize(); }
    int clipCell(int cell) {
        int edge = gridSize() - 1;
        return Math.min(cell / COLS, edge) * COLS + Math.min(cell % COLS, edge);
    }

    int activeVisits(int p, int g, int[] visits) {
        int count = 0, stored = length(p, g);
        for (int i = 0; i < stored; ++i) {
            if (!containsCell(pathCell(p, g, i))) continue;
            if (visits != null) visits[count] = i;
            ++count;
        }
        if (count != 0 || stored == 0) return count;
        if (visits != null) visits[0] = 0;
        return 1;
    }

    int stepPathVisit(int p, int g, int currentVisit, int cell, int direction, boolean hitsOnly, int[] visits) {
        int count = activeVisits(p, g, visits);
        if (count == 0) return -1;
        int index = Arrays.binarySearch(visits, 0, count, currentVisit);
        if (index < 0) {
            // Start at the selected cell's first occurrence, or enter at the end facing the stick.
            index = direction > 0 ? count - 1 : 0;
            for (int i = 0; i < count; ++i) {
                if (clipCell(pathCell(p, g, visits[i])) != cell) continue;
                index = i;
                break;
            }
        }
        for (int i = 0; i < count; ++i) {
            index = Math.floorMod(index + direction, count);
            int visit = visits[index];
            if (!hitsOnly || p != 0 || gate(clipCell(pathCell(p, g, visit)))) return visit;
        }
        return -1;
    }

    int firstPlayableCell(int p, int g) {
        if (length(p, g) == 0) return -1;
        for (int i = 0; i < length(p, g); ++i) {
            int address = pathCell(p, g, i);
            if (containsCell(address)) return address;
        }
        return clipCell(pathCell(p, g, 0));
    }
    int level(int g) { return group(g, 1); }
    int pan(int g) { return values[PAN_BASE + g]; }
    void setPan(int g, int value) { values[PAN_BASE + g] = Math.max(-100, Math.min(100, value)); }
    boolean internal(int g) { return (group(g, 2) & 1) != 0; }
    int mutedGroups() { return mutes; }
    private static int sendIndex(int group, int bus) {
        return MIX_FX + group * MixEffects.BUSSES + bus;
    }
    int send(int group, int bus) { return bus == MixEffects.KEY_SEND ? MixEffects.keyWeight(effect(MixEffects.DUCK_KEY), group) : values[sendIndex(group, bus)]; }
    void setSend(int group, int bus, int value) {
        if (bus == MixEffects.KEY_SEND) {
            values[effectIndex(MixEffects.DUCK_KEY)] = MixEffects.withKeyWeight(effect(MixEffects.DUCK_KEY), group, value);
            return;
        }
        values[sendIndex(group, bus)] = Math.max(0, Math.min(100, value));
    }
    private static int effectIndex(int field) { return MIX_FX + MixEffects.SEND_WORDS + field; }
    int effect(int field) { return values[effectIndex(field)]; }
    void setEffect(int field, int value) {
        values[effectIndex(field)] = Math.max(MixEffects.MIN[field], Math.min(MixEffects.MAX[field], value));
    }
    void setMutes(int mask) { mutes = mask & ((1 << GROUPS) - 1); }
    int soloedGroups() { return solos; }
    boolean muted(int g) { return (mutes & (1 << g)) != 0; }
    boolean soloed(int g) { return (solos & (1 << g)) != 0; }
    void toggleMute(int g) { mutes ^= 1 << g; }
    void toggleSolo(int g) { solos ^= 1 << g; }
    boolean heardInMix(int g) { return internal(g) && !muted(g) && (solos == 0 || soloed(g)); }
    private static int pathOffset(int p, int g) { return (p == MICROTIME ? TIMING_PATHS : HEAD_BASE + p * GROUPS * HEAD_WORDS) + g * HEAD_WORDS; }
    int head(int p, int g) { return pathOffset(p, g); }
    void clearTimingPath(int lane) { values[head(MICROTIME, lane)] = 0; }
    int length(int p, int g) { return values[head(p, g)]; }
    // IDs 0–2 retain the original half, normal and double rates.
    static final int[] RATE_STEP_TICKS = {48, 24, 12, 96, 72, 16, 8, 6, 3};
    static final int MAX_LOOP_STEPS = POINTS * 4;
    // Unused high bits in path words keep existing projects and kit offsets readable.
    private static final int RATE_MASK = 15, VISIT_CELL_MASK = 255;
    static final int MAX_MICROTIME_MS = 20, ZERO_MICROTIME_OVERRIDE = 21, MIXED_MICROTIME = 22;
    static final int[] GRID_TICKS = {0, PPQN, PPQN / 2, PPQN / 4, PPQN / 8};

    int rate(int p, int g) { return values[head(p, g) + 1] & RATE_MASK; }
    int quantize(int p, int g) {
        int grid = values[head(p, g) + 1] >>> 4;
        return grid == 0 && straight(p, g) ? 3 : grid;
    }
    void setRate(int p, int g, int rate) {
        int index = head(p, g) + 1;
        values[index] = (values[index] & ~RATE_MASK) | rate;
    }
    void setQuantize(int p, int g, int grid) {
        setStraight(p, g, false);
        int index = head(p, g) + 1;
        values[index] = rate(p, g) | (grid << 4);
    }
    static boolean hasMicrotime(int[] settings) {
        int size = GRID_SIZES_BY_CODE[settings[GRID_SIZE]];
        for (int lane = 0; lane < GROUPS; ++lane) {
            if (settings[pathOffset(0, lane)] == 0) continue;
            int timing = pathOffset(MICROTIME, lane);
            boolean cyclic = settings[timing] != 0;
            if (pathHasTiming(settings, 0, lane, size, cyclic)) return true;
            if (cyclic && pathHasTiming(settings, MICROTIME, lane, size, false)) return true;
        }
        return false;
    }

    private static boolean pathHasTiming(int[] settings, int plane, int lane, int size, boolean overridesOnly) {
        int base = pathOffset(plane, lane);
        boolean played = false;
        for (int visit = 0; visit < settings[base]; ++visit) {
            int packed = settings[base + 2 + 2 * visit], cell = packed & VISIT_CELL_MASK;
            if (cell / COLS >= size || cell % COLS >= size) continue;
            played = true;
            if (storedTiming(settings, lane, packed, cell, overridesOnly)) return true;
        }
        if (played || settings[base] == 0) return false;
        int packed = settings[base + 2], cell = packed & VISIT_CELL_MASK;
        cell = Math.min(cell / COLS, size - 1) * COLS + Math.min(cell % COLS, size - 1);
        return storedTiming(settings, lane, packed, cell, overridesOnly);
    }

    private static boolean storedTiming(int[] settings, int lane, int visit, int cell, boolean overridesOnly) {
        return resolveMicrotime(visit, overridesOnly ? 0 : settings[sliceWord(lane, cell)]) != 0;
    }

    int pathCell(int p, int g, int i) { return values[head(p, g) + 2 + i * 2] & VISIT_CELL_MASK; }
    int microtime(int g, int visit) { return effectiveMicrotime(g, visit, pathCell(0, g, visit)); }
    int effectiveMicrotime(int g, int visit, int cell) {
        return resolveMicrotime(values[head(0, g) + 2 + visit * 2], length(MICROTIME, g) == 0 ? values[sliceWord(g, cell)] : 0);
    }

    private static int resolveMicrotime(int packedVisit, int packedCell) {
        int override = packedVisit >> 8;
        return override == ZERO_MICROTIME_OVERRIDE ? 0 : override == 0 ? packedCell >> 8 : override;
    }

    static int clampMicrotime(int ms) { return Math.max(-MAX_MICROTIME_MS, Math.min(MAX_MICROTIME_MS, ms)); }

    static String microtimeLabel(int ms) { return ms == MIXED_MICROTIME ? "MIX" : ms > 0 ? "+" + ms : Integer.toString(ms); }

    void setMicrotime(int g, int visit, int ms) {
        if (visit < 0 || visit >= length(0, g)) return;
        int value = clampMicrotime(ms);
        int cell = pathCell(0, g, visit);
        int override = length(MICROTIME, g) > 0 ? value == 0 ? ZERO_MICROTIME_OVERRIDE : value
            : value == cellMicrotime(g, cell) ? 0 : value == 0 ? ZERO_MICROTIME_OVERRIDE : value;
        values[head(0, g) + 2 + visit * 2] = cell | (override << 8);
    }

    boolean hasVisitMicrotimeOverride(int lane, int visit) {
        return (values[head(0, lane) + 2 + visit * 2] >> 8) != 0;
    }

    void clearMicrotime(int g, int visit) {
        int word = head(0, g) + 2 + visit * 2;
        values[word] &= VISIT_CELL_MASK;
    }

    boolean canPastePath(int sheet, Pattern source, int sourceLane) {
        int count = source.length(sheet, sourceLane);
        if (count == 0) return false;
        for (int i = 0; i < count; ++i)
            if (!containsCell(source.pathCell(sheet, sourceLane, i))) return false;
        return true;
    }

    void copyPath(int sheet, int lane, Pattern source, int sourceLane) {
        System.arraycopy(source.values, source.head(sheet, sourceLane), values, head(sheet, lane), HEAD_WORDS);
        setStraight(sheet, lane, source.straight(sheet, sourceLane));
    }

    void copySound(int lane, Pattern source, int sourceLane) {
        int model = source.group(sourceLane, 0), synth = source.synth(sourceLane);
        setGroup(lane, 0, model);
        setGroup(lane, 4, source.group(sourceLane, 4));
        setGroup(lane, 5, source.group(sourceLane, 5));
        setSynth(lane, synth);
        for (int field = 0; field < VoicePatch.WORDS; ++field)
            setVoice(lane, model, field, source.voice(sourceLane, model, field));
        for (int field : VoicePatch.PATCH_TAIL) setVoice(lane, model, field, source.voice(sourceLane, model, field));
        TonePages pages = VoicePatch.enginePages(model, synth);
        int[] engine = pages != null ? pages.fields
            : model < VoicePatch.SYNTHS ? VoicePatch.ENV_FIELDS[2 + synth] : model >= CUT_MODEL ? VoicePatch.phraseFields(model) : EMPTY_FIELDS;
        for (int field : engine)
            setVoice(lane, model, field, source.voice(sourceLane, model, field));
    }

    void copyVisit(int p, int g, int at, Pattern source, int from, int cell) {
        int start = head(p, g) + 2 + at * 2;
        int old = source.values[source.head(p, g) + 2 + from * 2];
        values[start] = cell | (old & ~VISIT_CELL_MASK);
        values[start + 1] = source.dwell(p, g, from);
    }
    int dwell(int p, int g, int i) { return values[head(p, g) + 3 + i * 2]; }
    int recordedTicks(int p, int g) {
        int ticks = 0, count = length(p, g);
        for (int i = 0; i < count; ++i) ticks += dwell(p, g, i);
        return ticks;
    }
    int loopTicks(int p, int g) {
        int count = activeVisits(p, g, null), rate = rate(p, g);
        int ticks = count * STEP_TICKS;
        if (count == 1) {
            ticks = dwell(p, g, 0);
            for (int i = 0; i < length(p, g); ++i) {
                if (!containsCell(pathCell(p, g, i))) continue;
                ticks = dwell(p, g, i);
                break;
            }
        }
        int division = values[head(p, g) + 1] >>> 4;
        if (division > 0) {
            int grid = GRID_TICKS[division];
            ticks = Math.max(grid, (ticks + grid / 2) / grid * grid);
            return Math.max(count, ticks * RATE_STEP_TICKS[rate] / STEP_TICKS);
        }
        return Math.max(1, ticks * RATE_STEP_TICKS[rate] / STEP_TICKS);
    }

    // Positions use the same cumulative boundary rounding as the native head.
    int visitTicks(int p, int g, int[] visits, int[] starts) {
        int count = activeVisits(p, g, visits);
        if (count == 0) return 0;
        int total = loopTicks(p, g), recorded = 0, previous = 0, cumulative = 0;
        int division = values[head(p, g) + 1] >>> 4;
        for (int i = 0; i < count; ++i) recorded += dwell(p, g, visits[i]);
        for (int i = 0; i < count; ++i) {
            starts[i] = previous;
            cumulative += dwell(p, g, visits[i]);
            int boundary = straight(p, g) ? (i + 1) * total / count
                : (int) (((long) cumulative * total + recorded / 2) / recorded);
            if (division > 0 && i + 1 < count) {
                int step = Math.max(1, GRID_TICKS[division] * RATE_STEP_TICKS[rate(p, g)] / STEP_TICKS);
                boundary = (boundary + step / 2) / step * step;
            }
            previous = Math.max(previous + 1, Math.min(total - (count - i - 1), boundary));
        }
        return count;
    }

    boolean straight(int p, int g) { return (values[STRAIGHT] & (1 << (p * GROUPS + g))) != 0; }
    void setStraight(int p, int g, boolean straight) {
        int bit = 1 << (p * GROUPS + g);
        if (straight) values[STRAIGHT] |= bit;
        else values[STRAIGHT] &= ~bit;
    }
    private static int index(int column, int row) { return row * COLS + column; }
    private static int oldCell(int i) { return index(i % OLD_COLS, i / OLD_COLS); }
    boolean locked(int p, int c) { return (locks[p][c / 64] & (1L << (c % 64))) != 0; }
    void toggleLock(int p, int c) { locks[p][c / 64] ^= 1L << (c % 64); }
    boolean gate(int cell) { return values[GATE_BASE + cell] != 0; }
    boolean triggerHit(int lane, int cell) { return gate(cell) && !blank(lane, cell); }
    boolean toggleTriggerHit(int lane, int cell) {
        boolean open = !triggerHit(lane, cell);
        setBlank(lane, cell, false);
        setGate(cell, open);
        return open;
    }
    void setGate(int cell, boolean open) { values[GATE_BASE + cell] = open ? 1 : 0; }
    private static int voiceIndex(int g, int engine, int field) {
        if (VoicePatch.isCurve(field)) return (engine >= MembraneKickPatch.ID
            ? physicalBase(engine, g) + VoicePatch.WORDS + 1 : ATTACK_CURVES + 2 * (g * (MotionPatch.MODEL + 1) + engine)) + field - VoicePatch.AMP_CURVE;
        if (field == VoicePatch.PEAK_CUTOFF)
            return engine < VoicePatch.LEGACY_MODEL_COUNT
                ? FILTER_PEAK_BASE + g * VoicePatch.LEGACY_MODEL_COUNT + engine : extraVoice(g, engine) + VoicePatch.WORDS;
        if (engine >= VoicePatch.LEGACY_MODEL_COUNT && field < VoicePatch.WORDS) return extraVoice(g, engine) + field;
        if (field >= FullFmPatch.FIRST) return extendedVoiceIndex(g, engine, field);
        if (field >= VoicePatch.GLITCH_WET)
            return GLITCH_BASE + g * VoicePatch.GLITCH_FIELDS.length + field - VoicePatch.GLITCH_WET;
        if (engine == VoicePatch.FULL_NOISE_MODEL) return fullNoiseVoice(g) + field;
        if (engine >= VoicePatch.LEGACY_ENGINES) {
            int first = engine < VoicePatch.NOISE_MODEL ? VoicePatch.LEGACY_ENGINES : VoicePatch.NOISE_MODEL;
            int last = engine < VoicePatch.NOISE_MODEL ? VoicePatch.NOISE_MODEL : VoicePatch.FULL_NOISE_MODEL;
            int base = engine < VoicePatch.NOISE_MODEL ? PHRASE_BASE : V021_WORDS;
            int address = (g * (last - first) + engine - first) * PHRASE_PATCH_WORDS;
            int offset = field < VoicePatch.WORDS ? field : VoicePatch.WORDS + field - VoicePatch.phraseFields(engine)[0];
            return base + address + offset;
        }
        if (field >= VoicePatch.BODY)
            return SYNTH_PATCH_BASE + (g * VoicePatch.SYNTHS + engine) * 2 * VoicePatch.SYNTH_WORDS
                + field - VoicePatch.BODY;
        if (field >= VoicePatch.WORDS)
            return DRUM_BASE + (g * VoicePatch.SYNTHS + engine) * VoicePatch.DRUM_WORDS + field - VoicePatch.WORDS;
        return VOICE_BASE + (g * VoicePatch.LEGACY_ENGINES + engine) * VoicePatch.WORDS + field;
    }
    int voice(int g, int engine, int field) { return values[voiceIndex(g, engine, field)]; }
    void setVoice(int g, int engine, int field, int value) {
        values[voiceIndex(g, engine, field)] = VoicePatch.clamp(field, value);
    }

    int tableLockBase(int g, int model, int cell, int field, int base) {
        int recipe = voiceLock(g, cell, FullTablePatch.MODEL);
        if (field == FullTablePatch.ART) {
            int type = recipe != NO_LOCK ? 2 : voice(g, model, FullTablePatch.TYPE);
            int lockedType = voiceLock(g, cell, FullTablePatch.TYPE);
            if (lockedType != NO_LOCK && lockedType != type) return lockedType == 2 ? 1 : 0;
        }
        return recipe == NO_LOCK ? base : FullTablePatch.drumStartValue(recipe, field, base);
    }

    void editVoice(int g, int model, int field, int value) {
        if (FullTablePatch.contains(field))
            FullTablePatch.edit(values, extendedVoiceIndex(g, model, FullTablePatch.FIRST), field, value);
        else if (field >= FullNoisePatch.FIRST && field < VoicePatch.PEAK_CUTOFF)
            FullNoisePatch.edit(values, extendedVoiceIndex(g, model, FullNoisePatch.FIRST), field, value);
        else setVoice(g, model, field, value);
    }

    boolean randomizeVoicePage(int lane, int model, int[] fields, java.util.Random random) {
        boolean changed = false;
        for (int field : fields) {
            int min = VoicePatch.min(field), max = VoicePatch.max(field);
            int value = VoicePatch.choices(field).length == 0 ? VoicePatch.sliderValue(field, random.nextDouble())
                : min + random.nextInt(max - min + 1);
            if (value == voice(lane, model, field)) continue;
            TonePages coupled = FullTablePatch.contains(field) ? FullTablePatch.DEFINITION
                : field >= FullNoisePatch.FIRST && field < VoicePatch.PEAK_CUTOFF ? FullNoisePatch.DEFINITION : null;
            if (coupled == null) {
                editVoice(lane, model, field, value);
            } else {
                int start = extendedVoiceIndex(lane, model, coupled.first);
                int[] edited = java.util.Arrays.copyOfRange(values, start, start + coupled.fields.length);
                if (coupled == FullTablePatch.DEFINITION) FullTablePatch.edit(edited, 0, field, value);
                else FullNoisePatch.edit(edited, 0, field, value);
                if (!keepsHiddenTone(fields, start, coupled, edited)) continue;
                System.arraycopy(edited, 0, values, start, edited.length);
            }
            changed = true;
        }
        return changed;
    }

    private boolean keepsHiddenTone(int[] visible, int start, TonePages tone, int[] edited) {
        for (int field : tone.fields) {
            boolean shown = false;
            for (int v : visible) if (v == field) { shown = true; break; }
            if (shown) continue;
            int offset = field - tone.first, before = values[start + offset], after = edited[offset];
            if (tone == FullNoisePatch.DEFINITION) {
                int style = FullNoisePatch.STYLE - tone.first;
                before = FullNoisePatch.resolved(field, before, values[start + style]);
                after = FullNoisePatch.resolved(field, after, edited[style]);
            }
            if (before != after) return false;
        }
        return true;
    }

    static final int NO_LOCK = Integer.MIN_VALUE;
    // An offset keeps conventional signed lock values and the existing key layout intact.
    private static final int LOCK_GLIDE = 1 << 24;

    static boolean supportsLockGlide(int field, int value) {
        return value != NO_LOCK && (field == VoicePatch.CUTOFF || field == VoicePatch.RESONANCE
            || field == VoicePatch.AMOUNT || (field == VoicePatch.PEAK_CUTOFF && value > 0));
    }

    private static boolean packedGlide(int packed) { return packed >= LOCK_GLIDE / 2; }

    private static int lockValue(int packed) { return packedGlide(packed) ? packed - LOCK_GLIDE : packed; }
    static final int LOCK_FIELDS = ScannedPatch.FIRST + ScannedPatch.COUNT;

    private static boolean migrateLockKeys(int[] saved, int originalWords) {
        if (originalWords >= WORDS) return true;
        // Motion and Lowform were already present before the Microtime sheet and envelope curves.
        int stride = originalWords == V0248_WORDS ? VoicePatch.FILTER_CURVE + 1
            : originalWords >= LEGACY_XY_RETURN ? VoicePatch.AMP_CURVE
            : originalWords >= LEGACY_XY ? LowformPatch.FIRST
            : originalWords == SAMPLE_ENGINE_BASE ? SamplePatch.FIRST
            : originalWords == WEAVE_PATCH_BASE ? WeavePatch.FIRST
            : originalWords == GRAIN_PATCH_BASE ? GrainPatch.FIRST
            : originalWords == FILTER_PEAK_BASE ? VoicePatch.PEAK_CUTOFF
            : originalWords >= FULL_NOISE_BASE ? FullNoisePatch.FIRST
            : originalWords >= FULL_TABLE_BASE ? FullTablePatch.FIRST
            : originalWords >= FULL_RESON_BASE ? FullResonPatch.FIRST
            : originalWords >= COLLISION_BASE ? FullFmPatch.FIRST
            : originalWords == V021_WORDS ? VoicePatch.NOISE_TYPE : VoicePatch.CUT_ORDER;
        int count = saved[LOCK_COUNT];
        if (!in(count, 0, LOCK_CAPACITY)) return false;
        for (int i = 0; i < count; ++i) {
            int index = LOCK_BASE + i * 2, key = saved[index];
            if (!in(key, 0, GROUPS * CELLS * stride - 1)) return false;
            saved[index] = (key / stride) * LOCK_FIELDS + key % stride;
        }
        return true;
    }
    // The original bypass word also stores the independent pattern-wide glide option.
    boolean locksBypassed() { return (values[LOCK_BYPASS] & LOCK_BYPASS_FLAG) != 0; }
    void toggleLocksBypass() { values[LOCK_BYPASS] ^= LOCK_BYPASS_FLAG; }
    boolean glidesAllLocks() { return (values[LOCK_BYPASS] & LOCK_GLIDE_ALL_FLAG) != 0; }
    void toggleGlideAllLocks() { values[LOCK_BYPASS] ^= LOCK_GLIDE_ALL_FLAG; }

    private int lockIndex(int key) {
        int low = 0, high = values[LOCK_COUNT];
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (values[LOCK_BASE + mid * 2] < key) low = mid + 1;
            else high = mid;
        }
        return low;
    }

    int voiceLock(int g, int cell, int field) { return lockValue(packedVoiceLock(g, cell, field)); }

    boolean voiceLockGlides(int g, int cell, int field) { return packedGlide(packedVoiceLock(g, cell, field)); }

    void toggleVoiceLockGlide(int g, int cell, int field) {
        int packed = packedVoiceLock(g, cell, field);
        int value = lockValue(packed);
        if (supportsLockGlide(field, value)) setPackedVoiceLock(g, cell, field, packedGlide(packed) ? value : value + LOCK_GLIDE);
    }

    int packedVoiceLock(int g, int cell, int field) {
        int key = (g * CELLS + cell) * LOCK_FIELDS + field;
        int index = lockIndex(key);
        int offset = LOCK_BASE + index * 2;
        return index < values[LOCK_COUNT] && values[offset] == key ? values[offset + 1] : NO_LOCK;
    }

    boolean setVoiceLock(int g, int cell, int field, int value) {
        if (value == NO_LOCK) return setPackedVoiceLock(g, cell, field, NO_LOCK);
        value = VoicePatch.clamp(field, value);
        if (supportsLockGlide(field, value) && voiceLockGlides(g, cell, field)) value += LOCK_GLIDE;
        return setPackedVoiceLock(g, cell, field, value);
    }

    boolean setPackedVoiceLock(int g, int cell, int field, int value) {
        int key = (g * CELLS + cell) * LOCK_FIELDS + field;
        int index = lockIndex(key), count = values[LOCK_COUNT], offset = LOCK_BASE + index * 2;
        boolean exists = index < count && values[offset] == key;
        if (value == NO_LOCK) {
            if (exists) {
                System.arraycopy(values, offset + 2, values, offset, (count - index - 1) * 2);
                values[LOCK_BASE + (count - 1) * 2] = values[LOCK_BASE + (count - 1) * 2 + 1] = 0;
                --values[LOCK_COUNT];
            }
            return true;
        }
        if (!exists) {
            if (count == LOCK_CAPACITY) return false;
            System.arraycopy(values, offset, values, offset + 2, (count - index) * 2);
            values[offset] = key;
            ++values[LOCK_COUNT];
        }
        values[offset + 1] = value;
        return true;
    }

    boolean hasVoiceLocks(int g, int cell) {
        int key = (g * CELLS + cell) * LOCK_FIELDS;
        int index = lockIndex(key);
        return index < values[LOCK_COUNT] && values[LOCK_BASE + index * 2] < key + LOCK_FIELDS;
    }

    int[] copyVoiceLocks(int g, int cell) {
        int key = (g * CELLS + cell) * LOCK_FIELDS;
        int first = lockIndex(key), end = lockIndex(key + LOCK_FIELDS);
        return Arrays.copyOfRange(values, LOCK_BASE + first * 2, LOCK_BASE + end * 2);
    }

    void clearVoiceLocks(int g, int cell) {
        replaceVoiceLocks(g, cell, null);
    }

    // Replacement holds the packed locks previously copied from this head and cell.
    boolean replaceVoiceLocks(int g, int cell, int[] replacement) {
        int key = (g * CELLS + cell) * LOCK_FIELDS;
        int first = lockIndex(key), end = lockIndex(key + LOCK_FIELDS), count = values[LOCK_COUNT];
        int incoming = replacement == null ? 0 : replacement.length / 2;
        int nextCount = count - (end - first) + incoming;
        if (nextCount > LOCK_CAPACITY) return false;
        if (end == first && incoming == 0) return true;
        int offset = LOCK_BASE + first * 2;
        System.arraycopy(values, LOCK_BASE + end * 2, values, offset + incoming * 2, (count - end) * 2);
        if (replacement != null) System.arraycopy(replacement, 0, values, offset, replacement.length);
        if (nextCount < count) Arrays.fill(values, LOCK_BASE + nextCount * 2, LOCK_BASE + count * 2, 0);
        values[LOCK_COUNT] = nextCount;
        return true;
    }

    String lockLabel(int g, int cell, int field) {
        if (field != NO_LOCK) {
            int value = voiceLock(g, cell, field);
            return value == NO_LOCK ? "" : VoicePatch.lockValue(field, value) + (voiceLockGlides(g, cell, field) ? "↗" : "");
        }
        int key = (g * CELLS + cell) * LOCK_FIELDS;
        int first = lockIndex(key), count = lockIndex(key + LOCK_FIELDS) - first;
        if (count == 0) return "";
        String name = VoicePatch.lockLabel(values[LOCK_BASE + first * 2] % LOCK_FIELDS);
        return count == 1 ? name : name + "+" + (count - 1);
    }
    int drumNote(int group) {
        int engine = group(group, 0), override = voice(group, engine, VoicePatch.NOTE);
        return override < 0 ? VoicePatch.GM[engine] : override;
    }
    int burst(int slot) { return BURST_BASE + slot * Burst.WORDS; }
    int synth(int group) { return values[SYNTH_BASE + group]; }
    void setSynth(int group, int synth) { values[SYNTH_BASE + group] = synth; }

    private void resetSynths() {
        for (int g = 0; g < GROUPS; ++g) {
            setSynth(g, VoicePatch.FM);
            for (int model = 0; model < VoicePatch.SYNTHS; ++model)
                for (int field = VoicePatch.BODY; field <= VoicePatch.WT_NOISE; ++field)
                    setVoice(g, model, field, VoicePatch.defaultFor(model, field));
        }
    }

    private void resetSamplePhrases() {
        for (int g = 0; g < GROUPS; ++g) {
            for (int field : VoicePatch.GLITCH_FIELDS) setVoice(g, 0, field, VoicePatch.defaultFor(0, field));
            for (int model = CUT_MODEL; model < VoicePatch.LEGACY_MODEL_COUNT; ++model) {
                for (int field = 0; field < VoicePatch.WORDS; ++field)
                    setVoice(g, model, field, VoicePatch.defaultFor(model, field));
                if (model == VoicePatch.FULL_NOISE_MODEL) continue;
                for (int field : VoicePatch.phraseFields(model))
                    setVoice(g, model, field, VoicePatch.defaultFor(model, field));
            }
        }
    }

    Pattern(Pattern source) {
        System.arraycopy(source.values, 0, values, 0, WORDS);
        System.arraycopy(source.warpRefs, 0, warpRefs, 0, warpRefs.length);
        warpBypass = source.warpBypass;
        for (int p = 0; p < PLANES; ++p) System.arraycopy(source.locks[p], 0, locks[p], 0, MASK_WORDS);
        pulses = source.pulses;
        scale = source.scale;
        root = source.root;
        density = source.density;
        bias = source.bias;
        rhythmPulses = source.rhythmPulses;
        noteNumbers = source.noteNumbers;
        pathScope = source.pathScope;
        mutes = source.mutes;
        solos = source.solos;
    }

    void useKit(Pattern kit) {
        int[] modes = new int[GROUPS];
        for (int g = 0; g < GROUPS; ++g) modes[g] = group(g, 4);
        copyKit(kit);
        for (int g = 0; g < GROUPS; ++g) setGroup(g, 4, modes[g]);
    }

    void copyKit(Pattern kit) {
        for (int range = 0; range < KIT_RANGES.length; range += 2) {
            int first = KIT_RANGES[range], last = KIT_RANGES[range + 1];
            System.arraycopy(kit.values, first, values, first, last - first);
        }
        mutes = kit.mutes;
        solos = kit.solos;
    }

    boolean sameTables(Pattern other) {
        int start = 1;
        for (int range = 0; range < KIT_RANGES.length; range += 2) {
            int end = KIT_RANGES[range];
            for (int i = start; i < end; ++i) if (values[i] != other.values[i]) return false;
            start = KIT_RANGES[range + 1];
        }
        for (int i = start; i < WORDS; ++i) if (values[i] != other.values[i]) return false;
        return Arrays.deepEquals(locks, other.locks) && Arrays.equals(warpRefs, other.warpRefs)
            && warpBypass == other.warpBypass;
    }

    void copyTables(Pattern source) {
        int start = 1;
        for (int range = 0; range < KIT_RANGES.length; range += 2) {
            int end = KIT_RANGES[range];
            System.arraycopy(source.values, start, values, start, end - start);
            start = KIT_RANGES[range + 1];
        }
        System.arraycopy(source.values, start, values, start, WORDS - start);
        for (int p = 0; p < PLANES; ++p) System.arraycopy(source.locks[p], 0, locks[p], 0, MASK_WORDS);
        System.arraycopy(source.warpRefs, 0, warpRefs, 0, warpRefs.length);
        warpBypass = source.warpBypass;
    }

    int[] mixerSnapshot() {
        int[] words = new int[2 * GROUPS + MixEffects.WORDS];
        for (int g = 0; g < GROUPS; ++g) {
            words[g * 2] = level(g);
            words[g * 2 + 1] = pan(g);
        }
        System.arraycopy(values, MIX_FX, words, 2 * GROUPS, MixEffects.WORDS);
        return words;
    }

    static void keepSequence(int[] active, int[] next) {
        int start = 0;
        for (int range = 0; range < KIT_RANGES.length; range += 2) {
            int end = KIT_RANGES[range];
            System.arraycopy(active, start, next, start, end - start);
            start = KIT_RANGES[range + 1];
        }
        System.arraycopy(active, start, next, start, WORDS - start);
    }

    String kitSnapshot() {
        ByteBuffer words = ByteBuffer.allocate(KIT_WORDS * Integer.BYTES);
        for (int range = 0; range < KIT_RANGES.length; range += 2)
            for (int i = KIT_RANGES[range]; i < KIT_RANGES[range + 1]; ++i) words.putInt(values[i]);
        words.putInt(mutes);
        return Base64.getEncoder().encodeToString(words.array());
    }

    static Pattern fromKit(Pattern template, String snapshot) {
        ByteBuffer words = ByteBuffer.wrap(Base64.getDecoder().decode(snapshot));
        int bytes = words.remaining();
        int curveWords = bytes == KIT_WORDS * Integer.BYTES ? WORDS - ATTACK_CURVES
            : bytes == (KIT_WORDS - (WORDS - V0248_WORDS)) * Integer.BYTES ? V0248_WORDS - ATTACK_CURVES : 0;
        int fxWords = bytes / Integer.BYTES - LEGACY_KIT_WORDS - curveWords;
        if ((fxWords != 0 && fxWords != MixEffects.LEGACY_WORDS && fxWords != MixEffects.BUS_WORDS && fxWords != MixEffects.WORDS
                && fxWords != V021_WORDS - MIX_FX && fxWords != COLLISION_BASE - MIX_FX && fxWords != COLLISION_PAIR_BASE - MIX_FX
                && fxWords != FULL_FM_BASE - MIX_FX && fxWords != FULL_RESON_BASE - MIX_FX
                && fxWords != FULL_TABLE_BASE - MIX_FX && fxWords != FULL_NOISE_BASE - MIX_FX && fxWords != FILTER_PEAK_BASE - MIX_FX
                && fxWords != GRAIN_PATCH_BASE - MIX_FX && fxWords != WEAVE_PATCH_BASE - MIX_FX && fxWords != SAMPLE_ENGINE_BASE - MIX_FX
                && fxWords != LEGACY_XY - MIX_FX && fxWords != LEGACY_XY_RETURN - MIX_FX && fxWords != TIMING_PATHS - MIX_FX)
                || bytes != (LEGACY_KIT_WORDS + fxWords + curveWords) * Integer.BYTES)
            throw new IllegalArgumentException("Invalid kit size");
        Pattern result = new Pattern(template);
        MixEffects.defaults(result.values, MIX_FX);
        result.resetSamplePhrases();
        result.resetCollisions();
        result.resetExtendedTones();
        Arrays.fill(result.values, FILTER_PEAK_BASE, GRAIN_PATCH_BASE, 0);
        for (int range = 0; range < KIT_RANGES.length - 4; range += 2)
            for (int i = KIT_RANGES[range]; i < KIT_RANGES[range + 1]; ++i) result.values[i] = words.getInt();
        for (int i = 0; i < fxWords; ++i) result.values[MIX_FX + i] = words.getInt();
        Arrays.fill(result.values, ATTACK_CURVES, V0248_WORDS, 0);
        for (int i = 0; i < curveWords; ++i) result.values[ATTACK_CURVES + i] = words.getInt();
        migrateCollisionWeights(result.values, MIX_FX + fxWords);
        int mutes = words.getInt();
        if (mutes < 0 || mutes >= (1 << GROUPS) || !result.valid(result.values))
            throw new IllegalArgumentException("Invalid kit settings");
        result.mutes = mutes;
        result.solos = 0;
        return result;
    }

    String snapshot() {
        ByteBuffer raw = ByteBuffer.allocate((WORDS + 8) * 4 + PLANES * MASK_WORDS * Long.BYTES);
        for (int value : values) raw.putInt(value);
        for (long[] plane : locks) for (long mask : plane) raw.putLong(mask);
        raw.putInt(pulses).putInt(scale).putInt(root).putInt(density).putInt(bias).putInt(rhythmPulses)
            .putInt(noteNumbers ? 1 : 0).putInt(pathScope ? 1 : 0);
        return Base64.getEncoder().encodeToString(raw.array());
    }

    static Pattern fromSnapshot(Pattern template, String data) {
        ByteBuffer raw = ByteBuffer.wrap(Base64.getDecoder().decode(data));
        int extra = 8 * 4 + PLANES * MASK_WORDS * Long.BYTES;
        int words = (raw.remaining() - extra) / 4;
        if ((words != WORDS && words != V0248_WORDS && words != ATTACK_CURVES && words != TIMING_PATHS && words != LEGACY_XY_RETURN && words != LEGACY_XY && words != SAMPLE_ENGINE_BASE && words != WEAVE_PATCH_BASE && words != GRAIN_PATCH_BASE && words != FILTER_PEAK_BASE && words != FULL_NOISE_BASE && words != FULL_TABLE_BASE && words != FULL_RESON_BASE && words != FULL_FM_BASE && words != COLLISION_PAIR_BASE && words != COLLISION_BASE && words != V021_WORDS && words != PHRASE_BASE && words != OLD_BUS_WORDS && words != OLD_MIX_WORDS
                && words != MIX_FX && words != SLICE_BASE && words != SYNTH_BASE) || raw.remaining() != words * 4 + extra)
            throw new IllegalArgumentException("Unsupported pattern size");
        Pattern copy = new Pattern(template);
        Arrays.fill(copy.warpRefs, SongWarps.OFF);
        copy.warpBypass = 0;
        copy.mutes = 0;
        copy.solos = 0;
        if (words < WORDS) resetPhysicalEngines(copy.values);
        if (words < V0248_WORDS) Arrays.fill(copy.values, ATTACK_CURVES, V0248_WORDS, 0);
        if (words < ATTACK_CURVES) {
            Arrays.fill(copy.values, TIMING_PATHS, V0248_WORDS, 0);
            for (int lane = 0; lane < GROUPS; ++lane) copy.setRate(MICROTIME, lane, 1);
        }
        if (words == SYNTH_BASE) copy.resetSynths();
        if (words < MIX_FX) Arrays.fill(copy.values, SLICE_BASE, MIX_FX, 0);
        if (words < PHRASE_BASE) MixEffects.defaults(copy.values, MIX_FX);
        if (words < LEGACY_XY_RETURN) resetNewEngines(copy.values);
        if (words < COLLISION_BASE) copy.resetSamplePhrases();
        if (words < FULL_FM_BASE) copy.resetCollisions();
        if (words < FILTER_PEAK_BASE) copy.resetExtendedTones();
        if (words < GRAIN_PATCH_BASE) Arrays.fill(copy.values, FILTER_PEAK_BASE, GRAIN_PATCH_BASE, 0);
        migrateSampleTones(copy.values, words);
        for (int i = 0; i < words; ++i) copy.values[i] = raw.getInt();
        migrateCollisionWeights(copy.values, words);
        if (!migrateLockKeys(copy.values, words)) throw new IllegalArgumentException("Invalid pattern locks");
        if (!copy.valid(copy.values)) throw new IllegalArgumentException("Invalid pattern");
        for (long[] plane : copy.locks) for (int i = 0; i < plane.length; ++i) plane[i] = raw.getLong();
        copy.pulses = raw.getInt();
        copy.scale = raw.getInt();
        copy.root = raw.getInt();
        copy.density = raw.getInt();
        copy.bias = raw.getInt();
        copy.rhythmPulses = raw.getInt();
        copy.noteNumbers = raw.getInt() != 0;
        copy.pathScope = raw.getInt() != 0;
        if (!in(copy.pulses, 0, CELLS) || !in(copy.scale, 0, SCALES.length - 1)
            || !in(copy.root, 0, 11) || !in(copy.density, 0, 100) || !in(copy.bias, 0, 100)
            || !in(copy.rhythmPulses, 0, CELLS)) throw new IllegalArgumentException("Invalid fill settings");
        return copy;
    }

    String role(int plane, int group) {
        if (plane != 0) return ROLES[plane];
        int mode = group(group, 4);
        return mode == SLICE_MODE ? "SLICE" : mode == 1 ? "SPEED" : mode == 2 ? "RHYTHM" : "PITCH";
    }

    private static int[][][] scalePitches() {
        int[][][] pitches = new int[SCALE_INTERVALS.length][NOTES.length][];
        for (int scale = 0; scale < pitches.length; ++scale) {
            for (int root = 0; root < NOTES.length; ++root) {
                int[] notes = new int[128];
                int count = 0;
                for (int note = 0; note < notes.length; ++note) {
                    if (Arrays.binarySearch(SCALE_INTERVALS[scale], Math.floorMod(note - root, 12)) >= 0)
                        notes[count++] = note;
                }
                pitches[scale][root] = Arrays.copyOf(notes, count);
            }
        }
        return pitches;
    }

    int stepPitch(int note, int degrees) {
        if (degrees == 0) return note;
        int[] pitches = SCALE_PITCHES[scale][root];
        int index = Arrays.binarySearch(pitches, note);
        if (index < 0) {
            index = -index - 1;
            if (degrees > 0) --index;
        }
        return pitches[Math.max(0, Math.min(pitches.length - 1, index + degrees))];
    }

    void fillPitches(int group, int octave, int octaves, PitchOrder order, Random random) {
        int start = 12 * (octave + 1) + root;
        int[] scale = SCALE_PITCHES[this.scale][root];
        int first = Arrays.binarySearch(scale, start);
        int end = Arrays.binarySearch(scale, start + 12 * octaves);
        if (end < 0) end = -end - 1;
        int[] notes = Arrays.copyOfRange(scale, first, end);
        int position = 0;
        for (int cell : rhythmOrder(group)) {
            if (locked(0, cell)) continue;
            if (order == PitchOrder.SHUFFLE) {
                int pick = position + random.nextInt(notes.length - position);
                int note = notes[pick];
                notes[pick] = notes[position];
                notes[position] = note;
            }
            int index = order == PitchOrder.DESCENDING ? notes.length - 1 - position : position;
            set(0, cell, notes[index]);
            position = (position + 1) % notes.length;
        }
    }

    private int[] rhythmOrder(int group) {
        int[] order = new int[CELLS];
        if (!pathScope) {
            int count = 0;
            for (int cell = 0; cell < CELLS; ++cell) if (containsCell(cell)) order[count++] = cell;
            return Arrays.copyOf(order, count);
        }
        boolean[] seen = new boolean[CELLS];
        int count = 0;
        for (int i = 0; i < length(0, group); ++i) {
            int cell = pathCell(0, group, i);
            if (!containsCell(cell)) continue;
            if (!seen[cell]) order[count++] = cell;
            seen[cell] = true;
        }
        if (count == 0 && length(0, group) > 0) return new int[]{clipCell(pathCell(0, group, 0))};
        return Arrays.copyOf(order, count);
    }

    int rhythmSize(int group) { return rhythmOrder(group).length; }

    int rhythmHits(int group) {
        int count = 0;
        for (int cell : rhythmOrder(group)) if (gate(cell)) ++count;
        return count;
    }

    void euclideanRhythm(int group) {
        int[] order = rhythmOrder(group);
        int hits = Math.min(rhythmPulses, order.length);
        for (int i = 0; i < order.length; ++i) {
            int cell = order[i];
            if (!locked(0, cell)) setGate(cell, (i * hits) % order.length < hits);
        }
    }

    void randomizeRhythm(int group, Random random) {
        randomizeRhythm(group, 0, random);
    }

    void randomizeRhythm(int group, int sliceCount, Random random) {
        int[] order = rhythmOrder(group), weights = new int[order.length];
        int available = 0, totalWeight = 0;
        int needed = (order.length * density + 50) / 100;
        for (int i = 0; i < order.length; ++i) {
            int cell = order[i];
            if (locked(0, cell)) {
                if (gate(cell)) --needed;
            } else {
                setGate(cell, false);
                int weight = 100 + (i % 4 == 0 ? 4 * bias : 0);
                weights[i] = weight;
                totalWeight += weight;
                ++available;
            }
        }
        for (int drawn = 0; drawn < Math.min(needed, available); ++drawn) {
            int ticket = random.nextInt(totalWeight);
            for (int i = 0; i < weights.length; ++i) {
                ticket -= weights[i];
                if (ticket >= 0) continue;
                setGate(order[i], true);
                totalWeight -= weights[i];
                weights[i] = 0;
                break;
            }
        }
        if (sliceCount > 0) {
            for (int cell : order)
                if (gate(cell) && !locked(0, cell)) setSlice(group, cell, random.nextInt(sliceCount));
        }
    }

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
        // Store relative touch timing at a fixed resolution for existing pattern files.
        int duration = CAPTURE_TICKS;
        long elapsed = Math.max(1L, release - time[0]);
        int preceding = 0;
        for (int i = 0; i < count; ++i) {
            int end = duration;
            if (i + 1 < count) {
                int requested = (int) Math.round((double) (time[i + 1] - time[0]) / elapsed * duration);
                end = Math.max(preceding + 1, Math.min(duration - count + i + 1, requested));
            }
            values[h + 2 + i * 2] = path[i];
            values[h + 3 + i * 2] = end - preceding;
            preceding = end;
        }
    }

    void fill(int p, int group, boolean euclid, Random random) {
        int[] order = new int[CELLS];
        int count = 0;
        if (euclid && length(p, group) > 1) {
            boolean[] seen = new boolean[CELLS];
            for (int i = 0; i < length(p, group); ++i) {
                int c = pathCell(p, group, i);
                if (!containsCell(c)) continue;
                if (!seen[c]) order[count++] = c;
                seen[c] = true;
            }
        } else {
            for (int i = 0; i < CELLS; ++i) if (containsCell(i)) order[count++] = i;
        }
        int n = Math.min(pulses, count);
        for (int i = 0; i < count; i++) {
            int c = order[i];
            if (locked(p, c)) continue;
            // Keep existing non-pitch default accents, including the original pentatonic stride.
            int degree = random == null ? (c % COLS) + (c / COLS) * (scale == 2 ? 5 : 6) : random.nextInt(18);
            boolean accent = euclid ? (i * n) % count < n : degree % 3 == 0;
            switch (p) {
                case 0: break;
                case 1: set(p, c, accent ? 116 : 66); break;
                case 2: set(p, c, accent ? 100 : euclid ? 0 : 60); break;
                default: set(p, c, accent ? 2 : random != null && degree % 5 == 0 ? 1 : 0);
            }
        }
    }

    String label(int p, int c, int g) {
        if (p == 0) {
            if (!triggerHit(g, c)) return "---";
            if (group(g, 4) == 2) return "X";
        }
        return valueLabel(p, c, g);
    }

    String valueLabel(int p, int c, int g) {
        return valueLabel(p, c, g, value(p, c));
    }

    String valueLabel(int p, int c, int g, int v) {
        switch (p) {
            case 0:
                if (blank(g, c)) return "---";
                if (slices(g)) return sliceLabel(slice(g, c));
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
        SharedPreferences.Editor editor = store.edit();
        writePreferences(editor);
        editor.apply();
    }

    void writePreferences(SharedPreferences.Editor e) {
        ByteBuffer raw = ByteBuffer.allocate(WORDS * 4);
        for (int value : values) raw.putInt(value);
        e.putString("values.16.sampleEngines", Base64.getEncoder().encodeToString(raw.array()))
            .putInt("pulses", pulses).putInt("root", root).putInt("scale", scale)
            .putBoolean("noteNumbers", noteNumbers).putBoolean("pathScope", pathScope)
            .putInt("density", density).putInt("beatBias", bias).putInt("rhythmPulses", rhythmPulses)
            .putInt("mix.mutes", mutes);
        for (int i = 0; i < warpRefs.length; ++i) e.putString("pattern.warp." + i, warpRefs[i]);
        e.putInt("pattern.warp.bypass", warpBypass);
        for (int p = 0; p < PLANES; p++)
            for (int i = 0; i < MASK_WORDS; ++i) e.putLong("locks." + p + "." + i, locks[p][i]);
    }

    private void decode(String encoded) {
        if (encoded.isEmpty()) return;
        try {
            ByteBuffer raw = ByteBuffer.wrap(Base64.getDecoder().decode(encoded));
            if (raw.remaining() != WORDS * 4 && raw.remaining() != V0248_WORDS * 4 && raw.remaining() != ATTACK_CURVES * 4 && raw.remaining() != TIMING_PATHS * 4 && raw.remaining() != LEGACY_XY_RETURN * 4 && raw.remaining() != LEGACY_XY * 4 && raw.remaining() != SAMPLE_ENGINE_BASE * 4 && raw.remaining() != WEAVE_PATCH_BASE * 4 && raw.remaining() != GRAIN_PATCH_BASE * 4 && raw.remaining() != FILTER_PEAK_BASE * 4 && raw.remaining() != FULL_NOISE_BASE * 4 && raw.remaining() != FULL_TABLE_BASE * 4 && raw.remaining() != FULL_RESON_BASE * 4 && raw.remaining() != FULL_FM_BASE * 4 && raw.remaining() != COLLISION_PAIR_BASE * 4 && raw.remaining() != COLLISION_BASE * 4 && raw.remaining() != V021_WORDS * 4 && raw.remaining() != PHRASE_BASE * 4 && raw.remaining() != OLD_BUS_WORDS * 4 && raw.remaining() != OLD_MIX_WORDS * 4
                && raw.remaining() != MIX_FX * 4 && raw.remaining() != SLICE_BASE * 4
                && raw.remaining() != SYNTH_BASE * 4 && raw.remaining() != BURST_BASE * 4
                && raw.remaining() != DRUM_BASE * 4 && raw.remaining() != GATE_BASE * 4
                && raw.remaining() != VOICE_BASE * 4 && raw.remaining() != OLD_WORDS * 4) return;
            int[] saved = new int[raw.remaining() / 4];
            for (int i = 0; i < saved.length; i++) saved[i] = raw.getInt();
            int originalWords = saved.length;
            boolean legacyTiming = originalWords < DRUM_BASE;
            if (saved.length == OLD_WORDS) saved = migrate(saved);
            else if (saved.length != WORDS) {
                int[] expanded = values.clone();
                System.arraycopy(saved, 0, expanded, 0, saved.length);
                // 0.2.2 kept one note per group. Carry explicit remaps only, on the active engine.
                if (saved.length == VOICE_BASE) {
                    int[] priorDefaults = {36, 38, 42, 46};
                    for (int g = 0; g < GROUPS; ++g) {
                        int engine = saved[GROUP_BASE + g * GROUP_WORDS];
                        int note = saved[DRUM_NOTE_BASE + g];
                        if (!in(engine, 0, VoicePatch.ENGINES - 1) || !in(note, 0, 127)) return;
                        if (note != priorDefaults[g]) expanded[voiceIndex(g, engine, VoicePatch.NOTE)] = note;
                    }
                }
                saved = expanded;
            }
            if (saved == null) return;
            if (originalWords <= PAN_BASE) {
                // Early projects used fixed stereo positions and did not serialize pan.
                int[] legacyPan = {0, 8, 26, -24};
                System.arraycopy(legacyPan, 0, saved, PAN_BASE, GROUPS);
            }
            if (originalWords < WORDS) resetPhysicalEngines(saved);
            if (originalWords < V0248_WORDS) Arrays.fill(saved, ATTACK_CURVES, V0248_WORDS, 0);
            if (originalWords < GRAIN_PATCH_BASE) Arrays.fill(saved, FILTER_PEAK_BASE, GRAIN_PATCH_BASE, 0);
            migrateSampleTones(saved, originalWords);
            migrateCollisionWeights(saved, originalWords);
            if (!migrateLockKeys(saved, originalWords) || !valid(saved)) return;
            System.arraycopy(saved, 0, values, 0, WORDS);
            if (legacyTiming) restoreTimingModes();
        } catch (IllegalArgumentException ignored) {}
    }

    private void restoreTimingModes() {
        for (int p = 0; p < PLANES; ++p) {
            for (int g = 0; g < GROUPS; ++g) {
                int count = length(p, g), ticks = recordedTicks(p, g);
                for (int i = 0; i < count; ++i) {
                    if (dwell(p, g, i) == (i + 1) * ticks / count - i * ticks / count) continue;
                    setStraight(p, g, false);
                    break;
                }
            }
        }
    }

    private int[] migrate(int[] saved) {
        int[] expanded = values.clone();
        System.arraycopy(saved, 0, expanded, 0, 2);
        System.arraycopy(saved, OLD_GROUP_BASE, expanded, GROUP_BASE, GROUPS * GROUP_WORDS);
        for (int p = 0; p < PLANES; ++p) {
            for (int c = 0; c < OLD_CELLS; ++c)
                expanded[2 + p * CELLS + oldCell(c)] = saved[2 + p * OLD_CELLS + c];
            for (int g = 0; g < GROUPS; ++g) {
                int from = OLD_HEAD_BASE + (p * GROUPS + g) * OLD_HEAD_WORDS;
                int to = head(p, g);
                int count = saved[from];
                if (!in(count, 1, 64)) return null;
                expanded[to] = count;
                expanded[to + 1] = saved[from + 1];
                for (int i = 0; i < count; ++i) {
                    int address = saved[from + 2 + 2 * i];
                    if (!in(address, 0, OLD_CELLS - 1)) return null;
                    expanded[to + 2 + 2 * i] = oldCell(address);
                    expanded[to + 3 + 2 * i] = saved[from + 3 + 2 * i];
                }
            }
        }
        return expanded;
    }

    private boolean valid(int[] saved) {
        if (!in(saved[0], MIN_BPM, MAX_BPM) || !in(saved[1], 0, (1 << SHEETS) - 1) || !in(saved[STRAIGHT], 0, (1 << (SHEETS * GROUPS)) - 1)) return false;
        for (int p = 0; p < SHEETS; ++p) {
            if (p != MICROTIME) for (int c = 0; c < CELLS; ++c)
                if (!in(saved[2 + p * CELLS + c], 0, MAX[p])) return false;
            for (int g = 0; g < GROUPS; ++g) {
                int h = head(p, g);
                if (!in(saved[h], 0, POINTS) || !in(saved[h + 1] & RATE_MASK, 0, RATE_STEP_TICKS.length - 1)
                        || !in(saved[h + 1] >>> 4, 0, GRID_TICKS.length - 1)) return false;
                for (int i = 0; i < saved[h]; i++) {
                    int visit = saved[h + 2 + i * 2];
                    if (!in(visit >> 8, p == 0 ? -MAX_MICROTIME_MS : 0, p == 0 ? ZERO_MICROTIME_OVERRIDE : 0)
                            || !in(saved[h + 3 + i * 2], 1, PPQN * 16)) return false;
                }
            }
        }
        for (int g = 0; g < GROUPS; ++g) {
            int base = GROUP_BASE + g * GROUP_WORDS;
            if (!in(saved[base], 0, VoicePatch.ENGINES - 1) || !in(saved[base + 1], 0, 100)
                || !in(saved[base + 2], 1, 3) || !in(saved[base + 3], 0, 15)
                || !in(saved[base + 4], 0, usesRegions(saved[base]) ? SLICE_MODE : 2) || !in(saved[base + 5], 2, 16)
                || !in(saved[DRUM_NOTE_BASE + g], 0, 127) || !in(saved[PAN_BASE + g], -100, 100)) return false;
        }
        for (int g = 0; g < GROUPS; ++g) {
            if (!in(saved[SYNTH_BASE + g], VoicePatch.FM, VoicePatch.FULL_TABLE)) return false;
            for (int model = 0; model < VoicePatch.SYNTHS; ++model)
                for (int field = VoicePatch.BODY; field <= VoicePatch.WT_NOISE; ++field)
                    if (!in(saved[voiceIndex(g, model, field)], VoicePatch.min(field), VoicePatch.max(field))) return false;
        }
        for (int c = 0; c < CELLS; ++c) if (!in(saved[GATE_BASE + c], 0, 1)) return false;
        for (int i = SLICE_BASE; i < GRID_SIZE; ++i)
            if (!in(saved[i] >> 8, -MAX_MICROTIME_MS, MAX_MICROTIME_MS)) return false;
        if (!in(saved[GRID_SIZE], 0, GRID_SIZES_BY_CODE.length - 1) || !in(saved[LOCK_BYPASS], 0, LOCK_BYPASS_FLAG | LOCK_GLIDE_ALL_FLAG)
                || !in(saved[LOCK_COUNT], 0, LOCK_CAPACITY)) return false;
        for (int i = ATTACK_CURVES; i < V0248_WORDS; ++i) if (!in(saved[i], -100, 100)) return false;
        int lastKey = -1;
        for (int i = 0; i < saved[LOCK_COUNT]; ++i) {
            int key = saved[LOCK_BASE + i * 2], field = key % LOCK_FIELDS;
            int packed = saved[LOCK_BASE + i * 2 + 1], value = lockValue(packed);
            if (!in(key, lastKey + 1, GROUPS * CELLS * LOCK_FIELDS - 1) || field == VoicePatch.NOTE
                    || (packedGlide(packed) && !supportsLockGlide(field, value))
                    || VoicePatch.clamp(field, value) != value) return false;
            lastKey = key;
        }
        for (int i = FILTER_PEAK_BASE; i < GRAIN_PATCH_BASE; ++i)
            if (VoicePatch.clamp(VoicePatch.PEAK_CUTOFF, saved[i]) != saved[i]) return false;
        for (int g = 0; g < GROUPS; ++g)
            for (int engine = 0; engine < VoicePatch.ENGINES; ++engine)
                for (int field = 0; field < VoicePatch.DEFAULTS[engine].length; ++field)
                    if (!in(saved[voiceIndex(g, engine, field)], VoicePatch.min(field), VoicePatch.max(field)))
                        return false;
        for (int g = 0; g < GROUPS; ++g)
            for (int model = CUT_MODEL; model < VoicePatch.FULL_NOISE_MODEL; ++model)
                for (int field : VoicePatch.phraseFields(model))
                    if (!in(saved[voiceIndex(g, model, field)], VoicePatch.min(field), VoicePatch.max(field))) return false;
        for (int g = 0; g < GROUPS; ++g)
            for (int field : VoicePatch.GLITCH_FIELDS)
                if (!in(saved[voiceIndex(g, 0, field)], VoicePatch.min(field), VoicePatch.max(field))) return false;
        for (int slot = 0; slot < Burst.SLOTS; ++slot) {
            int start = burst(slot);
            if (!in(saved[start], 1, Burst.EVENTS)) return false;
            int previous = 0;
            for (int i = 0; i < Burst.EVENTS; ++i) {
                int event = start + 1 + i * 3, time = saved[event];
                if (!in(time, i < saved[start] ? previous : 0, 999)
                    || !in(saved[event + 1], -48, 48) || !in(saved[event + 2], 1, 200)) return false;
                previous = time;
            }
        }
        for (int g = 0; g < GROUPS; ++g) {
            int base = collision(g), model = saved[base + 1], synth = saved[base + 2];
            if (!in(saved[base], 0, 100) || !in(model, 0, VoicePatch.ENGINES - 1)
                    || !in(synth, VoicePatch.FM, VoicePatch.FULL_TABLE) || !in(saved[base + 3], 0, 2)) return false;
            for (int other = 0; other < GROUPS; ++other)
                if (!in(saved[COLLISION_PAIR_BASE + g * GROUPS + other], 0, g == other ? 0 : 100)) return false;
            int patch = base + COLLISION_HEADER;
            for (int i = 0; i < VoicePatch.WORDS; ++i)
                if (!in(saved[patch + i], VoicePatch.min(i), VoicePatch.max(i))) return false;
            if (VoicePatch.fullTone(model, synth) != null) continue;
            int[] fields = model >= CUT_MODEL ? VoicePatch.phraseFields(model) : EMPTY_FIELDS;
            for (int i = 0; i < fields.length; ++i) {
                int field = fields[i];
                if (!in(saved[patch + VoicePatch.WORDS + i], VoicePatch.min(field), VoicePatch.max(field))) return false;
            }
        }
        for (int g = 0; g < GROUPS; ++g)
            for (int model = -1; model < VoicePatch.SYNTHS; ++model)
                for (int field = FullFmPatch.FIRST; field < FullNoisePatch.FIRST; ++field)
                    if (!in(saved[extendedVoiceIndex(g, model, field)], VoicePatch.min(field), VoicePatch.max(field)))
                        return false;
        for (int g = 0; g < GROUPS; ++g)
            for (int field : FullNoisePatch.DEFINITION.fields)
                if (!in(saved[extendedVoiceIndex(g, VoicePatch.FULL_NOISE_MODEL, field)], VoicePatch.min(field), VoicePatch.max(field))
                        || !in(saved[extendedVoiceIndex(g, -1, field)], VoicePatch.min(field), VoicePatch.max(field)))
                    return false;
        for (int g = 0; g < GROUPS; ++g) {
            for (int model = VoicePatch.LEGACY_MODEL_COUNT; model < VoicePatch.ENGINES; ++model) {
                int peak = saved[voiceIndex(g, model, VoicePatch.PEAK_CUTOFF)];
                if (VoicePatch.clamp(VoicePatch.PEAK_CUTOFF, peak) != peak) return false;
            }
        }
        for (int model = MembraneKickPatch.ID; model <= ScannedPatch.ID; ++model) {
            if (!validSampleTone(saved, model, VoicePatch.fullTone(model, 0))) return false;
            for (int g = 0; g < GROUPS; ++g) {
                int peak = saved[voiceIndex(g, model, VoicePatch.PEAK_CUTOFF)];
                if (VoicePatch.clamp(VoicePatch.PEAK_CUTOFF, peak) != peak
                    || !in(saved[voiceIndex(g, model, VoicePatch.AMP_CURVE)], -100, 100)
                    || !in(saved[voiceIndex(g, model, VoicePatch.FILTER_CURVE)], -100, 100)) return false;
            }
        }
        return validSampleTone(saved, LowformPatch.MODEL, LowformPatch.PAGES)
            && validSampleTone(saved, MotionPatch.MODEL, MotionPatch.PAGES)
            && validSampleTone(saved, GRAIN_MODEL, GrainPatch.DEFINITION)
            && validSampleTone(saved, WEAVE_MODEL, WeavePatch.DEFINITION)
            && validSampleTone(saved, SamplePatch.SAMPLE, SamplePatch.SAMPLE_PAGES)
            && validSampleTone(saved, SamplePatch.SLICE, SamplePatch.SLICE_PAGES)
            && validSampleTone(saved, SamplePatch.CUT, SamplePatch.CUT_PAGES)
            && validSampleTone(saved, SamplePatch.TEXTURE, SamplePatch.TEX_PAGES)
            && validSampleTone(saved, SamplePatch.WAVESET, SamplePatch.WAVE_PAGES)
            && MixEffects.valid(saved, MIX_FX);
    }

    private static boolean validSampleTone(int[] saved, int model, TonePages tone) {
        for (int g = 0; g < GROUPS; ++g)
            for (int field : tone.fields) {
                int min = VoicePatch.min(field), max = VoicePatch.max(field);
                if (!in(saved[extendedVoiceIndex(g, model, field)], min, max)
                        || !in(saved[extendedVoiceIndex(g, -1, field)], min, max)) return false;
            }
        return true;
    }

    private static boolean in(int value, int min, int max) { return value >= min && value <= max; }
}
