package com.s3g.trkr;

import android.graphics.Canvas;
import android.view.MotionEvent;
import java.util.Arrays;

/** A momentary read of the grid. Pattern edits and undo belong to the Draw tool. */
final class GridPerformance {
    private final TrkrView view;
    private final TrkrActivity app;
    private final int[] visits = new int[Pattern.POINTS];
    private final boolean[] span = new boolean[Pattern.CELLS];
    private final int[] ticks = new int[Pattern.GROUPS * Pattern.CELLS];
    boolean enabled;
    private int bank = -1, sheet, lane, edit, firstFinger = -1, secondFinger = -1;
    private int first = -1, last = -1, lastCell = -1, firstCell = -1, direction, visitCount;
    private Pattern pattern;
    private String selection = "";
    String selection() { return selection; }

    GridPerformance(TrkrView view, TrkrActivity app) { this.view = view; this.app = app; }

    boolean available() {
        return app.surface == TrkrActivity.GRID && !app.metersVisible && !app.song.active()
            && !app.sceneLoading && !app.editingLocks() && !app.clipboardOpen && !app.modalEditorOpen()
            && !app.chainsPanel && !app.outputPanel && !app.bankMixer && !app.upperMixerPanel()
            && !app.upperSoundPanel() && !app.upperTimingPanel();
    }
    void validate() {
        if (bank >= 0 && (!available() || !app.audio.playing || pattern != app.pattern || edit != app.editVersion
                || bank != app.banks.selected || sheet != app.activeSheet() || lane != app.group
                || !app.banks.slots[bank].running || (app.banks.slots[bank].lanes & (1 << lane)) == 0))
            release();
    }
    void release() {
        if (bank >= 0) app.audio.holdGrid(bank, null);
        bank = -1; pattern = null; selection = ""; first = last = firstFinger = secondFinger = firstCell = lastCell = -1;
        Arrays.fill(span, false);
    }
    boolean marked(int cell) { return bank >= 0 && span[cell]; }

    private int visitCell(int index) { return pattern.clipCell(pattern.pathCell(0, lane, visits[index])); }
    private int occurrence(int cell, int after) {
        for (int step = 1; step <= visitCount; ++step) {
            int index = Math.floorMod(after + step * direction, visitCount);
            if (visitCell(index) == cell) return index;
        }
        return -1;
    }
    private int audibleVisit() { return (int)(app.readout[Pattern.displayVisits(0)] >>> (8 * lane)) & 255; }

    private void publish() {
        Arrays.fill(span, false);
        if (first < 0) { selection = ""; app.audio.holdGrid(bank, null); return; }
        int end = last < 0 ? first : last, timing = 0;
        if (sheet == 0) {
            selection = end == first ? "VISIT " + (first+1) : "VISITS " + (first+1) + " → " + (end+1);
            for (int i = first;; i = Math.floorMod(i + direction, visitCount)) {
                span[visitCell(i)] = true;
                if (i == end) break;
            }
        } else {
            span[first] = true;
            selection = "HOLD " + TrkrView.coordinate(first);
            if (sheet == Pattern.MICROTIME) {
                int visit = occurrence(first, audibleVisit());
                timing = pattern.length(Pattern.MICROTIME,lane) == 0 && visit >= 0
                    ? pattern.effectiveMicrotime(lane, visits[visit], first) : pattern.cellMicrotime(lane, first);
            }
        }
        app.audio.holdGrid(bank, new TrkrAudio.GridHold(lane, sheet, first, end, direction, timing));
    }

    private void point(MotionEvent e, int pointer, boolean anchor) {
        int cell = view.atGrid((e.getX(pointer) - view.x0) / view.scale, (e.getY(pointer) - view.y0) / view.scale);
        if (cell < 0 || cell == (anchor ? firstCell : lastCell)) return;
        int value = sheet == 0 ? occurrence(cell, anchor || first < 0 ? audibleVisit() : first) : cell;
        if (value < 0 || (!anchor && first < 0)) return;
        if (anchor) { first = value; firstCell = cell; }
        else { last = value; lastCell = cell; }
        publish();
    }
    boolean touch(MotionEvent e) {
        int action = e.getActionMasked(), idx = e.getActionIndex();
        if (action == MotionEvent.ACTION_DOWN) {
            release();
            if (!enabled || !available() || view.atGrid((e.getX()-view.x0)/view.scale,(e.getY()-view.y0)/view.scale)<0)
                return false;
            // Consume taps in Perform even while stopped or on a cell outside the path.
            bank = app.banks.selected; lane = app.group; sheet = app.activeSheet(); edit = app.editVersion;
            pattern = app.pattern;
            firstFinger = e.getPointerId(0);
            visitCount = pattern.activeVisits(0, lane, visits);
            direction = (app.readout[Pattern.displaySheet(0) + Pattern.DISPLAY_STRIDE-1] & (1 << lane)) == 0 ? 1 : -1;
            if (app.audio.playing && app.banks.slots[bank].running && (app.banks.slots[bank].lanes & (1<<lane)) != 0)
                point(e, 0, true);
            return true;
        }
        if (bank < 0) return false;
        validate();
        if (bank < 0) return true;
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) release();
        else if (action == MotionEvent.ACTION_POINTER_DOWN && sheet == 0 && secondFinger < 0) {
            secondFinger = e.getPointerId(idx);
            point(e, idx, false);
        } else if (action == MotionEvent.ACTION_MOVE) {
            int anchor = e.findPointerIndex(firstFinger), end = e.findPointerIndex(secondFinger);
            if (anchor >= 0) point(e, anchor, true);
            if (end >= 0) point(e, end, false);
        } else if (action == MotionEvent.ACTION_POINTER_UP) {
            int finger = e.getPointerId(idx);
            if (finger == firstFinger && secondFinger < 0) { release(); return true; }
            if (finger == firstFinger) {
                firstFinger = secondFinger; first = last; firstCell = lastCell;
            } else if (finger != secondFinger) return true;
            secondFinger = last = lastCell = -1;
            publish();
        }
        return true;
    }

    void drawEvents(Canvas c, int sheet, int size, float x, float y, float w, float h) {
        if (!app.audio.playing) return;
        Arrays.fill(ticks, 0);
        for (int lane=0; lane<Pattern.GROUPS; ++lane) for (int i=0; i<Pattern.GRID_HISTORY; ++i) {
            long event = app.readout[Pattern.DISPLAY_GRID + lane*Pattern.GRID_HISTORY+i];
            int cell = (int)((event >>> (9*sheet)) & 511)-1;
            if (cell < 0 || cell % Pattern.COLS >= size || cell / Pattern.COLS >= size) continue;
            int velocity = (int)(event >>> 45) & 127;
            int alpha = Math.max(0, 245 - (int)(event >>> 53) * 3 / 2);
            int ink = (PanelView.COLORS[lane] & 0x00ffffff) | (alpha<<24);
            float left=x+(cell%Pattern.COLS)*w, top=y+(cell/Pattern.COLS)*h;
            if (velocity == 0) {
                view.box(c,left+3,top+3,w-7,h-7,ink,1);
            } else if ((event & (1L<<52)) != 0) {
                int tick = ticks[lane*Pattern.CELLS+cell]++;
                float gap=(w-6)/Pattern.GRID_HISTORY;
                view.fill(c,left+3+tick*gap,top+h-6,Math.max(1,gap-1),4,ink);
            } else {
                view.fill(c,left+3,top+h-5,(w-6)*(.12f+.88f*velocity/127f),3,ink);
            }
        }
    }
}
