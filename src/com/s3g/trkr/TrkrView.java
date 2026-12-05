package com.s3g.trkr;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

final class TrkrView extends View {
    static final int BACK = 0xff101719;
    private static final int PANEL = 0xff1b272a, GRID = 0xff2b3a3c, OFF = 0xff688083;
    private static final int TEXT = 0xffe2efed, MINT = 0xffa8f3d6, AMBER = 0xffffbf6b;
    private static final int VIOLET = 0xffc9a4ed;
    private static final int[] LANE_COLORS = {AMBER, 0xff8bdbec, MINT, VIOLET};
    private static final String[] PAGES = {"PATTERN", "ROUTES", "SOUND"};
    private static final String[] NUMBERS = {"01", "02", "03", "04", "05", "06", "07", "08",
        "09", "10", "11", "12", "13", "14", "15", "16"};
    private static final int GRID_X = 64, GRID_STEP = 218, ROW_Y = 116, ROW_STEP = 23;
    private final TrkrActivity owner;
    private final boolean score;
    private final int width;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float scale = 1, originX, originY;
    private String meter = "";
    private int meterRate, meterBuffer, meterUnderruns, meterP99;
    private boolean meterFast;
    private long priorTick = Long.MIN_VALUE;
    private int priorPending = -1;
    private String transportLine = "";

    TrkrView(Context context, TrkrActivity owner, boolean score) {
        super(context);
        this.owner = owner;
        this.score = score;
        width = score ? 960 : 620;
        paint.setTypeface(Typeface.create("monospace", Typeface.NORMAL));
        setBackgroundColor(BACK);
        setContentDescription(score ? "s3g TRKR tracker grid" : "s3g TRKR controls");
    }

    @Override protected void onDraw(Canvas canvas) {
        scale = Math.min(getWidth() / (float) width, getHeight() / 540f);
        originX = (getWidth() - width * scale) / 2;
        originY = (getHeight() - 540 * scale) / 2;
        canvas.save();
        canvas.translate(originX, originY);
        canvas.scale(scale, scale);
        if (score) drawScore(canvas);
        else drawDeck(canvas);
        canvas.restore();
    }

    private void fill(Canvas c, float x, float y, float w, float h, int color) {
        paint.setColor(color);
        c.drawRect(x, y, x + w, y + h, paint);
    }

    private void label(Canvas c, String value, float x, float y, int size, int color) {
        paint.setColor(color);
        paint.setTextSize(size);
        c.drawText(value, x, y, paint);
    }

