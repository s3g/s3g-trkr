package com.s3g.trkr;

import static com.s3g.trkr.VoicePatch.*;

/** Factory starting points for the existing editable voice parameters. */
final class SoundPresets {
    static final int SAMPLE = 3, SLICE = 4, SAMPLE_MODEL = 6;
    static final String[] ENGINES = {SYNTH_NAMES[FM], SYNTH_NAMES[RESON], SYNTH_NAMES[TABLE], "SAMPLE", "SLICE"};
    private static final String[] DRUM_TYPES = {"KICK", "SNARE", "HAT", "METAL", "TOM", "CLAP"};
    private static final String[] SAMPLE_TYPES = {"ONE-SHOT", "PITCHED", "SPEED"};
    private static final String[] SLICE_TYPES = {"EQUAL", "WAV CUES"};
    private static final int[] SAMPLE_MODES = {2, 0, 1};

    private static final Preset DEFAULT = preset("Default", "Factory settings");
    private static final Preset EIGHT_SLICES = slices("Default", "Eight equal slices", 8);
    private static final Preset[][][] DRUMS = {
        {
            withDefault(preset("Sub Drop", "Low body and a long pitch fall", TUNE, -9, DECAY, 380, GATE, 425,
                    BEND, 43, SWEEP, 108, IMPACT, 8, CUTOFF, 2200),
                preset("Dry Punch", "Short body with a hard front", DECAY, 96, GATE, 125, RELEASE, 26,
                    BEND, 19, SWEEP, 32, IMPACT, 57, INDEX, 92)),
            withDefault(preset("Wire Snap", "Bright wire noise and a fast tail", DECAY, 98, INDEX, 318,
                    NOISE, 92, NOISE_DECAY, 135, CUTOFF, 8300, IMPACT, 63),
                preset("Paper Crack", "Short, papery body", TUNE, 4, DECAY, 54, GATE, 82,
                    INDEX, 66, NOISE, 48, NOISE_DECAY, 74, CUTOFF, 3100)),
            withDefault(preset("Tin Tick", "Tight, pitched tick", DECAY, 34, GATE, 52, RATIO, 287,
                    INDEX, 230, NOISE, 27, IMPACT, 32),
                preset("Air Wash", "Long, airy noise", DECAY, 200, GATE, 230, RELEASE, 88,
                    NOISE, 98, NOISE_DECAY, 430, CUTOFF, 11300, INDEX, 61)),
            withDefault(preset("Steel Ping", "Singing metal with a sharp onset", TUNE, 5, DECAY, 430, GATE, 460,
                    RATIO, 242, INDEX, 390, IMPACT, 44, NOISE, 9),
                preset("Brake Dust", "Low, noisy metal scrape", TUNE, -7, DECAY, 170, INDEX, 510,
                    NOISE, 83, NOISE_DECAY, 160, CUTOFF, 4100)),
            withDefault(preset("Low Hide", "Low tom with a long body", TUNE, -8, DECAY, 370, GATE, 410,
                    BEND, 19, SWEEP, 88, NOISE, 4, CUTOFF, 2400),
                preset("Rim Knock", "Higher pitch and a tight decay", TUNE, 7, DECAY, 65, GATE, 90,
                    BEND, 4, INDEX, 192, IMPACT, 62)),
            withDefault(preset("Hand Stack", "Dense, bright air", DECAY, 150, NOISE, 96, NOISE_DECAY, 295,
                    CUTOFF, 7000, INDEX, 174),
                preset("Short Slap", "Dry transient with a narrow tail", DECAY, 68, GATE, 100, RELEASE, 39,
                    NOISE, 62, NOISE_DECAY, 90, IMPACT, 71))
        },
        {
            withDefault(preset("Floor Cavity", "Low, ringing shell", TUNE, -6, DECAY, 480, GATE, 490,
                    RING, 1050, DAMP, 26, BRIGHT, 26, STRIKE, 30, POSITION, 32),
                preset("Felt Beater", "Damped shell and soft impact", DECAY, 165, GATE, 210,
                    RING, 340, DAMP, 85, BRIGHT, 24, STRIKE, 18, CUTOFF, 2600)),
            withDefault(preset("Room Wire", "Open shell and loose wire", DECAY, 235, GATE, 280,
                    RING, 475, DAMP, 39, BRIGHT, 80, RES_NOISE, 89, CUTOFF, 7500),
                preset("Pressed Skin", "Damped snare with a tight pop", DECAY, 90, GATE, 120,
                    RING, 130, DAMP, 92, STRIKE, 77, RES_NOISE, 39, TUNE, 3)),
            withDefault(preset("Pinch Hat", "Very short and bright", DECAY, 32, GATE, 46, RELEASE, 22,
                    RING, 50, DAMP, 91, BRIGHT, 100, POSITION, 73),
                preset("Loose Foil", "Light ringing metal tail", DECAY, 270, GATE, 310,
                    RING, 490, DAMP, 32, POSITION, 62, RES_NOISE, 81, STRETCH, 127)),
            withDefault(preset("Glass Bell", "Long bright modes", DECAY, 620, GATE, 650,
                    RING, 1420, BRIGHT, 94, DAMP, 18, RES_NOISE, 9, TUNE, 4),
                preset("Bent Plate", "Darker, stretched metal", DECAY, 300, GATE, 345,
                    RING, 610, BRIGHT, 46, STRETCH, 149, POSITION, 83, TUNE, -5)),
            withDefault(preset("Hollow Skin", "Deep shell with round decay", TUNE, -7, DECAY, 485, GATE, 490,
                    RING, 980, DAMP, 28, STRIKE, 23, POSITION, 12),
                preset("Stick Rim", "Very short, off-center strike", TUNE, 8, DECAY, 74, GATE, 110,
                    POSITION, 88, RING, 180, BRIGHT, 85, STRIKE, 88)),
            withDefault(preset("Room Hands", "Short shell with spreading noise", DECAY, 220, GATE, 260,
                    RING, 300, BRIGHT, 80, RES_NOISE, 96, POSITION, 62),
                preset("Dry Palms", "High damping and a fast slap", DECAY, 82, GATE, 110, RELEASE, 48,
                    RING, 95, DAMP, 94, STRIKE, 78, RES_NOISE, 63))
        },
        {
            withDefault(preset("Sine Thump", "Clean sub and a short attack", BANK, 0, SHAPE, 4, SCAN, 8,
                    TUNE, -7, DECAY, 370, GATE, 400, WT_IMPACT, 16, WT_NOISE, 0),
                preset("Saw Punch", "Grainy attack and fast scan", BANK, 2, SHAPE, 27, SCAN, 85,
                    SCAN_DECAY, 52, WT_BEND, 36, DECAY, 105, GATE, 140, CUTOFF, 5400)),
            withDefault(preset("Odd Wire", "Hollow harmonics and strong noise", BANK, 3, SHAPE, 47, SCAN, 77,
                    SCAN_DECAY, 140, WT_NOISE, 93, WT_IMPACT, 59, CUTOFF, 6500),
                preset("Form Snap", "Formant sweep through a dry body", BANK, 5, SHAPE, 54, SCAN, -45,
                    SCAN_DECAY, 68, WT_NOISE, 36, DECAY, 87, GATE, 115)),
            withDefault(preset("Glass Fleck", "Tiny glass-like accent", BANK, 7, SHAPE, 40, SCAN, 39,
                    GATE, 45, DECAY, 37, WT_NOISE, 44, WT_SWEEP, 29),
                preset("Hollow Air", "Noisy hat with a receding scan", BANK, 6, SHAPE, 82, SCAN, -71,
                    SCAN_DECAY, 230, WT_NOISE, 90, DECAY, 193, GATE, 230)),
            withDefault(preset("Chrome Sweep", "Bright wave scan through ringing modes", BANK, 4, SHAPE, 16,
                    SCAN, 100, SCAN_DECAY, 390, WT_NOISE, 14, DECAY, 500, GATE, 540),
                preset("Fractured Glass", "Short, rough glass hit", BANK, 7, SHAPE, 64, SCAN, -60,
                    SCAN_DECAY, 124, WT_IMPACT, 61, WT_NOISE, 50, DECAY, 151)),
            withDefault(preset("Round Shell", "Rounded low tom with a deep drop", BANK, 1, SHAPE, 14, WT_BEND, 29,
                    WT_SWEEP, 150, TUNE, -8, DECAY, 300, GATE, 345),
                preset("Hollow Tap", "Short, high knock", BANK, 6, SHAPE, 68, SCAN, -33,
                    SCAN_DECAY, 53, TUNE, 7, DECAY, 64, GATE, 95, WT_IMPACT, 65)),
            withDefault(preset("Diffuse Hands", "A wide scan and a noisy tail", BANK, 5, SHAPE, 21, SCAN, 78,
                    SCAN_DECAY, 230, WT_NOISE, 93, DECAY, 189, GATE, 240),
                preset("Odd Slap", "Short, coarse clap", BANK, 3, SHAPE, 78, SCAN, -64,
                    SCAN_DECAY, 63, WT_NOISE, 57, WT_IMPACT, 70, GATE, 112, DECAY, 88))
        }
    };
    private static final Preset[][] SAMPLES = {
        withDefault(preset("Short Gate", "A tight percussion envelope", GATE, 155, RELEASE, 30),
            preset("Muted Hit", "Dark, short playback", GATE, 260, RELEASE, 66, CUTOFF, 2350)),
        withDefault(preset("Soft Fade", "Gentle attack and a longer release", ATTACK, 45, RELEASE, 310, CUTOFF, 9800),
            preset("Filtered Note", "Voiced sample with a soft filter", CUTOFF, 2700, RESONANCE, 17, RELEASE, 185)),
        withDefault(preset("Tape Tail", "Rolled-off tone and a long release", ATTACK, 8, CUTOFF, 3400, RELEASE, 430),
            preset("Chop Gate", "Fast cutoff for stuttered playback", GATE, 98, RELEASE, 24, CUTOFF, 12100))
    };
    private static final Preset[][] SLICE_PRESETS = {
        {EIGHT_SLICES,
            slices("Four Quarters", "Four broad cuts with a short release", 4, RELEASE, 65),
            slices("Sixteen Grid", "Sixteen tight cuts", 16, GATE, 150, RELEASE, 28, CUTOFF, 12800)},
        withDefault(preset("Marker Stab", "Short marked slice envelope", GATE, 118, RELEASE, 23),
            preset("Marker Soft", "Gentle front and a longer tail", ATTACK, 20, RELEASE, 260, CUTOFF, 8500))
    };

