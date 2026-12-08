package com.s3g.trkr;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.MotionEvent;

import static com.s3g.trkr.PanelView.*;

final class FxZoneField {
    private static final RectF FIELD = new RectF(24, 60, 706, 537);
    private static final int EDIT_X = 730, GRID_X = 842, NAV_Y = 15, NAV_W = 94, NAV_H = 42;
    private static final int COLUMN_X = 730, COLUMN_W = 206, KEY_TOP = 65, KEY_STRIDE = 28;
    private static final int WEIGHT_TOP = KEY_TOP + FxZones.COUNT * KEY_STRIDE, WEIGHT_BOTTOM = 256;
    private static final int GESTURE_TOP = 258, GESTURE_STRIDE = 55, GESTURE_HEIGHT = 48;
    private static final int REC_ROW = 0, LOOP_ROW = 1, CLEAR_ROW = 2, DIRECTION_ROW = 3, DRY_ROW = 4;
    private static final int WIDTH = 160, HEIGHT = 112, OUTLINE_POINTS = 96, SEAM_POINTS = 42;
    private static final int[] INKS = {0xffd6e2e3, 0xff78cef4, 0xffeeabc9, 0xffb6a6ff, 0xff83ddd2};
    private static final int[] FILLS = {0xff303b47, 0xff235572, 0xff72536e, 0xff49417b, 0xff32716e};
    private static final int TAP = 0, CURSOR = 1, SITE = 2, WEIGHT = 3;
    private final TrkrView view;
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final float[] point = new float[2], limits = new float[2];
    private final Path outline = new Path(), seams = new Path();
    private final int[] sites = new int[3 * FxZones.COUNT], pixels = new int[WIDTH * HEIGHT];
    private final float[] mapX = new float[pixels.length], mapY = new float[pixels.length], shade = new float[pixels.length];
    private final float[] weights = new float[FxZones.COUNT], siteX = new float[FxZones.COUNT], siteY = new float[FxZones.COUNT];
    private final Bitmap texture = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
    private final BitmapShader gradient = new BitmapShader(texture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    private boolean dirty = true, surfaceReady, editing, changed;
    private int pointer = -1, recordPointer = -1, gesture, selected;
    private float downX, downY, offsetX, offsetY;

    FxZoneField(TrkrView view) { this.view = view; }

    static int zoneInk(int zone) { return INKS[zone]; }

    void reset(TrkrActivity owner) {
        finish(owner, SystemClock.uptimeMillis(), true);
        editing = false;
    }

    private void prepareSurface() {
        for (int i = 0; i < OUTLINE_POINTS; ++i) {
            FxZoneSurface.outline((float) (i * (2 * Math.PI / OUTLINE_POINTS)), point);
            appendOutline(i == 0);
        }
        outline.close();
        for (int y = 0; y < HEIGHT; ++y) {
            for (int x = 0; x < WIDTH; ++x) {
                int index = y * WIDTH + x;
                float radius = Math.min(1, FxZoneSurface.fromSurface((x + .5f) / WIDTH, (y + .5f) / HEIGHT, point));
                mapX[index] = point[0] * FxZones.SIZE;
                mapY[index] = point[1] * FxZones.SIZE;
                shade[index] = 1 - .30f * radius * radius;
            }
        }
        Matrix matrix = new Matrix();
        matrix.setScale(FIELD.width() / WIDTH, FIELD.height() / HEIGHT);
        matrix.postTranslate(FIELD.left, FIELD.top);
        gradient.setLocalMatrix(matrix);
        surfaceReady = true;
    }

    private void appendOutline(boolean first) {
        float x = FIELD.left + FIELD.width() * point[0], y = FIELD.top + FIELD.height() * point[1];
        if (first) outline.moveTo(x, y);
        else outline.lineTo(x, y);
    }

    void draw(Canvas canvas, TrkrActivity owner) {
        if (!surfaceReady) prepareSurface();
        Pattern pattern = owner.song.shownPattern();
        int offset = Pattern.FX_ZONES + FxZones.FIELD;
        for (int i = 0; i < sites.length; ++i) {
            if (sites[i] != pattern.values[offset + i]) {
                sites[i] = pattern.values[offset + i];
                dirty = true;
            }
        }
        if (dirty) redraw();

        long now = SystemClock.uptimeMillis();
        view.text(canvas, "XY FX", 24, 43, 25, TEXT);
        boolean recording = owner.recordingFx(), playing = owner.playingFxLoop();
        boolean available = owner.hasFxLoop() && !recording;
        gestureAction(canvas, recording ? "Stop Rec" : "Rec", REC_ROW, false, editing ? DIM : COLORS[0]);
        if (recording) view.fill(canvas, COLUMN_X, gestureY(REC_ROW) + GESTURE_HEIGHT - 3, COLUMN_W, 3, COLORS[0]);
        gestureAction(canvas, playing ? "Pause" : "Loop", LOOP_ROW, playing, available ? TEXT : DIM);
        gestureAction(canvas, "Clear", CLEAR_ROW, false, available ? TEXT : DIM);
        gestureAction(canvas, owner.fxDirection().name(), DIRECTION_ROW, false, TEXT);
        gestureAction(canvas, "Dry", DRY_ROW, false, TEXT);
        int tenths = owner.fxGestureDuration(now) / 100;
        if (recording || owner.hasFxLoop())
            view.text(canvas, (tenths / 10) + "." + (tenths % 10) + " S", 105, 42, 12, recording ? COLORS[0] : DIM);
        view.deckAction(canvas, editing ? "Done" : "Edit", EDIT_X, NAV_Y, NAV_W, NAV_H, editing, TEXT);
        view.deckAction(canvas, "Grid", GRID_X, NAV_Y, NAV_W, NAV_H, false, TEXT);

        ink.setColor(Color.WHITE);
        ink.setShader(gradient);
        canvas.drawPath(outline, ink);
        ink.setShader(null);
        int clip = canvas.save();
        canvas.clipPath(outline);
        stroke(canvas, seams, 0x8c7e9499, 1.35f);
        canvas.restoreToCount(clip);
        stroke(canvas, outline, 0xff818f90, 1.6f);

        int cursor = owner.fxPointer(now);
        int cursorX = cursor < 0 ? sites[0] : FxGesture.x(cursor);
        int cursorY = cursor < 0 ? sites[1] : FxGesture.y(cursor);
        FxZones.weights(sites, 0, cursorX, cursorY, weights);
        for (int i = 0; i < FxZones.COUNT; ++i) if (!editing || selected != i) drawSite(canvas, i, false);
        if (editing) drawSite(canvas, selected, true);
        surface(cursorX / (float) FxZones.SIZE, cursorY / (float) FxZones.SIZE);
        drawPointer(canvas, point[0], point[1]);
        drawKey(canvas, pattern);
    }

    private void redraw() {
        seams.rewind();
        for (int i = 0; i < FxZones.COUNT; ++i) {
            surface(sites[3 * i] / (float) FxZones.SIZE, sites[3 * i + 1] / (float) FxZones.SIZE);
            siteX[i] = point[0];
            siteY[i] = point[1];
            for (int j = i + 1; j < FxZones.COUNT; ++j) addSeam(i, j);
        }
        for (int i = 0; i < pixels.length; ++i) {
            FxZones.weights(sites, 0, mapX[i], mapY[i], weights);
            float red = 0, green = 0, blue = 0;
            for (int zone = 0; zone < FxZones.COUNT; ++zone) {
                int r = Color.red(FILLS[zone]), g = Color.green(FILLS[zone]), b = Color.blue(FILLS[zone]);
                red += weights[zone] * r * r;
                green += weights[zone] * g * g;
                blue += weights[zone] * b * b;
            }
            pixels[i] = Color.rgb(Math.round(shade[i] * (float) Math.sqrt(red)),
                Math.round(shade[i] * (float) Math.sqrt(green)), Math.round(shade[i] * (float) Math.sqrt(blue)));
        }
        texture.setPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT);
        dirty = false;
    }

