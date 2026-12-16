package com.s3g.trkr;

import static com.s3g.trkr.VoicePatch.*;

/** Factory starting points for the existing editable voice parameters. */
final class SoundPresets {
    static final int SAMPLE = 3, SLICE = 4, CUT_UPS = 5, TEXTURE = 6, GRAINS = 7, WEAVE = 8, NOISE_ENGINE = 9, WAVESETS = 10, SAMPLE_MODEL = 6;
    static final int FM_FULL_ENGINE = 11, RESON_FULL_ENGINE = 12, TABLE_FULL_ENGINE = 13, NOISE_FULL_ENGINE = 14;
    static final int LOWFORM_ENGINE = 15, MOTION_ENGINE = 16;
    static final String[] ENGINES = {SYNTH_NAMES[FM], SYNTH_NAMES[RESON], SYNTH_NAMES[TABLE], "ONESHOT", "SLICER",
        "CUT-UPS", "TEXTURE", "GRAINS", "WEAVE", Pattern.MODELS[NOISE_MODEL], "WAVESETS",
        SYNTH_NAMES[FULL_FM], SYNTH_NAMES[FULL_RESON], SYNTH_NAMES[FULL_TABLE], Pattern.MODELS[FULL_NOISE_MODEL], "LOWFORM", "MOTION", "MEMBRANE KICK", "MEDIUM", "SCANNED"};
    private static final String[] DRUM_TYPES = {"KICK", "SNARE", "HAT", "METAL", "TOM", "CLAP", "PERC", "MISC"};
    private static final int[] DRUM_MODELS = {0, 1, 2, 3, 4, 5, 3, 5};
    private static final String[] SAMPLE_TYPES = {"ONE-SHOT", "PITCHED", "SPEED"};
    private static final String[] SLICE_TYPES = {"EQUAL", "WAV CUES"};
    private static final String[] FULL_NOISE_CATEGORIES = {"VOICE"};
    private static final String[] NOISE_CATEGORIES = {"HAT", "SNARE", "CLAP", "PERC"};
    private static final int[] SAMPLE_MODES = {2, 0, 1};

