package com.s3g.trkr;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.KeyEvent;
import android.view.ViewConfiguration;
import java.util.Arrays;

final class TrkrView extends PanelView {
    private static final String[] SCENE_VIEWS = {"Scenes", "Patterns", "Kits", "Chains"};
    private static final String[] SOUND_SECTIONS = {"Browse", "Source", "Edit", "Back"};
    private static final int SOUND_NAV_BOTTOM = 94;
    private static final int TAB_BOTTOM = 64;
    private static final int COMPACT_BACK_WIDTH = 138, COMPACT_BACK_HEIGHT = CONSOLE_ROW_HEIGHT;
    private static final int COMPACT_BACK_X = DECK_RIGHT - COMPACT_BACK_WIDTH;
    private static final int MIX_STRIP_END = 522, MIX_BANK_RAIL_TOP = 176, MIX_BANK_RAIL_BOTTOM = 475;
    private static final int BANK_FADER_TOP = 177, BANK_FADER_BOTTOM = 425;
    private static final float BANK_MUTE_Y = 465.5f;
    private static final int FX_BUTTONS_Y = 126, FX_BUTTONS_HEIGHT = 42;
    private static final int UPPER_LEFT = 24, UPPER_RIGHT = 936, UPPER_CONTROL_Y = 495, UPPER_CONTROL_H = 38;
    private static final int UPPER_GRID_X = 56, UPPER_GRID_Y = 77, UPPER_GRID_W = 880, UPPER_GRID_H = 378;
    private static final int DRAW_X = 386, PERFORM_X = 488, TOOL_WIDTH = 94;
    private final GridPerformance performance;
    private static final int UPPER_STATUS_BASELINE = UPPER_CONTROL_Y + 24;
    private static final int UPPER_CONTROL_GAP = 12;
    private static final int UPPER_BEAT_W = 94, UPPER_BEAT_X = UPPER_RIGHT - UPPER_BEAT_W;
    private static final int UPPER_BPM_W = 87, UPPER_BPM_X = UPPER_BEAT_X - UPPER_CONTROL_GAP - UPPER_BPM_W;
    private static final int UPPER_LOCK_W = 105, UPPER_LOCK_X = UPPER_BPM_X - UPPER_CONTROL_GAP - UPPER_LOCK_W;
    private static final int UPPER_CLEAR_CELL_W = 114, UPPER_CLEAR_CELL_X = UPPER_LOCK_X - UPPER_CONTROL_GAP - UPPER_CLEAR_CELL_W;
    private static final int UPPER_FILTER_W = 109, UPPER_FILTER_X = UPPER_CLEAR_CELL_X - UPPER_CONTROL_GAP - UPPER_FILTER_W;
    private static final int UPPER_GLIDE_W = 92, UPPER_GLIDE_X = UPPER_FILTER_X - UPPER_CONTROL_GAP - UPPER_GLIDE_W;
    private static final int UPPER_CELL_GLIDE_X = UPPER_LEFT, UPPER_CELL_GLIDE_W = UPPER_GLIDE_X - UPPER_CONTROL_GAP - UPPER_LEFT;
    private static final int PLANE_Y = 7, PLANE_BOTTOM = 54;
    private static final int DECK_HEAD_LEFT = 320, DECK_HEAD_WIDTH = 70;
    private static final int DECK_HEAD_BOTTOM = 122, ROW_HEIGHT = 56;
    private static final int FIRST_ROW = 128, SECOND_ROW = 196, THIRD_ROW = 264, FOURTH_ROW = 332;
    private static final int ENGINE_COUNT_Y = THIRD_ROW + ROW_HEIGHT + 8;
    private static final int EDIT_MODE_TOP = DECK_HEAD_BOTTOM, EDIT_MODE_BOTTOM = 180;
    private static final int EDIT_PAGE_TOP = 183, EDIT_PAGE_BOTTOM = 241, EDIT_PAGE_ARROW = 58;
    private static final int EDIT_LEFT = WIDE_LEFT, EDIT_RIGHT = WIDE_RIGHT, EDIT_GAP = WIDE_GAP;
    private static final int EDIT_FOOTER_BOTTOM = 522;
    private static final int EDIT_NAV_TOP = 136, EDIT_NAV_HEIGHT = 47, EDIT_NAV_WIDTH = 111;
    private static final int FOOT_BROWSE = 5, FOOT_SLICE = 6;
    private static final int EDIT_PLOT_TOP = 185, EDIT_PLOT_BOTTOM = 289, EDIT_TRACE_HEIGHT = 82;
    private static final String[] AMP_LABELS = {"Attack", "Attack Curve", "Decay", "Sustain", "Release", "Gate", "Tune"};
    private static final String[] FILTER_LABELS = {"Attack", "Attack Curve", "Decay", "Sustain", "Release", "Cutoff", "Resonance", "Peak Cutoff", "Env amount"};
    private static final int MIX_WIDTH = 132, MIX_STRIDE = 145;
    private static final int OUTPUT_Y = 122, OUTPUT_HEIGHT = 52, OUTPUT_WIDTH = 218;
    private static final int PAN_TOP = 218, PAN_BOTTOM = 302, LEVEL_TOP = 326, LEVEL_BOTTOM = 397;
    private static final int MIX_STRIP_TOP = 180, MIX_BUTTON_TOP = 413;
    private static final int LEVELS_TAB = 0, SENDS_TAB = 1, EFFECTS_TAB = 2, METERS_TAB = 3;
    private static final String[] MIX_VIEWS = {"LEVELS", "SENDS", "FX", "METERS"};
    private static final int[] EFFECT_PAGES = {
        MixEffects.PRIORITY, MixEffects.DRUM_BUS, MixEffects.DELAY,
        MixEffects.REVERB, MixEffects.HIGH_PASS
    };
    private static final int MIX_LEVEL = 0, MIX_PAN = 1, MIX_SEND = 2, MIX_EFFECT = 3, MIX_HIGH_PASS = 4, MIX_BANK_LEVEL = 5;
    private static final int MIX_TABS_FOCUS = 0, MIX_MASTER_FOCUS = 1, MIX_PAGES_FOCUS = 2, MIX_FIELDS_FOCUS = 3, MIX_BANK_FOCUS = 4;
    private static final int PAN_FOCUS = 0, LEVEL_FOCUS = 1, MUTE_SOLO_FOCUS = 2;
    private static final int HIGH_PASS_CONTROL_Y = 404, HIGH_PASS_TRACK_X = DECK_LEFT + 12;
    private static final float HIGH_PASS_OFF = .05f;
    private static final int[] HIGH_PASS_PLOT_HZ = {10, 20, 50, 100, 200, 500, 1000};
    private static final String[] HIGH_PASS_PLOT_LABEL = {"10", "20", "50", "100", "200", "500", "1K"};
    private static final int SEND_TOP = 222, SEND_STRIDE = 60, SEND_HEIGHT = 55;
    private static final int EFFECT_TOP = 236, EFFECT_STRIDE = 76, EFFECT_HEIGHT = 68;
    private static final int EFFECT_COLUMN_STRIDE = 196, EFFECT_WIDTH = 175;
    private static final int EFFECT_TRACK_INSET = 13;
    private static final int[] HEAD_RATE_ORDER = {3, 4, 0, 1, 5, 2, 6, 7, 8};
    private static final String[] HEAD_RATE_LABELS = {
        "¼×  ·  1/4", "⅓×  ·  3/16", "½×  ·  1/8", "1×  ·  1/16", "1½×  ·  1/16T",
        "2×  ·  1/32", "3×  ·  1/32T", "4×  ·  1/64", "8×  ·  1/128"
    };
    private static final int TOOLS_SCOPE_Y = 78;
    private static final int WARP_TARGET_Y = 82, WARP_TARGET_HEIGHT = 38, WARP_ACTION_Y = 126;
    private static final int WARP_PLOT_Y = 205, WARP_PLOT_HEIGHT = 87, WARP_PASS_Y = 294;
    private static final int WARP_FIELD_Y = 354, WARP_DETAIL_Y = 414;
    private static final int[] WARP_FIELDS = {SongWarps.TYPE, SongWarps.FROM, SongWarps.TO, SongWarps.MIX};
    private static final String[] TIMING_VIEWS = {"Clock", "Warps", "MIDI"};
    private static final int CLOCK_BPM_Y = 154, CLOCK_WARP_Y = 289;
    private static final int CLOCK_BPM_HEIGHT = 92;
    private static final int TEMPO_X = 202, TEMPO_Y = 125, TEMPO_W = 710;
    private static final int QUANTIZE_X = 90, QUANTIZE_COL = 108;
    private static final String[] QUANTIZE_LABELS = {"AS DRAWN", "1/4", "1/8", "1/16", "1/32"};
    private static final int QUANTIZE_Y = 194, QUANTIZE_STEP = 73, QUANTIZE_H = 52, RATE_X = 750, RATE_W = 174;
    private static final float BPM_FINE_DISTANCE = 2f, BPM_ACCELERATION_START = 48f, BPM_ACCELERATION_DISTANCE = 72f;
    private final TrkrActivity owner;
    private final TrkrConsole console;
    private final PathSurface pathSurface;
    private final OutputSurface outputSurface;
    private final ChainSurface chainSurface;
    private final BoxTouch engineTaps = new BoxTouch(this);
    private final BoxTouch mixerTaps = new BoxTouch(this);

    private final boolean upper;
    private final HeadMeters headMeters;
    private final WarpSketch warpSketch;
    private static final String[] WARP_VIEWS = {"Draw", "Parameters"};
    private boolean warpParameters;
    private int pressedWarpTab = -1;
    private final int touchSlopSquared;
    private final Runnable cellHold = this::editHeldCell;
    private final Paint cellInk = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path warpTrace = new Path(), highPassTrace = new Path();
    private final int[] baseEnvelope = new int[FILTER_TRACE_FIELDS.length], cellEnvelope = new int[FILTER_TRACE_FIELDS.length];
    private final int[] path = new int[Pattern.POINTS];
    private final long[] time = new long[Pattern.POINTS];
    private final int[] pathGroups = new int[Pattern.CELLS];
    private final int[] headPositions = new int[Pattern.GROUPS];
    private final String[] labels = new String[Pattern.CELLS];
    private final boolean[] lockLabels = new boolean[Pattern.CELLS];
    private int capturePlane, captureGroup, count, capturePointer = -1, clipboardPointer = -1;
    private int mixPointer = -1, mixGroup, mixControl, mixTarget, bankFader = -1, bankPointer = -1;
    static final class MixerFocus {
        int view = LEVELS_TAB, effect;
        int row = MIX_TABS_FOCUS, tab = LEVELS_TAB, field;
        boolean visible, adjusting, solo;
    }

    private final MixerFocus mixer;
    private Pattern mixPattern;
    private float mixStartX, mixStartY;
    private int mixStartValue;
    private boolean mixDirty, mixerTapPending, mixOnRail;
    private TrkrAudio.Output highPassProfile;
    private int envelopePointer = -1, dragField, dragGroup, dragModel, dragInitial, dragCell;
    private boolean envelopeDirty, envelopeMoved, dragLock, dragTrack, dragThumb;
    private int dragIndex;
    private float dragThumbOffset;
    private float paramX, paramY;
    private Pattern dragPattern;
    private Pattern tempoPattern;
    private int tempoPointer = -1, startBpm;
    private float tempoX, tempoY;
    private boolean tempoDragging, tempoVertical;
    private int lastPlane = -1, lastGroup = -1, lastEdit = -1, lastLockField = Pattern.NO_LOCK;
    private boolean lastLocksView, lastMicrotime;
    private final int[][] timingValues = new int[Pattern.GROUPS][Pattern.CELLS];
    private final int[] storedTimingLanes = new int[Pattern.CELLS];
    private static final String[] TIMING_TEXT = timingText();

    private static String[] timingText() {
        String[] text = new String[Pattern.MAX_MICROTIME_MS + Pattern.MIXED_MICROTIME + 1];
        for (int i = 0; i < text.length; ++i) text[i] = Pattern.microtimeLabel(i - Pattern.MAX_MICROTIME_MS);
        return text;
    }
    private Pattern lastPattern;
    private boolean editOnTap;
    private boolean holdingCell, holdConsumed;
    private Pattern capturePattern;
    private float downX, downY;
    private float previousX, previousY;
    private long previousTime;
    private long lastPreview;
    private int lastBpm, lastBeat = -1, lastBuffer, lastRate, lastXruns, lastP99;
    private String bpmText = "", beatText = "", rateText = "", meter = "";

    TrkrView(Context context, TrkrActivity owner, boolean upper) {
        super(context);
        this.owner = owner;
        this.upper = upper;
        performance = upper ? new GridPerformance(this,owner) : null;
        console = upper ? null : new TrkrConsole(this, owner);
        pathSurface = upper ? new PathSurface(this, owner) : null;
        outputSurface = upper ? new OutputSurface(this, owner) : null;
        chainSurface = upper ? new ChainSurface(this, owner) : null;
        mixer = owner.mixerFocus;
        warpSketch = upper ? new WarpSketch(this, owner.song) : null;
        headMeters = upper ? new HeadMeters(this) : null;
        int touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        touchSlopSquared = touchSlop * touchSlop;
        useDeckTypography();
        if (upper) {
            cellInk.setTypeface(DeckStyle.medium(context));
            cellInk.setTextAlign(Paint.Align.CENTER);
        }
        setContentDescription(upper ? "TRKR value table. Drag to record a path."
            : "TRKR head, table, engine, sound editor and mixer controls");
    }

    @Override protected void onDraw(Canvas canvas) {
        if (upper) performance.validate();
        boolean sound = upper && owner.upperSoundPanel();
        boolean mixing = upper && owner.upperMixerPanel();
        beginPanel(canvas, upper ? WIDE_WIDTH : WIDTH);
        if (upper && owner.outputPanel) outputSurface.draw(canvas);
        else if (upper && owner.chainsPanel) chainSurface.draw(canvas);
        else if (upper && owner.bankMixer) drawBankMixer(canvas);
        else if (upper && owner.surface == TrkrActivity.GEOMETRY) pathSurface.drawGeometry(canvas);
        else if (upper && owner.showingWarpEditor()) {
            boolean readOnly = owner.song.active();
            wideHeader(canvas, "WARPS  /  BANK " + TrkrBanks.letter(owner.banks.selected), null, null);
            if (!readOnly) surfaceTabs(canvas, WARP_VIEWS, warpParameters ? 1 : 0);
            if (readOnly || warpParameters) {
                drawWarpTargets(canvas);
                drawWarps(canvas, owner.song);
            } else warpSketch.draw(canvas);
        } else if (sound) {
            drawEnvelope(canvas, owner.pattern, owner.group);
        } else if (mixing) {
            wideHeader(canvas, mixerEffectsPage() ? MixEffects.NAMES[currentEffect()] :
                (mixer.view == LEVELS_TAB ? "MIX" : MIX_VIEWS[mixer.view]) + "  /  BANK " + TrkrBanks.letter(owner.banks.selected), "Back", null);
            drawMixerContents(canvas, owner.pattern);
        } else if (upper && owner.upperTimingPanel()) drawUpperTiming(canvas);
        else if (upper) drawUpper(canvas);
        else drawLower(canvas);
        canvas.restore();
    }

    boolean showingMixMeters() { return headMeters.showingMix(); }

    void enableMeterCapture(boolean enabled) {
        headMeters.resetMix();
        owner.audio.enableMeters(enabled, showingMixMeters());
    }

    private void drawUpper(Canvas c) {
        Pattern pattern = owner.song.shownPattern();
        if (owner.metersVisible) {
            headMeters.draw(c, pattern, owner.group, owner.meterReadout, owner.audio);
            return;
        }
        fill(c, UPPER_LEFT, PLANE_BOTTOM - 1, UPPER_RIGHT - UPPER_LEFT, 1, LINE);
        int sheets = owner.sheetCount();
        for (int i = 0; i < sheets; ++i) {
            int sheet = owner.sheetAt(i);
            deckTab(c, owner.planeName(sheet, owner.group), panelColumnX(i, sheets),
                panelColumnWidth(sheets), PLANE_Y + 30, PLANE_BOTTOM, owner.activeSheet() == sheet);
        }

        drawGrid(c, UPPER_GRID_X, UPPER_GRID_Y, UPPER_GRID_W, UPPER_GRID_H);
        if (owner.clipboardOpen) drawClipboardOverlay(c, pattern.gridSize());
        drawUpperFooter(c, pattern, owner.editingLocks());
    }

    private void drawUpperFooter(Canvas c, Pattern pattern, boolean locks) {
        final int top = 464, bottom = 490, stride = UPPER_GRID_W / Pattern.GROUPS;
        for (int g = 0; g < Pattern.GROUPS; ++g) {
            int x = UPPER_GRID_X + g * stride, width = stride - 8;
            boolean selected = owner.group == g;
            if (selected) fill(c, x, top, width, bottom - top, PANEL);
            fill(c, x, top, width, selected ? 2 : 1, selected ? COLORS[g] : LINE);
            text(c, Pattern.PADS[g], x + 9, top + 18, 16, COLORS[g]);
            int hit = 1 + Pattern.DISPLAY_STRIDE * Pattern.PLANES + g;
            if (owner.readout[hit] != 0) fill(c, x + width - 15, top + 9, 7, 7, COLORS[g]);
            fittedText(c, Pattern.MODELS[pattern.group(g, 0)], x + 34, top + 18, 15, width - 58, TEXT);
        }
        int field = locks ? owner.focusedEnvelopeField() : Pattern.NO_LOCK;
        boolean glideAvailable = locks && Pattern.supportsLockGlide(field, pattern.voiceLock(owner.group, owner.cell, field));
        drawUpperStatus(c, pattern, locks, glideAvailable);

        if (locks) {
            if (glideAvailable)
                consoleButton(c, "Cell glide", UPPER_CELL_GLIDE_X, UPPER_CONTROL_Y, UPPER_CELL_GLIDE_W, UPPER_CONTROL_H,
                    pattern.voiceLockGlides(owner.group, owner.cell, field), TEXT);
            consoleButton(c, "Glide all", UPPER_GLIDE_X, UPPER_CONTROL_Y, UPPER_GLIDE_W, UPPER_CONTROL_H,
                pattern.glidesAllLocks(), TEXT);
            consoleButton(c, owner.lockValueView ? VoicePatch.lockLabel(field) : "All",
                UPPER_FILTER_X, UPPER_CONTROL_Y, UPPER_FILTER_W, UPPER_CONTROL_H, owner.lockValueView, TEXT);
            consoleButton(c, "Clear cell", UPPER_CLEAR_CELL_X, UPPER_CONTROL_Y, UPPER_CLEAR_CELL_W, UPPER_CONTROL_H,
                false, owner.canClearCellLocks() ? TEXT : DIM);
        }
        if (performance.available()) {
            consoleButton(c, "Draw", DRAW_X, UPPER_CONTROL_Y, TOOL_WIDTH, UPPER_CONTROL_H, !performance.enabled, TEXT);
            consoleButton(c, "Perform", PERFORM_X, UPPER_CONTROL_Y, TOOL_WIDTH, UPPER_CONTROL_H, performance.enabled, TEXT);
        }
        if (showsLocksButton())
            consoleButton(c, "Locks", UPPER_LOCK_X, UPPER_CONTROL_Y, UPPER_LOCK_W, UPPER_CONTROL_H, locks, TEXT);
        int beat = Math.max(1, (int) (((owner.readout[0] & 0xffffffffL) + Pattern.PPQN - 1) / Pattern.PPQN));
        int tempo = owner.song.shownTempo();
        if (lastBpm != tempo) {
            lastBpm = tempo;
            bpmText = Integer.toString(tempo);
        }
        if (lastBeat != beat) {
            lastBeat = beat;
            beatText = Integer.toString(beat);
        }
        drawUpperReadout(c, "BPM", bpmText, UPPER_BPM_X, UPPER_BPM_W);
        drawUpperReadout(c, "BEAT", beatText, UPPER_BEAT_X, UPPER_BEAT_W);
    }

    private boolean showsLocksButton() {
        return !owner.microtimeGrid && !owner.midiCcBank() && !owner.clipboardOpen;
    }

    private void drawUpperReadout(Canvas c, String label, String value, int x, int width) {
        fill(c, x, UPPER_CONTROL_Y, width, 1, LINE);
        rightText(c, label, x + width - 8, UPPER_CONTROL_Y + 13, 12, DIM);
        rightText(c, value, x + width - 8, UPPER_CONTROL_Y + 32, 19, TEXT);
    }

    private void rightText(Canvas c, String label, int right, float baseline, int size, int ink) {
        paint.setTextSize(size);
        text(c, label, right - paint.measureText(label), baseline, size, ink);
    }

    private void drawUpperStatus(Canvas c, Pattern pattern, boolean locks, boolean glideAvailable) {
        TrkrAudio audio = owner.audio;
        if (lastBuffer != audio.bufferFrames || lastRate != audio.sampleRate()
                || lastXruns != audio.underruns || lastP99 != audio.p99Micros) {
            lastBuffer = audio.bufferFrames;
            lastRate = audio.sampleRate();
            lastXruns = audio.underruns;
            lastP99 = audio.p99Micros;
            rateText = TrkrActivity.outputRateLabel(lastRate);
            meter = rateText + " · " + lastBuffer + "f · XRUN " + lastXruns + " · P99 ≤" + lastP99 + " µs";
        }

        String status;
        int ink = HIT;
        if (!audio.error.isEmpty()) {
            status = audio.error;
            ink = COLORS[1];
        } else if (owner.song.active()) {
            int row = owner.song.activeRow();
            status = rateText + (row >= 0 ? " · SONG ROW " + (row + 1) : " · SONG");
        } else if (owner.clipboardOpen) {
            status = rateText + (!owner.showHelpers ? "" : owner.clipboardPlacing ? " · Select destination" : " · Drag to select");
        } else if (performance.enabled && performance.available()) {
            status = !audio.playing ? "START TO PERFORM" : !performance.selection().isEmpty() ? performance.selection()
                : owner.activeSheet()==0 ? "HOLD VISIT  /  TOUCH END" : "HOLD VALUE";
        } else if (owner.microtimeGrid) {
            int ms = timingValues[owner.group][owner.cell];
            status = Pattern.PADS[owner.group] + "  " + coordinate(owner.cell) + "  ·  " + Pattern.microtimeLabel(ms)
                + (ms == Pattern.MIXED_MICROTIME ? (owner.showHelpers ? "  ·  Hold cell to set" : "") : " ms");
        } else if (locks) {
            String selection = Pattern.PADS[owner.group] + " " + coordinate(owner.cell);
            status = pattern.locksBypassed() ? selection + " · BYPASS" : "LOCK " + selection;
        } else if (count > 0 && capturePointer != -1 && !holdingCell) {
            status = rateText + " · REC " + count + " CELLS";
        } else {
            status = meter;
            ink = lastXruns == 0 ? DIM : COLORS[1];
        }
        if (glideAvailable) return;
        if (!locks) text(c, "s3g TRKR", UPPER_GRID_X, UPPER_STATUS_BASELINE, 13, DIM);
        int left = locks ? UPPER_LEFT : UPPER_GRID_X + 76;
        int right = locks ? UPPER_GLIDE_X : performance.available() ? DRAW_X : UPPER_LOCK_X;
        fittedText(c, status, left, UPPER_STATUS_BASELINE, locks ? 12 : 13, right - left - 12, ink);
    }

