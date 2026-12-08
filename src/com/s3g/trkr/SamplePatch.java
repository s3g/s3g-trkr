package com.s3g.trkr;

import static com.s3g.trkr.VoicePatch.*;

final class SamplePatch {
    static final int SAMPLE = 6, SLICE = 7, CUT = 8, TEXTURE = 9, WAVESET = 13;
    static final int FIRST = WeavePatch.FIRST + WeavePatch.COUNT;
    static final int PLAY = FIRST, POSITION = PLAY + 1, FIELD = PLAY + 2, SPEED = PLAY + 3,
        JOIN = PLAY + 4, STRETCH = PLAY + 5, RATIO = PLAY + 6;
    static final int SLICE_PLAY = FIRST + 7, SLICE_POSITION = SLICE_PLAY + 1, SLICE_FIELD = SLICE_PLAY + 2,
        SLICE_SPEED = SLICE_PLAY + 3, SLICE_JOIN = SLICE_PLAY + 4, SLICE_MAP = SLICE_PLAY + 5,
        SLICE_COUNT = SLICE_PLAY + 6, SLICE_PREROLL = SLICE_PLAY + 7;
    static final int CUT_CLOCK = FIRST + 15, CUT_DIVISION = CUT_CLOCK + 1, CUT_RATE = CUT_CLOCK + 2,
        CUT_TIME_VAR = CUT_CLOCK + 3, CUT_DUTY = CUT_CLOCK + 4, CUT_MAP = CUT_CLOCK + 5,
        CUT_REGIONS = CUT_CLOCK + 6, CUT_POLY = CUT_CLOCK + 7, CUT_POSITION = CUT_CLOCK + 8,
        CUT_FIELD = CUT_CLOCK + 9, CUT_SPEED = CUT_CLOCK + 10;
    static final int TEX_SUB_HZ = FIRST + 26, TEX_MAP = TEX_SUB_HZ + 1, TEX_REGIONS = TEX_SUB_HZ + 2,
        TEX_SCALE = TEX_SUB_HZ + 3, TEX_POSITION = TEX_SUB_HZ + 4, TEX_FIELD = TEX_SUB_HZ + 5,
        TEX_SPEED = TEX_SUB_HZ + 6;
    static final int WAVE_ADVANCE = FIRST + 33, WAVE_PROCESS = WAVE_ADVANCE + 1, WAVE_DEPTH = WAVE_ADVANCE + 2,
        WAVE_DETAIL = WAVE_ADVANCE + 3, WAVE_FIELD = WAVE_ADVANCE + 4, WAVE_SPEED = WAVE_ADVANCE + 5, COUNT = 39;

    private static final String[] DIRECTIONS = {"FORWARD", "REVERSE", "LOOP", "PING PONG"};
    static final int MAP_HEAD = 0, MAP_TRANSIENTS = 2, MAP_WAV_CUES = 3, MAP_AUTO = 4;
    private static final String[] MAPS = {"HEAD MAP", "EQUAL", "TRANSIENTS", "WAV CUES", "AUTO"};