    private static final Preset DEFAULT = preset("Default", "Factory settings");
    // Four starting sounds from Thru, available with each TRKR amp envelope.
    private static final Preset[] FULL_FM_OPTIONS = withDefault(
        preset("FM Bass", "Low two-operator tone with feedback",
            FullFmPatch.TUNE, -120, FullFmPatch.INDEX1, 300, FullFmPatch.FEEDBACK, 15,
            FullFmPatch.HARM, -25, FullFmPatch.CUTOFF, 6000, FullFmPatch.DECAY1, 350,
            FullFmPatch.END1, 35, FullFmPatch.END2, 0),
        preset("FM Bell", "Serial operators with a long metal decay",
            FullFmPatch.MODE, 1, FullFmPatch.ALGORITHM, 1, FullFmPatch.RATIO1, 20000, FullFmPatch.RATIO2, 35000,
            FullFmPatch.INDEX1, 400, FullFmPatch.INDEX2, 300, FullFmPatch.BEND, 0, FullFmPatch.DECAY, 3000,
            FullFmPatch.DECAY1, 2200, FullFmPatch.DECAY2, 1000, FullFmPatch.END1, 0, FullFmPatch.END2, 0,
            FullFmPatch.HARM, 15, FullFmPatch.IMPACT, 10),
        preset("FM Keys", "Parallel modulation with an accent on the upper operator",
            FullFmPatch.ALGORITHM, 2, FullFmPatch.RATIO2, 70000, FullFmPatch.INDEX1, 230,
            FullFmPatch.INDEX2, 120, FullFmPatch.DECAY1, 800, FullFmPatch.END1, 15,
            FullFmPatch.DECAY2, 120, FullFmPatch.END2, 0, FullFmPatch.HARM, -10),
        preset("FM Pad", "Stereo detune with a slow rise in modulation",
            FullFmPatch.ALGORITHM, 1, FullFmPatch.RATIO2, 5000, FullFmPatch.INDEX1, 200, FullFmPatch.INDEX2, 100,
            FullFmPatch.ATTACK1, 800, FullFmPatch.ATTACK2, 1500, FullFmPatch.DECAY1, 1200,
            FullFmPatch.DECAY2, 1800, FullFmPatch.END1, 80, FullFmPatch.END2, 50, FullFmPatch.DETUNE, 90,
            FullFmPatch.HARM, 20));
    // Thru's body starts, paired with the selected TRKR amp envelope.
    private static final Preset[] FULL_RESON_OPTIONS = withDefault(
        preset("Reson Open", "Open body with a long ring",
            FullResonPatch.HIT, 0, FullResonPatch.PUNCH, 0, FullResonPatch.DECAY, 1800, FullResonPatch.COUPLING, 15),
        preset("Reson Kick", "Heavy body with a short pitch fall",
            FullResonPatch.MODE, 1, FullResonPatch.MODEL, 1, FullResonPatch.TUNE, -240,
            FullResonPatch.DECAY, 550, FullResonPatch.BRIGHTNESS, 25, FullResonPatch.DAMPING, 65,
            FullResonPatch.MASS, 85, FullResonPatch.BEND, 280, FullResonPatch.SWEEP, 22,
            FullResonPatch.HIT, 25, FullResonPatch.HARDNESS, 70, FullResonPatch.PUNCH, 75, FullResonPatch.DRIVE, 15),
        preset("Reson Bell", "Bright ringing body and hard strike",
            FullResonPatch.MODE, 1, FullResonPatch.MODEL, 4, FullResonPatch.DECAY, 2000,
            FullResonPatch.BRIGHTNESS, 75, FullResonPatch.DAMPING, 15, FullResonPatch.MASS, 25,
            FullResonPatch.HIT, 35, FullResonPatch.HARDNESS, 80, FullResonPatch.HIT_DECAY, 20,
            FullResonPatch.PUNCH, 45, FullResonPatch.DRIVE, 8),
        preset("Reson Crash", "Stereo metal body with a long noise decay",
            FullResonPatch.MODE, 1, FullResonPatch.MODEL, 6, FullResonPatch.TUNE, 120, FullResonPatch.DECAY, 1700,
            FullResonPatch.BRIGHTNESS, 85, FullResonPatch.DAMPING, 25, FullResonPatch.MASS, 15,
            FullResonPatch.NOISE, 35, FullResonPatch.NOISE_DECAY, 1200, FullResonPatch.COLOR, 85,
            FullResonPatch.HIT, 40, FullResonPatch.COUPLING, 35, FullResonPatch.DETUNE, 60,
            FullResonPatch.PUNCH, 45, FullResonPatch.DRIVE, 10));
    private static final Preset[] FULL_TABLE_OPTIONS = withDefault(
        preset("Table Sub Wave", "Triangle oscillator and sub",
            FullTablePatch.SHAPE, 1, FullTablePatch.SUB, 20),
        preset("Table Spline Drift", "Eight-point spline with stereo drift",
            FullTablePatch.TYPE, 1, FullTablePatch.POINTS, 80, FullTablePatch.DRIFT, 65, FullTablePatch.DYNAMICS, 34),
        preset("Table WT Kick", "Thru's wavetable kick start", FullTablePatch.drumStart(0)),
        preset("Table WT Metal", "Thru's two-bank metal drum start", FullTablePatch.drumStart(5)));
    private static final Preset EIGHT_SLICES = slices("Default", "Eight equal slices", 8);
    private static final Preset[][][] DRUMS = {
        {
            withDefault(preset("Sub Drop", "Low body and a long pitch fall", TUNE, -9, DECAY, 380, GATE, 425,
                    BEND, 43, SWEEP, 108, IMPACT, 8, CUTOFF, 2200),
                preset("Dry Punch", "Short body with a hard front", DECAY, 96, GATE, 125, RELEASE, 26,
                    BEND, 19, SWEEP, 32, IMPACT, 57, INDEX, 92),
                preset("Rubber Boot", "Rounded kick with a soft thud", TUNE, -4, DECAY, 205, CUTOFF, 1600, NOISE, 3,
                    IMPACT, 11),
                preset("Click Sub", "Hard click over a low note", TUNE, -10, ATTACK, 1, DECAY, 193, IMPACT, 83,
                    BEND, 46, SWEEP, 29)),
            withDefault(preset("Wire Snap", "Bright wire noise and a fast tail", DECAY, 98, INDEX, 318,
                    NOISE, 92, NOISE_DECAY, 135, CUTOFF, 8300, IMPACT, 63),
                preset("Paper Crack", "Short, papery body", TUNE, 4, DECAY, 54, GATE, 82,
                    INDEX, 66, NOISE, 48, NOISE_DECAY, 74, CUTOFF, 3100),
                preset("Deep Wire", "Low shell with a wire tail", TUNE, -5, DECAY, 223, NOISE_DECAY, 390, GATE, 315,
                    NOISE, 94),
                preset("Bright Rim", "Metal rim with a short strike", DECAY, 52, RATIO, 333, INDEX, 274, IMPACT, 72,
                    NOISE, 39)),
            withDefault(preset("Tin Tick", "Tight, pitched tick", DECAY, 34, GATE, 52, RATIO, 287,
                    INDEX, 230, NOISE, 27, IMPACT, 32),
                preset("Air Wash", "Long, airy noise", DECAY, 200, GATE, 230, RELEASE, 88,
                    NOISE, 98, NOISE_DECAY, 430, CUTOFF, 11300, INDEX, 61),
                preset("Grain Tick", "High tick with a coarse front", TUNE, 8, DECAY, 45, INDEX, 357, RATIO, 440,
                    IMPACT, 63),
                preset("Half Open", "Bright noise with a medium tail", DECAY, 116, GATE, 155, CUTOFF, 9500, NOISE, 91,
                    NOISE_DECAY, 210)),
            withDefault(preset("Steel Ping", "Singing metal with a sharp onset", TUNE, 5, DECAY, 430, GATE, 460,
                    RATIO, 242, INDEX, 390, IMPACT, 44, NOISE, 9),
                preset("Brake Dust", "Low, noisy metal scrape", TUNE, -7, DECAY, 170, INDEX, 510,
                    NOISE, 83, NOISE_DECAY, 160, CUTOFF, 4100),
                preset("Signal Bell", "Bright pitched ring", TUNE, 9, DECAY, 570, GATE, 590, RATIO, 205,
                    INDEX, 202, NOISE, 3),
                preset("Worn Gong", "Low, dark metal with a long decay", TUNE, -8, DECAY, 795, GATE, 825, RATIO, 172,
                    INDEX, 315, CUTOFF, 2100)),
            withDefault(preset("Low Hide", "Low tom with a long body", TUNE, -8, DECAY, 370, GATE, 410,
                    BEND, 19, SWEEP, 88, NOISE, 4, CUTOFF, 2400),
                preset("Rim Knock", "Higher pitch and a tight decay", TUNE, 7, DECAY, 65, GATE, 90,
                    BEND, 4, INDEX, 192, IMPACT, 62),
                preset("Club Tom", "Solid mid tom with a quick drop", DECAY, 140, GATE, 172, BEND, 32, SWEEP, 43,
                    IMPACT, 36),
                preset("Deep Membrane", "Soft deep tom with a long sweep", TUNE, -11, DECAY, 485, GATE, 540, SWEEP, 150,
                    CUTOFF, 1700)),
            withDefault(preset("Hand Stack", "Dense, bright air", DECAY, 150, NOISE, 96, NOISE_DECAY, 295,
                    CUTOFF, 7000, INDEX, 174),
                preset("Short Slap", "Dry transient with a narrow tail", DECAY, 68, GATE, 100, RELEASE, 39,
                    NOISE, 62, NOISE_DECAY, 90, IMPACT, 71),
                preset("Tape Hands", "Darker clap with a longer tail", CUTOFF, 2380, NOISE_DECAY, 340, NOISE, 86, RELEASE, 175,
                    DECAY, 225),
                preset("Bright Stack", "Wide noise and a hard front", CUTOFF, 10500, INDEX, 190, IMPACT, 67, NOISE, 98,
                    DECAY, 165)),
            {
                preset("Default", "Dry pitched strike", DECAY, 104, GATE, 130, INDEX, 110,
                    NOISE, 11),
                preset("Wood Block", "Short hollow knock", RATIO, 242, INDEX, 154, DECAY, 66,
                    GATE, 89, CUTOFF, 3100),
                preset("Cowbell", "Steady metallic pitch", TUNE, 7, RATIO, 140, INDEX, 212,
                    DECAY, 219, GATE, 247),
                preset("Seed Shaker", "Grainy noise and a tight tail", NOISE, 96, NOISE_DECAY, 169, DECAY, 104,
                    CUTOFF, 7000),
                preset("Low Log", "Low pitched knock", TUNE, -11, BEND, 15, SWEEP, 44,
                    DECAY, 116, IMPACT, 42)
            },
            {
                preset("Default", "Short textured accent", RATIO, 735, INDEX, 400, DECAY, 84,
                    GATE, 107),
                preset("Arc Snap", "Bright click with a falling tone", BEND, 38, SWEEP, 49, IMPACT, 86,
                    NOISE, 48),
                preset("Broken Radio", "Midrange noise and sidebands", CUTOFF, 2900, RATIO, 960, INDEX, 523,
                    NOISE, 84),
                preset("Soft Drop", "Slow bend and a quiet front", BEND, 25, SWEEP, 250, DECAY, 340,
                    GATE, 430, IMPACT, 5),
                preset("Pin Arc", "High, sharp sidebands", TUNE, 10, RATIO, 574, INDEX, 460,
                    DECAY, 53, GATE, 82)
            }
        },
        {
            withDefault(preset("Floor Cavity", "Low, ringing shell", TUNE, -6, DECAY, 480, GATE, 490,
                    RING, 1050, DAMP, 26, BRIGHT, 26, STRIKE, 30, POSITION, 32),
                preset("Felt Beater", "Damped shell and soft impact", DECAY, 165, GATE, 210,
                    RING, 340, DAMP, 85, BRIGHT, 24, STRIKE, 18, CUTOFF, 2600),
                preset("Deep Drum", "Large shell and low damping", TUNE, -11, DAMP, 32, RING, 1180, DECAY, 435,
                    GATE, 485),
                preset("Short Port", "Close, sharp low-shell strike", DAMP, 84, RING, 240, STRIKE, 75, POSITION, 38,
                    GATE, 130, DECAY, 102)),
            withDefault(preset("Room Wire", "Open shell and loose wire", DECAY, 235, GATE, 280,
                    RING, 475, DAMP, 39, BRIGHT, 80, RES_NOISE, 89, CUTOFF, 7500),
                preset("Pressed Skin", "Damped snare with a tight pop", DECAY, 90, GATE, 120,
                    RING, 130, DAMP, 92, STRIKE, 77, RES_NOISE, 39, TUNE, 3),
                preset("Slack Snare", "Soft return with a deep tail", TUNE, -7, RING, 830, STRIKE, 35, RES_NOISE, 83,
                    DECAY, 285, GATE, 330),
                preset("Rim Wire", "Bright, off-center wired strike", RING, 251, DAMP, 71, BRIGHT, 95, POSITION, 88,
                    STRIKE, 84)),
            withDefault(preset("Pinch Hat", "Very short and bright", DECAY, 32, GATE, 46, RELEASE, 22,
                    RING, 50, DAMP, 91, BRIGHT, 100, POSITION, 73),
                preset("Loose Foil", "Light ringing metal tail", DECAY, 270, GATE, 310,
                    RING, 490, DAMP, 32, POSITION, 62, RES_NOISE, 81, STRETCH, 127),
                preset("Flat Cap", "Short, damped cymbal tick", DAMP, 97, RING, 77, RES_NOISE, 40, CUTOFF, 4900,
                    DECAY, 45),
                preset("Bright Air", "Long bright cymbal wash", DAMP, 35, RING, 480, BRIGHT, 100, RES_NOISE, 94,
                    DECAY, 192, GATE, 240)),
            withDefault(preset("Glass Bell", "Long bright modes", DECAY, 620, GATE, 650,
                    RING, 1420, BRIGHT, 94, DAMP, 18, RES_NOISE, 9, TUNE, 4),
                preset("Bent Plate", "Darker, stretched metal", DECAY, 300, GATE, 345,
                    RING, 610, BRIGHT, 46, STRETCH, 149, POSITION, 83, TUNE, -5),
                preset("Copper Pan", "Dark pitched plate", BODY, 6, BRIGHT, 57, POSITION, 74, TUNE, -7,
                    RING, 780, DECAY, 385, GATE, 425),
                preset("High Chime", "Clear, long upper modes", BODY, 4, BRIGHT, 96, TUNE, 12, RES_NOISE, 3,
                    RING, 1700, DECAY, 850, GATE, 950)),
            withDefault(preset("Hollow Skin", "Deep shell with round decay", TUNE, -7, DECAY, 485, GATE, 490,
                    RING, 980, DAMP, 28, STRIKE, 23, POSITION, 12),
                preset("Stick Rim", "Very short, off-center strike", TUNE, 8, DECAY, 74, GATE, 110,
                    POSITION, 88, RING, 180, BRIGHT, 85, STRIKE, 88),
                preset("Frame Tom", "Soft attack with exposed modes", RING, 670, DAMP, 37, STRIKE, 30, POSITION, 56,
                    DECAY, 275, GATE, 340),
                preset("Damped Head", "Tight, low and short", TUNE, -5, RING, 205, DAMP, 91, DECAY, 120,
                    GATE, 155)),
            withDefault(preset("Room Hands", "Short shell with spreading noise", DECAY, 220, GATE, 260,
                    RING, 300, BRIGHT, 80, RES_NOISE, 96, POSITION, 62),
                preset("Dry Palms", "High damping and a fast slap", DECAY, 82, GATE, 110, RELEASE, 48,
                    RING, 95, DAMP, 94, STRIKE, 78, RES_NOISE, 63),
                preset("Slap Room", "Long, loose clap shell", RING, 475, DAMP, 44, STRIKE, 58, RES_NOISE, 96,
                    DECAY, 300, GATE, 365),
                preset("Thin Hands", "Bright strike with little body", BODY, 5, BRIGHT, 95, DAMP, 87, RING, 107,
                    RES_NOISE, 94)),
            {
                preset("Default", "Short pitched resonator", BODY, 3, RING, 210, DAMP, 77,
                    DECAY, 171),
                preset("Bamboo", "Soft, hollow body", BODY, 1, RING, 310, DAMP, 54,
                    STRIKE, 24, BRIGHT, 37),
                preset("Iron Block", "Short, hard metal strike", BODY, 6, RING, 182, STRIKE, 88,
                    POSITION, 67, GATE, 214),
                preset("Temple Wood", "Bright wood-like attack", BODY, 3, RING, 293, STRIKE, 77,
                    BRIGHT, 84, RES_NOISE, 4),
                preset("Chain Rattle", "Loose noise and damped modes", BODY, 5, DAMP, 89, RES_NOISE, 94,
                    RING, 125)
            },
            {
                preset("Default", "Ringing off-center accent", BODY, 4, POSITION, 84, RING, 575,
                    STRETCH, 138),
                preset("Spring End", "Bright stretched resonance", BODY, 4, STRETCH, 154, RING, 603,
                    DAMP, 35),
                preset("Hollow Box", "Dark box with a soft strike", BODY, 7, CUTOFF, 2300, RING, 708,
                    STRIKE, 23),
                preset("Shallow Dish", "Loose metal with a short decay", BODY, 6, RING, 328, DAMP, 62,
                    STRETCH, 119),
                preset("Loose Panel", "Noise through scattered modes", BODY, 0, DAMP, 40, RES_NOISE, 95,
                    RING, 550)
            }
        },
        {
            withDefault(preset("Sine Thump", "Clean sub and a short attack", BANK, 0, SHAPE, 4, SCAN, 8,
                    TUNE, -7, DECAY, 370, GATE, 400, WT_IMPACT, 16, WT_NOISE, 0),
                preset("Saw Punch", "Grainy attack and fast scan", BANK, 2, SHAPE, 27, SCAN, 85,
                    SCAN_DECAY, 52, WT_BEND, 36, DECAY, 105, GATE, 140, CUTOFF, 5400),
                preset("Clean Pulse", "Round bass with a quick drop", BANK, 1, SHAPE, 15, WT_BEND, 23, WT_SWEEP, 34,
                    DECAY, 111, WT_IMPACT, 6),
                preset("Hollow Kick", "Low kick with a hollow scan", BANK, 6, SHAPE, 66, SCAN, -59, TUNE, -5,
                    GATE, 285, DECAY, 235)),
            withDefault(preset("Odd Wire", "Hollow harmonics and strong noise", BANK, 3, SHAPE, 47, SCAN, 77,
                    SCAN_DECAY, 140, WT_NOISE, 93, WT_IMPACT, 59, CUTOFF, 6500),
                preset("Form Snap", "Formant sweep through a dry body", BANK, 5, SHAPE, 54, SCAN, -45,
                    SCAN_DECAY, 68, WT_NOISE, 36, DECAY, 87, GATE, 115),
                preset("Dry Glass", "Thin, bright snap", BANK, 7, SHAPE, 52, SCAN, 39, WT_NOISE, 65,
                    CUTOFF, 8300, DECAY, 86),
                preset("Dust Snare", "Darker tail with coarse noise", BANK, 1, SHAPE, 36, TUNE, -5, CUTOFF, 2750,
                    WT_NOISE, 93, DECAY, 231, GATE, 250)),
            withDefault(preset("Glass Fleck", "Tiny glass-like accent", BANK, 7, SHAPE, 40, SCAN, 39,
                    GATE, 45, DECAY, 37, WT_NOISE, 44, WT_SWEEP, 29),
                preset("Hollow Air", "Noisy hat with a receding scan", BANK, 6, SHAPE, 82, SCAN, -71,
                    SCAN_DECAY, 230, WT_NOISE, 90, DECAY, 193, GATE, 230),
                preset("Sharp Fleck", "Bright scan with a tight tail", BANK, 2, SHAPE, 68, SCAN, 51, SCAN_DECAY, 30,
                    GATE, 62, DECAY, 39),
                preset("Cloud Hat", "Soft onset with a long air tail", BANK, 5, ATTACK, 7, WT_NOISE, 97, DECAY, 261,
                    GATE, 340, CUTOFF, 7200)),
            withDefault(preset("Chrome Sweep", "Bright wave scan through ringing modes", BANK, 4, SHAPE, 16,
                    SCAN, 100, SCAN_DECAY, 390, WT_NOISE, 14, DECAY, 500, GATE, 540),
                preset("Fractured Glass", "Short, rough glass hit", BANK, 7, SHAPE, 64, SCAN, -60,
                    SCAN_DECAY, 124, WT_IMPACT, 61, WT_NOISE, 50, DECAY, 151),
                preset("Quiet Bell", "Soft glass-like tone", BANK, 7, SHAPE, 20, WT_NOISE, 0, WT_IMPACT, 4,
                    SCAN, -29, DECAY, 695, GATE, 730),
                preset("Metal Reed", "Falling scrape with a hard front", BANK, 4, SHAPE, 59, SCAN, -87, SCAN_DECAY, 208,
                    WT_IMPACT, 75, TUNE, -4)),
            withDefault(preset("Round Shell", "Rounded low tom with a deep drop", BANK, 1, SHAPE, 14, WT_BEND, 29,
                    WT_SWEEP, 150, TUNE, -8, DECAY, 300, GATE, 345),
                preset("Hollow Tap", "Short, high knock", BANK, 6, SHAPE, 68, SCAN, -33,
                    SCAN_DECAY, 53, TUNE, 7, DECAY, 64, GATE, 95, WT_IMPACT, 65),
                preset("Soft Skin", "Round tom with a soft onset", BANK, 0, SHAPE, 21, ATTACK, 7, WT_BEND, 21,
                    WT_IMPACT, 7, DECAY, 245, GATE, 270),
                preset("Odd Rim", "Bright off-center knock", BANK, 3, SHAPE, 67, SCAN, 61, WT_BEND, 5,
                    WT_IMPACT, 82, DECAY, 74, GATE, 103)),
            withDefault(preset("Diffuse Hands", "A wide scan and a noisy tail", BANK, 5, SHAPE, 21, SCAN, 78,
                    SCAN_DECAY, 230, WT_NOISE, 93, DECAY, 189, GATE, 240),
                preset("Odd Slap", "Short, coarse clap", BANK, 3, SHAPE, 78, SCAN, -64,
                    SCAN_DECAY, 63, WT_NOISE, 57, WT_IMPACT, 70, GATE, 112, DECAY, 88),
                preset("Palm Grain", "Rough clap with a fast tail", BANK, 2, SHAPE, 58, WT_NOISE, 78, DECAY, 85,
                    GATE, 120, RELEASE, 46),
                preset("Glass Hands", "Bright, spreading clap tail", BANK, 7, SHAPE, 63, SCAN, -89, SCAN_DECAY, 202,
                    WT_NOISE, 87, DECAY, 217, GATE, 250)),
            {
                preset("Default", "Hollow wavetable knock", BANK, 6, SHAPE, 23, SCAN, 30,
                    DECAY, 138, GATE, 184),
                preset("Glass Block", "Hard glass-like attack", BANK, 7, SHAPE, 41, WT_IMPACT, 65,
                    DECAY, 114, GATE, 150),
                preset("Ceramic Tap", "Soft pitched strike", BANK, 1, WT_IMPACT, 7, SCAN, 19,
                    CUTOFF, 4400, DECAY, 164),
                preset("Tin Scrape", "Short scraping scan", BANK, 4, SHAPE, 59, SCAN, -87,
                    WT_NOISE, 79, GATE, 215),
                preset("Seed Click", "Hard noise around a small tone", BANK, 2, SHAPE, 44, WT_NOISE, 94,
                    WT_IMPACT, 46)
            },
            {
                preset("Default", "Formant scan with noise", BANK, 5, SHAPE, 72, SCAN, -68,
                    SCAN_DECAY, 118),
                preset("Wordless", "Slow formant sweep", BANK, 5, SHAPE, 27, SCAN, 93,
                    SCAN_DECAY, 300, DECAY, 329, GATE, 360),
                preset("Rough Fold", "Short gritty wave sweep", BANK, 3, SHAPE, 18, SCAN, 92,
                    WT_IMPACT, 84, DECAY, 75),
                preset("Window Hum", "Soft glass tone and long bend", BANK, 7, WT_BEND, 17, WT_SWEEP, 235,
                    ATTACK, 21, GATE, 390),
                preset("Air Sputter", "Fast scan and a coarse tail", BANK, 6, SCAN, -94, SCAN_DECAY, 51,
                    WT_NOISE, 97)
            }
        }
    };
    private static final Preset[][] SAMPLES = {
        withDefault(preset("Short Gate", "A tight percussion envelope", GATE, 155, RELEASE, 30),
            preset("Muted Hit", "Dark, short playback", GATE, 260, RELEASE, 66, CUTOFF, 2350),
            preset("Soft Strike", "Small fade-in for sharp hits", ATTACK, 12, GATE, 900, RELEASE, 90),
            preset("Low Knock", "Lower tuning with short decay", TUNE, -7, DECAY, 215, SUSTAIN, 0, CUTOFF, 5100)),
        withDefault(preset("Soft Fade", "Gentle attack and a longer release", ATTACK, 45, RELEASE, 310, CUTOFF, 9800),
            preset("Filtered Note", "Voiced sample with a soft filter", CUTOFF, 2700, RESONANCE, 17, RELEASE, 185),
            preset("Air Sustain", "Slow onset and an open tail", ATTACK, 80, RELEASE, 440, GATE, 1200),
            preset("Low Pass Key", "Deep tuning with a held tone", TUNE, -12, CUTOFF, 4300, RESONANCE, 26, RELEASE, 210)),
        withDefault(preset("Tape Tail", "Rolled-off tone and a long release", ATTACK, 8, CUTOFF, 3400, RELEASE, 430),
            preset("Chop Gate", "Fast cutoff for stuttered playback", GATE, 98, RELEASE, 24, CUTOFF, 12100),
            preset("Double Speed", "One octave up with a tight tail", TUNE, 12, GATE, 520, RELEASE, 45),
            preset("Half Speed", "One octave down with a slow fade", TUNE, -12, RELEASE, 535, ATTACK, 13))
    };
    private static final Preset[][] SLICE_PRESETS = {
        {EIGHT_SLICES,
            slices("Four Quarters", "Four broad cuts with a short release", 4, RELEASE, 65),
            slices("Sixteen Grid", "Sixteen tight cuts", 16, GATE, 150, RELEASE, 28, CUTOFF, 12800),
            slices("Six Cuts", "Six cuts with a soft onset", 6, ATTACK, 10, RELEASE, 82),
            slices("Twelve Cuts", "Twelve bright, short cuts", 12, CUTOFF, 9500, GATE, 205, RELEASE, 35)},
        withDefault(preset("Marker Stab", "Short marked slice envelope", GATE, 118, RELEASE, 23),
            preset("Marker Soft", "Gentle front and a longer tail", ATTACK, 20, RELEASE, 260, CUTOFF, 8500),
            preset("Marker Cut", "Low-pass filter through each cue", CUTOFF, 3300, RESONANCE, 20, RELEASE, 95),
            preset("Marker Lift", "Higher tuning and a short tail", TUNE, 5, GATE, 225, RELEASE, 42))
    };