    static final class Preset {
        final String name, detail;
        final int sliceCount;
        private final int[] changes;

        private Preset(String name, String detail, int sliceCount, int[] changes) {
            this.name = name;
            this.detail = detail;
            this.sliceCount = sliceCount;
            this.changes = changes;
        }

        private int value(int model, int field) {
            for (int i = 0; i < changes.length; i += 2)
                if (changes[i] == field) return changes[i + 1];
            return defaultFor(model, field);
        }

        boolean matches(Pattern pattern, int head, int engine, int model) {
            if (sliceCount != 0 && pattern.group(head, 5) != sliceCount) return false;
            for (int field = ATTACK; field < WORDS; ++field)
                if (pattern.voice(head, model, field) != value(model, field)) return false;
            if (engine < SAMPLE) {
                for (int field : ENV_FIELDS[2 + engine])
                    if (pattern.voice(head, model, field) != value(model, field)) return false;
            }
            return true;
        }

        void apply(Pattern pattern, int head, int engine, int model) {
            for (int field = ATTACK; field < WORDS; ++field)
                pattern.setVoice(head, model, field, value(model, field));
            if (engine < SAMPLE)
                for (int field : ENV_FIELDS[2 + engine]) pattern.setVoice(head, model, field, value(model, field));
            if (sliceCount != 0) pattern.setGroup(head, 5, sliceCount);
        }
    }