    private void drawClipboardOverlay(Canvas c, int size) {
        if (!owner.clipboardPlacing) {
            GridClipboard.Area area = owner.clipboardSelection;
            if (area != null) drawRegion(c, size, area.x, area.y, area.width, area.height, HIT);
        } else {
            GridClipboard clip = owner.clipboard;
            if (clip == null || (owner.microtimeGrid ? !clip.timingOnly() : !clip.includes(owner.plane))) return;
            if (clip.from(owner.pattern)) {
                GridClipboard.Area area = clip.area;
                drawRegion(c, size, area.x, area.y, area.width, area.height, clip.cut ? COLORS[1] : DIM);
            }
            int target = owner.clipboardTarget;
            if (target >= 0) drawRegion(c, size, target % Pattern.COLS, target / Pattern.COLS,
                clip.area.width, clip.area.height, clip.fits(owner.pattern, target) ? HIT : COLORS[0]);
        }
    }

    private void drawRegion(Canvas c, int size, int x, int y, int w, int h, int color) {
        if (x >= size || y >= size) return;
        float cw = UPPER_GRID_W / (float) size, ch = UPPER_GRID_H / (float) size;
        float left = UPPER_GRID_X + x * cw + 1, top = UPPER_GRID_Y + y * ch + 1;
        float wide = Math.min(w, size - x) * cw - 2, tall = Math.min(h, size - y) * ch - 2;
        fill(c, left, top, wide, tall, (color & 0x00ffffff) | 0x20000000);
        box(c, left, top, wide, tall, color, 2);
    }

    private int position(int p, int g) {
        Pattern pattern = owner.song.shownPattern();
        if (pattern.length(p, g) == 0) return -1;
        return owner.readout[0] == 0 ? pattern.firstPlayableCell(p, g)
            : (int) (owner.readout[Pattern.displaySheet(p)] >>> (g * 8)) & 255;
    }

    private void drawGrid(Canvas c, int x, int y, int width, int height) {
        boolean microtime = owner.microtimeGrid;
        int p = owner.activeSheet(), selected = owner.group;
        Pattern pattern = owner.song.shownPattern();
        boolean locks = owner.editingLocks();
        int lockField = locks && owner.lockValueView ? owner.focusedEnvelopeField() : Pattern.NO_LOCK;
        if (lastPlane != p || lastGroup != selected || lastEdit != owner.editVersion || lastPattern != pattern
                || locks != lastLocksView || lockField != lastLockField || microtime != lastMicrotime) {
            lastPattern = pattern;
            lastPlane = p;
            lastGroup = selected;
            lastEdit = owner.editVersion;
            lastLocksView = locks;
            lastLockField = lockField;
            lastMicrotime = microtime;
            if (microtime) {
                Arrays.fill(storedTimingLanes, 0);
                for (int lane = 0; lane < Pattern.GROUPS; ++lane) {
                    pattern.microtimeSheet(lane, timingValues[lane]);
                    for (int cell = 0; cell < Pattern.CELLS; ++cell)
                        if (timingValues[lane][cell] != 0) storedTimingLanes[cell] |= 1 << lane;
                }
            } else {
                for (int cell = 0; cell < labels.length; ++cell) {
                    String lock = locks ? pattern.lockLabel(selected, cell, lockField) : "";
                    lockLabels[cell] = !lock.isEmpty();
                    labels[cell] = lockLabels[cell] ? lock : owner.midiCcBank() && p < 2
                        ? (p == 0 && !pattern.triggerHit(selected, cell) ? "—" : Integer.toString(pattern.value(p, cell)))
                        : pattern.label(p, cell, selected);
                }
            }
        }
        int display = Pattern.displaySheet(p);
        int reverse = 0;
        int size = pattern.gridSize();
        float cw = width / (float) size, ch = height / (float) size;
        cellInk.setTextSize(size <= 12 ? 21 - (size - 8) : 17 - .75f * (size - 12));
        Arrays.fill(pathGroups, 0);
        for (int g = 0; g < Pattern.GROUPS; ++g) {
            int source = microtime ? PathFill.timingSheet(pattern, g) : p;
            headPositions[g] = position(source, g);
            reverse |= (int) owner.readout[Pattern.displaySheet(source) + Pattern.DISPLAY_STRIDE - 1] & (1 << g);
            boolean capturing = capturePointer != -1 && capturePlane == p && captureGroup == g && !holdingCell;
            int n = capturing ? count : pattern.length(source, g);
            boolean visible = false;
            for (int i = 0; i < n; ++i) {
                int cell = capturing ? path[i] : pattern.pathCell(source, g, i);
                if (!pattern.containsCell(cell)) continue;
                pathGroups[cell] |= 1 << g;
                visible = true;
            }
            if (!visible && !capturing && n > 0) pathGroups[pattern.firstPlayableCell(source, g)] |= 1 << g;
        }
        for (int row = 0; row < size; ++row) {
            for (int col = 0; col < size; ++col) {
                int cell = row * Pattern.COLS + col;
                float left = x + col * cw, top = y + row * ch;
                int bank = cell / Long.SIZE;
                long bit = 1L << (cell % Long.SIZE);
                boolean collision = (owner.readout[display + 1 + bank] & bit) != 0;
                if (microtime) drawTimingCell(c, cell, selected, left, top, cw, ch, collision);
                else drawValueCell(c, pattern, p, selected, cell, left, top, cw, ch, collision);
                if (performance.marked(cell)) box(c,left+2,top+2,cw-5,ch-5,COLORS[selected],2);
                if (cell == owner.cell)
                    box(c, left + 1, top + 1, cw - 3, ch - 3, invertIf(TEXT, collision), 1.3f);
                if (!microtime && pattern.locked(p, cell)) fill(c, left + cw - 5, top + 2, 2, 4, invertIf(DIM, collision));
                for (int g = 0; g < Pattern.GROUPS; ++g) {
                    if (headPositions[g] != cell) continue;
                    float markerW = (cw - 5) / Pattern.GROUPS;
                    float tag = left + 2 + g * markerW;
                    float markerH = size == 8 ? 10 : 7;
                    int marker = invertIf(COLORS[g], collision);
                    fill(c, tag, top + 2, markerW - 1, markerH, marker);
                    centered(c, Pattern.PADS[g], tag, top + markerH + 1, markerW - 1, markerH - 1,
                        invertIf(BACK, collision));
                    if ((reverse & (1 << g)) != 0) fill(c, tag, top + markerH + 2, markerW - 1, 1, marker);
                }
            }
        }
        performance.drawEvents(c,p,size,x,y,cw,ch);
        for (int i = 0; i < size; ++i)
            centered(c, String.valueOf((char) ('A' + i)), x + i * cw, y - 8, cw, 13, DIM);
        for (int i = 0; i < size; ++i)
            text(c, Integer.toString(i + 1), 27, y + (i + .77f) * ch, 13, DIM);
    }

    private void drawValueCell(Canvas c, Pattern pattern, int p, int selected, int cell,
                               float left, float top, float cw, float ch, boolean collision) {
        drawPathBackground(c, cell, selected, left, top, cw, ch, collision);
        int ink = p == 0 && !pattern.triggerHit(selected, cell) && !collision ? DIM : TEXT;
        if (lockLabels[cell]) {
            ink = pattern.locksBypassed() ? DIM : HIT;
            if (!pattern.locksBypassed()) fill(c, left + cw * .22f, top + ch - 2, cw * .56f, 1,
                invertIf(COLORS[selected], collision));
        }
        cellInk.setColor(invertIf(pathGroups[cell] == 0 && !lockLabels[cell] ? DIM : ink, collision));
        c.drawText(labels[cell], left + cw / 2, top + ch * .82f, cellInk);
    }

    private void drawPathBackground(Canvas c, int cell, int selected, float left, float top,
                                    float cw, float ch, boolean collision) {
        if (pathGroups[cell] == 0) {
            fill(c, left, top, cw - 1, ch - 1, invertIf(PANEL, collision));
        } else {
            int segment = 0;
            float piece = (cw - 1) / Integer.bitCount(pathGroups[cell]);
            for (int g = 0; g < Pattern.GROUPS; ++g) {
                if ((pathGroups[cell] & (1 << g)) == 0) continue;
                fill(c, left + piece * segment++, top, piece, ch - 1,
                    invertIf(pathShade(g, g == selected), collision));
            }
        }
    }

    private void drawTimingCell(Canvas c, int cell, int selected, float left, float top,
                                float width, float height, boolean collision) {
        drawPathBackground(c, cell, selected, left, top, width, height, collision);
        int lanes = pathGroups[cell] != 0 ? pathGroups[cell] : storedTimingLanes[cell];
        String label = "—";
        if (lanes != 0) {
            int first = Integer.numberOfTrailingZeros(lanes);
            int offset = timingValues[first][cell];
            // Older patterns can have distinct lane or visit offsets until this cell is edited.
            for (int lane = first + 1; lane < Pattern.GROUPS; ++lane) {
                if ((lanes & (1 << lane)) != 0 && timingValues[lane][cell] != offset) {
                    offset = Pattern.MIXED_MICROTIME;
                    break;
                }
            }
            label = TIMING_TEXT[offset + Pattern.MAX_MICROTIME_MS];
        }
        cellInk.setColor(invertIf(pathGroups[cell] == 0 ? DIM : TEXT, collision));
        c.drawText(label, left + width * .5f, top + height * .82f, cellInk);
    }

    private static int invertIf(int color, boolean inverted) {
        return inverted ? color ^ 0x00ffffff : color;
    }

    private static int pathShade(int group, boolean selected) {
        int c = COLORS[group], alpha = selected ? 36 : 25;
        return Color.rgb(
            (Color.red(PANEL) * (100 - alpha) + Color.red(c) * alpha) / 100,
            (Color.green(PANEL) * (100 - alpha) + Color.green(c) * alpha) / 100,
            (Color.blue(PANEL) * (100 - alpha) + Color.blue(c) * alpha) / 100);
    }

    private void drawLower(Canvas c) {
        if (console.full()) { console.draw(c); return; }
        if (owner.page != TrkrActivity.EDIT) footerRule(c);
        if (owner.clipboardOpen) {
            drawClipboard(c);
            return;
        }
        console.drawHeader(c);
        if (owner.page == TrkrActivity.PROJECT) { drawProject(c); return; }
        if (owner.page == TrkrActivity.TIMING) { drawTimingDesk(c); return; }
        if (owner.page == TrkrActivity.EDIT) { drawEnvelope(c, owner.pattern, owner.group); return; }
        Pattern p = owner.pattern;
        int g = owner.group;
        switch (owner.page) {
            case TrkrActivity.ENGINE:
                drawEngine(c, p, g);
                break;
            case TrkrActivity.MIXER:
                if (mixerFocused(MIX_TABS_FOCUS)) {
                    controlSurface(c, columnX(mixer.tab, MIX_VIEWS.length), TAB_BOTTOM + 3,
                        columnWidth(MIX_VIEWS.length), DECK_HEAD_BOTTOM - TAB_BOTTOM - 6, true, false);
                }
                drawSectionTabs(c, MIX_VIEWS, owner.metersVisible ? METERS_TAB : mixer.view);
                drawMixerControls(c);
                if (!owner.upperMixerPanel()) drawMixerContents(c, p);
                break;
        }
        drawPatternTransport(c);
        if (owner.page == TrkrActivity.ENGINE) footer(c, FOOT_AUDITION, "Audition", false);
    }

    private int mixBank, bankMixRow;
    private boolean bankAdjusting;

    private boolean bankHasAudio(int index) {
        TrkrBanks.Slot slot = owner.banks.slots[index];
        return slot.configured && slot.mode != TrkrBanks.Mode.MIDI_CC;
    }

    void initBankMixer() {
        mixBank = owner.banks.selected;
        for (int i = 0; i < TrkrBanks.COUNT && !bankHasAudio(mixBank); ++i)
            mixBank = (mixBank + 1) % TrkrBanks.COUNT;
        bankMixRow = 0;
        bankAdjusting = false;
    }

    void bankMixerMove(int dx, int dy, long time, boolean hat) {
        if (owner.duplicateDirection(dx, dy, time, hat) || !bankHasAudio(mixBank)) return;
        if (bankAdjusting) {
            int change = dx == 0 ? -dy * 10 : dx;
            owner.setBankLevel(mixBank, Math.max(0, Math.min(100, owner.banks.slots[mixBank].level + change)), false);
        } else if (dx != 0) {
            do { mixBank = Math.floorMod(mixBank + dx, TrkrBanks.COUNT); } while (!bankHasAudio(mixBank));
        } else {
            bankMixRow = dy > 0 ? 1 : 0;
        }
        invalidate();
    }

    void finishBankMixEdit() {
        if (bankAdjusting) owner.setBankLevel(mixBank, owner.banks.slots[mixBank].level, true);
        bankAdjusting = false;
    }