    private static final Preset[] CUT_PRESETS = withDefault(
        preset("Backspin", "Descends the map with reversed cuts", CUT_ORDER, 1, CUT_REVERSE, 100),
        preset("Pocket Shuffle", "Shuffles each region once per cycle", CUT_ORDER, 5, CUT_PITCH, 3, CUT_LEVEL, 18),
        preset("Double Step", "Repeats each cut twice before advancing", CUT_REPEAT, 2, GATE, 180, RELEASE, 25),
        preset("Soft Walk", "Moves one region at a time", CUT_ORDER, 4, CUT_JOIN, 18, CUTOFF, 9800));
    private static final Preset[] TEXTURE_PRESETS = withDefault(
        preset("Dust Cluster", "Short bursts with gaps", TEX_MODE, 1, TEX_RATE, 16, TEX_LENGTH, 62, TEX_SCATTER, 36),
        preset("Step Motif", "Repeating rising contour from the source", TEX_MODE, 2, TEX_RATE, 9, TEX_PITCH, 12),
        preset("Ghost Notes", "Pitched grace notes around the hit", TEX_MODE, 3, TEX_RATE, 7, TEX_PITCH, 5, TEX_GROUP, 3),
        preset("Wide Mist", "Overlapping slow stereo events", TEX_RATE, 7, TEX_LENGTH, 280, TEX_SPREAD, 100, GATE, 1300));
    private static final Preset[] GRAIN_PRESETS = withDefault(
        preset("Frozen Dust", "Fine grains from one position", GRAIN_MODE, 1, GRAIN_SIZE, 28, GRAIN_DENSITY, 45, GRAIN_SPRAY, 10),
        preset("Sample Sweep", "Scans across the source", GRAIN_MODE, 0, GRAIN_SIZE, 65, GRAIN_SPRAY, 10, GATE, 900),
        preset("Slice Scatter", "Short grains at region boundaries", GRAIN_MODE, 3, GRAIN_PITCH, 9, GRAIN_SIZE, 32),
        preset("Soft Cloud", "Longer grains with a wide field", GRAIN_SIZE, 138, GRAIN_DENSITY, 18, GRAIN_SPREAD, 100));
    private static final Preset[] WEAVE_PRESETS = withDefault(
        preset("Held Layer", "Long overlapping reads at one position", WEAVE_MODE, 1, WEAVE_LENGTH, 2300, WEAVE_EDGE, 220, GATE, 5500),
        preset("Tape Drift", "Slow layers across the source", WEAVE_LENGTH, 3400, WEAVE_LAYERS, 4, WEAVE_PHASE, 65, GATE, 6500),
        preset("Wide Fragments", "Separate stereo layers from the slice map", WEAVE_MODE, 3, WEAVE_SPREAD, 100, WEAVE_EDGE, 75),
        preset("Loose Threads", "Loose starts and a restrained stereo field", WEAVE_MODE, 2, WEAVE_LENGTH, 1100, WEAVE_LAYERS, 2, WEAVE_SPREAD, 35));
    private static final Preset[] MARKED_CUT_PRESETS = withDefault(
        preset("Cue Bounce", "Turns at the ends of the cue map", CUT_ORDER, 2, CUT_JOIN, 8),
        preset("Marked Cycle", "Visits every marker once per shuffle", CUT_ORDER, 5),
        preset("Reverse Markers", "Reverse reads with a short gate", CUT_REVERSE, 100, GATE, 170),
        preset("Cue Doubles", "Walks the map two hits at a time", CUT_ORDER, 4, CUT_REPEAT, 2));
    private static final Preset[] MARKED_TEXTURE_PRESETS = withDefault(
        preset("Cue Melody", "A repeated contour across marked regions", TEX_MODE, 2, TEX_GROUP, 5, TEX_PITCH, 12),
        preset("Marked Bursts", "Fast groups separated by rests", TEX_MODE, 1, TEX_RATE, 18, TEX_LENGTH, 75),
        preset("Cue Echoes", "Short ornaments between main events", TEX_MODE, 3, TEX_RATE, 6, TEX_PITCH, 8),
        preset("Marker Haze", "Soft stereo fragments from the cue map", TEX_RATE, 5, TEX_LENGTH, 320, TEX_SPREAD, 80));
    private static final Preset[] MARKED_GRAIN_PRESETS = withDefault(
        preset("Marker Scan", "Short grains rotate through cues", GRAIN_MODE, 3, GRAIN_DENSITY, 35, GRAIN_SPRAY, 0),
        preset("Cue Glints", "Pitched grains spread around each cue", GRAIN_MODE, 3, GRAIN_SIZE, 22, GRAIN_PITCH, 11),
        preset("Pinned Mist", "Freeze a region selected by its cell", GRAIN_MODE, 1, GRAIN_SIZE, 110, GRAIN_SPREAD, 75),
        preset("Loose Cue Cloud", "Slow, scattered grains", GRAIN_SIZE, 185, GRAIN_DENSITY, 12, GRAIN_SPRAY, 72));
    private static final Preset[] MARKED_WEAVE_PRESETS = withDefault(
        preset("Woven Cues", "Spreads overlapping layers within a cue", WEAVE_MODE, 3, WEAVE_PHASE, 18),
        preset("Slow Cue Fade", "Long reads and gradual edges", WEAVE_MODE, 3, WEAVE_LENGTH, 3000, WEAVE_EDGE, 380, GATE, 6800),
        preset("Held Cue", "Two layers anchored by the selected cell", WEAVE_MODE, 1, WEAVE_LAYERS, 2, WEAVE_PHASE, 15),
        preset("Layer Relay", "Short staggered layers through the map", WEAVE_MODE, 3, WEAVE_LENGTH, 720, WEAVE_LAYERS, 2));
    private static final Preset[][] NOISE_PRESETS = {
        withDefault(
            preset("Tin Sand", "Bright dry band and a short tick", NOISE_COLOR, 87, NOISE_BAND, 92, DECAY, 40),
            preset("Foil Sizzle", "Sizzling stereo crackle", NOISE_TYPE, 2, NOISE_COLOR, 57, NOISE_RATE, 183, NOISE_WIDTH, 65),
            preset("Steel Breath", "Longer open hat", DECAY, 270, GATE, 320, NOISE_EDGE, 24, NOISE_WIDTH, 48),
            preset("Fine Dust", "Fine scattered high impulses", NOISE_TYPE, 1, NOISE_RATE, 108, NOISE_EDGE, 27)),
        {preset("Default", "Wide wire noise", NOISE_COLOR, 15, NOISE_BAND, 92, DECAY, 140, GATE, 172),
            preset("Wire Tangle", "Open crackle with a bright attack", NOISE_TYPE, 2, NOISE_RATE, 220, NOISE_WIDTH, 58, DECAY, 161, GATE, 182),
            preset("Ash Snap", "Dark band with a hard edge", NOISE_COLOR, -63, NOISE_BAND, 80, NOISE_EDGE, 80),
            preset("Pin Snare", "Narrow tuned band", NOISE_COLOR, 4, NOISE_BAND, 19, NOISE_WIDTH, 3),
            preset("Broken Coil", "Wide static with a short tail", NOISE_TYPE, 3, NOISE_WIDTH, 77, RELEASE, 23)},
        {preset("Default", "Fast crackle with a clap tail", NOISE_TYPE, 2, NOISE_RATE, 140, DECAY, 170, GATE, 190),
            preset("Paper Stack", "Muted crackling attack", NOISE_TYPE, 2, NOISE_COLOR, -22, NOISE_RATE, 83, NOISE_WIDTH, 44),
            preset("Bright Hands", "Sharp bright crackles", NOISE_TYPE, 2, NOISE_COLOR, 70, NOISE_RATE, 210, NOISE_EDGE, 85),
            preset("Relay Slap", "Compact spread clicking", NOISE_TYPE, 4, NOISE_RATE, 160, DECAY, 62, NOISE_WIDTH, 60),
            preset("Concrete Clap", "Dense static and a wide tail", NOISE_TYPE, 3, NOISE_RATE, 105, DECAY, 205, GATE, 235, NOISE_WIDTH, 74)},
        {preset("Default", "Short data bursts", NOISE_TYPE, 5, NOISE_RATE, 140, DECAY, 90),
            preset("Relay Click", "A small mechanical tick", NOISE_TYPE, 4, NOISE_RATE, 22, NOISE_EDGE, 87),
            preset("Dropout", "Sparse low digital pulses", NOISE_TYPE, 5, NOISE_COLOR, -57, NOISE_RATE, 34),
            preset("Popcorn", "Wide irregular dust", NOISE_TYPE, 1, NOISE_RATE, 62, NOISE_WIDTH, 72),
            preset("Cold Contact", "Held static and a fast gate", NOISE_TYPE, 3, NOISE_RATE, 56, DECAY, 49, GATE, 65)}
    };
    private static final Preset[] FULL_NOISE_PRESETS = withDefault(
        preset("Metal Bank", "Twenty-four metallic bands", FullNoisePatch.COUNT_BANDS, 240, FullNoisePatch.STYLE, 2),
        preset("Air Dust", "Fine overlapping impulses", FullNoisePatch.TYPE, 1, FullNoisePatch.RATE, 1350, FullNoisePatch.SIZE, 55),
        preset("Noise Cuts", "Clusters of short noise bursts", FullNoisePatch.TYPE, 5, FullNoisePatch.RATE, 720, FullNoisePatch.SIZE, 2000),
        preset("Data Bursts", "Repeating digital grains", FullNoisePatch.TYPE, 6, FullNoisePatch.SIZE, 180, FullNoisePatch.FAULT, 62));
    private static final Preset[] WAVESET_PRESETS = withDefault(
        preset("Cycle Needle", "A tight group held across hits", CYCLE_REPEAT, 16, CYCLE_STRIDE, 1, CYCLE_POS, 24),
        preset("Broken Teeth", "Quick groups skip over cycles", CYCLE_GROUP, 3, CYCLE_REPEAT, 2, CYCLE_STRIDE, 7, CYCLE_EDGE, 28),
        preset("Folded Glass", "Groups travel back and forth", CYCLE_GROUP, 4, CYCLE_ORDER, 2, CYCLE_POS, 62, CYCLE_REPEAT, 1, GATE, 600),
        preset("Low Scrape", "Reverse ordering at a lower pitch", CYCLE_GROUP, 6, CYCLE_ORDER, 1, CYCLE_EDGE, 36, TUNE, -12));
    private static final Preset[] MARKED_WAVESET_PRESETS = withDefault(
        preset("Cue Oscillator", "Hold short cycles at a cue", CYCLE_REPEAT, 14, CYCLE_EDGE, 8),
        preset("Cue Rotor", "Advance in stepped groups", CYCLE_GROUP, 2, CYCLE_STRIDE, 5, CYCLE_POS, 38),
        preset("Cue Fold", "Alternate direction inside a cue", CYCLE_GROUP, 5, CYCLE_ORDER, 2, CYCLE_STRIDE, 4),
        preset("Cue Shards", "Very short groups and a sharp seam", CYCLE_REPEAT, 2, CYCLE_STRIDE, 12, CYCLE_EDGE, 4));
    private static final Preset[] LOWFORM_PRESETS = {
        DEFAULT,
        preset("Swarm", "Seven-voice body over a clean foundation", LowformPatch.BODY, 1, LowformPatch.FIRST + 20, 2600),
        preset("Acid", "Resonant ladder body with a short filter sweep", LowformPatch.BODY, 2,
            LowformPatch.FIRST + 20, 900, LowformPatch.FILTER_ENV, 30, LowformPatch.FIRST + 25, 220),
        preset("Rave", "Folded body with a clean low return", LowformPatch.BODY, 3, LowformPatch.FIRST + 20, 1600),
        preset("Throat", "Formant body and low foundation", LowformPatch.BODY, 4, LowformPatch.FIRST + 20, 6000),
        preset("Sync", "Hard sync and a downward transient", LowformPatch.BODY, 5, LowformPatch.FIRST + 20, 3500)
    };
    private static final Preset[] MOTION_PRESETS = withDefault(
        preset("Motor scan", "Round trip with packet and motor envelopes", MotionPatch.PATH, 3, MotionPatch.SOUND, 2),
        preset("Travel loop", "A loop that walks across the source", MotionPatch.PATH, 4, MotionPatch.FIRST + 1, 24),
        preset("Walking doublets", "Pairs of events with a moving start", MotionPatch.SOUND, 7, MotionPatch.FIRST + 1, 26),
        preset("Drunk packets", "Seeded, irregular travel in a packet envelope", MotionPatch.PATH, 7, MotionPatch.SOUND, 1,
            MotionPatch.FIRST + 12, 35));
    private static final Preset[] MARKED_MOTION_PRESETS = withDefault(
        preset("Cue hover", "Eased out-and-back motion inside each cue region", MotionPatch.PATH, 2),
        preset("Cue bounce", "Repeated events narrow around the center of each region", MotionPatch.SOUND, 3),
        preset("Cue mirror", "A mirrored path flips polarity at each turn", MotionPatch.PATH, 5, MotionPatch.FIRST + 1, 80),
        preset("Cue pulser", "Short layered events drawn from the cue region", MotionPatch.SOUND, 6, MotionPatch.OVERLAP, 1));
    private static final Preset[] MEMBRANE = MembraneKickPatch.presets();
    private static final Preset[] MEDIUM = {
        medium("Wood Frame", "Short tone with audible reflections",
                124, 460, 62, 68, 46, 18, 55, MediumMaterial.SPRUCE),
        medium("Steel Rail", "Bright paired shell modes and stereo reflections",
                170, 1550, 22, 94, 73, 48, 78, MediumMaterial.STEEL),
        medium("Low Chamber", "Low pressure with a broad, damped tail",
                52, 1900, 70, 84, 39, 12, 62, MediumMaterial.CAVITY_MEMBRANE),
        medium("Bronze Bowl", "Long bronze overtones with a soft strike",
                155, 2600, 26, 87, 42, 37, 88, MediumMaterial.DEEP_BRONZE)
    };

