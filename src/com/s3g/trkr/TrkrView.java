package com.s3g.trkr;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import java.util.Arrays;

final class TrkrView extends View {
    static final int BACK = 0xff131614;
    private static final int PANEL = 0xff1d231e, LINE = 0xff3a453b, DIM = 0xffa4b1a5;
    private static final int TEXT = 0xffeaf0e5, HIT = 0xffd8f1a6;
    private static final int[] COLORS = {0xffef6d66, 0xffffd166, 0xff76a9fa, 0xff70cf8e};
    private static final String[] PAGES = {"HEAD", "TABLE", "ENGINE", "EDIT", "MIX", "SONG"};
    private static final int TAB_WIDTH = 88, TAB_STRIDE = 96;
    private static final int MIX_WIDTH = 132, MIX_STRIDE = 145;
    private static final int OUTPUT_Y = 124, OUTPUT_HEIGHT = 34, OUTPUT_WIDTH = 218;
    private static final int LEVEL_TOP = 232, LEVEL_BOTTOM = 311, PAN_TOP = 326, PAN_BOTTOM = 405;
    private static final int MIX_BUTTON_TOP = 416, MIX_BUTTON_HEIGHT = 36;
    private static final String[] MIX_VIEWS = {"LEVELS", "SENDS", "EFFECTS"};
    private static final int MIX_LEVEL = 0, MIX_PAN = 1, MIX_SEND = 2, MIX_EFFECT = 3;
    private static final int SEND_TOP = 219, SEND_STRIDE = 75, SEND_HEIGHT = 54;
    private static final int EFFECT_TOP = 228, EFFECT_STRIDE = 78, EFFECT_HEIGHT = 70;
    private static final String[] RATES = {"½×", "1×", "2×"};
    private static final String[] STEP_LABELS = {"1/8 STEP", "1/16 STEP", "1/32 STEP"};
    private static final String TABLE_CONTROLS = "D-PAD SELECT  ·  STICK EDIT  ·  L1 + D-PAD NUDGE";
    private static final int BROWSER_ENGINE = 117, BROWSER_ENGINE_HEIGHT = 48, BROWSER_TYPE = 188, BROWSER_FILTER_HEIGHT = 36;
    private static final int ENGINE_PICKER_TOP = 172, ENGINE_PICKER_STRIDE = 50, ENGINE_PICKER_GAP = 7;
    private static final int ENGINE_PICKER_COLUMNS = (SoundPresets.ENGINES.length + SoundBrowser.ENGINE_ROWS - 1) / SoundBrowser.ENGINE_ROWS;
    private static final int ENGINE_PICKER_WIDTH = (567 + ENGINE_PICKER_GAP) / ENGINE_PICKER_COLUMNS;
    private static final int BROWSER_PRESETS = 245, BROWSER_ROW = 40, BROWSER_LIST_RIGHT = 536;
    private static final int BROWSER_END = BROWSER_PRESETS + SoundBrowser.VISIBLE_ROWS * BROWSER_ROW;
    private static final int SONG_VIEW_Y = 66, SONG_VIEW_HEIGHT = 46;
    private static final int PATTERN_ACTION_Y = 145, PATTERN_TOOLS_Y = 205;
    private static final int PATTERN_WARP_Y = 263, PATTERN_WARP_HEIGHT = 37, SONG_FILE_Y = 343, FILES_Y = 441;
    private static final int MANAGE_ACTION_HEIGHT = 48;
    private static final int SONG_ROW_ACTION_Y = 133, SONG_ROW_ACTION_HEIGHT = 44;
    private static final int SONG_ROWS_Y = 194, SONG_ROW_STRIDE = 43;
    private static final int HEAD_TIMING_Y = 372, HEAD_TIMING_STRIDE = 33, HEAD_TIMING_HEIGHT = 29;
    private static final int HEAD_BYPASS_X = 484;
    private static final String[] HEAD_TIMING_MODES = {"STRAIGHT", "DRAWN", "WARP"};
    private static final int WARP_PLOT_Y = 207, WARP_PLOT_HEIGHT = 91, WARP_PASS_Y = 310;
    private static final int WARP_FIELD_Y = 364, WARP_DETAIL_Y = 416, WARP_BUTTON_HEIGHT = 38;
    private static final int[] WARP_FIELDS = {SongWarps.TYPE, SongWarps.FROM, SongWarps.TO, SongWarps.MIX};
    private static final String[] SONG_VIEWS = {"MANAGE", "ARRANGE", "WARPS"};
    private final TrkrActivity owner;
    private final boolean upper;
    private final int touchSlopSquared;
    private final Runnable cellHold = this::editHeldCell;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cellInk = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titleInk = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path envelopeTrace = new Path();
    private final Path warpTrace = new Path();
    private final DashPathEffect envelopeDashes = new DashPathEffect(new float[]{5, 4}, 0);
    private static final int[] FILTER_TRACE_FIELDS = {
        VoicePatch.F_ATTACK, VoicePatch.F_DECAY, VoicePatch.F_SUSTAIN, VoicePatch.F_RELEASE,
        VoicePatch.GATE, VoicePatch.CUTOFF, VoicePatch.RESONANCE, VoicePatch.AMOUNT
    };
    private final int[] baseEnvelope = new int[FILTER_TRACE_FIELDS.length], cellEnvelope = new int[FILTER_TRACE_FIELDS.length];
    private final int[] path = new int[Pattern.POINTS];
    private final long[] time = new long[Pattern.POINTS];
    private final int[] pathGroups = new int[Pattern.CELLS];
    private final int[] headPositions = new int[Pattern.GROUPS], timingVisits = new int[Pattern.POINTS];
    private final String[] labels = new String[Pattern.CELLS];
    private final boolean[] lockLabels = new boolean[Pattern.CELLS];
    private int capturePlane, captureGroup, count, capturePointer = -1;
    private int mixPointer = -1, mixGroup, mixControl, mixTarget;
    private int mixView, effectBus;
    private boolean mixDirty;
    private int envelopePointer = -1, dragField, dragGroup, dragModel, dragInitial, dragCell;
    private boolean envelopeDirty, dragLock;
    private SoundBrowser browserTouch;
    private int browserScroll;
    private float browserDownY;
    private boolean browserDragging;
    private float paramX, paramY;
    private Pattern dragPattern;
    private int lastPlane = -1, lastGroup = -1, lastEdit = -1, lastLockField = Pattern.NO_LOCK;
    private boolean lastLocksView;
    private Pattern lastPattern;
    private boolean editOnTap;
    private boolean holdingCell, holdConsumed;
    private Pattern capturePattern;
    private float downX, downY;
    private float scale, x0, y0, previousX, previousY;
    private long previousTime;
    private long lastPreview;
    private int lastBpm, lastBeat = -1, lastBuffer, lastRate, lastXruns, lastP99;
    private String status = "", meter = "";

    TrkrView(Context context, TrkrActivity owner, boolean upper) {
        super(context);
        this.owner = owner;
        this.upper = upper;
        int touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        touchSlopSquared = touchSlop * touchSlop;
        paint.setTypeface(Typeface.create("monospace", Typeface.NORMAL));
        if (upper) {
            cellInk.setTypeface(Typeface.createFromAsset(context.getAssets(), "fonts/IBMPlexMono-Medium.ttf"));
            cellInk.setTextAlign(Paint.Align.CENTER);
            titleInk.setTypeface(Typeface.createFromAsset(context.getAssets(), "fonts/IBMPlexMono-Regular.ttf"));
            titleInk.setColor(TEXT);
            titleInk.setTextSize(32);
        }
        setBackgroundColor(BACK);
        setContentDescription(upper ? "TRKR value table. Drag to record a path."
            : "TRKR head, table, engine, sound editor and mixer controls");
    }

    @Override protected void onDraw(Canvas canvas) {
        int width = upper ? 960 : 620;
        scale = Math.min(getWidth() / (float) width, getHeight() / 540f);
        x0 = (getWidth() - width * scale) / 2;
        y0 = (getHeight() - 540 * scale) / 2;
        canvas.save();
        canvas.translate(x0, y0);
        canvas.scale(scale, scale);
        if (upper) drawUpper(canvas);
        else drawLower(canvas);
        canvas.restore();
    }

    private void fill(Canvas c, float x, float y, float w, float h, int color) {
        paint.setColor(color);
        c.drawRect(x, y, x + w, y + h, paint);
    }

