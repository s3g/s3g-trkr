package com.s3g.trkr;

final class SoundBrowser {
    final Pattern pattern;
    final int head;
    private final int[] filters = new int[SoundPresets.ENGINES.length];
    int engine, cursor;

    SoundBrowser(Pattern pattern, int head, boolean fileCues) {
        this.pattern = pattern;
        this.head = head;
        engine = SoundPresets.engine(pattern, head);
        for (int i = 0; i < filters.length; ++i) filters[i] = SoundPresets.type(pattern, head, i, fileCues);
    }

    int type() { return filters[engine]; }
    String[] types() { return SoundPresets.types(engine); }
    SoundPresets.Preset[] presets() { return SoundPresets.options(engine, type()); }
    SoundPresets.Preset selected() { return cursor == 0 ? null : presets()[cursor - 1]; }

    void selectEngine(int index) {
        if (engine == index) return;
        engine = index;
        cursor = 0;
    }

    void selectType(int index) {
        if (type() == index) return;
        filters[engine] = index;
        cursor = 0;
    }

    void move(int dx, int dy) {
        if (dx != 0) selectType((type() + dx + types().length) % types().length);
        if (dy != 0) cursor = Math.max(0, Math.min(presets().length, cursor + dy));
    }

    void cycleEngine(int delta) {
        selectEngine((engine + delta + filters.length) % filters.length);
    }
}
