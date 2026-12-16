package com.s3g.trkr;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import java.io.File;

import static com.s3g.trkr.PanelView.*;

/** The lower performance console. Detailed editing stays in the corresponding panel. */
final class TrkrConsole {
    private static final int LEFT = CONSOLE_LEFT, RIGHT = CONSOLE_RIGHT, GAP = CONSOLE_GAP;
    private static final int PRIMARY = 9, SURFACE = 63, TABS = CONSOLE_ROW_HEIGHT;
    private static final int TRACE = 123, TRACE_H = 60, LANE_PLAY = 186;
    private static final int BODY = 245, SECOND = 315, THIRD = 381, FOOT = CONSOLE_FOOT_TOP;
    private static final int BANK_TRANSPORT = 381;
    private static final int TABLE_CELL = 251, TABLE_ACTIONS = 313, TABLE_REGION = 376;
    private static final int LANES = 0, TABLE = 1, FILL = 2, SCENES = 3, SETUP = 4, MODE = 5, BANK = 6;
    private static final int SOUND = 0, FX = 3;
    static final int SCENES_PER_PAGE = 6;
    private static final int SCENE_ONE = 255, SCENE_TWO = 320, SCENE_ACTIONS = 389;
    private static final int SCENE_NEXT_X = 540;
    private static final String[] SCENE_TOOLS = {"SAVE AS", "UPDATE", "LIBRARY", "PATTERNS", "KITS", "CHAINS"};
    private static final String[] PATTERN_ACTIONS = {"LOAD PATTERN", "SAVE PATTERN", "UPDATE PATTERN", "PATTERN TOOLS"};
    private static final String[] KIT_ACTIONS = {"FACTORY KITS", "SAVED KITS", "AUDITION KIT", "SAVE KIT", "ASSIGN KIT", "DELETE UNUSED"};
    private static final String[] FILE_ACTIONS = {"LOAD PROJECT", "SAVE PROJECT", "IMPORT PACK", "EXPORT PACK",
        "IMPORT TABLES", "EXPORT TABLES", "OPEN SHARING", "TRKR FOLDER"};
    private static final int PROJECT_ONE = 280, PROJECT_TWO = 335, SETUP_ACTIONS = 254, RECORD_ACTIONS = 322;
    private static final int FILE_ONE = 379, FILE_TWO = 432;
    private static final int MIDI_ACTIONS = 288;
    private static final TrkrBanks.Mode[] BANK_MODES = {
        TrkrBanks.Mode.MIDI_CC, TrkrBanks.Mode.PERC, TrkrBanks.Mode.SYNTH, TrkrBanks.Mode.SAMPLE
    };
    private static final String[] SURFACES = {"GRID", "GEOMETRY", "WARPS", "METERS"};
    private final TrkrView panel;
    private final TrkrActivity owner;
    private final Path trace = new Path();
    private final int[][] visits = new int[Pattern.GROUPS][Pattern.POINTS];
    private final int[] count = new int[Pattern.GROUPS];
    private final String[] duration = {"", "", "", ""};
    private final int[] durationKey = new int[Pattern.GROUPS];
    private int page = -1, returnSection = LANES, scenePage;
    private boolean filling, ccAssignments, recordDesk;
    private float downX, downY;
    private File heldScene;
    private boolean sceneHoldConsumed;
    private final Runnable openHeldScene = this::openHeldScene;

    private void openHeldScene() {
        if (heldScene == null || section() != SCENES || projectDetail()) return;
        File under = sceneAt((downX - panel.x0) / panel.scale, (downY - panel.y0) / panel.scale);
        if (heldScene.equals(under)) {
            sceneHoldConsumed = true;
            panel.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            owner.manageScene(heldScene, false);
        }
        heldScene = null;
    }

    private void cancelSceneHold() {
        panel.removeCallbacks(openHeldScene);
        heldScene = null;
    }
    private int focusSection = -1, focusRow, focusColumn;

    TrkrConsole(TrkrView panel, TrkrActivity owner) {
        this.panel = panel;
        this.owner = owner;
    }

    boolean full() {
        if (owner.clipboardOpen || owner.editingLocks()) return false;
        if (owner.bankPicker) return true;
        if (page != owner.page) page = -1;
        if (owner.upperTimingPanel() || projectDetail()) return true;
        return page < 0
            && owner.page != TrkrActivity.TIMING
            && !(owner.page == TrkrActivity.PROJECT && !owner.sceneLibrary);
    }

    private int section() {
        if (owner.bankPicker) return BANK;
        switch (owner.page) {
            case TrkrActivity.HEAD: return filling ? FILL : LANES;
            case TrkrActivity.TABLE: return TABLE;
            case TrkrActivity.PROJECT: return SCENES;
            case TrkrActivity.SETUP: return SETUP;
            case TrkrActivity.TIMING: return owner.upperTimingPanel() ? returnSection : SETUP;
            default: return MODE;
        }
    }

    void drawHeader(Canvas c) {
        drawPrimary(c);
    }

    private void drawPrimary(Canvas c) {
        String[] labels = {"LANES", "TABLE", "FILL", "SCENES", "SETUP",
            owner.banks.slots[owner.banks.selected].mode.label, "BANK " + TrkrBanks.letter(owner.banks.selected)};
        tabs(c, labels, PRIMARY, section());
    }

    void draw(Canvas c) {
        drawPrimary(c);
        tabs(c, SURFACES, SURFACE, owner.surface);
        drawLanes(c);
        switch (section()) {
            case LANES: drawLaneDetails(c); break;
            case TABLE: drawTable(c); break;
            case FILL: drawFill(c); break;
            case SCENES: drawScenes(c); break;
            case SETUP: drawSetup(c); break;
            case MODE: drawMode(c); break;
            case BANK: drawBanks(c); break;
        }
        drawFooter(c);
        drawFocus(c);
    }

    boolean projectDetail() {
        return !owner.bankPicker && owner.page == TrkrActivity.PROJECT && !owner.sceneLibrary
            && owner.song.view() != SongDesk.SONG;
    }

    private String[] projectActions() {
        switch (owner.song.view()) {
            case SongDesk.KITS: return KIT_ACTIONS;
            default: return PATTERN_ACTIONS;
        }
    }

    // These subpages reuse the exact button that opened them for the return trip.
    private int projectOpener() { return 3 + owner.song.view(); }

    private int focusRows() {
        switch (section()) {
            case LANES: return 4;
            case SCENES: return 3;
            case MODE: return owner.midiCcBank() ? 3 : 2;
            case SETUP: return owner.setupFiles ? 4 : 2;
            default: return 1;
        }
    }

    private int focusColumns(int row) {
        if (section() == SETUP) {
            if (recordDesk) return row == 0 ? 1 : 2;
            if (row == 1) return !owner.setupFiles && owner.usbMidi.offered() ? 2 : 1;
            return 4;
        }
        if (projectDetail()) return row == 2 ? 1 : projectActions().length / 2;
        if (section() == SCENES) return row == 2 ? SCENE_TOOLS.length : 4;
        if (section() == MODE) {
            if (owner.midiCcBank()) return row == 0 || row == 1 && ccAssignments ? 4 : 1;
            return row == 0 ? 5 : owner.bankMode() == TrkrBanks.Mode.SAMPLE ? 3 : 2;
        }
        if (row < 2) return 4;
        if (row == 2) return owner.midiCcBank() ? 1 : 3;
        return 3;
    }

