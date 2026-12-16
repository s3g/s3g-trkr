package com.s3g.trkr;

import static com.s3g.trkr.SoundPresets.*;
import static com.s3g.trkr.VoicePatch.*;

/** Melodic patches and envelopes shared with ROUT's SYNTH instrument. */
final class SynthPresets {
    static final String[] CATEGORIES = {"Bass", "Pad"};

    private static final SoundPresets.Preset[][] FM_FULL = {
        {
            bass(FM_FULL_ENGINE, "FM Bass", "Low two-operator tone with feedback",
                FullFmPatch.ALGORITHM, 0, FullFmPatch.TUNE, -120, FullFmPatch.INDEX1, 300,
                FullFmPatch.FEEDBACK, 15, FullFmPatch.HARM, -25, FullFmPatch.CUTOFF, 6000,
                FullFmPatch.DECAY1, 350, FullFmPatch.END1, 35, FullFmPatch.END2, 0),
            bass(FM_FULL_ENGINE, "Soft FM Bass", "Round carrier and a subdued second operator", FullFmPatch.RATIO1, 10000, FullFmPatch.INDEX1, 95, FullFmPatch.FEEDBACK, 4,
                FullFmPatch.END1, 60, FullFmPatch.CUTOFF, 3200)
        },
        {
            pad(FM_FULL_ENGINE, "FM Pad", "Detuned operators with a slow rise in modulation",
                FullFmPatch.ALGORITHM, 1, FullFmPatch.RATIO2, 5000, FullFmPatch.INDEX1, 200,
                FullFmPatch.INDEX2, 100, FullFmPatch.ATTACK1, 800, FullFmPatch.ATTACK2, 1500,
                FullFmPatch.DECAY1, 1200, FullFmPatch.DECAY2, 1800, FullFmPatch.END1, 80,
                FullFmPatch.END2, 50, FullFmPatch.DETUNE, 90, FullFmPatch.HARM, 20),
            pad(FM_FULL_ENGINE, "Glass FM", "Soft upper partials with a slow second operator",
                FullFmPatch.ALGORITHM, 2, FullFmPatch.RATIO2, 30000, FullFmPatch.INDEX1, 105,
                FullFmPatch.INDEX2, 180, FullFmPatch.ATTACK2, 580, FullFmPatch.END2, 75)
        }
    };

    private static final SoundPresets.Preset[][] LOWFORM = {
        {
            bass(LOWFORM_ENGINE, "Lowform Acid", "Resonant ladder bass with a short sweep",
                LowformPatch.BODY, 2, LowformPatch.FILTER_CUTOFF, 900,
                LowformPatch.FILTER_ENV, 30, LowformPatch.FILTER_DECAY, 220),
            bass(LOWFORM_ENGINE, "Lowform Rave", "Folded bass over a clean foundation",
                LowformPatch.BODY, 3, LowformPatch.FILTER_CUTOFF, 1600, LowformPatch.PUNCH, 12)
        },
        {
            pad(LOWFORM_ENGINE, "Lowform Swarm", "Seven-voice body with a slow amp rise",
                LowformPatch.BODY, 1, LowformPatch.FILTER_CUTOFF, 2600, LowformPatch.PUNCH, 0, LowformPatch.FILTER_ENV, 4),
            pad(LOWFORM_ENGINE, "Lowform Throat", "Formant body with a sustained low foundation",
                LowformPatch.BODY, 4, LowformPatch.FILTER_CUTOFF, 6000, LowformPatch.PUNCH, 0,
                LowformPatch.FILTER_ENV, 2)
        }
    };

