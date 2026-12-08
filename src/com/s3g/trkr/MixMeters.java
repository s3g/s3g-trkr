package com.s3g.trkr;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;

import static com.s3g.trkr.PanelView.COLORS;
import static com.s3g.trkr.PanelView.DECK_PLOT_BG;
import static com.s3g.trkr.PanelView.DIM;
import static com.s3g.trkr.PanelView.HIT;
import static com.s3g.trkr.PanelView.LINE;
import static com.s3g.trkr.PanelView.PANEL;
import static com.s3g.trkr.PanelView.TEXT;

final class MixMeters {
    private static final int COLUMNS = 160, BANDS = MixSpectrum.BANDS, VECTOR_POINTS = 224;
    private static final int STEREO_X = 24, STEREO_W = 269, SPECTRUM_X = 305, SPECTRUM_W = 631;
    private static final int TOP = 68, TOP_H = 215, HISTORY_TOP = 295, HISTORY_H = 225;
    private static final int[] HZ = {20, 50, 100, 200, 500, 1000, 2000, 5000, 10000, 20000};
    private static final String[] HZ_LABELS = {"20", "50", "100", "200", "500", "1K", "2K", "5K", "10K", "20K"};
    private static final String[] DB_LABELS = {"0", "−30", "−60", "−90"};
    private static final int[] PALETTE = gradient(DECK_PLOT_BG, 0xff285149, 0xff60a674, HIT, 0xfffaf6d1);
    private final PanelView panel;
    private final MixSpectrum fft = new MixSpectrum();
    private final Path trace = new Path();
    private final Bitmap history = Bitmap.createBitmap(COLUMNS, BANDS, Bitmap.Config.ARGB_8888);
    private final Rect source = new Rect();
    private final RectF destination = new RectF();
    private final Paint pixels = new Paint();
    private final int[] columnPixels = new int[BANDS], blankColumn = new int[BANDS];
    private final float[] mid = new float[VECTOR_POINTS], side = new float[VECTOR_POINTS];
    private int stream = -1, column = -1, cursor, rate, hop;
    private long peaks, rms;

    MixMeters(PanelView panel) {
        this.panel = panel;
        java.util.Arrays.fill(blankColumn, DECK_PLOT_BG);
        reset();
    }

    void reset() {
        stream = column = -1;
        cursor = rate = hop = 0;
        peaks = rms = 0;
        java.util.Arrays.fill(fft.left, MixSpectrum.LOW_DB);
        java.util.Arrays.fill(fft.right, MixSpectrum.LOW_DB);
        java.util.Arrays.fill(mid, 0);
        java.util.Arrays.fill(side, 0);
        history.eraseColor(DECK_PLOT_BG);
    }

    private void observe(MixMeterFeed.Window input) {
        if (input == null) return;
        if (input.stream != stream) {
            reset();
            stream = input.stream;
        }
        rate = input.rate;
        hop = input.hopFrames;
        int skipped = column < 0 ? 0 : input.column - column - 1;
        if (skipped >= COLUMNS) {
            history.eraseColor(DECK_PLOT_BG);
            cursor = 0;
        } else for (int i = 0; i < skipped; ++i) {
            append(blankColumn);
        }
        column = input.column;
        fft.analyze(input);
        peaks = pack(fft.leftPeak, fft.rightPeak);
        rms = pack(fft.leftRms, fft.rightRms);
        float range = Math.max(2048, Math.max(fft.leftPeak, fft.rightPeak));
        int count = Math.min(input.frames, input.rate / 50);
        int first = input.frames - count;
        for (int i = 0; i < VECTOR_POINTS; ++i) {
            int sample = 2 * (first + i * (count - 1) / (VECTOR_POINTS - 1));
            float l = input.pcm[sample] / range, r = input.pcm[sample + 1] / range;
            mid[i] = (l + r) * .5f;
            side[i] = (l - r) * .5f;
        }
        for (int i = 0; i < BANDS; ++i) {
            float db = Math.max(fft.left[i], fft.right[i]);
            columnPixels[BANDS - 1 - i] = PALETTE[Math.round(255 * intensity(db))];
        }
        append(columnPixels);
    }

    private void append(int[] data) {
        history.setPixels(data, 0, 1, cursor, 0, 1, BANDS);
        cursor = (cursor + 1) % COLUMNS;
    }

    void draw(Canvas c, HeadMeters levels, MixMeterFeed.Window input) {
        observe(input);
        frame(c, "FINAL STEREO", STEREO_X, TOP, STEREO_W, TOP_H);
        frame(c, "SPECTRUM", SPECTRUM_X, TOP, SPECTRUM_W, TOP_H);
        frame(c, "SPECTROGRAM", STEREO_X, HISTORY_TOP, 912, HISTORY_H);
        drawStereo(c, STEREO_X + 12, TOP + 36, STEREO_W - 24, 124);
        levels.drawLevels(c, peaks, rms, STEREO_X + 12, TOP + 171, STEREO_W - 24, HIT);
        drawSpectrum(c, SPECTRUM_X + 46, TOP + 36, SPECTRUM_W - 69, 146);
        drawHistory(c, STEREO_X + 53, HISTORY_TOP + 35, 844, 161);
    }

    private void frame(Canvas c, String title, int x, int y, int w, int h) {
        panel.fill(c, x, y, w, h, PANEL);
        panel.box(c, x + .5f, y + .5f, w - 1, h - 1, LINE, 1);
        panel.text(c, title, x + 12, y + 25, 17, TEXT);
    }