    static final TonePages SAMPLE_PAGES = new TonePages(PLAY, new String[]{"PLAYBACK", "SOURCE"},
        new int[][]{{PLAY, SPEED, JOIN}, {POSITION, FIELD, STRETCH, RATIO}},
        new TonePages.Parameter[]{choices("Play", "PLY", DIRECTIONS), position("POS"), field("FLD"),
            speed("SPD"), ms("Join", "JON", 100, 5), choices("Stretch", "STR", "OFF", "ON"),
            value("Ratio", "RAT", 25, 400, 100, 100, "×")},
        (param, values) -> (param != JOIN || values.applyAsInt(PLAY) == 2)
            && (param != RATIO || values.applyAsInt(STRETCH) != 0), PLAY, STRETCH);
    static final TonePages SLICE_PAGES = new TonePages(SLICE_PLAY, new String[]{"PLAYBACK", "SOURCE", "REGIONS"},
        new int[][]{{SLICE_PLAY, SLICE_SPEED, SLICE_JOIN}, {SLICE_POSITION, SLICE_FIELD},
            {SLICE_MAP, SLICE_COUNT, SLICE_PREROLL}},
        new TonePages.Parameter[]{choices("Play", "PLY", DIRECTIONS), position("POS"), field("FLD"),
            speed("SPD"), ms("Join", "JON", 100, 5), choices("Map", "MAP", MAPS),
            value("Regions", "REG", 1, 128, 8, 1, ""), ms("Pre-roll", "PRE", 30, 0)},
        (param, values) -> {
            if (param == SLICE_JOIN) return values.applyAsInt(SLICE_PLAY) == 2;
            if (param != SLICE_COUNT) return true;
            return editableRegionCount(values.applyAsInt(SLICE_MAP));
        }, SLICE_PLAY, SLICE_MAP);
    static final TonePages CUT_PAGES = new TonePages(CUT_CLOCK, new String[]{"CLOCK", "PATH", "READER", "SOURCE"},
        new int[][]{{CUT_CLOCK, CUT_DIVISION, CUT_RATE, CUT_TIME_VAR, CUT_DUTY},
            {CUT_ORDER, CUT_REPEAT, CUT_POLY}, {CUT_REVERSE, CUT_PITCH, CUT_LEVEL, CUT_JOIN},
            {CUT_MAP, CUT_REGIONS, CUT_POSITION, CUT_FIELD, CUT_SPEED}},
        new TonePages.Parameter[]{choices("Clock", "CLK", "HIT", "FREE", "TEMPO"),
            choices("Division", "DIV", "1/4", "1/8", "1/8T", "1/16", "1/16T", "1/32"),
            value("Rate", "RTE", 25, 6400, 400, 100, "Hz"), percent("Time variation", "TVR", 0),
            value("Cut gate", "DUT", 5, 100, 100, 1, "%"), choices("Map", "MAP", MAPS), regions(),
            choices("Poly path", "POL", "TOGETHER", "STAGGER", "ROTATE", "RANDOM"), position("POS"),
            field("FLD"), speed("SPD")},
        (param, values) -> {
            int clock = values.applyAsInt(CUT_CLOCK);
            if (param == CUT_DIVISION) return clock == 2;
            if (param == CUT_RATE) return clock == 1;
            if (param == CUT_REGIONS) return editableRegionCount(values.applyAsInt(CUT_MAP));
            return (param != CUT_TIME_VAR && param != CUT_DUTY && param != CUT_POLY) || clock != 0;
        }, CUT_CLOCK, CUT_MAP);
    static final TonePages TEX_PAGES = new TonePages(TEX_SUB_HZ, new String[]{"EVENTS", "PATTERN", "SOURCE"},
        new int[][]{{TEX_MODE, TEX_SUB_HZ, TEX_RATE, TEX_LENGTH, TEX_SCATTER},
            {TEX_PITCH, TEX_GROUP, TEX_SCALE, TEX_SPREAD, TEX_SEED},
            {TEX_MAP, TEX_REGIONS, TEX_POSITION, TEX_FIELD, TEX_SPEED}},
        new TonePages.Parameter[]{choices("Rate range", "SUB", "1–24 HZ", "0.25 HZ", "0.50 HZ", "0.75 HZ"),
            choices("Map", "MAP", MAPS), regions(), choices("Scale", "SCL", "CHROMATIC", "MINOR", "MAJOR", "PENTA"),
            position("POS"), field("FLD"), speed("SPD")},
        (param, values) -> {
            if (param == TEX_GROUP) return values.applyAsInt(TEX_MODE) != 0;
            if (param == TEX_RATE) return values.applyAsInt(TEX_SUB_HZ) == 0;
            if (param == TEX_REGIONS) return editableRegionCount(values.applyAsInt(TEX_MAP));
            return param != TEX_SCALE || values.applyAsInt(TEX_PITCH) > 0;
        }, TEX_MODE, TEX_SUB_HZ, TEX_PITCH, TEX_MAP);
    static final TonePages WAVE_PAGES = new TonePages(WAVE_ADVANCE, new String[]{"CYCLES", "PROCESS", "SOURCE"},
        new int[][]{{CYCLE_GROUP, CYCLE_REPEAT, CYCLE_STRIDE, CYCLE_ORDER, WAVE_ADVANCE},
            {WAVE_PROCESS, WAVE_DEPTH, CYCLE_EDGE}, {CYCLE_POS, WAVE_FIELD, WAVE_SPEED, WAVE_DETAIL}},
        new TonePages.Parameter[]{choices("Advance", "ADV", "STRETCH", "PRESERVE", "HOLD"),
            choices("Process", "PRC", "REPEAT", "OMIT", "REPLACE", "ENVELOPE", "MULTIPLY", "INTERPOLATE",
                "FRACTAL", "HARMONIC", "GROUP REVERSE", "CYCLE REVERSE"), percent("Depth", "DPT", 100),
            choices("Detail", "DTL", "RAW", "8 KHZ", "4 KHZ", "1 KHZ", "250 HZ"), field("FLD"), speed("SPD")},
        (param, values) -> (param != WAVE_DEPTH || values.applyAsInt(WAVE_PROCESS) != 0)
            && (param != CYCLE_STRIDE || values.applyAsInt(WAVE_ADVANCE) != 2), WAVE_PROCESS, WAVE_ADVANCE);