    private static final SoundPresets.Preset[][] NOISE_FULL = {
        {
            bass(NOISE_FULL_ENGINE, "Noise Sub", "Narrow harmonic noise bands around the played pitch", FullNoisePatch.COUNT_BANDS, 30, FullNoisePatch.FIRST + 9, 13,
                FullNoisePatch.FIRST + 4, 2, FullNoisePatch.FIRST + 10, -120),
            bass(NOISE_FULL_ENGINE, "Grain Bass", "Low odd bands with a soft layer of noise", FullNoisePatch.COUNT_BANDS, 40, FullNoisePatch.STYLE, 1,
                FullNoisePatch.FIRST + 9, 20, FullNoisePatch.FIRST + 14, 8)
        },
        {
            pad(NOISE_FULL_ENGINE, "Air Pad", "Harmonic noise with slow movement", FullNoisePatch.COUNT_BANDS, 100, FullNoisePatch.FIRST + 4, 1, FullNoisePatch.FIRST + 9, 24,
                FullNoisePatch.FIRST + 12, 19, FullNoisePatch.FIRST + 13, 34),
            pad(NOISE_FULL_ENGINE, "Mist Pad", "Wide odd bands behind a slow envelope", FullNoisePatch.COUNT_BANDS, 120, FullNoisePatch.STYLE, 1,
                FullNoisePatch.FIRST + 4, 1, FullNoisePatch.FIRST + 9, 36, FullNoisePatch.FIRST + 10, -85)
        }
    };

    private static final SoundPresets.Preset[][] RESON_FULL = {
        {
            bass(RESON_FULL_ENGINE, "Reson Bass", "Low harmonic body with a dark attack",
                FullResonPatch.MODEL, 7, FullResonPatch.BRIGHTNESS, 35,
                FullResonPatch.DAMPING, 66, FullResonPatch.MASS, 73, FullResonPatch.TUNE, -120),
            bass(RESON_FULL_ENGINE, "Wood Bass", "Damped resonator with a clear fundamental",
                FullResonPatch.MODEL, 0, FullResonPatch.BRIGHTNESS, 30,
                FullResonPatch.DAMPING, 54, FullResonPatch.COUPLING, 9)
        },
        {
            pad(RESON_FULL_ENGINE, "Reson Open Pad", "Open resonator with a slow gated envelope",
                FullResonPatch.HIT, 0, FullResonPatch.PUNCH, 0, FullResonPatch.DECAY, 1800,
                FullResonPatch.COUPLING, 15, FullResonPatch.DAMPING, 35),
            pad(RESON_FULL_ENGINE, "Reson Glass Pad", "Bright body with softened upper modes",
                FullResonPatch.MODEL, 4, FullResonPatch.HIT, 0, FullResonPatch.BRIGHTNESS, 65,
                FullResonPatch.DAMPING, 33, FullResonPatch.POSITION, 47)
        }
    };

    private static final SoundPresets.Preset[][] WT_FULL = {
        {
            bass(TABLE_FULL_ENGINE, "Table Sub Wave", "Triangle oscillator with a sub octave",
                FullTablePatch.SHAPE, 1, FullTablePatch.SUB, 20),
            bass(TABLE_FULL_ENGINE, "Table Pulse Bass", "Pulse with a resonant filter sweep",
                FullTablePatch.SHAPE, 3, FullTablePatch.PULSE, 330, FullTablePatch.SUB, 22,
                FullTablePatch.CUTOFF, 8500)
        },
        {
            pad(TABLE_FULL_ENGINE, "Table Spline Drift", "Eight-point spline with slow drift",
                FullTablePatch.TYPE, 1, FullTablePatch.POINTS, 80, FullTablePatch.DRIFT, 65,
                FullTablePatch.DYNAMICS, 34),
            pad(TABLE_FULL_ENGINE, "Table Soft Pad", "Soft triangle, light detune and an extended release",
                FullTablePatch.SHAPE, 1, FullTablePatch.DETUNE, 90, FullTablePatch.CUTOFF, 3400)
        }
    };