    private void drawStereo(Canvas c, int x, int y, int w, int h) {
        final float xMid = x + w * .5f, yMid = y + h * .5f, radius = h * .47f;
        panel.fill(c, x, y, w, h, DECK_PLOT_BG);
        panel.fill(c, xMid, y + 5, 1, h - 10, LINE);
        panel.fill(c, xMid - radius, yMid, 2 * radius, 1, LINE);
        panel.text(c, "MID", xMid + 7, y + 16, 11, DIM);
        panel.text(c, "SIDE", xMid + radius + 7, yMid + 4, 11, DIM);
        if (peaks == 0) return;
        trace.rewind();
        for (int i = 0; i < VECTOR_POINTS; ++i) {
            float px = xMid + side[i] * radius, py = yMid - mid[i] * radius;
            if (i == 0) trace.moveTo(px, py);
            else trace.lineTo(px, py);
        }
        stroke(c, HIT, 1.4f);
    }

    private void drawSpectrum(Canvas c, int x, int y, int w, int h) {
        panel.fill(c, x, y, w, h, DECK_PLOT_BG);
        for (int i = 0; i < DB_LABELS.length; ++i) {
            float py = y + i * h / 3f;
            panel.fill(c, x, py, w, 1, LINE);
            panel.centered(c, DB_LABELS[i], x - 40, py + 4, 35, 12, DIM);
        }
        panel.text(c, "dBFS", x + 94, y - 11, 11, DIM);
        for (int i = 0; i < HZ.length; ++i) {
            float px = x + MixSpectrum.frequencyPosition(HZ[i]) * w;
            panel.fill(c, px, y, 1, h, LINE);
            panel.centered(c, HZ_LABELS[i], px - 16, y + h + 19, 32, 12, DIM);
        }
        panel.fill(c, x + w - 84, y - 17, 14, 2, HIT);
        panel.text(c, "L", x + w - 64, y - 12, 13, HIT);
        panel.fill(c, x + w - 35, y - 17, 14, 2, COLORS[2]);
        panel.text(c, "R", x + w - 15, y - 12, 13, COLORS[2]);
        c.save();
        c.clipRect(x, y, x + w, y + h);
        spectrumTrace(c, x, y, w, h, fft.right, COLORS[2], 2.5f);
        spectrumTrace(c, x, y, w, h, fft.left, HIT, 1.3f);
        c.restore();
    }

    private void spectrumTrace(Canvas c, int x, int y, int w, int h, float[] db, int color, float width) {
        trace.rewind();
        for (int i = 0; i < BANDS; ++i) {
            float px = x + i * w / (float) (BANDS - 1);
            float py = y + (1 - intensity(db[i])) * (h - 1);
            if (i == 0) trace.moveTo(px, py);
            else trace.lineTo(px, py);
        }
        stroke(c, color, width);
    }

    private void drawHistory(Canvas c, int x, int y, int w, int h) {
        int leftColumns = COLUMNS - cursor;
        float split = x + w * leftColumns / (float) COLUMNS;
        source.set(cursor, 0, COLUMNS, BANDS);
        destination.set(x, y, split, y + h);
        c.drawBitmap(history, source, destination, pixels);
        if (cursor > 0) {
            source.set(0, 0, cursor, BANDS);
            destination.set(split, y, x + w, y + h);
            c.drawBitmap(history, source, destination, pixels);
        }
        for (int i = 0; i < HZ.length; ++i) {
            if (i % 2 != 0 && i != 9) continue;
            float py = y + (1 - MixSpectrum.frequencyPosition(HZ[i])) * h;
            panel.centered(c, HZ_LABELS[i], x - 48, py + 4, 41, 12, DIM);
            panel.fill(c, x, py, w, 1, 0x384c6551);
        }
        float seconds = rate > 0 ? COLUMNS * hop / (float) rate : COLUMNS / (float) MixMeterFeed.UPDATES_PER_SECOND;
        for (int ago = 1; ago <= 4 && ago <= seconds; ++ago) {
            float px = x + w - ago * w / seconds;
            panel.fill(c, px, y, 1, h, 0x50526a55);
            panel.centered(c, "−" + ago + " S", px - 21, y + h + 19, 42, 12, DIM);
        }
        panel.text(c, "NOW", x + w - 22, y + h + 19, 12, DIM);
        panel.text(c, "−90", x + w - 172, y - 12, 12, DIM);
        for (int i = 0; i < 64; ++i) panel.fill(c, x + w - 144 + 2 * i, y - 21, 2, 9, PALETTE[i * 255 / 63]);
        panel.text(c, "0", x + w - 8, y - 12, 12, DIM);
    }

    private void stroke(Canvas c, int color, float width) {
        Paint paint = panel.paint;
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        c.drawPath(trace, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private static long pack(int left, int right) { return (long) right << 32 | left; }

    private static float intensity(float db) { return 1 - db / MixSpectrum.LOW_DB; }

    private static int[] gradient(int... colors) {
        int[] palette = new int[256];
        for (int i = 0; i < palette.length; ++i) {
            float t = i * (colors.length - 1) / 255f;
            int index = Math.min((int) t, colors.length - 2);
            int start = colors[index], end = colors[index + 1], result = 0xff000000;
            for (int shift = 0; shift <= 16; shift += 8) {
                int a = start >>> shift & 0xff, b = end >>> shift & 0xff;
                result |= Math.round(a + (b - a) * (t - index)) << shift;
            }
            palette[i] = result;
        }
        return palette;
    }
}