    boolean bankMixerKey(KeyEvent event) {
        int code = event.getKeyCode();
        int dx = code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
        int dy = code == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : code == KeyEvent.KEYCODE_DPAD_UP ? -1 : 0;
        if (dx != 0 || dy != 0) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) bankMixerMove(dx, dy, event.getEventTime(), false);
            return true;
        }
        boolean back = code == KeyEvent.KEYCODE_BACK;
        if (!back && code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER
                && code != KeyEvent.KEYCODE_BUTTON_SELECT) return false;
        if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
            if (bankAdjusting) {
                owner.setBankLevel(mixBank, owner.banks.slots[mixBank].level, true);
                bankAdjusting = false;
            } else if (back) owner.toggleBankMixer();
            else if (bankHasAudio(mixBank)) {
                if (bankMixRow == 1) owner.toggleBankMute(mixBank);
                else bankAdjusting = true;
            }
            invalidate();
        }
        return true;
    }

    static final int MIX_STRIP = 0xff181c19;

    private void drawMixerStrip(Canvas c, int x, int width, int top, boolean emphasized) {
        fill(c, x, top, width, MIX_STRIP_END - top, emphasized ? PANEL : MIX_STRIP);
        fill(c, x, top, .75f, MIX_STRIP_END - top, LINE);
    }

    private void drawBankMixer(Canvas c) {
        wideHeader(c, "BANK MIX", "Back", null);
        for (TrkrBanks.Slot slot : owner.banks.slots) {
            int x = wideColumnX(slot.index, TrkrBanks.COUNT), w = wideColumnWidth(slot.index, TrkrBanks.COUNT);
            drawMixerStrip(c, x, w, 77, slot.index == owner.banks.selected);
            centered(c, "BANK " + TrkrBanks.letter(slot.index), x, 107, w, 17, TEXT);
            centered(c, slot.configured ? slot.mode.label : "EMPTY", x, 132, w, 13, DIM);
            fill(c, x + 7, 140.5f, w - 14, 1, LINE);
            if (!slot.configured) continue;
            if (slot.mode == TrkrBanks.Mode.MIDI_CC) {
                centered(c, "CC", x, 330, w, 15, DIM);
                continue;
            }
            int faderLeft = x + 7, faderWidth = w - 34;
            boolean focused = mixBank == slot.index;
            for (int channel = 0; channel < 2; channel++) {
                int left = x + w - 20 + channel * 6;
                float peak = owner.audio.bankMeter(slot.index, channel);
                float amount = Math.max(0, 1 + (float) Math.log10(Math.max(.001f, peak)) / 3);
                fill(c, left, BANK_FADER_TOP, 2, BANK_FADER_BOTTOM - BANK_FADER_TOP, LINE);
                bankMeterBand(c, left, amount, 0, .8f, 0xff52bb78);
                bankMeterBand(c, left, amount, .8f, .95f, 0xffd0b750);
                bankMeterBand(c, left, amount, .95f, 1, 0xffda6557);
            }
            if (focused && bankMixRow == 0)
                mixerFocusOutline(c, faderLeft, 145, faderWidth, 317);
            centered(c, "LEVEL", faderLeft, 162, faderWidth, 12.5f, DIM);
            drawFader(c, faderLeft + faderWidth / 2, BANK_FADER_TOP, BANK_FADER_BOTTOM, slot.level, HIT,
                bankFader == slot.index || focused && bankMixRow == 0);
            centered(c, slot.level + "%", faderLeft, 453, faderWidth, 12.5f, focused && bankAdjusting ? HIT : TEXT);
            drawMixerSwitch(c, "MUTE", x + 7, w - 14, BANK_MUTE_Y, slot.muted, focused && bankMixRow == 1, 0xffffa89b);
        }
    }

    private void bankMeterBand(Canvas c, int x, float peak, float from, float to, int color) {
        float top = Math.min(peak, to);
        if (top <= from) return;
        int height = BANK_FADER_BOTTOM - BANK_FADER_TOP;
        fill(c, x, BANK_FADER_BOTTOM - height * top, 2, height * (top - from), color);
    }

    private boolean touchBankMixer(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
            if (x >= DECK_LEFT && x < panelRight() && y >= BANK_FADER_TOP - 6 && y < BANK_FADER_BOTTOM + 13) {
                int index = wideColumnAt(x, TrkrBanks.COUNT);
                if (index >= 0 && bankHasAudio(index)) {
                    Pattern pattern = owner.pattern;
                    mixerTaps.begin(event, pattern, 0x10000L + index,
                        () -> owner.bankMixer && owner.pattern == pattern && bankHasAudio(index),
                        () -> owner.setBankLevel(index, 100, true), this::editBankMixer);
                    return true;
                }
            }
            mixerTaps.clear();
        } else if (mixerTaps.event(event)) return true;
        return editBankMixer(event);
    }

    private boolean editBankMixer(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (bankFader >= 0) owner.setBankLevel(bankFader, owner.banks.slots[bankFader].level, true);
            bankFader = bankPointer = -1;
            float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
            if (x < DECK_LEFT || x >= panelRight()) return true;
            if (wideBack(x, y)) { owner.toggleBankMixer(); return true; }
            int index = wideColumnAt(x, TrkrBanks.COUNT);
            if (index < 0) return true;
            if (!bankHasAudio(index)) return true;
            if (bankAdjusting) owner.setBankLevel(mixBank, owner.banks.slots[mixBank].level, true);
            bankAdjusting = false;
            mixBank = index;
            bankMixRow = y >= BANK_MUTE_Y && y < BANK_MUTE_Y + 47.5f ? 1 : 0;
            if (bankMixRow == 1 && (x < wideColumnX(index, TrkrBanks.COUNT) + 7
                    || x >= wideColumnX(index, TrkrBanks.COUNT) + wideColumnWidth(index, TrkrBanks.COUNT) - 7)) return true;
            if (bankMixRow == 1) owner.toggleBankMute(index);
            else if (y >= BANK_FADER_TOP - 6 && y < BANK_FADER_BOTTOM + 13) {
                bankFader = index;
                bankPointer = event.getPointerId(0);
            }
        }
        if (bankFader < 0) return true;
        int finger = event.findPointerIndex(bankPointer);
        boolean finished = action == MotionEvent.ACTION_CANCEL || finger < 0 || action == MotionEvent.ACTION_UP
            || (action == MotionEvent.ACTION_POINTER_UP && event.getActionIndex() == finger);
        float y = finger < 0 ? -1 : (event.getY(finger) - y0) / scale;
        int value = action == MotionEvent.ACTION_CANCEL || finger < 0 ? owner.banks.slots[bankFader].level
            : Math.max(0, Math.min(100, Math.round(100 * (BANK_FADER_BOTTOM - y) / (BANK_FADER_BOTTOM - BANK_FADER_TOP))));
        owner.setBankLevel(bankFader, value, finished);
        if (finished) bankFader = bankPointer = -1;
        return true;
    }

    private void drawPatternTransport(Canvas c) {
        footer(c, FOOT_PLAY, playbackLabel(owner.audio.playing), false);
    }

    private void drawCompactBack(Canvas c, int y) {
        deckAction(c, "Back", COMPACT_BACK_X, y, COMPACT_BACK_WIDTH, COMPACT_BACK_HEIGHT, false, TEXT);
    }

    private static boolean compactBackAt(float x, float y, int top) {
        return numberAt(x, y, COMPACT_BACK_X, top, COMPACT_BACK_WIDTH, COMPACT_BACK_HEIGHT);
    }

    private void drawEngine(Canvas c, Pattern p, int g) {
        int model = p.group(g, 0), engine = SoundPresets.engine(p, g);
        SoundLibrary.Selection sound = owner.activeSound(p, g, engine, owner.fileSlices(g));
        text(c, "PLAYBACK  /  " + Pattern.PADS[g], DECK_LEFT, 103, 18, COLORS[g]);
        drawCompactBack(c, 68);
        rowField(c, "Mode", Pattern.MODES[p.group(g, 4)], 0, 2, FIRST_ROW);
        rowAction(c, "Lane routing", 1, 2, FIRST_ROW, false);
        boolean regions = Pattern.usesRegions(model);
        int columns = regions ? 3 : 2;
        if (regions && owner.bankMode() == TrkrBanks.Mode.SAMPLE)
            rowAction(c, "Slice edit", 0, columns, SECOND_ROW, false);
        if (owner.usesHeadMap(g)) {
            rowField(c, "Slice map", owner.fileSlices(g) ? "File" : "Equal", 2, 3, THIRD_ROW);
            if (!owner.fileSlices(g)) inlineField(c, "Slice count", columnX(2, 3), ENGINE_COUNT_Y, columnWidth(3),
                ROW_HEIGHT, 2, 16, p.group(g, 5), String::valueOf);
        }
        String category = SoundPresets.ENGINES[engine] + " · " + owner.bankMode().presetCategories(engine)[sound.type];
        text(c, category, DECK_LEFT, 411, 13, DIM);
        fittedText(c, sound.name, DECK_LEFT, 434, 18, 372, COLORS[g]);
        String media = !Pattern.usesSample(model) ? "" : (owner.sampleName[g].isEmpty() ? "No WAV" : owner.sampleName[g]) + " · ";
        fittedText(c, media + owner.audio.midi.name, DECK_LEFT, 456, 13, 372, DIM);
    }

    private void drawSoundContext(Canvas c, int g, String label) {
        int sections = owner.page == TrkrActivity.EDIT && owner.soundBrowser == null
            ? SOUND_SECTIONS.length : SOUND_SECTIONS.length - 1;
        int width = columnWidth(sections);
        boolean locks = owner.editingLocks();
        if (locks) text(c, "CELL LOCKS", DECK_LEFT, 84, 16, TEXT);
        for (int i = locks ? 3 : 0; i < sections; i++) {
            int x = columnX(i, sections);
            if (i == 3) deckAction(c, "Back", x, TAB_BOTTOM + 3, width, SOUND_NAV_BOTTOM - TAB_BOTTOM - 5,
                    false, TEXT);
            else deckTab(c, SOUND_SECTIONS[i], x, width, 84, SOUND_NAV_BOTTOM,
                    i == (owner.soundBrowser != null ? 0 : owner.page == TrkrActivity.EDIT ? 2 : 1));
        }
        fill(c, DECK_LEFT, 100, 4, 17, COLORS[g]);
        fittedText(c, caps(label), DECK_LEFT + 12, 114, 17, DECK_HEAD_LEFT - DECK_LEFT - 24, TEXT);
        for (int i = 0; i < Pattern.GROUPS; ++i) {
            int x = DECK_HEAD_LEFT + i * DECK_HEAD_WIDTH;
            centered(c, Pattern.PADS[i], x, 112, DECK_HEAD_WIDTH, 16, COLORS[i]);
            if (i == g) fill(c, x + 12, DECK_HEAD_BOTTOM - 3, DECK_HEAD_WIDTH - 24, 2, COLORS[i]);
        }
    }

    private static boolean rowAt(float y, int top) { return y >= top && y < top + ROW_HEIGHT; }

    private void rowField(Canvas c, String label, String value, int column, int count, int y) {
        deckField(c, label, caps(value), columnX(column, count), y, columnWidth(count), ROW_HEIGHT, TEXT);
    }

    private void rowAction(Canvas c, String label, int column, int count, int y, boolean selected) {
        deckAction(c, label, columnX(column, count), y, columnWidth(count), ROW_HEIGHT, selected, TEXT);
    }

    private void drawSectionTabs(Canvas c, String[] labels, int selected) {
        fill(c, DECK_LEFT, DECK_HEAD_BOTTOM - 1, DECK_WIDTH, 1, LINE);
        for (int i = 0; i < labels.length; ++i)
            deckTab(c, labels[i], columnX(i, labels.length), DECK_WIDTH / labels.length,
                101, DECK_HEAD_BOTTOM, i == selected);
    }

    private void drawClipboard(Canvas c) {
        text(c, "TABLE REGION", DECK_LEFT, 49, 26, TEXT);
        console.drawRegionBack(c);
        fill(c, DECK_LEFT, 74, DECK_WIDTH, 1, LINE);
        boolean placing = owner.clipboardPlacing;
        GridClipboard.Area selection = placing ? owner.clipboard.area : owner.clipboardSelection;
        if (!placing && !owner.microtimeGrid) {
            deckTab(c, "Current plane", DECK_LEFT, DECK_WIDTH / 2, 113, TOOLS_SCOPE_Y + ROW_HEIGHT,
                !owner.clipboardAllPlanes);
            deckTab(c, "All planes", columnX(1, 2), DECK_WIDTH / 2, 113, TOOLS_SCOPE_Y + ROW_HEIGHT,
                owner.clipboardAllPlanes);
        }
        int planes = placing ? owner.clipboard.planes : owner.clipboardScope();
        fill(c, DECK_LEFT, 149, DECK_WIDTH - 6, 198, DECK_PLOT_BG);
        text(c, placing ? owner.clipboard.cut ? "CUT REGION" : "COPIED REGION" : "SELECTION", DECK_LEFT + 14, 178, 14, DIM);
        text(c, selection == null ? (owner.showHelpers ? "Drag a rectangle on the grid" : "") : areaLabel(selection), DECK_LEFT + 14, 224,
            selection == null ? 21 : 28, selection == null ? DIM : HIT);
        text(c, planes == GridClipboard.MICROTIME ? "MICROTIME  /  " + Pattern.PADS[owner.group] + "  ·  CELL OFFSETS"
            : scopeLabel(planes), DECK_LEFT + 14, 253, 14, DIM);
        if (placing) {
            boolean fits = owner.clipboardTarget >= 0 && owner.clipboard.fits(owner.pattern, owner.clipboardTarget);
            String destination = owner.clipboardTarget < 0 ? "Select the top-left destination cell"
                : "DESTINATION  " + coordinate(owner.clipboardTarget);
            text(c, destination, DECK_LEFT + 14, 303, 17, fits ? HIT : TEXT);
            if (owner.clipboardTarget >= 0 && !fits)
                text(c, "Region extends outside the grid", DECK_LEFT + 14, 329, 14, COLORS[0]);
            footer(c, FOOT_MIDDLE, "New area", false);
            footer(c, FOOT_RIGHT, "Paste", fits, fits ? TEXT : DIM);
        } else {
            int ink = selection != null ? TEXT : DIM;
            footer(c, FOOT_LEFT, "Copy", selection != null, ink);
            footer(c, FOOT_MIDDLE, "Cut", false, ink);
            footer(c, FOOT_RIGHT, owner.microtimeGrid ? "Clear" : "Delete", false, selection != null ? COLORS[0] : DIM);
        }
        drawPatternTransport(c);
        text(c, "L1  Undo   /   R1  Redo", DECK_LEFT, 454, 15,
            owner.tableHistory.canUndo() || owner.tableHistory.canRedo() ? TEXT : DIM);
    }

    private static String areaLabel(GridClipboard.Area area) {
        return coordinate(area.first()) + "–" + coordinate(area.last()) + "  ·  " + area.width + " × " + area.height;
    }

    private static String scopeLabel(int planes) {
        if (planes == GridClipboard.ALL_PLANES) return "ALL PLANES  ·  PATHS";
        return Pattern.ROLES[Integer.numberOfTrailingZeros(planes)] + "  ·  PATHS";
    }

    private void tapClipboard(float x, float y) {
        if (footerSlot(x, y) >= 0) { tapFooter(footerSlot(x, y)); return; }
        if (console.regionButtonAt(x, y)) { owner.toggleClipboard(); return; }
        if (x < DECK_LEFT || x >= DECK_RIGHT) return;
        if (!owner.microtimeGrid && !owner.clipboardPlacing && rowAt(y, TOOLS_SCOPE_Y)) {
            owner.clipboardAllPlanes = columnAt(x, 2) == 1;
            invalidate();
        }
    }

    private void tapClipboardFooter(int slot) {
        if (owner.clipboardPlacing) {
            if (slot == FOOT_MIDDLE) owner.newClipboardSelection();
            else if (slot == FOOT_RIGHT) owner.pasteClipboard();
        } else if (slot == FOOT_RIGHT) owner.deleteClipboardSelection();
        else if (slot == FOOT_LEFT || slot == FOOT_MIDDLE) owner.captureClipboard(slot == FOOT_MIDDLE);
    }

    private boolean touchClipboardGrid(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            int address = atGrid((event.getX() - x0) / scale, (event.getY() - y0) / scale);
            clipboardPointer = address < 0 ? -1 : event.getPointerId(0);
            if (address < 0) return false;
            owner.selectClipboardCell(address, true);
        } else if (clipboardPointer >= 0) {
            int pointer = event.findPointerIndex(clipboardPointer);
            if (pointer < 0 || action == MotionEvent.ACTION_CANCEL) { clipboardPointer = -1; return true; }
            if (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP
                    || (action == MotionEvent.ACTION_POINTER_UP && event.getActionIndex() == pointer)) {
                int address = atGrid((event.getX(pointer) - x0) / scale, (event.getY(pointer) - y0) / scale);
                if (address >= 0) owner.selectClipboardCell(address, false);
                if (action != MotionEvent.ACTION_MOVE) clipboardPointer = -1;
            }
        } else return false;
        return true;
    }

    private void drawProject(Canvas c) {
        SongDesk desk = owner.song;
        drawSectionTabs(c, SCENE_VIEWS, owner.sceneLibrary ? 0 : desk.view() + 1);
        if (owner.sceneLibrary) {
            deckField(c, "Scene", owner.loadStatus.isEmpty() ? "ALL EIGHT BANKS" : owner.loadStatus,
                DECK_LEFT, FIRST_ROW, columnWidth(1), ROW_HEIGHT, TEXT);
            rowAction(c, "Load scene", 0, 2, SECOND_ROW, false);
            rowAction(c, "Save scene", 1, 2, SECOND_ROW, false);
            drawPatternTransport(c);
            return;
        }
        drawPatternTransport(c);
    }

    void drawActiveRecording(Canvas c) {
        if (owner.recording.recording()) footer(c, FOOT_LEFT, "Stop take", true);
        if (owner.song.resampling()) footer(c, FOOT_MIDDLE, "Stop resample", true);
    }

    private void drawTimingDesk(Canvas c) {
        SongDesk desk = owner.song;
        if (owner.timingMidi) text(c, "MIDI I/O", DECK_LEFT, 101, 20, TEXT);
        else drawSectionTabs(c, TIMING_VIEWS, owner.timingWarps ? 1 : 0);
        if (owner.timingMidi) {
            rowAction(c, "MIDI input", 0, 2, FIRST_ROW, false);
            rowAction(c, "MIDI output", 1, 2, FIRST_ROW, false);
            deckField(c, "Destination", owner.audio.midi.name, DECK_LEFT, SECOND_ROW - 6, columnWidth(1), ROW_HEIGHT, TEXT);
            console.drawMidiBack(c);
            int cc = owner.audio.midi.lastCc;
            String output = cc < 0 ? "—" : "CH " + ((cc >> 14) + 1) + "  CC " + ((cc >> 7) & 127) + "  VALUE " + (cc & 127);
            deckField(c, "Last CC sent", output, DECK_LEFT, FOURTH_ROW + 56, columnWidth(1), ROW_HEIGHT, HIT);
        } else if (owner.timingWarps) {
            drawWarps(c, desk);
        } else if (desk.active()) {
            drawClockBpm(c, "Row BPM", desk.shownTempo(), 0, 1);
        } else {
            deckAction(c, "−", DECK_LEFT, CLOCK_BPM_Y, columnWidth(3), CLOCK_BPM_HEIGHT, false, TEXT);
            drawClockBpm(c, "Project BPM", owner.pattern.tempo(), 1, 3);
            deckAction(c, "+", columnX(2, 3), CLOCK_BPM_Y, columnWidth(3), CLOCK_BPM_HEIGHT, false, TEXT);
            if (owner.showHelpers) text(c, "Drag the BPM to adjust.", DECK_LEFT, 268, 13, DIM);
            deckField(c, "Pattern warp", desk.workingWarpLabel(0), DECK_LEFT, CLOCK_WARP_Y, columnWidth(2), ROW_HEIGHT, TEXT);
        }
        if (desk.active()) {
            footer(c, FOOT_PLAY, playbackLabel(owner.audio.playing) + " song", false);
            drawActiveRecording(c);
        } else drawPatternTransport(c);
    }

    private void drawUpperTiming(Canvas c) {
        Pattern p = owner.pattern;
        int plane = owner.timingPlane, sheets = owner.sheetCount();
        wideHeader(c, "TEMPO  /  BANK " + TrkrBanks.letter(owner.banks.selected), "Back", null);
        text(c, "GLOBAL BPM  " + p.tempo(), DECK_LEFT, TEMPO_Y + 5, 17, TEXT);
        slider(c, TEMPO_X, TEMPO_Y, TEMPO_W, (p.tempo() - Pattern.MIN_BPM) / (float) (Pattern.MAX_BPM - Pattern.MIN_BPM), 0, HIT);
        for (int sheet = 0; sheet < sheets; ++sheet)
            deckTab(c, owner.planeName(owner.sheetAt(sheet), owner.group), panelColumnX(sheet, sheets),
                panelColumnWidth(sheets), 176, 191, owner.sheetAt(sheet) == plane);
        for (int lane = 0; lane < Pattern.GROUPS; ++lane) {
            int y = QUANTIZE_Y + QUANTIZE_STEP * lane;
            text(c, Pattern.PADS[lane], DECK_LEFT, y + 32, 17, COLORS[lane]);
            for (int division = 0; division < QUANTIZE_LABELS.length; ++division)
                deckTab(c, QUANTIZE_LABELS[division], QUANTIZE_X + division * QUANTIZE_COL, QUANTIZE_COL - 6,
                    y + 31, y + QUANTIZE_H, p.quantize(plane, lane) == division);
            int rate = headRateIndex(p.rate(plane, lane));
            int shown = inlineSlider(c, RATE_X, y, RATE_W, y + 28, 0, HEAD_RATE_ORDER.length - 1, rate);
            String rateText = HEAD_RATE_LABELS[shown];
            text(c, "RATE  " + rateText.substring(0, rateText.indexOf(' ')), 649, y + 32, 14, TEXT);
        }
    }

    private boolean touchUpperTiming(MotionEvent event) {
        if (touchTempo(event) || touchInlineNumber(event, this::upperTimingRateAt)) return true;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            downY = event.getY();
        }
        if (event.getActionMasked() != MotionEvent.ACTION_UP) return true;
        float dx = event.getX() - downX, dy = event.getY() - downY;
        if (dx * dx + dy * dy > touchSlopSquared) return true;
        float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
        if (wideBack(x, y)) {
            owner.closeTimingEditor();
        } else if (y >= 151 && y < 191 && x >= DECK_LEFT && x < panelRight()) {
            owner.selectTimingPlane(panelColumnAt(x, owner.sheetCount()));
        } else if (y >= QUANTIZE_Y && y < QUANTIZE_Y + Pattern.GROUPS * QUANTIZE_STEP) {
            int row = (int) (y - QUANTIZE_Y), lane = row / QUANTIZE_STEP;
            if (row % QUANTIZE_STEP < QUANTIZE_H && x >= QUANTIZE_X && x < QUANTIZE_X + QUANTIZE_COL * QUANTIZE_LABELS.length) {
                int division = (int) (x - QUANTIZE_X) / QUANTIZE_COL;
                if (owner.pattern.quantize(owner.timingPlane, lane) != division) {
                    owner.pattern.setQuantize(owner.timingPlane, lane, division);
                    owner.edited();
                }
            }
        }
        return true;
    }

    private InlineNumber upperTimingRateAt(float x, float y) {
        if (x < RATE_X || x >= RATE_X + RATE_W || y < QUANTIZE_Y || y >= QUANTIZE_Y + Pattern.GROUPS * QUANTIZE_STEP)
            return null;
        int row = (int) (y - QUANTIZE_Y), lane = row / QUANTIZE_STEP, plane = owner.timingPlane;
        if (row % QUANTIZE_STEP >= QUANTIZE_H) return null;
        Pattern p = owner.pattern;
        int top = QUANTIZE_Y + lane * QUANTIZE_STEP;
        return new InlineNumber(RATE_X, top, RATE_W, 0, HEAD_RATE_ORDER.length - 1,
            headRateIndex(p.rate(plane, lane)), index -> {
                if (!owner.upperTimingPanel() || owner.pattern != p || owner.timingPlane != plane) return;
                p.setRate(plane, lane, HEAD_RATE_ORDER[index]);
                owner.edited();
            }).resetTo(p, 0x1000 + 4 * plane + lane, headRateIndex(plane == Pattern.MICROTIME ? 1 : 0));
    }

    private void drawClockBpm(Canvas c, String label, int bpm, int column, int count) {
        int x = columnX(column, count), width = columnWidth(count);
        fill(c, x, CLOCK_BPM_Y, width, CLOCK_BPM_HEIGHT, tempoPointer >= 0 ? PANEL : DECK_PLOT_BG);
        centered(c, caps(label), x, CLOCK_BPM_Y + 25, width, 14, DIM);
        centered(c, Integer.toString(bpm), x, CLOCK_BPM_Y + 69, width, 40, HIT);
    }

    private void drawWarpTargets(Canvas c) {
        if (owner.song.active()) return;
        boolean bypassed = (owner.pattern.warpBypass & 1 << owner.group) != 0;
        int width = panelColumnWidth(3);
        drawWarpChoice(c, "Pattern warp", owner.song.workingWarpLabel(0), panelColumnX(0, 3), WARP_TARGET_Y,
                width, WARP_TARGET_HEIGHT, true, DIM);
        drawWarpChoice(c, "Lane " + Pattern.PADS[owner.group] + " warp", owner.song.workingWarpLabel(owner.group + 1),
                panelColumnX(1, 3), WARP_TARGET_Y, width, WARP_TARGET_HEIGHT, true, COLORS[owner.group]);
        toggleFace(c, "Lane bypass", panelColumnX(2, 3), WARP_TARGET_Y, width, WARP_TARGET_HEIGHT, bypassed, HIT);
    }

    void leaveWarpEditor() { warpSketch.cancel(); pressedWarpTab = -1; }

    private boolean touchUpperWarps(MotionEvent event) {
        float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
        boolean readOnly = owner.song.active();
        if (readOnly) warpSketch.cancel();
        if (!readOnly && warpParameters && touchInlineNumber(event, this::warpNumberAt)) return true;
        if (!readOnly && warpSketch.drawing()) return warpSketch.touch(event);
        int action = event.getActionMasked();
        int tab = surfaceTabAt(x, y, WARP_VIEWS.length);
        if (action == MotionEvent.ACTION_DOWN) pressedWarpTab = readOnly ? -1 : tab;
        if (pressedWarpTab >= 0) {
            if (action == MotionEvent.ACTION_UP && !readOnly && pressedWarpTab == tab) {
                warpParameters = tab == 1;
                invalidate();
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN)
                pressedWarpTab = -1;
            return true;
        }
        if (!readOnly && !warpParameters) return warpSketch.touch(event);
        if (event.getActionMasked() != MotionEvent.ACTION_UP) return true;
        if (x < DECK_LEFT || x >= panelRight()) return true;
        if (y >= WARP_TARGET_Y && y < WARP_TARGET_Y + WARP_TARGET_HEIGHT && !owner.song.active()) {
            switch (warpColumnAt(x, 3)) {
                case 0: owner.song.choosePatternWarp(); break;
                case 1: owner.song.chooseHeadWarp(owner.group); break;
                case 2: owner.pattern.warpBypass ^= 1 << owner.group; owner.edited(); break;
            }
        } else tapWarps(owner.song, x, y);
        return true;
    }

    private void drawWarps(Canvas c, SongDesk desk) {
        SongWarps shape = desk.shownWarp();
        int pass = desk.warpPass;
        int ticks = shape == null ? Pattern.PPQN * 4 : shape.cycleTicks(desk.warpReferencePattern());
        if (!desk.active()) {
            deckAction(c, "Library", panelColumnX(0, 3), WARP_ACTION_Y, panelColumnWidth(3), ROW_HEIGHT, false, TEXT);
            deckAction(c, "Save warp", panelColumnX(1, 3), WARP_ACTION_Y, panelColumnWidth(3), ROW_HEIGHT, false, TEXT);
            drawWarpChoice(c, "Cycle", shape.shortCycle(), panelColumnX(2, 3), WARP_ACTION_Y, panelColumnWidth(3), ROW_HEIGHT, true, DIM);
            text(c, crop(desk.shownWarpLabel(), 31), DECK_LEFT, 196, 13, DIM);
        } else {
            text(c, crop(desk.shownWarpLabel(), 42), 24, 158, 20, HIT);
            if (shape != null) text(c, "CYCLE  ·  " + shape.shortCycle(), 24, 190, 13, DIM);
        }
        drawWarpGraph(c, shape, pass, ticks, desk.active());
        if (shape != null && shape.followsHead()) {
            String span = String.format(java.util.Locale.ROOT, "%.2f BEATS", ticks / (double) Pattern.PPQN);
            text(c, span, 34, WARP_PLOT_Y + 18, 12, TEXT);
        }
        if (shape != null) {
            for (int i = 0; i < SongWarps.PASSES; ++i)
                warpPassTab(c, shape, i, pass, panelColumnX(i, SongWarps.PASSES), panelColumnWidth(SongWarps.PASSES),
                    WARP_PASS_Y + 34, WARP_PASS_Y + ROW_HEIGHT);
            for (int i = 0; i < WARP_FIELDS.length; ++i)
                drawWarpField(c, shape, pass, WARP_FIELDS[i], i, WARP_FIELD_Y, desk.active());
            int type = shape.value(pass, SongWarps.TYPE);
            if (type != SongWarps.BYPASS) {
                drawWarpField(c, shape, pass, SongWarps.REPEAT, 0, WARP_DETAIL_Y, desk.active());
                if (type == SongWarps.DRAWN) {
                    for (int i = 0; i < SongWarps.POINTS; i++)
                        drawWarpField(c, shape, pass, SongWarps.FIRST_POINT + i, i + 1, WARP_DETAIL_Y, desk.active());
                } else drawWarpField(c, shape, pass, type == SongWarps.CURVE ? SongWarps.SHAPE : SongWarps.GRID,
                    1, WARP_DETAIL_Y, desk.active());
                if (type == SongWarps.EUCLID)
                    drawWarpField(c, shape, pass, SongWarps.PULSES, 2, WARP_DETAIL_Y, desk.active());
            }
        }
    }

    void warpPassTab(Canvas c, SongWarps shape, int index, int selected, int x, int width, int baseline, int bottom) {
        String label = (index + 1) + "  " + SongWarps.TYPES[shape.value(index, SongWarps.TYPE)];
        int labelWidth = Math.min(width, 120);
        deckTab(c, label, x + (width - labelWidth) / 2, labelWidth, baseline, bottom, index == selected);
    }

    private void drawWarpChoice(Canvas c, String label, String value, int x, int y, int width, int height, boolean editable, int labelInk) {
        if (editable) controlSurface(c, x, y, width, height, false, false);
        int labelY = height < ROW_HEIGHT ? 14 : 18;
        int valueY = height < ROW_HEIGHT ? 32 : 40;
        fittedText(c, caps(label), x + NUMBER_INSET, y + labelY, 13, width - 2 * NUMBER_INSET, labelInk);
        fittedText(c, caps(value), x + NUMBER_INSET, y + valueY, 17, width - 2 * NUMBER_INSET - 16, editable ? TEXT : DIM);
        if (editable) text(c, "▾", x + width - NUMBER_INSET - 10, y + valueY, 14, DIM);
    }

    private void drawWarpField(Canvas c, SongWarps shape, int pass, int field, int column, int y, boolean playing) {
        int x = panelColumnX(column, 4), width = panelColumnWidth(4);
        int value = shape.value(pass, field);
        if (playing || field == SongWarps.TYPE) {
            drawWarpChoice(c, SongWarps.FIELDS[field], SongWarps.format(field, value), x, y, width, ROW_HEIGHT, !playing, DIM);
            return;
        }
        controlSurface(c, x, y, width, ROW_HEIGHT, false, false);
        value = shownInlineValue(x, y, value);
        int left = x + NUMBER_INSET, track = width - 2 * NUMBER_INSET;
        int min = shape.min(pass, field), max = shape.max(pass, field);
        float handle = max > min ? track * (value - min) / (float) (max - min) : 0;
        fieldTextPair(c, caps(SongWarps.FIELDS[field]), caps(SongWarps.format(field, value)),
                left, y + 23, track, 13, 15);
        int railY = y + ROW_HEIGHT - 12;
        fill(c, left, railY, track, 1, LINE);
        fill(c, left, railY, handle, 1, HIT);
        fill(c, left + handle - 1, railY - 4, 2, 9, HIT);
    }

    private void drawWarpGraph(Canvas c, SongWarps shape, int pass, int period, boolean playing) {
        int left = DECK_LEFT, width = panelSpan() - 6, bottom = WARP_PLOT_Y + WARP_PLOT_HEIGHT;
        fill(c, left, bottom, width, 1, LINE);
        if (shape != null && shape.value(pass, SongWarps.TYPE) != SongWarps.BYPASS) {
            float start = left + shape.value(pass, SongWarps.FROM) * width / 100f;
            float end = left + shape.value(pass, SongWarps.TO) * width / 100f;
            fill(c, start, WARP_PLOT_Y, end - start, 1, DIM);
            fill(c, start, WARP_PLOT_Y, 1, 5, DIM);
            fill(c, end - 1, WARP_PLOT_Y, 1, 5, DIM);
        }
        int beatStride = Pattern.PPQN;
        while (period / beatStride > width / 36) beatStride *= 2;
        for (int beat = beatStride; beat < period; beat += beatStride)
            fill(c, left + (float) beat * width / period, WARP_PLOT_Y, 1, WARP_PLOT_HEIGHT, PLOT_GUIDE);
        paint.setColor(PLOT_REFERENCE);
        paint.setStrokeWidth(.8f);
        c.drawLine(left, bottom, left + width, WARP_PLOT_Y, paint);
        int[] offsets = shape == null ? null : shape.offsets(period);
        if (offsets != null && offsets.length > 0) {
            int ticks = offsets.length - 1, stride = Math.max(1, ticks / 256);
            warpTrace.rewind();
            warpTrace.moveTo(left, bottom);
            for (int i = stride; i < ticks; i += stride)
                warpTrace.lineTo(left + i * (float) width / ticks,
                    bottom - offsets[i] * (float) WARP_PLOT_HEIGHT / offsets[ticks]);
            warpTrace.lineTo(left + width, WARP_PLOT_Y);
            paint.setColor(HIT);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.35f);
            c.drawPath(warpTrace, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        long tick = playing ? owner.readout[Pattern.DISPLAY_WARP] : (owner.readout[0] & 0xffffffffL) - 1;
        if (owner.audio.playing && tick >= 0) {
            fill(c, left + (tick % period) * width / (float) period, WARP_PLOT_Y, 1.5f, WARP_PLOT_HEIGHT, TEXT);
        }
    }

    private void tapProject(float x, float y) {
        SongDesk desk = owner.song;
        if (y >= TAB_BOTTOM && y < DECK_HEAD_BOTTOM) {
            int section = columnAt(x, SCENE_VIEWS.length);
            if (section == SongDesk.SONG + 1) { owner.openChains(); return; }
            if (desk.active()) return;
            owner.sceneLibrary = section == 0;
            if (section > 0) desk.selectView(section - 1);
            owner.invalidateControls();
            return;
        }
        if (owner.sceneLibrary) {
            if (rowAt(y, SECOND_ROW)) {
                if (columnAt(x, 2) == 0) owner.chooseBankScene();
                else owner.saveBankScene();
            }
            return;
        }
    }

    private void tapTimingDesk(float x, float y) {
        SongDesk desk = owner.song;
        if (y >= TAB_BOTTOM && y < DECK_HEAD_BOTTOM && !owner.timingMidi) {
            int tab = columnAt(x, TIMING_VIEWS.length);
            if (tab == 0 && !desk.active()) {
                owner.openTimingEditor();
                return;
            }
            owner.timingWarps = tab == 1;
            owner.timingMidi = tab == 2;
            owner.invalidateControls();
        } else if (owner.timingMidi) {
            if (rowAt(y, FIRST_ROW)) {
                if (columnAt(x, 2) == 0) owner.midiMap.open();
                else owner.chooseMidiPort();
            }
        } else if (owner.timingWarps) {
            tapWarps(desk, x, y);
        } else if (!desk.active()) {
            if (bpmRow(y)) {
                int column = columnAt(x, 3);
                if (column != 1) owner.setProjectTempo(owner.pattern.tempo() + column - 1, false);
            } else if (rowAt(y, CLOCK_WARP_Y)) {
                if (columnAt(x, 2) == 0) desk.choosePatternWarp();
                else desk.chooseGlobalWarp();
            }
        }
    }

    private static boolean bpmRow(float y) { return y >= CLOCK_BPM_Y && y < CLOCK_BPM_Y + CLOCK_BPM_HEIGHT; }

    private final BoxTouch tempoTaps = new BoxTouch(this);
    private boolean touchTempo(MotionEvent event) {
        if (event.getActionMasked() != MotionEvent.ACTION_DOWN) return tempoTaps.event(event);
        if (owner.page != TrkrActivity.TIMING || owner.timingMidi || owner.timingWarps || owner.song.active()) return false;
        float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
        if (upper ? !numberAt(x, y, DECK_LEFT, TEMPO_Y - 23, panelSpan(), 46)
                : !bpmRow(y) || x < columnX(1, 3) || x >= columnX(1, 3) + columnWidth(3)) {
            tempoTaps.clear();
            return false;
        }
        Pattern p = owner.pattern;
        tempoTaps.begin(event, p, 0, () -> owner.pattern == p && owner.page == TrkrActivity.TIMING
                && !owner.timingMidi && !owner.timingWarps && !owner.song.active(),
            () -> owner.setProjectTempo(Pattern.DEFAULT_BPM, false), this::editTempoTouch);
        return true;
    }

    private boolean editTempoTouch(MotionEvent event) {
        int action = event.getActionMasked();
        boolean clock = owner.page == TrkrActivity.TIMING && !owner.timingMidi && !owner.timingWarps && !owner.song.active();
        if (action == MotionEvent.ACTION_DOWN) {
            if (!clock) return false;
            float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
            if (upper ? !numberAt(x, y, DECK_LEFT, TEMPO_Y - 23, panelSpan(), 46)
                    : !bpmRow(y) || x < columnX(1, 3) || x >= columnX(1, 3) + columnWidth(3)) return false;
            tempoPointer = event.getPointerId(0);
            tempoPattern = owner.pattern;
            startBpm = tempoPattern.tempo();
            tempoX = event.getX();
            tempoY = event.getY();
            tempoDragging = false;
            invalidate();
            return true;
        }
        if (tempoPointer < 0) return false;
        int index = event.findPointerIndex(tempoPointer);
        if (action == MotionEvent.ACTION_CANCEL || index < 0 || !clock || tempoPattern != owner.pattern) {
            finishTempo();
            return true;
        }
        boolean released = action == MotionEvent.ACTION_UP
            || action == MotionEvent.ACTION_POINTER_UP && index == event.getActionIndex();
        if (action != MotionEvent.ACTION_MOVE && !released) return true;
        float dx = event.getX(index) - tempoX, dy = tempoY - event.getY(index);
        if (!tempoDragging && dx * dx + dy * dy > touchSlopSquared) {
            tempoDragging = true;
            tempoVertical = Math.abs(dy) > Math.abs(dx);
        }
        if (tempoDragging) {
            float travel = (tempoVertical ? dy : dx) / scale;
            float distance = Math.abs(travel);
            float extra = Math.max(0f, distance - BPM_ACCELERATION_START);
            float change = distance / BPM_FINE_DISTANCE + extra * extra / BPM_ACCELERATION_DISTANCE;
            owner.setProjectTempo(startBpm + Math.round(Math.copySign(change, travel)), true);
        }
        if (released) {
            float x = (event.getX(index) - x0) / scale;
            if (upper && !tempoDragging && x >= TEMPO_X && x <= TEMPO_X + TEMPO_W) {
                int value = Pattern.MIN_BPM + Math.round((x - TEMPO_X) / TEMPO_W * (Pattern.MAX_BPM - Pattern.MIN_BPM));
                owner.setProjectTempo(value, true);
            }
            finishTempo();
        }
        return true;
    }

    void finishTempo() {
        if (tempoPointer < 0) return;
        tempoPointer = -1;
        if (tempoPattern == owner.pattern && tempoPattern.tempo() != startBpm) owner.edited();
        else invalidate();
        tempoPattern = null;
    }

    private int warpColumnAt(float x, int count) {
        if (x < DECK_LEFT || x >= panelRight()) return -1;
        int column = panelColumnAt(x, count);
        return x < panelColumnX(column, count) + panelColumnWidth(count) ? column : -1;
    }

    private void tapWarps(SongDesk desk, float x, float y) {
        int column = warpColumnAt(x, 4);
        if (rowAt(y, WARP_PASS_Y)) {
            int pass = warpColumnAt(x, SongWarps.PASSES);
            if (pass < 0) return;
            desk.warpPass = pass;
            owner.invalidateControls();
        } else if (!desk.active()) {
            if (rowAt(y, WARP_ACTION_Y)) {
                int action = warpColumnAt(x, 3);
                if (action == 0) desk.openWarpLibrary();
                else if (action == 1) desk.saveWarp();
                else if (action == 2) desk.chooseWarpCycle();
            } else if (rowAt(y, WARP_FIELD_Y) && column == 0) desk.chooseWarpType();
        }
    }



    private void drawMixerControls(Canvas c) {
        if (mixerEffectsPage()) {
            for (int i = 0; i < EFFECT_PAGES.length; ++i) {
                int x = columnX(i, EFFECT_PAGES.length), width = columnWidth(EFFECT_PAGES.length);
                boolean active = mixer.effect == i;
                if (active && mixerFocused(MIX_PAGES_FOCUS))
                    controlSurface(c, x - 2, FX_BUTTONS_Y - 2, width + 4, FX_BUTTONS_HEIGHT + 4, true, false);
                deckTab(c, MixEffects.NAMES[EFFECT_PAGES[i]], x, width, FX_BUTTONS_Y + FX_BUTTONS_HEIGHT / 2 + 6,
                        FX_BUTTONS_Y + FX_BUTTONS_HEIGHT, active);
            }
        }
        TrkrAudio.Output profile = owner.audio.outputProfile();
        int y = outputY();
        String level = TrkrActivity.outputDbLabel(owner.audio.masterDb());
        deckAction(c, "Output  " + level, DECK_LEFT, y, OUTPUT_WIDTH, OUTPUT_HEIGHT, mixerFocused(MIX_MASTER_FOCUS), TEXT);
        if (!owner.upperMixerPanel())
            drawCompactBack(c, y);
        String route = profile.label + "  ·  " + TrkrActivity.outputRateLabel(owner.audio.sampleRate());
        fittedText(c, caps(route), 258, y + 40, 13, (owner.upperMixerPanel() ? DECK_RIGHT : COMPACT_BACK_X) - 270, TEXT);
        int rms = (int) owner.readout[Pattern.DISPLAY_RMS], peak = (int) owner.readout[Pattern.DISPLAY_PEAK];
        text(c, "PEAK " + dbFs(peak), 258, y + 20, 12, DIM);
        text(c, "RMS  " + dbFs(rms), 368, y + 20, 12, DIM);
    }

    private int outputY() { return mixerEffectsPage() ? 175 : OUTPUT_Y; }

    private boolean bankStripVisible() { return upper && mixer.view == LEVELS_TAB; }
    private static int levelStripX(int index) {
        float laneWidth = (WIDE_RIGHT - WIDE_LEFT - WIDE_GAP * Pattern.GROUPS) / (Pattern.GROUPS + .85f);
        return WIDE_LEFT + Math.round(index * (laneWidth + WIDE_GAP));
    }
    private int stripX(int strip) {
        if (bankStripVisible()) return levelStripX(strip);
        return upper ? wideColumnX(strip, Pattern.GROUPS) : DECK_LEFT + strip * MIX_STRIDE;
    }
    private int stripWidth(int strip) {
        if (bankStripVisible()) return (strip == Pattern.GROUPS ? WIDE_RIGHT : levelStripX(strip + 1) - WIDE_GAP) - stripX(strip);
        return upper ? wideColumnWidth(strip, Pattern.GROUPS) : MIX_WIDTH;
    }
    private int stripTop() { return upper ? 77 : MIX_STRIP_TOP; }
    private int panTop() { return upper ? 144 : PAN_TOP; }
    private int panBottom() { return upper ? 249 : PAN_BOTTOM; }
    private int faderTop() { return upper ? 281 : LEVEL_TOP; }
    private int faderBottom() { return upper ? 416 : LEVEL_BOTTOM; }
    private int mixButtonsTop() { return upper ? 459 : MIX_BUTTON_TOP; }
    private float sendRowTop(int row) {
        if (!upper) return SEND_TOP + row * SEND_STRIDE;
        // Divide the strip below the heading as Android's weighted rows do, in display pixels.
        int rows = MixEffects.SEND_ORDER.length;
        int start = 283, height = 2 * MIX_STRIP_END - 18 - start;
        return .5f * (start + row * (height / rows) + Math.max(0, row - (rows - height % rows)));
    }

    private float sendRowHeight(int row) {
        return upper ? sendRowTop(row + 1) - sendRowTop(row) : SEND_HEIGHT;
    }

    private void drawMixerContents(Canvas c, Pattern p) {
        if (mixer.view == SENDS_TAB) { drawSends(c, p); return; }
        if (mixerEffectsPage()) { drawEffects(c, p); return; }
        for (int g = 0; g < Pattern.GROUPS; ++g) {
            int x = stripX(g), width = stripWidth(g);
            boolean active = p.internal(g);
            int color = COLORS[g];
            int level = p.level(g), pan = p.pan(g);
            boolean focused = active && mixerFocused(MIX_FIELDS_FOCUS) && g == owner.group;
            boolean levelFocus = focused && mixer.field == LEVEL_FOCUS;
            boolean panFocus = focused && mixer.field == PAN_FOCUS;
            boolean switchFocus = focused && mixer.field == MUTE_SOLO_FOCUS;
            if (upper) drawMixerStrip(c, x, width, stripTop(), false);
            mixerHeading(c, p, g);
            if (!active) {
                centered(c, "MIDI ONLY", x, panTop() + 32, width, 14, DIM);
                continue;
            }
            if (!upper) controlSurface(c, x, panTop(), width, panBottom() - panTop(), panFocus, mixer.adjusting);
            String balance = pan < 0 ? -pan + "L" : pan > 0 ? pan + "R" : "C";
            centered(c, "PAN", x, panTop() + (upper ? 17 : 20), width, upper ? 13 : 14, DIM);
            drawMixerKnob(c, x + width / 2, (panTop() + panBottom()) * .5f + (upper ? 2 : 0),
                upper ? 24 : 19, (pan + 100) / 200f, true, color, panFocus && !upper);
            centered(c, balance, x, panBottom() - (upper ? 9 : 8), width, upper ? 13 : 14, TEXT);
            if (upper && panFocus) mixerFocusOutline(c, x + 7, panTop(), width - 14, panBottom() - panTop());
            if (!upper) controlSurface(c, x, panBottom() + 6, width, faderBottom() - panBottom() + 12, levelFocus, mixer.adjusting);
            centered(c, upper ? "LEVEL" : "LEVEL  " + level + "%", x, faderTop() - (upper ? 14 : 9), width, upper ? 13 : 14, DIM);
            drawFader(c, x + width / 2, faderTop(), faderBottom(), level, color, levelFocus && !upper);
            if (upper) centered(c, level + "%", x, faderBottom() + 28, width, 13, TEXT);
            if (upper && levelFocus) mixerFocusOutline(c, x + 7, panBottom(), width - 14, mixButtonsTop() - panBottom() - WIDE_GAP);
            for (int button = 0; button < 2; ++button) {
                boolean solo = button == 1;
                int ink = solo ? HIT : 0xffffa89b;
                drawMixerSwitch(c, solo ? "S" : "M", switchX(g, solo), switchWidth(g, solo), mixButtonsTop(),
                    solo ? p.soloed(g) : p.muted(g), switchFocus && mixer.solo == solo, ink);
            }
        }
        if (bankStripVisible()) {
            int x = stripX(Pattern.GROUPS), width = stripWidth(Pattern.GROUPS);
            TrkrBanks.Slot bank = owner.banks.slots[owner.banks.selected];
            drawMixerStrip(c, x, width, stripTop(), true);
            centered(c, "BANK " + TrkrBanks.letter(bank.index), x, 109, width, 17, TEXT);
            centered(c, "OUTPUT", x, 135, width, 13, DIM);
            fill(c, x + 7, 140.5f, width - 14, 1, LINE);
            centered(c, "LEVEL", x, 162, width, 13, DIM);
            boolean focus = mixerFocused(MIX_BANK_FOCUS);
            drawFader(c, x + width / 2, MIX_BANK_RAIL_TOP, MIX_BANK_RAIL_BOTTOM, bank.level, HIT, false);
            centered(c, bank.level + "%", x, 504, width, 13, TEXT);
            if (focus) mixerFocusOutline(c, x + 7, panTop(), width - 14, MIX_STRIP_END - 9 - panTop());
        }
    }

    private int switchX(int strip, boolean solo) {
        int inset = upper ? 7 : 0;
        return stripX(strip) + inset + (solo ? switchWidth(strip, false) + WIDE_GAP : 0);
    }

    private int switchWidth(int strip, boolean solo) {
        int space = stripWidth(strip) - (upper ? 14 : 0) - WIDE_GAP;
        return solo ? space - space / 2 : space / 2;
    }

    private void drawFader(Canvas c, int center, int top, int bottom, int level, int accent, boolean focused) {
        int y = bottom - Math.round(level * (bottom - top) / 100f);
        for (int tick = 0; tick <= 10; ++tick) {
            float mark = top + (bottom - top) * tick / 10f;
            float reach = tick % 5 == 0 ? 13 : 6.5f;
            fill(c, center - reach, mark, 2 * reach, .75f, LINE);
        }
        fill(c, center - .6f, top, 1.2f, bottom - top, LINE);
        fill(c, center - .8f, y, 1.6f, bottom - y, accent);
        fill(c, center - 13, y - 1.4f, 26, 2.8f, focused ? HIT : TEXT);
    }

    private void drawMixerKnob(Canvas c, float x, float y, float radius, float fraction, boolean bipolar, int accent, boolean focused) {
        float start = 140, sweep = 260;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1);
        paint.setColor(LINE);
        c.drawArc(x - radius, y - radius, x + radius, y + radius, start, sweep, false, paint);
        float zero = start + (bipolar ? sweep / 2 : 0);
        float angle = start + sweep * fraction;
        paint.setColor(accent);
        paint.setStrokeWidth(1.4f);
        c.drawArc(x - radius, y - radius, x + radius, y + radius, Math.min(zero, angle),
            Math.abs(angle - zero), false, paint);
        paint.setStyle(Paint.Style.FILL);
        double radians = Math.toRadians(angle);
        float dx = (float) Math.cos(radians), dy = (float) Math.sin(radians);
        paint.setColor(focused ? HIT : accent);
        paint.setStrokeWidth(1.5f);
        c.drawLine(x + dx * radius * .36f, y + dy * radius * .36f,
            x + dx * radius * .85f, y + dy * radius * .85f, paint);
    }

    private void drawMixerSwitch(Canvas c, String label, int x, int width, float top, boolean active, boolean focused, int accent) {
        float height = upper ? 47.5f : ROW_HEIGHT;
        toggleFace(c, label, x, top, width, height, active, accent);
        if (focused) mixerFocusOutline(c, x, top, width, height);
    }

    private void mixerFocusOutline(Canvas c, float x, float y, float width, float height) {
        boolean editing = owner.bankMixer ? bankAdjusting : mixer.adjusting;
        int alpha = editing ? 0x20 : 0x0c;
        float stroke = editing ? 1.8f : 1.15f;
        fill(c, x, y, width, height, (alpha << 24) | (HIT & 0x00ffffff));
        float inset = stroke * .5f;
        box(c, x + inset, y + inset, width - stroke, height - stroke, HIT, stroke);
    }

    private void mixerHeading(Canvas c, Pattern p, int g) {
        int x = stripX(g), width = stripWidth(g);
        if (upper) {
            String bank = TrkrBanks.letter(owner.banks.selected) + ":";
            paint.setTextSize(17);
            float prefix = paint.measureText(bank);
            float left = x + (width - prefix - paint.measureText(Pattern.PADS[g])) / 2;
            text(c, bank, left, 109, 17, DIM);
            text(c, Pattern.PADS[g], left + prefix, 109, 17, COLORS[g]);
            centered(c, Pattern.MODELS[p.group(g, 0)], x, 135, width, 13, DIM);
            fill(c, x + 7, 140.5f, width - 14, 1, LINE);
        } else {
            fill(c, x, stripTop(), width, owner.group == g ? 2 : 1, owner.group == g ? COLORS[g] : LINE);
            int baseline = stripTop() + 24;
            text(c, Pattern.PADS[g], x + 4, baseline, 15, COLORS[g]);
            int inset = 4 + Math.round(paint.measureText(Pattern.PADS[g] + "  "));
            fittedText(c, Pattern.MODELS[p.group(g, 0)], x + inset, baseline, 15, width - inset - 4,
                p.heardInMix(g) ? TEXT : DIM);
        }
    }

    private void drawSends(Canvas c, Pattern pattern) {
        for (int g = 0; g < Pattern.GROUPS; ++g) {
            int x = stripX(g), width = stripWidth(g);
            boolean enabled = pattern.internal(g);
            int color = COLORS[g];
            if (upper) drawMixerStrip(c, x, width, stripTop(), false);
            mixerHeading(c, pattern, g);
            if (!enabled) {
                centered(c, "MIDI ONLY", x, sendRowTop(0) + 32, width, 14, DIM);
                continue;
            }
            for (int row = 0; row < MixEffects.SEND_ORDER.length; ++row) {
                float y = sendRowTop(row), height = sendRowHeight(row);
                int value = pattern.send(g, MixEffects.SEND_ORDER[row]);
                boolean focused = mixerFocused(MIX_FIELDS_FOCUS) && g == owner.group && row == mixer.field;
                if (!upper) controlSurface(c, x, (int) y, width, SEND_HEIGHT, focused, mixer.adjusting);
                else if (focused) mixerFocusOutline(c, x + 7, y, width - 14, height);
                centered(c, MixEffects.SEND_LABELS[row], x, y + (upper ? 17.5f : 14), width, upper ? 12.5f : 12, DIM);
                float radius = upper ? Math.min((width - 14) * .3f, (height - 50.5f) * .44f) : 10;
                drawMixerKnob(c, x + width * .5f, y + height * .5f + (upper ? 1.75f : 0), radius, value / 100f, false, color, focused);
                centered(c, value + "%", x, y + height - (upper ? 9 : 3), width, upper ? 12.5f : 12, TEXT);
            }
        }
    }

    private void drawEffects(Canvas c, Pattern pattern) {
        if (highPassPage()) {
            drawHighPass(c, owner.audio.outputHighPass(owner.audio.outputProfile()));
            return;
        }
        if (upper) text(c, currentEffect() == MixEffects.PRIORITY ? "Raise DUCK KEY on Sends for lanes that should drive ducking."
                : "Set each lane's send on the Sends page.", WIDE_LEFT, 98, 13, DIM);
        for (int i = 0; i < mixFieldCount(); ++i) {
            int field = mixField(i);
            int value = owner.mixValue(pattern, field);
            int x = effectX(i % effectColumns()), y = effectY(i);
            int height = effectHeight(), width = effectWidth();
            boolean enabled = effectEnabled(pattern, field);
            boolean focused = enabled && i == mixer.field && mixerFocused(MIX_FIELDS_FOCUS);
            int accent = mixerAccent(focused);
            controlSurface(c, x, y, width, height, focused, mixer.adjusting);
            text(c, MixEffects.LABELS[field], x + EFFECT_TRACK_INSET, y + (upper ? 26 : 17), 14, DIM);
            String readout = enabled ? MixEffects.label(field, value) : "—";
            int baseline = y + (upper ? height / 2 : 40);
            text(c, readout, x + EFFECT_TRACK_INSET, baseline, 20, enabled ? TEXT : DIM);
            if (MixEffects.cycles(field)) text(c, "▾", x + width - 28, baseline, 17, accent);
            else if (enabled) slider(c, x + EFFECT_TRACK_INSET, effectTrackY(i), effectTrackWidth(),
                MixEffects.sliderPosition(field, value), 0, accent);
        }
        if (upper) {
            deckAction(c, "Play / Pause", wideColumnX(0, 2), 468, wideColumnWidth(0, 2), 48, false, TEXT);
            boolean enabled = effectEnabled(pattern, mixField(Math.min(mixer.field, mixFieldCount() - 1)));
            deckAction(c, "Reset", wideColumnX(1, 2), 468, wideColumnWidth(1, 2), 48, false, enabled ? TEXT : DIM);
        }
        if (currentEffect() == MixEffects.PRIORITY) {
            int reduction = (int) owner.readout[Pattern.DISPLAY_DUCK];
            String amount = reduction / 10 + "." + reduction % 10 + " dB";
            text(c, "GAIN REDUCTION  " + amount, DECK_LEFT, upper ? 452 : 467, 12, reduction > 0 ? HIT : DIM);
        }
    }

    private void drawHighPass(Canvas c, int cutoff) {
        int x = DECK_LEFT + 42, y = upper ? 91 : EFFECT_TOP + 18;
        int w = panelSpan() - 58, h = upper ? 303 : 113;
        fill(c, x, y, w, h, DECK_PLOT_BG);
        for (int i = 0; i <= 4; ++i) {
            int py = y + h * i / 4;
            fill(c, x, py, w, 1, LINE);
            rightText(c, i == 0 ? "0" : "−" + i * 12, x - 8, py + 4, 12, DIM);
        }
        for (int i = 0; i < HIGH_PASS_PLOT_HZ.length; ++i) {
            float px = x + highPassFrequencyPosition(HIGH_PASS_PLOT_HZ[i]) * w;
            fill(c, px, y, 1, h, LINE);
            centered(c, HIGH_PASS_PLOT_LABEL[i], px - 18, y + h + 19, 36, 12, DIM);
        }
        if (cutoff > 0) {
            float px = x + highPassFrequencyPosition(cutoff) * w;
            fill(c, px, y, 1, h, DIM);
        }
        highPassTrace.rewind();
        for (int i = 0; i <= 90; ++i) {
            double position = i / 90.;
            double hz = 10 * Math.pow(100, position);
            double ratio = cutoff / hz;
            double square = ratio * ratio;
            float atten = (float) (10 * Math.log10(1 + square * square));
            float px = x + (float) (position * w), py = y + 1 + h * Math.min(48, atten) / 48f;
            if (i == 0) highPassTrace.moveTo(px, py);
            else highPassTrace.lineTo(px, py);
        }
        paint.setColor(cutoff > 0 ? HIT : DIM);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2);
        c.drawPath(highPassTrace, paint);
        paint.setStyle(Paint.Style.FILL);

        boolean focused = mixerFocused(MIX_FIELDS_FOCUS);
        int controlY = highPassControlY(), width = highPassTrackWidth();
        controlSurface(c, DECK_LEFT, controlY, panelSpan() - 6, highPassControlBottom() - controlY, focused, mixer.adjusting);
        text(c, "CUTOFF", HIGH_PASS_TRACK_X, controlY + 22, 14, DIM);
        text(c, cutoff == 0 ? "OFF" : cutoff + " HZ", HIGH_PASS_TRACK_X + 86, controlY + 23, 19, TEXT);
        rightText(c, "12 DB/OCT", HIGH_PASS_TRACK_X + width, controlY + 22, 13, DIM);
        float position = cutoff == 0 ? 0 : HIGH_PASS_OFF + (1 - HIGH_PASS_OFF)
            * (float) (Math.log((double) cutoff / TrkrAudio.MIN_HIGH_PASS_HZ)
                / Math.log((double) TrkrAudio.MAX_HIGH_PASS_HZ / TrkrAudio.MIN_HIGH_PASS_HZ));
        slider(c, HIGH_PASS_TRACK_X, controlY + 48, width, position, 0, mixerAccent(focused));
    }

    private boolean mixerFocused(int row) { return mixer.visible && mixer.row == row; }

    private int mixerAccent(boolean focused) { return focused || !mixer.visible ? HIT : DIM; }

    private static float highPassFrequencyPosition(int hz) { return (float) (Math.log10(hz / 10.) / 2); }

    private static boolean effectEnabled(Pattern pattern, int field) {
        return field != MixEffects.BUS_SHAPE || pattern.effect(MixEffects.BUS_CIRCUIT) != MixEffects.SOFT;
    }

    private boolean mixerEffectsPage() { return mixer.view == EFFECTS_TAB; }
    private int currentEffect() { return EFFECT_PAGES[mixer.effect]; }
    private boolean highPassPage() { return mixer.view == EFFECTS_TAB && currentEffect() == MixEffects.HIGH_PASS; }
    private int mixFieldCount() { return MixEffects.CONTROLS[currentEffect()].length; }

    private int mixField(int index) { return MixEffects.CONTROLS[currentEffect()][index]; }

    private int effectColumns() { return upper ? 4 : 3; }

    private int effectX(int column) {
        return upper ? wideColumnX(column, effectColumns()) : DECK_LEFT + column * EFFECT_COLUMN_STRIDE;
    }
    private int effectWidth() { return upper ? wideColumnWidth(0, effectColumns()) : EFFECT_WIDTH; }
    private int effectTrackWidth() { return effectWidth() - 2 * EFFECT_TRACK_INSET; }
    private int effectTop() { return upper ? 111 : EFFECT_TOP; }
    private int effectStride() {
        return upper ? 109 : EFFECT_STRIDE;
    }
    private int effectHeight() { return upper ? effectStride() - WIDE_GAP : EFFECT_HEIGHT; }
    private int effectY(int index) { return effectTop() + index / effectColumns() * effectStride(); }
    private int effectTrackY(int index) { return effectY(index) + effectHeight() - (upper ? 22 : 13); }
    private int highPassControlY() { return upper ? 431 : HIGH_PASS_CONTROL_Y; }
    private int highPassControlBottom() { return upper ? 532 : 474; }
    private int highPassTrackWidth() { return panelSpan() - 24; }

    private int mixFieldIndex(float x, float y) {
        if (x < DECK_LEFT || x >= panelRight() || y < effectTop()) return -1;
        int column = upper ? wideColumnAt(x, effectColumns()) : (int) (x - DECK_LEFT) / EFFECT_COLUMN_STRIDE;
        int row = (int) (y - effectTop()) / effectStride();
        int index = row * effectColumns() + column;
        return column < 0 || column >= effectColumns() || x >= effectX(column) + effectWidth()
            || index >= mixFieldCount() || y >= effectY(index) + effectHeight() ? -1 : index;
    }

    private static String dbFs(int level) {
        return level < 33 ? "—" : Math.round(20 * Math.log10(level / 32767.0)) + " dBFS";
    }

    private int mixerStripAt(float x) {
        if (x < DECK_LEFT || x >= panelRight()) return -1;
        int columns = Pattern.GROUPS + (bankStripVisible() ? 1 : 0);
        for (int g = 0; g < columns; ++g)
            if (x >= stripX(g) && x < stripX(g) + stripWidth(g)) return g;
        return -1;
    }

    void moveMixerFocus(int dx, int dy) {
        if (mixPointer >= 0 || owner.song.active()) return;
        mixer.visible = true;
        if (mixer.adjusting) {
            adjustMixerFocus(dx, dy);
        } else if (mixer.row == MIX_BANK_FOCUS) {
            if (dx < 0) {
                for (int g = Pattern.GROUPS - 1; g >= 0; --g) if (owner.pattern.internal(g)) {
                    owner.selectHead(g);
                    mixer.row = MIX_FIELDS_FOCUS;
                    mixer.field = LEVEL_FOCUS;
                    break;
                }
            } else if (dy < 0) mixer.row = MIX_TABS_FOCUS;
        } else if (mixer.row == MIX_TABS_FOCUS) {
            if (dx != 0) {
                int next = Math.max(0, Math.min(MIX_VIEWS.length - 1, mixer.tab + dx));
                if (next != mixer.tab) selectMixerTab(next, false);
            } else if (dy > 0) mixer.row = mixerEffectsPage() ? MIX_PAGES_FOCUS : MIX_MASTER_FOCUS;
        } else if (mixer.row == MIX_MASTER_FOCUS) {
            if (dy < 0) mixer.row = mixerEffectsPage() ? MIX_PAGES_FOCUS : MIX_TABS_FOCUS;
            else if (dy > 0) enterMixerFields();
        } else if (mixer.row == MIX_PAGES_FOCUS) {
            if (dy < 0) mixer.row = MIX_TABS_FOCUS;
            else if (dy > 0) mixer.row = MIX_MASTER_FOCUS;
            else mixer.effect = Math.max(0, Math.min(EFFECT_PAGES.length - 1, mixer.effect + dx));
        } else {
            int row = mixerEffectsPage() ? mixer.field / effectColumns() : mixer.field;
            if (dy < 0 && row == 0) mixer.row = MIX_MASTER_FOCUS;
            else if (mixerEffectsPage()) moveEffectFocus(dx, dy);
            else moveStripFocus(dx, dy);
        }
        owner.invalidateControls();
    }

    boolean leaveMixerAdjustment() {
        if (!mixer.adjusting) return false;
        mixer.adjusting = false;
        owner.invalidateControls();
        return true;
    }

    void leaveBankFader() {
        if (mixer.row != MIX_BANK_FOCUS) return;
        mixer.adjusting = false;
        mixer.row = MIX_FIELDS_FOCUS;
        mixer.field = LEVEL_FOCUS;
        owner.invalidateControls();
    }

    void stepMixerStrip(int direction) {
        if (mixPointer >= 0 || owner.song.active()) return;
        boolean bank = mixer.row == MIX_BANK_FOCUS && bankStripVisible();
        if (bank && direction > 0) return;
        int start = bank ? Pattern.GROUPS - 1 : owner.group + direction;
        for (int head = start; head >= 0 && head < Pattern.GROUPS; head += direction) {
            if (owner.metersVisible || owner.pattern.internal(head)) {
                owner.selectHead(head);
                return;
            }
        }
        if (direction > 0 && bankStripVisible()) {
            mixer.adjusting = false;
            mixer.visible = true;
            mixer.row = MIX_BANK_FOCUS;
            owner.invalidateControls();
        }
    }

    void activateMixerFocus() {
        if (mixPointer >= 0 || owner.song.active()) return;
        mixer.visible = true;
        if (mixer.row == MIX_BANK_FOCUS) {
            mixer.adjusting = !mixer.adjusting;
        } else if (mixer.row == MIX_TABS_FOCUS) {
            if (mixer.tab == METERS_TAB) selectMixerTab(mixer.tab, true);
            else mixer.row = mixerEffectsPage() ? MIX_PAGES_FOCUS : MIX_MASTER_FOCUS;
        } else if (mixer.row == MIX_MASTER_FOCUS) {
            owner.chooseOutput();
        } else if (mixer.row == MIX_PAGES_FOCUS) {
            enterMixerFields();
        } else if (mixerEffectsPage()) {
            mixer.adjusting = !mixer.adjusting && mixerFieldEnabled(mixer.field);
        } else if (owner.pattern.internal(owner.group)) {
            if (mixer.view == LEVELS_TAB && mixer.field == MUTE_SOLO_FOCUS)
                owner.toggleMixerButton(owner.group, mixer.solo);
            else mixer.adjusting = !mixer.adjusting;
        } else {
            mixer.adjusting = false;
        }
        owner.invalidateControls();
    }

    private void enterMixerFields() {
        if (!mixerEffectsPage() && !owner.pattern.internal(owner.group)) {
            int group = 0;
            while (group < Pattern.GROUPS && !owner.pattern.internal(group)) ++group;
            if (group == Pattern.GROUPS) {
                if (bankStripVisible()) mixer.row = MIX_BANK_FOCUS;
                return;
            }
            owner.group = group;
        }
        mixer.field = 0;
        mixer.row = MIX_FIELDS_FOCUS;
    }

    private boolean mixerFieldEnabled(int index) {
        return highPassPage() || effectEnabled(owner.pattern, mixField(index));
    }

    private void moveEffectFocus(int dx, int dy) {
        if (highPassPage()) return;
        int row = mixer.field / effectColumns(), column = mixer.field % effectColumns();
        if (dx != 0) {
            int next = mixer.field + dx;
            if (next >= row * effectColumns() && next < Math.min((row + 1) * effectColumns(), mixFieldCount())
                    && mixerFieldEnabled(next)) mixer.field = next;
        } else {
            int first = (row + dy) * effectColumns();
            if (first >= mixFieldCount()) return;
            int next = Math.min(first + column, mixFieldCount() - 1);
            while (next >= first && !mixerFieldEnabled(next)) --next;
            if (next >= first) mixer.field = next;
        }
    }

    private void moveStripFocus(int dx, int dy) {
        boolean sends = mixer.view == SENDS_TAB;
        if (dy != 0) {
            int last = sends ? MixEffects.SEND_ORDER.length - 1 : MUTE_SOLO_FOCUS;
            mixer.field = Math.max(0, Math.min(last, mixer.field + dy));
            mixer.solo = false;
            return;
        }
        boolean buttons = !sends && mixer.field == MUTE_SOLO_FOCUS;
        if (buttons && mixer.solo != (dx > 0)) {
            mixer.solo = dx > 0;
            return;
        }
        for (int g = owner.group + dx; g >= 0 && g < Pattern.GROUPS; g += dx) {
            if (!owner.pattern.internal(g)) continue;
            owner.group = g;
            mixer.solo = dx < 0;
            return;
        }
        if (dx > 0 && bankStripVisible()) mixer.row = MIX_BANK_FOCUS;
    }

    private void adjustMixerFocus(int dx, int dy) {
        int amount = dx - 10 * dy;
        if (mixer.row == MIX_BANK_FOCUS) {
            int bank = owner.banks.selected;
            owner.setBankLevel(bank, Math.max(0, Math.min(100, owner.banks.slots[bank].level + amount)), true);
            return;
        }
        if (highPassPage()) {
            TrkrAudio.Output profile = owner.audio.outputProfile();
            int value = owner.audio.outputHighPass(profile);
            int next = value == 0 && amount > 0 ? TrkrAudio.MIN_HIGH_PASS_HZ + amount - 1 : value + amount;
            if (next < TrkrAudio.MIN_HIGH_PASS_HZ) next = 0;
            next = Math.min(TrkrAudio.MAX_HIGH_PASS_HZ, next);
            if (next != value) {
                owner.audio.setOutputHighPass(profile, next);
                owner.saveOutputHighPass(profile);
            }
            return;
        }
        Pattern pattern = owner.pattern;
        if (mixerEffectsPage()) {
            if (!mixerFieldEnabled(mixer.field)) return;
            int field = mixField(mixer.field);
            if (MixEffects.cycles(field)) amount = dx - dy;
            int value = owner.mixValue(pattern, field);
            owner.setMixValue(pattern, field, value + amount);
            if (value == owner.mixValue(pattern, field)) return;
        } else {
            int g = owner.group;
            if (!pattern.internal(g)) return;
            if (mixer.view == SENDS_TAB) {
                int bus = MixEffects.SEND_ORDER[mixer.field], value = pattern.send(g, bus);
                pattern.setSend(g, bus, value + amount);
                if (value == pattern.send(g, bus)) return;
            } else if (mixer.field == PAN_FOCUS) {
                int value = pattern.pan(g);
                pattern.setPan(g, value + amount);
                if (value == pattern.pan(g)) return;
            } else {
                int value = pattern.level(g);
                pattern.setGroup(g, 1, Math.max(0, Math.min(100, value + amount)));
                if (value == pattern.level(g)) return;
            }
        }
        owner.mixChanged();
        owner.saveWorkspace();
    }

    private void selectMixerTab(int tab, boolean toggle) {
        owner.finishMixerDrag();
        mixer.tab = tab;
        if (tab == METERS_TAB) {
            owner.showMeters(!toggle || !owner.metersVisible);
            if (!owner.metersVisible) mixer.tab = mixer.view;
        } else {
            mixer.view = tab;
            owner.showMeters(false);
        }
        owner.invalidateControls();
    }

    private void touchMixerFocus(int row, int field) {
        mixer.visible = bankStripVisible();
        mixer.adjusting = false;
        mixer.row = row;
        mixer.field = field;
    }

    private void tapMixerControls(float x, float y) {
        int outputY = outputY();
        if (!owner.upperMixerPanel() && compactBackAt(x, y, outputY)) {
            owner.closeMixer();
            return;
        }
        if (y >= TAB_BOTTOM && y < DECK_HEAD_BOTTOM) {
            touchMixerFocus(MIX_TABS_FOCUS, 0);
            selectMixerTab(columnAt(x, MIX_VIEWS.length), true);
            return;
        }
        if (mixerEffectsPage() && y >= FX_BUTTONS_Y && y < FX_BUTTONS_Y + FX_BUTTONS_HEIGHT) {
            owner.finishMixerDrag();
            touchMixerFocus(MIX_PAGES_FOCUS, 0);
            mixer.effect = columnAt(x, EFFECT_PAGES.length);
            owner.invalidateControls();
            return;
        }
        if (x < DECK_LEFT + OUTPUT_WIDTH && y >= outputY && y < outputY + OUTPUT_HEIGHT) {
            touchMixerFocus(MIX_MASTER_FOCUS, 0);
            owner.chooseOutput();
            return;
        }
        if (!owner.upperMixerPanel()) tapMixerContents(x, y);
    }

    private void tapMixerContents(float x, float y) {
        if (upper && mixerEffectsPage() && !highPassPage() && y >= 468 && y < 516) {
            int action = wideColumnAt(x, 2);
            if (action == 0) owner.togglePlay();
            if (action == 1 && !owner.song.active()) {
                int field = mixField(Math.min(mixer.field, mixFieldCount() - 1));
                if (effectEnabled(owner.pattern, field)) {
                    owner.setMixValue(owner.pattern, field, field == MixEffects.DUCK_SCOPE ? 0 : MixEffects.DEFAULTS[field]);
                    owner.mixChanged();
                    owner.saveWorkspace();
                    owner.invalidateControls();
                }
            }
            return;
        }
        if (owner.song.active()) return;
        if (mixerEffectsPage()) {
            if (highPassPage()) return;
            int index = mixFieldIndex(x, y);
            if (index < 0) return;
            int field = mixField(index);
            if (!MixEffects.cycles(field)) return;
            touchMixerFocus(MIX_FIELDS_FOCUS, index);
            Pattern pattern = owner.pattern;
            int effect = currentEffect();
            int minimum = MixEffects.MIN[field];
            String[] choices = new String[MixEffects.MAX[field] - minimum + 1];
            for (int i = 0; i < choices.length; i++) choices[i] = MixEffects.label(field, i + minimum);
            showFieldChoices(effectX(index % effectColumns()), effectY(index),
                effectHeight(), choices, owner.mixValue(pattern, field) - minimum, choice -> {
                    if (owner.pattern != pattern || owner.page != TrkrActivity.MIXER || owner.song.active()
                            || !mixerEffectsPage() || currentEffect() != effect) return;
                    owner.setMixValue(pattern, field, choice + minimum);
                    owner.mixChanged();
                    owner.saveWorkspace();
                    owner.invalidateControls();
                });
            return;
        }
        int strip = mixerStripAt(x);
        if (strip == Pattern.GROUPS) {
            if (y >= stripTop() && y < MIX_STRIP_END) touchMixerFocus(MIX_BANK_FOCUS, 0);
            return;
        }
        if (strip >= 0 && y >= stripTop() && y < (mixer.view == SENDS_TAB ? sendRowTop(0) : panTop())) {
            touchMixerFocus(MIX_FIELDS_FOCUS, 0);
            owner.group = strip;
            owner.invalidateControls();
            return;
        }
        if (mixer.view != LEVELS_TAB || y < mixButtonsTop() || y >= mixButtonsTop() + (upper ? 48 : ROW_HEIGHT)) return;
        if (strip < 0 || !owner.pattern.internal(strip)) return;
        for (int i = 0; i < 2; ++i) {
            boolean solo = i == 1;
            int left = switchX(strip, solo);
            if (x < left || x >= left + switchWidth(strip, solo)) continue;
            touchMixerFocus(MIX_FIELDS_FOCUS, MUTE_SOLO_FOCUS);
            mixer.solo = solo;
            owner.selectHead(strip);
            owner.toggleMixerButton(strip, solo);
            return;
        }
    }

    private boolean selectMixerField(float x, float y) {
        mixGroup = mixTarget = 0;
        if (highPassPage()) {
            if (x < DECK_LEFT || x >= panelRight() || y < highPassControlY() || y >= highPassControlBottom()) return false;
            touchMixerFocus(MIX_FIELDS_FOCUS, 0);
            mixControl = MIX_HIGH_PASS;
            highPassProfile = owner.audio.outputProfile();
        } else if (mixerEffectsPage()) {
            int index = mixFieldIndex(x, y);
            if (index < 0) return false;
            int field = mixField(index);
            if (!effectEnabled(owner.pattern, field)) return false;
            touchMixerFocus(MIX_FIELDS_FOCUS, index);
            mixControl = MIX_EFFECT;
            mixOnRail = Math.abs(y - effectTrackY(index)) <= 14;
            mixTarget = field;
            mixGroup = index % effectColumns();
        } else if (bankStripVisible() && mixerStripAt(x) == Pattern.GROUPS) {
            if (y < panTop() || y >= MIX_STRIP_END - 9) return false;
            mixControl = MIX_BANK_LEVEL;
            mixTarget = owner.banks.selected;
            touchMixerFocus(MIX_BANK_FOCUS, 0);
        } else {
            int g = mixerStripAt(x);
            if (g < 0 || !owner.pattern.internal(g)) return false;
            mixGroup = g;
            if (mixer.view == SENDS_TAB) {
                if (upper && (x < stripX(g) + 7 || x >= stripX(g) + stripWidth(g) - 7)) return false;
                int row = 0;
                while (row < MixEffects.SEND_ORDER.length && y >= sendRowTop(row) + sendRowHeight(row)) row++;
                if (row == MixEffects.SEND_ORDER.length || y < sendRowTop(row)) return false;
                touchMixerFocus(MIX_FIELDS_FOCUS, row);
                mixControl = MIX_SEND;
                mixTarget = MixEffects.SEND_ORDER[row];
            } else {
                if ((upper ? y < panBottom() || y >= mixButtonsTop() - WIDE_GAP : y < faderTop() - 3 || y >= faderBottom() + 13) && (y < panTop() || y >= panBottom()))
                    return false;
                boolean pan = y >= panTop() && y < panBottom();
                mixControl = pan ? MIX_PAN : MIX_LEVEL;
                touchMixerFocus(MIX_FIELDS_FOCUS, pan ? PAN_FOCUS : LEVEL_FOCUS);
            }
        }
        return true;
    }

    private boolean touchMixer(MotionEvent event) {
        if (event.getActionMasked() != MotionEvent.ACTION_DOWN) return mixerTaps.event(event);
        if (owner.page != TrkrActivity.MIXER || owner.song.active()) return false;
        float x = (event.getX() - x0) / scale, y = mixerY(event, 0);
        if (!selectMixerField(x, y)) { mixerTaps.clear(); return false; }
        int control = mixControl, group = mixGroup, target = mixTarget;
        int tab = mixer.view, fx = mixer.effect, bank = owner.banks.selected;
        Pattern pattern = owner.pattern;
        TrkrAudio.Output profile = owner.audio.outputProfile();
        if (control == MIX_LEVEL || control == MIX_PAN || control == MIX_SEND) owner.selectHead(group);
        boolean choice = control == MIX_EFFECT && MixEffects.cycles(target);
        long key = (control * 32L + group) * 64 + target;
        mixerTaps.begin(event, pattern, key, () -> owner.pattern == pattern && owner.page == TrkrActivity.MIXER
                && !owner.song.active() && !owner.modalEditorOpen() && owner.banks.selected == bank
                && mixer.view == tab && mixer.effect == fx && owner.audio.outputProfile() == profile
                && (control != MIX_EFFECT || effectEnabled(pattern, target)),
            () -> {
                switch (control) {
                    case MIX_BANK_LEVEL: owner.setBankLevel(bank, 100, true); break;
                    case MIX_HIGH_PASS:
                        owner.audio.setOutputHighPass(profile, 0);
                        owner.saveOutputHighPass(profile);
                        break;
                    case MIX_EFFECT:
                        owner.setMixValue(pattern, target, target == MixEffects.DUCK_SCOPE ? 0 : MixEffects.DEFAULTS[target]);
                        break;
                    case MIX_PAN: pattern.setPan(group, 0); break;
                    case MIX_SEND: pattern.setSend(group, target, 0); break;
                    case MIX_LEVEL: pattern.setGroup(group, 1, 100); break;
                }
                owner.mixChanged();
                owner.saveWorkspace();
                owner.invalidateControls();
            }, e -> {
                if (!choice) editMixerTouch(e);
                else if (e.getActionMasked() == MotionEvent.ACTION_UP
                        && Math.abs((e.getX() - x0) / scale - x) < 8 && Math.abs(mixerY(e, 0) - y) < 8)
                    tapMixerContents(x, y);
            });
        return true;
    }

    private boolean editMixerTouch(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                float x = (event.getX() - x0) / scale, y = mixerY(event, 0);
                if (!selectMixerField(x, y)) return false;
                mixPointer = event.getPointerId(0);
                mixPattern = owner.pattern;
                mixStartX = x;
                mixStartY = y;
                if (mixControl == MIX_PAN) mixStartValue = mixPattern.pan(mixGroup);
                else if (mixControl == MIX_SEND) mixStartValue = mixPattern.send(mixGroup, mixTarget);
                else if (mixControl == MIX_EFFECT) mixStartValue = owner.mixValue(mixPattern, mixTarget);
                if (mixControl == MIX_LEVEL || mixControl == MIX_PAN || mixControl == MIX_SEND) owner.selectHead(mixGroup);
                updateMixer(event, 0);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (mixPointer < 0) return false;
                int pointer = event.findPointerIndex(mixPointer);
                if (pointer >= 0) updateMixer(event, pointer);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
                if (mixPointer < 0) return false;
                int index = event.getActionIndex();
                if (mixPointer == event.getPointerId(index)) {
                    updateMixer(event, index);
                    finishMix();
                    performClick();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (mixPointer < 0) return false;
                finishMix();
                return true;
            default:
                return mixPointer >= 0;
        }
    }

    private float mixerY(MotionEvent event, int pointer) {
        return (event.getY(pointer) - y0) / scale;
    }

    private void updateMixer(MotionEvent event, int pointer) {
        if (owner.pattern != mixPattern || owner.song.active()) {
            finishMix();
            return;
        }
        Pattern p = mixPattern;
        float x = (event.getX(pointer) - x0) / scale;
        float delta = mixStartY - mixerY(event, pointer) + .5f * (x - mixStartX);
        if (mixControl == MIX_BANK_LEVEL) {
            int level = Math.max(0, Math.min(100, Math.round((MIX_BANK_RAIL_BOTTOM - mixerY(event, pointer)) * 100 / (MIX_BANK_RAIL_BOTTOM - MIX_BANK_RAIL_TOP))));
            if (level != owner.banks.slots[mixTarget].level) {
                owner.setBankLevel(mixTarget, level, false);
                mixDirty = true;
            }
            return;
        }
        if (mixControl == MIX_HIGH_PASS) {
            float fraction = (x - HIGH_PASS_TRACK_X) / highPassTrackWidth();
            int cutoff = 0;
            if (fraction >= HIGH_PASS_OFF) {
                float position = Math.min(1f, (fraction - HIGH_PASS_OFF) / (1 - HIGH_PASS_OFF));
                double ratio = (double) TrkrAudio.MAX_HIGH_PASS_HZ / TrkrAudio.MIN_HIGH_PASS_HZ;
                cutoff = (int) Math.round(TrkrAudio.MIN_HIGH_PASS_HZ * Math.pow(ratio, position));
            }
            if (cutoff != owner.audio.outputHighPass(highPassProfile)) {
                owner.audio.setOutputHighPass(highPassProfile, cutoff);
                mixDirty = true;
                invalidate();
            }
            return;
        }
        if (mixControl == MIX_SEND) {
            int value = mixStartValue + Math.round(delta * 100 / 160f);
            value = Math.max(0, Math.min(100, value));
            if (value == p.send(mixGroup, mixTarget)) return;
            p.setSend(mixGroup, mixTarget, value);
        } else if (mixControl == MIX_EFFECT) {
            float dx = x - mixStartX, dy = mixStartY - mixerY(event, pointer);
            float travel = Math.abs(dx) >= Math.abs(dy) ? dx : dy;
            if (!mixOnRail && Math.abs(travel) < 4) return;
            float fraction = mixOnRail ? (x - effectX(mixGroup) - EFFECT_TRACK_INSET) / effectTrackWidth()
                : MixEffects.sliderPosition(mixTarget, mixStartValue) + travel / 280f;
            int value = MixEffects.sliderValue(mixTarget, fraction);
            if (value == owner.mixValue(p, mixTarget)) return;
            owner.setMixValue(p, mixTarget, value);
        } else if (mixControl == MIX_PAN) {
            int pan = Math.max(-100, Math.min(100, mixStartValue + Math.round(delta * 200 / 160f)));
            if (delta != 0 && Math.abs(pan) <= 4) pan = 0;
            if (pan == p.pan(mixGroup)) return;
            p.setPan(mixGroup, pan);
        } else {
            float y = mixerY(event, pointer);
            int level = Math.round((faderBottom() - y) * 100 / (faderBottom() - faderTop()));
            level = Math.max(0, Math.min(100, level));
            if (level == p.level(mixGroup)) return;
            p.setGroup(mixGroup, 1, level);
        }
        mixDirty = true;
        owner.mixChanged();
        invalidate();
    }

    void finishMix() {
        mixerTapPending = false;
        mixPointer = -1;
        mixPattern = null;
        if (mixDirty) {
            if (mixControl == MIX_BANK_LEVEL) owner.setBankLevel(mixTarget, owner.banks.slots[mixTarget].level, true);
            else if (mixControl == MIX_HIGH_PASS) owner.saveOutputHighPass(highPassProfile);
            else owner.saveWorkspace();
        }
        mixDirty = false;
        highPassProfile = null;
    }

    void releaseGridHold() { if (upper) performance.release(); }
    void validateGridHold() { if (upper) performance.validate(); }
    @Override protected void onDetachedFromWindow() {
        releaseGridHold();
        cancelCellHold();
        finishMix();
        finishEnvelope();
        finishTempo();
        super.onDetachedFromWindow();
    }

    private String editEngineName(Pattern p, int g, int model) {
        if (model >= VoicePatch.SYNTHS) return Pattern.MODELS[model];
        return VoicePatch.SYNTH_NAMES[p.synth(g)] + "  ·  " + Pattern.MODELS[model];
    }

    private void drawEnvelope(Canvas c, Pattern p, int g) {
        int model = p.group(g, 0);
        int mode = owner.envelopeMode();
        boolean filter = mode == 1;
        int[] fields = owner.envelopeFields();
        int focus = Math.min(owner.envelopeFocus, fields.length - 1);
        String scope = owner.editingLocks() ? "LOCK  " + Pattern.PADS[g] + "  ·  " + coordinate(owner.cell)
                : "BASE SOUND  ·  " + editEngineName(p, g, model);
        if (upper) wideHeader(c, Pattern.PADS[g] + "  ·  " + editEngineName(p, g, model), "Back",
            sampleSoundEditor() ? "Playback" : null);
        else drawSoundContext(c, g, scope);
        drawEditModes(c, p, g, model, mode);
        if (mode >= 2) {
            drawEngineControls(c, p, g, model, fields, focus);
            drawEditFooter(c);
            return;
        }
        int display = Pattern.envelopeDisplay(g, filter);
        long live = !owner.song.active() ? owner.readout[display] : 0;
        boolean editing = owner.editingLocks();
        int playedCell = (int) (live >>> 32 & 0xffff) - 1;
        if (envelopePointer >= 0 || owner.envelopeEditing || (editing && playedCell != owner.cell)) live = 0;
        int lockedFields = editing ? 0 : (int) (live >>> 48);
        int[] trace = filter ? FILTER_TRACE_FIELDS : AMP_TRACE_FIELDS;
        for (int i = 0; i < trace.length; ++i) {
            int field = trace[i];
            baseEnvelope[i] = p.voice(g, model, field);
            cellEnvelope[i] = live != 0 && !editing
                ? (short) (owner.readout[display + 1 + i / 4] >>> (16 * (i % 4)))
                : owner.envelopeValue(field);
        }
        drawAdsrCurves(c, g, filter, editing && p.locksBypassed(), live);
        String[] labels = filter ? FILTER_LABELS : AMP_LABELS;
        for (int i = 0; i < fields.length; ++i) {
            int traceIndex = 0;
            while (trace[traceIndex] != fields[i]) ++traceIndex;
            int locked = (lockedFields & (1 << traceIndex)) != 0
                ? (short) (owner.readout[display + 1 + traceIndex / 4] >>> (16 * (traceIndex % 4))) : Pattern.NO_LOCK;
            drawEditField(c, fields[i], labels[i], i, i == focus, locked);
        }
        drawEditFooter(c);
    }

    private boolean sampleSoundEditor() { return upper && owner.bankMode() == TrkrBanks.Mode.SAMPLE; }

    private int editLeft() { return upper ? EDIT_LEFT : DECK_LEFT; }
    private int editRight() { return upper ? EDIT_RIGHT : panelRight(); }
    private float editModeBottom() { return upper ? sampleSoundEditor() ? 138 : 125.5f : EDIT_MODE_BOTTOM; }
    private int editModeCount() { return owner.editingLocks() ? 4 : 3; }

    private void drawEditModes(Canvas c, Pattern p, int g, int model, int mode) {
        float bottom = editModeBottom();
        int count = editModeCount();
        for (int i = 0; i < count; i++) {
            String label;
            switch (i) {
                case 0: label = "Amp ADSR"; break;
                case 1: label = "Filter ADSR"; break;
                case 2:
                    if (!Pattern.hasEngineControls(model)) continue;
                    int synth = p.synth(g);
                    label = sampleSoundEditor() ? "Engine" : model >= VoicePatch.SYNTHS ? Pattern.MODELS[model]
                        : VoicePatch.fullTone(synth) == null ? "Hit" : VoicePatch.SYNTH_NAMES[synth];
                    break;
                default: label = "Glitch locks"; break;
            }
            int x = editLeft() + i * (editRight() - editLeft() + EDIT_GAP) / count;
            int width = (editRight() - editLeft() - (count - 1) * EDIT_GAP) / count;
            centered(c, caps(label), x, upper ? bottom - 18 : 157, width, upper ? 16 : 15, i == mode ? HIT : DIM);
            fill(c, x, bottom - (i == mode ? 3 : 1), width, i == mode ? 3 : 1, i == mode ? HIT : LINE);
        }
    }

    private void drawEngineControls(Canvas c, Pattern p, int g, int model, int[] fields, int focus) {
        int synth = p.synth(g);
        boolean glitch = owner.envelopeMode() == 3, phrase = model >= Pattern.CUT_MODEL;
        TonePages tone = owner.activeTonePages();
        String[] labels = tone != null ? null : glitch ? VoicePatch.GLITCH_LABELS
            : phrase ? VoicePatch.PHRASE_LABELS[model - Pattern.CUT_MODEL] : VoicePatch.HIT_LABELS[synth];
        int mapField = SamplePatch.regionSourceField(model);
        boolean mapPage = mapField >= 0 && fields[0] == mapField;
        if (glitch) text(c, "CELL ACTION  ·  GLT", DECK_LEFT, 219, 17, DIM);
        if (upper && sampleSoundEditor()) {
            String name = owner.sampleName[g];
            fittedText(c, name.isEmpty() ? "No WAV loaded" : name, EDIT_LEFT, 158, 14, 545, DIM);
            if (mapPage)
                rightText(c, owner.regionMapStatus(g, mapField), EDIT_RIGHT, 158, 14, DIM);
        }
        if (tone != null) {
            TonePages.Selection selection = owner.activeEngineSelection();
            int page = owner.enginePage(), position = selection.position(page);
            String pageName = selection.name(page);
            String pageNumber = (position + 1) + "/" + selection.count();
            if (upper && showsEditNavigation()) {
                int top = editNavigationTop();
                deckAction(c, "‹", EDIT_LEFT, top, EDIT_NAV_WIDTH, EDIT_NAV_HEIGHT, false, position > 0 ? TEXT : DIM);
                deckAction(c, "›", EDIT_RIGHT - EDIT_NAV_WIDTH, top, EDIT_NAV_WIDTH, EDIT_NAV_HEIGHT, false,
                    position + 1 < selection.count() ? TEXT : DIM);
                centered(c, caps(pageName) + "   " + pageNumber, EDIT_LEFT, top + 30, EDIT_RIGHT - EDIT_LEFT, 15, TEXT);
            } else if (!upper) {
                if (selection.count() > 1) {
                    consoleButton(c, "‹", DECK_LEFT, EDIT_PAGE_TOP, EDIT_PAGE_ARROW, EDIT_PAGE_BOTTOM - EDIT_PAGE_TOP,
                        false, position > 0 ? TEXT : DIM);
                    consoleButton(c, "›", panelRight() - EDIT_PAGE_ARROW, EDIT_PAGE_TOP,
                        EDIT_PAGE_ARROW, EDIT_PAGE_BOTTOM - EDIT_PAGE_TOP, false, position + 1 < selection.count() ? TEXT : DIM);
                }
                text(c, pageName, DECK_LEFT + EDIT_PAGE_ARROW + 8, 220, 19, TEXT);
                if (mapPage)
                    fittedText(c, owner.regionMapStatus(g, mapField), 196, 220, 15, panelRight() - 313, COLORS[g]);
                text(c, pageNumber, panelRight() - EDIT_PAGE_ARROW - 66, 220, 13, DIM);
            }
        }
        if (noiseBankPage()) drawNoiseBank(c, p, g);
        for (int i = 0; i < fields.length; ++i) {
            String label = tone == null ? labels[i] : VoicePatch.enginePageLabel(tone, model, fields[i]);
            if (fields[i] == SamplePatch.SLICE_COUNT && p.voice(g, model, SamplePatch.SLICE_MAP) >= 2)
                label = "Fallback";
            drawEditField(c, fields[i], label, i, i == focus, Pattern.NO_LOCK);
        }
        if (mapPage && owner.envelopeValue(mapField) == SamplePatch.MAP_WAV_CUES)
            deckField(c, "Cue markers", Integer.toString(owner.embeddedCueCount(g)),
                editFieldX(fields.length), editFieldY(fields.length), editFieldWidth(), mapFieldHeight(), COLORS[g]);
        if (mapPage && owner.envelopeValue(mapField) == SamplePatch.MAP_TRANSIENTS) {
            deckField(c, "Regions", owner.transientRegionCount(g, model, owner::envelopeValue),
                editFieldX(fields.length), editFieldY(fields.length), editFieldWidth(), mapFieldHeight(), COLORS[g]);
            if (!owner.editingLocks()) {
                int index = fields.length + 1;
                inlineField(c, "Sensitivity", editFieldX(index), editFieldY(index), editFieldWidth(), mapFieldHeight(),
                    0, 100, owner.transientSensitivity(g), n -> n + "%");
            }
        }
    }

    private int mapFieldHeight() { return upper ? editFieldHeight() : 54; }

    private boolean canTuneTransients(int[] fields) {
        int map = SamplePatch.regionSourceField(owner.pattern.group(owner.group, 0));
        return !owner.editingLocks() && map >= 0 && fields[0] == map
            && owner.envelopeValue(map) == SamplePatch.MAP_TRANSIENTS;
    }

    private boolean noiseBankPage() {
        return owner.activeTonePages() == FullNoisePatch.DEFINITION && owner.enginePage() == 1;
    }

    private void drawNoiseBank(Canvas c, Pattern pattern, int group) {
        boolean bypassed = owner.editingLocks() && pattern.locksBypassed();
        int count = bypassed ? pattern.voice(group, VoicePatch.FULL_NOISE_MODEL, FullNoisePatch.COUNT_BANDS)
            : owner.envelopeValue(FullNoisePatch.COUNT_BANDS);
        int center = upper ? 251 : 279;
        text(c, VoicePatch.display(FullNoisePatch.COUNT_BANDS, count) + " active bands", DECK_LEFT + 8, center - 28, 13, DIM);
        fill(c, DECK_LEFT, center - 21, panelSpan(), 43, DECK_PLOT_BG);
        fill(c, DECK_LEFT + 8, center, panelSpan() - 16, 1, LINE);
        float step = (panelSpan() - 20) / 32f;
        for (int band = 0; band < 32; ++band) {
            int field = FullNoisePatch.LEVELS + band;
            int level = bypassed ? pattern.voice(group, VoicePatch.FULL_NOISE_MODEL, field) : owner.envelopeValue(field);
            int amount = Math.max(0, Math.min(10, count - band * 10));
            float height = 16f * Math.abs(level) / 100f * amount / 10f;
            float x = DECK_LEFT + 10 + band * step;
            int color = height > 0 ? COLORS[group] : LINE;
            fill(c, x, level >= 0 ? center - height : center, step - 5, Math.max(2, height), color);
        }
    }

    private int editColumns() { return owner.envelopeColumns(); }
    private int editTrackInset() { return upper ? 13 : 9; }

    private int editFieldX(int index) {
        int col = index % editColumns();
        return upper ? EDIT_LEFT + col * (EDIT_RIGHT - EDIT_LEFT + EDIT_GAP) / editColumns()
            : panelColumnX(col, editColumns());
    }

    private int editFieldWidth() {
        return upper ? (EDIT_RIGHT - EDIT_LEFT - (editColumns() - 1) * EDIT_GAP) / editColumns()
            : panelColumnWidth(editColumns());
    }

    private boolean showsEditNavigation() {
        TonePages.Selection selection = owner.activeEngineSelection();
        return selection != null && selection.count() > 1;
    }

    private int editNavigationTop() { return sampleSoundEditor() ? 168 : EDIT_NAV_TOP; }

    private float upperEnvelopeRowTop(int row) {
        int rows = owner.envelopeMode() == 0 ? 1 : 2;
        float lastRowBottom = sampleSoundEditor() ? (rows == 1 ? 431.5f : 433f) : 446f;
        // The upper display has two physical pixels per canvas unit on Thor.
        float cardHeight = 72.5f;
        return lastRowBottom - cardHeight - (rows - 1 - row) * (cardHeight + EDIT_GAP);
    }

    private float editCardTop(int index) {
        return upper && owner.envelopeMode() < 2 ? upperEnvelopeRowTop(index / editColumns()) : editFieldY(index);
    }

    private float editCardHeight() {
        return upper && owner.envelopeMode() < 2 ? 72.5f : editFieldHeight();
    }

    private int editFieldY(int index) {
        int top;
        if (!upper) top = owner.envelopeMode() < 2 || noiseBankPage() ? 306 : 245;
        else if (owner.envelopeMode() < 2) {
            return Math.round(upperEnvelopeRowTop(index / editColumns()));
        }
        else if (noiseBankPage()) top = 280;
        else if (showsEditNavigation()) top = editNavigationTop() + EDIT_NAV_HEIGHT + EDIT_GAP;
        else top = sampleSoundEditor() ? 173 : 143;
        return top + index / editColumns() * (editFieldHeight() + (upper ? EDIT_GAP : 3));
    }

    private int editFieldHeight() {
        if (owner.envelopeMode() < 2) return upper ? 72 : 74;
        if (noiseBankPage()) return upper ? 56 : 74;
        return upper ? sampleSoundEditor() ? 95 : 102 : 104;
    }

    private int editTrackY(int index) {
        int height = editFieldHeight();
        return editFieldY(index) + height - 16;
    }

    private float editHandleX(int index, int field, int value) {
        return editFieldX(index) + editTrackInset() +
            (float) VoicePatch.sliderPosition(field, value) * (editFieldWidth() - 2 * editTrackInset());
    }

    private void drawEditField(Canvas c, int field, String label, int index, boolean focused, int liveLock) {
        Pattern pattern = owner.pattern;
        int g = owner.group;
        int base = pattern.voice(g, pattern.group(g, 0), field);
        if (field >= FullNoisePatch.RATIOS && field < FullNoisePatch.LEVELS)
            base = FullNoisePatch.resolved(field, base, pattern.voice(g, VoicePatch.FULL_NOISE_MODEL, FullNoisePatch.STYLE));
        boolean editing = owner.editingLocks(), bypassed = editing && pattern.locksBypassed();
        int locked = editing ? pattern.voiceLock(g, owner.cell, field) : liveLock;
        boolean hasLock = locked != Pattern.NO_LOCK;
        int value = bypassed ? base : hasLock ? locked : editing ? owner.envelopeValue(field) : base;
        int x = editFieldX(index), y = editFieldY(index), track = editTrackY(index), height = editFieldHeight();
        boolean adjusting = focused && (owner.envelopeEditing || envelopePointer >= 0);
        int valueColor = hasLock && !bypassed ? COLORS[g] : TEXT;
        int accent = hasLock && !bypassed ? COLORS[g] : upper || focused ? HIT : DIM;
        if (upper) {
            float cardTop = editCardTop(index), cardHeight = editCardHeight();
            fill(c, x, cardTop, editFieldWidth(), cardHeight, adjusting ? ACTIVE_PANEL : PANEL);
            box(c, x + .5f, cardTop + .5f, editFieldWidth() - 1, cardHeight - 1, focused ? HIT : LINE, 1);
        } else controlSurface(c, x, y, editFieldWidth(), height, focused, adjusting);
        boolean glides = editing && pattern.voiceLockGlides(g, owner.cell, field);
        int inset = upper ? 10 : 8;
        boolean choice = VoicePatch.choices(field).length > 0;
        int labelY = upper ? (height <= 74 ? 18 : choice ? 43 : 31) : 16;
        fittedText(c, caps(label) + (glides ? " ↗" : ""), x + inset, y + labelY,
            upper ? 13 : 14, editFieldWidth() - 2 * inset, glides && !bypassed ? COLORS[g] : DIM);
        String formatted = caps(VoicePatch.display(field, value));
        int valueY = y + (upper ? labelY + (height < 64 ? 17 : 22) : hasLock ? 35 : 42);
        int width = editFieldWidth() - 2 * inset - (choice ? 14 : 0);
        int valueWidth = upper && hasLock ? width / 2 : width;
        editValue(c, formatted, x + inset, valueY, valueWidth, valueColor);
        if (hasLock) {
            String reference = (bypassed ? "Lock " : "Base ") + VoicePatch.display(field, bypassed ? locked : base);
            if (upper) fittedText(c, reference, x + inset + valueWidth + 5, valueY, 12, width - valueWidth - 5, DIM);
            else fittedText(c, reference, x + inset, y + 48, 12, editFieldWidth() - 2 * inset, DIM);
        }
        if (choice) {
            text(c, "▾", x + editFieldWidth() - inset - 10, valueY, 15, TEXT);
        } else {
            int start = x + editTrackInset(), end = x + editFieldWidth() - editTrackInset();
            float origin = VoicePatch.min(field) < 0 ? (float) VoicePatch.sliderPosition(field, 0) : 0;
            slider(c, start, track, end - start, (float) VoicePatch.sliderPosition(field, value), origin, accent);
            if (hasLock && bypassed) {
                float ghost = editHandleX(index, field, locked);
                box(c, ghost - 2.5f, track - 8, 5, 17, COLORS[g], 1);
            }
        }
    }

    private void editValue(Canvas c, String value, int x, int y, int maxWidth, int color) {
        paint.setTextSize(19);
        float width = paint.measureText(value);
        text(c, value, x, y, width > maxWidth ? 19 * maxWidth / width : 19, color);
    }

    private int[] editFooterActions() {
        if (!sampleSoundEditor()) return EDIT_ACTIONS;
        return owner.envelopeMode() == 2 && Pattern.usesRegions(owner.pattern.group(owner.group, 0))
            ? SLICE_EDIT_ACTIONS : SAMPLE_EDIT_ACTIONS;
    }

    private static final int[] EDIT_ACTIONS = {FOOT_PLAY, FOOT_AUDITION, FOOT_LEFT, FOOT_MIDDLE, FOOT_RIGHT};
    private static final int[] SAMPLE_EDIT_ACTIONS = {FOOT_PLAY, FOOT_AUDITION, FOOT_LEFT, FOOT_MIDDLE, FOOT_BROWSE, FOOT_RIGHT};
    private static final int[] SLICE_EDIT_ACTIONS = {FOOT_PLAY, FOOT_AUDITION, FOOT_LEFT, FOOT_MIDDLE, FOOT_BROWSE, FOOT_SLICE, FOOT_RIGHT};

    private int editFooterX(int i, int count) {
        return editLeft() + i * (editRight() - editLeft() + EDIT_GAP) / count;
    }

    private float editFooterTop() { return sampleSoundEditor() ? 468 : 471.5f; }
    private int editFooterBottom() { return sampleSoundEditor() ? 516 : EDIT_FOOTER_BOTTOM; }

    private void drawEditFooter(Canvas c) {
        boolean locks = owner.editingLocks();
        if (locks) {
            int field = owner.focusedEnvelopeField();
            text(c, "LOCK " + Pattern.PADS[owner.group] + " " + coordinate(owner.cell) + "  ·  "
                + VoicePatch.lockLabel(field) + (owner.pattern.glidesAllLocks() ? "  ·  GLIDE ALL"
                    : owner.pattern.voiceLockGlides(owner.group, owner.cell, field) ? "  ·  CELL GLIDE" : ""),
                editLeft(), 474, 12, COLORS[owner.group]);
        } else {
            if (owner.showHelpers) text(c, owner.envelopeEditing ? "D-pad adjusts  ·  Select done"
                : "D-pad selects  ·  Select adjusts  ·  Hold a parameter for MIDI Learn",
                editLeft(), upper ? sampleSoundEditor() ? 450 : 462 : 471, 13, DIM);
        }
        if (!upper) footerRule(c);
        int[] actions = editFooterActions();
        for (int i = 0; i < actions.length; ++i) {
            int action = actions[i];
            String label;
            switch (action) {
                case FOOT_PLAY: label = upper ? "Play / Pause" : playbackLabel(owner.audio.playing); break;
                case FOOT_AUDITION: label = "Audition"; break;
                case FOOT_LEFT: label = locks ? "Undo" : "Reset"; break;
                case FOOT_MIDDLE: label = locks ? owner.pattern.locksBypassed() ? "Restore" : "Bypass" : "Random"; break;
                case FOOT_BROWSE: label = "Browse Sounds"; break;
                case FOOT_SLICE: label = "Slice Edit"; break;
                default: label = locks ? "Clear" : "Save"; break;
            }
            int ink = locks && action == FOOT_LEFT && !owner.canUndoLock() ? DIM : TEXT;
            if (upper) {
                int x = editFooterX(i, actions.length);
                deckAction(c, label, x, editFooterTop(), editFooterX(i + 1, actions.length) - x - EDIT_GAP,
                    editFooterBottom() - editFooterTop(), false, ink);
            } else footer(c, action, label, false, ink);
        }
    }

    private int editFooterSlot(float x, float y) {
        if (!upper) return footerSlot(x, y);
        if (y < editFooterTop() || y >= editFooterBottom()) return -1;
        int[] actions = editFooterActions();
        for (int i = 0; i < actions.length; ++i)
            if (x >= editFooterX(i, actions.length) && x < editFooterX(i + 1, actions.length) - EDIT_GAP)
                return actions[i];
        return -1;
    }

    private int envelopeIndexAt(float x, float y) {
        if (x < editLeft() || x >= editRight()) return -1;
        int[] fields = owner.envelopeFields();
        for (int i = 0; i < fields.length; ++i) {
            int left = editFieldX(i);
            float top = editCardTop(i);
            if (x >= left && x < left + editFieldWidth() && y >= top && y < top + editCardHeight()) return i;
        }
        return -1;
    }

    private boolean touchEnvelope(MotionEvent e) {
        if (e.getActionMasked() != MotionEvent.ACTION_DOWN) return engineTaps.event(e);
        if (owner.page != TrkrActivity.EDIT) return false;
        int slot = envelopeIndexAt((e.getX() - x0) / scale, (e.getY() - y0) / scale);
        if (slot < 0) { engineTaps.clear(); return false; }
        Pattern pattern = owner.pattern;
        int group = owner.group, model = pattern.group(group, 0), section = owner.envelopeMode();
        int field = owner.envelopeFields()[slot], cell = owner.editingLocks() ? owner.cell : -1;
        owner.envelopeFocus = slot;
        owner.envelopeEditing = false;
        invalidate();
        long key = (((long) group << 32) | ((long) (cell + 1) << 16) | field);
        engineTaps.begin(e, pattern, key, () -> owner.pattern == pattern && owner.page == TrkrActivity.EDIT
                && !owner.modalEditorOpen() && owner.group == group && pattern.group(group, 0) == model
                && owner.envelopeMode() == section && (owner.editingLocks() ? owner.cell : -1) == cell
                && owner.focusedEnvelopeField() == field,
            owner::resetEnvelopeField, this::editEnvelopeTouch);
        return true;
    }

    private boolean editEnvelopeTouch(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (owner.page != TrkrActivity.EDIT) return false;
            float x = (e.getX() - x0) / scale, y = (e.getY() - y0) / scale;
            int index = envelopeIndexAt(x, y);
            if (index < 0) return false;
            owner.envelopeFocus = index;
            owner.envelopeEditing = false;
            envelopePointer = e.getPointerId(0);
            dragPattern = owner.pattern;
            dragGroup = owner.group;
            dragModel = dragPattern.group(dragGroup, 0);
            dragField = owner.focusedEnvelopeField();
            dragCell = owner.cell;
            dragLock = owner.editingLocks();
            dragInitial = owner.envelopeValue(dragField);
            dragIndex = index;
            envelopeMoved = false;
            dragTrack = VoicePatch.choices(dragField).length == 0 && Math.abs(y - editTrackY(index)) <= 14;
            float offset = x - editHandleX(index, dragField, dragInitial);
            dragThumb = dragTrack && Math.abs(offset) <= 12;
            dragThumbOffset = dragThumb ? offset : 0;
            paramX = e.getX();
            paramY = e.getY();
            invalidate();
            return true;
        }
        if (envelopePointer < 0) return false;
        if (action == MotionEvent.ACTION_CANCEL || dragPattern != owner.pattern || owner.page != TrkrActivity.EDIT
                || dragGroup != owner.group || dragModel != owner.pattern.group(dragGroup, 0)
                || dragLock != owner.editingLocks() || (dragLock && dragCell != owner.cell)
                || owner.focusedEnvelopeField() != dragField) {
            finishEnvelope();
            return true;
        }
        int pointer = e.findPointerIndex(envelopePointer);
        if (pointer < 0) {
            finishEnvelope();
            return true;
        }
        boolean released = action == MotionEvent.ACTION_UP
            || (action == MotionEvent.ACTION_POINTER_UP && pointer == e.getActionIndex());
        float dx = e.getX(pointer) - paramX, dy = paramY - e.getY(pointer);
        if (dx * dx + dy * dy > 16 * scale * scale) envelopeMoved = true;
        if (released && !dragLock && !dragTrack && !envelopeMoved
                && e.getEventTime() - e.getDownTime() >= ViewConfiguration.getLongPressTimeout()) {
            finishEnvelope();
            owner.midiMap.learnFocused();
            return true;
        }
        String[] choices = VoicePatch.choices(dragField);
        if (choices.length != 0) {
            if (released) {
                int index = envelopeIndexAt((e.getX(pointer) - x0) / scale, (e.getY(pointer) - y0) / scale);
                if (index >= 0 && owner.envelopeFields()[index] == dragField && dragGroup == owner.group) {
                    performClick();
                    showEnvelopeChoices(index, choices);
                }
                finishEnvelope();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE || released) {
            float delta = Math.abs(dx) > Math.abs(dy) ? dx : dy;
            float travel = Math.abs(delta) <= 4 * scale ? 0 : delta / (280 * scale);
            int value = VoicePatch.dragValue(dragField, dragInitial, travel);
            if (dragTrack) {
                float x = (e.getX(pointer) - x0) / scale - dragThumbOffset;
                float position = (x - editFieldX(dragIndex) - editTrackInset())
                    / (editFieldWidth() - 2 * editTrackInset());
                value = dragThumb && Math.abs(dx) <= 4 * scale ? dragInitial : VoicePatch.sliderValue(dragField, position);
            }
            if (dragLock) {
                int existing = dragPattern.voiceLock(dragGroup, dragCell, dragField);
                if (value != (existing == Pattern.NO_LOCK ? dragInitial : existing)) {
                    if (!owner.writeVoiceLock(dragGroup, dragCell, dragField, value, !envelopeDirty)) {
                        finishEnvelope();
                        return true;
                    }
                    envelopeDirty = true;
                }
            } else if (value != owner.envelopeValue(dragField)) {
                dragPattern.editVoice(dragGroup, dragModel, dragField, value);
                owner.retainEnvelopeFocus(dragField);
                owner.audio.change(dragPattern);
                envelopeDirty = true;
                invalidate();
            }
        }
        if (released) finishEnvelope();
        return true;
    }

    private void showEnvelopeChoices(int index, String[] choices) {
        Pattern pattern = dragPattern;
        int group = dragGroup, model = dragModel, address = dragCell, field = dragField, initial = dragInitial;
        boolean lock = dragLock;
        int min = VoicePatch.min(field);
        showFieldChoices(editFieldX(index), editFieldY(index), editFieldHeight(), choices, initial - min, position -> {
            if (owner.pattern != pattern || owner.group != group || owner.page != TrkrActivity.EDIT
                    || pattern.group(group, 0) != model || owner.editingLocks() != lock
                    || (lock && owner.cell != address) || owner.focusedEnvelopeField() != field) return;
            int value = min + position;
            if (value == initial && field != FullTablePatch.MODEL) return;
            if (lock) {
                if (owner.writeVoiceLock(group, address, field, value, true)) owner.saveWorkspace();
            } else {
                pattern.editVoice(group, model, field, value);
                owner.retainEnvelopeFocus(field);
                owner.edited();
            }
        });
    }

    private void finishEnvelope() {
        if (envelopeDirty && dragPattern == owner.pattern) owner.saveWorkspace();
        envelopePointer = -1;
        dragPattern = null;
        envelopeDirty = false;
    }

    private void drawAdsrCurves(Canvas c, int group, boolean filter, boolean bypassed, long live) {
        boolean compare = false;
        for (int i = 0; i < (filter ? FILTER_TRACE_FIELDS.length : AMP_TRACE_FIELDS.length); ++i)
            if (i != (filter ? 6 : 5) && baseEnvelope[i] != cellEnvelope[i]) compare = true;
        int[] active = bypassed ? baseEnvelope : cellEnvelope;
        int[] reference = bypassed ? cellEnvelope : baseEnvelope;
        // Both traces use the same compressed elapsed-time axis.
        int end = Math.max(baseEnvelope[4] + baseEnvelope[3], cellEnvelope[4] + cellEnvelope[3]);
        int left = editLeft(), right = editRight();
        float timeScale = (right - left - 26f) / (float) Math.sqrt(Math.max(1, end));
        float plotTop = upper ? (sampleSoundEditor() ? 151.5f : 134.5f) : EDIT_PLOT_TOP;
        float plotEnd = upper ? upperEnvelopeRowTop(0) - EDIT_GAP : EDIT_PLOT_BOTTOM + 14;
        float bottom = upper ? plotEnd - 21 : EDIT_PLOT_BOTTOM;
        float traceHeight = upper ? bottom - (plotTop + 29) : EDIT_TRACE_HEIGHT;
        float titleY = plotTop + (upper ? 20 : 14);
        fill(c, left, plotTop, right - left, plotEnd - plotTop, PANEL);
        c.save();
        c.translate(left - DECK_LEFT, 0);
        for (int i = 0; i <= 4; ++i)
            fill(c, DECK_LEFT + 13, bottom - i * traceHeight / 4f, right - left - 26, 1, LINE);
        fill(c, envelopeX(active[4], timeScale), bottom - traceHeight, 1, traceHeight, DIM);
        text(c, filter ? "FILTER CUTOFF" : "AMPLITUDE", DECK_LEFT + 13, titleY, 13, DIM);
        rightText(c, end + " ms", right - (left - DECK_LEFT) - 12, bottom + 16, 13, DIM);
        float range = filter ? logOctaves(Math.max(40, .43f * owner.audio.sampleRate())) : 1f;
        if (compare) {
            drawAdsrTrace(c, reference, timeScale, DIM, true, filter, range, bottom, traceHeight);
            rightText(c, bypassed ? "Lock bypassed" : "Base reference", right - (left - DECK_LEFT) - 12, titleY, 13, DIM);
        }
        drawAdsrTrace(c, active, timeScale, COLORS[group], false, filter, range, bottom, traceHeight);
        if (live != 0) {
            int age = (int) (live & 0xffff) - 1;
            int value = (int) (live >>> 16 & 0xffff);
            int playedCell = (int) (live >>> 32 & 0xffff) - 1;
            float x = envelopeX(Math.min(age, end), timeScale);
            float level = filter ? logOctaves(value) / range : value / 10000f;
            float y = envelopeY(level, bottom, traceHeight);
            fill(c, x, bottom - traceHeight, 1, traceHeight, DIM);
            paint.setColor(COLORS[group]);
            c.drawCircle(x, y, 3.5f, paint);
            String valueLabel = filter ? value + " Hz" : Math.round(value / 100f) + " %";
            text(c, (playedCell >= 0 ? "LIVE " + coordinate(playedCell) : "LIVE") + "  ·  " + valueLabel,
                208, titleY, 12, HIT);
        } else if (filter && active[7] == 0 && active[8] == 0) {
            text(c, "Env 0  ·  Flat cutoff", 208, titleY, 13, DIM);
        }
        c.restore();
    }

    private static String crop(String text, int length) {
        return text.length() <= length ? text : text.substring(0, length - 1) + "…";
    }

    static String coordinate(int cell) {
        return "" + (char) ('A' + cell % Pattern.COLS) + (cell / Pattern.COLS + 1);
    }

    int atGrid(float x, float y) {
        if (x < UPPER_GRID_X || y < UPPER_GRID_Y
                || x >= UPPER_GRID_X + UPPER_GRID_W || y >= UPPER_GRID_Y + UPPER_GRID_H) return -1;
        int size = owner.pattern.gridSize();
        int row = (int) ((y - UPPER_GRID_Y) * size / UPPER_GRID_H);
        int column = (int) ((x - UPPER_GRID_X) * size / UPPER_GRID_W);
        return row * Pattern.COLS + column;
    }

    boolean capturingPath() { return capturePointer != -1; }

    private void addPoint(float x, float y, long now) {
        int cell = atGrid(x, y);
        if (cell < 0 || count >= path.length || (count > 0 && path[count - 1] == cell)) return;
        path[count] = cell;
        time[count++] = now;
        owner.selectGridCell(cell);
        if ((!editOnTap || count > 1) && capturePlane == 0
            && !owner.audio.playing && now - lastPreview >= 28) {
            lastPreview = now;
            owner.audio.preview(captureGroup, cell);
        }
    }

    private void follow(float screenX, float screenY, long now) {
        if (holdingCell) {
            float dx = screenX - downX, dy = screenY - downY;
            if (dx * dx + dy * dy <= touchSlopSquared) return;
            cancelCellHold();
        }
        float x = (screenX - x0) / scale, y = (screenY - y0) / scale;
        int segments = Math.max(1, Math.min(256,
            (int) Math.ceil(Math.max(Math.abs(x - previousX), Math.abs(y - previousY)) / 7)));
        for (int step = 1; step <= segments; ++step) {
            float f = step / (float) segments;
            addPoint(previousX + (x - previousX) * f, previousY + (y - previousY) * f,
                previousTime + (now - previousTime) * step / segments);
        }
        previousX = x;
        previousY = y;
        previousTime = now;
    }

    private void handoffPath(MotionEvent event, int liftedPointer) {
        int next = liftedPointer == 0 ? 1 : 0;
        capturePointer = event.getPointerId(next);
        // Start at the remaining finger's cell without interpolating across the gap.
        previousX = (event.getX(next) - x0) / scale;
        previousY = (event.getY(next) - y0) / scale;
        previousTime = event.getEventTime();
        editOnTap = false;
        addPoint(previousX, previousY, previousTime);
        invalidate();
    }

    private void cancelCellHold() {
        if (holdingCell) removeCallbacks(cellHold);
        holdingCell = false;
    }

    private void editHeldCell() {
        if (!holdingCell || owner.song.active() || owner.pattern != capturePattern) return;
        cancelCellHold();
        holdConsumed = true;
        capturePointer = -1;
        count = 0;
        if (capturePlane == 3 && !editOnTap) owner.openBurst(path[0]);
        else owner.editCellValue(capturePlane, path[0], captureGroup);
        invalidate();
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!event.isFromSource(InputDevice.SOURCE_CLASS_POINTER)) return false;
        if (upper && scale > 0 && performance.touch(event)) return true;
        if (scale <= 0 || owner.modalEditorOpen() || owner.sceneLoading) return true;
        if (upper && owner.chainsPanel) return chainSurface.touch(event);
        if (upper && owner.outputPanel) return outputSurface.touch(event);
        if (upper && owner.bankMixer) return touchBankMixer(event);
        if (upper && owner.surface == TrkrActivity.GEOMETRY) return pathSurface.touchGeometry(event);
        if (upper && owner.showingWarpEditor()) return touchUpperWarps(event);
        if (upper && owner.upperSoundPanel()) return touchUpperSound(event);
        if (upper && owner.upperMixerPanel()) return touchUpperMixer(event);
        if (upper && owner.upperTimingPanel()) return touchUpperTiming(event);
        if (!upper && console.full())
            return console.touchInlineValue(event) || console.touch(event, touchSlopSquared);
        if (upper && owner.metersVisible) {
            cancelCellHold();
            capturePointer = -1;
            count = 0;
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downX = event.getX();
                downY = event.getY();
            } else if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                float dx = event.getX() - downX, dy = event.getY() - downY;
                if (dx * dx + dy * dy <= touchSlopSquared) {
                    performClick();
                    float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
                    boolean wasMix = showingMixMeters();
                    int action = headMeters.tap(x, y);
                    if (wasMix != showingMixMeters()) enableMeterCapture(true);
                    if (action >= 0) owner.selectHead(action);
                    else invalidate();
                }
            }
            return true;
        }
        if (owner.clipboardOpen) {
            if (upper) {
                if (touchClipboardGrid(event)) return true;
            } else {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    downX = event.getX();
                    downY = event.getY();
                } else if (action == MotionEvent.ACTION_UP) {
                    float dx = event.getX() - downX, dy = event.getY() - downY;
                    if (dx * dx + dy * dy <= touchSlopSquared) {
                        performClick();
                        tapClipboard((event.getX() - x0) / scale, (event.getY() - y0) / scale);
                    }
                }
                return true;
            }
        }
        if (upper && owner.clipboardOpen) return true;
        if (upper && owner.song.active()) {
            cancelCellHold();
            count = 0;
            capturePointer = -1;
        }
        if (capturePointer != -1 && capturePattern != owner.pattern) {
            cancelCellHold();
            count = 0;
            capturePointer = -1;
            holdConsumed = true;
            invalidate();
        }
        if (!upper && !owner.bankPicker && !owner.upperSoundPanel() && (touchInlineNumber(event, this::inlineNumberAt)
                || touchTempo(event) || touchEnvelope(event) || (!owner.upperMixerPanel() && touchMixer(event)))) return true;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) holdConsumed = false;
        if (holdConsumed) return true;
        if (action == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            downY = event.getY();
            float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
            int address = upper ? atGrid(x, y) : -1;
            if (address >= 0 && owner.editingLocks()) {
                owner.selectLockCell(address);
                holdConsumed = true;
                return true;
            }
            if (address >= 0 && !owner.song.active()) {
                count = 0;
                capturePointer = event.getPointerId(0);
                capturePattern = owner.pattern;
                capturePlane = owner.activeSheet();
                captureGroup = owner.group;
                editOnTap = owner.page == TrkrActivity.TABLE;
                holdingCell = editOnTap || capturePlane == Pattern.MICROTIME || capturePlane == 3 || (capturePlane == 0 && capturePattern.slices(captureGroup));
                downX = event.getX();
                downY = event.getY();
                previousX = x;
                previousY = y;
                previousTime = event.getEventTime();
                lastPreview = previousTime - 28;
                addPoint(x, y, previousTime);
                if (holdingCell) postDelayed(cellHold, ViewConfiguration.getLongPressTimeout());
                invalidate();
            }
        } else if (action == MotionEvent.ACTION_CANCEL) {
            cancelCellHold();
            capturePointer = -1;
            count = 0;
            invalidate();
        } else if (capturePointer != -1) {
            int pointer = event.findPointerIndex(capturePointer);
            if (pointer < 0) return true;
            if (action == MotionEvent.ACTION_POINTER_DOWN) {
                cancelCellHold();
                follow(event.getX(pointer), event.getY(pointer), event.getEventTime());
                invalidate();
            } else if (action == MotionEvent.ACTION_MOVE) {
                for (int h = 0; h < event.getHistorySize(); ++h)
                    follow(event.getHistoricalX(pointer, h), event.getHistoricalY(pointer, h), event.getHistoricalEventTime(h));
                follow(event.getX(pointer), event.getY(pointer), event.getEventTime());
                invalidate();
            } else if (action == MotionEvent.ACTION_UP
                || (action == MotionEvent.ACTION_POINTER_UP && event.getActionIndex() == pointer)) {
                follow(event.getX(pointer), event.getY(pointer), event.getEventTime());
                if (action == MotionEvent.ACTION_POINTER_UP) {
                    cancelCellHold();
                    handoffPath(event, pointer);
                    return true;
                }
                if (holdingCell && event.getEventTime() - time[0] >= ViewConfiguration.getLongPressTimeout()) {
                    editHeldCell();
                    if (holdConsumed) return true;
                }
                cancelCellHold();
                capturePointer = -1;
                if (editOnTap && count == 1) {
                    if (capturePlane == 0) owner.toggleHit();
                    else owner.invalidateControls();
                } else {
                    owner.pattern.record(capturePlane, captureGroup, path, time, count, event.getEventTime());
                    if (count > 1) owner.fillPath(capturePlane, captureGroup);
                    if (upper) android.util.Log.i("TRKR", "Upper grid " + Pattern.PADS[captureGroup]
                        + " " + Pattern.ROLES[capturePlane] + " visits=" + count
                        + " first=" + coordinate(path[0]) + " last=" + coordinate(path[count - 1]));
                    owner.edited();
                    if (count == 1 && capturePlane == 0 && owner.audio.playing) owner.audio.playPad(captureGroup);
                }
                count = 0;
            }
        } else if (action == MotionEvent.ACTION_UP) {
            performClick();
            float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
            if (upper) {
                tapUpper(x, y);
            } else {
                float dx = event.getX() - downX, dy = event.getY() - downY;
                if ((owner.page != TrkrActivity.EDIT && owner.page != TrkrActivity.TIMING)
                        || dx * dx + dy * dy <= touchSlopSquared) tapLower(x, y);
            }
        }
        return true;
    }

    private boolean touchUpperMixer(MotionEvent event) {
        cancelCellHold();
        capturePointer = -1;
        count = 0;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_CANCEL) mixerTapPending = false;
        if (touchMixer(event)) return true;
        if (action == MotionEvent.ACTION_DOWN) {
            mixerTapPending = true;
            downX = event.getX();
            downY = event.getY();
        } else if (action == MotionEvent.ACTION_UP && mixerTapPending) {
            mixerTapPending = false;
            float dx = event.getX() - downX, dy = event.getY() - downY;
            if (dx * dx + dy * dy > touchSlopSquared) return true;
            float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
            if (x < DECK_LEFT || x >= panelRight()) return true;
            performClick();
            if (wideBack(x, y)) owner.closeMixer();
            else tapMixerContents(x, mixerY(event, 0));
        }
        return true;
    }

    private boolean touchUpperSound(MotionEvent event) {
        cancelCellHold();
        count = 0;
        capturePointer = -1;
        if (touchInlineNumber(event, this::inlineNumberAt) || touchEnvelope(event)) return true;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            downY = event.getY();
        } else if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            float dx = event.getX() - downX, dy = event.getY() - downY;
            if (dx * dx + dy * dy > touchSlopSquared) return true;
            float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
            if (x < DECK_LEFT || x >= panelRight()) return true;
            performClick();
            if (wideBack(x, y))
                owner.closeSoundEditor();
            else if (sampleSoundEditor() && numberAt(x, y, WIDE_BACK - (WIDE_RIGHT - WIDE_BACK) - WIDE_GAP,
                    WIDE_HEAD_TOP, WIDE_RIGHT - WIDE_BACK, WIDE_HEAD_HEIGHT))
                owner.openSamplePlayback();
            else {
                int slot = editFooterSlot(x, y);
                if (slot >= 0) tapFooter(slot);
                else tapEnvelope(x, y);
            }
        }
        return true;
    }

    private void tapUpper(float x, float y) {
        if (y >= UPPER_CONTROL_Y && y < UPPER_CONTROL_Y + UPPER_CONTROL_H) {
            if (performance.available() && ((x >= DRAW_X && x < DRAW_X+TOOL_WIDTH)
                    || (x >= PERFORM_X && x < PERFORM_X+TOOL_WIDTH))) {
                performance.release();
                performance.enabled = x >= PERFORM_X;
                invalidate();
            } else if (x >= UPPER_LOCK_X && x < UPPER_LOCK_X + UPPER_LOCK_W && showsLocksButton()) owner.toggleLocksView();
            else if (x >= UPPER_GLIDE_X && x < UPPER_GLIDE_X + UPPER_GLIDE_W && owner.editingLocks())
                owner.togglePatternLockGlide();
            else if (x >= UPPER_CELL_GLIDE_X && x < UPPER_CELL_GLIDE_X + UPPER_CELL_GLIDE_W && owner.editingLocks())
                owner.toggleLockGlide();
            else if (x >= UPPER_CLEAR_CELL_X && x < UPPER_CLEAR_CELL_X + UPPER_CLEAR_CELL_W && owner.editingLocks())
                owner.clearCellLocks();
            else if (x >= UPPER_FILTER_X && x < UPPER_FILTER_X + UPPER_FILTER_W && owner.editingLocks()) {
                owner.lockValueView = !owner.lockValueView;
                owner.invalidateControls();
            }
        } else if (x >= UPPER_LEFT && x < UPPER_RIGHT && y >= PLANE_Y && y < PLANE_BOTTOM) {
            if (owner.clipboardOpen) return;
            owner.selectGridSheet(panelColumnAt(x, owner.sheetCount()));
        }
    }

    private void tapLower(float x, float y) {
        if (console.tapHeader(x, y)) return;
        if (y >= footerTop() && y < footerBottom()) {
            int slot = footerSlot(x, y);
            if (slot >= 0 && (!owner.upperSoundPanel() || slot == FOOT_PLAY)) tapFooter(slot);
            return;
        }
        if (owner.page == TrkrActivity.TIMING && owner.timingMidi && console.tapMidiBack(x, y)) return;
        if (x < DECK_LEFT || x >= DECK_RIGHT) return;
        if (owner.page == TrkrActivity.ENGINE && compactBackAt(x, y, 68)) {
            console.back();
            return;
        }
        if (owner.page == TrkrActivity.EDIT && y >= TAB_BOTTOM && y < SOUND_NAV_BOTTOM) {
            int tabs = owner.page == TrkrActivity.EDIT && owner.soundBrowser == null ? 4 : 3;
            int section = columnAt(x, tabs);
            if (section < 0 || section >= tabs || x >= columnX(section, tabs) + columnWidth(tabs)) return;
            if (owner.editingLocks() && section != 3) return;
            if (owner.soundBrowser != null) {
                if (section == 0) return;
                owner.closeSoundBrowser();
            }
            owner.selectSoundSection(section);
            return;
        }
        if (owner.upperSoundPanel()) return;
        if (owner.page == TrkrActivity.EDIT) { tapEnvelope(x, y); return; }
        if (owner.page == TrkrActivity.PROJECT) { tapProject(x, y); return; }
        if (owner.page == TrkrActivity.TIMING) { tapTimingDesk(x, y); return; }
        if (owner.page == TrkrActivity.MIXER) { tapMixerControls(x, y); return; }
        if (y >= TAB_BOTTOM && y < DECK_HEAD_BOTTOM) {
            if (x >= DECK_HEAD_LEFT) {
                owner.group = (int) (x - DECK_HEAD_LEFT) / DECK_HEAD_WIDTH;
                owner.invalidateControls();
            }
            return;
        }
        if (owner.page == TrkrActivity.ENGINE) tapEngine(x, y);
    }

    private void tapFooter(int slot) {
        if (slot == FOOT_PLAY) {
            if (owner.song.active()) owner.song.togglePlay();
            else owner.togglePlay();
        } else if (owner.clipboardOpen) {
            tapClipboardFooter(slot);
        } else if (owner.page == TrkrActivity.EDIT) {
            tapEditAction(slot);
        } else if ((slot == FOOT_LEFT || slot == FOOT_MIDDLE)
                && (owner.page == TrkrActivity.PROJECT && !owner.sceneLibrary && owner.song.arrangement()
                    || owner.page == TrkrActivity.TIMING && owner.song.active())) {
            if (slot == FOOT_LEFT && owner.recording.recording()) owner.recording.open();
            else if (slot == FOOT_MIDDLE && owner.song.resampling()) owner.song.toggleResample();
        } else if (owner.page == TrkrActivity.ENGINE && slot == FOOT_AUDITION) {
            owner.audio.auditionEngine(owner.group);
        } else if (owner.song.active() && slot == FOOT_RIGHT) {
            owner.song.exit();
        }
    }

    boolean moveConsoleFocus(int dx, int dy, boolean request) { return console.moveFocus(dx, dy, request); }
    boolean hasConsoleFocus() { return console.focused(); }
    boolean showingConsoleProjectDetail() { return console.projectDetail(); }
    boolean leaveConsoleFocus() { return console.leaveFocus(); }
    boolean activateConsoleFocus() { return console.activateFocus(); }

    boolean backFromConsoleDetail() { return console != null && console.back(); }
    void openConsoleTiming() { console.openTiming(); }
    void openSamplePlayback() { console.openSamplePlayback(); }
    void openOutput(boolean routing) { outputSurface.open(routing); }
    boolean outputKey(KeyEvent event) { return outputSurface.key(event); }
    void openChainList() { chainSurface.openList(); }
    boolean chainKey(KeyEvent event) { return chainSurface.key(event); }

    private static final String[] CONSOLE_EFFECTS = {"PRIORITY", "DRUM BUS", "DELAY", "REVERB", "HIGH PASS"};

    String[] consoleEffects() { return CONSOLE_EFFECTS; }

    void openPitchScale() { owner.choosePitchTable(false); }

    void openConsoleCellEffect(int action) {
        if (action == 0) owner.chooseCellFx(owner.cell);
        else if (action == 1) owner.openBurst(owner.cell);
        else if (action == 2) owner.editGlitch();
    }

    void openConsoleMixer(int tab) {
        owner.openGridEditor();
        owner.selectDeckPage(TrkrActivity.MIXER);
        if (owner.page != TrkrActivity.MIXER) return;
        owner.mixEditorVisible = true;
        touchMixerFocus(MIX_TABS_FOCUS, 0);
        selectMixerTab(tab, false);
        if (tab == LEVELS_TAB && owner.pattern.internal(owner.group)) {
            mixer.row = MIX_FIELDS_FOCUS;
            mixer.field = PAN_FOCUS;
            mixer.visible = true;
        }
    }

    void selectConsoleEffect(int effect) {
        owner.openGridEditor();
        owner.mixEditorVisible = true;
        owner.finishMixerDrag();
        touchMixerFocus(MIX_PAGES_FOCUS, 0);
        mixer.effect = effect;
        owner.invalidateControls();
    }

    private static int headRateIndex(int rate) {
        for (int i = 0; i < HEAD_RATE_ORDER.length; ++i)
            if (HEAD_RATE_ORDER[i] == rate) return i;
        return 3;
    }

    private static boolean numberAt(float x, float y, int left, float top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    private InlineNumber inlineNumberAt(float x, float y) {
        if (owner.song.active() || owner.soundBrowser != null) return null;
        Pattern pattern = owner.pattern;
        int page = owner.page, head = owner.group;
        if (page == TrkrActivity.ENGINE) {

            int left = columnX(2, 3);
            if (owner.usesHeadMap(head) && !owner.fileSlices(head) && numberAt(x, y, left, ENGINE_COUNT_Y, columnWidth(3), ROW_HEIGHT))
                return new InlineNumber(left, ENGINE_COUNT_Y, columnWidth(3), 2, 16, pattern.group(head, 5), next -> {
                    if (owner.pattern != pattern || owner.group != head || owner.page != page || !owner.usesHeadMap(head)
                            || owner.fileSlices(head)) return;
                    pattern.setGroup(head, 5, next);
                    owner.edited();
                }).resetTo(pattern, 0x2000 + head, 8);
        } else if (page == TrkrActivity.EDIT && owner.envelopeMode() == 2) {
            int[] fields = owner.envelopeFields();
            int i = fields.length + 1, left = editFieldX(i), top = editFieldY(i);
            if (canTuneTransients(fields) && numberAt(x, y, left, top, editFieldWidth(), mapFieldHeight()))
                return new InlineNumber(left, top, editFieldWidth(), 0, 100, owner.transientSensitivity(head), next -> {
                    if (owner.pattern == pattern && owner.group == head && owner.page == page
                            && owner.envelopeMode() == 2 && canTuneTransients(owner.envelopeFields()))
                        owner.setTransientSensitivity(head, next);
                }).resetTo(pattern, 0x3000 + head, TrkrAudio.DEFAULT_TRANSIENT_SENSITIVITY);
        } else if (page == TrkrActivity.TIMING && owner.timingWarps) {
            return warpNumberAt(x, y);
        }
        return null;
    }

    private InlineNumber warpNumberAt(float x, float y) {
        SongDesk desk = owner.song;
        SongWarps shape = desk.library.warpDraft;
        int pass = desk.warpPass, type = shape.value(pass, SongWarps.TYPE);
        int column = panelColumnAt(x, 4), left = panelColumnX(column, 4), width = panelColumnWidth(4), top, field;
        if (x < DECK_LEFT || x >= panelRight()) return null;
        if (column > 0 && numberAt(x, y, left, WARP_FIELD_Y, width, ROW_HEIGHT)) {
            field = WARP_FIELDS[column];
            top = WARP_FIELD_Y;
        } else if (type != SongWarps.BYPASS && numberAt(x, y, left, WARP_DETAIL_Y, width, ROW_HEIGHT)) {
            if (column == 0) field = SongWarps.REPEAT;
            else if (type == SongWarps.DRAWN) field = SongWarps.FIRST_POINT + column - 1;
            else if (column == 1) field = type == SongWarps.CURVE ? SongWarps.SHAPE : SongWarps.GRID;
            else if (column == 2 && type == SongWarps.EUCLID) field = SongWarps.PULSES;
            else return null;
            top = WARP_DETAIL_Y;
        } else return null;
        return new InlineNumber(left, top, width, shape.min(pass, field), shape.max(pass, field),
            shape.value(pass, field), next -> {
                if ((owner.showingWarpEditor() || owner.page == TrkrActivity.TIMING && owner.timingWarps) && desk.warpPass == pass)
                    desk.updateWarpField(shape, pass, field, next);
            }).resetTo(shape, 32 * pass + field, SongWarps.initialValue(pass, field));
    }

    private void tapEngine(float x, float y) {
        Pattern p = owner.pattern;
        int g = owner.group;
        boolean regions = Pattern.usesRegions(p.group(g, 0));
        int column = columnAt(x, regions ? 3 : 2);
        if (rowAt(y, FIRST_ROW)) {
            if (columnAt(x, 2) == 0) p.cycleMode(g);
            else { owner.showOutput(true); return; }
        } else if (rowAt(y, SECOND_ROW)) {
            if (column == 0 && regions && owner.bankMode() == TrkrBanks.Mode.SAMPLE) owner.editSlices();
            return;
        } else if (rowAt(y, THIRD_ROW)) {
            if (column == 2 && owner.usesHeadMap(g)) owner.toggleFileSlices();
            return;
        } else return;
        owner.edited();
    }

    private void tapEnvelope(float x, float y) {
        if (upper && (x < EDIT_LEFT || x >= EDIT_RIGHT)) return;
        if (!upper && y >= TAB_BOTTOM && y < EDIT_MODE_TOP) {
            if (x >= DECK_HEAD_LEFT) {
                owner.group = (int) (x - DECK_HEAD_LEFT) / DECK_HEAD_WIDTH;
                owner.envelopeEditing = false;
                owner.invalidateControls();
            }
        } else if (y >= (upper ? 77 : EDIT_MODE_TOP) && y < editModeBottom()) {
            int mode = (int) ((x - editLeft()) * editModeCount() / (editRight() - editLeft() + EDIT_GAP));
            if (mode == 2 && !Pattern.hasEngineControls(owner.pattern.group(owner.group, 0))) return;
            owner.selectEnvelopeMode(mode);
            owner.invalidateControls();
        } else if (upper ? showsEditNavigation() && y >= editNavigationTop() && y < editNavigationTop() + EDIT_NAV_HEIGHT
                : y >= EDIT_PAGE_TOP && y < EDIT_PAGE_BOTTOM && showsEditNavigation()) {
            int arrowWidth = upper ? EDIT_NAV_WIDTH : EDIT_PAGE_ARROW;
            if (x < editLeft() + arrowWidth) owner.changeEnginePage(-1);
            else if (x >= editRight() - arrowWidth) owner.changeEnginePage(1);
        }
    }

    private void tapEditAction(int slot) {
        if (slot == FOOT_AUDITION) {
            if (owner.editingLocks()) owner.audio.preview(owner.group, owner.cell);
            else owner.audio.auditionEngine(owner.group);
        } else if (owner.editingLocks()) {
            if (slot == FOOT_LEFT) owner.undoVoiceLock();
            else if (slot == FOOT_MIDDLE) owner.bypassLocks();
            else if (slot == FOOT_RIGHT) owner.resetEnvelopeField();
        } else if (slot == FOOT_LEFT) {
            owner.resetEnvelopeField();
        } else if (slot == FOOT_MIDDLE) {
            owner.randomizeEnvelopePage();
        } else if (slot == FOOT_BROWSE) {
            owner.openSoundBrowser();
        } else if (slot == FOOT_SLICE) {
            owner.editSlices();
        } else if (slot == FOOT_RIGHT) {
            owner.saveSoundPreset();
        }
    }
}
