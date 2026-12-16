package com.s3g.trkr;

import com.s3g.trkr.TonePages.Parameter;
import java.util.List;

/** Stereo Ambi Membrane Kick editor and factory patches from s3g-dsp. */
final class MembraneKickPatch {
    // Keep these indices in the order of native/MembraneKick.h.
    static final int ID = 17, COUNT = 17, FIRST = VoicePatch.FILTER_CURVE + 1;
    static final int TUNE = FIRST + 0, DROP = FIRST + 1, SWEEP = FIRST + 2, DECAY = FIRST + 3, DAMP = FIRST + 4, PUNCH = FIRST + 5, CLICK = FIRST + 6, DRIVE = FIRST + 7,
            SHAPE = FIRST + 8, AMOUNT = FIRST + 9, STRIKE_MODE = FIRST + 10, X = FIRST + 11, Y = FIRST + 12, VELOCITY = FIRST + 13, WIDTH = FIRST + 14, OUTPUT = FIRST + 15, HIGH_PASS = FIRST + 16;

    static final TonePages PAGES = new TonePages(FIRST, new String[]{"BODY", "STRIKE", "OUTPUT"},
            new int[][] {
                {TUNE, DROP, SWEEP, DECAY, DAMP, SHAPE, AMOUNT},
                {STRIKE_MODE, X, Y, PUNCH, CLICK, DRIVE, VELOCITY},
                {HIGH_PASS, WIDTH, OUTPUT}
            }, new Parameter[] {
                new Parameter("FUNDAMENTAL", "HZ", 25, 90, 43, 1, 1, "Hz", false),
                new Parameter("PITCH DROP", "DROP", 0, 480, 310, 1, 10, "st", false),
                new Parameter("DROP TIME", "TIME", 5, 250, 42, 1, 1, "ms", false),
                new Parameter("BODY DECAY", "DEC", 80, 6000, 1450, 10, 1, "ms", true),
                new Parameter("DAMPING", "DAMP", 0, 100, 26, 1, 1, "%", false),
                new Parameter("PUNCH", "PNCH", 0, 100, 76, 1, 1, "%", false),
                new Parameter("BEATER CLICK", "CLIK", 0, 100, 16, 1, 1, "%", false),
                new Parameter("DRIVE", "DRIV", 0, 100, 28, 1, 1, "%", false),
                new Parameter("SHAPE", "SHAP", 0, 4, 0, 1, 1, "", false,
                        "CIRCLE", "ELLIPSE", "SQUARE", "TRIANGLE", "IRREGULAR"),
                new Parameter("SHAPE AMOUNT", "AMT", 0, 100, 72, 1, 1, "%", false),
                new Parameter("STRIKE POSITION", "MODE", 0, 3, 0, 1, 1, "", false,
                        "FIXED", "RANDOM AREA", "RANDOM RIM", "CROSSING"),
                new Parameter("STRIKE X", "X", -100, 100, 18, 1, 1, "%", false),
                new Parameter("STRIKE Y", "Y", -100, 100, -8, 1, 1, "%", false),
                new Parameter("VELOCITY RESPONSE", "VEL", 0, 100, 100, 1, 1, "%", false),
                new Parameter("STEREO WIDTH", "WID", 0, 100, 100, 1, 1, "%", false),
                new Parameter("OUTPUT", "OUT", -600, 60, -80, 5, 10, "dB", false),
                new Parameter("HIGH PASS", "HPF", 0, 231, 0, 1, 1, "Hz", false) {
                    @Override String display(int value) {
                        return value == 0 ? "OFF" : (value + 19) + " Hz";
                    }
                    @Override double sliderPosition(int value) { return value == 0 ? 0 : .0625 + .9375 * Math.log((value + 19) / 20.0) / Math.log(12.5); }
                    @Override int sliderValue(double position) { return position < .0625 ? 0 : (int)Math.round(20 * Math.pow(12.5, (position - .0625) / .9375)) - 19; }
                }
            }, (field, values) -> {
                if (field == AMOUNT) return values.applyAsInt(SHAPE) != 0;
                if (field == SWEEP) return values.applyAsInt(DROP) != 0;
                if (field == X || field == Y) return values.applyAsInt(STRIKE_MODE) == 0;
                return true;
            }, SHAPE, DROP, STRIKE_MODE);