    private void box(Canvas c, float x, float y, float w, float h, int color) {
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f);
        c.drawRect(x, y, x + w, y + h, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void button(Canvas c, String value, int x, int y, int w, int h, boolean selected) {
        fill(c, x, y, w, h, selected ? MINT : PANEL);
        if (!selected) box(c, x, y, w, h, GRID);
        paint.setTextSize(19);
        label(c, value, x + (w - paint.measureText(value)) / 2, y + h / 2f + 7,
            19, selected ? BACK : TEXT);
    }

    private void drawScore(Canvas c) {
        Pattern p = owner.pattern;
        TrkrAudio audio = owner.audio;
        long[] state = owner.readout;
        label(c, "s3g TRKR", 24, 37, 28, MINT);
        fill(c, 24, 49, 912, 1, GRID);
        long tick = state[0] & 0xffffffffL;
        boolean running = (state[0] >>> 48) != 0;
        if (state[0] != priorTick || state[1] != priorPending) {
            priorTick = state[0];
            priorPending = (int) state[1];
            transportLine = "124 BPM   STEP " + tick + "   IN FLIGHT " + state[1];
        }
        label(c, transportLine, 575, 35, 16, TEXT);
        if (audio.chanceOffset != 0)
            label(c, audio.chanceOffset > 0 ? "BLOOM +25" : "THIN -35", 187, 35, 16, AMBER);
        if (audio.bridge != 0) label(c, "BRIDGE OPEN", 326, 35, 16, MINT);
        label(c, Pattern.COLUMNS[owner.column], 24, 105, 11, OFF);
        for (int lane = 0; lane < Pattern.LANES; ++lane) {
            float x = GRID_X + lane * GRID_STEP;
            fill(c, x, 64, GRID_STEP - 4, 44, lane == owner.lane ? GRID : PANEL);
            label(c, Pattern.PADS[lane], x + 13, 92, 21, LANE_COLORS[lane]);
            label(c, Pattern.MODELS[p.get(lane, 6)], x + 40, 92, 19, TEXT);
            long read = state[lane + 2];
            for (int col = 0; col < 3; ++col) {
                int pos = (int) (read >>> (col * 4)) & 15;
                int end = p.get(lane, col);
                float pipX = x + 120 + col * 28;
                fill(c, pipX, 85, 24, 3, GRID);
                if (running) fill(c, pipX + Math.min(21, 24 * pos / end), 84, 3, 5,
                    col == owner.column ? MINT : OFF);
                label(c, NUMBERS[end - 1], pipX + 4, 101, 10, col == owner.column ? TEXT : OFF);
            }
        }
        for (int row = 0; row < Pattern.ROWS; ++row) {
            int y = ROW_Y + row * ROW_STEP;
            label(c, NUMBERS[row], 25, y + 15, 14, row == owner.row ? TEXT : OFF);
            for (int lane = 0; lane < Pattern.LANES; ++lane) {
                int x = GRID_X + lane * GRID_STEP;
                int column = owner.column;
                long s = state[lane + 2];
                boolean live = running && ((s >>> (column * 4)) & 15) == row;
                if (row >= p.get(lane, column)) {
                    fill(c, x, y, 214, 22, 0xff131c1e);
                    continue;
                }
                fill(c, x, y, 214, 22, live ? 0xff304841 : (row % 4 == 0 ? GRID : PANEL));
                if (p.active(lane, column, row)) {
                    if (column == 0) fill(c, x + 13, y + 8, 43, 6, AMBER);
                    else label(c, column == 1 ? "ACCENT" : "OPEN", x + 13, y + 16, 13, OFF);
                }
                if (live) fill(c, x, y, 3, 22, MINT);
                if (column == 0 && ((s >>> 12) & 15) == row && ((s >>> 16) & 3) != 0) {
                    int kind = (int) (s >>> 16) & 3;
                    if (kind == 2) {
                        int source = (int) (s >>> 18) & 3;
                        fill(c, x + 62, y + 6, 54, 11, MINT);
                        label(c, Pattern.PADS[source], x + 122, y + 16, 13, MINT);
                    } else fill(c, x + 13, y + 6, 43, 10, kind == 3 ? TEXT : AMBER);
                }
                if (column == 0 && (s & (1 << 24)) != 0 && ((s >>> 20) & 15) == row) {
                    box(c, x + 148, y + 5, 48, 12, VIOLET);
                    label(c, Pattern.PADS[(int) (s >>> 25) & 3], x + 164, y + 15, 11, VIOLET);
                }
                if (lane == owner.lane && row == owner.row) box(c, x + 1, y + 1, 211, 20, TEXT);
            }
        }
        if (owner.column == 0) {
            label(c, "■ HIT", 25, 516, 14, AMBER);
            label(c, "■ ARRIVAL", 113, 516, 14, MINT);
            label(c, "□ PENDING", 235, 516, 14, VIOLET);
        } else label(c, owner.column == 1 ? "ACCENT OR NORMAL" : "OUTGOING ROUTES OPEN OR CLOSED",
            25, 516, 14, TEXT);
        if (meterRate != audio.rate || meterBuffer != audio.bufferFrames ||
            meterUnderruns != audio.underruns || meterP99 != audio.p99Micros || meterFast != audio.fast) {
            meterRate = audio.rate;
            meterBuffer = audio.bufferFrames;
            meterUnderruns = audio.underruns;
            meterP99 = audio.p99Micros;
            meterFast = audio.fast;
            meter = (meterFast ? "FAST " : "PCM ") + meterRate + " Hz   " + meterBuffer
                + "f   XRUN " + meterUnderruns + "   P99 ≤" + meterP99 + "µs";
        }
        label(c, audio.error.isEmpty() ? meter : audio.error, 529, 516, 14,
            audio.error.isEmpty() && meterUnderruns == 0 ? OFF : AMBER);
    }

    private void drawDeck(Canvas c) {
        Pattern p = owner.pattern;
        int lane = owner.lane;
        for (int i = 0; i < PAGES.length; ++i)
            button(c, PAGES[i], 24 + i * 192, 22, 188, 47, owner.page == i);
        for (int i = 0; i < Pattern.LANES; ++i)
            button(c, Pattern.PADS[i] + " " + Pattern.MODELS[p.get(i, 6)],
                24 + i * 144, 77, 140, 45, lane == i);
        if (owner.page == 0) {
            label(c, "INDEPENDENT COLUMN LENGTHS", 24, 156, 16, OFF);
            for (int i = 0; i < 3; ++i) {
                int y = 171 + i * 65;
                button(c, Pattern.COLUMNS[i], 24, y, 187, 51, owner.column == i);
                button(c, "−", 231, y, 67, 51, false);
                label(c, NUMBERS[p.get(lane, i) - 1], 319, y + 34, 23, TEXT);
                button(c, "+", 373, y, 67, 51, false);
            }
            button(c, "TOGGLE CELL", 24, 372, 278, 54, false);
            button(c, "AUDITION", 314, 372, 278, 54, false);
        } else if (owner.page == 1) {
            label(c, "TO", 34, 152, 14, OFF);
            label(c, "CHANCE", 248, 152, 14, OFF);
            label(c, "SPAN / STEPS", 452, 152, 14, OFF);
            for (int i = 0; i < 4; ++i) {
                int y = 162 + i * 66;
                label(c, Pattern.PADS[i] + " " + Pattern.MODELS[p.get(i, 6)], 34, y + 31,
                    19, LANE_COLORS[i]);
                button(c, "−", 197, y, 48, 49, false);
                label(c, p.get(lane, Pattern.chance(i)) + "%", 253, y + 31, 19, TEXT);
                button(c, "+", 314, y, 48, 49, false);
                button(c, "−", 400, y, 48, 49, false);
                label(c, "+" + p.get(lane, Pattern.span(i)), 467, y + 31, 19, TEXT);
                button(c, "+", 537, y, 55, 49, false);
            }
        } else {
            label(c, "DRUM MODEL", 24, 156, 16, OFF);
            for (int i = 0; i < Pattern.MODELS.length; ++i)
                button(c, Pattern.MODELS[i], 24 + (i % 3) * 192, 169 + (i / 3) * 61,
                    188, 53, p.get(lane, 6) == i);
            label(c, "LEVEL", 25, 346, 18, OFF);
            button(c, "−", 155, 313, 67, 55, false);
            label(c, p.get(lane, 7) + "%", 251, 346, 22, TEXT);
            button(c, "+", 325, 313, 67, 55, false);
            button(c, "AUDITION", 413, 313, 179, 55, false);
        }
        button(c, owner.audio.playing ? "PAUSE" : "PLAY", 24, 449, 568, 52, true);
        label(c, "D-PAD MOVE   SELECT EDIT   ABXY PLAY   R1 BRIDGE", 24, 524, 13, OFF);
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            performClick();
            float x = (event.getX() - originX) / scale;
            float y = (event.getY() - originY) / scale;
            if (score) selectCell(x, y);
            else selectControl(x, y);
        }
        return true;
    }