    private static Preset medium(String name, String detail, int hz, int decay, int damp, int couple,
                                 int hard, int radiation, int modal, MediumMaterial material) {
        return synthPreset(name, detail, MediumPatch.ID, new int[]{MediumPatch.TUNE, hz, MediumPatch.DECAY, decay,
            MediumPatch.DAMP, damp, MediumPatch.COUPLE, couple, MediumPatch.HARD, hard,
            MediumPatch.RADIATION, radiation, MediumPatch.MODAL, modal, MediumPatch.MATERIAL, material.ordinal()});
    }

    private static final int[] NO_FIELDS = {};

    private static int[] engineFields(int engine) {
        int model = model(engine, 0), synth = synthesizer(engine);
        int[] sampleFields = expandedSampleFields(model);
        if (sampleFields != null) return sampleFields;
        TonePages tone = VoicePatch.fullTone(model, synth);
        if (tone != null) return tone.fields;
        if (isDrumEngine(engine)) return ENV_FIELDS[2 + synth];
        return engine >= CUT_UPS ? PHRASE_FIELDS[engine - CUT_UPS] : NO_FIELDS;
    }

    static final class Preset {
        final String name, detail;
        final int sliceCount, voicing;
        private final int[] changes;

        private Preset(String name, String detail, int sliceCount, int voicing, int[] changes) {
            this.name = name;
            this.detail = detail;
            this.sliceCount = sliceCount;
            this.voicing = voicing;
            this.changes = changes;
        }

