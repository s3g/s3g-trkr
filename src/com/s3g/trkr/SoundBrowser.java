package com.s3g.trkr;

import java.util.function.BiFunction;

final class SoundBrowser {
    static final int VISIBLE_ROWS = 4;
    private static final int[] ENGINE_ORDER = {
        SoundPresets.FM_FULL_ENGINE, VoicePatch.FM, SoundPresets.LOWFORM_ENGINE, SoundPresets.NOISE_FULL_ENGINE, SoundPresets.NOISE_ENGINE,
        SoundPresets.RESON_FULL_ENGINE, VoicePatch.RESON, MembraneKickPatch.ID, MediumPatch.ID, ScannedPatch.ID, SoundPresets.TABLE_FULL_ENGINE, VoicePatch.TABLE,
        SoundPresets.CUT_UPS, SoundPresets.GRAINS, SoundPresets.MOTION_ENGINE, SoundPresets.SAMPLE, SoundPresets.SLICE,
        SoundPresets.TEXTURE, SoundPresets.WAVESETS, SoundPresets.WEAVE
    };
    static final int ENGINE_COUNT = ENGINE_ORDER.length, ENGINE_ROWS = (int) java.util.Arrays.stream(ENGINE_ORDER)
        .filter(engine -> !SoundPresets.usesSample(engine)).count();

    static int engineAt(int position) { return ENGINE_ORDER[position]; }

    private int enginePosition(int engine) {
        for (int position = 0; position < engines.length; ++position)
            if (engines[position] == engine) return position;
        return 0;
    }

    final Pattern pattern;
    final int head;
    final TrkrBanks.Mode bankMode;
    private final int[] engines;
    private final int activeEngine, activeType;
    private final int[] filters = new int[SoundPresets.ENGINES.length];
    private final BiFunction<Integer, Integer, SoundPresets.Preset[]> options;
    private SoundPresets.Preset[] presets;
    private int scroll, engineFocusPosition = -1;
    int engine, cursor;
    boolean autoplay;

    SoundBrowser(Pattern pattern, int head, boolean fileCues, int activeType, boolean autoplay,
                 BiFunction<Integer, Integer, SoundPresets.Preset[]> options) {
        this(pattern, head, fileCues, activeType, autoplay, options, null);
    }

    SoundBrowser(Pattern pattern, int head, boolean fileCues, int activeType, boolean autoplay,
                 BiFunction<Integer, Integer, SoundPresets.Preset[]> options, TrkrBanks.Mode bankMode) {
        this.pattern = pattern;
        this.head = head;
        this.bankMode = bankMode;
        activeEngine = SoundPresets.engine(pattern, head);
        if (bankMode == TrkrBanks.Mode.SAMPLE) {
            engines = activeEngine != SoundPresets.SAMPLE && activeEngine != SoundPresets.SLICE && bankMode.offers(activeEngine)
                ? new int[]{SoundPresets.SAMPLE, SoundPresets.SLICE, activeEngine}
                : new int[]{SoundPresets.SAMPLE, SoundPresets.SLICE};
        } else {
            engines = bankMode == null ? ENGINE_ORDER : java.util.Arrays.stream(ENGINE_ORDER).filter(bankMode::offers).toArray();
        }
        this.autoplay = autoplay;
        this.options = options;
        engine = engines[enginePosition(activeEngine)];
        this.activeType = engine == activeEngine && activeType >= 0 && activeType < types().length ? activeType : 0;
        for (int candidate : engines)
            filters[candidate] = melodic() ? this.activeType : SoundPresets.type(pattern, head, candidate, fileCues);
        filters[engine] = this.activeType;
        refresh();
    }

    int engineCount() { return engines.length; }
    int engineRows() { return bankMode == null ? ENGINE_ROWS : (engines.length + 1) / 2; }
    int offeredEngine(int position) { return engines[position]; }

    boolean melodic() { return bankMode == TrkrBanks.Mode.SYNTH; }
    int type() { return filters[engine]; }
    private boolean showStoredSound() { return bankMode == null || engine == activeEngine && type() == activeType; }
    int soundType() {
        int model = pattern.group(head, 0);
        if (selected() == null && engine == activeEngine && type() == activeType
                && SoundPresets.isDrumEngine(engine) && model < VoicePatch.SYNTHS) return model;
        return type();
    }
    String[] types() { return bankMode == null ? SoundPresets.types(engine) : bankMode.presetCategories(engine); }
    SoundPresets.Preset preset(int row) {
        int index = row - (showStoredSound() ? 1 : 0);
        return index < 0 ? null : presets[index];
    }
    SoundPresets.Preset selected() { return preset(cursor); }
    int rows() { return presets.length + (showStoredSound() ? 1 : 0); }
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
    int engineFocus() { return choosingEngine() ? engines[engineFocusPosition] : -1; }

    void toggleEnginePicker() { engineFocusPosition = choosingEngine() ? -1 : enginePosition(engine); }

    boolean selectEngine(int engineId) {
        if (engineId != engines[enginePosition(engineId)]) return false;
        engineFocusPosition = -1;
        if (engine == engineId) return false;
        engine = engineId;
        refresh();
        return true;
    }

    boolean selectType(int index) {
        if (index < 0 || index >= types().length || type() == index) return false;
        filters[engine] = index;
        refresh();
        return true;
    }

    boolean move(int dx, int dy) {
        if (choosingEngine()) {
            int rows = engineRows(), count = engineCount();
            int start = engineFocusPosition / rows * rows;
            if (dx != 0) {
                int lastColumn = (count - 1) / rows;
                int column = Math.max(0, Math.min(lastColumn, engineFocusPosition / rows + dx));
                engineFocusPosition = Math.min(count - 1, column * rows + engineFocusPosition % rows);
            } else {
                int last = Math.min(start + rows, count) - 1;
                engineFocusPosition = Math.max(start, Math.min(last, engineFocusPosition + dy));
            }
            return false;
        }
        if (dx != 0) return selectType((type() + dx + types().length) % types().length);
        return selectPreset(cursor + dy);
    }

    boolean cycleEngine(int delta) {
        int position = choosingEngine() ? engineFocusPosition : enginePosition(engine);
        int next = Math.floorMod(position + delta, engineCount());
        if (choosingEngine()) {
            engineFocusPosition = next;
            return false;
        }
        return selectEngine(engines[next]);
    }
}
