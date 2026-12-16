package com.s3g.trkr;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import static com.s3g.trkr.PanelView.COLORS;
import static com.s3g.trkr.PanelView.DIM;
import static com.s3g.trkr.PanelView.LINE;
import static com.s3g.trkr.PanelView.TEXT;

/** Four playback-aligned strip meters. Snapshot offsets match native/Engine.h. */
final class HeadMeters {
    private static final int POINTS = 192, WAVE_POINTS = 96, FRAGMENTS = 16;
    private static final int SCOPE = 3, WAVE = SCOPE + POINTS / 2;
    private static final int VOICES = WAVE + WAVE_POINTS / 2, VOICE_WORDS = 1 + FRAGMENTS;
    private static final int HEAD_WORDS = VOICES + 3 * VOICE_WORDS;
    static final int WORDS = Pattern.GROUPS * HEAD_WORDS;
    static final int GRID = 4;
    private static final int MIX = 1;
    private static final String[] MODES = {"LANES", "MIX"};
    private static final String[] HEADS = {"A", "B", "X", "Y"};
    private static final String[] CHANNELS = {"L", "R"};
    private static final int LEFT = 24, TOP = 82, WIDTH = 450, HEIGHT = 213, GAP = 12;
    private static final int NAV_Y = PanelView.WIDE_HEAD_TOP, NAV_W = 94, NAV_H = PanelView.WIDE_HEAD_HEIGHT;
    private final PanelView panel;
    private final Path trace = new Path();
    private int mode;
    private MixMeters mix;

    HeadMeters(PanelView panel) { this.panel = panel; }

    private static int navX(int index) { return 235 + index * (NAV_W + 6); }

    boolean showingMix() { return mode == MIX; }

    void resetMix() { if (mix != null) mix.reset(); }

    void draw(Canvas c, Pattern pattern, int selected, long[] frames, TrkrAudio audio) {
        panel.drawPanelHeader(c, "METERS");
        for (int i = 0; i < MODES.length; ++i)
            panel.deckTab(c, MODES[i], navX(i), NAV_W, NAV_Y + 29, NAV_Y + NAV_H, mode == i);
        if (showingMix()) {
            if (mix == null) mix = new MixMeters(panel);
            mix.draw(c, this, audio.readMixMeters());
        } else {
            for (int g = 0; g < Pattern.GROUPS; ++g) drawHead(c, pattern, g, selected == g, frames);
        }
    }

    int tap(float x, float y) {
        if (y >= NAV_Y && y < NAV_Y + NAV_H) {
            if (panel.isPanelBack(x, y)) return GRID;
            for (int i = 0; i < MODES.length; ++i)
                if (x >= navX(i) && x < navX(i) + NAV_W) mode = i;
        }
        if (showingMix()) return -1;
        for (int g = 0; g < Pattern.GROUPS; ++g) {
            int left = LEFT + (g % 2) * (WIDTH + GAP), top = TOP + (g / 2) * (HEIGHT + GAP);
            if (x >= left && x < left + WIDTH && y >= top && y < top + HEIGHT) return g;
        }
        return -1;
    }

    private void drawHead(Canvas c, Pattern pattern, int group, boolean selected, long[] data) {
        final int x = LEFT + (group % 2) * (WIDTH + GAP), y = TOP + (group / 2) * (HEIGHT + GAP);
        final int color = COLORS[group], offset = group * HEAD_WORDS;
        final int plotX = x + 12, plotY = y + 36, plotW = WIDTH - 24, plotH = 131;
        final long source = data[offset + 2];
        final int model = source == 0 ? pattern.group(group, 0) : (int) (source >>> 32 & 0xff) - 1;
        final int synth = source == 0 ? pattern.synth(group) : (int) (source >>> 40 & 0xff) - 1;

        String name = model < VoicePatch.SYNTHS ? VoicePatch.SYNTH_NAMES[synth] + "  /  " + Pattern.MODELS[model]
            : Pattern.MODELS[model];
        panel.fill(c, plotX, y + 31, plotW, 1, LINE);
        if (selected) panel.fill(c, plotX, y + 31, 22, 2, color);
        panel.text(c, HEADS[group], x + 13, y + 26, 21, color);
        panel.text(c, name, x + 44, y + 25, 17, TEXT);
        if (!pattern.heardInMix(group)) {
            String status = !pattern.internal(group) ? "NO AUDIO" : pattern.muted(group) ? "MUTED" : "SOLO CUT";
            panel.paint.setTextSize(13);
            panel.text(c, status, x + WIDTH - 13 - panel.paint.measureText(status), y + 25, 13, DIM);
        } else if (Pattern.usesSample(model) && (int) source == 0 && source != 0) {
            panel.text(c, "LOAD AUDIO", x + WIDTH - 92, y + 25, 13, DIM);
        }

        int stereoW = 126, scopeW = plotW - stereoW - GAP, stereoX = plotX + scopeW + GAP;
        int graphY = plotY + 18, graphH = plotH - 18;
        panel.text(c, "SCOPE", plotX, plotY + 12, 12, DIM);
        panel.text(c, "STEREO", stereoX, plotY + 12, 12, DIM);
        panel.fill(c, stereoX - GAP / 2, graphY + 4, 1, graphH - 8, LINE);
        c.save();
        c.clipRect(plotX, graphY, plotX + scopeW, graphY + graphH);
        drawScope(c, data, offset, plotX, graphY, scopeW, graphH, color);
        c.restore();
        c.save();
        c.clipRect(stereoX, graphY, stereoX + stereoW, graphY + graphH);
        drawStereo(c, data, offset, stereoX, graphY, stereoW, graphH, color);
        c.restore();

        drawLevels(c, data[offset], data[offset + 1], x + 12, y + 177, WIDTH - 24, color);
    }