        int value(int model, int field) {
            for (int i = 0; i < changes.length; i += 2)
                if (changes[i] == field) return changes[i + 1];
            return defaultFor(model, field);
        }

        boolean matches(Pattern pattern, int head, int engine, int model) {
            if (model != pattern.group(head, 0)) return false;
            if (sliceCount != 0 && pattern.group(head, 5) != sliceCount) return false;
            for (int field = ATTACK; field < WORDS; ++field)
                if (pattern.voice(head, model, field) != value(model, field)) return false;
            for (int field : PATCH_TAIL) if (pattern.voice(head, model, field) != value(model, field)) return false;
            for (int field : engineFields(engine))
                if (pattern.voice(head, model, field) != value(model, field)) return false;
            return true;
        }

        void apply(Pattern pattern, int head, int engine, int model) {
            for (int field = ATTACK; field < WORDS; ++field)
                pattern.setVoice(head, model, field, value(model, field));
            for (int field : engineFields(engine)) pattern.setVoice(head, model, field, value(model, field));
            for (int field : PATCH_TAIL) pattern.setVoice(head, model, field, value(model, field));
            if (sliceCount != 0) pattern.setGroup(head, 5, sliceCount);
        }
    }

    private static Preset preset(String name, String detail, int... changes) {
        return new Preset(name, detail, 0, -1, changes);
    }

