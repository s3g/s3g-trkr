package com.s3g.trkr;

import java.util.function.BiFunction;

final class SoundBrowser {
    static final int VISIBLE_ROWS = 4;
    final Pattern pattern;
    final int head;
    private final int activeEngine, activeType;
    private final int[] filters = new int[SoundPresets.ENGINES.length];
    private final BiFunction<Integer, Integer, SoundPresets.Preset[]> options;
    private SoundPresets.Preset[] presets;
    private int scroll;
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
                && engine < SoundPresets.SAMPLE && model < VoicePatch.SYNTHS) return model;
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

    boolean selectEngine(int index) {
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
        if (dx != 0) return selectType((type() + dx + types().length) % types().length);
        return selectPreset(cursor + dy);
    }

    boolean cycleEngine(int delta) {
        return selectEngine((engine + delta + filters.length) % filters.length);
    }
}