    void drawLevels(Canvas c, long peaks, long rms, int x, int y, int width, int color) {
        int trackX = x + 20, trackW = width - 52;
        for (int ch = 0; ch < 2; ++ch) {
            int top = y + 17 * ch;
            int peakValue = (int) (peaks >>> (32 * ch));
            float peak = levelPosition(peakValue);
            float average = levelPosition((int) (rms >>> (32 * ch)));
            panel.text(c, CHANNELS[ch], x + 1, top + 10, 12, DIM);
            panel.fill(c, trackX, top + 6, trackW, 1, LINE);
            for (int db = 12; db < 60; db += 12)
                panel.fill(c, trackX + trackW * (1 - db / 60f), top + 4, 1, 5, LINE);
            panel.fill(c, trackX, top + 5, average * trackW, 3, color);
            if (peak > 0) panel.fill(c, trackX + peak * (trackW - 2), top + 2, 2, 9, color);
            if (peakValue >= 32767) panel.fill(c, trackX + trackW + 4, top + 3, 3, 7, COLORS[0]);
        }
        panel.text(c, "0 dB", trackX + trackW + 8, y + 25, 10, DIM);
    }

    private void drawScope(Canvas c, long[] data, int offset, int x, int y, int w, int h, int color) {
        float mid = y + h * .5f;
        panel.fill(c, x, mid, w, 1, LINE);
        for (int i = 1; i < 4; ++i) panel.fill(c, x + i * w * .25f, y, 1, h, shade(LINE, 110));
        float peak = 0;
        for (int i = 0; i < POINTS; ++i) {
            int point = point(data, offset + SCOPE, i);
            peak = Math.max(peak, Math.max(Math.abs((int) (short) point), Math.abs(point >> 16)));
        }
        if (peak == 0) return;
        float range = Math.max(2048, peak);
        for (int channel = 1; channel >= 0; --channel) {
            trace.rewind();
            for (int i = 0; i < POINTS; ++i) {
                int point = point(data, offset + SCOPE, i);
                int sample = channel == 0 ? (short) point : point >> 16;
                float px = x + i * (w - 1f) / (POINTS - 1), py = mid - sample * (h * .40f) / range;
                if (i == 0) trace.moveTo(px, py);
                else trace.lineTo(px, py);
            }
            stroke(c, channel == 0 ? color : shade(TEXT, 145), channel == 0 ? 1f : 1.6f);
        }
    }

    private void drawStereo(Canvas c, long[] data, int offset, int x, int y, int w, int h, int color) {
        final float midX = x + w * .5f, midY = y + h * .5f, radius = h * .45f;
        panel.fill(c, midX, y + 6, 1, h - 12, LINE);
        panel.fill(c, midX - radius, midY, radius * 2, 1, LINE);
        panel.text(c, "MID", midX + 7, y + 16, 11, DIM);
        panel.text(c, "SIDE", x + w - 32, midY - 5, 11, DIM);
        long peaks = data[offset];
        float range = Math.max(2048, Math.max((int) peaks, (int) (peaks >>> 32)));
        trace.rewind();
        for (int i = 0; i < POINTS; ++i) {
            int point = point(data, offset + SCOPE, i);
            float l = (short) point / range, r = (point >> 16) / range;
            float px = midX + (l - r) * radius / 2, py = midY - (l + r) * radius / 2;
            if (i == 0) trace.moveTo(px, py);
            else trace.lineTo(px, py);
        }
        stroke(c, color, 1f);
    }

    private void stroke(Canvas c, int color, float width) {
        Paint paint = panel.paint;
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        c.drawPath(trace, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private static int point(long[] data, int base, int index) {
        return (int) (data[base + index / 2] >>> ((index % 2) * 32));
    }

    private static float levelPosition(int level) {
        return level <= 0 ? 0 : (float) Math.max(0, Math.min(1, 1 + Math.log10(level / 32767.) / 3));
    }

    private static int shade(int color, int alpha) { return (color & 0x00ffffff) | (alpha << 24); }
}