    // Trace each power-diagram edge in the same logical coordinates as the mix.
    private void addSeam(int first, int second) {
        float x = .001f * sites[3 * first], y = .001f * sites[3 * first + 1], bias = .001f * sites[3 * first + 2];
        float nx = .001f * sites[3 * second] - x, ny = .001f * sites[3 * second + 1] - y;
        float squared = nx * nx + ny * ny;
        if (squared < .000001f) return;
        float split = .5f + (bias - .001f * sites[3 * second + 2]) / (2 * squared);
        float mx = x + nx * split, my = y + ny * split;
        float length = (float) Math.sqrt(squared);
        float dx = -ny / length, dy = nx / length;
        limits[0] = -2;
        limits[1] = 2;
        if (!clipLine(-dx, mx) || !clipLine(dx, 1 - mx) || !clipLine(-dy, my) || !clipLine(dy, 1 - my)) return;
        float firstTerm = x * x + y * y - bias;
        for (int i = 0; i < FxZones.COUNT; ++i) {
            if (i == first || i == second) continue;
            float sx = .001f * sites[3 * i], sy = .001f * sites[3 * i + 1];
            float normalX = sx - x, normalY = sy - y;
            float rhs = .5f * (sx * sx + sy * sy - .001f * sites[3 * i + 2] - firstTerm) - normalX * mx - normalY * my;
            if (!clipLine(normalX * dx + normalY * dy, rhs)) return;
        }
        // Keep the Dry cell angular while the surrounding seams follow the surface.
        int segments = first == 0 ? 1 : SEAM_POINTS;
        for (int i = 0; i <= segments; ++i) {
            float t = limits[0] + (limits[1] - limits[0]) * i / segments;
            surface(clamp01(mx + dx * t), clamp01(my + dy * t));
            if (i == 0) seams.moveTo(point[0], point[1]);
            else seams.lineTo(point[0], point[1]);
        }
    }