    static Preset synthPreset(String name, String detail, int engine, int[] changes) {
        return new Preset(name, detail, 0, model(engine, 0), changes);
    }

    private static Preset slices(String name, String detail, int count, int... changes) {
        return new Preset(name, detail, count, -1, changes);
    }

    private static Preset[] withDefault(Preset first, Preset second, Preset third, Preset fourth) {
        return new Preset[]{DEFAULT, first, second, third, fourth};
    }

    static int engine(Pattern pattern, int head) {
        return engine(pattern.group(head, 0), pattern.synth(head));
    }

    static int engine(int model, int synth) {
        if (model == FULL_NOISE_MODEL) return NOISE_FULL_ENGINE;
        if (model == LowformPatch.MODEL) return LOWFORM_ENGINE;
        if (model >= MembraneKickPatch.ID) return model;
        if (model == MotionPatch.MODEL) return MOTION_ENGINE;
        if (model >= SYNTHS) return SAMPLE + model - SAMPLE_MODEL;
        if (synth == FULL_FM) return FM_FULL_ENGINE;
        if (synth == FULL_RESON) return RESON_FULL_ENGINE;
        if (synth == FULL_TABLE) return TABLE_FULL_ENGINE;
        return synth;
    }

    static boolean isDrumEngine(int engine) { return engine < SAMPLE || isFullEngine(engine); }
    static boolean isFullEngine(int engine) { return engine >= FM_FULL_ENGINE && engine <= TABLE_FULL_ENGINE; }
    static boolean usesSample(int engine) { return engine < MembraneKickPatch.ID && !isDrumEngine(engine) && engine != NOISE_ENGINE && engine != NOISE_FULL_ENGINE && engine != LOWFORM_ENGINE; }
    static boolean usesRegions(int engine) { return usesSample(engine) && engine != SAMPLE; }
    static boolean hasDrumCategories(int engine) { return isDrumEngine(engine) || engine == NOISE_ENGINE; }