    private static Preset preset(String name, String detail, int... changes) {
        return new Preset(name, detail, 0, changes);
    }

    private static Preset slices(String name, String detail, int count, int... changes) {
        return new Preset(name, detail, count, changes);
    }

    private static Preset[] withDefault(Preset first, Preset second) { return new Preset[]{DEFAULT, first, second}; }

    static int engine(Pattern pattern, int head) {
        int model = pattern.group(head, 0);
        return model < SYNTHS ? pattern.synth(head) : model == SAMPLE_MODEL ? SAMPLE : SLICE;
    }

    static int type(Pattern pattern, int head, int engine, boolean fileCues) {
        if (engine == SLICE) return fileCues ? 1 : 0;
        if (engine == SAMPLE) {
            int mode = pattern.group(head, 4);
            for (int i = 0; i < SAMPLE_MODES.length; ++i) if (mode == SAMPLE_MODES[i]) return i;
            return 0;
        }
        int model = pattern.group(head, 0);
        return model < SYNTHS ? model : head;
    }

    static String[] types(int engine) {
        return engine == SLICE ? SLICE_TYPES : engine == SAMPLE ? SAMPLE_TYPES : DRUM_TYPES;
    }

    static int model(int engine, int type) {
        return engine == SLICE ? Pattern.SLICE_MODEL : engine == SAMPLE ? SAMPLE_MODEL : type;
    }

    static Preset[] options(int engine, int type) {
        return engine == SLICE ? SLICE_PRESETS[type] : engine == SAMPLE ? SAMPLES[type] : DRUMS[engine][type];
    }

    static String name(Pattern pattern, int head, int engine, int type) {
        for (Preset preset : options(engine, type))
            if (preset.matches(pattern, head, engine, model(engine, type))) return preset.name;
        return "Edited";
    }

    static void apply(Pattern pattern, int head, int engine, int type, Preset preset) {
        int previous = pattern.group(head, 0), model = model(engine, type);
        pattern.setGroup(head, 0, model);
        if (engine < SAMPLE) pattern.setSynth(head, engine);
        else if (engine == SAMPLE) pattern.setGroup(head, 4, SAMPLE_MODES[type]);
        else if (previous != Pattern.SLICE_MODEL) pattern.setGroup(head, 4, Pattern.SLICE_MODE);
        if (preset != null) preset.apply(pattern, head, engine, model);
    }

    private SoundPresets() {}
}
