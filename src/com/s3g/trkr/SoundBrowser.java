package com.s3g.trkr;

import java.util.function.BiFunction;

final class SoundBrowser {
    static final int VISIBLE_ROWS = 4;
    private static final int[] ENGINE_ORDER = {
        SoundPresets.FM_FULL_ENGINE, VoicePatch.FM, SoundPresets.LOWFORM_ENGINE, SoundPresets.NOISE_FULL_ENGINE, SoundPresets.NOISE_ENGINE,
        SoundPresets.RESON_FULL_ENGINE, VoicePatch.RESON, SoundPresets.TABLE_FULL_ENGINE, VoicePatch.TABLE,
        SoundPresets.CUT_UPS, SoundPresets.GRAINS, SoundPresets.MOTION_ENGINE, SoundPresets.SAMPLE, SoundPresets.SLICE,
        SoundPresets.TEXTURE, SoundPresets.WAVESETS, SoundPresets.WEAVE
    };
    static final int ENGINE_COUNT = ENGINE_ORDER.length, ENGINE_ROWS = (ENGINE_COUNT + 1) / 2;

    static int engineAt(int position) { return ENGINE_ORDER[position]; }

    private static int enginePosition(int engine) {
        for (int position = 0; position < ENGINE_COUNT; ++position)
            if (engineAt(position) == engine) return position;
        return 0;
    }

    final Pattern pattern;
    final int head;
    private final int activeEngine, activeType;
    private final int[] filters = new int[SoundPresets.ENGINES.length];
    private final BiFunction<Integer, Integer, SoundPresets.Preset[]> options;
    private SoundPresets.Preset[] presets;
    private int scroll, engineFocusPosition = -1;
    int engine, cursor;
    boolean autoplay;

    SoundBrowser(Pattern pattern, int head, boolean fileCues, int activeType, boolean autoplay,
                 BiFunction<Integer, Integer, SoundPresets.Preset[]> options) {
        this.pattern = pattern;
        this.head = head;
        this.activeType = activeType;
        this.autoplay = autoplay;
        this.options = options;
        activeEngine = engine = SoundPresets.engine(pattern, head);
        for (int i = 0; i < filters.length; ++i) filters[i] = SoundPresets.type(pattern, head, i, fileCues);
        filters[engine] = activeType;
        refresh();
    }

    int type() { return filters[engine]; }
    int soundType() {
        int model = pattern.group(head, 0);
        if (cursor == 0 && engine == activeEngine && type() == activeType
                && SoundPresets.isDrumEngine(engine) && model < VoicePatch.SYNTHS) return model;
        return type();
    }
    String[] types() { return SoundPresets.types(engine); }
    SoundPresets.Preset preset(int row) { return row == 0 ? null : presets[row - 1]; }
    SoundPresets.Preset selected() { return preset(cursor); }
    int rows() { return presets.length + 1; }
    int scroll() { return scroll; }
    int lastScroll() { return Math.max(0, rows() - VISIBLE_ROWS); }

    private void refresh() {
        presets = options.apply(engine, type());
        cursor = scroll = 0;
    }

    void scrollTo(int first) { scroll = Math.max(0, Math.min(lastScroll(), first)); }

    boolean selectPreset(int index) {
        int previous = cursor;
        cursor = Math.max(0, Math.min(rows() - 1, index));
        if (cursor < scroll) scrollTo(cursor);
        else if (cursor >= scroll + VISIBLE_ROWS) scrollTo(cursor - VISIBLE_ROWS + 1);
        return previous != cursor;
    }

    boolean choosingEngine() { return engineFocusPosition >= 0; }
    int engineFocus() { return choosingEngine() ? engineAt(engineFocusPosition) : -1; }

    void toggleEnginePicker() { engineFocusPosition = choosingEngine() ? -1 : enginePosition(engine); }

    boolean selectEngine(int engineId) {
        engineFocusPosition = -1;
        if (engine == engineId) return false;
        engine = engineId;
        refresh();
        return true;
    }

    boolean selectType(int index) {
        if (type() == index) return false;
        filters[engine] = index;
        refresh();
        return true;
    }

    boolean move(int dx, int dy) {
        if (choosingEngine()) {
            int start = engineFocusPosition / ENGINE_ROWS * ENGINE_ROWS;
            if (dx != 0) {
                int lastColumn = (ENGINE_COUNT - 1) / ENGINE_ROWS;
                int column = Math.max(0, Math.min(lastColumn, engineFocusPosition / ENGINE_ROWS + dx));
                engineFocusPosition = Math.min(ENGINE_COUNT - 1, column * ENGINE_ROWS + engineFocusPosition % ENGINE_ROWS);
            } else {
                int last = Math.min(start + ENGINE_ROWS, ENGINE_COUNT) - 1;
                engineFocusPosition = Math.max(start, Math.min(last, engineFocusPosition + dy));
            }
            return false;
        }
        if (dx != 0) return selectType((type() + dx + types().length) % types().length);
        return selectPreset(cursor + dy);
    }

    boolean cycleEngine(int delta) {
        int position = choosingEngine() ? engineFocusPosition : enginePosition(engine);
        int next = Math.floorMod(position + delta, ENGINE_COUNT);
        if (choosingEngine()) {
            engineFocusPosition = next;
            return false;
        }
        return selectEngine(engineAt(next));
    }
}
