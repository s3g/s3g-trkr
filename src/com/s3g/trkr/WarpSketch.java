package com.s3g.trkr;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import static com.s3g.trkr.SongWarps.DRAW_ONE;
import static com.s3g.trkr.SongWarps.DRAW_SEGMENTS;
import static com.s3g.trkr.PanelView.*;

/** Draw one local transform. The editor commits its timing points together on release. */
final class WarpSketch {
    static final int LEFT = 44, RIGHT = 916, TOP = 145, BOTTOM = 425;
    private static final int PASS_Y = 88, PASS_H = 47, ACTION_Y = 464, ACTION_H = 48;
    private final TrkrView panel;
    private final SongDesk desk;
    private final Path trace = new Path();
    private final int[] points = new int[DRAW_SEGMENTS + 1];
    private SongWarps draft;
    private int pointer = -1, pass, lastIndex, lastValue;
    private boolean ignoreUntilUp;

    WarpSketch(TrkrView panel, SongDesk desk) {
        this.panel = panel;
        this.desk = desk;
    }

    boolean drawing() { return pointer >= 0 || ignoreUntilUp; }

    void cancel() { pointer = -1; draft = null; ignoreUntilUp = false; }

    void draw(Canvas c) {
        SongWarps shape = desk.library.warpDraft;
        int selected = desk.warpPass;
        boolean preview = pointer >= 0 && draft == shape && pass == selected;
        for (int i = 0; i < SongWarps.PASSES; i++)
            panel.warpPassTab(c, shape, i, selected, wideColumnX(i, 4), wideColumnWidth(i, 4),
                PASS_Y + 29, PASS_Y + PASS_H);
        for (int i = 1; i <= SongWarps.POINTS; i++) {
            panel.fill(c, xAt(i * DRAW_SEGMENTS / 4), TOP, 1, BOTTOM - TOP, PLOT_GUIDE);
            panel.fill(c, LEFT, yAt(i * 25), RIGHT - LEFT, 1, PLOT_GUIDE);
        }
        panel.fill(c, LEFT, BOTTOM, RIGHT - LEFT, 1, LINE);
        panel.paint.setColor(PLOT_REFERENCE);
        panel.paint.setStrokeWidth(.8f);
        c.drawLine(LEFT, BOTTOM, RIGHT, TOP, panel.paint);
        trace.rewind();
        trace.moveTo(LEFT, BOTTOM);
        int steps = preview || shape.value(selected, SongWarps.TYPE) == SongWarps.DRAWN ? DRAW_SEGMENTS : 256;
        for (int i = 1; i < steps; ++i) {
            float phase = (float)i / steps;
            float value = preview ? 100f * points[i] / DRAW_ONE : (float)(100 * shape.localShape(selected, phase));
            trace.lineTo(LEFT + (RIGHT - LEFT) * phase, yAt(value));
        }
        trace.lineTo(RIGHT, TOP);
        panel.paint.setColor(HIT);
        panel.paint.setStyle(Paint.Style.STROKE);
        panel.paint.setStrokeWidth(1.35f);
        c.drawPath(trace, panel.paint);
        panel.paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < SongWarps.POINTS; i++) {
            int index = (i + 1) * DRAW_SEGMENTS / 4;
            int value = preview ? Math.round(points[index] * 100f / DRAW_ONE) : (int)Math.round(100 * shape.localShape(selected, (i + 1) / 4.));
            int x = xAt(index);
            panel.paint.setColor(HIT);
            c.drawCircle(x, yAt(value), 3, panel.paint);
            String phaseLabel = (i + 1) * 25 + "%";
            panel.paint.setTextSize(13);
            panel.text(c, phaseLabel, x - 6 - panel.paint.measureText(phaseLabel), BOTTOM + 25, 13, DIM);
            panel.text(c, "→ " + value + "%", x, BOTTOM + 25, 14, TEXT);
        }
        panel.text(c, shape.shortCycle(), LEFT, BOTTOM + 27, 14, DIM);
        panel.toggleFace(c, "Audition draft", wideColumnX(0, 3), ACTION_Y, wideColumnWidth(0, 3), ACTION_H,
                desk.auditioningWarp(), HIT);
        panel.deckAction(c, "Library", wideColumnX(1, 3), ACTION_Y, wideColumnWidth(1, 3), ACTION_H, false, TEXT);
        panel.deckAction(c, "Save warp", wideColumnX(2, 3), ACTION_Y, wideColumnWidth(2, 3), ACTION_H, false, TEXT);
    }

    private static int xAt(int index) { return LEFT + (RIGHT - LEFT) * index / DRAW_SEGMENTS; }
    private static float yAt(float percent) { return BOTTOM - (BOTTOM - TOP) * percent * .01f; }
    private float x(float px) { return (px - panel.x0) / panel.scale; }
    private float y(float py) { return (py - panel.y0) / panel.scale; }

    boolean touch(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN) {
            cancel();
            ignoreUntilUp = action == MotionEvent.ACTION_POINTER_DOWN;
            panel.invalidate();
            return true;
        }
        if (ignoreUntilUp && action != MotionEvent.ACTION_DOWN) {
            if (action == MotionEvent.ACTION_UP) cancel();
            return true;
        }
        float x = x(event.getX()), y = y(event.getY());
        if (action == MotionEvent.ACTION_DOWN) {
            cancel();
            if (x < LEFT || x > RIGHT || y < TOP || y > BOTTOM || desk.busy()) return true;
            draft = desk.library.warpDraft;
            pass = desk.warpPass;
            pointer = event.getPointerId(0);
            for (int i = 0; i <= DRAW_SEGMENTS; ++i)
                points[i] = (int)Math.round(DRAW_ONE * draft.localShape(pass, (double)i / DRAW_SEGMENTS));
            lastIndex = indexAt(x);
            lastValue = points[lastIndex];
            sample(x, y);
            panel.postInvalidateOnAnimation();
            return true;
        }
        if (pointer >= 0) {
            if (pointer != event.getPointerId(0) || draft != desk.library.warpDraft || pass != desk.warpPass || desk.active() || desk.busy()) {
                cancel();
                return true;
            }
            for (int h = 0; h < event.getHistorySize(); h++) sample(x(event.getHistoricalX(h)), y(event.getHistoricalY(h)));
            sample(x, y);
            if (action == MotionEvent.ACTION_UP) {
                draft.setStroke(pass, points);
                desk.saveWarpDraft();
                cancel();
            }
            panel.postInvalidateOnAnimation();
            return true;
        }
        if (action == MotionEvent.ACTION_UP && !desk.busy()) {
            int col = wideColumnAt(x, 4);
            if (y >= PASS_Y && y < PASS_Y + PASS_H && col >= 0) desk.warpPass = col;
            if (y >= ACTION_Y && y < ACTION_Y + ACTION_H) {
                switch (wideColumnAt(x, 3)) {
                    case 0: desk.toggleWarpAudition(); break;
                    case 1: desk.openWarpLibrary(); break;
                    case 2: desk.saveWarp(); break;
                }
            }
            panel.invalidate();
        }
        return true;
    }

    private static int indexAt(float x) {
        return Math.max(0, Math.min(DRAW_SEGMENTS, Math.round((x - LEFT) * DRAW_SEGMENTS / (RIGHT - LEFT))));
    }

    private void sample(float x, float y) {
        int index = indexAt(x);
        int value = Math.max(0, Math.min(DRAW_ONE, Math.round((BOTTOM - y) * DRAW_ONE / (BOTTOM - TOP))));
        if (index == 0) value = 0;
        if (index == DRAW_SEGMENTS) value = DRAW_ONE;
        if (index == lastIndex) {
            points[index] = value;
        } else {
            int direction = Integer.signum(index - lastIndex);
            for (int i = lastIndex + direction; i != index + direction; i += direction)
                points[i] = lastValue + Math.round((float)(value - lastValue) * (i - lastIndex) / (index - lastIndex));
        }
        // Push adjacent times only as far as needed to keep the sequence chronological.
        for (int i = index - 1; i >= 0 && points[i] > points[i + 1]; --i) points[i] = points[i + 1];
        for (int i = index + 1; i <= DRAW_SEGMENTS && points[i] < points[i - 1]; ++i) points[i] = points[i - 1];
        lastIndex = index;
        lastValue = value;
    }
}