    private int focusTop() {
        if (section() == SETUP) {
            if (focusRow == 0) return SETUP_ACTIONS;
            if (focusRow == 1) return RECORD_ACTIONS;
            return focusRow == 2 ? FILE_ONE : FILE_TWO;
        }
        if (projectDetail()) return focusRow == 0 ? PROJECT_ONE : focusRow == 1 ? PROJECT_TWO : SCENE_ACTIONS;
        if (section() == SCENES) return focusRow == 0 ? SCENE_ONE : focusRow == 1 ? SCENE_TWO : SCENE_ACTIONS;
        if (section() == MODE) {
            if (owner.midiCcBank()) return focusRow == 0 ? MIDI_ACTIONS : focusRow == 1 ? 350 : THIRD + 25;
            return focusRow == 0 ? 251 : THIRD;
        }
        switch (focusRow) {
            case 0: return TRACE;
            case 1: return LANE_PLAY;
            case 2: return SECOND;
            default: return BANK_TRANSPORT;
        }
    }

    private int focusX() {
        if (section() == SCENES && !projectDetail() && focusRow < 2)
            return focusColumn == 3 ? SCENE_NEXT_X : sceneLeft(focusColumn);
        if (section() == MODE && owner.midiCcBank() && focusRow > 0)
            return left(focusRow == 2 ? 3 : focusColumn, 4);
        if (projectDetail() && focusRow == 2) return left(projectOpener(), SCENE_TOOLS.length);
        if (focusRow == 0 && section() == SETUP && recordDesk) return left(3, 4);
        if (section() == SETUP && !recordDesk && focusRow == 1) return left(Math.min(focusColumn, focusColumns(1) - 1), 4);
        int cols = section() == LANES && focusRow == 2 ? 3 : focusColumns(focusRow);
        return left(focusColumn, cols);
    }

    private int focusWidth() {
        if (section() == SCENES && !projectDetail() && focusRow < 2)
            return focusColumn == 3 ? RIGHT - SCENE_NEXT_X : sceneLeft(focusColumn + 1) - sceneLeft(focusColumn) - GAP;
        if (section() == MODE && owner.midiCcBank() && focusRow > 0)
            return width(focusRow == 2 ? 3 : focusColumn, 4);
        if (projectDetail() && focusRow == 2) return width(projectOpener(), SCENE_TOOLS.length);
        if (focusRow == 0 && section() == SETUP && recordDesk) return width(3, 4);
        if (section() == SETUP && !recordDesk && focusRow == 1) return width(Math.min(focusColumn, focusColumns(1) - 1), 4);
        int cols = section() == LANES && focusRow == 2 ? 3 : focusColumns(focusRow);
        return width(focusColumn, cols);
    }

    private int focusHeight() { return section() == LANES && focusRow == 0 ? TRACE_H : TABS; }

    private void drawFocus(Canvas c) {
        if (focused()) panel.box(c, focusX() + 1, focusTop() + 1, focusWidth() - 2, focusHeight() - 2, HIT, 2);
    }

    private int focusContext() { return projectDetail() ? 8 + owner.song.view() : section(); }

    private boolean canFocus() {
        if (!full() || owner.upperTimingPanel() || owner.chainsPanel || owner.outputPanel || owner.bankMixer) return false;
        switch (section()) {
            case MODE: return owner.page == TrkrActivity.ENGINE && !owner.upperSoundPanel() && owner.soundBrowser == null;
            case LANES: case SCENES: case SETUP: return true;
            default: return false;
        }
    }

    boolean focused() { return focusSection >= 0 && focusContext() == focusSection && canFocus(); }

    boolean moveFocus(int dx, int dy, boolean request) {
        if (!focused()) {
            if (!request || !canFocus()) return false;
            focusSection = focusContext();
            focusRow = focusColumn = 0;
        } else {
            focusRow = Math.max(0, Math.min(focusRows() - 1, focusRow + dy));
            focusColumn = Math.max(0, Math.min(focusColumns(focusRow) - 1, focusColumn + dx));
        }
        panel.invalidate();
        return true;
    }

    boolean leaveFocus() {
        if (!focused()) return false;
        focusSection = -1;
        panel.invalidate();
        return true;
    }

    boolean activateFocus() {
        if (!focused()) return false;
        boolean wasDetail = projectDetail();
        int opener = wasDetail ? projectOpener() : 0;
        tap(focusX() + focusWidth() / 2f, focusTop() + focusHeight() / 2f);
        if (!canFocus()) {
            focusSection = -1;
            return true;
        }
        if (section() == SCENES && projectDetail() != wasDetail) {
            focusSection = focusContext();
            focusRow = wasDetail ? 2 : 0;
            focusColumn = wasDetail ? opener : 0;
        }
        focusRow = Math.min(focusRow, focusRows() - 1);
        focusColumn = Math.min(focusColumn, focusColumns(focusRow) - 1);
        return true;
    }

    private void drawLanes(Canvas c) {
        Pattern shown = owner.song.shownPattern();
        TrkrBanks.Slot bank = owner.banks.slots[owner.banks.selected];
        int plane = owner.activeSheet();
        long playingVisits = owner.readout[Pattern.displayVisits(plane)];
        boolean playing = owner.audio.playing && bank.running;
        for (int lane = 0; lane < Pattern.GROUPS; ++lane) {
            int left = left(lane, 4), width = width(lane, 4), color = COLORS[lane];
            boolean selected = lane == owner.group;
            panel.fill(c, left, TRACE, width, TRACE_H, PANEL);
            panel.fill(c, left, TRACE, width, selected ? 2 : 1, selected ? color : LINE);
            panel.text(c, Pattern.PADS[lane], left + 7, TRACE + 19, 14, color);
            int size = shown.activeVisits(plane, lane, visits[lane]);
            count[lane] = size;
            if (size == 0) {
                panel.fittedText(c, "EMPTY", left + 7, TRACE + 46, 13, width - 14, DIM);
            } else {
                int selectedVisit = (int) (playingVisits >>> (8 * lane)) & 255;
                drawTrace(c, shown, bank, lane, plane, size, selectedVisit, left + 7, width - 14, color);
            }
            boolean enabled = (bank.lanes & 1 << lane) != 0;
            int ticks = size == 0 ? 0 : shown.loopTicks(plane, lane);
            int tenths = Math.round(600f * ticks / (Pattern.PPQN * shown.tempo()));
            if (durationKey[lane] != tenths || duration[lane].isEmpty()) {
                durationKey[lane] = tenths;
                duration[lane] = tenths == 0 ? "<0.1S" : tenths / 10 + "." + tenths % 10 + "S";
            }
            String label = size == 0 ? (enabled ? "Ⅱ" : "▶") : (enabled ? "Ⅱ  " : "▶  ") + duration[lane];
            button(c, label, lane, 4, LANE_PLAY, TABS, enabled && playing && size > 0,
                enabled && size > 0 ? color : DIM);
        }
    }