    private void box(Canvas c, float x, float y, float w, float h, int color, float stroke) {
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        c.drawRect(x, y, x + w, y + h, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void text(Canvas c, String text, float x, float y, float size, int color) {
        paint.setColor(color);
        paint.setTextSize(size);
        c.drawText(text, x, y, paint);
    }

    private void centered(Canvas c, String text, float x, float y, float width, float size, int color) {
        paint.setTextSize(size);
        text(c, text, x + (width - paint.measureText(text)) / 2, y, size, color);
    }

    private void button(Canvas c, String title, int x, int y, int w, int h, boolean active) {
        fill(c, x, y, w, h, active ? HIT : PANEL);
        if (!active) box(c, x, y, w, h, LINE, 1);
        centered(c, title, x, y + h * .5f + 6, w, w < 124 ? 15 : 17, active ? BACK : TEXT);
    }

    private void drawUpper(Canvas c) {
        int p = owner.plane;
        Pattern pattern = owner.song.shownPattern();
        TrkrAudio audio = owner.audio;
        c.drawText("s3g TRKR", 24, 41, titleInk);
        int beat = (int) ((owner.readout[0] & 0xffffffffL) + Pattern.PPQN - 1) / Pattern.PPQN;
        int tempo = owner.song.shownTempo();
        if (beat != lastBeat || lastBpm != tempo) {
            lastBeat = beat;
            lastBpm = tempo;
            status = lastBpm + " BPM   BEAT " + Math.max(1, beat);
        }
        text(c, status, 538, 38, 18, DIM);
        boolean locks = owner.editingLocks();
        button(c, "LOCKS", 237, 13, 116, 32, locks);
        if (locks)
            button(c, owner.lockValueView ? VoicePatch.LOCK_LABELS[owner.focusedEnvelopeField()] : "ALL",
                369, 13, 132, 32, owner.lockValueView);
        int size = pattern.gridSize();
        button(c, size + " × " + size, 804, 13, 132, 32, false);
        for (int i = 0; i < Pattern.PLANES; i++) {
            String label = pattern.role(i, owner.group);
            button(c, label, 24 + 230 * i, 54, 222, 42, p == i);
        }
        drawGrid(c, 56, 122, 880, 351);
        for (int g = 0; g < Pattern.GROUPS; ++g) {
            float x = 56 + g * 220;
            text(c, Pattern.PADS[g], x, 500, 17, COLORS[g]);
            int hit = 1 + Pattern.DISPLAY_STRIDE * Pattern.PLANES + g;
            if (owner.readout[hit] != 0) fill(c, x + 18, 485, 5, 17, COLORS[g]);
            text(c, Pattern.MODELS[pattern.group(g, 0)], x + 31, 500, 16, TEXT);
        }
        if (lastBuffer != audio.bufferFrames || lastRate != audio.sampleRate()
            || lastXruns != audio.underruns || lastP99 != audio.p99Micros) {
            lastBuffer = audio.bufferFrames;
            lastRate = audio.sampleRate();
            lastXruns = audio.underruns;
            lastP99 = audio.p99Micros;
            meter = lastRate + " Hz   " + lastBuffer + "f   XRUN " + lastXruns + "   P99 ≤" + lastP99 + "µs";
        }
        text(c, audio.error.isEmpty() ? meter : audio.error, 56, 525, 13,
            audio.error.isEmpty() && lastXruns == 0 ? DIM : COLORS[1]);
        if (owner.song.active()) {
            int row = owner.song.activeRow();
            text(c, "SONG  " + (row >= 0 ? "ROW " + (row + 1) : ""), 624, 525, 14, HIT);
        } else if (locks) text(c, "LOCK " + Pattern.PADS[owner.group] + " " + coordinate(owner.cell)
            + (pattern.locksBypassed() ? "  ·  BYPASSED" : "  ·  EDIT PARAM"), 624, 525, 14, HIT);
        else if (count > 0 && capturePointer != -1 && !holdingCell)
            text(c, "REC  " + count + " CELLS", 624, 525, 14, HIT);
        else if (p == 3) text(c, owner.page == TrkrActivity.TABLE ? "TAP SELECT  ·  HOLD FX"
            : "DRAG PATH  ·  HOLD BURST", 624, 525, 14, DIM);
        else if (owner.page == TrkrActivity.TABLE) text(c, p == 0 ? "TAP HIT / REST  ·  HOLD VALUE"
            : "TAP SELECT  ·  HOLD VALUE", 624, 525, 14, DIM);
        else text(c, "TAP PIN  ·  DRAG RECORD", 624, 525, 14, DIM);
    }

    private int position(int p, int g) {
        return owner.readout[0] == 0 ? owner.song.shownPattern().firstPlayableCell(p, g)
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
        cellInk.setTextSize(size == 8 ? 21 : size == 12 ? 17 : 14);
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
            if (!visible && !capturing) pathGroups[pattern.firstPlayableCell(p, g)] |= 1 << g;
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
            centered(c, String.valueOf((char) ('A' + i)), x + i * cw, 114, cw, 13, DIM);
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

    private void drawLower(Canvas c) {
        for (int i = 0; i < PAGES.length; ++i) {
            button(c, PAGES[i], 24 + i * TAB_STRIDE, 16, TAB_WIDTH, 44, owner.page == i);
        }
        if (owner.soundBrowser != null) { drawSoundBrowser(c, owner.soundBrowser); return; }
        if (owner.page == TrkrActivity.SONG) { drawSong(c); return; }
        if (owner.page == TrkrActivity.MIXER) mixTabs(c, MIX_VIEWS, mixView, 66, 48);
        else for (int i = 0; i < Pattern.GROUPS; ++i) {
            int x = 24 + i * 145;
            boolean selected = owner.group == i;
            fill(c, x, 66, 137, 48, selected ? COLORS[i] : PANEL);
            if (!selected) box(c, x, 66, 137, 48, LINE, 1);
            centered(c, Pattern.PADS[i], x, 96, 137, 18, selected ? BACK : COLORS[i]);
        }
        Pattern p = owner.pattern;
        int plane = owner.plane, g = owner.group;
        switch (owner.page) {
            case TrkrActivity.HEAD:
                text(c, Pattern.PADS[g] + "  /  " + p.role(plane, g), 24, 153, 24, COLORS[g]);
                int size = p.activeVisits(plane, g, null);
                text(c, size == 1 ? "PINNED" : size + " CELLS", 425, 152, 17, DIM);
                int rate = p.rate(plane, g);
                if (size > 1) centered(c, STEP_LABELS[rate], 24, 203, 175, 17, DIM);
                button(c, "RATE " + RATES[rate], 220, 172, 175, 50, false);
                button(c, p.bounce(plane) ? "BOUNCE" : "CROSS", 416, 172, 175, 50, p.bounce(plane));
                button(c, "PLAY HIT", 24, 234, 273, 50, false);
                button(c, "REWIND", 316, 234, 275, 50, false);
                button(c, "−", 24, 296, 83, 50, false);
                centered(c, p.tempo() + " BPM", 113, 327, 182, 20, TEXT);
                button(c, "+", 302, 296, 83, 50, false);
                button(c, "BURST", 416, 296, 175, 50, false);
                drawTiming(c, p, plane, g);
                break;
            case TrkrActivity.TABLE:
                if (plane == 0) { drawRhythm(c); break; }
                text(c, Pattern.ROLES[plane] + "  " + coordinate(owner.cell), 24, 149, 22, COLORS[g]);
                text(c, p.label(plane, owner.cell, g), 24, 208, 23, TEXT);
                if (plane == 3) button(c, "BURST", 196, 172, 175, 54, true);
                button(c, "LOCK CELL", 391, 172, 200, 54, p.locked(plane, owner.cell));
                button(c, "FILL VALUES", 24, 244, 175, 52, false);
                button(c, "SHUFFLE", 220, 244, 175, 52, false);
                button(c, "EUCLID", 416, 244, 175, 52, false);
                button(c, "PULSES " + p.pulses, 24, 313, 175, 51, false);
                if (plane == 3) button(c, "CELL FX", 220, 313, 175, 51, false);
                button(c, "SPREADSHEET", 24, 376, 175, 50, false);
                text(c, TABLE_CONTROLS, 24, 448, 13, DIM);
                break;
            case TrkrActivity.ENGINE:
                int model = p.group(g, 0);
                int soundEngine = SoundPresets.engine(p, g);
                SoundLibrary.Selection sound = owner.sounds.active(p, g, soundEngine, owner.fileSlices(g));
                button(c, "BROWSE", 24, 135, 273, 54, false);
                button(c, "OUT " + Pattern.OUTPUTS[p.group(g, 2) - 1], 316, 135, 275, 54, false);
                button(c, "MIDI CH " + (p.group(g, 3) + 1), 24, 204, 273, 52, false);
                button(c, "MODE " + Pattern.MODES[p.group(g, 4)], 316, 204, 275, 52, false);
                button(c, "LOAD WAV", 24, 275, 175, 52, false);
                button(c, "MIDI PORT", 220, 275, 175, 52, false);
                button(c, Pattern.usesRegions(model) ? "SLICE EDIT" : "EDIT SOUND", 416, 275, 175, 52, false);
                String drums = p.voice(g, model, VoicePatch.NOTE) < 0 ? "GM NOTE " : "MIDI NOTE ";
                if (p.slices(g)) text(c, "S01 → MIDI 48", 30, 370, 15, DIM);
                else button(c, drums + p.drumNote(g), 24, 340, 175, 48, false);
                button(c, "AUDITION", 220, 340, 175, 48, false);
                if (Pattern.usesRegions(model)) button(c, owner.fileSlices(g) ? "MAP FILE" : "MAP EQUAL", 416, 340, 175, 48, false);
                if (Pattern.usesRegions(model) && !owner.fileSlices(g))
                    button(c, "COUNT " + p.group(g, 5), 416, 401, 175, 46, false);
                String category = SoundPresets.ENGINES[soundEngine] + "  ·  " + SoundPresets.types(soundEngine)[sound.type];
                text(c, category, 24, 411, 14, DIM);
                text(c, crop(sound.name, 36), 24, 437, 17, COLORS[g]);
                String media = !Pattern.usesSample(model) ? "" : (owner.sampleName[g].isEmpty() ? "NO WAV" : owner.sampleName[g]) + "  ·  ";
                text(c, crop(media + owner.audio.midi.name, 52), 24, 459, 13, DIM);
                break;
            case TrkrActivity.EDIT:
                drawEnvelope(c, p, g);
                break;
            case TrkrActivity.MIXER:
                drawMixer(c, p);
                break;
        }
        button(c, owner.audio.playing ? "PAUSE" : "PLAY", 24, 475, 567, 48, true);
    }

    private void drawSoundBrowser(Canvas c, SoundBrowser browser) {
        text(c, "BROWSE  ·  " + Pattern.PADS[browser.head], 24, 96, 24, COLORS[browser.head]);
        boolean choosing = browser.choosingEngine();
        fill(c, 24, BROWSER_ENGINE, 567, BROWSER_ENGINE_HEIGHT, PANEL);
        box(c, 24, BROWSER_ENGINE, 567, BROWSER_ENGINE_HEIGHT, choosing ? HIT : LINE, 1);
        text(c, "ENGINE", 40, BROWSER_ENGINE + 30, 14, DIM);
        text(c, SoundPresets.ENGINES[browser.engine], 129, BROWSER_ENGINE + 31, 21, TEXT);
        text(c, choosing ? "▴" : "▾", 557, BROWSER_ENGINE + 32, 23, HIT);
        if (choosing) {
            drawEnginePicker(c, browser);
            return;
        }
        text(c, browser.engine == SoundPresets.SAMPLE ? "PLAYBACK" : SoundPresets.usesRegions(browser.engine)
            ? "REGIONS" : "DRUM TYPE", 24, 181, 13, DIM);
        soundFilters(c, browser.types(), browser.type(), BROWSER_TYPE);
        int first = browser.scroll(), end = Math.min(first + SoundBrowser.VISIBLE_ROWS, browser.rows());
        text(c, "PRESETS  " + (first + 1) + "–" + end + "/" + browser.rows(), 24, 240, 13, DIM);
        String media = owner.browserMediaHint(browser);
        if (!media.isEmpty()) text(c, crop(media, 32), 326, 240, 12, DIM);
        for (int i = first; i < end; ++i) {
            boolean selected = i == browser.cursor;
            int y = BROWSER_PRESETS + BROWSER_ROW * (i - first);
            fill(c, 24, y, BROWSER_LIST_RIGHT - 24, BROWSER_ROW - 4, selected ? HIT : PANEL);
            SoundPresets.Preset preset = browser.preset(i);
            String name = preset == null ? "Keep settings" : preset.name;
            String detail = preset == null ? "Stored voice parameters" : preset.detail;
            text(c, name, 36, y + 24, 15, selected ? BACK : TEXT);
            text(c, crop(detail, 28), 321, y + 24, 12, selected ? BACK : DIM);
        }
        scrollButton(c, "↑", 245, first > 0);
        scrollButton(c, "↓", 325, first < browser.lastScroll());
        button(c, "X  AUDITION", 24, 415, 273, 30, false);
        button(c, browser.autoplay ? "Y  AUTO ON" : "Y  AUTO OFF", 316, 415, 275, 30, browser.autoplay);
        text(c, "SELECT PICK ENGINE  ·  L1/R1 CYCLE  ·  ←→ FILTER  ·  ↑↓ PRESET", 24, 465, 12, DIM);
        button(c, "CANCEL", 24, 475, 175, 48, false);
        button(c, "USE SOUND", 220, 475, 371, 48, true);
    }

    private void drawEnginePicker(Canvas c, SoundBrowser browser) {
        int width = ENGINE_PICKER_WIDTH - ENGINE_PICKER_GAP, height = ENGINE_PICKER_STRIDE - ENGINE_PICKER_GAP;
        for (int i = 0; i < SoundPresets.ENGINES.length; ++i) {
            int x = 24 + i / SoundBrowser.ENGINE_ROWS * ENGINE_PICKER_WIDTH;
            int y = ENGINE_PICKER_TOP + i % SoundBrowser.ENGINE_ROWS * ENGINE_PICKER_STRIDE;
            boolean focused = i == browser.engineFocus();
            fill(c, x, y, width, height, focused ? HIT : PANEL);
            if (!focused) box(c, x, y, width, height, i == browser.engine ? HIT : LINE, 1);
            text(c, SoundPresets.ENGINES[i], x + 16, y + 28, 18, focused ? BACK : TEXT);
        }
        button(c, "CANCEL", 24, 475, 175, 48, false);
        text(c, "D-PAD SELECT  ·  A CHOOSE  ·  B BACK", 220, 505, 13, DIM);
    }

    private void scrollButton(Canvas c, String label, int y, boolean enabled) {
        if (enabled) button(c, label, 545, y, 46, 76, false);
        else centered(c, label, 545, y + 40, 46, 17, DIM);
    }

    private void soundFilters(Canvas c, String[] labels, int selected, int y) {
        int stride = 567 / labels.length;
        for (int i = 0; i < labels.length; ++i)
            button(c, labels[i], 24 + i * stride, y, stride - 5, BROWSER_FILTER_HEIGHT, i == selected);
    }

    private static int soundFilterAt(float x, int count) {
        int stride = 567 / count, index = (int) (x - 24) / stride;
        return index < count && x - 24 - index * stride < stride - 5 ? index : -1;
    }

    private void drawSong(Canvas c) {
        SongDesk desk = owner.song;
        for (int i = 0; i < SONG_VIEWS.length; ++i) {
            int x = 24 + i * 196;
            if (desk.active() && i == SongDesk.MANAGE) centered(c, SONG_VIEWS[i], x, 95, 175, 17, DIM);
            else button(c, SONG_VIEWS[i], x, SONG_VIEW_Y, 175, SONG_VIEW_HEIGHT, desk.view() == i);
        }
        if (desk.arrangement()) drawArrangement(c, desk);
        else if (desk.view() == SongDesk.WARPS) drawWarps(c, desk);
        else drawSongManagement(c, desk);
    }

    private void drawSongManagement(Canvas c, SongDesk desk) {
        text(c, "PATTERN", 24, 135, 13, DIM);
        boolean loading = !owner.loadStatus.isEmpty();
        text(c, crop(loading ? owner.loadStatus : desk.selectedLabel(), 43), 124, 135, 14, loading ? HIT : TEXT);
        button(c, "LOAD PATTERN", 24, PATTERN_ACTION_Y, 273, MANAGE_ACTION_HEIGHT, false);
        button(c, "SAVE PATTERN", 316, PATTERN_ACTION_Y, 275, MANAGE_ACTION_HEIGHT, false);
        button(c, "UPDATE PATTERN", 24, PATTERN_TOOLS_Y, 273, MANAGE_ACTION_HEIGHT, false);
        button(c, "PATTERN TOOLS", 316, PATTERN_TOOLS_Y, 275, MANAGE_ACTION_HEIGHT, false);
        button(c, crop("PATTERN WARP  ·  " + desk.warpLabel(owner.pattern.warpRefs[0]), 25),
            24, PATTERN_WARP_Y, 273, PATTERN_WARP_HEIGHT, false);
        button(c, crop(desk.selectedKitLabel(), 24), 316, PATTERN_WARP_Y, 275, PATTERN_WARP_HEIGHT, false);

        fill(c, 24, 315, 567, 1, LINE);
        text(c, "SONG", 24, 333, 13, DIM);
        button(c, "LOAD SONG", 24, SONG_FILE_Y, 273, MANAGE_ACTION_HEIGHT, false);
        button(c, "SAVE SONG", 316, SONG_FILE_Y, 275, MANAGE_ACTION_HEIGHT, false);

        fill(c, 24, 413, 567, 1, LINE);
        text(c, "FILES", 24, 431, 13, DIM);
        button(c, "WEB SHARING", 24, FILES_Y, 175, MANAGE_ACTION_HEIGHT, false);
        button(c, "PATTERN PACKS", 220, FILES_Y, 175, MANAGE_ACTION_HEIGHT, false);
        button(c, "SPREADSHEETS", 416, FILES_Y, 175, MANAGE_ACTION_HEIGHT, false);
        button(c, owner.audio.playing ? "PAUSE PATTERN" : "PLAY PATTERN", 24, 496, 567, 32, false);
    }

    private void drawArrangement(Canvas c, SongDesk desk) {
        ProjectLibrary library = desk.library;
        if (!desk.active()) {
            button(c, "+ ROW", 24, SONG_ROW_ACTION_Y, 130, SONG_ROW_ACTION_HEIGHT, false);
            button(c, "MOVE ↑", 170, SONG_ROW_ACTION_Y, 130, SONG_ROW_ACTION_HEIGHT, false);
            button(c, "MOVE ↓", 316, SONG_ROW_ACTION_Y, 130, SONG_ROW_ACTION_HEIGHT, false);
            button(c, "LOOP", 462, SONG_ROW_ACTION_Y, 129, SONG_ROW_ACTION_HEIGHT, library.loop);
        } else {
            int row = desk.activeRow(), queued = desk.queuedRow();
            String label = row < 0 ? "STARTING SONG" : library.label(library.index(library.song.get(row).pattern));
            text(c, crop(label, 43), 24, 145, 23, HIT);
            if (queued >= 0) text(c, "QUEUED ROW " + (queued + 1) + "  ·  NEXT BAR", 24, 173, 15, COLORS[1]);
            else text(c, desk.ended() ? "SONG COMPLETE" : "TAP A ROW TO QUEUE THE NEXT BAR", 24, 173, 15, DIM);
        }
        if (library.song.isEmpty()) text(c, "Use + ROW to arrange saved patterns.", 24, 249, 16, DIM);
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
            int ink = playing ? BACK : TEXT;
            fill(c, 24, y, 567, 38, playing ? HIT : PANEL);
            if (queued || index == desk.cursor) box(c, 24, y, 567, 38, queued ? COLORS[1] : DIM, 1);
            text(c, Integer.toString(index + 1), 37, y + 25, 16, ink);
            text(c, crop(library.label(library.index(row.pattern)), 17), 74, y + 25, 14, ink);
            text(c, row.bars + "B  ×" + row.repeats, 233, y + (row.loops() ? 16 : 25), 13, ink);
            if (row.loops()) text(c, row.loopIn + "–" + row.loopOut, 233, y + 31, 12, playing ? BACK : HIT);
            text(c, Integer.toString(row.tempo(owner.pattern.tempo())), 328, y + 25, 15, row.bpm == 0 && !playing ? DIM : ink);
            text(c, crop(desk.warpLabel(row.warp), 18), 412, y + 25, 14, ink);
        }
        if (library.song.size() > SongDesk.VISIBLE_ROWS) {
            button(c, "PREV", 24, 423, 130, 38, false);
            button(c, "NEXT", 462, 423, 129, 38, false);
        }
        drawSongTransport(c, desk);
    }

    private void drawSongTransport(Canvas c, SongDesk desk) {
        if (desk.active()) {
            button(c, owner.audio.playing ? "PAUSE SONG" : "PLAY SONG", 24, 475, 367, 48, true);
            button(c, "EXIT SONG", 410, 475, 181, 48, false);
        } else button(c, "PLAY SONG", 24, 475, 567, 48, true);
    }

    private void drawWarps(Canvas c, SongDesk desk) {
        SongWarps shape = desk.shownWarp();
        int pass = desk.warpPass;
        int ticks = shape == null ? Pattern.PPQN * 4 : shape.cycleTicks(desk.warpReferencePattern());
        if (!desk.active()) {
            button(c, "LIBRARY", 24, SONG_ROW_ACTION_Y, 130, SONG_ROW_ACTION_HEIGHT, false);
            button(c, "SAVE WARP", 170, SONG_ROW_ACTION_Y, 130, SONG_ROW_ACTION_HEIGHT, false);
            button(c, shape.followsHead() ? shape.shortCycle() : "CYCLE " + shape.shortCycle(),
                316, SONG_ROW_ACTION_Y, 130, SONG_ROW_ACTION_HEIGHT, false);
            button(c, "GLOBAL WARP", 462, SONG_ROW_ACTION_Y, 129, SONG_ROW_ACTION_HEIGHT, false);
            text(c, crop(desk.shownWarpLabel(), 31), 24, 196, 13, TEXT);
            text(c, crop("GLOBAL  ·  " + desk.warpLabel(desk.library.defaultWarp), 32), 316, 196, 13, DIM);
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
                button(c, (i + 1) + "  " + type.toUpperCase(java.util.Locale.ROOT),
                    24 + i * 146, WARP_PASS_Y, 129, WARP_BUTTON_HEIGHT, i == pass);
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
        drawSongTransport(c, desk);
    }

    private void drawWarpField(Canvas c, SongWarps shape, int pass, int field, int column, int y, boolean playing) {
        String value = SongWarps.format(field, shape.value(pass, field)).toUpperCase(java.util.Locale.ROOT);
        String label = (field == SongWarps.TYPE ? "" : SongWarps.FIELDS[field].toUpperCase(java.util.Locale.ROOT) + " ") + value;
        int x = 24 + column * 146;
        if (playing) centered(c, label, x, y + 25, 129, 14, DIM);
        else button(c, label, x, y, 129, WARP_BUTTON_HEIGHT, false);
    }

    private void drawWarpGraph(Canvas c, SongWarps shape, int pass, int period, boolean playing) {
        int left = 24, width = 567, bottom = WARP_PLOT_Y + WARP_PLOT_HEIGHT;
        fill(c, left, WARP_PLOT_Y, width, WARP_PLOT_HEIGHT, PANEL);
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

    private void tapSong(float x, float y) {
        SongDesk desk = owner.song;
        if (y >= SONG_VIEW_Y && y < SONG_VIEW_Y + SONG_VIEW_HEIGHT) {
            if (x < 199) desk.selectView(SongDesk.MANAGE);
            else if (x >= 220 && x < 395) desk.selectView(SongDesk.ARRANGE);
            else if (x >= 416) desk.selectView(SongDesk.WARPS);
            return;
        }
        if (desk.view() == SongDesk.MANAGE) {
            if (y >= 496 && y < 528) owner.togglePlay();
            else tapSongManagement(desk, x, y);
            return;
        }
        boolean active = desk.active();
        if (y >= 475 && y < 523) {
            if (active && x >= 410) desk.exit();
            else if (!active || x < 391) desk.togglePlay();
        } else if (desk.view() == SongDesk.WARPS) tapWarps(desk, x, y);
        else if (!active && y >= SONG_ROW_ACTION_Y && y < SONG_ROW_ACTION_Y + SONG_ROW_ACTION_HEIGHT) {
            int column = (int) (x - 24) / 146;
            if (x - 24 - column * 146 >= 130) return;
            if (column == 0) desk.addRow();
            else if (column == 1) desk.moveRow(-1);
            else if (column == 2) desk.moveRow(1);
            else desk.toggleLoop();
        } else if (y >= SONG_ROWS_Y && y < SONG_ROWS_Y + SONG_ROW_STRIDE * SongDesk.VISIBLE_ROWS) {
            int offset = (int) (y - SONG_ROWS_Y);
            if (offset % SONG_ROW_STRIDE < 38) {
                int row = desk.scroll + offset / SONG_ROW_STRIDE;
                if (!active && x >= 404) desk.chooseRowWarp(row);
                else if (!active && x >= 313) desk.chooseBpm(row);
                else if (!active && x >= 223) desk.chooseRowLoop(row);
                else desk.chooseRow(row);
            }
        } else if (y >= 423 && y < 461 && desk.library.song.size() > SongDesk.VISIBLE_ROWS) {
            if (x < 154) desk.moveCursor(desk.scroll - 1);
            else if (x >= 462) desk.moveCursor(desk.scroll + SongDesk.VISIBLE_ROWS);
        }
    }

    private void tapWarps(SongDesk desk, float x, float y) {
        int column = (int) (x - 24) / 146;
        if (x - 24 - column * 146 >= 130) return;
        if (y >= WARP_PASS_Y && y < WARP_PASS_Y + WARP_BUTTON_HEIGHT) {
            desk.warpPass = column;
            owner.invalidateControls();
        } else if (!desk.active()) {
            if (y >= SONG_ROW_ACTION_Y && y < SONG_ROW_ACTION_Y + SONG_ROW_ACTION_HEIGHT) {
                if (column == 0) desk.openWarpLibrary();
                else if (column == 1) desk.saveWarp();
                else if (column == 2) desk.chooseWarpCycle();
                else desk.chooseGlobalWarp();
            } else if (y >= WARP_FIELD_Y && y < WARP_FIELD_Y + WARP_BUTTON_HEIGHT) {
                desk.chooseWarpField(WARP_FIELDS[column]);
            } else if (y >= WARP_DETAIL_Y && y < WARP_DETAIL_Y + WARP_BUTTON_HEIGHT) {
                int type = desk.library.warpDraft.value(desk.warpPass, SongWarps.TYPE);
                if (type == SongWarps.BYPASS) return;
                if (column == 0) desk.chooseWarpField(SongWarps.REPEAT);
                else if (column == 1) desk.chooseWarpField(type == SongWarps.CURVE ? SongWarps.SHAPE : SongWarps.GRID);
                else if (column == 2 && type == SongWarps.EUCLID) desk.chooseWarpField(SongWarps.PULSES);
            }
        }
    }

    private void tapSongManagement(SongDesk desk, float x, float y) {
        if (x >= 24 && x < 591 && y >= PATTERN_WARP_Y && y < PATTERN_WARP_Y + PATTERN_WARP_HEIGHT) {
            if (x < 297) desk.choosePatternWarp();
            else if (x >= 316) desk.chooseKits();
            return;
        }
        if (y >= FILES_Y && y < FILES_Y + MANAGE_ACTION_HEIGHT) {
            if (x < 199) desk.webShareMenu();
            else if (x >= 220 && x < 395) desk.patternPacks();
            else if (x >= 416) desk.workbookMenu();
            return;
        }
        if (x >= 297 && x < 316) return;
        boolean left = x < 297;
        if (y >= PATTERN_ACTION_Y && y < PATTERN_ACTION_Y + MANAGE_ACTION_HEIGHT) {
            if (left) desk.loadPattern();
            else desk.savePattern();
        } else if (y >= PATTERN_TOOLS_Y && y < PATTERN_TOOLS_Y + MANAGE_ACTION_HEIGHT) {
            if (left) desk.update();
            else desk.patternTools();
        } else if (y >= SONG_FILE_Y && y < SONG_FILE_Y + MANAGE_ACTION_HEIGHT) {
            if (left) desk.loadSong();
            else desk.saveSong();
        }
    }

    private void drawTiming(Canvas c, Pattern p, int plane, int g) {
        int total = p.loopTicks(plane, g), count = p.activeVisits(plane, g, timingVisits), recorded = 0;
        for (int i = 0; i < count; ++i) recorded += p.dwell(plane, g, timingVisits[i]);
        boolean straight = p.straight(plane, g);
        int[] shared = owner.song.workingWarpOffsets(0);
        int[] local = owner.song.workingWarpOffsets(g + 1);
        boolean bypass = (p.warpBypass & (1 << g)) != 0;
        boolean warped = !bypass && (shared.length > 0 || local.length > 0);
        int playingVisit = (int) (owner.readout[Pattern.DISPLAY_HEADS + plane] >>> (8 * g)) & 255;
        text(c, "PATH TIMING", 24, 365, 13, DIM);
        if (warped) {
            if (local.length > 0)
                text(c, crop(Pattern.PADS[g] + "  " + owner.song.workingWarpLabel(g + 1), 25), 160, 365, 13, COLORS[g]);
            if (shared.length > 0)
                text(c, crop("PAT  " + owner.song.workingWarpLabel(0), 27), 375, 365, 13, DIM);
        }
        for (int mode = 0; mode < HEAD_TIMING_MODES.length; ++mode) {
            int y = HEAD_TIMING_Y + mode * HEAD_TIMING_STRIDE;
            boolean active = mode == 2 ? warped : mode == (straight ? 0 : 1);
            button(c, HEAD_TIMING_MODES[mode], 24, y, 122, HEAD_TIMING_HEIGHT, active);
            int x = 160, width = HEAD_BYPASS_X - x - 12;
            fill(c, x, y, width, HEAD_TIMING_HEIGHT, PANEL);
            if (mode == 2) button(c, bypass ? "BYPASSED" : "BYPASS", HEAD_BYPASS_X, y, 106, HEAD_TIMING_HEIGHT, bypass);
            if (mode == 2 && !warped) {
                text(c, bypass ? "HEAD " + Pattern.PADS[g] + " WARPS BYPASSED" : "SELECT PATTERN OR HEAD WARP",
                    x + 12, y + 19, 12, DIM);
                continue;
            }
            fill(c, x, y + 23, width, 1, LINE);
            int tick = 0, captured = 0;
            boolean useStraight = mode == 0 || mode == 2 && straight;
            long duration = (long) total * SongWarps.ONE;
            long elapsed = mode == 2 ? warpedTime(warpedTime(duration, local), shared) : duration;
            for (int i = 0; i < count; ++i) {
                int start = useStraight ? i * total / count : tick;
                long base = (long) start * SongWarps.ONE;
                long time = mode == 2 ? warpedTime(warpedTime(base, local), shared) : base;
                float marker = x + (width - 2) * time / (float) elapsed;
                fill(c, marker, y + 8, 1, 15, active ? COLORS[g] : DIM);
                int address = p.clipCell(p.pathCell(plane, g, timingVisits[i]));
                if (active && i == playingVisit && address == position(plane, g))
                    fill(c, marker, y + 4, 3, 22, TEXT);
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
        button(c, "MASTER  " + TrkrActivity.outputDbLabel(db), 24, OUTPUT_Y, OUTPUT_WIDTH, OUTPUT_HEIGHT, false);
        String route = profile.label + "  ·  " + TrkrActivity.outputRateLabel(owner.audio.sampleRate());
        text(c, route.toUpperCase(java.util.Locale.ROOT),
            258, 146, 13, TEXT);
        int rms = (int) owner.readout[Pattern.DISPLAY_RMS], peak = (int) owner.readout[Pattern.DISPLAY_PEAK];
        text(c, "PEAK " + dbFs(peak), 454, 136, 12, DIM);
        text(c, "RMS  " + dbFs(rms), 454, 153, 12, DIM);
        if (mixView == 1) { drawSends(c, p); return; }
        if (mixView == 2) { drawEffects(c, p); return; }
        for (int g = 0; g < Pattern.GROUPS; ++g) {
            int x = 24 + g * MIX_STRIDE;
            boolean active = p.internal(g);
            int color = p.heardInMix(g) ? COLORS[g] : DIM;
            int level = p.level(g), pan = p.pan(g);
            fill(c, x, 172, MIX_WIDTH, 285, PANEL);
            if (owner.group == g) fill(c, x, 172, MIX_WIDTH, 2, COLORS[g]);
            centered(c, Pattern.PADS[g] + "  " + Pattern.MODELS[p.group(g, 0)], x, 194, MIX_WIDTH, 15, color);
            centered(c, active ? "LEVEL " + level : "MIDI ONLY", x, 217, MIX_WIDTH, 14, color);
            fill(c, x + 52, LEVEL_TOP, 28, LEVEL_BOTTOM - LEVEL_TOP, BACK);
            if (active) {
                int y = LEVEL_BOTTOM - Math.round(level * (LEVEL_BOTTOM - LEVEL_TOP) / 100f);
                fill(c, x + 52, y, 28, LEVEL_BOTTOM - y, p.heardInMix(g) ? pathShade(g, true) : LINE);
                fill(c, x + 40, y - 3, 52, 6, color);
            }
            String balance = pan < 0 ? -pan + "L" : pan > 0 ? pan + "R" : "C";
            centered(c, "PAN " + balance, x, 348, MIX_WIDTH, 14, color);
            fill(c, x + 16, 369, 100, 3, LINE);
            fill(c, x + 65, 365, 2, 11, DIM);
            if (active) fill(c, x + 62 + pan / 2f, 360, 8, 21, color);
            text(c, "L", x + 13, 402, 12, DIM);
            text(c, "R", x + 111, 402, 12, DIM);
            if (active) {
                button(c, "MUTE", x + 4, MIX_BUTTON_TOP, 60, MIX_BUTTON_HEIGHT, p.muted(g));
                button(c, "SOLO", x + 68, MIX_BUTTON_TOP, 60, MIX_BUTTON_HEIGHT, p.soloed(g));
            }
        }
    }

    private void mixTabs(Canvas c, String[] names, int selected, int y, int height) {
        for (int i = 0; i < names.length; ++i)
            button(c, names[i], 24 + i * 196, y, 175, height, selected == i);
    }

    private void drawSends(Canvas c, Pattern pattern) {
        for (int g = 0; g < Pattern.GROUPS; ++g) {
            int x = 24 + g * MIX_STRIDE;
            boolean enabled = pattern.internal(g);
            int color = pattern.heardInMix(g) ? COLORS[g] : DIM;
            fill(c, x, 172, MIX_WIDTH, 285, PANEL);
            if (owner.group == g) fill(c, x, 172, MIX_WIDTH, 2, COLORS[g]);
            centered(c, Pattern.PADS[g] + "  " + Pattern.MODELS[pattern.group(g, 0)], x, 196, MIX_WIDTH, 15, color);
            if (!enabled) {
                centered(c, "MIDI ONLY", x, 239, MIX_WIDTH, 14, DIM);
                continue;
            }
            for (int bus = 0; bus < MixEffects.BUSSES; ++bus) {
                int y = SEND_TOP + bus * SEND_STRIDE;
                int value = pattern.send(g, bus);
                box(c, x + 8, y, 116, SEND_HEIGHT, LINE, 1);
                centered(c, MixEffects.SEND_LABELS[bus] + "  " + value + "%", x, y + 22, MIX_WIDTH, 15, color);
                mixBar(c, x + 16, y + 38, 100, value / 100f, color);
            }
        }
    }

    private void drawEffects(Canvas c, Pattern pattern) {
        for (int i = 0; i < MixEffects.NAMES.length; ++i)
            button(c, MixEffects.NAMES[i], 24 + i * MIX_STRIDE, 172, MIX_WIDTH, 46, effectBus == i);
        int[] fields = MixEffects.CONTROLS[effectBus];
        for (int i = 0; i < fields.length; ++i) {
            int field = fields[i], value = pattern.effect(field);
            int x = 24 + (i % 3) * 196, y = EFFECT_TOP + (i / 3) * EFFECT_STRIDE;
            fill(c, x, y, 175, EFFECT_HEIGHT, PANEL);
            box(c, x, y, 175, EFFECT_HEIGHT, LINE, 1);
            text(c, MixEffects.LABELS[field], x + 13, y + 22, 14, DIM);
            boolean enabled = effectEnabled(pattern, field);
            int ink = field == MixEffects.DUCK_KEY && value > 0 ? COLORS[value - 1] : TEXT;
            text(c, enabled ? MixEffects.label(field, value) : "—", x + 13, y + 47, 20, enabled ? ink : DIM);
            if (MixEffects.cycles(field)) text(c, "›", x + 146, y + 47, 20, HIT);
            else if (enabled) {
                mixBar(c, x + 13, y + 58, 149, MixEffects.sliderPosition(field, value), HIT);
            }
        }
        if (effectBus == MixEffects.PRIORITY) {
            int reduction = (int) owner.readout[Pattern.DISPLAY_DUCK];
            String amount = reduction / 10 + "." + reduction % 10 + " dB";
            text(c, "GAIN REDUCTION  " + amount, 24, 467, 12, reduction > 0 ? HIT : DIM);
        }
    }

    private static boolean effectEnabled(Pattern pattern, int field) {
        return field != MixEffects.BUS_SHAPE || pattern.effect(MixEffects.BUS_CIRCUIT) != MixEffects.SOFT;
    }

    private void mixBar(Canvas c, int x, int y, int width, float amount, int color) {
        fill(c, x, y, width, 3, LINE);
        fill(c, x, y, width * amount, 3, color);
        fill(c, x + width * amount - 2, y - 3, 4, 9, color);
    }

    private static int mixTabAt(float x) {
        int index = (int) ((x - 24) / 196);
        return x < 24 || index < 0 || index > 2 || x - 24 - index * 196 >= 175 ? -1 : index;
    }

    private int mixFieldIndex(float x, float y) {
        int column = mixTabAt(x);
        if (column < 0 || y < EFFECT_TOP) return -1;
        int row = (int) ((y - EFFECT_TOP) / EFFECT_STRIDE);
        int index = row * 3 + column;
        return index >= MixEffects.CONTROLS[effectBus].length
            || y - EFFECT_TOP - row * EFFECT_STRIDE >= EFFECT_HEIGHT ? -1 : index;
    }

    private static String dbFs(int level) {
        return level < 33 ? "—" : Math.round(20 * Math.log10(level / 32767.0)) + " dBFS";
    }

    private int mixerStripAt(float x) {
        int strip = (int) ((x - 24) / MIX_STRIDE);
        return x < 24 || strip >= Pattern.GROUPS || x >= 24 + strip * MIX_STRIDE + MIX_WIDTH ? -1 : strip;
    }

    private void tapMixer(float x, float y) {
        if (y >= 66 && y < 114) {
            int tab = mixTabAt(x);
            if (tab >= 0) { mixView = tab; invalidate(); }
            return;
        }
        if (x < 24 + OUTPUT_WIDTH && y >= OUTPUT_Y && y < OUTPUT_Y + OUTPUT_HEIGHT) {
            owner.chooseOutput();
            return;
        }
        if (mixView == 2) {
            if (y >= 172 && y < 218) {
                int tab = mixerStripAt(x);
                if (tab >= 0) { effectBus = tab; invalidate(); }
            } else {
                int index = mixFieldIndex(x, y);
                if (index < 0) return;
                int field = MixEffects.CONTROLS[effectBus][index];
                if (!MixEffects.cycles(field)) return;
                owner.pattern.setEffect(field, (owner.pattern.effect(field) + 1) % (MixEffects.MAX[field] + 1));
                owner.mixChanged();
                owner.saveWorkspace();
                invalidate();
            }
            return;
        }
        int strip = mixerStripAt(x);
        if (strip >= 0 && y >= 172 && y < 210) {
            owner.group = strip;
            owner.invalidateControls();
            return;
        }
        if (mixView != 0 || y < MIX_BUTTON_TOP || y >= MIX_BUTTON_TOP + MIX_BUTTON_HEIGHT) return;
        if (strip < 0 || !owner.pattern.internal(strip)) return;
        float local = x - 24 - strip * MIX_STRIDE;
        if (local >= 4 && local < 64) owner.toggleMixerButton(strip, false);
        else if (local >= 68 && local < 128) owner.toggleMixerButton(strip, true);
    }

    private boolean touchMixer(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (owner.page != TrkrActivity.MIXER) return false;
                float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
                if (mixView == 2) {
                    int index = mixFieldIndex(x, y);
                    if (index < 0) return false;
                    int field = MixEffects.CONTROLS[effectBus][index];
                    if (MixEffects.cycles(field) || !effectEnabled(owner.pattern, field)) return false;
                    mixControl = MIX_EFFECT;
                    mixTarget = field;
                    mixGroup = index % 3;
                } else {
                    int g = mixerStripAt(x);
                    if (g < 0 || !owner.pattern.internal(g)) return false;
                    mixGroup = g;
                    if (mixView == 1) {
                        if (y < SEND_TOP) return false;
                        int bus = (int) ((y - SEND_TOP) / SEND_STRIDE);
                        if (bus >= MixEffects.BUSSES || y - SEND_TOP - bus * SEND_STRIDE >= SEND_HEIGHT) return false;
                        mixControl = MIX_SEND;
                        mixTarget = bus;
                    } else {
                        if ((y < LEVEL_TOP - 10 || y >= LEVEL_BOTTOM + 13) && (y < PAN_TOP || y >= PAN_BOTTOM))
                            return false;
                        mixControl = y >= PAN_TOP ? MIX_PAN : MIX_LEVEL;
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
        if (mixControl == MIX_SEND) {
            int value = Math.round(x - (40 + mixGroup * MIX_STRIDE));
            value = Math.max(0, Math.min(100, value));
            if (value == p.send(mixGroup, mixTarget)) return;
            p.setSend(mixGroup, mixTarget, value);
        } else if (mixControl == MIX_EFFECT) {
            float fraction = (x - (37 + mixGroup * 196)) / 149;
            int value = MixEffects.sliderValue(mixTarget, fraction);
            if (value == p.effect(mixTarget)) return;
            p.setEffect(mixTarget, value);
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
        if (mixDirty) owner.saveWorkspace();
        mixDirty = false;
    }

    @Override protected void onDetachedFromWindow() {
        cancelCellHold();
        finishMix();
        finishEnvelope();
        super.onDetachedFromWindow();
    }

    private void drawRhythm(Canvas c) {
        Pattern p = owner.pattern;
        int g = owner.group, cell = owner.cell;
        text(c, p.role(0, g) + "  " + coordinate(cell), 24, 146, 22, COLORS[g]);
        text(c, p.rhythmHits(g) + " / " + p.rhythmSize(g) + " HITS", 393, 145, 15, DIM);
        boolean hit = p.gate(cell);
        String value = !hit && p.group(g, 4) != 2 ? p.valueLabel(0, cell, g) + "  REST" : p.label(0, cell, g);
        text(c, value, 24, 196, 23, hit ? TEXT : DIM);
        button(c, "MODE " + Pattern.MODES[p.group(g, 4)], 220, 163, 175, 50, false);
        button(c, "LOCK CELL", 416, 163, 175, 50, p.locked(0, cell));
        button(c, "RANDOM", 24, 228, 175, 50, false);
        button(c, "EUCLID", 220, 228, 175, 50, false);
        button(c, "SCOPE " + (p.pathScope ? "PATH" : "TABLE"), 416, 228, 175, 50, false);
        button(c, "DENS " + p.density + "%", 24, 292, 175, 50, false);
        button(c, "BIAS " + p.bias + "%", 220, 292, 175, 50, false);
        button(c, "PULSES " + Math.min(p.rhythmPulses, p.rhythmSize(g)), 416, 292, 175, 50, false);
        button(c, "SPREADSHEET", 220, 358, 175, 50, false);
        button(c, p.slices(g) ? "SET SLICE" : "PITCH FILL", 416, 358, 175, 50, false);
        if (p.slices(g)) {
            int slice = p.slice(g, cell);
            text(c, Pattern.sliceLabel(slice) + (slice >= owner.sliceCount(g) ? "  ·  OUT OF MAP" : ""),
                24, 392, 18, slice >= owner.sliceCount(g) ? DIM : COLORS[g]);
        }
        text(c, TABLE_CONTROLS, 24, 448, 13, DIM);
    }

    private void drawEnvelope(Canvas c, Pattern p, int g) {
        int model = p.group(g, 0);
        int mode = owner.envelopeMode();
        boolean filter = mode == 1;
        int start = filter ? VoicePatch.F_ATTACK : VoicePatch.ATTACK;
        button(c, "AMP ADSR", 24, 130, 105, 42, mode == 0);
        button(c, "FILTER ADSR", 136, 130, 112, 42, filter);
        if (Pattern.hasEngineControls(model))
            button(c, model < VoicePatch.SYNTHS ? "HIT" : Pattern.MODELS[model], 255, 130, 112, 42, mode == 2);
        button(c, "GLITCH", 374, 130, 103, 42, mode == 3);
        button(c, owner.editingLocks() ? "PLAY CELL" : "AUDITION", 484, 130, 107, 42, false);
        if (mode >= 2) {
            drawEngineControls(c, p, g, model);
            drawEnvelopeHelp(c);
            return;
        }
        int display = Pattern.DISPLAY_FILTER + g * Pattern.DISPLAY_FILTER_WORDS;
        long live = filter && !owner.song.active() ? owner.readout[display] : 0;
        boolean editing = owner.editingLocks();
        int playedCell = (int) (live >>> 32 & 0xffff) - 1;
        if (envelopePointer >= 0 || owner.envelopeEditing || (editing && playedCell != owner.cell)) live = 0;
        int lockedFields = editing ? 0 : (int) (live >>> 48);
        for (int i = 0; i < (filter ? FILTER_TRACE_FIELDS.length : 5); ++i) {
            int field = filter ? FILTER_TRACE_FIELDS[i] : i == 4 ? VoicePatch.GATE : start + i;
            baseEnvelope[i] = p.voice(g, model, field);
            cellEnvelope[i] = live != 0 && !editing
                ? (short) (owner.readout[display + 1 + i / 4] >>> (16 * (i % 4)))
                : owner.envelopeValue(field);
        }
        drawAdsrCurves(c, g, filter, editing && p.locksBypassed(), live);
        String[] stages = {"ATTACK", "DECAY", "SUSTAIN", "RELEASE"};
        for (int stage = 0; stage < stages.length; ++stage) {
            int left = 24 + stage * 145;
            text(c, stages[stage], left, 296, 13, DIM);
            envelopeBox(c, start + stage, "", left, 308, 137, 50, stage, liveLock(lockedFields, stage));
        }
        if (filter) {
            envelopeBox(c, VoicePatch.CUTOFF, "CUT ", 24, 397, 175, 51, 4, liveLock(lockedFields, 5));
            envelopeBox(c, VoicePatch.RESONANCE, "RES ", 220, 397, 175, 51, 5, liveLock(lockedFields, 6));
            envelopeBox(c, VoicePatch.AMOUNT, "ENV ", 416, 397, 175, 51, 6, liveLock(lockedFields, 7));
        } else {
            envelopeBox(c, VoicePatch.GATE, "GATE ", 24, 397, 175, 51, 4);
            envelopeBox(c, VoicePatch.TUNE, "TUNE ", 220, 397, 175, 51, 5);
            text(c, Pattern.MODELS[model], 430, 426, 17, COLORS[g]);
        }
        drawEnvelopeHelp(c);
    }

    private void drawEngineControls(Canvas c, Pattern p, int g, int model) {
        int synth = p.synth(g);
        boolean glitch = owner.envelopeMode() == 3, phrase = model >= Pattern.CUT_MODEL;
        String[] labels = glitch ? VoicePatch.GLITCH_LABELS
            : phrase ? VoicePatch.PHRASE_LABELS[model - Pattern.CUT_MODEL] : VoicePatch.HIT_LABELS[synth];
        String title = glitch ? "GLITCH" : phrase ? Pattern.MODELS[model]
            : VoicePatch.SYNTH_NAMES[synth] + "  ·  " + Pattern.MODELS[model];
        text(c, title, 24, 211, 23, COLORS[g]);
        if (glitch) text(c, "FX PLANE  ·  GLT", 415, 211, 13, DIM);
        int[] fields = owner.envelopeFields();
        for (int i = 0; i < fields.length; ++i) {
            int x = 24 + (i % 4) * 145, y = i < 4 ? 246 : 350;
            int field = fields[i];
            text(c, labels[i], x, y, 13, DIM);
            envelopeBox(c, field, "", x, y + 12, 137, 54, i);
        }
    }

    private int liveLock(int mask, int index) {
        return (mask & (1 << index)) == 0 ? Pattern.NO_LOCK : cellEnvelope[index];
    }

    private void envelopeBox(Canvas c, int field, String prefix, int x, int y, int w, int h, int index) {
        envelopeBox(c, field, prefix, x, y, w, h, index, Pattern.NO_LOCK);
    }

    private void envelopeBox(Canvas c, int field, String prefix, int x, int y, int w, int h, int index, int liveLock) {
        Pattern pattern = owner.pattern;
        int g = owner.group;
        int base = pattern.voice(g, pattern.group(g, 0), field);
        int locked = owner.editingLocks() ? pattern.voiceLock(g, owner.cell, field) : liveLock;
        boolean focused = index == Math.min(owner.envelopeFocus, owner.envelopeFields().length - 1);
        boolean adjusting = focused && owner.envelopeEditing;
        if (locked == Pattern.NO_LOCK) {
            button(c, prefix + VoicePatch.display(field, base), x, y, w, h, adjusting);
            if (focused && !adjusting) box(c, x, y, w, h, HIT, 1.5f);
            return;
        }
        boolean bypassed = owner.editingLocks() && pattern.locksBypassed();
        int primary = bypassed ? base : locked;
        String reference = bypassed ? "LOCK " + VoicePatch.display(field, locked)
            : "BASE " + VoicePatch.display(field, base);
        fill(c, x, y, w, h, adjusting ? HIT : PANEL);
        if (!adjusting) box(c, x, y, w, h, focused ? HIT : bypassed ? LINE : COLORS[g], focused ? 1.5f : 1);
        centered(c, prefix + VoicePatch.display(field, primary), x, y + 21, w, 17,
            adjusting ? BACK : bypassed ? TEXT : COLORS[g]);
        centered(c, reference, x, y + 38, w, 12, adjusting ? BACK : DIM);
    }

    private void drawEnvelopeHelp(Canvas c) {
        if (owner.editingLocks()) {
            int field = owner.focusedEnvelopeField();
            text(c, "LOCK " + Pattern.PADS[owner.group] + " " + coordinate(owner.cell)
                + "  ·  " + VoicePatch.LOCK_LABELS[field], 24, 467, 13, COLORS[owner.group]);
            if (owner.canUndoLock()) button(c, "UNDO", 282, 451, 91, 21, false);
            button(c, owner.pattern.locksBypassed() ? "RESTORE" : "BYPASS", 381, 451, 102, 21,
                owner.pattern.locksBypassed());
            button(c, "CLEAR", 491, 451, 100, 21, false);
            return;
        }
        text(c, owner.envelopeEditing ? "D-PAD ADJUST  ·  SELECT DONE" : "DRAG VALUE  ·  SELECT EDIT", 24, 468, 12, DIM);
        if (owner.envelopeMode() != 3) button(c, "SAVE PRESET", 326, 451, 157, 21, false);
        button(c, "RESET", 491, 451, 100, 21, false);
    }

    private int envelopeIndexAt(float x, float y) {
        if (x < 24 || x >= 591) return -1;
        int col = (int) (x - 24) / 145;
        boolean inside = (x - 24) % 145 < 137;
        int mode = owner.envelopeMode();
        if (mode >= 2) {
            if (inside && y >= 258 && y < 312 && col < owner.envelopeFields().length) return col;
            if (inside && y >= 362 && y < 416 && 4 + col < owner.envelopeFields().length) return 4 + col;
        } else {
            if (inside && y >= 308 && y < 358) return col;
            if (y >= 397 && y < 448) {
                if (x < 199) return 4;
                if (x >= 220 && x < 395) return 5;
                if (mode == 1 && x >= 416) return 6;
            }
        }
        return -1;
    }

    private boolean touchEnvelope(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (owner.page != TrkrActivity.EDIT) return false;
            int index = envelopeIndexAt((e.getX() - x0) / scale, (e.getY() - y0) / scale);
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
            paramX = e.getX();
            paramY = e.getY();
            invalidate();
            return true;
        }
        if (envelopePointer < 0) return false;
        if (action == MotionEvent.ACTION_CANCEL || dragPattern != owner.pattern || dragLock != owner.editingLocks()) {
            finishEnvelope();
            return true;
        }
        int pointer = e.findPointerIndex(envelopePointer);
        if (pointer < 0) return true;
        boolean released = action == MotionEvent.ACTION_UP
            || (action == MotionEvent.ACTION_POINTER_UP && pointer == e.getActionIndex());
        if (action == MotionEvent.ACTION_MOVE || released) {
            float dx = e.getX(pointer) - paramX, dy = paramY - e.getY(pointer);
            float delta = Math.abs(dx) > Math.abs(dy) ? dx : dy;
            float travel = Math.abs(delta) <= 4 * scale ? 0 : delta / (280 * scale);
            int value = VoicePatch.dragValue(dragField, dragInitial, travel);
            if (dragLock) {
                int existing = dragPattern.voiceLock(dragGroup, dragCell, dragField);
                if (value != (existing == Pattern.NO_LOCK ? dragInitial : existing)) {
                    if (!owner.writeVoiceLock(dragGroup, dragCell, dragField, value, !envelopeDirty)) {
                        finishEnvelope();
                        return true;
                    }
                    envelopeDirty = true;
                }
            } else if (value != dragPattern.voice(dragGroup, dragModel, dragField)) {
                dragPattern.setVoice(dragGroup, dragModel, dragField, value);
                owner.audio.change(dragPattern);
                envelopeDirty = true;
                invalidate();
            }
        }
        if (released) finishEnvelope();
        return true;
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
        fill(c, 24, 187, 567, 85, PANEL);
        fill(c, envelopeX(active[4], timeScale), 209, 1, 58, LINE);
        text(c, filter ? "FILTER CUTOFF" : "AMP ENVELOPE", 34, 203, 12, DIM);
        float range = filter ? logOctaves(Math.max(40, .43f * owner.audio.sampleRate())) : 1f;
        if (compare) {
            drawAdsrTrace(c, reference, timeScale, DIM, true, filter, range);
            text(c, bypassed ? "BASE" : "LOCK", 406, 203, 12, COLORS[group]);
            text(c, bypassed ? "LOCK BYPASSED" : "BASE REFERENCE", 466, 203, 12, DIM);
        }
        drawAdsrTrace(c, active, timeScale, COLORS[group], false, filter, range);
        if (live != 0) {
            int age = (int) (live & 0xffff) - 1;
            int hz = (int) (live >>> 16 & 0xffff);
            int playedCell = (int) (live >>> 32 & 0xffff) - 1;
            float x = envelopeX(Math.min(age, end), timeScale);
            float y = envelopeY(logOctaves(hz) / range);
            fill(c, x, 209, 1, 58, DIM);
            paint.setColor(HIT);
            c.drawCircle(x, y, 3.5f, paint);
            text(c, (playedCell >= 0 ? "LIVE " + coordinate(playedCell) : "LIVE") + "  ·  " + hz + " Hz",
                208, 203, 12, HIT);
        } else if (filter && active[7] == 0) {
            text(c, "ENV 0  ·  FLAT", 208, 203, 12, DIM);
        }
    }

    private static float logOctaves(float hz) {
        return (float) (Math.log(Math.max(20, hz) / 20f) / Math.log(2.0));
    }

    private static float envelopeY(float fraction) {
        return 267 - 52 * Math.max(0f, Math.min(1f, fraction));
    }

    private void drawAdsrTrace(Canvas c, int[] values, float timeScale, int color, boolean reference, boolean filter, float range) {
        float base = filter ? logOctaves(values[5]) / range : 0f;
        float amount = filter ? .04f * values[7] / range : 1f;
        int attack = values[0], decay = values[1], release = values[3], gate = values[4];
        float sustain = values[2] / 100f;
        int attackEnd = Math.min(attack, gate), decayEnd = Math.min(attack + decay, gate);
        float peak = attack == 0 ? 1 : attackEnd / (float) attack;
        envelopeTrace.rewind();
        envelopeTrace.moveTo(25, envelopeY(base));
        for (int i = 1; i <= 12; ++i) {
            float fraction = i / 12f;
            envelopePoint(attackEnd * fraction, base + amount * peak * fraction, timeScale);
        }
        if (gate >= attack) {
            if (decay == 0) {
                envelopePoint(attackEnd, base + amount * sustain, timeScale);
            } else {
                for (int i = 1; i <= 12; ++i) {
                    float elapsed = (decayEnd - attackEnd) * (i / 12f);
                    float remaining = 1 - elapsed / decay;
                    float level = sustain + (1 - sustain) * remaining * remaining;
                    envelopePoint(attackEnd + elapsed, base + amount * level, timeScale);
                }
            }
        }
        float remaining = decay == 0 ? 0 : Math.max(0, 1 - (gate - attack) / (float) decay);
        float tail = gate < attack ? peak : sustain + (1 - sustain) * remaining * remaining;
        envelopePoint(gate, base + amount * tail, timeScale);
        for (int i = 1; i <= 12; ++i) {
            float fraction = i / 12f, decayFraction = 1 - fraction;
            envelopePoint(gate + release * fraction, base + amount * tail * decayFraction * decayFraction, timeScale);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(reference ? 1.5f : 2.4f);
        paint.setPathEffect(reference ? envelopeDashes : null);
        paint.setColor(color);
        c.drawPath(envelopeTrace, paint);
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
    }

    private static float envelopeX(float ms, float timeScale) {
        return 25 + (float) Math.sqrt(ms) * timeScale;
    }

    private void envelopePoint(float ms, float level, float timeScale) {
        envelopeTrace.lineTo(envelopeX(ms, timeScale), envelopeY(level));
    }

    private static String crop(String text, int length) {
        return text.length() <= length ? text : text.substring(0, length - 1) + "…";
    }

    static String coordinate(int cell) {
        return "" + (char) ('A' + cell % Pattern.COLS) + (cell / Pattern.COLS + 1);
    }

    private int atGrid(float x, float y) {
        float left = 56, top = 122, width = 880, height = 351;
        if (x < left || y < top || x >= left + width || y >= top + height) return -1;
        int size = owner.pattern.gridSize();
        int row = (int) ((y - top) * size / height), column = (int) ((x - left) * size / width);
        return row * Pattern.COLS + column;
    }

    private void addPoint(float x, float y, long now) {
        int cell = atGrid(x, y);
        if (cell < 0 || count >= path.length || (count > 0 && path[count - 1] == cell)) return;
        path[count] = cell;
        time[count++] = now;
        owner.cell = cell;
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
        else owner.chooseCellValue(capturePlane, path[0], captureGroup);
        invalidate();
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (scale <= 0) return true;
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
        if (!upper && (touchSoundBrowser(event) || touchEnvelope(event) || touchMixer(event))) return true;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) holdConsumed = false;
        if (holdConsumed) return true;
        if (action == MotionEvent.ACTION_DOWN) {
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
                if (x >= 804 && x < 936 && y >= 13 && y < 45) owner.toggleGridSize();
                else if (x >= 237 && x < 353 && y >= 13 && y < 45) owner.toggleLocksView();
                else if (x >= 369 && x < 501 && y >= 13 && y < 45 && owner.editingLocks()) {
                    owner.lockValueView = !owner.lockValueView;
                    owner.invalidateControls();
                }
                else if (x >= 24 && x < 936 && y >= 54 && y < 96) owner.selectPlane((int) (x - 24) / 230);
            } else tapLower(x, y);
        }
        return true;
    }

    private void tapLower(float x, float y) {
        if (x < 24 || x >= 591) return;
        if (y >= 16 && y < 60) {
            int tab = (int) (x - 24) / TAB_STRIDE;
            if (owner.song.active() || x - 24 - tab * TAB_STRIDE >= TAB_WIDTH) return;
            if (owner.soundBrowser != null) owner.closeSoundBrowser();
            owner.page = tab;
            if (owner.page != TrkrActivity.EDIT) owner.locksView = false;
            owner.envelopeEditing = false;
            owner.invalidateControls();
            return;
        }
        if (owner.soundBrowser != null) { tapSoundBrowser(x, y, owner.soundBrowser); return; }
        if (owner.page == TrkrActivity.SONG) { tapSong(x, y); return; }
        if (y >= 475 && y < 523) { owner.togglePlay(); return; }
        if (owner.page == TrkrActivity.MIXER) { tapMixer(x, y); return; }
        if (y >= 66 && y < 114) {
            owner.group = (int) (x - 24) / 145;
            owner.invalidateControls();
            return;
        }
        Pattern p = owner.pattern;
        int plane = owner.plane, g = owner.group;
        if (owner.page == TrkrActivity.HEAD) {
            if (y >= 172 && y < 222) {
                if (x >= 220 && x < 395) p.cycleRate(plane, g);
                else if (x >= 416) p.toggleBounce(plane);
                else return;
            } else if (y >= 234 && y < 284) {
                if (x < 297) owner.audio.playPad(g);
                else if (x >= 316) owner.audio.rewind();
                return;
            } else if (y >= 296 && y < 346) {
                if (x < 107) p.setTempo(p.tempo() - 1);
                else if (x >= 302 && x < 385) p.setTempo(p.tempo() + 1);
                else if (x >= 416) { owner.openBurst(owner.cell); return; }
                else return;
            } else if (y >= HEAD_TIMING_Y && y < HEAD_TIMING_Y + HEAD_TIMING_STRIDE * HEAD_TIMING_MODES.length) {
                int yOnRow = (int) (y - HEAD_TIMING_Y);
                if (yOnRow % HEAD_TIMING_STRIDE >= HEAD_TIMING_HEIGHT) return;
                int mode = yOnRow / HEAD_TIMING_STRIDE;
                if (mode == 2) {
                    if (x < HEAD_BYPASS_X) { owner.song.chooseTimingWarps(g); return; }
                    p.warpBypass ^= 1 << g;
                } else {
                    owner.song.endWarpAudition();
                    p.setStraight(plane, g, mode == 0);
                }
            } else return;
        } else if (owner.page == TrkrActivity.TABLE) {
            if (plane == 0) { tapRhythm(x, y); return; }
            if (y >= 172 && y < 226) {
                if (x >= 391) p.toggleLock(plane, owner.cell);
                else if (plane == 3 && x >= 196 && x < 371) { owner.openBurst(owner.cell); return; }
                else return;
            } else if (y >= 244 && y < 296) {
                if (x < 199) owner.fill(false, false);
                else if (x >= 220 && x < 395) owner.fill(false, true);
                else if (x >= 416) owner.fill(true, false);
                return;
            } else if (y >= 313 && y < 364) {
                if (x < 199) {
                    owner.choosePulses();
                    return;
                } else if (plane == 3 && x >= 220 && x < 395) {
                    owner.chooseCellFx(owner.cell);
                    return;
                } else return;
            } else if (y >= 376 && y < 426 && x < 199) { owner.song.workbookMenu(); return; }
            else return;
        } else if (owner.page == TrkrActivity.ENGINE) {
            if (y >= 135 && y < 189) {
                if (x < 297) { owner.openSoundBrowser(); return; }
                if (x >= 316) p.setGroup(g, 2, p.group(g, 2) % 3 + 1);
                else return;
            } else if (y >= 204 && y < 256) {
                if (x < 297) p.setGroup(g, 3, (p.group(g, 3) + 1) % 16);
                else if (x >= 316) p.cycleMode(g);
                else return;
            } else if (y >= 275 && y < 327) {
                if (x < 199) { owner.loadSample(); return; }
                if (x >= 220 && x < 395) { owner.chooseMidiPort(); return; }
                if (x >= 416 && Pattern.usesRegions(p.group(g, 0))) { owner.editSlices(); return; }
                if (x >= 416) {
                    owner.page = TrkrActivity.EDIT;
                    owner.selectEnvelopeMode(Pattern.hasEngineControls(p.group(g, 0)) ? 2 : 0);
                    owner.invalidateControls();
                }
                return;
            } else if (y >= 340 && y < 388) {
                if (x < 199 && !p.slices(g)) owner.chooseVoiceField(VoicePatch.NOTE);
                else if (x < 199) return;
                else if (x >= 220 && x < 395) owner.audio.auditionEngine(g);
                else if (x >= 416 && Pattern.usesRegions(p.group(g, 0))) owner.toggleFileSlices();
                return;
            } else if (y >= 401 && y < 447 && x >= 416 && Pattern.usesRegions(p.group(g, 0)) && !owner.fileSlices(g)) {
                owner.chooseEqualSliceCount();
                return;
            } else return;
        } else {
            if (owner.page == TrkrActivity.EDIT) tapEnvelope(x, y);
            return;
        }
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
            if (y >= BROWSER_PRESETS && y < BROWSER_END && offset % BROWSER_ROW < BROWSER_ROW - 4 && row < browser.rows()) {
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
                int column = (int) (x - 24) / ENGINE_PICKER_WIDTH;
                int row = (int) (y - ENGINE_PICKER_TOP) / ENGINE_PICKER_STRIDE;
                int engine = column * SoundBrowser.ENGINE_ROWS + row;
                if (engine < SoundPresets.ENGINES.length
                        && (x - 24) % ENGINE_PICKER_WIDTH < ENGINE_PICKER_WIDTH - ENGINE_PICKER_GAP
                        && (y - ENGINE_PICKER_TOP) % ENGINE_PICKER_STRIDE < ENGINE_PICKER_STRIDE - ENGINE_PICKER_GAP)
                    owner.soundBrowserChanged(browser.selectEngine(engine));
            } else if (y >= 475 && y < 523 && x < 199) {
                browser.toggleEnginePicker();
                invalidate();
            }
        } else if (y >= BROWSER_TYPE && y < BROWSER_TYPE + BROWSER_FILTER_HEIGHT) {
            int type = soundFilterAt(x, browser.types().length);
            if (type >= 0) owner.soundBrowserChanged(browser.selectType(type));
        } else if (y >= BROWSER_PRESETS && y < BROWSER_END && x >= 545) {
            browser.scrollTo(browser.scroll() + (y < 325 ? -1 : 1));
            invalidate();
        } else if (y >= 415 && y < 445) {
            if (x < 297) owner.auditionBrowser(true);
            else if (x >= 316) owner.toggleBrowserAutoplay();
        } else if (y >= 475 && y < 523) {
            if (x < 199) owner.closeSoundBrowser();
            else if (x >= 220) owner.useBrowserSound();
        }
    }

    private void tapRhythm(float x, float y) {
        Pattern p = owner.pattern;
        int column = x < 199 ? 0 : x >= 220 && x < 395 ? 1 : x >= 416 ? 2 : -1;
        if (column < 0) return;
        if (y >= 163 && y < 213) {
            if (column == 0) return;
            if (column == 1) p.cycleMode(owner.group);
            else p.toggleLock(0, owner.cell);
            owner.edited();
        } else if (y >= 228 && y < 278) {
            if (column == 2) { p.pathScope = !p.pathScope; owner.edited(); }
            else owner.rhythmFill(column == 1);
        } else if (y >= 292 && y < 342) {
            if (column == 0) owner.chooseDensity();
            else if (column == 1) owner.chooseBias();
            else owner.chooseRhythmPulses();
        } else if (y >= 358 && y < 408) {
            if (column == 1) owner.song.workbookMenu();
            else if (column == 2) {
                if (p.slices(owner.group)) owner.chooseCellSlice(owner.cell, owner.group);
                else owner.choosePitchTable();
            }
        }
    }

    private void tapEnvelope(float x, float y) {
        int model = owner.pattern.group(owner.group, 0);
        if (y >= 130 && y < 172) {
            if (x < 129) owner.selectEnvelopeMode(0);
            else if (x >= 136 && x < 248) owner.selectEnvelopeMode(1);
            else if (x >= 255 && x < 367 && Pattern.hasEngineControls(model)) owner.selectEnvelopeMode(2);
            else if (x >= 374 && x < 477) owner.selectEnvelopeMode(3);
            else if (x >= 484) {
                if (owner.editingLocks()) owner.audio.preview(owner.group, owner.cell);
                else owner.audio.auditionEngine(owner.group);
            }
            owner.invalidateControls();
        } else if (y >= 451 && y < 473) {
            if (x >= 491) owner.resetEnvelopeField();
            else if (owner.editingLocks()) {
                if (x >= 381 && x < 483) owner.bypassLocks();
                else if (x >= 282 && x < 373) owner.undoVoiceLock();
            } else if (x >= 326 && x < 483 && owner.envelopeMode() != 3) owner.saveSoundPreset();
        }
    }
}