    static SoundPresets.Preset[] presets() {
        List<SoundPresets.Preset> presets = new java.util.ArrayList<>();
        add(presets, "Deep City", "Deep bass with a broad stereo body");
        add(presets, "Crossing Skin", "Grid position sets the strike on the membrane",
                STRIKE_MODE, 3, CLICK, 30);
        add(presets, "Quad Bass 43", "Fast drop into a focused 43 Hz fundamental",
                DROP, 380, SWEEP, 38, DECAY, 1250, DAMP, 52, PUNCH, 95,
                CLICK, 8, DRIVE, 24, X, 5, Y, -2, AMOUNT, 0);
        add(presets, "Trunk Pressure 38", "Driven 38 Hz body with a lingering tail",
                SHAPE, 1, TUNE, 38, DROP, 320, SWEEP, 56, DECAY, 2400,
                DAMP, 48, PUNCH, 88, CLICK, 4, DRIVE, 52, X, 12,
                Y, -5, AMOUNT, 45);
        add(presets, "Miami Long Tail", "Clean sub with a slower downward glide",
                TUNE, 46, DROP, 260, SWEEP, 78, DECAY, 3600, DAMP, 62,
                PUNCH, 74, CLICK, 3, DRIVE, 18, X, 2, Y, 1,
                AMOUNT, 0);
        add(presets, "Hard Floor", "Short impact with a hard beater",
                TUNE, 52, DROP, 440, SWEEP, 21, DECAY, 720, DAMP, 30,
                PUNCH, 100, CLICK, 38, DRIVE, 68, X, 26, Y, -12,
                AMOUNT, 0);
        add(presets, "Wide Ellipse", "Off-center elliptical membrane",
                SHAPE, 1, TUNE, 41, DROP, 340, SWEEP, 46, DECAY, 1650,
                DAMP, 33, PUNCH, 82, CLICK, 12, DRIVE, 30, X, 42,
                Y, -18, AMOUNT, 88);
        add(presets, "Four Corners", "Square membrane with randomized area strikes",
                SHAPE, 2, TUNE, 44, DROP, 300, SWEEP, 34, DECAY, 1300,
                DAMP, 24, PUNCH, 78, CLICK, 18, DRIVE, 42, STRIKE_MODE, 1,
                X, 34, Y, 31, AMOUNT, 92);
        add(presets, "Triangle Rumble", "Low triangular body with a long dark decay",
                SHAPE, 3, TUNE, 35, DROP, 280, SWEEP, 70, DECAY, 4200,
                DAMP, 68, PUNCH, 84, CLICK, 2, DRIVE, 35, X, -22,
                Y, 30, AMOUNT, 86);
        add(presets, "Broken Boom", "Irregular membrane with randomized rim strikes",
                SHAPE, 4, TUNE, 48, DROP, 200, SWEEP, 30, DECAY, 1100,
                DAMP, 10, PUNCH, 70, CLICK, 28, DRIVE, 75, STRIKE_MODE, 2,
                X, 55, Y, -33, AMOUNT, 94);
        add(presets, "Foundation 40", "Dark 40 Hz foundation with restrained upper modes",
                TUNE, 40, DROP, 220, SWEEP, 65, DECAY, 2800, DAMP, 74,
                PUNCH, 92, CLICK, 2, DRIVE, 30, X, 4, Y, -2,
                AMOUNT, 0);
        add(presets, "Scoop Warmth 44", "Rounded 44 Hz weight and warm drive",
                SHAPE, 1, TUNE, 44, DROP, 180, SWEEP, 78, DECAY, 2100,
                DAMP, 58, PUNCH, 80, CLICK, 3, DRIVE, 48, X, 16,
                Y, -6, AMOUNT, 38);
        add(presets, "Version Space 37", "Long clean 37 Hz body",
                TUNE, 37, DROP, 140, SWEEP, 105, DECAY, 4000, DAMP, 82,
                PUNCH, 86, CLICK, 0, DRIVE, 20, X, 2, Y, 0,
                AMOUNT, 0);
        add(presets, "Clash Cut 50", "Short, hard 50 Hz impact",
                SHAPE, 2, TUNE, 50, DROP, 420, SWEEP, 24, DECAY, 820,
                DAMP, 42, PUNCH, 100, DRIVE, 65, X, 20, Y, -10,
                AMOUNT, 22);
        add(presets, "Three-Stack 42", "Threefold membrane with a broad stereo body",
                SHAPE, 3, TUNE, 42, DROP, 260, SWEEP, 48, DECAY, 1650,
                DAMP, 62, PUNCH, 88, CLICK, 4, DRIVE, 36, X, 3,
                Y, 2, AMOUNT, 38);
        return presets.toArray(new SoundPresets.Preset[0]);
    }

    private static void add(List<SoundPresets.Preset> presets, String name, String detail, int... changes) {
        presets.add(SoundPresets.synthPreset(name, detail, ID, changes));
    }

    private MembraneKickPatch() {}
}