    private void drawTrace(Canvas c, Pattern p, TrkrBanks.Slot bank, int lane, int plane, int size, int selected,
            int left, int width, int color) {
        trace.rewind();
        int cursor = -1;
        for (int visit = 0; visit < size; ++visit) {
            int index = visits[lane][visit];
            int cell = p.clipCell(p.pathCell(plane, lane, index));
            int mode = p.group(lane, 4);
            float level = plane == Pattern.MICROTIME
                ? .5f + .5f * p.cellMicrotime(lane, cell) / Pattern.MAX_MICROTIME_MS
                : plane == 0 && !owner.midiCcBank() && mode == 2 ? (p.gate(cell) ? 1 : 0)
                : plane == 0 && !owner.midiCcBank() && p.slices(lane) ? p.slice(lane, cell) / (float) Math.max(1, owner.sliceCount(lane) - 1)
                : p.value(plane, cell) / (float) (plane == 2 ? 100 : plane == 3 ? Pattern.FX.length - 1 : 127);
            float x = left + width * visit / (float) Math.max(1, size - 1);
            float y = TRACE + 49 - 24 * Math.min(1, Math.max(0, level));
            if (visit == 0) trace.moveTo(x, y);
            else trace.lineTo(x, y);
            if (visit == selected) cursor = Math.round(x);
            if (size == 1) trace.lineTo(left + width, y);
        }
        panel.paint.setColor(color);
        panel.paint.setStrokeWidth(1.05f);
        panel.paint.setStyle(Paint.Style.STROKE);
        c.drawPath(trace, panel.paint);
        panel.paint.setStyle(Paint.Style.FILL);
        panel.fill(c, left, TRACE + 53, width, 1, LINE);
        if (cursor >= 0 && owner.audio.playing && bank.running && (bank.lanes & 1 << lane) != 0)
            panel.fill(c, cursor, TRACE + 25, 1, 29, TEXT);
    }

    private void drawLaneDetails(Canvas c) {
        Pattern p = owner.pattern;
        int lane = owner.group, plane = owner.activeSheet(), size = count[lane];
        panel.fill(c, LEFT, 250, RIGHT - LEFT, 53, PANEL);
        panel.text(c, owner.planeName(plane, lane) + "  /  " + size + " VISITS", LEFT + 9, 270, 14, COLORS[lane]);
        panel.fill(c, LEFT + 9, 292, RIGHT - LEFT - 18, 1, LINE);
        if (size > 0) {
            int visit = (int) (owner.readout[Pattern.displayVisits(plane)] >>> (lane * 8)) & 255;
            if (visit < size) {
                float x = LEFT + 9 + (RIGHT - LEFT - 18) * visit / (float) Math.max(1, size - 1);
                panel.fill(c, x, 275, 2, 18, HIT);
            }
        }
        button(c, p.bounce(plane) ? "BOUNCE" : "CROSS", 0, 3, SECOND, TABS, false, TEXT);
        if (!owner.midiCcBank()) {
            button(c, "COLLISION", 1, 3, SECOND, TABS, false, TEXT);
            button(c, "AUDITION", 2, 3, SECOND, TABS, false, TEXT);
        }
        button(c, owner.banks.slots[owner.banks.selected].running ? "PAUSE BANK" : "RESUME BANK",
            0, 3, BANK_TRANSPORT, TABS, false, TEXT);
        button(c, "REWIND BANK", 1, 3, BANK_TRANSPORT, TABS, false, TEXT);
        button(c, "CLIPBOARD", 2, 3, BANK_TRANSPORT, TABS, false, TEXT);
    }

    private void drawTable(Canvas c) {
        Pattern p = owner.pattern;
        int lane = owner.group, plane = owner.plane, cell = owner.cell;
        if (owner.microtimeGrid) {
            int limit = Pattern.MAX_MICROTIME_MS;
            panel.inlineField(c, "OFFSET", LEFT, TABLE_CELL, width(0, 3), TABS,
                -limit, limit, p.editableCellMicrotime(lane, cell), n -> Pattern.microtimeLabel(n) + " ms");
            button(c, "RESET CELL", 2, 3, TABLE_CELL, TABS, false, TEXT);
            button(c, "CLEAR PATH", 0, 3, TABLE_ACTIONS, TABS, false, p.length(Pattern.MICROTIME, lane) > 0 ? TEXT : DIM);
        } else {
            String cellValue = plane == 0 && owner.midiCcBank() ? Integer.toString(p.value(0, cell)) : p.valueLabel(plane, cell, lane);
            if (hasInlineCell()) panel.inlineField(c, "CELL VALUE", LEFT, TABLE_CELL, width(0, 3), TABS,
                0, cellMaximum(plane), p.value(plane, cell), n -> owner.midiCcBank() ? Integer.toString(n) : p.valueLabel(plane, cell, lane, n));
            else button(c, "CELL  " + (cell % Pattern.COLS + 1) + "," + (cell / Pattern.COLS + 1) + "  " + cellValue,
                0, 3, TABLE_CELL, TABS, false, TEXT);
            button(c, plane == 0 ? p.gate(cell) && !p.blank(lane, cell) ? "HIT" : "REST" : p.locked(plane, cell) ? "VALUE LOCKED" : "LOCK VALUE",
                2, 3, TABLE_CELL, TABS, p.locked(plane, cell), TEXT);
            if (plane == 3) actions(c, new String[]{"CELL FX", "BURST", "GLITCH"}, TABLE_ACTIONS);
            else if (plane == 0 && !owner.midiCcBank()) {
                if (p.slices(lane)) button(c, "SET SLICE", 0, 3, TABLE_ACTIONS, TABS, false, TEXT);
                else if (p.group(lane, 4) == 0) button(c, "SCALE  " + Pattern.NOTES[p.root] + " " + Pattern.SCALES[p.scale],
                    0, 2, TABLE_ACTIONS, TABS, false, TEXT);
            }
            if (plane == 0) button(c, p.locked(0, cell) ? "PROTECTED" : "PROTECT CELL", 2, 3,
                TABLE_ACTIONS, TABS, p.locked(0, cell), TEXT);
        }
        button(c, "SIZE " + p.gridSize() + " × " + p.gridSize(), 1, 3, TABLE_CELL, TABS, false, TEXT);
        button(c, "REGION", 0, 2, TABLE_REGION, TABS, false, TEXT);
        button(c, "RESTORE SAVED", 1, 2, TABLE_REGION, TABS, false, owner.canRestoreSavedTables() ? TEXT : DIM);
    }

