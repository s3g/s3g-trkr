package com.s3g.trkr;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;

import static com.s3g.trkr.PanelView.*;

/** Geometry view of the selected sheet’s recorded visits. */
final class PathSurface {
    private static final float CX = 280, CY = 273, INNER = 78, RING_STEP = 55;
    private static final int INFO = 560, ROTATE_Y = 463, ROTATE_HEIGHT = 52;
    private final TrkrView panel;
    private final TrkrActivity owner;
    private final int[] visits = new int[Pattern.POINTS];
    private final float[] geometryX = new float[Pattern.POINTS], geometryY = new float[Pattern.POINTS];
    private final boolean[] geometryHits = new boolean[Pattern.POINTS];
    private final Path polygon = new Path();
    private int selected = -1, selectedLane = -1, selectedPlane = -1;
    private Pattern current;
    private long lastTap;
    private int lastVisit = -1, lastLane = -1;

    PathSurface(TrkrView panel, TrkrActivity owner) {
        this.panel = panel;
        this.owner = owner;
    }

    boolean readOnly() { return owner.song.active(); }

    void drawGeometry(Canvas c) {
        Pattern pattern = owner.song.shownPattern();
        int plane = owner.activeSheet();
        int lane = owner.group;
        panel.deckAction(c, "Back", WIDE_BACK, WIDE_HEAD_TOP, WIDE_RIGHT - WIDE_BACK, WIDE_HEAD_HEIGHT, false, TEXT);
        panel.text(c, "GEOMETRY", INFO, 55, 19, TEXT);
        panel.fill(c, INFO, 78, WIDE_RIGHT - INFO, 1, LINE);
        panel.text(c, "BANK " + TrkrBanks.letter(owner.banks.selected) + "  /  " + owner.planeName(plane, lane),
            INFO, 119, 16, TEXT);
        int visitCount = pattern.activeVisits(plane, lane, visits);
        panel.text(c, "LANE " + Pattern.PADS[lane], INFO, 176, 17, COLORS[lane]);
        panel.text(c, visitCount + (visitCount == 1 ? " VISIT" : " VISITS"), INFO + 114, 176, 15, TEXT);
        panel.fill(c, INFO, 185, WIDE_RIGHT - INFO, 1, LINE);
        panel.fill(c, INFO, 184, 22, 2, COLORS[lane]);
        if (plane == 0 && !readOnly())
            panel.ruledAction(c, "Rotate hits", INFO, ROTATE_Y, WIDE_RIGHT - INFO, ROTATE_HEIGHT, false);
        for (int g = Pattern.GROUPS - 1; g >= 0; --g) {
            float radius = INNER + RING_STEP * g;
            boolean focused = g == lane;
            panel.paint.setColor(focused ? PLOT_REFERENCE : LINE);
            panel.paint.setStrokeWidth(focused ? .85f : .65f);
            panel.paint.setStyle(Paint.Style.STROKE);
            c.drawCircle(CX, CY, radius, panel.paint);
            panel.paint.setStyle(Paint.Style.FILL);
            panel.text(c, Pattern.PADS[g], CX - 4, CY - radius - 8, 13, COLORS[g]);
            int count = pattern.activeVisits(plane, g, visits), currentVisit = playing(plane, g);
            polygon.rewind();
            int vertices = 0;
            for (int i = 0; i < count; ++i) {
                double angle = 2 * Math.PI * i / count;
                float x = CX + (float) Math.sin(angle) * radius, y = CY - (float) Math.cos(angle) * radius;
                int cell = pattern.clipCell(pattern.pathCell(plane, g, visits[i]));
                boolean hit = plane != 0 || pattern.triggerHit(g, cell);
                geometryX[i] = x;
                geometryY[i] = y;
                geometryHits[i] = hit;
                if (hit) {
                    if (vertices++ == 0) polygon.moveTo(x, y);
                    else polygon.lineTo(x, y);
                }
            }
            if (vertices >= 2) {
                if (vertices >= 3) polygon.close();
                panel.paint.setColor((COLORS[g] & 0x00ffffff) | (focused ? 0xff000000 : 0xb0000000));
                panel.paint.setStrokeWidth(focused ? 1.25f : .85f);
                panel.paint.setStyle(Paint.Style.STROKE);
                c.drawPath(polygon, panel.paint);
                panel.paint.setStyle(Paint.Style.FILL);
            }
            for (int i = 0; i < count; ++i) {
                float x = geometryX[i], y = geometryY[i];
                boolean sounding = geometryHits[i];
                float bead = count <= 48 ? 3.2f : count <= 100 ? 2.5f : 1.8f;
                if (!sounding) {
                    panel.paint.setColor(BACK);
                    c.drawCircle(x, y, bead, panel.paint);
                    panel.paint.setStyle(Paint.Style.STROKE);
                    panel.paint.setStrokeWidth(.9f);
                }
                panel.paint.setColor(focused ? COLORS[g] : (COLORS[g] & 0x00ffffff) | 0xc0000000);
                c.drawCircle(x, y, bead, panel.paint);
                panel.paint.setStyle(Paint.Style.FILL);
                if (i == currentVisit && owner.audio.playing) {
                    panel.paint.setColor(TEXT);
                    panel.paint.setStyle(Paint.Style.STROKE);
                    panel.paint.setStrokeWidth(1.4f);
                    c.drawCircle(x, y, bead + 3, panel.paint);
                    panel.paint.setStyle(Paint.Style.FILL);
                }
                if (focused && selectedLane == g && selectedPlane == plane && visits[i] == selected && current == pattern)
                    panel.fill(c, x - 3, y + 8, 6, 2, HIT);
            }
        }
        if (lane == selectedLane && plane == selectedPlane && selected >= 0 && current == pattern && selected < pattern.length(plane, lane)) {
            int cell = pattern.clipCell(pattern.pathCell(plane, lane, selected));
            panel.text(c, "VISIT", INFO, 218, 12, DIM);
            panel.text(c, "CELL", INFO + 114, 218, 12, DIM);
            panel.text(c, Integer.toString(selected + 1), INFO, 241, 17, TEXT);
            panel.text(c, (cell % Pattern.COLS + 1) + "," + (cell / Pattern.COLS + 1), INFO + 114, 241, 17, TEXT);
        }
    }