    private boolean clipLine(float slope, float limit) {
        if (Math.abs(slope) < .000001f) return limit >= -1e-6f;
        if (slope > 0) limits[1] = Math.min(limits[1], limit / slope);
        else limits[0] = Math.max(limits[0], limit / slope);
        return limits[0] < limits[1];
    }

    private void drawSite(Canvas c, int site, boolean active) {
        float x = siteX[site], y = siteY[site];
        ink.setColor(0xff1a2427);
        c.drawCircle(x, y, active ? 12 : 8, ink);
        ink.setColor(INKS[site]);
        c.drawCircle(x, y, active ? 7 : 5, ink);
        if (!active) return;
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(1.5f);
        ink.setColor(0xffdff9ef);
        c.drawCircle(x, y, 15, ink);
        ink.setStyle(Paint.Style.FILL);
    }

    private void drawPointer(Canvas c, float x, float y) {
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(4);
        ink.setColor(0xc01a2427);
        c.drawCircle(x, y, 16, ink);
        ink.setStrokeWidth(2);
        ink.setColor(0xffeff6f4);
        c.drawCircle(x, y, 16, ink);
        ink.setStyle(Paint.Style.FILL);
    }

    private void drawKey(Canvas c, Pattern pattern) {
        for (int i = 0; i < FxZones.COUNT; ++i) {
            int key = KEY_TOP + KEY_STRIDE * i;
            if (editing && i == selected) view.fill(c, COLUMN_X, key, COLUMN_W, KEY_STRIDE - 2, PANEL);
            view.fill(c, COLUMN_X, key + 4, 3, KEY_STRIDE - 10, INKS[i]);
            view.text(c, FxZones.NAMES[i], COLUMN_X + 12, key + 18, 14, TEXT);
            int meterX = COLUMN_X + 107, meterWidth = COLUMN_W - 118;
            view.fill(c, meterX, key + 12, meterWidth, 3, LINE);
            view.fill(c, meterX, key + 12, Math.round(weights[i] * meterWidth), 3, INKS[i]);
        }
        if (!editing) return;
        int weight = pattern.fxZone(selected, 2);
        view.text(c, "WEIGHT  " + (weight > 0 ? "+" : "") + weight, COLUMN_X + 10, WEIGHT_TOP + 16, 14, TEXT);
        view.slider(c, COLUMN_X + 12, WEIGHT_TOP + 34, COLUMN_W - 24,
            .5f + weight / (2f * FxZones.MAX_BIAS), .5f, INKS[selected]);
    }