    private void drawFill(Canvas c) {
        PathFill fill = owner.pathFill;
        Pattern p = owner.pattern;
        boolean timing = owner.microtimeGrid;
        int style = timing ? fill.timingStyle : fill.style;
        int variation = timing ? fill.timingVariation : fill.variation;
        String[] styles = timing ? PathFill.MICROTIME : fill.styles(p, owner.plane, owner.group, owner.midiCcBank());
        tabs(c, new String[]{styles[0], styles[1], styles[2], "OFF"}, 246, style == PathFill.OFF ? 3 : style);
        int count = PathFill.cells(p, timing ? PathFill.timingSheet(p, owner.group) : owner.plane, owner.group).length;
        String target = timing ? "MICROTIME " + Pattern.PADS[owner.group] : owner.planeName(owner.plane, owner.group);
        panel.text(c, target + "  /  " + count + " CELLS", LEFT, 330, 14, DIM);
        panel.inlineField(c, timing ? "AMOUNT" : fill.amountLabel(styles), LEFT, 342, width(0, 3), 43, 0,
            timing ? Pattern.MAX_MICROTIME_MS : 100, timing ? fill.timingAmount : fill.amount,
            timing ? n -> n + " ms" : n -> n + "%");
        if (!timing && styles != PathFill.RHYTHM && styles != PathFill.FX)
            panel.inlineField(c, "EUCLID BLANKS", left(1, 2), 398, width(1, 2), 43, 0,
                count == 0 ? p.gridSize() * p.gridSize() : count, count == 0 ? fill.blanks : Math.min(fill.blanks, count), Integer::toString);
        int ink = count == 0 || style == PathFill.OFF ? DIM : TEXT;
        button(c, "APPLY", 1, 3, 342, 43, false, ink);
        button(c, "VARIATION " + (variation + 1), 2, 3, 342, 43, false, ink);
        if (!timing && owner.plane == 0 && !owner.midiCcBank() && p.group(owner.group, 4) == 0)
            button(c, "SCALE  " + Pattern.NOTES[p.root] + " " + Pattern.SCALES[p.scale], 0, 2, 398, 43, false, TEXT);
    }

    private void drawScenes(Canvas c) {
        if (projectDetail()) {
            drawProjectDetail(c);
            return;
        }
        File[] files = owner.sceneFiles;
        scenePage = Math.min(scenePage, lastScenePage());
        for (int cell = 0; cell < SCENES_PER_PAGE; ++cell) {
            int index = scenePage * SCENES_PER_PAGE + cell;
            int x = sceneLeft(cell % 3), y = cell < 3 ? SCENE_ONE : SCENE_TWO;
            boolean exists = index < files.length;
            boolean selected = exists && files[index].equals(owner.openScene);
            String label = exists ? (index < 9 ? "0" : "") + (index + 1) + " / " + caps(owner.banks.sceneName(files[index]))
                : cell == 0 && files.length == 0 ? "NO SAVED SCENES" : "—";
            panel.fill(c, x, y, sceneLeft(cell % 3 + 1) - x - GAP, TABS,
                selected ? 0xff394e5d : exists ? 0xff273646 : PANEL);
            panel.fittedText(c, label, x + 10, y + 30, 15, sceneLeft(cell % 3 + 1) - x - 24,
                selected ? HIT : exists ? TEXT : DIM);
        }
        block(c, "‹", SCENE_NEXT_X, SCENE_ONE, RIGHT - SCENE_NEXT_X, TABS, false, scenePage > 0 ? TEXT : DIM);
        block(c, "›", SCENE_NEXT_X, SCENE_TWO, RIGHT - SCENE_NEXT_X, TABS, false, scenePage < lastScenePage() ? TEXT : DIM);
        panel.centered(c, (scenePage + 1) + "/" + (lastScenePage() + 1), SCENE_NEXT_X, 315,
            RIGHT - SCENE_NEXT_X, 11, DIM);
        for (int action = 0; action < SCENE_TOOLS.length; ++action)
            button(c, action == 5 && owner.chainsPanel ? "BACK" : SCENE_TOOLS[action], action, SCENE_TOOLS.length, SCENE_ACTIONS, TABS,
                false, action == 1 && !owner.canUpdateScene() ? DIM : TEXT);
    }

    private void drawProjectDetail(Canvas c) {
        SongDesk desk = owner.song;
        panel.text(c, SCENE_TOOLS[projectOpener()], LEFT, 265, 18, TEXT);
        String selection = owner.loadStatus;
        if (selection.isEmpty())
            selection = desk.view() == SongDesk.KITS ? desk.selectedKitLabel() : desk.selectedLabel();
        panel.fittedText(c, caps(selection), LEFT + 116, 265, 14, RIGHT - LEFT - 116, HIT);
        button(c, "BACK", projectOpener(), SCENE_TOOLS.length, SCENE_ACTIONS, TABS, false, TEXT);
        String[] labels = projectActions();
        int columns = labels.length / 2;
        for (int i = 0; i < labels.length; ++i)
            button(c, labels[i], i % columns, columns, i < columns ? PROJECT_ONE : PROJECT_TWO, TABS, false, TEXT);
    }

    private void tapProjectDetail(float x, float y) {
        if (row(y, SCENE_ACTIONS) && at(x, SCENE_TOOLS.length) == projectOpener()) {
            select(SCENES);
            return;
        }
        boolean firstRow = row(y, PROJECT_ONE);
        if (!firstRow && !row(y, PROJECT_TWO)) return;
        int columns = projectActions().length / 2;
        int col = at(x, columns);
        if (col < 0) return;
        SongDesk desk = owner.song;
        int action = col + (firstRow ? 0 : columns);
        if (desk.view() == SongDesk.KITS) {
            switch (action) {
                case 0: desk.chooseFactoryKit(false); break;
                case 1: desk.chooseSavedKit(false); break;
                case 2: desk.auditionKit(); break;
                case 3: desk.saveNamedKit(); break;
                case 4: desk.chooseSavedKit(true); break;
                case 5: desk.deleteUnusedKit(); break;
            }
        } else {
            switch (action) {
                case 0: desk.loadPattern(); break;
                case 1: desk.savePattern(); break;
                case 2: desk.update(); break;
                case 3: desk.patternTools(); break;
            }
        }
    }

    private int lastScenePage() { return Math.max(0, owner.sceneFiles.length - 1) / SCENES_PER_PAGE; }

    private static int sceneLeft(int column) { return LEFT + column * (SCENE_NEXT_X - LEFT) / 3; }

    private void drawSetup(Canvas c) {
        if (recordDesk) {
            panel.text(c, "RECORD", LEFT, SETUP_ACTIONS + 30, 18, TEXT);
            button(c, "BACK", 3, 4, SETUP_ACTIONS, TABS, false, TEXT);
            button(c, owner.recording.recording() ? "STOP TAKE" : owner.recording.label(), 0, 2, RECORD_ACTIONS, TABS, false, TEXT);
            button(c, owner.song.resampling() ? "STOP RESAMPLE" : owner.song.resampleLabel(), 1, 2, RECORD_ACTIONS, TABS, false, TEXT);
            panel.text(c, "Stereo WAV or video", LEFT + 8, 389, 13, DIM);
            panel.text(c, "WAV in the Resamples folder", left(1, 2) + 8, 389, 13, DIM);
        } else {
            actions(c, new String[]{"MIDI I/O", "MIDI LEARN", owner.outputPanel ? "BACK" : "OUTPUT", "RECORD"}, SETUP_ACTIONS);
            button(c, owner.setupFiles ? "BACK" : "FILES", 0, 4, RECORD_ACTIONS, TABS, false, TEXT);
            if (owner.setupFiles) {
                panel.fittedText(c, caps(owner.loadStatus), left(1, 4), RECORD_ACTIONS + 30, 14, RIGHT - left(1, 4), DIM);
                for (int i = 0; i < FILE_ACTIONS.length; ++i)
                    button(c, FILE_ACTIONS[i], i % 4, 4, i < 4 ? FILE_ONE : FILE_TWO, TABS, false, TEXT);
            } else if (owner.usbMidi.offered()) {
                button(c, owner.usbMidi.caption(), 1, 4, RECORD_ACTIONS, TABS, false, owner.usbMidi.waiting() ? DIM : TEXT);
            }
        }
    }