    private static int synthesizer(int engine) {
        if (engine == FM_FULL_ENGINE) return FULL_FM;
        if (engine == RESON_FULL_ENGINE) return FULL_RESON;
        if (engine == TABLE_FULL_ENGINE) return FULL_TABLE;
        return engine < SAMPLE ? engine : FM;
    }

    static int patchSize(int engine) {
        int model = model(engine, 0);
        int[] sampleFields = expandedSampleFields(model);
        if (sampleFields != null) return WORDS + sampleFields.length + PATCH_TAIL.length;
        TonePages tone = VoicePatch.fullTone(model, synthesizer(engine));
        return WORDS + (tone == null ? SYNTH_WORDS : tone.fields.length) + PATCH_TAIL.length;
    }

    static int type(Pattern pattern, int head, int engine, boolean fileCues) {
        if (usesRegions(engine)) return fileCues ? 1 : 0;
        if (engine >= MembraneKickPatch.ID || engine == NOISE_ENGINE || engine == NOISE_FULL_ENGINE || engine == LOWFORM_ENGINE) return 0;
        if (engine == SAMPLE) {
            int mode = pattern.group(head, 4);
            for (int i = 0; i < SAMPLE_MODES.length; ++i) if (mode == SAMPLE_MODES[i]) return i;
            return 0;
        }
        int model = pattern.group(head, 0);
        return model < SYNTHS ? model : head;
    }

    static String[] types(int engine) {
        if (engine == MembraneKickPatch.ID) return new String[]{"KICK"};
        if (engine == MediumPatch.ID) return new String[]{"BODY"};
        if (engine == ScannedPatch.ID || engine == NOISE_FULL_ENGINE || engine == LOWFORM_ENGINE) return FULL_NOISE_CATEGORIES;
        if (engine == NOISE_ENGINE) return NOISE_CATEGORIES;
        return usesRegions(engine) ? SLICE_TYPES : engine == SAMPLE ? SAMPLE_TYPES : DRUM_TYPES;
    }

    static int model(int engine, int type) {
        if (engine == NOISE_FULL_ENGINE) return FULL_NOISE_MODEL;
        if (engine == LOWFORM_ENGINE) return LowformPatch.MODEL;
        if (engine >= MembraneKickPatch.ID) return engine;
        if (engine == MOTION_ENGINE) return MotionPatch.MODEL;
        return isDrumEngine(engine) ? DRUM_MODELS[type] : SAMPLE_MODEL + engine - SAMPLE;
    }

    static int model(int engine, int type, Preset preset) {
        return preset != null && preset.voicing >= 0 ? preset.voicing : model(engine, type);
    }