    private static final SoundPresets.Preset[][] SCANNED = {
        {
            bass(ScannedPatch.ID, "Scanned Wire", "Plucked string with uneven tension",
                ScannedPatch.PICK, 22, ScannedPatch.DAMP, 24, ScannedPatch.BRIGHT, 76),
            bass(ScannedPatch.ID, "Scanned Hammer", "Struck string with a quicker body motion",
                ScannedPatch.EXCITE, 1, ScannedPatch.MOTION, 245, ScannedPatch.ANCHOR, 36),
            bass(ScannedPatch.ID, "Wound String", "Karplus–Strong pluck with a dark winding tail",
                ScannedPatch.MODEL, 1, ScannedPatch.PICK, 21, ScannedPatch.DAMP, 27, ScannedPatch.DRIVE, 17),
            bass(ScannedPatch.ID, "Brittle Wire", "Hard attack with brighter, dispersed partials",
                ScannedPatch.MODEL, 1, ScannedPatch.EXCITE, 1, ScannedPatch.BRIGHT, 84,
                ScannedPatch.DAMP, 10, ScannedPatch.DISPERSION, 62, ScannedPatch.DECAY, 3950)
        },
        {
            pad(ScannedPatch.ID, "Scanned Drift", "Slow string motion with touch-driven sustain",
                ScannedPatch.PROFILE, 2, ScannedPatch.MOTION, 72, ScannedPatch.DRIVE, 34, ScannedPatch.TOUCH, 62),
            pad(ScannedPatch.ID, "Scanned Erosion", "Noise excites a slowly evolving uneven body",
                ScannedPatch.EXCITE, 2, ScannedPatch.PROFILE, 3, ScannedPatch.MASS, 68,
                ScannedPatch.TENSION, 60, ScannedPatch.DAMP, 8, ScannedPatch.DRIVE, 44),
            pad(ScannedPatch.ID, "Driven Strings", "Noise-excited string with contact-driven sustain",
                ScannedPatch.MODEL, 1, ScannedPatch.EXCITE, 2, ScannedPatch.BRIGHT, 62,
                ScannedPatch.DAMP, 36, ScannedPatch.DRIVE, 48, ScannedPatch.TOUCH, 68, ScannedPatch.DECAY, 6500)
        }
    };

    static SoundPresets.Preset[] options(int engine, int category) {
        switch (engine) {
            case ScannedPatch.ID: return SCANNED[category];
            case FM_FULL_ENGINE: return FM_FULL[category];
            case LOWFORM_ENGINE: return LOWFORM[category];
            case NOISE_FULL_ENGINE: return NOISE_FULL[category];
            case RESON_FULL_ENGINE: return RESON_FULL[category];
            case TABLE_FULL_ENGINE: return WT_FULL[category];
            default: throw new IllegalArgumentException("Unsupported synth engine");
        }
    }

    static int category(int attack) { return attack >= 150 ? 1 : 0; }

    private static SoundPresets.Preset bass(int engine, String name, String detail, int... tone) {
        return patch(engine, name, detail, 8, 245, 75, 126, 1350, 3200, tone);
    }

    private static SoundPresets.Preset pad(int engine, String name, String detail, int... tone) {
        return patch(engine, name, detail, 440, 730, 78, 770, 2400, 6200, tone);
    }

    private static SoundPresets.Preset patch(int engine, String name, String detail, int attack, int decay,
                                            int sustain, int release, int cutoff, int peak, int[] tone) {
        int[] envelope = {
            ATTACK, attack, DECAY, decay, SUSTAIN, sustain, RELEASE, release, GATE, 1200,
            F_ATTACK, attack, F_DECAY, decay, F_SUSTAIN, 44, F_RELEASE, release,
            CUTOFF, cutoff, RESONANCE, 14, PEAK_CUTOFF, peak
        };
        int[] fields = java.util.Arrays.copyOf(envelope, envelope.length + tone.length);
        System.arraycopy(tone, 0, fields, envelope.length, tone.length);
        return SoundPresets.synthPreset(name, detail, engine, fields);
    }

    private SynthPresets() {}
}
