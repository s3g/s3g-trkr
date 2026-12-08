package com.s3g.trkr;

import java.util.function.BiFunction;

final class SoundBrowser {
    static final int VISIBLE_ROWS = 4, ENGINE_ROWS = 6;
    final Pattern pattern;
    final int head;
    private final int activeEngine, activeType;
    private final int[] filters = new int[SoundPresets.ENGINES.length];
    private final BiFunction<Integer, Integer, SoundPresets.Preset[]> options;
    private SoundPresets.Preset[] presets;
    private int scroll, engineFocus = -1;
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

    boolean choosingEngine() { return engineFocus >= 0; }
    int engineFocus() { return engineFocus; }

    void toggleEnginePicker() { engineFocus = choosingEngine() ? -1 : engine; }

    boolean selectEngine(int index) {
        engineFocus = -1;
        if (engine == index) return false;
        engine = index;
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
            int start = engineFocus / ENGINE_ROWS * ENGINE_ROWS;
            if (dx != 0) {
                int column = Math.max(0, Math.min((filters.length - 1) / ENGINE_ROWS, engineFocus / ENGINE_ROWS + dx));
                engineFocus = Math.min(filters.length - 1, column * ENGINE_ROWS + engineFocus % ENGINE_ROWS);
            } else {
                int last = Math.min(start + ENGINE_ROWS, filters.length) - 1;
                engineFocus = Math.max(start, Math.min(last, engineFocus + dy));
            }
            return false;
        }
        if (dx != 0) return selectType((type() + dx + types().length) % types().length);
        return selectPreset(cursor + dy);
    }

    boolean cycleEngine(int delta) {
        if (choosingEngine()) {
            engineFocus = (engineFocus + delta + filters.length) % filters.length;
            return false;
        }
        return selectEngine((engine + delta + filters.length) % filters.length);
    }
}
