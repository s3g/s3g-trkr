package com.s3g.trkr;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

final class TrkrView extends View {
    static final int BACK = 0xff131614;
    private static final int PANEL = 0xff1d231e, LINE = 0xff3a453b, DIM = 0xffa4b1a5;
    private static final int TEXT = 0xffeaf0e5, HIT = 0xffd8f1a6, COLLISION = 0xff53683a;
    private static final int[] COLORS = {0xffabebc1, 0xfff5b181, 0xffbfc9f5, 0xffefd980};
    private static final String[] PAGES = {"HEAD", "GRID", "TABLE", "SOUND"};
    private static final String[] RATES = {"½×", "1×", "2×"};
    private final TrkrActivity owner;
    private final boolean upper;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] path = new int[Pattern.POINTS];
    private final long[] time = new long[Pattern.POINTS];
    private final long[] collided = new long[Pattern.CELLS];
    private final String[] labels = new String[Pattern.CELLS];
    private int capturePlane, captureGroup, count, capturePointer = -1;
    private int lastPlane = -1, lastGroup = -1, lastEdit = -1, lastCollisionPlane = -1;
    private int previousMask;
    private boolean captureJump;
    private float scale, x0, y0, previousX, previousY;
    private long previousTime;
    private int lastBpm, lastBeat = -1, lastBuffer, lastRate, lastXruns, lastP99;
    private String status = "", meter = "";

    TrkrView(Context context, TrkrActivity owner, boolean upper) {
        super(context);
        this.owner = owner;
        this.upper = upper;
        paint.setTypeface(Typeface.create("monospace", Typeface.NORMAL));
        setBackgroundColor(BACK);
        setContentDescription(upper ? "TRKR four-plane value grid" : "TRKR head, table and sound controls");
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
        Pattern pattern = owner.pattern;
        TrkrAudio audio = owner.audio;
        text(c, "s3g TRKR", 24, 41, 32, TEXT);
        int beat = (int) ((owner.readout[0] & 0xffffffffL) + Pattern.PPQN - 1) / Pattern.PPQN;
        if (beat != lastBeat || lastBpm != pattern.tempo()) {
            lastBeat = beat;
            lastBpm = pattern.tempo();
            status = lastBpm + " BPM   BEAT " + Math.max(1, beat);
        }
        text(c, status, 725, 38, 18, DIM);
        for (int i = 0; i < Pattern.PLANES; i++) {
            String label = i == 0 && pattern.group(owner.group, 4) == 1 ? "SPEED" : Pattern.ROLES[i];
            button(c, label, 24 + 230 * i, 54, 222, 42, p == i);
        }
        drawGrid(c, 56, 122, 880, 351, true);
        for (int g = 0; g < Pattern.GROUPS; ++g) {
            float x = 56 + g * 220;
            text(c, Pattern.PADS[g], x, 500, 17, COLORS[g]);
            int hit = 1 + 3 * Pattern.PLANES + g;
            if (owner.readout[hit] != 0) fill(c, x + 18, 485, 5, 17, COLORS[g]);
            text(c, Pattern.MODELS[pattern.group(g, 0)], x + 31, 500, 16, TEXT);
        }
        if (lastBuffer != audio.bufferFrames || lastRate != audio.rate
            || lastXruns != audio.underruns || lastP99 != audio.p99Micros) {
            lastBuffer = audio.bufferFrames;
            lastRate = audio.rate;
            lastXruns = audio.underruns;
            lastP99 = audio.p99Micros;
            meter = lastRate + " Hz   " + lastBuffer + "f   XRUN " + lastXruns + "   P99 ≤" + lastP99 + "µs";
        }
        text(c, audio.error.isEmpty() ? meter : audio.error, 56, 525, 13,
            audio.error.isEmpty() && lastXruns == 0 ? DIM : COLORS[1]);
        if (count > 0 && capturePointer != -1) text(c, "RECORD " + count, 728, 525, 14, HIT);
        else if (owner.jumpArmed) text(c, "JUMP · TAP CELL", 728, 525, 14, HIT);
    }

    private int position(int p, int g) {
        return owner.readout[0] == 0 ? owner.pattern.pathCell(p, g, 0)
            : (int) (owner.readout[1 + 3 * p] >>> (g * 5)) & 31;
    }

    private void drawGrid(Canvas c, int x, int y, int width, int height, boolean axes) {
        int p = owner.plane, selected = owner.group;
        Pattern pattern = owner.pattern;
        if (lastPlane != p || lastGroup != selected || lastEdit != owner.editVersion) {
            lastPlane = p;
            lastGroup = selected;
            lastEdit = owner.editVersion;
            for (int cell = 0; cell < labels.length; ++cell) labels[cell] = pattern.label(p, cell, selected);
        }
        int mask = (int) owner.readout[2 + 3 * p];
        int reverse = (int) owner.readout[3 + 3 * p];
        long now = SystemClock.uptimeMillis();
        if (lastCollisionPlane != p) {
            lastCollisionPlane = p;
            previousMask = 0;
        }
        float cw = width / (float) Pattern.COLS, ch = height / (float) Pattern.ROWS;
        for (int cell = 0; cell < Pattern.CELLS; ++cell) {
            int col = cell % Pattern.COLS, row = cell / Pattern.COLS;
            float left = x + col * cw, top = y + row * ch;
            boolean collision = (mask & (1 << cell)) != 0;
            if (collision && (previousMask & (1 << cell)) == 0) collided[cell] = now;
            fill(c, left, top, cw - 1, ch - 1, collision ? COLLISION : PANEL);
            if (collision) {
                float t = ValueAnimator.areAnimatorsEnabled() ? Math.min(1f, (now - collided[cell]) / 155f) : 1f;
                float widthBend = 2f + (1f - t) * 8f;
                box(c, left + 2, top + widthBend, cw - 5, ch - 1 - 2 * widthBend, HIT, 2);
            }
        }
        previousMask = mask;
        for (int g = 0; g < Pattern.GROUPS; ++g) {
            boolean capturing = capturePointer != -1 && capturePlane == p && captureGroup == g && !captureJump;
            int n = capturing ? count : pattern.length(p, g);
            paint.setColor(COLORS[g]);
            paint.setAlpha(g == selected ? 175 : 98);
            paint.setStrokeWidth(g == selected ? 2.1f : 1.2f);
            for (int i = 1; i < n; ++i) {
                int a = capturing ? path[i - 1] : pattern.pathCell(p, g, i - 1);
                int b = capturing ? path[i] : pattern.pathCell(p, g, i);
                float shift = .12f + .04f * g;
                c.drawLine(x + (a % Pattern.COLS + shift) * cw, y + (a / Pattern.COLS + .80f) * ch,
                    x + (b % Pattern.COLS + shift) * cw, y + (b / Pattern.COLS + .80f) * ch, paint);
            }
            paint.setAlpha(255);
        }
        for (int cell = 0; cell < Pattern.CELLS; ++cell) {
            int col = cell % Pattern.COLS, row = cell / Pattern.COLS;
            float left = x + col * cw, top = y + row * ch;
            centered(c, labels[cell], left, top + ch * .55f, cw, axes ? 27 : 21, TEXT);
            if (cell == owner.cell) box(c, left + 1, top + 1, cw - 3, ch - 3, TEXT, 1.5f);
            if (pattern.locked(p, cell)) fill(c, left + cw - 9, top + 6, 3, 7, DIM);
            for (int g = 0; g < Pattern.GROUPS; ++g) {
                if (position(p, g) != cell) continue;
                float tag = left + 7 + g * 16;
                box(c, tag, top + 4, 14, 15, COLORS[g], g == selected ? 1.6f : 1);
                centered(c, Pattern.PADS[g], tag, top + 16, 14, 11, COLORS[g]);
                if ((reverse & (1 << g)) != 0) fill(c, tag, top + 19, 6, 1, COLORS[g]);
            }
        }
        if (!axes) return;
        for (int i = 0; i < Pattern.COLS; ++i)
            centered(c, String.valueOf((char) ('A' + i)), x + i * cw, 114, cw, 14, DIM);
        for (int i = 0; i < Pattern.ROWS; ++i)
            text(c, Integer.toString(i + 1), 27, y + (i + .56f) * ch, 16, DIM);
    }

    private void drawLower(Canvas c) {
        for (int i = 0; i < PAGES.length; ++i) {
            button(c, PAGES[i], 24 + i * 145, 16, 137, 44, owner.page == i);
            button(c, Pattern.PADS[i], 24 + i * 145, 66, 137, 48, owner.group == i);
        }
        Pattern p = owner.pattern;
        int plane = owner.plane, g = owner.group;
        switch (owner.page) {
            case 0:
                text(c, Pattern.PADS[g] + "  /  " + Pattern.ROLES[plane], 24, 153, 24, COLORS[g]);
                int size = p.length(plane, g);
                text(c, size == 1 ? "PINNED" : size + " CELLS", 425, 152, 17, DIM);
                button(c, p.warp ? "WARP" : "SNAP", 24, 178, 175, 58, false);
                button(c, p.bars + (p.bars == 1 ? " BAR" : " BARS"), 220, 178, 175, 58, false);
                button(c, "RATE " + RATES[p.rate(plane, g)], 416, 178, 175, 58, false);
                button(c, p.bounce(plane) ? "BOUNCE" : "CROSS", 24, 251, 175, 58, p.bounce(plane));
                button(c, "JUMP", 220, 251, 175, 58, owner.jumpArmed);
                button(c, "PLAY HIT", 416, 251, 175, 58, false);
                button(c, "−", 24, 334, 83, 54, false);
                centered(c, p.tempo() + " BPM", 113, 368, 182, 20, TEXT);
                button(c, "+", 302, 334, 83, 54, false);
                button(c, "REWIND", 416, 334, 175, 54, false);
                text(c, "SELECT PLANE   L1 + STICK EDIT   R2 JUMP", 24, 429, 13, DIM);
                break;
            case 1:
                text(c, Pattern.ROLES[plane] + "  /  " + (p.warp ? "WARP" : "SNAP"), 24, 142, 17, COLORS[g]);
                drawGrid(c, 24, 153, 567, 302, false);
                break;
            case 2:
                text(c, Pattern.ROLES[plane] + "  " + coordinate(owner.cell), 24, 149, 22, COLORS[g]);
                button(c, "−", 24, 172, 83, 54, false);
                centered(c, p.label(plane, owner.cell, g), 114, 208, 156, 23, TEXT);
                button(c, "+", 276, 172, 83, 54, false);
                button(c, "LOCK CELL", 391, 172, 200, 54, p.locked(plane, owner.cell));
                String fill = plane == 0 ? "FILL SCALE" : "FILL VALUES";
                button(c, fill, 24, 244, 175, 52, false);
                button(c, "SHUFFLE", 220, 244, 175, 52, false);
                button(c, "EUCLID", 416, 244, 175, 52, false);
                button(c, "PULSES " + p.pulses, 24, 313, 175, 51, false);
                if (plane == 0) {
                    button(c, "CYCLE " + Pattern.SCALES[p.scale], 220, 313, 175, 51, false);
                    button(c, "ROOT " + Pattern.NOTES[p.root], 416, 313, 175, 51, false);
                    button(c, p.noteNumbers ? "MIDI NUMBERS" : "NOTE NAMES", 24, 385, 175, 51, false);
                }
                break;
            default:
                int model = p.group(g, 0);
                button(c, Pattern.MODELS[model], 24, 135, 273, 54, false);
                button(c, "OUT " + Pattern.OUTPUTS[p.group(g, 2) - 1], 316, 135, 275, 54, false);
                button(c, "LEVEL " + p.group(g, 1), 24, 204, 175, 52, false);
                button(c, "MIDI CH " + (p.group(g, 3) + 1), 220, 204, 175, 52, false);
                button(c, p.group(g, 4) == 0 ? "PITCH" : "SPEED", 416, 204, 175, 52, false);
                button(c, "LOAD WAV", 24, 275, 175, 52, false);
                button(c, "MIDI PORT", 220, 275, 175, 52, false);
                if (model == 7) button(c, "SLICES " + p.group(g, 5), 416, 275, 175, 52, false);
                text(c, crop(owner.sampleName[g].isEmpty() ? "NO WAV" : owner.sampleName[g], 43),
                    24, 370, 17, TEXT);
                text(c, crop(owner.audio.midi.name, 43), 24, 402, 17, DIM);
                break;
        }
        button(c, owner.audio.playing ? "PAUSE" : "PLAY", 24, 475, 567, 48, true);
    }

    private static String crop(String text, int length) {
        return text.length() <= length ? text : text.substring(0, length - 1) + "…";
    }

    private static String coordinate(int cell) {
        return "" + (char) ('A' + cell % Pattern.COLS) + (cell / Pattern.COLS + 1);
    }

    private int atGrid(float x, float y) {
        float left = upper ? 56 : 24, top = upper ? 122 : 153;
        float width = upper ? 880 : 567, height = upper ? 351 : 302;
        if (x < left || y < top || x >= left + width || y >= top + height) return -1;
        return (int) ((y - top) * Pattern.ROWS / height) * Pattern.COLS
            + (int) ((x - left) * Pattern.COLS / width);
    }

    private void addPoint(float x, float y, long now) {
        int cell = atGrid(x, y);
        if (cell < 0 || count >= path.length || (count > 0 && path[count - 1] == cell)) return;
        path[count] = cell;
        time[count++] = now;
        owner.cell = cell;
    }

    private void follow(float screenX, float screenY, long now) {
        float x = (screenX - x0) / scale, y = (screenY - y0) / scale;
        int segments = Math.max(1, Math.min(48,
            (int) Math.ceil(Math.max(Math.abs(x - previousX), Math.abs(y - previousY)) / 18)));
        for (int step = 1; step <= segments; ++step) {
            float f = step / (float) segments;
            addPoint(previousX + (x - previousX) * f, previousY + (y - previousY) * f,
                previousTime + (now - previousTime) * step / segments);
        }
        previousX = x;
        previousY = y;
        previousTime = now;
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (scale <= 0) return true;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
            if ((upper || owner.page == 1) && atGrid(x, y) >= 0) {
                count = 0;
                capturePointer = event.getPointerId(0);
                capturePlane = owner.plane;
                captureGroup = owner.group;
                captureJump = owner.jumpArmed;
                previousX = x;
                previousY = y;
                previousTime = event.getEventTime();
                addPoint(x, y, previousTime);
                invalidate();
            }
        } else if (action == MotionEvent.ACTION_CANCEL) {
            capturePointer = -1;
            count = 0;
            invalidate();
        } else if (capturePointer != -1) {
            int pointer = event.findPointerIndex(capturePointer);
            if (pointer < 0) return true;
            if (action == MotionEvent.ACTION_MOVE && !captureJump) {
                for (int h = 0; h < event.getHistorySize(); ++h)
                    follow(event.getHistoricalX(pointer, h), event.getHistoricalY(pointer, h), event.getHistoricalEventTime(h));
                follow(event.getX(pointer), event.getY(pointer), event.getEventTime());
                invalidate();
            } else if (action == MotionEvent.ACTION_UP
                || (action == MotionEvent.ACTION_POINTER_UP && event.getActionIndex() == pointer)) {
                if (!captureJump) follow(event.getX(pointer), event.getY(pointer), event.getEventTime());
                capturePointer = -1;
                if (captureJump) {
                    owner.jumpArmed = false;
                    owner.audio.jump(capturePlane, captureGroup, path[0]);
                    if (capturePlane == 0 && !owner.audio.playing) owner.audio.playPad(captureGroup);
                    owner.invalidateControls();
                } else {
                    owner.pattern.record(capturePlane, captureGroup, path, time, count, event.getEventTime());
                    owner.edited();
                    if (count == 1 && capturePlane == 0) owner.audio.playPad(captureGroup);
                }
                count = 0;
            }
        } else if (action == MotionEvent.ACTION_UP) {
            performClick();
            float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
            if (upper) {
                if (x >= 24 && x < 936 && y >= 54 && y < 96) owner.selectPlane((int) (x - 24) / 230);
            } else tapLower(x, y);
        }
        return true;
    }

    private void tapLower(float x, float y) {
        if (x < 24 || x >= 591) return;
        if (y >= 16 && y < 60) {
            owner.page = (int) (x - 24) / 145;
            owner.invalidateControls();
            return;
        }
        if (y >= 66 && y < 114) {
            owner.group = (int) (x - 24) / 145;
            owner.invalidateControls();
            return;
        }
        if (y >= 475 && y < 523) { owner.togglePlay(); return; }
        Pattern p = owner.pattern;
        int plane = owner.plane, g = owner.group;
        if (owner.page == 0) {
            if (y >= 178 && y < 236) {
                if (x < 199) p.warp = !p.warp;
                else if (x >= 220 && x < 395) p.bars = p.bars == 4 ? 1 : p.bars * 2;
                else if (x >= 416) p.cycleRate(plane, g);
                else return;
            } else if (y >= 251 && y < 309) {
                if (x < 199) p.toggleBounce(plane);
                else if (x >= 220 && x < 395) { owner.jumpArmed = !owner.jumpArmed; owner.invalidateControls(); return; }
                else if (x >= 416) { owner.audio.playPad(g); return; }
                else return;
            } else if (y >= 334 && y < 388) {
                if (x < 107) p.setTempo(p.tempo() - 1);
                else if (x >= 302 && x < 385) p.setTempo(p.tempo() + 1);
                else if (x >= 416) { owner.audio.rewind(); return; }
                else return;
            } else return;
        } else if (owner.page == 2) {
            if (y >= 172 && y < 226) {
                if (x < 107) { owner.adjust(-1); return; }
                if (x >= 276 && x < 359) { owner.adjust(1); return; }
                if (x >= 391) p.toggleLock(plane, owner.cell);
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
                } else if (plane == 0 && x >= 220 && x < 395) p.scale = (p.scale + 1) % Pattern.SCALES.length;
                else if (plane == 0 && x >= 416) p.root = (p.root + 1) % 12;
                else return;
            } else if (plane == 0 && y >= 385 && y < 436 && x < 199) p.noteNumbers = !p.noteNumbers;
            else return;
        } else if (owner.page == 3) {
            if (y >= 135 && y < 189) {
                if (x < 297) { owner.chooseEngine(); return; }
                if (x >= 316) p.setGroup(g, 2, p.group(g, 2) % 3 + 1);
                else return;
            } else if (y >= 204 && y < 256) {
                if (x < 199) { owner.chooseLevel(); return; }
                if (x >= 220 && x < 395) p.setGroup(g, 3, (p.group(g, 3) + 1) % 16);
                else if (x >= 416) p.setGroup(g, 4, 1 - p.group(g, 4));
                else return;
            } else if (y >= 275 && y < 327) {
                if (x < 199) { owner.loadSample(); return; }
                if (x >= 220 && x < 395) { owner.chooseMidiPort(); return; }
                if (x >= 416 && p.group(g, 0) == 7) p.setGroup(g, 5, p.group(g, 5) == 16 ? 2 : p.group(g, 5) + 1);
                else return;
            } else return;
        } else return;
        owner.edited();
    }
}