    private void toggleOutput() {
        if (owner.outputPanel) owner.closeOutput();
        else owner.chooseOutput();
    }

    private String tempoTab() {
        return owner.upperTimingPanel() ? "BACK" : "BPM " + owner.pattern.tempo();
    }

    private void toggleTempo() {
        if (owner.upperTimingPanel()) owner.closeTimingEditor();
        else clock(false);
    }

    private void drawMode(Canvas c) {
        if (owner.midiCcBank()) {
            drawMidi(c);
            return;
        }
        int mode = modeTab();
        tabs(c, new String[]{"SOUND", "MIX", "SENDS", "FX", tempoTab()}, 251,
            owner.upperTimingPanel() ? 4 : mode);
        if (owner.upperTimingPanel()) return;
        if (mode == SOUND) {
            boolean sample = owner.bankMode() == TrkrBanks.Mode.SAMPLE;
            String edit = owner.upperSoundPanel() && owner.soundBrowser == null ? "BACK" : "EDIT " + Pattern.PADS[owner.group];
            String browse = owner.soundBrowser == null ? "BROWSE SOUNDS" : "BACK";
            actions(c, sample ? new String[]{edit, "LOAD WAV", browse} : new String[]{edit, browse},
                THIRD, owner.soundBrowser != null ? sample ? 2 : 1 : owner.upperSoundPanel() ? 0 : -1);
        } else if (mode == FX) {
            actions(c, panel.consoleEffects(), SECOND, owner.mixerFocus.effect);
            button(c, owner.outputPanel ? "BACK" : "OUTPUT", 0, 5, THIRD, TABS, false, TEXT);
        }
    }

    void drawMidiBack(Canvas c) {
        if (returnSection == MODE) button(c, "BACK", 3, 4, MIDI_ACTIONS, TABS, false, TEXT);
        else button(c, "BACK", 0, 4, SETUP_ACTIONS, TABS, false, TEXT);
    }

    boolean tapMidiBack(float x, float y) {
        boolean hit = returnSection == MODE ? row(y, MIDI_ACTIONS) && at(x, 4) == 3
            : row(y, SETUP_ACTIONS) && at(x, 4) == 0;
        return hit && back();
    }

    void drawRegionBack(Canvas c) { button(c, "BACK", 0, 2, TABLE_REGION, TABS, false, TEXT); }
    boolean regionButtonAt(float x, float y) { return row(y, TABLE_REGION) && at(x, 2) == 0; }

    private void drawMidi(Canvas c) {
        TrkrBanks.Slot slot = owner.banks.slots[owner.banks.selected];
        panel.text(c, "CHANNEL " + (slot.index * 2 + 1), LEFT, 269, 15, TEXT);
        actions(c, new String[]{slot.highResolution ? "14-BIT CC" : "7-BIT CC", slot.glide ? "GLIDE" : "STEP",
            "CC ASSIGNMENTS", "MIDI MONITOR"}, MIDI_ACTIONS, ccAssignments ? 2 : -1);
        button(c, tempoTab(), 3, 4, THIRD + 25, TABS, owner.upperTimingPanel(), TEXT);
        if (ccAssignments) {
            for (int lane = 0; lane < Pattern.GROUPS; ++lane)
                button(c, Pattern.PADS[lane] + "  " + (slot.controllers[lane] < 0 ? "OFF" : "CC " + slot.controllers[lane]),
                    lane, 4, 350, TABS, false, COLORS[lane]);
        } else {
            button(c, "CC OUTPUT", 0, 4, 350, TABS, false, TEXT);
            panel.fittedText(c, caps(owner.audio.midi.name), left(1, 4) + 7, 379, 15, 411, DIM);
        }
    }

    private void drawBanks(Canvas c) {
        for (int bank = 0; bank < TrkrBanks.COUNT; ++bank) {
            TrkrBanks.Slot slot = owner.banks.slots[bank];
            String mode = !slot.configured ? "EMPTY" : slot.mode == TrkrBanks.Mode.MIDI_CC
                ? "CH " + (bank * 2 + 1) : slot.mode.label;
            tab(c, TrkrBanks.letter(bank) + "  " + mode, bank % 4, 4,
                bank < 4 ? 244 : 293, bank == owner.banks.selected, HIT);
        }
        for (int i = 0; i < BANK_MODES.length; ++i)
            tab(c, BANK_MODES[i].label, i, 5, 347, BANK_MODES[i].ordinal() == owner.bankPickerMode, HIT);
        button(c, owner.bankMixer ? "BACK" : "MIX ALL", 4, 5, 347, TABS, false, TEXT);
    }

    private void drawFooter(Canvas c) {
        String state = owner.banks.slots[owner.banks.selected].mode.label + "  /  " + owner.pattern.tempo() + " BPM"
            + "  /  " + (owner.microtimeGrid ? "MICROTIME  " + Pattern.PADS[owner.group] : owner.planeName(owner.plane, owner.group));
        panel.fittedText(c, caps(state), LEFT, 471, 13, left(1, 2) - LEFT - GAP, DIM);
        String hint = owner.loadStatus;
        if (hint.isEmpty() && owner.midiCcBank()) {
            int midi = owner.audio.midi.lastCc;
            if (midi >= 0) hint = "CH " + (1 + ((midi >>> 14) & 15)) + "  CC " + ((midi >>> 7) & 127)
                + "  " + (midi & 127);
        }
        if (hint.isEmpty()) {
            if (section() == FILL) hint = owner.microtimeGrid
                ? "Draw a path or apply a fill"
                : owner.pathFill.style == PathFill.OFF ? "Fill off" : "Draw a path on Grid";
            else if (section() == LANES) hint = owner.pathFill.style == PathFill.OFF ? "Tap a lane to edit"
                : "FILL " + owner.pathFill.styles(owner.pattern, owner.plane, owner.group, owner.midiCcBank())[owner.pathFill.style];
        }
        panel.fittedText(c, hint, left(1, 2), 471, 13, width(1, 2), DIM);
        panel.footerRule(c);
        boolean playing = owner.audio.playing;
        String[] labels = {playbackLabel(playing), "REWIND ALL", "UNDO", "REDO"};
        for (int i = 0; i < labels.length; ++i) {
            int color = (i == 2 && !owner.tableHistory.canUndo() || i == 3 && !owner.tableHistory.canRedo()) ? DIM : TEXT;
            block(c, labels[i], transportEdge(i), FOOT, transportEdge(i + 1) - transportEdge(i) - GAP, TABS, false, color);
        }
    }