    private void selectCell(float x, float y) {
        if (x < GRID_X || x >= GRID_X + Pattern.LANES * GRID_STEP) return;
        int lane = (int) (x - GRID_X) / GRID_STEP;
        if (y >= 64 && y < 108) {
            owner.select(lane, owner.row);
        } else if (y >= ROW_Y && y < ROW_Y + Pattern.ROWS * ROW_STEP) {
            int row = (int) (y - ROW_Y) / ROW_STEP;
            if (row >= owner.pattern.get(lane, owner.column)) return;
            if (owner.lane == lane && owner.row == row) owner.toggleCell();
            else owner.select(lane, row);
        }
    }

    private void selectControl(float x, float y) {
        if (x < 24 || x >= 592) return;
        if (y >= 22 && y < 69) {
            owner.page = (int) (x - 24) / 192;
            owner.invalidateControls();
            return;
        }
        if (y >= 77 && y < 122) {
            owner.select((int) (x - 24) / 144, owner.row);
            return;
        }
        if (y >= 449 && y < 501) { owner.togglePlay(); return; }
        if (owner.page == 0) {
            if (y >= 171 && y < 352) {
                int column = (int) (y - 171) / 65;
                if ((y - 171) % 65 >= 51) return;
                if (x < 211) owner.selectColumn(column);
                else if (in(x, 231, 298)) owner.adjust(column, -1);
                else if (in(x, 373, 440)) owner.adjust(column, 1);
            } else if (y >= 372 && y < 426) {
                if (x < 302) owner.toggleCell();
                else if (x >= 314) owner.audio.playPad(owner.lane);
            }
        } else if (owner.page == 1 && y >= 162 && y < 426) {
            int target = (int) (y - 162) / 66;
            if ((y - 162) % 66 >= 49) return;
            if (in(x, 197, 245)) owner.adjust(Pattern.chance(target), -5);
            else if (in(x, 314, 362)) owner.adjust(Pattern.chance(target), 5);
            else if (in(x, 400, 448)) owner.adjust(Pattern.span(target), -1);
            else if (x >= 537) owner.adjust(Pattern.span(target), 1);
        } else if (owner.page == 2) {
            if (y >= 169 && y < 283 && (y - 169) % 61 < 53) {
                int model = (int) (x - 24) / 192 + ((int) (y - 169) / 61) * 3;
                owner.pattern.setModel(owner.lane, model);
                owner.edited();
            } else if (y >= 313 && y < 368) {
                if (in(x, 155, 222)) owner.adjust(7, -5);
                else if (in(x, 325, 392)) owner.adjust(7, 5);
                else if (x >= 413) owner.audio.playPad(owner.lane);
            }
        }
    }

    private static boolean in(float value, int start, int end) { return value >= start && value < end; }
}
