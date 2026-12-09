package com.s3g.trkr;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import java.util.Arrays;

final class TrkrView extends PanelView {
    private static final String[] PAGES = {"HEAD", "TABLE", "ENGINE", "EDIT", "MIX", "TIMING", "PROJECT"};
    private static final int TAB_TOP = 7, TAB_BOTTOM = 64, PRIMARY_TAB_SIZE = 17;
    private static final int UPPER_LEFT = 24, UPPER_RIGHT = 936, UPPER_CONTROL_Y = 495, UPPER_CONTROL_H = 38;
    private static final int UPPER_GRID_X = 56, UPPER_GRID_Y = 77, UPPER_GRID_W = 880, UPPER_GRID_H = 378;
    private static final int UPPER_STATUS_BASELINE = UPPER_CONTROL_Y + 24;
    private static final int UPPER_CONTROL_GAP = 12;
    private static final int UPPER_BEAT_W = 94, UPPER_BEAT_X = UPPER_RIGHT - UPPER_BEAT_W;
    private static final int UPPER_BPM_W = 87, UPPER_BPM_X = UPPER_BEAT_X - UPPER_CONTROL_GAP - UPPER_BPM_W;
    private static final int UPPER_SIZE_W = 126, UPPER_SIZE_X = UPPER_BPM_X - UPPER_CONTROL_GAP - UPPER_SIZE_W;
    private static final int UPPER_LOCK_W = 105, UPPER_LOCK_X = UPPER_SIZE_X - UPPER_CONTROL_GAP - UPPER_LOCK_W;
    private static final int UPPER_CLEAR_CELL_W = 114, UPPER_CLEAR_CELL_X = UPPER_LOCK_X - UPPER_CONTROL_GAP - UPPER_CLEAR_CELL_W;
    private static final int UPPER_FILTER_W = 109, UPPER_FILTER_X = UPPER_CLEAR_CELL_X - UPPER_CONTROL_GAP - UPPER_FILTER_W;
    private static final int UPPER_GLIDE_W = 92, UPPER_GLIDE_X = UPPER_FILTER_X - UPPER_CONTROL_GAP - UPPER_GLIDE_W;
    private static final int UPPER_CELL_GLIDE_X = UPPER_LEFT, UPPER_CELL_GLIDE_W = UPPER_GLIDE_X - UPPER_CONTROL_GAP - UPPER_LEFT;
    private static final int PLANE_Y = 7, PLANE_BOTTOM = 54, PLANE_PITCH = 230;
    private static final int DECK_HEAD_LEFT = 320, DECK_HEAD_WIDTH = 70;
    private static final int DECK_HEAD_BOTTOM = 122, ROW_HEIGHT = 56;
    private static final int FIRST_ROW = 128, SECOND_ROW = 196, THIRD_ROW = 264, FOURTH_ROW = 332;
    private static final int ENGINE_COUNT_Y = 398;
    private static final int TABLE_FILL_Y = 209, TABLE_PARAM_Y = 274, TABLE_BIAS_Y = 336;
    private static final int TABLE_CONTEXT_Y = 350, TABLE_SCOPE_Y = 398;
    private static final int TABLE_RANDOM = 0, TABLE_EUCLID = 1, TABLE_VALUES = 2;
    private static final int EDIT_MODE_TOP = DECK_HEAD_BOTTOM, EDIT_MODE_BOTTOM = 180;
    private static final int EDIT_PAGE_TOP = 183, EDIT_PAGE_BOTTOM = 241, EDIT_PAGE_ARROW = 58;
    private static final int EDIT_FIELD_STRIDE = 144, EDIT_FIELD_WIDTH = 138, EDIT_TRACK_INSET = 9;
    private static final int EDIT_PLOT_TOP = 185, EDIT_PLOT_BOTTOM = 289, EDIT_TRACE_HEIGHT = 82;
    private static final String[] AMP_LABELS = {"Attack", "Decay", "Sustain", "Release", "Gate", "Tune"};
    private static final String[] FILTER_LABELS = {"Attack", "Decay", "Sustain", "Release", "Cutoff", "Resonance", "Peak Cutoff", "Env amount"};
    private static final int MIX_WIDTH = 132, MIX_STRIDE = 145;
    private static final int OUTPUT_Y = 122, OUTPUT_HEIGHT = 56, OUTPUT_WIDTH = 218;
    private static final int LEVEL_TOP = 239, LEVEL_BOTTOM = 311, PAN_TOP = 326, PAN_BOTTOM = 405;
    private static final int MIX_STRIP_TOP = 180, MIX_STRIP_HEIGHT = 56, MIX_BUTTON_TOP = 413;
    private static final int XY_TAB = 0, LEVELS_TAB = 1, SENDS_TAB = 2, EFFECTS_TAB = 3, METERS_TAB = 4;
    private static final String[] MIX_VIEWS = {"XY FX", "LEVELS", "SENDS", "EFFECTS", "METERS"};
    private static final int[] EFFECT_PAGES = {
        MixEffects.CUES, MixEffects.PRIORITY, MixEffects.DRUM_BUS,
        MixEffects.DELAY, MixEffects.REVERB, MixEffects.HIGH_PASS
    };
    private static final int MIX_LEVEL = 0, MIX_PAN = 1, MIX_SEND = 2, MIX_EFFECT = 3, MIX_HIGH_PASS = 4, MIX_ZONE = 5, MIX_CUE = 6;
    private static final int MIX_TABS_FOCUS = 0, MIX_MASTER_FOCUS = 1, MIX_PAGES_FOCUS = 2, MIX_FIELDS_FOCUS = 3;
    private static final int LEVEL_FOCUS = 0, PAN_FOCUS = 1, MUTE_SOLO_FOCUS = 2;
    private static final int HIGH_PASS_CONTROL_Y = 404, HIGH_PASS_TRACK_X = DECK_LEFT + 12;
    private static final int HIGH_PASS_TRACK_W = DECK_WIDTH - 24;
    private static final float HIGH_PASS_OFF = .05f;
    private static final int[] HIGH_PASS_PLOT_HZ = {10, 20, 50, 100, 200, 500, 1000};
    private static final String[] HIGH_PASS_PLOT_LABEL = {"10", "20", "50", "100", "200", "500", "1K"};
    private static final int SEND_TOP = 233, SEND_STRIDE = 58, SEND_HEIGHT = 52;
    private static final int EFFECT_TOP = 236, EFFECT_STRIDE = 76, EFFECT_HEIGHT = 68;
    private static final int XY_EFFECT_STRIDE = 60, XY_EFFECT_HEIGHT = 56;
    private static final int EFFECT_COLUMNS = 3, EFFECT_COLUMN_STRIDE = 196, EFFECT_WIDTH = 175;
    private static final int EFFECT_TRACK_INSET = 13, EFFECT_TRACK_WIDTH = EFFECT_WIDTH - 2 * EFFECT_TRACK_INSET;
    private static final int[] HEAD_RATE_ORDER = {3, 4, 0, 1, 5, 2, 6, 7, 8};
    private static final String[] HEAD_RATE_LABELS = {
        "¼×  ·  1/4", "⅓×  ·  3/16", "½×  ·  1/8", "1×  ·  1/16", "1½×  ·  1/16T",
        "2×  ·  1/32", "3×  ·  1/32T", "4×  ·  1/64", "8×  ·  1/128"
    };
    private static final int RATE_COLUMN = 1, RATE_COLUMNS = 3;
    private static final int TOOLS_SCOPE_Y = 78, TOOLS_HISTORY_Y = 370;
    private static final int HISTORY_BUTTON_Y = TOOLS_HISTORY_Y + 18;
    private static final int TOOLS_CLOSE_X = 414, TOOLS_CLOSE_Y = 11;
    private static final String TABLE_CONTROLS = "D-pad selects  ·  Left stick edits";
    private static final int BROWSER_ENGINE = 70, BROWSER_ENGINE_HEIGHT = 56, BROWSER_TYPE = 126, BROWSER_FILTER_HEIGHT = 56;
    private static final int ENGINE_PICKER_COLUMNS = 2;
    private static final int ENGINE_PICKER_TOP = 158, ENGINE_PICKER_STRIDE = 34, ENGINE_PICKER_GAP = 4;
    private static final int BROWSER_PRESETS = 194, BROWSER_ROW = 64, BROWSER_LIST_RIGHT = 536;
    private static final int BROWSER_END = BROWSER_PRESETS + SoundBrowser.VISIBLE_ROWS * BROWSER_ROW;
    private static final int BROWSER_SCROLL_MID = (BROWSER_PRESETS + BROWSER_END) / 2;
    private static final int SONG_ROW_ACTION_Y = 126;
    private static final int SONG_ROWS_Y = 200, SONG_ROW_STRIDE = 43, SONG_NAV_Y = 418;
    private static final int HEAD_TIMING_Y = 218, HEAD_TIMING_STRIDE = 81, HEAD_TIMING_HEIGHT = 75;
    private static final int HEAD_BYPASS_X = 484;
    private static final String[] HEAD_TIMING_MODES = {"STRAIGHT", "DRAWN", "WARP"};
    private static final int WARP_PLOT_Y = 205, WARP_PLOT_HEIGHT = 87, WARP_PASS_Y = 294;
    private static final int WARP_FIELD_Y = 354, WARP_DETAIL_Y = 414;
    private static final int[] WARP_FIELDS = {SongWarps.TYPE, SongWarps.FROM, SongWarps.TO, SongWarps.MIX};
    private static final String[] PROJECT_VIEWS = {"Patterns", "Kits", "Song", "Files"}, TIMING_VIEWS = {"Clock", "Warps"};
    private static final int FILE_PROJECT_Y = 153, FILE_PACK_Y = 234, FILE_SHEET_Y = 315, FILE_SHARE_Y = 396;
    private static final int CLOCK_BPM_Y = 154, CLOCK_WARP_Y = 289;
    private static final int CLOCK_BPM_HEIGHT = 92;
    private static final float BPM_FINE_DISTANCE = 2f, BPM_ACCELERATION_START = 48f, BPM_ACCELERATION_DISTANCE = 72f;
    private final TrkrActivity owner;
    private final float[] pageTabLeft = new float[PAGES.length];
    private float pageTabGap;
    private final boolean upper;
    private final HeadMeters headMeters;
    private final FxZoneField fxZoneField;
    private final int touchSlopSquared;
    private final Runnable cellHold = this::editHeldCell;
    private final Paint cellInk = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path warpTrace = new Path(), highPassTrace = new Path();
    private final int[] baseEnvelope = new int[FILTER_TRACE_FIELDS.length], cellEnvelope = new int[FILTER_TRACE_FIELDS.length];
    private final int[] path = new int[Pattern.POINTS];
    private final long[] time = new long[Pattern.POINTS];
    private final int[] pathGroups = new int[Pattern.CELLS];
    private final int[] headPositions = new int[Pattern.GROUPS], timingVisits = new int[Pattern.POINTS];
    private final String[] labels = new String[Pattern.CELLS];
    private final boolean[] lockLabels = new boolean[Pattern.CELLS];
    private int capturePlane, captureGroup, count, capturePointer = -1, clipboardPointer = -1;
    private int mixPointer = -1, mixGroup, mixControl, mixTarget;
    private int mixView = LEVELS_TAB, effectPage, xyPage, cueSlot;
    private int mixFocusRow = MIX_TABS_FOCUS, mixTabFocus = LEVELS_TAB, mixFieldFocus;
    private boolean mixFocusVisible, mixAdjusting, mixSoloFocus;
    private boolean mixDirty;
    private TrkrAudio.Output highPassProfile;
    private int envelopePointer = -1, dragField, dragGroup, dragModel, dragInitial, dragCell;
    private boolean envelopeDirty, dragLock, dragTrack, dragThumb;
    private int dragIndex;
    private float dragThumbOffset;
    private SoundBrowser browserTouch;
    private int browserScroll;
    private float browserDownY;
    private boolean browserDragging;
    private float paramX, paramY;
    private Pattern dragPattern;
    private Pattern tempoPattern;
    private int tempoPointer = -1, startBpm;
    private float tempoX, tempoY;
    private boolean tempoDragging, tempoVertical;
    private int lastPlane = -1, lastGroup = -1, lastEdit = -1, lastLockField = Pattern.NO_LOCK;
    private boolean lastLocksView;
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
        headMeters = upper ? new HeadMeters(this) : null;
        fxZoneField = upper ? new FxZoneField(this) : null;
        int touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        touchSlopSquared = touchSlop * touchSlop;
        useDeckTypography();
        if (!upper) layoutPageTabs();
        if (upper) {
            cellInk.setTypeface(Typeface.createFromAsset(context.getAssets(), "fonts/IBMPlexMono-Medium.ttf"));
            cellInk.setTextAlign(Paint.Align.CENTER);
        }
        setContentDescription(upper ? "TRKR value table. Drag to record a path."
            : "TRKR head, table, engine, sound editor and mixer controls");
    }

    @Override protected void onDraw(Canvas canvas) {
        beginPanel(canvas, upper ? 960 : WIDTH);
        if (upper) drawUpper(canvas);
        else drawLower(canvas);
        canvas.restore();
    }

    boolean showingMixMeters() { return headMeters.showingMix(); }
    void resetFxZoneField() { fxZoneField.reset(owner); }

    void enableMeterCapture(boolean enabled) {
        headMeters.resetMix();
        owner.audio.enableMeters(enabled, showingMixMeters());
    }

    private void drawUpper(Canvas c) {
        if (owner.fxZonesVisible) {
            fxZoneField.draw(c, owner);
            return;
        }
        Pattern pattern = owner.song.shownPattern();
        if (owner.metersVisible) {
            headMeters.draw(c, pattern, owner.group, owner.meterReadout, owner.audio);
            return;
        }
        fill(c, UPPER_LEFT, PLANE_BOTTOM - 1, UPPER_RIGHT - UPPER_LEFT, 1, LINE);
        for (int i = 0; i < Pattern.PLANES; ++i)
            deckTab(c, pattern.role(i, owner.group), UPPER_LEFT + PLANE_PITCH * i, PLANE_PITCH - 8,
                PLANE_Y + 30, PLANE_BOTTOM, owner.plane == i);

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
                deckAction(c, "Cell glide", UPPER_CELL_GLIDE_X, UPPER_CONTROL_Y, UPPER_CELL_GLIDE_W, UPPER_CONTROL_H,
                    pattern.voiceLockGlides(owner.group, owner.cell, field), TEXT);
            deckAction(c, "Glide all", UPPER_GLIDE_X, UPPER_CONTROL_Y, UPPER_GLIDE_W, UPPER_CONTROL_H,
                pattern.glidesAllLocks(), TEXT);
            deckAction(c, owner.lockValueView ? VoicePatch.lockLabel(field) : "All",
                UPPER_FILTER_X, UPPER_CONTROL_Y, UPPER_FILTER_W, UPPER_CONTROL_H, owner.lockValueView, TEXT);
            deckAction(c, "Clear cell", UPPER_CLEAR_CELL_X, UPPER_CONTROL_Y, UPPER_CLEAR_CELL_W, UPPER_CONTROL_H,
                false, owner.canClearCellLocks() ? TEXT : DIM);
        }
        deckAction(c, "Locks", UPPER_LOCK_X, UPPER_CONTROL_Y, UPPER_LOCK_W, UPPER_CONTROL_H, locks, TEXT);
        int size = pattern.gridSize();
        deckAction(c, size + " × " + size, UPPER_SIZE_X, UPPER_CONTROL_Y, UPPER_SIZE_W, UPPER_CONTROL_H, false, TEXT);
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

    private void drawUpperReadout(Canvas c, String label, String value, int x, int width) {
        fill(c, x, UPPER_CONTROL_Y, width, 1, LINE);
        rightText(c, label, x + width - 8, UPPER_CONTROL_Y + 13, 12, DIM);
        rightText(c, value, x + width - 8, UPPER_CONTROL_Y + 32, 19, TEXT);
    }

    private void rightText(Canvas c, String label, int right, int baseline, int size, int ink) {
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
            status = rateText + (owner.clipboardPlacing ? " · Select destination" : " · Drag to select");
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
        int right = locks ? UPPER_GLIDE_X : UPPER_LOCK_X;
        fittedText(c, status, left, UPPER_STATUS_BASELINE, locks ? 12 : 13, right - left - 12, ink);
    }

    private void drawClipboardOverlay(Canvas c, int size) {
        if (!owner.clipboardPlacing) {
            GridClipboard.Area area = owner.clipboardSelection;
            if (area != null) drawRegion(c, size, area.x, area.y, area.width, area.height, HIT);
        } else {
            GridClipboard clip = owner.clipboard;
            if (clip == null || !clip.includes(owner.plane)) return;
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
            : (int) (owner.readout[1 + Pattern.DISPLAY_STRIDE * p] >>> (g * 8)) & 255;
    }

    private void drawGrid(Canvas c, int x, int y, int width, int height) {
        int p = owner.plane, selected = owner.group;
        Pattern pattern = owner.song.shownPattern();
        boolean locks = owner.editingLocks();
        int lockField = locks && owner.lockValueView ? owner.focusedEnvelopeField() : Pattern.NO_LOCK;
        if (lastPlane != p || lastGroup != selected || lastEdit != owner.editVersion || lastPattern != pattern
                || locks != lastLocksView || lockField != lastLockField) {
            lastPattern = pattern;
            lastPlane = p;
            lastGroup = selected;
            lastEdit = owner.editVersion;
            lastLocksView = locks;
            lastLockField = lockField;
            for (int cell = 0; cell < labels.length; ++cell) {
                String lock = locks ? pattern.lockLabel(selected, cell, lockField) : "";
                lockLabels[cell] = !lock.isEmpty();
                labels[cell] = lockLabels[cell] ? lock : pattern.label(p, cell, selected);
            }
        }
        int display = 1 + Pattern.DISPLAY_STRIDE * p;
        int reverse = (int) owner.readout[display + Pattern.DISPLAY_STRIDE - 1];
        int size = pattern.gridSize();
        float cw = width / (float) size, ch = height / (float) size;
        cellInk.setTextSize(size <= 12 ? 21 - (size - 8) : 17 - .75f * (size - 12));
        Arrays.fill(pathGroups, 0);
        for (int g = 0; g < Pattern.GROUPS; ++g) {
            headPositions[g] = position(p, g);
            boolean capturing = capturePointer != -1 && capturePlane == p && captureGroup == g && !holdingCell;
            int n = capturing ? count : pattern.length(p, g);
            boolean visible = false;
            for (int i = 0; i < n; ++i) {
                int cell = capturing ? path[i] : pattern.pathCell(p, g, i);
                if (!pattern.containsCell(cell)) continue;
                pathGroups[cell] |= 1 << g;
                visible = true;
            }
            if (!visible && !capturing && n > 0) pathGroups[pattern.firstPlayableCell(p, g)] |= 1 << g;
        }
        for (int row = 0; row < size; ++row) {
            for (int col = 0; col < size; ++col) {
                int cell = row * Pattern.COLS + col;
                float left = x + col * cw, top = y + row * ch;
                int bank = cell / Long.SIZE;
                long bit = 1L << (cell % Long.SIZE);
                boolean collision = (owner.readout[display + 1 + bank] & bit) != 0;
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
                int ink = p == 0 && !pattern.gate(cell) && !collision ? DIM : TEXT;
                if (lockLabels[cell]) {
                    ink = pattern.locksBypassed() ? DIM : HIT;
                    if (!pattern.locksBypassed()) fill(c, left + cw * .22f, top + ch - 2, cw * .56f, 1,
                        invertIf(COLORS[selected], collision));
                }
                cellInk.setColor(invertIf(ink, collision));
                c.drawText(labels[cell], left + cw / 2, top + ch * .82f, cellInk);
                if (cell == owner.cell)
                    box(c, left + 1, top + 1, cw - 3, ch - 3, invertIf(TEXT, collision), 1.3f);
                if (pattern.locked(p, cell)) fill(c, left + cw - 5, top + 2, 2, 4, invertIf(DIM, collision));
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
        for (int i = 0; i < size; ++i)
            centered(c, String.valueOf((char) ('A' + i)), x + i * cw, y - 8, cw, 13, DIM);
        for (int i = 0; i < size; ++i)
            text(c, Integer.toString(i + 1), 27, y + (i + .77f) * ch, 13, DIM);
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

    private void layoutPageTabs() {
        paint.setTextSize(PRIMARY_TAB_SIZE);
        float freeWidth = DECK_WIDTH;
        for (String label : PAGES) freeWidth -= paint.measureText(label);
        pageTabGap = freeWidth / (PAGES.length + 1);
        float x = DECK_LEFT + pageTabGap;
        for (int i = 0; i < PAGES.length; ++i) {
            pageTabLeft[i] = x;
            x += paint.measureText(PAGES[i]) + pageTabGap;
        }
    }

    private int pageTabAt(float x) {
        for (int i = 1; i < PAGES.length; ++i)
            if (x < pageTabLeft[i] - pageTabGap / 2) return i - 1;
        return PAGES.length - 1;
    }

    private void drawLower(Canvas c) {
        footerRule(c);
        if (owner.clipboardOpen) {
            drawClipboard(c);
            return;
        }
        fill(c, DECK_LEFT, TAB_BOTTOM - 1, DECK_WIDTH, 1, LINE);
        for (int i = 0; i < PAGES.length; ++i)
            primaryTab(c, PAGES[i], pageTabLeft[i], 43, PRIMARY_TAB_SIZE, i == owner.page);
        if (owner.soundBrowser != null) { drawSoundBrowser(c, owner.soundBrowser); return; }
        if (owner.page == TrkrActivity.PROJECT) { drawProject(c); return; }
        if (owner.page == TrkrActivity.TIMING) { drawTimingDesk(c); return; }
        if (owner.page == TrkrActivity.EDIT) { drawEnvelope(c, owner.pattern, owner.group); return; }
        Pattern p = owner.pattern;
        int plane = owner.plane, g = owner.group;
        switch (owner.page) {
            case TrkrActivity.HEAD:
                drawHead(c, p, plane, g);
                return;
            case TrkrActivity.TABLE:
                drawTable(c, p, plane, g);
                break;
            case TrkrActivity.ENGINE:
                drawEngine(c, p, g);
                break;
            case TrkrActivity.MIXER:
                if (mixerFocused(MIX_TABS_FOCUS)) {
                    controlSurface(c, columnX(mixTabFocus, MIX_VIEWS.length), TAB_BOTTOM + 3,
                        columnWidth(MIX_VIEWS.length), DECK_HEAD_BOTTOM - TAB_BOTTOM - 6, true, false);
                }
                drawSectionTabs(c, MIX_VIEWS, mixView, owner.metersVisible ? METERS_TAB : owner.fxZonesVisible ? XY_TAB : -1);
                drawMixer(c, p);
                break;
        }
        drawPatternTransport(c, true);
        if (owner.page == TrkrActivity.ENGINE) footer(c, FOOT_AUDITION, "Audition", false);
        if (owner.page == TrkrActivity.MIXER) {
            footer(c, FOOT_LEFT, owner.recording.label(), owner.recording.recording());
            footer(c, FOOT_MIDDLE, owner.song.resampleLabel(), owner.song.resampling());
            footer(c, FOOT_RIGHT, "MIDI input", false);
        }
    }

    private void drawPatternTransport(Canvas c, boolean primary) {
        footer(c, FOOT_PLAY, playbackLabel(owner.audio.playing), primary);
    }

    private void drawHead(Canvas c, Pattern p, int plane, int g) {
        drawDeckHead(c, g, p.role(plane, g));
        int size = p.activeVisits(plane, g, null);
        boolean collision = (owner.readout[Pattern.DISPLAY_COLLISION] & (1 << g)) != 0;
        deckField(c, "Collision", p.collisionEnabled(g) ? "ON" : "OFF", columnX(0, 3), FIRST_ROW, columnWidth(3),
            ROW_HEIGHT, collision ? COLORS[g] : TEXT);
        int rateColumn = columnX(RATE_COLUMN, RATE_COLUMNS), rateWidth = columnWidth(RATE_COLUMNS);
        deckField(c, "Rate", HEAD_RATE_LABELS[headRateIndex(p.rate(plane, g))], rateColumn, FIRST_ROW, rateWidth, ROW_HEIGHT, TEXT);
        text(c, "▾", rateColumn + rateWidth - 18, FIRST_ROW + 17, 13, HIT);
        rowField(c, "At crossing", p.bounce(plane) ? "Bounce" : "Cross", 2, 3, FIRST_ROW);
        String pathStatus = size == 0 ? "NO PATH" : size == 1 ? "PINNED" : size + " VISITS";
        text(c, "PATH TIMING", DECK_LEFT, 207, 15, TEXT);
        text(c, pathStatus, 161, 207, 14, DIM);
        drawTiming(c, p, plane, g);
        drawPatternTransport(c, true);
        footer(c, FOOT_AUDITION, "Audition", false);
        footer(c, FOOT_LEFT, "Rewind", false);
    }

    private void drawTable(Canvas c, Pattern p, int plane, int g) {
        int cell = owner.cell;
        drawDeckHead(c, g, (plane == 0 ? p.role(plane, g) : Pattern.ROLES[plane]) + "  " + coordinate(cell));
        boolean pitch = plane == 0;
        String value = pitch && !p.gate(cell) && p.group(g, 4) != 2
            ? p.valueLabel(0, cell, g) + "  Rest" : p.label(plane, cell, g);
        int valueWidth = columnX(2, 3) - DECK_LEFT - 6;
        if (numericTableCell(p, plane, g)) {
            inlineField(c, "Cell value", DECK_LEFT, FIRST_ROW, valueWidth, ROW_HEIGHT, 0,
                plane == 2 ? 100 : 127, p.value(plane, cell),
                n -> p.valueLabel(plane, cell, g, n) + (pitch && !p.gate(cell) ? " Rest" : ""));
        } else {
            deckField(c, "Cell value", caps(value), DECK_LEFT, FIRST_ROW, valueWidth, ROW_HEIGHT,
                !pitch || p.gate(cell) ? COLORS[g] : DIM);
        }
        boolean locked = p.locked(plane, cell);
        rowAction(c, locked ? "Cell locked" : "Lock cell", 2, 3, FIRST_ROW, locked);

        text(c, pitch ? "FILL RHYTHM" : "FILL " + Pattern.ROLES[plane], DECK_LEFT, 201, 13, DIM);
        rowAction(c, "Randomize", TABLE_RANDOM, 3, TABLE_FILL_Y, false);
        rowAction(c, "Euclid", TABLE_EUCLID, 3, TABLE_FILL_Y, false);
        int size = pitch ? p.rhythmSize(g) : 0;
        int pulses = pitch ? Math.min(p.rhythmPulses, size) : p.pulses;
        inlineField(c, "Pulses", columnX(TABLE_EUCLID, 3), TABLE_PARAM_Y, columnWidth(3), ROW_HEIGHT,
            0, pitch ? size : Pattern.CELLS, pulses, String::valueOf);
        if (pitch) {
            boolean slices = p.slices(g);
            int valuesX = columnX(TABLE_VALUES, 3);
            inlineField(c, "Density", columnX(TABLE_RANDOM, 3), TABLE_PARAM_Y, columnWidth(3), ROW_HEIGHT,
                0, 100, p.density, n -> n + "%");
            inlineField(c, "Bias", columnX(TABLE_RANDOM, 3), TABLE_BIAS_Y, columnWidth(3), ROW_HEIGHT,
                0, 100, p.bias, n -> n + "%");
            deckField(c, "Fill scope", p.pathScope ? "PATH" : "TABLE", DECK_LEFT, TABLE_SCOPE_Y,
                valuesX - DECK_LEFT - 6, ROW_HEIGHT, TEXT);
            text(c, p.rhythmHits(g) + " / " + size + " HITS", columnX(TABLE_EUCLID, 3), TABLE_SCOPE_Y + 44, 16, DIM);
            text(c, slices ? "SLICE" : "PITCH", valuesX, 201, 13, DIM);
            rowAction(c, slices ? "Set slice" : "Pitch fill", TABLE_VALUES, 3, TABLE_FILL_Y, false);
            if (slices) {
                int slice = p.slice(g, cell);
                fittedText(c, Pattern.sliceLabel(slice) + (slice >= owner.sliceCount(g) ? " · Out of map" : ""),
                    valuesX, TABLE_PARAM_Y + 30, 15, columnWidth(3), slice >= owner.sliceCount(g) ? DIM : COLORS[g]);
            } else {
                int width = columnWidth(3);
                controlSurface(c, valuesX, TABLE_PARAM_Y, width, ROW_HEIGHT, false, false);
                text(c, "PITCH SCALE", valuesX + 8, TABLE_PARAM_Y + 17, 13, DIM);
                fittedText(c, Pattern.NOTES[p.root] + " " + Pattern.SCALES[p.scale],
                    valuesX + 8, TABLE_PARAM_Y + ROW_HEIGHT - 12, 14, width - 16, TEXT);
                text(c, "▾", valuesX + width - 18, TABLE_PARAM_Y + 17, 13, HIT);
            }
        } else {
            rowAction(c, "Default values", TABLE_VALUES, 3, TABLE_FILL_Y, false);
            if (plane == 3) {
                text(c, "FX EDITORS", DECK_LEFT, TABLE_CONTEXT_Y - 7, 13, DIM);
                rowAction(c, "Cell FX", 0, 3, TABLE_CONTEXT_Y, false);
                rowAction(c, "Burst", 1, 3, TABLE_CONTEXT_Y, false);
                rowAction(c, "Glitch", 2, 3, TABLE_CONTEXT_Y, false);
            }
        }
        text(c, TABLE_CONTROLS, DECK_LEFT, 469, 13, DIM);
        footer(c, FOOT_MIDDLE, "Tools", false);
    }

    private void drawEngine(Canvas c, Pattern p, int g) {
        int model = p.group(g, 0), engine = SoundPresets.engine(p, g);
        SoundLibrary.Selection sound = owner.sounds.active(p, g, engine, owner.fileSlices(g));
        drawDeckHead(c, g, editEngineName(p, g, model));
        rowAction(c, "Browse sounds", 0, 2, FIRST_ROW, false);
        rowField(c, "Output", Pattern.OUTPUTS[p.group(g, 2) - 1], 1, 2, FIRST_ROW);
        rowField(c, "MIDI channel", Integer.toString(p.group(g, 3) + 1), 0, 2, SECOND_ROW);
        rowField(c, "Mode", Pattern.MODES[p.group(g, 4)], 1, 2, SECOND_ROW);
        boolean regions = Pattern.usesRegions(model);
        int columns = regions ? 3 : 2;
        rowAction(c, "Load WAV", 0, columns, THIRD_ROW, false);
        rowAction(c, "MIDI port", 1, columns, THIRD_ROW, false);
        if (regions) rowAction(c, "Slice edit", 2, columns, THIRD_ROW, false);
        if (p.slices(g)) rowField(c, "MIDI slice", "S01 → 48", 0, columns, FOURTH_ROW);
        else inlineField(c, "MIDI note", DECK_LEFT, FOURTH_ROW, columnWidth(columns), ROW_HEIGHT,
            -1, 127, p.voice(g, model, VoicePatch.NOTE), n -> n < 0 ? "GM " + VoicePatch.GM[model] : Integer.toString(n));
        if (owner.usesHeadMap(g)) {
            rowField(c, "Slice map", owner.fileSlices(g) ? "File" : "Equal", 2, 3, FOURTH_ROW);
            if (!owner.fileSlices(g)) inlineField(c, "Slice count", columnX(2, 3), ENGINE_COUNT_Y, columnWidth(3),
                ROW_HEIGHT, 2, 16, p.group(g, 5), String::valueOf);
        }
        String category = SoundPresets.ENGINES[engine] + " · " + SoundPresets.types(engine)[sound.type];
        text(c, category, DECK_LEFT, 411, 13, DIM);
        fittedText(c, sound.name, DECK_LEFT, 434, 18, 372, COLORS[g]);
        String media = !Pattern.usesSample(model) ? "" : (owner.sampleName[g].isEmpty() ? "No WAV" : owner.sampleName[g]) + " · ";
        fittedText(c, media + owner.audio.midi.name, DECK_LEFT, 456, 13, 372, DIM);
    }

    private void drawDeckHead(Canvas c, int g, String label) {
        fill(c, DECK_LEFT, 85, 4, 22, COLORS[g]);
        fittedText(c, caps(label), DECK_LEFT + 12, 102, 22, DECK_HEAD_LEFT - DECK_LEFT - 24, TEXT);
        for (int i = 0; i < Pattern.GROUPS; ++i) {
            int x = DECK_HEAD_LEFT + i * DECK_HEAD_WIDTH;
            centered(c, Pattern.PADS[i], x, 102, DECK_HEAD_WIDTH, 19, COLORS[i]);
            if (i == g) fill(c, x + 12, DECK_HEAD_BOTTOM - 4, DECK_HEAD_WIDTH - 24, 3, COLORS[i]);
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
        drawSectionTabs(c, labels, selected, -1);
    }

    private void drawSectionTabs(Canvas c, String[] labels, int selected, int secondary) {
        fill(c, DECK_LEFT, DECK_HEAD_BOTTOM - 1, DECK_WIDTH, 1, LINE);
        for (int i = 0; i < labels.length; ++i)
            deckTab(c, labels[i], columnX(i, labels.length), DECK_WIDTH / labels.length,
                101, DECK_HEAD_BOTTOM, i == selected || i == secondary);
    }

    private void drawClipboard(Canvas c) {
        text(c, "TABLE TOOLS", DECK_LEFT, 49, 26, TEXT);
        deckAction(c, "Close", TOOLS_CLOSE_X, TOOLS_CLOSE_Y, DECK_RIGHT - TOOLS_CLOSE_X - 6, ROW_HEIGHT, false, TEXT);
        fill(c, DECK_LEFT, 74, DECK_WIDTH, 1, LINE);
        boolean placing = owner.clipboardPlacing;
        GridClipboard.Area selection = placing ? owner.clipboard.area : owner.clipboardSelection;
        if (!placing) {
            deckTab(c, "Current plane", DECK_LEFT, DECK_WIDTH / 2, 113, TOOLS_SCOPE_Y + ROW_HEIGHT,
                !owner.clipboardAllPlanes);
            deckTab(c, "All planes", columnX(1, 2), DECK_WIDTH / 2, 113, TOOLS_SCOPE_Y + ROW_HEIGHT,
                owner.clipboardAllPlanes);
        }
        int planes = placing ? owner.clipboard.planes : owner.clipboardAllPlanes ? GridClipboard.ALL_PLANES : 1 << owner.plane;
        fill(c, DECK_LEFT, 149, DECK_WIDTH - 6, 198, DECK_PLOT_BG);
        text(c, placing ? owner.clipboard.cut ? "CUT REGION" : "COPIED REGION" : "SELECTION", DECK_LEFT + 14, 178, 14, DIM);
        text(c, selection == null ? "Drag a rectangle on the grid" : areaLabel(selection), DECK_LEFT + 14, 224,
            selection == null ? 21 : 28, selection == null ? DIM : HIT);
        text(c, scopeLabel(planes), DECK_LEFT + 14, 253, 14, DIM);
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
            footer(c, FOOT_RIGHT, "Delete", false, selection != null ? COLORS[0] : DIM);
        }
        drawPatternTransport(c, false);
        ProjectLibrary.Entry saved = owner.song.selectedPattern();
        text(c, "HISTORY", DECK_LEFT, TOOLS_HISTORY_Y, 15, TEXT);
        if (saved != null) fittedText(c, "SAVED · " + saved.name, columnX(1, 3), TOOLS_HISTORY_Y, 14, 377, DIM);
        historyButton(c, "L1  Undo", 0, owner.tableHistory.canUndo());
        historyButton(c, "R1  Redo", 1, owner.tableHistory.canRedo());
        historyButton(c, "Y  Restore saved", 2, saved != null);
    }

    private void historyButton(Canvas c, String label, int column, boolean available) {
        deckAction(c, label, columnX(column, 3), HISTORY_BUTTON_Y, columnWidth(3), ROW_HEIGHT, false, available ? TEXT : DIM);
    }

    private static String areaLabel(GridClipboard.Area area) {
        return coordinate(area.first()) + "–" + coordinate(area.last()) + "  ·  " + area.width + " × " + area.height;
    }

    private static String scopeLabel(int planes) {
        if (planes == GridClipboard.ALL_PLANES) return "ALL PLANES  ·  PATHS";
        return Pattern.ROLES[Integer.numberOfTrailingZeros(planes)] + "  ·  PATHS";
    }

    private void tapClipboard(float x, float y) {
        if (x < DECK_LEFT || x >= DECK_RIGHT) return;
        int column = columnAt(x, 3);
        if (x >= TOOLS_CLOSE_X && rowAt(y, TOOLS_CLOSE_Y)) {
            owner.toggleClipboard();
        } else if (rowAt(y, HISTORY_BUTTON_Y)) {
            if (column == 2) owner.restoreSavedTables();
            else owner.changeTableHistory(column == 1);
        } else if (footerSlot(x, y) >= 0) {
            tapFooter(footerSlot(x, y));
        } else if (!owner.clipboardPlacing && rowAt(y, TOOLS_SCOPE_Y)) {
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

    private void drawSoundBrowser(Canvas c, SoundBrowser browser) {
        boolean choosing = browser.choosingEngine();
        deckField(c, "Sound browser · " + Pattern.PADS[browser.head], SoundPresets.ENGINES[browser.engine],
            DECK_LEFT, BROWSER_ENGINE, DECK_WIDTH - 6, BROWSER_ENGINE_HEIGHT, COLORS[browser.head]);
        text(c, choosing ? "▴" : "▾", DECK_RIGHT - 38, BROWSER_ENGINE + 42, 22, HIT);
        if (choosing) {
            drawEnginePicker(c, browser);
            return;
        }
        String[] types = browser.types();
        if (types.length > 1) {
            fill(c, DECK_LEFT, BROWSER_TYPE + BROWSER_FILTER_HEIGHT - 1, DECK_WIDTH, 1, LINE);
            for (int i = 0; i < types.length; ++i)
                deckTab(c, types[i], columnX(i, types.length), DECK_WIDTH / types.length,
                    BROWSER_TYPE + 34, BROWSER_TYPE + BROWSER_FILTER_HEIGHT, i == browser.type());
        }
        int first = browser.scroll(), end = Math.min(first + SoundBrowser.VISIBLE_ROWS, browser.rows());
        text(c, "PRESETS  " + (first + 1) + "–" + end + "/" + browser.rows(), DECK_LEFT, 190, 12, DIM);
        String media = owner.browserMediaHint(browser);
        if (!media.isEmpty()) fittedText(c, media, 326, 190, 12, 266, DIM);
        for (int i = first; i < end; ++i) {
            boolean selected = i == browser.cursor;
            int y = BROWSER_PRESETS + BROWSER_ROW * (i - first);
            fill(c, DECK_LEFT, y, BROWSER_LIST_RIGHT - DECK_LEFT, BROWSER_ROW - 1, selected ? PANEL : DECK_PLOT_BG);
            fill(c, DECK_LEFT, y, BROWSER_LIST_RIGHT - DECK_LEFT, 1, LINE);
            if (selected) fill(c, DECK_LEFT, y, 3, BROWSER_ROW - 1, HIT);
            SoundPresets.Preset preset = browser.preset(i);
            String name = preset == null ? "KEEP SETTINGS" : preset.name;
            String detail = preset == null ? "Stored voice parameters" : preset.detail;
            fittedText(c, name, DECK_LEFT + 13, y + 23, 16, 484, selected ? HIT : TEXT);
            fittedText(c, detail, DECK_LEFT + 13, y + 43, 12, 484, DIM);
        }
        scrollButton(c, "↑", BROWSER_PRESETS, first > 0);
        scrollButton(c, "↓", BROWSER_SCROLL_MID, first < browser.lastScroll());
        text(c, "X auditions  ·  Y toggles auto", DECK_LEFT, 469, 13, DIM);
        drawPatternTransport(c, false);
        footer(c, FOOT_AUDITION, "Audition", false);
        footer(c, FOOT_LEFT, browser.autoplay ? "Auto on" : "Auto off", false, browser.autoplay ? HIT : DIM);
        footer(c, FOOT_MIDDLE, "Cancel", false);
        footer(c, FOOT_RIGHT, "Load", true);
    }

    private void drawEnginePicker(Canvas c, SoundBrowser browser) {
        int width = columnWidth(ENGINE_PICKER_COLUMNS), height = ENGINE_PICKER_STRIDE - ENGINE_PICKER_GAP;
        text(c, "SYNTH", DECK_LEFT + 10, 149, 13, DIM);
        text(c, "SAMPLE", columnX(1, ENGINE_PICKER_COLUMNS) + 10, 149, 13, DIM);
        for (int i = 0; i < SoundBrowser.ENGINE_COUNT; ++i) {
            int engine = SoundBrowser.engineAt(i);
            int x = columnX(i / SoundBrowser.ENGINE_ROWS, ENGINE_PICKER_COLUMNS);
            int y = ENGINE_PICKER_TOP + i % SoundBrowser.ENGINE_ROWS * ENGINE_PICKER_STRIDE;
            boolean focused = engine == browser.engineFocus();
            if (focused) fill(c, x, y, width, height, PANEL);
            fill(c, x, y, width, focused ? 2 : 1, focused ? HIT : LINE);
            fittedText(c, SoundPresets.ENGINES[engine], x + 10, y + 23, 17, width - 20, engine == browser.engine ? HIT : TEXT);
        }
        text(c, "D-pad selects  ·  A chooses  ·  B goes back", DECK_LEFT, 469, 13, DIM);
        drawPatternTransport(c, true);
        footer(c, FOOT_MIDDLE, "Cancel", false);
    }

    private void scrollButton(Canvas c, String label, int y, boolean enabled) {
        deckAction(c, label, 544, y, DECK_RIGHT - 544 - 1, BROWSER_SCROLL_MID - BROWSER_PRESETS - 3,
            false, enabled ? TEXT : DIM);
    }

    private void drawProject(Canvas c) {
        SongDesk desk = owner.song;
        drawSectionTabs(c, PROJECT_VIEWS, desk.view());
        switch (desk.view()) {
            case SongDesk.PATTERNS:
                drawProjectPatterns(c, desk);
                break;
            case SongDesk.KITS:
                drawProjectKits(c, desk);
                break;
            case SongDesk.SONG:
                drawArrangement(c, desk);
                return;
            case SongDesk.FILES:
                drawProjectFiles(c);
                break;
        }
        drawPatternTransport(c, true);
    }

    private void drawProjectPatterns(Canvas c, SongDesk desk) {
        boolean loading = !owner.loadStatus.isEmpty();
        deckField(c, "Selected pattern", loading ? owner.loadStatus : desk.selectedLabel(),
            DECK_LEFT, FIRST_ROW, columnWidth(1), ROW_HEIGHT, loading ? HIT : TEXT);
        rowAction(c, "Load pattern", 0, 2, SECOND_ROW, false);
        rowAction(c, "Save pattern", 1, 2, SECOND_ROW, false);
        rowAction(c, "Update pattern", 0, 2, THIRD_ROW, false);
        rowAction(c, "Pattern tools", 1, 2, THIRD_ROW, false);
    }

    private void drawProjectKits(Canvas c, SongDesk desk) {
        String kit = owner.loadStatus.isEmpty() ? desk.selectedKitLabel() : owner.loadStatus;
        deckField(c, "Selected pattern", desk.selectedLabel(), DECK_LEFT, FIRST_ROW, columnWidth(2), ROW_HEIGHT, TEXT);
        deckField(c, "Assigned kit", kit, columnX(1, 2), FIRST_ROW, columnWidth(2), ROW_HEIGHT,
            owner.loadStatus.isEmpty() ? TEXT : HIT);
        rowAction(c, "Factory kits", 0, 2, SECOND_ROW, false);
        rowAction(c, "Load kit", 1, 2, SECOND_ROW, false);
        rowAction(c, "Save kit", 0, 2, THIRD_ROW, false);
        rowAction(c, "Assign kit", 1, 2, THIRD_ROW, false);
        rowAction(c, "Delete unused kit", 0, 2, FOURTH_ROW, false);
    }

    private void drawProjectFiles(Canvas c) {
        text(c, "PROJECT BACKUP  ·  .trkr", DECK_LEFT, FILE_PROJECT_Y - 7, 14, DIM);
        rowAction(c, "Load project", 0, 2, FILE_PROJECT_Y, false);
        rowAction(c, "Save project", 1, 2, FILE_PROJECT_Y, false);
        text(c, "PATTERN PACK  ·  .trkrpack", DECK_LEFT, FILE_PACK_Y - 6, 14, DIM);
        rowAction(c, "Import pattern pack", 0, 2, FILE_PACK_Y, false);
        rowAction(c, "Export pattern pack", 1, 2, FILE_PACK_Y, false);
        text(c, "SPREADSHEET  ·  .xlsx", DECK_LEFT, FILE_SHEET_Y - 6, 14, DIM);
        rowAction(c, "Import tables", 0, 2, FILE_SHEET_Y, false);
        rowAction(c, "Export tables", 1, 2, FILE_SHEET_Y, false);
        text(c, "WEB SHARING", DECK_LEFT, FILE_SHARE_Y - 6, 14, DIM);
        rowAction(c, "Open sharing", 0, 2, FILE_SHARE_Y, false);
        rowAction(c, "TRKR folder", 1, 2, FILE_SHARE_Y, false);
    }

    private void drawArrangement(Canvas c, SongDesk desk) {
        ProjectLibrary library = desk.library;
        if (!desk.active()) {
            rowAction(c, "+ Row", 0, 4, SONG_ROW_ACTION_Y, false);
            rowAction(c, "Move ↑", 1, 4, SONG_ROW_ACTION_Y, false);
            rowAction(c, "Move ↓", 2, 4, SONG_ROW_ACTION_Y, false);
            rowAction(c, "Loop", 3, 4, SONG_ROW_ACTION_Y, library.loop);
        } else {
            int row = desk.activeRow(), queued = desk.queuedRow();
            String label = row < 0 ? "STARTING SONG" : library.label(library.index(library.song.get(row).pattern));
            text(c, crop(label, 43), 24, 145, 23, HIT);
            if (queued >= 0) text(c, "QUEUED ROW " + (queued + 1) + "  ·  NEXT BAR", 24, 173, 15, COLORS[1]);
            else text(c, desk.ended() ? "SONG COMPLETE" : "Tap a row to queue the next bar", 24, 173, 15, DIM);
        }
        if (library.song.isEmpty()) text(c, "Use + Row to arrange saved patterns.", 24, 249, 16, DIM);
        else {
            text(c, "PATTERN", 74, 190, 12, DIM);
            text(c, "SPAN / LOOP", 226, 190, 12, DIM);
            text(c, "BPM", 328, 190, 12, DIM);
            text(c, "WARP", 412, 190, 12, DIM);
        }
        for (int i = 0; i < SongDesk.VISIBLE_ROWS && i + desk.scroll < library.song.size(); ++i) {
            int index = i + desk.scroll, y = SONG_ROWS_Y + i * SONG_ROW_STRIDE;
            ProjectLibrary.Row row = library.song.get(index);
            boolean playing = index == desk.activeRow(), queued = index == desk.queuedRow();
            int ink = playing ? HIT : TEXT;
            if (playing || index == desk.cursor) fill(c, DECK_LEFT, y, DECK_WIDTH - 6, SONG_ROW_STRIDE, PANEL);
            fill(c, DECK_LEFT, y, DECK_WIDTH - 6, 1, LINE);
            if (playing || queued || index == desk.cursor)
                fill(c, DECK_LEFT, y, 3, SONG_ROW_STRIDE, queued ? COLORS[1] : playing ? HIT : DIM);
            text(c, Integer.toString(index + 1), 37, y + 25, 16, ink);
            text(c, crop(library.label(library.index(row.pattern)), 17), 74, y + 25, 14, ink);
            text(c, row.bars + "B  ×" + row.repeats, 233, y + (row.loops() ? 18 : 25), 13, ink);
            if (row.loops()) text(c, row.loopIn + "–" + row.loopOut, 233, y + 34, 12, HIT);
            text(c, Integer.toString(row.tempo(owner.pattern.tempo())), 328, y + 25, 15, row.bpm == 0 && !playing ? DIM : ink);
            text(c, crop(desk.warpLabel(row.warp), 18), 412, y + 25, 14, ink);
        }
        if (library.song.size() > SongDesk.VISIBLE_ROWS) {
            rowAction(c, "Previous", 0, 4, SONG_NAV_Y, false);
            rowAction(c, "Next", 3, 4, SONG_NAV_Y, false);
        }
        drawSongTransport(c, desk);
    }

    private void drawSongTransport(Canvas c, SongDesk desk) {
        footer(c, FOOT_PLAY, playbackLabel(desk.active() && owner.audio.playing) + " song", true);
        footer(c, FOOT_LEFT, owner.recording.label(), owner.recording.recording());
        footer(c, FOOT_MIDDLE, desk.resampleLabel(), desk.resampling());
        if (desk.active()) footer(c, FOOT_RIGHT, "Exit song", false);
    }

    private void drawTimingDesk(Canvas c) {
        SongDesk desk = owner.song;
        drawSectionTabs(c, TIMING_VIEWS, owner.timingWarps ? 1 : 0);
        if (owner.timingWarps) {
            drawWarps(c, desk);
        } else if (desk.active()) {
            drawClockBpm(c, "Row BPM", desk.shownTempo(), 0, 1);
        } else {
            deckAction(c, "−", DECK_LEFT, CLOCK_BPM_Y, columnWidth(3), CLOCK_BPM_HEIGHT, false, TEXT);
            drawClockBpm(c, "Project BPM", owner.pattern.tempo(), 1, 3);
            deckAction(c, "+", columnX(2, 3), CLOCK_BPM_Y, columnWidth(3), CLOCK_BPM_HEIGHT, false, TEXT);
            text(c, "Drag the BPM to adjust.", DECK_LEFT, 268, 13, DIM);
            deckField(c, "Pattern warp", desk.workingWarpLabel(0), DECK_LEFT, CLOCK_WARP_Y, columnWidth(2), ROW_HEIGHT, TEXT);
            rowField(c, "Global song warp", desk.warpLabel(desk.library.defaultWarp), 1, 2, CLOCK_WARP_Y);
        }
        if (desk.active()) drawSongTransport(c, desk);
        else drawPatternTransport(c, true);
    }

    private void drawClockBpm(Canvas c, String label, int bpm, int column, int count) {
        int x = columnX(column, count), width = columnWidth(count);
        fill(c, x, CLOCK_BPM_Y, width, CLOCK_BPM_HEIGHT, tempoPointer >= 0 ? PANEL : DECK_PLOT_BG);
        centered(c, caps(label), x, CLOCK_BPM_Y + 25, width, 14, DIM);
        centered(c, Integer.toString(bpm), x, CLOCK_BPM_Y + 69, width, 40, HIT);
    }

    private void drawWarps(Canvas c, SongDesk desk) {
        SongWarps shape = desk.shownWarp();
        int pass = desk.warpPass;
        int ticks = shape == null ? Pattern.PPQN * 4 : shape.cycleTicks(desk.warpReferencePattern());
        if (!desk.active()) {
            rowAction(c, "Library", 0, 3, SONG_ROW_ACTION_Y, false);
            rowAction(c, "Save warp", 1, 3, SONG_ROW_ACTION_Y, false);
            rowField(c, "Cycle", shape.shortCycle(), 2, 3, SONG_ROW_ACTION_Y);
            text(c, crop(desk.shownWarpLabel(), 31), 24, 196, 13, TEXT);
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
            for (int i = 0; i < SongWarps.PASSES; ++i) {
                String type = SongWarps.format(SongWarps.TYPE, shape.value(i, SongWarps.TYPE));
                deckTab(c, (i + 1) + "  " + type, columnX(i, SongWarps.PASSES), DECK_WIDTH / SongWarps.PASSES,
                    WARP_PASS_Y + 34, WARP_PASS_Y + ROW_HEIGHT, i == pass);
            }
            for (int i = 0; i < WARP_FIELDS.length; ++i)
                drawWarpField(c, shape, pass, WARP_FIELDS[i], i, WARP_FIELD_Y, desk.active());
            int type = shape.value(pass, SongWarps.TYPE);
            if (type != SongWarps.BYPASS) {
                drawWarpField(c, shape, pass, SongWarps.REPEAT, 0, WARP_DETAIL_Y, desk.active());
                drawWarpField(c, shape, pass, type == SongWarps.CURVE ? SongWarps.SHAPE : SongWarps.GRID,
                    1, WARP_DETAIL_Y, desk.active());
                if (type == SongWarps.EUCLID)
                    drawWarpField(c, shape, pass, SongWarps.PULSES, 2, WARP_DETAIL_Y, desk.active());
            }
        }
    }

    private void drawWarpField(Canvas c, SongWarps shape, int pass, int field, int column, int y, boolean playing) {
        int value = shape.value(pass, field);
        if (playing || field == SongWarps.TYPE) {
            deckField(c, SongWarps.FIELDS[field], caps(SongWarps.format(field, value)), columnX(column, 4),
                y, columnWidth(4), ROW_HEIGHT, playing ? DIM : TEXT);
        } else {
            inlineField(c, SongWarps.FIELDS[field], columnX(column, 4), y, columnWidth(4), ROW_HEIGHT,
                shape.min(pass, field), shape.max(pass, field), value, v -> SongWarps.format(field, v));
        }
    }

    private void drawWarpGraph(Canvas c, SongWarps shape, int pass, int period, boolean playing) {
        int left = DECK_LEFT, width = DECK_WIDTH - 6, bottom = WARP_PLOT_Y + WARP_PLOT_HEIGHT;
        fill(c, left, WARP_PLOT_Y, width, WARP_PLOT_HEIGHT, DECK_PLOT_BG);
        if (shape != null && shape.value(pass, SongWarps.TYPE) != SongWarps.BYPASS) {
            float from = shape.value(pass, SongWarps.FROM) / 100f, to = shape.value(pass, SongWarps.TO) / 100f;
            fill(c, left + from * width, WARP_PLOT_Y, (to - from) * width, WARP_PLOT_HEIGHT, 0xff29342a);
        }
        for (int beat = Pattern.PPQN; beat < period; beat += Pattern.PPQN)
            fill(c, left + (float) beat * width / period, WARP_PLOT_Y, 1, WARP_PLOT_HEIGHT, LINE);
        paint.setColor(DIM);
        paint.setStrokeWidth(1);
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
            paint.setStrokeWidth(2);
            c.drawPath(warpTrace, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        long tick = owner.readout[Pattern.DISPLAY_WARP];
        if (playing && tick >= 0) {
            fill(c, left + (tick % period) * width / (float) period, WARP_PLOT_Y, 1.5f, WARP_PLOT_HEIGHT, TEXT);
        }
    }

    private void tapProject(float x, float y) {
        SongDesk desk = owner.song;
        if (y >= TAB_BOTTOM && y < DECK_HEAD_BOTTOM) {
            desk.selectView(columnAt(x, PROJECT_VIEWS.length));
            return;
        }
        boolean left = columnAt(x, 2) == 0;
        switch (desk.view()) {
            case SongDesk.PATTERNS:
                if (rowAt(y, SECOND_ROW)) {
                    if (left) desk.loadPattern();
                    else desk.savePattern();
                } else if (rowAt(y, THIRD_ROW)) {
                    if (left) desk.update();
                    else desk.patternTools();
                }
                break;
            case SongDesk.KITS:
                if (rowAt(y, SECOND_ROW)) {
                    if (left) desk.chooseFactoryKit(false);
                    else desk.chooseSavedKit(false);
                } else if (rowAt(y, THIRD_ROW)) {
                    if (left) desk.saveNamedKit();
                    else desk.chooseSavedKit(true);
                } else if (left && rowAt(y, FOURTH_ROW)) {
                    desk.deleteUnusedKit();
                }
                break;
            case SongDesk.SONG:
                tapArrangement(desk, x, y);
                break;
            case SongDesk.FILES:
                if (rowAt(y, FILE_PROJECT_Y)) {
                    if (left) desk.loadProjectFile();
                    else desk.saveProjectFile();
                } else if (rowAt(y, FILE_PACK_Y)) {
                    if (left) desk.importPatterns();
                    else desk.exportPatterns();
                } else if (rowAt(y, FILE_SHEET_Y)) {
                    desk.openWorkbook(!left);
                } else if (rowAt(y, FILE_SHARE_Y)) {
                    if (left) desk.webShareMenu();
                    else desk.openTrkrFolder();
                }
                break;
        }
    }

    private void tapArrangement(SongDesk desk, float x, float y) {
        boolean active = desk.active();
        if (!active && rowAt(y, SONG_ROW_ACTION_Y)) {
            int column = columnAt(x, 4);
            if (column == 0) desk.addRow();
            else if (column == 1) desk.moveRow(-1);
            else if (column == 2) desk.moveRow(1);
            else desk.toggleLoop();
        } else if (y >= SONG_ROWS_Y && y < SONG_ROWS_Y + SONG_ROW_STRIDE * SongDesk.VISIBLE_ROWS) {
            int row = desk.scroll + (int) (y - SONG_ROWS_Y) / SONG_ROW_STRIDE;
            if (!active && x >= 404) desk.chooseRowWarp(row);
            else if (!active && x >= 313) desk.chooseBpm(row);
            else if (!active && x >= 223) desk.chooseRowLoop(row);
            else desk.chooseRow(row);
        } else if (rowAt(y, SONG_NAV_Y) && desk.library.song.size() > SongDesk.VISIBLE_ROWS) {
            int column = columnAt(x, 4);
            if (column == 0) desk.moveCursor(desk.scroll - 1);
            else if (column == 3) desk.moveCursor(desk.scroll + SongDesk.VISIBLE_ROWS);
        }
    }

    private void tapTimingDesk(float x, float y) {
        SongDesk desk = owner.song;
        if (y >= TAB_BOTTOM && y < DECK_HEAD_BOTTOM) {
            owner.timingWarps = columnAt(x, TIMING_VIEWS.length) == 1;
            owner.invalidateControls();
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

    private boolean touchTempo(MotionEvent event) {
        int action = event.getActionMasked();
        boolean clock = owner.page == TrkrActivity.TIMING && !owner.timingWarps && !owner.song.active();
        if (action == MotionEvent.ACTION_DOWN) {
            if (!clock) return false;
            float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
            if (!bpmRow(y) || x < columnX(1, 3) || x >= columnX(1, 3) + columnWidth(3)) return false;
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
        if (released) finishTempo();
        return true;
    }

    private void finishTempo() {
        if (tempoPointer < 0) return;
        tempoPointer = -1;
        if (tempoPattern == owner.pattern && tempoPattern.tempo() != startBpm) owner.edited();
        else invalidate();
        tempoPattern = null;
    }

    private void tapWarps(SongDesk desk, float x, float y) {
        int column = columnAt(x, 4);
        if (rowAt(y, WARP_PASS_Y)) {
            desk.warpPass = columnAt(x, SongWarps.PASSES);
            owner.invalidateControls();
        } else if (!desk.active()) {
            if (rowAt(y, SONG_ROW_ACTION_Y)) {
                int action = columnAt(x, 3);
                if (action == 0) desk.openWarpLibrary();
                else if (action == 1) desk.saveWarp();
                else desk.chooseWarpCycle();
            } else if (rowAt(y, WARP_FIELD_Y) && column == 0) desk.chooseWarpType();
        }
    }

    private void drawTiming(Canvas c, Pattern p, int plane, int g) {
        int total = p.loopTicks(plane, g), count = p.activeVisits(plane, g, timingVisits), recorded = 0;
        int selectedVisit = Arrays.binarySearch(timingVisits, 0, count, owner.selectedPathVisit());
        if (count != 0) {
            text(c, plane == 0 ? "Right stick  ·  ←→ visits  ↑↓ hits" : "Right stick  ·  Step through visits",
                DECK_LEFT, 469, 13, DIM);
        }
        if (selectedVisit >= 0)
            text(c, "VISIT " + (selectedVisit + 1) + " / " + count + "  ·  " + coordinate(owner.cell), 368, 469, 15, HIT);
        for (int i = 0; i < count; ++i) recorded += p.dwell(plane, g, timingVisits[i]);
        boolean straight = p.straight(plane, g);
        int[] shared = owner.song.workingWarpOffsets(0);
        int[] local = owner.song.workingWarpOffsets(g + 1);
        boolean bypass = (p.warpBypass & (1 << g)) != 0;
        boolean warped = !bypass && (shared.length > 0 || local.length > 0);
        int playingVisit = (int) (owner.readout[Pattern.DISPLAY_HEADS + plane] >>> (8 * g)) & 255;
        if (local.length > 0 && warped)
            fittedText(c, Pattern.PADS[g] + " · " + owner.song.workingWarpLabel(g + 1), 267, 207, 13, 155, COLORS[g]);
        if (shared.length > 0 && warped)
            fittedText(c, "Pattern · " + owner.song.workingWarpLabel(0), 429, 207, 13, 171, DIM);
        for (int mode = 0; mode < HEAD_TIMING_MODES.length; ++mode) {
            int y = HEAD_TIMING_Y + mode * HEAD_TIMING_STRIDE;
            boolean active = mode == 2 ? warped : mode == (straight ? 0 : 1);
            deckAction(c, HEAD_TIMING_MODES[mode], DECK_LEFT, y, 122, HEAD_TIMING_HEIGHT, false, active ? HIT : DIM);
            if (active) fill(c, DECK_LEFT, y, 3, HEAD_TIMING_HEIGHT, COLORS[g]);
            int x = 160, width = HEAD_BYPASS_X - x - 12;
            fill(c, x, y, mode == 2 ? width : DECK_RIGHT - x, HEAD_TIMING_HEIGHT, DECK_PLOT_BG);
            if (mode == 2) deckAction(c, bypass ? "Bypassed" : "Bypass", HEAD_BYPASS_X, y, 110, HEAD_TIMING_HEIGHT, bypass, TEXT);
            if (mode == 2 && !warped) {
                text(c, bypass ? "Head " + Pattern.PADS[g] + " warps bypassed" : "Select a head warp",
                    x + 12, y + 43, 13, DIM);
                continue;
            }
            if (mode != 2) width = DECK_RIGHT - x;
            fill(c, x, y + 49, width, 1, LINE);
            int tick = 0, captured = 0;
            boolean useStraight = mode == 0 || mode == 2 && straight;
            long duration = (long) total * SongWarps.ONE;
            long elapsed = mode == 2 ? warpedTime(warpedTime(duration, local), shared) : duration;
            for (int i = 0; i < count; ++i) {
                int start = useStraight ? i * total / count : tick;
                long base = (long) start * SongWarps.ONE;
                long time = mode == 2 ? warpedTime(warpedTime(base, local), shared) : base;
                float marker = x + (width - 2) * time / (float) elapsed;
                fill(c, marker, y + 23, 1, 26, active ? COLORS[g] : DIM);
                if (i == selectedVisit) fill(c, marker, y + 7, 3, 12, HIT);
                int address = p.clipCell(p.pathCell(plane, g, timingVisits[i]));
                if (active && i == playingVisit && address == position(plane, g))
                    fill(c, marker, y + 16, 3, 35, TEXT);
                captured += p.dwell(plane, g, timingVisits[i]);
                int boundary = (int) (((long) captured * total + recorded / 2) / recorded);
                tick = Math.max(tick + 1, Math.min(total - (count - i - 1), boundary));
            }
        }
    }

    private static long warpedTime(long tick, int[] offsets) {
        if (offsets.length == 0) return tick;
        int period = offsets.length - 1;
        long index = tick / SongWarps.ONE;
        int phase = (int) (index % period);
        return (index / period) * offsets[period] + offsets[phase]
            + (long) (offsets[phase + 1] - offsets[phase]) * (tick % SongWarps.ONE) / SongWarps.ONE;
    }

    private void drawMixer(Canvas c, Pattern p) {
        TrkrAudio.Output profile = owner.audio.outputProfile();
        int db = owner.audio.outputDb(profile);
        deckField(c, "Master", caps(TrkrActivity.outputDbLabel(db)), DECK_LEFT, OUTPUT_Y, OUTPUT_WIDTH,
            OUTPUT_HEIGHT, TEXT, mixerFocused(MIX_MASTER_FOCUS));
        String route = profile.label + "  ·  " + TrkrActivity.outputRateLabel(owner.audio.sampleRate());
        fittedText(c, caps(route), 258, 154, 13, 191, TEXT);
        int rms = (int) owner.readout[Pattern.DISPLAY_RMS], peak = (int) owner.readout[Pattern.DISPLAY_PEAK];
        text(c, "PEAK " + dbFs(peak), 460, 143, 12, DIM);
        text(c, "RMS  " + dbFs(rms), 460, 163, 12, DIM);
        if (mixView == SENDS_TAB) { drawSends(c, p); return; }
        if (mixerEffectsPage()) { drawEffects(c, p, profile); return; }
        for (int g = 0; g < Pattern.GROUPS; ++g) {
            int x = 24 + g * MIX_STRIDE;
            boolean active = p.internal(g);
            int color = p.heardInMix(g) ? COLORS[g] : DIM;
            int level = p.level(g), pan = p.pan(g);
            boolean focused = active && mixerFocused(MIX_FIELDS_FOCUS) && g == owner.group;
            boolean levelFocus = focused && mixFieldFocus == LEVEL_FOCUS;
            boolean panFocus = focused && mixFieldFocus == PAN_FOCUS;
            boolean switchFocus = focused && mixFieldFocus == MUTE_SOLO_FOCUS;
            mixerHeading(c, p, g, color);
            if (levelFocus) controlSurface(c, x, 208, MIX_WIDTH, 113, true, mixAdjusting);
            centered(c, active ? "LEVEL " + level : "MIDI ONLY", x, 226, MIX_WIDTH, 14, color);
            fill(c, x + 52, LEVEL_TOP, 28, LEVEL_BOTTOM - LEVEL_TOP, DECK_PLOT_BG);
            if (active) {
                int y = LEVEL_BOTTOM - Math.round(level * (LEVEL_BOTTOM - LEVEL_TOP) / 100f);
                fill(c, x + 52, y, 28, LEVEL_BOTTOM - y, p.heardInMix(g) ? pathShade(g, true) : LINE);
                fill(c, x + 40, y - 3, 52, 6, levelFocus ? HIT : color);
            }
            if (panFocus) controlSurface(c, x, PAN_TOP, MIX_WIDTH, PAN_BOTTOM - PAN_TOP, true, mixAdjusting);
            String balance = pan < 0 ? -pan + "L" : pan > 0 ? pan + "R" : "C";
            centered(c, "PAN " + balance, x, 348, MIX_WIDTH, 14, color);
            fill(c, x + 16, 369, 100, 3, LINE);
            fill(c, x + 65, 365, 2, 11, DIM);
            if (active) mixBar(c, x + 16, 369, 100, (pan + 100) / 200f, panFocus ? HIT : color);
            text(c, "L", x + 13, 402, 12, DIM);
            text(c, "R", x + 111, 402, 12, DIM);
            if (active) {
                drawMixerSwitch(c, "Mute", x, p.muted(g), switchFocus && !mixSoloFocus);
                drawMixerSwitch(c, "Solo", x + 69, p.soloed(g), switchFocus && mixSoloFocus);
            }
        }
    }

    private void drawMixerSwitch(Canvas c, String label, int x, boolean active, boolean focused) {
        int inset = focused ? 3 : 0;
        if (focused) controlSurface(c, x, MIX_BUTTON_TOP, 63, ROW_HEIGHT, true, false);
        deckAction(c, label, x + inset, MIX_BUTTON_TOP + inset, 63 - 2 * inset, ROW_HEIGHT - 2 * inset, active, TEXT);
    }

    private void mixerHeading(Canvas c, Pattern p, int g, int ink) {
        int x = DECK_LEFT + g * MIX_STRIDE;
        fill(c, x, MIX_STRIP_TOP, MIX_WIDTH, owner.group == g ? 2 : 1, owner.group == g ? COLORS[g] : LINE);
        fittedText(c, Pattern.PADS[g] + "  " + Pattern.MODELS[p.group(g, 0)], x + 4, MIX_STRIP_TOP + 24,
            15, MIX_WIDTH - 8, ink);
    }

    private void drawSends(Canvas c, Pattern pattern) {
        for (int g = 0; g < Pattern.GROUPS; ++g) {
            int x = 24 + g * MIX_STRIDE;
            boolean enabled = pattern.internal(g);
            int color = pattern.heardInMix(g) ? COLORS[g] : DIM;
            mixerHeading(c, pattern, g, color);
            if (!enabled) {
                centered(c, "MIDI ONLY", x, 239, MIX_WIDTH, 14, DIM);
                continue;
            }
            for (int row = 0; row < MixEffects.SEND_ORDER.length; ++row) {
                int y = SEND_TOP + row * SEND_STRIDE;
                int value = pattern.send(g, MixEffects.SEND_ORDER[row]);
                boolean focused = mixerFocused(MIX_FIELDS_FOCUS) && g == owner.group && row == mixFieldFocus;
                controlSurface(c, x, y, MIX_WIDTH, SEND_HEIGHT, focused, mixAdjusting);
                centered(c, MixEffects.SEND_LABELS[row] + "  " + value + "%", x, y + 22, MIX_WIDTH, 15, color);
                mixBar(c, x + 16, y + 38, 100, value / 100f, focused ? HIT : color);
            }
        }
    }

    private void drawEffects(Canvas c, Pattern pattern, TrkrAudio.Output profile) {
        boolean xy = mixView == XY_TAB;
        int tabs = xy ? FxZones.COUNT : EFFECT_PAGES.length;
        for (int i = 0; i < tabs; ++i) {
            String name = xy ? (i == 0 ? "RETURN" : FxZones.NAMES[i]) : MixEffects.NAMES[EFFECT_PAGES[i]];
            boolean selected = (xy ? xyPage : effectPage) == i;
            int ink = xy ? FxZoneField.zoneInk(i) : selected ? TEXT : DIM;
            if (selected && mixerFocused(MIX_PAGES_FOCUS))
                controlSurface(c, columnX(i, tabs), MIX_STRIP_TOP + 2, columnWidth(tabs), MIX_STRIP_HEIGHT - 5, true, false);
            deckTab(c, name, columnX(i, tabs), columnWidth(tabs),
                211, MIX_STRIP_TOP + MIX_STRIP_HEIGHT, selected, ink, xy ? ink : HIT);
        }
        if (highPassPage()) {
            drawHighPass(c, owner.audio.outputHighPass(profile));
            return;
        }
        boolean zone = xyProcessorPage(), cue = cuePage();
        for (int i = 0; i < mixFieldCount(); ++i) {
            int field = mixField(i);
            TonePages.Parameter parameter = mixParameter(field);
            int value = cue ? cueFieldValue(field) : zone ? pattern.fxZoneParam(field) : pattern.effect(field);
            int x = DECK_LEFT + (i % EFFECT_COLUMNS) * EFFECT_COLUMN_STRIDE;
            int y = EFFECT_TOP + (i / EFFECT_COLUMNS) * effectRowStride();
            boolean enabled = zone || cue || effectEnabled(pattern, field);
            boolean focused = enabled && i == mixFieldFocus && mixerFocused(MIX_FIELDS_FOCUS);
            int accent = mixerAccent(focused);
            controlSurface(c, x, y, EFFECT_WIDTH, zone ? XY_EFFECT_HEIGHT : EFFECT_HEIGHT, focused, mixAdjusting);
            text(c, parameter != null ? parameter.label : MixEffects.LABELS[field], x + EFFECT_TRACK_INSET, y + 17, 14, DIM);
            int ink = parameter == null && field == MixEffects.DUCK_KEY && value > 0 ? COLORS[value - 1] : TEXT;
            String readout = cue ? CueEffects.display(field, value)
                : zone ? parameter.display(value) : enabled ? MixEffects.label(field, value) : "—";
            text(c, readout, x + EFFECT_TRACK_INSET, y + (zone ? 37 : 40), 20, enabled ? ink : DIM);
            if (mixFieldCycles(field)) text(c, "›", x + 146, y + (zone ? 37 : 40), 20, accent);
            else if (enabled) mixBar(c, x + EFFECT_TRACK_INSET, y + (zone ? 48 : 54), EFFECT_TRACK_WIDTH,
                parameter != null ? (float) parameter.sliderPosition(value) : MixEffects.sliderPosition(field, value), accent);
        }
        if (!xy && currentEffect() == MixEffects.PRIORITY) {
            int reduction = (int) owner.readout[Pattern.DISPLAY_DUCK];
            String amount = reduction / 10 + "." + reduction % 10 + " dB";
            text(c, "GAIN REDUCTION  " + amount, 24, 467, 12, reduction > 0 ? HIT : DIM);
        }
    }

    private void drawHighPass(Canvas c, int cutoff) {
        int x = DECK_LEFT + 42, y = EFFECT_TOP + 18, w = DECK_WIDTH - 58, h = 113;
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
        controlSurface(c, DECK_LEFT, HIGH_PASS_CONTROL_Y, DECK_WIDTH - 6, 474 - HIGH_PASS_CONTROL_Y, focused, mixAdjusting);
        text(c, "CUTOFF", HIGH_PASS_TRACK_X, HIGH_PASS_CONTROL_Y + 22, 14, DIM);
        text(c, cutoff == 0 ? "OFF" : cutoff + " HZ", HIGH_PASS_TRACK_X + 86, HIGH_PASS_CONTROL_Y + 23, 19, TEXT);
        rightText(c, "12 DB/OCT", HIGH_PASS_TRACK_X + HIGH_PASS_TRACK_W, HIGH_PASS_CONTROL_Y + 22, 13, DIM);
        float position = cutoff == 0 ? 0 : HIGH_PASS_OFF + (1 - HIGH_PASS_OFF)
            * (float) (Math.log((double) cutoff / TrkrAudio.MIN_HIGH_PASS_HZ)
                / Math.log((double) TrkrAudio.MAX_HIGH_PASS_HZ / TrkrAudio.MIN_HIGH_PASS_HZ));
        slider(c, HIGH_PASS_TRACK_X, HIGH_PASS_CONTROL_Y + 48, HIGH_PASS_TRACK_W, position, 0, mixerAccent(focused));
    }

    private boolean mixerFocused(int row) { return mixFocusVisible && mixFocusRow == row; }

    private int mixerAccent(boolean focused) { return focused || !mixFocusVisible ? HIT : DIM; }

    private static float highPassFrequencyPosition(int hz) { return (float) (Math.log10(hz / 10.) / 2); }

    private static boolean effectEnabled(Pattern pattern, int field) {
        return field != MixEffects.BUS_SHAPE || pattern.effect(MixEffects.BUS_CIRCUIT) != MixEffects.SOFT;
    }

    private boolean mixerEffectsPage() { return mixView == XY_TAB || mixView == EFFECTS_TAB; }
    private int currentEffect() { return EFFECT_PAGES[effectPage]; }
    private boolean highPassPage() { return mixView == EFFECTS_TAB && currentEffect() == MixEffects.HIGH_PASS; }
    private boolean cuePage() { return mixView == EFFECTS_TAB && currentEffect() == MixEffects.CUES; }
    private boolean xyProcessorPage() { return mixView == XY_TAB && xyPage != 0; }
    private int effectRowStride() { return xyProcessorPage() ? XY_EFFECT_STRIDE : EFFECT_STRIDE; }

    private int mixFieldCount() {
        if (cuePage()) return CueEffects.FIELDS.length;
        if (mixView != XY_TAB) return MixEffects.CONTROLS[currentEffect()].length;
        return xyPage == 0 ? 1 : FxZones.FIRST_PARAM[xyPage + 1] - FxZones.FIRST_PARAM[xyPage];
    }

    private int mixField(int index) {
        if (cuePage()) return index;
        if (mixView != XY_TAB) return MixEffects.CONTROLS[currentEffect()][index];
        return xyPage == 0 ? MixEffects.XY_RETURN : FxZones.FIRST_PARAM[xyPage] + index;
    }

    private TonePages.Parameter mixParameter(int field) {
        if (cuePage()) return CueEffects.FIELDS[field];
        return xyProcessorPage() ? FxZones.PARAMS[field] : null;
    }

    private boolean mixFieldCycles(int field) {
        TonePages.Parameter parameter = mixParameter(field);
        return parameter != null ? parameter.choices.length != 0 : MixEffects.cycles(field);
    }

    private int cueFieldValue(int field) {
        return field == CueEffects.SLOT ? cueSlot : owner.cueValue(cueSlot, field);
    }

    private void setCueField(int field, int value) {
        if (field == CueEffects.SLOT) cueSlot = CueEffects.clamp(field, value);
        else if (owner.setCueValue(cueSlot, field, value)) owner.saveCue(cueSlot);
        invalidate();
    }

    private void mixBar(Canvas c, int x, int y, int width, float amount, int color) {
        slider(c, x, y + 1, width, amount, 0, color);
    }

    private static int mixTabAt(float x) {
        int index = (int) ((x - DECK_LEFT) / EFFECT_COLUMN_STRIDE);
        return x < DECK_LEFT || index >= EFFECT_COLUMNS || x - DECK_LEFT - index * EFFECT_COLUMN_STRIDE >= EFFECT_WIDTH ? -1 : index;
    }

    private int mixFieldIndex(float x, float y) {
        int column = mixTabAt(x);
        if (column < 0 || y < EFFECT_TOP) return -1;
        int stride = effectRowStride(), row = (int) ((y - EFFECT_TOP) / stride);
        int index = row * EFFECT_COLUMNS + column;
        int height = xyProcessorPage() ? XY_EFFECT_HEIGHT : EFFECT_HEIGHT;
        return index >= mixFieldCount() || y - EFFECT_TOP - row * stride >= height ? -1 : index;
    }

    private static String dbFs(int level) {
        return level < 33 ? "—" : Math.round(20 * Math.log10(level / 32767.0)) + " dBFS";
    }

    private int mixerStripAt(float x) {
        int strip = (int) ((x - 24) / MIX_STRIDE);
        return x < 24 || strip >= Pattern.GROUPS || x >= 24 + strip * MIX_STRIDE + MIX_WIDTH ? -1 : strip;
    }

    void moveMixerFocus(int dx, int dy) {
        if (mixPointer >= 0 || owner.song.active()) return;
        mixFocusVisible = true;
        if (mixAdjusting) {
            adjustMixerFocus(dx, dy);
        } else if (mixFocusRow == MIX_TABS_FOCUS) {
            if (dx != 0) {
                int next = Math.max(0, Math.min(MIX_VIEWS.length - 1, mixTabFocus + dx));
                if (next != mixTabFocus) selectMixerTab(next, false);
            } else if (dy > 0) mixFocusRow = MIX_MASTER_FOCUS;
        } else if (mixFocusRow == MIX_MASTER_FOCUS) {
            if (dy < 0) mixFocusRow = MIX_TABS_FOCUS;
            else if (dy > 0) {
                if (mixerEffectsPage()) mixFocusRow = MIX_PAGES_FOCUS;
                else enterMixerFields();
            }
        } else if (mixFocusRow == MIX_PAGES_FOCUS) {
            if (dy < 0) mixFocusRow = MIX_MASTER_FOCUS;
            else if (dy > 0) enterMixerFields();
            else if (mixView == XY_TAB) xyPage = Math.max(0, Math.min(FxZones.COUNT - 1, xyPage + dx));
            else effectPage = Math.max(0, Math.min(EFFECT_PAGES.length - 1, effectPage + dx));
        } else {
            int row = mixerEffectsPage() ? mixFieldFocus / EFFECT_COLUMNS : mixFieldFocus;
            if (dy < 0 && row == 0) mixFocusRow = mixerEffectsPage() ? MIX_PAGES_FOCUS : MIX_MASTER_FOCUS;
            else if (mixerEffectsPage()) moveEffectFocus(dx, dy);
            else moveStripFocus(dx, dy);
        }
        owner.invalidateControls();
    }

    void activateMixerFocus() {
        if (mixPointer >= 0 || owner.song.active()) return;
        mixFocusVisible = true;
        if (mixFocusRow == MIX_TABS_FOCUS) {
            if (mixTabFocus == XY_TAB || mixTabFocus == METERS_TAB) selectMixerTab(mixTabFocus, true);
            else mixFocusRow = MIX_MASTER_FOCUS;
        } else if (mixFocusRow == MIX_MASTER_FOCUS) {
            owner.chooseOutput();
        } else if (mixFocusRow == MIX_PAGES_FOCUS) {
            enterMixerFields();
        } else if (mixerEffectsPage()) {
            mixAdjusting = !mixAdjusting && mixerFieldEnabled(mixFieldFocus);
        } else if (owner.pattern.internal(owner.group)) {
            if (mixView == LEVELS_TAB && mixFieldFocus == MUTE_SOLO_FOCUS)
                owner.toggleMixerButton(owner.group, mixSoloFocus);
            else mixAdjusting = !mixAdjusting;
        } else {
            mixAdjusting = false;
        }
        invalidate();
    }

    private void enterMixerFields() {
        if (!mixerEffectsPage() && !owner.pattern.internal(owner.group)) {
            int group = 0;
            while (group < Pattern.GROUPS && !owner.pattern.internal(group)) ++group;
            if (group == Pattern.GROUPS) return;
            owner.group = group;
        }
        mixFieldFocus = 0;
        mixFocusRow = MIX_FIELDS_FOCUS;
    }

    private boolean mixerFieldEnabled(int index) {
        return highPassPage() || cuePage() || xyProcessorPage() || effectEnabled(owner.pattern, mixField(index));
    }

    private void moveEffectFocus(int dx, int dy) {
        if (highPassPage()) return;
        int row = mixFieldFocus / EFFECT_COLUMNS, column = mixFieldFocus % EFFECT_COLUMNS;
        if (dx != 0) {
            int next = mixFieldFocus + dx;
            if (next >= row * EFFECT_COLUMNS && next < Math.min((row + 1) * EFFECT_COLUMNS, mixFieldCount())
                    && mixerFieldEnabled(next)) mixFieldFocus = next;
        } else {
            int first = (row + dy) * EFFECT_COLUMNS;
            if (first >= mixFieldCount()) return;
            int next = Math.min(first + column, mixFieldCount() - 1);
            while (next >= first && !mixerFieldEnabled(next)) --next;
            if (next >= first) mixFieldFocus = next;
        }
    }

    private void moveStripFocus(int dx, int dy) {
        boolean sends = mixView == SENDS_TAB;
        if (dy != 0) {
            int last = sends ? MixEffects.SEND_ORDER.length - 1 : MUTE_SOLO_FOCUS;
            mixFieldFocus = Math.max(0, Math.min(last, mixFieldFocus + dy));
            mixSoloFocus = false;
            return;
        }
        boolean buttons = !sends && mixFieldFocus == MUTE_SOLO_FOCUS;
        if (buttons && mixSoloFocus != (dx > 0)) {
            mixSoloFocus = dx > 0;
            return;
        }
        for (int g = owner.group + dx; g >= 0 && g < Pattern.GROUPS; g += dx) {
            if (!owner.pattern.internal(g)) continue;
            owner.group = g;
            mixSoloFocus = dx < 0;
            return;
        }
    }

    private void adjustMixerFocus(int dx, int dy) {
        int amount = dx - 10 * dy;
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
            if (!mixerFieldEnabled(mixFieldFocus)) return;
            int field = mixField(mixFieldFocus);
            if (mixFieldCycles(field)) amount = dx - dy;
            if (cuePage()) {
                setCueField(field, cueFieldValue(field) + amount);
                return;
            }
            if (xyProcessorPage()) {
                int value = pattern.fxZoneParam(field);
                pattern.setFxZoneParam(field, value + amount * FxZones.PARAMS[field].step);
                if (value == pattern.fxZoneParam(field)) return;
            } else {
                int value = pattern.effect(field);
                pattern.setEffect(field, value + amount);
                if (value == pattern.effect(field)) return;
            }
        } else {
            int g = owner.group;
            if (!pattern.internal(g)) return;
            if (mixView == SENDS_TAB) {
                int bus = MixEffects.SEND_ORDER[mixFieldFocus], value = pattern.send(g, bus);
                pattern.setSend(g, bus, value + amount);
                if (value == pattern.send(g, bus)) return;
            } else if (mixFieldFocus == PAN_FOCUS) {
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
        mixTabFocus = tab;
        if (tab == METERS_TAB) owner.showMeters(!toggle || !owner.metersVisible);
        else if (tab == XY_TAB) {
            boolean open = !toggle || mixView != XY_TAB || !owner.fxZonesVisible;
            mixView = XY_TAB;
            owner.showFxZones(open);
        } else mixView = tab;
        invalidate();
    }

    private void touchMixerFocus(int row, int field) {
        mixFocusVisible = mixAdjusting = false;
        mixFocusRow = row;
        mixFieldFocus = field;
    }

    private void tapMixer(float x, float y) {
        if (y >= TAB_BOTTOM && y < DECK_HEAD_BOTTOM) {
            touchMixerFocus(MIX_TABS_FOCUS, 0);
            selectMixerTab(columnAt(x, MIX_VIEWS.length), true);
            return;
        }
        if (x < 24 + OUTPUT_WIDTH && y >= OUTPUT_Y && y < OUTPUT_Y + OUTPUT_HEIGHT) {
            touchMixerFocus(MIX_MASTER_FOCUS, 0);
            owner.chooseOutput();
            return;
        }
        if (mixerEffectsPage()) {
            if (y >= MIX_STRIP_TOP && y < MIX_STRIP_TOP + MIX_STRIP_HEIGHT) {
                if (x >= DECK_LEFT && x < DECK_RIGHT) {
                    touchMixerFocus(MIX_PAGES_FOCUS, 0);
                    if (mixView == XY_TAB) xyPage = columnAt(x, FxZones.COUNT);
                    else effectPage = columnAt(x, EFFECT_PAGES.length);
                    invalidate();
                }
            } else if (!highPassPage()) {
                int index = mixFieldIndex(x, y);
                if (index < 0) return;
                int field = mixField(index);
                if (!mixFieldCycles(field)) return;
                touchMixerFocus(MIX_FIELDS_FOCUS, index);
                if (cuePage()) {
                    TonePages.Parameter parameter = CueEffects.FIELDS[field];
                    owner.dialog().setTitle(parameter.label)
                        .setSingleChoiceItems(parameter.choices, cueFieldValue(field), (dialog, choice) -> {
                            setCueField(field, choice);
                            dialog.dismiss();
                        }).show();
                    return;
                }
                Pattern pattern = owner.pattern;
                if (xyProcessorPage()) {
                    TonePages.Parameter parameter = FxZones.PARAMS[field];
                    int next = (pattern.fxZoneParam(field) - parameter.min + 1) % parameter.choices.length;
                    pattern.setFxZoneParam(field, parameter.min + next);
                } else {
                    pattern.setEffect(field, (pattern.effect(field) + 1) % (MixEffects.MAX[field] + 1));
                }
                owner.mixChanged();
                owner.saveWorkspace();
                invalidate();
            }
            return;
        }
        int strip = mixerStripAt(x);
        if (strip >= 0 && y >= MIX_STRIP_TOP && y < (mixView == SENDS_TAB ? SEND_TOP : LEVEL_TOP - 3)) {
            touchMixerFocus(MIX_FIELDS_FOCUS, 0);
            owner.group = strip;
            owner.invalidateControls();
            return;
        }
        if (mixView != LEVELS_TAB || !rowAt(y, MIX_BUTTON_TOP)) return;
        if (strip < 0 || !owner.pattern.internal(strip)) return;
        float local = x - 24 - strip * MIX_STRIDE;
        touchMixerFocus(MIX_FIELDS_FOCUS, MUTE_SOLO_FOCUS);
        mixSoloFocus = local >= MIX_WIDTH / 2;
        owner.toggleMixerButton(strip, mixSoloFocus);
    }

    private boolean touchMixer(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (owner.page != TrkrActivity.MIXER) return false;
                float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
                if (highPassPage()) {
                    if (x < DECK_LEFT || x >= DECK_RIGHT || y < HIGH_PASS_CONTROL_Y || y >= 475) return false;
                    touchMixerFocus(MIX_FIELDS_FOCUS, 0);
                    mixControl = MIX_HIGH_PASS;
                    highPassProfile = owner.audio.outputProfile();
                } else if (mixerEffectsPage()) {
                    int index = mixFieldIndex(x, y);
                    if (index < 0) return false;
                    int field = mixField(index);
                    boolean zone = xyProcessorPage();
                    if (mixFieldCycles(field) || (!zone && !cuePage() && !effectEnabled(owner.pattern, field))) return false;
                    touchMixerFocus(MIX_FIELDS_FOCUS, index);
                    mixControl = cuePage() ? MIX_CUE : zone ? MIX_ZONE : MIX_EFFECT;
                    mixTarget = field;
                    mixGroup = index % EFFECT_COLUMNS;
                } else {
                    int g = mixerStripAt(x);
                    if (g < 0 || !owner.pattern.internal(g)) return false;
                    mixGroup = g;
                    if (mixView == SENDS_TAB) {
                        if (y < SEND_TOP) return false;
                        int row = (int) ((y - SEND_TOP) / SEND_STRIDE);
                        if (row >= MixEffects.SEND_ORDER.length || y - SEND_TOP - row * SEND_STRIDE >= SEND_HEIGHT) return false;
                        touchMixerFocus(MIX_FIELDS_FOCUS, row);
                        mixControl = MIX_SEND;
                        mixTarget = MixEffects.SEND_ORDER[row];
                    } else {
                        if ((y < LEVEL_TOP - 3 || y >= LEVEL_BOTTOM + 13) && (y < PAN_TOP || y >= PAN_BOTTOM))
                            return false;
                        mixControl = y >= PAN_TOP ? MIX_PAN : MIX_LEVEL;
                        touchMixerFocus(MIX_FIELDS_FOCUS, y >= PAN_TOP ? PAN_FOCUS : LEVEL_FOCUS);
                    }
                }
                mixPointer = event.getPointerId(0);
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

    private void updateMixer(MotionEvent event, int pointer) {
        Pattern p = owner.pattern;
        float x = (event.getX(pointer) - x0) / scale;
        if (mixControl == MIX_HIGH_PASS) {
            float fraction = (x - HIGH_PASS_TRACK_X) / HIGH_PASS_TRACK_W;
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
        if (mixControl == MIX_CUE) {
            float fraction = (x - (DECK_LEFT + EFFECT_TRACK_INSET + mixGroup * EFFECT_COLUMN_STRIDE)) / EFFECT_TRACK_WIDTH;
            int value = CueEffects.FIELDS[mixTarget].sliderValue(fraction);
            if (owner.setCueValue(cueSlot, mixTarget, value)) {
                mixDirty = true;
                invalidate();
            }
            return;
        }
        if (mixControl == MIX_SEND) {
            int value = Math.round(x - (40 + mixGroup * MIX_STRIDE));
            value = Math.max(0, Math.min(100, value));
            if (value == p.send(mixGroup, mixTarget)) return;
            p.setSend(mixGroup, mixTarget, value);
        } else if (mixControl == MIX_EFFECT || mixControl == MIX_ZONE) {
            float fraction = (x - (DECK_LEFT + EFFECT_TRACK_INSET + mixGroup * EFFECT_COLUMN_STRIDE)) / EFFECT_TRACK_WIDTH;
            if (mixControl == MIX_ZONE) {
                int value = FxZones.PARAMS[mixTarget].sliderValue(fraction);
                if (value == p.fxZoneParam(mixTarget)) return;
                p.setFxZoneParam(mixTarget, value);
            } else {
                int value = MixEffects.sliderValue(mixTarget, fraction);
                if (value == p.effect(mixTarget)) return;
                p.setEffect(mixTarget, value);
            }
        } else if (mixControl == MIX_PAN) {
            int pan = Math.round((x - (24 + mixGroup * MIX_STRIDE + 66)) * 2);
            pan = Math.max(-100, Math.min(100, pan));
            if (Math.abs(pan) <= 4) pan = 0;
            if (pan == p.pan(mixGroup)) return;
            p.setPan(mixGroup, pan);
        } else {
            float y = (event.getY(pointer) - y0) / scale;
            int level = Math.round((LEVEL_BOTTOM - y) * 100 / (LEVEL_BOTTOM - LEVEL_TOP));
            level = Math.max(0, Math.min(100, level));
            if (level == p.level(mixGroup)) return;
            p.setGroup(mixGroup, 1, level);
        }
        mixDirty = true;
        owner.mixChanged();
        invalidate();
    }

    private void finishMix() {
        mixPointer = -1;
        if (mixDirty) {
            if (mixControl == MIX_HIGH_PASS) owner.saveOutputHighPass(highPassProfile);
            else if (mixControl == MIX_CUE) owner.saveCue(cueSlot);
            else owner.saveWorkspace();
        }
        mixDirty = false;
        highPassProfile = null;
    }

    @Override protected void onDetachedFromWindow() {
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
        drawDeckHead(c, g, editEngineName(p, g, model));
        fill(c, DECK_LEFT, EDIT_MODE_BOTTOM - 1, DECK_WIDTH, 1, LINE);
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
        for (int i = 0; i < (filter ? FILTER_TRACE_FIELDS.length : 5); ++i) {
            int field = filter ? FILTER_TRACE_FIELDS[i] : fields[i];
            baseEnvelope[i] = p.voice(g, model, field);
            cellEnvelope[i] = live != 0 && !editing
                ? (short) (owner.readout[display + 1 + i / 4] >>> (16 * (i % 4)))
                : owner.envelopeValue(field);
        }
        drawAdsrCurves(c, g, filter, editing && p.locksBypassed(), live);
        String[] labels = filter ? FILTER_LABELS : AMP_LABELS;
        for (int i = 0; i < fields.length; ++i) {
            // Gate is part of the shared Filter trace, but edited on the Amp page.
            int traceIndex = !filter || i < 4 ? i : i < 6 ? i + 1
                : fields[i] == VoicePatch.PEAK_CUTOFF ? 8 : 7;
            int locked = (lockedFields & (1 << traceIndex)) != 0
                ? (short) (owner.readout[display + 1 + traceIndex / 4] >>> (16 * (traceIndex % 4))) : Pattern.NO_LOCK;
            drawEditField(c, fields[i], labels[i], i, i == focus, locked);
        }
        drawEditFooter(c);
    }

    private void drawEditModes(Canvas c, Pattern p, int g, int model, int mode) {
        boolean locks = owner.editingLocks();
        int col = DECK_WIDTH / (locks ? 4 : 3);
        deckTab(c, "Amp ADSR", DECK_LEFT, col, 157, EDIT_MODE_BOTTOM, mode == 0);
        deckTab(c, "Filter ADSR", DECK_LEFT + col, col, 157, EDIT_MODE_BOTTOM, mode == 1);
        if (Pattern.hasEngineControls(model)) {
            int synth = p.synth(g);
            String engine = model >= VoicePatch.SYNTHS ? Pattern.MODELS[model]
                : VoicePatch.fullTone(synth) == null ? "Hit" : VoicePatch.SYNTH_NAMES[synth];
            deckTab(c, engine, DECK_LEFT + 2 * col, col, 157, EDIT_MODE_BOTTOM, mode == 2);
        }
        if (locks)
            deckTab(c, "Glitch locks", DECK_LEFT + 3 * col, col, 157, EDIT_MODE_BOTTOM, mode == 3);
    }

    private void drawEngineControls(Canvas c, Pattern p, int g, int model, int[] fields, int focus) {
        int synth = p.synth(g);
        boolean glitch = owner.envelopeMode() == 3, phrase = model >= Pattern.CUT_MODEL;
        TonePages tone = owner.activeTonePages();
        String[] labels = tone != null ? null : glitch ? VoicePatch.GLITCH_LABELS
            : phrase ? VoicePatch.PHRASE_LABELS[model - Pattern.CUT_MODEL] : VoicePatch.HIT_LABELS[synth];
        int mapField = SamplePatch.regionSourceField(model);
        boolean mapPage = mapField >= 0 && fields[0] == mapField;
        if (glitch) text(c, "CELL FX  ·  GLT", DECK_LEFT, 219, 17, DIM);
        if (tone != null) {
            TonePages.Selection selection = owner.activeEngineSelection();
            int page = owner.enginePage(), position = selection.position(page);
            centered(c, "‹", DECK_LEFT, 220, EDIT_PAGE_ARROW, 28, position > 0 ? HIT : DIM);
            centered(c, "›", DECK_RIGHT - EDIT_PAGE_ARROW, 220, EDIT_PAGE_ARROW, 28,
                position + 1 < selection.count() ? HIT : DIM);
            String pageName = selection.name(page);
            text(c, pageName, DECK_LEFT + EDIT_PAGE_ARROW + 8, 220, 19, TEXT);
            if (mapPage) fittedText(c, owner.regionMapStatus(g, mapField), 196, 220, 15, 288, COLORS[g]);
            text(c, (position + 1) + " / " + selection.count(), DECK_RIGHT - EDIT_PAGE_ARROW - 66, 220, 13, DIM);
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
                editFieldX(fields.length), editFieldY(fields.length), EDIT_FIELD_WIDTH, 54, COLORS[g]);
        if (mapPage && owner.envelopeValue(mapField) == SamplePatch.MAP_TRANSIENTS) {
            deckField(c, "Regions", owner.transientRegionCount(g, model, owner::envelopeValue),
                editFieldX(fields.length), editFieldY(fields.length), EDIT_FIELD_WIDTH, 54, COLORS[g]);
            if (!owner.editingLocks()) {
                int index = fields.length + 1;
                inlineField(c, "Sensitivity", editFieldX(index), editFieldY(index), EDIT_FIELD_WIDTH, 54,
                    0, 100, owner.transientSensitivity(g), n -> n + "%");
            }
        }
    }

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
        text(c, VoicePatch.display(FullNoisePatch.COUNT_BANDS, count) + " active bands", DECK_LEFT + 8, 251, 13, DIM);
        fill(c, DECK_LEFT, 258, DECK_WIDTH, 43, DECK_PLOT_BG);
        fill(c, DECK_LEFT + 8, 279, DECK_WIDTH - 16, 1, LINE);
        for (int band = 0; band < 32; ++band) {
            int field = FullNoisePatch.LEVELS + band;
            int level = bypassed ? pattern.voice(group, VoicePatch.FULL_NOISE_MODEL, field) : owner.envelopeValue(field);
            int amount = Math.max(0, Math.min(10, count - band * 10));
            float height = 16f * Math.abs(level) / 100f * amount / 10f;
            float x = DECK_LEFT + 10 + band * 17.1f;
            int color = height > 0 ? COLORS[group] : LINE;
            fill(c, x, level >= 0 ? 279 - height : 279, 12, Math.max(2, height), color);
        }
    }

    private static int editFieldX(int index) { return DECK_LEFT + index % 4 * EDIT_FIELD_STRIDE; }

    private int editFieldY(int index) {
        return editFieldHeight() == 74 ? 306 + index / 4 * 77 : 245 + index / 4 * 107;
    }

    private int editFieldHeight() { return owner.envelopeMode() < 2 || noiseBankPage() ? 74 : 104; }

    private int editTrackY(int index) { return editFieldY(index) + editFieldHeight() - 16; }

    private static float editHandleX(int index, int field, int value) {
        return editFieldX(index) + EDIT_TRACK_INSET +
            (float) VoicePatch.sliderPosition(field, value) * (EDIT_FIELD_WIDTH - 2 * EDIT_TRACK_INSET);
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
        int accent = focused ? HIT : hasLock && !bypassed ? COLORS[g] : DIM;
        controlSurface(c, x, y, EDIT_FIELD_WIDTH, height, focused, adjusting);
        boolean glides = editing && pattern.voiceLockGlides(g, owner.cell, field);
        text(c, caps(label) + (glides ? " ↗" : ""), x + 8, y + 16, 14, glides && !bypassed ? COLORS[g] : DIM);
        boolean choice = VoicePatch.choices(field).length > 0;
        String formatted = caps(VoicePatch.display(field, value));
        editValue(c, formatted, x + 8, y + (hasLock ? 35 : 42), choice ? 118 : 126, valueColor);
        if (hasLock) {
            String reference = (bypassed ? "Lock " : "Base ") + VoicePatch.display(field, bypassed ? locked : base);
            text(c, reference, x + 8, y + 48, 12, DIM);
        }
        if (choice) {
            text(c, "▾", x + EDIT_FIELD_WIDTH - 18, y + 42, 15, accent);
        } else {
            int start = x + EDIT_TRACK_INSET, end = x + EDIT_FIELD_WIDTH - EDIT_TRACK_INSET;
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

    private void drawEditFooter(Canvas c) {
        if (owner.editingLocks()) {
            int field = owner.focusedEnvelopeField();
            text(c, "LOCK " + Pattern.PADS[owner.group] + " " + coordinate(owner.cell) + "  ·  "
                + VoicePatch.lockLabel(field) + (owner.pattern.glidesAllLocks() ? "  ·  GLIDE ALL"
                    : owner.pattern.voiceLockGlides(owner.group, owner.cell, field) ? "  ·  CELL GLIDE" : ""),
                DECK_LEFT, 471, 12, COLORS[owner.group]);
        } else {
            text(c, owner.envelopeEditing ? "D-pad adjust  ·  Select done" : "D-pad focus  ·  Select adjust",
                DECK_LEFT, 471, 12, DIM);
        }
        drawPatternTransport(c, true);
        footer(c, FOOT_AUDITION, "Audition", false);
        if (owner.editingLocks()) {
            footer(c, FOOT_LEFT, "Undo", false, owner.canUndoLock() ? TEXT : DIM);
            footer(c, FOOT_MIDDLE, owner.pattern.locksBypassed() ? "Restore" : "Bypass", false);
            footer(c, FOOT_RIGHT, "Clear", false);
        } else {
            footer(c, FOOT_LEFT, "Reset", false);
            footer(c, FOOT_MIDDLE, "MIDI learn", false);
            if (owner.envelopeMode() != 3) footer(c, FOOT_RIGHT, "Save", false);
        }
    }

    private int envelopeIndexAt(float x, float y) {
        if (x < DECK_LEFT || x >= DECK_RIGHT) return -1;
        int col = (int) (x - DECK_LEFT) / EDIT_FIELD_STRIDE;
        for (int row = 0; row < 2; ++row) {
            int index = row * 4 + col;
            int top = editFieldY(index);
            if (y >= top && y < top + editFieldHeight() && index < owner.envelopeFields().length) return index;
        }
        return -1;
    }

    private boolean touchEnvelope(MotionEvent e) {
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
            float dx = e.getX(pointer) - paramX, dy = paramY - e.getY(pointer);
            float delta = Math.abs(dx) > Math.abs(dy) ? dx : dy;
            float travel = Math.abs(delta) <= 4 * scale ? 0 : delta / (280 * scale);
            int value = VoicePatch.dragValue(dragField, dragInitial, travel);
            if (dragTrack) {
                float x = (e.getX(pointer) - x0) / scale - dragThumbOffset;
                float position = (x - editFieldX(dragIndex) - EDIT_TRACK_INSET)
                    / (EDIT_FIELD_WIDTH - 2 * EDIT_TRACK_INSET);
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
        for (int i = 0; i < (filter ? FILTER_TRACE_FIELDS.length : 5); ++i)
            if (i != 6 && baseEnvelope[i] != cellEnvelope[i]) compare = true;
        int[] active = bypassed ? baseEnvelope : cellEnvelope;
        int[] reference = bypassed ? cellEnvelope : baseEnvelope;
        // Both traces use the same compressed elapsed-time axis.
        int end = Math.max(baseEnvelope[4] + baseEnvelope[3], cellEnvelope[4] + cellEnvelope[3]);
        float timeScale = 564f / (float) Math.sqrt(end);
        fill(c, DECK_LEFT, EDIT_PLOT_TOP, DECK_WIDTH, 118, DECK_PLOT_BG);
        for (int i = 0; i <= 4; ++i)
            fill(c, DECK_LEFT + 1, EDIT_PLOT_BOTTOM - i * EDIT_TRACE_HEIGHT / 4f, 565, 1, LINE);
        fill(c, envelopeX(active[4], timeScale), EDIT_PLOT_BOTTOM - EDIT_TRACE_HEIGHT, 1, EDIT_TRACE_HEIGHT, DIM);
        text(c, filter ? "FILTER CUTOFF" : "AMPLITUDE", DECK_LEFT + 8, 199, 13, DIM);
        text(c, end + " ms", DECK_RIGHT - 82, 300, 11, DIM);
        float range = filter ? logOctaves(Math.max(40, .43f * owner.audio.sampleRate())) : 1f;
        if (compare) {
            drawAdsrTrace(c, reference, timeScale, DIM, true, filter, range, EDIT_PLOT_BOTTOM, EDIT_TRACE_HEIGHT);
            text(c, bypassed ? "Lock bypassed" : "Base reference", 455, 199, 13, DIM);
        }
        drawAdsrTrace(c, active, timeScale, COLORS[group], false, filter, range, EDIT_PLOT_BOTTOM, EDIT_TRACE_HEIGHT);
        if (live != 0) {
            int age = (int) (live & 0xffff) - 1;
            int value = (int) (live >>> 16 & 0xffff);
            int playedCell = (int) (live >>> 32 & 0xffff) - 1;
            float x = envelopeX(Math.min(age, end), timeScale);
            float level = filter ? logOctaves(value) / range : value / 10000f;
            float y = envelopeY(level, EDIT_PLOT_BOTTOM, EDIT_TRACE_HEIGHT);
            fill(c, x, EDIT_PLOT_BOTTOM - EDIT_TRACE_HEIGHT, 1, EDIT_TRACE_HEIGHT, DIM);
            paint.setColor(HIT);
            c.drawCircle(x, y, 3.5f, paint);
            String valueLabel = filter ? value + " Hz" : Math.round(value / 100f) + " %";
            text(c, (playedCell >= 0 ? "LIVE " + coordinate(playedCell) : "LIVE") + "  ·  " + valueLabel,
                208, 199, 12, HIT);
        } else if (filter && active[7] == 0 && active[8] == 0) {
            text(c, "Env 0  ·  Flat cutoff", 208, 199, 13, DIM);
        }
    }

    private static String crop(String text, int length) {
        return text.length() <= length ? text : text.substring(0, length - 1) + "…";
    }

    static String coordinate(int cell) {
        return "" + (char) ('A' + cell % Pattern.COLS) + (cell / Pattern.COLS + 1);
    }

    private int atGrid(float x, float y) {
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
        if (scale <= 0 || owner.modalEditorOpen()) return true;
        if (upper && owner.fxZonesVisible) return fxZoneField.touch(event, owner, x0, y0, scale);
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
                    if (action == HeadMeters.GRID) owner.showMeters(false);
                    else if (action >= 0) {
                        owner.group = action;
                        owner.invalidateControls();
                    } else invalidate();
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
        if (!upper && (touchInlineNumber(event, this::inlineNumberAt) || touchTempo(event) || touchSoundBrowser(event)
                || touchEnvelope(event) || touchMixer(event))) return true;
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
                capturePlane = owner.plane;
                captureGroup = owner.group;
                editOnTap = owner.page == TrkrActivity.TABLE;
                holdingCell = editOnTap || capturePlane == 3 || (capturePlane == 0 && capturePattern.slices(captureGroup));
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

    private void tapUpper(float x, float y) {
        if (y >= UPPER_CONTROL_Y && y < UPPER_CONTROL_Y + UPPER_CONTROL_H) {
            if (x >= UPPER_SIZE_X && x < UPPER_SIZE_X + UPPER_SIZE_W) owner.toggleGridSize();
            else if (x >= UPPER_LOCK_X && x < UPPER_LOCK_X + UPPER_LOCK_W) owner.toggleLocksView();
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
            owner.selectPlane((int) (x - UPPER_LEFT) / PLANE_PITCH);
        }
    }

    private void tapLower(float x, float y) {
        if (x < DECK_LEFT || x >= DECK_RIGHT) return;
        if (y >= TAB_TOP && y < TAB_BOTTOM) {
            int tab = pageTabAt(x);
            if (owner.song.active() && tab != TrkrActivity.PROJECT && tab != TrkrActivity.TIMING) return;
            if (owner.soundBrowser != null) owner.closeSoundBrowser();
            owner.page = tab;
            if (tab == TrkrActivity.MIXER) {
                touchMixerFocus(MIX_TABS_FOCUS, 0);
                mixTabFocus = mixView;
            }
            if (owner.page != TrkrActivity.EDIT) owner.locksView = false;
            owner.envelopeEditing = false;
            owner.invalidateControls();
            return;
        }
        int slot = footerSlot(x, y);
        if (slot >= 0) { tapFooter(slot); return; }
        if (owner.soundBrowser != null) { tapSoundBrowser(x, y, owner.soundBrowser); return; }
        if (owner.page == TrkrActivity.EDIT) { tapEnvelope(x, y); return; }
        if (owner.page == TrkrActivity.PROJECT) { tapProject(x, y); return; }
        if (owner.page == TrkrActivity.TIMING) { tapTimingDesk(x, y); return; }
        if (owner.page == TrkrActivity.MIXER) { tapMixer(x, y); return; }
        if (y >= TAB_BOTTOM && y < DECK_HEAD_BOTTOM) {
            if (x >= DECK_HEAD_LEFT) {
                owner.group = (int) (x - DECK_HEAD_LEFT) / DECK_HEAD_WIDTH;
                owner.invalidateControls();
            }
            return;
        }
        if (owner.page == TrkrActivity.HEAD) tapHead(x, y);
        else if (owner.page == TrkrActivity.TABLE) tapTable(x, y);
        else if (owner.page == TrkrActivity.ENGINE) tapEngine(x, y);
    }

    private void tapFooter(int slot) {
        if (slot == FOOT_PLAY) {
            if (owner.song.active() || owner.page == TrkrActivity.PROJECT && owner.song.arrangement())
                owner.song.togglePlay();
            else owner.togglePlay();
        } else if (owner.clipboardOpen) {
            tapClipboardFooter(slot);
        } else if (owner.soundBrowser != null) {
            tapBrowserFooter(slot, owner.soundBrowser);
        } else if (owner.page == TrkrActivity.EDIT) {
            if (slot == FOOT_MIDDLE && !owner.editingLocks()) owner.midiMap.learnFocused();
            else tapEditAction(slot);
        } else if (owner.page == TrkrActivity.MIXER) {
            if (slot == FOOT_LEFT) owner.recording.open();
            else if (slot == FOOT_MIDDLE) owner.song.toggleResample();
            else if (slot == FOOT_RIGHT) owner.midiMap.open();
        } else if ((slot == FOOT_LEFT || slot == FOOT_MIDDLE)
                && (owner.page == TrkrActivity.PROJECT && owner.song.arrangement()
                    || owner.page == TrkrActivity.TIMING && owner.song.active())) {
            if (slot == FOOT_LEFT) owner.recording.open();
            else owner.song.toggleResample();
        } else if (owner.page == TrkrActivity.HEAD) {
            if (slot == FOOT_AUDITION) owner.audio.playPad(owner.group);
            else if (slot == FOOT_LEFT) owner.audio.rewind();
        } else if (owner.page == TrkrActivity.TABLE) {
            if (slot == FOOT_MIDDLE) owner.toggleClipboard();
        } else if (owner.page == TrkrActivity.ENGINE && slot == FOOT_AUDITION) {
            owner.audio.auditionEngine(owner.group);
        } else if (owner.song.active() && slot == FOOT_RIGHT) {
            owner.song.exit();
        }
    }

    private static int headRateIndex(int rate) {
        for (int i = 0; i < HEAD_RATE_ORDER.length; ++i)
            if (HEAD_RATE_ORDER[i] == rate) return i;
        return 3;
    }

    private void tapHead(float x, float y) {
        Pattern p = owner.pattern;
        int plane = owner.plane, g = owner.group, column = columnAt(x, 3);
        if (rowAt(y, FIRST_ROW)) {
            if (column == 0) { owner.openCollisionEditor(g); return; }
            if (column == RATE_COLUMN) {
                showFieldChoices(columnX(RATE_COLUMN, RATE_COLUMNS), FIRST_ROW, ROW_HEIGHT,
                    HEAD_RATE_LABELS, headRateIndex(p.rate(plane, g)), selection -> {
                        if (owner.pattern != p || owner.song.active()) return;
                        p.setRate(plane, g, HEAD_RATE_ORDER[selection]);
                        owner.edited();
                    });
                return;
            }
            p.toggleBounce(plane);
        } else if (y >= HEAD_TIMING_Y && y < HEAD_TIMING_Y + HEAD_TIMING_STRIDE * HEAD_TIMING_MODES.length) {
            int yOnRow = (int) (y - HEAD_TIMING_Y);
            if (yOnRow % HEAD_TIMING_STRIDE >= HEAD_TIMING_HEIGHT) return;
            int mode = yOnRow / HEAD_TIMING_STRIDE;
            if (mode == 2) {
                if (x < HEAD_BYPASS_X) { owner.song.chooseHeadWarp(g); return; }
                p.warpBypass ^= 1 << g;
            } else {
                owner.song.endWarpAudition();
                p.setStraight(plane, g, mode == 0);
            }
        } else return;
        owner.edited();
    }

    private static boolean numericTableCell(Pattern pattern, int plane, int head) {
        return plane == 1 || plane == 2 || (plane == 0 && !pattern.slices(head) && pattern.group(head, 4) != 2);
    }

    private static boolean numberAt(float x, float y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    private InlineNumber inlineNumberAt(float x, float y) {
        if (owner.song.active() || owner.soundBrowser != null) return null;
        Pattern pattern = owner.pattern;
        int page = owner.page, head = owner.group, plane = owner.plane;
        if (page == TrkrActivity.TABLE) {
            int width = columnWidth(3), valueWidth = columnX(2, 3) - DECK_LEFT - 6;
            int euclid = columnX(TABLE_EUCLID, 3);
            int cell = owner.cell;
            if (numericTableCell(pattern, plane, head) && numberAt(x, y, DECK_LEFT, FIRST_ROW, valueWidth, ROW_HEIGHT))
                return new InlineNumber(DECK_LEFT, FIRST_ROW, valueWidth, 0, plane == 2 ? 100 : 127,
                    pattern.value(plane, cell), next -> {
                        if (owner.pattern != pattern || owner.page != page || owner.plane != plane || owner.cell != cell) return;
                        pattern.set(plane, cell, next);
                        owner.edited();
                    });
            if (numberAt(x, y, euclid, TABLE_PARAM_Y, width, ROW_HEIGHT)) {
                int limit = plane == 0 ? pattern.rhythmSize(head) : Pattern.CELLS;
                int start = plane == 0 ? Math.min(limit, pattern.rhythmPulses) : pattern.pulses;
                return new InlineNumber(euclid, TABLE_PARAM_Y, width, 0, limit, start, next -> {
                    if (owner.pattern != pattern || owner.page != page || owner.plane != plane || owner.group != head) return;
                    if (plane == 0) pattern.rhythmPulses = Math.min(next, pattern.rhythmSize(head));
                    else pattern.pulses = next;
                    owner.edited();
                });
            }
            boolean density = numberAt(x, y, DECK_LEFT, TABLE_PARAM_Y, width, ROW_HEIGHT);
            if (plane == 0 && (density || numberAt(x, y, DECK_LEFT, TABLE_BIAS_Y, width, ROW_HEIGHT))) {
                return new InlineNumber(DECK_LEFT, density ? TABLE_PARAM_Y : TABLE_BIAS_Y, width, 0, 100,
                    density ? pattern.density : pattern.bias, next -> {
                        if (owner.pattern != pattern || owner.page != page || owner.plane != plane) return;
                        if (density) pattern.density = next;
                        else pattern.bias = next;
                        owner.edited();
                    });
            }
        } else if (page == TrkrActivity.ENGINE) {
            int model = pattern.group(head, 0), width = columnWidth(Pattern.usesRegions(model) ? 3 : 2);
            if (!pattern.slices(head) && numberAt(x, y, DECK_LEFT, FOURTH_ROW, width, ROW_HEIGHT))
                return new InlineNumber(DECK_LEFT, FOURTH_ROW, width, -1, 127, pattern.voice(head, model, VoicePatch.NOTE), next -> {
                    if (owner.pattern != pattern || owner.group != head || owner.page != page || pattern.group(head, 0) != model) return;
                    pattern.setVoice(head, model, VoicePatch.NOTE, next);
                    owner.edited();
                });
            int left = columnX(2, 3);
            if (owner.usesHeadMap(head) && !owner.fileSlices(head) && numberAt(x, y, left, ENGINE_COUNT_Y, columnWidth(3), ROW_HEIGHT))
                return new InlineNumber(left, ENGINE_COUNT_Y, columnWidth(3), 2, 16, pattern.group(head, 5), next -> {
                    if (owner.pattern != pattern || owner.group != head || owner.page != page || !owner.usesHeadMap(head)
                            || owner.fileSlices(head)) return;
                    pattern.setGroup(head, 5, next);
                    owner.edited();
                });
        } else if (page == TrkrActivity.EDIT && owner.envelopeMode() == 2) {
            int[] fields = owner.envelopeFields();
            int i = fields.length + 1, left = editFieldX(i), top = editFieldY(i);
            if (canTuneTransients(fields) && numberAt(x, y, left, top, EDIT_FIELD_WIDTH, 54))
                return new InlineNumber(left, top, EDIT_FIELD_WIDTH, 0, 100, owner.transientSensitivity(head), next -> {
                    if (owner.pattern == pattern && owner.group == head && owner.page == page
                            && owner.envelopeMode() == 2 && canTuneTransients(owner.envelopeFields()))
                        owner.setTransientSensitivity(head, next);
                });
        } else if (page == TrkrActivity.TIMING && owner.timingWarps) {
            return warpNumberAt(x, y);
        }
        return null;
    }

    private InlineNumber warpNumberAt(float x, float y) {
        SongDesk desk = owner.song;
        SongWarps shape = desk.library.warpDraft;
        int pass = desk.warpPass, type = shape.value(pass, SongWarps.TYPE);
        int column = columnAt(x, 4), left = columnX(column, 4), width = columnWidth(4), top, field;
        if (x < DECK_LEFT || x >= DECK_RIGHT) return null;
        if (column > 0 && numberAt(x, y, left, WARP_FIELD_Y, width, ROW_HEIGHT)) {
            field = WARP_FIELDS[column];
            top = WARP_FIELD_Y;
        } else if (type != SongWarps.BYPASS && numberAt(x, y, left, WARP_DETAIL_Y, width, ROW_HEIGHT)) {
            if (column == 0) field = SongWarps.REPEAT;
            else if (column == 1) field = type == SongWarps.CURVE ? SongWarps.SHAPE : SongWarps.GRID;
            else if (column == 2 && type == SongWarps.EUCLID) field = SongWarps.PULSES;
            else return null;
            top = WARP_DETAIL_Y;
        } else return null;
        return new InlineNumber(left, top, width, shape.min(pass, field), shape.max(pass, field),
            shape.value(pass, field), next -> {
                if (owner.page == TrkrActivity.TIMING && owner.timingWarps && desk.warpPass == pass)
                    desk.updateWarpField(shape, pass, field, next);
            });
    }

    private void tapTable(float x, float y) {
        Pattern p = owner.pattern;
        int plane = owner.plane, column = columnAt(x, 3);
        boolean pitch = plane == 0;
        if (rowAt(y, FIRST_ROW)) {
            if (column != 2) return;
            p.toggleLock(plane, owner.cell);
            owner.edited();
        } else if (rowAt(y, TABLE_FILL_Y)) {
            if (!pitch) owner.fill(column == TABLE_EUCLID, column == TABLE_RANDOM);
            else if (column != TABLE_VALUES) owner.rhythmFill(column == TABLE_EUCLID);
            else if (p.slices(owner.group)) owner.chooseCellSlice(owner.cell, owner.group);
            else owner.choosePitchTable(true);
        } else if (pitch && column == TABLE_VALUES && rowAt(y, TABLE_PARAM_Y) && !p.slices(owner.group)) {
            owner.choosePitchTable(false);
        } else if (pitch && x < columnX(TABLE_VALUES, 3) - 6 && rowAt(y, TABLE_SCOPE_Y)) {
            p.pathScope = !p.pathScope;
            owner.edited();
        } else if (plane == 3 && rowAt(y, TABLE_CONTEXT_Y)) {
            if (column == 0) owner.chooseCellFx(owner.cell);
            else if (column == 1) owner.openBurst(owner.cell);
            else owner.editGlitch();
        }
    }

    private void tapEngine(float x, float y) {
        Pattern p = owner.pattern;
        int g = owner.group;
        boolean regions = Pattern.usesRegions(p.group(g, 0));
        int column = columnAt(x, regions ? 3 : 2);
        if (rowAt(y, FIRST_ROW)) {
            if (columnAt(x, 2) == 0) { owner.openSoundBrowser(); return; }
            p.setGroup(g, 2, p.group(g, 2) % 3 + 1);
        } else if (rowAt(y, SECOND_ROW)) {
            if (columnAt(x, 2) == 0) p.setGroup(g, 3, (p.group(g, 3) + 1) % 16);
            else p.cycleMode(g);
        } else if (rowAt(y, THIRD_ROW)) {
            if (column == 0) owner.loadSample();
            else if (column == 1) owner.chooseMidiPort();
            else owner.editSlices();
            return;
        } else if (rowAt(y, FOURTH_ROW)) {
            if (column == 2 && owner.usesHeadMap(g)) owner.toggleFileSlices();
            return;
        } else return;
        owner.edited();
    }

    private boolean touchSoundBrowser(MotionEvent event) {
        float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            browserTouch = null;
            SoundBrowser browser = owner.soundBrowser;
            if (browser == null || browser.choosingEngine() || x < 24 || x >= BROWSER_LIST_RIGHT
                    || y < BROWSER_PRESETS || y >= BROWSER_END)
                return false;
            browserTouch = browser;
            browserScroll = browser.scroll();
            browserDownY = y;
            browserDragging = false;
            return true;
        }
        if (browserTouch == null) return false;
        SoundBrowser browser = browserTouch;
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) browserTouch = null;
        if (browser != owner.soundBrowser || browser.choosingEngine()) return true;
        if (action == MotionEvent.ACTION_MOVE) {
            float distance = browserDownY - y;
            browserDragging |= Math.abs(distance) >= 9;
            if (browserDragging) {
                browser.scrollTo(browserScroll + Math.round(distance / BROWSER_ROW));
                invalidate();
            }
        } else if (action == MotionEvent.ACTION_UP && !browserDragging && x >= 24 && x < BROWSER_LIST_RIGHT) {
            int offset = (int) (y - BROWSER_PRESETS);
            int row = browser.scroll() + offset / BROWSER_ROW;
            if (y >= BROWSER_PRESETS && y < BROWSER_END && row < browser.rows()) {
                performClick();
                browser.selectPreset(row);
                owner.soundBrowserChanged(true);
            }
        }
        return true;
    }

    private void tapSoundBrowser(float x, float y, SoundBrowser browser) {
        if (y >= BROWSER_ENGINE && y < BROWSER_ENGINE + BROWSER_ENGINE_HEIGHT) {
            browser.toggleEnginePicker();
            invalidate();
        } else if (browser.choosingEngine()) {
            if (y >= ENGINE_PICKER_TOP && y < ENGINE_PICKER_TOP + SoundBrowser.ENGINE_ROWS * ENGINE_PICKER_STRIDE) {
                int column = columnAt(x, ENGINE_PICKER_COLUMNS);
                int row = (int) (y - ENGINE_PICKER_TOP) / ENGINE_PICKER_STRIDE;
                int position = column * SoundBrowser.ENGINE_ROWS + row;
                if (position < SoundBrowser.ENGINE_COUNT
                        && x < columnX(column, ENGINE_PICKER_COLUMNS) + columnWidth(ENGINE_PICKER_COLUMNS)
                        && (y - ENGINE_PICKER_TOP) % ENGINE_PICKER_STRIDE < ENGINE_PICKER_STRIDE - ENGINE_PICKER_GAP)
                    owner.soundBrowserChanged(browser.selectEngine(SoundBrowser.engineAt(position)));
            }
        } else if (y >= BROWSER_TYPE && y < BROWSER_TYPE + BROWSER_FILTER_HEIGHT) {
            int count = browser.types().length;
            if (count > 1) owner.soundBrowserChanged(browser.selectType(columnAt(x, count)));
        } else if (y >= BROWSER_PRESETS && y < BROWSER_END && x >= 544) {
            browser.scrollTo(browser.scroll() + (y < BROWSER_SCROLL_MID ? -1 : 1));
            invalidate();
        }
    }

    private void tapBrowserFooter(int slot, SoundBrowser browser) {
        if (browser.choosingEngine()) {
            if (slot == FOOT_MIDDLE) {
                browser.toggleEnginePicker();
                invalidate();
            }
        } else if (slot == FOOT_AUDITION) {
            owner.auditionBrowser(true);
        } else if (slot == FOOT_LEFT) {
            owner.toggleBrowserAutoplay();
        } else if (slot == FOOT_MIDDLE) {
            owner.closeSoundBrowser();
        } else if (slot == FOOT_RIGHT) {
            owner.useBrowserSound();
        }
    }

    private void tapEnvelope(float x, float y) {
        if (y >= TAB_BOTTOM && y < EDIT_MODE_TOP) {
            if (x >= DECK_HEAD_LEFT) {
                owner.group = (int) (x - DECK_HEAD_LEFT) / DECK_HEAD_WIDTH;
                owner.envelopeEditing = false;
                owner.invalidateControls();
            }
        } else if (y >= EDIT_MODE_TOP && y < EDIT_MODE_BOTTOM) {
            int mode = columnAt(x, owner.editingLocks() ? 4 : 3);
            if (mode == 2 && !Pattern.hasEngineControls(owner.pattern.group(owner.group, 0))) return;
            owner.selectEnvelopeMode(mode);
            owner.invalidateControls();
        } else if (y >= EDIT_PAGE_TOP && y < EDIT_PAGE_BOTTOM && owner.activeTonePages() != null) {
            if (x < DECK_LEFT + EDIT_PAGE_ARROW) owner.changeEnginePage(-1);
            else if (x >= DECK_RIGHT - EDIT_PAGE_ARROW) owner.changeEnginePage(1);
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
        } else if (slot == FOOT_RIGHT && owner.envelopeMode() != 3) {
            owner.saveSoundPreset();
        }
    }
}