    private void tabs(Canvas c, String[] labels, int y, int selected) { tabs(c, labels, y, selected, labels.length); }

    private void tabs(Canvas c, String[] labels, int y, int selected, int enabled) {
        for (int i = 0; i < labels.length; ++i)
            if (i < enabled) tab(c, labels[i], i, labels.length, y, selected == i, HIT);
    }

    private void tab(Canvas c, String label, int index, int columns, int y, boolean selected, int color) {
        int x = left(index, columns), width = width(index, columns);
        if (y == PRIMARY && index == BANK && selected) panel.fill(c, x, y, width, TABS, PANEL);
        int ink = selected ? color : DIM;
        if (y == PRIMARY || y == SURFACE) panel.navigationLabel(c, label, x, y, width, TABS, ink);
        else panel.buttonLabel(c, label, x, y + 30, width, ink);
        panel.fill(c, x, y + TABS - (selected ? 2 : 1), width, selected ? 2 : 1, selected ? color : LINE);
    }

    private void actions(Canvas c, String[] labels, int y) { actions(c, labels, y, -1); }

    private void actions(Canvas c, String[] labels, int y, int selected) {
        for (int i = 0; i < labels.length; ++i) button(c, caps(labels[i]), i, labels.length, y, TABS, i == selected, TEXT);
    }

    private void button(Canvas c, String label, int index, int columns, int y, int height, boolean active, int color) {
        block(c, label, left(index, columns), y, width(index, columns), height, active, color);
    }

    private void block(Canvas c, String label, int x, int y, int width, int height, boolean active, int color) {
        panel.consoleButton(c, label, x, y, width, height, active, color);
    }

    private static int left(int index, int columns) { return LEFT + index * (RIGHT - LEFT + GAP) / columns; }
    private static int width(int index, int columns) { return left(index + 1, columns) - left(index, columns) - GAP; }

    private static int at(float x, int columns) {
        if (x < LEFT || x >= RIGHT) return -1;
        for (int i = 0; i < columns; ++i)
            if (x >= left(i, columns) && x < left(i, columns) + width(i, columns)) return i;
        return -1;
    }

    private static boolean row(float y, int top) { return y >= top && y < top + TABS; }