    private static int selectedModel(Pattern pattern, int head, int engine, int type, Preset preset) {
        int active = pattern.group(head, 0);
        if (preset == null && isDrumEngine(engine) && type >= SYNTHS && active < SYNTHS) return active;
        return model(engine, type, preset);
    }

    static Preset[] options(int engine, int type) {
        switch (engine) {
            case MembraneKickPatch.ID: return MEMBRANE;
            case MediumPatch.ID: return MEDIUM;
            case ScannedPatch.ID: return SynthPresets.options(engine, type);
            case FM_FULL_ENGINE: return FULL_FM_OPTIONS;
            case RESON_FULL_ENGINE: return FULL_RESON_OPTIONS;
            case TABLE_FULL_ENGINE: return FULL_TABLE_OPTIONS;
            case NOISE_ENGINE: return NOISE_PRESETS[type];
            case NOISE_FULL_ENGINE: return FULL_NOISE_PRESETS;
            case LOWFORM_ENGINE: return LOWFORM_PRESETS;
            case MOTION_ENGINE: return type == 0 ? MOTION_PRESETS : MARKED_MOTION_PRESETS;
            case WAVESETS: return type == 0 ? WAVESET_PRESETS : MARKED_WAVESET_PRESETS;
            case WEAVE: return type == 0 ? WEAVE_PRESETS : MARKED_WEAVE_PRESETS;
            case GRAINS: return type == 0 ? GRAIN_PRESETS : MARKED_GRAIN_PRESETS;
            case TEXTURE: return type == 0 ? TEXTURE_PRESETS : MARKED_TEXTURE_PRESETS;
            case CUT_UPS: return type == 0 ? CUT_PRESETS : MARKED_CUT_PRESETS;
            case SLICE: return SLICE_PRESETS[type];
            case SAMPLE: return SAMPLES[type];
            default: return DRUMS[engine][type];
        }
    }

    static String name(Pattern pattern, int head, int engine, int type) {
        Preset match = factoryMatch(pattern, head, engine, type);
        return match == null ? "Edited" : match.name;
    }

    static Preset factoryMatch(Pattern pattern, int head, int engine, int type) {
        for (Preset preset : options(engine, type))
            if (preset.matches(pattern, head, engine, model(engine, type, preset))) return preset;
        return null;
    }

    static int playbackMode(int engine, int type) {
        if (engine == ScannedPatch.ID) return 0;
        if (engine == SAMPLE) return SAMPLE_MODES[type];
        if (engine == MOTION_ENGINE) return type == 1 ? Pattern.SLICE_MODE : 0;
        if (isFullEngine(engine) || engine == NOISE_FULL_ENGINE || engine == LOWFORM_ENGINE) return 0;
        if (engine == SLICE) return Pattern.SLICE_MODE;
        return engine == WAVESETS ? 0 : 2;
    }

    static int[] preview(Pattern pattern, int head, int engine, int type, Preset preset, int cueEnd) {
        int[] request = new int[6 + patchSize(engine)];
        request[0] = head;
        request[1] = selectedModel(pattern, head, engine, type, preset);
        request[2] = synthesizer(engine);
        request[3] = playbackMode(engine, type);
        request[4] = preset != null && preset.sliceCount != 0 ? preset.sliceCount : pattern.group(head, 5);
        request[5] = cueEnd;
        int[] patch = patchWords(pattern, head, engine, request[1], preset);
        System.arraycopy(patch, 0, request, 6, patch.length);
        return request;
    }

    static int[] patchWords(Pattern pattern, int head, int engine, int model, Preset preset) {
        int[] words = new int[patchSize(engine)];
        words[NOTE] = -1;
        for (int field = ATTACK; field < WORDS; ++field)
            words[field] = preset == null ? pattern.voice(head, model, field) : preset.value(model, field);
        int[] fields = engineFields(engine);
        for (int i = 0; i < fields.length; ++i)
            words[WORDS + i] = preset == null ? pattern.voice(head, model, fields[i]) : preset.value(model, fields[i]);
        for (int i = 0; i < PATCH_TAIL.length; ++i) {
            int field = PATCH_TAIL[i];
            words[words.length - PATCH_TAIL.length + i] = preset == null ? pattern.voice(head, model, field) : preset.value(model, field);
        }
        return words;
    }

    static boolean expandedSamplePreset(int engine) { return expandedSampleFields(model(engine, 0)) != null; }

    static int[] migrateSamplePreset(int engine, int[] legacy, boolean peak) {
        int model = model(engine, 0), baseWords = model < Pattern.CUT_MODEL ? 0 : phraseFields(model).length;
        int[] patch = new int[patchSize(engine)], fields = expandedSampleFields(model);
        System.arraycopy(legacy, 0, patch, 0, WORDS + baseWords);
        for (int i = baseWords; i < fields.length; ++i)
            patch[WORDS + i] = defaultFor(model, fields[i]);
        if (peak) patch[patch.length - 1] = legacy[legacy.length - 1];
        return patch;
    }

    static Preset userPreset(String name, int engine, int type, int count, int model, int[] words) {
        boolean equal = usesRegions(engine) && type == 0;
        if ((equal ? count < 2 || count > 16 : count != 0) || words.length != patchSize(engine)) return null;
        if (isDrumEngine(engine) ? model < 0 || model >= SYNTHS : model != model(engine, type)) return null;
        int[] fields = engineFields(engine);
        int[] changes = new int[2 * (WORDS - ATTACK + fields.length + PATCH_TAIL.length)];
        for (int i = 0; i < changes.length / 2 - PATCH_TAIL.length; ++i) {
            int index = i + ATTACK;
            int field = index < WORDS ? index : fields[index - WORDS];
            int value = words[index];
            if (value < min(field) || value > max(field)) return null;
            changes[2 * i] = field;
            changes[2 * i + 1] = value;
        }
        for (int i = 0; i < PATCH_TAIL.length; ++i) {
            int field = PATCH_TAIL[i], value = words[words.length - PATCH_TAIL.length + i];
            if (value != clamp(field, value)) return null;
            int offset = changes.length - 2 * (PATCH_TAIL.length - i);
            changes[offset] = field;
            changes[offset + 1] = value;
        }
        return new Preset(name, "User preset", count, model, changes);
    }

    static void apply(Pattern pattern, int head, int engine, int type, Preset preset) {
        int previous = pattern.group(head, 0), model = selectedModel(pattern, head, engine, type, preset);
        pattern.setGroup(head, 0, model);
        if (isDrumEngine(engine)) {
            int synth = synthesizer(engine);
            if (isFullEngine(engine) && (previous >= SYNTHS || pattern.synth(head) != synth))
                pattern.setGroup(head, 4, playbackMode(engine, type));
            pattern.setSynth(head, synth);
        }
        else if (engine == SAMPLE) pattern.setGroup(head, 4, SAMPLE_MODES[type]);
        else if (engine == MOTION_ENGINE || engine >= MembraneKickPatch.ID && previous != model) pattern.setGroup(head, 4, playbackMode(engine, type));
        else if (engine == SLICE && previous != Pattern.SLICE_MODEL) pattern.setGroup(head, 4, Pattern.SLICE_MODE);
        else if ((engine == WAVESETS || engine == NOISE_FULL_ENGINE || engine == LOWFORM_ENGINE)
                && previous != model) pattern.setGroup(head, 4, 0);
        if (preset != null) preset.apply(pattern, head, engine, model);
    }

    private SoundPresets() {}
}