    private static int gestureY(int row) { return GESTURE_TOP + row * GESTURE_STRIDE; }

    private void gestureAction(Canvas c, String label, int row, boolean active, int color) {
        view.deckAction(c, label, COLUMN_X, gestureY(row), COLUMN_W, GESTURE_HEIGHT, active, color);
    }

    private void stroke(Canvas c, Path path, int color, float width) {
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(width);
        ink.setColor(color);
        c.drawPath(path, ink);
        ink.setStyle(Paint.Style.FILL);
    }

    private void surface(float x, float y) {
        FxZoneSurface.toSurface(x, y, point);
        point[0] = FIELD.left + FIELD.width() * point[0];
        point[1] = FIELD.top + FIELD.height() * point[1];
    }

    private float logical(float x, float y) {
        return FxZoneSurface.fromSurface((x - FIELD.left) / FIELD.width(), (y - FIELD.top) / FIELD.height(), point);
    }

    private static float clamp01(float value) { return Math.max(0, Math.min(1, value)); }

    boolean touch(MotionEvent event, TrkrActivity owner, float left, float top, float scale) {
        int action = event.getActionMasked();
        long time = event.getEventTime();
        if (action == MotionEvent.ACTION_CANCEL) {
            finish(owner, time, true);
            return true;
        }
        int index = action == MotionEvent.ACTION_MOVE ? event.findPointerIndex(pointer) : event.getActionIndex();
        if (index < 0) return true;
        float x = (event.getX(index) - left) / scale, y = (event.getY(index) - top) / scale;
        if (action == MotionEvent.ACTION_DOWN) {
            begin(owner, event.getPointerId(index), x, y, time);
        } else if (action == MotionEvent.ACTION_POINTER_DOWN && gesture == CURSOR && gestureRow(x, y) == REC_ROW) {
            recordPointer = event.getPointerId(index);
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (gesture == CURSOR && owner.recordingFx()) {
                for (int i = 0; i < event.getHistorySize(); ++i) {
                    logical((event.getHistoricalX(index, i) - left) / scale, (event.getHistoricalY(index, i) - top) / scale);
                    owner.recordFxTouch(Math.round(point[0] * FxZones.SIZE), Math.round(point[1] * FxZones.SIZE),
                        event.getHistoricalEventTime(i));
                }
            }
            drag(owner, x, y, time);
        } else if (action == MotionEvent.ACTION_POINTER_UP && event.getPointerId(index) == recordPointer) {
            recordPointer = -1;
            if (gestureRow(x, y) == REC_ROW) owner.toggleFxRecord(time);
        } else if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP)
                && event.getPointerId(index) == pointer) {
            boolean tap = gesture == TAP && Math.abs(x - downX) < 12 && Math.abs(y - downY) < 12;
            drag(owner, x, y, time);
            finish(owner, time, false);
            if (tap) tap(owner, x, y, time);
        }
        view.invalidate();
        return true;
    }

    private void begin(TrkrActivity owner, int id, float x, float y, long time) {
        finish(owner, time, true);
        downX = x;
        downY = y;
        pointer = id;
        gesture = TAP;
        if (logical(x, y) <= 1.001f) {
            if (!editing) {
                gesture = CURSOR;
                owner.beginFxTouch(time);
                drag(owner, x, y, time);
            } else if (!owner.song.active()) {
                int site = nearest(x, y);
                if (site < 0) return;
                selected = site;
                gesture = SITE;
                offsetX = owner.pattern.fxZone(site, 0) / (float) FxZones.SIZE - point[0];
                offsetY = owner.pattern.fxZone(site, 1) / (float) FxZones.SIZE - point[1];
                view.invalidate();
            }
        } else if (editing && !owner.song.active() && inColumn(x)
                && y >= WEIGHT_TOP && y < WEIGHT_BOTTOM) {
            gesture = WEIGHT;
            drag(owner, x, y, time);
        }
    }

    private int nearest(float x, float y) {
        int site = -1;
        float closest = 32 * 32;
        for (int i = 0; i < FxZones.COUNT; ++i) {
            float dx = x - siteX[i], dy = y - siteY[i];
            float distance = dx * dx + dy * dy;
            if (distance < closest) { closest = distance; site = i; }
        }
        return site;
    }

    private void drag(TrkrActivity owner, float x, float y, long time) {
        if (gesture == CURSOR) {
            logical(x, y);
            owner.moveFxTouch(Math.round(point[0] * FxZones.SIZE), Math.round(point[1] * FxZones.SIZE), time);
            return;
        }
        if (owner.song.active()) return;
        Pattern p = owner.pattern;
        if (gesture == SITE) {
            int oldX = p.fxZone(selected, 0), oldY = p.fxZone(selected, 1);
            logical(x, y);
            p.moveFxZone(selected, Math.round(clamp01(point[0] + offsetX) * FxZones.SIZE),
                Math.round(clamp01(point[1] + offsetY) * FxZones.SIZE));
            if (oldX == p.fxZone(selected, 0) && oldY == p.fxZone(selected, 1)) return;
        } else if (gesture == WEIGHT) {
            int weight = Math.round((2 * clamp01((x - COLUMN_X - 12) / (COLUMN_W - 24)) - 1) * FxZones.MAX_BIAS);
            if (weight == p.fxZone(selected, 2)) return;
            p.setFxZoneBias(selected, weight);
        } else return;
        changed = true;
        owner.mixChanged();
        view.invalidate();
    }

    private void finish(TrkrActivity owner, long time, boolean cancelled) {
        if (gesture == CURSOR) owner.endFxTouch(time, cancelled);
        if (changed) owner.saveWorkspace();
        pointer = recordPointer = -1;
        gesture = TAP;
        changed = false;
    }

    private static boolean inColumn(float x) { return x >= COLUMN_X && x < COLUMN_X + COLUMN_W; }

    private static int gestureRow(float x, float y) {
        if (!inColumn(x) || y < GESTURE_TOP || y >= gestureY(DRY_ROW + 1)) return -1;
        return (int) ((y - GESTURE_TOP) / GESTURE_STRIDE);
    }

    private void tap(TrkrActivity owner, float x, float y, long time) {
        int row = gestureRow(x, y);
        if (row == REC_ROW && !editing) owner.toggleFxRecord(time);
        else if (row == LOOP_ROW) owner.toggleFxLoop(time);
        else if (row == CLEAR_ROW) owner.clearFxLoop(time);
        else if (row == DIRECTION_ROW) owner.cycleFxDirection(time);
        else if (row == DRY_ROW) owner.dryFx(time);
        else if (y >= NAV_Y && y < NAV_Y + NAV_H) {
            if (x >= GRID_X && x < GRID_X + NAV_W) owner.showFxZones(false);
            else if (x >= EDIT_X && x < EDIT_X + NAV_W && !owner.song.active()) {
                owner.cancelFxRecording();
                editing = !editing;
            }
        } else if (editing && inColumn(x) && y >= KEY_TOP && y < WEIGHT_TOP) {
            selected = (int) ((y - KEY_TOP) / KEY_STRIDE);
        }
        view.invalidate();
    }
}