    boolean touch(MotionEvent event, int slopSquared) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                cancelSceneHold();
                sceneHoldConsumed = false;
                if (section() == SCENES && !projectDetail()) {
                    heldScene = sceneAt((downX - panel.x0) / panel.scale, (downY - panel.y0) / panel.scale);
                    if (heldScene != null) panel.postDelayed(openHeldScene, android.view.ViewConfiguration.getLongPressTimeout());
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                float mx = event.getX() - downX, my = event.getY() - downY;
                if (mx * mx + my * my > slopSquared) cancelSceneHold();
                return true;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_DOWN:
                cancelSceneHold();
                return true;
            case MotionEvent.ACTION_UP:
                cancelSceneHold();
                if (sceneHoldConsumed) return true;
                float dx = event.getX() - downX, dy = event.getY() - downY;
                if (dx * dx + dy * dy <= slopSquared) {
                    panel.performClick();
                    tap((event.getX() - panel.x0) / panel.scale, (event.getY() - panel.y0) / panel.scale);
                }
                return true;
            default: return true;
        }
    }

    boolean tapHeader(float x, float y) {
        if (!row(y, PRIMARY)) return false;
        int tab = at(x, 7);
        if (tab >= 0) select(tab);
        return true;
    }

    private void select(int tab) {
        focusSection = -1;
        if (owner.outputPanel) owner.closeOutput();
        if (tab == BANK) {
            owner.setBankPickerOpen(true);
            return;
        }
        if (owner.song.active() && tab != SCENES && tab != SETUP) return;
        page = -1;
        if (owner.upperTimingPanel()) owner.finishUpperTempo();
        owner.timingUpper = false;
        filling = tab == FILL;
        recordDesk = owner.setupFiles = false;
        if (tab == LANES || tab == FILL) owner.selectDeckPage(TrkrActivity.HEAD);
        else if (tab == TABLE) owner.selectDeckPage(TrkrActivity.TABLE);
        else if (tab == SCENES) {
            owner.selectDeckPage(TrkrActivity.PROJECT);
            owner.sceneLibrary = true;
            owner.refreshSceneList();
        } else if (tab == SETUP) {
            openSetup();
        } else selectSound();
        owner.invalidateControls();
    }

    private void selectSound() {
        if (owner.page != TrkrActivity.ENGINE || owner.upperSoundPanel() || owner.bankPicker) {
            owner.selectDeckPage(TrkrActivity.ENGINE);
            owner.selectSoundSection(1);
        }
    }

    private void openSetup() {
        owner.selectDeckPage(TrkrActivity.SETUP);
        owner.timingMidi = false;
        owner.timingWarps = false;
        page = -1;
    }

    private void detail(int target, int back) {
        focusSection = -1;
        owner.selectDeckPage(target);
        page = owner.page;
        returnSection = back;
        owner.invalidateControls();
    }

    boolean back() {
        if (projectDetail()) {
            select(SCENES);
            return true;
        }
        if (owner.bankPicker || owner.bankMixer || owner.clipboardOpen || owner.editingLocks()
                || owner.upperSoundPanel()) return false;
        if (owner.setupFiles && section() == SETUP) {
            setFilesDesk(false);
            return true;
        }
        if (recordDesk && section() == SETUP) {
            recordDesk = false;
            owner.invalidateControls();
            return true;
        }
        if (page < 0 || owner.page != page) return false;
        if (page == TrkrActivity.TIMING && returnSection == SETUP) openSetup();
        else if (owner.song.active() || owner.song.startingSong()) return false;
        else select(returnSection);
        return true;
    }

    private void tap(float x, float y) {
        if (tapHeader(x, y)) return;
        if (x < LEFT || x >= RIGHT) return;
        if (tapSurface(x, y)) return;
        int lane = at(x, 4);
        if (lane >= 0 && y >= TRACE && y < TRACE + TRACE_H) {
            owner.selectHead(lane);
            return;
        }
        if (lane >= 0 && row(y, LANE_PLAY)) {
            owner.toggleLane(lane);
            return;
        }
        if (tapTransport(x, y)) return;
        switch (section()) {
            case LANES: tapLanes(x, y); break;
            case TABLE: tapTable(x, y); break;
            case FILL: tapFill(x, y); break;
            case SCENES: tapScenes(x, y); break;
            case SETUP: tapSetup(x, y); break;
            case MODE: tapMode(x, y); break;
            case BANK: tapBanks(x, y); break;
        }
    }

    boolean tapSurface(float x, float y) {
        if (!row(y, SURFACE)) return false;
        int surface = at(x, SURFACES.length);
        if (surface >= 0) owner.selectSurface(surface);
        return true;
    }

    boolean touchInlineValue(MotionEvent event) {
        if (section() == FILL) {
            boolean timing = owner.microtimeGrid;
            String[] styles = owner.pathFill.styles(owner.pattern, owner.plane, owner.group, owner.midiCcBank());
            return panel.touchInlineNumber(event, (x, y) -> !timing && styles != PathFill.RHYTHM && styles != PathFill.FX
                && at(x, 2) == 1 && y >= 398 && y < 441 ? blankNumber() : x >= LEFT && x < LEFT + width(0, 3) && y >= 342 && y < 385
                ? new PanelView.InlineNumber(LEFT, 342, width(0, 3), 0, timing ? Pattern.MAX_MICROTIME_MS : 100,
                    timing ? owner.pathFill.timingAmount : owner.pathFill.amount, n -> {
                        if (timing) owner.pathFill.timingAmount = n;
                        else owner.pathFill.amount = n;
                    }) : null);
        }
        if (section() != TABLE || owner.song.active() || !owner.microtimeGrid && !hasInlineCell()) return false;
        Pattern p = owner.pattern;
        int plane = owner.plane, lane = owner.group, cell = owner.cell;
        boolean timing = owner.microtimeGrid;
        int limit = Pattern.MAX_MICROTIME_MS;
        return panel.touchInlineNumber(event, (x, y) -> at(x, 3) == 0 && row(y, TABLE_CELL)
            ? new PanelView.InlineNumber(LEFT, TABLE_CELL, width(0, 3), timing ? -limit : 0,
                timing ? limit : cellMaximum(plane), timing ? p.editableCellMicrotime(lane, cell) : p.value(plane, cell), n -> {
                if (owner.pattern != p || owner.group != lane || owner.plane != plane || owner.cell != cell
                        || owner.microtimeGrid != timing || section() != TABLE) return;
                if (timing) owner.writeCellMicrotime(cell, n);
                else {
                    if (plane == 0) p.setBlank(lane, cell, false);
                    p.set(plane, cell, n);
                    owner.edited();
                }
            }) : null);
    }

    private boolean hasInlineCell() {
        int plane = owner.plane, lane = owner.group;
        return plane == 1 || plane == 2 || plane == 0
            && (owner.midiCcBank() || !owner.pattern.slices(lane) && owner.pattern.group(lane, 4) != 2);
    }

    private static int cellMaximum(int plane) { return plane == 2 ? 100 : 127; }

    private void tapLanes(float x, float y) {
        if (row(y, BANK_TRANSPORT)) {
            int col = at(x, 3);
            if (col == 0) owner.toggleBankRun();
            else if (col == 1) owner.rewindCurrentBank();
            else if (col == 2) owner.openConsoleClipboard();
            return;
        }
        if (!row(y, SECOND)) return;
        switch (at(x, 3)) {
            case 0: owner.pattern.toggleBounce(owner.activeSheet()); owner.edited(); break;
            case 1: if (!owner.midiCcBank()) owner.openCollisionEditor(owner.group); break;
            case 2: if (!owner.midiCcBank()) owner.auditionSound(); break;
        }
    }

    private void tapTable(float x, float y) {
        if (row(y, TABLE_REGION)) {
            int col = at(x, 2);
            if (col == 0) owner.openTableRegion();
            else if (col == 1) owner.restoreSavedTables();
        } else if (owner.microtimeGrid) {
            if (row(y, TABLE_ACTIONS) && at(x, 3) == 0 && owner.pattern.length(Pattern.MICROTIME, owner.group) > 0) {
                owner.pattern.clearTimingPath(owner.group);
                owner.edited();
                return;
            }
            if (!row(y, TABLE_CELL)) return;
            int col = at(x, 3);
            if (col == 1) owner.toggleGridSize();
            else if (col == 2) owner.writeCellMicrotime(owner.cell, 0);
        } else if (row(y, TABLE_CELL)) {
            switch (at(x, 3)) {
                case 0:
                    if (owner.plane == 0 && !owner.midiCcBank() && owner.pattern.group(owner.group, 4) == 2) owner.toggleHit();
                    else owner.editCellValue(owner.plane, owner.cell, owner.group);
                    break;
                case 1: owner.toggleGridSize(); break;
                case 2:
                    if (owner.plane == 0) owner.toggleHit();
                    else { owner.pattern.toggleLock(owner.plane, owner.cell); owner.edited(); }
                    break;
            }
        } else if (row(y, TABLE_ACTIONS)) {
            if (owner.plane == 3) panel.openConsoleCellEffect(at(x, 3));
            else if (owner.plane == 0 && at(x, 3) == 2) {
                owner.pattern.toggleLock(0, owner.cell);
                owner.edited();
            } else if (owner.plane == 0 && !owner.midiCcBank() && x < left(1, 2)) {
                if (owner.pattern.slices(owner.group)) owner.editCellValue(0, owner.cell, owner.group);
                else if (owner.pattern.group(owner.group, 4) == 0) panel.openPitchScale();
            }
        }
    }

    private PanelView.InlineNumber blankNumber() {
        int count = PathFill.cells(owner.pattern, owner.plane, owner.group).length;
        if (count == 0) count = owner.pattern.gridSize() * owner.pattern.gridSize();
        return new PanelView.InlineNumber(left(1, 2), 398, width(1, 2), 0, count,
            Math.min(owner.pathFill.blanks, count), n -> owner.pathFill.blanks = n);
    }

    private void tapFill(float x, float y) {
        PathFill fill = owner.pathFill;
        boolean timing = owner.microtimeGrid;
        if (row(y, 246)) {
            int col = at(x, 4);
            if (col >= 0) {
                int style = col < 3 ? col : PathFill.OFF;
                if (timing) fill.timingStyle = style;
                else fill.style = style;
            }
        } else if (y >= 342 && y < 385) {
            int col = at(x, 3);
            if (col > 0 && timing && fill.timingStyle != PathFill.OFF
                    && owner.pattern.length(PathFill.timingSheet(owner.pattern, owner.group), owner.group) > 0) {
                if (col == 2) ++fill.timingVariation;
                if (fill.applyMicrotime(owner.pattern, owner.group)) owner.edited();
            } else if (col > 0 && !timing && fill.style != PathFill.OFF) {
                if (col == 2) ++fill.variation;
                if (owner.fillPath(owner.plane, owner.group)) owner.edited();
            }
        } else if (!timing && y >= 398 && y < 441 && at(x, 2) == 0 && owner.plane == 0
                && !owner.midiCcBank() && owner.pattern.group(owner.group, 4) == 0) panel.openPitchScale();
        panel.invalidate();
    }

    private File sceneAt(float x, float y) {
        if (!row(y, SCENE_ONE) && !row(y, SCENE_TWO)) return null;
        for (int col = 0; col < 3; ++col) {
            if (x < sceneLeft(col) || x >= sceneLeft(col + 1) - GAP) continue;
            int index = scenePage * SCENES_PER_PAGE + (row(y, SCENE_TWO) ? 3 : 0) + col;
            if (index < owner.sceneFiles.length) return owner.sceneFiles[index];
        }
        return null;
    }

    private void tapScenes(float x, float y) {
        if (projectDetail()) {
            tapProjectDetail(x, y);
            return;
        }
        if (x >= SCENE_NEXT_X && (row(y, SCENE_ONE) || row(y, SCENE_TWO))) {
            scenePage = Math.min(lastScenePage(), Math.max(0, scenePage + (row(y, SCENE_TWO) ? 1 : -1)));
            panel.invalidate();
        } else if (x < SCENE_NEXT_X && (row(y, SCENE_ONE) || row(y, SCENE_TWO))) {
            File scene = sceneAt(x, y);
            if (scene != null) owner.selectScene(scene);
        } else if (row(y, SCENE_ACTIONS)) {
            int action = at(x, SCENE_TOOLS.length);
            if (action == 0) owner.saveBankScene();
            else if (action == 1) owner.updateBankScene();
            else if (action == 2) owner.chooseBankScene();
            else if (action == 5) {
                if (owner.chainsPanel) owner.closeChains(); else owner.openChains();
            }
            else if (action > 2) {
                detail(TrkrActivity.PROJECT, SCENES);
                owner.sceneLibrary = false;
                owner.song.selectView(action - 3);
                owner.invalidateControls();
            }
        }
    }

    private void setFilesDesk(boolean open) {
        owner.setupFiles = open;
        focusRow = 1;
        focusColumn = 0;
        panel.invalidate();
    }

    private void fileAction(int action) {
        SongDesk desk = owner.song;
        switch (action) {
            case 0: desk.loadProjectFile(); break;
            case 1: desk.saveProjectFile(); break;
            case 2: desk.importPatterns(); break;
            case 3: desk.exportPatterns(); break;
            case 4: desk.openWorkbook(false); break;
            case 5: desk.openWorkbook(true); break;
            case 6: desk.webShareMenu(); break;
            case 7: desk.openTrkrFolder(); break;
        }
    }

    private void tapSetup(float x, float y) {
        if (recordDesk) {
            if (row(y, SETUP_ACTIONS) && at(x, 4) == 3) {
                recordDesk = false;
                focusRow = 0;
                focusColumn = 3;
            }
            else if (row(y, RECORD_ACTIONS)) {
                int column = at(x, 2);
                if (column == 0) owner.recording.open();
                else if (column == 1) owner.song.toggleResample();
            }
            panel.invalidate();
            return;
        }
        if (row(y, RECORD_ACTIONS)) {
            int col = at(x, 4);
            if (col == 0) setFilesDesk(!owner.setupFiles);
            else if (col == 1 && !owner.setupFiles) owner.usbMidi.enable();
            return;
        }
        if (owner.setupFiles && (row(y, FILE_ONE) || row(y, FILE_TWO))) {
            int col = at(x, 4);
            if (col >= 0) fileAction(col + (row(y, FILE_TWO) ? 4 : 0));
            return;
        }
        if (!row(y, SETUP_ACTIONS) || at(x, 4) < 0) return;
        owner.setupFiles = false;
        switch (at(x, 4)) {
            case 0: detail(TrkrActivity.TIMING, SETUP); owner.timingMidi = true; owner.timingWarps = false; owner.invalidateControls(); break;
            case 1: owner.midiMap.open(); break;
            case 2: toggleOutput(); break;
            case 3: recordDesk = true; owner.invalidateControls(); break;
        }
    }

    void openTiming() { clock(false); }

    private void clock(boolean warps) {
        int section = section();
        if (owner.surface != TrkrActivity.GRID) owner.selectSurface(TrkrActivity.GRID);
        owner.timingPlane = owner.activeSheet();
        if (owner.upperTimingPanel()) owner.finishUpperTempo();
        detail(TrkrActivity.TIMING, section == BANK ? LANES : section);
        owner.timingWarps = warps;
        owner.timingMidi = false;
        owner.timingUpper = !warps && !owner.song.active();
        owner.invalidateControls();
    }

    private int modeTab() {
        if (owner.page != TrkrActivity.MIXER) return SOUND;
        return owner.mixerFocus.view + 1;
    }

    private void tapMode(float x, float y) {
        if (owner.midiCcBank()) { tapMidi(x, y); return; }
        if (row(y, 251)) {
            switch (at(x, 5)) {
                case 0: selectSound(); break;
                case 1: panel.openConsoleMixer(0); break;
                case 2: panel.openConsoleMixer(1); break;
                case 3: panel.openConsoleMixer(2); break;
                case 4: toggleTempo(); break;
            }
        } else if (row(y, SECOND)) {
            if (modeTab() == FX) {
                int effect = at(x, panel.consoleEffects().length);
                if (effect >= 0) panel.selectConsoleEffect(effect);
            }
        } else if (row(y, THIRD)) {
            if (owner.upperTimingPanel()) return;
            boolean sample = owner.bankMode() == TrkrBanks.Mode.SAMPLE;
            int action = at(x, sample ? 3 : 2);
            if (modeTab() == SOUND) {
                if (action == 0) {
                    if (owner.upperSoundPanel() && owner.soundBrowser == null) owner.closeSoundEditor();
                    else {
                        owner.openGridEditor();
                        owner.selectSoundSection(2);
                    }
                } else if (action == 1 && sample) owner.loadSample();
                else if (action >= 1) {
                    if (owner.soundBrowser != null) owner.closeSoundBrowser(); else owner.openSoundBrowser();
                }
            } else if (modeTab() == FX && at(x, 5) == 0) toggleOutput();
        }
    }

    private void tapMidi(float x, float y) {
        int col = at(x, 4);
        if (row(y, MIDI_ACTIONS)) {
            if (col == 0) owner.toggleCcFormat();
            else if (col == 1) owner.toggleCcGlide();
            else if (col == 2) {
                ccAssignments = !ccAssignments;
                panel.invalidate();
            } else if (col == 3) {
                detail(TrkrActivity.TIMING, MODE);
                owner.timingWarps = false;
                owner.timingMidi = true;
            }
        } else if (row(y, THIRD + 25) && col == 3) toggleTempo();
        else if (row(y, 350) && col >= 0) {
            if (ccAssignments) owner.chooseCcNumber(col);
            else if (col == 0) owner.chooseMidiPort();
        }
    }

    private void tapBanks(float x, float y) {
        int col = at(x, 4);
        if (col >= 0 && row(y, 244)) owner.selectBank(col);
        else if (col >= 0 && row(y, 293)) owner.selectBank(4 + col);
        else if (row(y, 347)) {
            int mode = at(x, 5);
            if (mode == 4) owner.toggleBankMixer();
            else if (mode >= 0 && !owner.song.active()) {
                owner.setBankMode(BANK_MODES[mode].ordinal());
                select(MODE);
            }
        }
    }

    boolean tapTransport(float x, float y) {
        if (!row(y, FOOT)) return false;
        for (int i = 0; i < 4; ++i) {
            if (x >= transportEdge(i) && x < transportEdge(i + 1) - GAP) { tapFooter(i); break; }
        }
        return true;
    }

    void openSamplePlayback() {
        selectSound();
        detail(TrkrActivity.ENGINE, MODE);
    }

    private void tapFooter(int action) {
        switch (action) {
            case 0: if (owner.song.active()) owner.song.togglePlay(); else owner.togglePlay(); break;
            case 1: if (!owner.song.active()) owner.audio.rewindBanks(); break;
            case 2: owner.changeTableHistory(false); break;
            case 3: owner.changeTableHistory(true); break;
        }
    }
}