    private static final TonePages[] PAGES = {SAMPLE_PAGES, SLICE_PAGES, CUT_PAGES, TEX_PAGES, WAVE_PAGES};
    private static final int[] LEGACY_WORDS = {0, 0, 6, 8, 6};
    private static final int[][] FIELDS = new int[PAGES.length][];
    static {
        for (int i = 0; i < PAGES.length; ++i) {
            int model = i == PAGES.length - 1 ? WAVESET : SAMPLE + i;
            int base = LEGACY_WORDS[i];
            int[] extra = PAGES[i].fields;
            FIELDS[i] = new int[base + extra.length];
            if (base != 0) System.arraycopy(VoicePatch.phraseFields(model), 0, FIELDS[i], 0, base);
            System.arraycopy(extra, 0, FIELDS[i], base, extra.length);
        }
    }

    private static int index(int model) {
        return model == WAVESET ? PAGES.length - 1 : model >= SAMPLE && model <= TEXTURE ? model - SAMPLE : -1;
    }

    static TonePages pages(int model) {
        int i = index(model);
        return i >= 0 ? PAGES[i] : null;
    }

    static int[] fields(int model) {
        int i = index(model);
        return i >= 0 ? FIELDS[i] : null;
    }

    private static boolean editableRegionCount(int map) {
        return map != MAP_HEAD && map != MAP_WAV_CUES && map != MAP_TRANSIENTS;
    }

    static int regionSourceField(int model) {
        if (model == SLICE) return SLICE_MAP;
        if (model == CUT) return CUT_MAP;
        return model == TEXTURE ? TEX_MAP : -1;
    }

    static int regionCountField(int model) {
        if (model == SLICE) return SLICE_COUNT;
        return model == CUT ? CUT_REGIONS : TEX_REGIONS;
    }

    static int regionPositionField(int model) {
        if (model == SLICE) return SLICE_POSITION;
        return model == CUT ? CUT_POSITION : TEX_POSITION;
    }

    static int regionWidthField(int model) {
        if (model == SLICE) return SLICE_FIELD;
        return model == CUT ? CUT_FIELD : TEX_FIELD;
    }

    static TonePages metadata(int field) {
        if (field >= WAVE_ADVANCE) return WAVE_PAGES;
        if (field >= TEX_SUB_HZ) return TEX_PAGES;
        if (field >= CUT_CLOCK) return CUT_PAGES;
        return field >= SLICE_PLAY ? SLICE_PAGES : SAMPLE_PAGES;
    }

    private static TonePages.Parameter choices(String name, String shortName, String... choices) {
        return new TonePages.Parameter(name, shortName, 0, choices.length - 1, 0, 1, 1, "", false, choices);
    }

    private static TonePages.Parameter value(String name, String shortName, int min, int max, int initial, int scale, String unit) {
        return new TonePages.Parameter(name, shortName, min, max, initial, 1, scale, unit, false);
    }

    private static TonePages.Parameter percent(String name, String shortName, int initial) {
        return value(name, shortName, 0, 100, initial, 1, "%");
    }

    private static TonePages.Parameter ms(String name, String shortName, int max, int initial) {
        return value(name, shortName, 0, max, initial, 1, "ms");
    }

    private static TonePages.Parameter position(String shortName) { return percent("Position", shortName, 50); }
    private static TonePages.Parameter field(String shortName) { return value("Field", shortName, 2, 100, 100, 1, "%"); }
    private static TonePages.Parameter speed(String shortName) { return value("Speed", shortName, 5, 400, 100, 100, "×"); }
    private static TonePages.Parameter regions() { return value("Regions", "REG", 1, 64, 8, 1, ""); }

    private SamplePatch() {}
}