    boolean touchGeometry(MotionEvent event) {
        if (event.getActionMasked() != MotionEvent.ACTION_UP) return true;
        float x = logicalX(event), y = logicalY(event);
        if (panel.isPanelBack(x, y)) { owner.selectSurface(TrkrActivity.GRID); return true; }
        if (x >= INFO && x < WIDE_RIGHT && y >= ROTATE_Y && y < ROTATE_Y + ROTATE_HEIGHT && owner.activeSheet() == 0 && !readOnly()) {
            if (owner.pathFill.rotateHits(owner.pattern, owner.group)) owner.edited();
            return true;
        }
        float radius = (float) Math.hypot(x - CX, y - CY);
        int target = Math.round((radius - INNER) / RING_STEP);
        if (target < 0 || target >= Pattern.GROUPS || Math.abs(radius - (INNER + RING_STEP * target)) > RING_STEP / 2) return true;
        owner.selectHead(target);
        Pattern pattern = owner.song.shownPattern();
        int count = pattern.activeVisits(owner.activeSheet(), target, visits);
        if (count == 0) return true;
        double angle = Math.atan2(x - CX, CY - y);
        int slot = Math.floorMod((int) Math.round(angle * count / (2 * Math.PI)), count);
        boolean sameSheet = current == pattern && selectedPlane == owner.activeSheet();
        selectedLane = target;
        selectedPlane = owner.activeSheet();
        selected = visits[slot];
        current = pattern;
        int cell = pattern.clipCell(pattern.pathCell(owner.activeSheet(), target, selected));
        if (!readOnly()) owner.selectPathVisit(owner.activeSheet(), target, selected);
        boolean twice = sameSheet && lastLane == target && lastVisit == selected && event.getEventTime() - lastTap < 320;
        lastLane = target;
        lastVisit = selected;
        lastTap = event.getEventTime();
        if (twice && owner.activeSheet() == 0 && !readOnly() && !pattern.locked(0, cell)) {
            pattern.toggleTriggerHit(target, cell);
            owner.edited();
        }
        owner.invalidateControls();
        return true;
    }

    private int playing(int plane, int g) { return (int) (owner.readout[Pattern.displayVisits(plane)] >>> (g * 8)) & 255; }
    private float logicalX(MotionEvent e) { return (e.getX() - panel.x0) / panel.scale; }
    private float logicalY(MotionEvent e) { return (e.getY() - panel.y0) / panel.scale; }
}
